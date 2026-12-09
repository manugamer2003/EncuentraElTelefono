package com.encuentraeltelefono.net

import android.content.Context
import com.encuentraeltelefono.BuildConfig
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONException
import org.json.JSONObject
import java.util.Date
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.random.Random

/**
 * Salas por internet con Firebase (Firestore).
 *
 *  salas/{código}                 anfitrion, latido, caduca     (lo escribe el anfitrión)
 *  salas/{código}/jugadores/{id}  name, color, hat, sesion, msgs, latido, caduca
 *                                 (lo escribe cada jugador: sus mensajes para el anfitrión)
 *  salas/{código}/buzon/{id}      sesion, msgs, caduca
 *                                 (lo escribe el anfitrión: sus mensajes para ese jugador)
 *
 * Cada jugador entra con una cuenta anónima de Firebase (sin correo ni contraseña).
 * Nadie ve la IP de nadie: todos hablan solo con los servidores de Google.
 */
object Rooms {
    /** ¿Se compiló la app con la configuración de Firebase? */
    val isAvailable: Boolean get() = BuildConfig.FIREBASE_PROJECT_ID.isNotEmpty()

    const val CODE_LENGTH = 6
    /** Letras y números que no se confunden entre sí (sin 0/O ni 1/I). */
    private const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    /** Las salas se borran solas al día siguiente (política TTL de Firestore sobre «caduca»). */
    private const val EXPIRY_MS = 24L * 60 * 60 * 1000

    private var app: FirebaseApp? = null

    @Synchronized
    private fun app(context: Context): FirebaseApp {
        app?.let { return it }
        val existing = FirebaseApp.getApps(context).firstOrNull { it.name == APP_NAME }
        val created = existing ?: run {
            val options = FirebaseOptions.Builder()
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .build()
            val newApp = FirebaseApp.initializeApp(context.applicationContext, options, APP_NAME)
            val db = FirebaseFirestore.getInstance(newApp)
            val emulator = BuildConfig.FIREBASE_EMULATOR_HOST
            if (emulator.isNotEmpty()) {
                db.useEmulator(emulator, 8080)
                FirebaseAuth.getInstance(newApp).useEmulator(emulator, 9099)
            }
            // Sin caché en disco: en una partida en directo solo vale lo que dice el servidor
            db.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()
            newApp
        }
        app = created
        return created
    }

    fun db(context: Context): FirebaseFirestore = FirebaseFirestore.getInstance(app(context))

    /** Entra con una cuenta anónima y devuelve su identificador. */
    suspend fun signIn(context: Context): String {
        val auth = FirebaseAuth.getInstance(app(context))
        auth.currentUser?.let { return it.uid }
        return auth.signInAnonymously().await().user?.uid ?: error("Sin usuario")
    }

    fun newCode(): String = (1..CODE_LENGTH).map { CODE_CHARS[Random.nextInt(CODE_CHARS.length)] }.joinToString("")

    /** Deja solo letras y números válidos, en mayúsculas. */
    fun cleanCode(text: String): String = text.uppercase().filter { it in CODE_CHARS }.take(CODE_LENGTH)

    fun expiry(): Timestamp = Timestamp(Date(System.currentTimeMillis() + EXPIRY_MS))

    fun newSession(): String = List(12) { CODE_CHARS[Random.nextInt(CODE_CHARS.length)] }.joinToString("")

    const val SETUP_ERROR = "Firebase ha rechazado la conexión. Falta terminar de configurar el proyecto de Firebase " +
        "(Authentication anónima, Firestore y sus reglas: mira el README)."

    /** ¿Falló por no tener internet (y no por la configuración de Firebase)? */
    fun isNetworkProblem(e: Exception): Boolean =
        e is FirebaseNetworkException ||
            (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE)

    private const val APP_NAME = "salas"
}

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) cont.resume(task.result)
        else cont.resumeWithException(task.exception ?: IllegalStateException("Error de Firebase"))
    }
}

/** Mensajes de una sala que no hace falta mandar por internet: cada móvil cuenta los segundos por su cuenta. */
internal fun isOnlyClockTick(message: JSONObject): Boolean =
    message.optString("t") == Msg.PING || message.optBoolean("tick")

/**
 * Mensajes pendientes de un lado de la sala. Se guardan los últimos en un documento;
 * varios mensajes seguidos se escriben juntos, en una sola escritura.
 */
internal class Outbox(private val scope: CoroutineScope, private val write: (List<String>) -> Unit) {
    private var seq = 0L
    private val recent = ArrayDeque<String>()
    private var scheduled = false

    fun add(message: JSONObject) {
        seq++
        recent.addLast(JSONObject(message.toString()).put(SEQ_FIELD, seq).toString())
        while (recent.size > KEEP) recent.removeFirst()
        if (!scheduled) {
            scheduled = true
            // Dispatchers.Main (no .immediate): espera a que acabe lo que se está haciendo ahora
            scope.launch(Dispatchers.Main) { if (scheduled) flush() }
        }
    }

    fun flush() {
        scheduled = false
        write(recent.toList())
    }

    private companion object {
        const val KEEP = 30
    }
}

/** Lee los mensajes nuevos (los que aún no se habían leído) de un documento de la sala. */
internal class Inbox {
    private var last = 0L

    fun take(raw: Any?): List<JSONObject> {
        val list = raw as? List<*> ?: return emptyList()
        val fresh = list.mapNotNull { item ->
            try {
                JSONObject(item as? String ?: return@mapNotNull null)
            } catch (_: JSONException) {
                null
            }
        }.filter { it.optLong(SEQ_FIELD) > last }.sortedBy { it.optLong(SEQ_FIELD) }
        fresh.lastOrNull()?.let { last = it.optLong(SEQ_FIELD) }
        return fresh
    }
}

private const val SEQ_FIELD = "_n"
