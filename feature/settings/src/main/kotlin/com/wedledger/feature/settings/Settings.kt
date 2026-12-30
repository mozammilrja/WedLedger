package com.wedledger.feature.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.Prefs
import com.wedledger.core.data.ThemeChoice
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle

fun Screens.settings() {
    screen(Scr.S286) { Hub() }
    screen(Scr.S287) { Languages() }
    screen(Scr.S288) { Numbers() }
    screen(Scr.S289) { Look() }
    screen(Scr.S290) { Scope() }
    screen(Scr.S291) { Lock() }
    screen(Scr.S292) { Roles() }
    screen(Scr.S293) { Storage() }
    screen(Scr.S294) { Saving() }
    screen(Scr.S295) { Automatic() }
    screen(Scr.S296) { Restoring() }
    screen(Scr.S297) { Export() }
    screen(Scr.S298) { Channels() }
    screen(Scr.S299) { Help(it) }
    screen(Scr.S300) { About(it) }
    screen(Scr.X08) { Recovery() }
}

/** A day in words as long as it is near: today, yesterday, then the date. */
@Composable
internal fun whenWas(at: Long): String {
    if (at <= 0) return t(R.string.never)
    val d = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    val now = today()
    return if (d >= now) t(R.string.today) else if (d == now.minusDays(1)) t(R.string.yesterday) else day(d)
}

@Composable
private fun Hub() {
    val go = LocalGo.current
    val p = prefs()
    val b = books()
    val desk = backupDesk()
    desk.changed.now()
    val has = LocalUnlock.current.lock?.pin?.isSet == true
    val late = p.lastBackupAt == 0L || p.lastBackupAt < System.currentTimeMillis() - 14 * 86_400_000L
    Page(Scr.S286, bottom = { MainButton(t(R.string.back_up_now), { go(Scr.S294) }, icon = Sym.EnhancedEncryption) }) {
        block { Figure(t(R.string.app_privacy_and_offline_vault), "WedLedger", t(R.string.settings_hub_note)) }
        block(gap = 0) { LocalAccountEntry.current(AccountLocation.SETTINGS) }
        block(gap = 8) { SectionTitle(t(R.string.look_and_language)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.language_and_region),
                        value = if (LocalLang.current == Lang.HI) "हिन्दी" else "English",
                        icon = Sym.Translate,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S287) },
                    )
                },
                {
                    Line(
                        t(R.string.currency_and_numbers),
                        value = "₹ INR",
                        icon = Sym.CurrencyRupee,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S288) },
                    )
                },
                {
                    Line(
                        t(R.string.theme_and_display),
                        value = p.theme.label(),
                        icon = Sym.Palette,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S289) },
                    )
                },
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.people_and_privacy)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.wedding_side_and_privacy_mode),
                        b?.wedding?.mode?.label() ?: t(R.string.no_wedding_yet),
                        icon = Sym.VisibilityOff,
                        iconTone = Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S290) },
                    )
                },
                {
                    Line(
                        t(R.string.app_lock),
                        tag = t(if (has) R.string.on else R.string.off),
                        tagTone = if (has) Tone.GOOD else Tone.WARN,
                        icon = Sym.Fingerprint,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S291) },
                    )
                },
                {
                    Line(
                        t(R.string.family_and_roles),
                        value = b?.members?.count { !it.archived }?.toString(),
                        icon = Sym.AdminPanelSettings,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S292) },
                    )
                },
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.data_on_this_phone)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.backup_with_password),
                        t(R.string.last_backup, whenWas(p.lastBackupAt)),
                        icon = Sym.EnhancedEncryption,
                        iconTone = if (late) Tone.WARN else Tone.SOFT,
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S294) },
                    )
                },
                {
                    Line(
                        t(R.string.automatic_backup),
                        tag = t(desk.auto.every.label()),
                        tagTone =
                            if (desk.auto.problem) Tone.BAD
                            else if (desk.auto.every == com.wedledger.core.backup.AutoBackup.Every.OFF) Tone.SOFT
                            else Tone.GOOD,
                        icon = Sym.Schedule,
                        iconTone = Tone.SOFT,
                        onClick = { go(Scr.S295) },
                    )
                },
                {
                    Line(
                        t(R.string.restore_a_backup),
                        icon = Sym.SettingsBackupRestore,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S296) },
                    )
                },
                {
                    Line(
                        t(R.string.take_your_data_elsewhere),
                        icon = Sym.DriveFileMove,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S297) },
                    )
                },
                {
                    Line(
                        t(R.string.storage_and_deleting),
                        icon = Sym.Storage,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S293) },
                    )
                },
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.checks_)) }
        block {
            Rows(
                *listOf(
                        Triple(Scr.X01, R.string.first_steps, Sym.Checklist),
                        Triple(Scr.X03, R.string.permissions_and_input, Sym.Verified),
                        Triple(Scr.X05, R.string.doubles_and_limits, Sym.ContentCopy),
                        Triple(Scr.X06, R.string.shortages_and_dues, Sym.Inventory),
                        Triple(Scr.X08, R.string.data_and_recovery, Sym.VerifiedUser),
                        Triple(Scr.X02, R.string.speed_and_background, Sym.Schedule),
                    )
                    .map { (to, n, i) ->
                        @Composable { Line(t(n), icon = i, iconTone = Tone.SOFT, arrow = true, onClick = { go(to) }) }
                    }
                    .toTypedArray()
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.notifications),
                        icon = Sym.NotificationsActive,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S298) },
                    )
                },
                {
                    Line(
                        t(R.string.smart_scan_and_voice),
                        icon = Sym.DocumentScanner,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S338) },
                    )
                },
                {
                    Line(
                        t(R.string.help_and_guides),
                        icon = Sym.Help,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S299) },
                    )
                },
                {
                    Line(
                        t(R.string.about_and_legal),
                        icon = Sym.Info,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go(Scr.S300) },
                    )
                },
            )
        }
    }
}

