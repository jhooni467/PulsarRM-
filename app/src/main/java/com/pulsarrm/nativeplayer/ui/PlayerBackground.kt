package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerBackgroundKind
import com.pulsarrm.nativeplayer.PlayerBackgroundStore
import com.pulsarrm.nativeplayer.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------------------------
// Fondo del reproductor grande
// ---------------------------------------------------------------------------------------------------------------

/**
 * Fondo de los reproductores Native y Original: el elegido por la persona (imagen o vídeo) o, si no hay ninguno o
 * no se puede abrir, la portada difuminada de siempre.
 */
@Composable
fun PlayerBackdrop(vm: PlayerViewModel, track: MusicTrack?, modifier: Modifier = Modifier) {
    val active = vm.activePlayerBackground
    if (active == null) {
        ArtworkBackdrop(track, modifier)
        return
    }
    val (kind, uri) = active
    CustomPlayerBackground(
        kind = kind,
        uri = uri,
        opacity = vm.playerBackgroundOpacity / 100f,
        // Reproductor principal: el vídeo solo se mueve con música sonando y con animaciones y efectos activados.
        // Con la app en segundo plano LoopingVideo lo pausa al instante (ahorro de recursos). Lo contrario ocurre en
        // la vista previa de Ajustes, que no depende de la música (ver PlayerBackgroundPreview).
        playVideo = vm.isPlaying && vm.animationPreference != AnimationPreference.OFF && LocalVisualEffects.current,
        onFailure = { vm.reportPlayerBackgroundFailure(uri) },
        // El desenfoque solo afecta a esta capa de fondo; se omite si los efectos visuales están desactivados.
        blurRadiusDp = if (vm.playerBackgroundBlurEnabled && LocalVisualEffects.current) {
            PlayerBackgroundStore.blurRadiusDp(vm.playerBackgroundBlurLevel)
        } else 0f,
        modifier = modifier
    )
}

/**
 * Capa de fondo: el medio se pinta con la opacidad indicada sobre el color de fondo del tema (modo Cover: llena todo
 * el área y recorta lo que sobre). Encima va un degradado muy suave en la mitad inferior para que los controles se
 * lean sobre cualquier imagen; no depende de la opacidad elegida.
 */
@Composable
internal fun CustomPlayerBackground(
    kind: PlayerBackgroundKind,
    uri: Uri,
    opacity: Float,
    playVideo: Boolean,
    onFailure: () -> Unit,
    modifier: Modifier = Modifier,
    releaseVideoInBackground: Boolean = false,
    blurRadiusDp: Float = 0f
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize().background(scheme.background)) {
        // Solo el medio se desenfoca: el color del tema de debajo y el degradado de legibilidad de encima no.
        Box(Modifier.fillMaxSize().backdropBlur(blurRadiusDp)) {
            when (kind) {
                PlayerBackgroundKind.IMAGE -> BackgroundImage(uri, opacity, onFailure)
                PlayerBackgroundKind.VIDEO -> LoopingVideo(
                    uri = uri,
                    sourceKey = uri.toString(),
                    playing = playVideo,
                    modifier = Modifier.fillMaxSize(),
                    alpha = opacity,
                    releaseInBackground = releaseVideoInBackground,
                    onError = onFailure
                )
                PlayerBackgroundKind.NONE -> Unit
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to scheme.background.copy(alpha = 0f),
                    0.45f to scheme.background.copy(alpha = 0f),
                    1f to scheme.background.copy(alpha = 0.5f)
                )
            )
        )
    }
}

/**
 * Desenfoque del medio de fondo, compatible con todas las versiones de Android admitidas:
 * - Android 12+ (API 31): desenfoque real de la GPU (RenderEffect) con los bordes extendidos, sin velos transparentes.
 * - Android 7–11: el efecto de la GPU no existe, así que el medio se dibuja en una capa fuera de pantalla más
 *   pequeña (1/factor del tamaño) y se amplía con filtrado suave: un desenfoque barato y sin dependencias extra,
 *   válido para imagen y vídeo, que además reduce el trabajo del dibujado.
 * Un radio de ~0 no añade ninguna capa.
 */
