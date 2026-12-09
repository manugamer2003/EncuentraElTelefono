package com.encuentraeltelefono.net

import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface

/** Puerto TCP fijo, para poder conectar a mano escribiendo solo la IP. */
const val GAME_PORT = 47321
const val NSD_SERVICE_TYPE = "_encuentratel._tcp"
const val NSD_SERVICE_NAME = "EncuentraElTelefono"

/**
 * Mensajes entre el anfitrión y los teléfonos escondidos.
 * Cada mensaje es un objeto JSON en una línea; el campo "t" es el tipo.
 */
object Msg {
    // Móvil del jugador -> anfitrión
    const val HELLO = "hello"           // name, color, hat, face, outfit; spectator: solo mira
    const val READY = "ready"           // ya he escondido mi móvil
    const val FOUND = "found"           // el que busca me ha encontrado
    const val RECOVERED = "recovered"   // me han recuperado tras acabar el tiempo

    // Anfitrión -> móvil del jugador
    const val WELCOME = "welcome"
    const val REJECT = "reject"         // reason
    const val WAIT = "wait"             // text: qué mostrar mientras espera
    const val HIDE = "hide"             // seeker, limit: quien busca y segundos para esconder
    const val HIDE_TIME = "hide_time"   // remaining: segundos que quedan para esconder
    const val COUNTDOWN = "countdown"   // remaining: segundos hasta que empieza la búsqueda
    const val SEEK_PREPARE = "seek_prepare" // total, limit: te toca buscar, cierra los ojos
    const val SEARCH = "search"         // diff, seeker: empieza a pitar
    const val SEEK_STATUS = "seek_status"   // remaining, found, total (para el que busca)
    const val ACK_FOUND = "ack_found"
    const val TIMEOUT = "timeout"       // se acabó el tiempo y no te encontraron
    const val PING = "ping"
    /** Para los espectadores: todo lo que se ve en la tele (ver TvView.structureJson) y los relojes. */
    const val STATE = "state"
}

fun msg(type: String, vararg fields: Pair<String, Any>): JSONObject =
    JSONObject().apply {
        put("t", type)
        for ((key, value) in fields) put(key, value)
    }

/** IP de este teléfono en la red local (wifi o zona wifi), para mostrarla en pantalla. */
fun findLocalIp(): String? = try {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }
        // Preferimos interfaces wifi / zona wifi
        .sortedByDescending { it.name.startsWith("wlan") || it.name.startsWith("ap") || it.name.startsWith("swlan") }
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        ?.hostAddress
} catch (_: Exception) {
    null
}
