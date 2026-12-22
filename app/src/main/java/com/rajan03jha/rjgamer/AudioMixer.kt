package com.rajan03jha.rjgamer

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * माइक की आवाज़ में गेम की आवाज़ मिलाता है।
 * Mixes game audio into the microphone stream. Only MEDIA / GAME sounds are captured,
 * so ringtones, notification sounds and calls are never taken from the system.
 */
class AudioMixer : JavaAudioDeviceModule.AudioBufferCallback {
    @Volatile var projection: MediaProjection? = null
    @Volatile var micMuted = false

    private var record: AudioRecord? = null
    private var game: ByteBuffer? = null
    private var failed = false
    private var released = false

    override fun onBuffer(
        buffer: ByteBuffer, audioFormat: Int, channelCount: Int,
        sampleRate: Int, bytesRead: Int, captureTimeNs: Long,
    ): Long {
        if (audioFormat != AudioFormat.ENCODING_PCM_16BIT) {
            if (micMuted) silence(buffer)
            return captureTimeNs
        }
        val extra = readGame(buffer.capacity(), channelCount, sampleRate)
        if (micMuted) silence(buffer)
        if (extra != null) {
            val mic = buffer.duplicate().order(ByteOrder.nativeOrder())
            for (i in 0 until buffer.capacity() - 1 step 2) {
                val sum = mic.getShort(i) + extra.getShort(i)
                mic.putShort(i, sum.coerceIn(-32768, 32767).toShort())
            }
        }
        return captureTimeNs
    }

    private fun silence(b: ByteBuffer) {
        val d = b.duplicate()
        for (i in 0 until d.capacity()) d.put(i, 0)
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    private fun readGame(size: Int, channels: Int, rate: Int): ByteBuffer? {
        if (released || failed) return null
        val mp = projection ?: return null
        if (record == null) {
            try {
                val config = AudioPlaybackCaptureConfiguration.Builder(mp)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                val mask = if (channels == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
                val min = AudioRecord.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT)
                record = AudioRecord.Builder()
                    .setAudioFormat(
                        AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate).setChannelMask(mask).build()
                    )
                    .setBufferSizeInBytes(maxOf(min * 2, size * 4))
                    .setAudioPlaybackCaptureConfig(config)
                    .build()
                    .also { it.startRecording() }
                game = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
            } catch (e: Exception) {
                failed = true
                return null
            }
        }
        val g = game ?: return null
        // NON_BLOCKING: गेम की आवाज़ लेट हो तो भी माइक न अटके
        val n = record?.read(g, size, AudioRecord.READ_NON_BLOCKING) ?: return null
        if (n < 0) return null
        for (i in n until size) g.put(i, 0)
        return g
    }

    @Synchronized
    fun release() {
        released = true
        runCatching { record?.stop() }
        record?.release()
        record = null
    }
}
