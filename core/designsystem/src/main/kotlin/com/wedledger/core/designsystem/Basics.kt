package com.wedledger.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wedledger.core.model.Lang

/** What a colour says. The same words for tags, amounts, bars and buttons. */
enum class Tone {
    PLAIN,
    SOFT,
    GOOD,
    WARN,
    BAD,
    INFO,
    DARK,
    ACCENT,
    /** The colour of the house, for figures that matter without being wrong. */
    PRIMARY,
}

@Composable
fun Tone.ink(): Color =
    with(Wl.color) {
        when (this@ink) {
            Tone.PLAIN,
            Tone.DARK -> text
            Tone.SOFT -> soft
            Tone.GOOD -> good
            Tone.WARN -> warn
            Tone.BAD -> bad
            Tone.INFO -> info
            Tone.ACCENT -> tertiary
            Tone.PRIMARY -> primary
        }
    }

@Composable
fun Txt(
    text: String,
    style: TextStyle = Wl.type.body,
    color: Color = Wl.color.text,
    modifier: Modifier = Modifier,
    /** Only for letters of the usual size. Whoever sets them large gets the whole text. */
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
) =
    androidx.compose.material3.Text(
        LocalAmounts.current.of(text),
        modifier,
        color,
        style = style,
        maxLines = if (largeLetters()) Int.MAX_VALUE else maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
    )

/**
 * Whether the user set the phone's letters clearly larger than usual. Things that stand side by side then go below each
 * other.
 */
@Composable fun largeLetters() = LocalDensity.current.fontScale >= 1.25f

/**
 * Letters inside grow with the user's setting only up to [most]: for places where every word needs its own line, like
 * the five tabs or the keys of the PIN.
 */
@Composable
fun LimitedLetters(most: Float, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    if (d.fontScale <= most) content()
    else
        androidx.compose.runtime.CompositionLocalProvider(
            LocalDensity provides androidx.compose.ui.unit.Density(d.density, most),
            content = content,
        )
}

/**
 * Things side by side. When the letters are so large that a word would break, whatever doesn't fit goes to the next
 * line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Beside(
    modifier: Modifier = Modifier,
    gap: Dp = 8.dp,
    align: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit,
) =
    if (largeLetters())
        FlowRow(
            modifier.fillMaxWidth(),
            Arrangement.spacedBy(gap),
            Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = align,
        ) {
            content()
        }
    else Row(modifier.fillMaxWidth(), Arrangement.spacedBy(gap), align, content)

/** Small capitals above a card or a field. Hindi has no capitals and is easier to read in the text font. */
@Composable
fun Caps(text: String, modifier: Modifier = Modifier, color: Color = Wl.color.soft, maxLines: Int = 3) =
    Txt(
        if (Wl.lang == Lang.EN) text.uppercase(java.util.Locale.ROOT) else text,
        Wl.type.capsWide,
        color,
        modifier,
        maxLines,
    )

/** A quiet line in the colour of the house above an editorial heading. */
@Composable
fun Overline(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Txt(
        if (Wl.lang == Lang.EN) text.uppercase(java.util.Locale.ROOT) else text,
        Wl.type.overline,
        Wl.color.primary,
        modifier,
        align = align,
    )

/** The small monospaced line under a title: dates, places, numbers. */
@Composable
fun Small(
    text: String,
    color: Color = Wl.color.soft,
    modifier: Modifier = Modifier,
    maxLines: Int = 6,
    align: TextAlign? = null,
) =
    Txt(
        if (Wl.lang == Lang.EN) text.uppercase(java.util.Locale.ROOT) else text,
        if (Wl.lang == Lang.EN) Wl.type.caps else Wl.type.label,
        color,
        modifier,
        maxLines,
        align,
    )

/** A named value: the name in grey, the value on the right. */
@Composable
fun Fact(name: String, value: String?, tone: Tone = Tone.PLAIN, mono: Boolean = true, onClick: (() -> Unit)? = null) =
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp)
                else Modifier
            )
            .padding(12.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        val shown = value?.ifBlank { null } ?: "—"
        val style = if (mono) Wl.type.mono else Wl.type.body
        if (largeLetters())
            Column(Modifier.weight(1f)) {
                Txt(name, Wl.type.labelL, Wl.color.soft)
                Txt(shown, style, tone.ink())
            }
        else {
            Txt(name, Wl.type.labelL, Wl.color.soft, Modifier.weight(1f))
            Txt(shown, style, tone.ink(), Modifier.weight(1.2f), align = TextAlign.End)
        }
        if (onClick != null) Icon(Sym.ChevronRight, 16.dp, Wl.color.soft)
    }

