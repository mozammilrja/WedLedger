package com.wedledger.core.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.ui.LocalActions
import com.wedledger.core.ui.t
import java.util.concurrent.Executors

@Composable
fun hasCamera(): Boolean =
    LocalContext.current.let { it.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

/**
 * Shows [content] when the camera may be used, and otherwise says what it is for, with a way to allow it and the
 * reminder that everything also works by hand.
 */
@Composable
fun CameraGate(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = LocalContext.current
    val a = LocalActions.current
    var given by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var refused by remember { mutableStateOf(false) }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            given = it
            refused = !it
        }
    if (given) content()
    else
        Column(
            modifier.clip(Radius.card).background(Wl.color.low).padding(24.dp),
            Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Icon(Sym.PhotoCamera, 32.dp, Wl.color.soft)
            Txt(
                t(if (refused) R.string.camera_refused else R.string.camera_needed),
                Wl.type.body,
                Wl.color.soft,
                align = TextAlign.Center,
            )
            SmallButton(
                t(if (refused) R.string.open_app_settings else R.string.allow_camera_access),
                { if (refused) a.appSettings() else ask.launch(Manifest.permission.CAMERA) },
                kind = Kind.PRIMARY,
            )
        }
}

/** The picture of the back camera, with [cases] for whatever else is wanted from it. */
@Composable
fun CameraView(modifier: Modifier = Modifier, cases: List<UseCase>, onCamera: (Camera) -> Unit = {}) {
    val c = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var failed by remember { mutableStateOf(false) }
    val view = remember {
        PreviewView(c).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner, cases) {
        val f = ProcessCameraProvider.getInstance(c)
        f.addListener(
            {
                runCatching {
                        val p = f.get()
                        p.unbindAll()
                        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                        onCamera(
                            p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, *cases.toTypedArray())
                        )
                    }
                    .onFailure { failed = true }
            },
            ContextCompat.getMainExecutor(c),
        )
        onDispose { if (f.isDone) runCatching { f.get().unbindAll() } }
    }
    Box(modifier.clip(Radius.card).background(Color.Black), Alignment.Center) {
        if (failed)
            Txt(
                t(R.string.camera_unavailable),
                Wl.type.body,
                Color.White,
                Modifier.padding(24.dp),
                align = TextAlign.Center,
            )
        else AndroidView({ view }, Modifier.fillMaxSize())
    }
}

/** Reads QR codes from the camera. Each code is reported once until another one comes into view. */
@Composable
fun CodeScanner(modifier: Modifier = Modifier, onText: (String) -> Unit) =
    CameraGate(modifier) {
        val say by rememberUpdatedState(onText)
        val c = LocalContext.current
        val worker = remember { Executors.newSingleThreadExecutor() }
        DisposableEffect(Unit) { onDispose { worker.shutdown() } }
        val look = remember {
            var last = ""
            ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().apply {
                setAnalyzer(worker) { image: ImageProxy ->
                    image.use { i ->
                        val p = i.planes[0]
                        val b = ByteArray(p.buffer.remaining()).also { p.buffer.get(it) }
                        Qr.decode(b, p.rowStride, i.width, i.height)
                            ?.takeIf { it != last }
                            ?.let { t ->
                                last = t
                                ContextCompat.getMainExecutor(c).execute { say(t) }
                            }
                    }
                }
            }
        }
        CameraView(modifier, remember { listOf(look) })
    }
