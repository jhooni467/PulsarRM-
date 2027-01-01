package com.pulsarrm.nativeplayer.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.tr
import kotlin.math.*

private data class Crop(val zoom: Float = 1f, val rot: Float = 0f, val x: Float = 0f, val y: Float = 0f)

/** La vista previa y el archivo final usan esta misma matriz, así que coinciden. */
private fun matrix(b: Bitmap, w: Float, h: Float, c: Crop): Matrix {
    val a = Math.toRadians(c.rot.toDouble())
    val cs = abs(cos(a)).toFloat()
    val sn = abs(sin(a)).toFloat()
    val s = max((w * cs + h * sn) / b.width, (w * sn + h * cs) / b.height) * c.zoom
    return Matrix().apply {
        postTranslate(-b.width / 2f, -b.height / 2f)
        postScale(s, s)
        postRotate(c.rot)
        postTranslate(w / 2f * (1 + c.x), h / 2f * (1 + c.y))
    }
}

@Composable
fun ImageEditor(source: Bitmap, round: Boolean, aspect: Float, onCancel: () -> Unit, onSave: (Bitmap) -> Unit) {
    var c by remember(source) { mutableStateOf(Crop()) }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    PulsarDialog(
        onDismissRequest = onCancel,
        title = { Text(tr("Ajustar imagen")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Canvas(
                    Modifier.fillMaxWidth().aspectRatio(aspect)
                        .clip(if (round) CircleShape else RoundedCornerShape(20.dp))
                        .pointerInput(source) {
                            detectTransformGestures { _, pan, zoom, turn ->
                                c = Crop(
                                    (c.zoom * zoom).coerceIn(1f, 5f),
                                    (c.rot + turn).coerceIn(-180f, 180f),
                                    (c.x + 2 * pan.x / size.width).coerceIn(-1f, 1f),
                                    (c.y + 2 * pan.y / size.height).coerceIn(-1f, 1f)
                                )
                            }
                        }
                ) { drawIntoCanvas { it.nativeCanvas.drawBitmap(source, matrix(source, size.width, size.height, c), paint) } }
                Control(tr("Zoom"), c.zoom, 1f..5f) { c = c.copy(zoom = it) }
                Control(tr("Rotación"), c.rot, -180f..180f) { c = c.copy(rot = it) }
                Control(tr("Posición X"), c.x, -1f..1f) { c = c.copy(x = it) }
                Control(tr("Posición Y"), c.y, -1f..1f) { c = c.copy(y = it) }
                Row {
                    listOf(tr("Arriba") to 0.5f, tr("Centro") to 0f, tr("Abajo") to -0.5f).forEach { (label, y) ->
                        PulsarTextButton(onClick = { c = c.copy(x = 0f, y = y) }) { Text(label) }
                    }
                }
            }
        },
        confirmButton = {
            PulsarButton(onClick = {
                val w = if (round) 1024 else 1600
                val h = (w / aspect).roundToInt()
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                android.graphics.Canvas(out).drawBitmap(source, matrix(source, w.toFloat(), h.toFloat(), c), paint)
                onSave(out)
            }) { Text(tr("Guardar")) }
        },
        dismissButton = { PulsarTextButton(onClick = onCancel) { Text(tr("Cancelar")) } }
    )
}

@Composable
private fun Control(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text("$label: ${(value * 100).roundToInt() / 100f}", style = MaterialTheme.typography.labelMedium)
    Slider(value, onChange, valueRange = range)
}
