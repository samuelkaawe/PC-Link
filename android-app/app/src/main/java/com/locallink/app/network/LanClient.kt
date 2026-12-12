package com.locallink.app.network

import android.os.Handler
import android.os.Looper
import com.locallink.app.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonParser
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.net.CookieManager
import java.net.CookiePolicy
import java.util.concurrent.TimeUnit

const val WS_PORT = 50506
const val HTTP_PORT = 50506

private val JSON = Json { ignoreUnknownKeys = true; allowStructuredMapKeys = true }

/**
 * Estado da conexao WebSocket com o servidor Windows.
 */
sealed class ConnectionState {
    object Disconnected : ConnectionState()
    object Connecting : ConnectionState()
    data class Connected(val server: ServerInfo) : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}

/**
 * Mensagem recebida do servidor via WebSocket. Cada elemento eh uma instância
 * de uma classe de modelo de [com.locallink.app.model].
 */
sealed class IncomingMessage {
    data class AuthOk(val payload: AuthOk) : IncomingMessage()
    data class AuthFail(val payload: AuthFail) : IncomingMessage()
    data class Telemetry(val payload: Telemetry) : IncomingMessage()
    data class ScreenFrame(val payload: ScreenFrame) : IncomingMessage()
    data class CaptureScreenResult(val payload: CaptureScreenResult) : IncomingMessage()
    data class Pong(val payload: PongResponse) : IncomingMessage()
    data class Error(val payload: ErrorMessage) : IncomingMessage()
    data class Unknown(val type: String, val raw: String) : IncomingMessage()
}

/**
 * Cliente de rede LAN Link: WebSocket para controle/telemetria/stream e OkHTTP
 * para transferencia de arquivos HTTP.
 *
 * Oferece:
 * - Conexao automatica com reconexao exponencial.
 * - Envio de mensagens de controle serializadas em JSON.
 * - Leitura reativa de mensagens recebidas via [messageFlow].
 * - Medicao de latencia (ping/pong).
 * - Cliente HTTP para listagem/download/upload de arquivos e capturas.
 */
