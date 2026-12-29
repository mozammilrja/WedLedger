package com.wedledger.core.reading

import com.wedledger.core.testing.Holdout
import com.wedledger.core.testing.Sample
import com.wedledger.core.testing.Samples
import com.wedledger.core.testing.Score
import com.wedledger.core.testing.Script
import com.wedledger.core.testing.Unseen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The words ML Kit really delivered for the painted samples on an emulator, parsed again here. They were recorded by
 * OcrBenchmark in core/scan.
 */
class RecordedTest {
    private fun recorded(file: String, samples: List<Sample>): List<Pair<Sample, Reading>> =
        requireNotNull(javaClass.getResourceAsStream("/ocr/$file.tsv")) { file }
            .bufferedReader()
            .use { it.readLines() }
            .filter { it.isNotBlank() }
            .map { l ->
                val c = l.split('\t', limit = 5)
                samples.first { it.id == c[0].toInt() } to Reading.of(c[4])!!
            }

    private fun check(look: String, leastFields: Double, leastHindi: Double) {
        val all = recorded("words_$look", Samples.ALL).map { (s, r) -> Score.of(s, Reader.read(r.pages, Score.TODAY)) }

        assertEquals(Samples.ALL.map { it.id }.sorted(), all.map { it.sample.id }.sorted())
        println("MEASURED $look, all: " + Score.summary(all))
        for (x in Script.entries) println(
            "MEASURED $look, ${x.name.lowercase()}: " + Score.summary(all.filter { it.sample.script == x })
        )
        for (x in all.filter { it.notes.isNotEmpty() }) println(
            "NOTE $look ${x.sample}: ${x.notes.joinToString("; ").take(420)}"
        )
        fun part(l: List<Score>) = l.sumOf { it.fieldsRight }.toDouble() / l.sumOf { it.fields }
        assertTrue(part(all.filter { it.sample.script == Script.ENGLISH }) >= leastFields)
        assertTrue(part(all.filter { it.sample.script == Script.HINDI }) >= leastHindi)
        assertTrue(
            "wrong but certain: " + all.flatMap { x -> x.falselySure.map { "${x.sample} $it ${x.notes}" } },
            all.none { it.falselySure.isNotEmpty() },
        )
    }

    /** The brief asks for 95 % of the important fields in clean English and 90 % in clean Hindi. */
    @Test fun scan() = check("scan", 0.95, 0.90)

    @Test fun photo() = check("photo", 0.90, 0.80)

    @Test fun thermal() = check("thermal", 0.85, 0.75)

    /**
     * 48 documents by somebody who knew neither the samples nor the rules. The first reading of them, before anything
     * was changed, is in docs/OCR_BENCHMARK.md: 79.3 % of the fields of a scan. Since then the rules have learnt from
     * them too, so what comes out here now says nothing about new papers any more; it only must not get worse.
     */
    @Test
    fun secondSet() {
        for (look in listOf("unseen_words_scan", "unseen_words_photo", "unseen_words_thermal")) {
            val all =
                recorded(look, Unseen.ALL).map { (s, r) ->
                    Score.of(s, Reader.read(r.pages, Score.TODAY))
                }
            assertEquals(Unseen.ALL.map { it.id }.sorted(), all.map { it.sample.id }.sorted())
            assertTrue(look, all.sumOf { it.fieldsRight } >= if (look.endsWith("thermal")) 185 else 198)
            assertTrue(look, all.sumOf { it.itemsRight } >= if (look.endsWith("thermal")) 180 else 190)
            assertTrue(look, all.none { it.falselySure.isNotEmpty() })
            println("MEASURED $look: " + Score.summary(all))
            for (x in Script.entries) println(
                "MEASURED $look, ${x.name.lowercase()}: " + Score.summary(all.filter { it.sample.script == x })
            )
            for (x in all.filter { it.notes.isNotEmpty() }) println(
                "NOTE $look ${x.sample} sure=${x.falselySure}: ${x.notes.joinToString("; ").take(900)}"
            )
        }
    }

    @Test
    fun thirdSet() {
        for (look in listOf("scan", "photo", "thermal")) {
            val all =
                recorded("holdout_words_$look", Holdout.ALL).map { (s, r) ->
                    Score.of(s, Reader.read(r.pages, Score.TODAY))
                }
            assertEquals(Holdout.ALL.map { it.id }.sorted(), all.map { it.sample.id }.sorted())
            val summary = Score.summary(all)
            println("MEASURED holdout_$look: $summary")
            for (x in all.filter { it.notes.isNotEmpty() }) println("NOTE holdout_$look ${x.sample}: ${x.notes}")
            assertTrue(summary, all.all { it.kindOk && it.falselySure.isEmpty() })
            assertTrue(summary, all.sumOf { it.fieldsRight } >= if (look == "thermal") 19 else 18)
            assertTrue(summary, all.sumOf { it.itemsRight } >= if (look == "thermal") 7 else 8)
        }
    }
}
