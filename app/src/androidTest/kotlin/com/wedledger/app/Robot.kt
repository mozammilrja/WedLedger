package com.wedledger.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.wedledger.core.data.kitchen
import com.wedledger.core.finance.Books
import com.wedledger.core.inventory.Kitchen
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.notifications.Reminders
import com.wedledger.core.ui.Scr
import com.wedledger.core.ui.say
import com.wedledger.core.ui.texts
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * Uses the app the way a person does: finds things by the words on them, scrolls until they are there, taps and types.
 */
class Robot(private val rule: AndroidComposeTestRule<*, MainActivity>) {
    val app: Context = ApplicationProvider.getApplicationContext()
    val door: TestDoor = EntryPointAccessors.fromApplication(app, TestDoor::class.java)
    var lang = Lang.EN

    fun s(id: Int, vararg a: Any): String = app.texts(lang).say(id, *a)

    // ---- looking
    private fun nodes(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes(atLeastOneRootRequired = false)

    fun words(): String =
        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes(false).joinToString(" ‖ ") { r ->
            val out = ArrayList<String>()
            fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
                n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
                n.config.getOrNull(SemanticsProperties.EditableText)?.let {
                    if (it.text.isNotEmpty()) out += "[${it.text}]"
                }
                n.children.forEach(::walk)
            }
            walk(r)
            out.joinToString(" | ")
        }

    fun wait(what: String, ms: Long = 12_000, f: () -> Boolean) {
        try {
            rule.waitUntil(ms) { f() }
        } catch (e: ComposeTimeoutException) {
            picture("failed")
            val here = words()
            runCatching { rule.onAllNodes(hasScrollToIndexAction()).onLast().performScrollToIndex(0) }
            throw AssertionError(
                "never came: $what\non the screen: ${here.take(1_500)}\nat the top: ${words().take(1_500)}"
            )
        }
    }

    fun at(scr: Scr): Robot {
        wait("screen ${scr.id}") { nodes(hasTestTag("screen-${scr.id}")).isNotEmpty() }
        rule.waitForIdle()
        return this
    }

    /** Scrolls the page until [m] can be seen. False if it isn't there at all. */
    private fun reach(m: SemanticsMatcher): Boolean {
        if (nodes(m).isNotEmpty()) {
            runCatching { rule.onAllNodes(m).onFirst().performScrollTo() }
            return true
        }
        val lists = rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes(false).size
        for (i in lists - 1 downTo 0) if (
            runCatching { rule.onAllNodes(hasScrollToNodeAction())[i].performScrollToNode(m) }.isSuccess &&
                nodes(m).isNotEmpty()
        )
            return true
        return false
    }

    fun sees(text: String): Boolean {
        rule.waitForIdle()
        return reach(hasText(text, substring = true, ignoreCase = true))
    }

    fun see(vararg texts: String): Robot {
        for (t in texts) wait("“$t”") { sees(t) }
        return this
    }

    fun see(id: Int, vararg a: Any) = see(s(id, *a))

    fun hides(text: String): Robot {
        if (sees(text)) throw AssertionError("“$text” should not be here: ${words().take(1_500)}")
        return this
    }

    // ---- doing
    private fun named(text: String) = hasText(text, ignoreCase = true) or hasContentDescription(text, ignoreCase = true)

    /**
     * The app ignores a second tap within a third of a second, so nobody opens a page twice. A person is never that
     * fast.
     */
    private var last = 0L

    private fun likeAPerson() {
        val gap = android.os.SystemClock.uptimeMillis() - last
        if (gap < 380) Thread.sleep(380 - gap)
    }

    /** The pause counts from when the app has dealt with the tap, not from before it: a busy emulator needs a while. */
    private fun tapped() {
        rule.waitForIdle()
        last = android.os.SystemClock.uptimeMillis()
    }

    /**
     * Brings the thing into sight and waits until it stays there. When a list closes, the keyboard may come back and
     * push the field that is next out of sight; a tap would then go nowhere. Nobody taps what they can't see. The tap
     * itself is never repeated: one that the app swallows still fails the test.
     */
    private fun inSight(find: () -> SemanticsNodeInteraction) {
        var before = androidx.compose.ui.geometry.Rect.Zero
        val until = android.os.SystemClock.uptimeMillis() + 5_000
        while (android.os.SystemClock.uptimeMillis() < until) {
            rule.waitForIdle()
            val now = runCatching { find().fetchSemanticsNode().boundsInWindow }.getOrNull() ?: return
            if (now.isEmpty) runCatching { find().performScrollTo() } else if (now == before) return
            before = now
            Thread.sleep(60)
        }
    }

    fun tap(text: String, n: Int = 0): Robot {
        likeAPerson()
        val m = named(text) and hasClickAction() and isEnabled()
        wait("button “$text”") { reach(m) }
        val all = rule.onAllNodes(m)
        val i = if (n < 0) nodes(m).size + n else n
        runCatching { all[i].performScrollTo() }
        inSight { all[i] }
        all[i].performClick()
        tapped()
        return this
    }

