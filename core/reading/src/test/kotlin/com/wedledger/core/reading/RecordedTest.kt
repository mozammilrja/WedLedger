package com.wedledger.core.reading

import com.wedledger.core.testing.Sample
import com.wedledger.core.testing.Samples
import com.wedledger.core.testing.Score
import com.wedledger.core.testing.Script
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The words ML Kit really delivered for the painted samples on an emulator, parsed again here. They were recorded by
 * OcrBenchmark in core/scan.
 */
class RecordedTest {
    private fun recorded(look: String): List<Pair<Sample, Reading>> =
        javaClass
            .getResourceAsStream("/ocr/words_$look.tsv")
            ?.bufferedReader()
            ?.readLines()
            .orEmpty()
            .filter { it.isNotBlank() }
            .map { l ->
                val c = l.split('\t', limit = 5)
                Samples.ALL.first { it.id == c[0].toInt() } to Reading.of(c[4])!!
            }

    private fun check(look: String, leastFields: Double, leastHindi: Double) {
        val all = recorded(look).map { (s, r) -> Score.of(s, Reader.read(r.pages, Score.TODAY)) }
        if (all.isEmpty()) return
        assertEquals(65, all.size)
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
            all.sumOf { it.falselySure.size } <= 2,
        )
    }

    /** The brief asks for 95 % of the important fields in clean English and 90 % in clean Hindi. */
    @Test fun scan() = check("scan", 0.95, 0.90)

    @Test fun photo() = check("photo", 0.90, 0.80)

    @Test fun thermal() = check("thermal", 0.85, 0.75)
}
