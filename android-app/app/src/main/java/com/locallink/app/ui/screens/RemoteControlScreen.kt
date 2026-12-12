package com.locallink.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.locallink.app.network.IncomingMessage
import com.locallink.app.network.LanClient
import com.locallink.app.model.KeyEvent
import com.locallink.app.model.MouseButtonModel
import com.locallink.app.ui.theme.LanLinkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tela de controle remoto do PC.
 *
 * Oferece touchpad multi-toque (mover cursor, clique esquerdo/direito, rolagem
 * com dois dedos), teclado na tela e atalhos rápidos do Windows.
 *
 * @param lanClient cliente de rede já conectado ao servidor.
 * @param onIncomingMessage encaminha mensagens recebidas do WebSocket.
 * @param onBack acionado quando o usuário pressiona voltar.
 */
@Composable
fun RemoteControlScreen(
    lanClient: LanClient,
    onIncomingMessage: (IncomingMessage) -> Unit = {},
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Controle remoto") },
            navigationIcon = {
                IconButton(onClick = { onBack() }) {
                    Icon(
                        imageVector = androidx.compose.material3.Icons.Default.ArrowBack,
                        contentDescription = "Voltar"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        // Touchpad
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { change, offset -> },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            lanClient.sendMouseMove(
                                x = dragAmount.x.roundToInt(),
                                y = dragAmount.y.roundToInt(),
                                absolute = false
                            )
                        },
                        onDragEnd = { change, offset -> }
                    )
                    detectTapGestures(
                        onTap = { position ->
                            val isRightSide = position.x > size.width * 0.6f
                            val button = if (isRightSide) MouseButtonModel.RIGHT else MouseButtonModel.LEFT
                            lanClient.sendMouseClick(button = button, pressed = true)
                            scope.launch {
                                delay(60)
                                lanClient.sendMouseClick(button = button, pressed = false)
                            }
                        }
                    )
                    detectTransformGestures(
                        onGesture = { _, _, translation, _ ->
                            if (translation.y.abs() > 4f) {
                                lanClient.sendMouseScroll(dx = 0, dy = translation.y.roundToInt())
                            }
                        }
                    )
                }
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = androidx.compose.material3.Icons.Default.Touchpad,
                    contentDescription = "Touchpad",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Touchpad",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Arraste para mover • Toque para clique • Lado direito = clique direito • Dois dedos = rolar",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Atalhos rápidos
        Text(
            text = "Atalhos rápidos do Windows",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, top = 16.dp)
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacingBy(8.dp)
        ) {
            items(shortcutList) { shortcut ->
                ShortcutButton(
                    label = shortcut.label,
                    icon = shortcut.icon,
                    onClick = { shortcut.action(lanClient, scope) }
                )
            }
        }

        // Teclado na tela
        Text(
            text = "Teclado na tela",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, top = 16.dp)
        )

        OnScreenKeyboard(lanClient = lanClient, scope = scope)
    }

    LaunchedEffect(lanClient) {
        Unit
    }
}

private data class ShortcutItem(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val action: (LanClient, CoroutineScope) -> Unit
)

private val shortcutList = listOf(
    ShortcutItem(
        label = "Copiar",
        icon = androidx.compose.material3.Icons.Default.ContentCopy,
        action = { client, _ ->
            client.sendKey(key = "c", pressed = true, modifiers = listOf("ctrl"))
            client.sendKey(key = "c", pressed = false, modifiers = listOf("ctrl"))
        }
    ),
    ShortcutItem(
        label = "Colar",
        icon = androidx.compose.material3.Icons.Default.ContentPaste,
        action = { client, _ ->
            client.sendKey(key = "v", pressed = true, modifiers = listOf("ctrl"))
            client.sendKey(key = "v", pressed = false, modifiers = listOf("ctrl"))
        }
    ),
    ShortcutItem(
        label = "Alternar",
        icon = androidx.compose.material3.Icons.Default.SwitchAccount,
        action = { client, _ ->
            client.sendKey(key = "tab", pressed = true, modifiers = listOf("alt"))
            client.sendKey(key = "tab", pressed = false, modifiers = listOf("alt"))
        }
    ),
    ShortcutItem(
        label = "Iniciar",
        icon = androidx.compose.material3.Icons.Default.Start,
        action = { client, _ ->
            client.sendKey(key = "cmd", pressed = true)
            client.sendKey(key = "cmd", pressed = false)
        }
    ),
    ShortcutItem(
        label = "Vol +",
        icon = androidx.compose.material3.Icons.Default.VolumeUp,
        action = { client, _ ->
            client.sendKey(key = "volume_up", pressed = true)
            client.sendKey(key = "volume_up", pressed = false)
        }
    ),
    ShortcutItem(
        label = "Vol -",
        icon = androidx.compose.material3.Icons.Default.VolumeDown,
        action = { client, _ ->
            client.sendKey(key = "volume_down", pressed = true)
            client.sendKey(key = "volume_down", pressed = false)
        }
    ),
    ShortcutItem(
        label = "Play/Pause",
        icon = androidx.compose.material3.Icons.Default.PlayCircleOutline,
        action = { client, _ ->
            client.sendKey(key = "play_pause", pressed = true)
            client.sendKey(key = "play_pause", pressed = false)
        }
    )
)

@Composable
private fun ShortcutButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.width(72.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Button(
            onClick = onClick,
            modifier = Modifier.size(48.dp),
            shape = CircleShape
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1
        )
    }
}

@Composable
private fun OnScreenKeyboard(
    lanClient: LanClient,
    scope: CoroutineScope
) {
    val rows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m"),
        listOf("SPACE", "BACK", "ENTER")
    )

    Column(modifier = Modifier.padding(horizontal = 16.dp, bottom = 16.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacingBy(4.dp)
            ) {
                row.forEach { key ->
                    KeyButton(
                        label = key,
                        onClick = {
                            when (key) {
                                "SPACE" -> {
                                    lanClient.sendKey(key = "space", pressed = true)
                                    scope.launch {
                                        delay(60)
                                        lanClient.sendKey(key = "space", pressed = false)
                                    }
                                }
                                "BACK" -> {
                                    lanClient.sendKey(key = "backspace", pressed = true)
                                    scope.launch {
                                        delay(60)
                                        lanClient.sendKey(key = "backspace", pressed = false)
                                    }
                                }
                                "ENTER" -> {
                                    lanClient.sendKey(key = "enter", pressed = true)
                                    scope.launch {
                                        delay(60)
                                        lanClient.sendKey(key = "enter", pressed = false)
                                    }
                                }
                                else -> {
                                    lanClient.sendKey(key = key, pressed = true)
                                    scope.launch {
                                        delay(60)
                                        lanClient.sendKey(key = key, pressed = false)
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.weight(1f).height(44.dp),
        shape = RoundedShape(8.dp)
    ) {
        Text(
            text = if (label == "SPACE") "Espaço" else label.uppercase(),
            style = MaterialTheme.typography.labelLarge
        )
    }
}
