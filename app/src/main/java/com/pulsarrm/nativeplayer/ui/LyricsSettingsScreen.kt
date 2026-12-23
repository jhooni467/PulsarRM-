package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.PlayerViewModel

/**
 * Única pantalla de ajustes de letras. Se abre tanto desde Ajustes → Letras como desde la pantalla de
 * letras (⋮ → Configurar letras), de modo que cada opción existe en un solo lugar.
 */
@Composable
internal fun LyricsSettingsScreen(vm: PlayerViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var fontMessage by remember { mutableStateOf<String?>(null) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importCustomLyricsFont(context, uri) { fontMessage = it }
    }
    val track = vm.currentTrack
    val offsetPrefs = remember(context) { context.getSharedPreferences("pulsar_lyrics", 0) }
    var offsetMs by remember(track?.id) {
        mutableLongStateOf(if (track != null) offsetPrefs.getLong("offset_${track.id}", 0L) else 0L)
    }
    fun saveOffset(value: Long) {
        val id = track?.id ?: return
        offsetMs = value
        if (value == 0L) offsetPrefs.edit().remove("offset_$id").apply()
        else offsetPrefs.edit().putLong("offset_$id", value).apply()
    }

    SettingsPage(tr("Letras"), tr("Todas las opciones de letras, en un solo lugar."), padding, onBack) {
        SettingsCard(tr("Texto")) {
            val fonts = buildList {
                add("pulsar" to tr("Pulsar")); add("serif" to tr("Serif")); add("mono" to tr("Mono")); add("cursive" to tr("Cursiva"))
                if (vm.customLyricsFontPath != null) add("custom" to tr("Propia"))
            }
            ChoiceRow(tr("Tipografía"), fonts, vm.lyricFont, vm::changeLyricFont)
            ChoiceRow(tr("Tamaño"), listOf("small" to tr("Pequeño"), "medium" to tr("Medio"), "large" to tr("Grande")), vm.lyricSize, vm::changeLyricSize)
            ChoiceRow(tr("Espaciado"), listOf("compact" to tr("Compacto"), "normal" to tr("Normal"), "wide" to tr("Amplio")), vm.lyricSpacing, vm::changeLyricSpacing)
        }
        SettingsCard(tr("Visualización")) {
            ChoiceRow(tr("Modo"), listOf("sync" to tr("Sincronizada"), "plain" to tr("Texto normal")), vm.lyricsViewMode, vm::changeLyricsViewMode)
            ToggleRow(tr("Desplazamiento automático"), tr("La línea que suena se mantiene arriba sin tocar la pantalla."), vm.lyricsAutoScroll, vm::changeLyricsAutoScroll)
            ToggleRow(tr("Atenuar otras líneas"), tr("Baja la opacidad de las líneas que no suenan."), vm.lyricsBlur, vm::changeLyricsBlur)
            ToggleRow(tr("Duetos a dos lados"), tr("Separa las voces: la principal a la izquierda y la invitada a la derecha."), vm.lyricsDuet, vm::changeLyricsDuet)
        }
        SettingsCard(tr("Fondo y pantalla")) {
            ChoiceRow(tr("Fondo de letras"), listOf("theme" to tr("Del tema"), "cover" to tr("Portada difuminada")), vm.lyricsBackgroundMode, vm::changeLyricsBackgroundMode)
            ToggleRow(tr("Mantener pantalla encendida"), tr("Evita que la pantalla se apague mientras ves las letras."), vm.keepLyricsScreenOn, vm::changeKeepLyricsScreenOn)
        }
        SettingsCard(
            tr("Sincronización"),
            if (track != null) tr("Desfase de la canción actual: {0}.", track.title) else tr("Reproduce una canción para ajustar su desfase.")
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = track != null, onClick = { saveOffset(offsetMs - 100L) }) {
                    Icon(Icons.Rounded.Remove, contentDescription = tr("Retrasar la letra"))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        String.format(java.util.Locale.getDefault(), "%.2f s", offsetMs / 1000f),
                        color = scheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(tr("Desfase de la letra"), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(enabled = track != null, onClick = { saveOffset(offsetMs + 100L) }) {
                    Icon(Icons.Rounded.Add, contentDescription = tr("Adelantar la letra"))
                }
                IconButton(enabled = track != null, onClick = { saveOffset(0L) }) {
                    Icon(Icons.Rounded.CenterFocusStrong, contentDescription = tr("Restablecer desfase"))
                }
            }
        }
        SettingsCard(tr("Fuente personalizada"), tr("Importa una fuente TTF u OTF. Se copia al almacenamiento privado de Pulsar RM y aparece como «Propia».")) {
            Text(
                vm.customLyricsFontName ?: tr("No hay ninguna fuente personalizada importada."),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream")) },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                ) { Text(tr("Importar fuente")) }
                if (vm.customLyricsFontPath != null) {
                    TextButton(onClick = vm::removeCustomLyricsFont) { Text(tr("Quitar")) }
                }
            }
            fontMessage?.let { Text(it, color = scheme.primary, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
