package com.wedledger.app.cloud

import android.accounts.Account
import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity as DriveIdentity
import com.google.android.gms.common.api.Scope
import com.google.firebase.auth.FirebaseUser
import com.wedledger.core.backup.BackupDesk
import com.wedledger.core.backup.Backups
import com.wedledger.core.backup.BadBackup
import com.wedledger.core.backup.Staged
import com.wedledger.core.backup.Step
import com.wedledger.core.backup.Trouble
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.model.Lang
import com.wedledger.core.security.BackupCrypto
import com.wedledger.core.ui.*
import com.wedledger.feature.settings.BackupModel
import com.wedledger.feature.settings.LocalBackupDesk
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
private const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
private const val UPLOAD_URL =
    "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,size,sha256Checksum"
private const val PAGE_SIZE = 10
private const val BODY_LIMIT = 128 * 1024
private const val PREFIX = "WedLedger-"

internal data class DriveCopy(val id: String, val created: Instant, val bytes: Long, val sha256: String)

internal data class DrivePage(val copies: List<DriveCopy>, val next: String?)

private class DriveResponse(val status: Int) : IOException()

private class WrongAccount : IOException()

/** A token stays in memory for one open sheet. No request to an arbitrary URL can carry the credential. */
internal class DriveStore(
    private val token: String,
    private val current: () -> Boolean,
    private val open: (URL) -> HttpsURLConnection = { it.openConnection() as HttpsURLConnection },
) {
    private suspend fun <T> request(
        path: String,
        verb: String = "GET",
        setup: suspend HttpsURLConnection.() -> Unit = {},
        read: suspend HttpsURLConnection.() -> T,
    ): T {
        checkCurrent()
        val address = URL(path)
        require(
            address.protocol == "https" &&
                address.host == "www.googleapis.com" &&
                address.port == -1 &&
                address.userInfo == null &&
                (address.path == "/upload/drive/v3/files" || address.path.startsWith("/drive/v3/files"))
        )
        val c = open(address)
        try {
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.requestMethod = verb
            c.setRequestProperty("Authorization", "Bearer $token")
            c.setRequestProperty("Accept-Encoding", "identity")
            c.setup()
            checkCurrent()
            if (c.responseCode !in 200..299) throw DriveResponse(c.responseCode)
            return c.read()
        } finally {
            c.disconnect()
        }
    }

    private suspend fun checkCurrent() {
        currentCoroutineContext().ensureActive()
        if (!current()) throw WrongAccount()
    }

    private fun HttpsURLConnection.body(): JSONObject = inputStream.use { source ->
        val buffer = ByteArray(BODY_LIMIT + 1)
        var used = 0
        while (used < buffer.size) {
            val count = source.read(buffer, used, buffer.size - used)
            if (count == -1) break
            used += count
        }
        if (used > BODY_LIMIT) throw IOException()
        JSONObject(String(buffer, 0, used, Charsets.UTF_8))
    }

    suspend fun list(page: String? = null): DrivePage {
        val url =
            Uri.parse(FILES_URL)
                .buildUpon()
                .appendQueryParameter("spaces", "appDataFolder")
                .appendQueryParameter("q", "name contains '$PREFIX' and trashed = false")
                .appendQueryParameter("orderBy", "createdTime desc")
                .appendQueryParameter("pageSize", PAGE_SIZE.toString())
                .appendQueryParameter("fields", "nextPageToken,files(id,name,createdTime,size,sha256Checksum)")
        if (page != null) url.appendQueryParameter("pageToken", page)
        return request(url.build().toString()) {
            val response = body()
            val rows = response.optJSONArray("files") ?: JSONArray()
            val copies = buildList {
                for (i in 0 until minOf(rows.length(), PAGE_SIZE)) {
                    val file = rows.getJSONObject(i)
                    if (!file.getString("name").endsWith(".wlbackup")) continue
                    add(
                        DriveCopy(
                            file.getString("id"),
                            Instant.parse(file.getString("createdTime")),
                            file.getLong("size"),
                            file.optString("sha256Checksum"),
                        )
                    )
                }
            }
            DrivePage(copies, response.optString("nextPageToken").ifBlank { null })
        }
    }

    private suspend fun transfer(input: InputStream, out: OutputStream, length: Long): String {
        val sha = MessageDigest.getInstance("SHA-256")
        val data = ByteArray(64 * 1024)
        var remaining = length
        while (true) {
            checkCurrent()
            val n = input.read(data)
            if (n < 0) break
            if (n > remaining) throw BadBackup(BadBackup.Why.DAMAGED)
            sha.update(data, 0, n)
            out.write(data, 0, n)
            remaining -= n
        }
        if (remaining != 0L) throw BadBackup(BadBackup.Why.INCOMPLETE)
        return sha.digest().joinToString("") { "%02x".format(it) }
    }

    /** Only an already encrypted, locally verified .wlbackup reaches this method. */
    suspend fun upload(archive: File, created: Long) {
        val size = archive.length()
        require(size > 27 && archive.inputStream().use { stream -> "WLBAK".all { stream.read() == it.code } })
        val meta =
            JSONObject()
                .put("name", "$PREFIX$created.wlbackup")
                .put("parents", JSONArray().put("appDataFolder"))
                .put("mimeType", Backups.MIME)
                .toString()
                .toByteArray()
        val location =
            request(
                UPLOAD_URL,
                "POST",
                {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("X-Upload-Content-Type", Backups.MIME)
                    setRequestProperty("X-Upload-Content-Length", size.toString())
                    setFixedLengthStreamingMode(meta.size)
                    outputStream.use { it.write(meta) }
                },
            ) {
                getHeaderField("Location") ?: throw IOException()
            }
        require(URL(location).path == "/upload/drive/v3/files")
        var digest: String? = null
        request(
            location,
            "PUT",
            {
                doOutput = true
                setRequestProperty("Content-Type", Backups.MIME)
                setFixedLengthStreamingMode(size)
                digest = archive.inputStream().use { input -> outputStream.use { transfer(input, it, size) } }
            },
        ) {
            val metadata = body()
            if (metadata.getLong("size") != size || metadata.optString("sha256Checksum") != digest)
                throw BadBackup(BadBackup.Why.DAMAGED)
        }
    }

    suspend fun download(copy: DriveCopy, archive: File) {
        if (copy.bytes <= 0 || copy.bytes > archive.usableSpace - (50L shl 20)) throw BadBackup(BadBackup.Why.NO_SPACE)
        request("$FILES_URL/${Uri.encode(copy.id)}?alt=media") {
            val sum = inputStream.use { input -> archive.outputStream().use { transfer(input, it, copy.bytes) } }
            if (copy.sha256.isNotEmpty() && copy.sha256 != sum) throw BadBackup(BadBackup.Why.DAMAGED)
        }
    }

    suspend fun delete(copy: DriveCopy) {
        request("$FILES_URL/${Uri.encode(copy.id)}", "DELETE") { Unit }
    }
}

