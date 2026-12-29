package com.wedledger.app.cloud

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.work.*
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.wedledger.core.data.newId
import com.wedledger.core.database.WedLedgerDatabase
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

internal data class Failure(val label: String, val delay: Long)

internal fun retry(e: Throwable, attempt: Int): Failure {
    val causes = generateSequence(e) { it.cause }.take(8).toList()
    val code = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()?.code
    val backoff = (60_000L shl attempt.coerceIn(0, 8)).coerceAtMost(6 * 3_600_000L)
    return when {
        causes.any { it is Unfinished } -> Failure("offline", 60_000)
        causes.any { it is Diverged } || code == Code.ABORTED -> Failure("conflict", 0)
        causes.any { it is UnsafeRecord || it is android.database.SQLException } -> Failure("review", 0)
        code == Code.RESOURCE_EXHAUSTED -> Failure("quota", maxOf(3_600_000, backoff))
        code == Code.PERMISSION_DENIED -> Failure("denied", 0)
        code == Code.UNAUTHENTICATED || causes.any { it is SessionRequired || it is FirebaseAuthException } ->
            Failure("auth", 0)
        code == Code.UNAVAILABLE ||
            code == Code.DEADLINE_EXCEEDED ||
            causes.any { it is FirebaseNetworkException || it is TimeoutCancellationException } ->
            Failure("offline", backoff)
        else -> Failure("failed", backoff)
    }
}

/** Both sides of a ledger since they last agreed, each record as it was last. */
internal class Comparison(
    val link: Link,
    val revision: Long,
    val there: Map<RowKey, Delta>,
    val here: Map<RowKey, Delta>,
) {
    /** Records that were changed on both sides, to something different. The history only grows and never clashes. */
    val clashes = here.keys.filter { it.table != "audit" && it in there && there[it]?.data != here[it]?.data }
}

internal object Sync {
    lateinit var journal: Journal
    private lateinit var app: Application
    val online = MutableStateFlow(false)
    val updates = MutableStateFlow(0L)
    val mutex = Mutex()
    private val busy = MutableStateFlow(false)
    val running = busy.asStateFlow()

    fun store(uid: String) = CloudStore(checkNotNull(firestoreOrNull()), uid, journal.device)

    fun refresh() {
        updates.update { it + 1 }
    }

    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private fun queue(delay: Long) {
        val task =
            OneTimeWorkRequestBuilder<CloudWorker>()
                .setConstraints(network)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
        WorkManager.getInstance(app).enqueueUniqueWork("wedledger.upload", ExistingWorkPolicy.APPEND_OR_REPLACE, task)
    }

    @OptIn(FlowPreview::class)
    fun start(application: Application, db: WedLedgerDatabase, scope: CoroutineScope) {
        app = application
        val file = File(app.noBackupFilesDir, "writer-id")
        val id = if (file.exists()) file.readText() else newId().also { file.writeText(it) }
        journal = Journal(db, id)
        if (client == null) return
        val cm = app.getSystemService(ConnectivityManager::class.java)
        cm.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) {
                    online.value = c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }

                override fun onLost(n: Network) {
                    online.value = false
                }
            }
        )
        scope.launch {
            combine(accountState, cloudSettings) { user, rc -> user?.uid to rc }
                .distinctUntilChanged()
                .collect { (uid, rc) ->
                    val manager = WorkManager.getInstance(app)
                    if (uid == null || !rc.syncEnabled) {
                        manager.cancelUniqueWork("wedledger.periodic")
                        manager.cancelUniqueWork("wedledger.upload")
                    } else {
                        manager.enqueueUniquePeriodicWork(
                            "wedledger.periodic",
                            ExistingPeriodicWorkPolicy.UPDATE,
                            PeriodicWorkRequestBuilder<CloudWorker>(rc.intervalMinutes, TimeUnit.MINUTES)
                                .setConstraints(network)
                                .build(),
                        )
                    }
                    refresh()
                }
        }
        scope.launch {
            db.invalidationTracker.createFlow(*WedLedgerDatabase.TABLES.toTypedArray()).debounce(2500).collect {
                val uid = accountState.value?.uid ?: return@collect
                refresh()
                if (cloudSettings.value.syncEnabled && journal.links(uid).any { it.pending > 0 && it.next == 0L })
                    WorkManager.getInstance(app)
                        .enqueueUniqueWork(
                            "wedledger.debounce",
                            ExistingWorkPolicy.KEEP,
                            OneTimeWorkRequestBuilder<CloudWorker>().setConstraints(network).build(),
                        )
            }
        }
    }

    suspend fun run(uid: String, selected: String? = null, manual: Boolean = false) = mutex.withLock {
        if (!cloudSettings.value.syncEnabled || client == null) return@withLock
        busy.value = true
        try {
            var wait = Long.MAX_VALUE
            for (l in journal.links(uid)) {
                if (selected != null && l.project != selected) continue
                if (!manual && l.state in setOf("auth", "denied", "review", "conflict")) continue
                val remaining = l.next - System.currentTimeMillis()
                if (remaining > 0 && (!manual || l.state == "quota")) {
                    wait = minOf(wait, remaining)
                    continue
                }
                try {
                    withTimeout(100_000) {
                        checkAccount(uid)
                        authOrNull()!!.currentUser!!.getIdToken(false).await()
                        if (sync(l)) wait = minOf(wait, 30_000L)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    val f = retry(e, l.failures)
                    journal.status(l, f.label, f.delay)
                    if (f.delay > 0) wait = minOf(wait, f.delay)
                }
            }
            if (wait < Long.MAX_VALUE) queue(wait)
        } finally {
            busy.value = false
            refresh()
        }
    }

    /** What changed in the cloud and here since both last agreed. */
    suspend fun compare(l: Link): Comparison {
        checkAccount(l.uid)
        val before = journal.arrived(l)
        val (revision, rows) = store(l.uid).since(l.project, l.revision)
        val there = (before + rows).associateBy { RowKey(it.table, it.key) }
        return Comparison(l, revision, there, journal.waiting(l))
    }

    /**
     * Joins both sides. Of the records changed on both, [mine] stay as they are on this phone. From then on this phone
     * is the one that writes.
     */
    suspend fun settle(c: Comparison, mine: Set<RowKey>) {
        mutex.withLock {
            checkAccount(c.link.uid)
            val remote = store(c.link.uid)
            if (remote.head(c.link.project).getLong("revision") != c.revision) throw Unfinished()
            journal.merge(c.link, c.revision, c.there, mine, dropOwn = false)
            remote.handoff(link(c.link))
        }
        run(c.link.uid, c.link.project, manual = true)
    }

    /** Takes the ledger as it is in the cloud. What was changed here and never sent is given up. */
    suspend fun takeCloud(l: Link) {
        mutex.withLock {
            val c = compare(l)
            // A record changed here alone goes back to how it last was in the cloud, or away if it never was there.
            val open = c.here.keys - c.there.keys
            val back = LinkedHashMap<RowKey, Delta>()
            open.filter { it.table != "audit" }.forEach { back[it] = Delta(it.table, it.key, null) }
            if (back.isNotEmpty())
                for (d in store(l.uid).since(l.project, 0).second) RowKey(d.table, d.key).let {
                    if (it in back) back[it] = d
                }
            journal.merge(l, c.revision, back + c.there, emptySet(), dropOwn = true)
        }
        run(l.uid, l.project, manual = true)
    }

    /** This phone becomes the one that writes. Only possible while both sides agree. */
    suspend fun writeHere(l: Link) {
        mutex.withLock { store(l.uid).handoff(l) }
        run(l.uid, l.project, manual = true)
    }

    private suspend fun link(l: Link) = journal.links(l.uid).first { it.project == l.project }

    private suspend fun sync(initial: Link): Boolean {
        val remote = store(initial.uid)
        var l = initial
        val p = l.project
        var pages = 0
        while (pages < 12) {
            checkAccount(l.uid)
            val b = journal.next(l) ?: break
            remote.push(l, b)
            checkAccount(l.uid)
            journal.acknowledge(l, b)
            l = journal.links(l.uid).first { it.project == p }
            pages++
            refresh()
        }
        if (pages >= 12) return true
        val head = remote.head(p)
        val target = head.getLong("revision")!!
        if (target < l.revision) throw Diverged()
        if (target > l.revision) {
            for (op in remote.page(p, l.revision)) {
                val b = remote.load(op, l.revision)
                checkAccount(l.uid)
                journal.receive(l, b)
                l = journal.links(l.uid).first { it.project == p }
                refresh()
            }
            if (l.revision < target) return true
        }
        journal.status(
            l,
            when {
                head.getBoolean("complete") == false -> "pending"
                head.getString("writer") != journal.device -> "reader"
                else -> "synced"
            },
        )
        return false
    }
}

class CloudWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val uid = authOrNull()?.currentUser?.uid ?: return Result.success()
        Sync.run(uid)
        return Result.success()
    }
}

suspend fun eraseCloudData(uid: String) =
    Sync.mutex.withLock {
        checkAccount(uid)
        Sync.store(uid).removeAccount()
        Sync.journal.links(uid).forEach { Sync.journal.detach(uid, it.project) }
        Sync.refresh()
    }
