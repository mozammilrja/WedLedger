package com.wedledger.feature.documents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wedledger.core.data.newId
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.*

internal fun Screens.vault() {
    screen(Scr.S279) { a -> if (a == null || a.startsWith("f:") || a.startsWith("g:")) Vault(a) else Viewer(a) }
    screen(Scr.S280) { RegistrationPack() }
    screen(Scr.S281) { Contracts() }
    screen(Scr.S282) { Hallmarks() }
    screen(Scr.S283) { GuestIds() }
}

@Composable
internal fun DocKind.label() =
    t(
        when (this) {
            DocKind.BILL -> R.string.bill
            DocKind.RECEIPT -> R.string.receipt
            DocKind.CONTRACT -> R.string.contract
            DocKind.QUOTE -> R.string.quote
            DocKind.IDENTITY -> R.string.identity_paper
            DocKind.REGISTRATION -> R.string.registration
            DocKind.NIKAHNAMA -> R.string.nikahnama
            DocKind.INVITATION -> R.string.invitation
            DocKind.PHOTO -> R.string.photo
            DocKind.INSURANCE -> R.string.insurance
            DocKind.GUEST_LIST -> R.string.guest_list
            DocKind.GROCERY_LIST -> R.string.grocery_list
            DocKind.STATEMENT -> R.string.statement
            DocKind.OTHER -> R.string.other
        }
    )

private enum class Drawer(val title: Int, val kinds: Set<DocKind>) {
    BILLS(R.string.bills_and_receipts, setOf(DocKind.BILL, DocKind.RECEIPT)),
    CONTRACTS(R.string.contracts_and_quotes, setOf(DocKind.CONTRACT, DocKind.QUOTE)),
    LEGAL(R.string.legal_papers, setOf(DocKind.REGISTRATION, DocKind.NIKAHNAMA, DocKind.IDENTITY, DocKind.INSURANCE)),
    PHOTOS(R.string.photos, setOf(DocKind.PHOTO, DocKind.INVITATION)),
    REPORTS(R.string.reports, setOf(DocKind.STATEMENT)),
    OTHER(R.string.other, setOf(DocKind.OTHER, DocKind.GUEST_LIST, DocKind.GROCERY_LIST)),
}

/** What a paper belongs to, in words. */
@Composable
internal fun Document.belongsTo(b: Books?, g: GuestBook?): String? =
    when (linkKind) {
        "expense" -> b?.expense(linkId)?.title
        "vendor" -> b?.vendor(linkId)?.name
        "ceremony" -> b?.ceremony(linkId)?.label()
        "payment" -> b?.payment(linkId)?.payee
        "gift" -> b?.gifts?.find { it.id == linkId }?.person
        "household" -> g?.household(linkId)?.name
        else -> null
    }?.ifBlank { null }

