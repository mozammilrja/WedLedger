package com.wedledger.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wedledger.core.data.Hub
import com.wedledger.core.data.Papers
import com.wedledger.core.data.Plans
import com.wedledger.core.data.Prefs
import com.wedledger.core.data.Things
import com.wedledger.core.designsystem.*
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.localization.R
import com.wedledger.core.model.GuestBook
import com.wedledger.core.model.Wedding
import com.wedledger.core.model.WeddingStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.StateFlow

/** What the frame of the app offers to every screen. */
class Shell(
    val switchLanguage: () -> Unit,
    val switchTheme: () -> Unit,
    val showAmounts: () -> Unit = {},
    /** A short message at the bottom, with an optional way back. */
    val say: (text: String, action: String?, onAction: () -> Unit) -> Unit,
) {
    fun say(text: String) = say(text, null) {}
}

enum class AccountLocation {
    WELCOME,
    SETTINGS,
    BACKUP,
}

val LocalAccountEntry = staticCompositionLocalOf<@Composable (AccountLocation) -> Unit> { {} }

/** How the books stand towards a cloud. The offline edition knows only the first. */
enum class Standing(val label: Int, val tone: Tone) {
    LOCAL(R.string.private_offline, Tone.GOOD),
    SYNCED(R.string.synced_private, Tone.GOOD),
    WAITING(R.string.waiting_to_sync, Tone.WARN),
    TROUBLE(R.string.sync_needs_you, Tone.BAD),
}

val LocalStanding = staticCompositionLocalOf { Standing.LOCAL }

/** Whether this edition has pages for an account, for syncing and for a shared ledger. */
val LocalCloudPages = staticCompositionLocalOf { false }
val LocalShell = staticCompositionLocalOf { Shell({}, {}, {}, { _, _, _ -> }) }

/** The phone's notifications, as far as screens have to know about them. */
class Notifications(
    val allowed: () -> Boolean,
    val test: () -> Unit,
    /** Sets the next alarm again after something changed. */
    val refresh: () -> Unit,
    val settings: () -> Unit,
    /** What Android makes of each kind of reminder. */
    val channels: () -> List<Bell> = { emptyList() },
    val channel: (String) -> Unit = {},
)

/** One of Android's notification channels: its text and how loud the user let it be, from 0 (off) to 4 (loud). */
class Bell(val id: String, val name: Int, val level: Int)

val LocalNotifications = staticCompositionLocalOf { Notifications({ true }, {}, {}, {}) }
val LocalHub = staticCompositionLocalOf<Hub> { error("no hub") }

@Composable fun <T> StateFlow<T>.now(): T = collectAsStateWithLifecycle().value

@Composable fun books(): Books? = LocalHub.current.books.now()

@Composable fun kitchen(): Kitchen? = LocalHub.current.kitchen.now()

@Composable fun guests(): GuestBook? = LocalHub.current.guests.now()

@Composable fun plans(): Plans? = LocalHub.current.plans.now()

@Composable fun things(): Things? = LocalHub.current.things.now()

@Composable fun papers(): Papers? = LocalHub.current.papers.now()

@Composable fun weddings(): List<Wedding>? = LocalHub.current.weddings.now()

@Composable fun prefs(): Prefs = LocalHub.current.prefs.now() ?: Prefs()

@Composable fun today(): LocalDate = LocalHub.current.today.now()

/** Room below a block, but none when the block turned out to be empty, such as a warning that doesn't apply. */
private fun Modifier.gapBelow(gap: Int) = layout { m, c ->
    val p = m.measure(c)
    layout(p.width, if (p.height == 0) 0 else p.height + gap.dp.roundToPx()) { p.place(0, 0) }
}

/**
 * Builds a page from blocks with the design's spacing. Lists are drawn row by row, so thousands of entries scroll
 * smoothly.
 */
class PageScope internal constructor(private val list: LazyListScope) {
    fun block(key: Any? = null, gap: Int = 16, content: @Composable () -> Unit) =
        list.item(key) { Box(Modifier.fillMaxWidth().gapBelow(gap)) { content() } }