private fun FirebaseUser.googleEmail() = providerData.firstOrNull { it.providerId == "google.com" }?.email

@Composable
fun DrivePanel() {
    val auth = authOrNull()
    val user = accountState.now()
    val uid = user?.uid
    val email = user?.googleEmail()
    if (auth == null || client?.isLocal == true || uid == null || email.isNullOrBlank()) {
        Note(
            if (Wl.lang == Lang.HI) "निजी Drive बैकअप के लिए अपने खाते से Google जोड़ें। स्थानीय बैकअप हमेशा उपलब्ध है।"
            else "Link Google to your account to use private Drive backups. Local backups are always available."
        )
        return
    }
    key(uid, email) {
        val desk = LocalBackupDesk.current ?: hiltViewModel<BackupModel>().desk
        DriveFiles(desk, email) { auth.currentUser?.let { it.uid == uid && it.googleEmail() == email } == true }
    }
}

@Composable
private fun DriveFiles(desk: BackupDesk, email: String, current: () -> Boolean) {
    val context = LocalContext.current
    val actions = LocalActions.current
    val scope = rememberCoroutineScope()
    val hi = Wl.lang == Lang.HI
    fun words(en: String, hindi: String) = if (hi) hindi else en
    val texts = LocalTexts.current
    val client = remember(context) { DriveIdentity.getAuthorizationClient(context) }
    var drive by remember { mutableStateOf<DriveStore?>(null) }
    var page by remember { mutableStateOf<DrivePage?>(null) }
    var selected by remember { mutableStateOf<DriveCopy?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    var papers by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf<Staged?>(null) }
    val step = desk.now.now()
    val canStart = !busy && step !is Step.Working && step !is Step.Ready
    DisposableEffect(Unit) {
        onDispose {
            drive = null
            if (preview != null) desk.backups.discard()
        }
    }

    fun failed(e: Exception) {
        if (e is CancellationException) throw e
        message =
            when {
                e is DriveResponse && e.status == 401 || e is WrongAccount -> {
                    drive = null
                    page = null
                    selected = null
                    words("Reconnect Google Drive.", "Google Drive फिर जोड़ें।")
                }
                e is DriveResponse && e.status in setOf(403, 429, 507) ->
                    words(
                        "Check Drive access and space, then try again later.",
                        "Drive की अनुमति और खाली जगह जाँचें, फिर बाद में कोशिश करें।",
                    )
                e is BadBackup || e is BackupCrypto.CantOpen || e is BackupCrypto.NotABackup ->
                    texts.getString(
                        when (Trouble.of(e)) {
                            Trouble.CANT_OPEN -> R.string.backup_cant_open
                            Trouble.NOT_A_BACKUP -> R.string.no_backup_file
                            Trouble.INCOMPLETE -> R.string.backup_incomplete
                            Trouble.NEWER_VERSION -> R.string.backup_newer
                            Trouble.NO_SPACE -> R.string.backup_no_space
                            Trouble.TOO_LARGE -> R.string.backup_too_large
                            else -> R.string.backup_damaged
                        }
                    )
                else ->
                    words(
                        "Could not confirm the transfer. Refresh Drive before retrying. Local records are unchanged.",
                        "फ़ाइल भेजने या पाने की पुष्टि नहीं हुई। फिर कोशिश करने से पहले Drive सूची ताज़ा करें। स्थानीय रिकॉर्ड सुरक्षित हैं।",
                    )
            }
    }

    fun runTransfer(work: suspend () -> Unit) {
        if (busy || desk.now.value is Step.Working || desk.now.value is Step.Ready) return
        busy = true
        message = null
        scope.launch {
            try {
                work()
            } catch (e: Exception) {
                failed(e)
            } finally {
                busy = false
            }
        }
    }

    fun connected(result: AuthorizationResult) {
        if (!current() || result.accessToken.isNullOrBlank() || DRIVE_SCOPE !in result.grantedScopes) {
            failed(WrongAccount())
            return
        }
        val remote = DriveStore(result.accessToken!!, current)
        drive = remote
        runTransfer { page = withContext(Dispatchers.IO) { remote.list() } }
    }

    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { reply ->
            busy = false
            if (reply.resultCode == Activity.RESULT_OK) {
                try {
                    connected(client.getAuthorizationResultFromIntent(checkNotNull(reply.data)))
                } catch (e: Exception) {
                    failed(e)
                }
            } else message = words("Drive access cancelled.", "Drive की अनुमति रद्द हुई।")
        }
    fun authorize() {
        busy = true
        message = null
        scope.launch {
            try {
                val result =
                    client
                        .authorize(
                            AuthorizationRequest.builder()
                                .setAccount(Account(email, "com.google"))
                                .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
                                .build()
                        )
                        .await()
                if (result.hasResolution()) {
                    actions.leavingForPicker()
                    request.launch(IntentSenderRequest.Builder(checkNotNull(result.pendingIntent)).build())
                } else {
                    busy = false
                    connected(result)
                }
            } catch (e: Exception) {
                busy = false
                if (e is CancellationException) throw e
                message =
                    words(
                        "Drive access failed. Check the linked Google account and Play services.",
                        "Drive नहीं जुड़ा। जुड़े हुए Google खाते और Play सेवाओं को जाँचें।",
                    )
            }
        }
    }

    val temp = context.cacheDir
    val remote = drive
    val chosen = selected
    val staged = preview
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Txt(email, Wl.type.labelL)
        if (busy)
            Note(
                words("Keep this panel open while the transfer finishes.", "फ़ाइल भेजने या पाने तक यह पैनल खुला रखें।")
            )
        message?.let { Note(it) }
        if (remote == null) {
            Note(
                words(
                    "Allow access to WedLedger’s private folder only. Copies use your Drive space and are separate from family sharing.",
                    "सिर्फ़ WedLedger के निजी फ़ोल्डर की अनुमति दें। कॉपियाँ आपके Drive में जगह लेती हैं और परिवार से साझा नहीं होतीं।",
                )
            )
            MainButton(words("Connect Drive", "Drive जोड़ें"), ::authorize, enabled = canStart)
        } else if (staged != null) {
            DrivePreview(staged, desk, current) {
                desk.backups.discard()
                preview = null
            }
        } else {
            if (chosen == null) {
                Txt(words("Back up all local weddings", "सभी स्थानीय शादियों का बैकअप लें"), Wl.type.title)
                Note(t(R.string.password_cant_be_found), Sym.Key, Tone.WARN)
                SwitchLine(t(R.string.with_photos_and_papers), papers, { papers = it }, enabled = !busy)
            } else {
                Txt(t(R.string.restore_a_backup), Wl.type.title)
                CopyLine(chosen)
            }
            if (!busy) {
                PasswordBox(
                    t(R.string.backup_password),
                    one,
                    { one = it },
                    if (chosen == null) t(R.string.password_hint, BackupCrypto.MIN_PASSWORD) else null,
                    last = chosen != null,
                )
                if (chosen == null)
                    PasswordBox(
                        t(R.string.password_again),
                        two,
                        { two = it },
                        if (two.isNotEmpty() && one != two) t(R.string.passwords_differ) else null,
                        last = true,
                    )
            }
            MainButton(
                if (chosen == null) words("Encrypt and upload", "एन्क्रिप्ट करके भेजें")
                else t(R.string.read_and_check),
                {
                    val password = one.toCharArray()
                    val include = papers
                    one = ""
                    two = ""
                    runTransfer {
                        try {
                            val report =
                                withContext(Dispatchers.IO) {
                                    val archive = File.createTempFile("wl-drive-", ".wlbackup", temp)
                                    try {
                                        if (chosen == null) {
                                            val manifest =
                                                archive.outputStream().use { desk.backups.write(it, password, include) }
                                            if (manifest != desk.backups.check(Uri.fromFile(archive), password))
                                                throw BadBackup(BadBackup.Why.DAMAGED)
                                            remote.upload(archive, manifest.createdAt)
                                            manifest.missing.size
                                        } else {
                                            remote.download(chosen, archive)
                                            currentCoroutineContext().ensureActive()
                                            if (!current()) throw WrongAccount()
                                            preview = desk.backups.stage(Uri.fromFile(archive), password)
                                            null
                                        }
                                    } finally {
                                        archive.delete()
                                    }
                                }
                            if (report != null) {
                                message =
                                    words("Encrypted backup uploaded.", "एन्क्रिप्ट किया हुआ बैकअप भेजा गया।") +
                                        if (report > 0) " " + texts.say(R.string.papers_missing, report) else ""
                                page = withContext(Dispatchers.IO) { remote.list() }
                            }
                        } finally {
                            password.fill('\u0000')
                        }
                    }
                },
                enabled =
                    canStart &&
                        if (chosen == null) one.length >= BackupCrypto.MIN_PASSWORD && one == two else one.isNotEmpty(),
                busy = busy,
            )
            if (chosen == null) {
                val list = page
                SmallButton(
                    words("Refresh backups", "बैकअप सूची ताज़ा करें"),
                    { runTransfer { page = withContext(Dispatchers.IO) { remote.list() } } },
                    enabled = canStart,
                )
                if (list != null && list.copies.isEmpty())
                    Txt(words("No backups on this page.", "इस पृष्ठ पर कोई बैकअप नहीं है।"))
                list?.copies?.forEach { copy ->
                    CopyLine(copy) {
                        if (canStart) {
                            one = ""
                            two = ""
                            selected = copy
                            message = null
                        }
                    }
                }
                list?.next?.let { next ->
                    SmallButton(
                        words("Older backups", "पुराने बैकअप"),
                        { runTransfer { page = withContext(Dispatchers.IO) { remote.list(next) } } },
                        enabled = canStart,
                    )
                }
            } else {
                val remove =
                    rememberAsk(
                        words("Delete this backup?", "यह बैकअप हटाएँ?"),
                        words(
                            "This permanently erases only this Drive copy. It cannot be recovered.",
                            "सिर्फ़ यह Drive कॉपी हमेशा के लिए हटेगी। इसे वापस नहीं ला सकते।",
                        ),
                        t(R.string.delete),
                        true,
                    ) {
                        runTransfer {
                            withContext(Dispatchers.IO) { remote.delete(chosen) }
                            one = ""
                            selected = null
                            page = null
                            page = withContext(Dispatchers.IO) { remote.list() }
                        }
                    }
                SmallButton(
                    t(R.string.cancel),
                    {
                        selected = null
                        one = ""
                        message = null
                    },
                    enabled = !busy,
                )
                SmallButton(t(R.string.delete), remove, kind = Kind.DANGER, enabled = canStart)
            }
        }
    }
}

