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
    }

    @Test
    fun pairedQuoteLetterSpacingAdaptsToMeasuredInkGapAcrossFonts() {
        val textSize = 20f

        // Tight Latin-like font: open ends at 7px, close starts at 1px after 7.6px origin -> gap 1.6px (0.08em)
        val tightSpacing = KeyLabelTypography.computePairedQuoteLetterSpacingEm(
            label = "‘’",
            textSizePx = textSize,
            pairAdvancePx = 15.6f,
            openRightPx = 7.0f,
            closeAdvancePx = 8.0f,
            closeLeftPx = 1.0f
        )
        assertEquals(0.12f, tightSpacing, 0.001f)

        // Generous CJK-like font: fullwidth glyphs already leave 5px gap (0.25em >= 0.20em) -> 0f extra space
        val generousSpacing = KeyLabelTypography.computePairedQuoteLetterSpacingEm(
            label = "“”",
            textSizePx = textSize,
            pairAdvancePx = 40.0f,
            openRightPx = 17.5f,
            closeAdvancePx = 20.0f,
            closeLeftPx = 2.5f
        )
        assertEquals(0f, generousSpacing, 0.001f)

        // Overlapping / strongly kerned glyphs clamp at MAX_CURLY_QUOTE_EXTRA_SPACING_EM
        val overlappingSpacing = KeyLabelTypography.computePairedQuoteLetterSpacingEm(
            label = "“”",
            textSizePx = textSize,
            pairAdvancePx = 12.0f,
            openRightPx = 8.0f,
            closeAdvancePx = 7.0f,
            closeLeftPx = 0.0f
        )
        assertEquals(KeyLabelTypography.MAX_CURLY_QUOTE_EXTRA_SPACING_EM, overlappingSpacing, 0.001f)

        // Non-quote labels and invalid sizes always return 0f
        assertEquals(0f, KeyLabelTypography.computePairedQuoteLetterSpacingEm("+", textSize, 10f, 8f, 5f, 1f), 0.001f)
        assertEquals(0f, KeyLabelTypography.computePairedQuoteLetterSpacingEm("‘’", 0f, 15f, 7f, 8f, 1f), 0.001f)
    }

    @Test
    fun cjkOnlyClassificationAndNormalizedReferenceBaselinesStayStable() {
        assertTrue(KeyLabelTypography.isCjkOnlyText("符"))
        assertTrue(KeyLabelTypography.isCjkOnlyText("空格"))
        assertTrue(KeyLabelTypography.isCjkOnlyText("清空"))
        assertFalse(KeyLabelTypography.isCjkOnlyText("中/En"))
        assertFalse(KeyLabelTypography.isCjkOnlyText("HP"))
        assertFalse(KeyLabelTypography.isCjkOnlyText("Space"))
        assertFalse(KeyLabelTypography.isCjkOnlyText("123"))
        assertFalse(KeyLabelTypography.isCjkOnlyText("😀"))

        // Normalized ink midpoint math matches absolute pixel centering and keeps '_' lower
        val midYEm = -0.35f
        val textSize = 30f
        val targetY = 100f
        val normalBase = KeyLabelTypography.computeBaselineYFromNormalizedInkMid(targetY, midYEm, isUnderscore = false, textSizePx = textSize)
        assertEquals(110.5f, normalBase, 0.01f)
        val underscoreBase = KeyLabelTypography.computeBaselineYFromNormalizedInkMid(targetY, 0.05f, isUnderscore = true, textSizePx = textSize)
        assertTrue(
            "Underscore ink center must sit below mid-height symbol center",
            (underscoreBase + 0.05f * textSize) > (normalBase + midYEm * textSize) + 4f
        )

        // Reference baseline uses cached refMidYEm when present and ignores asymmetric ascent/descent
        val refBase = KeyLabelTypography.computeReferenceBaselineY(
            targetCenterY = 100f,
            refMidYEm = -0.36f,
            textSizePx = 40f,
            fontAscent = -60f, // exaggerated asymmetric OEM padding
            fontDescent = 10f
        )
        assertEquals(114.4f, refBase, 0.01f)

        // Fallback to font metrics when refMidYEm is unavailable
        val fallbackBase = KeyLabelTypography.computeReferenceBaselineY(
            targetCenterY = 100f,
            refMidYEm = null,
            textSizePx = 40f,
            fontAscent = -36f,
            fontDescent = 8f
        )
        assertEquals(114f, fallbackBase, 0.01f)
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
