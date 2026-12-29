package com.wedledger.core.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.wedledger.core.reading.Filter
import com.wedledger.core.reading.Grey
import com.wedledger.core.reading.Ink
import com.wedledger.core.reading.Quad

/** What is done with a photo before it is read. The original is never changed; every step makes a new picture. */
object Pictures {
    fun grey(b: Bitmap, most: Int = 900): Grey {
        val k = maxOf(1f, maxOf(b.width, b.height) / most.toFloat())
        val s =
            if (k > 1)
                Bitmap.createScaledBitmap(
                    b,
                    (b.width / k).toInt().coerceAtLeast(1),
                    (b.height / k).toInt().coerceAtLeast(1),
                    true,
                )
            else b
        val px = IntArray(s.width * s.height)
        s.getPixels(px, 0, s.width, 0, 0, s.width, s.height)
        for (i in px.indices) px[i] = Ink.light(px[i])
        return Grey(s.width, s.height, px).also { if (s !== b) s.recycle() }
    }

    /** Lifts the sheet out of the photo and lays it flat. */
    fun flatten(b: Bitmap, q: Quad, most: Int = 2_600): Bitmap {
        if (q == Quad.FULL || !q.isSound) return b
        val (w0, h0) = q.size(b.width, b.height)
        val k = minOf(1f, most / maxOf(w0, h0).toFloat())
        val w = (w0 * k).toInt().coerceAtLeast(16)
        val h = (h0 * k).toInt().coerceAtLeast(16)
        val from = q.corners.flatMap { listOf(it.x * b.width, it.y * b.height) }.toFloatArray()
        val to = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
        val m = Matrix()
        if (!m.setPolyToPoly(from, 0, to, 0, 4)) return b
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            Canvas(it).run {
                drawColor(Color.WHITE)
                drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            }
        }
    }

    fun turn(b: Bitmap, degrees: Int): Bitmap =
        if (degrees % 360 == 0) b
        else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

    /** Shadows out, print stronger. Works in strips, so a large photo needs only a few rows of extra memory. */
    fun filter(b: Bitmap, f: Filter): Bitmap {
        if (f == Filter.PLAIN) return b
        val ink = Ink(b.width, b.height)
        val row = IntArray(b.width)
        for (y in 0 until b.height step 2) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            ink.measure(y, row)
        }
        ink.measured()
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        for (y in 0 until b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            ink.apply(y, row, f)
            out.setPixels(row, 0, b.width, 0, y, b.width, 1)
        }
        return out
    }

    /** Small print is read better when its letters are at least some twenty pixels high. */
    fun enlarge(b: Bitmap, least: Int = 1_400): Bitmap {
        val k = least / minOf(b.width, b.height).toFloat()
        return if (k <= 1.15f || maxOf(b.width, b.height) * k > 4_000) b
        else Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
    }
}
