package com.example.noteflow.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {

    @Test
    fun fromStorage_mapsBuiltInThemes() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromStorage("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromStorage("dark"))
        assertEquals(ThemeMode.BLUE, ThemeMode.fromStorage("blue"))
    }

    @Test
    fun fromStorage_defaultsToLightForUnknownOrLegacyValues() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromStorage(null))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromStorage("system"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromStorage("unexpected"))
    }
}
