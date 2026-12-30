package com.wedledger.feature.start

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.wedledger.core.common.Issue
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.data.Catalogue
import com.wedledger.core.data.ThemeChoice
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.security.PinLock
import com.wedledger.core.ui.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun Screens.start() {
    screen(Scr.S001) { Splash() }
    screen(Scr.S002) { Introduction() }
    screen(Scr.S003) { Precision() }
    screen(Scr.S004) { Privacy() }
    screen(Scr.S005) { Language() }
    screen(Scr.S006) { Appearance() }
    screen(Scr.S007) { Welcome() }
    screen(Scr.S008) { OfflineSetup() }
    screen(Scr.S009) { CameraPermission() }
    screen(Scr.S010) { MicrophonePermission() }
    screen(Scr.S011) { NotificationPermission() }
    screen(Scr.S012) { FileAccess() }
    screen(Scr.S013) { PinSetup() }
    screen(Scr.S014) { a -> PinConfirm(a.orEmpty()) }
    screen(Scr.S015) { Biometric() }
    screen(Scr.S016) { Security() }
    screen(Scr.S017) { FirstWedding() }
    screen(Scr.S018) { Dates() }
    screen(Scr.S019) { Budget() }
    screen(Scr.S020) { Ready() }
}

@Composable
private fun Mark(size: Int = 56) = BrandEmblem(size.dp, Modifier.semantics { contentDescription = "WedLedger" })

@Composable
private fun Splash() {
    val go = LocalGo.current
    val shell = LocalShell.current
    val cloud = LocalCloudPages.current
    Column(
        Modifier.fillMaxSize()
            .background(Wl.color.surface)
            .safeDrawingPadding()
            .semantics {
                paneTitle = Scr.S001.title
                testTagsAsResourceId = true
                testTag = "screen-${Scr.S001.id}"
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            StatusPill(t(R.string.private_and_offline_ready), Modifier.weight(1f, false))
            HeaderButtons()
        }
        Spacer(Modifier.weight(1f))
        BrandEmblem(128.dp, Modifier.semantics { contentDescription = "WedLedger" })
        Column(Modifier.widthIn(max = 320.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Txt("WedLedger", Wl.type.displayM)
            Txt("Every Celebration. Every Expense.", Wl.type.titleL, Wl.color.primary, align = TextAlign.Center)
            Txt("हर समारोह, हर खर्च का हिसाब।", Wl.type.body, Wl.color.soft, align = TextAlign.Center)
        }
        Panel(padding = PaddingValues(12.dp)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                Promise(t(R.string.all_traditions), t(R.string.ten_and_your_own))
                Box(Modifier.width(1.dp).fillMaxHeight().background(Wl.color.hairline))
                Promise(t(R.string.family_ledgers), t(R.string.both_sides_and_gifts))
            }
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            MainButton(t(R.string.begin_your_wedding_ledger), { go(Scr.S002) })
            LinkText(
                t(if (cloud) R.string.already_have_ledger_sign_in else R.string.already_have_ledger_restore),
                { go(if (cloud) Scr.A01 else Scr.S296) },
            )
        }
    }
}

@Composable
private fun RowScope.Promise(title: String, note: String) =
    Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(title, Wl.type.labelM, align = TextAlign.Center)
        Txt(note, Wl.type.label, Wl.color.soft, align = TextAlign.Center)
    }

/** The bar on top of the three introduction pages. */
@Composable
private fun Steps(n: Int, of: Int) =
    Row(Modifier.fillMaxWidth().semantics { contentDescription = "$n / $of" }, Arrangement.spacedBy(4.dp)) {
        repeat(of) {
            Box(
                Modifier.weight(1f)
                    .height(4.dp)
                    .background(if (it < n) Wl.color.primary else Wl.color.tone, Radius.pill)
            )
        }
    }

