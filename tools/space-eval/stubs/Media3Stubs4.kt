package androidx.media3.exoplayer.audio

import android.content.Context
import androidx.media3.common.audio.AudioProcessor

interface AudioSink { companion object { const val CURRENT_POSITION_NOT_SET = Long.MIN_VALUE } }
class DefaultAudioSink private constructor() : AudioSink {
    class Builder(context: Context) {
        fun setEnableFloatOutput(b: Boolean) = this
        fun setEnableAudioTrackPlaybackParams(b: Boolean) = this
        fun setAudioProcessors(p: Array<AudioProcessor>) = this
        fun build(): DefaultAudioSink = DefaultAudioSink()
    }
}
