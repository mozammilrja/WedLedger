package com.wedledger.app.cloud

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wedledger.app.BuildConfig
import com.wedledger.app.cloud.AccountAction.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.*

@Composable
private fun SecretField(label: String, state: TextFieldState, enabled: Boolean) {
    Txt(label, Wl.type.label, Wl.color.soft)
    BasicSecureTextField(
        state,
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(Wl.color.low, Radius.field)
            .border(1.dp, Wl.color.hairline, Radius.field)
            .semantics { contentDescription = label }
            .padding(horizontal = 12.dp, vertical = 13.dp),
        enabled = enabled,
        textStyle = Wl.type.bodyL.copy(color = Wl.color.text),
        cursorBrush = SolidColor(Wl.color.primary),
        textObfuscationMode = TextObfuscationMode.Hidden,
    )
}

private enum class FormMode {
    HOME,
    LOGIN,
    REGISTER,
    RECOVER,
    PASSWORD,
    LINK_PASSWORD,
    LINK_GOOGLE,
    DELETE,
    PROFILE,
    PRIVACY,
}

@Composable
fun AccountPanel(onCloud: () -> Unit) {
    val hi = LocalLang.current == Lang.HI
    fun tr(en: String, hindi: String) = if (hi) hindi else en
    val configured = client
    if (configured == null) {
        Note(
            tr(
                "This build is set up for local use. Cloud services need a Firebase project.",
                "यह संस्करण स्थानीय उपयोग के लिए है। क्लाउड सेवाओं के लिए Firebase प्रोजेक्ट चाहिए।",
            ),
            Sym.CloudOff,
        )
        ProfilePanel()
        return
    }

    val model: AccountModel = viewModel()
    val ui = model.ui.now()
    val user = ui.user
    val settings = cloudSettings.now()
    val activity = LocalActivity.current
    val context = LocalContext.current
    val lock = LocalUnlock.current.lock
    val allowGoogle = !configured.isLocal && activity?.webClientId() != null
    var mode by remember(user?.uid) { mutableStateOf(FormMode.HOME) }
    val email = remember(user?.uid) { Form(emptyMap()) }
    // Neither the password nor the draft for a new password participates in saved instance state.
    val password = remember(mode, user?.uid) { TextFieldState() }
    val replacement = remember(mode, user?.uid) { TextFieldState() }
    val confirm = remember(mode, user?.uid) { TextFieldState() }
    var remove by remember(mode, user?.uid) { mutableStateOf(false) }
    fun show(next: FormMode) {
        model.dismissNotice()
        mode = next
    }
    fun perform(action: AccountAction) {
        model.perform(
            action,
            context,
            if (hi) "hi" else "en",
            email["email"],
            password.text.toString(),
            replacement.text.toString(),
        ) {
            lock?.openingPicker()
            pickGoogleCredential(checkNotNull(activity))
        }
        password.clearText()
        replacement.clearText()
        confirm.clearText()
        remove = false
    }
    LaunchedEffect(ui.feedback) {
        if (ui.feedback?.problem == false) mode = FormMode.HOME
    }
    ui.feedback?.let { Note(tr(it.en, it.hi), tone = if (it.problem) Tone.WARN else Tone.GOOD) }
    if (ui.busy) {
        Txt(tr("Please wait…", "कृपया प्रतीक्षा करें…"), Wl.type.labelL)
        return
    }

    val signIn = tr("Sign in", "साइन इन करें")
    val create = tr("Create account", "खाता बनाएँ")
    val google = tr("Sign in with Google", "Google से साइन इन करें")
    val change = tr("Change password", "पासवर्ड बदलें")
    val addPassword = tr("Add a password", "पासवर्ड जोड़ें")
    val linkGoogle = tr("Link Google account", "Google खाता जोड़ें")
    val reset = tr("Send reset link", "रीसेट लिंक भेजें")
    val delete = tr("Delete cloud account", "क्लाउड खाता मिटाएँ")
    val profile = tr("Profile on this phone", "इस फ़ोन की प्रोफ़ाइल")
    val recovery = tr("Forgot password?", "पासवर्ड भूल गए?")
    val privacy = tr("Announcements and diagnostics", "घोषणाएँ और जाँच रिपोर्ट")
    val passwordLabel = tr("Password", "पासवर्ड")
    val noGoogle = tr("Google sign-in is unavailable in this build.", "इस संस्करण में Google साइन इन उपलब्ध नहीं है।")
    when (mode) {
        FormMode.PROFILE -> ProfilePanel()
        FormMode.PRIVACY -> ServiceChoices()
        FormMode.HOME -> {
            val maintenance = if (hi) settings.messageHi.ifBlank { settings.messageEn } else settings.messageEn
            if (maintenance.isNotBlank()) Note(maintenance, tone = Tone.INFO)
            if (settings.minimumVersionCode > BuildConfig.VERSION_CODE)
                Note(
                    tr("An update is recommended for online services.", "ऑनलाइन सेवाओं के लिए अपडेट करें।"),
                    tone = Tone.INFO,
                )
            if (user == null) {
                Txt(tr("Stay local or sign in", "इस फ़ोन पर रहें या साइन इन करें"), Wl.type.titleL)
                Txt(
                    tr(
                        "Your wedding stays on this phone until you choose a project to sync. The account uses Firebase.",
                        "जब तक आप सिंक के लिए प्रोजेक्ट नहीं चुनते, शादी का डेटा इस फ़ोन पर रहेगा। खाता Firebase पर है।",
                    ),
                    Wl.type.body,
                    Wl.color.soft,
                )
                if (allowGoogle) MainButton(google, { perform(GOOGLE) }, kind = Kind.DARK)
                MainButton(tr("Sign in with email", "ईमेल से साइन इन करें"), { show(FormMode.LOGIN) })
                MainButton(create, { show(FormMode.REGISTER) }, kind = Kind.OUTLINE)
                LinkText(recovery, { show(FormMode.RECOVER) })
            } else {
                Txt(user.email, Wl.type.titleL)
                if (!user.verified) {
                    Note(
                        tr(
                            "Verify your email before syncing. You can still use every local feature.",
                            "सिंक से पहले ईमेल की पुष्टि करें। सभी स्थानीय सुविधाएँ उपलब्ध हैं।",
                        ),
                        tone = Tone.INFO,
                    )
                    MainButton(tr("I verified my email", "मैंने ईमेल की पुष्टि कर ली"), { perform(RELOAD) })
                    MainButton(
                        tr("Resend verification email", "पुष्टि का ईमेल फिर भेजें"),
                        { perform(RESEND) },
                        kind = Kind.OUTLINE,
                    )
                } else {
                    if (!settings.syncEnabled)
                        Note(
                            tr(
                                "Cloud sync is paused. Pending changes stay on this phone.",
                                "क्लाउड सिंक रुका है। बाकी बदलाव इस फ़ोन पर सुरक्षित हैं।",
                            ),
                            Sym.CloudOff,
                        )
                    MainButton(
                        tr("Sync and family sharing", "सिंक और परिवार से साझा करें"),
                        onCloud,
                        icon = Sym.CloudSync,
                    )
                    if (user.password) MainButton(change, { show(FormMode.PASSWORD) }, kind = Kind.OUTLINE)
                    if (allowGoogle && !user.google && user.password)
                        MainButton(linkGoogle, { show(FormMode.LINK_GOOGLE) }, kind = Kind.OUTLINE)
                    if (allowGoogle && user.google && !user.password && user.email.isNotEmpty())
                        MainButton(addPassword, { show(FormMode.LINK_PASSWORD) }, kind = Kind.OUTLINE)
                }
                if (user.google && !allowGoogle) Note(noGoogle)
                Txt(
                    tr(
                        "Signing out pauses cloud access. Device records stay protected by your app lock.",
                        "साइन आउट करने पर क्लाउड रुकता है। फ़ोन के रिकॉर्ड के लिए ऐप लॉक का उपयोग करें।",
                    ),
                    Wl.type.label,
                    Wl.color.soft,
                )
                ButtonPair(
                    { MainButton(tr("Switch account", "खाता बदलें"), { perform(SWITCH) }, it, kind = Kind.OUTLINE) },
                    { MainButton(tr("Sign out", "साइन आउट"), { perform(SIGN_OUT) }, it, kind = Kind.OUTLINE) },
                )
                LinkText(delete, { show(FormMode.DELETE) })
            }
            Rule()
            MainButton(profile, { show(FormMode.PROFILE) }, kind = Kind.OUTLINE)
            if (!configured.isLocal) MainButton(privacy, { show(FormMode.PRIVACY) }, kind = Kind.OUTLINE)
        }
        else -> {
            val (caption, action) =
                when (mode) {
                    FormMode.LOGIN -> signIn to LOGIN
                    FormMode.REGISTER -> create to REGISTER
                    FormMode.RECOVER -> reset to RESET
                    FormMode.PASSWORD -> change to CHANGE
                    FormMode.LINK_PASSWORD -> addPassword to LINK_PASSWORD
                    FormMode.LINK_GOOGLE -> linkGoogle to LINK_GOOGLE
                    FormMode.DELETE -> delete to DELETE
                    else -> error("unknown account form")
                }
            Txt(caption, Wl.type.titleL)
            val needsEmail = action == LOGIN || action == REGISTER || action == RESET
            val needsPassword =
                action == LOGIN ||
                    action == CHANGE ||
                    action == LINK_GOOGLE ||
                    (action == DELETE && user?.password == true)
            val needsNew = action == REGISTER || action == CHANGE || action == LINK_PASSWORD
            if (needsEmail)
                email.Text(
                    "email",
                    tr("Email", "ईमेल"),
                    type = KeyboardType.Email,
                    caps = KeyboardCapitalization.None,
                    max = 254,
                )
            else Txt(user?.email.orEmpty(), Wl.type.body, Wl.color.soft)
            if (action == DELETE) {
                Note(
                    tr(
                        "This permanently removes your online account and cloud data you own. Other members may lose access. Local files and separate backups remain. Back up before you continue.",
                        "आपका ऑनलाइन खाता और आपके स्वामित्व वाला क्लाउड डेटा हमेशा के लिए मिट जाएगा। दूसरे सदस्यों की पहुँच हट सकती है। स्थानीय फ़ाइलें और अलग बैकअप रहेंगे। पहले बैकअप लें।",
                    ),
                    tone = Tone.WARN,
                )
                CheckLine(
                    tr("I understand this cannot be undone", "मैं समझता हूँ कि इसे वापस नहीं लिया जा सकेगा"),
                    remove,
                    { remove = it },
                )
            }
            if (needsPassword)
                SecretField(
                    if (action == LOGIN) passwordLabel else tr("Current password", "मौजूदा पासवर्ड"),
                    password,
                    !ui.busy,
                )
            if (needsNew) {
                SecretField(tr("New password", "नया पासवर्ड"), replacement, !ui.busy)
                SecretField(tr("Confirm password", "पासवर्ड दोहराएँ"), confirm, !ui.busy)
                if (confirm.text.isNotEmpty() && confirm.text.toString() != replacement.text.toString())
                    Txt(tr("Passwords do not match.", "पासवर्ड मेल नहीं खाते।"), Wl.type.label, Wl.color.bad)
            }
            val googleRequired =
                action == LINK_GOOGLE || action == LINK_PASSWORD || (action == DELETE && !needsPassword)
            if (googleRequired)
                Txt(
                    if (allowGoogle) tr("Confirm with Google to continue.", "जारी रखने के लिए Google से पुष्टि करें।")
                    else noGoogle
                )
            val enabled =
                (!needsEmail || email["email"].isNotBlank()) &&
                    (!needsPassword || password.text.isNotBlank()) &&
                    (!needsNew ||
                        (replacement.text.isNotBlank() && confirm.text.toString() == replacement.text.toString())) &&
                    (action != DELETE || remove) &&
                    (!googleRequired || allowGoogle)
            MainButton(
                caption,
                { perform(action) },
                kind = if (action == DELETE) Kind.DANGER else Kind.PRIMARY,
                enabled = enabled,
            )
            if (action == LOGIN) LinkText(recovery, { show(FormMode.RECOVER) })
        }
    }
    if (mode != FormMode.HOME)
        MainButton(tr("Back to account", "खाते पर वापस जाएँ"), { show(FormMode.HOME) }, kind = Kind.QUIET)
}
