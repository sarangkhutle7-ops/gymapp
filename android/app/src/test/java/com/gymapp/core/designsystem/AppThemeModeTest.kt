package com.gymapp.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

class AppThemeModeTest {
    @Test
    fun `fromStorage parses explicit theme mode keys`() {
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStorage("dark"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStorage("light"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStorage("system"))
    }

    @Test
    fun `fromStorage falls back to legacy dark flag when key missing`() {
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromStorage(null, legacyDark = false))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStorage(null, legacyDark = true))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStorage("unknown", legacyDark = true))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStorage(null, legacyDark = null))
    }
}
