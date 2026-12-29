package com.wedledger.core.reading

import com.wedledger.core.testing.Sample
import com.wedledger.core.testing.Samples
import com.wedledger.core.testing.Score
import com.wedledger.core.testing.Script
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parsers alone, with the words of the samples as a perfect recognition would give them, and then with the mistakes
 * that recognition usually makes.
 */
class SamplesTest {
    private fun score(s: Sample, p: PageText = s.page()) = Score.of(s, Reader.read(listOf(p), Score.TODAY))

    @Test
    fun `there are 65 samples in both languages`() {
        assertEquals(65, Samples.ALL.size)
        assertTrue(Samples.ALL.count { it.script != Script.ENGLISH } >= 18)
        assertEquals(
            "every kind of document has one",
            com.wedledger.core.model.ScanKind.entries.size - 1,
            Samples.ALL.map { it.kind }.toSet().size,
        )
    }

    @Test
    fun `every value of a clean text is found`() {
        val all = Samples.ALL.map(::score)
        println("MEASURED clean text: " + Score.summary(all))
        val bad = all.filter { it.notes.isNotEmpty() }
        assertTrue(
            bad.joinToString("\n", "\n") {
                "${it.sample} [${it.sample.kind}]: ${it.notes.joinToString("; ").take(700)}"
            },
            bad.isEmpty(),
        )
    }

    /** Swaps letters the way recognition does: O and 0, l and 1, 5 and S, commas and points. */
    private fun noisy(s: Sample, seed: Int, share: Double): PageText {
        val random = java.util.Random(seed * 1000L + s.id)
        val swap = mapOf('0' to 'O', '1' to 'l', '5' to 'S', '8' to 'B', ',' to '.', 'O' to '0', 'I' to 'l', 'S' to '5')
        val p = s.page()
        return p.copy(
            words =
                p.words.map { w ->
                    var hit = false
                    val t =
                        w.t
                            .map { c ->
                                if (random.nextDouble() < share) {
                                    val o = swap[c]
                                    if (o != null) {
                                        hit = true
                                        o
                                    } else c
                                } else c
                            }
                            .joinToString("")
                    w.copy(
                        t = t,
                        x = w.x + random.nextInt(40) - 20,
                        y = w.y + random.nextInt(20) - 10,
                        c = if (hit) 55 + random.nextInt(25) else 88 + random.nextInt(10),
                    )
                }
        )
    }

    @Test
    fun `mistakes of the recognition are marked, not hidden`() {
        for (share in listOf(0.01, 0.03)) {
            val all = (1..5).flatMap { seed -> Samples.ALL.map { score(it, noisy(it, seed, share)) } }
            println("MEASURED ${(share * 100).toInt()} % of the signs swapped: " + Score.summary(all))
            val hidden = all.sumOf { it.falselySure.size }
            val fields = all.sumOf { it.fields }
            assertTrue(
                "$hidden of $fields wrong values are marked as certain:\n" +
                    all.filter { it.falselySure.isNotEmpty() }
                        .take(12)
                        .joinToString("\n") { "${it.sample} ${it.falselySure} ${it.notes}" },
                hidden <= fields * 0.01,
            )
        }
    }

    @Test
    fun `a page that lies askew is read the same`() {
        val s = Samples.ALL.first { it.items.size >= 4 }
        val p = s.page()
        val bent = p.copy(words = p.words.map { it.copy(y = it.y + it.x * 90 / 10_000) })
        assertEquals(emptyList<String>(), score(s, bent).notes)
    }

    @Test
    fun `a long bill in two photos counts the repeated lines once`() {
        val s = Samples.ALL.first { it.items.size == 5 }
        val p = s.page()
        val cut = p.words.sortedBy { it.y }.let { l -> l[l.size * 6 / 10].y }
        val back = p.words.sortedBy { it.y }.let { l -> l[l.size * 4 / 10].y }
        val one = PageText(p.words.filter { it.y <= cut }, p.tall)
        val two = PageText(p.words.filter { it.y >= back }.map { it.copy(y = it.y - back + 200) }, p.tall)
        val r = Reader.read(listOf(one, two), Score.TODAY)
        assertEquals(emptyList<String>(), Score.of(s, r).notes)
        assertEquals(5, r.reading.items.size)
    }

    @Test
    fun `an empty page says that it is empty`() {
        assertTrue(Reader.read(listOf(PageText()), Score.TODAY).empty)
        assertTrue(Reader.read(listOf(PageText(listOf(Word(".", 1, 1, 50, 50, 10)))), Score.TODAY).empty)
    }
}