@Composable
private fun CopyLine(copy: DriveCopy, select: (() -> Unit)? = null) {
    val at = copy.created.atZone(ZoneId.systemDefault())
    Line(
        day(at.toLocalDate()) + " · " + clock(at.toLocalTime()),
        Actions.size(copy.bytes),
        arrow = select != null,
        onClick = select,
    )
}

@Composable
private fun DrivePreview(staged: Staged, desk: BackupDesk, current: () -> Boolean, cancel: () -> Unit) {
    val m = staged.manifest
    val labels =
        listOf(
            "weddings" to R.string.weddings,
            "expenses" to R.string.expenses,
            "payments" to R.string.payments,
            "guests" to R.string.guests,
            "documents" to R.string.papers,
        )
    val here by
        produceState<Map<String, Long>?>(null, staged) {
            value = runCatching { desk.backups.counts(labels.map { it.first }) }.getOrDefault(emptyMap())
        }
    val confirm =
        rememberAsk(t(R.string.replace_everything), t(R.string.replace_everything_note), t(R.string.replace_), true) {
            if (current() && staged.addsUp && desk.now.value !is Step.Working) desk.accept(staged)
        }
    Txt(t(R.string.checked_and_ready), Wl.type.title)
    Note(t(R.string.nothing_changed_yet))
    m.weddings.take(10).forEach { Txt(it.title, Wl.type.labelL) }
    Caps(t(R.string.backup_and_phone))
    labels.forEach { (key, label) ->
        val incoming = m.rows[key] ?: 0
        val local = here?.get(key)
        Line(
            t(label),
            value = "$incoming / ${local ?: "…"}",
            valueTone = if (incoming < (local ?: 0)) Tone.WARN else Tone.PLAIN,
        )
    }
    if (!m.withDocuments) Note(t(R.string.backup_without_papers), Sym.Warning, Tone.WARN)
    if (m.missing.isNotEmpty()) Note(t(R.string.papers_missing, m.missing.size), Sym.Warning, Tone.WARN)
    if (!staged.addsUp) Note(t(R.string.backup_wrong_sums), Sym.Error, Tone.BAD)
    MainButton(t(R.string.replace_), confirm, enabled = staged.addsUp && here?.size == labels.size)
    SmallButton(t(R.string.cancel), cancel)
}
