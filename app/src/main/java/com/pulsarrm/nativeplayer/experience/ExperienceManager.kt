package com.pulsarrm.nativeplayer.experience

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Administrador de Experiencias. Está separado de los temas originales: no los modifica nunca.
 *
 * - **Activar** una experiencia guarda antes una copia de la configuración visual principal ([visualKeys] de
 *   [mainPrefs]) y suspende los temas y personalizaciones originales: la interfaz resuelve su aspecto con la
 *   experiencia y el ViewModel ignora los cambios de los ajustes visuales originales mientras esté activa.
 * - **Desactivar** devuelve la copia guardada a los ajustes principales y avisa con [onMainVisualsRestored] para que el
 *   ViewModel la relea. Los ajustes de la experiencia NO se borran.
 * - Los ajustes de cada experiencia se guardan por separado ([ExperienceStore]) y [resetSettings] solo limpia los de
 *   la experiencia indicada.
 *
 * Solo toca la capa visual: nunca la biblioteca, las listas, el historial, los metadatos, las letras, el ecualizador,
 * el motor de reproducción, la cola ni los permisos.
 */
class ExperienceManager(
    context: Context,
    private val mainPrefs: SharedPreferences,
    private val visualKeys: Set<String>,
    private val onMainVisualsRestored: () -> Unit
) {
    private val store = ExperienceStore(context)

    /** true = Experiencias está activo (y hay una experiencia válida seleccionada). */
    var enabled by mutableStateOf(store.enabled && ExperienceCatalog.byId(store.selectedId) != null)
        private set

    /** Experiencia seleccionada (se conserva al desactivar para poder recuperarla). */
    var selectedId by mutableStateOf(store.selectedId?.takeIf { ExperienceCatalog.byId(it) != null })
        private set

    var lastUsedId by mutableStateOf(store.lastUsedId?.takeIf { ExperienceCatalog.byId(it) != null })
        private set

    /** Sube cada vez que se activa o desactiva una experiencia: la interfaz se reconstruye una vez (reinicio visual). */
    var epoch by mutableIntStateOf(0)
        private set

    /** La experiencia que está aplicándose ahora mismo, o null si se usa el estilo principal. */
    val active: ExperienceDefinition?
        get() = if (enabled) ExperienceCatalog.byId(selectedId) else null

    val isActive: Boolean get() = active != null

    // ---- Cambio controlado ----

    /**
     * Cambio pendiente de aplicar. El anfitrión de la interfaz (ExperienceRestartHost) vela la pantalla con un fundido,
     * ejecuta el cambio y la reconstruye, para que no haya parpadeos ni estados a medias. La reproducción no se toca.
     */
    var pendingSwitch by mutableStateOf<(() -> Unit)?>(null)
        private set

    fun requestSwitch(block: () -> Unit) {
        if (pendingSwitch == null) pendingSwitch = block
    }

    fun finishSwitch() {
        pendingSwitch = null
    }

    // ---- Activación y desactivación ----

    /** Activa [id]. Devuelve false (sin cambiar nada) si no es una experiencia disponible. */
    fun activate(id: String): Boolean {
        if (ExperienceCatalog.byId(id) == null) return false
        // La copia se toma solo al venir del estilo principal: cambiar entre experiencias no la sobrescribe.
        if (!enabled) store.saveSnapshot(mainPrefs, visualKeys)
        store.saveActivation(id)
        selectedId = id
        lastUsedId = id
        enabled = true
        epoch += 1
        return true
    }

    /** Vuelve al estilo principal: recupera la copia guardada. Los ajustes de la experiencia se conservan. */
    fun deactivate() {
        if (!enabled) return
        store.enabled = false
        store.restoreSnapshot(mainPrefs, visualKeys)
        enabled = false
        onMainVisualsRestored()
        epoch += 1
    }

    // ---- Ajustes por experiencia ----

    /** Ajustes tipados de Vinyl. */
    val vinyl: VinylSettings by lazy { VinylSettings(this) }

    private var settingsVersion by mutableIntStateOf(0)

    fun getSetting(experienceId: String, key: String, default: String): String {
        settingsVersion // se lee para que la interfaz se recomponga cuando cambie un ajuste
        return store.getString(experienceId, key, default)
    }

    fun setSetting(experienceId: String, key: String, value: String) {
        store.putString(experienceId, key, value)
        settingsVersion += 1
    }

    /** Restablece SOLO los ajustes de [experienceId] a sus valores predeterminados. */
    fun resetSettings(experienceId: String) {
        store.clearSettings(experienceId)
        settingsVersion += 1
    }
}
