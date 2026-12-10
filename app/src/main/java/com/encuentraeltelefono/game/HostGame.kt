package com.encuentraeltelefono.game

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.encuentraeltelefono.net.HostListener
import com.encuentraeltelefono.net.HostServer
import com.encuentraeltelefono.net.HostTransport
import com.encuentraeltelefono.net.Link
import com.encuentraeltelefono.net.Msg
import com.encuentraeltelefono.net.RoomHost
import com.encuentraeltelefono.net.findLocalIp
import com.encuentraeltelefono.net.msg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.random.Random

enum class HostPhase { PROFILE, LOBBY, HIDING, COUNTDOWN, SEARCHING, TURN_OVER, GAME_OVER }

data class Player(
    val name: String,
    val look: Look,
    val connected: Boolean = true,
    /** Tiempo que le sobró al buscar (sumando todas sus rondas); null si aún no ha buscado. */
    val timeLeft: Int? = null,
    /** Cuántas veces ha buscado ya en esta partida. */
    val turnsPlayed: Int = 0,
    /** Es el móvil anfitrión (el que se ve en la tele). */
    val isHost: Boolean = false,
    /** Número al azar que decide el orden en que se busca. */
    val order: Double = Random.nextDouble(),
)

/** Un jugador que esconde su móvil en el turno actual. */
data class Hider(
    val name: String,
    val ready: Boolean = false,
    val found: Boolean = false,
    val foundAtSec: Int? = null,
    val recovered: Boolean = false,
)

/**
 * La partida, vista desde el móvil anfitrión (el que se ve en la tele).
 * El anfitrión también juega: en cada turno busca un jugador elegido al azar
 * y todos los demás, anfitrión incluido, esconden su propio móvil.
 * Gana quien termine su turno con más tiempo de sobra.
 *
 * Con [online] los jugadores entran en una sala por internet (código de sala);
 * si no, se conectan por la misma wifi.
 */
class HostGame(context: Context, val online: Boolean = false) : HostListener, TvView {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val transport: HostTransport =
        if (online) RoomHost(appContext, scope, this) else HostServer(appContext, scope, this)
    private val beeps = BeepLoop(appContext, scope)

    override var phase by mutableStateOf(HostPhase.PROFILE)
        private set
    override val players = mutableStateListOf<Player>()
    override val hiders = mutableStateListOf<Hider>()
    override var seekerName by mutableStateOf<String?>(null)
        private set
    /** Tipo de partida elegido (rápida, clásica, larga o personalizada). */
    var preset by mutableStateOf(SettingsStore.loadPreset(appContext))
        private set
    /** Lo que se ha elegido para la partida personalizada. */
    var customSettings by mutableStateOf(SettingsStore.loadCustom(appContext))
        private set
    /** Los ajustes con los que se juega. */
    val settings: GameSettings get() = preset.settings ?: customSettings
    override val timeLimitSec: Int get() = settings.searchSec
    override val rounds: Int get() = settings.rounds
    override var remainingSec by mutableIntStateOf(0)
        private set
    /** Segundos que quedan para esconder los móviles. */
    override var hideRemainingSec by mutableIntStateOf(0)
        private set
    /** Segundos que faltan para que empiece la búsqueda. */
    override var countdownSec by mutableIntStateOf(0)
        private set
    override var turnNumber by mutableIntStateOf(0)
        private set
    override var turnResult by mutableStateOf("")
        private set
    var serverError by mutableStateOf<String?>(null)
        private set
    val localIp: String? = if (online) null else findLocalIp()
    /** Código de la sala por internet (null mientras se crea, o si se juega por wifi). */
    override var roomCode by mutableStateOf<String?>(null)
        private set

    // Perfil del jugador que tiene el móvil anfitrión
    var hostName by mutableStateOf(ProfileStore.loadName(appContext))
    var hostLook by mutableStateOf(ProfileStore.loadLook(appContext))
    /** El móvil anfitrión no se encontró a tiempo y pita para recuperarlo. */
    var hostRecovering by mutableStateOf(false)
        private set

