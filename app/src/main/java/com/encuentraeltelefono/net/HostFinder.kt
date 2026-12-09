package com.encuentraeltelefono.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Busca al anfitrión en la wifi. Cuando lo encuentra llama a [onFound]
 * (desde un hilo en segundo plano) con su IP y puerto.
 */
class HostFinder(
    context: Context,
    private val onFound: (host: String, port: Int) -> Unit,
) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private var discovery: NsdManager.DiscoveryListener? = null
    private val resolving = AtomicBoolean(false)

    fun start() {
        stop()
        resolving.set(false)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) {}

            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceName.startsWith(NSD_SERVICE_NAME) && resolving.compareAndSet(false, true)) {
                    resolve(info)
                }
            }
        }
        discovery = listener
        try {
            nsd.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
            discovery = null
        }
    }

    @Suppress("DEPRECATION")
    private fun resolve(info: NsdServiceInfo) {
        try {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    resolving.set(false)
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    val address = info.host?.hostAddress
                    if (address == null) {
                        resolving.set(false)
                    } else {
                        onFound(address, info.port)
                    }
                }
            })
        } catch (_: Exception) {
            resolving.set(false)
        }
    }

    fun stop() {
        discovery?.let {
            try {
                nsd.stopServiceDiscovery(it)
            } catch (_: Exception) {
            }
        }
        discovery = null
    }
}
