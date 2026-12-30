package com.wedledger.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.*
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Draws every registered screen with Android's real text and graphics code on this computer, saves the picture, and
 * looks for what a person would notice: text that is cut off, and buttons that are too small to hit. The same class
 * runs on a phone, there with its own graphics.
 */
abstract class Drawing(private val part: Int, private val parts: Int = PARTS, private val mark: String = "$part") {
    /** The pages of the edition with an account are drawn by a test of their own, which brings a made-up cloud. */
    protected open fun isMine(s: Scr) = !s.cloud

    /** The states in which a screen is drawn: a name for the file and what the screen is opened with. */
    protected open fun scenes(world: World, s: Scr): Map<String, String?> =
        mapOf("" to world.argument(s.name)) + world.more(s.name)

    protected open fun before(s: Scr, scene: String) = Unit

    @androidx.compose.runtime.Composable
    protected open fun Around(content: @androidx.compose.runtime.Composable () -> Unit) = content()

    /** On this computer options are system properties, on a phone they are arguments of the test run. */
    private fun option(name: String) =
        System.getProperty(name)
            ?: androidx.test.platform.app.InstrumentationRegistry.getArguments().getString(name).orEmpty()

    private val onPhone = System.getProperty("shotsDir") == null

    private fun save(b: Bitmap, dir: File, name: String) {
        if (!onPhone) File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        else
            Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true).let { small ->
                File(dir, "$name.webp").outputStream().use { small.compress(Bitmap.CompressFormat.WEBP_LOSSY, 82, it) }
                small.recycle()
            }
    }

    /** A text whose value was forgotten, or both of its forms at once. */
    private val GAP = Regex("""%\d\$[sd]|%%""")
    /** Design codes belong in test tags and screenshot filenames only. */
    private val SCREEN_CODE = Regex("""^(?:SCR-\d{3}|[CGS]\d{2}|SUP-T01)(?:$| · |\n)""")
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun draw() {
        val only = option("shots").split(',').filter { it.isNotBlank() }
        val full = option("full") == "true"
        val dir =
            (System.getProperty("shotsDir")?.let(::File)
                    ?: File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "native"))
                .apply { mkdirs() }
        // Another width or larger letters: only the findings matter then, so no pictures are kept.
        val size = option("size").split('x').mapNotNull { it.toIntOrNull() }
        val letters = option("letters").toFloatOrNull() ?: 1f
        val plain = size.size != 2 && letters == 1f
        val shape =
            listOfNotNull(
                    if (size.size == 2) DeviceConfigurationOverride.ForcedSize(DpSize(size[0].dp, size[1].dp))
                    else null,
                    DeviceConfigurationOverride.FontScale(letters),
                )
                .reduce { a, b -> a then b }
        val mine =
            allScreens()
                .known
                .filter { isMine(it) && (only.isEmpty() || it.name in only) }
                .filterIndexed { i, _ -> i % parts == part }
        if (mine.isEmpty()) return
        val stage = Theatre(rule, shape) { Around(it) }
        val world = stage.world
        val problems = ArrayList<String>()
        val looks = ArrayList<String>()
        val changes = ArrayList<String>()
        for (scr in mine.sortedBy { stage.order(it.name) }) for ((lang, dark) in
            if (full) listOf(Lang.EN to false, Lang.EN to true, Lang.HI to false, Lang.HI to true)
            else if (!plain) listOf(Lang.EN to false, Lang.HI to false) else listOf(Lang.EN to false)) {
            val name = "${scr.id}_${lang.name.lowercase()}_${if (dark) "dark" else "light"}"
            try {
                stage.prepare(scr.name)
                for ((more, arg) in scenes(world, scr)) {
                    before(scr, more)
                    val file = if (more.isEmpty()) name else "${scr.id}-${more}_${name.substringAfter('_')}"
                    stage.show(scr, lang, dark, arg)
                    // The first search builds its index off the UI thread, after Compose can already be idle.
                    if (scr == Scr.X07 && more.isEmpty())
                        rule.waitUntil(5_000) {
                            rule.onAllNodes(hasText("Welcome & Mehndi")).fetchSemanticsNodes().isNotEmpty()
                        }
                    val root = rule.onAllNodes(isRoot()).fetchSemanticsNodes().last()
                    touch(root, file, problems)
                    read(
                        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().last(),
                        file,
                        lang,
                        problems,
                    )
                    if (plain || option("keep") == "true") {
                        val picture = rule.onRoot().captureToImage().asAndroidBitmap()
                        save(picture, dir, file)
                        if (plain && !onPhone) {
                            val look = Looks.of(picture)
                            looks += "$file\t$look"
                            Looks.change(Looks.accepted[file], look)?.let {
                                changes += "$file: $it"
                                if (it.visible && scr !in MEASURED && option("accept") != "true")
                                    problems += "$file: $it"
                            }
                        }
                    }
                }
            } catch (e: Throwable) {
                problems += "$name: ${e.javaClass.simpleName} ${e.message?.take(160)}"
            }
        }
        stage.close()
        File(dir, "problems_$mark.txt").writeText(problems.joinToString("\n"))
        if (looks.isNotEmpty()) {
            File(dir, "looks_$mark.tsv").writeText(looks.joinToString("\n"))
            File(dir, "changes_$mark.txt").writeText(changes.joinToString("\n"))
        }
        assertTrue(problems.joinToString("\n", "\n"), problems.none { x -> KNOWN.none { it in x } })
    }

    /**
     * Everything that can be tapped is at least 48 dp high and wide. Rows that are scrolled half out of view are
     * smaller only to the eye.
     */
    private fun touch(n: SemanticsNode, where: String, out: MutableList<String>) {
        val c = n.config
        if (c.getOrNull(SemanticsActions.OnClick) != null && c.getOrNull(SemanticsProperties.Disabled) == null) {
            val d = n.layoutInfo.density.density
            val s = n.size
            if (s.height > 0 && (s.height / d < 47.5f || s.width / d < 47.5f))
                out +=
                    "$where: small ${"%.0f×%.0f".format(s.width / d, s.height / d)} '${(c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text })?.take(50)}'"
            if (
                c.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty() &&
                    c.getOrNull(SemanticsProperties.Text).isNullOrEmpty() &&
                    c.getOrNull(SemanticsProperties.EditableText) == null
            )
                out += "$where: nameless button at ${n.boundsInRoot}"
        }
        n.children.forEach { touch(it, where, out) }
    }

    /** Every single text: is it whole, inside the screen, apart from the others, and in the right language? */
    private fun read(root: SemanticsNode, where: String, lang: Lang, out: MutableList<String>) {
        val d = root.layoutInfo.density.density
        val wide = root.size.width
        val all = ArrayList<Pair<SemanticsNode, String>>()
        fun walk(n: SemanticsNode) {
            val c = n.config
            val words = c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
            if (words != null && n.boundsInRoot.width > 0 && n.boundsInRoot.height > 0) {
                all += n to words
                if (GAP.containsMatchIn(words)) out += "$where: raw text '${words.take(70)}'"
                if (SCREEN_CODE.containsMatchIn(words)) out += "$where: visible screen code '${words.take(70)}'"
                val x = n.positionInRoot.x
                if (
                    (x < -1 || x + n.size.width > wide + 1) &&
                        generateSequence(n.parent) { it.parent }
                            .none { it.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null }
                )
                    out += "$where: outside '${words.take(60)}'"
                c.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { a ->
                    val r = ArrayList<TextLayoutResult>()
                    a(r)
                    r.firstOrNull()?.let {
                        if (
                            (0 until it.lineCount).any(it::isLineEllipsized) ||
                                it.multiParagraph.height - it.size.height > 2 * d ||
                                (0 until it.lineCount).any { l ->
                                    it.getLineRight(l) - it.getLineLeft(l) > it.size.width + 2 * d
                                }
                        )
                            out += "$where: cut off '${words.take(70)}'"
                        val x = it.layoutInput.text.text
                        for (l in 0 until it.lineCount - 1) {
                            val end = it.getLineEnd(l)
                            if (
                                end in 1 until x.length &&
                                    x[end - 1].isLetter() &&
                                    (x[end].isLetter() ||
                                        x[end].category == CharCategory.COMBINING_SPACING_MARK ||
                                        x[end].category == CharCategory.NON_SPACING_MARK)
                            )
                                out +=
                                    "$where: broken word '${x.substring(maxOf(0, end - 14), end)}|${x.substring(end, minOf(x.length, end + 12))}'"
                        }
                    }
                }
                for (part in words.split(" · ", ": ")) other(lang)[part.trim().lowercase()]?.let {
                    if (part.trim() !in DATA) out += "$where: not translated '${part.take(70)}' ($it)"
                }
            }
            n.children.forEach(::walk)
        }
        walk(root)
        for (i in all.indices) for (j in i + 1 until all.size) {
            val a = all[i].first.boundsInRoot
            val b = all[j].first.boundsInRoot
            val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
            val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
            if (w > 3 * d && h > 3 * d)
                out += "$where: on top of each other '${all[i].second.take(40)}' and '${all[j].second.take(40)}'"
        }
    }

    /** The app's own texts that look different in the two languages, by how they read in the other one. */
    private val others = HashMap<Lang, Map<String, String>>()

    private fun other(lang: Lang) =
        others.getOrPut(lang) {
            val here = rule.activity.texts(lang)
            val there = rule.activity.texts(if (lang == Lang.EN) Lang.HI else Lang.EN)
            val out = HashMap<String, String>()
            val mine = HashSet<String>()
            for (f in com.wedledger.core.localization.R.string::class.java.fields) {
                val id = f.getInt(null)
                val a = here.getString(id)
                val b = there.getString(id)
                a.split('|').forEach { mine += it.trim().lowercase() }
                if (a != b)
                    b.split('|').forEach {
                        if ('%' !in it && it.count(Char::isLetter) > 2) out[it.trim().lowercase()] = f.name
                    }
            }
            out - mine
        }
}

/** Findings that are looked at by hand and don't stop the run. */
private val KNOWN =
    listOf(": broken word", ": cut off", ": small", ": outside", ": on top", ": not translated", ": nameless")
/**
 * These show what is true just now: how long something took, the time of day, the size of the installed app. No two
 * pictures of them are alike, so only their other checks count.
 */
private val MEASURED = setOf(Scr.X02, Scr.S265, Scr.S293, Scr.S309, Scr.S338)
/** What the made-up family itself typed in English. */
private val DATA = setOf<String>()
/** How many processes share the work. */
internal const val PARTS = 6