@Composable
fun Icon(
    symbol: String,
    size: Dp = 18.dp,
    color: Color = Wl.color.text,
    filled: Boolean = false,
    label: String? = null,
    modifier: Modifier = Modifier,
) {
    val sp = with(LocalDensity.current) { size.toSp() }
    // Icons are a picture for the eye only, unless they say something the text next to them doesn't.
    androidx.compose.foundation.text.BasicText(
        symbol,
        modifier.size(size).clearAndSetSemantics { if (label != null) contentDescription = label },
        TextStyle(
            color = color,
            fontSize = sp,
            lineHeight = sp,
            fontFamily = LocalFaces.current.let { if (filled) it.iconsFilled else it.icons },
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(false),
        ),
        softWrap = false,
    )
}

/** Two linked rings under an arch of leaves. It stands for no single faith. */
@Composable
fun BrandEmblem(size: Dp, modifier: Modifier = Modifier) =
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(R.drawable.brand_emblem),
        null,
        modifier.size(size).clip(CircleShape).border(1.dp, Wl.color.gold, CircleShape),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
    )

/** One of the design's own pictures. They only decorate, so a screen reader passes over them. */
@Composable
fun Illustration(id: Int, modifier: Modifier = Modifier) =
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(id),
        null,
        modifier,
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
    )

/** The small badge in a header that says how things stand: a green dot and a few words. */
@Composable
fun StatusPill(text: String, modifier: Modifier = Modifier, tone: Tone = Tone.GOOD) =
    Row(
        modifier
            .background(if (Wl.color.dark) Wl.color.tone else Wl.color.low, Radius.pill)
            .border(1.dp, Wl.color.hairline, Radius.pill)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(tone.ink(), CircleShape))
        Txt(text, Wl.type.label, Wl.color.soft, maxLines = 1)
    }

@Composable
fun Tag(text: String, tone: Tone = Tone.SOFT, modifier: Modifier = Modifier, plain: Boolean = false) {
    val c = Wl.color
    val (box, ink) =
        when (tone) {
            Tone.GOOD -> c.goodBox to c.onGoodBox
            Tone.WARN -> c.warnBox to c.onWarnBox
            Tone.BAD -> c.badBox to c.onBadBox
            Tone.INFO -> c.infoBox to c.onInfoBox
            Tone.DARK -> c.inverse to c.onInverse
            Tone.ACCENT -> c.warnBox to c.onWarnBox
            Tone.PRIMARY -> c.primary to c.onPrimary
            Tone.PLAIN -> c.tone to c.text
            Tone.SOFT -> c.tone to c.soft
        }
    Txt(
        if (Wl.lang == Lang.EN && !plain) text.uppercase(java.util.Locale.ROOT) else text,
        if (plain || Wl.lang == Lang.HI) Wl.type.label else Wl.type.caps,
        ink,
        modifier.background(box, Radius.pill).padding(horizontal = if (plain) 12.dp else 8.dp, vertical = 3.dp),
        maxLines = 2,
    )
}

