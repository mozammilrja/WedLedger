package com.wedledger.app

import android.app.NotificationManager
import android.net.Uri
import android.view.WindowInsets
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.wedledger.core.backup.Step
import com.wedledger.core.data.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.testing.Samples
import com.wedledger.core.ui.Scr
import java.io.File
import java.time.LocalDate
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What only a phone can prove: encryption on the disk, the key in Android's key store, the lock, notifications, and
 * that no wedding sees another one.
 */
@RunWith(AndroidJUnit4::class)
class SystemTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }

    private fun files() =
        r.app.filesDir.parentFile!!
            .walkTopDown()
            .filter { it.isFile && "code_cache" !in it.path && "profile" !in it.path }
            .toList()

    @Test
    fun backDismissesKeyboardAndPreservesTheForm() {
        r.clean()
        r.go(Scr.S017)
        val field = rule.onNode(hasContentDescription(r.s(R.string.partner_1)) and hasSetTextAction())
        field.performClick().performTextInput("Nisha")
        fun keyboard() = rule.runOnIdle {
            rule.activity.window.decorView.rootWindowInsets.isVisible(WindowInsets.Type.ime())
        }
        r.until("software keyboard opens") { keyboard() }
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        r.until("software keyboard closes") { !keyboard() }
        r.at(Scr.S017).see("Nisha")
        r.type(R.string.partner_2, "Dev").tap(R.string.joint).tap(R.string.set_wedding_dates).at(Scr.S018)
        r.back().at(Scr.S017).see("Nisha", "Dev")
    }

    /** Two quick taps on one button: the page opens once, so one step back leads to where the taps were. */
    @Test
    fun aDoubleTapOpensAPageOnce() {
        r.clean()
        r.go(Scr.S017)
        r.type(R.string.partner_1, "Nisha").type(R.string.partner_2, "Dev").tap(R.string.joint)
        val button = rule.onNode(hasText(r.s(R.string.set_wedding_dates), ignoreCase = true) and hasClickAction())
        button.performTouchInput {
            click()
            advanceEventTime(90)
            click()
        }
        r.at(Scr.S018)
        r.back().at(Scr.S017).see("Nisha", "Dev")
    }

    @Test
    fun everythingOnTheDiskIsEncrypted() {
        r.clean()
        r.wedding("Zarminagul", "Vikramaditya", R.string.joint, "1500000")
        r.expense("Chandelierhire", "77777", "Decoration", paid = "77777", ref = "UTRSECRET99")
        val w = r.books.wedding.id
        val had = File(r.app.filesDir, "documents").list().orEmpty().toSet()
        r.behind {
            documents()
                .add(w, Side.SHARED, painted(Samples.ALL.first()).inputStream(), "Paper", "image/png", DocKind.BILL)
            ledger().saveMahr(w, "m", Mahr("m", w, 75_000.rupees, otherItems = "Zamzamwater"))
        }
        r.behind {
            database().openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        }
        val db = r.app.getDatabasePath(WedLedgerDatabase.NAME)
        assertTrue(db.length() > 100_000)
        assertNotEquals("SQLite format 3", String(db.readBytes(), 0, 15))
        val secret = listOf("Zarminagul", "Vikramaditya", "Chandelierhire", "UTRSECRET99", "Zamzamwater")
        val open =
            files().flatMap { f ->
                val t = f.readText(Charsets.ISO_8859_1)
                val u = f.readBytes().let { String(it, Charsets.UTF_16LE) }
                secret.filter { it in t || it in u }.map { "$it in ${f.path}" }
            }
        assertEquals("readable on the disk", emptyList<String>(), open)
        val paper = File(r.app.filesDir, "documents").listFiles().orEmpty().filter { it.name !in had }
        assertEquals(1, paper.size)
        assertNotEquals("a PNG would begin like this", 0x89.toByte(), paper[0].readBytes()[0])
        assertArrayEquals(
            byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()),
            r.behind {
                documents().open(database().records().listDocument(w).single()).use { it.readBytes().copyOf(4) }
            },
        )
        System.loadLibrary("sqlcipher")
        for (key in listOf(ByteArray(0), "x'${"00".repeat(32)}'".toByteArray())) assertThrows(Exception::class.java) {
            SQLiteDatabase.openDatabase(db.path, key, null, SQLiteDatabase.OPEN_READONLY, null, null).use { d ->
                d.rawQuery("SELECT COUNT(*) FROM sqlite_master", null).use {
                    it.moveToFirst()
                    it.getLong(0)
                }
            }
        }
    }

    @Test
    fun theLockHidesTheAppAndKeepsWhatWasTyped() {
        r.clean()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        r.go(Scr.S081).type(R.string.expense_amount, "123456").type(R.string.description, "Half written")
        r.behind {
            lock().pin.set("2580")
            preferences().change { it.copy(lockAfterMs = 0) }
        }
        rule.runOnUiThread { r.door.lock().lockNow() }
        r.see(r.s(R.string.enter_your_pin))
        assertFalse("nothing of the page is left, not even for a screen reader", "Half written" in r.words())
        for (c in "1111") r.tap(c.toString())
        r.see(r.s(R.string.wrong_pin_tries_left, 4))
        r.later(600)
        for (c in "2580") r.tap(c.toString())
        r.at(Scr.S081).see("Half written").see("1,23,456")
        r.behind {
            lock().pin.remove()
            preferences().change { it.copy(lockAfterMs = 60_000) }
        }
    }

    @Test
    fun reminderArrives() {
        r.clean()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        val w = r.books.wedding.id
        val m = r.app.getSystemService(NotificationManager::class.java)
        m.cancelAll()
        val at = java.time.LocalTime.now().minusMinutes(2).withNano(0)
        r.behind {
            registry()
                .save(
                    w,
                    "t",
                    Task(
                        "t1",
                        w,
                        Side.SHARED,
                        "Hall instalment: ₹1,25,000",
                        dueOn = LocalDate.now(),
                        dueAt = at,
                        remind = true,
                    ),
                )
                .let { assertTrue("$it", it is com.wedledger.core.common.Outcome.Done) }
            registry()
                .save(
                    w,
                    "t2",
                    Task("t2", w, Side.SHARED, "Later", dueOn = LocalDate.now().plusDays(1), dueAt = at, remind = true),
                )
            preferences().change { it.copy(quietAtNight = false) }
            reminders().refresh()
        }
        r.until("the notification") {
            m.activeNotifications.any {
                it.notification.extras.getCharSequence("android.title").toString().contains("Hall instalment") ||
                    it.notification.extras.getCharSequence("android.text").toString().contains("Hall instalment")
            }
        }
        val n =
            m.activeNotifications
                .first {
                    "Hall instalment" in
                        it.notification.extras.getCharSequence("android.title").toString() +
                            it.notification.extras.getCharSequence("android.text")
                }
                .notification
        assertEquals("the lock screen shows no amount", android.app.Notification.VISIBILITY_PRIVATE, n.visibility)
        assertFalse("₹" in n.publicVersion?.extras?.getCharSequence("android.text").toString())
        m.cancelAll()
    }

    @Test
    fun oneWeddingNeverSeesTheOther() {
        r.clean()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        r.expense("Hall", "300000", "Venue")
        val a = r.books
        r.wedding2("Zoya", "Tariq")
        r.expense("Tent", "40000", "Decoration", paid = "40000")
        val b = r.books
        assertNotEquals(a.wedding.id, b.wedding.id)
        assertEquals(listOf("Tent"), b.expenses.map { it.title })
        assertEquals(40_000.rupees, b.total.actual)
        val refused = r.behind {
            ledger()
                .pay(
                    b.wedding.id,
                    "x",
                    NewPayment(
                        Payment(
                            "px",
                            b.wedding.id,
                            Side.SHARED,
                            100.rupees,
                            LocalDate.now(),
                            Method.UPI,
                            "x",
                            accountId = b.wedding.id + ":cash",
                        ),
                        listOf(a.expenses.single().id to 100.rupees),
                    ),
                )
        }
        assertTrue("$refused", refused is com.wedledger.core.common.Outcome.Refused)
        r.go(Scr.X07, "Hall").hides("₹3,00,000")
        r.go(Scr.S022).see("Aarav & Meera", "Zoya & Tariq")
        assertEquals(300_000.rupees, r.behind { hub().of(a.wedding.id)!!.first.total.actual })
    }

    /**
     * Stock that was used but never bought can't be entered in the app. Here it is written past the desk, as a mistake
     * in some version might do it. The backup is a true copy all the same, and may be the only one there is.
     */
    @Test
    fun aBackupWhoseSumsDisagreeComesWithAWarning() {
        r.clean()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        val w = r.books.wedding.id
        r.behind {
            val dao = database().records()
            val i = dao.listGroceryItem(w).first()
            dao.add(
                StockMove(
                    "odd",
                    w,
                    i.id,
                    "$w:home",
                    MoveKind.CONSUMED,
                    Qty(-1_000),
                    Money(-100),
                    LocalDate.now(),
                    at = 1,
                )
            )
        }
        val f = File(r.app.filesDir, "check/odd.wlbackup").apply { parentFile!!.mkdirs() }
        val desk = r.door.backups()
        fun ended() = desk.now.value.let { it !is Step.Working && it !is Step.Idle }
        desk.seen()
        desk.save(Uri.fromFile(f), "lamp-river-seven-42".toCharArray(), true)
        r.wait("the backup", 120_000, ::ended)
        assertEquals("${desk.now.value}", false, (desk.now.value as? Step.Saved)?.addsUp)
        r.go(Scr.S294).see(r.s(R.string.saved_with_wrong_sums))
        r.go(Scr.S296)
        desk.seen()
        desk.read(Uri.fromFile(f), "lamp-river-seven-42".toCharArray())
        r.wait("the restore", 120_000, ::ended)
        assertEquals(false, (desk.now.value as? Step.Ready)?.staged?.addsUp)
        r.see(r.s(R.string.backup_wrong_sums), r.s(R.string.replace_))
        desk.seen()
        f.delete()
        r.clean()
    }
}
