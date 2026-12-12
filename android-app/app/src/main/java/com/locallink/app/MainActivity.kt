package com.locallink.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.LocalContext
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.locallink.app.network.IncomingMessage
import com.locallink.app.network.LanClient
import com.locallink.app.model.ServerInfo
import com.locallink.app.ui.theme.LanLinkTheme
import com.locallink.app.ui.screens.CapturesSettingsScreen
import com.locallink.app.ui.screens.ConnectScreen
import com.locallink.app.ui.screens.FilesMediaScreen
import com.locallink.app.ui.screens.GamepadScreen
import com.locallink.app.ui.screens.HubScreen
import com.locallink.app.ui.screens.ProfileStorage
import com.locallink.app.ui.screens.RemoteControlScreen
import com.locallink.app.ui.screens.SettingsStorage
import com.locallink.app.ui.screens.StreamScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Activity principal do app LAN Link.
 *
 * Gerencia o cliente LanClient, o estado de conexao, o servidor selecionado
 * e a navegacao entre todas as telas: Conectar, Hub, Stream, Controle Remoto,
 * Gamepad, Arquivos/Midia e Capturas/Configuracoes.
 */
class MainActivity : ComponentActivity() {

    enum class AppScreen {
        CONNECT, HUB, STREAM, REMOTE_CONTROL, GAMEPAD, FILES_MEDIA, CAPTURES_SETTINGS
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            LanLinkTheme {
                MainAppContainer()
            }
        }
    }
}

/**
 * Container de navegacao com estado compartilhado.
 */
@Composable
fun MainAppContainer() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Estado compartilhado da aplicacao
    var currentScreen by remember { mutableStateOf(MainActivity.AppScreen.CONNECT) }
    var serverInfo by remember { mutableStateOf<ServerInfo?>(null) }
    var connectionState by remember {
        mutableStateOf(LanClient.ConnectionState.Disconnected)
    }

    // Armazenamento local de perfis e configuracoes
    val profileStorage = remember { ProfileStorage(context = context) }
    val settingsStorage = remember { SettingsStorage(context = context) }

    // Cliente de rede com callbacks que atualizam o estado compartilhado
    val lanClient = remember {
        LanClient(
            scope = scope,
            onStateChange = { state ->
                connectionState = state
                if (state is LanClient.ConnectionState.Connected) {
                    serverInfo = state.server
                } else if (state is LanClient.ConnectionState.Disconnected) {
                    serverInfo = null
                }
            },
            onMessage = { msg: IncomingMessage ->
                // Mensagens sao tratadas pelas telas que as consomem.
                Unit
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        when (currentScreen) {
            MainActivity.AppScreen.CONNECT -> {
                ConnectScreen(
                    lanClient = lanClient,
                    onConnect = { server ->
                        serverInfo = server
                        currentScreen = MainActivity.AppScreen.HUB
                    }
                )
            }

            MainActivity.AppScreen.HUB -> {
                HubScreen(
                    lanClient = lanClient,
                    server = serverInfo
                        ?: ServerInfo(
                            id = "",
                            ip = "",
                            port = 50506,
                            token = "",
                            name = "",
                            version = ""
                        ),
                    onIncomingMessage = { },
                    onDesconectar = {
                        lanClient.disconnect()
                        serverInfo = null
                        currentScreen = MainActivity.AppScreen.CONNECT
                    }
                )
            }

            MainActivity.AppScreen.STREAM -> {
                StreamScreen(
                    lanClient = lanClient,
                    onIncomingMessage = { },
                    onBack = {
                        currentScreen = MainActivity.AppScreen.HUB
                    }
                )
            }

            MainActivity.AppScreen.REMOTE_CONTROL -> {
                RemoteControlScreen(
                    lanClient = lanClient,
                    onIncomingMessage = { },
                    onBack = {
                        currentScreen = MainActivity.AppScreen.HUB
                    }
                )
            }

            MainActivity.AppScreen.GAMEPAD -> {
                GamepadScreen(
                    lanClient = lanClient,
                    profileStorage = profileStorage,
                    onIncomingMessage = { },
                    onBack = {
                        currentScreen = MainActivity.AppScreen.HUB
                    }
                )
            }

            MainActivity.AppScreen.FILES_MEDIA -> {
                FilesMediaScreen(
                    lanClient = lanClient,
                    server = serverInfo
                        ?: ServerInfo(
                            id = "",
                            ip = "",
                            port = 50506,
                            token = "",
                            name = "",
                            version = ""
                        ),
                    onBack = {
                        currentScreen = MainActivity.AppScreen.HUB
                    }
                )
            }

            MainActivity.AppScreen.CAPTURES_SETTINGS -> {
                CapturesSettingsScreen(
                    lanClient = lanClient,
                    server = serverInfo
                        ?: ServerInfo(
                            id = "",
                            ip = "",
                            port = 50506,
                            token = "",
                            name = "",
                            version = ""
                        ),
                    settingsStorage = settingsStorage,
                    onIncomingMessage = { },
                    onBack = {
                        currentScreen = MainActivity.AppScreen.HUB
                    }
                )
            }
        }
    }
}