@Composable
private fun Introduction() {
    val go = LocalGo.current
    Page(
        Scr.S002,
        state = "1/3",
        bottom = {
            MainButton(t(R.string.next_financial_clarity), { go(Scr.S003) })
            MainButton(t(R.string.skip_introduction), { go(Scr.S005) }, kind = Kind.OUTLINE)
        },
    ) {
        block { Steps(1, 3) }
        block {
            Illustration(
                com.wedledger.core.designsystem.R.drawable.celebration,
                Modifier.fillMaxWidth().height(144.dp).clip(Radius.card).border(1.dp, Wl.color.hairline, Radius.card),
            )
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Overline(t(R.string.every_celebration_every_tradition))
                Heading(
                    t(R.string.every_celebration_accounted_for),
                    note = t(R.string.designed_for_all_traditions_muslim_hindu_buddhist),
                )
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.n1_capture_receipts_effortlessly),
                        t(R.string.photograph_bills_receipts_or_upi_screenshots),
                        icon = Sym.DocumentScanner,
                        iconTone = Tone.BAD,
                        plainSub = true,
                    )
                },
                {
                    Line(
                        t(R.string.n2_bilingual_smart_reading),
                        t(R.string.offline_english_and_hindi_ocr_extracts_line_items),
                        icon = Sym.Psychology,
                        iconTone = Tone.GOOD,
                        plainSub = true,
                    )
                },
                {
                    Line(
                        t(R.string.n3_reconcile_with_confidence),
                        t(R.string.detect_duplicates_and_separate_gifts_and_mahr_cleanly),
                        icon = Sym.FactCheck,
                        iconTone = Tone.BAD,
                        plainSub = true,
                    )
                },
            )
        }
    }
}

@Composable
private fun Precision() {
    val go = LocalGo.current
    Page(Scr.S003, state = "2/3", bottom = { MainButton(t(R.string.next_offline_privacy), { go(Scr.S004) }) }) {
        block { Steps(2, 3) }
        block { Heading(t(R.string.zero_double_counting), note = t(R.string.every_rupee_is_classified_cleanly)) }
        block {
            Rows(
                { Line(t(R.string.quotations_and_commitments), tag = t(R.string.separate)) },
                { Line(t(R.string.refundable_deposits), tag = t(R.string.recoverable), tagTone = Tone.INFO) },
                { Line(t(R.string.voluntary_gifts_and_donations), tag = t(R.string.independent), tagTone = Tone.GOOD) },
                { Line(t(R.string.private_obligations_mahr), tag = t(R.string.private_ledger), tagTone = Tone.BAD) },
            )
        }
    }
}

@Composable
private fun Privacy() {
    val go = LocalGo.current
    Page(Scr.S004, state = "3/3", bottom = { MainButton(t(R.string.choose_language), { go(Scr.S005) }) }) {
        block { Steps(3, 3) }
        block {
            Heading(
                t(R.string.private_and_offline_by_default),
                note = t(R.string.no_account_creation_no_mandatory_internet),
            )
        }
        block {
            Panel(gap = 16.dp) {
                Point(Sym.ShieldLock, t(R.string.on_device_encrypted_storage), t(R.string.on_device_encrypted_note))
                Point(Sym.CloudOff, t(R.string.backup_only_when_you_want), t(R.string.backup_only_when_you_want_note))
            }
        }
    }
}

@Composable
private fun Point(icon: String, title: String, note: String) =
    Beside(gap = 12.dp, align = Alignment.Top) {
        Icon(icon, 20.dp, Wl.color.primary)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Txt(title, Wl.type.title)
            Txt(note, Wl.type.body, Wl.color.soft)
        }
    }

@Composable
private fun Language() {
    val go = LocalGo.current
    val shell = LocalShell.current
    val now = LocalLang.current
    Page(Scr.S005, state = null, bottom = { MainButton(t(R.string.continue_to_theme), { go(Scr.S006) }) }) {
        block { Heading("Select language · भाषा चुनें", note = t(R.string.switch_anytime)) }
        block(gap = 8) {
            Pickable("English", "Total budget · Scan bill · Review and confirm", now == Lang.EN) {
                if (now != Lang.EN) shell.switchLanguage()
            }
        }
        block {
            Pickable("हिन्दी (Hindi)", "कुल बजट · बिल स्कैन करें · जाँचें और पुष्टि करें", now == Lang.HI) {
                if (now != Lang.HI) shell.switchLanguage()
            }
        }
    }
}

@Composable
private fun Pickable(title: String, note: String, on: Boolean, onClick: () -> Unit) =
    Panel(Modifier.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }, onClick, on) {
        Beside(gap = 0.dp) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Txt(title, Wl.type.titleL)
                Txt(note, Wl.type.body, Wl.color.soft)
            }
            Icon(
                if (on) Sym.CheckCircle else Sym.RadioButtonUnchecked,
                22.dp,
                if (on) Wl.color.primary else Wl.color.outline,
            )
        }
    }