    fun <T> rows(items: List<T>, key: (T) -> Any, gap: Int = 16, row: @Composable (T) -> Unit) =
        list.itemsIndexed(items, { _, x -> key(x) }) { i, x ->
            Box(Modifier.padding(bottom = if (i == items.lastIndex) gap.dp else 0.dp)) {
                Box(Modifier.cardSlice(i, items.size)) { row(x) }
            }
        }

    /** Separate cards below each other. */
    fun <T> cards(items: List<T>, key: (T) -> Any, gap: Int = 8, card: @Composable (T) -> Unit) =
        list.itemsIndexed(items, { _, x -> key(x) }) { i, x ->
            Box(Modifier.padding(bottom = if (i == items.lastIndex) 16.dp else gap.dp)) { card(x) }
        }
}

/**
 * The header shows the [title], or a small badge: how far a guided path is ("2/3" in [state]), otherwise that these
 * books are private. The main action and the tabs sit below the scrolling content.
 */
@Composable
fun Page(
    scr: Scr,
    title: String? = null,
    state: String? = null,
    back: (() -> Unit)? = LocalGo.current::back,
    close: Boolean = false,
    /** With the red dot and the app's name, on the screens a tab opens. */
    brand: Boolean = false,
    tabs: Boolean = scr.tab != null,
    list: LazyListState = rememberLazyListState(),
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    center: Boolean = false,
    content: PageScope.() -> Unit,
) =
    Frame(scr, if (brand) "WedLedger" else title, state, back, close, tabs, bottom, brand) { inner ->
        LazyColumn(
            inner.fillMaxSize(),
            list,
            PaddingValues(16.dp, if (tabs) 16.dp else 8.dp, 16.dp, 8.dp),
            verticalArrangement = if (center) Arrangement.Center else Arrangement.Top,
        ) {
            PageScope(this).content()
        }
    }

/** The frame alone, for screens that don't scroll, like the camera. */
@Composable
fun Frame(
    scr: Scr,
    title: String? = null,
    state: String? = null,
    back: (() -> Unit)? = null,
    close: Boolean = false,
    tabs: Boolean = false,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    brand: Boolean = false,
    content: @Composable (Modifier) -> Unit,
) {
    val name = scr.title
    FeltWhen(model().refusals.takeIf { it > 0 }, HapticFeedbackType.Reject)
    Column(
        Modifier.fillMaxSize()
            .background(Wl.color.surface)
            .semantics {
                paneTitle = title ?: name
                testTagsAsResourceId = true
                testTag = "screen-${scr.id}"
            }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 560.dp).weight(1f)) {
            LimitedLetters(1.3f) { Header(title, state, back, close, brand) }
            if (tabs) Rule()
            state?.let(STEP::matchEntire)?.destructured?.let { (at, of) ->
                if (of.toInt() > 3) {
                    val part = at.toFloat() / of.toInt()
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Meter(part to if (part >= 1f) Tone.GOOD else Tone.BAD)
                    }
                }
            }
            content(Modifier.weight(1f))
            if (bottom != null)
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .then(
                            if (tabs) Modifier.windowInsetsPadding(keyboard())
                            else
                                Modifier.windowInsetsPadding(
                                    keyboard().union(WindowInsets.navigationBars).only(WindowInsetsSides.Bottom)
                                )
                        )
                ) {
                    Rule()
                    Column(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(8.dp), content = bottom)
                }
        }
        if (tabs) TabBar(scr.tab ?: Tab.entries.find { it.start == scr } ?: Tab.HOME)
    }
}

/**
 * The room the keyboard takes. With a keyboard plugged in, Android 12 can report the hidden one on the screen as high
 * as the whole window, and a page that made room for it would be empty. No keyboard leaves less than a quarter free.
 */