    private val connections = mutableMapOf<String, Link>()
    private val namesByConnection = mutableMapOf<Link, String>()
    /** Móviles que solo miran la partida (no juegan). */
    private val spectators = mutableSetOf<Link>()
    var spectatorCount by mutableIntStateOf(0)
        private set
    private var timerJob: Job? = null

    init {
        transport.start()
        // Mensaje periódico para detectar móviles que se han desconectado
        scope.launch {
            while (isActive) {
                delay(5_000)
                connections.values.forEach { it.send(msg(Msg.PING)) }
                spectators.forEach { it.send(msg(Msg.PING)) }
            }
        }
        // Los espectadores reciben todo lo que se ve en la tele cada vez que cambia algo
        scope.launch {
            var lastStructure = ""
            var lastClocks = emptyList<Int>()
            while (isActive) {
                delay(250)
                if (spectators.isEmpty()) continue
                val structure = structureJson()
                val structureText = structure.toString()
                val clocks = clocks()
                if (structureText != lastStructure) {
                    sendState(structure, clocks, tick = false)
                } else if (clocks != lastClocks) {
                    sendState(structure, clocks, tick = true)
                }
                lastStructure = structureText
                lastClocks = clocks
            }
        }
    }

    val hostPlayer: Player? get() = players.firstOrNull { it.isHost }
    /**
     * El siguiente en buscar: de los conectados que han buscado menos veces, uno al azar
     * (siempre en el mismo orden en cada ronda).
     */
    val nextSeeker: Player?
        get() = players.filter { it.connected && it.turnsPlayed < settings.rounds }
            .minWithOrNull(compareBy<Player>({ it.turnsPlayed }, { it.order }))
    /** Ronda en la que va la partida (la del que busca ahora o el siguiente). */
    val currentRound: Int get() = ((seeker ?: nextSeeker)?.turnsPlayed ?: 0) + 1
    val canStartTurn: Boolean get() = nextSeeker != null && connectedCount >= 2

    /** El móvil anfitrión esconde su móvil en este turno. */
    val hostHider: Hider? get() = hiders.firstOrNull { it.name == hostPlayer?.name }

    // ---------- Perfil del anfitrión ----------

    /** Guarda el nombre y el monigote del anfitrión y abre la sala. Devuelve un error o null. */
    fun confirmHostProfile(): String? {
        val clean = hostName.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return "Escribe tu nombre"
        if (players.any { !it.isHost && it.name.equals(clean, ignoreCase = true) }) {
            return "Ya hay un jugador que se llama así. Usa otro nombre."
        }
        hostName = clean
        ProfileStore.save(appContext, clean, hostLook)
        players.removeAll { it.isHost }
        players.add(0, Player(clean, hostLook, isHost = true))
        phase = HostPhase.LOBBY
        return null
    }

    /** Volver a elegir el monigote del anfitrión (solo antes de que haya jugado nadie). */
    fun editHostProfile() {
        if (phase != HostPhase.LOBBY || anyPlayed) return
        players.removeAll { it.isHost }
        phase = HostPhase.PROFILE
    }

    // ---------- Sala ----------

    /** Elige el tipo de partida (solo en la sala, antes de empezar un turno). */
    fun choosePreset(newPreset: GamePreset) {
        if (phase != HostPhase.LOBBY) return
        preset = newPreset
        SettingsStore.save(appContext, preset, customSettings)
    }

    /** Cambia algo de la partida personalizada. */
    fun updateCustom(newSettings: GameSettings) {
        if (phase != HostPhase.LOBBY) return
        customSettings = newSettings
        preset = GamePreset.PERSONALIZADA
        SettingsStore.save(appContext, preset, customSettings)
    }

    fun removePlayer(name: String) {
        if (phase != HostPhase.LOBBY) return
        players.removeAll { it.name == name && !it.connected && !it.isHost }
    }

