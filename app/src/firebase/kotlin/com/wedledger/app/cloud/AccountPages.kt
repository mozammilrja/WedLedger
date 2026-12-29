package com.wedledger.app.cloud

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wedledger.app.cloud.AccountAction.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.*

/** The pages that only the edition with an account has. */
fun Screens.cloud() {
    screen(Scr.A01) { SignIn() }
    screen(Scr.A02) { Register() }
    screen(Scr.A03) { Reset() }
    screen(Scr.A04) { Account() }
    screen(Scr.SY01) { SyncPage() }
    screen(Scr.SY02) { HistoryPage() }
    screen(Scr.SY03) { BackupPage() }
    screen(Scr.CO01) { InvitePage() }
    screen(Scr.CO02) { FamilyPage(it) }
}

/** What every page of the cloud says first: the answer to the last action, or why there is nothing to do here. */
internal fun PageScope.answers(s: CloudState) {
    if (!s.there) block { Note(t(R.string.cloud_not_set_up), Sym.CloudOff) }
    s.feedback?.let { f ->
        block {
            Note(t(f.text), if (f.problem) Sym.Error else Sym.CheckCircle, if (f.problem) Tone.WARN else Tone.GOOD)
        }
    }
}

/** Starts something with the account. A password typed for it is forgotten as soon as it was handed over. */
@Composable
internal fun rememberAccount(): (AccountAction, String, String, String) -> Unit {
    val desk = desk()
    val activity = LocalActivity.current
    val context = LocalContext.current
    val lock = LocalUnlock.current.lock
    val lang = LocalLang.current
    return { action, email, password, replacement ->
        desk.account(action, context, if (lang == Lang.HI) "hi" else "en", email, password, replacement) {
            lock?.openingPicker()
            pickGoogleCredential(checkNotNull(activity))
        }
    }
}

@Composable private fun canUseGoogle(s: CloudState): Boolean = s.google && LocalContext.current.webClientId() != null

@Composable
private fun Form.Email(label: Int = R.string.email_address) =
    Text(
        "email",
        t(label),
        hint = "name@example.in",
        type = KeyboardType.Email,
        caps = KeyboardCapitalization.None,
        max = 254,
    )

