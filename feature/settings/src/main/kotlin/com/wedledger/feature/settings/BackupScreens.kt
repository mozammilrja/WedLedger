package com.wedledger.feature.settings

import android.app.ActivityManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.wedledger.core.backup.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.security.BackupCrypto
import com.wedledger.core.ui.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel class BackupModel @Inject constructor(val desk: BackupDesk) : ViewModel()

/** Tests that draw screens without the whole app put their own here. */
val LocalBackupDesk = staticCompositionLocalOf<BackupDesk?> { null }

@Composable internal fun backupDesk(): BackupDesk = LocalBackupDesk.current ?: hiltViewModel<BackupModel>().desk

internal fun AutoBackup.Every.label() =
    when (this) {
        AutoBackup.Every.OFF -> R.string.off
        AutoBackup.Every.DAY -> R.string.every_day
        AutoBackup.Every.WEEK -> R.string.every_week
    }

private fun Trouble.text() =
    when (this) {
        Trouble.CANT_OPEN -> R.string.backup_cant_open
        Trouble.NOT_A_BACKUP -> R.string.no_backup_file
        Trouble.INCOMPLETE -> R.string.backup_incomplete
        Trouble.DAMAGED -> R.string.backup_damaged
        Trouble.NEWER_VERSION -> R.string.backup_newer
        Trouble.TOO_LARGE -> R.string.backup_too_large
        Trouble.NO_SPACE -> R.string.backup_no_space
        Trouble.FILE -> R.string.backup_file_trouble
        Trouble.OTHER -> R.string.backup_other_trouble
    }

@Composable
internal fun moment(at: Long): String {
    val z = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    return day(z.toLocalDate()) + ", " + clock(z.toLocalTime())
}

/** What is going on right now, or how it ended. Read out by a screen reader when it changes. */
@Composable
internal fun Progress(desk: BackupDesk, mine: Set<Job>, onAgain: (() -> Unit)? = null) {
    val s = desk.now.now()
    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        when (s) {
            is Step.Working ->
                Panel(gap = 12.dp) {
                    Txt(
                        t(
                            when (s.job) {
                                Job.SAVE -> R.string.saving_backup
                                Job.READ,
                                Job.CHECK -> R.string.checking_backup
                                Job.EXPORT -> R.string.writing_file
                            }
                        ),
                        Wl.type.labelL,
                    )
                    if (s.of > 0) {
                        Meter(s.done / s.of.toFloat() to Tone.DARK)
                        Txt(t(R.string.papers_done_of, s.done, s.of), Wl.type.label, Wl.color.soft)
                    } else Txt(t(R.string.takes_a_moment), Wl.type.label, Wl.color.soft)
                }
            is Step.Failed ->
                if (s.job in mine)
                    Note(
                        t(s.why.text()),
                        Sym.Error,
                        Tone.BAD,
                        action =
                            onAgain?.let {
                                {
                                    SmallButton(
                                        t(R.string.ok_),
                                        {
                                            desk.seen()
                                            it()
                                        },
                                    )
                                }
                            },
                    )
            is Step.Saved ->
                if (Job.SAVE in mine)
                    Panel(tone = Tone.GOOD, gap = 4.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Sym.CheckCircle, 20.dp, Wl.color.onGoodBox)
                            Txt(t(R.string.backup_saved), Wl.type.labelL, Wl.color.onGoodBox)
                        }
                        Txt(
                            t(R.string.backup_saved_note, s.manifest.weddings.size, s.manifest.documents.size),
                            Wl.type.body,
                            Wl.color.onGoodBox,
                        )
                        if (s.manifest.missing.isNotEmpty())
                            Txt(t(R.string.papers_missing, s.manifest.missing.size), Wl.type.body, Wl.color.onGoodBox)
                        if (!s.addsUp) Txt(t(R.string.saved_with_wrong_sums), Wl.type.body, Wl.color.onGoodBox)
                    }
            is Step.Checked ->
                if (Job.CHECK in mine)
                    Panel(tone = Tone.GOOD, gap = 4.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Sym.CheckCircle, 20.dp, Wl.color.onGoodBox)
                            Txt(t(R.string.backup_is_good), Wl.type.labelL, Wl.color.onGoodBox)
                        }
                        Txt(
                            t(
                                R.string.backup_is_good_note,
                                moment(s.manifest.createdAt),
                                s.manifest.weddings.joinToString(", ") { it.title }.ifBlank { "—" },
                            ),
                            Wl.type.body,
                            Wl.color.onGoodBox,
                        )
                    }
            is Step.Exported ->
                if (Job.EXPORT in mine)
                    Panel(tone = Tone.GOOD) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Sym.CheckCircle, 20.dp, Wl.color.onGoodBox)
                            Txt(t(R.string.export_saved), Wl.type.labelL, Wl.color.onGoodBox)
                        }
                    }
            else -> {}
        }
    }
}