private fun Modifier.backdropBlur(radiusDp: Float): Modifier =
    when {
        radiusDp < 0.5f -> this
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> blur(radiusDp.dp, BlurredEdgeTreatment.Rectangle)
        else -> softBlur(1f + radiusDp / 3f)
    }

private fun Modifier.softBlur(factor: Float): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    if (width == Constraints.Infinity || height == Constraints.Infinity || width == 0 || height == 0) {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    } else {
        val smallWidth = ceil(width / factor).toInt().coerceAtLeast(1)
        val smallHeight = ceil(height / factor).toInt().coerceAtLeast(1)
        val placeable = measurable.measure(Constraints.fixed(smallWidth, smallHeight))
        layout(width, height) {
            placeable.placeWithLayer((width - smallWidth) / 2, (height - smallHeight) / 2) {
                scaleX = width.toFloat() / smallWidth
                scaleY = height.toFloat() / smallHeight
                compositingStrategy = CompositingStrategy.Offscreen
            }
        }
    }
}

/** Imagen ya decodificada. Sin equals propio: dos cargas distintas son siempre capas distintas. */
private class LoadedBackdrop(val bitmap: ImageBitmap)

/**
 * Imagen de fondo con cambio suave.
 *
 * - [base] es la imagen visible y nunca se vacía al cambiar la URI: mientras la nueva se decodifica (en un hilo de
 *   segundo plano y cancelando la carga anterior si llega otra URI) se sigue viendo la anterior.
 * - Cuando la nueva está lista entra como [incoming] y se funde ENCIMA de la base, que permanece opaca hasta el
 *   final; así no hay un hueco intermedio en el que asome el fondo del tema. Al terminar, [incoming] pasa a ser
 *   la base.
 * - La opacidad elegida se aplica al grupo completo (capa fuera de pantalla), no a cada imagen por separado: el
 *   resultado final del fundido es idéntico al de una imagen sola y no hay salto cuando se retira la base.
 * - La primera imagen entra con un fundido desde el fondo del tema (sin «pop»).
 * - Si la nueva imagen no se puede decodificar no se toca [base]; se avisa con [onFailure].
 */
@Composable
private fun BackgroundImage(uri: Uri, opacity: Float, onFailure: () -> Unit) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    val reportFailure by rememberUpdatedState(onFailure)
    val preference = LocalAnimationPreference.current
    var base by remember { mutableStateOf<LoadedBackdrop?>(null) }
    var incoming by remember { mutableStateOf<LoadedBackdrop?>(null) }
    val fade = remember { Animatable(1f) }

    LaunchedEffect(uri) {
        val decoded = withContext(Dispatchers.IO) {
            decodeBackgroundBitmap(context, uri, minOf(metrics.widthPixels, metrics.heightPixels), maxOf(metrics.widthPixels, metrics.heightPixels))
        }
        if (decoded == null) {
            // Un fundido anterior que quedó a medias se completa: la imagen válida no puede quedarse semitransparente.
            incoming?.let {
                base = it
                incoming = null
            }
            reportFailure()
            return@LaunchedEffect
        }
        val next = LoadedBackdrop(decoded.asImageBitmap())
        // Si otro fundido seguía a medias, su imagen pasa a ser la base para que el cambio no dé un salto brusco.
        incoming?.let { base = it }
        incoming = next
        fade.snapTo(0f)
        val durationMs = when (preference) {
            AnimationPreference.OFF -> 0
            AnimationPreference.REDUCED -> 180
            AnimationPreference.FULL -> 460
        }
        if (durationMs > 0) fade.animateTo(1f, tween(durationMs)) else fade.snapTo(1f)
        base = next
        incoming = null
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = opacity
                compositingStrategy = CompositingStrategy.Offscreen
            }
    ) {
        base?.let { BackdropLayer(it.bitmap, Modifier) }
        incoming?.let { BackdropLayer(it.bitmap, Modifier.graphicsLayer { alpha = fade.value }) }
    }
}