@Composable
private fun Appearance() {
    val go = LocalGo.current
    val m = model()
    val dark = Wl.color.dark
    Page(Scr.S006, state = null, bottom = { MainButton(t(R.string._continue), { go(Scr.S007) }) }) {
        block { Heading(t(R.string.choose_appearance), note = t(R.string.appearance_note)) }
        block {
            val tile: @Composable (Boolean, Modifier) -> Unit = { d, mod ->
                WedLedgerTheme(d, LocalLang.current) {
                    Panel(
                        mod.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = d == dark },
                        { m.choose { it.copy(theme = if (d) ThemeChoice.DARK else ThemeChoice.LIGHT) } },
                        d == dark,
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 72.dp)
                                .background(Wl.color.surface, Radius.field)
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Meter(0.6f to Tone.DARK, 0.2f to Tone.ACCENT)
                                Txt("₹12,34,567", Wl.type.mono)
                            }
                        }
                        Txt(t(if (d) R.string.dark_mode else R.string.light_mode), Wl.type.title)
                    }
                }
            }
            if (largeLetters())
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tile(false, Modifier.fillMaxWidth())
                    tile(true, Modifier.fillMaxWidth())
                }
            else
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                    tile(false, Modifier.weight(1f).fillMaxHeight())
                    tile(true, Modifier.weight(1f).fillMaxHeight())
                }
        }
        block {
            MainButton(
                t(R.string.follow_the_phone),
                { m.choose { it.copy(theme = ThemeChoice.SYSTEM) } },
                kind = if (prefs().theme == ThemeChoice.SYSTEM) Kind.DARK else Kind.OUTLINE,
            )
        }
    }
}

@Composable
private fun Welcome() {
    val go = LocalGo.current
    Page(Scr.S007, state = null, bottom = { MainButton(t(R.string.set_up_offline_mode), { go(Scr.S008) }) }) {
        block {
            Heading(
                t(R.string.welcome_to_wedledger),
                note = t(R.string.next_well_initialize_your_offline_ledger_permissions_and),
            )
        }
        block(gap = 0) { LocalAccountEntry.current(AccountLocation.WELCOME) }
        block {
            Rows(
                { Line(t(R.string.language), value = if (LocalLang.current == Lang.HI) "हिन्दी" else "English") },
                { Line(t(R.string.account_required), value = t(R.string.no), valueTone = Tone.GOOD) },
                { Line(t(R.string.smart_scan_ocr), tag = t(R.string.en_hi_bundled)) },
            )
        }
    }
}

@Composable
private fun OfflineSetup() {
    val go = LocalGo.current
    Page(Scr.S008, state = null, bottom = { MainButton(t(R.string.continue_to_permissions), { go(Scr.S009) }) }) {
        block { Heading(t(R.string.offline_mode_setup), note = t(R.string.offline_mode_note)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.encrypted_ledger),
                        t(R.string.encrypted_with_android_keystore),
                        tag = t(R.string.ready),
                        tagTone = Tone.GOOD,
                        plainSub = true,
                    )
                },
                {
                    Line(
                        t(R.string.bundled_offline_ocr),
                        t(R.string.english_devanagari_hindi),
                        tag = t(R.string.ready),
                        tagTone = Tone.GOOD,
                        plainSub = true,
                    )
                },
                {
                    Line(
                        t(R.string.internet_connection),
                        t(R.string.never_used),
                        tag = t(R.string.not_needed),
                        plainSub = true,
                    )
                },
            )
        }
    }
}

/**
 * A page that explains one permission before Android asks for it. Refusing is fine: everything works without it, only
 * more slowly.
 */
@Composable
private fun PermissionPage(
    scr: Scr,
    icon: String,
    title: String,
    note: String,
    permission: String?,
    yes: String,
    next: Scr,
    more: (@Composable () -> Unit)? = null,
) {
    val go = LocalGo.current
    val c = LocalContext.current
    val given =
        permission == null || ContextCompat.checkSelfPermission(c, permission) == PackageManager.PERMISSION_GRANTED
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { go(next) }
    Page(
        scr,
        state = null,
        center = more == null,
        bottom = {
            MainButton(yes, { if (given) go(next) else ask.launch(permission!!) })
            if (!given) MainButton(t(R.string.skip_for_now), { go(next) }, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(96.dp)
                        .clip(Radius.card)
                        .background(Wl.color.card)
                        .border(1.dp, Wl.color.hairline, Radius.card),
                    Alignment.Center,
                ) {
                    Icon(icon, 40.dp, Wl.color.primary)
                }
                Txt(title, Wl.type.displayM, align = TextAlign.Center)
                Txt(note, Wl.type.body, Wl.color.soft, align = TextAlign.Center)
            }
        }
        if (more != null) block { more() }
    }
}

