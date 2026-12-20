package com.pulsarrm.nativeplayer

import android.content.Context
import android.util.Log
import java.io.File

class MusicAnalysisStore(context: Context) {
    private val file = File(context.filesDir, "music_analysis_v${AudioFeatures.VERSION}.tsv")
    private val map = HashMap<Long, TrackAnalysis>()

    init {
        runCatching {
            if (file.exists()) file.forEachLine { line -> parse(line)?.let { map[it.trackId] = it } }
        }.onFailure { Log.w(TAG, "No se pudo leer la caché de análisis", it) }
    }

    @Synchronized fun get(trackId: Long): TrackAnalysis? = map[trackId]
    @Synchronized fun snapshot(): Map<Long, TrackAnalysis> = HashMap(map)

    @Synchronized
    fun isCurrent(track: MusicTrack): Boolean {
        val saved = map[track.id] ?: return false
        return saved.version == AudioFeatures.VERSION && kotlin.math.abs(saved.durationMs - track.duration) <= 1000L
    }

    @Synchronized
    fun put(analysis: TrackAnalysis) {
        map[analysis.trackId] = analysis
        runCatching { file.appendText(format(analysis) + "\n") }
            .onFailure { Log.w(TAG, "No se pudo guardar el análisis", it) }
    }

    @Synchronized
    fun clear() {
        map.clear()
        runCatching { file.delete() }
    }

    @Synchronized
    fun compact() {
        runCatching { file.writeText(map.values.joinToString("\n", postfix = if (map.isEmpty()) "" else "\n") { format(it) }) }
    }

    private fun format(a: TrackAnalysis): String = listOf(
        a.trackId, a.version, a.durationMs, a.bpm, a.bpmStrength, a.energy, a.rmsDb, a.peakDb,
        a.dynamicRangeDb, a.lowRatio, a.midRatio, a.highRatio, a.centroidHz, a.onsetRate
    ).joinToString("\t")

    private fun parse(line: String): TrackAnalysis? {
        val p = line.split("\t")
        if (p.size != 14) return null
        return try {
            TrackAnalysis(
                trackId = p[0].toLong(), version = p[1].toInt(), durationMs = p[2].toLong(),
                bpm = p[3].toFloat(), bpmStrength = p[4].toFloat(), energy = p[5].toFloat(),
                rmsDb = p[6].toFloat(), peakDb = p[7].toFloat(), dynamicRangeDb = p[8].toFloat(),
                lowRatio = p[9].toFloat(), midRatio = p[10].toFloat(), highRatio = p[11].toFloat(),
                centroidHz = p[12].toFloat(), onsetRate = p[13].toFloat()
            )
        } catch (_: NumberFormatException) { null }
    }

    private companion object { const val TAG = "PulsarAnalysis" }
}
