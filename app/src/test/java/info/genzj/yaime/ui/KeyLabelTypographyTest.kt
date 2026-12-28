package info.genzj.yaime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyLabelTypographyTest {

    @Test
    fun opticalCenterXShiftsLeftBiasedFullwidthExclamationRightward() {
        // Simulates fullwidth "！" where ink sits on left [4..10] within advance width 26
        val targetX = 100f
        val advance = 26f
        val drawX = KeyLabelTypography.computeOpticalCenterX(
            targetCenterX = targetX,
            advanceWidth = advance,
            boundsLeft = 4f,
            boundsRight = 10f
        )
        // Origin for Align.CENTER is drawX - advance/2; ink center must land on targetX
        val resultingInkCenter = (drawX - advance * 0.5f) + (4f + 10f) * 0.5f
        assertEquals(targetX, resultingInkCenter, 0.01f)
        assertTrue("Expected rightward correction for left-biased glyph", drawX > targetX)
    }

    @Test
    fun opticalCenterXPreservesSymmetricGlyphAndHandlesEmptyBounds() {
        assertEquals(
            100f,
            KeyLabelTypography.computeOpticalCenterX(100f, advanceWidth = 20f, boundsLeft = 2f, boundsRight = 18f),
            0.01f
        )
        assertEquals(
            100f,
            KeyLabelTypography.computeOpticalCenterX(100f, advanceWidth = 20f, boundsLeft = 0f, boundsRight = 0f),
            0.01f
        )
        assertEquals(
            100f,
            KeyLabelTypography.computeOpticalCenterX(100f, advanceWidth = 0f, boundsLeft = 2f, boundsRight = 10f),
            0.01f
        )
    }

    @Test
    fun opticalBaselineYAlignsHighAndLowSymbolsWhileKeepingUnderscoreLowerThanEmDash() {
        val targetY = 120f
        val textSize = 28f

        // High glyph like '*' or '‘’' with bounds [-20..-10]
        val starBaseline = KeyLabelTypography.computeOpticalBaselineY(
            targetCenterY = targetY,
            boundsTop = -20f,
            boundsBottom = -10f,
            fontAscent = -24f,
            fontDescent = 6f,
            useInkVerticalCenter = true,
            isUnderscore = false,
            textSizePx = textSize
        )
        val starInkCenter = starBaseline + (-20f + -10f) * 0.5f
        assertEquals(targetY, starInkCenter, 0.01f)

        // Mid glyph like '——' with bounds [-12..-8]
        val emDashBaseline = KeyLabelTypography.computeOpticalBaselineY(
            targetCenterY = targetY,
            boundsTop = -12f,
            boundsBottom = -8f,
            fontAscent = -24f,
            fontDescent = 6f,
            useInkVerticalCenter = true,
            isUnderscore = false,
            textSizePx = textSize
        )
        val emDashInkCenter = emDashBaseline + (-12f + -8f) * 0.5f
        assertEquals(targetY, emDashInkCenter, 0.01f)

        // Underscore '_' with bounds [2..5] must sit visibly lower than '——'
        val underscoreBaseline = KeyLabelTypography.computeOpticalBaselineY(
            targetCenterY = targetY,
            boundsTop = 2f,
            boundsBottom = 5f,
            fontAscent = -24f,
            fontDescent = 6f,
            useInkVerticalCenter = true,
            isUnderscore = true,
            textSizePx = textSize
        )
        val underscoreInkCenter = underscoreBaseline + (2f + 5f) * 0.5f
        assertTrue(
            "Underscore ink center ($underscoreInkCenter) must be visibly lower than em-dash ($emDashInkCenter)",
            underscoreInkCenter > emDashInkCenter + 4f
        )
    }

    @Test
    fun verticalSlotsStayOrderedAndWithinMarginsAcrossAllKeyboardHeights() {
        val rowHeightsPx = listOf(104f, 126f, 162f, 240f) // ~180dp, 200dp, 268dp, 380dp
        for (rowH in rowHeightsPx) {
            val keyTop = 50f
            val keyH = rowH - 9f
            val slots = KeyLabelTypography.computeVerticalSlotCenters(
                rectTop = keyTop,
                rectHeight = keyH,
                rowHeightPx = rowH,
                hasFlickUp = true,
                hasSecondary = true,
                hasFlickDown = true
            )
            assertTrue(slots.topHintCenterY > keyTop + keyH * 0.10f)
            assertTrue(slots.topHintCenterY < slots.primaryCenterY)
            assertTrue(slots.primaryCenterY < slots.secondaryCenterY)
            assertTrue(slots.secondaryCenterY < slots.bottomHintCenterY)
            assertTrue(slots.bottomHintCenterY < keyTop + keyH * 0.90f)
        }
    }

    @Test
    fun glyphClassificationAndOpticalBoostMatchDesignRules() {
        assertTrue(KeyLabelTypography.isFullwidthPunctuation("！"))
        assertTrue(KeyLabelTypography.isFullwidthPunctuation("，"))
        assertTrue(KeyLabelTypography.isFullwidthPunctuation("。"))
        assertTrue(KeyLabelTypography.isFullwidthPunctuation("、"))
        assertTrue(KeyLabelTypography.isFullwidthPunctuation("……"))
        assertTrue(KeyLabelTypography.isFullwidthPunctuation("——"))
        assertFalse(KeyLabelTypography.isFullwidthPunctuation("T"))
        assertFalse(KeyLabelTypography.isFullwidthPunctuation("😀"))

        assertTrue(KeyLabelTypography.isEmojiText("📋"))
        assertTrue(KeyLabelTypography.isEmojiText("😀"))
        assertFalse(KeyLabelTypography.isEmojiText("！"))

        assertTrue(KeyLabelTypography.isTextualHint("清空"))
        assertTrue(KeyLabelTypography.isTextualHint("中/En"))
        assertFalse(KeyLabelTypography.isTextualHint("！"))
        assertFalse(KeyLabelTypography.isTextualHint("*"))

        assertTrue(KeyLabelTypography.hintOpticalScale("*") > 1.1f)
        assertTrue(KeyLabelTypography.hintOpticalScale("‘’") > 1.1f)
        assertTrue(KeyLabelTypography.hintOpticalScale("'") > 1.1f)
        assertTrue(KeyLabelTypography.hintOpticalScale("\"") > 1.1f)
        assertTrue(KeyLabelTypography.hintOpticalScale("_") > 1.05f)
        assertTrue(KeyLabelTypography.hintLetterSpacing("‘’") > 0f)
        assertTrue(KeyLabelTypography.hintLetterSpacing("“”") > 0f)
        assertEquals(0f, KeyLabelTypography.hintLetterSpacing("+"), 0.001f)
    }

    @Test
    fun compactFlickDownThresholdHidesOnMinHeightsAndShowsOnDefaultAndLandscapeDefault() {
        val density = 2.625f
        // Portrait min 180dp -> row 43dp -> key 39.5dp (hidden)
        assertFalse(KeyLabelTypography.shouldShowCompactFlickDown(39.5f * density, density))
        // Landscape min 150dp -> row 35.5dp -> key 32dp (hidden)
        assertFalse(KeyLabelTypography.shouldShowCompactFlickDown(32.0f * density, density))
        // Exactly at threshold -> shown
        assertTrue(
            KeyLabelTypography.shouldShowCompactFlickDown(
                KeyLabelTypography.MIN_COMPACT_FLICK_DOWN_KEY_HEIGHT_DP * density,
                density
            )
        )
        // Landscape default 196dp -> row 47dp -> key 43.5dp (shown)
        assertTrue(KeyLabelTypography.shouldShowCompactFlickDown(43.5f * density, density))
        // Portrait default 268dp -> row 65dp -> key 61.5dp (shown)
        assertTrue(KeyLabelTypography.shouldShowCompactFlickDown(61.5f * density, density))
        // Invalid density never crashes or enables rendering
        assertFalse(KeyLabelTypography.shouldShowCompactFlickDown(61.5f * density, 0f))
    }

    @Test
    fun compactStaggeredHintSlotsPlaceHintsDiagonallyAndClampWideLandscapeInset() {
        val density = 2.625f

        // Portrait key (36.8dp x 61.5dp)
        val pLeft = 10f
        val pTop = 20f
        val pW = 36.8f * density
        val pH = 61.5f * density
        val pSlots = KeyLabelTypography.computeCompactStaggeredHintSlots(pLeft, pTop, pW, pH, density)
        val pCx = pLeft + pW * 0.5f
        val pCy = pTop + pH * 0.5f
        assertTrue("topCenterX must sit left of center", pSlots.topCenterX < pCx)
        assertTrue("topCenterY must sit above center", pSlots.topCenterY < pCy)
        assertTrue("bottomCenterX must sit right of center", pSlots.bottomCenterX > pCx)
        assertTrue("bottomCenterY must sit below center", pSlots.bottomCenterY > pCy)
        assertEquals(pSlots.topCenterX - pLeft, (pLeft + pW) - pSlots.bottomCenterX, 0.01f)
        assertEquals(pSlots.topCenterY - pTop, (pTop + pH) - pSlots.bottomCenterY, 0.01f)
        assertTrue("maxHintWidth must fit within left/right half", pSlots.maxHintWidth <= pW * 0.5f)
        assertTrue("maxHintWidth must stay comfortable for symbols", pSlots.maxHintWidth >= 14f * density)

        // Wide landscape key (76dp x 43.5dp): horizontal corner inset clamps in dp
        val lW = 76f * density
        val lH = 43.5f * density
        val lSlots = KeyLabelTypography.computeCompactStaggeredHintSlots(0f, 0f, lW, lH, density)
        assertEquals(11.5f * density, lSlots.topCenterX, 0.01f)
        assertEquals(lW - 11.5f * density, lSlots.bottomCenterX, 0.01f)
    }
}
