package com.wedledger.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
import com.wedledger.core.common.IoDispatcher
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.Problem
import com.wedledger.core.common.issues
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.model.*
import com.wedledger.core.security.SecureFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Photos, bills and papers. The content is encrypted on this phone and only ever decrypted into memory. The user's file
 * name is kept as a title; the file itself gets a random name, so nothing somebody else chose becomes a path.
 */
@Singleton
class DocumentStore
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val secure: SecureFiles,
    private val registry: Registry,
    private val db: WedLedgerDatabase,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    val folder: File
        get() = File(context.filesDir, FOLDER).apply { mkdirs() }

    fun file(d: Document) = File(folder, d.fileName)

    fun open(d: Document): InputStream = secure.open(file(d))

    fun descriptor(name: String): ParcelFileDescriptor = secure.descriptor(context, File(folder, name))

    fun size(name: String): Long = secure.channel(File(folder, name)).use { it.size() }

    /** Takes in what the user picked. The same content a second time is refused, unless [evenIfDouble]. */
    suspend fun add(
        w: String,
        side: Side,
        uri: Uri,
        kind: DocKind,
        linkKind: String = "",
        linkId: String? = null,
        title: String? = null,
        evenIfDouble: Boolean = false,
        private: Boolean = false,
    ): Outcome<String> =
        withContext(io) {
            try {
                val r = context.contentResolver
                var name = title ?: "Document"
                r.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (title == null && it.moveToFirst()) it.getString(0)?.let { n -> name = n }
                }
                val mime =
                    r.getType(uri)
                        ?: MimeTypeMap.getSingleton()
                            .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                        ?: "application/octet-stream"
                (r.openInputStream(uri) ?: throw IOException()).use {
                    add(w, side, it, name, mime, kind, linkKind, linkId, evenIfDouble, private)
                }
            } catch (e: IOException) {
                Outcome.Refused(Problem.FAILED)
            } catch (e: SecurityException) {
                Outcome.Refused(Problem.NOT_FOUND)
            }
        }

    suspend fun add(
        w: String,
        side: Side,
        input: InputStream,
        title: String,
        mime: String,
        kind: DocKind,
        linkKind: String = "",
        linkId: String? = null,
        evenIfDouble: Boolean = false,
        private: Boolean = false,
    ): Outcome<String> =
        withContext(io) {
            val ext =
                MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                    ?: title.substringAfterLast('.', "bin").lowercase().filter(Char::isLetterOrDigit).take(5).ifEmpty {
                        "bin"
                    }
            val f = File(folder, "${newId()}.$ext")
            val written =
                try {
                    secure.write(Limited(input, MOST), f)
                } catch (e: TooLarge) {
                    return@withContext Outcome.Refused(Problem.TOO_LARGE, detail = "${MOST / 1_000_000} MB")
                }
            if (written.sizeBytes == 0L) {
                f.delete()
                return@withContext Outcome.Refused(Problem.FAILED)
            }
            if (!evenIfDouble)
                db.records()
                    .listDocument(w)
                    .find { it.sha256 == written.sha256 && !it.archived }
                    ?.let {
                        f.delete()
                        return@withContext Outcome.Refused(Problem.DUPLICATE, detail = it.title)
                    }
            val d =
                Document(
                    newId(),
                    w,
                    side,
                    kind,
                    title.trim().take(120).ifBlank { "Document" },
                    f.name,
                    mime,
                    written.sizeBytes,
                    written.sha256,
                    linkKind,
                    linkId,
                    private = private,
                )
            registry.save(w, newId(), d).let {
                if (it is Outcome.Done) Outcome.Done(d.id)
                else {
                    f.delete()
                    Outcome.Refused(it.issues())
                }
            }
        }

    /** Takes a paper away: the entry is kept as removed, the content is deleted. */
    suspend fun remove(d: Document): Outcome<String> =
        withContext(io) {
            registry.save(d.weddingId, newId(), d.copy(archived = true, text = "")).also {
                if (it is Outcome.Done) file(d).delete()
            }
        }

    /**
     * Copies of guests' identity papers go a week after the family has left, unless the user chose to keep them. They
     * belong to other people.
     */
    suspend fun forgetGuestIds(today: java.time.LocalDate): Int =
        withContext(io) {
            val dao = db.records()
            var n = 0
            for (w in dao.listWedding()) {
                val ids =
                    dao.listDocument(w.id).filter {
                        it.kind == DocKind.IDENTITY && it.linkKind == "household" && !it.archived
                    }
                if (ids.isEmpty()) continue
                val stays = dao.listStay(w.id).filter { it.status != StayStatus.CANCELLED }.groupBy { it.householdId }
                for (d in ids) {
                    val last = stays[d.linkId]?.maxOfOrNull { it.to } ?: continue
                    if (last.plusDays(7) <= today && remove(d) is Outcome.Done) n++
                }
            }
            n
        }

    private val small =
        object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        }

    /**
     * A picture of the document, no larger than [side] pixels: a photo turned the right way up, or a page of a PDF.
     * Null for other files.
     */
    suspend fun picture(d: Document, side: Int, page: Int = 0): Bitmap? =
        withContext(io) {
            val key = "${d.fileName}:$side:$page"
            small.get(key)
                ?: runCatching {
                        if (d.mime == "application/pdf") pdf(d, side, page)
                        else if (d.mime.startsWith("image/")) photo({ open(d) }, side) else null
                    }
                    .getOrNull()
                    ?.also { if (side <= 600) small.put(key, it) }
        }

    suspend fun pages(d: Document): Int =
        withContext(io) {
            if (d.mime != "application/pdf") 1
            else runCatching { descriptor(d.fileName).use { PdfRenderer(it).use { r -> r.pageCount } } }.getOrDefault(0)
        }

    private fun pdf(d: Document, side: Int, page: Int): Bitmap? =
        descriptor(d.fileName).use { fd ->
            PdfRenderer(fd).use { r ->
                if (page !in 0 until r.pageCount) null
                else
                    r.openPage(page).use { p ->
                        val k = side.toFloat() / maxOf(p.width, p.height)
                        Bitmap.createBitmap(
                                (p.width * k).toInt().coerceAtLeast(1),
                                (p.height * k).toInt().coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888,
                            )
                            .also { b ->
                                b.eraseColor(android.graphics.Color.WHITE)
                                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                    }
            }
        }

    companion object {
        const val FOLDER = "documents"
        const val MOST = 60_000_000L

        /** Decodes only as large as needed: a photo of 50 megapixels would otherwise take 200 MB of memory. */
        fun photo(open: () -> InputStream, side: Int): Bitmap? {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, size) }
            if (size.outWidth <= 0) return null
            var sample = 1
            while (maxOf(size.outWidth, size.outHeight) / (sample * 2) >= side) sample *= 2
            val raw =
                open().use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return null
            val turn = runCatching { open().use { ExifInterface(it).rotationDegrees } }.getOrDefault(0)
            val k = (side.toFloat() / maxOf(raw.width, raw.height)).coerceAtMost(1f)
            if (turn == 0 && k == 1f) return raw
            return Bitmap.createBitmap(
                    raw,
                    0,
                    0,
                    raw.width,
                    raw.height,
                    Matrix().apply {
                        postScale(k, k)
                        postRotate(turn.toFloat())
                    },
                    true,
                )
                .also { if (it !== raw) raw.recycle() }
        }
    }

    private class TooLarge : IOException()

    private class Limited(private val i: InputStream, private var left: Long) : InputStream() {
        override fun read(): Int = i.read().also { if (it >= 0 && --left < 0) throw TooLarge() }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            i.read(b, off, len).also {
                if (it > 0) {
                    left -= it
                    if (left < 0) throw TooLarge()
                }
            }
    }
}
