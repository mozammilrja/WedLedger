package com.wedledger.core.security

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.OsConstants
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.SeekableByteChannel
import java.security.MessageDigest

/**
 * Photos, bills and documents at rest. Each file is encrypted with Google Tink's streaming AEAD (AES-256-GCM-HKDF, 4 KB
 * segments): changed, cut or exchanged files are refused, and any part can be read without decrypting the rest or
 * writing plaintext to disk.
 *
 * The key is random, separate from the database key, and stored wrapped by the Android Keystore. It never leaves the
 * phone, so backups carry the content inside their own password encryption ([BackupCrypto]).
 *
 * Layout: a mark, then Tink's stream with the file's name as associated data, so files can't be exchanged for one
 * another. A file without the mark is refused.
 *
 * Adapted from the author's own BuildLedger.
 */
class SecureFiles(private val secret: SecretFile) {

    private val aead: StreamingAead by lazy {
        StreamingAeadConfig.register()
        keyset().getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
    }

    private fun keyset(): KeysetHandle =
        TinkProtoKeysetFormat.parseKeyset(
            secret.orCreate {
                TinkProtoKeysetFormat.serializeKeyset(
                    KeysetHandle.generateNew(PredefinedStreamingAeadParameters.AES256_GCM_HKDF_4KB),
                    InsecureSecretKeyAccess.get(),
                )
            },
            InsecureSecretKeyAccess.get(),
        )

    fun isEncrypted(file: File): Boolean =
        file.length() >= MAGIC.size && FileInputStream(file).use { it.upTo(MAGIC.size).contentEquals(MAGIC) }

    /** Encrypts [input] to [dest]. [dest] only ever appears complete. Returns the plaintext size and SHA-256. */
    fun write(input: InputStream, dest: File): Written {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.path + PARTIAL)
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        try {
            FileOutputStream(tmp).use { raw ->
                raw.write(MAGIC)
                val out = aead.newEncryptingStream(KeepOpen(raw), dest.name.toByteArray())
                out.use {
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        it.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        size += n
                    }
                }
                raw.fd.sync()
            }
            if (!tmp.renameTo(dest)) throw IOException("Could not store the file")
            dest.syncFolder()
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
        return Written(size, digest.digest().hex())
    }

    data class Written(val sizeBytes: Long, val sha256: String)

    /**
     * The content, decrypted while reading. Damage shows up as an [IOException] before the damaged part is returned.
     */
    fun open(file: File): InputStream {
        val raw = FileInputStream(file)
        try {
            if (!raw.upTo(MAGIC.size).contentEquals(MAGIC)) throw IOException("not one of the app's files")
            return aead.newDecryptingStream(raw, file.name.toByteArray())
        } catch (e: Throwable) {
            raw.close()
            throw e
        }
    }

    fun readBytes(file: File): ByteArray = open(file).use { it.readBytes() }

    /** Random access to the content. */
    fun channel(file: File): SeekableByteChannel {
        if (!isEncrypted(file)) throw IOException("not one of the app's files")
        val raw = FileInputStream(file).channel
        return try {
            // Tink knows the size only after a first read, which also checks the header and first segment.
            aead.newSeekableDecryptingChannel(From(raw, MAGIC.size.toLong()), file.name.toByteArray()).apply {
                read(ByteBuffer.allocate(1))
                position(0)
            }
        } catch (e: Throwable) {
            raw.close()
            throw e
        }
    }

    /**
     * A read-only file descriptor that decrypts on demand, for Android's PDF renderer and for other apps the owner
     * opens a file in. No plaintext copy is written to disk.
     */
    fun descriptor(context: Context, file: File): ParcelFileDescriptor {
        val ch = channel(file)
        val size = ch.size()
        val callback =
            object : ProxyFileDescriptorCallback() {
                override fun onGetSize() = size

                override fun onRead(offset: Long, count: Int, data: ByteArray): Int =
                    try {
                        if (offset >= size) 0
                        else {
                            val want = minOf(count.toLong(), size - offset).toInt()
                            val buf = ByteBuffer.wrap(data, 0, want)
                            ch.position(offset)
                            while (buf.hasRemaining() && ch.read(buf) >= 0) Unit
                            buf.position()
                        }
                    } catch (e: IOException) {
                        throw ErrnoException("read", OsConstants.EIO, e)
                    }

                override fun onRelease() {
                    runCatching { ch.close() }
                }
            }
        return try {
            context
                .getSystemService(StorageManager::class.java)
                .openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY, callback, reader)
        } catch (e: Throwable) {
            ch.close()
            throw e
        }
    }

    /** [raw] without its first [skip] bytes. */
    private class From(private val raw: FileChannel, private val skip: Long) : SeekableByteChannel {
        init {
            raw.position(skip)
        }

        override fun read(dst: ByteBuffer) = raw.read(dst)

        override fun write(src: ByteBuffer): Int = throw java.nio.channels.NonWritableChannelException()

        override fun position() = raw.position() - skip

        override fun position(p: Long): SeekableByteChannel {
            raw.position(p + skip)
            return this
        }

        override fun size() = raw.size() - skip

        override fun truncate(size: Long): SeekableByteChannel = throw java.nio.channels.NonWritableChannelException()

        override fun isOpen() = raw.isOpen

        override fun close() = raw.close()
    }

    private class KeepOpen(private val o: FileOutputStream) : java.io.FilterOutputStream(o) {
        override fun write(b: ByteArray, off: Int, len: Int) = o.write(b, off, len)

        override fun close() = flush()
    }

    companion object {
        private val MAGIC = "WLFILE1\n".toByteArray()
        const val PARTIAL = ".partial"
        private val reader by lazy { Handler(HandlerThread("secure-files").apply { start() }.looper) }
    }
}
