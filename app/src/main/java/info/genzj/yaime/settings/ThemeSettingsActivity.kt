package info.genzj.yaime.settings

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import info.genzj.yaime.haptics.HapticController
import info.genzj.yaime.haptics.HapticEvent
import info.genzj.yaime.keyboard.gesture.ActiveKeyVisualState
import info.genzj.yaime.keyboard.gesture.FlickDirection
import info.genzj.yaime.keyboard.layouts.EnglishLayouts
import info.genzj.yaime.keyboard.layouts.Luanxu17Layouts
import info.genzj.yaime.keyboard.layouts.Pinyin26Layout
import info.genzj.yaime.keyboard.model.ChineseLayoutMode
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.keyboard.model.PopupOption
import info.genzj.yaime.keyboard.model.ShiftState
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.rime.IndexedCandidate
import info.genzj.yaime.rime.PinyinCandidateFilter
import info.genzj.yaime.rime.PinyinSelectorState
import info.genzj.yaime.rime.RimeCandidate
import info.genzj.yaime.rime.RimeSchema
import info.genzj.yaime.rime.RimeUiState
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeAppearanceMode
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemeColorUtils
import info.genzj.yaime.theme.ThemePalette
import info.genzj.yaime.theme.ThemeSpec
import info.genzj.yaime.ui.CandidateBarView
import info.genzj.yaime.ui.EmojiSearchBarView
import info.genzj.yaime.ui.HeightResizeBarView
import info.genzj.yaime.ui.KeyPopupOverlayView
import info.genzj.yaime.ui.KeyboardView
import info.genzj.yaime.ui.SymbolPanelView

/**
 * Second-level Theme Selection & Rich Live Preview screen.
 *
 * Lets the user browse every registered [ThemeSpec], toggle between Light and Dark OS theme
 * previews regardless of the current system setting, inspect all major IME UI elements across
 * three preview scenes, and see both the IME and Settings UI update immediately.
 */
class ThemeSettingsActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var hapticController: HapticController

    private var selectedThemeId: String = ThemeCatalog.DEFAULT_THEME_ID
    private var selectedAppearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.DEFAULT
    private var previewDarkMode: Boolean = false
    private var isSyncingPreviewModeToggle: Boolean = false
    private var activeScene: Int = SCENE_COMPOSING

    private lateinit var rootView: LinearLayout
    private lateinit var toolbarContainer: LinearLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var toolbarDivider: View
    private lateinit var previewPanel: LinearLayout
    private lateinit var previewPanelDivider: View
    private lateinit var appearanceModeLabel: TextView
    private lateinit var appearanceModeGroup: MaterialButtonToggleGroup
    private lateinit var btnAppearanceFollowSystem: MaterialButton
    private lateinit var btnAppearanceForceDark: MaterialButton
    private lateinit var modeToggleGroup: MaterialButtonToggleGroup
    private lateinit var btnPreviewLight: MaterialButton
    private lateinit var btnPreviewDark: MaterialButton
    private lateinit var sceneToggleGroup: MaterialButtonToggleGroup
    private lateinit var btnSceneComposing: MaterialButton
    private lateinit var btnSceneSymbols: MaterialButton
    private lateinit var btnSceneFeedback: MaterialButton
    private lateinit var previewCaptionText: TextView
    private lateinit var previewFrameCard: MaterialCardView

    // Scene 0: Composing CandidateBar + Luanxu17 KeyboardView + KeyPopupOverlayView
    private lateinit var sceneComposingRoot: FrameLayout
    private lateinit var previewComposingBar: CandidateBarView
    private lateinit var previewLuanxuKeyboard: KeyboardView
    private lateinit var previewPopupOverlay: KeyPopupOverlayView

    // Scene 1: Idle Toolbar + EmojiSearchBarView + SymbolPanelView
    private lateinit var sceneSymbolsRoot: LinearLayout
    private lateinit var previewIdleBar: CandidateBarView
    private lateinit var previewEmojiSearchBar: EmojiSearchBarView
    private lateinit var previewSymbolPanel: SymbolPanelView

    // Scene 2: Delete Drop-Zone & Toasts + HeightResizeBarView + English 26-key (CapsLock LED)
    private lateinit var sceneFeedbackRoot: LinearLayout
    private lateinit var previewDeleteFeedbackView: DeleteFeedbackPreviewView
    private lateinit var previewHeightResizeBar: HeightResizeBarView
    private lateinit var previewEnglishKeyboard: KeyboardView

    private lateinit var listHeaderText: TextView
    private lateinit var themeRecycler: RecyclerView
    private lateinit var themeAdapter: ThemeListAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)
        val settings = preferences.current()
        hapticController = HapticController(this).apply {
            applySettings(settings)
        }

        selectedThemeId = settings.themeId
        selectedAppearanceMode = settings.themeAppearanceMode
        val osIsDark = ThemeCatalog.isNightMode(this)
        val effectiveIsDark = ThemeCatalog.isDarkMode(osIsDark, selectedAppearanceMode)
        previewDarkMode = if (selectedAppearanceMode == ThemeAppearanceMode.FORCE_DARK) {
            true
        } else {
            savedInstanceState?.getBoolean(STATE_PREVIEW_DARK)
                ?: if (intent.hasExtra(EXTRA_PREVIEW_DARK)) {
                    intent.getBooleanExtra(EXTRA_PREVIEW_DARK, effectiveIsDark)
                } else {
                    effectiveIsDark
                }
        }
        activeScene = (savedInstanceState?.getInt(STATE_PREVIEW_SCENE)
            ?: intent.getIntExtra(EXTRA_PREVIEW_SCENE, SCENE_COMPOSING))
            .coerceIn(SCENE_COMPOSING, SCENE_FEEDBACK)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val initialPalette = ThemeCatalog.resolvePalette(selectedThemeId, previewDarkMode)
        toolbarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        toolbar = MaterialToolbar(this).apply {
            title = "外观主题"
            navigationIcon = SettingsThemeStyler.createBackArrowDrawable(this@ThemeSettingsActivity, initialPalette.primaryText)
            setNavigationOnClickListener { finish() }
        }
        toolbarContainer.addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            toolbarContainer.setPadding(0, bars.top, 0, dp(2))
            insets
        }
        rootView.addView(toolbarContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        toolbarDivider = View(this)
        rootView.addView(toolbarDivider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1)))

        // --- Build Preview Panel ---
        previewPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(10))
            clipChildren = false
            clipToPadding = false
        }

        // Control Row 0: Persisted Appearance Mode (Follow System / Force Dark)
        val appearanceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        appearanceModeLabel = TextView(this).apply {
            text = "外观模式"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        appearanceModeGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnAppearanceFollowSystem = makeCompactToggleButton(ThemeAppearanceMode.FOLLOW_SYSTEM.displayName)
        btnAppearanceForceDark = makeCompactToggleButton(ThemeAppearanceMode.FORCE_DARK.displayName)
        appearanceModeGroup.addView(btnAppearanceFollowSystem, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        appearanceModeGroup.addView(btnAppearanceForceDark, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        appearanceModeGroup.check(
            if (selectedAppearanceMode == ThemeAppearanceMode.FORCE_DARK) {
                btnAppearanceForceDark.id
            } else {
                btnAppearanceFollowSystem.id
            }
        )
        appearanceModeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val targetMode = if (checkedId == btnAppearanceForceDark.id) {
                ThemeAppearanceMode.FORCE_DARK
            } else {
                ThemeAppearanceMode.FOLLOW_SYSTEM
            }
            if (selectedAppearanceMode != targetMode) {
                selectedAppearanceMode = targetMode
                preferences.setThemeAppearanceMode(targetMode)
                val currentOsDark = ThemeCatalog.isNightMode(this@ThemeSettingsActivity)
                previewDarkMode = ThemeCatalog.isDarkMode(currentOsDark, targetMode)
                hapticController.perform(HapticEvent.KEY_TAP)
                applyPreviewAndChrome()
            }
        }
        appearanceRow.addView(
            appearanceModeLabel,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            }
        )
        appearanceRow.addView(appearanceModeGroup, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        previewPanel.addView(
            appearanceRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        )

        // Control Row 1: Light / Dark OS Preview Toggle + Caption
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        modeToggleGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnPreviewLight = makeCompactToggleButton(if (!osIsDark) "浅色预览 (系统)" else "浅色预览")
        btnPreviewDark = makeCompactToggleButton(if (osIsDark) "深色预览 (系统)" else "深色预览")
        modeToggleGroup.addView(btnPreviewLight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        modeToggleGroup.addView(btnPreviewDark, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        modeToggleGroup.check(if (previewDarkMode) btnPreviewDark.id else btnPreviewLight.id)
        modeToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isSyncingPreviewModeToggle) return@addOnButtonCheckedListener
            if (selectedAppearanceMode == ThemeAppearanceMode.FORCE_DARK) return@addOnButtonCheckedListener
            val wantDark = checkedId == btnPreviewDark.id
            if (previewDarkMode != wantDark) {
                previewDarkMode = wantDark
                hapticController.perform(HapticEvent.KEY_TAP)
                applyPreviewAndChrome()
            }
        }
        modeRow.addView(modeToggleGroup, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        previewPanel.addView(modeRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        // Control Row 2: IME Preview Scene Switcher
        sceneToggleGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnSceneComposing = makeCompactToggleButton("拼音与浮窗")
        btnSceneSymbols = makeCompactToggleButton("符号与表情")
        btnSceneFeedback = makeCompactToggleButton("删词与高度")
        sceneToggleGroup.addView(btnSceneComposing, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sceneToggleGroup.addView(btnSceneSymbols, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sceneToggleGroup.addView(btnSceneFeedback, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sceneToggleGroup.check(
            when (activeScene) {
                SCENE_SYMBOLS -> btnSceneSymbols.id
                SCENE_FEEDBACK -> btnSceneFeedback.id
                else -> btnSceneComposing.id
            }
        )
        sceneToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val targetScene = when (checkedId) {
                btnSceneSymbols.id -> SCENE_SYMBOLS
                btnSceneFeedback.id -> SCENE_FEEDBACK
                else -> SCENE_COMPOSING
            }
            if (activeScene != targetScene) {
                activeScene = targetScene
                hapticController.perform(HapticEvent.KEY_TAP)
                updateVisibleScene()
            }
        }
        previewPanel.addView(sceneToggleGroup, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        previewCaptionText = TextView(this).apply {
            textSize = 11.5f
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, 0, dp(6))
        }
        previewPanel.addView(previewCaptionText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Framed IME Preview Card containing all 3 live IME scenes
        previewFrameCard = MaterialCardView(this).apply {
            radius = 14f * d
            cardElevation = 0f
            strokeWidth = dp(1)
            preventCornerOverlap = true
            useCompatPadding = false
        }

        val stageStack = FrameLayout(this)
        buildSceneComposing(settings.chineseMode, settings.luanxu17GridStyle, settings.showLuanxuFinalsHint)
        buildSceneSymbols()
        buildSceneFeedback()

        stageStack.addView(sceneComposingRoot, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        stageStack.addView(sceneSymbolsRoot, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        stageStack.addView(sceneFeedbackRoot, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        previewFrameCard.addView(stageStack, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        previewPanel.addView(previewFrameCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        previewPanelDivider = View(this)

        // --- Build Theme Selector List ---
        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        listHeaderText = TextView(this).apply {
            text = "配色方案（点击即时生效）"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }
        listContainer.addView(listHeaderText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        themeAdapter = ThemeListAdapter(ThemeCatalog.ALL) { spec ->
            if (selectedThemeId != spec.id) {
                selectedThemeId = spec.id
                preferences.setThemeId(spec.id)
                hapticController.perform(HapticEvent.KEY_TAP)
                applyPreviewAndChrome()
            }
        }
        themeRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@ThemeSettingsActivity)
            adapter = themeAdapter
            itemAnimator = null
            setPadding(dp(12), dp(2), dp(12), dp(16))
            clipToPadding = false
        }
        listContainer.addView(themeRecycler, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        if (isLandscape) {
            val splitRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val leftScroll = ScrollView(this).apply {
                addView(previewPanel, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            splitRow.addView(leftScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f))
            splitRow.addView(previewPanelDivider, LinearLayout.LayoutParams(dp(1).coerceAtLeast(1), ViewGroup.LayoutParams.MATCH_PARENT))
            splitRow.addView(listContainer, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.85f))
            rootView.addView(splitRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        } else {
            rootView.addView(previewPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            rootView.addView(previewPanelDivider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1)))
            rootView.addView(listContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }

        setContentView(rootView)
        updateVisibleScene()
        applyPreviewAndChrome()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_PREVIEW_DARK, previewDarkMode)
        outState.putInt(STATE_PREVIEW_SCENE, activeScene)
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
    }

    private fun buildSceneComposing(
        chineseMode: ChineseLayoutMode,
        gridStyle: Luanxu17GridStyle,
        showFinalsHint: Boolean
    ) {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val kbHeightPx = dp(PREVIEW_KB_HEIGHT_DP)
        val barHeightPx = dp(CandidateBarView.BAR_HEIGHT_DP)

        sceneComposingRoot = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        previewComposingBar = CandidateBarView(this).apply {
            isClickable = false
            isFocusable = false
        }
        populateSampleComposingBar(previewComposingBar, chineseMode)

        val layout = when (chineseMode) {
            ChineseLayoutMode.FULL_PINYIN_26 -> Pinyin26Layout.build(isChineseComposing = true)
            ChineseLayoutMode.LUANXU_17 -> when (gridStyle) {
                Luanxu17GridStyle.UNIFORM_6COL -> Luanxu17Layouts.buildUniform6Col(showFinalsHint)
                Luanxu17GridStyle.SPLIT_3X3 -> Luanxu17Layouts.buildSplit3x3(showFinalsHint)
            }
        }
        previewLuanxuKeyboard = KeyboardView(this).apply {
            previewOnly = true
            setKeyboardLayout(layout)
        }

        column.addView(previewComposingBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barHeightPx))
        column.addView(previewLuanxuKeyboard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, kbHeightPx))

        previewPopupOverlay = KeyPopupOverlayView(this)
        sceneComposingRoot.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        sceneComposingRoot.addView(
            previewPopupOverlay,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barHeightPx + kbHeightPx)
        )

        // Position a realistic pressed key near horizontal center of Row 2 so the floating
        // 2D four-way cross popup showcases all four arms cleanly inside the preview bounds.
        val sampleKey = layout.keys.firstOrNull {
            it.top >= 0.20f && it.top < 0.45f && it.left >= 0.30f && it.right <= 0.72f && it.crossPopup != null
        } ?: layout.keys.firstOrNull {
            it.top >= 0.45f && it.top < 0.72f && it.left >= 0.30f && it.right <= 0.72f && it.hasLongPressPopup
        } ?: layout.keys.firstOrNull { it.hasLongPressPopup }
        if (sampleKey != null) {
            previewLuanxuKeyboard.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                if (previewLuanxuKeyboard.width <= 0 || previewLuanxuKeyboard.height <= 0) return@addOnLayoutChangeListener
                val keyRect = previewLuanxuKeyboard.computeKeyRectForPreview(sampleKey)
                val shiftedRect = RectF(
                    keyRect.left,
                    keyRect.top + barHeightPx,
                    keyRect.right,
                    keyRect.bottom + barHeightPx
                )
                val crossGeom = previewLuanxuKeyboard.computeCrossPopupGeometry(
                    key = sampleKey,
                    topHeadroomPx = barHeightPx.toFloat()
                )
                if (crossGeom != null && crossGeom.cells.isNotEmpty()) {
                    val visualState = ActiveKeyVisualState(
                        pressedKey = sampleKey,
                        flickDirection = FlickDirection.NONE,
                        popupOptions = crossGeom.cells.map { it.option },
                        popupSelectedIndex = crossGeom.defaultSelectedIndex,
                        popupCrossGeometry = crossGeom
                    )
                    previewLuanxuKeyboard.setPreviewVisualState(visualState)
                    previewPopupOverlay.updateState(
                        visualState = visualState,
                        keyRectInOverlay = shiftedRect,
                        crossOffsetX = 0f,
                        crossOffsetY = barHeightPx.toFloat()
                    )
                } else {
                    val popupOpts = sampleKey.longPressOptions.ifEmpty {
                        listOf(
                            PopupOption("a", KeyAction.CommitText("a")),
                            PopupOption("b", KeyAction.CommitText("b")),
                            PopupOption("c", KeyAction.CommitText("c"))
                        )
                    }
                    val selectedIdx = (popupOpts.size / 2).coerceIn(0, popupOpts.lastIndex)
                    val visualState = ActiveKeyVisualState(
                        pressedKey = sampleKey,
                        flickDirection = FlickDirection.NONE,
                        popupOptions = popupOpts,
                        popupSelectedIndex = selectedIdx
                    )
                    previewLuanxuKeyboard.setPreviewVisualState(visualState)
                    val (popupLeft, cellW) = previewLuanxuKeyboard.computePopupHorizontalBounds(sampleKey, popupOpts.size)
                    previewPopupOverlay.updateState(visualState, shiftedRect, popupLeft, cellW)
                }
            }
        }
    }

    private fun buildSceneSymbols() {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val totalHeightPx = dp(CandidateBarView.BAR_HEIGHT_DP + PREVIEW_KB_HEIGHT_DP)
        val idleBarPx = dp(44)
        val searchBarPx = dp(EmojiSearchBarView.TOTAL_HEIGHT_DP)
        val symbolPanelPx = (totalHeightPx - idleBarPx - searchBarPx).coerceAtLeast(dp(118))

        sceneSymbolsRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        previewIdleBar = CandidateBarView(this).apply {
            setModeBadge("拼音")
            renderRimeState(RimeUiState(isReady = true), PinyinSelectorState(emptyList(), null, emptyList(), ""))
        }
        previewEmojiSearchBar = EmojiSearchBarView(this).apply {
            renderState(
                committedQuery = "微笑",
                composingPreview = "",
                emojis = listOf("😊", "😄", "😁", "🥰", "😂", "🤩", "😎", "🥳"),
                isDefaultSuggestions = false
            )
        }
        previewSymbolPanel = SymbolPanelView(this)

        sceneSymbolsRoot.addView(previewIdleBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, idleBarPx))
        sceneSymbolsRoot.addView(previewEmojiSearchBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, searchBarPx))
        sceneSymbolsRoot.addView(previewSymbolPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, symbolPanelPx))
    }

    private fun buildSceneFeedback() {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val feedbackBannerPx = dp(80)
        val resizeBarPx = dp(50)
        val enKbHeightPx = dp(184)

        sceneFeedbackRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        previewDeleteFeedbackView = DeleteFeedbackPreviewView(this)
        previewHeightResizeBar = HeightResizeBarView(this).apply {
            currentHeightDp = preferences.current().keyboardHeightPortraitDp
            defaultHeightDp = ImePreferences.DEFAULT_HEIGHT_PORTRAIT_DP
        }
        previewEnglishKeyboard = KeyboardView(this).apply {
            previewOnly = true
            setKeyboardLayout(
                EnglishLayouts.buildQwerty26(
                    shiftState = ShiftState.CAPS_LOCK,
                    enterLabel = "Enter",
                    directCommit = false
                )
            )
        }

        sceneFeedbackRoot.addView(previewDeleteFeedbackView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, feedbackBannerPx))
        sceneFeedbackRoot.addView(previewHeightResizeBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, resizeBarPx))
        sceneFeedbackRoot.addView(previewEnglishKeyboard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, enKbHeightPx))
    }

    private fun populateSampleComposingBar(
        bar: CandidateBarView,
        chineseMode: ChineseLayoutMode = ChineseLayoutMode.LUANXU_17
    ) {
        val candidates = listOf(
            RimeCandidate("世界", "shijie"),
            RimeCandidate("时间", "shijian"),
            RimeCandidate("视觉", "shijue"),
            RimeCandidate("设计", "sheji"),
            RimeCandidate("事件", "shijian")
        )
        if (chineseMode == ChineseLayoutMode.FULL_PINYIN_26) {
            val uiState = RimeUiState(
                isReady = true,
                activeSchema = RimeSchema.FULL_PINYIN_26,
                rawInput = "woshijie",
                preedit = "我shi jie",
                realPinyinHint = "我 shi jie",
                highlightedIndex = 0,
                candidates = candidates,
                hasMoreCandidates = true
            )
            val selectorState = PinyinCandidateFilter.compute(uiState, null)
            bar.renderRimeState(uiState, selectorState)
            return
        }
        val uiState = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "mwsjz",
            preedit = "se shijie zh",
            realPinyinHint = "se shijie",
            highlightedIndex = 0,
            candidates = candidates,
            hasMoreCandidates = true
        )
        val selectorState = PinyinSelectorState(
            pinyinOptions = listOf("se", "me", "he"),
            selectedPinyin = "se",
            filteredCandidates = candidates.mapIndexed { idx, c -> IndexedCandidate(idx, c) },
            displayHint = "我 se shijie",
            confirmedPrefix = "我",
            completedSyllables = listOf("se", "shijie"),
            trailingInitialHint = "zh"
        )
        bar.renderRimeState(uiState, selectorState)
    }

    private fun updateVisibleScene() {
        sceneComposingRoot.visibility = if (activeScene == SCENE_COMPOSING) View.VISIBLE else View.GONE
        sceneSymbolsRoot.visibility = if (activeScene == SCENE_SYMBOLS) View.VISIBLE else View.GONE
        sceneFeedbackRoot.visibility = if (activeScene == SCENE_FEEDBACK) View.VISIBLE else View.GONE
    }

    private fun applyPreviewAndChrome() {
        val osIsDark = ThemeCatalog.isNightMode(this)
        val forceDark = selectedAppearanceMode == ThemeAppearanceMode.FORCE_DARK
        if (forceDark) {
            previewDarkMode = true
        }
        val spec = ThemeCatalog.findById(selectedThemeId)
        val palette = spec.palette(previewDarkMode)
        val modeWord = when {
            forceDark -> "强制深色"
            previewDarkMode -> "深色系统外观"
            else -> "浅色系统外观"
        }

        // 1. Settings UI chrome follows the previewed palette live
        SettingsThemeStyler.applyToWindow(this, rootView, palette)
        toolbarContainer.setBackgroundColor(palette.toolbarBackground)
        SettingsThemeStyler.styleToolbar(toolbar, palette)
        toolbar.subtitle = buildString {
            append(spec.displayName)
            append(" · ")
            append(spec.variantLabel(previewDarkMode))
            if (forceDark) append(" · 强制深色")
        }
        toolbarDivider.setBackgroundColor(palette.divider)

        previewPanel.setBackgroundColor(palette.settingsBackground)
        previewPanelDivider.setBackgroundColor(palette.divider)
        appearanceModeLabel.setTextColor(palette.secondaryText)
        SettingsThemeStyler.styleToggleGroup(appearanceModeGroup, palette)

        isSyncingPreviewModeToggle = true
        btnPreviewLight.text = if (!forceDark && !osIsDark) "浅色预览 (系统)" else "浅色预览"
        btnPreviewDark.text = when {
            forceDark -> "深色 (强制)"
            osIsDark -> "深色预览 (系统)"
            else -> "深色预览"
        }
        btnPreviewLight.isEnabled = !forceDark
        btnPreviewLight.alpha = if (forceDark) 0.58f else 1f
        modeToggleGroup.check(if (previewDarkMode) btnPreviewDark.id else btnPreviewLight.id)
        isSyncingPreviewModeToggle = false

        SettingsThemeStyler.styleToggleGroup(modeToggleGroup, palette)
        SettingsThemeStyler.styleToggleGroup(sceneToggleGroup, palette)
        previewCaptionText.text = "$modeWord · ${spec.displayName} (${spec.variantLabel(previewDarkMode)})"
        previewCaptionText.setTextColor(palette.secondaryText)

        SettingsThemeStyler.styleCard(previewFrameCard, palette, selected = false)
        previewFrameCard.setCardBackgroundColor(palette.keyboardBackground)

        // 2. Apply palette to every IME preview view across all 3 scenes
        previewComposingBar.applyPalette(palette)
        previewLuanxuKeyboard.palette = palette
        previewPopupOverlay.palette = palette

        previewIdleBar.applyPalette(palette)
        previewEmojiSearchBar.applyPalette(palette)
        previewSymbolPanel.applyPalette(palette)

        previewDeleteFeedbackView.applyPalette(palette)
        previewHeightResizeBar.applyPalette(palette)
        previewEnglishKeyboard.palette = palette

        // 3. Theme selector list styled with the active palette
        listHeaderText.setTextColor(palette.secondaryText)
        themeAdapter.updateVisualState(
            selectedId = selectedThemeId,
            previewDark = previewDarkMode,
            chromePalette = palette
        )
    }

    private fun makeCompactToggleButton(label: String): MaterialButton {
        val d = resources.displayMetrics.density
        return MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = label
            textSize = 12.5f
            minHeight = (36 * d).toInt()
            minimumHeight = (36 * d).toInt()
            insetTop = 0
            insetBottom = 0
            setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
        }
    }

    /**
     * Compact native Canvas showcase of YaIME's drag-delete drop zone (unarmed & armed)
     * and feedback toasts (success checkmark & info icon) rendered with exact [ThemePalette] tokens.
     */
    private class DeleteFeedbackPreviewView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private var palette: ThemePalette = ThemeCatalog.DEFAULT.light

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * density
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val rect = RectF()
        private val iconPath = Path()

        fun applyPalette(newPalette: ThemePalette) {
            palette = newPalette
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val pal = palette
            fillPaint.color = pal.keyboardBackground
            canvas.drawRect(0f, 0f, w, h, fillPaint)

            val padH = 10f * density
            val padV = 8f * density
            val gap = 8f * density
            val rowH = ((h - padV * 2f - gap) * 0.5f).coerceAtLeast(26f * density)
            val halfW = (w - padH * 2f - gap) * 0.5f
            val r = rowH * 0.5f

            // Row 1 Left: Unarmed Delete Drop Zone
            rect.set(padH, padV, padH + halfW, padV + rowH)
            fillPaint.color = pal.dangerSurface
            canvas.drawRoundRect(rect, r, r, fillPaint)
            strokePaint.color = pal.dangerStroke
            canvas.drawRoundRect(rect, r, r, strokePaint)
            textPaint.textSize = 11.5f * density
            textPaint.color = pal.dangerText
            drawCenteredText(canvas, "拖到此处移除用户词", rect)

            // Row 1 Right: Armed Delete Drop Zone
            rect.set(padH + halfW + gap, padV, w - padH, padV + rowH)
            fillPaint.color = ThemeColorUtils.withAlpha(pal.dangerArmedFill, 55)
            canvas.drawRoundRect(rect.left, rect.top + 1.5f * density, rect.right, rect.bottom + 1.5f * density, r, r, fillPaint)
            fillPaint.color = pal.dangerArmedFill
            canvas.drawRoundRect(rect, r, r, fillPaint)
            textPaint.color = pal.dangerArmedText
            drawCenteredText(canvas, "松手移除「测试词」", rect)

            // Row 2 Left: Success Feedback Toast
            val row2Top = padV + rowH + gap
            rect.set(padH, row2Top, padH + halfW, row2Top + rowH)
            drawToastPill(canvas, rect, "已移除用户词", isSuccess = true)

            // Row 2 Right: Info Feedback Toast
            rect.set(padH + halfW + gap, row2Top, w - padH, row2Top + rowH)
            drawToastPill(canvas, rect, "系统词无法移除", isSuccess = false)
        }

        private fun drawToastPill(canvas: Canvas, bounds: RectF, label: String, isSuccess: Boolean) {
            val pal = palette
            val r = bounds.height() * 0.5f
            fillPaint.color = pal.toastSurface
            canvas.drawRoundRect(bounds, r, r, fillPaint)
            strokePaint.color = pal.popupStroke
            canvas.drawRoundRect(bounds, r, r, strokePaint)

            textPaint.textSize = 11.5f * density
            textPaint.color = pal.toastText
            val textW = textPaint.measureText(label)
            val iconW = 13f * density
            val gap = 5f * density
            val startX = bounds.centerX() - (iconW + gap + textW) * 0.5f
            val cy = bounds.centerY()

            if (isSuccess) {
                iconPaint.color = pal.successColor
                iconPaint.strokeWidth = 1.9f * density
                iconPath.reset()
                iconPath.moveTo(startX + 1.5f * density, cy + 0.5f * density)
                iconPath.lineTo(startX + 4.8f * density, cy + 3.5f * density)
                iconPath.lineTo(startX + 11f * density, cy - 3.5f * density)
                canvas.drawPath(iconPath, iconPaint)
            } else {
                iconPaint.color = pal.infoColor
                iconPaint.strokeWidth = 1.5f * density
                canvas.drawCircle(startX + iconW * 0.5f, cy, 5.2f * density, iconPaint)
                fillPaint.color = pal.infoColor
                canvas.drawCircle(startX + iconW * 0.5f, cy - 2.1f * density, 0.9f * density, fillPaint)
                canvas.drawLine(startX + iconW * 0.5f, cy - 0.2f * density, startX + iconW * 0.5f, cy + 2.8f * density, iconPaint)
            }

            textPaint.textAlign = Paint.Align.LEFT
            val baseline = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(label, startX + iconW + gap, baseline, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
        }

        private fun drawCenteredText(canvas: Canvas, text: String, bounds: RectF) {
            val baseline = bounds.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(text, bounds.centerX(), baseline, textPaint)
        }
    }

    private class ThemeListAdapter(
        private val items: List<ThemeSpec>,
        private val onSelect: (ThemeSpec) -> Unit
    ) : RecyclerView.Adapter<ThemeListAdapter.VH>() {

        private var selectedThemeId: String = ThemeCatalog.DEFAULT_THEME_ID
        private var previewDark: Boolean = false
        private var chromePalette: ThemePalette = ThemeCatalog.DEFAULT.light

        fun updateVisualState(selectedId: String, previewDark: Boolean, chromePalette: ThemePalette) {
            this.selectedThemeId = selectedId
            this.previewDark = previewDark
            this.chromePalette = chromePalette
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val d = ctx.resources.displayMetrics.density
            fun dp(v: Int) = (v * d).toInt()

            val card = MaterialCardView(ctx).apply {
                radius = 14f * d
                cardElevation = 0f
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }
            }

            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }

            val leftCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
            }
            val titleRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleText = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = Typeface.DEFAULT_BOLD
            }
            val variantPill = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(6), dp(1), dp(6), dp(1))
            }
            titleRow.addView(titleText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            })
            titleRow.addView(variantPill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            val subtitleText = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(3), 0, 0)
            }
            leftCol.addView(titleRow)
            leftCol.addView(subtitleText)

            val rightCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }
            val swatchStrip = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }
            val activeBadge = TextView(ctx).apply {
                text = "✓ 当前"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(7), dp(2), dp(7), dp(2))
            }
            rightCol.addView(
                swatchStrip,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            rightCol.addView(activeBadge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(5)
            })

            row.addView(leftCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            })
            row.addView(rightCol, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            card.addView(row)

            return VH(card, titleText, variantPill, subtitleText, swatchStrip, activeBadge)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val spec = items[position]
            val isSelected = spec.id == selectedThemeId
            val itemPalette = spec.palette(previewDark)

            SettingsThemeStyler.styleCard(holder.card, chromePalette, selected = isSelected)
            holder.titleText.text = spec.displayName
            holder.titleText.setTextColor(chromePalette.primaryText)

            holder.variantPill.text = spec.variantLabel(previewDark)
            SettingsThemeStyler.styleBadgePill(holder.variantPill, chromePalette, accent = false)

            holder.subtitleText.text = spec.subtitle
            holder.subtitleText.setTextColor(chromePalette.secondaryText)

            SettingsThemeStyler.populateSwatchStrip(
                container = holder.swatchStrip,
                previewPalette = itemPalette,
                borderColor = chromePalette.cardStroke,
                dotSizeDp = 15,
                gapDp = 4
            )

            holder.activeBadge.visibility = if (isSelected) View.VISIBLE else View.GONE
            if (isSelected) {
                SettingsThemeStyler.styleBadgePill(holder.activeBadge, chromePalette, accent = true)
            }

            holder.card.setOnClickListener { onSelect(spec) }
        }

        override fun getItemCount(): Int = items.size

        class VH(
            val card: MaterialCardView,
            val titleText: TextView,
            val variantPill: TextView,
            val subtitleText: TextView,
            val swatchStrip: LinearLayout,
            val activeBadge: TextView
        ) : RecyclerView.ViewHolder(card)
    }

    companion object {
        const val EXTRA_PREVIEW_DARK = "preview_dark"
        const val EXTRA_PREVIEW_SCENE = "preview_scene"

        const val SCENE_COMPOSING = 0
        const val SCENE_SYMBOLS = 1
        const val SCENE_FEEDBACK = 2

        private const val STATE_PREVIEW_DARK = "state_preview_dark"
        private const val STATE_PREVIEW_SCENE = "state_preview_scene"
        private const val PREVIEW_KB_HEIGHT_DP = 212
    }
}
