package com.gymapp.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf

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

val LocalApexColors = staticCompositionLocalOf { DarkExtendedColors }
val LocalApexSpacing = staticCompositionLocalOf { ApexSpacingTokens() }

object ApexTheme {
    val colors: ApexExtendedColors
        @Composable get() = LocalApexColors.current

    val spacing: ApexSpacingTokens
        @Composable get() = LocalApexSpacing.current
}

@Composable
fun ApexMuscleTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val targetExtended = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val animSpec = tween<androidx.compose.ui.graphics.Color>(durationMillis = 280)

    val bg by animateColorAsState(targetExtended.background, animSpec, label = "themeBg")
    val surface by animateColorAsState(targetExtended.surface, animSpec, label = "themeSurface")
    val elevated by animateColorAsState(targetExtended.surfaceElevated, animSpec, label = "themeElevated")
    val border by animateColorAsState(targetExtended.borderSubtle, animSpec, label = "themeBorder")
    val textPrimary by animateColorAsState(targetExtended.textPrimary, animSpec, label = "themeTextPrimary")
    val textSecondary by animateColorAsState(targetExtended.textSecondary, animSpec, label = "themeTextSecondary")

    val animatedExtended = targetExtended.copy(
        background = bg,
        surface = surface,
        surfaceElevated = elevated,
        borderSubtle = border,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
    )

    val baseScheme = if (darkTheme) DarkMaterialColors else LightMaterialColors
    val animatedScheme = baseScheme.copy(
        background = bg,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = elevated,
        onSurfaceVariant = textSecondary,
        outline = border,
    )

    CompositionLocalProvider(
        LocalApexColors provides animatedExtended,
        LocalApexSpacing provides ApexSpacingTokens(),
    ) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = ApexTypography,
            shapes = ApexShapes,
            content = content,
        )
    }
}
