package com.wedledger.core.camera

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** QR codes, made and read on this phone. */
object Qr {
    /**
     * The dark modules of the code, row by row, without the white border. Only text beyond Latin letters says it is
     * UTF-8, because some older readers stumble over that mark.
     */
    fun encode(text: String): Array<BooleanArray> {
        val m =
            Encoder.encode(
                    text,
                    ErrorCorrectionLevel.M,
                    if (text.any { it.code > 0xFF }) mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
                    else emptyMap<EncodeHintType, Any>(),
                )
                .matrix
        return Array(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y).toInt() == 1 } }
    }

    fun decode(argb: IntArray, width: Int, height: Int): String? = read(RGBLuminanceSource(width, height, argb))

    /** From the brightness plane of a camera frame. */
    fun decode(y: ByteArray, rowStride: Int, width: Int, height: Int): String? =
        read(PlanarYUVLuminanceSource(y, rowStride, height, 0, 0, width, height, false))

    private fun read(s: LuminanceSource): String? =
        try {
            QRCodeReader()
                .decode(
                    BinaryBitmap(HybridBinarizer(s)),
                    mapOf(
                        DecodeHintType.TRY_HARDER to true,
                        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    ),
                )
                .text
        } catch (e: com.google.zxing.ReaderException) {
            null
        }
}