/**
 * A warm elevated card with a hairline. With [onClick] the whole card is a button; [selected] draws the primary edge of
 * a chosen option.
 */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    tone: Tone? = null,
    shape: Shape = Radius.card,
    padding: PaddingValues = PaddingValues(16.dp),
    gap: Dp = 8.dp,
    edge: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Wl.color
    val box =
        when (tone) {
            null -> c.card
            Tone.GOOD -> c.goodBox
            Tone.WARN -> c.warnBox
            Tone.BAD -> c.badBox
            Tone.INFO -> c.infoBox
            else -> c.low
        }
    val elevation = if (tone == null && !c.dark) 2.dp else 0.dp
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (elevation > 0.dp)
                    Modifier.shadow(elevation, shape, ambientColor = Color(0x14211A25), spotColor = Color(0x14211A25))
                else Modifier
            )
            .clip(shape)
            .background(box)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.primary else edge ?: c.hairline), shape)
            .then(
                if (onClick != null)
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                        .then(
                            if (selected)
                                Modifier.semantics {
                                    this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = true
                                }
                            else Modifier
                        )
                else Modifier
            )
            .padding(padding),
        Arrangement.spacedBy(gap),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalOnCard provides (tone == null)) { content() }
    }
}

/** An empty place that can be filled: dashed edge, one action. */
@Composable
fun DashedAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String = Sym.Add) {
    val line = Wl.color.outline
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(Radius.tile)
            .clickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                val w = 1.dp.toPx()
                drawRoundRect(
                    line,
                    Offset(w / 2, w / 2),
                    Size(size.width - w, size.height - w),
                    CornerRadius(16.dp.toPx()),
                    Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .padding(12.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        Icon(icon)
        Txt(text, Wl.type.labelL)
    }
}

/**
 * One slice of a card whose rows are drawn one by one, so lists of thousands stay smooth: the first rounds the top, the
 * last the bottom.
 */
@Composable
fun Modifier.cardSlice(index: Int, count: Int): Modifier {
    val c = Wl.color
    val top = if (index == 0) 20.dp else 0.dp
    val end = if (index == count - 1) 20.dp else 0.dp
    val shape = RoundedCornerShape(top, top, end, end)
    val line = c.hairline
    val last = index == count - 1
    return fillMaxWidth().clip(shape).background(c.card).drawBehind {
        val w = 1.dp.toPx()
        val r = 20.dp.toPx()
        val h = w / 2
        // The outline of the whole card, moved so that only this slice's part of it falls inside.
        drawRoundRect(
            line,
            Offset(h, if (index == 0) h else -2 * r),
            Size(
                size.width - w,
                size.height + (if (index == 0) 0f else 2 * r) + (if (last) -(if (index == 0) w else h) else 2 * r),
            ),
            CornerRadius(r - h),
            Stroke(w),
        )
        if (!last) drawLine(line, Offset(0f, size.height - h), Offset(size.width, size.height - h), w)
    }
}

/** A short list in one card. */
@Composable
fun Rows(vararg rows: (@Composable () -> Unit)?, modifier: Modifier = Modifier) {
    val r = rows.filterNotNull()
    if (r.isNotEmpty())
        Column(modifier.fillMaxWidth()) { r.forEachIndexed { i, x -> Box(Modifier.cardSlice(i, r.size)) { x() } } }
}

/** One row of a list: what it is, a line below, and on the right an amount, a tag or an arrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Line(
    title: String,
    sub: String? = null,
    value: String? = null,
    valueTone: Tone = Tone.PLAIN,
    tag: String? = null,
    tagTone: Tone = Tone.SOFT,
    icon: String? = null,
    iconTone: Tone = Tone.PLAIN,
    arrow: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** A sentence instead of the small capitals. */
    plainSub: Boolean = false,
    struck: Boolean = false,
    soft: Boolean = false,
    /** The state as coloured letters instead of a pill, as in the ledger. */
    plainTag: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .defaultMinSize(minHeight = if (onClick != null) 48.dp else 44.dp)
            .padding(12.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        if (largeLetters() && (value != null || tag != null || trailing != null))
            FlowRow(
                Modifier.fillMaxWidth(),
                Arrangement.spacedBy(8.dp, Alignment.End),
                Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                // With large letters the value goes below the name before it would squeeze it.
                Row(
                    Modifier.weight(1f).defaultMinSize(minWidth = 168.dp),
                    Arrangement.spacedBy(8.dp),
                    Alignment.CenterVertically,
                ) {
                    leading?.invoke()
                    if (icon != null)
                        Icon(icon, 16.dp, if (iconTone == Tone.PLAIN) Wl.color.primary else iconTone.ink())
                    Names(title, sub, struck, soft, plainSub, Modifier.weight(1f))
                }
                if (value != null || tag != null) Values(value, valueTone, tag, tagTone, plainTag)
                if (trailing != null || arrow)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        trailing?.invoke(this)
                        if (arrow) Icon(Sym.ChevronRight, 16.dp, Wl.color.soft)
                    }
            }
        else
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                leading?.invoke()
                if (icon != null) Icon(icon, 16.dp, if (iconTone == Tone.PLAIN) Wl.color.primary else iconTone.ink())
                Names(title, sub, struck, soft, plainSub, Modifier.weight(1f))
                if (value != null || tag != null) Values(value, valueTone, tag, tagTone, plainTag)
                trailing?.invoke(this)
                if (arrow) Icon(Sym.ChevronRight, 16.dp, Wl.color.soft)
            }
        // What belongs to the line as a whole, such as its vendors or a meter, gets the full width.
        below?.invoke(this)
    }
}

