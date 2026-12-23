package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private data class LibraryOption(val value: Int, val label: String, val icon: ImageVector)

private val FILTER_OPTIONS get() = listOf(
    LibraryOption(0, tr("Todas"), Icons.Rounded.LibraryMusic),
    LibraryOption(1, tr("Favoritas"), Icons.Rounded.Favorite),
    LibraryOption(2, tr("Escuchadas"), Icons.Rounded.History),
    LibraryOption(3, tr("Más escuchadas"), Icons.Rounded.TrendingUp)
)

private val SORT_OPTIONS get() = listOf(
    LibraryOption(0, tr("Título"), Icons.Rounded.SortByAlpha),
    LibraryOption(1, tr("Artista"), Icons.Rounded.Person),
    LibraryOption(2, tr("Añadidas"), Icons.Rounded.Schedule)
)

/**
 * Ventana de filtros y orden de «Tu biblioteca». Conserva exactamente las mismas opciones que antes
 * (Todas, Favoritas, Escuchadas, Más escuchadas · Título, Artista, Añadidas); solo cambia cómo se presentan.
 * El orden solo aplica a «Todas» y «Favoritas», igual que en la versión anterior.
 */
@Composable
fun LibraryOptionsPopup(
    filter: Int,
    sort: Int,
    onFilterChange: (Int) -> Unit,
    onSortChange: (Int) -> Unit,
    onDismissed: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    // Mantiene la ventana viva mientras dura la animación de salida.
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }
    LaunchedEffect(visibility.currentState, visibility.targetState) {
        if (!visibility.currentState && !visibility.targetState) onDismissed()
    }
    val sortEnabled = filter == 0 || filter == 1

    Dialog(
        onDismissRequest = { visibility.targetState = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { visibility.targetState = false },
            contentAlignment = Alignment.TopEnd
        ) {
            AnimatedVisibility(
                visibleState = visibility,
                enter = fadeIn(tween(160)) +
                    scaleIn(tween(200), initialScale = 0.92f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)) +
                    slideInVertically(tween(200)) { -it / 12 },
                exit = fadeOut(tween(120)) +
                    scaleOut(tween(140), targetScale = 0.94f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)) +
                    slideOutVertically(tween(140)) { -it / 14 }
            ) {
                Surface(
                    modifier = Modifier
                        .padding(top = 112.dp, end = 16.dp, start = 16.dp)
                        .widthIn(max = 340.dp)
                        .fillMaxWidth()
                        // Evita que un toque dentro de la tarjeta cierre la ventana.
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { },
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surface.copy(alpha = 0.94f),
                    tonalElevation = 8.dp,
                    shadowElevation = 14.dp,
                    border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.18f))
                ) {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                    ) {
                        SectionLabel(tr("Filtrar biblioteca"))
                        FILTER_OPTIONS.forEach { option ->
                            OptionRow(option, selected = filter == option.value, enabled = true) {
                                onFilterChange(option.value)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = scheme.outline.copy(alpha = 0.2f), modifier = Modifier.padding(horizontal = 8.dp))
                        Spacer(Modifier.height(8.dp))
                        SectionLabel(tr("Ordenar por"))
                        SORT_OPTIONS.forEach { option ->
                            OptionRow(option, selected = sortEnabled && sort == option.value, enabled = sortEnabled) {
                                onSortChange(option.value)
                            }
                        }
                        if (!sortEnabled) {
                            Text(
                                tr("En «Escuchadas» y «Más escuchadas» el orden lo marca tu historial."),
                                fontSize = 11.sp,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { visibility.targetState = false }) { Text(tr("Listo")) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        fontSize = 11.sp,
        letterSpacing = 1.6.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 6.dp)
    )
}

@Composable
private fun OptionRow(option: LibraryOption, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tint = when {
        !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.4f)
        selected -> scheme.primary
        else -> scheme.onSurface
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) scheme.primary.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(option.icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Text(
            option.label,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f).padding(start = 14.dp)
        )
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = tr("Seleccionado"), tint = scheme.primary, modifier = Modifier.size(19.dp))
        }
    }
}
