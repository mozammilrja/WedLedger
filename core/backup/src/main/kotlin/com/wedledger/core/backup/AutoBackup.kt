package com.wedledger.core.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.TimeSource
import com.wedledger.core.security.SecretFile
import com.wedledger.core.security.Wrapper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** A backup file in the chosen folder. */
data class Found(val uri: Uri, val name: String, val size: Long, val at: Long)

/**
 * Backups that happen by themselves, into a folder the user chose: on this phone, on a card, or one that another app
 * keeps in a cloud. This app itself never goes online. The password is kept only if the user switches this on, wrapped
 * by the phone's Keystore; the backup files themselves need it as always.
 */
@Singleton
class AutoBackup
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val backups: Backups,
    wrapper: Wrapper,
    private val time: TimeSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    enum class Every {
        OFF,
        DAY,
        WEEK,
    }

    private val choices = context.getSharedPreferences("auto-backup", Context.MODE_PRIVATE)
    private val secret = SecretFile(File(context.noBackupFilesDir, "backup-password.key"), wrapper)
    private val resolver
        get() = context.contentResolver

    val every
        get() = runCatching { Every.valueOf(choices.getString("every", null).orEmpty()) }.getOrDefault(Every.OFF)

    val folder: Uri?
        get() =
            choices.getString("folder", null)?.let(Uri::parse)?.takeIf { u ->
                resolver.persistedUriPermissions.any { it.uri == u && it.isWritePermission }
            }

    val problem
        get() = choices.getBoolean("failed", false)

    val lastAt
        get() = choices.getLong("last", 0L)

    fun folderName(): String? = folder?.let { u ->
        runCatching {
                resolver
                    .query(
                        DocumentsContract.buildDocumentUriUsingTree(u, DocumentsContract.getTreeDocumentId(u)),
                        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }
            .getOrNull()
    }

    fun choose(tree: Uri) {
        folder?.takeIf { it != tree }?.let(::release)
        resolver.takePersistableUriPermission(
            tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        choices.edit().putString("folder", tree.toString()).putBoolean("failed", false).apply()
    }

    private fun release(u: Uri) {
        runCatching {
            resolver.releasePersistableUriPermission(
                u,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    suspend fun start(every: Every, password: CharArray) =
        withContext(io) {
            require(every != Every.OFF)
            secret.write(String(password).toByteArray())
            choices.edit().putString("every", every.name).putBoolean("failed", false).apply()
            plan()
        }

    /** Another rhythm with the password that is kept already. */
    fun every(e: Every) {
        if (e == Every.OFF) stop()
        else if (secret.exists) {
            choices.edit().putString("every", e.name).apply()
            plan()
        }
    }

    val hasPassword
        get() = secret.exists

    fun stop() {
        secret.delete()
        choices.edit().putString("every", Every.OFF.name).putBoolean("failed", false).apply()
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    private fun plan() {
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(
                WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<BackupWorker>(if (every == Every.DAY) 1 else 7, TimeUnit.DAYS)
                    .setConstraints(
                        Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build()
                    )
                    .setInitialDelay(if (every == Every.DAY) 12 else 24, TimeUnit.HOURS)
                    .build(),
            )
    }

    /** Saves into the folder under a name with date and time. */
    suspend fun save(
        password: CharArray,
        withDocuments: Boolean = true,
        byItself: Boolean = false,
        progress: (Int, Int) -> Unit = { _, _ -> },
    ): Manifest =
        withContext(io) {
            val tree = folder ?: throw java.io.IOException("no folder")
            val uri =
                DocumentsContract.createDocument(
                    resolver,
                    DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)),
                    Backups.MIME,
                    fileName(),
                ) ?: throw java.io.IOException("no file")
            backups.writeTo(uri, password, withDocuments, byItself, progress)
        }

    fun fileName() =
        "WedLedger-" +
            DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm", java.util.Locale.ROOT)
                .format(Instant.ofEpochMilli(time.nowMillis()).atZone(time.zone())) +
            "." +
            Backups.EXTENSION

    suspend fun list(): List<Found> =
        withContext(io) {
            val tree = folder ?: return@withContext emptyList()
            val out = ArrayList<Found>()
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
                            DocumentsContract.Document.COLUMN_SIZE,
                            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                        ),
                        null,
                        null,
                        null,
                    )
                    ?.use { c ->
                        while (c.moveToNext()) {
                            val n = c.getString(1).orEmpty()
                            if (n.endsWith("." + Backups.EXTENSION))
                                out +=
                                    Found(
                                        DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)),
                                        n,
                                        c.getLong(2),
                                        c.getLong(3),
                                    )
                        }
                    }
            }
            out.sortedByDescending { it.name }
        }

    /** One automatic run. Older automatic backups are thinned out only after the new one was written and read back. */
    internal suspend fun run(): Boolean =
        withContext(io) {
            if (every == Every.OFF) return@withContext true
            val p = secret.read()?.decodeToString()?.toCharArray()
            val ok = p != null && runCatching { save(p, byItself = true) }.isSuccess
            choices.edit().putBoolean("failed", !ok).apply { if (ok) putLong("last", time.nowMillis()) }.apply()
            if (ok)
                list()
                    .filter { NAMES.matches(it.name) }
                    .drop(KEEP)
                    .forEach { f -> runCatching { DocumentsContract.deleteDocument(resolver, f.uri) } }
            ok
        }

    companion object {
        private const val WORK = "auto-backup"
        const val KEEP = 7
        private val NAMES = Regex("""WedLedger-\d{4}-\d\d-\d\d-\d{4}\.wlbackup""")
    }
}

@HiltWorker
class BackupWorker
@AssistedInject
constructor(@Assisted context: Context, @Assisted params: WorkerParameters, private val auto: AutoBackup) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (auto.run()) Result.success() else if (runAttemptCount < 3) Result.retry() else Result.failure()
}