@Composable
private fun SignIn() {
    val go = LocalGo.current
    val desk = desk()
    val s = desk.state.now()
    val perform = rememberAccount()
    val f = rememberForm("sign-in") { mapOf("email" to "") }
    var password by remember { mutableStateOf("") }
    val google = canUseGoogle(s)
    // As soon as somebody is signed in, there is nothing more to do here.
    var was by rememberSaveable { mutableStateOf(s.user?.uid) }
    LaunchedEffect(s.user?.uid) { if (s.user != null && was == null) go.instead(Scr.A04) else was = s.user?.uid }
    Page(Scr.A01) {
        block {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                BrandEmblem(72.dp)
                Txt(t(R.string.welcome_back_to_your_ledger), Wl.type.headlineL, align = TextAlign.Center)
                Txt(
                    t(R.string.sign_in_to_sync_across_family_devices_or_continue),
                    Wl.type.body,
                    Wl.color.soft,
                    align = TextAlign.Center,
                )
            }
        }
        answers(s)
        block {
            Panel(gap = 12.dp) {
                if (google) {
                    MainButton(
                        t(R.string.continue_with_google),
                        { perform(GOOGLE, "", "", "") },
                        icon = Sym.AccountCircle,
                        kind = Kind.QUIET,
                        enabled = !s.busy,
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterVertically,
                    ) {
                        Rule(Modifier.weight(1f))
                        Txt(t(R.string.or_email), Wl.type.label, Wl.color.soft)
                        Rule(Modifier.weight(1f))
                    }
                }
                f.Email()
                PasswordBox(t(R.string.password), password, { password = it }, last = true)
                Row(Modifier.fillMaxWidth(), Arrangement.End) {
                    LinkText(t(R.string.forgot_password), { go(Scr.A03) })
                }
                MainButton(
                    t(R.string.sign_in),
                    {
                        val p = password
                        password = ""
                        perform(LOGIN, f["email"], p, "")
                    },
                    enabled = s.there && f["email"].isNotBlank() && password.isNotEmpty(),
                    busy = s.busy,
                )
                LinkText(t(R.string.new_family_create_a_free_account), { go(Scr.A02) }, Modifier.fillMaxWidth())
            }
        }
        block {
            MainButton(
                t(R.string.continue_offline_as_guest),
                { go.back() },
                icon = Sym.Lock,
                kind = Kind.OUTLINE,
            )
        }
        block {
            Txt(
                t(R.string.all_wedding_ledgers_work_100_pct_offline_no),
                Wl.type.label,
                Wl.color.soft,
                Modifier.fillMaxWidth(),
                align = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun NewPassword(one: String, two: String, onOne: (String) -> Unit, onTwo: (String) -> Unit) {
    PasswordBox(t(R.string.new_password), one, onOne, t(R.string.at_least_8_characters), bad = one.length in 1..7)
    PasswordBox(
        t(R.string.password_again),
        two,
        onTwo,
        if (two.isNotEmpty() && one != two) t(R.string.passwords_differ) else null,
        bad = two.isNotEmpty() && one != two,
        last = true,
    )
}

@Composable
private fun Register() {
    val go = LocalGo.current
    val s = desk().state.now()
    val perform = rememberAccount()
    val f = rememberForm("register") { mapOf("email" to "") }
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    var was by rememberSaveable { mutableStateOf(s.user?.uid) }
    LaunchedEffect(s.user?.uid) { if (s.user != null && was == null) go.instead(Scr.A04) else was = s.user?.uid }
    Page(Scr.A02) {
        block {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(t(R.string.create_family_account), Wl.type.headlineL)
                Txt(t(R.string.create_account_note), Wl.type.body, Wl.color.soft)
            }
        }
        answers(s)
        block {
            Panel(gap = 12.dp) {
                f.Email()
                NewPassword(one, two, { one = it }, { two = it })
                Note(t(R.string.verification_link_note), Sym.MarkEmailRead, Tone.GOOD)
                MainButton(
                    t(R.string.create_free_account),
                    {
                        val p = one
                        one = ""
                        two = ""
                        perform(REGISTER, f["email"], "", p)
                    },
                    enabled = s.there && f["email"].isNotBlank() && one.length >= 8 && one == two,
                    busy = s.busy,
                )
            }
        }
        block {
            LinkText(t(R.string.already_have_an_account_sign_in), { go.instead(Scr.A01) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Reset() {
    val go = LocalGo.current
    val s = desk().state.now()
    val perform = rememberAccount()
    val f = rememberForm("reset") { mapOf("email" to s.user?.email.orEmpty()) }
    Page(Scr.A03) {
        block {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Txt(t(R.string.reset_your_password), Wl.type.headlineL)
                Txt(t(R.string.reset_password_note), Wl.type.body, Wl.color.soft)
            }
        }
        answers(s)
        block {
            Panel(gap = 12.dp) {
                f.Email(R.string.registered_email)
                MainButton(
                    t(R.string.send_reset_link),
                    { perform(RESET, f["email"], "", "") },
                    enabled = s.there && f["email"].isNotBlank(),
                    busy = s.busy,
                )
            }
        }
        block { LinkText(t(R.string.return_to_sign_in), { go.back() }, Modifier.fillMaxWidth()) }
    }
}

private enum class Ask {
    NONE,
    PASSWORD,
    ADD_PASSWORD,
    GOOGLE,
    DELETE,
    PROFILE,
    CHOICES,
}

@Composable
private fun Account() {
    val go = LocalGo.current
    val desk = desk()
    val s = desk.state.now()
    val perform = rememberAccount()
    val google = canUseGoogle(s)
    var ask by rememberSaveable { mutableStateOf(Ask.NONE) }
    val u = s.user
    Page(Scr.A04, title = t(R.string.account_and_security)) {
        answers(s)
        if (u == null) {
            block {
                Panel {
                    Txt(t(R.string.guest_on_this_phone), Wl.type.title)
                    Txt(t(R.string.guest_note), Wl.type.body, Wl.color.soft)
                }
            }
            block { MainButton(t(R.string.sign_in), { go(Scr.A01) }, icon = Sym.AccountCircle, enabled = s.there) }
        } else {
            block {
                Panel(gap = 12.dp) {
                    Beside {
                        Column(Modifier.weight(1f)) {
                            Txt(u.email, Wl.type.title)
                            Txt(
                                listOfNotNull(
                                        if (u.google) "Google" else null,
                                        if (u.password) t(R.string.email_and_password) else null,
                                    )
                                    .joinToString(" · "),
                                Wl.type.body,
                                Wl.color.soft,
                            )
                        }
                        Tag(
                            t(if (u.verified) R.string.verified else R.string.c_not_verified),
                            if (u.verified) Tone.GOOD else Tone.WARN,
                        )
                    }
                    if (!u.verified) {
                        Txt(t(R.string.verify_first), Wl.type.body, Wl.color.soft)
                        ButtonPair(
                            {
                                MainButton(
                                    t(R.string.send_again),
                                    { perform(RESEND, "", "", "") },
                                    it,
                                    kind = Kind.OUTLINE,
                                    enabled = !s.busy,
                                )
                            },
                            { MainButton(t(R.string.i_opened_it), { perform(RELOAD, "", "", "") }, it, busy = s.busy) },
                        )
                    }
                }
            }
            block {
                Rows(
                    {
                        Line(
                            t(R.string.family_cloud_sync),
                            t(R.string.family_cloud_sync_note),
                            plainSub = true,
                            icon = Sym.CloudSync,
                            arrow = true,
                            onClick = { go(Scr.SY01) },
                        )
                    },
                    {
                        val linked = u.google
                        Line(
                            t(R.string.google_account),
                            t(
                                if (google || linked) R.string.google_account_note
                                else R.string.google_not_in_this_build
                            ),
                            plainSub = true,
                            icon = Sym.AccountCircle,
                            tag = if (linked) t(R.string.connected) else null,
                            tagTone = Tone.GOOD,
                            arrow = !linked && google,
                            onClick = if (!linked && google && u.password) ({ ask = Ask.GOOGLE }) else null,
                        )
                    },
                    {
                        Line(
                            t(if (u.password) R.string.change_password else R.string.add_a_password),
                            icon = Sym.Key,
                            arrow = true,
                            onClick =
                                if (u.password || google) ({ ask = if (u.password) Ask.PASSWORD else Ask.ADD_PASSWORD })
                                else null,
                        )
                    },
                    {
                        Line(
                            t(R.string.switch_family_account),
                            t(R.string.switch_family_account_note),
                            plainSub = true,
                            icon = Sym.SwapHoriz,
                            trailing = {
                                SmallButton(
                                    t(R.string.switch_),
                                    {
                                        perform(SWITCH, "", "", "")
                                        go.instead(Scr.A01)
                                    },
                                    kind = Kind.OUTLINE,
                                    enabled = !s.busy,
                                )
                            },
                        )
                    },
                )
            }
            block {
                MainButton(
                    t(R.string.sign_out),
                    { perform(SIGN_OUT, "", "", "") },
                    kind = Kind.OUTLINE,
                    enabled = !s.busy,
                )
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.name_on_this_phone),
                        icon = Sym.Badge,
                        arrow = true,
                        onClick = { ask = Ask.PROFILE },
                    )
                },
                if (s.google)
                    ({
                        Line(
                            t(R.string.announcements_and_diagnostics),
                            t(R.string.off_until_you_switch_it_on),
                            plainSub = true,
                            icon = Sym.NotificationsActive,
                            arrow = true,
                            onClick = { ask = Ask.CHOICES },
                        )
                    })
                else null,
            )
        }
        if (u != null)
            block {
                Panel(tone = Tone.BAD) {
                    Txt(t(R.string.delete_cloud_account), Wl.type.title, Wl.color.onBadBox)
                    Txt(t(R.string.delete_cloud_account_note), Wl.type.body, Wl.color.onBadBox)
                    SmallButton(
                        t(R.string.request_account_deletion),
                        { ask = Ask.DELETE },
                        kind = Kind.DANGER,
                        enabled = !s.busy,
                    )
                }
            }
    }
    val close = { ask = Ask.NONE }
    when (ask) {
        Ask.NONE -> Unit
        Ask.PROFILE -> Sheet(t(R.string.name_on_this_phone), close) { ProfilePanel() }
        Ask.CHOICES -> Sheet(t(R.string.announcements_and_diagnostics), close) { ServiceChoices() }
        else -> if (u != null) Confirm(ask, u, s, google, close) { a, p, n -> perform(a, "", p, n) }
    }
}

/** Changes to the account itself ask once more who is there. */
@Composable
private fun Confirm(
    ask: Ask,
    u: AccountIdentity,
    s: CloudState,
    google: Boolean,
    onClose: () -> Unit,
    perform: (AccountAction, String, String) -> Unit,
) {
    var now by remember { mutableStateOf("") }
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    var sure by remember { mutableStateOf(false) }
    val action =
        when (ask) {
            Ask.PASSWORD -> CHANGE
            Ask.ADD_PASSWORD -> LINK_PASSWORD
            Ask.GOOGLE -> LINK_GOOGLE
            else -> DELETE
        }
    val title =
        when (action) {
            CHANGE -> R.string.change_password
            LINK_PASSWORD -> R.string.add_a_password
            LINK_GOOGLE -> R.string.link_google_account
            else -> R.string.delete_cloud_account
        }
    val old = u.password && action != LINK_PASSWORD
    val new = action == CHANGE || action == LINK_PASSWORD
    Sheet(t(title), onClose) {
        Txt(u.email, Wl.type.body, Wl.color.soft)
        if (action == DELETE) {
            Note(t(R.string.delete_cloud_account_warning), Sym.Warning, Tone.WARN)
            CheckLine(t(R.string.i_understand_not_undone), sure, { sure = it }, strike = false, choice = true)
        }
        if (old) PasswordBox(t(R.string.current_password), now, { now = it }, last = !new)
        else if (google) Txt(t(R.string.confirm_with_google), Wl.type.body, Wl.color.soft)
        if (new) NewPassword(one, two, { one = it }, { two = it })
        MainButton(
            t(title),
            {
                val a = now
                val b = one
                now = ""
                one = ""
                two = ""
                perform(action, a, b)
                onClose()
            },
            kind = if (action == DELETE) Kind.DANGER else Kind.PRIMARY,
            enabled =
                !s.busy &&
                    (if (old) now.isNotEmpty() else google) &&
                    (!new || (one.length >= 8 && one == two)) &&
                    (action != DELETE || sure),
        )
    }
}