class LanClient(
    private val scope: CoroutineScope,
    private val onStateChange: (ConnectionState) -> Unit,
    private val onMessage: (IncomingMessage) -> Unit
) {

    private val handler = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .cookieManager(CookieManager(null, CookiePolicy.ACCEPT_NONE))
        .build()

    private var webSocket: WebSocket? = null
    private var currentServer: ServerInfo? = null
    private var reconnectJob: Job? = null
    private var pingJob: Job? = null
    private var isManuallyDisconnected = false
    private var reconnectDelayMs = 1000L

    // -----------------------------------------------------------------------
    // Ciclo de vida da conexao
    // -----------------------------------------------------------------------

    /**
     * Conecta ao servidor informado. Cancela qualquer conexao anterior.
     */
    fun connect(server: ServerInfo) {
        disconnect()
        isManuallyDisconnected = false
        currentServer = server
        reconnectDelayMs = 1000L
        scope.launch(Dispatchers.IO) {
            openWebSocket(server)
        }
    }

    /**
     * Desconecta e cancela qualquer reconexao pendente.
     */
    fun disconnect() {
        isManuallyDisconnected = true
        reconnectJob?.cancel()
        pingJob?.cancel()
        pingJob = null
        reconnectJob = null
        webSocket?.close(1000, "cliente_desconectado")
        webSocket = null
        currentServer = null
        handler.post { onStateChange(ConnectionState.Disconnected) }
    }

    private fun openWebSocket(server: ServerInfo) {
        if (isManuallyDisconnected) return
        handler.post { onStateChange(ConnectionState.Connecting) }

        val url = "ws://${server.ip}:${WS_PORT}/ws?token=${server.token}"
        val request = Request.Builder().url(url).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectDelayMs = 1000L
                this@LanClient.webSocket = webSocket
                currentServer = server
                handler.post { onStateChange(ConnectionState.Connected(server)) }
                startPingLoop()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val incoming = parseIncoming(text)
                handler.post { onMessage(incoming) }
            }

            override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                // Mensagens binarias nao sao esperadas neste protocolo.
            }

            override fun onClosing(
                webSocket: WebSocket,
                code: Int,
                reason: String
            ) {
                webSocket.close(code, reason)
                handler.post {
                    onStateChange(ConnectionState.Error("Servidor encerrou: $reason"))
                }
                scheduleReconnect(server)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                handler.post {
                    onStateChange(
                        ConnectionState.Error(
                            "Falha na conexao: ${t.message ?: t::class.simpleName}"
                        )
                    )
                }
                scheduleReconnect(server)
            }
        }

        try {
            client.newWebSocket(request, listener)
        } catch (e: Exception) {
            handler.post {
                onStateChange(ConnectionState.Error("Nao foi possivel criar o WebSocket: ${e.message}"))
            }
            scheduleReconnect(server)
        }
    }

    private fun scheduleReconnect(server: ServerInfo) {
        if (isManuallyDisconnected) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.IO) {
                kotlinx.coroutines.delay(reconnectDelayMs)
            }
            if (!isManuallyDisconnected) {
                reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(30_000)
                openWebSocket(server)
            }
        }
    }

    // -----------------------------------------------------------------------
    // Ping / Pong (medicao de latencia)
    // -----------------------------------------------------------------------

    private fun startPingLoop() {
        pingJob?.cancel()
        pingJob = scope.launch(Dispatchers.IO) {
            while (true) {
                withContext(Dispatchers.IO) {
                    kotlinx.coroutines.delay(5000)
                }
                if (isManuallyDisconnected || webSocket == null) break
                sendRaw(PingRequest(ts = System.currentTimeMillis() / 1000.0))
            }
        }
    }

    private fun stopPingLoop() {
        pingJob?.cancel()
        pingJob = null
    }

    // -----------------------------------------------------------------------
    // Envio de mensagens WebSocket
    // -----------------------------------------------------------------------

    private fun sendRaw(message: Any) {
        val jsonText = JSON.encodeToString(message)
        webSocket?.send(jsonText)
    }

    fun sendAuth(token: String) {
        sendRaw(AuthRequest(token = token))
    }

    fun sendMouseMove(x: Int, y: Int, absolute: Boolean = true) {
        sendRaw(MouseMove(x = x, y = y, absolute = absolute))
    }

    fun sendMouseClick(
        button: MouseButtonModel,
        pressed: Boolean,
        x: Int? = null,
        y: Int? = null
    ) {
        sendRaw(MouseClick(button = button.value, pressed = pressed, x = x, y = y))
    }

    fun sendMouseScroll(dx: Int, dy: Int) {
        sendRaw(MouseScroll(dx = dx, dy = dy))
    }

    fun sendKey(key: String, pressed: Boolean, modifiers: List<String> = emptyList()) {
        sendRaw(KeyEvent(key = key, pressed = pressed, modifiers = modifiers))
    }

    fun sendGamepad(state: GamepadState) {
        sendRaw(state)
    }

    fun sendCaptureScreen(quality: Int = 80, scale: Double = 1.0) {
        sendRaw(CaptureScreenRequest(quality = quality, scale = scale))
    }

    fun sendPing(ts: Double = System.currentTimeMillis() / 1000.0) {
        sendRaw(PingRequest(ts = ts))
    }

    // -----------------------------------------------------------------------
    // Parsing de mensagens recebidas
    // -----------------------------------------------------------------------

    private fun parseIncoming(raw: String): IncomingMessage {
        val type: String
        try {
            val element = JsonParser.parseToJsonElement(raw)
            if (element !is JsonObject) {
                return IncomingMessage.Unknown(type = "", raw = raw)
            }
            type = element["type"]?.content ?: ""
        } catch (e: Exception) {
            return IncomingMessage.Unknown(type = "", raw = raw)
        }

        return when (type) {
            "auth_ok" -> {
                val payload = JSON.decodeFromString(AuthOk.serializer(), raw)
                IncomingMessage.AuthOk(payload)
            }
            "auth_fail" -> {
                val payload = JSON.decodeFromString(AuthFail.serializer(), raw)
                IncomingMessage.AuthFail(payload)
            }
            "telemetry" -> {
                val payload = JSON.decodeFromString(Telemetry.serializer(), raw)
                IncomingMessage.Telemetry(payload)
            }
            "screen_frame" -> {
                val payload = JSON.decodeFromString(ScreenFrame.serializer(), raw)
                IncomingMessage.ScreenFrame(payload)
            }
            "capture_screen_result" -> {
                val payload = JSON.decodeFromString(CaptureScreenResult.serializer(), raw)
                IncomingMessage.CaptureScreenResult(payload)
            }
            "pong" -> {
                val payload = JSON.decodeFromString(PongResponse.serializer(), raw)
                IncomingMessage.Pong(payload)
            }
            "error" -> {
                val payload = JSON.decodeFromString(ErrorMessage.serializer(), raw)
                IncomingMessage.Error(payload)
            }
            else -> IncomingMessage.Unknown(type = type, raw = raw)
        }
    }

    // -----------------------------------------------------------------------
    // HTTP: arquivos e capturas
    // -----------------------------------------------------------------------

    suspend fun httpListFiles(server: ServerInfo): List<FileItem> {
        val url = "http://${server.ip}:${HTTP_PORT}/files"
        val request = Request.Builder().url(url).build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: ${response.message}")
                }
                val body = response.body?.string() ?: ""
                JSON.decodeFromString(FileListResponse.serializer(), body).files
            }
        }
    }

    suspend fun httpDownloadFile(server: ServerInfo, path: String): Response {
        val url = "http://${server.ip}:${HTTP_PORT}/files/$path"
        val request = Request.Builder().url(url).build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute()
        }
    }

    suspend fun httpUploadFile(server: ServerInfo, path: String, file: File): okhttp3.Response {
        val url = "http://${server.ip}:${HTTP_PORT}/files/$path"
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", file.name, file.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val request = Request.Builder()
            .url(url)
            .post(requestBody)
            .build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute()
        }
    }

    suspend fun httpListCaptures(server: ServerInfo): List<CaptureItem> {
        val url = "http://${server.ip}:${HTTP_PORT}/captures"
        val request = Request.Builder().url(url).build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}: ${response.message}")
                }
                val body = response.body?.string() ?: ""
                JSON.decodeFromString(CaptureListResponse.serializer(), body).captures
            }
        }
    }

    suspend fun httpDownloadCapture(server: ServerInfo, name: String): Response {
        val url = "http://${server.ip}:${HTTP_PORT}/captures/$name"
        val request = Request.Builder().url(url).build()
        return withContext(Dispatchers.IO) {
            client.newCall(request).execute()
        }
    }

    // -----------------------------------------------------------------------
    // Utilitarios de latencia
    // -----------------------------------------------------------------------

    fun currentServer(): ServerInfo? = currentServer

    fun isConnected(): Boolean = webSocket != null && !isManuallyDisconnected
}
