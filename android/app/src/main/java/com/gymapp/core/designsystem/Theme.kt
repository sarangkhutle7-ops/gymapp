package com.gymapp.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppThemeMode(val storageKey: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System");

    companion object {
        fun fromStorage(raw: String?, legacyDark: Boolean? = null): AppThemeMode =
            entries.firstOrNull { it.storageKey == raw }
                ?: when (legacyDark) {
                    false -> LIGHT
                    true, null -> DARK
                }
    }
}

object MusclePalette {
    // Deep charcoal near-black hierarchy (not pure #000000)
    val CharcoalBg = Color(0xFF0B0D12)
    val CharcoalSurface = Color(0xFF121620)
    val CharcoalElevated = Color(0xFF191F2D)
    val CharcoalBorder = Color(0xFF262F42)

    // Complete Light theme hierarchy
    val LightBg = Color(0xFFF5F7FB)
    val LightSurface = Color(0xFFFFFFFF)
    val LightElevated = Color(0xFFEEF2F8)
    val LightBorder = Color(0xFFDDE4F0)

    // Signature semantic accents (user-defined roles)
    val IntensityRed = Color(0xFFFF4D5A)
    val IntensityRedDark = Color(0xFFDC2626)
    val ProgressGreen = Color(0xFF22C55E)
    val ProgressGreenDark = Color(0xFF16A34A)
    val AiPurple = Color(0xFFA855F7)
    val AiPurpleLight = Color(0xFF7C3AED)
    val WarningAmber = Color(0xFFF59E0B)
    val WarningAmberDark = Color(0xFFD97706)

    // Muscle visual state palette mapped to semantic roles
    val CoralTrained = IntensityRed
    val AmberRecovering = WarningAmber
    val EmeraldReady = ProgressGreen
    val SlateUntrained = Color(0xFF64748B)
    val ElectricCyan = AiPurple // Selected/highlight compatibility alias
}

data class ApexExtendedColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val intensityRed: Color,
    val intensityRedBg: Color,
    val progressGreen: Color,
    val progressGreenBg: Color,
    val aiPurple: Color,
    val aiPurpleBg: Color,
    val warningAmber: Color,
    val warningAmberBg: Color,
)

private val DarkExtended = ApexExtendedColors(
    isDark = true,
    background = MusclePalette.CharcoalBg,
    surface = MusclePalette.CharcoalSurface,
    surfaceElevated = MusclePalette.CharcoalElevated,
    borderSubtle = MusclePalette.CharcoalBorder,
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    intensityRed = MusclePalette.IntensityRed,
    intensityRedBg = Color(0xFF33151B),
    progressGreen = MusclePalette.ProgressGreen,
    progressGreenBg = Color(0xFF102A1C),
    aiPurple = MusclePalette.AiPurple,
    aiPurpleBg = Color(0xFF25163B),
    warningAmber = MusclePalette.WarningAmber,
    warningAmberBg = Color(0xFF2E200C),
)

private val LightExtended = ApexExtendedColors(
    isDark = false,
    background = MusclePalette.LightBg,
    surface = MusclePalette.LightSurface,
    surfaceElevated = MusclePalette.LightElevated,
    borderSubtle = MusclePalette.LightBorder,
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    intensityRed = MusclePalette.IntensityRedDark,
    intensityRedBg = Color(0xFFFEE2E2),
    progressGreen = MusclePalette.ProgressGreenDark,
    progressGreenBg = Color(0xFFDCFCE7),
    aiPurple = MusclePalette.AiPurpleLight,
    aiPurpleBg = Color(0xFFEDE9FE),
    warningAmber = MusclePalette.WarningAmberDark,
    warningAmberBg = Color(0xFFFEF3C7),
)

val LocalApexColors = staticCompositionLocalOf { DarkExtended }

object ApexTheme {
    val colors: ApexExtendedColors
        @Composable get() = LocalApexColors.current
}

private val DarkColors = darkColorScheme(
    primary = MusclePalette.AiPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2C194A),
    onPrimaryContainer = Color(0xFFE9D5FF),
    secondary = MusclePalette.ProgressGreen,
    onSecondary = Color(0xFF032310),
    secondaryContainer = Color(0xFF113321),
    onSecondaryContainer = Color(0xFFBBF7D0),
    tertiary = MusclePalette.IntensityRed,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF3B151D),
    onTertiaryContainer = Color(0xFFFFD4D8),
    background = MusclePalette.CharcoalBg,
    onBackground = Color(0xFFF8FAFC),
    surface = MusclePalette.CharcoalSurface,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = MusclePalette.CharcoalElevated,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = MusclePalette.CharcoalBorder,
    outlineVariant = Color(0xFF1E2636),
    error = MusclePalette.IntensityRed,
    onError = Color.White,
)

private val LightColors = lightColorScheme(
    primary = MusclePalette.AiPurpleLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = MusclePalette.ProgressGreenDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCFCE7),
    onSecondaryContainer = Color(0xFF052E16),
    tertiary = MusclePalette.IntensityRedDark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEE2E2),
    onTertiaryContainer = Color(0xFF450A0A),
    background = MusclePalette.LightBg,
    onBackground = Color(0xFF0F172A),
    surface = MusclePalette.LightSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = MusclePalette.LightElevated,
    onSurfaceVariant = Color(0xFF475569),
    outline = MusclePalette.LightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = MusclePalette.IntensityRedDark,
    onError = Color.White,
)

private val ApexTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    titleMedium = TextStyle(fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
)

@Composable
fun ApexMuscleTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val extended = if (darkTheme) DarkExtended else LightExtended
    CompositionLocalProvider(LocalApexColors provides extended) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = ApexTypography,
            content = content,
        )
    }
}
