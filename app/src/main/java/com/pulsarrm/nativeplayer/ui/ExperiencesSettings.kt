package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsarrm.nativeplayer.PlayerViewModel
import com.pulsarrm.nativeplayer.experience.ExperienceCatalog
import com.pulsarrm.nativeplayer.experience.ExperienceDefinition
import com.pulsarrm.nativeplayer.experience.VinylExperience
import com.pulsarrm.nativeplayer.experience.VinylPalette
import com.pulsarrm.nativeplayer.experience.VinylSpeed
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------------------------
// Ajustes → Personalización → Experiencia
// ---------------------------------------------------------------------------------------------------------------

/**
 * Catálogo de Experiencias: interruptor general, tarjetas con vista previa, descripción y estado de selección, y el
 * botón «Aceptar» que abre la confirmación. No se puede activar el sistema sin elegir una experiencia válida:
 * encender el interruptor solo muestra el catálogo y «Aceptar» sigue desactivado hasta seleccionar una.
 * Si el usuario cancela la confirmación no se modifica absolutamente nada.
 */
@Composable
internal fun ExperiencesSettings(
    vm: PlayerViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onOpenExperience: (String) -> Unit
) {
    val manager = vm.experiences
    // El interruptor está encendido pero todavía no hay una experiencia activa (falta elegir y aceptar).
    var pendingEnable by rememberSaveable { mutableStateOf(false) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmActivate by remember { mutableStateOf<String?>(null) }
    var confirmDeactivate by remember { mutableStateOf(false) }
    val activeId = manager.active?.id
    val showCatalog = manager.enabled || pendingEnable
    val selected = chosen ?: activeId

    SettingsPage(tr("Experiencia"), tr("Transforma por completo la identidad visual de Pulsar RM."), padding, onBack) {
        SettingsCard(
            tr("Experiencias"),
            tr("Una experiencia cambia el aspecto de toda la app. ") +
                tr("Desactivada, Pulsar RM usa su estilo principal.")
        ) {
            ToggleRow(
                title = tr("Experiencias"),
                description = if (manager.enabled) tr("Activadas: la app usa la experiencia seleccionada.") else tr("Desactivadas: estilo principal de Pulsar RM."),
                checked = showCatalog,
                onCheckedChange = { on ->
                    if (on) {
                        pendingEnable = true
                    } else if (manager.enabled) {
                        confirmDeactivate = true
                    } else {
                        pendingEnable = false
                        chosen = null
                    }
                }
            )
        }
        if (showCatalog) {
            ExperienceCatalog.all.forEach { definition ->
                ExperienceCard(
                    definition = definition,
                    selected = selected == definition.id,
                    active = activeId == definition.id,
                    previewPalette = manager.vinyl.palette,
                    onSelect = { chosen = definition.id },
                    onOpenSettings = { onOpenExperience(definition.id) }
                )
            }
            if (selected == null) {
                Text(tr("Elige una experiencia para poder activarla."), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = { confirmActivate = selected },
                enabled = selected != null && selected != activeId,
                modifier = Modifier.fillMaxWidth()
            ) { Text(tr("Aceptar")) }
        }
    }

    val toActivate = confirmActivate
    if (toActivate != null) {
        ActivateExperienceDialog(
            onCancel = { confirmActivate = null },
            onConfirm = {
                confirmActivate = null
                pendingEnable = false
                chosen = null
                manager.requestSwitch { manager.activate(toActivate) }
            }
        )
    }
    if (confirmDeactivate) {
        DeactivateExperienceDialog(
            onCancel = { confirmDeactivate = false },
            onConfirm = {
                confirmDeactivate = false
                pendingEnable = false
                chosen = null
                manager.requestSwitch { manager.deactivate() }
            }
        )
    }
}

@Composable
private fun ExperienceCard(
    definition: ExperienceDefinition,
    selected: Boolean,
    active: Boolean,
    previewPalette: VinylPalette,
    onSelect: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) scheme.primary else scheme.outline.copy(alpha = 0.3f)), shape)
            .clip(shape)
            .clickable(onClick = onSelect),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = shape
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            // Vista previa dibujada de la experiencia (con su paleta actual).
            when (definition.id) {
                VinylExperience.ID -> VinylPreview(previewPalette)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(definition.name, color = scheme.onBackground, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                Text(
                    if (active) tr("En uso") else if (selected) tr("Seleccionada") else tr("Disponible"),
                    color = if (active || selected) scheme.primary else scheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Text(definition.tagline, color = scheme.primary, fontWeight = FontWeight.SemiBold)
            Text(definition.description, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (active) {
                OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text(tr("Ajustes de {0}", definition.name)) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Ajustes → Experiencia → Vinyl
// ---------------------------------------------------------------------------------------------------------------

/**
 * Ajustes propios de Vinyl. Se guardan por separado (clave a clave) en el almacén de Experiencias y no tocan los
 * ajustes principales ni los de otras experiencias. «Restablecer configuración» solo limpia los de Vinyl.
 */
@Composable
internal fun VinylSettingsPage(vm: PlayerViewModel, padding: PaddingValues, onBack: () -> Unit) {
    val manager = vm.experiences
    val vinyl = manager.vinyl
    var confirmDeactivate by remember { mutableStateOf(false) }
    var confirmActivate by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val active = manager.active?.id == VinylExperience.ID

    SettingsPage(tr("Vinyl"), tr("Ajustes propios de esta experiencia."), padding, onBack) {
        SettingsCard(tr("Experiencia"), tr("Desactivarla devuelve el estilo principal de Pulsar RM. Tus ajustes de Vinyl se conservan.")) {
            ToggleRow(
                title = tr("Experiencia"),
                description = if (active) tr("Vinyl está activa.") else tr("Vinyl está desactivada."),
                checked = active,
                onCheckedChange = { on -> if (on) confirmActivate = true else confirmDeactivate = true }
            )
        }
        SettingsCard(tr("Paleta"), tr("Color del fondo, del disco y de los controles.")) {
            VinylPreview(vinyl.palette)
            ChoiceRow(
                tr("Paleta"),
                VinylPalette.values().map { it.id to it.label },
                vinyl.palette.id
            ) { vinyl.setPalette(VinylPalette.fromId(it)) }
        }
        SettingsCard(tr("Reproductor"), tr("Gira dos dedos sobre el reproductor o usa el botón de la esquina para cambiar de modo.")) {
            ChoiceRow(
                tr("Modo de visualización"),
                listOf(VinylExperience.MODE_VERTICAL to tr("Vertical"), VinylExperience.MODE_HORIZONTAL to tr("Horizontal")),
                if (vinyl.horizontal) VinylExperience.MODE_HORIZONTAL else VinylExperience.MODE_VERTICAL
            ) { vinyl.setHorizontal(it == VinylExperience.MODE_HORIZONTAL) }
            ChoiceRow(
                tr("Velocidad del disco"),
                VinylSpeed.values().map { it.id to (if (it == VinylSpeed.CUSTOM) it.label else "${it.label} · ${it.caption}") },
                vinyl.speed.id
            ) { vinyl.setSpeed(VinylSpeed.fromStored(it)) }
            if (vinyl.speed == VinylSpeed.CUSTOM) {
                Text(tr("Velocidad libre: {0} rpm", formatRpm(vinyl.customRpm)), style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = vinyl.customRpm,
                    onValueChange = { vinyl.setCustomRpm((it * 2f).roundToInt() / 2f) },
                    valueRange = VinylExperience.RPM_MIN..VinylExperience.RPM_MAX
                )
            }
            Text(
                tr("Solo cambia la animación del disco; la canción suena igual."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ToggleRow(tr("Fondo adaptativo"), tr("El fondo toma el color de la portada de cada canción."), vinyl.adaptiveBackground) { vinyl.setAdaptiveBackground(it) }
            ChoiceRow(
                tr("Etiqueta del disco"),
                listOf(VinylExperience.LABEL_COVER to tr("Portada"), VinylExperience.LABEL_TITLE to tr("Título")),
                if (vinyl.labelShowsCover) VinylExperience.LABEL_COVER else VinylExperience.LABEL_TITLE
            ) { vinyl.setLabelShowsCover(it == VinylExperience.LABEL_COVER) }
            ToggleRow(tr("Brazo del tocadiscos"), tr("Sigue la canción mientras suena y vuelve a su sitio al pausar."), vinyl.tonearm) { vinyl.setTonearm(it) }
        }
        OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("Restablecer configuración")) }
    }

    if (confirmDeactivate) {
        DeactivateExperienceDialog(
            onCancel = { confirmDeactivate = false },
            onConfirm = {
                confirmDeactivate = false
                manager.requestSwitch { manager.deactivate() }
            }
        )
    }
    if (confirmActivate) {
        ActivateExperienceDialog(
            onCancel = { confirmActivate = false },
            onConfirm = {
                confirmActivate = false
                manager.requestSwitch { manager.activate(VinylExperience.ID) }
            }
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(tr("¿Restablecer configuración?")) },
            text = { Text(tr("Los ajustes de Vinyl volverán a sus valores originales. El resto de Pulsar RM no cambia.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    manager.resetSettings(VinylExperience.ID)
                }) { Text(tr("Restablecer")) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(tr("Cancelar")) } }
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Advertencias
// ---------------------------------------------------------------------------------------------------------------

@Composable
private fun ActivateExperienceDialog(onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(tr("¿Activar esta experiencia?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Al activar una experiencia, el aspecto actual de Pulsar RM será sustituido por uno nuevo."))
                Text(tr("Tus temas y colores no se aplicarán mientras esta experiencia esté activa."))
                Text(tr("Se conservan y volverán cuando regreses al estilo principal."))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(tr("Activar experiencia")) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(tr("Cancelar")) } }
    )
}

@Composable
private fun DeactivateExperienceDialog(onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(tr("¿Estás seguro?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Al desactivar Experiencias volverás al estilo principal de Pulsar RM."))
                Text(tr("Tus ajustes se guardan en el teléfono."))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(tr("Desactivar")) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(tr("Cancelar")) } }
    )
}

// ---------------------------------------------------------------------------------------------------------------
// Bloqueo de los ajustes visuales originales
// ---------------------------------------------------------------------------------------------------------------

/**
 * Mientras hay una experiencia activa, los ajustes visuales originales se ven en gris y no responden a ningún toque.
 * Es solo la parte visible: el bloqueo real está en el ViewModel (sus setters ignoran los cambios) y en el tema, que
 * no aplica los temas ni los colores dinámicos originales. Un arrastre sí desplaza la pantalla.
 */
@Composable
internal fun VisualSettingsLock(vm: PlayerViewModel, content: @Composable () -> Unit) {
    if (!vm.visualsLocked) {
        content()
        return
    }
    Box {
        Box(Modifier.alpha(0.38f).clearAndSetSemantics { contentDescription = tr("Desactivado mientras una experiencia está activa") }) { content() }
        // Capa que recibe los toques sin consumirlos: nada de debajo reacciona y el desplazamiento sigue funcionando.
        Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
    }
}

@Composable
internal fun LockedByExperienceNotice(vm: PlayerViewModel) {
    if (!vm.visualsLocked) return
    val scheme = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Controlado por la experiencia {0}", vm.experiences.active?.name.orEmpty()), color = scheme.onBackground, fontWeight = FontWeight.Bold)
            Text(
                tr("Estas opciones no están disponibles mientras la experiencia esté activa. Tus valores se conservan y vuelven ") +
                    tr("al desactivarla en Ajustes → Personalización → Experiencia."),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
