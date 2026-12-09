package com.encuentraeltelefono.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Genera el pitido del juego por código (no usa ningún archivo de sonido):
 * dos notas cortas que suben de tono, "pi-pííp".
 * Suena por el canal de alarma para que se oiga aunque el móvil esté en silencio.
 */
class Beeper {
    private val sampleRate = 44_100
    private val track: AudioTrack

    init {
        val pcm = buildSound()
        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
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
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        track.write(pcm, 0, pcm.size)
    }

    fun beep(volume: Float) {
        if (track.state != AudioTrack.STATE_INITIALIZED) return
        try {
            track.setVolume(volume)
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            track.reloadStaticData()
            track.play()
        } catch (_: IllegalStateException) {
        }
    }

    fun release() {
        try {
            track.stop()
        } catch (_: IllegalStateException) {
        }
        track.release()
    }

    private fun buildSound(): ShortArray {
        val samples = ArrayList<Short>()
        fun sweep(fromHz: Double, toHz: Double, seconds: Double) {
            val count = (seconds * sampleRate).toInt()
            val fade = (0.006 * sampleRate).toInt()
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / count
                val freq = fromHz + (toHz - fromHz) * t
                phase += 2 * PI * freq / sampleRate
                val envelope = min(1.0, min(i.toDouble() / fade, (count - i).toDouble() / fade))
                // Onda con un poco de tercer armónico para que se oiga más "electrónica"
                val value = (sin(phase) * 0.8 + sin(3 * phase) * 0.2) * envelope
                samples.add((value * Short.MAX_VALUE * 0.9).toInt().toShort())
            }
        }
        fun silence(seconds: Double) {
            repeat((seconds * sampleRate).toInt()) { samples.add(0) }
        }
        sweep(1_700.0, 2_300.0, 0.08)
        silence(0.05)
        sweep(2_100.0, 3_100.0, 0.14)
        return samples.toShortArray()
    }
}