/**
 * Two fields for a new password. Nothing but the password opens a backup, so it is typed twice, and the page says what
 * losing it means.
 */
@Composable
private fun NewPassword(one: String, two: String, onOne: (String) -> Unit, onTwo: (String) -> Unit) {
    val short = one.isNotEmpty() && one.length < BackupCrypto.MIN_PASSWORD
    val other = two.isNotEmpty() && two != one
    PasswordBox(
        t(R.string.backup_password),
        one,
        onOne,
        t(if (short) R.string.password_too_short else R.string.password_hint, BackupCrypto.MIN_PASSWORD),
        short,
    )
    PasswordBox(
        t(R.string.password_again),
        two,
        onTwo,
        if (other) t(R.string.passwords_differ) else null,
        other,
        last = true,
    )
}

@Composable
internal fun Saving() {
    val go = LocalGo.current
    val desk = backupDesk()
    val now = desk.now.now()
    val p = prefs()
    val a = LocalActions.current
    val space by produceState<Space?>(null, now) { value = desk.portable.space() }
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    var papers by rememberSaveable { mutableStateOf(true) }
    var lost by remember { mutableStateOf(false) }
    val ok = one.length >= BackupCrypto.MIN_PASSWORD && one == two
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Backups.MIME)) { u ->
            if (u != null) {
                if (ok) {
                    desk.save(u, one.toCharArray(), papers)
                    one = ""
                    two = ""
                } else {
                    desk.drop(u)
                    lost = true
                }
            }
        }
    DisposableEffect(Unit) { onDispose { desk.seen() } }
    Page(
        Scr.S294,
        bottom = {
            MainButton(
                t(R.string.save_backup),
                {
                    lost = false
                    a.leavingForPicker()
                    pick.launch(desk.auto.fileName())
                },
                icon = Sym.EnhancedEncryption,
                enabled = ok,
                busy = now is Step.Working,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.aes_256_passphrase_archive),
                whenWas(p.lastBackupAt),
                t(R.string.backup_note),
                unit = if (p.lastBackupAt > 0) t(R.string.last_backup_) else null,
                tone = if (p.lastBackupAt == 0L) Tone.WARN else Tone.PLAIN,
            )
        }
        block(gap = 0) { LocalAccountEntry.current(AccountLocation.BACKUP) }
        block { Progress(desk, setOf(Job.SAVE)) }
        if (lost) block { Note(t(R.string.password_lost_on_the_way), Sym.Warning, Tone.WARN) }
        block {
            Rows(
                { Line(t(R.string.encryption_standard), value = "AES-256-GCM", valueTone = Tone.GOOD) },
                {
                    SwitchLine(
                        t(R.string.with_photos_and_papers),
                        papers,
                        { papers = it },
                        space?.let { t(R.string.files_n, it.files) + " · " + Actions.size(it.documents) },
                    )
                },
                {
                    Line(
                        t(R.string.about_this_large),
                        value = space?.let { Actions.size(it.database + if (papers) it.documents else 0) } ?: "…",
                    )
                },
            )
        }
        block { Panel(gap = 12.dp) { NewPassword(one, two, { one = it }, { two = it }) } }
        block { Note(t(R.string.password_cant_be_found), Sym.Key, Tone.WARN) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.automatic_backup),
                        t(R.string.automatic_backup_note),
                        plainSub = true,
                        arrow = true,
                        onClick = { go(Scr.S295) },
                    )
                },
                { Line(t(R.string.restore_a_backup), arrow = true, onClick = { go(Scr.S296) }) },
            )
        }
    }
}

/**
 * Backups by themselves into a folder of the user's choice. The app itself never goes online; if another app keeps that
 * folder in a cloud, the upload is that app's work.
 */