    /** Borra los tiempos para jugar otra partida con los mismos jugadores (en otro orden). */
    fun newGame() {
        cancelTimer()
        stopHostBeeping()
        for (i in players.indices) players[i] = players[i].copy(timeLeft = null, turnsPlayed = 0, order = Random.nextDouble())
        players.removeAll { !it.connected }
        hiders.clear()
        seekerName = null
        turnNumber = 0
        phase = HostPhase.LOBBY
        broadcast(waitMsg("Esperando a que empiece la partida…"))
    }

    fun backToLobby() {
        cancelTimer()
        stopHostBeeping()
        hiders.clear()
        seekerName = null
        phase = HostPhase.LOBBY
        broadcast(waitMsg("Esperando a que siga la partida…"))
    }

    // ---------- Turnos ----------

    /** Empieza el turno del siguiente jugador que busca. Los demás esconden su móvil. */
    fun startTurn() {
        if (!canStartTurn) {
            if (nextSeeker == null && anyPlayed) finishGame()
            return
        }
        val newSeeker = nextSeeker ?: return
        stopHostBeeping()
        seekerName = newSeeker.name
        hiders.clear()
        hiders.addAll(players.filter { it.connected && it.name != newSeeker.name }.map { Hider(it.name) })
        turnNumber++
        phase = HostPhase.HIDING
        hideRemainingSec = settings.hideSec
        val limits = arrayOf("limit" to settings.hideSec, "countdown" to settings.countdownSec)
        hiders.forEach { send(it.name, msg(Msg.HIDE, "seeker" to newSeeker.name, *limits)) }
        send(newSeeker.name, msg(Msg.SEEK_PREPARE, "total" to hiders.size, *limits))
        // Tiempo para esconder: si se acaba, empieza la cuenta atrás aunque falte alguien
        timerJob = scope.launch {
            while (hideRemainingSec > 0) {
                delay(1_000)
                hideRemainingSec--
                sendToTurn(msg(Msg.HIDE_TIME, "remaining" to hideRemainingSec, "tick" to true))
            }
            startCountdown()
        }
    }

    /**
     * Todos han escondido su móvil (o se acabó el tiempo para esconder):
     * cuenta atrás ([GameSettings.countdownSec]) y empieza la búsqueda.
     */
    fun startCountdown() {
        if (phase != HostPhase.HIDING) return
        cancelTimer()
        hiders.removeAll { player(it.name)?.connected != true }
        if (hiders.isEmpty()) {
            backToLobby()
            return
        }
        // Quien no llegó a pulsar «¡Ya está escondido!» juega con el móvil donde lo haya dejado
        for (i in hiders.indices) hiders[i] = hiders[i].copy(ready = true)
        phase = HostPhase.COUNTDOWN
        countdownSec = settings.countdownSec
        sendToTurn(msg(Msg.COUNTDOWN, "remaining" to countdownSec))
        timerJob = scope.launch {
            while (countdownSec > 0) {
                delay(1_000)
                countdownSec--
                sendToTurn(msg(Msg.COUNTDOWN, "remaining" to countdownSec, "tick" to true))
            }
            startSearch()
        }
    }

    /** Envía un mensaje al que busca y a todos los que esconden en este turno. */
    private fun sendToTurn(message: JSONObject) {
        seekerName?.let { send(it, message) }
        hiders.forEach { send(it.name, message) }
    }

    /** Pasa al siguiente turno, o al final si ya han buscado todos. */
    fun nextTurn() {
        if (nextSeeker == null) finishGame() else startTurn()
    }

    /** Empieza la búsqueda: los móviles escondidos empiezan a pitar. */
    private fun startSearch() {
        if (phase != HostPhase.COUNTDOWN) return
        cancelTimer()
        hiders.removeAll { player(it.name)?.connected != true }
        if (hiders.isEmpty()) {
            backToLobby()
            return
        }
        remainingSec = settings.searchSec
        phase = HostPhase.SEARCHING
        hiders.forEach {
            send(it.name, msg(Msg.SEARCH, *beepFields(), "seeker" to (seekerName ?: "")))
        }
        sendSeekStatus()
        timerJob = scope.launch {
            while (remainingSec > 0) {
                delay(1_000)
                remainingSec--
                sendSeekStatus(tick = true)
            }
            endTurn()
        }
    }

