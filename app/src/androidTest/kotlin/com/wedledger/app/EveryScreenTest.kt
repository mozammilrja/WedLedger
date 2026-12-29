package com.wedledger.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.ui.Scr
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opens every screen in the installed app through its real navigation: with no wedding at all, and with the made-up one
 * in the encrypted database. Writes down how long each took.
 */
@RunWith(AndroidJUnit4::class)
class EveryScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }
    private val dir
        get() = File(r.app.filesDir, "check").apply { mkdirs() }

    private fun all(name: String, arg: (Scr) -> String?) {
        val bad = ArrayList<String>()
        val ms = StringBuilder()
        r.go(Scr.S021.takeIf { name != "empty" } ?: Scr.S017)
        for (s in Scr.entries) try {
            val from = System.nanoTime()
            r.go(s, arg(s))
            ms.append(s.id).append('\t').append((System.nanoTime() - from) / 1_000_000).append('\n')
        } catch (e: Throwable) {
            bad += "${s.id}: ${e.javaClass.simpleName} ${e.message?.take(200)}"
        }
        File(dir, "opened-$name.txt").writeText(ms.toString())
        assertEquals(emptyList<String>(), bad)
        assertEquals(447, ms.lines().count { it.isNotBlank() })
    }

    @Test
    fun withoutAWedding() {
        r.clean()
        all("empty") { null }
    }

    @Test
    fun withAWedding() {
        r.clean()
        val w = World(r.app)
        runBlocking {
            w.fill()
            w.planning()
            w.travel()
            w.shopping()
            w.kitchen()
            w.papers()
            w.scanned()
            w.faiths()
        }
        copy(w.db.openHelper.readableDatabase, r.door.database().openHelper.writableDatabase)
        r.behind { hub().choose("demo") }
        r.until("the made-up wedding") { r.books.wedding.id == "demo" }
        all("filled") { w.argument(it.name) }
        w.close()
        r.clean()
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
        r.door.database().invalidationTracker.refreshAsync()
    }
}