@Composable
private fun BackdropLayer(bitmap: ImageBitmap, modifier: Modifier) {
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = Alignment.Center,
        modifier = modifier.fillMaxSize()
    )
}

/**
 * Comprueba, sin decodificar los píxeles, que el archivo se puede abrir como imagen. Se usa antes de aplicar una
 * imagen nueva para no sustituir un fondo que funciona por uno que no se puede mostrar.
 */
private fun isReadableImage(context: Context, uri: Uri): Boolean =
    try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val opened = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
        opened && bounds.outWidth > 0 && bounds.outHeight > 0
    } catch (error: Throwable) {
        false
    }

private const val MAX_BACKGROUND_PIXELS = 8_000_000L

/**
 * Decodifica la imagen reducida al tamaño necesario para llenar la pantalla (Cover) y respeta la orientación EXIF.
 * Devuelve null si el archivo no existe, no se puede leer o no es una imagen.
 */
private fun decodeBackgroundBitmap(context: Context, uri: Uri, targetShort: Int, targetLong: Int): Bitmap? {
    val resolver = context.contentResolver
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // Con inJustDecodeBounds decodeStream devuelve siempre null: solo importa que el archivo se haya podido abrir.
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        // Orientaciones 5 a 8 (transpose, rotate 90, transverse, rotate 270) intercambian ancho y alto.
        val swapped = orientation in 5..8
        val srcW = if (swapped) bounds.outHeight else bounds.outWidth
        val srcH = if (swapped) bounds.outWidth else bounds.outHeight

        // Escala mínima que cubre la pantalla; se reduce con potencias de 2 sin quedarse por debajo.
        val scaleNeeded = max(targetShort.toFloat() / srcW, targetLong.toFloat() / srcH)
        var sample = 1
        while (scaleNeeded <= 1f / (sample * 2)) sample *= 2
        while ((srcW.toLong() / sample) * (srcH.toLong() / sample) > MAX_BACKGROUND_PIXELS) sample *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        applyExifOrientation(bitmap, orientation)
    } catch (error: Throwable) {
        null
    }
}

private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(-90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(-90f)
        else -> return bitmap
    }
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (rotated !== bitmap) bitmap.recycle()
    return rotated
}

// ---------------------------------------------------------------------------------------------------------------
// Ajustes → Reproductor → Fondo del reproductor
// ---------------------------------------------------------------------------------------------------------------

