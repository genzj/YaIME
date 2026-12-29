package info.genzj.yaime.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class ImeNavBarInsetsPolicyTest {

    @Test
    fun portraitThreeButtonNavKeepsBottomInset() {
        val result = ImeNavBarInsetsPolicy.maskByFitInsets(
            left = 0,
            right = 0,
            bottom = 126,
            fitsNavBar = true,
            fitLeft = true,
            fitRight = true,
            fitBottom = false
        )
        assertEquals(ImeNavBarInsetsPolicy.Padding(left = 0, right = 0, bottom = 126), result)
    }

    @Test
    fun landscapeFittedSideNavIsZeroedToPreventDoublePadding() {
        val rightNav = ImeNavBarInsetsPolicy.maskByFitInsets(
            left = 0,
            right = 126,
            bottom = 0,
            fitsNavBar = true,
            fitLeft = true,
            fitRight = true,
            fitBottom = false
        )
        assertEquals(ImeNavBarInsetsPolicy.Padding.ZERO, rightNav)

        val leftNav = ImeNavBarInsetsPolicy.maskByFitInsets(
            left = 126,
            right = 0,
            bottom = 0,
            fitsNavBar = true,
            fitLeft = true,
            fitRight = true,
            fitBottom = false
        )
        assertEquals(ImeNavBarInsetsPolicy.Padding.ZERO, leftNav)
    }

    @Test
    fun unfittedNavBarPreservesAllPositiveSides() {
        val result = ImeNavBarInsetsPolicy.maskByFitInsets(
            left = 42,
            right = -5,
            bottom = 126,
            fitsNavBar = false,
            fitLeft = true,
            fitRight = true,
            fitBottom = true
        )
        assertEquals(ImeNavBarInsetsPolicy.Padding(left = 42, right = 0, bottom = 126), result)
    }

    @Test
    fun transientZeroBeforeFirstLayoutPreservesWindowMetricsPadding() {
        val fallback = ImeNavBarInsetsPolicy.Padding(left = 0, right = 0, bottom = 126)
        val result = ImeNavBarInsetsPolicy.resolveAppliedPadding(
            dispatchedLeft = 0,
            dispatchedRight = 0,
            dispatchedBottom = 0,
            isLaidOut = false,
            fallbackMetricsPadding = fallback
        )
        assertEquals(fallback, result)
    }

    @Test
    fun zeroAfterLayoutIsRespected() {
        val result = ImeNavBarInsetsPolicy.resolveAppliedPadding(
            dispatchedLeft = 0,
            dispatchedRight = 0,
            dispatchedBottom = 0,
            isLaidOut = true,
            fallbackMetricsPadding = ImeNavBarInsetsPolicy.Padding(left = 0, right = 0, bottom = 126)
        )
        assertEquals(ImeNavBarInsetsPolicy.Padding.ZERO, result)
    }

    @Test
    fun zeroBeforeLayoutWithZeroFallbackIsRespectedForLandscape() {
        val result = ImeNavBarInsetsPolicy.resolveAppliedPadding(
            dispatchedLeft = 0,
            dispatchedRight = 0,
            dispatchedBottom = 0,
            isLaidOut = false,
            fallbackMetricsPadding = ImeNavBarInsetsPolicy.Padding.ZERO
        )
        assertEquals(ImeNavBarInsetsPolicy.Padding.ZERO, result)
    }

    @Test
    fun nonZeroDispatchedInsetsAlwaysWin() {
        val result = ImeNavBarInsetsPolicy.resolveAppliedPadding(
            dispatchedLeft = 0,
            dispatchedRight = 0,
            dispatchedBottom = 63,
            isLaidOut = false,
            fallbackMetricsPadding = ImeNavBarInsetsPolicy.Padding(left = 0, right = 0, bottom = 126)
        )
        assertEquals(ImeNavBarInsetsPolicy.Padding(left = 0, right = 0, bottom = 63), result)
    }
}
