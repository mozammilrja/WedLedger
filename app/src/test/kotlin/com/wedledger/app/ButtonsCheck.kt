package com.wedledger.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Presses everything that can be pressed on every screen, once each, and looks whether anything comes of it: another
 * screen, a sheet, a message, a changed page, another app. A button that does nothing is as wrong as one that crashes.
 * Runs with scripts/buttons.sh, which prints what was found.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
abstract class Pressing(private val part: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun name(n: SemanticsNode) =
        (n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" · ") { it.text })
            .orEmpty()

    private val buttons = hasClickAction() and isEnabled() and hasSetTextAction().not()

    /** Everything a person could notice: words, ticks, choices and what is open. */
    private fun look(): String {
        val out = StringBuilder()
        fun walk(n: SemanticsNode) {
            val c = n.config
            c.getOrNull(SemanticsProperties.Text)?.forEach { out.append(it.text).append('|') }
            c.getOrNull(SemanticsProperties.EditableText)?.let { out.append('[').append(it.text).append(']') }
            c.getOrNull(SemanticsProperties.ContentDescription)?.forEach { out.append(it).append('|') }
            c.getOrNull(SemanticsProperties.ToggleableState)?.let { out.append(it) }
            c.getOrNull(SemanticsProperties.Selected)?.let { out.append(it) }
            c.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { out.append(it.value()) }
            n.children.forEach(::walk)
        }
        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes(false).forEach {
            out.append("#")
            walk(it)
        }
        return out.toString()
    }

    @Test
    fun press() {
        val dir = File(System.getProperty("shotsDir")!!).apply { mkdirs() }
        val only = System.getProperty("shots").orEmpty().split(',').filter { it.isNotBlank() }
        // World isolates its files with a ContextWrapper, so on-demand lookup cannot
        // see the real Application provider. Keep scheduled jobs inside the test.
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        try {
            androidx.work.WorkManager.getInstance(context)
        } catch (_: IllegalStateException) {
            androidx.work.WorkManager.initialize(context, androidx.work.Configuration.Builder().setExecutor {}.build())
        }
        val stage = Theatre(rule, outside = true, quick = true)
        val mine =
            stage.screens.known
                .filter { !it.cloud && (only.isEmpty() || it.name in only) }
                .filterIndexed { i, _ -> i % PARTS == part }
        val out = ArrayList<String>()
        var pressed = 0
        val app = shadowOf(rule.activity)
        stage.prepareAll()
        for (scr in mine) {
            File(dir, "at_$part.txt").writeText(scr.id)
            fun page() =
                rule
                    .onAllNodes(hasScrollToIndexAction() and hasVerticalScroll())
                    .fetchSemanticsNodes(false)
                    .isNotEmpty()
            fun at(i: Int) = runCatching {
                rule.onAllNodes(hasScrollToIndexAction() and hasVerticalScroll())[0].performScrollToIndex(i)
                stage.settle()
            }
                .isSuccess
            /** Until nothing changes any more: figures arrive a moment after the page. */
            fun quiet() {
                var was = look()
                var same = 0
                var n = 0
                while (same < 4 && n++ < 40) {
                    Thread.sleep(20)
                    stage.settle()
                    val now = look()
                    if (now == was) same++ else same = 0
                    was = now
                }
            }
            try {
                stage.show(scr)
                quiet()
                val targets = LinkedHashMap<String, Int>()
                var i = 0
                while (i < 60) {
                    if (i > 0 && !(page() && at(i))) break
                    rule.onAllNodes(buttons).fetchSemanticsNodes(false).forEach { n ->
                        val x = name(n)
                        if (x.isNotBlank() && n.boundsInRoot.height > 0) targets.putIfAbsent(x, i)
                    }
                    if (!page()) break
                    i += 2
                }
                for ((x, where) in targets) {
                    if (x in EVERYWHERE) continue
                    try {
                        stage.show(scr)
                        if (where > 0) at(where)
                        var wait = 0
                        fun find() =
                            buttons and
                                (if (
                                    rule
                                        .onAllNodes(hasContentDescription(x) and buttons)
                                        .fetchSemanticsNodes(false)
                                        .isNotEmpty()
                                )
                                    hasContentDescription(x)
                                else
                                    SemanticsMatcher("named “$x”") {
                                        name(it) == x ||
                                            wait > 6 && name(it).substringBefore(" · ") == x.substringBefore(" · ")
                                    })
                        var m = find()
                        while (rule.onAllNodes(m).fetchSemanticsNodes(false).isEmpty() && wait++ < 20) {
                            Thread.sleep(25)
                            stage.settle()
                            if (where > 0) at(where)
                            m = find()
                        }
                        if (rule.onAllNodes(m).fetchSemanticsNodes(false).isEmpty()) {
                            out +=
                                "${scr.id}: gone '${x.take(60)}' at $where: ${rule.onAllNodes(buttons).fetchSemanticsNodes(false).joinToString(" ¦ ") { name(it).take(24) }.take(300)}"
                            continue
                        }
                        stage.went.clear()
                        stage.said.clear()
                        while (app.nextStartedActivity != null) Unit
                        val node = rule.onAllNodes(m)[0]
                        var before = look()
                        val chosen = node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true
                        node.performClick()
                        pressed++
                        stage.settle()
                        var tries = 0
                        fun result() =
                            stage.went.isNotEmpty() ||
                                stage.said.isNotEmpty() ||
                                app.nextStartedActivity != null ||
                                look() != before
                        var ok = result()
                        while (!ok && tries++ < 12) {
                            Thread.sleep(30)
                            stage.settle(200)
                            ok = result()
                        }
                        // Half hidden at the edge the press may have missed. Then it is brought into view and pressed
                        // once more.
                        if (!ok && !chosen) {
                            runCatching {
                                rule.onAllNodes(m)[0].performScrollTo()
                                stage.settle(900)
                            }
                            before = look()
                            rule.onAllNodes(m)[0].performClick()
                            tries = 0
                            ok = result()
                            while (!ok && tries++ < 12) {
                                Thread.sleep(30)
                                stage.settle(200)
                                ok = result()
                            }
                        }
                        if (!ok && !chosen) out += "${scr.id}: nothing happens '${x.take(80)}'"
                    } catch (e: Throwable) {
                        out +=
                            "${scr.id}: ${e.javaClass.simpleName} at '${x.take(60)}' ${e.message?.lineSequence()?.first()?.take(200)}"
                    }
                }
            } catch (e: Throwable) {
                out += "${scr.id}: ${e.javaClass.simpleName} ${e.message?.take(200)}"
            }
        }
        stage.close()
        File(dir, "buttons_$part.txt")
            .writeText((listOf("pressed $pressed on ${mine.size} screens") + out).joinToString("\n"))
        assertTrue(
            out.filter { "nothing happens" !in it && ": gone" !in it }.joinToString("\n"),
            out.all { "nothing happens" in it || ": gone" in it },
        )
    }

    private fun hasVerticalScroll() = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
}

/** In the frame of every page; pressed on the first one only. */
private val EVERYWHERE =
    setOf("Home", "Events", "Ledger", "Scan", "More", "Back", "Switch to Hindi", "Switch between light and dark")

class ButtonsA : Pressing(0)

class ButtonsB : Pressing(1)

class ButtonsC : Pressing(2)

class ButtonsD : Pressing(3)

class ButtonsE : Pressing(4)

class ButtonsF : Pressing(5)
