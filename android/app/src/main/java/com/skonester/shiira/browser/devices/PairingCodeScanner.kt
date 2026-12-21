package com.skonester.shiira.browser.devices

import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen camera scanner for pairing codes. CameraX gives continuous autofocus,
 * tap-to-focus and pinch-zoom; BoofCV ([PairingQrReader]) decodes on every CPU type.
 * Calls [onCode] once with the first Shiira pairing link it sees.
 */
@Composable
fun PairingCodeScanner(onCode: (String) -> Unit, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        var torchOn by remember { mutableStateOf(false) }
        var hint by remember { mutableStateOf("Point the camera at the pairing code on your computer") }
        val done = remember { AtomicBoolean(false) }
        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
        val controller = remember {
            LifecycleCameraController(context).apply {
                cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                setEnabledUseCases(LifecycleCameraController.IMAGE_ANALYSIS)
                // The default analysis size (640x480) is too small for a code across the room.
                imageAnalysisResolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1920, 1080),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                        )
                    )
                    .build()
            }
        }

        DisposableEffect(lifecycleOwner) {
            val reader = PairingQrReader()
            val mainExecutor = ContextCompat.getMainExecutor(context)
            controller.setImageAnalysisAnalyzer(analysisExecutor) { image ->
                try {
                    if (done.get()) return@setImageAnalysisAnalyzer
                    val plane = image.planes[0]
                    val texts = runCatching {
                        reader.read(plane.buffer, image.width, image.height, plane.rowStride)
                    }.getOrDefault(emptyList())
                    val link = texts.firstOrNull { ShiiraDevices.isPairingLink(it) }
                    if (link != null && done.compareAndSet(false, true)) {
                        mainExecutor.execute { onCode(link) }
                    } else if (texts.isNotEmpty()) {
                        mainExecutor.execute { hint = "That QR code isn't a Shiira pairing code" }
                    }
                } finally {
                    image.close()
                }
            }
            controller.bindToLifecycle(lifecycleOwner)
            onDispose {
                controller.clearImageAnalysisAnalyzer()
                controller.unbind()
                analysisExecutor.shutdown()
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black).testTag("devices_scanner")) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        this.controller = controller
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            // Aiming frame
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(260.dp)
                    .border(3.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
            )
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("devices_scanner_close")) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close scanner", tint = Color.White)
                }
                IconButton(onClick = {
                    torchOn = !torchOn
                    controller.enableTorch(torchOn)
                }) {
                    Icon(
                        if (torchOn) Icons.Outlined.FlashlightOff else Icons.Outlined.FlashlightOn,
                        contentDescription = if (torchOn) "Turn off flashlight" else "Turn on flashlight",
                        tint = Color.White,
                    )
                }
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(24.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(hint, color = Color.White, textAlign = TextAlign.Center)
                Text(
                    "Tap to focus. Pinch to zoom.",
                    color = Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
