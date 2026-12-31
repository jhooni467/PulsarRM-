package com.pulsarrm.nativeplayer.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

/** Superficie común de diálogos y menús: fondo del tema, brillo superior del color de acento y borde de luz. */
@Composable
private fun Modifier.pulsarSurface(shape: Shape): Modifier {
    val scheme = MaterialTheme.colorScheme
    return shadow(22.dp, shape, spotColor = scheme.primary).clip(shape).background(scheme.surface)
        .background(Brush.verticalGradient(listOf(scheme.primary.copy(alpha = 0.16f), Color.Transparent)))
        .border(1.dp, Brush.verticalGradient(listOf(scheme.primary.copy(alpha = 0.35f), Color.Transparent)), shape)
}

@Composable
fun PulsarDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest) {
        Column(
            Modifier.fillMaxWidth().pulsarSurface(RoundedCornerShape(30.dp)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
                title?.let {
                    CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)) { it() }
                }
                text?.let { Box(Modifier.weight(1f, fill = false)) { it() } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}

@Composable
fun PulsarMenuItem(text: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            LocalTextStyle provides MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
        ) { text() }
    }
}

/** Botón secundario: pastilla teñida con el color de acento. */
@Composable
fun PulsarTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier.alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(16.dp)).background(primary.copy(alpha = 0.13f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(
            LocalContentColor provides primary,
            LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
        ) { content() }
    }
}

@Composable
fun PulsarButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(18.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        enabled = enabled,
        shape = shape,
        colors = colors,
        border = BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent))),
        contentPadding = contentPadding,
        content = content
    )
}

@Composable
fun PulsarSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val x by animateDpAsState(if (checked) 24.dp else 4.dp, label = "interruptor")
    Box(
        modifier.alpha(if (enabled) 1f else 0.4f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 9.dp).size(width = 54.dp, height = 30.dp).clip(RoundedCornerShape(50))
            .background(if (checked) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.28f)),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.offset(x = x).size(if (checked) 26.dp else 22.dp).clip(CircleShape).background(if (checked) scheme.onPrimary else scheme.onSurface))
    }
}
