package com.encuentraeltelefono.net

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.encuentraeltelefono.game.Look
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * El anfitrión de una sala por internet: crea la sala con un código y recibe
 * a los jugadores a través de Firestore. Sustituye a [HostServer] (la wifi).
 */
class RoomHost(
    context: Context,
    private val scope: CoroutineScope,
    private val listener: HostListener,
) : HostTransport {
    private val appContext = context.applicationContext
    private var room: DocumentReference? = null
    private var registration: ListenerRegistration? = null
    private var job: Job? = null
    private var stopped = false

    /** Un buzón por jugador y por sesión (cada vez que entra en la sala es una sesión nueva). */
    private inner class Mailbox(val uid: String, val session: String) {
        val inbox = Inbox()
        val outbox = Outbox(scope) { msgs ->
            room?.collection(BOXES)?.document(uid)
                ?.set(mapOf("sesion" to session, "msgs" to msgs, "caduca" to Rooms.expiry()))
        }
        var lastSeen = SystemClock.elapsedRealtime()
        /** El anfitrión lo echó (p. ej. nombre repetido): no se vuelve a aceptar esta sesión. */
        var closedByHost = false
    }

    private inner class RoomLink(val box: Mailbox) : Link {
        override fun send(message: org.json.JSONObject) {
            if (!isOnlyClockTick(message)) box.outbox.add(message)
        }

        override fun closeAfterSending() {
            box.outbox.flush()
            close()
        }

        override fun close() {
            box.closedByHost = true
            drop(this)
        }
    }

    private val boxes = mutableMapOf<String, Mailbox>()
    private val links = mutableMapOf<String, RoomLink>()

    override fun start() {
        job = scope.launch {
            try {
                val db = Rooms.db(appContext)
                val uid = withTimeout(TIMEOUT_MS) { Rooms.signIn(appContext) }
                var created: DocumentReference? = null
                var tries = 0
                while (created == null && tries < 6) {
                    tries++
                    val ref = db.collection(ROOMS).document(Rooms.newCode())
                    try {
                        withTimeout(TIMEOUT_MS) {
                            ref.set(mapOf("anfitrion" to uid, "latido" to 0L, "caduca" to Rooms.expiry())).await()
                        }
                        created = ref
                    } catch (e: FirebaseFirestoreException) {
                        // Ese código ya lo usa otra sala: probamos con otro
                        if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                    }
                }
                val ref = created ?: error("No hay códigos libres")
                if (stopped) {
                    ref.delete()
                    return@launch
                }
                room = ref
                listener.onRoomCreated(ref.id)
                registration = ref.collection(PLAYERS).addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        if (!stopped) listener.onServerError("Se ha perdido la conexión con la sala: ${error.code}")
                        return@addSnapshotListener
                    }
                    snapshot?.documentChanges?.forEach(::onPlayerChange)
                }
                var beats = 0
                while (isActive) {
                    delay(CHECK_MS)
                    // Latido: así los jugadores saben que el anfitrión sigue ahí
                    if (++beats % 2 == 0) ref.update("latido", FieldValue.increment(1))
                    dropSilentPlayers()
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Sin respuesta al crear la sala", e)
                fail(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo crear la sala", e)
                fail(Rooms.isNetworkProblem(e))
            }
        }
    }

    private fun fail(network: Boolean) {
        if (stopped) return
        listener.onServerError(
            if (network) "No se pudo crear la sala por internet. Comprueba que este móvil tiene conexión a internet."
            else Rooms.SETUP_ERROR
        )
    }

    private fun onPlayerChange(change: DocumentChange) {
        val doc = change.document
        val uid = doc.id
        if (change.type == DocumentChange.Type.REMOVED) {
            // El jugador ha salido de la sala
            links[uid]?.let(::drop)
            return
        }
        val session = doc.getString("sesion") ?: return
        var box = boxes[uid]
        if (box == null || box.session != session) {
            // Ha vuelto a entrar: la sesión anterior se da por cerrada
            links[uid]?.let(::drop)
            box = Mailbox(uid, session)
            boxes[uid] = box
        }
        box.lastSeen = SystemClock.elapsedRealtime()
        if (box.closedByHost) return
        var link = links[uid]
        if (link == null) {
            link = RoomLink(box)
            links[uid] = link
            listener.onClientConnected(link)
            listener.onMessage(
                link,
                msg(
                    Msg.HELLO,
                    "name" to (doc.getString("name") ?: ""),
                    *Look.read { doc.get(it) }.fields().toTypedArray(),
                    "spectator" to (doc.getBoolean("spectator") ?: false),
                ),
            )
        }
        for (message in box.inbox.take(doc.get("msgs"))) {
            if (links[uid] !== link) break
            listener.onMessage(link, message)
        }
    }

    /** Quien lleva un rato sin dar señales se da por desconectado (puede volver). */
    private fun dropSilentPlayers() {
        val now = SystemClock.elapsedRealtime()
        links.values.filter { now - it.box.lastSeen > SILENCE_MS }.forEach(::drop)
    }

    private fun drop(link: RoomLink) {
        if (links[link.box.uid] !== link) return
        links.remove(link.box.uid)
        listener.onClientClosed(link)
    }

    override fun stop() {
        if (stopped) return
        stopped = true
        job?.cancel()
        registration?.remove()
        links.clear()
        // Borra la sala entera: primero lo de cada jugador y al final la sala
        // (las reglas miran la sala para saber quién es el anfitrión)
        val ref = room ?: return
        Log.i(TAG, "Cerrando la sala ${ref.id}")
        boxes.keys.forEach { uid ->
            logFailure(ref.collection(BOXES).document(uid).delete(), "buzón de $uid")
            logFailure(ref.collection(PLAYERS).document(uid).delete(), "jugador $uid")
        }
        logFailure(ref.delete(), "sala ${ref.id}")
    }

    private fun logFailure(task: com.google.android.gms.tasks.Task<Void>, what: String) {
        task.addOnFailureListener { Log.w(TAG, "No se pudo borrar: $what", it) }
    }

    internal companion object {
        const val TAG = "Salas"
        const val ROOMS = "salas"
        const val PLAYERS = "jugadores"
        const val BOXES = "buzon"
        const val TIMEOUT_MS = 15_000L
        const val CHECK_MS = 10_000L
        /** Los jugadores dan señales cada 20 s; si pasan 65 s sin noticias, se desconectan. */
        const val SILENCE_MS = 65_000L
        const val HEARTBEAT_MS = 20_000L
    }
}
