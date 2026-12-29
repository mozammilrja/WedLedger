package com.wedledger.core.security

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The same AES-GCM as the Keystore's, with a key in memory: the Keystore itself only exists on a phone and is tested
 * there.
 */
class MemoryWrapper(private val key: ByteArray = random(32)) : Wrapper {
    override fun wrap(plain: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
            iv + doFinal(plain)
        }

    override fun unwrap(blob: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, blob, 0, 12))
            doFinal(blob, 12, blob.size - 12)
        }
}

class SecurityTest {
    @get:Rule val tmp = TemporaryFolder()
    private val password = "correct horse 42".toCharArray()
    private val fast = 10_000

    private fun seal(content: ByteArray) =
        ByteArrayOutputStream()
            .also { BackupCrypto.encrypt(password, it, fast) { o -> o.write(content) } }
            .toByteArray()

    private fun open(b: ByteArray, p: CharArray = password) =
        BackupCrypto.decrypt(p, ByteArrayInputStream(b)) { it.readBytes() }

    @Test
    fun `a backup opens with its password only`() {
        for (size in listOf(0, 1, 5_000, (1 shl 20) - 60, 1 shl 20, 3_500_000)) {
            val c = Random(size).nextBytes(size)
            val b = seal(c)
            assertArrayEquals(c, open(b))
            assertThrows(BackupCrypto.CantOpen::class.java) { open(b, "correct horse 43".toCharArray()) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.encrypt("short".toCharArray(), ByteArrayOutputStream()) {}
        }
    }

    @Test
    fun `every changed or missing byte is noticed`() {
        val c = Random(1).nextBytes(2_300_000)
        val b = seal(c)
        val r = Random(2)
        val places = (0 until 29).toList() + List(60) { r.nextInt(29, b.size) } + (b.size - 1)
        for (i in places) assertThrows("byte $i", IOException::class.java) {
            open(b.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() })
        }
        for (n in listOf(0, 3, 28, 29, 100, 1 shl 20, b.size - 1)) assertThrows("cut at $n", IOException::class.java) {
            open(b.copyOf(n))
        }
        assertThrows(IOException::class.java) { open(b + 0) }
        assertThrows(BackupCrypto.NotABackup::class.java) {
            open("PK some zip file, long enough to hold a header".toByteArray())
        }
        assertThrows("a header asking for endless work", BackupCrypto.NotABackup::class.java) {
            open(b.copyOf().also { ByteBuffer.wrap(it, 7, 4).putInt(Int.MAX_VALUE) })
        }
    }

    @Test
    fun `two backups of the same content share nothing`() {
        val c = ByteArray(5_000)
        val a = seal(c)
        val b = seal(c)
        assertFalse(a.copyOfRange(11, 27).contentEquals(b.copyOfRange(11, 27)))
        assertTrue((27 until a.size).count { a[it] == b[it] } < a.size / 50)
    }

    @Test
    fun `a reader's own error isn't called a wrong password`() {
        val b = seal(ByteArray(10))
        assertThrows(IllegalStateException::class.java) {
            BackupCrypto.decrypt(password, ByteArrayInputStream(b)) { error("disk full") }
        }
    }

    @Test
    fun `files are unreadable on disk and can't be changed or exchanged`() {
        val w = MemoryWrapper()
        val key = File(tmp.root, "files.key")
        val s = SecureFiles(SecretFile(key, w))
        val c = ("Nikahnama 2,00,000 ".repeat(2_000)).toByteArray()
        val f = File(tmp.root, "a.jpg")
        val g = File(tmp.root, "b.jpg")
        assertEquals(c.size.toLong(), s.write(ByteArrayInputStream(c), f).sizeBytes)
        s.write(ByteArrayInputStream(ByteArray(9)), g)
        assertFalse(String(f.readBytes(), Charsets.ISO_8859_1).contains("Nikahnama"))
        assertArrayEquals(c, s.readBytes(f))
        assertArrayEquals("after a restart", c, SecureFiles(SecretFile(key, w)).readBytes(f))
        s.channel(f).use { ch ->
            ch.position(19 * 700L)
            val b = ByteBuffer.allocate(9)
            while (b.hasRemaining()) ch.read(b)
            assertEquals("Nikahnama", String(b.array()))
        }
        assertThrows(Exception::class.java) { SecureFiles(SecretFile(File(tmp.root, "other.key"), w)).readBytes(f) }
        val good = f.readBytes()
        f.writeBytes(good.copyOf().also { it[5_000] = (it[5_000].toInt() xor 1).toByte() })
        assertThrows(IOException::class.java) { s.readBytes(f) }
        f.writeBytes(good.copyOf(good.size - 100))
        assertThrows(IOException::class.java) { s.readBytes(f) }
        f.writeBytes(good)
        g.writeBytes(good)
        assertThrows("one file in the place of another", IOException::class.java) { s.readBytes(g) }
        g.writeText("plain")
        assertThrows(IOException::class.java) { s.readBytes(g) }
        assertTrue(tmp.root.list()!!.none { it.endsWith(".partial") || it.endsWith(".tmp") })
    }

