package com.wedledger.core.scan

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.wedledger.core.reading.PageText
import com.wedledger.core.reading.Word
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Which letters are looked for. The Devanagari model reads Latin letters as well, but the Latin one is better at them.
 */
enum class Letters {
    BOTH,
    LATIN,
    DEVANAGARI,
}

/**
 * Text recognition on the phone itself, with ML Kit's two models that are part of the app. No picture leaves the phone,
 * and it works without a network.
 */
@Singleton
open class TextReader @Inject constructor() {
    private val latin: TextRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val devanagari: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    suspend fun read(b: Bitmap, letters: Letters = Letters.BOTH): PageText {
        val image = InputImage.fromBitmap(b, 0)
        val a = if (letters != Letters.DEVANAGARI) words(latin.process(image).await(), b) else emptyList()
        val d = if (letters != Letters.LATIN) words(devanagari.process(image).await(), b) else emptyList()
        return PageText(
            if (letters == Letters.LATIN) a else if (letters == Letters.DEVANAGARI) d else merge(a, d),
            (b.height * 1000L / b.width).toInt(),
        )
    }

    class Turned(
        val text: PageText,
        /** By how much the picture has to be turned clockwise so its lines run from left to right. */
        val turn: Int,
    )

    /** Also notices when the page lies on its side or upside down. */
    open suspend fun readTurned(b: Bitmap): Turned {
        val image = InputImage.fromBitmap(b, 0)
        val a = latin.process(image).await()
        val d = devanagari.process(image).await()
        val angles =
            (a.textBlocks + d.textBlocks).flatMap { it.lines }.filter { it.text.length >= 3 }.map { it.angle }.sorted()
        val mid = if (angles.isEmpty()) 0f else angles[angles.size / 2]
        val quarter = Math.floorMod(Math.round(mid / 90f), 4)
        return Turned(
            PageText(merge(words(a, b), words(d, b)), (b.height * 1000L / b.width).toInt()),
            if (angles.size < 2) 0 else (4 - quarter) % 4 * 90,
        )
    }

    private fun words(t: Text, b: Bitmap): List<Word> =
        t.textBlocks
            .flatMap { it.lines }
            .flatMap { it.elements }
            .mapNotNull { e ->
                val r = e.boundingBox ?: return@mapNotNull null
                if (r.width() <= 0 || r.height() <= 0) null
                else
                    Word(
                        e.text,
                        (r.left * 10_000L / b.width).toInt(),
                        (r.top * 10_000L / b.height).toInt(),
                        (r.width() * 10_000L / b.width).toInt(),
                        (r.height() * 10_000L / b.height).toInt(),
                        e.confidence.let { c -> if (c <= 0f) -1 else (c * 100).toInt() },
                    )
            }

    companion object {
        private fun isHindi(t: String) = t.any { it in 'ऀ'..'ॿ' }

        private fun share(a: Word, b: Word): Double {
            val w = minOf(a.right, b.right) - maxOf(a.x, b.x)
            val h = minOf(a.bottom, b.bottom) - maxOf(a.y, b.y)
            return if (w <= 0 || h <= 0) 0.0 else w.toDouble() * h / minOf(a.w.toDouble() * a.h, b.w.toDouble() * b.h)
        }

        /**
         * Hindi words come from the Devanagari model, everything else from the Latin one, wherever both have read the
         * same place.
         */
        fun merge(latin: List<Word>, devanagari: List<Word>): List<Word> {
            val hindi = devanagari.filter { isHindi(it.t) }
            val rest = latin.filter { l -> hindi.none { share(l, it) > 0.4 } }
            return hindi +
                rest +
                devanagari.filter { d ->
                    !isHindi(d.t) && rest.none { share(it, d) > 0.3 } && hindi.none { it !== d && share(it, d) > 0.3 }
                }
        }
    }
}

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
    addOnCanceledListener { c.cancel() }
}
