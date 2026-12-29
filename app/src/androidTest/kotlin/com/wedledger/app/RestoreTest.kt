package com.wedledger.app

import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.wedledger.core.backup.Step
import com.wedledger.core.backup.Trouble
import com.wedledger.core.data.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.testing.Samples
import com.wedledger.core.ui.Scr
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Scenario I in steps. scripts/restore_check.sh runs them one by one and wipes the app in between, so the restore
 * really goes into an empty installation.
 */
@RunWith(AndroidJUnit4::class)
class RestoreTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }
    private val dir
        get() = File(r.app.filesDir, "check").apply { mkdirs() }

    private val file
        get() = File(dir, "test.wlbackup")

    private val word = "lamp-river-seven-42"

    private fun sha(b: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /**
     * Everything that has to be the same afterwards: rows of every table, the totals of money and stock, and the
     * content of every paper.
     */
    private fun print(): String = r.behind {
        val d = database().openHelper.readableDatabase
        val t =
            d.query(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'android_%' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('room_master_table','backups') ORDER BY name"
                )
                .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        val out = StringBuilder()
        for (n in t) out.append(n)
            .append('=')
            .append(
                d.query("SELECT COUNT(*) FROM `$n`").use {
                    it.moveToFirst()
                    it.getLong(0)
                }
            )
            .append('\n')
        val dao = database().records()
        for (w in dao.listWedding()) {
            val (b, _) = hub().of(w.id)!!
            val k = com.wedledger.core.inventory.Kitchen(dao.kitchen(w.id), w.mode, java.time.LocalDate.of(2027, 1, 1))
            out.append(
                "${w.title}: ${b.total} gifts ${b.giftMoney} stock ${k.stockValue} ${k.byItem.filter { it.onHand.isPositive }.map { it.item.name to it.onHand.milli }} sound ${b.isSound && k.isSound}\n"
            )
            for (x in dao.listDocument(w.id).filter { !it.archived }.sortedBy { it.id }) out.append(
                "${x.id} ${x.sha256} ${sha(documents().open(x).use { it.readBytes() }) == x.sha256}\n"
            )
        }
        out.toString()
    }

    private fun wait(): Step {
        r.wait("the backup desk", 60_000) { r.door.backups().now.value.let { it !is Step.Working && it !is Step.Idle } }
        return r.door.backups().now.value
    }

    @Test
    fun one_save() {
        r.clean()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000", "350")
        val w = r.books.wedding.id
        r.expense("Hall", "525000", "Venue", paid = "325000", invoice = "GBL-77")
        r.expense("Caterer", "450000", "Catering", paid = "325000")
        r.behind {
            ledger().saveVendor(w, "v", Vendor("s", w, Side.SHARED, VendorKind.SUPPLIER, "Agarwal"))
            pantry()
                .buy(
                    w,
                    "p",
                    NewPurchase(
                        Purchase(
                            "p1",
                            w,
                            Side.SHARED,
                            "s",
                            "A-1",
                            java.time.LocalDate.now(),
                            null,
                            com.wedledger.core.model.Money.ZERO,
                            total = Money.ZERO,
                            expenseId = "pe1",
                        ),
                        listOf(
                            InvoiceLine(
                                "$w:i:basmatirice",
                                "",
                                java.math.BigDecimal(50),
                                MeasureUnit.KILOGRAM,
                                90.rupees,
                            )
                        ),
                        Catalogue.categoryId(w, "groceries"),
                        receiveInto = "$w:home",
                    ),
                )
            ledger().saveMahr(w, "m", Mahr("m", w, 75_000.rupees, 125_000.rupees))
            for ((i, s) in Samples.ALL.take(3).withIndex()) documents()
                .add(w, Side.SHARED, painted(s).inputStream(), "Paper $i", "image/png", DocKind.BILL, private = i == 2)
        }
        assertEquals(3, r.kitchen.let { r.papers.documents.size })
        assertEquals(50_000_000L, r.kitchen.inStock.single().onHand.milli)
        r.door.backups().save(Uri.fromFile(file), word.toCharArray(), true)
        val s = wait()
        assertTrue("$s", s is Step.Saved)
        assertTrue(file.length() > 50_000)
        File(dir, "print.txt").writeText(print())
        for (x in listOf("Aarav", "GBL-77", "Agarwal", "SQLite format 3")) assertFalse(
            "“$x” is readable in the backup",
            String(file.readBytes(), Charsets.ISO_8859_1).contains(x),
        )
        assertEquals("the backup is noted", 1, r.behind { database().records().listBackupRecord() }.size)
    }

    /** On the wiped phone: another wedding is there already. Nothing that goes wrong may touch it. */
    @Test
    fun two_refused() {
        r.clean()
        r.wedding("Zoya", "Tariq", R.string.joint, "800000")
        r.expense("Tent", "40000", "Decoration", paid = "40000")
        val before = print()
        val desk = r.door.backups()
        fun fails(f: File, w: String, vararg why: Trouble) {
            desk.seen()
            desk.read(Uri.fromFile(f), w.toCharArray())
            val s = wait()
            assertTrue("$s", s is Step.Failed && s.why in why)
            assertEquals("the data is as it was", before, print())
        }
        fails(file, "wrong-password-1", Trouble.CANT_OPEN)
        val b = file.readBytes()
        val bad = File(dir, "bad.wlbackup")
        bad.writeBytes(b.copyOf(b.size / 2))
        fails(bad, word, Trouble.CANT_OPEN, Trouble.DAMAGED, Trouble.INCOMPLETE)
        bad.writeBytes(b.clone().also { it[b.size / 2] = (it[b.size / 2] + 1).toByte() })
        fails(bad, word, Trouble.CANT_OPEN, Trouble.DAMAGED)
        bad.writeBytes("no backup at all".toByteArray())
        fails(bad, word, Trouble.NOT_A_BACKUP)
        File(dir, "other.txt").writeText(before)
    }

    /** Ends with the app closing itself, as it does for the user. */
    @Test
    fun three_accept() {
        val desk = r.door.backups()
        desk.seen()
        desk.read(Uri.fromFile(file), word.toCharArray())
        val s = wait()
        assertTrue("$s", s is Step.Ready)
        assertEquals("nothing is changed before the yes", File(dir, "other.txt").readText(), print())
        File(dir, "ready-to-restore").writeText("ok")
        desk.accept((s as Step.Ready).staged)
    }

    @Test
    fun four_same() {
        assertEquals(File(dir, "print.txt").readText(), print())
        assertTrue(r.door.backups().backups.canUndo)
        assertFalse(r.door.backups().backups.failed)
        r.go(Scr.S021).see(r.rupees(979_500))
        r.go(Scr.S296).see(r.s(R.string.before_the_last_restore))
        r.picture("restored")
        File(dir, "restored-and-compared").writeText("ok")
        r.door.backups().backups.undo()
    }

    @Test
    fun five_undone() {
        assertEquals(File(dir, "other.txt").readText(), print())
        r.go(Scr.S091).see("Tent")
    }

    /** The same through the phone's own file picker. */
    @Test
    fun six_picker() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        r.clean()
        r.wedding("Aarav", "Meera", R.string.joint, "1500000")
        r.expense("Hall", "525000", "Venue", paid = "525000")
        r.go(Scr.S294)
            .type(R.string.backup_password, word)
            .type(R.string.password_again, word)
            .tap(R.string.save_backup)
        val save =
            device.wait(Until.findObject(By.res("com.google.android.documentsui:id/save").clickable(true)), 3_000)
                ?: device.wait(
                    Until.findObject(
                        By.text(java.util.regex.Pattern.compile("save", java.util.regex.Pattern.CASE_INSENSITIVE))
                            .clickable(true)
                    ),
                    10_000,
                )
        assertNotNull("the picker's save button", save)
        save.click()
        r.see(r.s(R.string.backup_saved))
        r.picture("backup-saved")
        r.go(Scr.X08).see(r.s(R.string.backups_made))
        r.go(Scr.S296).tap(R.string.choose_a_backup)
        val f = device.wait(Until.findObject(By.textStartsWith("WedLedger-")), 10_000)
        assertNotNull("the backup in the picker", f)
        f.click()
        r.type(R.string.backup_password, word).tap(R.string.read_and_check).see(r.s(R.string.checked_and_ready))
        r.picture("restore-ready")
        r.tap(R.string.cancel)
    }
}