/** [arg]: f: the papers of one record, g: one drawer. */
@Composable
private fun Vault(arg: String?) {
    val go = LocalGo.current
    val b = books()
    val g = guests()
    val p = papers() ?: return Loading(Scr.S279)
    val a = LocalActions.current
    val link = arg?.takeIf { it.startsWith("f:") }?.drop(2)?.split(':', limit = 2)
    val f = rememberForm("vault$arg") { mapOf("g" to (arg?.takeIf { it.startsWith("g:") }?.drop(2) ?: "")) }
    val q = f["q"].trim()
    val drawer = Drawer.entries.find { it.name == f["g"] }
    val all = p.documents.filter { d -> link == null || (d.linkKind == link[0] && d.linkId == link.getOrNull(1)) }
    // What was read from a paper is searched as well, so a bill is found by something that is printed on it.
    val l = all.filter { d ->
        (drawer == null || d.kind in drawer.kinds) &&
            (q.isEmpty() || listOf(d.title, d.text, d.belongsTo(b, g).orEmpty()).any { it.contains(q, true) })
    }
    val add =
        a.pickDocument(
            link?.get(0).orEmpty(),
            link?.getOrNull(1),
            when (drawer) {
                Drawer.CONTRACTS -> DocKind.CONTRACT
                Drawer.LEGAL -> DocKind.REGISTRATION
                Drawer.BILLS -> DocKind.BILL
                else -> if (link?.get(0) == "ceremony") DocKind.OTHER else DocKind.OTHER
            },
        ) { id ->
            go(Scr.S279, id)
        }
    val photos = a.pickPhotos(link?.get(0).orEmpty(), link?.getOrNull(1))
    Page(
        Scr.S279,
        bottom = {
            ButtonPair(
                { MainButton(t(R.string.photos), photos, it, Sym.PhotoLibrary, Kind.OUTLINE) },
                { MainButton(t(R.string.add_document), add, it, Sym.UploadFile) },
            )
        },
    ) {
        block {
            Figure(
                t(R.string.local_document_vault),
                t(R.string.files_n, all.size),
                t(R.string.vault_note, Actions.size(all.sumOf { it.bytes })),
            )
        }
        if (link == null)
            block {
                Rows(
                    *Drawer.entries
                        .map { x ->
                            val n = p.documents.count { it.kind in x.kinds }
                            val line: @Composable () -> Unit = {
                                Line(
                                    t(x.title),
                                    value = t(R.string.files_n, n),
                                    valueTone = if (n == 0) Tone.SOFT else Tone.PLAIN,
                                    tag = if (drawer == x) t(R.string.shown) else null,
                                    onClick = { f["g"] = if (drawer == x) "" else x.name },
                                )
                            }
                            line
                        }
                        .toTypedArray()
                )
            }
        block(gap = 12) { f.Text("q", null, hint = t(R.string.search_documents), last = true) }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.FolderOpen,
                    t(if (all.isEmpty()) R.string.no_documents_yet else R.string.no_matches),
                    t(R.string.no_documents_note),
                    actionIcon = null,
                )
            }
        else
            rows(l, { it.id }) { d ->
                Line(
                    if (d.private) t(R.string.private_paper) else d.title,
                    listOfNotNull(
                            d.kind.label(),
                            d.belongsTo(b, g).takeIf { !d.private },
                            Actions.size(d.bytes),
                            dayMonth(
                                java.time.Instant.ofEpochMilli(d.at)
                                    .atZone(java.time.ZoneId.systemDefault())
                                    .toLocalDate()
                            ),
                        )
                        .joinToString(" · "),
                    icon = if (d.private) Sym.Lock else Actions.icon(d),
                    iconTone = Tone.SOFT,
                    onClick = { go(Scr.S279, d.id) },
                )
            }
        if (link == null) {
            block(gap = 8) { SectionTitle(t(R.string.folders)) }
            block {
                Rows(
                    {
                        Line(t(R.string.marriage_registration_and_legal_pack), arrow = true, onClick = { go(Scr.S280) })
                    },
                    { Line(t(R.string.vendor_contracts_archive), arrow = true, onClick = { go(Scr.S281) }) },
                    { Line(t(R.string.jewellery_bills_and_hallmark_vault), arrow = true, onClick = { go(Scr.S282) }) },
                    { Line(t(R.string.guest_id_and_permit_folder), arrow = true, onClick = { go(Scr.S283) }) },
                )
            }
        }
    }
}