/** Tarjeta única de personalización del fondo. Todo se guarda al instante; no hay botón de guardar. */
@Composable
internal fun PlayerBackgroundCard(vm: PlayerViewModel) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    // Número de la última elección: una comprobación de imagen que llega tarde nunca pisa una elección más reciente.
    var pickGeneration by remember { mutableIntStateOf(0) }
    // OpenDocument es el selector nativo de Android y concede permiso de lectura persistente.
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val generation = pickGeneration + 1
            pickGeneration = generation
            scope.launch {
                // Se comprueba ANTES de aplicar: si la imagen no se puede abrir, el fondo actual (y su permiso de
                // lectura) se queda como estaba. La persistencia y los permisos los sigue gestionando el ViewModel.
                val readable = withContext(Dispatchers.IO) { isReadableImage(context, uri) }
                if (generation != pickGeneration) return@launch
                if (readable) {
                    vm.selectPlayerBackground(PlayerBackgroundKind.IMAGE, uri) { message = it }
                } else {
                    message = tr("No se pudo abrir esa imagen. Se conserva el fondo actual.")
                }
            }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickGeneration += 1
            vm.selectPlayerBackground(PlayerBackgroundKind.VIDEO, uri) { message = it }
        }
    }
    val kind = vm.playerBackgroundKind
    val hasBackground = kind != PlayerBackgroundKind.NONE
    val opacity = vm.playerBackgroundOpacity

    SettingsCard(
        tr("Fondo del reproductor"),
        tr("Usa una imagen o un vídeo de tu teléfono como fondo del reproductor.")
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PlayerBackgroundPreview(vm)
        }
        when {
            vm.playerBackgroundUnavailable -> Text(
                tr("No se puede abrir «{0}»: se movió, se borró o ya no hay permiso. Mientras tanto se usa el fondo predeterminado. Elige otro archivo o elimina este fondo.", vm.playerBackgroundName ?: tr("el archivo")),
                color = scheme.error,
                style = MaterialTheme.typography.bodySmall
            )
            hasBackground -> Text(
                tr("{0}: {1}", kind.label, vm.playerBackgroundName ?: tr("archivo seleccionado")),
                color = scheme.onBackground,
                fontWeight = FontWeight.SemiBold
            )
            else -> Text(
                tr("Fondo predeterminado: portada difuminada de la canción."),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Opacidad"), color = scheme.onBackground, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("$opacity %", color = scheme.primary, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = opacity / 100f,
            onValueChange = { vm.changePlayerBackgroundOpacity((it * 100f).roundToInt()) },
            valueRange = 0f..1f,
            enabled = hasBackground,
            colors = SliderDefaults.colors(
                thumbColor = scheme.primary,
                activeTrackColor = scheme.primary,
                inactiveTrackColor = scheme.onBackground.copy(alpha = 0.14f)
            )
        )
        // Desenfoque (Blur): solo la capa de fondo; textos, controles y portada siguen nítidos.
        val blurEnabled = vm.playerBackgroundBlurEnabled
        val blurLevel = vm.playerBackgroundBlurLevel
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Desenfoque (Blur)"), color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
                Text(
                    tr("Difumina solo el fondo. No se aplica si los efectos visuales están desactivados."),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(
                checked = blurEnabled,
                onCheckedChange = vm::changePlayerBackgroundBlurEnabled,
                enabled = hasBackground
            )
        }
        if (blurEnabled) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Intensidad"), color = scheme.onBackground, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("$blurLevel %", color = scheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = blurLevel / 100f,
                onValueChange = { vm.changePlayerBackgroundBlurLevel((it * 100f).roundToInt()) },
                valueRange = 0f..1f,
                enabled = hasBackground,
                colors = SliderDefaults.colors(
                    thumbColor = scheme.primary,
                    activeTrackColor = scheme.primary,
                    inactiveTrackColor = scheme.onBackground.copy(alpha = 0.14f)
                )
            )
        }
        ChoiceRow(tr("Ajuste"), listOf("cover" to tr("Cover")), "cover") { }
        Text(
            tr("Cover llena toda la pantalla y recorta los bordes que sobren, sin deformar el medio."),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { imagePicker.launch(PlayerBackgroundStore.IMAGE_MIME_TYPES) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(if (kind == PlayerBackgroundKind.IMAGE) tr("Cambiar imagen") else tr("Elegir imagen"), maxLines = 1)
            }
            Button(
                onClick = { videoPicker.launch(PlayerBackgroundStore.VIDEO_MIME_TYPES) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(if (kind == PlayerBackgroundKind.VIDEO) tr("Cambiar vídeo") else tr("Elegir vídeo"), maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { vm.removePlayerBackground(); message = tr("Fondo eliminado.") }, enabled = hasBackground) {
                Text(tr("Eliminar fondo"))
            }
            TextButton(
                onClick = { vm.restorePlayerBackgroundDefaults(); message = tr("Se restauró el fondo predeterminado.") },
                enabled = hasBackground || opacity != PlayerBackgroundStore.DEFAULT_OPACITY ||
                    blurEnabled || blurLevel != PlayerBackgroundStore.DEFAULT_BLUR_LEVEL
            ) { Text(tr("Restaurar predeterminado")) }
        }
        message?.let { Text(it, color = scheme.primary, style = MaterialTheme.typography.bodySmall) }
        Text(
            tr("Los vídeos siempre van en bucle y sin sonido. En el reproductor solo se mueven con música sonando y la app ") +
                tr("visible; esta vista previa se mueve aunque no suene nada. Si la canción tiene Canvas propio, el Canvas tiene prioridad."),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** Maqueta del reproductor con el fondo real y la opacidad actual: se actualiza mientras se mueve el deslizador. */
@Composable
private fun PlayerBackgroundPreview(vm: PlayerViewModel) {
    val scheme = MaterialTheme.colorScheme
    val covered = LocalBaseCovered.current
    val active = vm.activePlayerBackground
    val shape = RoundedCornerShape(22.dp)
    // La vista previa se pausa si la persona desplaza Ajustes y la deja fuera de la pantalla.
    val rootView = LocalView.current
    var onScreen by remember { mutableStateOf(true) }
    // La maqueta mide ~236 dp frente a la pantalla completa: el radio se reduce en proporción para que la vista
    // previa muestre el mismo aspecto que tendrá el reproductor.
    val previewScale = 236f / LocalConfiguration.current.screenHeightDp.coerceAtLeast(236)
    Box(
        Modifier
            .height(236.dp)
            .aspectRatio(9f / 19f)
            .clip(shape)
            .border(BorderStroke(1.dp, scheme.outline.copy(alpha = 0.4f)), shape)
            .background(scheme.background)
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                onScreen = coordinates.isAttached && bounds.bottom > 0f && bounds.top < rootView.height
            }
            .semantics { contentDescription = tr("Vista previa del fondo del reproductor") }
    ) {
        if (active == null) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(lerp(scheme.background, scheme.primary, 0.22f), scheme.background))
                )
            )
        } else if (!covered) {
            // Vista previa: el vídeo se mueve SIN depender de la música (solo respeta «animaciones desactivadas» y
            // «efectos visuales»), siempre en silencio y sin foco de audio (LoopingVideo). Si otra pantalla tapa los
            // ajustes no se compone y su reproductor queda liberado; al salir de Ajustes se libera al salir de la
            // composición; con la app en segundo plano se libera al instante (releaseVideoInBackground) y se
            // recrea al volver; con la vista previa fuera de la pantalla solo se pausa.
            val (kind, uri) = active
            CustomPlayerBackground(
                kind = kind,
                uri = uri,
                opacity = vm.playerBackgroundOpacity / 100f,
                playVideo = onScreen && vm.animationPreference != AnimationPreference.OFF && LocalVisualEffects.current,
                onFailure = { vm.reportPlayerBackgroundFailure(uri) },
                releaseVideoInBackground = true,
                blurRadiusDp = if (vm.playerBackgroundBlurEnabled && LocalVisualEffects.current) {
                    PlayerBackgroundStore.blurRadiusDp(vm.playerBackgroundBlurLevel) * previewScale
                } else 0f
            )
        }
        val ink = scheme.onBackground
        val accent = scheme.primary
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun bar(x: Float, y: Float, bw: Float, bh: Float, color: androidx.compose.ui.graphics.Color) =
                drawRoundRect(color, Offset(x * w, y * h), Size(bw * w, bh * h), CornerRadius(bh * h / 2f))
            drawRoundRect(accent.copy(alpha = 0.85f), Offset(0.12f * w, 0.14f * h), Size(0.76f * w, 0.76f * w), CornerRadius(0.07f * w))
            bar(0.12f, 0.60f, 0.52f, 0.02f, ink.copy(alpha = 0.85f))
            bar(0.12f, 0.635f, 0.30f, 0.014f, ink.copy(alpha = 0.45f))
            bar(0.12f, 0.70f, 0.76f, 0.008f, ink.copy(alpha = 0.18f))
            bar(0.12f, 0.70f, 0.20f, 0.008f, accent)
            drawCircle(accent, 0.075f * w, Offset(0.5f * w, 0.80f * h))
            drawCircle(ink.copy(alpha = 0.6f), 0.03f * w, Offset(0.26f * w, 0.80f * h))
            drawCircle(ink.copy(alpha = 0.6f), 0.03f * w, Offset(0.74f * w, 0.80f * h))
        }
    }
}
