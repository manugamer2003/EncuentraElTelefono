package com.encuentraeltelefono.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket

/**
 * Servidor del anfitrión: acepta a los teléfonos escondidos y se anuncia en la wifi
 * (NSD / mDNS) para que lo encuentren solos.
 */
class HostServer(
    context: Context,
    private val scope: CoroutineScope,
    private val listener: Listener,
) {
    interface Listener {
        fun onClientConnected(connection: Connection)
        fun onMessage(connection: Connection, message: JSONObject)
        fun onClientClosed(connection: Connection)
        fun onServerError(message: String)
    }

    private val nsd = context.getSystemService(NsdManager::class.java)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var stopped = false
    private var registration: NsdManager.RegistrationListener? = null

    fun start() {
        scope.launch(Dispatchers.IO) {
            try {
                val server = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(GAME_PORT))
                }
                serverSocket = server
                if (stopped) {
                    server.close()
                    return@launch
                }
                withContext(Dispatchers.Main) { registerService(server.localPort) }
                while (true) {
                    val socket = server.accept()
                    socket.tcpNoDelay = true
                    socket.keepAlive = true
                    val connection = Connection(socket, scope, listener::onMessage, listener::onClientClosed)
                    withContext(Dispatchers.Main) { listener.onClientConnected(connection) }
                    connection.start()
                }
            } catch (_: IOException) {
                if (!stopped) {
                    withContext(Dispatchers.Main) {
                        listener.onServerError(
                            "No se pudo abrir la partida en la red. Comprueba que estás conectado a una wifi " +
                                "y que la app no está abierta dos veces como anfitrión."
                        )
                    }
                }
            }
        }
    }

    private fun registerService(servicePort: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = NSD_SERVICE_NAME
            serviceType = NSD_SERVICE_TYPE
            port = servicePort
        }
        val registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registration = registrationListener
        try {
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, registrationListener)
        } catch (_: Exception) {
            registration = null
        }
    }

    fun stop() {
        stopped = true
        registration?.let {
            try {
                nsd.unregisterService(it)
            } catch (_: Exception) {
            }
        }
        registration = null
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
    }
}