@Composable
private fun Viewer(id: String) {
    val go = LocalGo.current
    val m = model()
    val x = exports()
    val a = LocalActions.current
    val b = books()
    val g = guests()
    val p = papers() ?: return Loading(Scr.S279)
    val d = p.document(id)
    val unlock = LocalUnlock.current
    var open by rememberSaveable { mutableStateOf(false) }
    var edit by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf(false) }
    val shell = LocalShell.current
    val saved = t(R.string.saved)
    val failed = t(R.string.file_failed)
    val context = LocalContext.current
    val ask = t(R.string.open_private_paper)
    if (d == null)
        return Page(Scr.S279) {
            block {
                Empty(
                    Sym.FolderOpen,
                    t(R.string.err_not_found),
                    t(R.string.paper_is_gone),
                    t(R.string.local_document_vault),
                    null,
                ) {
                    go.instead(Scr.S279)
                }
            }
        }
    if (d.private && !open && unlock.hasScreenLock)
        return Page(
            Scr.S279,
            bottom = { MainButton(ask, { unlock.screenLock(ask) { open = true } }, icon = Sym.LockOpen) },
        ) {
            block { Figure(t(R.string.private_paper), d.kind.label(), t(R.string.private_paper_note)) }
        }
    val save =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(d.mime)) { u ->
            if (u != null) x.save(d, u) { ok -> shell.say(if (ok) saved else failed) }
        }
    val seen = d.mime == "application/pdf" || d.mime.startsWith("image/")
    val pages by produceState(if (seen) 1 else 0, d.id) { value = if (seen) x.pages(d).coerceAtLeast(1) else 0 }
    val gone =
        rememberAsk(t(R.string.delete_paper), t(R.string.delete_paper_note), t(R.string.delete), true) {
            m.run { a.documents?.remove(d) }
            go.back()
        }
    Page(
        Scr.S279,
        bottom = {
            ButtonPair(
                {
                    MainButton(
                        t(R.string.save_as),
                        {
                            a.leavingForPicker()
                            save.launch(
                                d.title +
                                    if ('.' in d.title.takeLast(5)) "" else "." + d.fileName.substringAfterLast('.')
                            )
                        },
                        it,
                        Sym.Download,
                        Kind.OUTLINE,
                    )
                },
                { MainButton(t(R.string.share_), { a.share(d) }, it, Sym.Share, Kind.DARK) },
            )
        },
    ) {
        block {
            Panel {
                Beside(gap = 0.dp) {
                    Caps(d.kind.label(), Modifier.weight(1f))
                    Tag(t(R.string.encrypted), Tone.GOOD)
                }
                Txt(d.title, Wl.type.titleL)
                Small(
                    listOfNotNull(
                            d.fileName.substringAfterLast('.').uppercase(),
                            Actions.size(d.bytes),
                            if (pages > 1) t(R.string.pages_n, pages) else null,
                        )
                        .joinToString(" · ")
                )
            }
        }
        if (pages > 0) for (n in 0 until pages) block(key = "page$n", gap = 8) { PageImage(d, n) }
        else
            block {
                Empty(
                    Actions.icon(d),
                    t(R.string.no_preview),
                    t(R.string.no_preview_note),
                    t(R.string.open_with),
                    null,
                ) {
                    a.view(d)
                }
            }
        block {
            Rows(
                d.belongsTo(b, g)?.let { n ->
                    {
                        Line(
                            t(R.string.belongs_to_),
                            n,
                            plainSub = true,
                            icon = Sym.Link,
                            iconTone = Tone.SOFT,
                            onClick = {
                                when (d.linkKind) {
                                    "expense" -> go(Scr.S082, d.linkId)
                                    "vendor" -> go(Scr.S119, d.linkId)
                                    "ceremony" -> go(Scr.S044, d.linkId)
                                    "payment" -> go(Scr.S093, d.linkId)
                                    "gift" -> go(Scr.S225, d.linkId)
                                    "household" -> go(Scr.S144, d.linkId)
                                }
                            },
                        )
                    }
                },
                {
                    Line(
                        t(R.string.name_and_kind),
                        icon = Sym.Edit,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { edit = true },
                    )
                },
                if (d.text.isNotBlank())
                    ({
                        Line(
                            t(R.string.text_on_the_paper),
                            icon = Sym.TextSnippet,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = { text = true },
                        )
                    })
                else null,
                {
                    Line(
                        t(R.string.open_with),
                        icon = Sym.OpenInNew,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { a.view(d) },
                    )
                },
                if (d.mime == "application/pdf")
                    ({
                        Line(
                            t(R.string.print_),
                            icon = Sym.Print,
                            iconTone = Tone.SOFT,
                            arrow = true,
                            onClick = {
                                a.leavingForPicker()
                                x.print(context, d)
                            },
                        )
                    })
                else null,
                { Line(t(R.string.delete_paper), icon = Sym.Delete, iconTone = Tone.SOFT, onClick = gone) },
            )
        }
        block { Small("SHA-256 " + d.sha256.chunked(16).joinToString(" ")) }
    }
    if (edit) {
        val f =
            rememberForm("doc${d.id}") {
                mapOf("title" to d.title, "kind" to d.kind.name, "private" to if (d.private) "1" else "0")
            }
        Sheet(t(R.string.name_and_kind), { edit = false }) {
            ClosedNote()
            f.Text("title", t(R.string.name), last = true)
            f.Pick("kind", t(R.string.kind), DocKind.entries.map { Option(it.name, it.label()) })
            f.Toggle("private", t(R.string.private_paper), t(R.string.private_paper_note))
            f.OtherIssues("title")
            MainButton(
                t(R.string.save),
                {
                    m.send(f, { edit = false }) { w, op ->
                        m.registry.save(
                            w,
                            op,
                            d.copy(
                                title = f["title"].trim(),
                                kind = f.enum("kind", d.kind),
                                private = f.flag("private"),
                            ),
                        )
                    }
                },
                icon = Sym.Check,
                kind = Kind.DARK,
                busy = m.busy,
            )
        }
    }
    if (text)
        Sheet(t(R.string.text_on_the_paper), { text = false }) {
            val copied = t(R.string.copied)
            androidx.compose.foundation.text.selection.SelectionContainer {
                Column(Modifier.heightIn(max = 460.dp).then(Modifier)) {
                    androidx.compose.foundation.lazy.LazyColumn { item { Txt(d.text, Wl.type.body) } }
                }
            }
            MainButton(
                t(R.string.copy_result),
                {
                    a.copy(d.text)
                    shell.say(copied)
                },
                icon = Sym.ContentCopy,
                kind = Kind.OUTLINE,
            )
        }
}

