package com.ramazanmuslu.systemmonitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsPrefsTest {

    @Test
    fun clampScale_enforcesBounds() {
        assertEquals(0.10f, SettingsPrefs.clampScale(0.01f), 0.0001f)
        assertEquals(5.00f, SettingsPrefs.clampScale(9.5f), 0.0001f)
        assertEquals(0.75f, SettingsPrefs.clampScale(0.75f), 0.0001f)
        assertEquals(SettingsPrefs.DEFAULT_MIN_SCALE, SettingsPrefs.clampScale(Float.NaN), 0.0001f)
    }

    @Test
    fun scaleToProgressAndBack_roundTrips() {
        assertEquals(0, SettingsPrefs.scaleToProgress(0.10f))
        assertEquals(490, SettingsPrefs.scaleToProgress(5.00f))
        assertEquals(65, SettingsPrefs.scaleToProgress(0.75f))
        assertEquals(290, SettingsPrefs.scaleToProgress(3.00f))

        assertEquals(0.10f, SettingsPrefs.progressToScale(0), 0.0001f)
        assertEquals(0.75f, SettingsPrefs.progressToScale(65), 0.0001f)
        assertEquals(3.00f, SettingsPrefs.progressToScale(290), 0.0001f)
        assertEquals(5.00f, SettingsPrefs.progressToScale(490), 0.0001f)
    }

    @Test
    fun parseScaleInput_acceptsDotAndComma() {
        assertEquals(1.25f, SettingsPrefs.parseScaleInput("1.25")!!, 0.0001f)
        assertEquals(1.25f, SettingsPrefs.parseScaleInput(" 1,25 ")!!, 0.0001f)
        assertNull(SettingsPrefs.parseScaleInput("abc"))
        assertNull(SettingsPrefs.parseScaleInput(""))
    }

    @Test
    fun formatScale_usesDotDecimal() {
        assertEquals("0.75", SettingsPrefs.formatScale(0.75f))
        assertEquals("3.00", SettingsPrefs.formatScale(3.0f))
        assertEquals("0.10", SettingsPrefs.formatScale(0.01f))
        assertEquals("5.00", SettingsPrefs.formatScale(8.0f))
    }

    @Test
    fun resolveEffectiveLanguageTag_respectsSystemAndFallback() {
        assertEquals("en", SettingsPrefs.resolveEffectiveLanguageTag(SettingsPrefs.LANG_ENGLISH, "tr"))
        assertEquals("tr", SettingsPrefs.resolveEffectiveLanguageTag(SettingsPrefs.LANG_TURKISH, "en"))
        assertEquals("tr", SettingsPrefs.resolveEffectiveLanguageTag(SettingsPrefs.LANG_SYSTEM, "tr"))
        assertEquals("en", SettingsPrefs.resolveEffectiveLanguageTag(SettingsPrefs.LANG_SYSTEM, "en"))
        assertEquals("en", SettingsPrefs.resolveEffectiveLanguageTag(SettingsPrefs.LANG_SYSTEM, "de"))
    }
}