@Composable
private fun Names(title: String, sub: String?, struck: Boolean, soft: Boolean, plainSub: Boolean, modifier: Modifier) =
    Column(modifier, Arrangement.spacedBy(2.dp)) {
        Txt(
            title,
            if (struck) Wl.type.labelL.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
            else Wl.type.labelL,
            if (soft) Wl.color.soft else Wl.color.text,
        )
        if (!sub.isNullOrBlank()) {
            if (plainSub || Wl.lang == Lang.HI) Txt(sub, Wl.type.label, Wl.color.soft) else Small(sub)
        }
    }

@Composable
private fun Values(value: String?, valueTone: Tone, tag: String?, tagTone: Tone, plainTag: Boolean) =
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (value != null) Txt(value, Wl.type.mono, valueTone.ink(), align = TextAlign.End)
        if (tag != null) {
            if (plainTag) Small(tag, tagTone.ink(), align = TextAlign.End) else Tag(tag, tagTone)
        }
    }

enum class Kind {
    PRIMARY,
    DARK,
    OUTLINE,
    QUIET,
    DANGER,
}

@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    kind: Kind = Kind.PRIMARY,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val c = Wl.color
    val box =
        when (kind) {
            Kind.PRIMARY -> c.primary
            Kind.DARK -> c.inverse
            Kind.OUTLINE,
            Kind.DANGER -> c.card
            Kind.QUIET -> c.tone
        }
    val ink =
        when (kind) {
            Kind.PRIMARY -> c.onPrimary
            Kind.DARK -> c.onInverse
            Kind.DANGER -> c.bad
            else -> c.text
        }
    val edge =
        if (kind == Kind.OUTLINE || kind == Kind.DANGER) Modifier.border(1.dp, c.hairline, Radius.pill) else Modifier
    val on = enabled && !busy
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(Radius.pill)
            .background(box)
            .then(edge)
            .clickable(on, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(16.dp), ink, 2.dp)
        else if (icon != null) Icon(icon, 16.dp, ink)
        Txt(text, Wl.type.labelL, ink, align = TextAlign.Center)
    }
}

/** Two buttons side by side, the important one on the right. */
@Composable
fun ButtonPair(left: @Composable (Modifier) -> Unit, right: @Composable (Modifier) -> Unit) =
    if (largeLetters())
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            left(Modifier)
            right(Modifier)
        }
    else
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
            left(Modifier.weight(1f).fillMaxHeight())
            right(Modifier.weight(1f).fillMaxHeight())
        }