@Composable
private fun CameraPermission() =
    PermissionPage(
        Scr.S009,
        Sym.PhotoCamera,
        t(R.string.camera_access_for_smart_scan),
        t(R.string.camera_note),
        Manifest.permission.CAMERA,
        t(R.string.allow_camera_access),
        Scr.S010,
    )

@Composable
private fun MicrophonePermission() =
    PermissionPage(
        Scr.S010,
        Sym.Mic,
        t(R.string.microphone_for_voice_entry),
        t(R.string.microphone_note),
        Manifest.permission.RECORD_AUDIO,
        t(R.string.allow_microphone_access),
        Scr.S011,
    )

@Composable
private fun NotificationPermission() {
    val m = model()
    val p = prefs()
    PermissionPage(
        Scr.S011,
        Sym.NotificationsActive,
        t(R.string.local_payment_and_ceremony_reminders),
        t(R.string.receive_on_device_alerts_for_vendor_due_dates),
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null,
        t(R.string.enable_local_reminders),
        Scr.S012,
    ) {
        Rows(
            {
                SwitchLine(
                    t(R.string.vendor_due_reminders),
                    p.remindDues,
                    { on -> m.choose { it.copy(remindDues = on) } },
                    t(R.string.n48_hours_before_installment_dates),
                    Sym.Payments,
                )
            },
            {
                SwitchLine(
                    t(R.string.ceremony_schedule_alerts),
                    p.remindTasks,
                    { on -> m.choose { it.copy(remindTasks = on) } },
                    t(R.string.morning_briefing_and_task_deadlines),
                    Sym.Event,
                )
            },
        )
    }
}

@Composable
private fun FileAccess() =
    PermissionPage(
        Scr.S012,
        Sym.FolderOpen,
        t(R.string.scoped_file_and_receipt_storage),
        t(R.string.wedledger_only_reads_files_you_explicitly_pick_like_pdf),
        null,
        t(R.string.continue_to_pin_security),
        Scr.S013,
    ) {
        Rows(
            {
                Line(
                    t(R.string.pdf_and_image_import),
                    t(R.string.attach_bills_nikahnama_or_vendor_contracts),
                    icon = Sym.CheckCircle,
                    iconTone = Tone.GOOD,
                    plainSub = true,
                )
            },
            {
                Line(
                    t(R.string.no_background_gallery_scan),
                    t(R.string.photo_picker_keeps_personal_photos_private),
                    icon = Sym.ShieldLock,
                    iconTone = Tone.GOOD,
                    plainSub = true,
                )
            },
        )
    }

@Composable
private fun PinPage(
    scr: Scr,
    step: String,
    title: String,
    note: String,
    pin: String,
    onPin: (String) -> Unit,
    message: String?,
    good: Boolean,
    bottom: @Composable ColumnScope.() -> Unit,
) =
    Frame(scr, back = LocalGo.current::back, bottom = bottom) { m ->
        // With large letters the page scrolls, so every key keeps its size.
        val large = largeLetters()
        Column(
            m.fillMaxWidth()
                .then(if (large) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Heading(title, step, note)
            Column(
                if (large) Modifier.padding(vertical = 16.dp) else Modifier.weight(1f),
                Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                PinDots(pin.length)
                if (message != null)
                    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                        if (good) Tag(message, Tone.GOOD)
                        else Txt(message, Wl.type.body, Wl.color.bad, align = TextAlign.Center)
                    }
            }
            PinPad(pin.length, { if (pin.length < 4) onPin(pin + it) }, { onPin("") }, { onPin(pin.dropLast(1)) })
            Spacer(Modifier.height(16.dp))
        }
    }

