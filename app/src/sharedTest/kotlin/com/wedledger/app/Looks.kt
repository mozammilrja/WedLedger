package com.wedledger.app

import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * A picture in a few signs: its exact fingerprint, and how bright each of 10 × 20 fields is. So a drawing can be laid
 * beside the last one that was looked at and accepted, without keeping 1,800 pictures in the project. The accepted ones
 * are in app/src/test/resources/looks.tsv; scripts/draw.sh --full --accept renews them.
 */
internal object Looks {
    private const val ACROSS = 10
    private const val DOWN = 20

    fun of(b: Bitmap): String {
        val line = IntArray(b.width)
        val sum = LongArray(ACROSS * DOWN)
        val count = LongArray(ACROSS * DOWN)
        val sha = MessageDigest.getInstance("SHA-256")
        val bytes = ByteBuffer.allocate(b.width * 4)
        for (y in 0 until b.height) {
            b.getPixels(line, 0, b.width, 0, y, b.width, 1)
            bytes.clear()
            bytes.asIntBuffer().put(line)
            sha.update(bytes.array())
            val row = y * DOWN / b.height * ACROSS
            for (x in line.indices) {
                val p = line[x]
                val field = row + x * ACROSS / b.width
                sum[field] += ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10
                count[field]++
            }
        }
        val fields = String(CharArray(sum.size) { "%x".format(sum[it] / count[it].coerceAtLeast(1) / 16)[0] })
        return sha.digest().joinToString("") { "%02x".format(it) }.take(12) + "\t" + fields
    }

    /** How a picture differs from the accepted one. Null when it is the same dot by dot, or when none was accepted. */
    fun change(accepted: String?, now: String): Change? {
        if (accepted == null || accepted == now) return null
        val (a, b) = listOf(accepted, now).map { it.substringAfter('\t') }
        val d = a.indices.map { kotlin.math.abs(a[it].digitToInt(16) - b[it].digitToInt(16)) }
        return Change(d.count { it > 0 }, d.max())
    }

    /** [fields] of the 200 fields got brighter or darker, the most changed one by [most] of 15 steps. */
    class Change(val fields: Int, val most: Int) {
        /** A word more or less changes no field. A part that moved, vanished or lost its colour does. */
        val visible
            get() = fields > 0

        override fun toString() =
            if (visible) "looks different: $fields of ${ACROSS * DOWN} fields, up to $most of 15 steps"
            else "differs in details"
    }

    /**
     * The accepted pictures by name. Empty on a phone, whose own graphics draw a little differently. Where the edition
     * with an account says something else, looks-edition.tsv has its own.
     */
    val accepted: Map<String, String> by lazy { read("/looks.tsv") + read("/looks-edition.tsv") }

    private fun read(file: String): Map<String, String> =
        Looks::class
            .java
            .getResourceAsStream(file)
            ?.bufferedReader()
            ?.useLines { l ->
                l.filter { "\t" in it }.associate { it.substringBefore('\t') to it.substringAfter('\t') }
            }
            .orEmpty()
}