/** A round button of 48 dp with a hairline, as in every header. */
@Composable
fun RoundButton(
    icon: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    box: Color = Wl.color.card,
    ink: Color = Wl.color.text,
    edge: Boolean = true,
) =
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(box)
            .then(if (edge) Modifier.border(1.dp, Wl.color.hairline, CircleShape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Icon(icon, 16.dp, ink)
    }

/** A tap that is felt under the finger, as strong as the phone's own settings allow. */
@Composable
fun felt(kind: HapticFeedbackType, action: () -> Unit): () -> Unit {
    val phone = LocalHapticFeedback.current
    return {
        phone.performHapticFeedback(kind)
        action()
    }
}

/** The same for something that is switched on or off. */
@Composable
fun feltChange(change: (Boolean) -> Unit): (Boolean) -> Unit {
    val phone = LocalHapticFeedback.current
    return {
        phone.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        change(it)
    }
}

/** Lets the phone be felt each time [what] becomes something new, for example why an entry was refused. */
@Composable
fun FeltWhen(what: Any?, kind: HapticFeedbackType) {
    val phone = LocalHapticFeedback.current
    var last by remember { mutableStateOf(what) }
    LaunchedEffect(what) {
        if (what != last) {
            last = what
            if (what != null) phone.performHapticFeedback(kind)
        }
    }
}

@Composable
fun Chip(
    text: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    primary: Boolean = false,
) {
    val c = Wl.color
    val box by
        animateColorAsState(
            if (on) (if (primary) c.primary else c.inverse) else c.card,
            tween(150, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)),
            label = "chip",
        )
    val ink = if (on) (if (primary) c.onPrimary else c.onInverse) else c.text
    Row(
        modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(Radius.pill)
            .background(box)
            .border(1.dp, if (on) box else c.hairline, Radius.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, 16.dp, ink)
        Txt(text, Wl.type.labelM, ink)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Chips(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { content() }

/** A small button inside a card or row. [compact] looks like a badge, but is still tapped within 48 dp. */
@Composable
fun SmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: Kind = Kind.QUIET,
    icon: String? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val c = Wl.color
    val box =
        when (kind) {
            Kind.PRIMARY -> c.primary
            Kind.DARK -> c.inverse
            Kind.OUTLINE,
            Kind.DANGER -> c.card
            Kind.QUIET -> c.tone
        }
    val ink =
        when (kind) {
            Kind.PRIMARY -> c.onPrimary
            Kind.DARK -> c.onInverse
            Kind.DANGER -> c.bad
            else -> c.text
        }
    val pill =
        Modifier.background(box, Radius.pill)
            .then(
                if (compact || kind == Kind.OUTLINE || kind == Kind.DANGER)
                    Modifier.border(1.dp, c.hairline, Radius.pill)
                else Modifier
            )
    Box(
        modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(Radius.pill)
            .then(if (compact) Modifier else pill)
            .clickable(enabled, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        Row(
            (if (compact) pill else Modifier).padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 8.dp),
            Arrangement.spacedBy(4.dp),
            Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, 16.dp, ink)
            Txt(text, Wl.type.labelM, ink)
        }
    }
}

@Composable
fun LinkText(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tone: Tone = Tone.BAD) =
    Box(
        modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(Radius.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        Alignment.Center,
    ) {
        Txt(text, Wl.type.labelM, if (tone == Tone.BAD) Wl.color.primary else tone.ink())
    }

/** The title of a page: small capitals and a large line, with room for a button on the right. */
@Composable
fun Heading(
    title: String,
    caps: String? = null,
    note: String? = null,
    /** The quieter line that lists with several cards have. */
    small: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            if (caps != null) Caps(caps)
            Txt(title, if (small) Wl.type.headlineS else Wl.type.displayM, modifier = Modifier.semantics { heading() })
            if (note != null) Txt(note, Wl.type.body, Wl.color.soft)
        }
        trailing?.invoke()
    }

@Composable
fun SectionTitle(
    text: String,
    action: String? = null,
    onAction: () -> Unit = {},
    caps: Boolean = true,
    tone: Tone = Tone.BAD,
    editorial: Boolean = false,
) =
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (action != null) 48.dp else 24.dp),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        if (editorial) Txt(text, Wl.type.headlineS, modifier = Modifier.weight(1f).semantics { heading() })
        else if (caps) Caps(text, Modifier.weight(1f).semantics { heading() })
        else Txt(text, Wl.type.title, modifier = Modifier.weight(1f).semantics { heading() })
        if (action != null) LinkText(action, onAction, tone = tone)
    }