@Composable
private fun keyboard(): WindowInsets {
    val ime = WindowInsets.ime
    val most = LocalWindowInfo.current.containerSize.height * 3 / 4
    return remember(ime, most) {
        object : WindowInsets {
            override fun getLeft(density: Density, layoutDirection: LayoutDirection) = 0

            override fun getTop(density: Density) = 0

            override fun getRight(density: Density, layoutDirection: LayoutDirection) = 0

            override fun getBottom(density: Density) = ime.getBottom(density).takeIf { it <= most } ?: 0
        }
    }
}

/** "3/10": which step of how many. The three pages of the introduction draw their own. */
private val STEP = Regex("""(\d+)/(\d+)""")

@Composable
private fun Header(title: String?, state: String?, back: (() -> Unit)?, close: Boolean, brand: Boolean) =
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        if (back != null)
            RoundButton(if (close) Sym.Close else Sym.ArrowBack, t(if (close) R.string.close else R.string.back), back)
        if (brand) BrandEmblem(32.dp)
        val go = LocalGo.current
        val cloud = brand && LocalCloudPages.current
        Column(
            Modifier.weight(1f)
                .then(
                    if (cloud)
                        Modifier.heightIn(min = 48.dp).clip(Radius.small).clickable(role = Role.Button) { go(Scr.SY01) }
                    else Modifier
                ),
            Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            if (title != null) Txt(title, Wl.type.headlineS, maxLines = 2)
            if (brand) {
                val now = LocalStanding.current
                Row(Modifier, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(now.tone.ink(), Radius.pill))
                    Txt(t(now.label), Wl.type.label, now.tone.ink(), maxLines = 1)
                }
            } else if (state != null) {
                val step = STEP.matchEntire(state)?.destructured
                Tag(
                    if (step == null) state else step.let { (at, of) -> t(R.string.step_n_of_m, at, of) },
                    if (step == null) Tone.PLAIN else Tone.WARN,
                    plain = true,
                )
            } else if (title == null) StatusPill(t(R.string.private_ledger))
        }
        HeaderButtons()
    }

@Composable
fun HeaderButtons() =
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val shell = LocalShell.current
        val say = t(R.string.switch_language)
        Box(
            Modifier.heightIn(min = 48.dp)
                .clip(Radius.pill)
                .background(Wl.color.card)
                .border(1.dp, Wl.color.hairline, Radius.pill)
                .clickable(role = Role.Button, onClick = shell.switchLanguage)
                .semantics { contentDescription = say }
                .padding(horizontal = 12.dp),
            Alignment.Center,
        ) {
            Txt("EN / हिन्दी", Wl.type.labelM, maxLines = 1)
        }
        if (LocalAmounts.current.hidden) RoundButton(Sym.VisibilityOff, t(R.string.show_amounts), shell.showAmounts)
        RoundButton(Sym.Contrast, t(R.string.switch_theme), shell.switchTheme)
    }