@Composable
internal fun Automatic() {
    val desk = backupDesk()
    val turn = desk.changed.now()
    val now = desk.now.now()
    val auto = desk.auto
    val a = LocalActions.current
    val every = remember(turn) { auto.every }
    val folder by
        produceState<String?>(null, turn) {
            value =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    if (auto.folder == null) null else auto.folderName() ?: "…"
                }
        }
    val l by produceState<List<Found>>(emptyList(), turn, now) { value = auto.list() }
    var ask by remember { mutableStateOf<AutoBackup.Every?>(null) }
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    val has = remember(turn) { auto.hasPassword }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
            if (u != null) desk.choose(u)
        }
    val choose = {
        a.leavingForPicker()
        pick.launch(null)
    }
    val ready = remember(turn) { auto.folder != null }
    val bad = remember(turn) { auto.problem }
    Page(
        Scr.S295,
        bottom = {
            MainButton(
                t(if (ready) R.string.choose_another_folder else R.string.choose_a_folder),
                choose,
                icon = Sym.FolderOpen,
                kind = if (ready) Kind.OUTLINE else Kind.PRIMARY,
            )
        },
    ) {
        block {
            Figure(
                t(R.string.optional_encrypted_mirror),
                t(every.label()),
                t(R.string.mirror_note),
                tone = if (bad) Tone.BAD else Tone.PLAIN,
            )
        }
        if (bad)
            block { Note(t(if (ready) R.string.automatic_failed else R.string.folder_is_gone), Sym.Error, Tone.BAD) }
        block { Progress(desk, setOf(Job.SAVE)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.folder),
                        folder ?: t(R.string.not_chosen),
                        plainSub = true,
                        icon = Sym.Folder,
                        iconTone = Tone.SOFT,
                        onClick = choose,
                    )
                },
                { Line(t(R.string.backups_in_it), value = if (ready) l.size.toString() else "—") },
                { Line(t(R.string.last_automatic_backup), value = whenWas(auto.lastAt)) },
            )
        }
        if (ready) {
            block(gap = 8) { SectionTitle(t(R.string.how_often)) }
            block {
                Rows(
                    *AutoBackup.Every.entries
                        .map { e ->
                            @Composable {
                                Choice(
                                    t(e.label()),
                                    if (e == AutoBackup.Every.OFF) null else t(R.string.keeps_last_n, AutoBackup.KEEP),
                                    e == every,
                                ) {
                                    if (e == AutoBackup.Every.OFF || has) desk.automatic(e, null) else ask = e
                                }
                            }
                        }
                        .toTypedArray()
                )
            }
        }
        block { Note(t(R.string.no_cloud_note), Sym.WifiOff) }
    }
    ask?.let { e ->
        Sheet(
            t(R.string.automatic_backup) + " · " + t(e.label()),
            {
                ask = null
                one = ""
                two = ""
            },
        ) {
            NewPassword(one, two, { one = it }, { two = it })
            Note(t(R.string.password_kept_note), Sym.Key)
            MainButton(
                t(R.string.switch_on),
                {
                    desk.automatic(e, one.toCharArray())
                    ask = null
                    one = ""
                    two = ""
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                enabled = one.length >= BackupCrypto.MIN_PASSWORD && one == two,
            )
        }
    }
}

private val COUNTED =
    listOf(
        "weddings" to R.string.weddings,
        "expenses" to R.string.expenses,
        "payments" to R.string.payments,
        "guests" to R.string.guests,
        "vendors" to R.string.vendors,
        "purchases" to R.string.grocery_bills,
        "documents" to R.string.papers,
    )

