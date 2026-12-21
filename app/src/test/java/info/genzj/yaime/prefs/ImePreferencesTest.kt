package info.genzj.yaime.prefs

import org.junit.Assert.assertEquals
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
}
