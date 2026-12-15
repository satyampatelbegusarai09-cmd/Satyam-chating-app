package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

sealed class RealtimeEvent {
    data class MessageChanged(val conversationId: String?) : RealtimeEvent()
    data object NotificationInserted : RealtimeEvent()
    data object ConversationUpdated : RealtimeEvent()
}

class SupabaseRealtimeClient(
    private val client: OkHttpClient,
    private val scope: CoroutineScope
) {
    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<RealtimeEvent> = _events.asSharedFlow()

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var refCounter = 1

    fun connect(accessToken: String) {
        if (!SupabaseConfig.isConfigured || accessToken.isBlank()) return
        disconnect()

        val request = Request.Builder()
            .url(SupabaseConfig.realtimeWebsocketUrl())
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                joinPostgresChanges(ws, accessToken)
                startHeartbeat(ws)
            }

            override fun onMessage(ws: WebSocket, text: String) {
                parseRealtimePayload(text)
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                Log.w("SupabaseRealtime", "Realtime connection interrupted: ${t.message}")
                heartbeatJob?.cancel()
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                heartbeatJob?.cancel()
            }
        })
    }

    private fun joinPostgresChanges(ws: WebSocket, accessToken: String) {
        val joinPayload = JSONObject().apply {
            put("topic", "realtime:public")
            put("event", "phx_join")
            put("ref", (refCounter++).toString())
            put("payload", JSONObject().apply {
                put("access_token", accessToken)
                put("config", JSONObject().apply {
                    put("broadcast", JSONObject().put("self", false))
                    put("postgres_changes", org.json.JSONArray().apply {
                        put(JSONObject().apply {
                            put("event", "*")
                            put("schema", "public")
                            put("table", "messages")
                        })
                        put(JSONObject().apply {
                            put("event", "*")
                            put("schema", "public")
                            put("table", "conversations")
                        })
                        put(JSONObject().apply {
                            put("event", "INSERT")
                            put("schema", "public")
                            put("table", "notifications")
                        })
                    })
                })
            })
        }
        ws.send(joinPayload.toString())
    }

    private fun startHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(25_000L)
                val beat = JSONObject().apply {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("payload", JSONObject())
                    put("ref", (refCounter++).toString())
                }
                ws.send(beat.toString())
            }
        }
    }

    private fun parseRealtimePayload(raw: String) {
        runCatching {
            val json = JSONObject(raw)
            val event = json.optString("event")
            if (event == "postgres_changes") {
                val data = json.optJSONObject("payload")?.optJSONObject("data")
                val table = data?.optString("table") ?: ""
                val record = data?.optJSONObject("record")
                when (table) {
                    "messages" -> {
                        val convId = record?.optString("conversation_id")?.ifBlank { null }
                        _events.tryEmit(RealtimeEvent.MessageChanged(convId))
                    }
                    "notifications" -> _events.tryEmit(RealtimeEvent.NotificationInserted)
                    "conversations" -> _events.tryEmit(RealtimeEvent.ConversationUpdated)
                }
            }
        }
    }

    fun disconnect() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket?.close(1000, "Client disconnected")
        webSocket = null
    }
}