    fun tap(id: Int, n: Int = 0) = tap(s(id), n)

    /** The first thing to tap whose text contains [part]: a row with a name, an amount and more. */
    fun open(part: String, n: Int = 0): Robot {
        likeAPerson()
        val m =
            (hasText(part, substring = true, ignoreCase = true) or
                hasContentDescription(part, substring = true, ignoreCase = true)) and
                hasClickAction() and
                hasSetTextAction().not()
        wait("row with “$part”") { reach(m) }
        runCatching { one(m, n).performScrollTo() }
        inSight { one(m, n) }
        one(m, n).performClick()
        tapped()
        return this
    }

    /** Counted from the end when negative. */
    private fun one(m: SemanticsMatcher, n: Int) = rule.onAllNodes(m)[if (n < 0) nodes(m).size + n else n]

    fun type(label: String, value: String, n: Int = 0): Robot {
        val m = hasContentDescription(label, ignoreCase = true) and hasSetTextAction()
        wait("field “$label”") { reach(m) }
        runCatching { one(m, n).performScrollTo() }
        one(m, n).performTextReplacement(value)
        rule.waitForIdle()
        return this
    }

    fun type(id: Int, value: String, n: Int = 0) = type(s(id), value, n)

    /** Chooses [option] in the list that opens from the field [label]. */
    fun pick(label: String, option: String, n: Int = 0): Robot {
        val m = hasContentDescription("$label:", substring = true, ignoreCase = true) and hasClickAction()
        wait("list “$label”") { reach(m) }
        runCatching { one(m, n).performScrollTo() }
        inSight { one(m, n) }
        one(m, n).performClick()
        rule.waitForIdle()
        val o =
            hasText(option, ignoreCase = true) and
                hasClickAction() and
                hasSetTextAction().not() and
                hasContentDescription("$label:", substring = true, ignoreCase = true).not()
        if (nodes(o).isEmpty()) {
            val q = hasSetTextAction() and hasContentDescription(label, ignoreCase = true).not()
            if (nodes(q).isNotEmpty()) rule.onAllNodes(q).onLast().performTextReplacement(option)
        }
        wait("choice “$option” in “$label”") { reach(o) }
        inSight { rule.onAllNodes(o).onLast() }
        rule.onAllNodes(o).onLast().performClick()
        rule.waitForIdle()
        return this
    }

    fun pick(label: Int, option: String, n: Int = 0) = pick(s(label), option, n)

    fun toggle(id: Int) = tap(s(id))

    /** Time that only the app's own clock knows: pauses and messages in a test end when it is moved. */
    fun later(ms: Long): Robot {
        rule.mainClock.advanceTimeBy(ms)
        rule.waitForIdle()
        return this
    }

    fun back(): Robot {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        return this
    }

    /** Straight to a screen, the way a tapped reminder opens one. */
    fun go(scr: Scr, arg: String? = null): Robot {
        rule.runOnUiThread {
            rule.activity.startActivity(
                Intent(rule.activity, MainActivity::class.java)
                    .putExtra(Reminders.SCREEN, scr.id)
                    .putExtra(Reminders.ARG, arg)
            )
        }
        return at(scr)
    }

    // ---- behind the screens
    fun <T> behind(f: suspend TestDoor.() -> T): T = runBlocking { withTimeout(60_000) { door.f() } }

    val books: Books
        get() = behind { fresh() }

    private suspend fun TestDoor.fresh(): Books {
        val id = hub().weddingId.filterNotNull().first()
        return hub().of(id)!!.first
    }

    val kitchen: Kitchen
        get() = behind {
            val id = hub().weddingId.filterNotNull().first()
            val dao = database().records()
            val w = dao.getWedding(id)!!
            Kitchen(dao.kitchen(id), w.mode, java.time.LocalDate.now())
        }

    val papers: com.wedledger.core.data.Papers
        get() = behind { hub().of(hub().weddingId.filterNotNull().first())!!.second }

    val households
        get() = behind { database().records().listHousehold(hub().weddingId.filterNotNull().first()) }.size

    /** Puts a made-up paper into the app the way a chosen photo gets in, and waits until the phone has read it. */
    fun scan(sample: String, kind: ScanKind? = null): Scan {
        val x = com.wedledger.core.testing.Samples.ALL.first { it.title == sample }
        val id = behind {
            val w = hub().weddingId.filterNotNull().first()
            val side = database().records().getWedding(w)!!.mode.defaultSide
            (scans()
                    .begin(
                        w,
                        side,
                        kind,
                        listOf(
                            com.wedledger.core.scan.Incoming("$sample.png", "image/png") { painted(x).inputStream() }
                        ),
                    ) as com.wedledger.core.common.Outcome.Done)
                .value
                .also { scans().read() }
        }
        fun now() = behind { database().records().getScan(hub().weddingId.filterNotNull().first(), id)!! }
        wait("the scan of “$sample”", 60_000) { now().status != ScanStatus.NEW }
        return now()
    }

    fun until(what: String, f: () -> Boolean) = wait(what) { f() }