@Composable
private fun PinSetup() {
    val go = LocalGo.current
    var pin by remember { mutableStateOf("") }
    val weak = pin.length == 4 && !PinLock.isAcceptable(pin)
    PinPage(
        Scr.S013,
        t(R.string.step_1_of_2_vault_lock),
        t(R.string.create_a_4_digit_ledger_pin),
        t(R.string.protects_wedding_budgets_vendor_dues_and_private_family),
        pin,
        { pin = it },
        if (weak) t(R.string.err_pin_weak) else null,
        false,
    ) {
        MainButton(
            t(R.string._continue),
            {
                val p = pin
                pin = ""
                go(Scr.S014, p.reversed())
            },
            enabled = pin.length == 4 && !weak,
        )
        LinkText(t(R.string.without_a_pin), { go(Scr.S016) }, Modifier.fillMaxWidth(), Tone.SOFT)
    }
}

/**
 * [first] is the PIN from the page before, turned round so it doesn't stand in the navigation state as typed. It is
 * gone when this page closes.
 */
@Composable
private fun PinConfirm(first: String) {
    val go = LocalGo.current
    val lock = LocalUnlock.current.lock
    val unlock = LocalUnlock.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val same = pin == first.reversed()
    val full = pin.length == 4
    PinPage(
        Scr.S014,
        t(R.string.step_2_of_2_verify),
        t(R.string.confirm_your_4_digit_pin),
        t(R.string.confirm_pin_note),
        pin,
        { pin = it },
        if (!full) null else t(if (same) R.string.pin_matched else R.string.err_pin_mismatch),
        same,
    ) {
        MainButton(
            t(R.string.save_and_continue),
            {
                busy = true
                scope.launch(Dispatchers.Main) {
                    withContext(Dispatchers.Default) { lock?.pin?.set(pin) }
                    busy = false
                    go.instead(if (unlock.hasBiometrics) Scr.S015 else Scr.S016)
                }
            },
            enabled = full && same,
            busy = busy,
        )
    }
}

@Composable
private fun Biometric() {
    val go = LocalGo.current
    val m = model()
    val unlock = LocalUnlock.current
    val title = t(R.string.unlock_wedledger)
    val cancel = t(R.string.cancel)
    Page(
        Scr.S015,
        state = null,
        center = true,
        bottom = {
            MainButton(
                t(R.string.enable_biometric_unlock),
                {
                    unlock.biometric(title, cancel) {
                        m.choose { it.copy(biometric = true) }
                        go(Scr.S016)
                    }
                },
                enabled = unlock.hasBiometrics,
            )
            MainButton(
                t(R.string.use_pin_only),
                {
                    m.choose { it.copy(biometric = false) }
                    go(Scr.S016)
                },
                kind = Kind.OUTLINE,
            )
        },
    ) {
        block {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                Icon(Sym.Fingerprint, 72.dp, Wl.color.primary)
                Txt(t(R.string.unlock_with_fingerprint_or_face), Wl.type.displayM, align = TextAlign.Center)
                Txt(t(R.string.biometric_note), Wl.type.body, Wl.color.soft, align = TextAlign.Center)
            }
        }
        block {
            Rows({
                Line(
                    t(R.string.hardware_keystore_backed),
                    t(R.string.biometric_data_never_leaves_android_os),
                    icon = Sym.VerifiedUser,
                    iconTone = Tone.GOOD,
                    tag = t(if (unlock.hasBiometrics) R.string.ready else R.string.not_set_up),
                    tagTone = if (unlock.hasBiometrics) Tone.GOOD else Tone.WARN,
                    plainSub = true,
                )
            })
        }
    }
}

@Composable
private fun Security() {
    val go = LocalGo.current
    val m = model()
    val p = prefs()
    val has = weddings().orEmpty().isNotEmpty()
    Page(
        Scr.S016,
        state = null,
        bottom = {
            MainButton(
                t(if (has) R.string.done else R.string.create_your_first_wedding),
                { if (has) go.backTo(Scr.S291) else go(Scr.S017) },
            )
        },
    ) {
        block {
            Heading(
                t(R.string.security_preferences),
                t(R.string.vault_controls),
                t(R.string.fine_tune_auto_lock_timing_and_screen_privacy_for),
            )
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps(t(R.string.auto_lock_timeout))
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    for ((ms, name) in
                        listOf(0L to R.string.immediate, 60_000L to R.string.n1_min, 300_000L to R.string.n5_min)) Tile(
                        t(name),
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
                        t(R.string.block_screenshots_and_recents_preview),
                        p.blockScreenshots,
                        { on -> m.choose { it.copy(blockScreenshots = on) } },
                        t(R.string.hides_financial_totals_in_android_app_switcher),
                    )
                },
                {
                    SwitchLine(
                        t(R.string.encrypted_local_backup_reminders),
                        "reminders.no-backup" !in p.flags,
                        { on ->
                            m.choose {
                                it.copy(
                                    flags =
                                        if (on) it.flags - "reminders.no-backup" else it.flags + "reminders.no-backup"
                                )
                            }
                        },
                        t(R.string.weekly_backup_prompt),
                    )
                },
            )
        }
    }
}

