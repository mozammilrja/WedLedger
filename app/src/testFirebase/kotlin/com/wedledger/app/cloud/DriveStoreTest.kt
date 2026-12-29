package com.wedledger.app.cloud

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.backup.BadBackup
import com.wedledger.core.security.BackupCrypto
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.security.cert.Certificate
import java.time.Instant
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** In-memory HTTP fixtures. These tests make no requests to a Google account. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class DriveStoreTest {
    @get:Rule val files = TemporaryFolder()

    private class Reply(
        url: URL,
        private val data: ByteArray = byteArrayOf(),
        private val code: Int = 200,
        private val location: String? = null,
    ) : HttpsURLConnection(url) {
        val sent = ByteArrayOutputStream()
        var closed = false

        override fun getHeaderField(name: String) = if (name == "Location") location else null

        override fun getResponseCode() = code

        override fun getInputStream() = data.inputStream()

        override fun getOutputStream() = sent

        override fun disconnect() {
            closed = true
        }

        override fun connect() = Unit

        override fun usingProxy() = false

        override fun getCipherSuite() = ""

        override fun getLocalCertificates() = emptyArray<Certificate>()

        override fun getServerCertificates() = emptyArray<Certificate>()
    }

    private fun archive() =
        files.newFile().also { file ->
            file.outputStream().use { output ->
                BackupCrypto.encrypt("only a fixture".toCharArray(), output, 10_000) {
                    it.write("synthetic wedding".toByteArray())
                }
            }
        }

    private fun hash(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun encryptedUploadAndDownload() = runBlocking {
        val file = archive()
        val bytes = file.readBytes()
        val sha = hash(bytes)
        val replies = mutableListOf<Reply>()
        val store =
            DriveStore("memory-only", { true }) {
                val reply =
                    when (replies.size) {
                        0 -> Reply(it, location = "https://www.googleapis.com/upload/drive/v3/files?upload_id=x")
                        1 -> Reply(it, """{"size":"${bytes.size}","sha256Checksum":"$sha"}""".toByteArray())
                        else -> Reply(it, bytes)
                    }
                replies += reply
                reply
            }
        store.upload(file, 42L)
        val metadata = JSONObject(replies.first().sent.toString("UTF-8"))
        assertEquals("appDataFolder", metadata.getJSONArray("parents").getString(0))
        assertEquals("WedLedger-42.wlbackup", metadata.getString("name"))
        assertEquals("POST", replies.first().requestMethod)
        assertEquals("PUT", replies.last().requestMethod)
        assertArrayEquals(bytes, replies.last().sent.toByteArray())
        assertFalse(replies.last().sent.toString("UTF-8").contains("synthetic wedding"))
        val download = files.newFile()
        store.download(DriveCopy("x", Instant.EPOCH, bytes.size.toLong(), sha), download)
        assertArrayEquals(bytes, download.readBytes())
        assertTrue(replies.all { it.closed && !it.instanceFollowRedirects })
    }

    @Test
    fun rejectsRedirectAndPlaintext() = runBlocking {
        var opened = 0
        val store =
            DriveStore("unused", { true }) {
                opened++
                Reply(it, location = "https://example.invalid/upload/drive/v3/files?upload_id=x")
            }
        val plain = files.newFile().apply { writeText("synthetic plain text ".repeat(5)) }
        assertTrue(runCatching { store.upload(plain, 42L) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, opened)
        assertTrue(runCatching { store.upload(archive(), 42L) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(1, opened)
    }

    @Test
    fun stopsOnAccountSwitchOrQuota() = runBlocking {
        var valid = false
        var opened = 0
        val store =
            DriveStore("unused", { valid }) {
                opened++
                Reply(it, code = 429)
            }
        assertTrue(runCatching { store.list() }.exceptionOrNull() is IOException)
        assertEquals(0, opened)
        valid = true
        assertTrue(runCatching { store.list() }.exceptionOrNull() is IOException)
        assertEquals(1, opened)
    }

    @Test
    fun rejectsLengthOrDigestMismatch() = runBlocking {
        val bytes = archive().readBytes()
        val store = DriveStore("unused", { true }) { Reply(it, bytes) }
        for (difference in -1L..1L) {
            val copy = DriveCopy("x", Instant.EPOCH, bytes.size + difference, "incorrect")
            assertTrue(runCatching { store.download(copy, files.newFile()) }.exceptionOrNull() is BadBackup)
        }
    }

    @Test
    fun listsPrivateBackupsByPageAndDeletesOnlyOne() = runBlocking {
        val replies = mutableListOf<Reply>()
        val payload =
            """{"nextPageToken":"older","files":[{"id":"x","name":"WedLedger-42.wlbackup","createdTime":"2026-01-01T00:00:00Z","size":"5678"}]}"""
        val store = DriveStore("unused", { true }) { Reply(it, payload.toByteArray()).also(replies::add) }
        val page = store.list("cursor")
        assertEquals("older", page.next)
        assertEquals(5678L, page.copies.single().bytes)
        assertTrue(replies.first().url.query.contains("spaces=appDataFolder"))
        assertTrue(replies.first().url.query.contains("pageToken=cursor"))
        store.delete(page.copies.single())
        assertEquals("DELETE", replies.last().requestMethod)
        assertEquals("/drive/v3/files/x", replies.last().url.path)
    }
}