    /** El anfitrión ya ha escondido su móvil. */
    fun hostReady() {
        hostPlayer?.let { onReady(it.name) }
    }

    /** Han encontrado el móvil anfitrión (alguien ha tocado su pantalla). */
    fun hostFound() {
        hostPlayer?.let { markFound(it.name) }
    }

    /** Se acabó el tiempo y por fin han recuperado el móvil anfitrión. */
    fun hostRecovered() {
        hostPlayer?.let { markRecovered(it.name) }
    }

    /** Marca a un jugador como encontrado (desde su móvil o tocando su monigote en la tele). */
    fun markFound(name: String) {
        if (phase != HostPhase.SEARCHING) return
        val index = hiders.indexOfFirst { it.name == name }
        if (index < 0 || hiders[index].found) return
        hiders[index] = hiders[index].copy(found = true, foundAtSec = timeLimitSec - remainingSec)
        send(name, msg(Msg.ACK_FOUND))
        sendSeekStatus()
        if (hiders.all { it.found }) endTurn()
    }

    fun cancelTurn() {
        // El que buscaba no se apunta tiempo: le volverá a tocar
        backToLobby()
    }

    private fun endTurn() {
        if (phase != HostPhase.SEARCHING) return
        cancelTimer()
        val name = seekerName ?: return
        val allFound = hiders.all { it.found }
        val left = if (allFound) remainingSec else 0
        val index = players.indexOfFirst { it.name == name }
        if (index >= 0) {
            val p = players[index]
            players[index] = p.copy(timeLeft = (p.timeLeft ?: 0) + left, turnsPlayed = p.turnsPlayed + 1)
        }

        val unfound = hiders.filter { !it.found }
        turnResult = if (allFound) {
            "¡$name los ha encontrado a todos con ${formatTime(left)} de sobra!"
        } else {
            "¡Se acabó el tiempo! A $name le faltó encontrar a ${unfound.joinToString { it.name }}."
        }
        phase = HostPhase.TURN_OVER
        // Los que no se encontraron siguen pitando para poder recuperarlos
        unfound.forEach { send(it.name, msg(Msg.TIMEOUT)) }
        players.filter { p -> unfound.none { it.name == p.name } }
            .forEach { send(it.name, waitMsg("$turnResult\n¡Mirad la tele!")) }
    }

    fun markRecovered(name: String) {
        val index = hiders.indexOfFirst { it.name == name }
        if (index >= 0) hiders[index] = hiders[index].copy(recovered = true)
        if (name == hostPlayer?.name) stopHostBeeping()
    }

    private fun finishGame() {
        cancelTimer()
        stopHostBeeping()
        phase = HostPhase.GAME_OVER
        val winner = ranking.firstOrNull { it.timeLeft != null }
        broadcast(waitMsg(if (winner != null) "🏆 ¡Ha ganado ${winner.name}!" else "Fin de la partida"))
    }

    /** Cómo pitan los móviles escondidos («diff» es para móviles con una versión anterior de la app). */
    private fun beepFields(): Array<Pair<String, Any>> = arrayOf(
        "every" to settings.beepEverySec * 1_000,
        "vol" to settings.beepVolume.name,
        "diff" to Difficulty.entries.minBy { kotlin.math.abs(it.intervalMs - settings.beepEverySec * 1_000L) }.name,
    )

    private fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    /** [tick]: solo cambia el reloj (por internet no se manda: cada móvil cuenta los segundos). */
    private fun sendSeekStatus(tick: Boolean = false) {
        val name = seekerName ?: return
        send(
            name,
            msg(
                Msg.SEEK_STATUS,
                "remaining" to remainingSec,
                "found" to hiders.count { it.found },
                "total" to hiders.size,
                "tick" to tick,
            ),
        )
    }