@Composable
internal fun Restoring() {
    val desk = backupDesk()
    val turn = desk.changed.now()
    val now = desk.now.now()
    val a = LocalActions.current
    val l by produceState<List<Found>>(emptyList(), turn) { value = desk.auto.list() }
    var chosen by rememberSaveable { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> chosen = u }
    val undo = remember(turn) { desk.backups.canUndo }
    val bad = remember(turn) { desk.backups.failed }
    DisposableEffect(Unit) { onDispose { desk.seen() } }
    val ready = (now as? Step.Ready)?.staged
    val back =
        rememberAsk(t(R.string.go_back_to_before), t(R.string.go_back_note), t(R.string.go_back), true) {
            desk.backups.undo()
        }
    val forget =
        rememberAsk(t(R.string.delete_the_old_copy), t(R.string.delete_the_old_copy_note), t(R.string.delete), true) {
            desk.forgetUndo()
        }
    val replace =
        rememberAsk(t(R.string.replace_everything), t(R.string.replace_everything_note), t(R.string.replace_), true) {
            ready?.let(desk::accept)
        }
    Page(
        Scr.S296,
        bottom = {
            if (ready != null)
                ButtonPair(
                    { MainButton(t(R.string.cancel), { desk.seen() }, it, kind = Kind.OUTLINE) },
                    { MainButton(t(R.string.replace_), replace, it, Sym.SettingsBackupRestore) },
                )
            else
                MainButton(
                    t(R.string.choose_a_backup),
                    {
                        a.leavingForPicker()
                        pick.launch(arrayOf("*/*"))
                    },
                    icon = Sym.FolderOpen,
                    busy = now is Step.Working,
                )
        },
    ) {
        if (ready != null) preview(desk, ready.manifest, ready.addsUp)
        else {
            block {
                Figure(
                    t(R.string.snapshot_recovery),
                    if (l.isEmpty()) t(R.string.choose_a_file) else t(R.string.backups_n, l.size),
                    t(R.string.restore_note),
                )
            }
            if (bad)
                block {
                    Note(
                        t(R.string.restore_failed_note),
                        Sym.Error,
                        Tone.BAD,
                        action = { SmallButton(t(R.string.ok_), desk::failureSeen) },
                    )
                }
            block { Progress(desk, setOf(Job.READ)) {} }
            if (l.isNotEmpty()) {
                block(gap = 8) { SectionTitle(t(R.string.in_your_folder)) }
                rows(l, { it.uri.toString() }) { x ->
                    Line(
                        if (x.at > 0) moment(x.at) else x.name,
                        x.name,
                        value = Actions.size(x.size),
                        onClick = { chosen = x.uri },
                    )
                }
            }
            if (undo)
                block {
                    Panel(gap = 12.dp) {
                        Txt(t(R.string.before_the_last_restore), Wl.type.labelL)
                        Txt(
                            t(R.string.before_the_last_restore_note, moment(desk.backups.undoSince)),
                            Wl.type.body,
                            Wl.color.soft,
                        )
                        Chips {
                            SmallButton(t(R.string.go_back), back, kind = Kind.OUTLINE, icon = Sym.Undo)
                            SmallButton(t(R.string.delete_it), forget, kind = Kind.OUTLINE, icon = Sym.Delete)
                        }
                    }
                }
            block { Note(t(R.string.checked_before_note), Sym.Verified) }
        }
    }
    chosen?.let { u ->
        Sheet(
            t(R.string.open_backup),
            {
                chosen = null
                password = ""
            },
        ) {
            PasswordBox(t(R.string.backup_password), password, { password = it }, last = true)
            MainButton(
                t(R.string.read_and_check),
                {
                    desk.read(u, password.toCharArray())
                    chosen = null
                    password = ""
                },
                icon = Sym.LockOpen,
                kind = Kind.DARK,
                enabled = password.isNotEmpty(),
            )
        }
    }
}