    @Test
    fun `the database key is random, stays the same and is never on disk as it is`() {
        val w = MemoryWrapper()
        val f = File(tmp.root, "db.key")
        val k = DatabaseKey(SecretFile(f, w)).forSqlCipher()
        val text = String(k)
        assertTrue(Regex("x'[0-9a-f]{64}'").matches(text))
        assertArrayEquals(k, DatabaseKey(SecretFile(f, w)).forSqlCipher())
        assertFalse(String(f.readBytes(), Charsets.ISO_8859_1).contains(text.substring(2, 20)))
        assertFalse(k.contentEquals(DatabaseKey(SecretFile(File(tmp.root, "db2.key"), w)).forSqlCipher()))
        f.writeBytes(f.readBytes().also { it[20] = (it[20].toInt() xor 1).toByte() })
        assertThrows("a damaged key never becomes a new empty database", AEADBadTagException::class.java) {
            DatabaseKey(SecretFile(f, w)).forSqlCipher()
        }
    }

    @Test
    fun `wrong PINs have to wait, also after a restart`() {
        var now = 1_000L
        var boot = 7L
        val f = SecretFile(File(tmp.root, "pin"), MemoryWrapper())
        fun lock() = PinLock(f, { now }, { boot }, 1_000)
        lock().set("4821")
        assertTrue(lock().isSet)
        assertEquals(PinLock.Answer.Right, lock().check("4821"))
        for (left in 4 downTo 1) assertEquals(PinLock.Answer.Wrong(left), lock().check("1111"))
        assertEquals(PinLock.Answer.Wait(30_000), lock().check("1111"))
        assertEquals("the right PIN has to wait too", PinLock.Answer.Wait(30_000), lock().check("4821"))
        now += 29_999
        assertEquals(1L, lock().waitLeft())
        now += 1
        assertEquals(PinLock.Answer.Wait(60_000), lock().check("2222"))
        boot = 8
        now = 5
        assertEquals("restarting the phone doesn't shorten it", 60_000L, lock().waitLeft())
        now += 60_000
        assertEquals(PinLock.Answer.Right, lock().check("4821"))
        assertEquals(PinLock.Answer.Wrong(4), lock().check("9999"))
        lock().clearTries()
        assertEquals(PinLock.Answer.Wrong(4), lock().check("9999"))
        assertEquals(30 * 60_000L, LockoutPolicy.waitMillis(99))
        lock().remove()
        assertFalse(lock().isSet)
    }

    @Test
    fun `PINs that are easy to guess aren't accepted`() {
        for (p in listOf("0000", "1234", "9876", "123", "123456789", "12a4", "१२४८")) assertFalse(
            p,
            PinLock.isAcceptable(p),
        )
        for (p in listOf("4821", "1357", "19981128".take(8), "112233")) assertTrue(p, PinLock.isAcceptable(p))
    }

    @Test
    fun `locks after being away, but not while picking a photo`() {
        assertFalse(RelockPolicy.shouldLock(9_000, 0, 0))
        assertTrue(RelockPolicy.shouldLock(9_000, 8_000, 0))
        assertFalse(RelockPolicy.shouldLock(9_000, 8_000, 60_000))
        assertTrue(RelockPolicy.shouldLock(68_000, 8_000, 60_000))
        assertFalse(RelockPolicy.shouldLock(60_000, 8_000, 0, pickerOpenedAt = 7_900))
        assertTrue(RelockPolicy.shouldLock(8_000 + 120_000, 8_000, 0, pickerOpenedAt = 7_900))
        assertTrue(RelockPolicy.shouldLock(9_000, 8_000, 0, pickerOpenedAt = 8_500))
    }
}