@Composable
internal fun ThemeChoice.label() =
    t(
        when (this) {
            ThemeChoice.LIGHT -> R.string.light_mode
            ThemeChoice.DARK -> R.string.dark_mode
            ThemeChoice.SYSTEM -> R.string.like_the_phone
        }
    )

/** One of a few big choices, with what it means below it. */
@Composable
internal fun Choice(title: String, note: String?, on: Boolean, onClick: () -> Unit) =
    Line(
        title,
        note,
        modifier = Modifier.semantics { selected = on },
        plainSub = true,
        onClick = onClick,
        trailing = {
            Icon(
                if (on) Sym.CheckCircle else Sym.RadioButtonUnchecked,
                20.dp,
                if (on) Wl.color.good else Wl.color.outline,
                on,
            )
        },
    )

@Composable
private fun Languages() {
    val shell = LocalShell.current
    val now = LocalLang.current
    val zone = ZoneId.systemDefault()
    Page(Scr.S287) {
        block { Figure(t(R.string.primary_app_language), "English + हिन्दी", t(R.string.language_note)) }
        block {
            Rows(
                {
                    Choice("English", "Total budget · Scan bill", now == Lang.EN) {
                        if (now != Lang.EN) shell.switchLanguage()
                    }
                },
                {
                    Choice("हिन्दी", "कुल बजट · बिल स्कैन करें", now == Lang.HI) {
                        if (now != Lang.HI) shell.switchLanguage()
                    }
                },
            )
        }
        block {
            Rows(
                { Line(t(R.string.region_and_calendar), t(R.string.region_note), plainSub = true, value = "IN") },
                {
                    Line(
                        t(R.string.time_zone),
                        zone.getDisplayName(TextStyle.FULL, now.locale),
                        plainSub = true,
                        value = java.time.ZonedDateTime.now(zone).offset.id.let { if (it == "Z") "UTC" else "UTC$it" },
                    )
                },
                {
                    Line(
                        t(R.string.reading_bills),
                        t(R.string.reading_bills_note),
                        plainSub = true,
                        tag = t(R.string.ready),
                        tagTone = Tone.GOOD,
                    )
                },
            )
        }
        block { Note(t(R.string.two_names_note), Sym.Translate) }
    }
}

