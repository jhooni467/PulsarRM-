package androidx.media3.common.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder

interface AudioProcessor {
    class AudioFormat(@JvmField val sampleRate: Int, @JvmField val channelCount: Int, @JvmField val encoding: Int) {
        val bytesPerFrame: Int get() = if (encoding == 2) 2 * channelCount else 4 * channelCount
        companion object { @JvmField val NOT_SET = AudioFormat(-1, -1, -1) }
    }
}

abstract class BaseAudioProcessor : AudioProcessor {
    protected var inputAudioFormat: AudioProcessor.AudioFormat = AudioProcessor.AudioFormat.NOT_SET
    private var outputBuffer: ByteBuffer = ByteBuffer.allocate(0)

    protected abstract fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat
    protected open fun onFlush() {}
    abstract fun queueInput(inputBuffer: ByteBuffer)

    protected fun replaceOutputBuffer(count: Int): ByteBuffer {
        outputBuffer = ByteBuffer.allocateDirect(count).order(ByteOrder.nativeOrder())
        return outputBuffer
    }
    fun configure(format: AudioProcessor.AudioFormat) { inputAudioFormat = format; onConfigure(format) }
    fun flush() { outputBuffer = ByteBuffer.allocate(0); onFlush() }
    fun getOutput(): ByteBuffer { val o = outputBuffer; outputBuffer = ByteBuffer.allocate(0); return o }
}
