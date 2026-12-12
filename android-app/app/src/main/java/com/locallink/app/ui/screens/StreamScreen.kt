package com.locallink.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.locallink.app.network.IncomingMessage
import com.locallink.app.network.LanClient
import com.locallink.app.model.GamepadButtons
import com.locallink.app.model.GamepadState
import com.locallink.app.model.ScreenFrame
import com.locallink.app.ui.theme.LanLinkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tela de transmissao de vídeo do PC em tempo real.
 *
 * Renderiza frames JPEG recebidos via WebSocket, exibe controles de qualidade,
 * escala e FPS, e oferece um sobrepoélto de controle virtual alternável.
 *
 * @param lanClient cliente de rede já conectado ao servidor.
 * @param onIncomingMessage encaminha mensagens recebidas do WebSocket para esta tela.
 * @param onBack acionado quando o usuário pressiona voltar.
 */
@Composable
fun StreamScreen(
    lanClient: LanClient,
    onIncomingMessage: (IncomingMessage) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var currentFrame by remember { mutableStateOf<ScreenFrame?>(null) }
    var isStreaming by remember { mutableStateOf(false) }
    var showController by remember { mutableStateOf(false) }
    var quality by remember { mutableIntStateOf(80) }
    var scale by remember { mutableFloatStateOf(1.0f) }
    var fpsLimit by remember { mutableIntStateOf(30) }

    val handleMessage = remember(lanClient) { msg: IncomingMessage ->
        onIncomingMessage(msg)
        if (msg is IncomingMessage.ScreenFrame) {
            currentFrame = msg.payload
            val decoded = decodeBase64(msg.payload.jpeg_base64)
            if (decoded != null) {
                bitmap = decoded.toImageBitmap()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Área de vídeo
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF0B0D10)),
            contentAlignment = Alignment.Center
        ) {
            bitmap?.let { bmp ->
                Image(
                    imageBitmap = bmp,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = "Sem sinal de vídeo",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showController) {
                VirtualControllerOverlay(
                    lanClient = lanClient,
                    scope = scope
                )
            }
        }

        // Controles de transmissão
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Row(horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Stream ao vivo", style = MaterialTheme.typography.titleMedium)
                ToggleButton(
                    checked = isStreaming,
                    onCheckedChange = { checked ->
                        isStreaming = checked
                        if (checked) {
                            lanClient.sendCaptureScreen(quality = quality, scale = scale.toDouble())
                        }
                    }
                ) {
                    Text(if (isStreaming) "Parar stream" else "Iniciar stream")
                }
            }

            Slider(
                value = quality.toFloat(),
                onValueChange = { quality = it.toInt() },
                valueRange = 10f..100f,
                label = { "Qualidade JPEG: ${quality}%" }
            )

            Slider(
                value = scale,
                onValueChange = { scale = it },
                valueRange = 0.25f..2.0f,
                label = { "Escala: ${(scale * 100).toInt()}%" }
            )

            Slider(
                value = fpsLimit.toFloat(),
                onValueChange = { fpsLimit = it.toInt() },
                valueRange = 1f..60f,
                label = { "FPS máximo: $fpsLimit" }
            )

            Row(horizontalArrangement = Arrangement.SpaceBetween) {
                Button(
                    onClick = { showController = !showController },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (showController) "Ocultar controle" else "Mostrar controle")
                }
                Button(
                    onClick = { onBack() },
                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                ) {
                    Text("Voltar")
                }
            }
        }
    }

    // Nota: LanClient já possui onMessage definido na construção. O host deve
    // encaminhar mensagens via onIncomingMessage, que é invocado por handleMessage.
    // Este efeito apenas garante que handleMessage seja recriado se lanClient mudar.
    LaunchedEffect(lanClient) {
        Unit
    }
}

private fun decodeBase64(base64: String): Bitmap? {
    return try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (e: Exception) {
        null
    }
}

@Composable
private fun VirtualControllerOverlay(
    lanClient: LanClient,
    scope: CoroutineScope
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x77000000))
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacingBy(16.dp)
        ) {
            DpadControl(lanClient = lanClient, scope = scope)

            Row(horizontalArrangement = Arrangement.spacingBy(20.dp)) {
                ActionButton("Y", GamepadButtons(y = true), lanClient, scope)
                ActionButton("X", GamepadButtons(x = true), lanClient, scope)
            }
            Row(horizontalArrangement = Arrangement.spacingBy(20.dp)) {
                ActionButton("A", GamepadButtons(a = true), lanClient, scope)
                ActionButton("B", GamepadButtons(b = true), lanClient, scope)
            }
            Row(horizontalArrangement = Arrangement.spacingBy(20.dp)) {
                ActionButton("LB", GamepadButtons(lb = true), lanClient, scope)
                ActionButton("RB", GamepadButtons(rb = true), lanClient, scope)
            }
        }
    }
}

@Composable
private fun DpadControl(
    lanClient: LanClient,
    scope: CoroutineScope
) {
    Column(
        modifier = Modifier.size(110.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacingBy(4.dp)
    ) {
        DirectionalButton("▲", "up", lanClient, scope)
        Row(horizontalArrangement = Arrangement.spacingBy(4.dp)) {
            DirectionalButton("◀", "left", lanClient, scope)
            DirectionalButton("▶", "right", lanClient, scope)
        }
        DirectionalButton("▼", "down", lanClient, scope)
    }
}

@Composable
private fun DirectionalButton(
    label: String,
    direction: String,
    lanClient: LanClient,
    scope: CoroutineScope
) {
    Button(
        onClick = {
            val buttons = when (direction) {
                "up" -> GamepadButtons(dpad_up = true)
                "down" -> GamepadButtons(dpad_down = true)
                "left" -> GamepadButtons(dpad_left = true)
                "right" -> GamepadButtons(dpad_right = true)
                else -> GamepadButtons()
            }
            lanClient.sendGamepad(GamepadState(buttons = buttons))
            scope.launch {
                delay(120)
                lanClient.sendGamepad(GamepadState(buttons = GamepadButtons()))
            }
        },
        modifier = Modifier.size(34.dp),
        shape = CircleShape
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ActionButton(
    label: String,
    buttons: GamepadButtons,
    lanClient: LanClient,
    scope: CoroutineScope
) {
    Button(
        onClick = {
            lanClient.sendGamepad(GamepadState(buttons = buttons))
            scope.launch {
                delay(120)
                lanClient.sendGamepad(GamepadState(buttons = GamepadButtons()))
            }
        },
        modifier = Modifier.size(46.dp),
        shape = CircleShape
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}
