package com.wedledger.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/*
 * Charts in one ink. Names and figures always stand beside the marks as text, so nothing has to be told apart by colour. Red means "over the limit" and nothing else.
 */

/** Three harmonious Royal Ivory & Midnight Celebration chart tones (at least 3 : 1 against the card in both themes). */
val WlColors.steps: List<Color>
    get() =
        if (dark) listOf(Color(0xFFE4C28C), Color(0xFF9CD1C4), Color(0xFFD2879F))
        else listOf(Color(0xFF561930), Color(0xFF174D43), Color(0xFF9E7B44))

/** The key to a part of [Parts], in the row that names it. */
@Composable fun Swatch(step: Int) = Box(Modifier.size(10.dp).background(Wl.color.steps[step % 3], Radius.small))

/** One whole, split into up to three parts. The rows below give names and amounts. */
@Composable
fun Parts(values: List<Long>, label: String, modifier: Modifier = Modifier) {
    val said = LocalAmounts.current.of(label)
    val ink = Wl.color.steps
    val back = Wl.color.tone
    Canvas(modifier.fillMaxWidth().height(8.dp).semantics { contentDescription = said }) {
        val sum = values.sum()
        val gap = 2.dp.toPx()
        val r = CornerRadius(size.height / 2)
        if (sum <= 0) {
            drawRoundRect(back, cornerRadius = r)
            return@Canvas
        }
        val shown = values.withIndex().filter { it.value > 0 }
        val free = size.width - gap * (shown.size - 1)
        var x = 0f
        for ((i, v) in shown) {
            val w = free * (v.toDouble() / sum).toFloat()
            drawRoundRect(ink[i % 3], Offset(x, 0f), Size(w, size.height), r)
            x += w + gap
        }
    }
}

/**
 * What was spent against its own limit. The upright line is the limit; what goes past it is red. Rows that share [most]
 * can be compared with each other.
 */
@Composable
fun LimitBar(value: Long, limit: Long?, most: Long, label: String, modifier: Modifier = Modifier) {
    val said = LocalAmounts.current.of(label)
    val c = Wl.color
    val top = most.coerceAtLeast(1)
    Canvas(modifier.fillMaxWidth().height(12.dp).semantics { contentDescription = said }) {
        val h = 8.dp.toPx()
        val y = (size.height - h) / 2
        val r = CornerRadius(4.dp.toPx())
        fun at(v: Long) = size.width * (v.toDouble() / top).toFloat().coerceIn(0f, 1f)
        fun bar(from: Float, to: Float, color: Color) {
            if (to > from)
                drawPath(
                    Path().apply { addRoundRect(RoundRect(Rect(from, y, to, y + h), topRight = r, bottomRight = r)) },
                    color,
                )
        }
        drawRect(c.tone, Offset(0f, y), Size(size.width, h))
        val end = at(value)
        if (limit != null && value > limit) {
            val cut = at(limit)
            drawRect(c.inverse, Offset(0f, y), Size(cut, h))
            bar(cut + 2.dp.toPx(), end, c.primary)
        } else bar(0f, end, c.inverse)
        if (limit != null) {
            val x = at(limit).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
            drawLine(c.soft, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
        }
    }
}

/** One column for each month. The highest one is labelled to begin with; a tap shows another. */
@Composable
fun Columns(values: List<Long>, names: List<String>, amounts: List<String>, modifier: Modifier = Modifier) {
    if (values.isEmpty()) return
    val look = LocalAmounts.current
    val c = Wl.color
    val most = values.max().coerceAtLeast(1)
    var on by remember(values) { mutableIntStateOf(values.indexOf(values.max())) }
    val every = (values.size + 5) / 6
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Txt(names[on], Wl.type.label, c.soft)
            Txt(amounts[on], Wl.type.mono)
        }
        Row(Modifier.fillMaxWidth().height(112.dp)) {
            values.forEachIndexed { i, v ->
                Box(
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { on = i }
                        .semantics {
                            contentDescription = names[i] + ", " + look.of(amounts[i])
                            selected = i == on
                        }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = minOf(size.width * .62f, 24.dp.toPx())
                        val h = (size.height - 6.dp.toPx()) * (v.toDouble() / most).toFloat()
                        val x = (size.width - w) / 2
                        val r = CornerRadius(4.dp.toPx())
                        if (v > 0)
                            drawPath(
                                Path().apply {
                                    addRoundRect(
                                        RoundRect(
                                            Rect(x, size.height - h.coerceAtLeast(2.dp.toPx()), x + w, size.height),
                                            topLeft = r,
                                            topRight = r,
                                        )
                                    )
                                },
                                if (i == on) c.inverse else c.steps[2],
                            )
                    }
                }
            }
        }
        Rule()
        Row(Modifier.fillMaxWidth()) {
            names.forEachIndexed { i, n ->
                Txt(
                    if (i % every == 0) n.substringBefore(' ') else "",
                    Wl.type.tab,
                    c.soft,
                    Modifier.weight(1f),
                    maxLines = 1,
                    align = TextAlign.Center,
                )
            }
        }
    }
}