@Composable
private fun Numbers() {
    val go = LocalGo.current
    val m = model()
    val p = prefs()
    val paise = "show.paise" in p.flags
    val rates = papers()?.settings("rate:")?.size ?: 0
    Page(Scr.S288) {
        block { Figure(t(R.string.indian_numbering_system), rs(1_234_567.rupees), t(R.string.numbers_note)) }
        block {
            Rows(
                { Line(t(R.string.base_ledger_currency), value = "INR (₹)", tag = t(R.string.fixed)) },
                {
                    Line(
                        t(R.string.digit_grouping),
                        t(R.string.digit_grouping_note),
                        plainSub = true,
                        value = "12,34,567",
                    )
                },
                {
                    SwitchLine(
                        t(R.string.always_show_paise),
                        paise,
                        { on -> m.choose { it.flag("show.paise", on) } },
                        t(if (paise) R.string.paise_always_note else R.string.paise_note),
                    )
                },
            )
        }
        block {
            Rows(
                { Line(t(R.string.weights_and_measures), t(R.string.weights_note), plainSub = true) },
                {
                    Line(
                        t(R.string.other_currencies),
                        t(R.string.other_currencies_note),
                        plainSub = true,
                        value = if (rates > 0) rates.toString() else null,
                        arrow = true,
                        onClick = { go(Scr.S073) },
                    )
                },
            )
        }
        block { Note(t(R.string.exact_sums_note), Sym.Verified) }
    }
}

internal fun Prefs.flag(k: String, on: Boolean) = copy(flags = if (on) flags + k else flags - k)

@Composable
private fun Look() {
    val m = model()
    val p = prefs()
    val dark = Wl.color.dark
    val a = LocalActions.current
    Page(Scr.S289) {
        block { Figure(t(R.string.look_name), p.theme.label(), t(R.string.theme_note)) }
        block {
            val tile: @Composable (ThemeChoice, Modifier) -> Unit = { x, mod ->
                val look = if (x == ThemeChoice.SYSTEM) dark else x == ThemeChoice.DARK
                WedLedgerTheme(look, LocalLang.current) {
                    Panel(
                        mod.semantics {
                            this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = p.theme == x
                        },
                        { m.choose { it.copy(theme = x) } },
                        p.theme == x,
                        padding = PaddingValues(12.dp),
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .background(Wl.color.surface, Radius.small)
                                .padding(8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Meter(0.6f to Tone.DARK, 0.2f to Tone.ACCENT)
                                Txt("₹1,250", Wl.type.mono)
                            }
                        }
                        Txt(x.label(), Wl.type.labelL)
                    }
                }
            }
            if (largeLetters())
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChoice.entries.forEach { tile(it, Modifier.fillMaxWidth()) }
                }
            else
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    ThemeChoice.entries.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                }
        }
        block {
            Rows(
                {
                    SwitchLine(
                        t(R.string.hide_amounts_now),
                        p.hideAmounts,
                        { on -> m.choose { it.copy(hideAmounts = on) } },
                        t(R.string.hide_amounts_note),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.hide_amounts_on_app_switcher),
                        p.blockScreenshots,
                        { on -> m.choose { it.copy(blockScreenshots = on) } },
                        t(R.string.app_switcher_note),
                    )
                },
            )
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.even_figures),
                        t(R.string.even_figures_note),
                        plainSub = true,
                        tag = t(R.string.always),
                        tagTone = Tone.GOOD,
                    )
                },
                {
                    Line(
                        t(R.string.size_of_letters),
                        t(R.string.size_of_letters_note),
                        plainSub = true,
                        arrow = true,
                        onClick = { a.system(Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)) },
                    )
                },
            )
        }
    }
}

/** Who keeps these books. The other family's figures are never asked for, and nothing is split or moved by itself. */
@Composable
private fun Scope() {
    val go = LocalGo.current
    val m = model()
    val b = books() ?: return Loading(Scr.S290)
    val w = b.wedding
    var ask by rememberSaveable { mutableStateOf(false) }
    val sides = b.expenses.groupingBy { it.side }.eachCount()
    Page(
        Scr.S290,
        bottom = {
            MainButton(t(R.string.change_who_manages), { ask = true }, icon = Sym.SwapHoriz, kind = Kind.OUTLINE)
        },
    ) {
        block { Figure(t(R.string.active_management_scope), w.mode.label(), w.mode.note()) }
        block { ClosedNote() }
        block { m.Refusal() }
        block {
            Rows(
                {
                    Line(
                        t(R.string.other_familys_books),
                        t(if (w.mode == Mode.BOTH) R.string.both_books_note else R.string.other_books_note),
                        plainSub = true,
                        tag = t(R.string.never_asked),
                        tagTone = Tone.GOOD,
                    )
                },
                {
                    Line(
                        t(R.string.splitting_shared_expenses),
                        t(R.string.never_split_by_itself_note),
                        plainSub = true,
                        tag = t(R.string.only_by_you),
                        tagTone = Tone.GOOD,
                    )
                },
                if (w.mode == Mode.BOTH)
                    ({ Line(t(R.string.family_settlement), arrow = true, onClick = { go(Scr.S235) }) })
                else null,
            )
        }
        if (sides.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.expenses_by_side)) }
            block {
                Rows(*sides.map { (s, n) -> @Composable { Line(s.label(), value = n.toString()) } }.toTypedArray())
            }
        }
        block { Note(t(R.string.mode_change_note), Sym.Info) }
    }
    if (ask) ModeSheet(w, m) { ask = false }
}

