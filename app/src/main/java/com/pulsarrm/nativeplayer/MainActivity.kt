package com.pulsarrm.nativeplayer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.pulsarrm.nativeplayer.ui.AppRoot
import com.pulsarrm.nativeplayer.ui.ExperienceRestartHost
import com.pulsarrm.nativeplayer.ui.PulsarThemeHost

class MainActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels()
    private var hasAudioPermission by mutableStateOf(false)

    private val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshPermission() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hasAudioPermission = isAudioGranted()
        setContent {
            PulsarThemeHost(viewModel) {
                ExperienceRestartHost(viewModel) {
                    AppRoot(
                        vm = viewModel,
                        hasPermission = hasAudioPermission,
                        onRequestPermission = ::requestPermissions,
                        onOpenSystemSettings = ::openSystemSettings
                    )
                }
            }
        }
        if (!hasAudioPermission) requestPermissions()
    }

    override fun onStart() {
        super.onStart()
        viewModel.setScreenVisible(true)
        refreshPermission()
    }

    override fun onResume() {
        super.onResume()
        NativeDisplaySettings.applyRefreshRate(this, viewModel.refreshRateHz)
        // La barra de estado solo se oculta dentro del reproductor grande (ver FullscreenWhileVisible).
        NativeDisplaySettings.applyStatusBarVisibility(this, false)
        viewModel.resync()
    }

    override fun onStop() {
        viewModel.setScreenVisible(false)
        super.onStop()
    }

    private fun isAudioGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED

    private fun refreshPermission() {
        hasAudioPermission = isAudioGranted()
        // Con carpetas elegidas no hace falta el permiso de música: la biblioteca se carga igualmente.
        if (!viewModel.libraryLoaded || (hasAudioPermission && !viewModel.scannedWithPermission && !viewModel.foldersOnly)) {
            viewModel.loadLibrary()
        }
    }

    private fun requestPermissions() {
        val wanted = mutableListOf(audioPermission)
        // Android 13+: sin este permiso la notificación del reproductor no se muestra.
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        permissionLauncher.launch(wanted.toTypedArray())
    }

    private fun openSystemSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        )
    }
}
