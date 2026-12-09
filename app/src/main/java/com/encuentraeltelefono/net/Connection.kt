package com.encuentraeltelefono.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Una conexión TCP que envía y recibe mensajes JSON (uno por línea).
 * Los avisos (onMessage / onClosed) llegan siempre en el hilo principal.
 */
class Connection(
    private val socket: Socket,
    private val scope: CoroutineScope,
    private val onMessage: (Connection, JSONObject) -> Unit,
    private val onClosed: (Connection) -> Unit,
) {
    private val outgoing = Channel<String>(Channel.UNLIMITED)
    private val closed = AtomicBoolean(false)

    fun start() {
        scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    val message = try {
                        JSONObject(line)
                    } catch (_: JSONException) {
                        continue
                    }
                    withContext(Dispatchers.Main) { onMessage(this@Connection, message) }
                }
            } catch (_: IOException) {
                // conexión cortada
            }
            close()
        }
        scope.launch(Dispatchers.IO) {
            try {
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                for (line in outgoing) {
                    writer.write(line)
                    writer.write("\n")
                    writer.flush()
                }
            } catch (_: IOException) {
            }
            close()
        }
    }

    /** Envía lo que quede pendiente y después cierra. */
    fun closeAfterSending() {
        outgoing.close()
    }

    fun send(message: JSONObject) {
        if (!closed.get()) outgoing.trySend(message.toString())
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        outgoing.close()
        try {
            socket.close()
        } catch (_: IOException) {
        }
        scope.launch(Dispatchers.Main) { onClosed(this@Connection) }
    }
}