/** The big card on top of most screens: one figure, what it is, and a sentence about it. */
@Composable
fun Figure(
    label: String,
    value: String,
    note: String? = null,
    unit: String? = null,
    tag: String? = null,
    tagTone: Tone = Tone.SOFT,
    tone: Tone = Tone.PLAIN,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    more: (@Composable ColumnScope.() -> Unit)? = null,
) =
    Panel(modifier, onClick, edge = if (tone == Tone.ACCENT) Wl.color.gold else null) {
        if (tag != null && largeLetters()) {
            Caps(label)
            Tag(tag, tagTone)
        } else
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Caps(label, Modifier.weight(1f))
                if (tag != null) Tag(tag, tagTone)
            }
        BigValue(value, unit, tone)
        if (note != null) Txt(note, Wl.type.body, Wl.color.soft)
        more?.invoke(this)
    }

/** Large figures get smaller before they would be cut off: ten crore on a narrow phone still fits. */
@Composable
fun BigValue(
    value: String,
    unit: String? = null,
    tone: Tone = Tone.PLAIN,
    modifier: Modifier = Modifier,
    style: TextStyle = Wl.type.display,
) {
    if (unit != null && largeLetters())
        Column(modifier) {
            BigText(value, tone, style, Modifier)
            Txt(unit, Wl.type.titleL, Wl.color.soft)
        }
    else
        Row(modifier, Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            BigText(value, tone, style, Modifier.weight(1f, fill = false).alignByBaseline())
            if (unit != null) Txt(unit, Wl.type.titleL, Wl.color.soft, Modifier.alignByBaseline())
        }
}

@Composable
private fun BigText(value: String, tone: Tone, style: TextStyle, modifier: Modifier) {
    androidx.compose.foundation.text.BasicText(
        LocalAmounts.current.of(value),
        modifier,
        style.copy(color = tone.ink()),
        maxLines = if (value.any(Char::isDigit) && ' ' !in value) 1 else 2,
        softWrap = ' ' in value,
        autoSize =
            androidx.compose.foundation.text.TextAutoSize.StepBased(
                minFontSize = 20.sp(),
                maxFontSize = style.fontSize,
                stepSize = 1.sp(),
            ),
    )
}