    // ---------- El móvil anfitrión como jugador ----------

    /**
     * Lo que a los demás les llega por la red, al anfitrión le llega aquí.
     * Solo le importa el sonido: todo lo demás ya se ve en su pantalla (la tele).
     */
    private fun onLocalMessage(message: JSONObject) {
        when (message.optString("t")) {
            Msg.SEARCH -> beeps.start(settings.beepEverySec * 1_000L, settings.beepVolume.volume)
            Msg.ACK_FOUND, Msg.HIDE -> stopHostBeeping()
            Msg.TIMEOUT -> {
                hostRecovering = true
                beeps.startRecover()
            }
            Msg.WAIT -> if (!hostRecovering) stopHostBeeping()
        }
    }

    private fun stopHostBeeping() {
        hostRecovering = false
        beeps.stop()
    }

    // ---------- Red ----------

    private fun waitMsg(text: String) = msg(Msg.WAIT, "text" to text)

    private fun send(name: String, message: JSONObject) {
        if (name == hostPlayer?.name) onLocalMessage(message) else connections[name]?.send(message)
    }

    private fun broadcast(message: JSONObject) {
        connections.values.forEach { it.send(message) }
        if (hostPlayer != null) onLocalMessage(message)
    }

    override fun onClientConnected(link: Link) {
        // Esperamos a su mensaje HELLO con el nombre y el monigote
    }

    override fun onMessage(link: Link, message: JSONObject) {
        if (message.optString("t") == Msg.HELLO) {
            onHello(link, message)
            return
        }
        val name = namesByConnection[link] ?: return
        when (message.optString("t")) {
            Msg.READY -> onReady(name)
            Msg.FOUND -> markFound(name)
            Msg.RECOVERED -> markRecovered(name)
        }
    }

    private fun onHello(connection: Link, message: JSONObject) {
        if (message.optBoolean("spectator")) {
            onSpectatorHello(connection)
            return
        }
        val name = message.optString("name").trim().take(MAX_NAME_LENGTH)
        val look = Look.read(message)
        if (name.isEmpty()) {
            connection.send(msg(Msg.REJECT, "reason" to "Escribe tu nombre"))
            connection.closeAfterSending()
            return
        }
        val index = players.indexOfFirst { it.name.equals(name, ignoreCase = true) }
        // El anfitrión siempre cuenta como conectado, así que nadie puede usar su nombre
        if (index >= 0 && players[index].connected) {
            connection.send(msg(Msg.REJECT, "reason" to "Ya hay alguien que se llama ${players[index].name}. Usa otro nombre."))
            connection.closeAfterSending()
            return
        }
        val finalName: String
        if (index >= 0) {
            // Vuelve un jugador que se había desconectado: conserva su tiempo
            finalName = players[index].name
            players[index] = players[index].copy(look = look, connected = true)
        } else {
            finalName = name
            players.add(Player(name, look))
        }
        connections[finalName] = connection
        namesByConnection[connection] = finalName
        connection.send(msg(Msg.WELCOME))
        sendCurrentState(finalName)
    }

    /** Entra un móvil que solo mira la partida: recibe lo que se ve en la tele. */
    private fun onSpectatorHello(link: Link) {
        spectators += link
        spectatorCount = spectators.size
        link.send(msg(Msg.WELCOME))
        sendState(structureJson(), clocks(), tick = false, only = link)
    }

    /**
     * Manda a los espectadores todo lo que se ve en la tele. [tick]: solo han cambiado
     * los relojes (por internet no se manda: el espectador cuenta los segundos solo).
     */
    private fun sendState(structure: JSONObject, clocks: List<Int>, tick: Boolean, only: Link? = null) {
        val message = JSONObject(structure.toString())
            .put("t", Msg.STATE)
            .put("clocks", org.json.JSONArray(clocks))
            .put("tick", tick)
        if (only != null) only.send(message) else spectators.forEach { it.send(message) }
    }

