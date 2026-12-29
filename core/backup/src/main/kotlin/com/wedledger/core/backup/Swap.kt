package com.wedledger.core.backup

import android.content.Context
import com.wedledger.core.data.DocumentStore
import com.wedledger.core.database.WedLedgerDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * Puts a checked, staged restore in the place of the app's data. That can't be done while the database is open, so it
 * happens at the next start, before anything opens it.
 *
 * Every step is a rename inside the same folder tree, and a small note says how far it got. If the phone dies in
 * between, the next start goes on from there. What was there before is kept, so a restore can also be taken back.
 */
class Swap(private val data: File, private val databases: File, private val name: String = WedLedgerDatabase.NAME) {
    constructor(c: Context) : this(c.filesDir, c.getDatabasePath(WedLedgerDatabase.NAME).parentFile!!)

    val staging = File(data, "restore")
    val before = File(data, "before-restore")
    private val note = File(data, "restore.state")
    private val documents = File(data, DocumentStore.FOLDER)
    val stagedDatabase
        get() = File(staging, name)

    val stagedDocuments
        get() = File(staging, DocumentStore.FOLDER)

    private enum class State {
        READY,
        OUT,
        UNDO,
        UNDO_OUT,
        /** The old data is in place; only the other copy still has to be put away. */
        UNDO_IN,
    }

    private val state
        get() = runCatching { State.valueOf(note.readText().trim()) }.getOrNull()

    private fun write(s: State?) {
        beforeEachStep()
        if (s == null) note.delete()
        else {
            val t = File(note.path + ".tmp")
            FileOutputStream(t).use {
                it.write(s.name.toByteArray())
                it.fd.sync()
            }
            if (!t.renameTo(note)) throw IOException("note")
        }
        sync(data)
    }

    private fun sync(folder: File) {
        runCatching { FileChannel.open(folder.toPath(), StandardOpenOption.READ).use { it.force(true) } }
    }

    /** The write-ahead log belongs to its database: without it the last changes would be lost. */
    private val parts = listOf("", "-wal", "-shm")

    fun prepare() {
        check(state == null) { "a restore is waiting already" }
        staging.deleteRecursively()
        if (!stagedDocuments.mkdirs()) throw IOException("staging")
    }

    fun discard() {
        if (state == null) staging.deleteRecursively()
    }

    /** From here on the next start does the swap. */
    fun accept() {
        require(stagedDatabase.exists()) { "nothing is staged" }
        before.deleteRecursively()
        write(State.READY)
    }

    val canUndo
        get() = state == null && File(before, name).exists()

    val undoSince
        get() = if (canUndo) before.lastModified() else 0L

    fun undo() {
        check(canUndo)
        staging.deleteRecursively()
        write(State.UNDO)
    }

    fun forget() {
        if (state == null) before.deleteRecursively()
    }

    /** Called before every change on the disk. Tests stop the exchange there. */
    internal var beforeEachStep: () -> Unit = {}

    /**
     * To be called first thing in the process. Returns whether the data was exchanged. If the disk refuses, everything
     * goes back to where it was. Should even that fail, this throws: the app must not start, because it would find no
     * database and make an empty one.
     */
    fun finish(): Boolean =
        try {
            exchange()
        } catch (e: IOException) {
            back()
            false
        }

    private fun back() {
        val s = state
        if (s == State.READY || s == State.OUT) {
            for (p in parts) {
                val live = File(databases, name + p)
                if (File(before, name + p).exists()) {
                    if (live.exists()) live.delete()
                    move(File(before, name + p), live)
                }
            }
            if (File(before, DocumentStore.FOLDER).exists()) {
                if (documents.exists()) documents.deleteRecursively()
                move(File(before, DocumentStore.FOLDER), documents)
            }
            write(null)
            staging.deleteRecursively()
            before.deleteRecursively()
            File(data, "restore.failed").writeText("1")
        } else throw IOException("undo")
    }

    val failed
        get() = File(data, "restore.failed").exists()

    fun failureSeen() {
        File(data, "restore.failed").delete()
    }

    private fun exchange(): Boolean {
        val s = state
        if (s == null) {
            note.delete()
            if (staging.exists()) staging.deleteRecursively()
            return false
        }
        when (s) {
            State.READY -> {
                out(before)
                write(State.OUT)
                into(staging)
                write(null)
            }
            State.OUT -> {
                into(staging)
                write(null)
            }
            // The restored data makes room for the old one, and is kept in turn: an undo can be undone.
            State.UNDO -> {
                out(staging)
                write(State.UNDO_OUT)
                into(before)
                write(State.UNDO_IN)
                swapKept()
                write(null)
            }
            State.UNDO_OUT -> {
                into(before)
                write(State.UNDO_IN)
                swapKept()
                write(null)
            }
            State.UNDO_IN -> {
                swapKept()
                write(null)
            }
        }
        staging.deleteRecursively()
        return true
    }

    private fun swapKept() {
        if (!staging.exists()) return
        beforeEachStep()
        before.deleteRecursively()
        if (!staging.renameTo(before)) throw IOException("keep")
    }

    private fun out(to: File) {
        to.mkdirs()
        for (p in parts) move(File(databases, name + p), File(to, name + p))
        move(documents, File(to, DocumentStore.FOLDER))
        sync(databases)
        sync(to)
    }

    private fun into(from: File) {
        databases.mkdirs()
        for (p in parts) move(File(from, name + p), File(databases, name + p))
        move(File(from, DocumentStore.FOLDER), documents)
        sync(databases)
        sync(data)
    }

    /** Already moved is as good as moved: that makes every step repeatable. */
    private fun move(a: File, b: File) {
        if (!a.exists()) return
        beforeEachStep()
        if (b.exists() && b.isDirectory && b.list().isNullOrEmpty()) b.delete()
        if (b.exists()) throw IOException("${b.name} is in the way")
        if (!a.renameTo(b)) throw IOException("could not move ${a.name}")
    }
}
