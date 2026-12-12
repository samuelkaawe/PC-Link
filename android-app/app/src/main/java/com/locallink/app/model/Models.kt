package com.locallink.app.model

import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------
// Servidor e descoberta
// ---------------------------------------------------------------------------

@Serializable
data class ServerInfo(
    val id: String,
    val ip: String,
    val port: Int,
    val token: String,
    val name: String,
    val version: String
)

@Serializable
data class DiscoveryResponse(
    val type: String = "discover_response",
    val ip: String,
    val port: Int,
    val token: String,
    val name: String,
    val version: String
)

// ---------------------------------------------------------------------------
// Autenticacao
// ---------------------------------------------------------------------------

@Serializable
data class AuthRequest(
    val type: String = "auth",
    val token: String
)

@Serializable
data class AuthOk(
    val type: String = "auth_ok",
    val server_id: String,
    val version: String,
    val token: String
)

@Serializable
data class AuthFail(
    val type: String = "auth_fail",
    val reason: String
)

// ---------------------------------------------------------------------------
// Telemetria
// ---------------------------------------------------------------------------

@Serializable
data class Telemetry(
    val type: String = "telemetry",
    val ts: Double,
    val cpu_percent: Double,
    val ram_used_gb: Double,
    val ram_total_gb: Double,
    val ram_percent: Double,
    val disk_percent: Double,
    val disk_used_gb: Double,
    val disk_total_gb: Double,
    val net_sent_mbps: Double,
    val net_recv_mbps: Double,
    val gpu_load: Double? = null,
    val gpu_temp_c: Double? = null
)

// ---------------------------------------------------------------------------
// Entrada (mouse, teclado, gamepad)
// ---------------------------------------------------------------------------

@Serializable
data class MouseMove(
    val type: String = "mouse_move",
    val x: Int,
    val y: Int,
    val absolute: Boolean = true
)

@Serializable
data class MouseClick(
    val type: String = "mouse_click",
    val button: String,
    val pressed: Boolean,
    val x: Int? = null,
    val y: Int? = null
)

@Serializable
data class MouseScroll(
    val type: String = "mouse_scroll",
    val dx: Int,
    val dy: Int
)

@Serializable
data class KeyEvent(
    val type: String = "key_event",
    val key: String,
    val pressed: Boolean,
    val modifiers: List<String> = emptyList()
)

@Serializable
data class GamepadButtons(
    val a: Boolean = false,
    val b: Boolean = false,
    val x: Boolean = false,
    val y: Boolean = false,
    val lb: Boolean = false,
    val rb: Boolean = false,
    val back: Boolean = false,
    val start: Boolean = false,
    val left_thumb: Boolean = false,
    val right_thumb: Boolean = false,
    val dpad_up: Boolean = false,
    val dpad_down: Boolean = false,
    val dpad_left: Boolean = false,
    val dpad_right: Boolean = false
)

@Serializable
data class GamepadState(
    val type: String = "gamepad_state",
    val left_thumb_x: Double = 0.0,
    val left_thumb_y: Double = 0.0,
    val right_thumb_x: Double = 0.0,
    val right_thumb_y: Double = 0.0,
    val left_trigger: Double = 0.0,
    val right_trigger: Double = 0.0,
    val buttons: GamepadButtons = GamepadButtons()
)

// ---------------------------------------------------------------------------
// Captura de tela
// ---------------------------------------------------------------------------

@Serializable
data class CaptureScreenRequest(
    val type: String = "capture_screen",
    val quality: Int = 80,
    val scale: Double = 1.0
)

@Serializable
data class CaptureScreenResult(
    val type: String = "capture_screen_result",
    val ts: Double,
    val jpeg_base64: String,
    val width: Int,
    val height: Int,
    val quality: Int,
    val scale: Double,
    val seq: Int
)

@Serializable
data class ScreenFrame(
    val type: String = "screen_frame",
    val ts: Double,
    val jpeg_base64: String,
    val width: Int,
    val height: Int,
    val quality: Int,
    val scale: Double,
    val seq: Int
)

// ---------------------------------------------------------------------------
// Ping / Pong
// ---------------------------------------------------------------------------

@Serializable
data class PingRequest(
    val type: String = "ping",
    val ts: Double
)

@Serializable
data class PongResponse(
    val type: String = "pong",
    val client_ts: Double? = null,
    val server_ts: Double
)

// ---------------------------------------------------------------------------
// Erro generico
// ---------------------------------------------------------------------------

@Serializable
data class ErrorMessage(
    val type: String = "error",
    val reason: String
)

// ---------------------------------------------------------------------------
// Arquivos e capturas (HTTP)
// ---------------------------------------------------------------------------

@Serializable
data class FileItem(
    val name: String,
    val path: String,
    val is_dir: Boolean,
    val size: Long,
    val modified: Double
)

@Serializable
data class FileListResponse(
    val files: List<FileItem>
)

@Serializable
data class CaptureItem(
    val name: String,
    val size: Long,
    val modified: Double
)

@Serializable
data class CaptureListResponse(
    val captures: List<CaptureItem>
)

// ---------------------------------------------------------------------------
// Perfis de controle e utilitarios de UI
// ---------------------------------------------------------------------------

enum class MouseButtonModel(val value: String) {
    LEFT("left"),
    RIGHT("right"),
    MIDDLE("middle")
}

enum class ControlMode {
    MOUSE,
    KEYBOARD,
    GAMEPAD,
    SCREEN,
    FILES
}

data class TelemetryCard(
    val label: String,
    val value: String,
    val unit: String,
    val color: Int
)
