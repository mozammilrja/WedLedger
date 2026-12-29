package com.wedledger.app.cloud

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.security.KeystoreCipher
import com.wedledger.core.security.SecretFile
import com.wedledger.core.ui.Form
import com.wedledger.core.ui.Text
import com.wedledger.core.ui.t
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A name for this device's local workspace. It is never an online identity or a project permission. */
@Composable
fun ProfilePanel() {
    val context = LocalContext.current.applicationContext
    val profile =
        remember(context) {
            SecretFile(File(context.noBackupFilesDir, "local_profile"), KeystoreCipher("wedledger_local_profile_v1"))
        }
    val form = remember { Form(emptyMap()) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<String?>(null) }

    suspend fun update(work: () -> String) {
        busy = true
        failed = false
        try {
            val name = withContext(Dispatchers.IO) { work() }
            saved = name
            form["name"] = name
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } finally {
            busy = false
        }
    }
    LaunchedEffect(profile) { update { profile.read()?.decodeToString().orEmpty() } }

    Txt(
        saved?.ifEmpty { null } ?: t(R.string.guest_on_this_phone),
        Wl.type.titleL,
    )
    Txt(
        t(R.string.this_name_stays_on_this_phone_removing_it_keeps),
        Wl.type.body,
        Wl.color.soft,
    )
    if (failed)
        Note(
            t(R.string.could_not_access_the_profile_try_again),
            tone = Tone.WARN,
        )
    if (saved != null) {
        form.Text("name", t(R.string.your_name), max = 60, enabled = !busy)
        val name = form["name"].trim()
        MainButton(
            t(R.string.save_name),
            {
                scope.launch {
                    update {
                        profile.write(name.encodeToByteArray())
                        name
                    }
                }
            },
            enabled = name.isNotEmpty() && name != saved,
            busy = busy,
        )
        if (!saved.isNullOrEmpty())
            MainButton(
                t(R.string.return_to_guest_mode),
                {
                    scope.launch {
                        update {
                            profile.delete()
                            check(!profile.exists)
                            ""
                        }
                    }
                },
                enabled = !busy,
                kind = Kind.OUTLINE,
            )
    }
}