    /** An empty app that has been introduced already. */
    fun clean(): Robot {
        behind {
            for (w in database().records().listWedding()) backups().portable.forget(setup().erase(w.id))
            preferences().change {
                com.wedledger.core.data.Prefs(onboarded = true, lang = lang, blockScreenshots = false)
            }
            lock().pin.remove()
            lock().unlocked()
        }
        return this
    }

    /** The made-up wedding with all its papers, copied into the app's own encrypted database and folders. */
    fun madeUp(): World {
        val w = World(app)
        behind {
            w.fill()
            w.planning()
            w.travel()
            w.shopping()
            w.kitchen()
            w.papers()
            w.scanned()
            w.faiths()
        }
        copy(w.db.openHelper.readableDatabase, door.database().openHelper.writableDatabase)
        for (f in w.documents.folder.listFiles().orEmpty()) w.secure.open(f).use {
            door.files().write(it, File(door.documents().folder, f.name))
        }
        behind { hub().choose("demo") }
        until("the made-up wedding") { books.wedding.id == "demo" }
        return w
    }

    /** Row by row from one database into the other. */
    private fun copy(from: SupportSQLiteDatabase, to: SupportSQLiteDatabase) {
        val tables =
            from
                .query(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'android_%' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'room_%'"
                )
                .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        to.execSQL("PRAGMA foreign_keys=OFF")
        to.beginTransaction()
        try {
            for (t in tables) from.query("SELECT * FROM `$t`").use { c ->
                val cols = c.columnNames
                val sql =
                    "INSERT OR REPLACE INTO `$t` (${cols.joinToString { "`$it`" }}) VALUES (${cols.joinToString { "?" }})"
                while (c.moveToNext()) to.execSQL(
                    sql,
                    Array<Any?>(cols.size) { i ->
                        when (c.getType(i)) {
                            android.database.Cursor.FIELD_TYPE_NULL -> null
                            android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                            android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                            else -> c.getString(i)
                        }
                    },
                )
            }
            to.setTransactionSuccessful()
        } finally {
            to.endTransaction()
            to.execSQL("PRAGMA foreign_keys=ON")
        }
        door.database().invalidationTracker.refreshAsync()
    }

    /** A wedding made with the app's own first pages. */
    fun wedding(
        one: String,
        two: String,
        side: Int,
        budget: String,
        guests: String = "",
        city: String = "Lucknow",
    ): Robot {
        go(Scr.S017)
        type(R.string.partner_1, one)
        type(R.string.partner_2, two)
        type(R.string.primary_city_state, city)
        tap(side)
        if (guests.isNotEmpty()) type(R.string.estimated_guests, guests)
        tap(R.string.set_wedding_dates)
        at(Scr.S018)
        tap(R.string.next_month)
        tap(R.string.next_month)
        tap(R.string.next_month)
        val main = java.time.YearMonth.now().plusMonths(3).atDay(14)
        tap(com.wedledger.core.model.Format.date(main, lang))
        tap(R.string.set_initial_budget)
        at(Scr.S019)
        type(R.string.total_wedding_budget, budget)
        tap(R.string.create_wedding)
        at(Scr.S020)
        see(budget.toLong().let { rupees(it) })
        tap(R.string.open_home_dashboard)
        return at(Scr.S039)
    }

    /** One more wedding beside the first. */
    fun wedding2(one: String, two: String): Robot {
        go(Scr.S017)
        type(R.string.partner_1, one)
        type(R.string.partner_2, two)
        tap(R.string.set_wedding_dates)
        at(Scr.S018)
        tap(R.string.date_not_fixed_yet)
        at(Scr.S019)
        tap(R.string.create_wedding)
        at(Scr.S020)
        tap(R.string.open_home_dashboard)
        return at(Scr.S039)
    }

    fun rupees(n: Long) = Format.money(Money.rupees(n))

    fun expense(
        title: String,
        amount: String,
        category: String,
        paid: String? = null,
        vendor: String? = null,
        side: String? = null,
        ceremony: String? = null,
        invoice: String? = null,
        how: String? = null,
        ref: String? = null,
    ): Robot {
        go(Scr.S081)
        type(R.string.expense_amount, amount)
        type(R.string.description, title)
        pick(R.string.category, category)
        if (ceremony != null) pick(R.string.ceremony, ceremony)
        if (vendor != null) pick(R.string.vendor, vendor)
        if (side != null) pick(R.string.whose_expense, side)
        if (paid == null) toggle(R.string.paid_now)
        else {
            if (how != null) pick(R.string.payment_mode, how)
            type(R.string.of_which_paid, paid)
            if (ref != null) type(R.string.reference, ref)
        }
        if (invoice != null) {
            tap(R.string.more_details)
            type(R.string.invoice_number, invoice)
        }
        tap(R.string.save_expense)
        at(Scr.S082)
        return see(title)
    }

    fun picture(name: String) {
        val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val f = File(app.filesDir, "shots").apply { mkdirs() }
        File(f, "$name.webp").outputStream().use { b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 80, it) }
        android.util.Log.i("Robot", "picture $name")
    }
}
