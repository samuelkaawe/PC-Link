package com.locallink.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.watchMaterial3ThemeExtension
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
// Paleta AMD Link inspirada (tema escuro)
// ---------------------------------------------------------------------------

private val DARK_BACKGROUND = Color(0xFF0B0D10.toInt())
private val DARK_SURFACE = Color(0xFF14181F.toInt())
private val DARK_PRIMARY = Color(0xFFED1C24.toInt()) // vermelho
private val DARK_SECONDARY = Color(0xFFFF5A1F.toInt()) // laranja

private val DARK_ON_PRIMARY = Color(0xFFFFFFFF.toInt())
private val DARK_ON_SECONDARY = Color(0xFFFFFFFF.toInt())
private val DARK_SURFACE_VARIANT = Color(0xFF1E2433.toInt())
private val DARK_OUTLINE = Color(0xFF3A4052.toInt())
private val DARK_TEXT = Color(0xFFE8EAF2.toInt())
private val DARK_TEXT_MUTED = Color(0xFF9AA0B0.toInt())

private val LIGHT_BACKGROUND = Color(0xFFF5F5F7.toInt())
private val LIGHT_SURFACE = Color(0xFFFFFFFF.toInt())
private val LIGHT_PRIMARY = Color(0xFFED1C24.toInt())
private val LIGHT_SECONDARY = Color(0xFFFF5A1F.toInt())

val LanLinkDarkColors = androidx.compose.material3.darkColorScheme(
    background = DARK_BACKGROUND,
    surface = DARK_SURFACE,
    primary = DARK_PRIMARY,
    onPrimary = DARK_ON_PRIMARY,
    secondary = DARK_SECONDARY,
    onSecondary = DARK_ON_SECONDARY,
    surfaceVariant = DARK_SURFACE_VARIANT,
    outline = DARK_OUTLINE,
    onSurface = DARK_TEXT,
    onSurfaceVariant = DARK_TEXT_MUTED
)

val LanLinkLightColors = androidx.compose.material3.lightColorScheme(
    background = LIGHT_BACKGROUND,
    surface = LIGHT_SURFACE,
    primary = LIGHT_PRIMARY,
    onPrimary = Color(0xFF000000.toInt()),
    secondary = LIGHT_SECONDARY,
    onSecondary = Color(0xFF000000.toInt()),
    surfaceVariant = Color(0xFFE8EAED.toInt()),
    outline = Color(0xFFC4C6CC.toInt()),
    onSurface = Color(0xFF1C1C1E.toInt()),
    onSurfaceVariant = Color(0xFF4A4A4A.toInt())
)

// ---------------------------------------------------------------------------
// Tipografia
// ---------------------------------------------------------------------------

val LanLinkTypography = androidx.compose.material3.Typography(
    titleLarge = androidx.compose.material3.TextStyle(
        fontSize = 20.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        color = DARK_TEXT
    ),
    titleMedium = androidx.compose.material3.TextStyle(
        fontSize = 16.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        color = DARK_TEXT
    ),
    bodyLarge = androidx.compose.material3.TextStyle(
        fontSize = 16.sp,
        color = DARK_TEXT
    ),
    bodyMedium = androidx.compose.material3.TextStyle(
        fontSize = 14.sp,
        color = DARK_TEXT_MUTED
    ),
    labelLarge = androidx.compose.material3.TextStyle(
        fontSize = 14.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        color = DARK_TEXT
    )
)

// ---------------------------------------------------------------------------
// Composable do tema
// ---------------------------------------------------------------------------

@Composable
fun LanLinkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        LanLinkDarkColors
    } else {
        LanLinkLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LanLinkTypography,
        content = content
    )
}
