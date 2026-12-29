package com.wedledger.core.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.security.BackupCrypto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Why something around a backup didn't work, in the words the user gets to read. */
enum class Trouble {
    CANT_OPEN,
    NOT_A_BACKUP,
    INCOMPLETE,
    DAMAGED,
    NEWER_VERSION,
    TOO_LARGE,
    NO_SPACE,
    FILE,
    OTHER;

    companion object {
        fun of(e: Throwable): Trouble =
            when (e) {
                is BackupCrypto.CantOpen -> CANT_OPEN
                is BackupCrypto.NotABackup -> NOT_A_BACKUP
                is BadBackup -> valueOf(e.why.name)
                is IOException ->
                    if (
                        generateSequence<Throwable>(e) { it.cause }
                            .any { "ENOSPC" in it.message.orEmpty() || "No space left" in it.message.orEmpty() }
                    )
                        NO_SPACE
                    else FILE
                is SecurityException,
                is IllegalArgumentException,
                is UnsupportedOperationException -> FILE
                else -> OTHER
            }
    }
}

enum class Job {
    SAVE,
    READ,
    EXPORT,
    CHECK,
}

sealed interface Step {
    data object Idle : Step

    /** [of] is 0 as long as it isn't known. */
    data class Working(val job: Job, val done: Int = 0, val of: Int = 0) : Step

    /** [addsUp]: whether the sums agree in what was saved. The backup is a true copy either way. */
    data class Saved(val manifest: Manifest, val addsUp: Boolean = true) : Step

    data class Ready(val staged: Staged) : Step

    data object Exported : Step

    /** A backup was opened and compared with its own list, and nothing was put on this phone. */
    data class Checked(val manifest: Manifest) : Step

    data class Failed(val job: Job, val why: Trouble) : Step
}

/**
 * What is being saved or read right now. It belongs to the app and not to a page, so going somewhere else doesn't cut a
 * backup off half way.
 */
@Singleton
class BackupDesk
@Inject
constructor(
    @ApplicationContext private val context: Context,
    val backups: Backups,
    val auto: AutoBackup,
    val portable: Portable,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val step = MutableStateFlow<Step>(Step.Idle)
    val now: StateFlow<Step> = step
    /** Counts up when the folder or the schedule was changed. */
    private val turn = MutableStateFlow(0)
    val changed: StateFlow<Int> = turn

    private fun begin(job: Job, work: suspend (progress: (Int, Int) -> Unit) -> Step) {
        if (step.value is Step.Working) return
        step.value = Step.Working(job)
        scope.launch {
            step.value =
                try {
                    work { n, of -> step.value = Step.Working(job, n, of) }
                } catch (e: CancellationException) {
                    step.value = Step.Idle
                    throw e
                } catch (e: Exception) {
                    Step.Failed(job, Trouble.of(e))
                } catch (e: OutOfMemoryError) {
                    Step.Failed(job, Trouble.NO_SPACE)
                }
            turn.value++
        }
    }

    /** The password is wiped as soon as it was used. */
    private suspend fun <T> CharArray.used(f: suspend (CharArray) -> T): T =
        try {
            f(this)
        } finally {
            fill('0')
        }

    fun save(to: Uri, password: CharArray, withDocuments: Boolean) =
        begin(Job.SAVE) { p ->
            Step.Saved(password.used { backups.writeTo(to, it, withDocuments, progress = p) }, backups.addsUp())
        }

    fun saveToFolder(password: CharArray, withDocuments: Boolean) =
        begin(Job.SAVE) { p ->
            Step.Saved(password.used { auto.save(it, withDocuments, progress = p) }, backups.addsUp())
        }

    /** Reads and checks a backup and gets everything ready. Nothing on this phone changes until [accept]. */
    fun read(from: Uri, password: CharArray) =
        begin(Job.READ) { p -> Step.Ready(password.used { backups.stage(from, it, p) }) }

    fun check(from: Uri, password: CharArray) =
        begin(Job.CHECK) { Step.Checked(password.used { backups.check(from, it) }) }

    fun export(to: Uri, weddingId: String, withDocuments: Boolean, withPrivate: Boolean) =
        begin(Job.EXPORT) {
            withContext(io) {
                try {
                    (context.contentResolver.openOutputStream(to, "wt") ?: throw IOException("no stream")).use {
                        portable.write(it, weddingId, withDocuments, withPrivate)
                    }
                } catch (e: Throwable) {
                    delete(to)
                    throw e
                }
            }
            Step.Exported
        }

    fun accept(staged: Staged) = backups.accept(staged)

    fun seen() {
        val s = step.value
        if (s is Step.Ready) backups.discard()
        if (s !is Step.Working) step.value = Step.Idle
    }

    fun choose(tree: Uri) {
        auto.choose(tree)
        turn.value++
    }

    fun automatic(every: AutoBackup.Every, password: CharArray?) {
        scope.launch {
            if (every == AutoBackup.Every.OFF) auto.stop()
            else if (password != null) password.used { auto.start(every, it) } else auto.every(every)
            turn.value++
        }
    }

    fun failureSeen() {
        backups.failureSeen()
        turn.value++
    }

    fun forgetUndo() {
        backups.forgetUndo()
        turn.value++
    }

    /** A file that was made by the picker but never filled. */
    fun drop(u: Uri) {
        scope.launch(io) { delete(u) }
    }

    private fun delete(u: Uri) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, u) }
    }
}
