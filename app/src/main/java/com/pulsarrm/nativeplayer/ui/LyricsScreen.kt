package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.letterStarts
import androidx.compose.ui.graphics.drawscope.translate
import com.pulsarrm.nativeplayer.ArtistNames
import com.pulsarrm.nativeplayer.tr
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import android.util.Log
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import com.pulsarrm.nativeplayer.buildLineText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.LyricSide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.pulsarrm.nativeplayer.LocalLyricsRepository
import com.pulsarrm.nativeplayer.LyricsDocument
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.SyncedLyricLine
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import com.pulsarrm.nativeplayer.LyricsSource
import com.pulsarrm.nativeplayer.SyncedLyricWord
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private data class LyricCluster(
    val startMs: Long,
    val center: SyncedLyricLine?,
    val left: SyncedLyricLine?,
    val right: SyncedLyricLine?,
    val background: List<SyncedLyricLine> = emptyList()
)

private fun clusterLyrics(lines: List<SyncedLyricLine>): List<LyricCluster> {
    val mainLines = lines.filter { !it.isBackground }
    val backgroundLines = lines.filter { it.isBackground }
    val clusters = mainLines.groupBy { it.startMs }.toSortedMap().map { (time, group) ->
        LyricCluster(
            startMs = time,
            center = group.firstOrNull { it.side == LyricSide.CENTER },
            left = group.firstOrNull { it.side == LyricSide.LEFT },
            right = group.firstOrNull { it.side == LyricSide.RIGHT }
        )
    }.toMutableList()
    val orphanBackground = ArrayList<LyricCluster>()
    for (line in backgroundLines) {
        val index = clusters.indexOfLast { it.startMs <= line.startMs }
        if (index >= 0) {
            clusters[index] = clusters[index].copy(background = clusters[index].background + line)
        } else {
            orphanBackground += LyricCluster(line.startMs, null, null, null, listOf(line))
        }
    }
    return (orphanBackground + clusters).sortedBy { it.startMs }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsScreen(vm: PlayerViewModel, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val view = LocalView.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    DisposableEffect(view, vm.keepLyricsScreenOn) {
        val wasKeepingScreenOn = view.keepScreenOn
        view.keepScreenOn = vm.keepLyricsScreenOn
        onDispose { view.keepScreenOn = wasKeepingScreenOn }
    }
    val track = vm.currentTrack
    val art = rememberArtwork(track)
    val accent = if (LocalDynamicColors.current) scheme.primary
        else if (vm.albumColorExtraction && !vm.visualsLocked) art?.accent?.let { Color(it) } ?: scheme.primary else scheme.primary

    var rawLyrics by remember(track?.id) { mutableStateOf("") }
    var lyricsSource by remember(track?.id) { mutableStateOf<LyricsSource?>(null) }
    var editing by remember(track?.id) { mutableStateOf(false) }
    // Borrador del editor: cancelar descarta los cambios sin tocar las letras mostradas.
    var draftLyrics by remember(track?.id) { mutableStateOf("") }
    var confirmRestore by remember { mutableStateOf(false) }
    BackHandler(enabled = editing) {
        editing = false
        keyboard?.hide()
        focusManager.clearFocus()
    }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var offsetMs by rememberSaveable(track?.id) { mutableLongStateOf(0L) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && track != null) {
            runCatching { LocalLyricsRepository.readUri(context, uri) }
                .onSuccess { source ->
                    val imported = LocalLyricsRepository.parseDocument(source)
                    when {
                        imported.lines.isEmpty() -> feedback = "No se encontraron letras reconocibles. No se reemplazó el contenido actual."
                        !LocalLyricsRepository.save(context, track.id, source) -> feedback = tr("El archivo de letras supera el límite de 2 MB.")
                        else -> {
                            rawLyrics = source
                            lyricsSource = LyricsSource.USER
                            editing = false
                            feedback = tr("Letras importadas ({0}) y guardadas.", imported.format)
                        }
                    }
                }
                .onFailure { error ->
                    Log.w("PulsarLyrics", "No se pudo importar el archivo de letras", error)
                    feedback = if (error is IllegalStateException || error is IllegalArgumentException) {
                        error.message ?: tr("No se pudo importar el archivo de letras.")
                    } else {
                        tr("No se pudo leer el archivo de letras. Revisa que sea un archivo de texto o de letras compatible.")
                    }
                }
        }
    }

    LaunchedEffect(track?.id) {
        feedback = null
        val result = runCatching {
            // La lectura de etiquetas y archivos se hace fuera del hilo principal.
            withContext(Dispatchers.IO) {
                track?.let { LocalLyricsRepository.loadWithSource(context, it) }
            }
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            Log.w("PulsarLyrics", "No se pudieron cargar las letras", it)
            feedback = tr("No se pudieron cargar las letras de esta canción.")
        }.getOrNull()
        val loaded = result?.text.orEmpty()
        lyricsSource = result?.source
        rawLyrics = loaded
        offsetMs = if (track != null) {
            context.getSharedPreferences("pulsar_lyrics", 0).getLong("offset_${track.id}", 0L)
        } else 0L
        editing = false
        if (loaded.isNotBlank()) feedback = null
    }

    val documentResult = remember(rawLyrics) { runCatching { LocalLyricsRepository.parseDocument(rawLyrics) } }
    val document: LyricsDocument = documentResult.getOrElse { LyricsDocument.EMPTY }
    val lines = document.lines
    LaunchedEffect(documentResult.exceptionOrNull()) {
        if (documentResult.isFailure) feedback = tr("El archivo de letras contiene datos que no se pudieron interpretar.")
    }
    val syncActive = vm.lyricsViewMode != "plain" && document.synced
    val clustersResult = remember(document) { runCatching { clusterLyrics(lines) } }
    val clusters = clustersResult.getOrElse { emptyList() }
    LaunchedEffect(clustersResult.exceptionOrNull()) {
        if (clustersResult.isFailure) feedback = tr("No se pudieron organizar las líneas de letras.")
    }
    val clock = rememberLyricClock(vm.positionMs, offsetMs, vm.isPlaying, vm.animationPreference != AnimationPreference.OFF)
    val motionMs = when (vm.animationPreference) {
        AnimationPreference.FULL -> 380
        AnimationPreference.REDUCED -> 120
        AnimationPreference.OFF -> 0
    }
    val activeIndex by remember(clusters, syncActive, clock) {
        derivedStateOf { if (syncActive) clusters.indexOfLast { it.startMs <= clock.value } else -1 }
    }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val userDragging by listState.interactionSource.collectIsDraggedAsState()
    var positionedOnce by remember(track?.id) { mutableStateOf(false) }

    // Mantiene la línea actual en un punto fijo de la pantalla. Una cancelación (porque ya cambió la línea)
    // es normal y se propaga; solo los errores reales se registran, sin mensajes falsos en pantalla.
    LaunchedEffect(activeIndex, track?.id, vm.lyricsAutoScroll, vm.animationPreference, syncActive, clusters.size) {
        if (!vm.lyricsAutoScroll || !syncActive || activeIndex !in clusters.indices || userDragging) return@LaunchedEffect
        try {
            val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeIndex }
            if (!positionedOnce || visible == null || vm.animationPreference == AnimationPreference.OFF) {
                listState.scrollToItem(activeIndex, 0)
            } else {
                // visible.offset se mide desde el inicio del contenido (el relleno superior queda antes del 0),
                // así que 0 es justo el punto de anclaje. Restar además el relleno movía la línea el doble de abajo.
                val delta = visible.offset.toFloat()
                if (kotlin.math.abs(delta) > 1f) {
                    // Un resorte críticamente amortiguado arranca ya con el impulso correcto y se siente natural
                    // incluso cuando las líneas cambian rápido; una curva fija se notaba «a tirones».
                    listState.animateScrollBy(
                        delta,
                        spring(
                            dampingRatio = 1f,
                            stiffness = if (vm.animationPreference == AnimationPreference.FULL) 150f else 420f
                        )
                    )
                }
            }
            positionedOnce = true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("PulsarLyrics", "No se pudo desplazar la letra", error)
        }
    }

    val customTypeface = remember(vm.customLyricsFontPath) {
        vm.customLyricsFontPath?.let { path ->
            runCatching { Typeface.createFromFile(path) }.getOrNull()
        }
    }
    val fontFamily = when (vm.lyricFont) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        "custom" -> customTypeface?.let { FontFamily(it) } ?: FontFamily.SansSerif
        else -> FontFamily.SansSerif
    }
    val coverImage = remember(art) { art?.bitmap?.asImageBitmap() }
    val lyricFontSize = when (vm.lyricSize) {
        "small" -> 20f
        "large" -> 29f
        else -> 24f
    }
    val spacingKey = vm.lyricSpacing
    // Las letras sin voces separadas se alinean siempre a la izquierda (ya no es configurable).
    val centerAlign = TextAlign.Start

    Box(Modifier.fillMaxSize().themedBackground()) {
        // «Fondo de letras»: del tema (plano) o portada difuminada. «Gradientes y efectos» desactivado = plano.
        val coverBackdrop = vm.lyricsBackgroundMode == "cover" && LocalVisualEffects.current
        if (coverBackdrop && track != null && coverImage != null) {
            Image(
                bitmap = coverImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(42.dp).graphicsLayer { alpha = 0.28f }
            )
        }
        if (coverBackdrop) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            scheme.background.copy(alpha = 0.82f),
                            scheme.background.copy(alpha = 0.90f),
                            scheme.background
                        )
                    )
                )
            )
        }
        Column(Modifier.fillMaxSize().screenInsetsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(PulsarIcons.ArrowBack, contentDescription = tr("Volver"), tint = scheme.onBackground)
            }
            Cover(track, Modifier.size(48.dp), 12.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    track?.title ?: tr("Letras"),
                    color = scheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    track?.artist?.let { a -> ArtistNames.display(a) }.orEmpty(),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(
                enabled = track != null,
                onClick = {
                    if (editing) {
                        editing = false
                    } else {
                        draftLyrics = rawLyrics
                        editing = true
                    }
                }
            ) {
                LyricsEditIcon(tint = if (editing) accent else scheme.onBackground)
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(PulsarIcons.MoreVert, contentDescription = tr("Más opciones de letras"), tint = scheme.onBackground)
                }
                PulsarMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    PulsarMenuItem(tr("Importar letras"), PulsarIcons.FileOpen, { menuOpen = false; picker.launch(arrayOf("*/*")) })
                    PulsarMenuItem(tr("Configurar letras"), PulsarIcons.Tune, { menuOpen = false; settingsOpen = true })
                }
            }
        }

        if (feedback != null) {
            Text(
                feedback.orEmpty(),
                color = scheme.primary,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 2.dp)
            )
        }

        when {
            track == null -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(tr("Reproduce una canción para ver sus letras."), color = scheme.onSurfaceVariant)
                }
            }
            editing -> {
                LyricsEditor(
                    text = draftLyrics,
                    onTextChange = { draftLyrics = it },
                    sourceLabel = when (lyricsSource) {
                        LyricsSource.USER -> tr("Letras importadas o editadas por ti")
                        LyricsSource.EMBEDDED -> tr("Letras incrustadas en el archivo de audio")
                        LyricsSource.EXTERNAL -> tr("Archivo de letras junto a la canción")
                        null -> tr("Sin letras todavía")
                    },
                    canRestore = lyricsSource == LyricsSource.USER || LocalLyricsRepository.hasManual(context, track.id),
                    onRestore = { confirmRestore = true },
                    onSave = {
                        if (!LocalLyricsRepository.save(context, track.id, draftLyrics)) {
                            feedback = tr("Las letras superan el límite de 2 MB; reduce el texto antes de guardar.")
                        } else {
                            rawLyrics = draftLyrics
                            lyricsSource = LyricsSource.USER
                            editing = false
                            keyboard?.hide()
                            focusManager.clearFocus()
                            feedback = tr("Letras guardadas para esta canción.")
                        }
                    },
                    onCancel = {
                        editing = false
                        keyboard?.hide()
                        focusManager.clearFocus()
                    }
                )
            }
            lines.isNotEmpty() && !syncActive -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(lines, key = { index, line -> "plain-${line.startMs}-$index" }) { _, line ->
                        Text(
                            line.text,
                            color = scheme.onBackground.copy(alpha = 0.92f),
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = lyricFontSize.sp,
                                lineHeight = lyricFontSize.sp * 1.3f
                            )
                        )
                    }
                }
            }
            clusters.isEmpty() -> {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    PulsarStar(Modifier.size(40.dp), scheme.primary.copy(alpha = 0.7f))
                    Spacer(Modifier.height(14.dp))
                    Text(tr("Todavía no hay letras para esta canción"), color = scheme.onBackground, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        tr("Abre ⋮ para importar un archivo .lrc o .srt, o escribirlas manualmente."),
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            else -> {
                val screenHeight = LocalConfiguration.current.screenHeightDp
                androidx.compose.runtime.CompositionLocalProvider(LocalLetterAnimation provides (vm.lyricsViewMode == "letters")) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp),
                    // La línea actual se ancla cerca de la parte alta (≈14 % de la altura bajo la cabecera); el espacio inferior deja llegar a la última línea.
                    contentPadding = PaddingValues(top = (screenHeight * 0.14f).dp, bottom = (screenHeight * 0.55f).dp),
                    verticalArrangement = Arrangement.spacedBy(
                        when (spacingKey) {
                            "compact" -> 12.dp
                            "wide" -> 28.dp
                            else -> 20.dp
                        }
                    )
                ) {
                    itemsIndexed(clusters, key = { index, cluster -> "${cluster.startMs}-$index" }) { index, cluster ->
                        val isActive = index == activeIndex
                        val alphaTarget = when {
                            !vm.lyricsBlur || isActive -> 1f
                            kotlin.math.abs(index - activeIndex) == 1 -> 0.56f
                            else -> 0.34f
                        }
                        val alpha by animateFloatAsState(alphaTarget, tween(motionMs), label = "lyrics-active-line")
                        Column(
                            Modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha },
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            val left = cluster.left
                            val right = cluster.right
                            if (left != null || right != null) {
                                if (vm.lyricsDuet) {
                                    // Artista principal a la izquierda, colaborador a la derecha. Si solo canta uno,
                                    // su línea usa casi todo el ancho en su lado, sin media columna vacía.
                                    if (left != null && right != null) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            LyricText(left, clock, isActive, fontFamily, accent, Modifier.weight(1f), TextAlign.Start, lyricFontSize, motionMs)
                                            LyricText(right, clock, isActive, fontFamily, accent, Modifier.weight(1f), TextAlign.End, lyricFontSize, motionMs)
                                        }
                                    } else if (left != null) {
                                        LyricText(left, clock, isActive, fontFamily, accent, Modifier.fillMaxWidth(0.88f).align(Alignment.Start), TextAlign.Start, lyricFontSize, motionMs)
                                    } else if (right != null) {
                                        LyricText(right, clock, isActive, fontFamily, accent, Modifier.fillMaxWidth(0.88f).align(Alignment.End), TextAlign.End, lyricFontSize, motionMs)
                                    }
                                } else {
                                    left?.let { LyricText(it, clock, isActive, fontFamily, accent, Modifier.fillMaxWidth(), TextAlign.Center, lyricFontSize, motionMs) }
                                    right?.let { LyricText(it, clock, isActive, fontFamily, accent, Modifier.fillMaxWidth(), TextAlign.Center, lyricFontSize, motionMs) }
                                }
                            }
                            cluster.center?.let {
                                LyricText(it, clock, isActive, fontFamily, accent, Modifier.fillMaxWidth(), centerAlign, lyricFontSize, motionMs)
                            }
                            cluster.background.forEach { backgroundLine ->
                                LyricText(
                                    backgroundLine, clock, false, fontFamily, accent, Modifier.fillMaxWidth(), centerAlign,
                                    lyricFontSize, motionMs, isBackground = true
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
    }

    if (confirmRestore && track != null) {
        PulsarDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(tr("Restaurar letras originales")) },
            text = { Text(tr("Se descartarán las letras importadas o editadas de esta canción y volverán las incrustadas en el archivo o el archivo de letras asociado, si existen.")) },
            confirmButton = {
                PulsarTextButton(onClick = {
                    confirmRestore = false
                    scope.launch {
                        val cleared = LocalLyricsRepository.clearManual(context, track.id)
                        val original = withContext(Dispatchers.IO) { LocalLyricsRepository.loadWithSource(context, track) }
                        rawLyrics = original?.text.orEmpty()
                        lyricsSource = original?.source
                        draftLyrics = rawLyrics
                        editing = false
                        feedback = when {
                            !cleared -> tr("No se pudieron restaurar las letras.")
                            original == null -> tr("Se quitaron tus cambios; esta canción no tiene letras originales.")
                            else -> tr("Letras originales restauradas.")
                        }
                    }
                }) { Text(tr("Restaurar")) }
            },
            dismissButton = { PulsarTextButton(onClick = { confirmRestore = false }) { Text(tr("Cancelar")) } }
        )
    }

    // Reinicia el desfase guardado al cerrar la pantalla de ajustes (allí se puede cambiar).
    LaunchedEffect(settingsOpen, track?.id) {
        if (!settingsOpen && track != null) {
            offsetMs = context.getSharedPreferences("pulsar_lyrics", 0).getLong("offset_${track.id}", 0L)
        }
    }
    BackHandler(enabled = settingsOpen) { settingsOpen = false }
    if (settingsOpen) {
        // Es la misma pantalla que Ajustes → Letras: un solo sitio para todas las opciones de letras.
        Box(Modifier.fillMaxSize().themedBackground().screenInsetsPadding().captureAllTouches()) {
            LyricsSettingsScreen(vm, PaddingValues(0.dp)) { settingsOpen = false }
        }
    }
}

