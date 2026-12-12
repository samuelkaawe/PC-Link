package com.locallink.app.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.locallink.app.network.IncomingMessage
import com.locallink.app.network.LanClient
import com.locallink.app.model.GamepadButtons
import com.locallink.app.model.GamepadState
import com.locallink.app.ui.theme.LanLinkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tela de gamepad virtual com controle por inclinação (giroscópio/acelerômetro).
 *
 * Inclui analógicos, D-pad, botões de ação, gatilhos, botões centrais e
 * direcionamento por inclinação do dispositivo com graus configuráveis (90° a 900°).
 *
 * @param lanClient cliente de rede já conectado ao servidor.
 * @param profileStorage armazenamento local de perfis de controle.
 * @param onIncomingMessage encaminha mensagens recebidas do WebSocket.
 * @param onBack acionado quando o usuário pressiona voltar.
 */
@Composable
fun GamepadScreen(
    lanClient: LanClient,
    profileStorage: ProfileStorage,
    onIncomingMessage: (IncomingMessage) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var steeringEnabled by remember { mutableStateOf(true) }
    var steeringDegrees by remember { mutableIntStateOf(540) }
    var steeringSensitivity by remember { mutableFloatStateOf(1.0f) }
    var steeringInvert by remember { mutableStateOf(false) }
    var currentSteering by remember { mutableFloatStateOf(0f) }
    var currentProfile by remember { mutableStateOf<ControlProfile?>(null) }

    var leftStick by remember { mutableStateOf(Offset.Zero) }
    var rightStick by remember { mutableStateOf(Offset.Zero) }
    var leftTrigger by remember { mutableFloatStateOf(0f) }
    var rightTrigger by remember { mutableFloatStateOf(0f) }
    var buttons by remember { mutableStateOf(GamepadButtons()) }

    // Carrega o perfil padrão na inicialização
    LaunchedEffect(profileStorage) {
        val profile = profileStorage.getDefaultProfile()
        currentProfile = profile
        if (profile != null) {
            steeringEnabled = profile.steering.enabled
            steeringDegrees = profile.steering.currentDegrees
            steeringSensitivity = profile.steering.sensitivity
            steeringInvert = profile.steering.invert
        }
    }

    // Listener do sensor de acelerômetro para direção por inclinação
    DisposableEffect(Unit) {
        if (steeringEnabled) {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val listener = SteeringListener { rawAngle ->
                val maxDeg = steeringDegrees.toFloat()
                var angle = rawAngle * steeringSensitivity
                if (steeringInvert) angle = -angle
                angle = angle.coerceIn(-maxDeg, maxDeg)
                currentSteering = angle / maxDeg // -1.0 .. 1.0
            }
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // Envia o estado do gamepad sempre que houver alteração
    LaunchedEffect(
        leftStick, rightStick, leftTrigger, rightTrigger, buttons,
        currentSteering, steeringEnabled
    ) {
        val effectiveLeftX = if (steeringEnabled) currentSteering else leftStick.x
        val state = GamepadState(
            left_thumb_x = effectiveLeftX,
            left_thumb_y = leftStick.y,
            right_thumb_x = rightStick.x,
            right_thumb_y = rightStick.y,
            left_trigger = leftTrigger.toDouble(),
            right_trigger = rightTrigger.toDouble(),
            buttons = buttons
        )
        lanClient.sendGamepad(state)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Gamepad virtual") },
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

        // Controles de inclinação
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Direção por inclinação",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Switch(
                        checked = steeringEnabled,
                        onCheckedChange = { steeringEnabled = it }
                    )
                    Text(
                        text = if (steeringEnabled) "Ativado" else "Desativado",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Slider(
                    value = steeringDegrees.toFloat(),
                    onValueChange = { steeringDegrees = it.toInt() },
                    valueRange = 90f..900f,
                    label = { "Graus: $steeringDegrees°" }
                )
                Slider(
                    value = steeringSensitivity,
                    onValueChange = { steeringSensitivity = it },
                    valueRange = 0.5f..2.0f,
                    label = { "Sensibilidade: ${"%.1f".format(steeringSensitivity)}" }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Switch(
                        checked = steeringInvert,
                        onCheckedChange = { steeringInvert = it }
                    )
                    Text(
                        text = "Inverter eixo",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // Layout do gamepad
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Analógico esquerdo
            AnalogStick(
                label = "Esq.",
                offset = leftStick,
                onOffsetChange = { leftStick = it },
                modifier = Modifier.align(Alignment.TopStart)
            )

            // Analógico direito
            AnalogStick(
                label = "Dir.",
                offset = rightStick,
                onOffsetChange = { rightStick = it },
                modifier = Modifier.align(Alignment.TopEnd)
            )

            // D-pad (centro esquerda)
            DpadControl(
                modifier = Modifier.align(Alignment.CenterStart),
                lanClient = lanClient,
                scope = scope
            )

            // Botões de ação (centro direita)
            ActionButtons(
                modifier = Modifier.align(Alignment.CenterEnd),
                lanClient = lanClient,
                scope = scope
            )

            // Gatilhos (inferior)
            Row(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.spacingBy(16.dp)
            ) {
                TriggerControl(
                    label = "LT",
                    value = leftTrigger,
                    onChange = { leftTrigger = it }
                )
                TriggerControl(
                    label = "RT",
                    value = rightTrigger,
                    onChange = { rightTrigger = it }
                )
            }

            // Botões centrais
            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacingBy(16.dp)
            ) {
                CenterButton("Back") {
                    sendMomentaryButton(lanClient, scope, GamepadButtons(back = true))
                }
                CenterButton("Start") {
                    sendMomentaryButton(lanClient, scope, GamepadButtons(start = true))
                }
            }
        }

        // Barra inferior com perfil
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Perfil: ${currentProfile?.name ?: "Padrão"}",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = { saveCurrentProfile() }) {
                Text("Salvar perfil")
            }
        }
    }

    LaunchedEffect(lanClient) {
        Unit
    }

    fun saveCurrentProfile() {
        val profile = currentProfile ?: ControlProfile(name = "Padrão")
        val updated = profile.copy(
            steering = SteeringConfig(
                enabled = steeringEnabled,
                minDegrees = 90,
                maxDegrees = 900,
                currentDegrees = steeringDegrees,
                sensitivity = steeringSensitivity,
                invert = steeringInvert
            )
        )
        profileStorage.saveProfile(updated)
        currentProfile = updated
    }
}

