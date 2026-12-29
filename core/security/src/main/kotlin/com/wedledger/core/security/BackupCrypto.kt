package com.wedledger.core.security

import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The envelope of a `.wlbackup` file. It opens on any phone with the backup password and with nothing else.
 *
 *     "WLBAK" | version 1 | key derivation 1 | rounds (4 bytes) | salt (16) | encrypted content
 *
 * The key is made from the password with PBKDF2-HMAC-SHA256 and a new random salt for every backup. The content is
 * AES-256-GCM in segments of 1 MB (Tink's AES256_GCM_HKDF streaming format: its own random salt and nonce prefix per
 * file, numbered segments, a marked last one). The whole header is authenticated with it. A changed, shortened or
 * reordered file is refused, and memory use doesn't grow with the size of the backup.
 */
object BackupCrypto {
    private val MAGIC = "WLBAK".toByteArray()
    private const val VERSION: Byte = 1
    private const val PBKDF2_SHA256: Byte = 1
    const val ROUNDS = 600_000
    const val MIN_PASSWORD = 8
    private const val SALT = 16

    class NotABackup : IOException("not a WedLedger backup, or made by a newer version")

    /** A wrong password and a damaged file look the same: the first segment doesn't verify. */
    class CantOpen(cause: Throwable? = null) : IOException("wrong password or damaged backup", cause)

    fun derive(password: CharArray, salt: ByteArray, rounds: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, rounds, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun encrypt(password: CharArray, out: OutputStream, rounds: Int = ROUNDS, write: (OutputStream) -> Unit) {
        require(password.size >= MIN_PASSWORD) { "the password is too short" }
        val salt = random(SALT)
        val header = MAGIC + VERSION + PBKDF2_SHA256 + ByteBuffer.allocate(4).putInt(rounds).array() + salt
        val key = derive(password, salt, rounds)
        try {
            out.write(header)
            streaming(key).newEncryptingStream(KeepOpen(out), header).use(write)
            out.flush()
        } finally {
            key.fill(0)
        }
    }

    /**
     * [read] gets checked bytes only, but the file is known to be complete only when this returns: until then nothing
     * of it may be put to use.
     */
    fun <T> decrypt(password: CharArray, input: InputStream, read: (InputStream) -> T): T {
        val header = input.upTo(MAGIC.size + 2 + 4 + SALT)
        if (
            header.size < MAGIC.size + 22 ||
                !header.copyOf(MAGIC.size).contentEquals(MAGIC) ||
                header[MAGIC.size] != VERSION ||
                header[MAGIC.size + 1] != PBKDF2_SHA256
        )
            throw NotABackup()
        val rounds = ByteBuffer.wrap(header, MAGIC.size + 2, 4).int
        if (rounds !in 10_000..10_000_000) throw NotABackup() // a changed header must not keep the phone busy for hours
        val key = derive(password, header.copyOfRange(MAGIC.size + 6, header.size), rounds)
        try {
            val s = Marked(streaming(key).newDecryptingStream(input, header))
            return try {
                read(s).also { s.drain() }
            } catch (e: Exception) {
                throw if (s.failed != null) CantOpen(s.failed) else e
            }
        } catch (e: GeneralSecurityException) {
            throw CantOpen(e)
        } finally {
            key.fill(0)
        }
    }

    private fun streaming(key: ByteArray) = AesGcmHkdfStreaming(key, "HmacSha256", 32, 1 shl 20, 0)

    /** Remembers whether the stream itself failed, to tell a damaged file from a problem of whoever reads it. */
    private class Marked(private val s: InputStream) : InputStream() {
        var failed: IOException? = null

        private inline fun <R> watch(f: () -> R): R =
            try {
                f()
            } catch (e: IOException) {
                failed = e
                throw e
            }

        override fun read(): Int = watch { s.read() }

        override fun read(b: ByteArray, off: Int, len: Int): Int = watch { s.read(b, off, len) }
    }

    private class KeepOpen(private val o: OutputStream) : FilterOutputStream(o) {
        override fun write(b: ByteArray, off: Int, len: Int) = o.write(b, off, len)

        override fun close() = o.flush()
    }
}
