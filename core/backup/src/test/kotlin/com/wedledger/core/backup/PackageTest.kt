package com.wedledger.core.backup

import com.wedledger.core.backup.BadBackup.Why
import com.wedledger.core.security.BackupCrypto
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PackageTest {
    @get:Rule val folder = TemporaryFolder()
    private val rounds = 10_000
    private val password = "correct horse".toCharArray()
    private val database = ByteArray(300_000) { (it * 31 % 251).toByte() }
    private val papers =
        mapOf(
            "a1.jpg" to ByteArray(1_500_000) { (it % 97).toByte() },
            "b2.pdf" to "contract".toByteArray(),
            "c3.txt" to ByteArray(0),
        )

    private fun packed(n: String, b: ByteArray) = Package.sum(b.inputStream()).let { PackedFile(n, it.size, it.sha256) }

    private fun manifest(docs: List<PackedFile> = papers.map { packed(it.key, it.value) }) =
        Manifest(
            schema = 1,
            app = "1.0",
            createdAt = 5,
            database = packed("database.db", database),
            databaseKey = "0f".repeat(32),
            documents = docs,
            rows = mapOf("weddings" to 1L),
            weddings = listOf(PackedWedding("Aarav & Meera")),
        )

    private fun backup(m: Manifest = manifest()): ByteArray =
        ByteArrayOutputStream()
            .also { out ->
                val f = folder.newFile().apply { writeBytes(database) }
                BackupCrypto.encrypt(password, out, rounds) {
                    Package.write(it, m, f, { n -> papers.getValue(n).inputStream() })
                }
            }
            .toByteArray()

    private fun read(b: ByteArray, p: CharArray = password): Pair<Manifest, Map<String, ByteArray>> {
        val got = HashMap<String, ByteArray>()
        val m =
            BackupCrypto.decrypt(p, b.inputStream()) { s ->
                Package.read(s, {}, { got["db"] = it.readBytes() }, { n, i -> got[n] = i.readBytes() })
            }
        return m to got
    }

    @Test
    fun `what goes in comes out`() {
        val (m, got) = read(backup())
        assertEquals(manifest(), m)
        assertArrayEquals(database, got["db"])
        papers.forEach { (n, b) -> assertArrayEquals(n, b, got[n]) }
    }

    @Test
    fun `checking without taking anything reads all of it`() =
        assertEquals(manifest(), BackupCrypto.decrypt(password, backup().inputStream()) { Package.read(it) })

    @Test
    fun `a changed byte anywhere is noticed`() {
        val b = backup()
        for (at in
            listOf(0, 5, 6, 8, 12, 25, 40, 60, 5_000, b.size / 3, b.size / 2, b.size - 200, b.size - 17, b.size - 1)) {
            val c = b.copyOf()
            c[at] = (c[at].toInt() xor 1).toByte()
            assertThrows("byte $at", IOException::class.java) { read(c) }
        }
    }

    @Test
    fun `a file that was cut off is noticed`() {
        val b = backup()
        for (n in listOf(0, 3, 26, 27, 80, 1 shl 20, (1 shl 20) + 27, b.size / 2, b.size - 1)) assertThrows(
            "$n bytes",
            IOException::class.java,
        ) {
            read(b.copyOf(n))
        }
    }

    @Test
    fun `another password opens nothing, and says no more than that`() {
        assertThrows(BackupCrypto.CantOpen::class.java) { read(backup(), "correct horsf".toCharArray()) }
        assertThrows(BackupCrypto.NotABackup::class.java) {
            read("PK\u0003\u0004 just a zip file, not a backup at all".toByteArray())
        }
    }

    @Test
    fun `the readable words of a backup are nowhere in the file`() {
        val s = String(backup(), Charsets.ISO_8859_1)
        for (w in listOf("Aarav", "manifest", "database", "contract", "0f0f0f")) assertFalse(w, w in s)
    }

    private fun sealed(files: List<Pair<String, ByteArray>>) =
        ByteArrayOutputStream()
            .also { out ->
                BackupCrypto.encrypt(password, out, rounds) {
                    val z = ZipOutputStream(it)
                    files.forEach { (n, b) ->
                        z.putNextEntry(ZipEntry(n))
                        z.write(b)
                        z.closeEntry()
                    }
                    z.finish()
                }
            }
            .toByteArray()

    private fun text(m: Manifest) =
        kotlinx.serialization.json.Json { encodeDefaults = true }.encodeToString(Manifest.serializer(), m).toByteArray()

    private fun why(f: () -> Unit) = assertThrows(BadBackup::class.java) { f() }.why

    @Test
    fun `a hostile backup made with a known password gets nowhere`() {
        for (n in listOf("../../../databases/wedledger.db", "/etc/x.db", "a/b.jpg", "..", "x", "")) {
            val bad = manifest(listOf(packed(n, ByteArray(1))))
            assertEquals(
                n,
                Why.DAMAGED,
                why {
                    read(
                        sealed(
                            listOf(
                                "manifest.json" to text(bad),
                                "database.db" to database,
                                "documents/$n" to ByteArray(1),
                            )
                        )
                    )
                },
            )
        }
        val one = manifest(listOf(packed("b2.pdf", "contract".toByteArray())))
        assertEquals(
            "bigger than it says",
            Why.TOO_LARGE,
            why {
                read(
                    sealed(
                        listOf(
                            "manifest.json" to text(one),
                            "database.db" to database,
                            "documents/b2.pdf" to ByteArray(5_000_000),
                        )
                    )
                )
            },
        )
        assertEquals(
            "something added",
            Why.DAMAGED,
            why {
                read(
                    sealed(
                        listOf(
                            "manifest.json" to text(one),
                            "database.db" to database,
                            "documents/b2.pdf" to "contract".toByteArray(),
                            "documents/x.sh" to ByteArray(3),
                        )
                    )
                )
            },
        )
        assertEquals(
            "something exchanged",
            Why.DAMAGED,
            why {
                read(
                    sealed(
                        listOf(
                            "manifest.json" to text(one),
                            "database.db" to database,
                            "documents/b2.pdf" to "contracT".toByteArray(),
                        )
                    )
                )
            },
        )
        assertEquals(
            "something missing",
            Why.INCOMPLETE,
            why { read(sealed(listOf("manifest.json" to text(one), "database.db" to database))) },
        )
        assertEquals(Why.INCOMPLETE, why { read(sealed(listOf("database.db" to database))) })
        assertEquals(Why.DAMAGED, why { read(sealed(listOf("manifest.json" to "{}".toByteArray()))) })
        assertEquals(
            "the same paper twice",
            Why.DAMAGED,
            why {
                read(
                    sealed(
                        listOf(
                            "manifest.json" to text(one.copy(documents = one.documents + one.documents)),
                            "database.db" to database,
                        )
                    )
                )
            },
        )
        assertEquals(
            "from a newer app",
            Why.NEWER_VERSION,
            why { read(sealed(listOf("manifest.json" to text(one.copy(version = 2)), "database.db" to database))) },
        )
    }
}
