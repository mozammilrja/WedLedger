package com.wedledger.core.camera

import android.content.Context
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.wedledger.core.designsystem.Wl
import com.wedledger.core.reading.Calm
import com.wedledger.core.reading.Edges
import com.wedledger.core.reading.Grey
import com.wedledger.core.reading.PaperFinder
import com.wedledger.core.reading.Quad
import com.wedledger.core.reading.Spot
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The camera for papers. It looks for the sheet in every preview picture and, if wanted, takes the photo by itself once
 * the hand is calm. A photo stays in memory and is handed on; it never lies readable on the disk.
 */
@Stable
class PaperCamera internal constructor(private val context: Context) {
    /** Where the sheet is seen right now, in parts of the upright picture. */
    var edges by mutableStateOf<Edges?>(null)
        internal set

    /** How far the wait for a calm hand has got, 0 to 1. */
    var calm by mutableFloatStateOf(0f)
        internal set

    var dark by mutableStateOf(false)
        internal set

    var busy by mutableStateOf(false)
        internal set

    var auto by mutableStateOf(true)
    var torch by mutableStateOf(false)
    /** The picture and by how much it still has to be turned clockwise. */
    internal var onPhoto: (ByteArray, Int) -> Unit = { _, _ -> }
    internal var onTrouble: () -> Unit = {}
    internal val worker: ExecutorService = Executors.newSingleThreadExecutor()
    private val steady = Calm()
    private var waitUntil = 0L
    internal var shape by mutableFloatStateOf(4f / 3f)
    internal var camera: Camera? = null

    private fun size(s: Size) =
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy(s, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()

    internal val capture =
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(size(Size(3264, 2448)))
            .setJpegQuality(90)
            .build()
    internal val look =
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(size(Size(640, 480)))
            .build()
            .apply { setAnalyzer(worker) { i -> i.use(::see) } }
    val hasTorch
        get() = camera?.cameraInfo?.hasFlashUnit() == true

    private fun see(i: ImageProxy) {
        if (busy) return
        val g = upright(i)
        val e = PaperFinder.find(g)?.takeIf { it.sure >= 45 }
        val now = System.currentTimeMillis()
        val light = g.px.average()
        val done = if (now < waitUntil) 0f else steady.next(e, now)
        ContextCompat.getMainExecutor(context).execute {
            edges = e
            calm = if (auto) done else 0f
            dark = light < 55
            shape = g.h / g.w.toFloat()
            if (auto && done >= 1f && !busy) take()
        }
    }

    /** The brightness of the preview picture, turned the way the phone is held. */
    private fun upright(i: ImageProxy): Grey {
        val p = i.planes[0]
        val k = maxOf(1, maxOf(i.width, i.height) / 320)
        val w = i.width / k
        val h = i.height / k
        val b = p.buffer
        val src =
            IntArray(w * h) { n -> b.get((n / w) * k * p.rowStride + (n % w) * k * p.pixelStride).toInt() and 0xFF }
        return when (i.imageInfo.rotationDegrees) {
            90 ->
                Grey(
                    h,
                    w,
                    IntArray(w * h) { n ->
                        val x = n % h
                        val y = n / h
                        src[(h - 1 - x) * w + y]
                    },
                )
            180 -> Grey(w, h, src.reversedArray())
            270 ->
                Grey(
                    h,
                    w,
                    IntArray(w * h) { n ->
                        val x = n % h
                        val y = n / h
                        src[x * w + (w - 1 - y)]
                    },
                )
            else -> Grey(w, h, src)
        }
    }

    fun take() {
        if (busy) return
        busy = true
        steady.reset()
        capture.flashMode = ImageCapture.FLASH_MODE_OFF
        capture.takePicture(
            worker,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val r = runCatching {
                        image.use {
                            val b = it.planes[0].buffer
                            val a = ByteArray(b.remaining())
                            b.get(a)
                            val known = runCatching { ExifInterface(a.inputStream()).rotationDegrees }.getOrDefault(0)
                            a to Math.floorMod(it.imageInfo.rotationDegrees - known, 360)
                        }
                    }
                    ContextCompat.getMainExecutor(context).execute {
                        busy = false
                        waitUntil = System.currentTimeMillis() + 2_500
                        r.onSuccess { (a, turn) -> onPhoto(a, turn) }.onFailure { onTrouble() }
                    }
                }

                override fun onError(e: ImageCaptureException) {
                    ContextCompat.getMainExecutor(context).execute {
                        busy = false
                        waitUntil = System.currentTimeMillis() + 2_500
                        onTrouble()
                    }
                }
            },
        )
    }
}

@Composable
fun rememberPaperCamera(onTrouble: () -> Unit = {}, onPhoto: (ByteArray, Int) -> Unit): PaperCamera {
    val c = LocalContext.current
    val k = remember { PaperCamera(c.applicationContext) }
    k.onPhoto = onPhoto
    k.onTrouble = onTrouble
    DisposableEffect(k) { onDispose { k.worker.shutdown() } }
    return k
}

/** The live picture with a line around the sheet. The line turns green while the camera waits for a calm hand. */
@Composable
fun PaperView(k: PaperCamera, modifier: Modifier = Modifier) =
    CameraGate(modifier) {
        Box(modifier) {
            CameraView(Modifier.fillMaxSize(), remember(k) { listOf(k.look, k.capture) }) { k.camera = it }
            LaunchedEffect(k.torch, k.camera) { runCatching { k.camera?.cameraControl?.enableTorch(k.torch) } }
            val good = Wl.color.good
            val plain = androidx.compose.ui.graphics.Color.White
            val q = k.edges?.quad
            Canvas(Modifier.fillMaxSize()) {
                if (q != null)
                    drawPath(
                        outline(q, size.width, size.height, k.shape),
                        if (k.calm > 0f) good else plain,
                        style = Stroke(3.dp.toPx(), join = StrokeJoin.Round),
                    )
            }
        }
    }

/** The preview fills the view and is cut off at two sides; the line has to be moved the same way. */
private fun outline(q: Quad, w: Float, h: Float, shape: Float): Path {
    val iw = maxOf(w, h / shape)
    val ih = iw * shape
    val dx = (w - iw) / 2
    val dy = (h - ih) / 2
    fun at(s: Spot) = Offset(dx + s.x * iw, dy + s.y * ih)
    return Path().apply {
        q.corners.forEachIndexed { i, s -> at(s).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        close()
    }
}
