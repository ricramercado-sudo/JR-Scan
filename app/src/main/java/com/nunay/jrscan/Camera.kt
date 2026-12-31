package com.nunay.jrscan

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.nunay.jrscan.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/* Cámara en modo lote: cada foto entra entera a la bandeja. Toca para enfocar, pellizca para acercar. */
@Composable
fun CameraScreen(pages: List<File>, onPhoto: (File) -> Unit, close: () -> Unit) {
    val c = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    var flash by remember { mutableStateOf(ImageCapture.FLASH_MODE_OFF) }
    var taking by remember { mutableStateOf(false) }
    val camara = remember {
        LifecycleCameraController(c).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE) }
    }
    DisposableEffect(owner) {
        camara.bindToLifecycle(owner)
        onDispose { camara.unbind() }
    }
    val last = pages.lastOrNull()
    val thumb by produceState<Bitmap?>(null, last) {
        value = last?.let { withContext(Dispatchers.IO) { runCatching { load(it, 200) }.getOrNull() } }
    }
    fun fail() {
        taking = false
        Toast.makeText(c, "No se pudo tomar la foto", Toast.LENGTH_SHORT).show()
    }
    fun shoot() {
        taking = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val tmp = File(c.cacheDir, "foto-" + UUID.randomUUID() + ".jpg")
        try {
            camara.imageCaptureFlashMode = flash
            camara.takePicture(
                ImageCapture.OutputFileOptions.Builder(tmp).build(),
                ContextCompat.getMainExecutor(c),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        val page = addPhoto(c, tmp)
                        if (page != null) { onPhoto(page); taking = false } else fail()
                    }
                    override fun onError(exception: ImageCaptureException) { tmp.delete(); fail() }
                }
            )
        } catch (_: Exception) { fail() }
    }
    BackHandler { close() }

    val white = ButtonDefaults.textButtonColors(contentColor = Color.White)
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(close, colors = white) { Text("✕") }
            Spacer(Modifier.weight(1f))
            TextButton({
                flash = when (flash) {
                    ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                    ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                    else -> ImageCapture.FLASH_MODE_OFF
                }
            }, colors = white) {
                Text("⚡ Flash: " + when (flash) {
                    ImageCapture.FLASH_MODE_AUTO -> "Auto"
                    ImageCapture.FLASH_MODE_ON -> "Sí"
                    else -> "No"
                })
            }
        }
        AndroidView(
            factory = { ctx -> PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER; controller = camara } },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).height(76.dp)) {
            Box(
                Modifier.align(Alignment.CenterStart).size(56.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.DarkGray).clickable(enabled = pages.isNotEmpty()) { close() },
                Alignment.Center
            ) {
                thumb?.let { Image(it.asImageBitmap(), "Última foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Text("${pages.size}", Modifier.background(Purple, CircleShape).padding(horizontal = 8.dp), color = Color.White)
            }
            Box(
                Modifier.align(Alignment.Center).size(76.dp).border(4.dp, Accent, CircleShape).padding(9.dp)
                    .clip(CircleShape).background(if (taking) Color.Gray else Color.White)
                    .clickable(enabled = !taking) { shoot() }
            )
            Button(close, Modifier.align(Alignment.CenterEnd), enabled = pages.isNotEmpty()) { Text("Listo") }
        }
    }
}