/** What is in the backup beside what is on the phone now. */
private fun PageScope.preview(desk: BackupDesk, m: Manifest, addsUp: Boolean) {
    block {
        Figure(
            t(R.string.checked_and_ready),
            moment(m.createdAt),
            t(R.string.nothing_changed_yet),
            tone = if (addsUp) Tone.GOOD else Tone.WARN,
        )
    }
    if (!addsUp) block { Note(t(R.string.backup_wrong_sums), Sym.Error, Tone.BAD) }
    block(gap = 8) { SectionTitle(t(R.string.weddings)) }
    rows(m.weddings.withIndex().toList(), { "w${it.index}" }) { (_, w) ->
        Line(w.title, w.start?.let { s -> runCatching { java.time.LocalDate.parse(s) }.getOrNull() }?.let { day(it) })
    }
    block {
        val here by
            produceState<Map<String, Long>>(emptyMap(), m) { value = desk.backups.counts(COUNTED.map { it.first }) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(t(R.string.backup_and_phone))
            Rows(
                *COUNTED.map { (k, n) ->
                        @Composable {
                            Line(
                                t(n),
                                value = "${m.rows[k] ?: 0} / ${here[k] ?: "…"}",
                                valueTone = if ((m.rows[k] ?: 0) < (here[k] ?: 0)) Tone.WARN else Tone.PLAIN,
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
    }
    if (!m.withDocuments) block { Note(t(R.string.backup_without_papers), Sym.Warning, Tone.WARN) }
    else if (m.missing.isNotEmpty()) block { Note(t(R.string.papers_missing, m.missing.size), Sym.Warning, Tone.WARN) }
    block { Txt(t(R.string.made_with_version, m.app), Wl.type.label, Wl.color.soft) }
}

@Composable
internal fun Export() {
    val go = LocalGo.current
    val desk = backupDesk()
    val now = desk.now.now()
    val b = books() ?: return Loading(Scr.S297)
    val a = LocalActions.current
    var papers by rememberSaveable { mutableStateOf(true) }
    var own by rememberSaveable { mutableStateOf(false) }
    val name =
        b.wedding.title
            .map { if (it.isLetterOrDigit() || it in " -_") it else '-' }
            .joinToString("")
            .trim()
            .take(40)
            .ifBlank { "WedLedger" }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u ->
            if (u != null) desk.export(u, b.wedding.id, papers, own)
        }
    DisposableEffect(Unit) { onDispose { desk.seen() } }
    Page(
        Scr.S297,
        bottom = {
            MainButton(
                t(R.string.save_everything_as_json),
                {
                    a.leavingForPicker()
                    pick.launch("$name ${b.today} export.zip")
                },
                icon = Sym.DriveFileMove,
                busy = now is Step.Working,
            )
        },
    ) {
        block { Figure(t(R.string.open_formats_no_lock_in), "JSON · CSV", t(R.string.export_note)) }
        block { Progress(desk, setOf(Job.EXPORT)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.expenses_and_payments_ledger),
                        value = "CSV",
                        arrow = true,
                        onClick = { go(Scr.S284, "csv") },
                    )
                },
                {
                    Line(
                        t(R.string.gifts_and_family_contributions),
                        value = "PDF",
                        arrow = true,
                        onClick = { go(Scr.S284, "k:GIFTS") },
                    )
                },
                {
                    Line(
                        t(R.string.every_list_as_a_workbook),
                        value = "XLSX",
                        arrow = true,
                        onClick = { go(Scr.S284, "all") },
                    )
                },
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.full_schema_versioned_archive)) }
        block {
            Rows(
                { SwitchLine(t(R.string.with_photos_and_papers), papers, { papers = it }) },
                {
                    SwitchLine(
                        t(R.string.with_private_records),
                        own,
                        { own = it },
                        t(R.string.with_private_records_note),
                    )
                },
            )
        }
        block { Note(t(R.string.export_is_readable), Sym.Warning, Tone.WARN) }
    }
}

