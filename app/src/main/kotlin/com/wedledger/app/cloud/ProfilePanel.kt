package com.wedledger.app.cloud

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.wedledger.core.designsystem.*
import com.wedledger.core.model.Lang
import com.wedledger.core.security.KeystoreCipher
import com.wedledger.core.security.SecretFile
import com.wedledger.core.ui.Form
import com.wedledger.core.ui.Text
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A name for this device's local workspace. It is never an online identity or a project permission. */
@Composable
fun ProfilePanel() {
    val hi = LocalLang.current == Lang.HI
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
        saved?.ifEmpty { null } ?: if (hi) "इस फ़ोन पर अतिथि" else "Guest on this phone",
        Wl.type.titleL,
    )
    Txt(
        if (hi) "यह नाम सिर्फ़ इस फ़ोन पर रहेगा। नाम हटाने से शादी के रिकॉर्ड नहीं मिटेंगे।"
        else "This name stays on this phone. Removing it keeps your wedding records.",
        Wl.type.body,
        Wl.color.soft,
    )
    if (failed)
        Note(
            if (hi) "प्रोफ़ाइल नहीं खुली। फिर कोशिश करें।" else "Could not access the profile. Try again.",
            tone = Tone.WARN,
        )
    if (saved != null) {
        form.Text("name", if (hi) "आपका नाम" else "Your name", max = 60, enabled = !busy)
        val name = form["name"].trim()
        MainButton(
            if (hi) "नाम सहेजें" else "Save name",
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
                if (hi) "अतिथि के रूप में जारी रखें" else "Return to guest mode",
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
