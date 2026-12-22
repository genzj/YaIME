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
        assertTrue(KeyLabelTypography.hintOpticalScale("_") > 1.05f)
        assertTrue(KeyLabelTypography.hintLetterSpacing("‘’") > 0f)
        assertTrue(KeyLabelTypography.hintLetterSpacing("“”") > 0f)
        assertEquals(0f, KeyLabelTypography.hintLetterSpacing("+"), 0.001f)
    }
}
