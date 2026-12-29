package com.wedledger.core.ui

import android.content.ActivityNotFoundException
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.wedledger.core.common.Outcome
import com.wedledger.core.common.issues
import com.wedledger.core.data.AppLock
import com.wedledger.core.data.DocumentStore
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.FileNotFoundException

/**
 * What leads out of the app: the dialler, the map, the share sheet, and Android's pickers. The app itself needs no
 * permission for any of it.
 */
class Actions(private val context: Context?, val documents: DocumentStore?, private val lock: AppLock?) {
    private fun start(i: Intent): Boolean =
        try {
            lock?.openingPicker()
            context?.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            context != null
        } catch (e: ActivityNotFoundException) {
            false
        }

    fun dial(phone: String) = start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)))

    fun map(address: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address))))

    fun sms(phone: String, text: String) =
        start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone, null)).putExtra("sms_body", text))

    /**
     * WhatsApp opens the chat with the text ready; sending is up to the user. Without WhatsApp the normal share sheet
     * opens.
     */
    fun whatsApp(phone: String, text: String): Boolean {
        val n = phone.latinDigits().filter(Char::isDigit).let { if (it.length == 10) "91$it" else it }
        return try {
            lock?.openingPicker()
            context?.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("whatsapp://send?phone=$n&text=" + Uri.encode(text)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            context != null
        } catch (e: ActivityNotFoundException) {
            share(text)
        }
    }

    fun share(text: String) =
        start(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
                null,
            )
        )

    fun share(d: Document) =
        start(
            Intent.createChooser(
                    Intent(Intent.ACTION_SEND)
                        .setType(d.mime)
                        .putExtra(Intent.EXTRA_STREAM, address(d))
                        .putExtra(Intent.EXTRA_TITLE, d.title)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    null,
                )
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )

    fun view(d: Document) =
        start(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(address(d), d.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )

    fun copy(text: String) {
        context
            ?.getSystemService(android.content.ClipboardManager::class.java)
            ?.setPrimaryClip(android.content.ClipData.newPlainText("WedLedger", text))
    }

    fun appSettings() =
        context?.let {
            start(
                Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", it.packageName, null),
                )
            )
        } ?: false

    /** One of Android's own settings pages. */
    fun system(i: Intent) = start(i)

    fun leavingForPicker() {
        lock?.openingPicker()
    }

    private fun address(d: Document): Uri =
        Uri.Builder().scheme("content").authority(context!!.packageName + ".documents").appendPath(d.fileName).build()

    /** Lets the user pick a file and keeps it with the record it belongs to. */
    @Composable
    fun pickDocument(linkKind: String, linkId: String?, kind: DocKind, onDone: (String) -> Unit = {}): () -> Unit {
        val take = keeper(linkKind, linkId, kind, onDone)
        val l =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
                if (u != null) take(listOf(u))
            }
        return {
            leavingForPicker()
            l.launch(arrayOf("application/pdf", "image/*"))
        }
    }

    /** Android's photo picker shows the user's photos; the app only gets those that were chosen. */
    @Composable
    fun pickPhotos(
        linkKind: String,
        linkId: String?,
        kind: DocKind = DocKind.PHOTO,
        onDone: (String) -> Unit = {},
    ): () -> Unit {
        val take = keeper(linkKind, linkId, kind, onDone)
        val l = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { take(it) }
        return {
            leavingForPicker()
            l.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    @Composable
    private fun keeper(
        linkKind: String,
        linkId: String?,
        kind: DocKind,
        onDone: (String) -> Unit,
    ): (List<Uri>) -> Unit {
        val m = model()
        val b = books()
        val shell = LocalShell.current
        val saved = t(R.string.saved)
        val double = t(R.string.document_double)
        val failed = t(R.string.document_failed)
        return { uris ->
            val w = b?.wedding
            if (w != null && documents != null)
                m.run {
                    for (u in uris) when (val r = documents.add(w.id, w.mode.defaultSide, u, kind, linkKind, linkId)) {
                        is Outcome.Done -> {
                            shell.say(saved)
                            onDone(r.value)
                        }
                        is Outcome.Refused ->
                            shell.say(
                                if (r.issues().any { it.problem == com.wedledger.core.common.Problem.DUPLICATE })
                                    double + ": " + r.issues().first().detail
                                else failed
                            )
                    }
                }
        }
    }

    @Composable
    fun Thumbnail(
        d: Document,
        modifier: Modifier = Modifier,
        side: Int = 480,
        scale: ContentScale = ContentScale.Crop,
        page: Int = 0,
    ) {
        val b by
            produceState<android.graphics.Bitmap?>(null, d.id, side, page) { value = documents?.picture(d, side, page) }
        Box(modifier.clip(Radius.field).background(Wl.color.tone), Alignment.Center) {
            b?.let { Image(it.asImageBitmap(), d.title, Modifier.matchParentSize(), contentScale = scale) }
                ?: Icon(icon(d), 24.dp, Wl.color.soft)
        }
    }

    companion object {
        fun icon(d: Document) =
            if (d.mime == "application/pdf") Sym.PictureAsPdf
            else if (d.mime.startsWith("image/")) Sym.Image else Sym.Description

        fun size(bytes: Long) =
            if (bytes >= 1_000_000) "%.1f MB".format(java.util.Locale.ROOT, bytes / 1e6)
            else "${(bytes + 999) / 1000} KB"
    }
}

val LocalActions = staticCompositionLocalOf { Actions(null, null, null) }

@Composable
fun DocumentLine(d: Document, onOpen: () -> Unit) {
    val store = LocalActions.current.documents
    val missing by
        produceState(false, d.fileName, store) {
            if (store != null)
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { !store.file(d).isFile }
        }
    Line(
        d.title,
        listOf(
                d.mime.substringAfterLast('/').uppercase(),
                Actions.size(d.bytes),
                dayMonth(java.time.Instant.ofEpochMilli(d.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()),
            )
            .joinToString(" · "),
        icon = Actions.icon(d),
        iconTone = Tone.SOFT,
        onClick = onOpen,
        trailing = {
            if (missing) Tag(if (LocalLang.current == Lang.HI) "फ़ाइल नहीं है" else "File unavailable", Tone.WARN)
            else Icon(Sym.Verified, 16.dp, Wl.color.good, label = t(R.string.stored_encrypted))
        },
    )
}

/**
 * Hands one paper, decrypted while it is read, to the app the user chose. Other apps can't look for papers here: each
 * needs a permission for that one file, given with the share sheet.
 */
class PaperProvider : ContentProvider() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun documents(): DocumentStore
    }

    private fun store() =
        EntryPointAccessors.fromApplication(context!!.applicationContext, Access::class.java).documents()

    private fun name(uri: Uri): String {
        val n = uri.pathSegments.singleOrNull() ?: throw FileNotFoundException()
        val f = File(store().folder, n).canonicalFile
        if (f.parentFile != store().folder.canonicalFile || !f.isFile) throw FileNotFoundException()
        return n
    }

    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("read only")
        return store().descriptor(name(uri))
    }

    override fun getType(uri: Uri): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(uri.lastPathSegment.orEmpty().substringAfterLast('.', ""))
            ?: "application/octet-stream"

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        args: Array<out String>?,
        order: String?,
    ): Cursor {
        val n = name(uri)
        val c = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(c, 1).apply {
            addRow(
                c.map {
                    when (it) {
                        OpenableColumns.DISPLAY_NAME -> "WedLedger." + n.substringAfterLast('.')
                        OpenableColumns.SIZE -> store().size(n)
                        else -> null
                    }
                }
            )
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) =
        throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = throw UnsupportedOperationException()
}