@Composable
private fun TabBar(now: Tab) {
    val go = LocalGo.current
    val names = listOf(R.string.home, R.string.events, R.string.ledger, R.string.scan, R.string.more)
    Column(
        Modifier.fillMaxWidth()
            .background(Wl.color.card)
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Five names share the width of the phone, so their letters grow only so far. Icon and place help to find them.
        Rule()
        LimitedLetters(1.2f) {
            Row(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                Tab.entries.forEachIndexed { i, x ->
                    val on = x == now
                    val ink = if (on) Wl.color.primary else Wl.color.soft
                    Column(
                        Modifier.weight(1f)
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Tab) { go.tab(x) }
                            .semantics(true) { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }
                            .padding(vertical = 4.dp),
                        Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        Alignment.CenterHorizontally,
                    ) {
                        Icon(x.icon, 16.dp, ink)
                        Txt(t(names[i]), Wl.type.tab, ink, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Shown while the records are read, in the shape of what is coming. If there is no wedding at all, says how to begin.
 */
@Composable
fun Loading(scr: Scr, title: String? = null) {
    val none = weddings()?.isEmpty() == true
    val go = LocalGo.current
    Page(scr, title) {
        if (none)
            block {
                Empty(
                    Sym.AccountBalanceWallet,
                    t(R.string.no_wedding_title),
                    t(R.string.no_wedding_note),
                    t(R.string.create_your_first_wedding),
                ) {
                    go(Scr.S017)
                }
            }
        else {
            block {
                Bones(0.35f, 12)
            }
            block {
                Panel {
                    Bones(0.4f, 12)
                    Bones(0.7f, 40)
                    Bones(0.9f, 14)
                }
            }
            block {
                Rows(
                    *Array(4) {
                        {
                            Row(Modifier.padding(12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                                    Bones(0.6f, 14)
                                    Bones(0.4f, 10)
                                }
                                Box(Modifier.width(64.dp)) { Bones(1f, 14) }
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun Bones(width: Float, height: Int) =
    Box(Modifier.fillMaxWidth(width).height(height.dp).background(Wl.color.tone, Radius.small))

@Composable
fun Empty(
    icon: String,
    title: String,
    note: String,
    action: String? = null,
    actionIcon: String? = Sym.Add,
    onAction: () -> Unit = {},
) =
    Panel(padding = PaddingValues(24.dp), gap = 12.dp) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp).background(Wl.color.tone, Radius.tile), Alignment.Center) {
                Icon(icon, 26.dp, Wl.color.soft)
            }
            Txt(title, Wl.type.titleL, align = androidx.compose.ui.text.style.TextAlign.Center)
            Txt(note, Wl.type.body, Wl.color.soft, align = androidx.compose.ui.text.style.TextAlign.Center)
        }
        if (action != null) MainButton(action, onAction, icon = actionIcon)
    }

/** Books that are closed can be read but not changed; every form says so before anybody types. */
@Composable
fun ClosedNote() {
    if (books()?.wedding?.status.let { it != null && it != WeddingStatus.ACTIVE })
        Note(t(R.string.wedding_closed), Sym.Lock, Tone.WARN)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    title: String,
    onClose: () -> Unit,
    /** Off when a [SheetForm] or a list inside scrolls by itself. */
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) =
    ModalBottomSheet(
        onClose,
        sheetState = rememberModalBottomSheetState(true),
        containerColor = Wl.color.card,
        contentColor = Wl.color.text,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        scrimColor = androidx.compose.ui.graphics.Color(0x99000000),
    ) {
        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(keyboard()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            Txt(title, Wl.type.titleL)
            if (scroll)
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    Arrangement.spacedBy(12.dp),
                    content = content,
                )
            else content()
        }
    }

/**
 * The fields of a longer sheet. They get the room that title, buttons and keyboard leave, and scroll within it, so the
 * button below stays in sight.
 */
@Composable
fun ColumnScope.SheetForm(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(12.dp),
        content = content,
    )

@Composable
fun Ask(
    title: String,
    note: String,
    yes: String,
    onYes: () -> Unit,
    onClose: () -> Unit,
    danger: Boolean = false,
    more: (@Composable ColumnScope.() -> Unit)? = null,
) =
    AlertDialog(
        onClose,
        {
            SmallButton(
                yes,
                {
                    onClose()
                    onYes()
                },
                kind = if (danger) Kind.PRIMARY else Kind.DARK,
            )
        },
        dismissButton = { SmallButton(t(R.string.cancel), onClose, kind = Kind.OUTLINE) },
        title = { Txt(title, Wl.type.titleL) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Txt(note, Wl.type.body, Wl.color.soft)
                more?.invoke(this)
            }
        },
        containerColor = Wl.color.card,
        shape = Radius.card,
    )

/** For a button that needs a second look first: `val ask = remember…; ask { … }`. */
@Composable
fun rememberAsk(title: String, note: String, yes: String, danger: Boolean = false, onYes: () -> Unit): () -> Unit {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) Ask(title, note, yes, onYes, { open = false }, danger)
    return { open = true }
}