/** A choice as a small tile: red when chosen. */
@Composable
internal fun Tile(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(
        modifier
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .clip(Radius.tile)
            .background(if (on) Wl.color.primary else Wl.color.card)
            .then(if (on) Modifier else Modifier.border(1.dp, Wl.color.hairline, Radius.tile))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }
            .padding(8.dp),
        Alignment.Center,
    ) {
        Txt(text, Wl.type.label, if (on) Wl.color.onPrimary else Wl.color.text, align = TextAlign.Center)
    }

@Composable
private fun FirstWedding() {
    val go = LocalGo.current
    val d = LocalWeddingDraft.current
    LaunchedEffect(Unit) {
        if (d["id"].isBlank()) {
            d["id"] = newId()
            d["mode"] = Mode.BOTH.name
        }
    }
    val n = (weddings()?.size ?: 0) + 1
    Page(
        Scr.S017,
        state = null,
        bottom = {
            MainButton(
                t(R.string.set_wedding_dates),
                {
                    if (d["one"].isBlank() && d["two"].isBlank()) d.issues = listOf(Issue(Problem.REQUIRED, "one"))
                    else go(Scr.S018)
                },
            )
        },
    ) {
        block {
            Heading(
                t(if (n == 1) R.string.create_your_first_wedding else R.string.create_new_wedding),
                t(R.string.project_basics, "%02d".format(n)),
                t(R.string.name_the_celebration_and_choose_your_planning_perspective),
            )
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Beside(align = Alignment.Top) {
                    d.Text(
                        "one",
                        t(R.string.partner_1),
                        Modifier.weight(1f),
                        caps = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                    )
                    d.Text(
                        "two",
                        t(R.string.partner_2),
                        Modifier.weight(1f),
                        caps = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                    )
                }
                d.Text(
                    "city",
                    t(R.string.primary_city_state),
                    caps = androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                )
                Caps(t(R.string.planning_side))
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    for ((x, name) in
                        listOf(
                            Mode.BOTH to R.string.joint,
                            Mode.BRIDE to R.string.bride_side,
                            Mode.GROOM to R.string.groom_side,
                        )) Tile(t(name), d["mode"] == x.name, Modifier.weight(1f)) { d["mode"] = x.name }
                }
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Tile(t(R.string.independent_custom), d["mode"] == Mode.INDEPENDENT.name, Modifier.weight(1f)) {
                        d["mode"] = Mode.INDEPENDENT.name
                    }
                }
                Txt(
                    t(
                        when (d.enum("mode", Mode.BOTH)) {
                            Mode.BOTH -> R.string.mode_both_note
                            Mode.BRIDE -> R.string.mode_bride_note
                            Mode.GROOM -> R.string.mode_groom_note
                            Mode.INDEPENDENT -> R.string.mode_independent_note
                        }
                    ),
                    Wl.type.label,
                    Wl.color.soft,
                )
                d.NumberBox("guests", t(R.string.estimated_guests), last = true)
            }
        }
    }
}

