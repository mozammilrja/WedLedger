package com.wedledger.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*

/** One person of the family: who they are and what they look after. */
@Composable
fun MemberSheet(b: Books, id: String, m: ScreenModel, onClose: () -> Unit) {
    val old = b.member(id)
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val f =
        rememberForm(id) {
            mapOf(
                "name" to (old?.name ?: ""),
                "relation" to (old?.relation ?: ""),
                "phone" to (old?.phone ?: ""),
                "side" to (old?.side ?: b.wedding.mode.defaultSide).name,
                "role" to (old?.role ?: MemberRole.VIEWER).name,
            )
        }
    fun now() =
        Member(
            id,
            b.wedding.id,
            f.enum("side", b.wedding.mode.defaultSide),
            f["name"].trim(),
            f["relation"].trim(),
            f["phone"].trim(),
            f.enum("role", MemberRole.VIEWER),
            old?.archived ?: false,
        )
    Sheet(t(if (old == null) R.string.add_person else R.string.edit_person), onClose) {
        ClosedNote()
        f.Text("name", t(R.string.full_name), caps = KeyboardCapitalization.Words)
        f.Text("relation", t(R.string.relation), hint = t(R.string.relation_hint))
        f.Phone("phone", t(R.string.phone_offline_contact))
        if (b.wedding.mode == Mode.BOTH)
            f.Pick(
                "side",
                t(R.string.family_side),
                Side.entries.filter { it != Side.OWN }.map { Option(it.name, it.label()) },
            )
        f.Pick("role", t(R.string.role), MemberRole.entries.map { Option(it.name, it.label(), it.meaning()) })
        f.OtherIssues("name")
        MainButton(
            t(R.string.save),
            {
                m.send(
                    f,
                    {
                        shell.say(saved)
                        onClose()
                    },
                ) { w, op ->
                    m.ledger.saveMember(w, op, now())
                }
            },
            icon = Sym.Check,
            kind = Kind.DARK,
            busy = m.busy,
        )
        if (old != null)
            LinkText(
                t(R.string.remove_from_list),
                { m.send(null, { onClose() }) { w, op -> m.ledger.saveMember(w, op, old.copy(archived = true)) } },
                tone = Tone.SOFT,
            )
    }
}

@Composable
fun MemberRole.label() =
    t(
        when (this) {
            MemberRole.OWNER -> R.string.owner
            MemberRole.APPROVER -> R.string.approver
            MemberRole.EDITOR -> R.string.editor
            MemberRole.VIEWER -> R.string.viewer
        }
    )

@Composable
fun MemberRole.meaning() =
    t(
        when (this) {
            MemberRole.OWNER -> R.string.full_financial_and_ceremony_control
            MemberRole.APPROVER -> R.string.agrees_to_budget_changes
            MemberRole.EDITOR -> R.string.log_expenses_and_scan_receipts
            MemberRole.VIEWER -> R.string.view_budgets_and_guest_lists
        }
    )

@Composable
fun Mode.label() =
    t(
        when (this) {
            Mode.BOTH -> R.string.both_sides
            Mode.BRIDE -> R.string.brides_side
            Mode.GROOM -> R.string.grooms_side
            Mode.INDEPENDENT -> R.string.independent_custom
        }
    )

@Composable
fun Mode.note() =
    t(
        when (this) {
            Mode.BOTH -> R.string.mode_both_note
            Mode.BRIDE -> R.string.mode_bride_note
            Mode.GROOM -> R.string.mode_groom_note
            Mode.INDEPENDENT -> R.string.mode_independent_note
        }
    )

/** Changes who keeps these books. Entries stay with the side they were made for. */
@Composable
fun ModeSheet(w: Wedding, m: ScreenModel, onClose: () -> Unit) =
    ChooseSheet(
        t(R.string.who_manages),
        Mode.entries.map { Option(it.name, it.label(), it.note()) },
        w.mode.name,
        onClose,
    ) { x ->
        onClose()
        m.send { id, op -> m.ledger.changeWedding(id, op, w.copy(mode = Mode.valueOf(x))) }
    }
