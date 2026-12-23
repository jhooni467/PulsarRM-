package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.NativeAudioEqualizer

@Composable
fun EqualizerScreen(onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val eq = NativeAudioEqualizer

    LazyColumn(
        Modifier.fillMaxSize().screenInsetsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Volver"), tint = scheme.onBackground)
                }
                Column(Modifier.weight(1f)) {
                    Text(tr("Ecualizador"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = scheme.onBackground)
                    Text(
                        if (eq.available && eq.softwareMode) tr("Ecualizador de Pulsar RM")
                        else if (eq.available) tr("Ecualizador del teléfono")
                        else tr("Comprobando compatibilidad…"),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(checked = eq.enabled, onCheckedChange = eq::setEffectEnabled, enabled = eq.available)
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = scheme.primary)
                        Spacer(Modifier.padding(start = 5.dp))
                        Text(tr("Personalización de sonido"), color = scheme.onBackground, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        tr("Los cambios se aplican al instante. Las bandas dependen de tu teléfono."),
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (eq.softwareMode) {
                        Text(
                            tr("Tu teléfono no pudo activar su ecualizador (") +
                                (eq.systemNote ?: tr("motivo desconocido")) +
                                tr("). Pulsar RM usa su propio ecualizador de 10 bandas."),
                            color = scheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Button(
                            onClick = eq::retry,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.surfaceContainerHigh,
                                contentColor = scheme.onBackground
                            )
                        ) { Text(tr("Probar el ecualizador del teléfono")) }
                    }
                    if (!eq.available) {
                        Text(
                            eq.unavailableReason ?: tr("El ecualizador aún no está disponible. Reproduce una canción y vuelve a intentarlo."),
                            color = scheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Button(
                            onClick = eq::retry,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.surfaceContainerHigh,
                                contentColor = scheme.onBackground
                            )
                        ) { Text(tr("Reintentar")) }
                    }
                }
            }
        }

        if (eq.available) {
            item {
                Text(tr("Presets"), style = MaterialTheme.typography.titleMedium, color = scheme.onBackground, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(9.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(eq.presetNames) { preset ->
                        PillChip(tr(preset), selected = false, onClick = { eq.applyPreset(preset) })
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Bandas de frecuencia"), style = MaterialTheme.typography.titleMedium, color = scheme.onBackground, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(tr("{0} bandas", eq.bands.size), color = scheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }

            items(eq.bands, key = { it.index }) { band ->
                val sign = if (band.levelDb > 0) "+" else ""
                val levelText = sign + "%.1f dB".format(band.levelDb)
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(band.label, color = scheme.onBackground, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(levelText, color = scheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = band.levelDb,
                        onValueChange = { eq.setBandLevel(band.index, it) },
                        valueRange = eq.minDb..eq.maxDb,
                        enabled = eq.enabled,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Button(
                    onClick = eq::reset,
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onBackground),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                    Spacer(Modifier.padding(start = 4.dp))
                    Text(tr("Restablecer"))
                }
            }
        }
    }
}
