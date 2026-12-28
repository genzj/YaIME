package info.genzj.yaime.keyboard.gesture

import info.genzj.yaime.keyboard.layouts.Luanxu17Layouts
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeySpec
import info.genzj.yaime.keyboard.model.PopupOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyGestureDetectorTest {

    private class FakeCallbacks : GestureCallbacks {
        val actions = mutableListOf<KeyAction>()
        var lastVisual = ActiveKeyVisualState()
        var tapHaptics = 0
        var flickHaptics = 0
        var longPressHaptics = 0
        var popupStepHaptics = 0
        var scheduledLongPressToken: Int? = null
        var scheduledRepeatToken: Int? = null

        override fun onKeyAction(action: KeyAction) { actions.add(action) }
        override fun onVisualStateChanged(state: ActiveKeyVisualState) { lastVisual = state }
        override fun onHapticTap(isModifier: Boolean) { tapHaptics++ }
        override fun onHapticFlick() { flickHaptics++ }
        override fun onHapticLongPressOpen() { longPressHaptics++ }
        override fun onHapticPopupStep() { popupStepHaptics++ }
        override fun scheduleLongPress(delayMs: Long, token: Int) { scheduledLongPressToken = token }
        override fun cancelLongPress() { scheduledLongPressToken = null }
        override fun scheduleRepeat(delayMs: Long, token: Int) { scheduledRepeatToken = token }
        override fun cancelRepeat() { scheduledRepeatToken = null }
    }

    private val sampleKey = KeySpec(
        id = "hp",
        primaryLabel = "HP",
        secondaryLabel = "a ia ua",
        flickUpLabel = "1",
        flickUpAction = KeyAction.CommitText("1"),
        flickDownLabel = "+",
        flickDownAction = KeyAction.CommitText("+"),
        longPressOptions = listOf(
            PopupOption("h", KeyAction.CommitText("h")),
            PopupOption("p", KeyAction.CommitText("p")),
            PopupOption("1", KeyAction.CommitText("1")),
            PopupOption("+", KeyAction.CommitText("+"))
        ),
        primaryAction = KeyAction.RimeKey('h'.code, 'h'),
        left = 0f, top = 0f, right = 0.2f, bottom = 0.25f
    )

    private val secondKey = KeySpec(
        id = "l",
        primaryLabel = "L",
        primaryAction = KeyAction.RimeKey('l'.code, 'l'),
        left = 0f, top = 0.25f, right = 0.2f, bottom = 0.5f
    )

    private val backspaceKey = KeySpec(
        id = "bs",
        primaryLabel = "⌫",
        flickUpLabel = "清空",
        flickUpAction = KeyAction.ClearComposition,
        primaryAction = KeyAction.Backspace,
        repeatable = true,
        left = 0.8f, top = 0.5f, right = 1f, bottom = 0.75f
    )

    @Test
    fun tapCommitsPrimaryAction() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })

        det.onPointerDown(0, 100f, 100f, sampleKey)
        det.onPointerUp(0, 105f, 102f)

        assertEquals(listOf(sampleKey.primaryAction), cb.actions)
        assertEquals(1, cb.tapHaptics)
        assertEquals(0, cb.flickHaptics)
    }

    @Test
    fun flickUpCommitsFlickUpAction() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })

        det.onPointerDown(0, 100f, 100f, sampleKey)
        det.onPointerMove(0, 102f, 50f)
        assertEquals(FlickDirection.UP, cb.lastVisual.flickDirection)
        det.onPointerUp(0, 102f, 50f)

        assertEquals(listOf(KeyAction.CommitText("1")), cb.actions)
        assertEquals(1, cb.flickHaptics)
    }

    @Test
    fun flickDownCommitsFlickDownAction() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })

        det.onPointerDown(0, 100f, 100f, sampleKey)
        det.onPointerMove(0, 100f, 155f)
        assertEquals(FlickDirection.DOWN, cb.lastVisual.flickDirection)
        det.onPointerUp(0, 100f, 155f)

        assertEquals(listOf(KeyAction.CommitText("+")), cb.actions)
        assertEquals(1, cb.flickHaptics)
    }

    @Test
    fun longPressPopupSlideAndReleaseCommitsSelectedOption() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(
            callbacks = cb,
            flickThresholdPxProvider = { 40f },
            popupCellWidthPxProvider = { 50f },
            popupBoundsProvider = { _, _ -> 80f to 50f }
        )

        det.onPointerDown(0, 100f, 100f, sampleKey)
        val token = cb.scheduledLongPressToken!!
        det.onLongPressTimeout(token)
        assertEquals(1, cb.longPressHaptics)
        assertEquals(0, cb.lastVisual.popupSelectedIndex)

        // Slide right into cell index 2 ("1"): left=80, cellW=50 -> [180..230)
        det.onPointerMove(0, 200f, 95f)
        assertEquals(2, cb.lastVisual.popupSelectedIndex)
        assertEquals(1, cb.popupStepHaptics)

        det.onPointerUp(0, 200f, 95f)
        assertEquals(listOf(KeyAction.CommitText("1")), cb.actions)
    }

    @Test
    fun longPressDragFarDownCancelsCommit() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })

        det.onPointerDown(0, 100f, 100f, sampleKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        det.onPointerMove(0, 100f, 300f)
        assertEquals(-1, cb.lastVisual.popupSelectedIndex)
        det.onPointerUp(0, 100f, 300f)

        assertTrue(cb.actions.isEmpty())
    }

    @Test
    fun multiTouchRolloverCommitsFirstKeyImmediately() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })

        det.onPointerDown(0, 50f, 50f, sampleKey)
        det.onPointerDown(1, 50f, 150f, secondKey)
        assertEquals(listOf(sampleKey.primaryAction), cb.actions)

        det.onPointerUp(1, 50f, 150f)
        assertEquals(listOf(sampleKey.primaryAction, secondKey.primaryAction), cb.actions)
    }

    @Test
    fun backspaceHoldRepeatsAndDoesNotDoubleDeleteOnRelease() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })

        det.onPointerDown(0, 200f, 200f, backspaceKey)
        val token = cb.scheduledRepeatToken!!
        det.onRepeatTimeout(token)
        det.onRepeatTimeout(token)
        det.onPointerUp(0, 200f, 200f)

        assertEquals(listOf(KeyAction.Backspace, KeyAction.Backspace), cb.actions)
    }

    @Test
    fun spaceKeyHoldRepeatsWithModifierHapticsAndSurvivesHorizontalDrift() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })
        val spaceKey = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
            .keys.first { it.id == "lx_space" }

        // Short tap -> single Space
        det.onPointerDown(0, 200f, 300f, spaceKey)
        det.onPointerUp(0, 200f, 300f)
        assertEquals(listOf(KeyAction.Space), cb.actions)
        assertEquals(1, cb.tapHaptics)

        // Hold with minor horizontal drift -> repeats Space without trailing extra Space on lift
        cb.actions.clear()
        det.onPointerDown(0, 200f, 300f, spaceKey)
        val token = cb.scheduledRepeatToken!!
        det.onPointerMove(0, 260f, 305f)
        det.onRepeatTimeout(token)
        det.onRepeatTimeout(token)
        det.onRepeatTimeout(token)
        det.onPointerUp(0, 260f, 305f)

        assertEquals(listOf(KeyAction.Space, KeyAction.Space, KeyAction.Space), cb.actions)
        assertEquals(0, cb.longPressHaptics)
        assertEquals(5, cb.tapHaptics) // 1 initial tap + 1 hold down + 3 repeat ticks
    }

    @Test
    fun directLongPressActionFiresOnTimeoutAndSuppressesTapOnRelease() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })
        val spaceKey = KeySpec(
            id = "space",
            primaryLabel = "空格",
            longPressAction = KeyAction.ToggleLanguage,
            primaryAction = KeyAction.Space,
            left = 0.3f, top = 0.75f, right = 0.7f, bottom = 1f
        )

        // Short tap -> Space
        det.onPointerDown(0, 200f, 300f, spaceKey)
        det.onPointerUp(0, 200f, 300f)
        assertEquals(listOf(KeyAction.Space), cb.actions)

        // Long press -> ToggleLanguage only (no Space on release)
        cb.actions.clear()
        det.onPointerDown(0, 200f, 300f, spaceKey)
        val token = cb.scheduledLongPressToken!!
        det.onLongPressTimeout(token)
        det.onPointerUp(0, 200f, 300f)
        assertEquals(listOf(KeyAction.ToggleLanguage), cb.actions)
        assertEquals(1, cb.longPressHaptics)
    }

    @Test
    fun sharedSymbolKeyOpensSymbolsOnTapAndEmojiOnFlickUpDownOrLongPress() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(cb, { 40f }, { 50f })
        val symKey = KeySpec(
            id = "lx_sym",
            primaryLabel = "符",
            flickUpLabel = "😀",
            flickUpAction = KeyAction.OpenEmoji,
            flickDownAction = KeyAction.OpenEmoji,
            longPressAction = KeyAction.OpenEmoji,
            primaryAction = KeyAction.OpenSymbols,
            left = 0.14f, top = 0.75f, right = 0.26f, bottom = 1f
        )

        // Tap -> OpenSymbols
        det.onPointerDown(0, 200f, 300f, symKey)
        det.onPointerUp(0, 202f, 298f)
        assertEquals(listOf(KeyAction.OpenSymbols), cb.actions)

        // Flick up -> OpenEmoji
        cb.actions.clear()
        det.onPointerDown(0, 200f, 300f, symKey)
        det.onPointerMove(0, 200f, 240f)
        assertEquals(FlickDirection.UP, cb.lastVisual.flickDirection)
        det.onPointerUp(0, 200f, 240f)
        assertEquals(listOf(KeyAction.OpenEmoji), cb.actions)

        // Flick down -> OpenEmoji
        cb.actions.clear()
        det.onPointerDown(0, 200f, 300f, symKey)
        det.onPointerMove(0, 200f, 360f)
        assertEquals(FlickDirection.DOWN, cb.lastVisual.flickDirection)
        det.onPointerUp(0, 200f, 360f)
        assertEquals(listOf(KeyAction.OpenEmoji), cb.actions)

        // Long press -> OpenEmoji only (no OpenSymbols on release)
        cb.actions.clear()
        det.onPointerDown(0, 200f, 300f, symKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        det.onPointerUp(0, 200f, 300f)
        assertEquals(listOf(KeyAction.OpenEmoji), cb.actions)
    }

    @Test
    fun languageKeySupportsTapFlickUpSettingsAndLongPressPopupMenu() {
        val cb = FakeCallbacks()
        val det = KeyGestureDetector(
            callbacks = cb,
            flickThresholdPxProvider = { 40f },
            popupCellWidthPxProvider = { 96f },
            popupBoundsProvider = { _, _ -> 200f to 96f }
        )
        val langKey = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true).keys.first { it.id == "lx_lang" }

        // Tap -> ToggleLanguage
        det.onPointerDown(0, 320f, 300f, langKey)
        det.onPointerUp(0, 322f, 298f)
        assertEquals(listOf(KeyAction.ToggleLanguage), cb.actions)

        // Flick up -> OpenSettings
        cb.actions.clear()
        det.onPointerDown(0, 320f, 300f, langKey)
        det.onPointerMove(0, 320f, 240f)
        assertEquals(FlickDirection.UP, cb.lastVisual.flickDirection)
        det.onPointerUp(0, 320f, 240f)
        assertEquals(listOf(KeyAction.OpenSettings), cb.actions)

        // Long press + release on right cell (index 1, [296..392)) -> ToggleHeightResize
        cb.actions.clear()
        det.onPointerDown(0, 320f, 300f, langKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        assertEquals(1, cb.lastVisual.popupSelectedIndex)
        det.onPointerUp(0, 320f, 300f)
        assertEquals(listOf(KeyAction.ToggleHeightResize), cb.actions)

        // Long press + slide left to cell 0 ([200..296)) -> OpenSettings
        cb.actions.clear()
        det.onPointerDown(0, 320f, 300f, langKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        det.onPointerMove(0, 240f, 295f)
        assertEquals(0, cb.lastVisual.popupSelectedIndex)
        det.onPointerUp(0, 240f, 295f)
        assertEquals(listOf(KeyAction.OpenSettings), cb.actions)

        // Long press + drag far down -> cancels without action
        cb.actions.clear()
        det.onPointerDown(0, 320f, 300f, langKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        det.onPointerMove(0, 320f, 600f)
        assertEquals(-1, cb.lastVisual.popupSelectedIndex)
        det.onPointerUp(0, 320f, 600f)
        assertTrue(cb.actions.isEmpty())
    }

    @Test
    fun cross2dPopupDefaultsToUpSymbolAndSupportsFourWaySlideAndFarCancel() {
        val cb = FakeCallbacks()
        val wzKey = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true).keys.first { it.id == "lx_wz" }
        val metrics = CrossPopupMetrics.fromDensity(1f)
        val anchor = PopupRect(206f, 68f, 272f, 128f)
        val usable = PopupRect(0f, -58f, 412f, 256f)
        val solvedGeom = CrossPopupLayoutSolver.solve(wzKey.crossPopup!!, anchor, usable, metrics)

        val det = KeyGestureDetector(
            callbacks = cb,
            flickThresholdPxProvider = { 40f },
            popupCellWidthPxProvider = { 44f },
            crossPopupGeometryProvider = { solvedGeom }
        )

        // 1. Long-press & release without sliding -> commits UP symbol ("9") by default
        det.onPointerDown(0, anchor.centerX, anchor.centerY, wzKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        assertEquals(solvedGeom.defaultSelectedIndex, cb.lastVisual.popupSelectedIndex)
        assertEquals(solvedGeom, cb.lastVisual.popupCrossGeometry)
        assertTrue(cb.lastVisual.isFloatingPopupActive)
        assertEquals("9", cb.lastVisual.crossPreviewLabel)
        assertEquals(null, cb.lastVisual.crossPreviewBadge)
        det.onPointerUp(0, anchor.centerX, anchor.centerY)
        assertEquals(listOf(KeyAction.CommitText("9")), cb.actions)

        // 2. Long-press -> slide DOWN -> commits "=" (ASCII symbol carries "EN" badge in Chinese mode)
        cb.actions.clear()
        val downCell = solvedGeom.cells.first { it.arm == CrossArmDirection.DOWN }
        det.onPointerDown(0, anchor.centerX, anchor.centerY, wzKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        det.onPointerMove(0, downCell.rect.centerX, downCell.rect.centerY)
        assertEquals(downCell.index, cb.lastVisual.popupSelectedIndex)
        assertEquals("=", cb.lastVisual.crossPreviewLabel)
        assertEquals("EN", cb.lastVisual.crossPreviewBadge)
        det.onPointerUp(0, downCell.rect.centerX, downCell.rect.centerY)
        assertEquals(listOf(KeyAction.CommitText("=")), cb.actions)

        // 3. Long-press -> slide RIGHT bottom row -> commits uppercase "E" (letters have no EN badge)
        cb.actions.clear()
        val eUpper = solvedGeom.cells.first { it.option.label == "E" }
        det.onPointerDown(0, anchor.centerX, anchor.centerY, wzKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        det.onPointerMove(0, eUpper.rect.centerX, eUpper.rect.centerY)
        assertEquals(eUpper.index, cb.lastVisual.popupSelectedIndex)
        assertEquals("E", cb.lastVisual.crossPreviewLabel)
        assertEquals(null, cb.lastVisual.crossPreviewBadge)
        det.onPointerUp(0, eUpper.rect.centerX, eUpper.rect.centerY)
        assertEquals(listOf(KeyAction.CommitText("E")), cb.actions)

        // 4. Long-press -> drag far outside popup -> cancels without committing
        cb.actions.clear()
        val farY = solvedGeom.outerBounds.bottom + metrics.cancelDistancePx + 30f
        det.onPointerDown(0, anchor.centerX, anchor.centerY, wzKey)
        det.onLongPressTimeout(cb.scheduledLongPressToken!!)
        det.onPointerMove(0, anchor.centerX, farY)
        assertEquals(-1, cb.lastVisual.popupSelectedIndex)
        assertEquals(null, cb.lastVisual.crossPreviewLabel)
        det.onPointerUp(0, anchor.centerX, farY)
        assertTrue(cb.actions.isEmpty())
    }
}
