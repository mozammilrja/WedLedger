package com.wedledger.core.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.TimeSource
import com.wedledger.core.data.Hub
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A folder whose new bills are taken in. [found] counts what came from it so far. */
data class Watched(val uri: Uri, val name: String, val found: Int, val reachable: Boolean)

/**
 * Folders the user pointed out, for example where another app saves invoices. The app looks into them when it is opened
 * and twice a day, and only takes files it hasn't seen. What it finds goes into the queue to be checked; nothing is
 * ever entered from a folder by itself unless sure entries are switched on.
 */
@Singleton
class FolderWatch
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val desk: ScanDesk,
    private val hub: Hub,
    private val time: TimeSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val box = context.getSharedPreferences("folder-watch", Context.MODE_PRIVATE)
    private val resolver
        get() = context.contentResolver

    private val folders: Set<String>
        get() = box.getStringSet("folders", emptySet()).orEmpty()

    suspend fun list(): List<Watched> =
        withContext(io) {
            folders.sorted().map { f ->
                val u = Uri.parse(f)
                val ok = resolver.persistedUriPermissions.any { it.uri == u && it.isReadPermission }
                val name =
                    if (!ok) null
                    else
                        runCatching {
                                resolver
                                    .query(
                                        DocumentsContract.buildDocumentUriUsingTree(
                                            u,
                                            DocumentsContract.getTreeDocumentId(u),
                                        ),
                                        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                                        null,
                                        null,
                                        null,
                                    )
                                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
                            }
                            .getOrNull()
                Watched(
                    u,
                    name ?: DocumentsContract.getTreeDocumentId(u).substringAfterLast('/').substringAfterLast(':'),
                    box.getInt("n:$f", 0),
                    name != null,
                )
            }
        }

    fun add(tree: Uri) {
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        box.edit().putStringSet("folders", folders + tree.toString()).apply()
        plan()
    }

    fun remove(tree: Uri) {
        runCatching { resolver.releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        box.edit().putStringSet("folders", folders - tree.toString()).remove("n:$tree").apply()
        if (folders.isEmpty()) WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    private fun plan() {
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<FolderWorker>(12, TimeUnit.HOURS).build(),
            )
    }

    /** Returns how many new papers were taken in. */
    suspend fun look(): Int =
        withContext(io) {
            if (folders.isEmpty()) return@withContext 0
            val w = hub.weddingId.first() ?: return@withContext 0
            val side = hub.weddings.map { l -> l?.find { it.id == w } }.first { it != null }!!.mode.defaultSide
            val seen = box.getStringSet("seen", emptySet()).orEmpty().toMutableSet()
            var n = 0
            val batch = "folder:" + time.today()
            for (f in folders) {
                val tree = Uri.parse(f)
                var here = 0
                val found = ArrayList<Triple<Uri, String, String>>()
                runCatching {
                    resolver
                        .query(
                            DocumentsContract.buildChildDocumentsUriUsingTree(
                                tree,
                                DocumentsContract.getTreeDocumentId(tree),
                            ),
                            arrayOf(
                                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                DocumentsContract.Document.COLUMN_MIME_TYPE,
                                DocumentsContract.Document.COLUMN_SIZE,
                                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                            ),
                            null,
                            null,
                            null,
                        )
                        ?.use { c ->
                            while (c.moveToNext()) {
                                val mime = c.getString(2).orEmpty()
                                if (mime != "application/pdf" && !mime.startsWith("image/")) continue
                                val print = "${c.getString(1)}|${c.getLong(3)}|${c.getLong(4)}"
                                if (seen.add(print))
                                    found +=
                                        Triple(
                                            DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)),
                                            c.getString(1).orEmpty(),
                                            mime,
                                        )
                            }
                        }
                }
                for ((u, name, mime) in found.take(MOST)) if (
                    desk.begin(
                        w,
                        side,
                        null,
                        listOf(
                            Incoming(name, mime) {
                                resolver.openInputStream(u) ?: throw java.io.IOException("no stream")
                            }
                        ),
                        batch,
                    ) is Outcome.Done
                )
                    here++
                if (here > 0) box.edit().putInt("n:$f", box.getInt("n:$f", 0) + here).apply()
                n += here
            }
            box.edit().putStringSet("seen", seen).apply()
            if (n > 0) desk.read()
            n
        }

    companion object {
        private const val WORK = "folder-watch"
        const val MOST = 40
    }
}

@HiltWorker
class FolderWorker
@AssistedInject
constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val watch: FolderWatch,
    private val desk: ScanDesk,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (watch.look() > 0) desk.work()
        return Result.success()
    }
}
