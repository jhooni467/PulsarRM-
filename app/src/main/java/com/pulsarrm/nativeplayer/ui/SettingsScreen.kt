package com.pulsarrm.nativeplayer.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.app.Activity
import android.content.ContextWrapper
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.AudioRouteMonitor
import com.pulsarrm.nativeplayer.NativeAudioProcessing
import com.pulsarrm.nativeplayer.SpeakerMode
import com.pulsarrm.nativeplayer.SpeakerRoute
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.AuthorizedMusicFolder
import com.pulsarrm.nativeplayer.CrashDiagnostics
import com.pulsarrm.nativeplayer.NativeUpdateChecker
import com.pulsarrm.nativeplayer.NativeDisplaySettings
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class SettingsDestination(
    val id: String,
    val title: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private val settingsDestinations = listOf(
    SettingsDestination("personalization", "Personalización", "Apariencia y letras", Icons.Default.Palette),
    SettingsDestination("player", "Reproductor", "Elige el diseño del reproductor completo", Icons.Default.GraphicEq),
    SettingsDestination("reproduction", "Reproducción", "Entre canciones y temporizador", Icons.Default.GraphicEq),
    SettingsDestination("performance", "Rendimiento y pantalla", "Transiciones, animaciones y efectos", Icons.Default.Tune),
    SettingsDestination("audio", "Audio", "Ecualizador y sonido", Icons.Default.GraphicEq),
    SettingsDestination("library", "Biblioteca musical", "Tu música y actualización de biblioteca", Icons.Default.LibraryMusic),
    SettingsDestination("about", "Acerca de", "Versión e información de Pulsar RM", Icons.Default.Info)
)

@Composable
fun SettingsScreen(
    vm: PlayerViewModel,
    hasPermission: Boolean,
    padding: PaddingValues,
    onOpenEqualizer: () -> Unit,
    isOverlayVisible: Boolean = false
) {
    var selectedPage by rememberSaveable { mutableStateOf("home") }
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
    }

    // While a nested player tool is visible (for example Equalizer), Back closes that overlay first.
    BackHandler(enabled = selectedPage != "home" && !isOverlayVisible) {
        selectedPage = when (selectedPage) {
            "appearance", "lyrics", "experiences" -> "personalization"
            "experience:vinyl" -> "experiences"
            else -> "home"
        }
    }

    AnimatedContent(
        targetState = selectedPage,
        transitionSpec = {
            when (vm.animationPreference) {
                AnimationPreference.OFF -> EnterTransition.None togetherWith ExitTransition.None
                AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInHorizontally(tween(100)) { it / 12 } togetherWith
                    fadeOut(tween(80)) + slideOutHorizontally(tween(80)) { -it / 16 }
                AnimationPreference.FULL -> fadeIn(tween(210)) + slideInHorizontally(tween(210)) { it / 10 } togetherWith
                    fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 14 }
            }
        },
        label = "settings-folder-navigation"
    ) { page ->
        when (page) {
            "home" -> SettingsHome(padding) { selectedPage = it }
            "personalization" -> PersonalizationSettings(
                padding = padding,
                onOpen = { selectedPage = it },
                onBack = { selectedPage = "home" }
            )
            "appearance" -> AppearanceSettings(vm, padding) { selectedPage = "personalization" }
            "lyrics" -> LyricsSettingsScreen(vm, padding) { selectedPage = "personalization" }
            "experiences" -> ExperiencesSettings(vm, padding, onBack = { selectedPage = "personalization" }) { id -> selectedPage = "experience:$id" }
            "experience:vinyl" -> VinylSettingsPage(vm, padding) { selectedPage = "experiences" }
            "player" -> PlayerSettings(vm, padding) { selectedPage = "home" }
            "reproduction" -> ReproductionSettings(vm, padding) { selectedPage = "home" }
            "performance" -> PerformanceSettings(vm, padding) { selectedPage = "home" }
            "audio" -> AudioSettings(vm, padding, onOpenEqualizer) { selectedPage = "home" }
            "library" -> LibrarySettings(vm, hasPermission, padding) { selectedPage = "home" }
            else -> AboutSettings(version, padding) { selectedPage = "home" }
        }
    }
}

