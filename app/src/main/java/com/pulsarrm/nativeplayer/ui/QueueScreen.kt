package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.pulsarrm.nativeplayer.PlayerViewModel

@Composable
fun QueueScreen(vm: PlayerViewModel, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val queue = vm.queue
    val current = vm.currentIndex

    // Recorrer la cola cuesta proporcionalmente a su tamaño: solo se recalcula cuando cambia algo, no cada medio segundo.
    val upcoming = remember(queue, current, vm.shuffle, vm.repeatMode) { vm.upcomingQueueIndices() }
    val history = remember(queue, current, vm.shuffle, vm.repeatMode) { vm.previousQueueIndices() }
    val currentRemainingMs = ((queue.getOrNull(current)?.duration ?: 0L) - vm.positionMs).coerceAtLeast(0L)
    val remainingMin = (currentRemainingMs + upcoming.sumOf { queue.getOrNull(it)?.duration ?: 0L }) / 60_000

    Column(
        Modifier
            .fillMaxSize()
            .themedBackground()
            .screenInsetsPadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Volver"), tint = scheme.onBackground)
            }
            Column {
                Text(tr("Cola"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onBackground)
                Text(
                    tr("{0} canciones · {1} min restantes", queue.size, remainingMin),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillChip(tr("Aleatorio"), vm.shuffle, vm::toggleShuffle, Icons.Rounded.Shuffle)
            PillChip(
                when (vm.repeatMode) {
                    Player.REPEAT_MODE_ONE -> tr("Repetir una")
                    Player.REPEAT_MODE_ALL -> tr("Repetir cola")
                    else -> tr("No repetir")
                },
                vm.repeatMode != Player.REPEAT_MODE_OFF,
                vm::cycleRepeat,
                Icons.Rounded.Repeat
            )
        }

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 12.dp, bottom = 24.dp)
        ) {
            if (current in queue.indices) {
                item(key = "head-now") { QueueHeader(tr("REPRODUCIENDO AHORA")) }
                item(key = "now") {
                    TrackRow(
                        track = queue[current],
                        isCurrent = true,
                        isPlaying = vm.isPlaying,
                        onClick = { vm.playAt(current) }
                    )
                }
            }
            item(key = "head-next") { QueueHeader(tr("A CONTINUACIÓN  {0}", upcoming.size)) }
            if (upcoming.isEmpty()) {
                item(key = "empty") {
                    Text(
                        if (vm.repeatMode == Player.REPEAT_MODE_ALL) tr("No hay más canciones pendientes. Al terminar, la cola vuelve a empezar.")
                        else tr("No hay más canciones pendientes."),
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 12.dp)
                    )
                }
            } else {
                items(upcoming, key = { "n$it" }) { queueIndex ->
                    TrackRow(
                        track = queue[queueIndex],
                        isCurrent = false,
                        isPlaying = false,
                        onClick = { vm.playAt(queueIndex) },
                        trailing = {
                            IconButton(onClick = { vm.removeAt(queueIndex) }) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("Quitar de la cola"), tint = scheme.onSurfaceVariant)
                            }
                        }
                    )
                }
            }
            if (history.isNotEmpty()) {
                item(key = "head-past") { QueueHeader(tr("YA SONARON  {0}", history.size)) }
                items(history, key = { "p$it" }) { queueIndex ->
                    TrackRow(
                        track = queue[queueIndex],
                        isCurrent = false,
                        isPlaying = false,
                        onClick = { vm.playAt(queueIndex) },
                        trailing = {
                            IconButton(onClick = { vm.removeAt(queueIndex) }) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("Quitar de la cola"), tint = scheme.onSurfaceVariant)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueHeader(text: String) {
    Spacer(Modifier.height(14.dp))
    Text(
        text,
        fontSize = 12.sp,
        letterSpacing = 1.5.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}