/** Icono de «Letras» con un pequeño lápiz de edición. */
@Composable
private fun LyricsEditIcon(tint: Color) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Icon(PulsarIcons.TextFields, contentDescription = tr("Editar letras"), tint = tint, modifier = Modifier.size(24.dp))
        Box(
            Modifier.align(Alignment.BottomEnd).size(14.dp).clip(CircleShape).background(scheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(PulsarIcons.Edit, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(9.dp))
        }
    }
}

@Composable
private fun LyricsEditor(
    text: String,
    onTextChange: (String) -> Unit,
    sourceLabel: String,
    canRestore: Boolean,
    onRestore: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(sourceLabel, color = scheme.primary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text(
            tr("Los tiempos [mm:ss.xx] mantienen la sincronización: no los borres si quieres conservarla. ") +
                tr("Para dos voces usa {L} y {R}. Los cambios solo afectan a esta canción. ") +
                tr("El aspecto (tipografía, tamaño, espaciado…) se cambia en ⋮ → Configurar letras."),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        TextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.fillMaxWidth().height(320.dp),
            placeholder = { Text(tr("[00:12.00] Tu letra aquí")) },
            textStyle = TextStyle(color = scheme.onBackground, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = scheme.surface,
                unfocusedContainerColor = scheme.surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            )
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PulsarButton(onClick = onSave, colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)) {
                Text(tr("Guardar"))
            }
            PulsarTextButton(onClick = onCancel) { Text(tr("Cancelar")) }
        }
        if (canRestore) {
            PulsarTextButton(onClick = onRestore) { Text(tr("Restaurar letras originales")) }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun wordRects(layout: TextLayoutResult, ranges: List<IntRange>): List<Rect?> = ranges.map { range ->
    if (range.isEmpty()) return@map null
    runCatching {
        val first = layout.getBoundingBox(range.first)
        val last = layout.getBoundingBox(range.last)
        val firstLine = layout.getLineForOffset(range.first)
        val right = if (firstLine == layout.getLineForOffset(range.last)) last.right else layout.getLineRight(firstLine)
        Rect(first.left, first.top, right, first.bottom)
    }.getOrNull()
}

// El relleno de cada palabra arranca unos milisegundos antes de su marca para que el color no «llegue tarde».
private const val SWEEP_LEAD_MS = 60L
// Tiempo que tarda una palabra ya cantada en pasar del color de acento al color de «cantada».
private const val SETTLE_MS = 450L
// Pausas más cortas que esto entre dos palabras se «puentean»: el relleno sigue avanzando hasta la siguiente.
private const val BRIDGE_GAP_MS = 280L

/**
 * Instante en que termina de rellenarse una palabra. Si la pausa hasta la siguiente es breve, el relleno
 * se estira hasta ella; así el recorrido pasa de una palabra a otra sin detenerse ni dar un salto.
 */
private fun fillEndMs(words: List<SyncedLyricWord>, index: Int, lineEnd: Long?): Long {
    val word = words[index]
    val next = words.getOrNull(index + 1)?.startMs
    val natural = word.endMs ?: next ?: lineEnd ?: (word.startMs + 450L)
    val end = if (next != null && next > natural && next - natural <= BRIDGE_GAP_MS) next else natural
    return maxOf(end, word.startMs + 80L)
}

private fun smoothStep(value: Float): Float = value * value * (3f - 2f * value)

/** Activa la animación «Letra por letra» en la línea que suena. */
private val LocalLetterAnimation = androidx.compose.runtime.compositionLocalOf { false }
private const val LETTER_RISE_MS = 340f

@Composable
private fun LyricText(
    line: SyncedLyricLine,
    clock: State<Long>,
    isActive: Boolean,
    fontFamily: FontFamily,
    accent: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign,
    baseFontSizeSp: Float,
    motionMs: Int,
    isBackground: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    // Tamaño constante: el énfasis se hace con escala y color, que no cambian el layout ni provocan saltos.
    val size = if (isBackground) (baseFontSizeSp * 0.72f).coerceAtLeast(14f) else baseFontSizeSp
    val wordSynced = line.words.isNotEmpty()
    val built = remember(line) { buildLineText(line) }
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val rects = remember(layout, built) { layout?.let { wordRects(it, built.second) } }

    val textColor by animateColorAsState(
        when {
            isBackground -> scheme.onSurfaceVariant.copy(alpha = 0.8f)
            wordSynced -> scheme.onSurfaceVariant.copy(alpha = if (isActive) 0.8f else 0.92f)
            isActive -> accent
            else -> scheme.onBackground.copy(alpha = 0.78f)
        },
        tween(motionMs),
        label = "lyric-line-color"
    )
    val scale by animateFloatAsState(
        if (isActive || isBackground) 1f else 0.94f,
        tween(motionMs, easing = FastOutSlowInEasing),
        label = "lyric-line-scale"
    )
    val origin = when (textAlign) {
        TextAlign.End -> TransformOrigin(1f, 0.5f)
        TextAlign.Center -> TransformOrigin(0.5f, 0.5f)
        else -> TransformOrigin(0f, 0.5f)
    }

    // Intensidad del recorrido: sube al activarse la línea y baja con suavidad al terminar, de modo que las
    // palabras cantadas no desaparecen de golpe cuando la letra pasa a la línea siguiente.
    val sweepStrength = animateFloatAsState(
        if (isActive) 1f else 0f,
        tween(if (motionMs == 0) 0 else 520, easing = FastOutSlowInEasing),
        label = "lyric-sweep-strength"
    )

    // «Letra por letra»: cada carácter se eleva y se ilumina cuando le llega su momento en la canción.
    val byLetter = LocalLetterAnimation.current && isActive && !isBackground
    // Recorrido por palabras: solo si la línea trae tiempos reales por palabra.
    val currentLayout = layout
    val sweepModifier = if (byLetter && currentLayout != null) {
        val starts = remember(line, built) {
            val words = line.words.mapIndexed { i, w -> w.startMs to (w.endMs ?: line.words.getOrNull(i + 1)?.startMs ?: line.endMs ?: (w.startMs + 600)) }
            letterStarts(built.first.length, line.startMs, line.endMs ?: (line.startMs + 4_000), built.second, words)
        }
        val dim = scheme.onSurfaceVariant.copy(alpha = 0.45f)
        Modifier.drawWithContent {
            val time = clock.value
            val rise = 7.dp.toPx()
            val length = minOf(starts.size, currentLayout.layoutInput.text.length)
            for (i in 0 until length) {
                if (built.first[i].isWhitespace() || built.first[i].isLowSurrogate()) continue
                var box = currentLayout.getBoundingBox(i)
                if (i + 1 < length && built.first[i + 1].isLowSurrogate()) box = Rect(box.left, box.top, maxOf(box.right, currentLayout.getBoundingBox(i + 1).right), box.bottom)
                val p = smoothStep(((time - starts[i]) / LETTER_RISE_MS).coerceIn(0f, 1f))
                // Antes de su turno la letra espera un poco más abajo y apagada; sube con suavidad al iluminarse.
                translate(top = rise * (1f - p)) {
                    clipRect(box.left, box.top, box.right, box.bottom) {
                        drawText(currentLayout, color = lerp(dim, accent, p))
                    }
                }
            }
        }
    } else if (wordSynced && !isBackground && rects != null && currentLayout != null) {
        val sungColor = lerp(accent, scheme.onBackground, 0.6f)
        Modifier.drawWithContent {
            drawContent()
            val strength = sweepStrength.value
            if (strength <= 0.003f) return@drawWithContent
            val time = clock.value + SWEEP_LEAD_MS
            val words = line.words
            val settledPath = Path()
            var hasSettled = false
            for (i in words.indices) {
                val rect = rects.getOrNull(i) ?: continue
                val start = words[i].startMs
                if (time < start) break
                val end = fillEndMs(words, i, line.endMs)
                val progress = ((time - start) / (end - start).toFloat()).coerceIn(0f, 1f)
                if (progress >= 1f) {
                    val settle = smoothStep(((time - end) / SETTLE_MS.toFloat()).coerceIn(0f, 1f))
                    if (settle >= 1f) {
                        settledPath.addRect(rect)
                        hasSettled = true
                    } else {
                        // Recién cantada: el acento se apaga poco a poco hacia el color de «cantada».
                        val color = lerp(accent, sungColor, settle)
                        clipRect(rect.left, rect.top, rect.right, rect.bottom) {
                            drawText(currentLayout, color = color.copy(alpha = color.alpha * strength))
                        }
                    }
                } else {
                    // Palabra en curso: el acento la recorre con un borde suave (degradado), sin resplandor.
                    val width = rect.width.coerceAtLeast(1f)
                    val edge = minOf(width * 0.6f, 20.dp.toPx())
                    val front = progress * (width + edge)
                    val solidEnd = ((front - edge) / width).coerceIn(0f, 0.999f)
                    val fadeEnd = (front / width).coerceIn(solidEnd + 0.0005f, 1f)
                    val brush = Brush.horizontalGradient(
                        0f to accent,
                        solidEnd to accent,
                        fadeEnd to Color.Transparent,
                        1f to Color.Transparent,
                        startX = rect.left,
                        endX = rect.right
                    )
                    clipRect(rect.left, rect.top, rect.right, rect.bottom) {
                        drawText(currentLayout, brush = brush, alpha = strength)
                    }
                }
            }
            if (hasSettled) {
                clipPath(settledPath) {
                    drawText(currentLayout, color = sungColor.copy(alpha = sungColor.alpha * strength))
                }
            }
        }
    } else Modifier

    Text(
        text = built.first,
        onTextLayout = { layout = it },
        color = textColor,
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = origin }
            .then(sweepModifier),
        style = TextStyle(
            fontFamily = fontFamily,
            fontWeight = if (isBackground) FontWeight.Medium else FontWeight.Bold,
            fontStyle = if (isBackground) FontStyle.Italic else FontStyle.Normal,
            fontSize = size.sp,
            lineHeight = size.sp * 1.34f,
            textAlign = textAlign
        )
    )
}
