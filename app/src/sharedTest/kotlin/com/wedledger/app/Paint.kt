package com.wedledger.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.wedledger.core.testing.Sample
import java.io.ByteArrayOutputStream

/** A made-up paper as a picture, with the phone's own letters. */
fun painted(s: Sample, k: Float = 1.2f): ByteArray {
    val b = Bitmap.createBitmap((1_000 * k).toInt(), (s.height * k).toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    c.drawColor(Color.WHITE)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    for (x in s.prints) {
        p.textSize = x.size * k
        p.isFakeBoldText = x.bold
        p.textAlign = if (x.end) Paint.Align.RIGHT else Paint.Align.LEFT
        c.drawText(x.text, x.x * k, (x.y + x.size) * k, p)
    }
    return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}