@Composable
internal fun Tile(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(
        modifier
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .clip(Radius.tile)
            .background(if (on) Wl.color.inverse else Wl.color.card)
            .then(if (on) Modifier else Modifier.border(1.dp, Wl.color.hairline, Radius.tile))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }
            .padding(8.dp),
        Alignment.Center,
    ) {
        Txt(text, Wl.type.label, if (on) Wl.color.onInverse else Wl.color.text, align = TextAlign.Center)
    }

@Composable
private fun Lock() {
    val go = LocalGo.current
    val m = model()
    val p = prefs()
    val unlock = LocalUnlock.current
    val lock = unlock.lock
    var turn by remember { mutableIntStateOf(0) }
    val has = remember(turn) { lock?.pin?.isSet == true }
    var ask by rememberSaveable { mutableStateOf("") }
    val a = LocalActions.current
    val title = t(R.string.unlock_wedledger)
    val cancel = t(R.string.cancel)
    val finger = has && p.biometric && unlock.hasBiometrics
    Page(
        Scr.S291,
        bottom = {
            if (has) MainButton(t(R.string.lock_now), { lock?.lockNow() }, icon = Sym.Lock, kind = Kind.DARK)
            else MainButton(t(R.string.set_a_pin), { go(Scr.S013) }, icon = Sym.Lock)
        },
    ) {
        block {
            Figure(
                t(R.string.device_level_protection),
                t(if (finger) R.string.fingerprint_and_pin else if (has) R.string.pin_on else R.string.no_lock),
                t(R.string.lock_note),
                tone = if (has) Tone.PLAIN else Tone.WARN,
            )
        }
        if (has)
            block {
                Rows(
                    {
                        Line(
                            t(R.string.change_pin),
                            icon = Sym.Pin,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = { ask = "change" },
                        )
                    },
                    {
                        SwitchLine(
                            t(R.string.fingerprint_or_face),
                            finger,
                            { on ->
                                if (on) unlock.biometric(title, cancel) { m.choose { it.copy(biometric = true) } }
                                else m.choose { it.copy(biometric = false) }
                            },
                            if (unlock.hasBiometrics) null else t(R.string.no_fingerprint_note),
                            enabled = unlock.hasBiometrics,
                        )
                    },
                    {
                        Line(
                            t(R.string.remove_pin),
                            icon = Sym.LockOpen,
                            iconTone = Tone.SOFT,
                            onClick = { ask = "remove" },
                        )
                    },
                )
            }
        if (has) {
            block(gap = 8) { SectionTitle(t(R.string.lock_again_after)) }
            block {
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    for ((ms, n) in
                        listOf(0L to R.string.immediate, 60_000L to R.string.n1_min, 300_000L to R.string.n5_min)) Tile(
                        t(n),
                        p.lockAfterMs == ms,
                        Modifier.weight(1f),
                    ) {
                        m.choose { it.copy(lockAfterMs = ms) }
                    }
                }
            }
        }
        block {
            Rows(
                {
                    SwitchLine(
                        t(R.string.hide_amounts_on_app_switcher),
                        p.blockScreenshots,
                        { on -> m.choose { it.copy(blockScreenshots = on) } },
                        t(R.string.app_switcher_note),
                    )
                },
                {
                    Line(
                        t(R.string.private_papers_and_mahr),
                        t(if (unlock.hasScreenLock) R.string.private_asks_note else R.string.private_no_screen_lock),
                        plainSub = true,
                        tag = t(if (unlock.hasScreenLock) R.string.always else R.string.off),
                        tagTone = if (unlock.hasScreenLock) Tone.GOOD else Tone.WARN,
                    )
                },
                {
                    Line(
                        t(R.string.records_and_papers),
                        t(R.string.records_encrypted_note),
                        plainSub = true,
                        tag = t(R.string.encrypted),
                        tagTone = Tone.GOOD,
                    )
                },
            )
        }
        if (!unlock.hasScreenLock)
            block {
                Note(
                    t(R.string.phone_without_lock_note),
                    Sym.Warning,
                    Tone.WARN,
                    action = {
                        SmallButton(
                            t(R.string.open),
                            { a.system(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)) },
                        )
                    },
                )
            }
    }
    if (ask.isNotEmpty() && lock != null)
        PinSheet(t(if (ask == "change") R.string.change_pin else R.string.remove_pin), lock, { ask = "" }) {
            if (ask == "change") go(Scr.S013)
            else {
                lock.pin.remove()
                m.choose { it.copy(biometric = false) }
                turn++
            }
        }
}

