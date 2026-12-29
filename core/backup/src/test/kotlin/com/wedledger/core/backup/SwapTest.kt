package com.wedledger.core.backup

import java.io.File
import java.io.IOException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The exchange of the data, stopped at every single step. Whatever happens, the app finds either all of the old data or
 * all of the new.
 */
class SwapTest {
    @get:Rule val folder = TemporaryFolder()

    private class PowerCut : Error()

    private inner class Phone(val root: File = folder.newFolder()) {
        val files = File(root, "files")
        val databases = File(root, "databases")

        fun swap() = Swap(files, databases, "app.db")

        fun fill(word: String) {
            files.mkdirs()
            databases.mkdirs()
            File(databases, "app.db").writeText("$word db")
            File(databases, "app.db-wal").writeText("$word wal")
            File(files, "documents").mkdirs()
            File(files, "documents/$word.jpg").writeText(word)
        }

        fun stage(word: String, s: Swap = swap()) {
            s.prepare()
            s.stagedDatabase.writeText("$word db")
            File(s.stagedDocuments, "$word.jpg").writeText(word)
            s.accept()
        }

        /** Which data the app would open now; fails when it is a mixture. */
        fun data(): String {
            val db =
                File(databases, "app.db").takeIf { it.exists() }?.readText()?.substringBefore(' ') ?: return "nothing"
            val docs = File(files, "documents").list()!!.map { it.substringBefore('.') }
            assertEquals("papers and records belong together", listOf(db), docs)
            val wal = File(databases, "app.db-wal")
            if (wal.exists()) assertEquals("the log belongs to its database", "$db wal", wal.readText())
            return db
        }

        fun rest() = files.list()!!.toSet() - setOf("documents", "before-restore")
    }

    @Test
    fun `a restore takes the place of the data and can be taken back, twice`() {
        val p = Phone().apply { fill("old") }
        p.stage("new")
        assertEquals("nothing happens before the next start", "old", p.data())
        assertTrue(p.swap().finish())
        assertEquals("new", p.data())
        assertEquals(emptySet<String>(), p.rest())
        assertFalse(p.swap().finish())
        assertTrue(p.swap().canUndo)
        p.swap().undo()
        assertTrue(p.swap().finish())
        assertEquals("old", p.data())
        assertEquals("the log came back too", "old wal", File(p.databases, "app.db-wal").readText())
        p.swap().undo()
        p.swap().finish()
        assertEquals("new", p.data())
        p.swap().forget()
        assertFalse(p.swap().canUndo)
    }

    @Test
    fun `power cuts at every step`() {
        for (undo in listOf(false, true)) {
            var n = 0
            while (true) {
                val p = Phone().apply { fill("old") }
                p.stage("new")
                if (undo) {
                    p.swap().finish()
                    p.swap().undo()
                }
                val before = p.data()
                val after = if (undo) "old" else "new"
                var left = n
                val s = p.swap().apply { beforeEachStep = { if (left-- == 0) throw PowerCut() } }
                val finished =
                    try {
                        s.finish()
                        true
                    } catch (e: PowerCut) {
                        false
                    }
                if (!finished) assertTrue("step $n: the next start goes on", p.swap().finish())
                assertEquals("step $n, undo $undo, was $before", after, p.data())
                assertEquals("step $n", emptySet<String>(), p.rest())
                if (finished) break
                n++
            }
            assertTrue("$n steps were stopped", n >= 6)
        }
    }

    @Test
    fun `two power cuts in a row`() {
        for (a in 0..7) for (c in 0..7) {
            val p = Phone().apply { fill("old") }
            p.stage("new")
            for (k in listOf(a, c)) {
                var left = k
                try {
                    p.swap().apply { beforeEachStep = { if (left-- == 0) throw PowerCut() } }.finish()
                } catch (e: PowerCut) {}
            }
            p.swap().finish()
            assertEquals("$a then $c", "new", p.data())
        }
    }

    @Test
    fun `a disk that refuses leaves everything as it was`() {
        var n = 0
        while (true) {
            val p = Phone().apply { fill("old") }
            p.stage("new")
            var left = n
            val s = p.swap().apply { beforeEachStep = { if (left-- == 0) throw IOException("disk") } }
            if (s.finish()) break
            assertEquals("step $n", "old", p.data())
            assertTrue(p.swap().failed)
            p.swap().failureSeen()
            assertEquals(emptySet<String>(), p.rest())
            assertFalse("it isn't tried again by itself", p.swap().finish())
            n++
        }
        assertTrue(n >= 6)
    }

    @Test
    fun `a restore that was never confirmed changes nothing`() {
        val p = Phone().apply { fill("old") }
        p.swap().run {
            prepare()
            stagedDatabase.writeText("new db")
        }
        assertFalse(p.swap().finish())
        assertEquals("old", p.data())
        assertEquals(emptySet<String>(), p.rest())
        assertThrows(IllegalArgumentException::class.java) {
            p.swap().run {
                prepare()
                accept()
            }
        }
    }

    @Test
    fun `on a phone without data the restore simply moves in`() {
        val p = Phone().apply { files.mkdirs() }
        p.stage("new")
        p.swap().finish()
        assertEquals("new", p.data())
    }
}
