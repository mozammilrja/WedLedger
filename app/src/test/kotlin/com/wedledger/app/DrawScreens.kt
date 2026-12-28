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
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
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
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Draws every registered screen with Android's real text and graphics code on this computer, saves the picture, and looks for what a person would notice: text that is
 * cut off, and buttons that are too small to hit. These are native renders but not pictures from a phone; those come from the emulator.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class DrawScreens(private val part: Int) {
    companion object { private const val PARTS = 6; @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "part {0}") fun parts() = (0 until PARTS).toList() }
    /** A text whose value was forgotten, or both of its forms at once. */
    private val GAP = Regex("""%\d\$[sd]|%%""")
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun draw() {
        val only = System.getProperty("shots").orEmpty().split(',').filter { it.isNotBlank() }; val full = System.getProperty("full") == "true"; val dir = File(System.getProperty("shotsDir")!!).apply { mkdirs() }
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
                CompositionLocalProvider(LocalTexts provides texts, LocalConfiguration provides texts.configuration, LocalHub provides world.hub, LocalScreenModel provides m, LocalExportModel provides exports, LocalBackupDesk provides world.backups, LocalScanModel provides scans, LocalNotifications provides bell, LocalUnlock provides unlock, LocalActions provides actions, LocalGo provides Go(null) { }, LocalWeddingDraft provides draft) { WedLedgerTheme(dark, lang) { Box(Modifier.fillMaxSize().background(Wl.color.surface)) { screens[scr]!!.invoke(arg) } } }
            }
        }
        var food = false; var clothes = false; var away = false; var tasks = false; var papers = false; var scanned = false; var chosen = false; var faiths = false
        for (scr in mine.sortedBy { if (world.isFaith(it.name)) 8 else if (world.isChoosing(it.name)) 7 else if (world.isScan(it.name)) 6 else if (world.isPapers(it.name)) 5 else if (world.isKitchen(it.name)) 4 else if (world.isShopping(it.name)) 3 else if (world.isTravel(it.name)) 2 else if (world.isPlanning(it.name)) 1 else 0 }) for ((lang, dark) in if (full) listOf(Lang.EN to false, Lang.EN to true, Lang.HI to false, Lang.HI to true) else listOf(Lang.EN to false)) {
            val name = "${scr.id}_${lang.name.lowercase()}_${if (dark) "dark" else "light"}"
            try {
                if (!tasks && (world.isPlanning(scr.name) || world.isPapers(scr.name))) { now = null; rule.waitForIdle(); runBlocking { world.planning(); world.hub.plans.first { p -> p?.list("permits")?.size == 3 } }; tasks = true }
                if (!away && (world.isTravel(scr.name) || world.isPapers(scr.name))) { now = null; rule.waitForIdle(); runBlocking { world.travel(); world.hub.things.first { it?.stays?.size == 2 }; world.hub.plans.first { p -> p?.list("favours")?.size == 2 }; world.hub.books.first { b -> b?.gifts?.any { it.id == "g6" } == true } }; away = true }
                if (!clothes && (world.isShopping(scr.name) || world.isPapers(scr.name))) { now = null; rule.waitForIdle(); runBlocking { world.shopping(); world.hub.things.first { it?.jewellery?.size == 3 }; world.hub.plans.first { p -> p?.list("trunks")?.size == 2 }; world.hub.books.first { it?.expense("x-r1") != null } }; clothes = true }
                if (!food && world.isKitchen(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.kitchen(); world.hub.kitchen.first { k -> k?.dishes?.size == 3 }; world.hub.plans.first { p -> p?.list("rescue")?.size == 1 }; world.hub.papers.first { p -> p?.setting("crew.pack") != null } }; food = true }
                if (!papers && world.isPapers(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.papers(); world.hub.papers.first { p -> p?.documents?.size == 9 }; world.hub.plans.first { p -> p?.list("regpack")?.size == 5 } }; papers = true }
                if (!scanned && world.isScan(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.scanned(); world.hub.papers.first { p -> p?.scans?.size == 11 && p.scans.none { it.status == com.wedledger.core.model.ScanStatus.NEW } && p.rules.size == 2 }; world.hub.books.first { it?.expense("twin") != null } }; scanned = true }
                if (!chosen && world.isChoosing(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.choosing(); world.hub.papers.first { p -> p?.setting("diet.offer") != null }; world.hub.books.first { it?.wedding?.traditions == "muslim,civil" } }; chosen = true }
                if (!faiths && world.isFaith(scr.name)) { now = null; rule.waitForIdle(); runBlocking { world.faiths(); world.hub.papers.first { p -> p?.mahr?.payments?.size == 1 && p.setting("monks") == "5" }; world.hub.books.first { it?.expense("dn3") != null }; world.hub.plans.first { p -> p?.list("counters")?.size == 2 } }; faiths = true }
                for ((more, arg) in mapOf("" to world.argument(scr.name)) + world.more(scr.name)) {
                    val file = if (more.isEmpty()) name else "${scr.id}-${more}_${name.substringAfter('_')}"
                    now = Shot(scr, lang, dark, arg); rule.waitForIdle(); Thread.sleep(if (world.isPapers(scr.name) || world.isScan(scr.name)) 300 else 60); rule.waitForIdle()
                    val root = rule.onAllNodes(isRoot()).fetchSemanticsNodes().last(); look(root, file, problems)
                    rule.onRoot().captureToImage().asAndroidBitmap().let { b -> File(dir, "$file.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                }
            } catch (e: Throwable) { problems += "$name: ${e.javaClass.simpleName} ${e.message?.take(160)}" }
        }
        world.close(); File(dir, "problems_$part.txt").writeText(problems.joinToString("\n")); assertTrue(problems.joinToString("\n", "\n"), problems.none { ": cut off" !in it && ": small" !in it })
    }

    private fun look(n: SemanticsNode, where: String, out: MutableList<String>) {
        val c = n.config; val b = n.boundsInRoot
        c.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { a -> val r = ArrayList<TextLayoutResult>(); a(r); r.firstOrNull()?.let { if (b.width > 0 && ((0 until it.lineCount).any(it::isLineEllipsized) || it.multiParagraph.height - it.size.height > 2 * n.layoutInfo.density.density || (0 until it.lineCount).any { l -> it.getLineRight(l) - it.getLineLeft(l) > it.size.width + 2 * n.layoutInfo.density.density })) out += "$where: cut off '${it.layoutInput.text.text.take(70)}'" } }
        c.getOrNull(SemanticsProperties.Text)?.forEach { x -> if (GAP.containsMatchIn(x.text)) out += "$where: raw text '${x.text.take(70)}'" }
        // Rows that are scrolled half out of view are smaller only to the eye.
        if (c.getOrNull(SemanticsActions.OnClick) != null && c.getOrNull(SemanticsProperties.Disabled) == null) { val d = n.layoutInfo.density.density; val s = n.size; if (s.height > 0 && (s.height / d < 47.5f || s.width / d < 47.5f)) out += "$where: small ${"%.0f×%.0f".format(s.width / d, s.height / d)} '${(c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text })?.take(50)}'" }
        n.children.forEach { look(it, where, out) }
    }
}