@Composable
private fun Dates() {
    val go = LocalGo.current
    val d = LocalWeddingDraft.current
    val main = d.date("main")
    var month by rememberSaveable { mutableStateOf((main ?: LocalDate.now()).withDayOfMonth(1).toString()) }
    val ym = YearMonth.from(LocalDate.parse(month))
    val span = d.flag("span")
    val from = if (span) main?.minusDays(2) else main
    LaunchedEffect(Unit) { if (d["span"].isBlank()) d["span"] = "1" }
    Page(
        Scr.S018,
        state = null,
        bottom = {
            MainButton(t(R.string.set_initial_budget), { go(Scr.S019) }, enabled = main != null)
            LinkText(
                t(R.string.date_not_fixed_yet),
                {
                    d["main"] = ""
                    go(Scr.S019)
                },
                Modifier.fillMaxWidth(),
                Tone.SOFT,
            )
        },
    ) {
        block {
            Heading(
                t(R.string.wedding_date_setup),
                t(R.string.timeline_anchor),
                t(R.string.select_your_main_ceremony_date_multi_day_schedules_and),
            )
        }
        block {
            Panel(padding = PaddingValues(4.dp, 12.dp)) {
                Beside(gap = 0.dp) {
                    RoundButton(
                        Sym.ChevronLeft,
                        t(R.string.previous_month),
                        { month = ym.minusMonths(1).atDay(1).toString() },
                        edge = false,
                    )
                    Txt(
                        Format.monthLong(ym.monthValue, LocalLang.current) + " " + ym.year,
                        Wl.type.headlineS,
                        modifier = Modifier.weight(1f),
                        align = TextAlign.Center,
                    )
                    RoundButton(
                        Sym.ChevronRight,
                        t(R.string.next_month),
                        { month = ym.plusMonths(1).atDay(1).toString() },
                        edge = false,
                    )
                }
                if (main != null) Tag(range(from, main))
                MonthGrid(ym, from, main) { d["main"] = it.toString() }
            }
        }
        block {
            Rows({
                SwitchLine(
                    t(R.string.n3_day_celebration_window),
                    span,
                    { d["span"] = it },
                    t(R.string.includes_the_two_days_before),
                )
            })
        }
    }
}

@Composable
private fun MonthGrid(m: YearMonth, from: LocalDate?, main: LocalDate?, onPick: (LocalDate) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val hi = LocalLang.current == Lang.HI
        val names =
            if (hi) listOf("सो", "मं", "बु", "गु", "शु", "श", "र") else listOf("M", "T", "W", "T", "F", "S", "S")
        Row { names.forEach { Txt(it, Wl.type.caps, Wl.color.soft, Modifier.weight(1f), align = TextAlign.Center) } }
        val first = m.atDay(1).with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        for (w in 0 until 6) {
            val start = first.plusWeeks(w.toLong())
            if (start.isAfter(m.atEndOfMonth())) break
            Row {
                for (i in 0L..6L) {
                    val d = start.plusDays(i)
                    val inside = YearMonth.from(d) == m
                    val chosen = d == main
                    val near = from != null && main != null && d >= from && d < main
                    val say = day(d)
                    Box(
                        Modifier.weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Radius.small)
                            .clickable(role = Role.Button) { onPick(d) }
                            .semantics {
                                contentDescription = say
                                this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = chosen
                            }
                            .padding(2.dp)
                            .background(
                                if (chosen) Wl.color.primary
                                else if (near) Wl.color.tone else androidx.compose.ui.graphics.Color.Transparent,
                                Radius.small,
                            ),
                        Alignment.Center,
                    ) {
                        Txt(
                            d.dayOfMonth.toString(),
                            Wl.type.mono,
                            if (chosen) Wl.color.onPrimary else if (inside) Wl.color.text else Wl.color.outline,
                        )
                    }
                }
            }
        }
    }

/**
 * The design's suggestion: 30 % catering, 22 % venue, 20 % jewellery, 18 % clothing and 10 % kept back. Only used when
 * the user switches it on.
 */
private val SPLIT =
    listOf(
        Triple("catering", 3_000, Tone.DARK),
        Triple("venue", 2_200, Tone.BAD),
        Triple("jewellery", 2_000, Tone.SOFT),
        Triple("attire", 1_800, Tone.INFO),
    )

