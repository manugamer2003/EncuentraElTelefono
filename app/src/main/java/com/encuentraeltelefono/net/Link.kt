package com.encuentraeltelefono.net

import org.json.JSONObject

/**
 * Conexión entre el anfitrión y el móvil de un jugador, sea por la wifi ([Connection])
 * o por una sala en internet ([RoomLink], [RoomClient]).
 */
interface Link {
    fun send(message: JSONObject)
    /** Envía lo que quede pendiente y después cierra. */
    fun closeAfterSending()
    fun close()
}

/** Lo que le llega al anfitrión desde los móviles de los jugadores. Siempre en el hilo principal. */
interface HostListener {
    fun onClientConnected(link: Link)
    fun onMessage(link: Link, message: JSONObject)
    fun onClientClosed(link: Link)
    fun onServerError(message: String)
    /** Solo en salas por internet: la sala ya está creada con este código. */
    fun onRoomCreated(code: String) {}
}

/** Cómo recibe el anfitrión a los jugadores: por la wifi ([HostServer]) o por internet ([RoomHost]). */
interface HostTransport {
    fun start()
    fun stop()
}