/** One page. Two fingers make it larger; the button does the same for whoever can't use two. */
@Composable
private fun PageImage(d: Document, n: Int) {
    val a = LocalActions.current
    val image by produceState<android.graphics.Bitmap?>(null, d.id, n) { value = a.documents?.picture(d, 1_800, n) }
    var size by remember { mutableFloatStateOf(1f) }
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }
    val state = rememberTransformableState { z, p, _ ->
        size = (size * z).coerceIn(1f, 5f)
        if (size == 1f) {
            x = 0f
            y = 0f
        } else {
            x += p.x
            y += p.y
        }
    }
    val i = image
    Box(
        Modifier.fillMaxWidth()
            .then(if (i != null) Modifier.aspectRatio(i.width / i.height.toFloat()) else Modifier.height(280.dp))
            .clip(Radius.field)
            .background(if (i != null) Color.White else Wl.color.tone)
            .transformable(state, canPan = { size > 1f }),
        Alignment.Center,
    ) {
        if (i == null) Icon(Actions.icon(d), 28.dp, Wl.color.soft)
        else
            Image(
                i.asImageBitmap(),
                d.title + " " + (n + 1),
                Modifier.fillMaxSize().graphicsLayer {
                    val mx = size.let { (it - 1) * this.size.width / 2 }
                    val my = size.let { (it - 1) * this.size.height / 2 }
                    scaleX = size
                    scaleY = size
                    translationX = x.coerceIn(-mx, mx)
                    translationY = y.coerceIn(-my, my)
                },
            )
        if (i != null)
            Box(Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                RoundButton(
                    if (size > 1f) Sym.ZoomOut else Sym.ZoomIn,
                    t(if (size > 1f) R.string.smaller else R.string.larger),
                    {
                        if (size > 1f) {
                            size = 1f
                            x = 0f
                            y = 0f
                        } else size = 2f
                    },
                )
            }
    }
}

