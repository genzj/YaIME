package info.genzj.yaime.prefs

import info.genzj.yaime.haptics.ClassicHapticDuration
import info.genzj.yaime.haptics.HapticStrength
import info.genzj.yaime.haptics.HapticTheme
import info.genzj.yaime.theme.ThemeAppearanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImePreferencesTest {

    @Test
    fun portraitHeightClampsWithinBounds() {
        assertEquals(ImePreferences.MIN_HEIGHT_PORTRAIT_DP, ImePreferences.clampPortraitHeight(50))
        assertEquals(ImePreferences.MAX_HEIGHT_PORTRAIT_DP, ImePreferences.clampPortraitHeight(900))
        assertEquals(268, ImePreferences.clampPortraitHeight(268))
    }

    @Test
    fun landscapeHeightClampsWithinBounds() {
        assertEquals(ImePreferences.MIN_HEIGHT_LANDSCAPE_DP, ImePreferences.clampLandscapeHeight(80))
        assertEquals(ImePreferences.MAX_HEIGHT_LANDSCAPE_DP, ImePreferences.clampLandscapeHeight(500))
        assertEquals(196, ImePreferences.clampLandscapeHeight(196))
    }

    @Test
    fun hapticEnumsParseSafelyWithFallbackDefaults() {
        assertEquals(HapticStrength.MEDIUM, HapticStrength.fromName(null))
        assertEquals(HapticStrength.MEDIUM, HapticStrength.fromName("UNKNOWN"))
        assertEquals(HapticStrength.STRONG, HapticStrength.fromName("STRONG"))

        assertEquals(HapticTheme.CRISP, HapticTheme.fromName(null))
        assertEquals(HapticTheme.CRISP, HapticTheme.fromName("INVALID"))
        assertEquals(HapticTheme.MECHANICAL, HapticTheme.fromName("MECHANICAL"))
        assertEquals(HapticTheme.WOOD, HapticTheme.fromName("WOOD"))
        assertEquals(HapticTheme.CLASSIC, HapticTheme.fromName("CLASSIC"))
        assertTrue(HapticTheme.CLASSIC.supportsCustomDuration)
        assertFalse(HapticTheme.MECHANICAL.supportsCustomDuration)

        assertEquals(ClassicHapticDuration.MEDIUM, ClassicHapticDuration.fromName(null))
        assertEquals(ClassicHapticDuration.MEDIUM, ClassicHapticDuration.fromName("NOPE"))
        assertEquals(ClassicHapticDuration.SHORT, ClassicHapticDuration.fromName("SHORT"))
        assertEquals(ClassicHapticDuration.LONG, ClassicHapticDuration.fromName("LONG"))
    }

    @Test
    fun clipboardTtlDaysDefaultsAndClampsWithinBounds() {
        assertEquals(7, ImePreferences.DEFAULT_CLIPBOARD_TTL_DAYS)
        assertEquals(ImePreferences.MIN_CLIPBOARD_TTL_DAYS, ImePreferences.clampClipboardTtlDays(0))
        assertEquals(ImePreferences.MIN_CLIPBOARD_TTL_DAYS, ImePreferences.clampClipboardTtlDays(-5))
        assertEquals(ImePreferences.MAX_CLIPBOARD_TTL_DAYS, ImePreferences.clampClipboardTtlDays(999))
        assertEquals(14, ImePreferences.clampClipboardTtlDays(14))
    }

    @Test
    fun themeAppearanceModeDefaultsAndParsesSafely() {
        assertEquals(ThemeAppearanceMode.FOLLOW_SYSTEM, ThemeAppearanceMode.DEFAULT)
        assertEquals(ThemeAppearanceMode.FOLLOW_SYSTEM, ImeSettings().themeAppearanceMode)
        assertEquals(
            listOf(ThemeAppearanceMode.FOLLOW_SYSTEM, ThemeAppearanceMode.FORCE_DARK),
            ThemeAppearanceMode.entries
        )

        assertEquals(ThemeAppearanceMode.FOLLOW_SYSTEM, ThemeAppearanceMode.fromName(null))
        assertEquals(ThemeAppearanceMode.FOLLOW_SYSTEM, ThemeAppearanceMode.fromName(""))
        assertEquals(ThemeAppearanceMode.FOLLOW_SYSTEM, ThemeAppearanceMode.fromName("FORCE_LIGHT"))
        assertEquals(ThemeAppearanceMode.FOLLOW_SYSTEM, ThemeAppearanceMode.fromName("UNKNOWN"))
        assertEquals(ThemeAppearanceMode.FOLLOW_SYSTEM, ThemeAppearanceMode.fromName("FOLLOW_SYSTEM"))
        assertEquals(ThemeAppearanceMode.FORCE_DARK, ThemeAppearanceMode.fromName("FORCE_DARK"))
    }
}
