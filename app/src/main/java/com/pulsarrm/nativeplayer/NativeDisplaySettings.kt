package com.pulsarrm.nativeplayer

import android.app.Activity
import android.view.WindowManager
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.abs

/** Applies only display modes actually reported by the current physical display. */
object NativeDisplaySettings {
    fun supportedRefreshRates(activity: Activity): List<Int> =
        runCatching {
            val display = activity.windowManager.defaultDisplay
            val currentMode = display.mode
            display.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .map { it.refreshRate.toInt() }
                .filter { it in 30..240 }
                .distinct()
                .sorted()
        }.getOrDefault(emptyList())

    fun applyRefreshRate(activity: Activity, refreshRateHz: Int): Boolean {
        val window = activity.window
        val params = window.attributes
        if (refreshRateHz <= 0) {
            params.preferredDisplayModeId = 0
            window.attributes = params
            return true
        }

        val mode = runCatching {
            val display = activity.windowManager.defaultDisplay
            val currentMode = display.mode
            display.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight &&
                        abs(it.refreshRate - refreshRateHz) < 0.75f
                }
                .minByOrNull { abs(it.refreshRate - refreshRateHz) }
        }.getOrNull() ?: return false

        params.preferredDisplayModeId = mode.modeId
        window.attributes = params
        return true
    }

    fun applyStatusBarVisibility(activity: Activity, hidden: Boolean) {
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        if (hidden) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }
}
