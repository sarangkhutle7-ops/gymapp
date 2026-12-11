package com.gymapp.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Centralized fitness color palette for ApexMuscle.
 * Dark mode uses deep charcoal surfaces (#0A0D12 -> #1A202E) with high-contrast #F8FAFC text.
 * Light mode uses crisp slate/alabaster (#F4F7FB -> #FFFFFF) with deep #0F172A text.
 */
object MusclePalette {
    // Deep charcoal near-black hierarchy
    val CharcoalBg = Color(0xFF0A0D12)
    val CharcoalSurface = Color(0xFF121620)
    val CharcoalElevated = Color(0xFF1A202E)
    val CharcoalBorder = Color(0xFF283246)

    // Light hierarchy
    val LightBg = Color(0xFFF4F7FB)
    val LightSurface = Color(0xFFFFFFFF)
    val LightElevated = Color(0xFFEDF1F7)
    val LightBorder = Color(0xFFD5DFED)

    // Signature semantic accents
    val IntensityRed = Color(0xFFFF4D5A)
    val IntensityRedDark = Color(0xFFDC2626)
    val ProgressGreen = Color(0xFF22C55E)
    val ProgressGreenDark = Color(0xFF16A34A)
    val AiPurple = Color(0xFFA855F7)
    val AiPurpleLight = Color(0xFF7C3AED)
    val WarningAmber = Color(0xFFF59E0B)
    val WarningAmberDark = Color(0xFFD97706)

    // Text hierarchy
    val DarkTextPrimary = Color(0xFFF8FAFC)
    val DarkTextSecondary = Color(0xFF9AA8BE)
    val LightTextPrimary = Color(0xFF0F172A)
    val LightTextSecondary = Color(0xFF475569)

    // Muscle visual state colors mapped to semantic roles
    val CoralTrained = IntensityRed
    val AmberRecovering = WarningAmber
    val EmeraldReady = ProgressGreen
    val SlateUntrained = Color(0xFF64748B)
    val ElectricCyan = AiPurple
}

@Immutable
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

internal val DarkExtendedColors = ApexExtendedColors(
    isDark = true,
    background = MusclePalette.CharcoalBg,
    surface = MusclePalette.CharcoalSurface,
    surfaceElevated = MusclePalette.CharcoalElevated,
    borderSubtle = MusclePalette.CharcoalBorder,
    textPrimary = MusclePalette.DarkTextPrimary,
    textSecondary = MusclePalette.DarkTextSecondary,
    intensityRed = MusclePalette.IntensityRed,
    intensityRedBg = Color(0xFF33151B),
    progressGreen = MusclePalette.ProgressGreen,
    progressGreenBg = Color(0xFF102A1C),
    aiPurple = MusclePalette.AiPurple,
    aiPurpleBg = Color(0xFF25163B),
    warningAmber = MusclePalette.WarningAmber,
    warningAmberBg = Color(0xFF2E200C),
)

internal val LightExtendedColors = ApexExtendedColors(
    isDark = false,
    background = MusclePalette.LightBg,
    surface = MusclePalette.LightSurface,
    surfaceElevated = MusclePalette.LightElevated,
    borderSubtle = MusclePalette.LightBorder,
    textPrimary = MusclePalette.LightTextPrimary,
    textSecondary = MusclePalette.LightTextSecondary,
    intensityRed = MusclePalette.IntensityRedDark,
    intensityRedBg = Color(0xFFFEE2E2),
    progressGreen = MusclePalette.ProgressGreenDark,
    progressGreenBg = Color(0xFFDCFCE7),
    aiPurple = MusclePalette.AiPurpleLight,
    aiPurpleBg = Color(0xFFEDE9FE),
    warningAmber = MusclePalette.WarningAmberDark,
    warningAmberBg = Color(0xFFFEF3C7),
)

internal val DarkMaterialColors = darkColorScheme(
    primary = MusclePalette.AiPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2C194A),
    onPrimaryContainer = Color(0xFFF3E8FF),
    secondary = MusclePalette.ProgressGreen,
    onSecondary = Color(0xFF032310),
    secondaryContainer = Color(0xFF113321),
    onSecondaryContainer = Color(0xFFDCFCE7),
    tertiary = MusclePalette.IntensityRed,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF3B151D),
    onTertiaryContainer = Color(0xFFFFE4E6),
    background = MusclePalette.CharcoalBg,
    onBackground = MusclePalette.DarkTextPrimary,
    surface = MusclePalette.CharcoalSurface,
    onSurface = MusclePalette.DarkTextPrimary,
    surfaceVariant = MusclePalette.CharcoalElevated,
    onSurfaceVariant = MusclePalette.DarkTextSecondary,
    outline = MusclePalette.CharcoalBorder,
    outlineVariant = Color(0xFF1E2636),
    error = MusclePalette.IntensityRed,
    onError = Color.White,
)

internal val LightMaterialColors = lightColorScheme(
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
    onBackground = MusclePalette.LightTextPrimary,
    surface = MusclePalette.LightSurface,
    onSurface = MusclePalette.LightTextPrimary,
    surfaceVariant = MusclePalette.LightElevated,
    onSurfaceVariant = MusclePalette.LightTextSecondary,
    outline = MusclePalette.LightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = MusclePalette.IntensityRedDark,
    onError = Color.White,
)
