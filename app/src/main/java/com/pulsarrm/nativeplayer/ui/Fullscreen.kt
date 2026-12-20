package com.pulsarrm.nativeplayer.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import com.pulsarrm.nativeplayer.NativeDisplaySettings

/**
 * Oculta la barra de estado mientras esta composición está visible y la restaura al salir.
 * Se usa únicamente en el reproductor grande; el resto de pantallas no se ven afectadas.
 */
@Composable
fun FullscreenWhileVisible(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled, view) {
        val activity = generateSequence<Context>(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        if (enabled && activity != null) NativeDisplaySettings.applyStatusBarVisibility(activity, true)
        onDispose {
            if (enabled && activity != null) NativeDisplaySettings.applyStatusBarVisibility(activity, false)
        }
    }
}
