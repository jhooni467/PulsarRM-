package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.L10n
import com.pulsarrm.nativeplayer.AppLanguage
import com.pulsarrm.nativeplayer.tr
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

private val settingsDestinations get() = listOf(
    SettingsDestination("personalization", tr("Personalización"), tr("Apariencia y letras"), PulsarIcons.Palette),
    SettingsDestination("player", tr("Reproductor"), tr("Elige el diseño del reproductor completo"), PulsarIcons.GraphicEq),
    SettingsDestination("reproduction", tr("Reproducción"), tr("Entre canciones y temporizador"), PulsarIcons.GraphicEq),
    SettingsDestination("performance", tr("Rendimiento y pantalla"), tr("Transiciones, animaciones y efectos"), PulsarIcons.Tune),
    SettingsDestination("audio", tr("Audio"), tr("Ecualizador y sonido"), PulsarIcons.GraphicEq),
    SettingsDestination("library", tr("Biblioteca musical"), tr("Tu música y actualización de biblioteca"), PulsarIcons.LibraryMusic),
    SettingsDestination("about", tr("Acerca de"), tr("Versión e información de Pulsar RM"), PulsarIcons.Info)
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
            Text(tr("Ajustes"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = scheme.onBackground)
            Text(tr("Cada grupo tiene sus propias opciones."), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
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
                    Icon(PulsarIcons.ChevronRight, contentDescription = tr("Abrir {0}", destination.title), tint = scheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text(tr("PulsarRM+ • tus ajustes se guardan en este dispositivo."), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 7.dp))
        }
    }
}

