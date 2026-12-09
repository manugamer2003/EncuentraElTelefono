package com.encuentraeltelefono.net

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.encuentraeltelefono.game.Look
import com.encuentraeltelefono.net.RoomHost.Companion.BOXES
import com.encuentraeltelefono.net.RoomHost.Companion.HEARTBEAT_MS
import com.encuentraeltelefono.net.RoomHost.Companion.PLAYERS
import com.encuentraeltelefono.net.RoomHost.Companion.ROOMS
import com.encuentraeltelefono.net.RoomHost.Companion.SILENCE_MS
import com.encuentraeltelefono.net.RoomHost.Companion.TAG
import com.encuentraeltelefono.net.RoomHost.Companion.TIMEOUT_MS
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * El móvil de un jugador dentro de una sala por internet. Hace lo mismo que [Connection]
 * (la wifi), pero los mensajes van y vienen a través de Firestore.
 * Todos los avisos llegan en el hilo principal.
 */
class RoomClient(
    context: Context,
    private val scope: CoroutineScope,
    val code: String,
    private val name: String,
    private val look: Look,
    /** Solo mira la partida (no juega). */
    private val spectator: Boolean,
    private val onJoined: (RoomClient) -> Unit,
    /** Falló al entrar: el motivo, y si vale la pena volver a intentarlo (p. ej. sin internet). */
    private val onJoinFailed: (RoomClient, String, Boolean) -> Unit,
    private val onMessage: (Link, JSONObject) -> Unit,
    private val onClosed: (Link) -> Unit,
) : Link {
    private val appContext = context.applicationContext
    private val session = Rooms.newSession()
    private val inbox = Inbox()
    private var me: DocumentReference? = null
    private val outbox = Outbox(scope) { msgs -> me?.update("msgs", msgs) }
    private val registrations = mutableListOf<ListenerRegistration>()
    private var job: Job? = null
    private var hostSeen = SystemClock.elapsedRealtime()
    private var closed = false

    fun start() {
        job = scope.launch {
            try {
                val db = Rooms.db(appContext)
                val uid = withTimeout(TIMEOUT_MS) { Rooms.signIn(appContext) }
                val room = db.collection(ROOMS).document(code)
                val snapshot = withTimeout(TIMEOUT_MS) { room.get().await() }
                if (!snapshot.exists()) {
                    fail("No hay ninguna sala con el código $code. Revisa el código que sale en la tele.", retry = false)
                    return@launch
                }
                val myDoc = room.collection(PLAYERS).document(uid)
                withTimeout(TIMEOUT_MS) {
                    myDoc.set(
                        mapOf(
                            "name" to name,
                            *look.fields().toTypedArray(),
                            "spectator" to spectator,
                            "sesion" to session,
                            "msgs" to emptyList<String>(),
                            "latido" to 0L,
                            "caduca" to Rooms.expiry(),
                        )
                    ).await()
                }
                if (closed) {
                    myDoc.delete()
                    return@launch
                }
                me = myDoc
                hostSeen = SystemClock.elapsedRealtime()
                // Mensajes del anfitrión para este móvil
                registrations += room.collection(BOXES).document(uid).addSnapshotListener { box, _ ->
                    if (closed || box == null || box.getString("sesion") != session) return@addSnapshotListener
                    for (message in inbox.take(box.get("msgs"))) {
                        if (closed) break
                        onMessage(this@RoomClient, message)
                    }
                }
                // Si el anfitrión cierra la sala (o deja de dar señales), se acabó la conexión
                registrations += room.addSnapshotListener { roomSnapshot, _ ->
                    if (roomSnapshot == null) return@addSnapshotListener
                    if (!roomSnapshot.exists()) close() else hostSeen = SystemClock.elapsedRealtime()
                }
                onJoined(this@RoomClient)
                while (isActive) {
                    delay(HEARTBEAT_MS)
                    myDoc.update("latido", FieldValue.increment(1))
                    if (SystemClock.elapsedRealtime() - hostSeen > SILENCE_MS) close()
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Sin respuesta al entrar en la sala", e)
                fail("No se pudo entrar en la sala. Comprueba que tienes conexión a internet.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo entrar en la sala", e)
                fail(
                    if (Rooms.isNetworkProblem(e)) "No se pudo entrar en la sala. Comprueba que tienes conexión a internet."
                    else Rooms.SETUP_ERROR
                )
            }
        }
    }

    private fun fail(reason: String, retry: Boolean = true) {
        if (closed) return
        closed = true
        registrations.forEach { it.remove() }
        onJoinFailed(this, reason, retry)
    }

    override fun send(message: JSONObject) {
        if (!closed && me != null) outbox.add(message)
    }

    override fun closeAfterSending() {
        outbox.flush()
        close()
    }

    override fun close() {
        if (closed) return
        closed = true
        job?.cancel()
        registrations.forEach { it.remove() }
        // Al salir se borra de la sala: el anfitrión lo ve como desconectado al momento
        me?.delete()
        scope.launch(Dispatchers.Main) { onClosed(this@RoomClient) }
    }
}
