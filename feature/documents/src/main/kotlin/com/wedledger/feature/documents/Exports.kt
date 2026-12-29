package com.wedledger.feature.documents

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.issues
import com.wedledger.core.data.DocumentStore
import com.wedledger.core.data.Hub
import com.wedledger.core.designsystem.WlFonts
import com.wedledger.core.model.*
import com.wedledger.core.reporting.*
import com.wedledger.core.reporting.Source
import com.wedledger.core.ui.say
import com.wedledger.core.ui.texts
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class FileKind(val mime: String, val ending: String) {
    PDF("application/pdf", "pdf"),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx"),
    CSV("text/csv", "csv"),
    ZIP("application/zip", "zip"),
}

/**
 * Makes files out of reports. They are kept in the app's encrypted store; a readable copy exists only where the user
 * saves or sends it.
 */
@HiltViewModel
class ExportModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val hub: Hub,
    private val documents: DocumentStore,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    var busy by mutableStateOf(false)
        private set

    var failed by mutableStateOf<String?>(null)
    /** Reports whose sum differs from the ledger's. Nothing is handed out then. */
    var wrong by mutableStateOf<List<String>>(emptyList())

    fun make(kinds: List<ReportKind>, file: FileKind, langs: List<Lang>, choice: Choice, onDone: (String) -> Unit) {
        if (busy || kinds.isEmpty()) return
        busy = true
        failed = null
        wrong = emptyList()
        viewModelScope.launch {
            try {
                val r =
                    withContext(io) {
                        val s = source() ?: return@withContext null
                        val all = langs.flatMap { l ->
                            val texts = context.texts(l)
                            val maker =
                                Reports(
                                    s,
                                    { id, a -> if (a.isEmpty()) texts.getString(id) else texts.say(id, *a) },
                                    l,
                                    Format.date(hub.today.value, l),
                                    choice,
                                )
                            kinds.map(maker::make)
                        }
                        all.filter { !it.isSound }
                            .flatMap { r -> r.problems.map { r.title + ": " + it } }
                            .let {
                                if (it.isNotEmpty()) {
                                    wrong = it
                                    return@withContext null
                                }
                            }
                        val w = s.books.wedding
                        val title = (if (kinds.size == 1) all.first().title else w.title) + " " + hub.today.value
                        val real = if (file == FileKind.CSV && all.size > 1) FileKind.ZIP else file
                        documents.add(
                            w.id,
                            w.mode.defaultSide,
                            bytes(all, file).inputStream(),
                            "$title.${real.ending}",
                            real.mime,
                            DocKind.STATEMENT,
                            evenIfDouble = true,
                            private = choice.mahr,
                        )
                    }
                when (r) {
                    null -> if (wrong.isEmpty()) failed = ""
                    is Outcome.Done -> onDone(r.value)
                    is Outcome.Refused -> failed = r.issues().first().problem.name
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                failed = e.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    private suspend fun source(): Source? =
        withTimeoutOrNull(20_000) {
            val b = hub.books.first { it != null }!!
            Source(
                b,
                hub.kitchen.first { it != null },
                hub.guests.first { it != null },
                hub.plans.first { it != null },
                hub.things.first { it != null },
                hub.papers.first { it != null },
            )
        }

    private fun bytes(all: List<Report>, file: FileKind): ByteArray =
        ByteArrayOutputStream()
            .also { out ->
                when (file) {
                    FileKind.PDF -> {
                        val f = WlFonts(context)
                        Paper.writePdf(all.map { r -> Paper(r, f.plain, f.strong) { n, of -> "$n / $of" } }, out)
                    }
                    FileKind.XLSX -> Xlsx.write(all, out)
                    else ->
                        if (all.size == 1) Csv.write(all.first(), out)
                        else {
                            val z = ZipOutputStream(out)
                            all.forEachIndexed { i, r ->
                                z.putNextEntry(
                                    ZipEntry(
                                        "%02d ${r.title.replace('/', '-')}.csv".format(java.util.Locale.ROOT, i + 1)
                                    )
                                )
                                z.write(ByteArrayOutputStream().also { Csv.write(r, it) }.toByteArray())
                                z.closeEntry()
                            }
                            z.finish()
                        }
                }
            }
            .toByteArray()

    /** Copies a paper out of the encrypted store to a place the user chose. */
    fun save(d: Document, to: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            onDone(
                withContext(io) {
                    runCatching {
                            (context.contentResolver.openOutputStream(to, "wt") ?: error("no stream")).use { o ->
                                documents.open(d).use { it.copyTo(o) }
                            }
                        }
                        .isSuccess
                }
            )
        }
    }

    /**
     * A bundle for an accountant: workbook, account book as PDF, and every bill under a name that says what it is.
     * Written straight to where the user wants it.
     */
    fun bundle(to: Uri, langs: List<Lang>, choice: Choice, onDone: (Boolean) -> Unit) {
        if (busy) return
        busy = true
        failed = null
        viewModelScope.launch {
            val ok =
                withContext(io) {
                    runCatching {
                            val s = source() ?: error("no wedding")
                            val all = langs.flatMap { l ->
                                val texts = context.texts(l)
                                val maker =
                                    Reports(
                                        s,
                                        { id, a -> if (a.isEmpty()) texts.getString(id) else texts.say(id, *a) },
                                        l,
                                        Format.date(hub.today.value, l),
                                        choice,
                                    )
                                ReportKind.BUNDLES.getValue("audit").map(maker::make)
                            }
                            check(all.all { it.isSound }) { "sums differ" }
                            (context.contentResolver.openOutputStream(to, "wt") ?: error("no stream")).use { out ->
                                val z = ZipOutputStream(out)
                                fun put(n: String, b: ByteArray) {
                                    z.putNextEntry(ZipEntry(n))
                                    z.write(b)
                                    z.closeEntry()
                                }
                                put("reports.xlsx", bytes(all, FileKind.XLSX))
                                put("account-book.pdf", bytes(all, FileKind.PDF))
                                val used = HashSet<String>()
                                val b = s.books
                                for (e in b.expenses.sortedBy { it.date }) for (d in
                                    (s.papers!!.of("expense", e.id) + listOfNotNull(s.papers!!.document(e.documentId)))
                                        .distinctBy { it.id }) {
                                    val base =
                                        listOf(e.date.toString(), b.vendor(e.vendorId)?.name ?: e.title, e.invoiceNo)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" ")
                                            .map { if (it.isLetterOrDigit() || it in " -_") it else '_' }
                                            .joinToString("")
                                            .take(80)
                                    val end = d.fileName.substringAfterLast('.')
                                    var n = "$base.$end"
                                    var i = 2
                                    while (!used.add(n.lowercase())) n = "$base ${i++}.$end"
                                    z.putNextEntry(ZipEntry("bills/$n"))
                                    documents.open(d).use { it.copyTo(z) }
                                    z.closeEntry()
                                }
                                z.finish()
                            }
                        }
                        .onFailure { failed = it.javaClass.simpleName }
                        .isSuccess
                }
            busy = false
            onDone(ok)
        }
    }

    /** Hands a PDF to Android's own print dialog without a readable copy in between. */
    fun print(activity: Context, d: Document) {
        activity
            .getSystemService(PrintManager::class.java)
            .print(
                d.title,
                object : PrintDocumentAdapter() {
                    override fun onLayout(
                        old: PrintAttributes?,
                        new: PrintAttributes,
                        cancel: CancellationSignal?,
                        callback: LayoutResultCallback,
                        extras: Bundle?,
                    ) {
                        if (cancel?.isCanceled == true) callback.onLayoutCancelled()
                        else
                            callback.onLayoutFinished(
                                PrintDocumentInfo.Builder(d.title)
                                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                                    .build(),
                                old != new,
                            )
                    }

                    override fun onWrite(
                        pages: Array<out PageRange>?,
                        to: ParcelFileDescriptor,
                        cancel: CancellationSignal?,
                        callback: WriteResultCallback,
                    ) {
                        viewModelScope.launch {
                            val e =
                                withContext(io) {
                                    runCatching {
                                            ParcelFileDescriptor.AutoCloseOutputStream(to).use { o ->
                                                documents.open(d).use { it.copyTo(o) }
                                            }
                                        }
                                        .exceptionOrNull()
                                }
                            if (e == null) callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                            else callback.onWriteFailed(e.javaClass.simpleName)
                        }
                    }
                },
                PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build(),
            )
    }

    suspend fun pages(d: Document) = documents.pages(d)
}

/** Tests that draw screens without the whole app put their own model here. */
val LocalExportModel = staticCompositionLocalOf<ExportModel?> { null }

@Composable internal fun exports(): ExportModel = LocalExportModel.current ?: hiltViewModel()
