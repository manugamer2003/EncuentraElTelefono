package com.encuentraeltelefono.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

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

/**
 * Hace pitar el móvil una y otra vez mientras está escondido.
 * Sube el volumen de alarma al máximo mientras pita y lo deja como estaba al parar.
 */
class BeepLoop(context: Context, private val scope: CoroutineScope) {
    private val beeper = Beeper()
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private var savedAlarmVolume: Int? = null
    private var job: Job? = null

    val isBeeping: Boolean get() = job != null

    fun start(intervalMs: Long, volume: Float, firstDelayMs: Long) {
        job?.cancel()
        raiseAlarmVolume()
        job = scope.launch {
            delay(firstDelayMs)
            while (isActive) {
                beeper.beep(volume)
                // Un poco de variación para que no suenen todos a la vez
                val jitter = intervalMs / 5
                delay(intervalMs + Random.nextLong(-jitter, jitter + 1))
            }
        }
    }

    /** Pitido de la dificultad elegida, empezando en un momento al azar. */
    fun start(difficulty: Difficulty) =
        start(difficulty.intervalMs, difficulty.volume, firstDelayMs = Random.nextLong(500, difficulty.intervalMs))

    /** Pitido fuerte y seguido para recuperar un móvil que nadie encontró. */
    fun startRecover() = start(intervalMs = 1_000, volume = 1f, firstDelayMs = 0)

    fun stop() {
        job?.cancel()
        job = null
        restoreAlarmVolume()
    }

    fun release() {
        stop()
        beeper.release()
    }

    private fun raiseAlarmVolume() {
        if (savedAlarmVolume != null) return
        try {
            savedAlarmVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (_: SecurityException) {
            // El modo "No molestar" puede impedirlo; se juega con el volumen actual
        }
    }

    private fun restoreAlarmVolume() {
        val saved = savedAlarmVolume ?: return
        savedAlarmVolume = null
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0)
        } catch (_: SecurityException) {
        }
    }
}
