package com.encuentraeltelefono.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lo que se ve en la tele: los monigotes, los tiempos y la clasificación.
 * Lo tiene el anfitrión ([HostGame]) y lo recibe un espectador ([RemoteTv]).
 */
interface TvView {
    val phase: HostPhase
    val players: List<Player>
    val hiders: List<Hider>
    val seekerName: String?
    val remainingSec: Int
    val hideRemainingSec: Int
    val countdownSec: Int
    val turnNumber: Int
    val turnResult: String
    val timeLimitSec: Int
    /** Cuántas veces busca cada jugador. */
    val rounds: Int
    val roomCode: String?

    val seeker: Player? get() = players.firstOrNull { it.name == seekerName }
    val connectedCount: Int get() = players.count { it.connected }
    val anyPlayed: Boolean get() = players.any { it.timeLeft != null }

    /** Clasificación: más tiempo sobrante (sumando todas las rondas) primero; los que no han buscado, al final. */
    val ranking: List<Player>
        get() = players.sortedWith(compareByDescending<Player> { it.timeLeft ?: -1 })

    fun player(name: String): Player? = players.firstOrNull { it.name == name }
}

/** Todo lo que se ve en la tele, salvo los relojes (para saber si ha cambiado algo más que la hora). */
fun TvView.structureJson(): JSONObject = JSONObject()
    .put("phase", phase.name)
    .put("seeker", seekerName ?: "")
    .put("turn", turnNumber)
    .put("result", turnResult)
    .put("limit", timeLimitSec)
    .put("rounds", rounds)
    .put("code", roomCode ?: "")
    .put("players", JSONArray().apply {
        players.forEach { p ->
            put(JSONObject().apply {
                put("name", p.name)
                for ((key, value) in p.look.fields()) put(key, value)
                put("connected", p.connected)
                put("timeLeft", p.timeLeft ?: -1)
                put("turns", p.turnsPlayed)
                put("host", p.isHost)
            })
        }
    })
    .put("hiders", JSONArray().apply {
        hiders.forEach { h ->
            put(JSONObject().apply {
                put("name", h.name)
                put("ready", h.ready)
                put("found", h.found)
                put("foundAt", h.foundAtSec ?: -1)
                put("recovered", h.recovered)
            })
        }
    })

/** Los tres relojes, en el orden [remaining, hide, countdown]. */
fun TvView.clocks(): List<Int> = listOf(remainingSec, hideRemainingSec, countdownSec)

/** La tele vista desde el móvil de un espectador: se rellena con lo que manda el anfitrión. */
class RemoteTv : TvView {
    override var phase by mutableStateOf(HostPhase.LOBBY)
        private set
    override var players by mutableStateOf<List<Player>>(emptyList())
        private set
    override var hiders by mutableStateOf<List<Hider>>(emptyList())
        private set
    override var seekerName by mutableStateOf<String?>(null)
        private set
    override var remainingSec by mutableIntStateOf(0)
        private set
    override var hideRemainingSec by mutableIntStateOf(0)
        private set
    override var countdownSec by mutableIntStateOf(0)
        private set
    override var turnNumber by mutableIntStateOf(0)
        private set
    override var turnResult by mutableStateOf("")
        private set
    override var timeLimitSec by mutableIntStateOf(180)
        private set
    override var rounds by mutableIntStateOf(1)
        private set
    override var roomCode by mutableStateOf<String?>(null)
        private set
    /** ¿Ha llegado ya el estado de la partida? */
    var received by mutableStateOf(false)
        private set

    /** Pone al día la tele con un mensaje [com.encuentraeltelefono.net.Msg.STATE]. */
    fun update(message: JSONObject) {
        received = true
        phase = HostPhase.entries.firstOrNull { it.name == message.optString("phase") } ?: HostPhase.LOBBY
        seekerName = message.optString("seeker").ifEmpty { null }
        turnNumber = message.optInt("turn")
        turnResult = message.optString("result")
        timeLimitSec = message.optInt("limit", 180)
        rounds = message.optInt("rounds", 1)
        roomCode = message.optString("code").ifEmpty { null }
        players = message.optJSONArray("players").objects().map { p ->
            Player(
                name = p.optString("name"),
                look = Look.read(p),
                connected = p.optBoolean("connected"),
                timeLeft = p.optInt("timeLeft", -1).takeIf { it >= 0 },
                turnsPlayed = p.optInt("turns"),
                isHost = p.optBoolean("host"),
            )
        }
        hiders = message.optJSONArray("hiders").objects().map { h ->
            Hider(
                name = h.optString("name"),
                ready = h.optBoolean("ready"),
                found = h.optBoolean("found"),
                foundAtSec = h.optInt("foundAt", -1).takeIf { it >= 0 },
                recovered = h.optBoolean("recovered"),
            )
        }
        message.optJSONArray("clocks")?.let { clocks ->
            remainingSec = clocks.optInt(0)
            hideRemainingSec = clocks.optInt(1)
            countdownSec = clocks.optInt(2)
        }
    }

    /** Por internet la hora no llega cada segundo: el espectador cuenta por su cuenta. */
    fun tickClock() {
        when (phase) {
            HostPhase.HIDING -> if (hideRemainingSec > 0) hideRemainingSec--
            HostPhase.COUNTDOWN -> if (countdownSec > 0) countdownSec--
            HostPhase.SEARCHING -> if (remainingSec > 0) remainingSec--
            else -> Unit
        }
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