/**
 * What each person looks after. There are no accounts: whoever unlocks this phone sees everything, and the page says
 * so.
 */
@Composable
private fun Roles() {
    val m = model()
    val b = books() ?: return Loading(Scr.S292)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val all = b.members.filter { !it.archived }
    Page(Scr.S292, bottom = { MainButton(t(R.string.add_person), { open = newId() }, icon = Sym.PersonAdd) }) {
        block { Figure(t(R.string.role_based_access_control), t(R.string.people_n, all.size), t(R.string.roles_note)) }
        block { ClosedNote() }
        for (r in MemberRole.entries) {
            val l = all.filter { it.role == r }
            block(gap = 8) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionTitle(r.label() + if (l.isEmpty()) "" else " · ${l.size}")
                    Txt(r.meaning(), Wl.type.label, Wl.color.soft)
                }
            }
            if (l.isEmpty()) block { Rows({ Line(t(R.string.nobody_yet), soft = true) }) }
            else
                rows(l, { it.id }) { x ->
                    Line(
                        x.name,
                        listOf(x.relation, if (b.wedding.mode == Mode.BOTH) x.side.label() else "")
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        plainSub = true,
                        arrow = true,
                        onClick = { open = x.id },
                    )
                }
        }
        block { m.Refusal() }
    }
    open?.let { MemberSheet(b, it, m) { open = null } }
}

/** The kinds of reminders as Android sees them. The volume of each is Android's to keep, so changing it leads there. */
@Composable
private fun Channels() {
    val go = LocalGo.current
    val m = model()
    val p = prefs()
    val bell = LocalNotifications.current
    var turn by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        turn++
        onPauseOrDispose {}
    }
    val on = remember(turn) { bell.allowed() }
    val l = remember(turn) { bell.channels() }
    Page(
        Scr.S298,
        bottom = {
            MainButton(
                t(if (on) R.string.what_is_reminded else R.string.allow_notifications),
                { if (on) go(Scr.S269) else bell.settings() },
                icon = Sym.NotificationsActive,
                kind = if (on) Kind.OUTLINE else Kind.PRIMARY,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.android_notification_channels),
                if (on) t(R.string.active_n, l.count { it.level > 0 }) else t(R.string.off),
                t(R.string.channels_note),
                tone = if (on) Tone.PLAIN else Tone.WARN,
            )
        }
        if (!on) block { Note(t(R.string.notifications_denied_note), Sym.NotificationsOff, Tone.WARN) }
        if (l.isNotEmpty())
            rows(l, { it.id }) { c ->
                Line(
                    t(c.name),
                    tag =
                        t(
                            when {
                                c.level == 0 -> R.string.off
                                c.level <= 2 -> R.string.silent
                                c.level == 3 -> R.string.normal
                                else -> R.string.loud
                            }
                        ),
                    tagTone = if (c.level == 0) Tone.SOFT else Tone.GOOD,
                    onClick = { bell.channel(c.id) },
                )
            }
        block {
            Rows({
                SwitchLine(
                    t(R.string.quiet_at_night),
                    p.quietAtNight,
                    { x ->
                        m.choose { it.copy(quietAtNight = x) }
                        bell.refresh()
                    },
                    t(R.string.quiet_note),
                )
            })
        }
        block { Note(t(R.string.lock_screen_note), Sym.ShieldLock) }
    }
}
