package com.locallink.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.locallink.app.network.LanClient
import com.locallink.app.network.LanDiscovery
import com.locallink.app.model.ServerInfo
import com.locallink.app.ui.theme.LanLinkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/**
 * Tela de conexao: entrada manual de IP e PIN, descoberta UDP de servidores
 * LAN e estabelecimento da conexao WebSocket.
 */
@Composable
fun ConnectScreen() {
    val scope = rememberCoroutineScope()

    // Estado da UI
    var ip by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var discoveredServers by remember { mutableStateOf(emptyList<ServerInfo>()) }
    var selectedServer by remember { mutableStateOf<ServerInfo?>(null) }
    var isDiscovering by remember { mutableStateOf(false) }
    var connectionState by remember { mutableStateOf(LanClient.ConnectionState.Disconnected) }
    var errorMessage by remember { mutableStateOf("") }

    // Instancia o cliente de rede com callbacks que atualizam o estado do Compose.
    val lanClient = remember {
        LanClient(
            scope = scope,
            onStateChange = { state ->
                connectionState = state
                if (state is LanClient.ConnectionState.Error) {
                    errorMessage = state.message
                } else {
                    errorMessage = ""
                }
            },
            onMessage = { /* mensagens tratadas na HubScreen após a conexão */ }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacingBy(12.dp)
    ) {
        Text(
            text = "Conectar ao Servidor",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.align(Alignment.Start)
        )

        OutlinedTextField(
            value = ip,
            onValueChange = { ip = it },
            label = { Text("Endereco IP do servidor") },
            placeholder = { Text("192.168.1.50") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.foundation.text.KeyboardType.Number,
                imeAction = androidx.compose.foundation.text.ImeAction.Next
            )
        )

        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it },
            label = { Text("PIN de autenticacao (6 digitos)") },
            placeholder = { Text("123456") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.foundation.text.KeyboardType.Number,
                imeAction = androidx.compose.foundation.text.ImeAction.Done
            ),
            maxLength = 6
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacingBy(8.dp)
        ) {
            Button(
                onClick = {
                    errorMessage = ""
                    isDiscovering = true
                    discoveredServers = emptyList()
                    val discoveryJob = LanDiscovery.discover(scope) { response ->
                        discoveredServers = discoveredServers + response
                        if (selectedServer == null || selectedServer?.ip != response.ip) {
                            selectedServer = response
                            ip = response.ip
                            pin = response.token
                        }
                    }
                    scope.launch {
                        delay(5000)
                        discoveryJob.cancel()
                        isDiscovering = false
                    }
                },
                enabled = !isDiscovering
            ) {
                if (isDiscovering) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                } else {
                    Text("Descobrir servidores LAN")
                }
            }

            Button(
                onClick = {
                    errorMessage = ""
                    val resolvedIp = ip.trim()
                    val resolvedPin = pin.trim()
                    if (resolvedIp.isEmpty()) {
                        errorMessage = "Informe o endereco IP do servidor."
                        return@Button
                    }
                    if (resolvedPin.isEmpty() || resolvedPin.length != 6) {
                        errorMessage = "O PIN deve ter exatamente 6 digitos."
                        return@Button
                    }
                    val server = ServerInfo(
                        id = resolvedIp,
                        ip = resolvedIp,
                        port = 50506,
                        token = resolvedPin,
                        name = resolvedIp,
                        version = "1.0.0"
                    )
                    selectedServer = server
                    lanClient.connect(server)
                },
                enabled = ip.isNotBlank() && pin.trim().length == 6 && !isDiscovering
            ) {
                Text("Conectar")
            }
        }

        if (isDiscovering) {
            Text(
                text = "Buscando servidores na rede local",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        if (discoveredServers.isNotEmpty()) {
            Text(
                text = "Servidores descobertos",
                style = MaterialTheme.typography.titleMedium
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 240.dp)
            ) {
                items(discoveredServers, key = { it.ip }) { server ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedServer = server
                                ip = server.ip
                                pin = server.token
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedServer?.ip == server.ip) {
                                Color(0xFF1E2433)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        shape = RoundedShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = server.name,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${server.ip}:${server.port}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selectedServer?.ip == server.ip) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selecionado",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        when (val state = connectionState) {
            is LanClient.ConnectionState.Connecting -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Conectando",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            is LanClient.ConnectionState.Connected -> {
                Text(
                    text = "Conectado a ${state.server.name} (${state.server.ip})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            is LanClient.ConnectionState.Error -> {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            else -> {}
        }

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
