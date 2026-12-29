package com.wedledger.app.cloud

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.*
import com.wedledger.core.localization.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

internal data class AccountIdentity(
    val uid: String,
    val email: String,
    val verified: Boolean,
    val password: Boolean,
    val google: Boolean,
)

private fun FirebaseUser.identity(): AccountIdentity {
    val providers = providerData.map { it.providerId }
    return AccountIdentity(
        uid,
        email.orEmpty(),
        isEmailVerified,
        EmailAuthProvider.PROVIDER_ID in providers,
        GoogleAuthProvider.PROVIDER_ID in providers,
    )
}

internal enum class AccountAction {
    LOGIN,
    REGISTER,
    GOOGLE,
    RESET,
    RESEND,
    RELOAD,
    LINK_GOOGLE,
    LINK_PASSWORD,
    CHANGE,
    SWITCH,
    SIGN_OUT,
    DELETE,
}

internal enum class Feedback(val text: Int, val problem: Boolean = false) {
    VERIFY(R.string.cloud_verify),
    NEED_VERIFY(R.string.cloud_need_verify, true),
    VERIFY_FAILED(R.string.cloud_verify_failed, true),
    VERIFIED(R.string.cloud_verified),
    RESET(R.string.cloud_reset),
    LINKED(R.string.cloud_linked),
    CHANGED(R.string.cloud_changed),
    SIGNED_OUT(R.string.cloud_signed_out),
    DELETED(R.string.cloud_deleted),
    INCOMPLETE(R.string.cloud_incomplete, true),
    EXPIRED(R.string.cloud_expired, true),
    DISABLED(R.string.cloud_disabled, true),
    COLLISION(R.string.cloud_collision, true),
    PASSWORD(R.string.cloud_password, true),
    INVALID(R.string.cloud_invalid, true),
    RETRY(R.string.cloud_retry, true),
    OFFLINE(R.string.cloud_offline, true),
    GOOGLE(R.string.cloud_google, true),
    ERROR(R.string.cloud_error, true),
    SENT(R.string.cloud_sent),
    WITHDRAWN(R.string.cloud_withdrawn),
    ROLE_CHANGED(R.string.cloud_role_changed),
    REMOVED(R.string.cloud_removed),
    JOINED(R.string.cloud_joined),
    LEFT(R.string.cloud_left),
    POSTED(R.string.cloud_posted),
    SETTLED(R.string.cloud_settled),
    RESTORED(R.string.cloud_restored),
    DETACHED(R.string.cloud_detached),
    DENIED(R.string.cloud_denied, true),
    QUOTA(R.string.cloud_quota, true),
    BUSY(R.string.cloud_busy, true),
    UNSOUND(R.string.cloud_unsound, true),
    CONFLICT(R.string.cloud_conflict, true),
}

internal fun feedbackFor(error: Exception) =
    when (error) {
        is FirebaseAuthRecentLoginRequiredException -> Feedback.EXPIRED
        is FirebaseAuthUserCollisionException -> Feedback.COLLISION
        is FirebaseAuthWeakPasswordException -> Feedback.PASSWORD
        is FirebaseAuthInvalidUserException ->
            when (error.errorCode) {
                "ERROR_USER_DISABLED" -> Feedback.DISABLED
                "ERROR_USER_NOT_FOUND" -> Feedback.INVALID
                else -> Feedback.EXPIRED
            }
        is FirebaseAuthInvalidCredentialsException -> Feedback.INVALID
        is FirebaseTooManyRequestsException -> Feedback.RETRY
        is FirebaseNetworkException -> Feedback.OFFLINE
        is GetCredentialCancellationException -> null
        is GetCredentialException -> Feedback.GOOGLE
        else -> Feedback.ERROR
    }

internal data class AccountUi(
    val user: AccountIdentity? = null,
    val busy: Boolean = false,
    val feedback: Feedback? = null,
)

/** The OAuth web client ID is optional and generated from the operator's Firebase registration. */
@SuppressLint("DiscouragedApi")
internal fun Context.webClientId(): String? =
    resources
        .getIdentifier("default_web_client_id", "string", packageName)
        .takeIf { it != 0 }
        ?.let { getString(it).trim().ifEmpty { null } }

internal suspend fun pickGoogleCredential(activity: Activity): AuthCredential {
    val option = GetSignInWithGoogleOption.Builder(checkNotNull(activity.webClientId())).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    val result = CredentialManager.create(activity).getCredential(activity, request).credential
    check(result is CustomCredential && result.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
    return GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(result.data).idToken, null)
}