private val PACK =
    ListSpec(
        "regpack",
        R.string.paper_or_permit,
        listOf(
            field(Field.What.TITLE, R.string.which_paper, true),
            field(Field.What.PERSON, R.string.whose),
            field(Field.What.DETAIL, R.string.note),
        ),
        listOf(
            ListState("open", R.string.missing_, Tone.WARN),
            ListState("ok", R.string.ready, Tone.GOOD, true),
            ListState("after", R.string.after_the_wedding, Tone.SOFT),
        ),
    )

/** What a registrar usually asks for. The law and the office decide, not this list, and it says so. */
@Composable
private fun RegistrationPack() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S280)
    val p = papers() ?: return Loading(Scr.S280)
    val pl = plans() ?: return Loading(Scr.S280)
    val edit = rememberRegister(PACK, m)
    val l = pl.list(PACK.name)
    val ready = l.count { PACK.isDone(it) }
    val usual =
        listOf(
                R.string.proof_of_age,
                R.string.proof_of_identity,
                R.string.proof_of_address,
                R.string.passport_photos,
                R.string.witness_ids,
                R.string.invitation_card,
                R.string.ceremony_certificate,
                R.string.marriage_photo,
            )
            .map { t(it) }
    Page(Scr.S280, bottom = { MainButton(t(R.string.paper_or_permit), edit::add, icon = Sym.Add) }) {
        block {
            Figure(
                t(R.string.universal_legal_filing_checklist),
                "$ready / ${l.size}",
                t(R.string.registration_note),
                unit = t(R.string.ready),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Badge,
                    t(R.string.nothing_here_yet),
                    t(R.string.registration_empty),
                    t(R.string.start_with_the_usual),
                    Sym.PlaylistAdd,
                ) {
                    m.send { w, op ->
                        m.registry.saveAll(
                            w,
                            op,
                            usual.mapIndexed { i, n ->
                                RegisterLine(
                                    newId(),
                                    w,
                                    b.wedding.mode.defaultSide,
                                    PACK.name,
                                    n,
                                    state = if (i >= 6) "after" else "open",
                                    position = i,
                                )
                            },
                        )
                    }
                }
            }
        else
            cards(l, { it.id }) { x ->
                val s = PACK.state(x)!!
                val d = p.of("regpack", x.id)
                val attach =
                    a.pickDocument("regpack", x.id, DocKind.REGISTRATION) {
                        m.send { w, op -> m.registry.save(w, op, x.copy(state = "ok", done = true)) }
                    }
                Panel(padding = PaddingValues(12.dp), onClick = { edit.open(x) }) {
                    Beside {
                        Column(Modifier.weight(1f)) {
                            Txt(x.title, Wl.type.labelL)
                            PACK.about(x).let { if (it.isNotBlank()) Small(it) }
                        }
                        Tag(t(s.label), s.tone)
                    }
                    Chips {
                        d.forEach { doc ->
                            SmallButton(doc.title.take(24), { go(Scr.S279, doc.id) }, icon = Actions.icon(doc))
                        }
                        SmallButton(t(R.string.attach_), attach, icon = Sym.AttachFile, kind = Kind.OUTLINE)
                    }
                }
            }
        block { m.Refusal() }
        block {
            Rows(
                { Line(t(R.string.nikahnama_and_other_records), arrow = true, onClick = { go(Scr.S341) }) },
                { Line(t(R.string.papers_and_permits), arrow = true, onClick = { go(Scr.S262) }) },
            )
        }
        block { Note(t(R.string.ask_your_registrar), Sym.Info, Tone.INFO) }
    }
}

