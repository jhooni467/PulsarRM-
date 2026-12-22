package androidx.media3.exoplayer.audio

import java.nio.ByteBuffer

open class ForwardingAudioSink(private val sink: AudioSink) : AudioSink {
    open fun configure(inputFormat: androidx.media3.common.Format, specifiedBufferSize: Int, outputChannels: IntArray?) {}
    open fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean = true
    open fun getCurrentPositionUs(sourceEnded: Boolean): Long = 0L
    open fun flush() {}
}
