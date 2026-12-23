package com.pulsarrm.nativeplayer.ui

import com.pulsarrm.nativeplayer.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.MusicTrack
import com.pulsarrm.nativeplayer.PlayerViewModel

internal data class LocalMood(
    val id: String,
    val title: String,
    val subtitle: String,
    val symbol: String,
    val start: Color,
    val end: Color,
    val keywords: List<String>
)

internal val localMoods get() = listOf(
    LocalMood("energy", tr("Energy"), tr("Sube el ritmo"), "ϟ", Color(0xFF16B846), Color(0xFF087A42),
        listOf("dance", "club", "edm", "remix", "party", "hyper", "hard", "beat", "energy", "electro", "speed")),
    LocalMood("relax", tr("Relax"), tr("Baja las revoluciones"), "∞", Color(0xFF22B9E8), Color(0xFF1765B8),
        listOf("ambient", "acoustic", "soft", "piano", "slow", "chill", "relax", "calm", "dream", "sleep")),
    LocalMood("blue", tr("Feeling Blue"), tr("Para ir hacia dentro"), "〰", Color(0xFF3449C7), Color(0xFF171E70),
        listOf("sad", "blue", "cry", "heart", "alone", "rain", "melancholy", "broken")),
    LocalMood("focus", tr("Focus"), tr("Un poco de concentración"), "◇", Color(0xFF9A64D9), Color(0xFF52308E),
        listOf("instrumental", "study", "lofi", "focus", "soundtrack", "classical", "work")),
    LocalMood("night", tr("Night Drive"), tr("Sonidos para la noche"), "☾", Color(0xFF252C45), Color(0xFF101326),
        listOf("night", "drive", "midnight", "dark", "moon", "after", "city", "neon"))
)

@Composable
internal fun MoodTile(
    mood: LocalMood,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.height(176.dp).pressScale().clip(shape)
            .border(if (selected) 2.dp else 0.dp, if (selected) scheme.primary else Color.Transparent, shape)
            .clickable(onClick = onClick)
    ) {
        AnimatedCover(moodArt(mood.id), Modifier.fillMaxSize(), 0.dp)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000)))))
        Column(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(mood.symbol, color = Color.White.copy(alpha = 0.92f), fontSize = 38.sp, fontWeight = FontWeight.Light)
            Column {
                Text(mood.title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(mood.subtitle, color = Color.White.copy(alpha = 0.86f), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
