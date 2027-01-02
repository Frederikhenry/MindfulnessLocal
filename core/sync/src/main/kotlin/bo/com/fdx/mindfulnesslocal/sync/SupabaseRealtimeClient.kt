package bo.com.fdx.mindfulnesslocal.sync

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

data class RealtimeDatabaseEvent(
    val table: String,
    val eventType: String,
    val record: JsonObject?,
    val oldRecord: JsonObject?,
)

class SupabaseRealtimeClient(
    private val config: SupabaseConfig,
    private val httpClient: OkHttpClient = OkHttpClient(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _events = MutableSharedFlow<RealtimeDatabaseEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RealtimeDatabaseEvent> = _events.asSharedFlow()

    private val refCounter = AtomicInteger(1)
    private val lock = Any()
    private var activeSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var desiredAccessToken: String? = null
    private var shouldBeConnected: Boolean = false

    fun connect(accessToken: String) {
        if (!config.isConfigured || accessToken.isBlank()) return
        synchronized(lock) {
            val tokenChanged = desiredAccessToken != accessToken
            desiredAccessToken = accessToken
            shouldBeConnected = true
            val existing = activeSocket
            if (existing != null && _isConnected.value) {
                if (tokenChanged) {
                    sendAccessTokenUpdate(existing, accessToken)
                }
                return
            }
            if (existing != null) return
            openSocketLocked(accessToken)
        }
    }

    fun updateAccessToken(accessToken: String) {
        synchronized(lock) {
            desiredAccessToken = accessToken
            activeSocket?.let { sendAccessTokenUpdate(it, accessToken) }
        }
    }

    fun disconnect() {
        synchronized(lock) {
            shouldBeConnected = false
            desiredAccessToken = null
            reconnectJob?.cancel()
            reconnectJob = null
            heartbeatJob?.cancel()
            heartbeatJob = null
            activeSocket?.close(1000, "Client disconnected")
            activeSocket = null
            _isConnected.value = false
        }
    }

    private fun openSocketLocked(accessToken: String) {
        val request = Request.Builder()
            .url(config.realtimeWebSocketUrl())
            .build()

        activeSocket = httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    sendJoin(webSocket, accessToken)
                    startHeartbeat(webSocket)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingMessage(text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    handleDisconnect(webSocket)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    handleDisconnect(webSocket)
                }
            },
        )
    }

    private fun sendJoin(webSocket: WebSocket, accessToken: String) {
        val tables = listOf(
            "catalog_items",
            "tags",
            "meditation_sessions",
            "session_assessments",
            "session_observations",
            "session_tags",
            "sync_tombstones",
            "user_preferences",
        )
        val changesArray = buildJsonArray {
            tables.forEach { table ->
                add(
                    buildJsonObject {
                        put("event", "*")
                        put("schema", "public")
                        put("table", table)
                    },
                )
            }
        }
        val payload = buildJsonObject {
            put("topic", REALTIME_TOPIC)
            put("event", "phx_join")
            put("ref", refCounter.getAndIncrement().toString())
            put(
                "payload",
                buildJsonObject {
                    put("access_token", accessToken)
                    put(
                        "config",
                        buildJsonObject {
                            put(
                                "broadcast",
                                buildJsonObject { put("self", false) },
                            )
                            put(
                                "presence",
                                buildJsonObject { put("key", "") },
                            )
                            put("postgres_changes", changesArray)
                        },
                    )
                },
            )
        }
        webSocket.send(payload.toString())
    }

    private fun sendAccessTokenUpdate(webSocket: WebSocket, accessToken: String) {
        val payload = buildJsonObject {
            put("topic", REALTIME_TOPIC)
            put("event", "access_token")
            put("ref", refCounter.getAndIncrement().toString())
            put("payload", buildJsonObject { put("access_token", accessToken) })
        }
        webSocket.send(payload.toString())
    }

    private fun startHeartbeat(webSocket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(HEARTBEAT_INTERVAL_MS)
                val beat = buildJsonObject {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("ref", refCounter.getAndIncrement().toString())
                    put("payload", JsonObject(emptyMap()))
                }
                if (!webSocket.send(beat.toString())) break
            }
        }
    }

    private fun handleIncomingMessage(text: String) {
        val root = runCatching { SyncJson.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val event = (root["event"] as? JsonPrimitive)?.content ?: return
        when (event) {
            "phx_reply" -> {
                val status = root["payload"]?.jsonObject?.get("status")?.jsonPrimitive?.content
                if (status == "ok" && root["topic"]?.jsonPrimitive?.content == REALTIME_TOPIC) {
                    _isConnected.value = true
                }
            }
            "postgres_changes" -> {
                val data = root["payload"]?.jsonObject?.get("data")?.jsonObject ?: return
                val table = data["table"]?.jsonPrimitive?.content ?: return
                val type = data["type"]?.jsonPrimitive?.content ?: return
                val record = data["record"] as? JsonObject
                val oldRecord = data["old_record"] as? JsonObject
                _events.tryEmit(
                    RealtimeDatabaseEvent(
                        table = table,
                        eventType = type,
                        record = record,
                        oldRecord = oldRecord,
                    ),
                )
            }
        }
    }

    private fun handleDisconnect(webSocket: WebSocket) {
        synchronized(lock) {
            if (activeSocket !== webSocket) return
            activeSocket = null
            heartbeatJob?.cancel()
            heartbeatJob = null
            _isConnected.value = false
            if (!shouldBeConnected) return
            val token = desiredAccessToken ?: return
            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                delay(RECONNECT_DELAY_MS)
                synchronized(lock) {
                    if (shouldBeConnected && activeSocket == null && desiredAccessToken == token) {
                        openSocketLocked(token)
                    }
                }
            }
        }
    }

    private companion object {
        const val REALTIME_TOPIC = "realtime:public"
        const val HEARTBEAT_INTERVAL_MS = 25_000L
        const val RECONNECT_DELAY_MS = 5_000L
    }
}
