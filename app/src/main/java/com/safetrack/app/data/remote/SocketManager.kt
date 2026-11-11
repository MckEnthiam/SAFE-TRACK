package com.safetrack.app.data.remote

import com.safetrack.app.data.datastore.SessionManager
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SocketManager @Inject constructor(
    private val sessionManager: SessionManager
) {
    private var socket: Socket? = null

    private val _incomingEvents = MutableSharedFlow<Pair<String, JSONObject>>(extraBufferCapacity = 64)
    val incomingEvents: SharedFlow<Pair<String, JSONObject>> = _incomingEvents.asSharedFlow()

    fun connect() {
        if (socket?.connected() == true) return

        try {
            val token = sessionManager.getAuthToken()
            val url = sessionManager.getServerUrl()

            val options = IO.Options().apply {
                if (!token.isNullOrEmpty()) {
                    auth = mapOf("token" to token)
                }
                reconnection = true
                reconnectionAttempts = 5
                reconnectionDelay = 1000
            }

            socket = IO.socket(url, options)

            socket?.on(Socket.EVENT_CONNECT) {
                // Connected
            }

            socket?.on("alert:update") { args ->
                if (args.isNotEmpty() && args[0] is JSONObject) {
                    _incomingEvents.tryEmit(Pair("alert:update", args[0] as JSONObject))
                }
            }

            socket?.on("position:update") { args ->
                if (args.isNotEmpty() && args[0] is JSONObject) {
                    _incomingEvents.tryEmit(Pair("position:update", args[0] as JSONObject))
                }
            }

            socket?.on("tracker:update") { args ->
                if (args.isNotEmpty() && args[0] is JSONObject) {
                    _incomingEvents.tryEmit(Pair("tracker:update", args[0] as JSONObject))
                }
            }

            socket?.connect()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun joinAlertRoom(alertId: String) {
        val payload = JSONObject().apply {
            put("alertId", alertId)
        }
        socket?.emit("join:alert", payload)
    }

    fun leaveAlertRoom(alertId: String) {
        val payload = JSONObject().apply {
            put("alertId", alertId)
        }
        socket?.emit("leave:alert", payload)
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
    }
}
