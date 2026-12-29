package com.wedledger.core.camera

import org.junit.Assert.*
import org.junit.Test

class QrTest {
    private fun picture(m: Array<BooleanArray>, k: Int, border: Int = 4): Triple<IntArray, Int, Int> {
        val n = (m.size + 2 * border) * k
        return Triple(
            IntArray(n * n) { i ->
                val x = i % n / k - border
                val y = i / n / k - border
                if (y in m.indices && x in m.indices && m[y][x]) 0xFF000000.toInt() else -1
            },
            n,
            n,
        )
    }

    @Test
    fun `what is written can be read back`() {
        for (t in
            listOf(
                "WL1:3f2b8c1e-aaaa-4bbb-8ccc-1234567890ab:0a1b2c3d4e",
                "upi://pay?pa=a@b&am=1.00",
                "नमस्ते",
                "x".repeat(300),
            )) {
            val (p, w, h) = picture(Qr.encode(t), 4)
            assertEquals(t, Qr.decode(p, w, h))
            val y = ByteArray(w * h) { if (p[it] == -1) 127.toByte() else 0 }
            assertEquals(t, Qr.decode(y, w, w, h))
        }
    }

    @Test
    fun `a picture without a code gives nothing`() =
        assertNull(Qr.decode(IntArray(90_000) { if (it % 7 == 0) -1 else 0xFF000000.toInt() }, 300, 300))
}
