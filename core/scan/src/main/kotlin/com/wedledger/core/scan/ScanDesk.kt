package com.wedledger.core.scan

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wedledger.core.common.ApplicationScope
import com.wedledger.core.common.DefaultDispatcher
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.common.TimeSource
import com.wedledger.core.common.issues
import com.wedledger.core.data.*
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.model.*
import com.wedledger.core.reading.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Something to be scanned: a photo from the camera, or a file the user picked. */
class Incoming(val name: String, val mime: String, val open: () -> InputStream)

/** What is being read: which scan, which of its pages, and how many scans wait behind it. */
data class Busy(val scan: String, val page: Int, val pages: Int, val waiting: Int)

/**
 * Takes papers in, reads them one after the other, and writes down every step, so nothing is lost when the app is
 * closed in between: a scan that is still marked as new is simply read at the next start. The picture as it was taken
 * is always kept; crop, turn and filter are only remembered beside it.
 */
@Singleton
class ScanDesk
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val documents: DocumentStore,
    private val registry: Registry,
    private val ledger: Ledger,
    private val db: WedLedgerDatabase,
    private val hub: Hub,
    private val reader: TextReader,
    private val time: TimeSource,
    @ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher private val io: CoroutineDispatcher,
    @DefaultDispatcher private val cpu: CoroutineDispatcher,
) {
    private val dao = db.records()
    private val one = Mutex()
    private val state = MutableStateFlow<Busy?>(null)
    val now: StateFlow<Busy?> = state

    /**
     * Keeps the pages encrypted and makes a scan of them. A page that is known already is taken from there instead of
     * being stored twice.
     */
    suspend fun begin(
        w: String,
        side: Side,
        kind: ScanKind?,
        pages: List<Incoming>,
        batch: String = "",
        prep: List<Prep> = emptyList(),
        id: String = newId(),
    ): Outcome<String> =
        withContext(io) {
            val ids = ArrayList<String>()
            for (p in pages) when (val r = keep(w, side, p, kind, id)) {
                is Outcome.Done -> ids += r.value
                is Outcome.Refused -> return@withContext r
            }
            if (ids.isEmpty()) return@withContext Outcome.Refused(Problem.REQUIRED)
            registry.save(
                w,
                newId(),
                Scan(
                    id,
                    w,
                    side,
                    kind ?: ScanKind.OTHER,
                    ScanStatus.NEW,
                    batch,
                    ids.joinToString(","),
                    fields = Reading(prep = prep, kindSure = if (kind != null) 100 else 0).text(),
                ),
            )
        }

    private suspend fun keep(w: String, side: Side, p: Incoming, kind: ScanKind?, scan: String): Outcome<List<String>> {
        val made = runCatching {
            p.open().use {
                documents.add(
                    w,
                    side,
                    it,
                    p.name,
                    p.mime,
                    docKind(kind),
                    "scan",
                    scan,
                    private = kind == ScanKind.MAHR_AGREEMENT,
                )
            }
        }
            .getOrElse {
                if (it is CancellationException) throw it
                return Outcome.Refused(Problem.FAILED, detail = it.javaClass.simpleName)
            }
        val id =
            when (made) {
                is Outcome.Done -> made.value
                is Outcome.Refused -> {
                    val twin =
                        if (made.issues().any { it.problem == Problem.DUPLICATE })
                            dao.listDocument(w).find { it.title == made.issues().first().detail && !it.archived }
                        else null
                    twin?.id ?: return Outcome.Refused(made.issues())
                }
            }
        val d = dao.getDocument(w, id) ?: return Outcome.Refused(Problem.NOT_FOUND)
        val n = if (d.mime == "application/pdf") documents.pages(d) else 1
        if (n == 0) return Outcome.Refused(Problem.FAILED, detail = d.title)
        return Outcome.Done(
            if (d.mime == "application/pdf") (0 until minOf(n, MOST_PAGES)).map { "$id#$it" } else listOf(id)
        )
    }

    private operator fun ArrayList<String>.plusAssign(l: List<String>) {
        addAll(l)
    }

    suspend fun addPages(scan: Scan, pages: List<Incoming>): Outcome<String> =
        withContext(io) {
            val s = dao.getScan(scan.weddingId, scan.id) ?: return@withContext Outcome.Refused(Problem.NOT_FOUND)
            val ids = ArrayList<String>()
            for (p in pages) when (val r = keep(s.weddingId, s.side, p, s.kind.takeIf { it != ScanKind.OTHER }, s.id)) {
                is Outcome.Done -> ids += r.value
                is Outcome.Refused -> return@withContext r
            }
            registry.save(
                s.weddingId,
                newId(),
                s.copy(
                    pages = (s.pages.split(',') + ids).filter { it.isNotBlank() }.joinToString(","),
                    status = ScanStatus.NEW,
                ),
            )
        }

    private fun docKind(k: ScanKind?) =
        when (k) {
            ScanKind.QUOTATION -> DocKind.QUOTE
            ScanKind.CONTRACT -> DocKind.CONTRACT
            ScanKind.PAYMENT_RECEIPT,
            ScanKind.UPI_SCREENSHOT -> DocKind.RECEIPT
            ScanKind.BANK_STATEMENT,
            ScanKind.OTHER,
            ScanKind.GIFT_ENVELOPE -> DocKind.OTHER
            ScanKind.GUEST_LIST -> DocKind.GUEST_LIST
            ScanKind.GROCERY_LIST -> DocKind.GROCERY_LIST
            ScanKind.INVITATION -> DocKind.INVITATION
            ScanKind.NIKAHNAMA,
            ScanKind.MAHR_AGREEMENT -> DocKind.NIKAHNAMA
            else -> DocKind.BILL
        }

    /** Photos and files the user picked. */
    fun incoming(u: Uri): Incoming {
        val r = context.contentResolver
        var name = "Document"
        runCatching {
            r.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0)?.let { n -> name = n }
            }
        }
        return Incoming(name, r.getType(u) ?: "image/jpeg") {
            r.openInputStream(u) ?: throw java.io.IOException("no stream")
        }
    }

    /** Starts reading whatever waits. It goes on while the app is in the background, and after a restart. */
    @Volatile private var job: Job? = null

    fun read() {
        if (!one.isLocked) job = scope.launch { runCatching { work() } }
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ScanWorker>().build())
    }

    /** Stops when the user asks for it. What was read stays, and the rest waits until [read] is called again. */
    fun stop() {
        job?.cancel()
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    /** Reads one again, after it was cropped or turned, or as another kind of paper. */
    suspend fun again(scan: Scan, kind: ScanKind? = null, prep: List<Prep>? = null) {
        val s = dao.getScan(scan.weddingId, scan.id) ?: return
        if (s.status == ScanStatus.POSTED) return
        val r = s.reading
        registry.save(
            s.weddingId,
            newId(),
            s.copy(
                status = ScanStatus.NEW,
                error = "",
                kind = kind ?: s.kind,
                fields = r.copy(prep = prep ?: r.prep, kindSure = if (kind != null) 100 else r.kindSure).text(),
            ),
        )
        read()
    }

    /** Goes on with papers that were still waiting when the app was closed. */
    suspend fun resume() {
        if (withContext(io) { dao.listWedding().any { w -> dao.listScan(w.id).any { it.status == ScanStatus.NEW } } })
            read()
    }

    /** Everything that waits, one after the other: two at once would only need twice the memory. */
    suspend fun work() = one.withLock {
        withContext(cpu) {
            try {
                while (true) {
                    val all =
                        dao.listWedding().flatMap { w -> dao.listScan(w.id) }.filter { it.status == ScanStatus.NEW }
                    val s = all.minByOrNull { it.at } ?: break
                    readOne(s, all.size - 1)
                }
            } finally {
                state.value = null
            }
        }
    }

    private suspend fun readOne(s: Scan, waiting: Int) {
        val from = System.nanoTime()
        val old = s.reading
        val given = s.kind.takeIf { old.kindSure == 100 }
        val done =
            try {
                val sheets = s.sheets
                val pages = ArrayList<PageText>()
                val prep = ArrayList<Prep>()
                for ((i, sheet) in sheets.withIndex()) {
                    state.value = Busy(s.id, i + 1, sheets.size, waiting)
                    val d = dao.getDocument(s.weddingId, sheet.first)
                    val raw = d?.let { documents.picture(it, SIDE, sheet.second) } ?: throw Unreadable("missing")
                    val p = old.prep.getOrNull(i) ?: Prep()
                    val (text, how) = page(raw, p, d.mime == "application/pdf")
                    pages += text
                    prep += how
                    raw.recycle()
                }
                val r = Reader.read(pages, time.today(), given)
                val ms = (System.nanoTime() - from) / 1_000_000
                val reading =
                    r.reading.copy(
                        prep = prep,
                        ms = ms,
                        kindSure = if (given != null) 100 else r.reading.kindSure,
                        chosen = old.chosen,
                    )
                s.copy(
                    kind = r.kind,
                    status = if (r.empty) ScanStatus.UNREADABLE else ScanStatus.REVIEW,
                    text = Reader.text(pages).take(20_000),
                    fields = reading.text(),
                    confidence = reading.sure,
                    fingerprint = Reader.print(reading),
                    error =
                        if (r.empty)
                            (if (prep.any { it.sharp in 0..34 }) "blurred"
                            else if (prep.any { it.light in 0..69 }) "dark" else "empty")
                        else "",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Unreadable) {
                s.copy(status = ScanStatus.UNREADABLE, error = e.message.orEmpty())
            } catch (e: Exception) {
                s.copy(status = ScanStatus.UNREADABLE, error = "failed")
            } catch (e: OutOfMemoryError) {
                s.copy(status = ScanStatus.UNREADABLE, error = "memory")
            }
        registry.save(s.weddingId, newId(), done)
        for (id in done.documentIds) dao.getDocument(s.weddingId, id)?.let { d ->
            registry.save(
                s.weddingId,
                newId(),
                d.copy(
                    text = done.text,
                    kind = if (d.kind == DocKind.OTHER || d.kind == DocKind.BILL) docKind(done.kind) else d.kind,
                ),
            )
        }
        if (hub.preferences.flow.first().postSureScans)
            SureScans.expense(done, hub)?.let { ledger.postScan(done.weddingId, "auto:" + done.id, done.id, it) }
    }

    private class Unreadable(why: String) : Exception(why)

    /** Finds the sheet, lays it flat, cleans it and reads it. Text that runs sideways turns the page. */
    private suspend fun page(raw: Bitmap, p: Prep, clean: Boolean): Pair<PageText, Prep> {
        val g = Pictures.grey(raw)
        val look = Look.of(g)
        val quad =
            if (p.fixed || clean || p.quad.isNotEmpty()) p.corners
            else PaperFinder.find(g)?.takeIf { it.sure >= 45 }?.quad ?: Quad.FULL
        var how =
            p.with(quad)
                .copy(
                    light = look.light,
                    sharp = look.sharp,
                    glare = look.glare,
                    filter = if (clean && !p.fixed) Filter.PLAIN else p.filter,
                )
        var ready = prepared(raw, how)
        var got = reader.readTurned(ready)
        if (got.turn != 0 && !p.fixed) {
            how = how.copy(turn = (how.turn + got.turn) % 360)
            ready = prepared(raw, how)
            got = reader.readTurned(ready)
        }
        return got.text to how
    }

    fun prepared(raw: Bitmap, p: Prep): Bitmap =
        Pictures.enlarge(Pictures.filter(Pictures.turn(Pictures.flatten(raw, p.corners), p.turn), p.filter))

    /** A page as it was read, for the screen. */
    suspend fun shown(s: Scan, page: Int, side: Int = 1_600, plain: Boolean = false): Bitmap? =
        withContext(io) {
            val sheet = s.sheets.getOrNull(page) ?: return@withContext null
            val d = dao.getDocument(s.weddingId, sheet.first) ?: return@withContext null
            val raw = documents.picture(d, side, sheet.second) ?: return@withContext null
            if (plain) raw
            else
                withContext(cpu) {
                    val p = s.reading.prep.getOrNull(page) ?: return@withContext raw
                    Pictures.filter(Pictures.turn(Pictures.flatten(raw, p.corners), p.turn), p.filter)
                }
        }

    suspend fun discard(s: Scan): Outcome<String> {
        val r = registry.save(s.weddingId, newId(), s.copy(status = ScanStatus.DISCARDED))
        if (r is Outcome.Done)
            for (id in s.documentIds) dao.getDocument(s.weddingId, id)
                ?.takeIf { it.linkKind == "scan" && it.linkId == s.id }
                ?.let { documents.remove(it) }
        return r
    }

    /** Deletes the words that were read, but not the papers and not what was entered from them. */
    suspend fun forgetTexts(w: String): Int {
        var n = 0
        for (s in dao.listScan(w)) if (s.status == ScanStatus.POSTED || s.status == ScanStatus.DISCARDED)
            if (s.text.isNotEmpty() || s.reading.pages.isNotEmpty()) {
                registry.save(w, newId(), s.copy(text = "", fields = s.reading.copy(pages = emptyList()).text()))
                n++
            }
        return n
    }

    companion object {
        private const val WORK = "scan-queue"
        const val SIDE = 2_600
        const val MOST_PAGES = 30
    }
}

@HiltWorker
class ScanWorker
@AssistedInject
constructor(@Assisted context: Context, @Assisted params: WorkerParameters, private val desk: ScanDesk) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        desk.work()
        return Result.success()
    }
}