private suspend fun clearGoogleSession(context: Context) {
    try {
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Firebase sign-out has already finished. Google chooser requests never enable automatic sign-in.
    }
}

/** Signing in and out and everything about the account itself. */
internal class Accounts(private val scope: CoroutineScope) {
    private val auth = authOrNull()
    private val state = MutableStateFlow(AccountUi(auth?.currentUser?.identity()))
    val ui = state.asStateFlow()
    private val listener = FirebaseAuth.AuthStateListener {
        state.value = state.value.copy(user = it.currentUser?.identity())
    }

    init {
        auth?.addAuthStateListener(listener)
    }

    fun close() {
        auth?.removeAuthStateListener(listener)
    }

    fun dismissNotice() {
        state.value = state.value.copy(feedback = null)
    }

    /** No passwords or tokens enter saved state, the outbox, analytics or exception reports. */
    fun perform(
        action: AccountAction,
        context: Context,
        language: String,
        email: String = "",
        password: String = "",
        replacement: String = "",
        pickGoogle: suspend () -> AuthCredential,
    ) {
        val firebase = auth ?: return
        if (state.value.busy) return
        val expected = state.value.user?.uid
        val app = context.applicationContext
        state.value = state.value.copy(busy = true, feedback = null)
        scope.launch {
            var deleting = false
            fun user() = checkNotNull(firebase.currentUser).also { check(it.uid == expected) }
            suspend fun confirm() {
                val person = user()
                val credential =
                    if (password.isBlank()) pickGoogle()
                    else EmailAuthProvider.getCredential(checkNotNull(person.email), password)
                user().reauthenticate(credential).await()
                user().getIdToken(true).await()
            }

            val result =
                try {
                    firebase.setLanguageCode(language)
                    check(firebase.currentUser?.uid == expected)
                    when (action) {
                        AccountAction.LOGIN -> {
                            check(expected == null)
                            firebase.signInWithEmailAndPassword(email.trim(), password).await()
                            null
                        }
                        AccountAction.REGISTER -> {
                            check(expected == null)
                            val account =
                                checkNotNull(
                                    firebase.createUserWithEmailAndPassword(email.trim(), replacement).await().user
                                )
                            try {
                                account.sendEmailVerification().await()
                                Feedback.VERIFY
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                Feedback.VERIFY_FAILED
                            }
                        }
                        AccountAction.GOOGLE -> {
                            check(expected == null)
                            val google = pickGoogle()
                            check(firebase.currentUser == null)
                            firebase.signInWithCredential(google).await()
                            null
                        }
                        AccountAction.RESET -> {
                            firebase.sendPasswordResetEmail(email.trim()).await()
                            Feedback.RESET
                        }
                        AccountAction.RESEND -> {
                            user().sendEmailVerification().await()
                            Feedback.VERIFY
                        }
                        AccountAction.RELOAD -> {
                            user().reload().await()
                            user().getIdToken(true).await()
                            if (user().isEmailVerified) Feedback.VERIFIED else Feedback.NEED_VERIFY
                        }
                        AccountAction.LINK_GOOGLE,
                        AccountAction.LINK_PASSWORD -> {
                            confirm()
                            val credential =
                                if (action == AccountAction.LINK_GOOGLE) pickGoogle()
                                else EmailAuthProvider.getCredential(checkNotNull(user().email), replacement)
                            val linked = user().linkWithCredential(credential).await().user
                            check(linked?.uid == expected)
                            user().reload().await()
                            user().getIdToken(true).await()
                            Feedback.LINKED
                        }
                        AccountAction.CHANGE -> {
                            confirm()
                            user().updatePassword(replacement).await()
                            Feedback.CHANGED
                        }
                        AccountAction.SIGN_OUT,
                        AccountAction.SWITCH -> {
                            firebase.signOut()
                            clearGoogleSession(app)
                            Feedback.SIGNED_OUT
                        }
                        AccountAction.DELETE -> {
                            confirm()
                            val uid = user().uid
                            deleting = true
                            eraseCloudData(uid)
                            user().delete().await()
                            clearGoogleSession(app)
                            Feedback.DELETED
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (
                        e is FirebaseAuthInvalidUserException &&
                            expected != null &&
                            firebase.currentUser?.uid == expected
                    )
                        firebase.signOut()
                    when {
                        deleting -> Feedback.INCOMPLETE
                        action == AccountAction.RESET && e is FirebaseAuthInvalidUserException -> Feedback.RESET
                        else -> feedbackFor(e)
                    }
                }
            state.value = AccountUi(firebase.currentUser?.identity(), false, result)
        }
    }
}