@Composable
private fun SettingsHome(padding: PaddingValues, onOpen: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp, end = 20.dp,
            top = padding.calculateTopPadding() + 12.dp,
            bottom = padding.calculateBottomPadding() + 18.dp
        ),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item {
            Text("Ajustes", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = scheme.onBackground)
            Text("Cada grupo tiene sus propias opciones.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(5.dp))
        }
        items(settingsDestinations) { destination ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpen(destination.id) },
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.28f))
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = RoundedCornerShape(14.dp), color = scheme.primary.copy(alpha = 0.13f)) {
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            Icon(destination.icon, contentDescription = null, tint = scheme.primary)
                        }
                    }
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(destination.title, color = scheme.onBackground, fontWeight = FontWeight.Bold)
                        Text(destination.description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = "Abrir ${destination.title}", tint = scheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text("PulsarRM+ · tus ajustes se guardan en este dispositivo.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 7.dp))
        }
    }
}

@Composable
private fun PersonalizationSettings(
    padding: PaddingValues,
    onOpen: (String) -> Unit,
    onBack: () -> Unit
) {
    SettingsPage("Personalización", "Apariencia, letras y experiencias de Pulsar RM.", padding, onBack) {
        PersonalizationDestinationRow(
            title = "Apariencia",
            description = "Modo de la app, siete temas de color y estilo del mini reproductor.",
            icon = Icons.Default.Palette,
            onClick = { onOpen("appearance") }
        )
        PersonalizationDestinationRow(
            title = "Letras",
            description = "Fuentes, tamaño, sincronización, duetos y visualización.",
            icon = Icons.Default.TextFields,
            onClick = { onOpen("lyrics") }
        )
        PersonalizationDestinationRow(
            title = "Experiencia",
            description = "Transforma por completo la identidad visual de la app. Disponible: Vinyl.",
            icon = Icons.Default.AutoAwesome,
            onClick = { onOpen("experiences") }
        )
    }
}

@Composable
private fun PersonalizationDestinationRow(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.28f))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(14.dp), color = scheme.primary.copy(alpha = 0.13f)) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = scheme.primary)
                }
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = scheme.onBackground, fontWeight = FontWeight.Bold)
                Text(description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "Abrir " + title, tint = scheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SettingsPage(
    title: String,
    description: String,
    padding: PaddingValues,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding()
        )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = scheme.onBackground)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onBackground)
                Text(description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) { content() }
    }
}

@Composable
internal fun SettingsCard(title: String, description: String? = null, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(21.dp)
    Card(
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = shape,
        modifier = Modifier.fillMaxWidth().border(BorderStroke(1.dp, scheme.outline.copy(alpha = 0.3f)), shape)
    ) {
        Column(Modifier.fillMaxWidth().themedSheen().padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, color = scheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (description != null) Text(description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            content()
        }
    }
}

@Composable
internal fun ChoiceRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            options.forEach { (value, title) ->
                val isSelected = selected == value
                val chipColor by animateColorAsState(
                    if (isSelected) scheme.primary else scheme.surfaceContainerHigh,
                    tween(180),
                    label = "settings-choice-color"
                )
                val textColor by animateColorAsState(
                    if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                    tween(180),
                    label = "settings-choice-text"
                )
                Surface(
                    modifier = Modifier.clip(CircleShape).clickable { onSelect(value) },
                    shape = CircleShape,
                    color = chipColor
                ) {
                    Text(
                        title,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        color = textColor,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun ToggleRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
            Text(description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AppearanceSettings(vm: PlayerViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    SettingsPage("Apariencia", "Personaliza el modo y el color de Pulsar RM.", padding, onBack) {
        LockedByExperienceNotice(vm)
        VisualSettingsLock(vm) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        SettingsCard("Modo de la app", "Elige entre claro, oscuro y AMOLED.") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ModeOption("Claro", Color.White, vm.themeMode == ThemeMode.LIGHT, Modifier.weight(1f)) { vm.changeThemeMode(ThemeMode.LIGHT) }
                ModeOption("Oscuro", Color(0xFF0F0F12), vm.themeMode == ThemeMode.DARK, Modifier.weight(1f)) { vm.changeThemeMode(ThemeMode.DARK) }
                ModeOption("AMOLED", Color.Black, vm.themeMode == ThemeMode.AMOLED, Modifier.weight(1f)) { vm.changeThemeMode(ThemeMode.AMOLED) }
            }
        }
        SettingsCard("Tema de color", "Toca una vista previa para aplicarla.") {
            ThemeSelector(vm)
        }
        SettingsCard("Mini reproductor", "Material You es sobrio; Glassy es translúcido.") {
            ChoiceRow("Estilo", listOf("material" to "Material You", "glassy" to "Glassy"), vm.miniPlayerStyle, vm::changeMiniPlayerStyle)
        }
        SettingsCard("Colores de portada", "Usa los colores de la portada de la canción que suena.") {
            ToggleRow(
                "Colores dinámicos de portada",
                "Aplica el color de la portada en toda la app.",
                vm.albumColorExtraction,
                vm::changeAlbumColorExtraction
            )
            ChoiceRow(
                "Intensidad",
                listOf("low" to "Baja", "medium" to "Media", "high" to "Fuerte"),
                vm.coverIntensity.key,
                vm::changeCoverIntensity
            )
            Text(
                "Cuanto más alta, más presencia tiene el color. AMOLED mantiene el fondo negro. En el reproductor grande, el fondo late con los graves (sin usar el micrófono) si las animaciones están completas.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
                }
        }

    }
}

@Composable
private fun PlayerSettings(vm: PlayerViewModel, padding: PaddingValues, onBack: () -> Unit) {
    SettingsPage("Reproductor", "Elige el diseño y el fondo del reproductor. Canvas y portadas animadas se editan desde el reproductor.", padding, onBack) {
        LockedByExperienceNotice(vm)
        VisualSettingsLock(vm) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        SettingsCard("Estilo del reproductor completo", "Se aplica al instante.") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StyleOption("Native", "Moderno, con controles en mosaico.", vm.playerStyle == "native", Modifier.weight(1f), false) { vm.changePlayerStyle("native") }
                StyleOption("Original", "El diseño clásico de Pulsar RM.", vm.playerStyle == "original", Modifier.weight(1f), true) { vm.changePlayerStyle("original") }
            }
        }
        PlayerBackgroundCard(vm)
                }
        }

    }
}