@Composable
private fun PersonalizationSettings(
    padding: PaddingValues,
    onOpen: (String) -> Unit,
    onBack: () -> Unit
) {
    SettingsPage(tr("Personalización"), tr("Apariencia, letras y experiencias de Pulsar RM."), padding, onBack) {
        PersonalizationDestinationRow(
            title = tr("Apariencia"),
            description = tr("Modo de la app, siete temas de color y estilo del mini reproductor."),
            icon = PulsarIcons.Palette,
            onClick = { onOpen("appearance") }
        )
        PersonalizationDestinationRow(
            title = tr("Letras"),
            description = tr("Fuentes, tamaño, sincronización, duetos y visualización."),
            icon = PulsarIcons.TextFields,
            onClick = { onOpen("lyrics") }
        )
        PersonalizationDestinationRow(
            title = tr("Experiencia"),
            description = tr("Transforma por completo la identidad visual de la app. Disponible: Vinyl."),
            icon = PulsarIcons.AutoAwesome,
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
            Icon(PulsarIcons.ChevronRight, contentDescription = tr("Abrir ") + title, tint = scheme.onSurfaceVariant)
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
                Icon(PulsarIcons.ArrowBack, contentDescription = tr("Volver"), tint = scheme.onBackground)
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
        PulsarSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AppearanceSettings(vm: PlayerViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val activity = LocalContext.current as? android.app.Activity
    SettingsPage(tr("Apariencia"), tr("Personaliza el modo y el color de Pulsar RM."), padding, onBack) {
        SettingsCard(tr("Idioma"), tr("Se aplica al momento y no interrumpe la música.")) {
            AppLanguage.entries.forEach { language ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        if (language != L10n.language) {
                            vm.changeLanguage(language)
                            activity?.recreate()
                        }
                    }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    androidx.compose.material3.RadioButton(selected = language == L10n.language, onClick = null)
                    Text(language.displayName, color = scheme.onBackground)
                }
            }
        }
        LockedByExperienceNotice(vm)
        VisualSettingsLock(vm) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        SettingsCard(tr("Modo de la app"), tr("Elige entre claro, oscuro y AMOLED.")) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ModeOption(tr("Claro"), Color.White, vm.themeMode == ThemeMode.LIGHT, Modifier.weight(1f)) { vm.changeThemeMode(ThemeMode.LIGHT) }
                ModeOption(tr("Oscuro"), Color(0xFF0F0F12), vm.themeMode == ThemeMode.DARK, Modifier.weight(1f)) { vm.changeThemeMode(ThemeMode.DARK) }
                ModeOption("AMOLED", Color.Black, vm.themeMode == ThemeMode.AMOLED, Modifier.weight(1f)) { vm.changeThemeMode(ThemeMode.AMOLED) }
            }
        }
        SettingsCard(tr("Tema de color"), tr("Toca una vista previa para aplicarla.")) {
            ThemeSelector(vm)
        }
        SettingsCard(tr("Mini reproductor"), tr("Material You es sobrio; Glassy es translúcido.")) {
            ChoiceRow(tr("Estilo"), listOf("material" to tr("Material You"), "glassy" to tr("Glassy")), vm.miniPlayerStyle, vm::changeMiniPlayerStyle)
        }
        SettingsCard(tr("Colores de portada"), tr("Usa los colores de la portada de la canción que suena.")) {
            ToggleRow(
                tr("Colores dinámicos de portada"),
                tr("Aplica el color de la portada en toda la app."),
                vm.albumColorExtraction,
                vm::changeAlbumColorExtraction
            )
            ChoiceRow(
                tr("Intensidad"),
                listOf("low" to tr("Baja"), "medium" to tr("Media"), "high" to tr("Fuerte")),
                vm.coverIntensity.key,
                vm::changeCoverIntensity
            )
            Text(
                tr("Cuanto más alta, más presencia tiene el color. AMOLED mantiene el fondo negro. En el reproductor grande, el fondo late con los graves (sin usar el micrófono) si las animaciones están completas."),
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
    SettingsPage(tr("Reproductor"), tr("Elige el diseño y el fondo del reproductor. Canvas y portadas animadas se editan desde el reproductor."), padding, onBack) {
        LockedByExperienceNotice(vm)
        VisualSettingsLock(vm) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

        SettingsCard(tr("Estilo del reproductor completo"), tr("Se aplica al instante.")) {
            ChoiceRow(
                tr("Estilo"),
                listOf("native" to tr("Native"), "original" to tr("Original"), "immersive" to tr("Expandido")),
                vm.playerStyle,
                vm::changePlayerStyle
            )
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
        Text(if (selected) tr("En uso") else tr("Usar"), color = if (selected) scheme.primary else scheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ReproductionSettings(vm: PlayerViewModel, padding: PaddingValues, onBack: () -> Unit) {
    var customMinutesText by rememberSaveable { mutableStateOf("25") }
    val customMinutes = customMinutesText.toIntOrNull()
    val remaining = vm.sleepTimerRemainingMs
    val timerChoices = listOf(
        "0" to tr("Desactivado"),
        "5" to tr("5 min"),
        "10" to tr("10 min"),
        "15" to tr("15 min"),
        "30" to tr("30 min"),
        "45" to tr("45 min"),
        "60" to tr("1 hora"),
        "90" to tr("90 min")
    )
    val selectedTimer = if (vm.sleepTimerEndAtMs > 0L) {
        listOf(5, 10, 15, 30, 45, 60, 90).minByOrNull { minutes ->
            kotlin.math.abs(minutes * 60_000L - remaining)
        }?.toString() ?: "0"
    } else "0"

    val context = LocalContext.current
    SettingsPage(tr("Reproducción"), tr("Continuidad entre canciones y apagado automático."), padding, onBack) {
        SettingsCard(tr("Efectos visuales")) {
            ToggleRow(
                tr("Carátula reactiva al audio"),
                tr("La carátula y el fondo del reproductor grande laten con el bombo y los graves. No usa el micrófono ni cambia el sonido."),
                vm.audioReactive,
                vm::changeAudioReactive
            )
        }
        SettingsCard(tr("Modo juego"), tr("Para escuchar música mientras juegas.")) {
            ToggleRow(
                tr("Que los juegos no pausen la música"),
                tr("La música suena junto al juego aunque este pida el audio. Las llamadas la siguen pausando."),
                vm.gameMode,
                vm::changeGameMode
            )
            if (vm.gameMode) {
                Text(tr("Volumen de la música: {0}%", vm.gameVolume), color = MaterialTheme.colorScheme.onBackground)
                Slider(vm.gameVolume.toFloat(), { vm.changeGameVolume(it.toInt()) }, valueRange = 30f..100f, steps = 13)
            }
        }
        SettingsCard(tr("Segundo plano"), tr("La música sigue al cambiar de app o apagar la pantalla. Algunos teléfonos la cierran para ahorrar batería.")) {
            PulsarTextButton(onClick = {
                runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }) { Text(tr("Abrir ajustes de optimización de batería")) }
            Text(
                tr("Si un juego pide el audio en exclusiva, Android pausa la música; PulsarRM+ respeta esa decisión."),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SettingsCard(tr("Mezcla y transiciones"), tr("Cómo se enlazan las canciones.")) {
            ToggleRow(tr("Reproducción continua"), tr("Enlaza las canciones sin pausas ni silencios."), vm.gaplessPlayback, vm::changeGaplessPlayback)
            ToggleRow(tr("Crossfade"), tr("Mezcla el final de una canción con el principio de la siguiente."), vm.crossfadeEnabled, vm::changeCrossfadeEnabled)
            if (vm.crossfadeEnabled) {
                ChoiceRow(
                    tr("Duración del crossfade"),
                    listOf("1" to "1 s", "2" to "2 s", "3" to "3 s", "4" to "4 s", "5" to "5 s", "6" to "6 s", "8" to "8 s", "10" to "10 s", "12" to "12 s"),
                    vm.crossfadeSeconds.toString()
                ) { vm.changeCrossfadeSeconds(it.toIntOrNull() ?: 4) }
            }
        }
        SettingsCard(tr("Temporizador"), tr("Baja el volumen poco a poco y detiene la música al terminar.")) {
            when (vm.sleepTimerMode) {
                "time" -> Text(
                    tr("Activo • quedan ") + formatDuration(remaining),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                "track" -> Text(
                    tr("Activo • se detendrá al terminar esta canción."),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                else -> Text(tr("Sin temporizador activo."), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            ChoiceRow(tr("Detener después de"), timerChoices, selectedTimer) { value ->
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
                label = { Text(tr("Minutos personalizados (1–480)")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            PulsarButton(
                onClick = { customMinutes?.let(vm::startSleepTimer) },
                enabled = customMinutes != null && customMinutes in 1..480,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) { Text(tr("Iniciar temporizador")) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PulsarTextButton(onClick = vm::startSleepTimerAtTrackEnd) {
                    Text(tr("Al terminar la canción"))
                }
                PulsarTextButton(onClick = { vm.addSleepTimerMinutes(5) }) {
                    Text(if (vm.sleepTimerMode == "time") tr("+5 minutos") else tr("5 minutos"))
                }
            }
            if (vm.sleepTimerMode != "none") {
                PulsarTextButton(onClick = vm::cancelSleepTimer) { Text(tr("Cancelar temporizador")) }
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
    val refreshOptions = listOf("0" to tr("Automático")) + supportedRates.map { it.toString() to tr("{0} Hz", it) }

    SettingsPage(tr("Rendimiento y pantalla"), tr("Ajusta la fluidez, la pantalla y los efectos visuales."), padding, onBack) {
        SettingsCard(tr("Frecuencia de pantalla"), tr("Elige la fluidez de la pantalla. Automático deja que el sistema decida.")) {
            ChoiceRow(
                tr("Tasa de refresco"),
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
                    tr("Tu pantalla no ofrece otras frecuencias. Se usa el modo automático.")
                } else {
                    tr("Disponibles: {0}.", supportedRates.joinToString(" • ") { tr("{0} Hz", it) })
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            ToggleRow(
                tr("Pantalla completa en el reproductor"),
                tr("Oculta la barra de estado en el reproductor grande."),
                vm.hideStatusBar,
                { hidden -> vm.changeHideStatusBar(hidden) }
            )
        }
        SettingsCard(tr("Transiciones de la app"), tr("Controla las animaciones de pantallas, reproductor y cambios de canción.")) {
            ChoiceRow(
                tr("Nivel de animaciones"),
                listOf("FULL" to tr("Completas"), "REDUCED" to tr("Reducidas"), "OFF" to tr("Desactivadas")),
                vm.animationPreference.name
            ) { value -> vm.changeAnimationPreference(AnimationPreference.valueOf(value)) }
            Text(
                when (vm.animationPreference) {
                    AnimationPreference.FULL -> tr("Animaciones completas.")
                    AnimationPreference.REDUCED -> tr("Animaciones breves y discretas.")
                    AnimationPreference.OFF -> tr("Las pantallas cambian sin animaciones.")
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SettingsCard(tr("Efectos visuales")) {
            ToggleRow(tr("Gradientes y efectos"), tr("Activa gradientes y efectos visuales."), vm.visualEffects, vm::changeVisualEffects)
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
    SettingsPage(tr("Audio"), tr("Ecualizador, expansión y ajustes de sonido."), padding, onBack) {
        SettingsCard(tr("Ecualizador"), tr("Ajusta graves, medios y agudos a tu gusto.")) {
            PulsarButton(
                onClick = onOpenEqualizer,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Icon(PulsarIcons.GraphicEq, contentDescription = null)
                Spacer(Modifier.width(7.dp))
                Text(tr("Abrir ecualizador"))
            }
        }
        SettingsCard(tr("Protección de audio"), tr("Evita la distorsión cuando el sonido llega al máximo.")) {
            ToggleRow(
                tr("Limitador de picos"),
                tr("Suaviza los picos más fuertes. No sustituye el cuidado del volumen."),
                vm.limiterEnabled,
                vm::changeLimiterEnabled
            )
        }
        SettingsCard(
            tr("Expansión Speaker"),
            tr("Más anchura y espacio en toda la música con los altavoces de tu teléfono.")
        ) {
            ToggleRow(
                tr("Expansión Speaker"),
                tr("Abre la mezcla completa —instrumentos, percusión, ambiente y voces— sin subir las voces."),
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
                Text(tr("Intensidad • {0}%", vm.speakerExpansionAmount), color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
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
                    PulsarTextButton(
                        onClick = { vm.changeSpeakerExpansionAmount(60) },
                        enabled = vm.speakerExpansionAmount != 60
                    ) { Text(tr("Restablecer 60 %")) }
                }
                ChoiceRow(
                    tr("Cuándo aplicar"),
                    listOf(SpeakerMode.AUTO.key to tr("Solo en el altavoz"), SpeakerMode.ALWAYS.key to tr("Siempre")),
                    vm.speakerExpansionMode.key
                ) { vm.changeSpeakerExpansionMode(SpeakerMode.fromKey(it)) }
                Text(
                    when {
                        vm.speakerExpansionMode == SpeakerMode.ALWAYS ->
                            tr("Se aplica con cualquier salida. Está pensado para el altavoz del teléfono.")
                        route == SpeakerRoute.BUILT_IN_SPEAKER -> tr("Altavoz del teléfono detectado: efecto activo.")
                        route == SpeakerRoute.EXTERNAL -> tr("Estás usando auriculares u otra salida: el efecto está en pausa.")
                        else -> tr("No se pudo detectar la salida. Elige «Siempre» para aplicarlo manualmente.")
                    },
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    tr("Actúa sobre la diferencia entre izquierda y derecha: con un solo altavoz o con salida mono no se aprecia, y dos altavoces tan juntos nunca darán un sonido envolvente real."),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        SettingsCard(
            tr("Expansión estéreo"),
            tr("Amplía el espacio y la sensación de ambiente de tu música.")
        ) {
            ToggleRow(
                tr("Expansión estéreo"),
                if (vm.monoAudio) tr("No se aplica mientras Audio mono está activado.") else tr("Se nota más con auriculares."),
                vm.stereoExpansion,
                vm::changeStereoExpansion
            )
            if (vm.stereoExpansion) {
                Text(tr("Intensidad • {0}%", vm.stereoExpansionAmount), color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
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
                    PulsarTextButton(
                        onClick = { vm.changeStereoExpansionAmount(vm.stereoExpansionAmount - 1) },
                        enabled = !vm.monoAudio && vm.stereoExpansionAmount > 0
                    ) { Text("−1 %") }
                    PulsarTextButton(
                        onClick = { vm.changeStereoExpansionAmount(50) },
                        enabled = !vm.monoAudio && vm.stereoExpansionAmount != 50
                    ) { Text(tr("Restablecer 50 %")) }
                    PulsarTextButton(
                        onClick = { vm.changeStereoExpansionAmount(vm.stereoExpansionAmount + 1) },
                        enabled = !vm.monoAudio && vm.stereoExpansionAmount < 100
                    ) { Text("+1 %") }
                }
                Text(tr("Ganancia lateral"), color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
                ToggleRow(
                    tr("Vincular canales"),
                    tr("Izquierdo y derecho se ajustan a la vez."),
                    vm.lateralLinked,
                    vm::changeLateralLinked
                )
                listOf(true, false).forEach { leftChannel ->
                    val db = if (leftChannel) vm.lateralLeftDb else vm.lateralRightDb
                    val name = if (leftChannel) tr("Canal izquierdo") else tr("Canal derecho")
                    Text("$name • +${"%.1f".format(db)} dB", color = scheme.onBackground)
                    Slider(
                        value = db,
                        onValueChange = { vm.changeLateralGain(leftChannel, it) },
                        enabled = !vm.monoAudio,
                        valueRange = 0f..12f,
                        steps = 23,
                        colors = SliderDefaults.colors(
                            thumbColor = scheme.primary,
                            activeTrackColor = scheme.primary,
                            inactiveTrackColor = scheme.onSurfaceVariant.copy(alpha = 0.22f)
                        )
                    )
                }
                PulsarTextButton(onClick = vm::resetLateralGain, enabled = !vm.monoAudio) { Text(tr("Restablecer valores")) }
                Text(
                    tr("Con un altavoz mono no se aprecia: el efecto actúa sobre la diferencia entre izquierda y derecha."),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        SettingsCard(tr("Canales"), tr("Mono junta ambos canales; el balance mueve el sonido a un lado.")) {
            ToggleRow(
                tr("Audio mono"),
                tr("Junta izquierda y derecha en un solo canal."),
                vm.monoAudio,
                vm::changeMonoAudio
            )
            Spacer(Modifier.height(3.dp))
            Text(tr("Balance izquierda / derecha"), color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
            if (vm.monoAudio) {
                Text(
                    tr("El balance se conserva, pero no se aplica mientras Audio mono está activo."),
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
                Text(tr("Izquierda"), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                Text(
                    when {
                        vm.audioBalance < -2 -> tr("Izq. {0}%", -vm.audioBalance)
                        vm.audioBalance > 2 -> tr("Der. {0}%", vm.audioBalance)
                        else -> tr("Centro")
                    },
                    color = scheme.primary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                )
                Text(tr("Derecha"), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
        }
        SettingsCard(tr("Resumen"), tr("Algunos formatos especiales no admiten estos efectos.")) {
            Text(
                listOf(
                    tr("Limitador: {0}", if (vm.limiterEnabled) tr("sí") else tr("no")),
                    tr("Mono: {0}", if (vm.monoAudio) tr("sí") else tr("no")),
                    tr("Expansión estéreo: {0}", if (vm.stereoExpansion && !vm.monoAudio) "${vm.stereoExpansionAmount}%" else tr("no")),
                    tr("Expansión Speaker: {0}", if (vm.speakerExpansion) "${vm.speakerExpansionAmount}%" else tr("no")),
                    tr("Balance: {0}%", vm.audioBalance)
                ).joinToString(" • "),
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
                .getOrNull().orEmpty().ifBlank { tr("Carpeta musical") }
            if (vm.addAuthorizedFolder(uri, folderName)) {
                libraryMessage = tr("Carpeta autorizada: {0}. Leyendo canciones…", folderName)
                vm.updateLibrary()
            } else {
                libraryMessage = tr("Android no permitió conservar el permiso de esta carpeta.")
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val imported = vm.importMusicFiles(uris)
            libraryMessage = if (imported > 0) {
                tr("{0} archivo(s) importado(s). Actualizando biblioteca…", imported)
            } else {
                tr("No se pudo conservar el permiso para esos archivos. Vuelve a seleccionarlos con el selector de Android.")
            }
        }
    }

    if (confirmClear) {
        PulsarDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("Borrar biblioteca")) },
            text = {
                Text(tr("Se ocultarán {0} canciones de Pulsar RM y se vaciará la cola. No se eliminarán los archivos originales del teléfono.", vm.tracks.size))
            },
            confirmButton = {
                PulsarTextButton(onClick = {
                    vm.clearLibrary()
                    confirmClear = false
                    libraryMessage = tr("Biblioteca vaciada. Los archivos originales siguen en el dispositivo.")
                }) { Text(tr("Borrar biblioteca")) }
            },
            dismissButton = {
                PulsarTextButton(onClick = { confirmClear = false }) { Text(tr("Cancelar")) }
            }
        )
    }

    SettingsPage(tr("Biblioteca musical"), tr("Controla qué carpetas y archivos locales aparecen en Pulsar RM."), padding, onBack) {
        SettingsCard(tr("Biblioteca del dispositivo"), tr("Pulsar RM muestra la música de tu teléfono y las carpetas o archivos que añadas.")) {
            Text(
                when {
                    vm.libraryLoading -> tr("Actualizando fuentes musicales…")
                    !hasPermission && !vm.foldersOnly -> tr("Sin permiso para leer la música del teléfono. Las carpetas y archivos que añadiste siguen disponibles.")
                    else -> tr("{0} canciones visibles en la biblioteca.", vm.tracks.size)
                },
                color = scheme.onSurfaceVariant
            )
            PulsarButton(
                onClick = vm::updateLibrary,
                enabled = !vm.libraryLoading,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) {
                Text(if (vm.libraryLoading) tr("Actualizando…") else tr("Actualizar biblioteca"))
            }
            vm.lastLibraryUpdateSummary?.let {
                Text(it, color = scheme.primary, style = MaterialTheme.typography.bodySmall)
            }
        }

        SettingsCard(tr("Find Your Mood • análisis local"),
            tr("Pulsar RM analiza tu música en el teléfono para estimar el ritmo y el ambiente. No sube nada ni usa servicios externos.")) {
            ToggleRow(
                tr("Analizar automáticamente"),
                tr("Analiza poco a poco con la app abierta; se pausa al salir o con el ahorro de batería."),
                vm.analysisAuto,
                vm::changeAnalysisAuto
            )
            Text(
                if (vm.analysisRunning) tr("Analizando: ") + vm.analysisAnalyzed + tr(" de ") + vm.tracks.size
                else vm.analysisAnalyzed.toString() + tr(" de ") + vm.tracks.size + tr(" canciones analizadas") +
                    (if (vm.analysisFailedCount > 0) " • " + vm.analysisFailedCount + tr(" no se pudieron analizar (archivo dañado o sin acceso)") else "") +
                    (vm.analysisNote?.let { " • $it" } ?: ""),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PulsarButton(
                    onClick = vm::startAnalysis,
                    enabled = !vm.analysisRunning && (vm.analysisAnalyzed < vm.tracks.size || vm.analysisFailedCount > 0),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                ) { Text(tr("Analizar ahora")) }
                PulsarTextButton(onClick = vm::stopAnalysis, enabled = vm.analysisRunning) { Text(tr("Pausar")) }
                PulsarTextButton(onClick = vm::refreshAnalysis, enabled = !vm.analysisRunning) { Text(tr("Reanalizar")) }
            }
            Text(
                tr("Los BPM son estimados. Los moods solo incluyen canciones que los cumplen."),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }

        BackupCard(vm)

        SettingsCard(tr("Filtros de la biblioteca"), tr("Nunca borran ni modifican tus archivos.")) {
            ToggleRow(
                tr("Ocultar canciones de menos de 1 minuto"),
                tr("Oculta audios cortos (tonos, notas de voz, efectos)."),
                vm.hideShortTracks,
                vm::changeHideShortTracks
            )
            ToggleRow(
                tr("Usar solo las carpetas elegidas"),
                tr("Si está activado, no se incluye el resto de la música del teléfono."),
                vm.foldersOnly,
                vm::changeFoldersOnly
            )
        }

        SettingsCard(tr("Carpetas autorizadas"), tr("Elige carpetas con el selector de Android. Se recuerdan al volver a abrir la app.")) {
            vm.libraryProblem?.let { Text(it, color = scheme.primary, style = MaterialTheme.typography.bodySmall) }
            PulsarButton(
                onClick = { folderPicker.launch(null) },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) { Text(tr("Añadir carpeta")) }
            if (vm.authorizedFolders.isEmpty()) {
                Text(tr("Todavía no hay carpetas adicionales autorizadas."), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else {
                vm.authorizedFolders.forEach { folder ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(folder.name, color = scheme.onBackground, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(tr("Carpeta local autorizada"), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        PulsarTextButton(onClick = {
                            vm.removeAuthorizedFolder(folder.uri)
                            libraryMessage = tr("Carpeta retirada. No se borraron sus archivos.")
                            vm.updateLibrary()
                        }) { Text(tr("Quitar")) }
                    }
                }
            }
        }

        SettingsCard(tr("Importar archivos"), tr("Importa archivos de audio con el selector de Android.")) {
            PulsarButton(
                onClick = { filePicker.launch(arrayOf("audio/*")) },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
            ) { Text(tr("Importar archivos")) }
        }

        SettingsCard(tr("Elementos quitados o no disponibles"), tr("Quitar de la biblioteca solo los oculta en Pulsar RM. Los archivos originales nunca se eliminan desde esta pantalla.")) {
            Text(
                tr("Quitados de la biblioteca: {0} • No disponibles desde la última revisión: {1}", vm.ignoredTrackCount, vm.missingTracks.size),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                PulsarTextButton(
                    onClick = vm::restoreIgnoredTracks,
                    enabled = vm.ignoredTrackCount > 0 && !vm.libraryLoading
                ) { Text(tr("Restaurar")) }
                PulsarTextButton(
                    onClick = {
                        vm.pruneMissingTracks()
                        libraryMessage = tr("Se retiraron las referencias a archivos no disponibles.")
                    },
                    enabled = vm.missingTracks.isNotEmpty()
                ) { Text(tr("Quitar no disponibles")) }
            }
        }

        SettingsCard(tr("Borrar biblioteca"), tr("Oculta todas las canciones actuales de Pulsar RM y vacía la cola. No desinstala ni elimina música del dispositivo.")) {
            PulsarButton(
                onClick = { confirmClear = true },
                enabled = vm.tracks.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError)
            ) { Text(tr("Borrar biblioteca")) }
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
    var updateMessage by remember { mutableStateOf(tr("Comprueba si hay una versión estable publicada en GitHub.")) }
    var releaseUrl by remember { mutableStateOf<String?>(null) }
    var releaseNotes by remember { mutableStateOf<String?>(null) }

    SettingsPage(tr("Acerca de"), tr("Información de esta compilación y herramientas de diagnóstico."), padding, onBack) {
        SettingsCard(tr("PulsarRM+")) {
            Text(tr("Versión {0}", version.ifBlank { tr("desconocida") }), color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold)
            Text(tr("Tu música permanece en tu dispositivo. El icono de la aplicación se mantiene sin cambios."), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text(
                tr("Dispositivo: {0} {1} • Android {2} (API {3})", android.os.Build.MANUFACTURER, android.os.Build.MODEL, android.os.Build.VERSION.RELEASE, android.os.Build.VERSION.SDK_INT),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SettingsCard(tr("Buscar actualizaciones"), tr("Busca versiones nuevas. La app no instala nada por su cuenta.")) {
            Text(updateMessage, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (releaseNotes != null) Text(releaseNotes.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            PulsarButton(
                onClick = {
                    checkingUpdate = true
                    updateMessage = tr("Consultando GitHub…")
                    releaseUrl = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { NativeUpdateChecker.check(version) }
                        }
                        result.onSuccess { release ->
                            updateMessage = if (release.isNewer) {
                                tr("Hay una versión más reciente: {0} ({1}).", release.title, release.tag)
                            } else {
                                tr("No hay una versión más reciente que {0}. Última publicación: {1}.", version.ifBlank { tr("esta compilación") }, release.tag)
                            }
                            releaseUrl = release.pageUrl
                            releaseNotes = release.notes.takeIf { it.isNotBlank() }
                        }.onFailure { error ->
                            updateMessage = error.message ?: tr("No se pudo consultar GitHub. Revisa tu conexión.")
                        }
                        checkingUpdate = false
                    }
                },
                enabled = !checkingUpdate,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) { Text(if (checkingUpdate) tr("Buscando…") else tr("Buscar actualizaciones")) }
            if (releaseUrl != null) {
                PulsarTextButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl)))
                    }.onFailure { Toast.makeText(context, tr("No se pudo abrir el enlace."), Toast.LENGTH_SHORT).show() }
                }) { Text(tr("Abrir publicación en GitHub")) }
            }
        }
        SettingsCard(tr("Diagnóstico"), tr("Si la app se cierra de forma inesperada, aquí se guarda el último error para que puedas copiarlo.")) {
            if (crashReport.isBlank()) {
                Text(tr("No hay cierres inesperados registrados."), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    crashReport.takeLast(4500),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PulsarButton(
                    onClick = {
                        if (crashReport.isNotBlank()) {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(tr("Pulsar RM diagnóstico"), crashReport))
                            Toast.makeText(context, tr("Diagnóstico copiado."), Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = crashReport.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) { Text(tr("Copiar")) }
                PulsarTextButton(
                    onClick = {
                        CrashDiagnostics.clearLastCrash(context)
                        crashReport = ""
                    },
                    enabled = crashReport.isNotBlank()
                ) { Text(tr("Borrar")) }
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

/** Guardar o traer los datos de la app (no incluye los archivos de música). */
@Composable
private fun BackupCard(vm: PlayerViewModel) {
    val export = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/x-tar")
    ) { uri -> if (uri != null) vm.exportBackup(uri) }
    val import = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.importBackup(uri) }
    SettingsCard(tr("Copia de seguridad"), tr("Ajustes, listas, favoritos y estadísticas. No incluye los archivos de música.")) {
        PulsarTextButton(onClick = { export.launch("PulsarRM-copia.tar") }) { Text(tr("Exportar datos")) }
        PulsarTextButton(onClick = { import.launch(arrayOf("*/*")) }) { Text(tr("Importar datos (reemplaza los actuales)")) }
        vm.backupMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (vm.restartNeeded) {
            PulsarTextButton(onClick = { android.os.Process.killProcess(android.os.Process.myPid()) }) { Text(tr("Cerrar la app")) }
        }
    }
}
