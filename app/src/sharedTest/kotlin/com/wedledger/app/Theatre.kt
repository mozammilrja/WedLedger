package com.wedledger.app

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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.core.app.ApplicationProvider
import com.wedledger.core.designsystem.WedLedgerTheme
import com.wedledger.core.designsystem.Wl
import com.wedledger.core.model.Lang
import com.wedledger.core.ui.*
import com.wedledger.feature.documents.LocalExportModel
import com.wedledger.feature.scan.LocalScanModel
import com.wedledger.feature.settings.LocalBackupDesk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Shows single screens of the app over the made-up wedding, without the way between them. Where a screen would lead and
 * what it says is written down.
 */
class Theatre(
    private val rule: AndroidComposeTestRule<*, ComponentActivity>,
    private val shape: DeviceConfigurationOverride? = null,
    /** Whether other apps, pickers and dialogs of Android may be asked for. */
    private val outside: Boolean = false,
    /** Skips animations: the clock is moved a few frames instead of until everything stands still. */
    private val quick: Boolean = false,
    /** What else has to stand around a screen, such as a made-up cloud. */
    private val around: @androidx.compose.runtime.Composable (@androidx.compose.runtime.Composable () -> Unit) -> Unit =
        {
            it()
        },
) {
    val screens = allScreens()
    val went = ArrayList<At>()
    val said = ArrayList<String>()
    private val go = Go(null) { went += it }
    private val shell =
        Shell({ said += "language" }, { said += "theme" }, { said += "amounts" }) { text, _, _ -> said += text }
    val world =
        World(ApplicationProvider.getApplicationContext()).also { w ->
            runBlocking {
                w.fill()
                w.lock.pin.set("2580")
                w.hub.books.first { it != null }
            }
        }

    private class Ear(c: android.content.Context) : com.wedledger.core.scan.VoiceEar(c) {
        override val isThere = true

        override suspend fun state(l: Lang) =
            if (l == Lang.EN) com.wedledger.core.scan.Speech.READY else com.wedledger.core.scan.Speech.CAN_LOAD
    }

    private val scans by lazy {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>()
        com.wedledger.feature.scan.ScanModel(
            world.scans,
            com.wedledger.core.scan.FolderWatch(
                c,
                world.scans,
                world.hub,
                world.clock,
                kotlinx.coroutines.Dispatchers.IO,
            ),
            world.reader,
            Ear(c),
        )
    }
    private val bell =
        Notifications(
            { true },
            {},
            {},
            {},
            {
                listOf(
                    Bell("a", com.wedledger.core.localization.R.string.payments_due, 4),
                    Bell("b", com.wedledger.core.localization.R.string.tasks, 3),
                    Bell("c", com.wedledger.core.localization.R.string.budget_and_backup, 2),
                )
            },
        )

    data class Shot(val scr: Scr, val lang: Lang, val dark: Boolean, val arg: String?)

    private var now by mutableStateOf<Shot?>(null)
    private var turn by mutableStateOf(0)

    fun settle(ms: Long = 48) {
        if (quick) rule.mainClock.advanceTimeBy(ms)
        rule.waitForIdle()
    }

    init {
        if (quick) rule.mainClock.autoAdvance = false
        rule.setContent {
            val (scr, lang, dark, arg) = now ?: return@setContent
            key(scr, lang, dark, arg, turn) {
                val texts = rule.activity.texts(lang)
                val m = remember { world.model() }
                val exports = remember { world.exports() }
                val unlock = remember { Unlock(null, world.lock) }
                val actions = remember { Actions(if (outside) rule.activity else null, world.documents, null) }
                val draft =
                    rememberForm("draft") {
                        mapOf(
                            "id" to "x",
                            "one" to "Aarav",
                            "two" to "Meera",
                            "city" to "Lucknow, Uttar Pradesh",
                            "mode" to "BOTH",
                            "guests" to "350",
                            "main" to "2027-12-14",
                            "span" to "1",
                            "budget" to "1500000",
                        )
                    }
                CompositionLocalProvider(
                    LocalTexts provides texts,
                    LocalConfiguration provides texts.configuration,
                    LocalHub provides world.hub,
                    LocalScreenModel provides m,
                    LocalExportModel provides exports,
                    LocalBackupDesk provides world.backups,
                    LocalScanModel provides scans,
                    LocalNotifications provides bell,
                    LocalUnlock provides unlock,
                    LocalActions provides actions,
                    LocalGo provides go,
                    LocalShell provides shell,
                    LocalWeddingDraft provides draft,
                ) {
                    val content =
                        @androidx.compose.runtime.Composable {
                            WedLedgerTheme(dark, lang) {
                                Box(Modifier.fillMaxSize().background(Wl.color.surface)) { screens[scr]!!.invoke(arg) }
                            }
                        }
                    around { if (shape == null) content() else DeviceConfigurationOverride(shape) { content() } }
                }
            }
        }
    }

    fun hide() {
        now = null
        settle()
    }

    /** The screen from the start, even if it was shown before. */
    fun show(scr: Scr, lang: Lang = Lang.EN, dark: Boolean = false, arg: String? = world.argument(scr.name)) {
        turn++
        now = Shot(scr, lang, dark, arg)
        settle()
        // Improving a picture takes a moment on this computer.
        Thread.sleep(
            if (quick) 25
            else if (scr == Scr.S304) 2_000 else if (world.isPapers(scr.name) || world.isScan(scr.name)) 300 else 60
        )
        settle()
    }

    /** Screens that need more of the wedding come later, so the others look as the design shows them. */
    fun order(name: String): Int =
        if (world.isFaith(name)) 8
        else if (world.isChoosing(name)) 7
        else if (world.isScan(name)) 6
        else if (world.isPapers(name)) 5
        else if (world.isKitchen(name)) 4
        else if (world.isShopping(name)) 3 else if (world.isTravel(name)) 2 else if (world.isPlanning(name)) 1 else 0

    private var food = false
    private var clothes = false
    private var away = false
    private var tasks = false
    private var papers = false
    private var scanned = false
    private var chosen = false
    private var faiths = false

    fun prepare(name: String) {
        if (!tasks && (world.isPlanning(name) || world.isPapers(name))) {
            hide()
            runBlocking {
                world.planning()
                world.hub.plans.first { p -> p?.list("permits")?.size == 3 }
            }
            tasks = true
        }
        if (!away && (world.isTravel(name) || world.isPapers(name))) {
            hide()
            runBlocking {
                world.travel()
                world.hub.things.first { it?.stays?.size == 2 }
                world.hub.plans.first { p -> p?.list("favours")?.size == 2 }
                world.hub.books.first { b -> b?.gifts?.any { it.id == "g6" } == true }
            }
            away = true
        }
        if (!clothes && (world.isShopping(name) || world.isPapers(name))) {
            hide()
            runBlocking {
                world.shopping()
                world.hub.things.first { it?.jewellery?.size == 3 }
                world.hub.plans.first { p -> p?.list("trunks")?.size == 2 }
                world.hub.books.first { it?.expense("x-r1") != null }
            }
            clothes = true
        }
        if (!food && world.isKitchen(name)) {
            hide()
            runBlocking {
                world.kitchen()
                world.hub.kitchen.first { k -> k?.dishes?.size == 3 }
                world.hub.plans.first { p -> p?.list("rescue")?.size == 1 }
                world.hub.papers.first { p -> p?.setting("crew.pack") != null }
            }
            food = true
        }
        if (!papers && world.isPapers(name)) {
            hide()
            runBlocking {
                world.papers()
                world.hub.papers.first { p -> p?.documents?.size == 9 }
                world.hub.plans.first { p -> p?.list("regpack")?.size == 5 }
            }
            papers = true
        }
        if (!scanned && world.isScan(name)) {
            hide()
            runBlocking {
                world.scanned()
                world.hub.papers.first { p ->
                    p?.scans?.size == 11 &&
                        p.scans.none { it.status == com.wedledger.core.model.ScanStatus.NEW } &&
                        p.rules.size == 2
                }
                world.hub.books.first { it?.expense("twin") != null }
            }
            scanned = true
        }
        if (!chosen && world.isChoosing(name)) {
            hide()
            runBlocking {
                world.choosing()
                world.hub.papers.first { p -> p?.setting("diet.offer") != null }
                world.hub.books.first { it?.wedding?.traditions == "muslim,civil" }
            }
            chosen = true
        }
        if (!faiths && world.isFaith(name)) {
            hide()
            runBlocking {
                world.faiths()
                world.hub.papers.first { p -> p?.mahr?.payments?.size == 1 && p.setting("monks") == "5" }
                world.hub.books.first { it?.expense("dn3") != null }
                world.hub.plans.first { p -> p?.list("milni")?.size == 2 }
            }
            faiths = true
        }
    }

    /** Everything there is, for tests that change the wedding while they go through its screens. */
    fun prepareAll() = listOf("S256", "S206", "S166", "S186", "S279", "S301", "S341", "S351").forEach(::prepare)

    fun close() = world.close()
}
