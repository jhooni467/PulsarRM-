// Ejecuta el NativeAudioProcessor REAL (con stubs de Media3) sobre un fichero de PCM float32 estéreo intercalado.
// Uso: Runner in.f32 out.f32 sampleRate modo(stereo|speaker|both|none) intensidadStereo intensidadSpeaker [pcm16] [chunk]
package com.pulsarrm.nativeplayer

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@androidx.media3.common.util.UnstableApi
fun main(args: Array<String>) {
    val bytes = File(args[0]).readBytes()
    val sr = args[2].toInt()
    val mode = args[3]
    val aStereo = args[4].toFloat()
    val aSpeaker = args[5].toFloat()
    val pcm16 = args.size > 6 && args[6] == "pcm16"
    val chunk = if (args.size > 7) args[7].toInt() else 4096
    val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    val frames = fb.remaining() / 2
    val p = NativeAudioProcessor()
    p.configure(AudioProcessor.AudioFormat(sr, 2, if (pcm16) C.ENCODING_PCM_16BIT else C.ENCODING_PCM_FLOAT))
    p.flush()
    val toggleAt = (System.getenv("TOGGLE_SEC") ?: "0").toDouble()   // los efectos se encienden a los N segundos
    System.getenv("LATERAL_DB")?.toFloat()?.let { NativeAudioProcessing.updateLateral(it, it) }
    fun apply(on: Boolean) {
        NativeAudioProcessing.updateExpansion(on && (mode == "stereo" || mode == "both"), aStereo)
        NativeAudioProcessing.updateSpeaker(on && (mode == "speaker" || mode == "both"), aSpeaker, SpeakerMode.ALWAYS)
    }
    apply(toggleAt <= 0.0)
    var toggled = toggleAt <= 0.0
    val out = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
    var pos = 0
    while (pos < frames) {
        if (!toggled && pos >= (toggleAt * sr).toInt()) { apply(true); toggled = true }
        val n = minOf(chunk, frames - pos)
        val inBuf = ByteBuffer.allocateDirect(n * 2 * (if (pcm16) 2 else 4)).order(ByteOrder.nativeOrder())
        for (i in 0 until n * 2) {
            val v = fb.get(pos * 2 + i)
            if (pcm16) inBuf.putShort((v * 32767f).toInt().coerceIn(-32768, 32767).toShort()) else inBuf.putFloat(v)
        }
        inBuf.flip()
        p.queueInput(inBuf)
        val o = p.getOutput().order(ByteOrder.nativeOrder())
        while (o.remaining() >= (if (pcm16) 2 else 4)) out.put(if (pcm16) o.getShort().toFloat() / 32768f else o.getFloat())
        pos += n
    }
    val ob = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
    out.flip(); ob.asFloatBuffer().put(out)
    File(args[1]).writeBytes(ob.array())
}
