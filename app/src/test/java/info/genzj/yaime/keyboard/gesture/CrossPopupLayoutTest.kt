package info.genzj.yaime.keyboard.gesture

import info.genzj.yaime.keyboard.layouts.EnglishLayouts
import info.genzj.yaime.keyboard.layouts.Luanxu17Layouts
import info.genzj.yaime.keyboard.layouts.Numpad9Layout
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeySpec
import info.genzj.yaime.keyboard.model.KeyboardLayout
import info.genzj.yaime.keyboard.model.PopupLayoutMode
import info.genzj.yaime.keyboard.model.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CrossPopupLayoutTest {

    // Typical portrait phone keyboard: 412dp wide x 256dp tall + 58dp candidate bar above, density=1f
    private val kbWidth = 412f
    private val kbHeight = 256f
    private val barHeight = 58f
    private val metrics = CrossPopupMetrics.fromDensity(1f)
    private val usableBounds = PopupRect(0f, -barHeight, kbWidth, kbHeight)

    private fun keyAnchor(key: KeySpec): PopupRect {
        val edgePad = 4f
        val gap = 3.5f
        val availW = kbWidth - edgePad * 2f
        val availH = kbHeight - edgePad * 2f
        return PopupRect(
            left = edgePad + key.left * availW + gap * 0.5f,
            top = edgePad + key.top * availH + gap * 0.5f,
            right = edgePad + key.right * availW - gap * 0.5f,
            bottom = edgePad + key.bottom * availH - gap * 0.5f
        )
    }

    private fun solveKey(key: KeySpec): CrossPopupGeometry {
        val spec = key.crossPopup ?: error("Key ${key.id} missing crossPopup")
        return CrossPopupLayoutSolver.solve(spec, keyAnchor(key), usableBounds, metrics)
    }

    private fun rectsOverlap(a: PopupRect, b: PopupRect): Boolean {
        val eps = 0.5f
        return a.left < b.right - eps &&
            a.right > b.left + eps &&
            a.top < b.bottom - eps &&
            a.bottom > b.top + eps
    }

    @Test
    fun allCrossKeysAcrossAllLayoutsFitWithinBoundsWithZeroOverlap() {
        val layouts: List<KeyboardLayout> = listOf(
            Luanxu17Layouts.buildUniform6Col(showFinalsHint = true),
            Luanxu17Layouts.buildSplit3x3(showFinalsHint = true),
            EnglishLayouts.buildQwerty26(ShiftState.LOWER),
            EnglishLayouts.buildQwerty26(ShiftState.CAPS_LOCK),
            EnglishLayouts.buildT9(ShiftState.LOWER),
            Numpad9Layout.build()
        )

        for (layout in layouts) {
            val crossKeys = layout.keys.filter { it.popupLayoutMode == PopupLayoutMode.CROSS_2D && it.crossPopup != null }
            assertTrue("Layout ${layout.id} should have cross keys", crossKeys.isNotEmpty())
            for (key in crossKeys) {
                val geom = solveKey(key)
                assertTrue("Key ${key.id} must produce cells", geom.cells.isNotEmpty())
                assertTrue("Key ${key.id} must have valid defaultSelectedIndex", geom.defaultSelectedIndex in geom.cells.indices)

                // Every panel and cell stays within usableBounds (including candidate bar headroom above Row 1)
                for (panel in geom.panels) {
                    assertTrue("${layout.id}/${key.id} panel left ${panel.bounds.left} < 0", panel.bounds.left >= usableBounds.left - 0.5f)
                    assertTrue("${layout.id}/${key.id} panel right ${panel.bounds.right} > $kbWidth", panel.bounds.right <= usableBounds.right + 0.5f)
                    assertTrue("${layout.id}/${key.id} panel top ${panel.bounds.top} < ${usableBounds.top}", panel.bounds.top >= usableBounds.top - 0.5f)
                    assertTrue("${layout.id}/${key.id} panel bottom ${panel.bounds.bottom} > $kbHeight", panel.bounds.bottom <= usableBounds.bottom + 0.5f)
                }

                // No two arm panels overlap each other
                for (i in geom.panels.indices) {
                    for (j in i + 1 until geom.panels.size) {
                        assertFalse(
                            "${layout.id}/${key.id} panels ${geom.panels[i].arm} and ${geom.panels[j].arm} overlap",
                            rectsOverlap(geom.panels[i].bounds, geom.panels[j].bounds)
                        )
                    }
                }

                // No two cells overlap each other
                for (i in geom.cells.indices) {
                    for (j in i + 1 until geom.cells.size) {
                        assertFalse(
                            "${layout.id}/${key.id} cells ${geom.cells[i].option.label} and ${geom.cells[j].option.label} overlap",
                            rectsOverlap(geom.cells[i].rect, geom.cells[j].rect)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun defaultSelectionTargetsTopSymbolAndCenterReleaseCommitsIt() {
        val layout = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
        val wzKey = layout.keys.first { it.id == "lx_wz" }
        val geom = solveKey(wzKey)

        val defaultCell = geom.cells[geom.defaultSelectedIndex]
        assertEquals(CrossArmDirection.UP, defaultCell.arm)
        assertEquals("9", defaultCell.option.label)

        // Finger resting at center of pressed key selects the default (UP) cell
        assertEquals(geom.defaultSelectedIndex, geom.hitTest(geom.anchorRect.centerX, geom.anchorRect.centerY))
    }

    @Test
    fun leftEdgeLuanxuKeysFlipAllLettersToRightInAlignedTwoRowGrid() {
        val layout = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)

        // HP (Row 0, Col 0): all 6 letters h/H, p/P, a/A move to RIGHT in 2x3 aligned pairs
        val hpGeom = solveKey(layout.keys.first { it.id == "lx_hp" })
        assertTrue("HP must have no LEFT cells on left edge", hpGeom.cells.none { it.arm == CrossArmDirection.LEFT })
        val hpRight = hpGeom.cells.filter { it.arm == CrossArmDirection.RIGHT }
        assertEquals(6, hpRight.size)
        for ((lower, upper) in listOf("h" to "H", "p" to "P", "a" to "A")) {
            val lCell = hpRight.first { it.option.label == lower }
            val uCell = hpRight.first { it.option.label == upper }
            assertEquals("HP $lower and $upper must share column centerX", lCell.rect.centerX, uCell.rect.centerX, 0.5f)
            assertTrue("HP $lower must sit above $upper", lCell.rect.centerY < uCell.rect.centerY)
        }

        // L (Row 1, Col 0): all side options flip to RIGHT
        val lGeom = solveKey(layout.keys.first { it.id == "lx_l" })
        assertTrue("L must have no LEFT cells on left edge", lGeom.cells.none { it.arm == CrossArmDirection.LEFT })
        val lRightLabels = lGeom.cells.filter { it.arm == CrossArmDirection.RIGHT }.map { it.option.label }.toSet()
        assertTrue(lRightLabels.containsAll(setOf("l", "L", "·")))
    }

    @Test
    fun rightEdgeLuanxuKeysFlipAllLettersToLeftInAlignedCasePairs() {
        val layout = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
        val msGeom = solveKey(layout.keys.first { it.id == "lx_ms" })

        assertTrue("MS must have no RIGHT cells on right edge", msGeom.cells.none { it.arm == CrossArmDirection.RIGHT })
        val msLeft = msGeom.cells.filter { it.arm == CrossArmDirection.LEFT }
        assertEquals(4, msLeft.size)
        for ((lower, upper) in listOf("m" to "M", "s" to "S")) {
            val lCell = msLeft.first { it.option.label == lower }
            val uCell = msLeft.first { it.option.label == upper }
            assertEquals("MS $lower and $upper must share column centerX", lCell.rect.centerX, uCell.rect.centerX, 0.5f)
        }
    }

    @Test
    fun luanxuSameLetterUpperAndLowerStayOnSameSideForEveryKey() {
        val layout = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
        val letterKeys = layout.keys.filter { it.primaryAction is KeyAction.RimeKey }
        for (key in letterKeys) {
            val geom = solveKey(key)
            val byLetter = geom.cells
                .filter { it.option.label.length == 1 && it.option.label[0].isLetter() }
                .groupBy { it.option.label[0].lowercaseChar() }
            for ((ch, pairCells) in byLetter) {
                assertEquals("${key.id} letter '$ch' must have both lower and upper", 2, pairCells.size)
                assertEquals(
                    "${key.id} letter '$ch' lower & upper must stay on the same side",
                    pairCells[0].arm,
                    pairCells[1].arm
                )
            }
        }
    }

    @Test
    fun englishEdgeKeysQAPAndLFlipBlockedSideToOpposite() {
        val enLower = EnglishLayouts.buildQwerty26(ShiftState.LOWER)

        // Left edge 'q' and near-left 'a' -> everything moves to RIGHT
        for (id in listOf("en26_q", "en26_a")) {
            val geom = solveKey(enLower.keys.first { it.id == id })
            assertTrue("$id must have no LEFT cells", geom.cells.none { it.arm == CrossArmDirection.LEFT })
            assertTrue("$id must have RIGHT cells", geom.cells.any { it.arm == CrossArmDirection.RIGHT })
        }

        // Right edge 'p' and near-right 'l' -> everything moves to LEFT
        for (id in listOf("en26_p", "en26_l")) {
            val geom = solveKey(enLower.keys.first { it.id == id })
            assertTrue("$id must have no RIGHT cells", geom.cells.none { it.arm == CrossArmDirection.RIGHT })
            assertTrue("$id must have LEFT cells", geom.cells.any { it.arm == CrossArmDirection.LEFT })
        }
    }

    @Test
    fun row4KeysFlipDownSymbolIntoUpArmWhileKeepingPrimaryUpAsDefault() {
        val layout = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
        val commaGeom = solveKey(layout.keys.first { it.id == "lx_comma" })

        assertTrue("Row 4 comma must have no DOWN cells", commaGeom.cells.none { it.arm == CrossArmDirection.DOWN })
        val upCells = commaGeom.cells.filter { it.arm == CrossArmDirection.UP }
        assertEquals(listOf("。", "、"), upCells.map { it.option.label })
        assertEquals("。", commaGeom.cells[commaGeom.defaultSelectedIndex].option.label)
        assertTrue("Primary UP cell '。' sits closer to key than flipped '、'", upCells[0].rect.centerY > upCells[1].rect.centerY)
    }

    @Test
    fun hitTestHandlesDirectCellsOvershootAndFarDragCancel() {
        val layout = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
        val wzGeom = solveKey(layout.keys.first { it.id == "lx_wz" })

        val upCell = wzGeom.cells.first { it.arm == CrossArmDirection.UP }
        val downCell = wzGeom.cells.first { it.arm == CrossArmDirection.DOWN }
        val leftCell = wzGeom.cells.first { it.arm == CrossArmDirection.LEFT && it.option.label == "w" }
        val rightCell = wzGeom.cells.first { it.arm == CrossArmDirection.RIGHT && it.option.label == "E" }

        assertEquals(upCell.index, wzGeom.hitTest(upCell.rect.centerX, upCell.rect.centerY))
        assertEquals(downCell.index, wzGeom.hitTest(downCell.rect.centerX, downCell.rect.centerY))
        assertEquals(leftCell.index, wzGeom.hitTest(leftCell.rect.centerX, leftCell.rect.centerY))
        assertEquals(rightCell.index, wzGeom.hitTest(rightCell.rect.centerX, rightCell.rect.centerY))

        // Slight overshoot below DOWN still snaps to DOWN
        assertEquals(downCell.index, wzGeom.hitTest(downCell.rect.centerX, downCell.rect.bottom + 20f))

        // Dragging far outside popup bounds cancels (-1)
        val farY = wzGeom.outerBounds.bottom + metrics.cancelDistancePx + 20f
        assertEquals(-1, wzGeom.hitTest(wzGeom.anchorRect.centerX, farY))
        val farX = wzGeom.outerBounds.left - metrics.cancelDistancePx - 20f
        assertEquals(-1, wzGeom.hitTest(farX, wzGeom.anchorRect.centerY))

        // Sanity check vertical alignment distance on multi-row right wing
        val eLower = wzGeom.cells.first { it.option.label == "e" }
        assertNotNull(eLower)
        assertTrue(abs(eLower.rect.centerX - rightCell.rect.centerX) < 1f)
    }
}