@Composable
private fun StyleOption(label: String, description: String, selected: Boolean, modifier: Modifier, original: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) scheme.primary else scheme.outline.copy(alpha = 0.4f), shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PlayerStylePreview(original = original, modifier = Modifier.clip(RoundedCornerShape(12.dp)))
        Text(label, color = scheme.onBackground, fontWeight = FontWeight.Bold)
        Text(description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(if (selected) "En uso" else "Usar", color = if (selected) scheme.primary else scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReproductionSettings(vm: PlayerViewModel, padding: PaddingValues, onBack: () -> Unit) {
    var customMinutesText by rememberSaveable { mutableStateOf("25") }
    val customMinutes = customMinutesText.toIntOrNull()
    val remaining = vm.sleepTimerRemainingMs
    val timerChoices = listOf(
        "0" to "Desactivado",
        "5" to "5 min",
        "10" to "10 min",
        "15" to "15 min",
        "30" to "30 min",
        "45" to "45 min",
        "60" to "1 hora",
        "90" to "90 min"
    )
    val selectedTimer = if (vm.sleepTimerEndAtMs > 0L) {
        listOf(5, 10, 15, 30, 45, 60, 90).minByOrNull { minutes ->
            kotlin.math.abs(minutes * 60_000L - remaining)
        }?.toString() ?: "0"
    } else "0"

    val context = LocalContext.current
    SettingsPage("Reproducción", "Continuidad entre canciones y apagado automático.", padding, onBack) {
        SettingsCard("Segundo plano", "La música sigue al cambiar de app o apagar la pantalla. Algunos teléfonos la cierran para ahorrar batería.") {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }) { Text("Abrir ajustes de optimización de batería") }
            Text(
                "Si un juego pide el audio en exclusiva, Android pausa la música; PulsarRM+ respeta esa decisión.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SettingsCard("Mezcla y transiciones", "Cómo se enlazan las canciones.") {
            ToggleRow("Reproducción continua", "Enlaza las canciones sin pausas ni silencios.", vm.gaplessPlayback, vm::changeGaplessPlayback)
            ToggleRow("Crossfade", "Mezcla el final de una canción con el principio de la siguiente.", vm.crossfadeEnabled, vm::changeCrossfadeEnabled)
            if (vm.crossfadeEnabled) {
                ChoiceRow(
                    "Duración del crossfade",
                    listOf("1" to "1 s", "2" to "2 s", "3" to "3 s", "4" to "4 s", "5" to "5 s", "6" to "6 s", "8" to "8 s", "10" to "10 s", "12" to "12 s"),
                    vm.crossfadeSeconds.toString()
                ) { vm.changeCrossfadeSeconds(it.toIntOrNull() ?: 4) }
            }
        }
        SettingsCard("Temporizador", "Baja el volumen poco a poco y detiene la música al terminar.") {
            when (vm.sleepTimerMode) {
                "time" -> Text(
                    "Activo · quedan " + formatDuration(remaining),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                "track" -> Text(
                    "Activo · se detendrá al terminar esta canción.",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                else -> Text("Sin temporizador activo.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            ChoiceRow("Detener después de", timerChoices, selectedTimer) { value ->
                val minutes = value.toIntOrNull() ?: 0
                if (minutes == 0) vm.cancelSleepTimer() else vm.startSleepTimer(minutes)
            }
            OutlinedTextField(
                value = customMinutesText,
                onValueChange = { value ->
                    if (value.length <= 3 && value.all { it.isDigit() }) customMinutesText = value
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Minutos personalizados (1–480)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Button(
                onClick = { customMinutes?.let(vm::startSleepTimer) },
                enabled = customMinutes != null && customMinutes in 1..480,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) { Text("Iniciar temporizador") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = vm::startSleepTimerAtTrackEnd) {
                    Text("Al terminar la canción")
                }
                TextButton(onClick = { vm.addSleepTimerMinutes(5) }) {
                    Text(if (vm.sleepTimerMode == "time") "+5 minutos" else "5 minutos")
                }
            }
            if (vm.sleepTimerMode != "none") {
                TextButton(onClick = vm::cancelSleepTimer) { Text("Cancelar temporizador") }
            }
        }
    }
}

@Composable
private fun PerformanceSettings(vm: PlayerViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    fun findActivity(current: android.content.Context): Activity? = when (current) {
        is Activity -> current
        is ContextWrapper -> findActivity(current.baseContext)
        else -> null
    }
    val activity = remember(context) { findActivity(context) }
    val supportedRates = remember(activity) { activity?.let(NativeDisplaySettings::supportedRefreshRates).orEmpty() }
    val refreshOptions = listOf("0" to "Automático") + supportedRates.map { it.toString() to "$it Hz" }

    SettingsPage("Rendimiento y pantalla", "Ajusta la fluidez, la pantalla y los efectos visuales.", padding, onBack) {
        SettingsCard("Frecuencia de pantalla", "Elige la fluidez de la pantalla. Automático deja que el sistema decida.") {
            ChoiceRow(
                "Tasa de refresco",
                refreshOptions,
                vm.refreshRateHz.toString()
            ) { value ->
                val hz = value.toIntOrNull() ?: 0
                vm.changeRefreshRatePreference(hz)
                val applied = activity?.let { NativeDisplaySettings.applyRefreshRate(it, hz) } ?: false
                if (hz > 0 && !applied) vm.changeRefreshRatePreference(0)
            }
            Text(
                if (supportedRates.isEmpty()) {
                    "Tu pantalla no ofrece otras frecuencias. Se usa el modo automático."
                } else {
                    "Disponibles: ${supportedRates.joinToString(" · ") { "$it Hz" }}."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            ToggleRow(
                "Pantalla completa en el reproductor",
                "Oculta la barra de estado en el reproductor grande.",
                vm.hideStatusBar,
                { hidden -> vm.changeHideStatusBar(hidden) }
            )
        }
        SettingsCard("Transiciones de la app", "Controla las animaciones de pantallas, reproductor y cambios de canción.") {
            ChoiceRow(
                "Nivel de animaciones",
                listOf("FULL" to "Completas", "REDUCED" to "Reducidas", "OFF" to "Desactivadas"),
                vm.animationPreference.name
            ) { value -> vm.changeAnimationPreference(AnimationPreference.valueOf(value)) }
            Text(
                when (vm.animationPreference) {
                    AnimationPreference.FULL -> "Animaciones completas."
                    AnimationPreference.REDUCED -> "Animaciones breves y discretas."
                    AnimationPreference.OFF -> "Las pantallas cambian sin animaciones."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SettingsCard("Efectos visuales") {
            ToggleRow("Gradientes y efectos", "Activa gradientes y efectos visuales.", vm.visualEffects, vm::changeVisualEffects)
        }
    }
}

@Composable
private fun AudioSettings(
    vm: PlayerViewModel,
    padding: PaddingValues,
    onOpenEqualizer: () -> Unit,
    onBack: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    SettingsPage("Audio", "Ecualizador, expansión y ajustes de sonido.", padding, onBack) {
        SettingsCard("Ecualizador", "Ajusta graves, medios y agudos a tu gusto.") {
            Button(
                onClick = onOpenEqualizer,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Icon(Icons.Default.GraphicEq, contentDescription = null)
                Spacer(Modifier.width(7.dp))
                Text("Abrir ecualizador")
            }
        }
        SettingsCard("Protección de audio", "Evita la distorsión cuando el sonido llega al máximo.") {
            ToggleRow(
                "Limitador de picos",
                "Suaviza los picos más fuertes. No sustituye el cuidado del volumen.",
                vm.limiterEnabled,
                vm::changeLimiterEnabled
            )
        }
        SettingsCard(
            "Expansión Speaker",
            "Más anchura y espacio en toda la música con los altavoces de tu teléfono."
        ) {
            ToggleRow(
                "Expansión Speaker",
                "Abre la mezcla completa —instrumentos, percusión, ambiente y voces— sin subir las voces.",
                vm.speakerExpansion,
                vm::changeSpeakerExpansion
            )
            if (vm.speakerExpansion) {
                // La salida se consulta de vez en cuando: el usuario puede conectar o desconectar auriculares con esta pantalla abierta.
                var route by remember { mutableStateOf(NativeAudioProcessing.speakerRoute) }
                LaunchedEffect(Unit) {
                    AudioRouteMonitor.refresh()
                    while (true) {
                        route = NativeAudioProcessing.speakerRoute
                        delay(800)
                    }
                }
                Text("Intensidad · ${vm.speakerExpansionAmount}%", color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
                Slider(
                    value = vm.speakerExpansionAmount.toFloat(),
                    onValueChange = { vm.changeSpeakerExpansionAmount(it.toInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = scheme.primary,
                        activeTrackColor = scheme.primary,
                        inactiveTrackColor = scheme.onSurfaceVariant.copy(alpha = 0.22f)
                    )
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = { vm.changeSpeakerExpansionAmount(60) },
                        enabled = vm.speakerExpansionAmount != 60
                    ) { Text("Restablecer 60 %") }
                }
                ChoiceRow(
                    "Cuándo aplicar",
                    listOf(SpeakerMode.AUTO.key to "Solo en el altavoz", SpeakerMode.ALWAYS.key to "Siempre"),
                    vm.speakerExpansionMode.key
                ) { vm.changeSpeakerExpansionMode(SpeakerMode.fromKey(it)) }
                Text(
                    when {
                        vm.speakerExpansionMode == SpeakerMode.ALWAYS ->
                            "Se aplica con cualquier salida. Está pensado para el altavoz del teléfono."
                        route == SpeakerRoute.BUILT_IN_SPEAKER -> "Altavoz del teléfono detectado: efecto activo."
                        route == SpeakerRoute.EXTERNAL -> "Estás usando auriculares u otra salida: el efecto está en pausa."
                        else -> "No se pudo detectar la salida. Elige «Siempre» para aplicarlo manualmente."
                    },
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Actúa sobre la diferencia entre izquierda y derecha: con un solo altavoz o con salida mono no se aprecia, y dos altavoces tan juntos nunca darán un sonido envolvente real.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        SettingsCard(
            "Expansión estéreo",
            "Amplía el espacio y la sensación de ambiente de tu música."
        ) {
            ToggleRow(
                "Expansión estéreo",
                if (vm.monoAudio) "No se aplica mientras Audio mono está activado." else "Se nota más con auriculares.",
                vm.stereoExpansion,
                vm::changeStereoExpansion
            )
            if (vm.stereoExpansion) {
                Text("Intensidad · ${vm.stereoExpansionAmount}%", color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
                Slider(
                    value = vm.stereoExpansionAmount.toFloat(),
                    onValueChange = { vm.changeStereoExpansionAmount(it.toInt()) },
                    enabled = !vm.monoAudio,
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = scheme.primary,
                        activeTrackColor = scheme.primary,
                        inactiveTrackColor = scheme.onSurfaceVariant.copy(alpha = 0.22f)
                    )
                )
                // Ajuste fino: pasos de 1 % (el deslizador no permite tanta precisión con el dedo).
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { vm.changeStereoExpansionAmount(vm.stereoExpansionAmount - 1) },
                        enabled = !vm.monoAudio && vm.stereoExpansionAmount > 0
                    ) { Text("−1 %") }
                    TextButton(
                        onClick = { vm.changeStereoExpansionAmount(50) },
                        enabled = !vm.monoAudio && vm.stereoExpansionAmount != 50
                    ) { Text("Restablecer 50 %") }
                    TextButton(
                        onClick = { vm.changeStereoExpansionAmount(vm.stereoExpansionAmount + 1) },
                        enabled = !vm.monoAudio && vm.stereoExpansionAmount < 100
                    ) { Text("+1 %") }
                }
                Text(
                    "Con un altavoz mono no se aprecia: el efecto actúa sobre la diferencia entre izquierda y derecha.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        SettingsCard("Canales", "Mono junta ambos canales; el balance mueve el sonido a un lado.") {
            ToggleRow(
                "Audio mono",
                "Junta izquierda y derecha en un solo canal.",
                vm.monoAudio,
                vm::changeMonoAudio
            )
            Spacer(Modifier.height(3.dp))
            Text("Balance izquierda / derecha", color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
            if (vm.monoAudio) {
                Text(
                    "El balance se conserva, pero no se aplica mientras Audio mono está activo.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Slider(
                value = vm.audioBalance.toFloat(),
                onValueChange = { vm.changeAudioBalance(it.toInt()) },
                enabled = !vm.monoAudio,
                valueRange = -100f..100f,
                steps = 39,
                colors = SliderDefaults.colors(
                    thumbColor = scheme.primary,
                    activeTrackColor = scheme.primary,
                    inactiveTrackColor = scheme.onSurfaceVariant.copy(alpha = 0.22f)
                )
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Izquierda", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                Text(
                    when {
                        vm.audioBalance < -2 -> "Izq. ${-vm.audioBalance}%"
                        vm.audioBalance > 2 -> "Der. ${vm.audioBalance}%"
                        else -> "Centro"
                    },
                    color = scheme.primary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                )
                Text("Derecha", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
        }
        SettingsCard("Resumen", "Algunos formatos especiales no admiten estos efectos.") {
            Text(
                "Limitador: ${if (vm.limiterEnabled) "sí" else "no"} · Mono: ${if (vm.monoAudio) "sí" else "no"} · " +
                    "Expansión estéreo: ${if (vm.stereoExpansion && !vm.monoAudio) "${vm.stereoExpansionAmount}%" else "no"} · " +
                    "Expansión Speaker: ${if (vm.speakerExpansion) "${vm.speakerExpansionAmount}%" else "no"} · " +
                    "Balance: ${vm.audioBalance}%",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun LibrarySettings(vm: PlayerViewModel, hasPermission: Boolean, padding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var libraryMessage by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val folderName = runCatching { DocumentFile.fromTreeUri(context, uri)?.name }
                .getOrNull().orEmpty().ifBlank { "Carpeta musical" }
            if (vm.addAuthorizedFolder(uri, folderName)) {
                libraryMessage = "Carpeta autorizada: $folderName. Leyendo canciones…"
                vm.updateLibrary()
            } else {
                libraryMessage = "Android no permitió conservar el permiso de esta carpeta."
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val imported = vm.importMusicFiles(uris)
            libraryMessage = if (imported > 0) {
                "$imported archivo(s) importado(s). Actualizando biblioteca…"
            } else {
                "No se pudo conservar el permiso para esos archivos. Vuelve a seleccionarlos con el selector de Android."
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Borrar biblioteca") },
            text = {
                Text("Se ocultarán ${vm.tracks.size} canciones de Pulsar RM y se vaciará la cola. No se eliminarán los archivos originales del teléfono.")
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearLibrary()
                    confirmClear = false
                    libraryMessage = "Biblioteca vaciada. Los archivos originales siguen en el dispositivo."
                }) { Text("Borrar biblioteca") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancelar") }
            }
        )
    }

    SettingsPage("Biblioteca musical", "Controla qué carpetas y archivos locales aparecen en Pulsar RM.", padding, onBack) {
        SettingsCard("Biblioteca del dispositivo", "Pulsar RM muestra la música de tu teléfono y las carpetas o archivos que añadas.") {
            Text(
                when {
                    vm.libraryLoading -> "Actualizando fuentes musicales…"
                    !hasPermission && !vm.foldersOnly -> "Sin permiso para leer la música del teléfono. Las carpetas y archivos que añadiste siguen disponibles."
                    else -> "${vm.tracks.size} canciones visibles en la biblioteca."
                },
                color = scheme.onSurfaceVariant
            )
            Button(
                onClick = vm::updateLibrary,
                enabled = !vm.libraryLoading,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Text(if (vm.libraryLoading) "Actualizando…" else "Actualizar biblioteca")
            }
            vm.lastLibraryUpdateSummary?.let {
                Text(it, color = scheme.primary, style = MaterialTheme.typography.bodySmall)
            }
        }

        SettingsCard("Find Your Mood · análisis local",
            "Pulsar RM analiza tu música en el teléfono para estimar el ritmo y el ambiente. No sube nada ni usa servicios externos.") {
            ToggleRow(
                "Analizar automáticamente",
                "Analiza poco a poco con la app abierta; se pausa al salir o con el ahorro de batería.",
                vm.analysisAuto,
                vm::changeAnalysisAuto
            )
            Text(
                if (vm.analysisRunning) "Analizando: " + vm.analysisAnalyzed + " de " + vm.tracks.size
                else vm.analysisAnalyzed.toString() + " de " + vm.tracks.size + " canciones analizadas" +
                    (if (vm.analysisFailedCount > 0) " · " + vm.analysisFailedCount + " no se pudieron analizar (archivo dañado o sin acceso)" else "") +
                    (vm.analysisNote?.let { " · $it" } ?: ""),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = vm::startAnalysis,
                    enabled = !vm.analysisRunning && (vm.analysisAnalyzed < vm.tracks.size || vm.analysisFailedCount > 0),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                ) { Text("Analizar ahora") }
                TextButton(onClick = vm::stopAnalysis, enabled = vm.analysisRunning) { Text("Pausar") }
                TextButton(onClick = vm::refreshAnalysis, enabled = !vm.analysisRunning) { Text("Reanalizar") }
            }
            Text(
                "Los BPM son estimados. Los moods solo incluyen canciones que los cumplen.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }

        SettingsCard("Filtros de la biblioteca", "Nunca borran ni modifican tus archivos.") {
            ToggleRow(
                "Ocultar canciones de menos de 1 minuto",
                "Oculta audios cortos (tonos, notas de voz, efectos).",
                vm.hideShortTracks,
                vm::changeHideShortTracks
            )
            ToggleRow(
                "Usar solo las carpetas elegidas",
                "Si está activado, no se incluye el resto de la música del teléfono.",
                vm.foldersOnly,
                vm::changeFoldersOnly
            )
        }

        SettingsCard("Carpetas autorizadas", "Elige carpetas con el selector de Android. Se recuerdan al volver a abrir la app.") {
            vm.libraryProblem?.let { Text(it, color = scheme.primary, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = { folderPicker.launch(null) },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) { Text("Añadir carpeta") }
            if (vm.authorizedFolders.isEmpty()) {
                Text("Todavía no hay carpetas adicionales autorizadas.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else {
                vm.authorizedFolders.forEach { folder ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(folder.name, color = scheme.onBackground, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("Carpeta local autorizada", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = {
                            vm.removeAuthorizedFolder(folder.uri)
                            libraryMessage = "Carpeta retirada. No se borraron sus archivos."
                            vm.updateLibrary()
                        }) { Text("Quitar") }
                    }
                }
            }
        }

        SettingsCard("Importar archivos", "Importa archivos de audio con el selector de Android.") {
            Button(
                onClick = { filePicker.launch(arrayOf("audio/*")) },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) { Text("Importar archivos") }
        }

        SettingsCard("Elementos quitados o no disponibles", "Quitar de la biblioteca solo los oculta en Pulsar RM. Los archivos originales nunca se eliminan desde esta pantalla.") {
            Text(
                "Quitados de la biblioteca: ${vm.ignoredTrackCount} · No disponibles desde la última revisión: ${vm.missingTracks.size}",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TextButton(
                    onClick = vm::restoreIgnoredTracks,
                    enabled = vm.ignoredTrackCount > 0 && !vm.libraryLoading
                ) { Text("Restaurar") }
                TextButton(
                    onClick = {
                        vm.pruneMissingTracks()
                        libraryMessage = "Se retiraron las referencias a archivos no disponibles."
                    },
                    enabled = vm.missingTracks.isNotEmpty()
                ) { Text("Quitar no disponibles") }
            }
        }

        SettingsCard("Borrar biblioteca", "Oculta todas las canciones actuales de Pulsar RM y vacía la cola. No desinstala ni elimina música del dispositivo.") {
            Button(
                onClick = { confirmClear = true },
                enabled = vm.tracks.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError)
            ) { Text("Borrar biblioteca") }
        }

        libraryMessage?.let {
            Text(it, color = scheme.primary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun AboutSettings(version: String, padding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var crashReport by remember { mutableStateOf(CrashDiagnostics.readLastCrash(context)) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf("Comprueba si hay una versión estable publicada en GitHub.") }
    var releaseUrl by remember { mutableStateOf<String?>(null) }
    var releaseNotes by remember { mutableStateOf<String?>(null) }

    SettingsPage("Acerca de", "Información de esta compilación y herramientas de diagnóstico.", padding, onBack) {
        SettingsCard("PulsarRM+") {
            Text("Versión ${version.ifBlank { "desconocida" }}", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold)
            Text("Tu música permanece en tu dispositivo. El icono de la aplicación se mantiene sin cambios.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text(
                "Dispositivo: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SettingsCard("Buscar actualizaciones", "Busca versiones nuevas. La app no instala nada por su cuenta.") {
            Text(updateMessage, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (releaseNotes != null) Text(releaseNotes.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    checkingUpdate = true
                    updateMessage = "Consultando GitHub…"
                    releaseUrl = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { NativeUpdateChecker.check(version) }
                        }
                        result.onSuccess { release ->
                            updateMessage = if (release.isNewer) {
                                "Hay una versión más reciente: ${release.title} (${release.tag})."
                            } else {
                                "No hay una versión más reciente que ${version.ifBlank { "esta compilación" }}. Última publicación: ${release.tag}."
                            }
                            releaseUrl = release.pageUrl
                            releaseNotes = release.notes.takeIf { it.isNotBlank() }
                        }.onFailure { error ->
                            updateMessage = error.message ?: "No se pudo consultar GitHub. Revisa tu conexión."
                        }
                        checkingUpdate = false
                    }
                },
                enabled = !checkingUpdate,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) { Text(if (checkingUpdate) "Buscando…" else "Buscar actualizaciones") }
            if (releaseUrl != null) {
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl)))
                    }.onFailure { Toast.makeText(context, "No se pudo abrir el enlace.", Toast.LENGTH_SHORT).show() }
                }) { Text("Abrir publicación en GitHub") }
            }
        }
        SettingsCard("Diagnóstico", "Si la app se cierra de forma inesperada, aquí se guarda el último error para que puedas copiarlo.") {
            if (crashReport.isBlank()) {
                Text("No hay cierres inesperados registrados.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    crashReport.takeLast(4500),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (crashReport.isNotBlank()) {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Pulsar RM diagnóstico", crashReport))
                            Toast.makeText(context, "Diagnóstico copiado.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = crashReport.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) { Text("Copiar") }
                TextButton(
                    onClick = {
                        CrashDiagnostics.clearLastCrash(context)
                        crashReport = ""
                    },
                    enabled = crashReport.isNotBlank()
                ) { Text("Borrar") }
            }
        }
    }
}

@Composable
private fun ModeOption(label: String, preview: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(15.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(15.dp))
                .background(preview)
                .border(
                    if (selected) BorderStroke(2.dp, scheme.primary) else BorderStroke(1.dp, scheme.outline),
                    RoundedCornerShape(15.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            PulsarStar(Modifier.size(21.dp), if (preview == Color.White) Color(0xFF6D4AE0) else Color(0xFFA78BFA))
        }
        Text(label, color = if (selected) scheme.primary else scheme.onSurfaceVariant, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, style = MaterialTheme.typography.labelMedium)
    }
}