private fun sendMomentaryButton(
    lanClient: LanClient,
    scope: CoroutineScope,
    pressedButtons: GamepadButtons
) {
    lanClient.sendGamepad(GamepadState(buttons = pressedButtons))
    scope.launch {
        delay(120)
        lanClient.sendGamepad(GamepadState(buttons = GamepadButtons()))
    }
}

private class SteeringListener(private val onAngle: (Float) -> Unit) : SensorEventListener {
    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val y = event.values[1]
            val z = event.values[2]
            val angle = Math.atan2(y.toDouble(), z.toDouble()).toFloat() * 180f / java.lang.Math.PI.toFloat()
            onAngle(angle)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        Unit
    }
}

@Composable
private fun AnalogStick(
    label: String,
    offset: Offset,
    onOffsetChange: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .size(130.dp)
            .background(Color(0xFF1E2433), shape = CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { change, offset -> },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val newX = (knobOffset.x + dragAmount.x).coerceIn(-50f, 50f)
                        val newY = (knobOffset.y + dragAmount.y).coerceIn(-50f, 50f)
                        knobOffset = Offset(newX, newY)
                        onOffsetChange(
                            Offset(
                                newX / 50f,
                                -newY / 50f
                            )
                        )
                    },
                    onDragEnd = { change, offset ->
                        knobOffset = Offset.Zero
                        onOffsetChange(Offset.Zero)
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size(38.dp)
                .background(Color(0xFFFF5A1F), shape = CircleShape)
        )
        Text(
            text = label,
            modifier = Modifier.align(Alignment.BottomCenter),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DpadControl(
    modifier: Modifier = Modifier,
    lanClient: LanClient,
    scope: CoroutineScope
) {
    Column(
        modifier = modifier.size(100.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacingBy(4.dp)
    ) {
        DpadButton("▲", "up", lanClient, scope)
        Row(horizontalArrangement = Arrangement.spacingBy(4.dp)) {
            DpadButton("◀", "left", lanClient, scope)
            DpadButton("▶", "right", lanClient, scope)
        }
        DpadButton("▼", "down", lanClient, scope)
    }
}

@Composable
private fun DpadButton(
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
            sendMomentaryButton(lanClient, scope, buttons)
        },
        modifier = Modifier.size(32.dp),
        shape = CircleShape
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ActionButtons(
    modifier: Modifier = Modifier,
    lanClient: LanClient,
    scope: CoroutineScope
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacingBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacingBy(8.dp)) {
            ActionGameButton("Y", GamepadButtons(y = true), lanClient, scope)
            ActionGameButton("X", GamepadButtons(x = true), lanClient, scope)
        }
        Row(horizontalArrangement = Arrangement.spacingBy(8.dp)) {
            ActionGameButton("A", GamepadButtons(a = true), lanClient, scope)
            ActionGameButton("B", GamepadButtons(b = true), lanClient, scope)
        }
        Row(horizontalArrangement = Arrangement.spacingBy(8.dp)) {
            ActionGameButton("LB", GamepadButtons(lb = true), lanClient, scope)
            ActionGameButton("RB", GamepadButtons(rb = true), lanClient, scope)
        }
    }
}

@Composable
private fun ActionGameButton(
    label: String,
    buttons: GamepadButtons,
    lanClient: LanClient,
    scope: CoroutineScope
) {
    Button(
        onClick = { sendMomentaryButton(lanClient, scope, buttons) },
        modifier = Modifier.size(44.dp),
        shape = CircleShape
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun TriggerControl(
    label: String,
    value: Float,
    onChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier.width(70.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..1f
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CenterButton(
    label: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier.height(36.dp),
        shape = RoundedShape(8.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}
