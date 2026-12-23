package com.pulsarrm.nativeplayer

import kotlin.math.max
import kotlin.math.min

data class MoodMatch(val track: MusicTrack, val score: Float)
data class MoodResult(
    val matches: List<MoodMatch>,
    val analyzedCount: Int,
    val libraryCount: Int,
    val enough: Boolean
)

object MoodEngine {
    const val MIN_RESULTS = 3
    const val THRESHOLD = 0.55f
    private const val KEYWORD_BONUS = 0.08f

    fun criteria(moodId: String): String = when (moodId) {
        "energy" -> tr("energía alta y tempo rápido (desde unos 100 BPM)")
        "relax" -> tr("energía baja y tempo lento o moderado")
        "focus" -> tr("energía baja-media, timbre suave y dinámica estable")
        "blue" -> tr("energía baja, timbre oscuro y tempo lento (orientativo)")
        "night" -> tr("tempo medio (≈ 90-125 BPM) con energía media-alta")
        else -> tr("características musicales compatibles")
    }

    fun score(moodId: String, a: TrackAnalysis): Float {
        val tempoKnown = a.reliability != BpmReliability.UNKNOWN
        val bpm = a.bpm
        return when (moodId) {
            "energy" -> {
                if (a.energy < 0.6f || (tempoKnown && bpm < 100f)) 0f
                else 0.6f * up(a.energy, 0.55f, 0.85f) + 0.4f * (if (tempoKnown) up(bpm, 95f, 130f) else 0.5f)
            }
            "relax" -> {
                if (a.energy > 0.42f || (tempoKnown && bpm > 125f)) 0f
                else 0.7f * down(a.energy, 0.25f, 0.45f) + 0.3f * (if (tempoKnown) down(bpm, 100f, 130f) else 0.6f)
            }
            "focus" -> 0.40f * band(a.energy, 0.15f, 0.25f, 0.45f, 0.55f) +
                0.25f * down(a.dynamicRangeDb, 8f, 18f) +
                0.20f * down(a.centroidHz, 1500f, 3000f) +
                0.15f * (if (tempoKnown) band(bpm, 60f, 75f, 115f, 130f) else 0.5f)
            "blue" -> {
                if (a.energy > 0.45f) 0f
                else 0.35f * down(a.energy, 0.2f, 0.5f) +
                    0.35f * down(a.centroidHz, 900f, 2200f) +
                    0.30f * (if (tempoKnown) down(bpm, 85f, 115f) else 0.5f)
            }
            "night" -> {
                if (!tempoKnown) 0f
                else 0.45f * band(bpm, 85f, 95f, 120f, 135f) +
                    0.40f * band(a.energy, 0.35f, 0.45f, 0.70f, 0.80f) +
                    0.15f * down(a.centroidHz, 1500f, 3500f)
            }
            else -> 0f
        }
    }

    fun find(moodId: String, keywords: List<String>, tracks: List<MusicTrack>, analyses: Map<Long, TrackAnalysis>): MoodResult {
        var analyzed = 0
        val matches = ArrayList<MoodMatch>()
        for (track in tracks) {
            val analysis = analyses[track.id] ?: continue
            analyzed++
            val base = score(moodId, analysis)
            if (base <= 0f) continue
            val text = "${track.title} ${track.artist} ${track.album}".lowercase()
            val bonus = if (keywords.any { text.contains(it) }) KEYWORD_BONUS else 0f
            val total = min(1f, base + bonus)
            if (total >= THRESHOLD) matches.add(MoodMatch(track, total))
        }
        matches.sortByDescending { it.score }
        return MoodResult(matches, analyzed, tracks.size, matches.size >= MIN_RESULTS)
    }

    private fun up(x: Float, zero: Float, full: Float): Float = clamp((x - zero) / (full - zero))
    private fun down(x: Float, full: Float, zero: Float): Float = clamp((zero - x) / (zero - full))
    private fun band(x: Float, lo0: Float, lo1: Float, hi1: Float, hi0: Float): Float = min(up(x, lo0, lo1), down(x, hi1, hi0))
    private fun clamp(v: Float): Float = max(0f, min(1f, v))
}
