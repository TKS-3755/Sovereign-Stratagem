package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.sin

object SoundEffects {

    private val audioScope = CoroutineScope(Dispatchers.Default)
    private var isMuted = false

    fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    fun isMuted(): Boolean = isMuted

    fun playMove() {
        if (isMuted) return
        audioScope.launch {
            playTone(frequency = 440.0, durationMs = 60, volume = 0.4f, decay = true)
        }
    }

    fun playCapture() {
        if (isMuted) return
        audioScope.launch {
            playDualTone(f1 = 280.0, f2 = 560.0, durationMs = 90, volume = 0.6f)
        }
    }

    fun playDraft() {
        if (isMuted) return
        audioScope.launch {
            playHarmonicChord(listOf(330.0, 440.0, 660.0), durationMs = 180, volume = 0.5f)
        }
    }

    fun playSpecialAbility() {
        if (isMuted) return
        audioScope.launch {
            playSweep(startFreq = 400.0, endFreq = 880.0, durationMs = 140, volume = 0.5f)
        }
    }

    fun playCheck() {
        if (isMuted) return
        audioScope.launch {
            playDualTone(f1 = 520.0, f2 = 780.0, durationMs = 200, volume = 0.7f)
        }
    }

    fun playVictory() {
        if (isMuted) return
        audioScope.launch {
            val notes = listOf(440.0, 554.37, 659.25, 880.0)
            for (note in notes) {
                playTone(note, 120, 0.6f, decay = true)
                kotlinx.coroutines.delay(80)
            }
        }
    }

    private fun playTone(frequency: Double, durationMs: Int, volume: Float, decay: Boolean) {
        try {
            val sampleRate = 22050
            val numSamples = (durationMs * sampleRate) / 1000
            val buffer = ShortArray(numSamples)

            for (i in 0 until numSamples) {
                val time = i.toDouble() / sampleRate
                val envelope = if (decay) (1.0 - (i.toDouble() / numSamples)) else 1.0
                val sample = (sin(2.0 * Math.PI * frequency * time) * Short.MAX_VALUE * volume * envelope).toInt()
                buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            writeAndPlay(buffer, sampleRate)
        } catch (_: Exception) {}
    }

    private fun playDualTone(f1: Double, f2: Double, durationMs: Int, volume: Float) {
        try {
            val sampleRate = 22050
            val numSamples = (durationMs * sampleRate) / 1000
            val buffer = ShortArray(numSamples)

            for (i in 0 until numSamples) {
                val time = i.toDouble() / sampleRate
                val decay = 1.0 - (i.toDouble() / numSamples)
                val s1 = sin(2.0 * Math.PI * f1 * time)
                val s2 = sin(2.0 * Math.PI * f2 * time)
                val sample = ((s1 + s2) * 0.5 * Short.MAX_VALUE * volume * decay).toInt()
                buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            writeAndPlay(buffer, sampleRate)
        } catch (_: Exception) {}
    }

    private fun playSweep(startFreq: Double, endFreq: Double, durationMs: Int, volume: Float) {
        try {
            val sampleRate = 22050
            val numSamples = (durationMs * sampleRate) / 1000
            val buffer = ShortArray(numSamples)

            for (i in 0 until numSamples) {
                val progress = i.toDouble() / numSamples
                val freq = startFreq + (endFreq - startFreq) * progress
                val time = i.toDouble() / sampleRate
                val decay = 1.0 - (progress * 0.4)
                val sample = (sin(2.0 * Math.PI * freq * time) * Short.MAX_VALUE * volume * decay).toInt()
                buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            writeAndPlay(buffer, sampleRate)
        } catch (_: Exception) {}
    }

    private fun playHarmonicChord(freqs: List<Double>, durationMs: Int, volume: Float) {
        try {
            val sampleRate = 22050
            val numSamples = (durationMs * sampleRate) / 1000
            val buffer = ShortArray(numSamples)

            for (i in 0 until numSamples) {
                val time = i.toDouble() / sampleRate
                val decay = 1.0 - (i.toDouble() / numSamples)
                var sum = 0.0
                for (f in freqs) {
                    sum += sin(2.0 * Math.PI * f * time)
                }
                val sample = ((sum / freqs.size) * Short.MAX_VALUE * volume * decay).toInt()
                buffer[i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            writeAndPlay(buffer, sampleRate)
        } catch (_: Exception) {}
    }

    private fun writeAndPlay(buffer: ShortArray, sampleRate: Int) {
        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(buffer.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        audioTrack.write(buffer, 0, buffer.size)
        audioTrack.play()
    }
}
