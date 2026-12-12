package com.locallink.app.ui.screens

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromString
import kotlinx.serialization.json.encodeToString
import java.io.File

@Serializable
data class SteeringConfig(
    val enabled: Boolean = true,
    val minDegrees: Int = 90,
    val maxDegrees: Int = 900,
    val currentDegrees: Int = 540,
    val sensitivity: Float = 1.0f,
    val invert: Boolean = false
)

@Serializable
data class ButtonMapping(
    val a: String = "a",
    val b: String = "b",
    val x: String = "x",
    val y: String = "y",
    val lb: String = "lb",
    val rb: String = "rb",
    val back: String = "back",
    val start: String = "start",
    val dpad_up: String = "dpad_up",
    val dpad_down: String = "dpad_down",
    val dpad_left: String = "dpad_left",
    val dpad_right: String = "dpad_right",
    val left_thumb: String = "left_thumb",
    val right_thumb: String = "right_thumb",
    val left_trigger: String = "left_trigger",
    val right_trigger: String = "right_trigger"
)

@Serializable
data class ControlProfile(
    val name: String,
    val steering: SteeringConfig = SteeringConfig(),
    val buttonMapping: ButtonMapping = ButtonMapping(),
    val deadzone: Float = 0.15f,
    val triggerThreshold: Float = 0.1f,
    val isDefault: Boolean = false
)

/**
 * Persistencia de perfis de controle em arquivo JSON local.
 * Salva, carrega, exclui e lista perfis de controle do gamepad.
 */
class ProfileStorage(private val context: android.content.Context) {

    private val profilesFile = File(context.filesDir, "control_profiles.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val listSerializer = kotlinx.serialization.serializer<List<ControlProfile>>()

    fun saveProfile(profile: ControlProfile) {
        val profiles = loadAllProfiles()
        val updated = profiles.map { if (it.name == profile.name) profile else it }
        val finalList = if (updated.any { it.name == profile.name }) updated else updated + profile
        profilesFile.writeText(json.encodeToString(finalList))
    }

    fun loadProfile(name: String): ControlProfile? =
        loadAllProfiles().firstOrNull { it.name == name }

    fun loadAllProfiles(): List<ControlProfile> {
        if (!profilesFile.exists()) return defaultProfiles()
        return try {
            json.decodeFromString(listSerializer, profilesFile.readText())
        } catch (e: Exception) {
            defaultProfiles()
        }
    }

    fun deleteProfile(name: String) {
        val profiles = loadAllProfiles().filter { it.name != name }
        profilesFile.writeText(json.encodeToString(profiles))
    }

    fun setDefaultProfile(name: String) {
        val profiles = loadAllProfiles().map { it.copy(isDefault = it.name == name) }
        profilesFile.writeText(json.encodeToString(profiles))
    }

    fun getDefaultProfile(): ControlProfile? =
        loadAllProfiles().firstOrNull { it.isDefault } ?: loadAllProfiles().firstOrNull()

    private fun defaultProfiles(): List<ControlProfile> = listOf(
        ControlProfile(name = "Padrão", isDefault = true),
        ControlProfile(
            name = "Curso",
            steering = SteeringConfig(currentDegrees = 900, sensitivity = 1.2f)
        ),
        ControlProfile(
            name = "Arcade",
            steering = SteeringConfig(currentDegrees = 90, sensitivity = 0.8f),
            deadzone = 0.25f
        )
    )
}