@Composable
private fun Contracts() {
    val go = LocalGo.current
    val b = books() ?: return Loading(Scr.S281)
    val p = papers() ?: return Loading(Scr.S281)
    val l = b.contracts.sortedWith(compareBy({ it.status }, { it.title }))
    fun doc(c: Contract) =
        p.document(c.documentId) ?: p.of("vendor", c.vendorId).firstOrNull { it.kind == DocKind.CONTRACT }
    val without = l.count { it.status.binds && doc(it) == null }
    Page(Scr.S281) {
        block {
            Figure(
                t(R.string.signed_agreements),
                t(R.string.contracts_n, l.count { it.status.binds }),
                t(R.string.contracts_note, without),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Contract,
                    t(R.string.no_contracts),
                    t(R.string.no_contracts_note),
                    t(R.string.vendors),
                    null,
                ) {
                    go(Scr.S116)
                }
            }
        else
            rows(l, { it.id }) { c ->
                val d = doc(c)
                Line(
                    b.vendor(c.vendorId)?.name.orEmpty(),
                    listOfNotNull(c.title, rs(c.agreed), c.signedOn?.let { day(it) }).joinToString(" · "),
                    plainSub = true,
                    tag =
                        t(
                            when (c.status) {
                                ContractStatus.DRAFT -> R.string.draft
                                ContractStatus.SIGNED -> R.string.signed
                                ContractStatus.COMPLETED -> R.string.completed
                                ContractStatus.CANCELLED -> R.string.cancelled
                            }
                        ),
                    tagTone =
                        if (c.status.binds) Tone.GOOD
                        else if (c.status == ContractStatus.CANCELLED) Tone.BAD else Tone.WARN,
                    onClick = { go(Scr.S123, c.vendorId) },
                    trailing =
                        if (d != null)
                            ({ RoundButton(Actions.icon(d), t(R.string.look), { go(Scr.S279, d.id) }, edge = false) })
                        else null,
                )
            }
    }
}

@Composable
private fun Hallmarks() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S282)
    val x = things() ?: return Loading(Scr.S282)
    val p = papers() ?: return Loading(Scr.S282)
    val l = x.jewellery.filter { it.status != ShoppingStatus.RETURNED }.sortedBy { it.name }
    fun docs(j: Jewellery) =
        (p.of("jewellery", j.id) +
                listOfNotNull(p.document(j.documentId)) +
                j.expenseId?.let { p.of("expense", it) }.orEmpty() +
                listOfNotNull(j.expenseId?.let(b::expense)?.documentId?.let(p::document)))
            .distinctBy { it.id }
    Page(
        Scr.S282,
        bottom = { MainButton(t(R.string.jewellery), { go(Scr.S169) }, icon = Sym.Diamond, kind = Kind.OUTLINE) },
    ) {
        block {
            Figure(
                t(R.string.bis_huid_and_bullion_invoices),
                t(R.string.files_n, l.sumOf { docs(it).size }),
                t(R.string.hallmarks_note),
            )
        }
        if (l.isEmpty())
            block {
                Empty(
                    Sym.Diamond,
                    t(R.string.no_jewellery),
                    t(R.string.no_jewellery_note),
                    t(R.string.jewellery),
                    null,
                ) {
                    go(Scr.S169)
                }
            }
        else
            cards(l, { it.id }) { j ->
                val d = docs(j)
                val attach = a.pickDocument("jewellery", j.id, DocKind.BILL)
                Panel(padding = PaddingValues(12.dp)) {
                    Beside {
                        Column(Modifier.weight(1f)) {
                            Txt(j.name, Wl.type.labelL)
                            Small(
                                listOfNotNull(
                                        if (j.netMg > 0) Format.qty(Qty(j.netMg), Dimension.WEIGHT, LocalLang.current)
                                        else null,
                                        j.huid.ifBlank { null }?.let { "HUID $it" },
                                    )
                                    .joinToString(" · ")
                                    .ifBlank { "—" }
                            )
                        }
                        Tag(
                            if (j.huid.isNotBlank()) t(R.string.huid_noted_)
                            else if (j.metal == Metal.GOLD) t(R.string.huid_missing) else t(R.string.no_huid_needed),
                            if (j.huid.isNotBlank()) Tone.GOOD
                            else if (j.metal == Metal.GOLD && !j.family) Tone.WARN else Tone.SOFT,
                        )
                    }
                    Chips {
                        d.forEach { doc ->
                            SmallButton(doc.title.take(24), { go(Scr.S279, doc.id) }, icon = Actions.icon(doc))
                        }
                        SmallButton(t(R.string.attach_), attach, icon = Sym.AttachFile, kind = Kind.OUTLINE)
                    }
                }
            }
        block { m.Refusal() }
    }
}