/** What the app takes up, and the two ways to get rid of it: what nobody needs, or everything. */
@Composable
internal fun Storage() {
    val go = LocalGo.current
    val desk = backupDesk()
    val turn = desk.changed.now()
    var again by remember { mutableIntStateOf(0) }
    val s by produceState<Space?>(null, turn, again) { value = desk.portable.space() }
    val x = s
    val m = model()
    val shell = LocalShell.current
    val context = LocalContext.current
    val lock = LocalUnlock.current.lock
    val done = t(R.string.cleaned_up)
    var ask by rememberSaveable { mutableStateOf(false) }
    var pin by rememberSaveable { mutableStateOf(false) }
    var sure by rememberSaveable { mutableStateOf(false) }
    val forget =
        rememberAsk(t(R.string.delete_the_old_copy), t(R.string.delete_the_old_copy_note), t(R.string.delete), true) {
            desk.forgetUndo()
        }
    val last = prefs().lastBackupAt
    val all = weddings()
    var one by rememberSaveable { mutableStateOf<String?>(null) }
    var gone by rememberSaveable { mutableStateOf<String?>(null) }
    fun drop(id: String) = m.run {
        val files = m.setup.erase(id)
        desk.portable.forget(files)
        again++
        shell.say(done)
    }
    // Android itself wipes the app's folder, its keys and its settings in one go, and closes the app.
    fun erase() {
        context.getSystemService(ActivityManager::class.java).clearApplicationUserData()
    }
    Page(Scr.S293, bottom = { MainButton(t(R.string.back_up_now), { go(Scr.S294) }, icon = Sym.EnhancedEncryption) }) {
        block {
            Figure(
                t(R.string.local_sqlite_vault_footprint),
                x?.let { Actions.size(it.total) } ?: "…",
                t(R.string.storage_note),
            )
        }
        block {
            Rows(
                { Line(t(R.string.ledger_and_guest_database), value = x?.let { Actions.size(it.database) } ?: "…") },
                {
                    Line(
                        t(R.string.photos_and_papers),
                        x?.let { t(R.string.files_n, it.files) },
                        value = x?.let { Actions.size(it.documents) } ?: "…",
                        arrow = true,
                        onClick = { go(Scr.S279) },
                    )
                },
                if ((x?.copy ?: 0) > 0)
                    ({
                        Line(
                            t(R.string.copy_from_before_restore),
                            value = Actions.size(x!!.copy),
                            onClick = forget,
                            trailing = { Icon(Sym.Delete, 18.dp, Wl.color.primary) },
                        )
                    })
                else null,
                { Line(t(R.string.app_with_text_recognition), value = x?.let { Actions.size(it.app) } ?: "…") },
            )
        }
        if (x != null)
            block {
                Rows({
                    Line(
                        t(R.string.left_over_files),
                        t(if (x.loose > 0) R.string.left_over_note else R.string.set_nothing_left_over),
                        plainSub = true,
                        value = if (x.loose > 0) Actions.size(x.loose) else null,
                        trailing =
                            if (x.loose > 0)
                                ({
                                    SmallButton(
                                        t(R.string.clean_up),
                                        {
                                            m.run {
                                                desk.portable.clean()
                                                again++
                                                shell.say(done)
                                            }
                                        },
                                    )
                                })
                            else null,
                    )
                })
            }
        val l = all.orEmpty()
        if (l.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.delete_one_wedding)) }
            rows(l, { it.id }) { w ->
                Line(
                    w.title,
                    range(w.startDate, w.endDate),
                    trailing = { RoundButton(Sym.Delete, t(R.string.delete), { one = w.id }, edge = false) },
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.delete_all_data)) }
        block {
            Panel(gap = 12.dp) {
                Txt(t(R.string.delete_all_note), Wl.type.body, Wl.color.soft)
                Txt(
                    t(R.string.last_backup, whenWas(last)),
                    Wl.type.label,
                    if (last == 0L) Wl.color.warn else Wl.color.soft,
                )
                SmallButton(
                    t(R.string.delete_everything),
                    {
                        sure = false
                        ask = true
                    },
                    kind = Kind.OUTLINE,
                    icon = Sym.DeleteForever,
                )
            }
        }
    }
    if (ask)
        Sheet(t(R.string.delete_everything), { ask = false }) {
            Note(t(R.string.delete_everything_note), Sym.Warning, Tone.BAD)
            Rows({ CheckLine(t(R.string.i_know_its_gone), sure, { sure = it }, strike = false) })
            MainButton(
                t(R.string.delete_everything),
                {
                    ask = false
                    if (lock?.pin?.isSet == true) pin = true else erase()
                },
                icon = Sym.DeleteForever,
                enabled = sure,
            )
        }
    if (pin && lock != null) PinSheet(t(R.string.delete_everything), lock, { pin = false }) { erase() }
    // Whoever types the name has read which wedding it is.
    all?.find { it.id == one }
        ?.let { w ->
            val f = rememberForm("drop${w.id}") { mapOf("n" to "") }
            fun same(a: String) = a.trim().lowercase().replace(Regex("\\s+"), " ")
            Sheet(t(R.string.delete_one_wedding), { one = null }) {
                Note(t(R.string.delete_one_note, w.title), Sym.Warning, Tone.BAD)
                f.Text("n", t(R.string.type_its_name, w.title), last = true)
                MainButton(
                    t(R.string.delete_for_good),
                    {
                        one = null
                        if (lock?.pin?.isSet == true) gone = w.id else drop(w.id)
                    },
                    icon = Sym.DeleteForever,
                    enabled = same(f["n"]) == same(w.title),
                )
            }
        }
    gone?.let { id ->
        if (lock != null)
            PinSheet(t(R.string.delete_one_wedding), lock, { gone = null }) {
                gone = null
                drop(id)
            }
    }
}
