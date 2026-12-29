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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.*
import kotlinx.coroutines.CancellationException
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

internal enum class Feedback(val en: String, val hi: String, val problem: Boolean = false) {
    VERIFY("Check your email for the verification link.", "पुष्टि का लिंक अपने ईमेल में देखें।"),
    NEED_VERIFY("Please open the verification link first.", "पहले ईमेल में पुष्टि का लिंक खोलें।", true),
    VERIFY_FAILED(
        "Your account exists. Try sending the verification email again.",
        "खाता बन गया। पुष्टि का ईमेल फिर भेजें।",
        true,
    ),
    VERIFIED("Email verified.", "ईमेल की पुष्टि हो गई।"),
    RESET(
        "If this email has an account, use the link in your inbox to set a new password.",
        "अगर इस ईमेल से खाता है, तो ईमेल में मिले लिंक से नया पासवर्ड बनाएँ।",
    ),
    LINKED("Sign-in method linked.", "साइन इन का तरीका जुड़ गया।"),
    CHANGED("Password changed.", "पासवर्ड बदल गया।"),
    SIGNED_OUT("Signed out. You can keep working locally.", "साइन आउट हो गया। आप इस फ़ोन पर काम जारी रख सकते हैं।"),
    DELETED(
        "Cloud account deleted. Your local records are still on this phone.",
        "क्लाउड खाता मिट गया। स्थानीय रिकॉर्ड फ़ोन पर हैं।",
    ),
    INCOMPLETE(
        "Deletion stopped. Some cloud data may already be gone. Sign in with the same account and retry deletion.",
        "खाता पूरी तरह नहीं मिटा। कुछ क्लाउड डेटा मिट चुका हो सकता है। उसी खाते से साइन इन करके फिर कोशिश करें।",
        true,
    ),
    EXPIRED("Your session expired. Sign in again.", "सत्र समाप्त हुआ। फिर साइन इन करें।", true),
    DISABLED(
        "This account is disabled. Your local data is still available.",
        "यह खाता बंद है। स्थानीय डेटा अब भी उपलब्ध है।",
        true,
    ),
    COLLISION(
        "This sign-in method belongs to another account. Sign in with the original method. No records were merged.",
        "यह तरीका दूसरे खाते से जुड़ा है। पहले वाले तरीके से साइन इन करें। कोई रिकॉर्ड नहीं मिलाया गया।",
        true,
    ),
    PASSWORD(
        "Use a stronger password that meets the project policy.",
        "खाते की शर्तों के अनुसार मज़बूत पासवर्ड चुनें।",
        true,
    ),
    INVALID("Check your sign-in details and try again.", "साइन इन की जानकारी जाँचकर फिर कोशिश करें।", true),
    RETRY("Too many attempts. Please try again later.", "बहुत ज़्यादा कोशिशें हुईं। कुछ समय बाद फिर कोशिश करें।", true),
    OFFLINE(
        "Cannot connect. Keep working locally and retry when online.",
        "कनेक्शन नहीं है। फ़ोन पर काम जारी रखें और ऑनलाइन होने पर फिर कोशिश करें।",
        true,
    ),
    GOOGLE(
        "Google sign-in is unavailable. Check Google Play services and account settings.",
        "Google साइन इन उपलब्ध नहीं है। Google Play सेवाएँ और खाता जाँचें।",
        true,
    ),
    ERROR(
        "Could not finish the request. Your local records are safe.",
        "अनुरोध पूरा नहीं हुआ। आपके स्थानीय रिकॉर्ड सुरक्षित हैं।",
        true,
    ),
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

internal class AccountModel : ViewModel() {
    private val auth = authOrNull()
    private val state = MutableStateFlow(AccountUi(auth?.currentUser?.identity()))
    val ui = state.asStateFlow()
    private val listener = FirebaseAuth.AuthStateListener {
        state.value = state.value.copy(user = it.currentUser?.identity())
    }

    init {
        auth?.addAuthStateListener(listener)
    }

    override fun onCleared() {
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
        viewModelScope.launch {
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
