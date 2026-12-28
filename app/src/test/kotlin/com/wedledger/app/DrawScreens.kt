package com.wedledger.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.designsystem.WedLedgerTheme
import com.wedledger.core.designsystem.Wl
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.*
import com.wedledger.feature.documents.LocalExportModel
import com.wedledger.feature.scan.LocalScanModel
import com.wedledger.feature.settings.LocalBackupDesk
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Draws every registered screen with Android's real text and graphics code on this computer, saves the picture, and looks for what a person would notice: text that is
 * cut off, and buttons that are too small to hit. These are native renders but not pictures from a phone; those come from the emulator.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
abstract class Drawing(private val part: Int) {
    /** A text whose value was forgotten, or both of its forms at once. */
    private val GAP = Regex("""%\d\$[sd]|%%""")
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun draw() {
        val only = System.getProperty("shots").orEmpty().split(',').filter { it.isNotBlank() }; val full = System.getProperty("full") == "true"; val dir = File(System.getProperty("shotsDir")!!).apply { mkdirs() }
        // Another width or larger letters: only the findings matter then, so no pictures are kept.
        val size = System.getProperty("size").orEmpty().split('x').mapNotNull { it.toIntOrNull() }; val letters = System.getProperty("letters").orEmpty().toFloatOrNull() ?: 1f; val plain = size.size != 2 && letters == 1f
        val shape = listOfNotNull(if (size.size == 2) DeviceConfigurationOverride.ForcedSize(DpSize(size[0].dp, size[1].dp)) else null, DeviceConfigurationOverride.FontScale(letters)).reduce { a, b -> a then b }
        val screens = allScreens(); val mine = screens.known.filter { only.isEmpty() || it.name in only }.filterIndexed { i, _ -> i % PARTS == part }; if (mine.isEmpty()) return
        val world = World(ApplicationProvider.getApplicationContext()); runBlocking { world.fill(); world.lock.pin.set("2580"); world.hub.books.first { it != null } }
        class Ear(c: android.content.Context) : com.wedledger.core.scan.VoiceEar(c) { override val isThere = true; override suspend fun state(l: Lang) = if (l == Lang.EN) com.wedledger.core.scan.Speech.READY else com.wedledger.core.scan.Speech.CAN_LOAD }
        val scans by lazy { val c = ApplicationProvider.getApplicationContext<android.content.Context>(); com.wedledger.feature.scan.ScanModel(world.scans, com.wedledger.core.scan.FolderWatch(c, world.scans, world.hub, world.clock, kotlinx.coroutines.Dispatchers.IO), world.reader, Ear(c)) }
        val bell = Notifications({ true }, {}, {}, {}, { listOf(Bell("a", com.wedledger.core.localization.R.string.payments_due, 4), Bell("b", com.wedledger.core.localization.R.string.tasks, 3), Bell("c", com.wedledger.core.localization.R.string.budget_and_backup, 2)) })
        data class Shot(val scr: Scr, val lang: Lang, val dark: Boolean, val arg: String?)
        var now by mutableStateOf<Shot?>(null); val problems = ArrayList<String>()
        rule.setContent {
            val (scr, lang, dark, arg) = now ?: return@setContent
            key(scr, lang, dark, arg) {
                val texts = rule.activity.texts(lang); val m = remember { world.model() }; val exports = remember { world.exports() }; val unlock = remember { Unlock(null, world.lock) }; val actions = remember { Actions(null, world.documents, null) }; val draft = rememberForm("draft") { mapOf("id" to "x", "one" to "Aarav", "two" to "Meera", "city" to "Lucknow, Uttar Pradesh", "mode" to "BOTH", "guests" to "350", "main" to "2027-12-14", "span" to "1", "budget" to "1500000") }
                CompositionLocalProvider(LocalTexts provides texts, LocalConfiguration provides texts.configuration, LocalHub provides world.hub, LocalScreenModel provides m, LocalExportModel provides exports, LocalBackupDesk provides world.backups, LocalScanModel provides scans, LocalNotifications provides bell, LocalUnlock provides unlock, LocalActions provides actions, LocalGo provides Go(null) { }, LocalWeddingDraft provides draft) { DeviceConfigurationOverride(shape) { WedLedgerTheme(dark, lang) { Box(Modifier.fillMaxSize().background(Wl.color.surface)) { screens[scr]!!.invoke(arg) } } } }
            }
        }
        var food = false; var clothes = false; var away = false; var tasks = false; var papers = false; var scanned = false; var chosen = false; var faiths = false
        for (scr in mine.sortedBy { if (world.isFaith(it.name)) 8 else if (world.isChoosing(it.name)) 7 else if (world.isScan(it.name)) 6 else if (world.isPapers(it.name)) 5 else if (world.isKitchen(it.name)) 4 else if (world.isShopping(it.name)) 3 else if (world.isTravel(it.name)) 2 else if (world.isPlanning(it.name)) 1 else 0 }) for ((lang, dark) in if (full) listOf(Lang.EN to false, Lang.EN to true, Lang.HI to false, Lang.HI to true) else if (!plain) listOf(Lang.EN to false, Lang.HI to false) else listOf(Lang.EN to false)) {
            val name = "${scr.id}_${lang.name.lowercase()}_${if (dark) "dark" else "light"}"
            try {
                if (!tasks && (world.isPlanning(scr.name) || world.isPapers(scr.name))) { now = null; rule.waitForIdle(); runBlocking { world.planning(); world.hub.plans.first { p -> p?.list("permits")?.size == 3 } }; tasks = true }
                if (!away && (world.isTravel(scr.name) || world.isPapers(scr.name))) { now = null; rule.waitForIdle(); runBlocking { world.travel(); world.hub.things.first { it?.stays?.size == 2 }; world.hub.plans.first { p -> p?.list("favours")?.size == 2 }; world.hub.books.first { b -> b?.gifts?.any { it.id == "g6" } == true } }; away = true }
                if (!clothes && (world.isShopping(scr.name) || world.isPapers(scr.name))) { now = null; rule.waitForIdle(); runBlocking { world.shopping(); world.hub.things.first { it?.jewellery?.size == 3 }; world.hub.plans.first { p -> p?.list("trunks")?.size == 2 }; world.hub.books.first { it?.expense("x-r1") != null } }; clothes = true }
                if (!food && world.isKitchen(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.kitchen(); world.hub.kitchen.first { k -> k?.dishes?.size == 3 }; world.hub.plans.first { p -> p?.list("rescue")?.size == 1 }; world.hub.papers.first { p -> p?.setting("crew.pack") != null } }; food = true }
                if (!papers && world.isPapers(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.papers(); world.hub.papers.first { p -> p?.documents?.size == 9 }; world.hub.plans.first { p -> p?.list("regpack")?.size == 5 } }; papers = true }
                if (!scanned && world.isScan(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.scanned(); world.hub.papers.first { p -> p?.scans?.size == 11 && p.scans.none { it.status == com.wedledger.core.model.ScanStatus.NEW } && p.rules.size == 2 }; world.hub.books.first { it?.expense("twin") != null } }; scanned = true }
                if (!chosen && world.isChoosing(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.choosing(); world.hub.papers.first { p -> p?.setting("diet.offer") != null }; world.hub.books.first { it?.wedding?.traditions == "muslim,civil" } }; chosen = true }
                if (!faiths && world.isFaith(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.faiths(); world.hub.papers.first { p -> p?.mahr?.payments?.size == 1 && p.setting("monks") == "5" }; world.hub.books.first { it?.expense("dn3") != null }; world.hub.plans.first { p -> p?.list("milni")?.size == 2 } }; faiths = true }
                for ((more, arg) in mapOf("" to world.argument(scr.name)) + world.more(scr.name)) {
                    val file = if (more.isEmpty()) name else "${scr.id}-${more}_${name.substringAfter('_')}"
                    now = Shot(scr, lang, dark, arg); rule.waitForIdle(); Thread.sleep(if (world.isPapers(scr.name) || world.isScan(scr.name)) 300 else 60); rule.waitForIdle()
                    val root = rule.onAllNodes(isRoot()).fetchSemanticsNodes().last(); touch(root, file, problems); read(rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().last(), file, lang, problems)
                    if (plain || System.getProperty("keep") == "true") rule.onRoot().captureToImage().asAndroidBitmap().let { b -> File(dir, "$file.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                }
            } catch (e: Throwable) { problems += "$name: ${e.javaClass.simpleName} ${e.message?.take(160)}" }
        }
        world.close(); File(dir, "problems_$part.txt").writeText(problems.joinToString("\n")); assertTrue(problems.joinToString("\n", "\n"), problems.none { x -> KNOWN.none { it in x } })
    }

    /** Everything that can be tapped is at least 48 dp high and wide. Rows that are scrolled half out of view are smaller only to the eye. */
    private fun touch(n: SemanticsNode, where: String, out: MutableList<String>) { val c = n.config
        if (c.getOrNull(SemanticsActions.OnClick) != null && c.getOrNull(SemanticsProperties.Disabled) == null) { val d = n.layoutInfo.density.density; val s = n.size; if (s.height > 0 && (s.height / d < 47.5f || s.width / d < 47.5f)) out += "$where: small ${"%.0f×%.0f".format(s.width / d, s.height / d)} '${(c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text })?.take(50)}'"
            if (c.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty() && c.getOrNull(SemanticsProperties.Text).isNullOrEmpty() && c.getOrNull(SemanticsProperties.EditableText) == null) out += "$where: nameless button at ${n.boundsInRoot}" }
        n.children.forEach { touch(it, where, out) } }
    /** Every single text: is it whole, inside the screen, apart from the others, and in the right language? */
    private fun read(root: SemanticsNode, where: String, lang: Lang, out: MutableList<String>) { val d = root.layoutInfo.density.density; val wide = root.size.width; val all = ArrayList<Pair<SemanticsNode, String>>()
        fun walk(n: SemanticsNode) { val c = n.config; val words = c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
            if (words != null && n.boundsInRoot.width > 0 && n.boundsInRoot.height > 0) { all += n to words; if (GAP.containsMatchIn(words)) out += "$where: raw text '${words.take(70)}'"; val x = n.positionInRoot.x; if ((x < -1 || x + n.size.width > wide + 1) && generateSequence(n.parent) { it.parent }.none { it.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null }) out += "$where: outside '${words.take(60)}'"
                c.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { a -> val r = ArrayList<TextLayoutResult>(); a(r); r.firstOrNull()?.let { if ((0 until it.lineCount).any(it::isLineEllipsized) || it.multiParagraph.height - it.size.height > 2 * d || (0 until it.lineCount).any { l -> it.getLineRight(l) - it.getLineLeft(l) > it.size.width + 2 * d }) out += "$where: cut off '${words.take(70)}'"
                    val x = it.layoutInput.text.text; for (l in 0 until it.lineCount - 1) { val end = it.getLineEnd(l); if (end in 1 until x.length && x[end - 1].isLetter() && (x[end].isLetter() || x[end].category == CharCategory.COMBINING_SPACING_MARK || x[end].category == CharCategory.NON_SPACING_MARK)) out += "$where: broken word '${x.substring(maxOf(0, end - 14), end)}|${x.substring(end, minOf(x.length, end + 12))}'" } } }
                for (part in words.split(" · ", ": ")) other(lang)[part.trim().lowercase()]?.let { if (part.trim() !in DATA) out += "$where: not translated '${part.take(70)}' ($it)" } }
            n.children.forEach(::walk) }
        walk(root); for (i in all.indices) for (j in i + 1 until all.size) { val a = all[i].first.boundsInRoot; val b = all[j].first.boundsInRoot; val w = minOf(a.right, b.right) - maxOf(a.left, b.left); val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top); if (w > 3 * d && h > 3 * d) out += "$where: on top of each other '${all[i].second.take(40)}' and '${all[j].second.take(40)}'" } }
    /** The app's own texts that look different in the two languages, by how they read in the other one. */
    private val others = HashMap<Lang, Map<String, String>>()
    private fun other(lang: Lang) = others.getOrPut(lang) { val here = rule.activity.texts(lang); val there = rule.activity.texts(if (lang == Lang.EN) Lang.HI else Lang.EN); val out = HashMap<String, String>(); val mine = HashSet<String>()
        for (f in com.wedledger.core.localization.R.string::class.java.fields) { val id = f.getInt(null); val a = here.getString(id); val b = there.getString(id); a.split('|').forEach { mine += it.trim().lowercase() }; if (a != b) b.split('|').forEach { if ('%' !in it && it.count(Char::isLetter) > 2) out[it.trim().lowercase()] = f.name } }; out - mine }
}

/** Findings that are looked at by hand and don't stop the run. */
private val KNOWN = listOf(": broken word", ": cut off", ": small", ": outside", ": on top", ": not translated", ": nameless")
/** What the made-up family itself typed in English. */
private val DATA = setOf<String>()
/** How many processes share the work. Gradle starts one for each class. */
private const val PARTS = 6
class DrawScreensA : Drawing(0)
class DrawScreensB : Drawing(1)
class DrawScreensC : Drawing(2)
class DrawScreensD : Drawing(3)
class DrawScreensE : Drawing(4)
class DrawScreensF : Drawing(5)
