package com.wedledger.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.wedledger.core.backup.*
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.ui.*

/** Whether the data on this phone is safe, checked now, and what to do when a backup or a restore didn't work. */
@Composable
internal fun Recovery() {
    val go = LocalGo.current
    val desk = backupDesk()
    val turn = desk.changed.now()
    val now = desk.now.now()
    val p = prefs()
    val a = LocalActions.current
    var again by remember { mutableIntStateOf(0) }
    val sound by
        produceState<Boolean?>(null, again) {
            value = null
            value = runCatching { desk.backups.intact() }.getOrDefault(false)
        }
    val auto = remember(turn) { desk.auto.every }
    val late = remember(turn) { desk.auto.problem }
    val failed = remember(turn) { desk.backups.failed }
    val undo = remember(turn) { desk.backups.canUndo }
    val made = model().hub.backups.now()
    var chosen by rememberSaveable { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { chosen = it }
    DisposableEffect(Unit) { onDispose { desk.seen() } }
    Page(Scr.X08, bottom = { MainButton(t(R.string.back_up_now), { go(Scr.S294) }, icon = Sym.EnhancedEncryption) }) {
        block {
            Figure(
                t(R.string.checksum_and_rollback),
                t(
                    when {
                        sound == null -> R.string.checking_
                        sound == false -> R.string.damaged_
                        else -> R.string.protected_
                    }
                ),
                t(R.string.recovery_note),
                tone = if (sound == false) Tone.BAD else if (sound == true) Tone.GOOD else Tone.PLAIN,
            )
        }
        if (sound == false)
            block {
                Note(
                    t(R.string.damaged_note),
                    Sym.Error,
                    Tone.BAD,
                    action = { SmallButton(t(R.string.restore_a_backup), { go(Scr.S296) }) },
                )
            }
        if (failed)
            block {
                Note(
                    t(R.string.restore_failed_note),
                    Sym.Error,
                    Tone.BAD,
                    action = { SmallButton(t(R.string.ok_), desk::failureSeen) },
                )
            }
        if (late)
            block {
                Note(
                    t(R.string.automatic_failed),
                    Sym.Warning,
                    Tone.WARN,
                    action = { SmallButton(t(R.string.open), { go(Scr.S295) }) },
                )
            }
        block {
            Rows(
                {
                    Line(
                        t(R.string.data_on_this_phone),
                        t(R.string.live_check_note),
                        plainSub = true,
                        tag =
                            t(
                                when (sound) {
                                    null -> R.string.checking_
                                    true -> R.string.intact_
                                    false -> R.string.damaged_
                                }
                            ),
                        tagTone =
                            when (sound) {
                                null -> Tone.SOFT
                                true -> Tone.GOOD
                                false -> Tone.BAD
                            },
                        onClick = { again++ },
                    )
                },
                {
                    Line(
                        t(R.string.latest_backup),
                        value = whenWas(p.lastBackupAt),
                        valueTone = if (p.lastBackupAt == 0L) Tone.WARN else Tone.PLAIN,
                        onClick = { go(Scr.S294) },
                    )
                },
                {
                    Line(
                        t(R.string.automatic_backup),
                        tag = t(auto.label()),
                        tagTone = if (late) Tone.BAD else if (auto == AutoBackup.Every.OFF) Tone.SOFT else Tone.GOOD,
                        onClick = { go(Scr.S295) },
                    )
                },
                {
                    Line(
                        t(R.string.before_the_last_restore),
                        tag = t(if (undo) R.string.kept_ else R.string.none),
                        tagTone = if (undo) Tone.INFO else Tone.SOFT,
                        onClick = { go(Scr.S296) },
                    )
                },
            )
        }
        if (made.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.backups_made)) }
            rows(made.take(5), { it.id }) { x ->
                Line(
                    moment(x.at),
                    listOf(
                            x.fileName,
                            if (x.kind == "auto") t(R.string.backup_by_itself) else "",
                            t(R.string.files_n, x.documents),
                        )
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    plainSub = true,
                    value = if (x.bytes > 0) Actions.size(x.bytes) else null,
                    tag = t(R.string.backup_checked),
                    tagTone = Tone.GOOD,
                )
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.test_a_backup)) }
        block {
            TestPanel(desk, now) {
                a.leavingForPicker()
                pick.launch(arrayOf("*/*"))
            }
        }
        block(gap = 8) { SectionTitle(t(R.string.if_something_went_wrong)) }
        block {
            Rows(
                *listOf(
                        R.string.wrong_password_ to R.string.backup_cant_open,
                        R.string.broken_off to R.string.backup_incomplete,
                        R.string.file_is_damaged to R.string.backup_damaged,
                        R.string.phone_is_full to R.string.backup_no_space,
                        R.string.made_by_newer to R.string.backup_newer,
                    )
                    .map { (n, x) -> @Composable { Line(t(n), t(x), plainSub = true) } }
                    .toTypedArray()
            )
        }
        block { Note(t(R.string.never_touched_note), Sym.Verified) }
    }
    chosen?.let { u ->
        Sheet(
            t(R.string.test_a_backup),
            {
                chosen = null
                password = ""
            },
        ) {
            PasswordBox(t(R.string.backup_password), password, { password = it }, last = true)
            MainButton(
                t(R.string.read_and_check),
                {
                    desk.check(u, password.toCharArray())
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

@Composable
private fun TestPanel(desk: BackupDesk, now: Step, onPick: () -> Unit) =
    androidx.compose.foundation.layout.Column(
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(androidx.compose.ui.unit.Dp(8f))
    ) {
        Rows({
            Line(
                t(R.string.open_and_compare),
                t(R.string.test_note),
                plainSub = true,
                trailing = { SmallButton(t(R.string.choose_a_file), onPick, enabled = now !is Step.Working) },
            )
        })
        Progress(desk, setOf(Job.CHECK)) {}
    }