@Composable
private fun Budget() {
    val go = LocalGo.current
    val d = LocalWeddingDraft.current
    val m = model()
    val amount = d.money("budget")
    val cash = t(R.string.cash)
    val store = t(R.string.home_store)
    fun create() {
        val main = d.date("main")
        val id = d["id"].ifBlank { newId().also { d["id"] = it } }
        val budget = if (d["budget"].isBlank()) null else amount
        val use = d.flag("use") && budget != null
        m.run {
            val title = listOf(d["one"], d["two"]).filter { it.isNotBlank() }.joinToString(" & ") { it.trim() }
            val r =
                m.setup.create(
                    Wedding(
                        id,
                        title,
                        d["one"].trim(),
                        d["two"].trim(),
                        d.enum("mode", Mode.BOTH),
                        if (d.flag("span")) main?.minusDays(2) else main,
                        main,
                        d["city"].trim(),
                        budget = budget,
                        reserve = if (use) budget!!.percent(1_000) else null,
                        guestsExpected = d.int("guests"),
                    ),
                    cashName = cash,
                    storeName = store,
                )
            if (r is Outcome.Done) {
                if (use)
                    m.ledger.setCaps(
                        id,
                        "$id:caps",
                        SPLIT.associate { (k, bp, _) -> Catalogue.categoryId(id, k) to budget!!.percent(bp) },
                    )
                m.hub.choose(id)
                m.hub.preferences.change { it.copy(onboarded = true) }
                for (k in listOf("id", "one", "two", "city", "guests", "main", "budget", "use")) d[k] = ""
                go(Scr.S020)
            } else d.issues = (r as Outcome.Refused).issues
        }
    }
    Page(
        Scr.S019,
        state = null,
        bottom = {
            MainButton(
                t(R.string.create_wedding),
                ::create,
                enabled = d["budget"].isBlank() || amount?.isPositive == true,
                busy = m.busy,
            )
            if (d["budget"].isBlank())
                Txt(
                    t(R.string.budget_can_wait),
                    Wl.type.label,
                    Wl.color.soft,
                    Modifier.fillMaxWidth(),
                    align = TextAlign.Center,
                )
        },
    ) {
        block {
            Heading(
                t(R.string.initial_budget_target),
                t(R.string.financial_ceiling),
                t(R.string.set_an_overall_ceiling_in_inr_you_can_adjust),
            )
        }
        block { d.Amount("budget", t(R.string.total_wedding_budget)) }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (pair in listOf(1_000_000 to 1_500_000, 2_500_000 to 5_000_000)) Row(
                    Modifier.height(IntrinsicSize.Min),
                    Arrangement.spacedBy(8.dp),
                ) {
                    for (x in pair.toList()) Tile(rs(x.rupees), amount == x.rupees, Modifier.weight(1f)) {
                        d["budget"] = x.toString()
                    }
                }
            }
        }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps(t(R.string.suggested_starting_split))
                Meter(*SPLIT.map { it.second / 10_000f to it.third }.toTypedArray(), height = 8.dp)
                Rows({
                    SwitchLine(t(R.string.use_this_split), d.flag("use"), { d["use"] = it }, t(R.string.split_note))
                })
                if (d.flag("use") && amount != null)
                    Rows(
                        *(SPLIT.map { (k, bp, _) ->
                                val c = Catalogue.categories("").first { it.key == k }
                                val line: @Composable () -> Unit = { Line(c.label(), value = rs(amount.percent(bp))) }
                                line
                            } + @Composable { Line(t(R.string.reserve), value = rs(amount.percent(1_000))) })
                            .toTypedArray()
                    )
            }
        }
        block { d.OtherIssues("budget") }
    }
}

@Composable
private fun Ready() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S020)
    val w = b.wedding
    val lock = LocalUnlock.current.lock
    val p = prefs()
    Page(
        Scr.S020,
        state = null,
        back = null,
        bottom = {
            MainButton(t(R.string.choose_wedding_traditions), { go(Scr.S341) })
            MainButton(t(R.string.open_home_dashboard), { go.home() }, kind = Kind.OUTLINE)
        },
    ) {
        block {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(64.dp).background(Wl.color.goodBox, Radius.card), Alignment.Center) {
                    Icon(Sym.Check, 32.dp, Wl.color.onGoodBox)
                }
                Tag(t(R.string.vault_initialized))
                Heading(
                    t(R.string.your_wedledger_vault_is_ready),
                    note = t(R.string.next_personalize_your_wedding_traditions_and_ceremonies_or),
                )
            }
        }
        block {
            Rows(
                {
                    Line(
                        t(R.string.wedding),
                        value = listOf(w.title, w.city).filter { it.isNotBlank() }.joinToString(" · "),
                    )
                },
                { Line(t(R.string.dates), value = range(w.startDate, w.endDate)) },
                { Line(t(R.string.budget_target), value = rs(w.budget)) },
                {
                    Line(
                        t(R.string.protection),
                        tag =
                            t(
                                if (lock?.pin?.isSet != true) R.string.no_pin
                                else if (p.biometric) R.string.pin_biometric else R.string.pin_only
                            ),
                        tagTone = if (lock?.pin?.isSet == true) Tone.GOOD else Tone.WARN,
                    )
                },
            )
        }
    }
}