private fun Int.sp() = androidx.compose.ui.unit.TextUnit(toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

@Composable
fun Stat(label: String, value: String, tone: Tone = Tone.PLAIN, modifier: Modifier = Modifier) =
    Column(modifier, Arrangement.spacedBy(2.dp)) {
        Txt(label, Wl.type.label, Wl.color.soft)
        Txt(value, Wl.type.mono, tone.ink())
    }

/** Two to four small figures next to each other; they wrap to a new line when the letters are set large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Stats(vararg stats: Triple<String, String, Tone>, rule: Boolean = true) {
    if (rule) Rule()
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
        stats.forEach { (l, v, t) -> Stat(l, v, t, Modifier.weight(1f).defaultMinSize(minWidth = 88.dp)) }
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, tone: Tone = Tone.PLAIN) =
    Column(modifier.clip(Radius.tile).background(Wl.color.low).padding(8.dp), Arrangement.spacedBy(2.dp)) {
        Txt(label, Wl.type.label, Wl.color.soft)
        Txt(value, Wl.type.mono, tone.ink())
    }

@Composable
fun Rule(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Wl.color.hairline))

/**
 * A bar of parts of a whole. What goes beyond the whole is shown as a full bar; the text next to it says by how much.
 */
@Composable
fun Meter(vararg parts: Pair<Float, Tone>, modifier: Modifier = Modifier, height: Dp = 6.dp, label: String? = null) {
    val back = Wl.color.tone
    val inks = parts.map {
        if (it.second == Tone.ACCENT) Wl.color.gold
        else if (it.second == Tone.BAD) Wl.color.primary else it.second.ink()
    }
    androidx.compose.foundation.Canvas(
        modifier.fillMaxWidth().height(height).clip(Radius.pill).semantics {
            if (label != null) contentDescription = label
        }
    ) {
        drawRect(back)
        var x = 0f
        parts.forEachIndexed { i, (f, _) ->
            val w = (size.width * f.coerceIn(0f, 1f)).coerceAtMost(size.width - x)
            if (w > 0) {
                drawRect(
                    inks[i],
                    Offset(
                        if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) x else size.width - x - w,
                        0f,
                    ),
                    Size(w, size.height),
                )
                x += w
            }
        }
    }
}

/** A remark in a quiet box, with an icon that says what kind of remark it is. */
@Composable
fun Note(
    text: String,
    icon: String = Sym.Info,
    tone: Tone? = null,
    modifier: Modifier = Modifier,
    title: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val c = Wl.color
    val ink =
        when (tone) {
            Tone.GOOD -> c.onGoodBox
            Tone.WARN -> c.onWarnBox
            Tone.BAD -> c.onBadBox
            Tone.INFO -> c.onInfoBox
            else -> c.soft
        }
    Panel(modifier, tone = tone ?: Tone.SOFT, shape = Radius.tile, padding = PaddingValues(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            Arrangement.spacedBy(8.dp),
            if (title == null) Alignment.CenterVertically else Alignment.Top,
        ) {
            Icon(icon, 18.dp, ink)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                if (title != null) Txt(title, Wl.type.labelL, if (tone == null) c.text else ink)
                Txt(text, Wl.type.body, ink)
            }
            action?.invoke()
        }
    }
}

/**
 * A slider as in the design: a thin line with a round handle. Tapping, dragging and a screen reader's volume keys all
 * move it.
 */
@Composable
fun Slide(value: Float, onChange: (Float) -> Unit, most: Float, label: String, enabled: Boolean = true) {
    val c = Wl.color
    val top = most.coerceAtLeast(1f)
    val part = (value / top).coerceIn(0f, 1f)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val ink = if (enabled) c.primary else c.outline
    androidx.compose.foundation.Canvas(
        Modifier.fillMaxWidth()
            .height(48.dp)
            .semantics(true) {
                contentDescription = label
                progressBarRangeInfo =
                    androidx.compose.ui.semantics.ProgressBarRangeInfo(value.coerceIn(0f, top), 0f..top)
                if (enabled)
                    setProgress {
                        change(it.coerceIn(0f, top))
                        true
                    }
            }
            .then(
                if (!enabled) Modifier
                else
                    Modifier.pointerInput(top) {
                            detectTapGestures { p -> change((p.x / size.width).coerceIn(0f, 1f) * top) }
                        }
                        .pointerInput(top) {
                            detectHorizontalDragGestures { p, _ ->
                                p.consume()
                                change((p.position.x / size.width).coerceIn(0f, 1f) * top)
                            }
                        }
            )
    ) {
        val h = 8.dp.toPx()
        val r = 8.dp.toPx()
        val y = size.height / 2
        val x = r + part * (size.width - 2 * r)
        drawRoundRect(c.tone, Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(c.hairline, Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2), Stroke(1.dp.toPx()))
        drawRoundRect(ink, Offset(0f, y - h / 2), Size(x, h), CornerRadius(h / 2))
        drawCircle(ink, r, Offset(x, y))
    }
}