/**
 * Copies of other people's identity cards are the most sensitive thing in here, so they are easy to get rid of, and go
 * by themselves if the user wants.
 */
@Composable
private fun GuestIds() {
    val go = LocalGo.current
    val m = model()
    val a = LocalActions.current
    val b = books() ?: return Loading(Scr.S283)
    val g = guests() ?: return Loading(Scr.S283)
    val p = papers() ?: return Loading(Scr.S283)
    val x = things()
    val prefs = prefs()
    val ids = p.documents.filter { it.kind == DocKind.IDENTITY && it.linkKind == "household" }
    val need =
        x?.stays
            .orEmpty()
            .filter { it.status != StayStatus.CANCELLED }
            .mapNotNull { g.household(it.householdId) }
            .distinctBy { it.id }
    val have = ids.mapNotNull { it.linkId }.toSet()
    val permits = plans()?.list("permits").orEmpty()
    var pick by rememberSaveable { mutableStateOf<String?>(null) }
    val take = a.pickPhotos("household", pick, DocKind.IDENTITY)
    LaunchedEffect(pick) {
        if (pick != null) {
            take()
            pick = null
        }
    }
    val auto = "ids.keep" !in prefs.flags
    val all =
        rememberAsk(t(R.string.delete_all_ids), t(R.string.delete_all_ids_note, ids.size), t(R.string.delete), true) {
            m.run { ids.forEach { a.documents?.remove(it) } }
        }
    Page(Scr.S283) {
        block {
            Figure(
                t(R.string.hotel_kyc_and_municipal_permits),
                "${need.count { it.id in have }} / ${need.size}",
                t(R.string.guest_ids_note),
                unit = t(R.string.ids),
            )
        }
        block {
            Rows({
                SwitchLine(
                    t(R.string.delete_ids_by_itself),
                    auto,
                    { on -> m.choose { q -> q.copy(flags = if (on) q.flags - "ids.keep" else q.flags + "ids.keep") } },
                    t(R.string.delete_ids_by_itself_note),
                )
            })
        }
        if (need.isEmpty() && ids.isEmpty())
            block { Empty(Sym.Badge, t(R.string.no_ids), t(R.string.no_ids_note), actionIcon = null) }
        else
            rows(need, { it.id }) { h ->
                val n = ids.count { it.linkId == h.id }
                Line(
                    h.name,
                    x?.stays
                        ?.firstOrNull { it.householdId == h.id }
                        ?.let { s -> x.rooms.find { it.id == s.roomId }?.number },
                    value = if (n > 0) t(R.string.files_n, n) else null,
                    valueTone = Tone.GOOD,
                    tag = if (n == 0) t(R.string.missing_) else null,
                    tagTone = Tone.WARN,
                    onClick = { if (n > 0) go(Scr.S279, "f:household:${h.id}") else pick = h.id },
                    trailing = { RoundButton(Sym.AddAPhoto, t(R.string.attach_), { pick = h.id }, edge = false) },
                )
            }
        if (permits.isNotEmpty()) {
            block(gap = 8) { SectionTitle(t(R.string.papers_and_permits)) }
            rows(permits, { "p" + it.id }) { r ->
                Line(
                    r.title,
                    r.detail,
                    tag =
                        if (r.state == "ok") t(R.string.approved)
                        else if (r.state == "filed") t(R.string.handed_in) else t(R.string.open_),
                    tagTone = if (r.state == "ok") Tone.GOOD else Tone.WARN,
                    onClick = { go(Scr.S262) },
                )
            }
        }
        if (ids.isNotEmpty()) block { LinkText(t(R.string.delete_all_ids), all) }
    }
}
