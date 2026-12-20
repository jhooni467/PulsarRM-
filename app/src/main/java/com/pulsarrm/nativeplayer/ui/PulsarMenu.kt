package com.pulsarrm.nativeplayer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * Menú contextual propio de Pulsar RM. Sustituye al DropdownMenu estándar:
 *  - superficie con profundidad, borde sutil y colores del tema activo (claro, oscuro, AMOLED);
 *  - aparece con opacidad + escala desde el punto de origen y se retira con la misma transición;
 *  - se coloca bajo el botón (o encima si abajo no cabe) y nunca queda cortado por los bordes;
 *  - se cierra al elegir una opción, al tocar fuera o con «atrás» (Popup enfocable).
 *
 * Se usa dentro de un Box que contiene también el botón que lo abre (el ancla).
 */
@Composable
fun PulsarMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val density = LocalDensity.current

    // El menú vive mientras dure su animación de salida.
    val transition = remember { MutableTransitionState(false) }
    transition.targetState = expanded
    if (!transition.currentState && !transition.targetState) return

    // El ancla se mide una vez abierto: si está en la mitad inferior de la pantalla el menú se abre hacia arriba.
    var anchorTopDp by remember { mutableStateOf(0f) }
    val opensUp = anchorTopDp > screenHeight * 0.55f
    val origin = TransformOrigin(1f, if (opensUp) 1f else 0f)

    val marginPx = with(density) { 12.dp.roundToPx() }
    val positionProvider = remember(opensUp, marginPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                // Alineado al borde derecho del botón y limitado a la ventana.
                val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
                val x = (anchorBounds.right - popupContentSize.width).coerceIn(marginPx, maxX)
                val below = anchorBounds.bottom
                val above = anchorBounds.top - popupContentSize.height
                val prefersAbove = opensUp
                val fitsBelow = below + popupContentSize.height <= windowSize.height - marginPx
                val fitsAbove = above >= marginPx
                val rawY = when {
                    prefersAbove && fitsAbove -> above
                    !prefersAbove && fitsBelow -> below
                    fitsBelow -> below
                    fitsAbove -> above
                    else -> below
                }
                val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
                return IntOffset(x, rawY.coerceIn(marginPx, maxY))
            }
        }
    }

    Box(
        modifier
            .size(0.dp)
            .onGloballyPositioned { anchorTopDp = with(density) { it.boundsInWindow().top.toDp().value } }
    )
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        AnimatedVisibility(
            visibleState = transition,
            enter = fadeIn(tween(130)) + scaleIn(tween(180), initialScale = 0.88f, transformOrigin = origin),
            exit = fadeOut(tween(110)) + scaleOut(tween(130), targetScale = 0.92f, transformOrigin = origin)
        ) {
            Surface(
                modifier = Modifier
                    .padding(4.dp)
                    .widthIn(min = 208.dp, max = (screenWidth - 32).coerceAtLeast(208).dp.coerceAtMost(292.dp)),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.2f))
            ) {
                Column(Modifier.padding(vertical = 8.dp, horizontal = 6.dp)) { content() }
            }
        }
    }
}

@Composable
fun PulsarMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    maxLines: Int = 1
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(90), label = "menu-item-press")
    val tint = when {
        !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.4f)
        destructive -> scheme.error
        selected -> scheme.primary
        else -> scheme.onSurface
    }
    Row(
        modifier
            .fillMaxWidth()
            .scale(pressScale)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Text(
            label,
            color = tint,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 14.dp)
        )
    }
}

@Composable
fun PulsarMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 4.dp, horizontal = 10.dp),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
    )
}
