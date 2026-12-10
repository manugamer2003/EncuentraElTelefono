package com.encuentraeltelefono.game

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.encuentraeltelefono.net.Connection
import com.encuentraeltelefono.net.GAME_PORT
import com.encuentraeltelefono.net.HostFinder
import com.encuentraeltelefono.net.Link
import com.encuentraeltelefono.net.Msg
import com.encuentraeltelefono.net.RoomClient
import com.encuentraeltelefono.net.Rooms
import com.encuentraeltelefono.net.msg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket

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

/** Modo del candado de la wifi: el de baja latencia solo existe desde Android 10. */
@Suppress("DEPRECATION")
private fun wifiLockMode(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
    else WifiManager.WIFI_MODE_FULL_HIGH_PERF

/**
 * La partida vista desde el móvil de un jugador.
 * Con [spectator] el móvil no juega: solo enseña lo que se ve en la tele ([tv]),
 * por ejemplo para emitirlo al Chromecast mientras el móvil anfitrión está escondido.
 */
class PlayerGame(context: Context, val spectator: Boolean = false) {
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
    /** Segundos que quedan para esconder los móviles. */
    var hideRemaining by mutableIntStateOf(0)
        private set
    /** Segundos hasta que empieza la búsqueda; -1 si aún no ha empezado la cuenta atrás. */
    var countdown by mutableIntStateOf(-1)
        private set
    /** Segundos de cuenta atrás que ha elegido el anfitrión para esta partida. */
    var countdownTotal by mutableIntStateOf(15)
        private set
    /** Se cortó la conexión en mitad de la búsqueda (el móvil sigue pitando igual). */
    var connectionLost by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Última sala por internet en la que se ha entrado (para volver a entrar). */
    var roomCode by mutableStateOf("")
        private set

    private val beeps = BeepLoop(appContext, scope)
    private var connection: Link? = null
    private var clockJob: Job? = null
    private var rejected = false

    private val finder = HostFinder(appContext) { host, port ->
        scope.launch { connectTo(host, port) }
    }

    private val wifiLock = appContext.getSystemService(WifiManager::class.java)
        .createWifiLock(wifiLockMode(), "EncuentraElTelefono:wifi")
        .apply { setReferenceCounted(false) }

    /** Lo que se ve en la tele (solo para el espectador). */
    val tv = RemoteTv()

    init {
        // El espectador no necesita monigote: busca la partida directamente
        if (spectator) lookForHost()
    }

    /** Nombre con el que se presenta este móvil al anfitrión (el espectador no tiene). */
    private val helloName: String get() = if (spectator) "" else name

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
        roomCode = ""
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
                    msg(Msg.HELLO, "name" to helloName, *look.fields().toTypedArray(), "spectator" to spectator)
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

    /** Entra en una sala por internet con el código que sale en la tele. */
    fun joinRoom(code: String) {
        val clean = Rooms.cleanCode(code)
        if (clean.length != Rooms.CODE_LENGTH || phase == PlayerPhase.CONNECTING || connection != null) return
        finder.stop()
        phase = PlayerPhase.CONNECTING
        error = null
        rejected = false
        roomCode = clean
        val client = RoomClient(
            appContext, scope, clean, helloName, look, spectator,
            onJoined = { joined ->
                if (connection === joined) {
                    wifiLock.acquire()
                    connectionLost = false
                    waitingText = "Dentro de la sala $clean. Esperando…"
                    phase = PlayerPhase.WAITING
                }
            },
            onJoinFailed = { failed, reason, retry ->
                if (connection === failed) {
                    connection = null
                    error = reason
                    lookForHost()
                    if (retry) retryAsSpectator()
                }
            },
            onMessage = ::onMessage,
            onClosed = ::onClosed,
        )
        connection = client
        client.start()
    }

    /**
     * El espectador suele estar emitiendo a la tele sin nadie al lado: si se corta,
     * vuelve a entrar solo en la misma sala (por wifi ya vuelve solo al encontrar al anfitrión).
     */
    private fun retryAsSpectator() {
        if (!spectator || roomCode.isEmpty()) return
        scope.launch {
            delay(5_000)
            if (connection == null && phase == PlayerPhase.LOOKING_FOR_HOST) reconnect()
        }
    }

    /** Volver a conectar tras perder la conexión: a la misma sala, o buscando en la wifi. */
    fun reconnect() {
        if (connection != null) return
        val lastRoom = roomCode
        if (lastRoom.isNotEmpty()) joinRoom(lastRoom) else lookForHost()
    }

    /**
     * Por internet el anfitrión no manda el reloj cada segundo: el móvil cuenta los segundos
     * por su cuenta y se corrige cada vez que llega la hora buena.
     */
    private fun restartClock() {
        clockJob?.cancel()
        clockJob = scope.launch {
            while (isActive) {
                delay(1_000)
                if (spectator) {
                    tv.tickClock()
                    continue
                }
                when {
                    countdown > 0 -> countdown--
                    phase == PlayerPhase.SEEKER && seekStarted -> if (seekRemaining > 0) seekRemaining--
                    countdown < 0 && hideRemaining > 0 &&
                        (phase == PlayerPhase.HIDE || phase == PlayerPhase.HIDDEN_READY || phase == PlayerPhase.SEEKER) ->
                        hideRemaining--
                }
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

    private fun onMessage(from: Link, message: JSONObject) {
        if (from !== connection) return
        if (message.optString("t") == Msg.STATE) {
            tv.update(message)
            restartClock()
            return
        }
        if (spectator) return
        when (message.optString("t")) {
            Msg.REJECT -> {
                rejected = true
                error = message.optString("reason")
                from.close()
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
                hideRemaining = message.optInt("limit")
                countdownTotal = message.optInt("countdown", 15)
                countdown = -1
                phase = PlayerPhase.HIDE
                restartClock()
            }
            Msg.HIDE_TIME -> {
                hideRemaining = message.optInt("remaining")
                restartClock()
            }
            Msg.COUNTDOWN -> {
                countdown = message.optInt("remaining")
                // Se acabó el tiempo para esconder: el móvil se queda donde esté
                if (phase == PlayerPhase.HIDE) phase = PlayerPhase.HIDDEN_READY
                restartClock()
            }
            Msg.SEEK_PREPARE -> {
                stopBeeping()
                seekTotal = message.optInt("total")
                if (phase != PlayerPhase.SEEKER) {
                    seekStarted = false
                    seekFound = 0
                    countdown = -1
                }
                countdownTotal = message.optInt("countdown", 15)
                hideRemaining = message.optInt("limit")
                phase = PlayerPhase.SEEKER
                restartClock()
            }
            Msg.SEEK_STATUS -> {
                seekStarted = true
                seekRemaining = message.optInt("remaining")
                seekFound = message.optInt("found")
                seekTotal = message.optInt("total")
                restartClock()
            }
            Msg.SEARCH -> {
                seekerName = message.optString("seeker")
                phase = PlayerPhase.SEARCHING
                val every = message.optLong("every")
                val volume = BeepVolume.entries.firstOrNull { it.name == message.optString("vol") }
                if (every > 0 && volume != null) {
                    beeps.start(every, volume.volume)
                } else {
                    // Anfitrión con una versión anterior de la app
                    beeps.start(Difficulty.entries.firstOrNull { it.name == message.optString("diff") } ?: Difficulty.NORMAL)
                }
            }
            Msg.ACK_FOUND -> {
                stopBeeping()
                phase = PlayerPhase.FOUND
            }
            Msg.TIMEOUT -> {
                if (phase == PlayerPhase.SEARCHING || phase == PlayerPhase.HIDDEN_READY) {
                    phase = PlayerPhase.RECOVER
                    beeps.startRecover()
                }
            }
        }
    }

    private fun onClosed(closed: Link) {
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
                retryAsSpectator()
            }
        }
    }

    private fun stopBeeping() = beeps.stop()

    fun close() {
        stopBeeping()
        finder.stop()
        connection?.close()
        connection = null
        if (wifiLock.isHeld) wifiLock.release()
        beeps.release()
        scope.cancel()
    }
}
