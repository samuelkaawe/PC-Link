package com.locallink.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyGridColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.RoundedShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.locallink.app.network.IncomingMessage
import com.locallink.app.network.LanClient
import com.locallink.app.model.ControlMode
import com.locallink.app.model.ServerInfo
import com.locallink.app.model.Telemetry
import com.locallink.app.ui.theme.LanLinkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tela principal (hub) apos a conexao estabelecida.
 *
 * Exibe:
 * - Status de conexao ao servidor e latencia (ping).
 * - Cards de telemetria: CPU, RAM, GPU, disco, rede.
 * - Botoes de acao rapida: tela, mouse, teclado, gamepad, arquivos.
 * - Secao de telemetria detalhada.
 *
 * @param lanClient cliente de rede ja conectado ao servidor.
 * @param server informacoes do servidor conectado.
 * @param onIncomingMessage encaminha mensagens recebidas do WebSocket para o host.
 * @param onDesconectar acionado quando o usuario solicita desconexao.
 */
@Composable
fun HubScreen(
    lanClient: LanClient,
    server: ServerInfo,
    onIncomingMessage: (IncomingMessage) -> Unit = {},
    onDesconectar: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()

    var telemetry by remember { mutableStateOf<Telemetry?>(null) }
    var pingMs by remember { mutableStateOf<Long?>(null) }
    var isStreaming by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    // Encaminha mensagens recebidas para o host e atualiza o estado local.
    val handleMessage = remember(onIncomingMessage) { msg: IncomingMessage ->
        onIncomingMessage(msg)
        when (msg) {
            is IncomingMessage.Telemetry -> telemetry = msg.payload
            is IncomingMessage.Pong -> {
                val clientTs = msg.payload.client_ts ?: 0.0
                val rttMs = ((System.currentTimeMillis() / 1000.0) - clientTs) * 1000.0
                pingMs = rttMs.roundToLong()
            }
            is IncomingMessage.Error -> errorMessage = msg.payload.reason
            else -> {}
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacingBy(8.dp)
    ) {
        // Barra superior
        TopAppBar(
            title = { Text(text = server.name) },
            modifier = Modifier.fillMaxWidth(),
            colors = TopAppBarDefaults.smallTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            actions = {
                IconButton(onClick = { onDesconectar() }) {
                    Icon(
                        imageVector = Icons.Default.Logout,
                        contentDescription = "Desconectar"
                    )
                }
            }
        )

        // Status de conexao e ping
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Chip(
                label = { Text(text = "Conectado a ${server.ip}:${server.port}") },
                colors = ChipDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                onClick = null
            )
            Text(
                text = pingMs?.let { "Ping: $it ms" } ?: "Ping: -- ms",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Mensagem de erro, se houver
        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Cards de telemetria
        LazyGridColumn(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            columns = GridCells.Fixed(2f)
        ) {
            items(
                listOf(
                    TelemetryCardItem("CPU", telemetry?.cpu_percent?.toString() ?: "--", "%"),
                    TelemetryCardItem("RAM", telemetry?.ram_percent?.toString() ?: "--", "%"),
                    TelemetryCardItem("GPU", telemetry?.gpu_load?.toString() ?: "--", "%"),
                    TelemetryCardItem("Temp. GPU", telemetry?.gpu_temp_c?.toString() ?: "--", "\u00B0C"),
                    TelemetryCardItem("Disco", telemetry?.disk_percent?.toString() ?: "--", "%"),
                    TelemetryCardItem("Rede TX", telemetry?.net_sent_mbps?.toString() ?: "--", "MB/s"),
                    TelemetryCardItem("Rede RX", telemetry?.net_recv_mbps?.toString() ?: "--", "MB/s"),
                    TelemetryCardItem("Uso RAM", telemetry?.ram_used_gb?.toString() ?: "--", "GB")
                ),
                key = { it.label }
            ) { item ->
                TelemetryCard(item)
            }
        }

        // Botoes de acao rapida
        Text(
            text = "Controle remoto",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, top = 16.dp)
        )

        LazyGridColumn(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            columns = GridCells.Fixed(3f)
        ) {
            items(
                listOf(
                    QuickTile("Tela", Icons.Default.TV, ControlMode.SCREEN),
                    QuickTile("Mouse", Icons.Default.Mouse, ControlMode.MOUSE),
                    QuickTile("Teclado", Icons.Default.Keyboard, ControlMode.KEYBOARD),
                    QuickTile("Gamepad", Icons.Default.Gamepad, ControlMode.GAMEPAD),
                    QuickTile("Arquivos", Icons.Default.Folder, ControlMode.FILES)
                ),
                key = { it.label }
            ) { tile ->
                QuickActionTile(
                    tile = tile,
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            when (tile.mode) {
                                ControlMode.SCREEN -> {
                                    isStreaming = !isStreaming
                                    if (isStreaming) {
                                        lanClient.sendCaptureScreen(quality = 80, scale = 1.0)
                                    }
                                }
                                ControlMode.MOUSE -> {
                                    lanClient.sendMouseMove(x = 0, y = 0, absolute = false)
                                }
                                ControlMode.KEYBOARD -> {
                                    lanClient.sendKey(key = "a", pressed = true)
                                    lanClient.sendKey(key = "a", pressed = false)
                                }
                                ControlMode.GAMEPAD -> {
                                    lanClient.sendGamepad(
                                        com.locallink.app.model.GamepadState(
                                            buttons = com.locallink.app.model.GamepadButtons(a = true)
                                        )
                                    )
                                }
                                ControlMode.FILES -> {
                                    // Acao de arquivos tratada por tela dedicada (futuro).
                                }
                            }
                        }
                    }
                )
            }
        }

        // Telemetria detalhada
        Text(
            text = "Telemetria detalhada",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, top = 24.dp)
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            shape = RoundedShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                val t = telemetry
                if (t != null) {
                    DetailRow("CPU", "${t.cpu_percent}%")
                    DetailRow("RAM usada", "${t.ram_used_gb} GB / ${t.ram_total_gb} GB (${t.ram_percent}%)")
                    DetailRow("Disco", "${t.disk_used_gb} GB / ${t.disk_total_gb} GB (${t.disk_percent}%)")
                    DetailRow("Rede enviada", "${t.net_sent_mbps} MB/s")
                    DetailRow("Rede recebida", "${t.net_recv_mbps} MB/s")
                    t.gpu_load?.let { DetailRow("Carga GPU", "${it}%") }
                    t.gpu_temp_c?.let { DetailRow("Temperatura GPU", "${it}\u00B0C") }
                    DetailRow("Ultima atualizacao", t.ts.toString())
                } else {
                    Text(
                        text = "Aguardando telemetria do servidor",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Modelos auxiliares de UI
// ---------------------------------------------------------------------------

private data class TelemetryCardItem(
    val label: String,
    val value: String,
    val unit: String
)

private data class QuickTile(
    val label: String,
    val icon: ImageVector,
    val mode: ControlMode
)

// ---------------------------------------------------------------------------
// Componentes de tela
// ---------------------------------------------------------------------------

@Composable
private fun TelemetryCard(item: TelemetryCardItem) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        shape = RoundedShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${item.value}${item.unit}",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    tile: QuickTile,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(4.dp)
            .clickable(onClick = onClick),
        shape = RoundedShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacingBy(8.dp)
        ) {
            Icon(
                imageVector = tile.icon,
                contentDescription = tile.label,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = tile.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.End)
        )
    }
    Divider()
}
