package com.wedledger.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.model.*
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every version of the database that was ever released has its exact definition in core/database/schemas. Here each of
 * them is built from that definition, filled and opened with today's code. So a change of the tables without a
 * migration fails before it can reach a phone. Version 1 is the first, so there is nothing to migrate yet.
 */
@RunWith(AndroidJUnit4::class)
class SchemaTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File("../database/schemas/com.wedledger.core.database.WedLedgerDatabase")

    private fun build(version: Int, name: String) {
        val f = context.getDatabasePath(name)
        f.parentFile!!.mkdirs()
        f.delete()
        val db =
            Json.parseToJsonElement(File(folder, "$version.json").readText()).jsonObject.getValue("database").jsonObject
        fun JsonObject.text(k: String) = getValue(k).jsonPrimitive.content
        SQLiteDatabase.openOrCreateDatabase(f, null).use { d ->
            for (e in db.getValue("entities").jsonArray.map { it.jsonObject }) {
                val t = e.text("tableName")
                d.execSQL(e.text("createSql").replace("\${TABLE_NAME}", t))
                for (i in e["indices"]?.jsonArray.orEmpty()) d.execSQL(
                    i.jsonObject.text("createSql").replace("\${TABLE_NAME}", t)
                )
            }
            for (q in db.getValue("setupQueries").jsonArray) d.execSQL(q.jsonPrimitive.content)
            d.execSQL(
                "INSERT INTO weddings (id, title, partnerOne, partnerTwo, mode, city, venue, traditions, note, partnerOnePhone, partnerTwoPhone, status, createdAt, updatedAt) VALUES ('w', 'Old & Older', '', '', 'GROOM', '', '', '', '', '', '', 'ACTIVE', 1, 1)"
            )
            d.execSQL(
                "INSERT INTO categories (id, weddingId, name, nameHi, `key`, icon, nature, position, locked, archived) VALUES ('c', 'w', 'Venue', 'वेन्यू', 'venue', '', 'OPERATIONAL', 0, 0, 0)"
            )
            d.version = version
        }
    }

    @Test
    fun `every released version opens with today's code and keeps its rows`() = runTest {
        val versions = folder.listFiles()!!.mapNotNull { it.nameWithoutExtension.toIntOrNull() }.sorted()
        assertEquals("each version has its definition", (1..WedLedgerDatabase.VERSION).toList(), versions)
        for (v in versions) {
            build(v, "old-$v.db")
            val db =
                Room.databaseBuilder(context, WedLedgerDatabase::class.java, "old-$v.db")
                    .addMigrations(*Vault.MIGRATIONS)
                    .addCallback(Vault.ForeignKeys)
                    .allowMainThreadQueries()
                    .build()
            val w = db.records().getWedding("w")!!
            assertEquals("Old & Older", w.title)
            assertEquals(Mode.GROOM, w.mode)
            assertNull("what was unknown stays unknown", w.budget)
            assertEquals(listOf("Venue"), db.records().listCategory("w").map { it.name })
            assertEquals(WedLedgerDatabase.VERSION, db.openHelper.readableDatabase.version)
            db.close()
        }
    }

    @Test
    fun `a database from a newer app isn't emptied but refused`() = runTest {
        build(1, "new.db")
        SQLiteDatabase.openDatabase(context.getDatabasePath("new.db").path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.version = 99
        }
        val db =
            Room.databaseBuilder(context, WedLedgerDatabase::class.java, "new.db")
                .addMigrations(*Vault.MIGRATIONS)
                .allowMainThreadQueries()
                .build()
        assertThrows(IllegalStateException::class.java) { db.openHelper.writableDatabase }
        db.close()
        SQLiteDatabase.openDatabase(context.getDatabasePath("new.db").path, null, SQLiteDatabase.OPEN_READONLY).use { d
            ->
            d.rawQuery("SELECT title FROM weddings", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("Old & Older", it.getString(0))
            }
        }
    }
}
