package com.pulsarrm.nativeplayer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Averigua por dónde está sonando (o sonaría) la música y lo publica en [NativeAudioProcessing.speakerRoute].
 *
 * Distingue entre «dispositivos disponibles» y «salida que reproduce»:
 * - Android 13+ (API 33): `getAudioDevicesForAttributes` devuelve los dispositivos que el sistema usaría ahora mismo
 *   para reproducir música. Es la salida real, no la lista de lo conectado.
 * - Android 7–12: no existe una consulta pública equivalente. Se deduce: si hay alguna salida externa conectada
 *   (cable, USB, Bluetooth, HDMI, audífono médico…) se da por hecho que es la que suena, porque el sistema le da
 *   prioridad al altavoz; si solo hay altavoz integrado, es el altavoz. Puede equivocarse (por ejemplo, con Bluetooth
 *   conectado pero sonando por el altavoz): en ese caso el usuario puede elegir «Siempre» en Ajustes.
 *
 * Si no se puede determinar nada, la ruta queda en UNKNOWN y el modo automático NO aplica el efecto.
 */
object AudioRouteMonitor {
    private const val TAG = "PulsarAudioRoute"

    private var audioManager: AudioManager? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
    }

    @Synchronized
    fun start(context: Context) {
        if (audioManager != null) return
        val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = manager
        runCatching { manager.registerAudioDeviceCallback(callback, mainHandler) }
            .onFailure { Log.w(TAG, "No se pudo vigilar los cambios de salida de audio", it) }
        refresh()
    }

    @Synchronized
    fun stop() {
        val manager = audioManager ?: return
        runCatching { manager.unregisterAudioDeviceCallback(callback) }
        audioManager = null
        NativeAudioProcessing.speakerRoute = SpeakerRoute.UNKNOWN
    }

    /** Vuelve a consultar la salida (al cambiar dispositivos y cada vez que empieza la reproducción). */
    @Synchronized
    fun refresh() {
        val manager = audioManager ?: return
        NativeAudioProcessing.speakerRoute = runCatching { detect(manager) }
            .onFailure { Log.w(TAG, "No se pudo detectar la salida de audio", it) }
            .getOrDefault(SpeakerRoute.UNKNOWN)
    }

    private fun detect(manager: AudioManager): SpeakerRoute {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val playing = manager.getAudioDevicesForAttributes(attributes)
            if (playing.isNotEmpty()) return classify(playing)
        }
        // Android 12 o anterior (o respuesta vacía): se deduce de lo conectado.
        val connected = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        if (connected.isEmpty()) return SpeakerRoute.UNKNOWN
        return classify(connected)
    }

    private fun classify(devices: List<AudioDeviceInfo>): SpeakerRoute {
        if (devices.any { isExternal(it.type) }) return SpeakerRoute.EXTERNAL
        if (devices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || it.type == TYPE_BUILTIN_SPEAKER_SAFE }) {
            return SpeakerRoute.BUILT_IN_SPEAKER
        }
        return SpeakerRoute.UNKNOWN
    }

    /** Todo lo que no sea la electrónica integrada del teléfono cuenta como salida externa. */
    private fun isExternal(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        TYPE_BUILTIN_SPEAKER_SAFE,
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
        AudioDeviceInfo.TYPE_TELEPHONY,
        AudioDeviceInfo.TYPE_BUS,
        AudioDeviceInfo.TYPE_UNKNOWN -> false
        else -> true
    }

    private const val TYPE_BUILTIN_SPEAKER_SAFE = 24 // AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE (API 30)
}