    /** Pone al día a un jugador que acaba de entrar. */
    private fun sendCurrentState(name: String) {
        when (phase) {
            HostPhase.PROFILE, HostPhase.LOBBY -> send(name, waitMsg("Esperando a que empiece la partida…"))
            HostPhase.HIDING -> when {
                name == seekerName ->
                    send(name, msg(Msg.SEEK_PREPARE, "total" to hiders.size, "limit" to hideRemainingSec))
                else -> {
                    // Aún le da tiempo a esconder su móvil en este turno
                    val index = hiders.indexOfFirst { it.name == name }
                    if (index >= 0) hiders[index] = Hider(name) else hiders.add(Hider(name))
                    send(name, msg(Msg.HIDE, "seeker" to (seekerName ?: ""), "limit" to hideRemainingSec))
                    send(seekerName ?: "", msg(Msg.SEEK_PREPARE, "total" to hiders.size, "limit" to hideRemainingSec))
                }
            }
            HostPhase.COUNTDOWN -> when {
                name == seekerName -> {
                    send(name, msg(Msg.SEEK_PREPARE, "total" to hiders.size, "limit" to 0))
                    send(name, msg(Msg.COUNTDOWN, "remaining" to countdownSec))
                }
                hiders.any { it.name == name } -> {
                    // Su móvil ya está escondido: que siga a oscuras
                    send(name, msg(Msg.HIDE, "seeker" to (seekerName ?: ""), "limit" to 0))
                    send(name, msg(Msg.COUNTDOWN, "remaining" to countdownSec))
                }
                else -> send(name, waitMsg("Hay un turno en marcha. ¡Jugarás en el siguiente!"))
            }
            HostPhase.SEARCHING -> {
                if (name == seekerName) {
                    send(name, msg(Msg.SEEK_PREPARE, "total" to hiders.size))
                    sendSeekStatus()
                } else {
                    send(name, waitMsg("Hay un turno en marcha. ¡Jugarás en el siguiente!"))
                }
            }
            HostPhase.TURN_OVER -> send(name, waitMsg("$turnResult\n¡Mirad la tele!"))
            HostPhase.GAME_OVER -> send(name, waitMsg("Fin de la partida. ¡Mirad la tele!"))
        }
    }

    private fun onReady(name: String) {
        if (phase != HostPhase.HIDING) return
        val index = hiders.indexOfFirst { it.name == name }
        if (index < 0) return
        hiders[index] = hiders[index].copy(ready = true)
        // Cuando todos han escondido su móvil, empieza la búsqueda sola
        if (hiders.all { it.ready || player(it.name)?.connected != true }) startCountdown()
    }

    override fun onClientClosed(link: Link) {
        if (spectators.remove(link)) {
            spectatorCount = spectators.size
            return
        }
        val name = namesByConnection.remove(link) ?: return
        if (connections[name] === link) connections.remove(name)
        val index = players.indexOfFirst { it.name == name }
        if (index >= 0) players[index] = players[index].copy(connected = false)
        if (phase == HostPhase.HIDING) {
            // Si no llegó a esconderlo, deja de contar en este turno
            hiders.removeAll { it.name == name && !it.ready }
            if (hiders.isNotEmpty() && hiders.all { it.ready || player(it.name)?.connected != true }) startCountdown()
        }
        // Durante la búsqueda sigue contando: se puede marcar tocando su monigote
    }

    override fun onServerError(message: String) {
        serverError = message
    }

    /** Vuelve a intentar crear la sala por internet si falló. */
    fun retryRoom() {
        if (!online || roomCode != null) return
        serverError = null
        transport.start()
    }

    override fun onRoomCreated(code: String) {
        roomCode = code
        serverError = null
    }

    fun close() {
        cancelTimer()
        beeps.release()
        transport.stop()
        connections.values.toList().forEach { it.close() }
        spectators.toList().forEach { it.close() }
        scope.cancel()
    }
}
