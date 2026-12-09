package com.encuentraeltelefono.game

import android.content.Context
import android.media.AudioManager
import android.net.wifi.WifiManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.encuentraeltelefono.net.Connection
import com.encuentraeltelefono.net.GAME_PORT
import com.encuentraeltelefono.net.HostFinder
import com.encuentraeltelefono.net.Msg
import com.encuentraeltelefono.net.msg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.random.Random

enum class PlayerPhase {
    /** Elegir nombre y monigote. */
    PROFILE,
    LOOKING_FOR_HOST,
    CONNECTING,
    /** Esperando (sala, final de turno…). */
    WAITING,
    /** Te toca esconder tu móvil. */
    HIDE,
    /** Móvil escondido, esperando a que empiece la búsqueda. */
    HIDDEN_READY,
    /** Pitando mientras te buscan. */
    SEARCHING,
    FOUND,
    /** Se acabó el tiempo sin encontrarte: pita sin parar. */
    RECOVER,
    /** Te toca buscar. */
    SEEKER,
}

/** La partida vista desde el móvil de un jugador. */
class PlayerGame(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var name by mutableStateOf(ProfileStore.loadName(appContext))
    var look by mutableStateOf(ProfileStore.loadLook(appContext))

    var phase by mutableStateOf(PlayerPhase.PROFILE)
        private set
    var waitingText by mutableStateOf("")
        private set
    var seekerName by mutableStateOf("")
        private set
    /** Para quien busca: ¿ya ha empezado la búsqueda? */
    var seekStarted by mutableStateOf(false)
        private set
    var seekRemaining by mutableIntStateOf(0)
        private set
    var seekFound by mutableIntStateOf(0)
        private set
    var seekTotal by mutableIntStateOf(0)
        private set
    /** Se cortó la conexión en mitad de la búsqueda (el móvil sigue pitando igual). */
    var connectionLost by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val beeper = Beeper()
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private var savedAlarmVolume: Int? = null
    private var beepJob: Job? = null
    private var connection: Connection? = null
    private var rejected = false

    private val finder = HostFinder(appContext) { host, port ->
        scope.launch { connectTo(host, port) }
    }

    private val wifiLock = appContext.getSystemService(WifiManager::class.java)
        .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "EncuentraElTelefono:wifi")
        .apply { setReferenceCounted(false) }

    // ---------- Perfil y conexión ----------

    /** Guarda el nombre y el monigote y busca la partida. Devuelve un error o null. */
    fun confirmProfile(): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return "Escribe tu nombre"
        name = clean.take(MAX_NAME_LENGTH)
        ProfileStore.save(appContext, name, look)
        error = null
        lookForHost()
        return null
    }

    fun editProfile() {
        if (connection != null) return
        finder.stop()
        phase = PlayerPhase.PROFILE
    }

    fun lookForHost() {
        if (connection != null) return
        phase = PlayerPhase.LOOKING_FOR_HOST
        connectionLost = false
        finder.start()
    }

    fun connectTo(host: String, port: Int = GAME_PORT) {
        if (host.isBlank() || phase == PlayerPhase.CONNECTING || connection != null) return
        finder.stop()
        phase = PlayerPhase.CONNECTING
        error = null
        rejected = false
        scope.launch {
            try {
                val socket = withContext(Dispatchers.IO) {
                    Socket().apply {
                        connect(InetSocketAddress(host, port), 5_000)
                        tcpNoDelay = true
                        keepAlive = true
                    }
                }
                val newConnection = Connection(socket, scope, ::onMessage, ::onClosed)
                connection = newConnection
                newConnection.start()
                newConnection.send(
                    msg(Msg.HELLO, "name" to name, "color" to look.colorIndex, "hat" to look.hat.name)
                )
                wifiLock.acquire()
                connectionLost = false
                waitingText = "Conectado. Esperando…"
                phase = PlayerPhase.WAITING
            } catch (_: Exception) {
                error = "No se pudo conectar con $host"
                phase = PlayerPhase.LOOKING_FOR_HOST
                finder.start()
            }
        }
    }

    // ---------- Acciones del jugador ----------

    /** Ya he escondido mi móvil. */
    fun markReady() {
        if (phase != PlayerPhase.HIDE) return
        phase = PlayerPhase.HIDDEN_READY
        connection?.send(msg(Msg.READY))
    }

    /** El que busca me ha encontrado. */
    fun markFound() {
        if (phase != PlayerPhase.SEARCHING) return
        stopBeeping()
        phase = PlayerPhase.FOUND
        connection?.send(msg(Msg.FOUND))
    }

    /** Se acabó el tiempo y por fin me han recuperado. */
    fun markRecovered() {
        stopBeeping()
        connection?.send(msg(Msg.RECOVERED))
        if (connection == null) {
            lookForHost()
        } else {
            waitingText = "¡Recuperado! Mirad la tele."
            phase = PlayerPhase.WAITING
        }
    }

    // ---------- Mensajes del anfitrión ----------

    private fun onMessage(from: Connection, message: JSONObject) {
        if (from !== connection) return
        when (message.optString("t")) {
            Msg.REJECT -> {
                rejected = true
                error = message.optString("reason")
            }
            Msg.WAIT -> {
                // Si nadie nos encontró seguimos pitando hasta que nos recuperen
                if (phase == PlayerPhase.RECOVER) return
                stopBeeping()
                waitingText = message.optString("text")
                phase = PlayerPhase.WAITING
            }
            Msg.HIDE -> {
                stopBeeping()
                seekerName = message.optString("seeker")
                phase = PlayerPhase.HIDE
            }
            Msg.SEEK_PREPARE -> {
                stopBeeping()
                seekTotal = message.optInt("total")
                if (phase != PlayerPhase.SEEKER) {
                    seekStarted = false
                    seekFound = 0
                }
                phase = PlayerPhase.SEEKER
            }
            Msg.SEEK_STATUS -> {
                seekStarted = true
                seekRemaining = message.optInt("remaining")
                seekFound = message.optInt("found")
                seekTotal = message.optInt("total")
            }
            Msg.SEARCH -> {
                val difficulty = Difficulty.entries.firstOrNull { it.name == message.optString("diff") }
                    ?: Difficulty.NORMAL
                seekerName = message.optString("seeker")
                phase = PlayerPhase.SEARCHING
                startBeeping(
                    difficulty.intervalMs,
                    difficulty.volume,
                    firstDelayMs = Random.nextLong(500, difficulty.intervalMs),
                )
            }
            Msg.ACK_FOUND -> {
                stopBeeping()
                phase = PlayerPhase.FOUND
            }
            Msg.TIMEOUT -> {
                if (phase == PlayerPhase.SEARCHING || phase == PlayerPhase.HIDDEN_READY) {
                    phase = PlayerPhase.RECOVER
                    startBeeping(intervalMs = 1_000, volume = 1f, firstDelayMs = 0)
                }
            }
        }
    }

    private fun onClosed(closed: Connection) {
        if (closed !== connection) return
        connection = null
        if (wifiLock.isHeld) wifiLock.release()
        when {
            rejected -> {
                // Nombre repetido: volver a elegir nombre
                stopBeeping()
                phase = PlayerPhase.PROFILE
            }
            phase == PlayerPhase.SEARCHING || phase == PlayerPhase.RECOVER ||
                phase == PlayerPhase.FOUND || phase == PlayerPhase.HIDDEN_READY -> {
                // Seguimos pitando (o enseñando el resultado) aunque el anfitrión ya no esté
                connectionLost = true
            }
            else -> {
                stopBeeping()
                error = "Se ha perdido la conexión con el anfitrión"
                lookForHost()
            }
        }
    }

    // ---------- Sonido ----------

    private fun startBeeping(intervalMs: Long, volume: Float, firstDelayMs: Long) {
        beepJob?.cancel()
        raiseAlarmVolume()
        beepJob = scope.launch {
            delay(firstDelayMs)
            while (isActive) {
                beeper.beep(volume)
                // Un poco de variación para que no suenen todos a la vez
                val jitter = intervalMs / 5
                delay(intervalMs + Random.nextLong(-jitter, jitter + 1))
            }
        }
    }

    private fun stopBeeping() {
        beepJob?.cancel()
        beepJob = null
        restoreAlarmVolume()
    }

    /** Sube el volumen de alarma al máximo mientras juega; se restaura al terminar. */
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

    fun close() {
        stopBeeping()
        finder.stop()
        connection?.close()
        connection = null
        if (wifiLock.isHeld) wifiLock.release()
        beeper.release()
        scope.cancel()
    }
}
