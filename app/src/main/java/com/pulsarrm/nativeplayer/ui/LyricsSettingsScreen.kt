package com.pulsarrm.nativeplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Remove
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

    SettingsPage("Letras", "Todas las opciones de letras, en un solo lugar.", padding, onBack) {
        SettingsCard("Texto") {
            val fonts = buildList {
                add("pulsar" to "Pulsar"); add("serif" to "Serif"); add("mono" to "Mono"); add("cursive" to "Cursiva")
                if (vm.customLyricsFontPath != null) add("custom" to "Propia")
            }
            ChoiceRow("Tipografía", fonts, vm.lyricFont, vm::changeLyricFont)
            ChoiceRow("Tamaño", listOf("small" to "Pequeño", "medium" to "Medio", "large" to "Grande"), vm.lyricSize, vm::changeLyricSize)
            ChoiceRow("Espaciado", listOf("compact" to "Compacto", "normal" to "Normal", "wide" to "Amplio"), vm.lyricSpacing, vm::changeLyricSpacing)
        }
        SettingsCard("Visualización") {
            ChoiceRow("Modo", listOf("sync" to "Sincronizada", "plain" to "Texto normal"), vm.lyricsViewMode, vm::changeLyricsViewMode)
            ToggleRow("Desplazamiento automático", "La línea que suena se mantiene arriba sin tocar la pantalla.", vm.lyricsAutoScroll, vm::changeLyricsAutoScroll)
            ToggleRow("Atenuar otras líneas", "Baja la opacidad de las líneas que no suenan.", vm.lyricsBlur, vm::changeLyricsBlur)
            ToggleRow("Duetos a dos lados", "Separa las voces: la principal a la izquierda y la invitada a la derecha.", vm.lyricsDuet, vm::changeLyricsDuet)
        }
        SettingsCard("Fondo y pantalla") {
            ChoiceRow("Fondo de letras", listOf("theme" to "Del tema", "cover" to "Portada difuminada"), vm.lyricsBackgroundMode, vm::changeLyricsBackgroundMode)
            ToggleRow("Mantener pantalla encendida", "Evita que la pantalla se apague mientras ves las letras.", vm.keepLyricsScreenOn, vm::changeKeepLyricsScreenOn)
        }
        SettingsCard(
            "Sincronización",
            if (track != null) "Desfase de la canción actual: ${track.title}." else "Reproduce una canción para ajustar su desfase."
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = track != null, onClick = { saveOffset(offsetMs - 100L) }) {
                    Icon(Icons.Default.Remove, contentDescription = "Retrasar la letra")
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        String.format(java.util.Locale.getDefault(), "%.2f s", offsetMs / 1000f),
                        color = scheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Desfase de la letra", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                IconButton(enabled = track != null, onClick = { saveOffset(offsetMs + 100L) }) {
                    Icon(Icons.Default.Add, contentDescription = "Adelantar la letra")
                }
                IconButton(enabled = track != null, onClick = { saveOffset(0L) }) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Restablecer desfase")
                }
            }
        }
        SettingsCard("Fuente personalizada", "Importa una fuente TTF u OTF. Se copia al almacenamiento privado de Pulsar RM y aparece como «Propia».") {
            Text(
                vm.customLyricsFontName ?: "No hay ninguna fuente personalizada importada.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream")) },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary)
                ) { Text("Importar fuente") }
                if (vm.customLyricsFontPath != null) {
                    TextButton(onClick = vm::removeCustomLyricsFont) { Text("Quitar") }
                }
            }
            fontMessage?.let { Text(it, color = scheme.primary, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
