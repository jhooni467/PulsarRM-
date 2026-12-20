package com.pulsarrm.nativeplayer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.ArtSize
import com.pulsarrm.nativeplayer.MusicTrack

/** Fondo compartido para reproductor y letras: la portada se desenfoca aquí, nunca en la portada principal. */
@Composable
fun ArtworkBackdrop(track: MusicTrack?, modifier: Modifier = Modifier) {
    val art = rememberArtwork(track, ArtSize.LARGE)
    val scheme = MaterialTheme.colorScheme
    if (!LocalVisualEffects.current) {
        Box(modifier.fillMaxSize().background(scheme.background))
        return
    }
    Box(modifier.fillMaxSize().background(scheme.background)) {
        AnimatedContent(
            targetState = art,
            transitionSpec = {
                fadeIn(tween(460)) togetherWith fadeOut(tween(380))
            },
            label = "artwork-backdrop-transition"
        ) { currentArt ->
            val image = remember(currentArt) { currentArt?.bitmap?.asImageBitmap() }
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(44.dp).graphicsLayer { alpha = 0.42f }
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to scheme.background.copy(alpha = 0.72f),
                    0.42f to scheme.background.copy(alpha = 0.78f),
                    1f to scheme.background.copy(alpha = 0.94f)
                )
            )
        )
    }
}
