package com.locallink.app.ui.screens

import android.app.Activity
import android.content.Context
import androidx.activity.LocalActivity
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
import com.locallink.app.network.IncomingMessage
import com.locallink.app.network.LanClient
import com.locallink.app.model.CaptureItem
import com.locallink.app.model.ServerInfo
import com.locallink.app.ui.theme.LanLinkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Armazenamento de configuracoes do app usando SharedPreferences.
 * Persiste IP, PIN, padroes de stream e sensibilidade de direcao.
 */
class SettingsStorage(private val context: Context) {

    private val prefs = context.getSharedPreferences("lanlink_settings", Context.MODE_PRIVATE)

    var ip: String
        get() = prefs.getString("last_ip", "") ?: ""
        set(value) = prefs.edit().putString("last_ip", value).apply()

    var pin: String
        get() = prefs.getString("last_pin", "") ?: ""
        set(value) = prefs.edit().putString("last_pin", value).apply()

    var streamQuality: Int
        get() = prefs.getInt("stream_quality", 80)
        set(value) = prefs.edit().putInt("stream_quality", value.coerceIn(10, 100)).apply()

    var streamScale: Float
        get() = prefs.getFloat("stream_scale", 1.0f)
        set(value) = prefs.edit().putFloat("stream_scale", value.coerceIn(0.25f, 2.0f)).apply()

    var streamFps: Int
        get() = prefs.getInt("stream_fps", 30)
        set(value) = prefs.edit().putInt("stream_fps", value.coerceIn(1, 60)).apply()

    var steeringSensitivity: Float
        get() = prefs.getFloat("steering_sensitivity", 1.0f)
        set(value) = prefs.edit().putFloat("steering_sensitivity", value.coerceIn(0.5f, 2.0f)).apply()
}

/**
 * Tela de capturas de tela e configuracoes.
 *
 * Permite capturar a tela do PC instantaneamente, listar e baixar capturas
 * recentes, e configurar IP, PIN, padroes de stream e sensibilidade de direcao.
 *
 * @param lanClient cliente de rede ja conectado ao servidor.
 * @param server informacoes do servidor conectado.
 * @param settingsStorage armazenamento de configuracoes locais.
 * @param onIncomingMessage encaminha mensagens recebidas do WebSocket.
 * @param onBack acionado quando o usuario pressiona voltar.
 */
@Composable
fun CapturesSettingsScreen(
    lanClient: LanClient,
    server: ServerInfo,
    settingsStorage: SettingsStorage,
    onIncomingMessage: (IncomingMessage) -> Unit = {},
    onBack: () -> Unit
) {
    val activity: Activity = LocalActivity.current
    val context: Context = activity
    val scope = rememberCoroutineScope()

    var ip by remember { mutableStateOf(settingsStorage.ip) }
    var pin by remember { mutableStateOf(settingsStorage.pin) }
    var quality by remember { mutableIntStateOf(settingsStorage.streamQuality) }
    var scale by remember { mutableFloatStateOf(settingsStorage.streamScale) }
    var fps by remember { mutableIntStateOf(settingsStorage.streamFps) }
    var sensitivity by remember { mutableFloatStateOf(settingsStorage.steeringSensitivity) }

    var captures by remember { mutableStateOf<List<CaptureItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun loadCaptures() {
        scope.launch {
            isLoading = true
            try {
                val result = lanClient.httpListCaptures(server)
                captures = result
                message = ""
            } catch (e: Exception) {
                message = "Erro ao listar capturas: ${e.message ?: e.toString()}"
            } finally {
                isLoading = false
            }
        }
    }

    fun triggerCapture() {
        scope.launch {
            isLoading = true
            try {
                lanClient.sendCaptureScreen(quality = quality, scale = scale.toDouble())
                message = "Captura solicitada ao PC"
            } catch (e: Exception) {
                message = "Erro ao solicitar captura: ${e.message ?: e.toString()}"
            } finally {
                isLoading = false
            }
        }
    }

    fun downloadCapture(item: CaptureItem) {
        scope.launch {
            isLoading = true
            try {
                val response = lanClient.httpDownloadCapture(server, item.name)
                response.body?.bytes()?.let { bytes ->
                    val outFile = File(context.cacheDir, item.name)
                    outFile.writeBytes(bytes)
                    message = "Captura baixada: ${outFile.absolutePath}"
                } ?: run {
                    message = "Falha ao baixar captura: corpo vazio"
                }
            } catch (e: Exception) {
                message = "Erro ao baixar captura: ${e.message ?: e.toString()}"
            } finally {
                isLoading = false
            }
        }
    }

    fun saveSettings() {
        settingsStorage.ip = ip
        settingsStorage.pin = pin
        settingsStorage.streamQuality = quality
        settingsStorage.streamScale = scale
        settingsStorage.streamFps = fps
        settingsStorage.steeringSensitivity = sensitivity
        message = "Configuracoes salvas"
    }

    val handleMessage = remember(lanClient) { msg: IncomingMessage ->
        onIncomingMessage(msg)
        if (msg is IncomingMessage.CaptureScreenResult) {
            message = "Captura recebida do PC"
            loadCaptures()
        }
    }

    LaunchedEffect(Unit) {
        loadCaptures()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Capturas e Configuracoes") },
            navigationIcon = {
                IconButton(onClick = { onBack() }) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Voltar"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Conexao",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("Endereco IP") },
                    placeholder = { Text("192.168.1.50") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("PIN (6 digitos)") },
                    placeholder = { Text("123456") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLength = 6
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = { saveSettings() },
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text("Salvar")
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Padroes de Stream",
                    style = MaterialTheme.typography.titleMedium
                )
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
                    value = fps.toFloat(),
                    onValueChange = { fps = it.toInt() },
                    valueRange = 1f..60f,
                    label = { "FPS maximo: $fps" }
                )
                Slider(
                    value = sensitivity,
                    onValueChange = { sensitivity = it },
                    valueRange = 0.5f..2.0f,
                    label = { "Sensibilidade direcao: ${"%.1f".format(sensitivity)}" }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Button(
                onClick = { triggerCapture() },
                enabled = !isLoading,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                } else {
                    Text("Capturar tela do PC agora")
                }
            }
        }

        if (message.isNotEmpty()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        Text(
            text = "Capturas recentes",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, top = 16.dp)
        )

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        ) {
            items(
                items = captures,
                key = { it.name }
            ) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    shape = RoundedShape(8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .clickable { downloadCapture(item) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = item.name,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1
                            )
                            Text(
                                text = "${item.size} bytes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Baixar ${item.name}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}
