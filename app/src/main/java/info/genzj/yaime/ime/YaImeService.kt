package info.genzj.yaime.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.RectF
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import info.genzj.yaime.R
import info.genzj.yaime.YaImeApplication
import info.genzj.yaime.clipboard.ClipObservationResult
import info.genzj.yaime.clipboard.ClipboardRepository
import info.genzj.yaime.clipboard.ClipboardStore
import info.genzj.yaime.clipboard.QuickPasteController
import info.genzj.yaime.haptics.HapticController
import info.genzj.yaime.haptics.HapticEvent
import info.genzj.yaime.keyboard.emoji.EmojiCategory
import info.genzj.yaime.keyboard.emoji.EmojiRepository
import info.genzj.yaime.keyboard.layouts.EnglishLayouts
import info.genzj.yaime.keyboard.layouts.Luanxu17Layouts
import info.genzj.yaime.keyboard.layouts.Numpad9Layout
import info.genzj.yaime.keyboard.layouts.Pinyin26Layout
import info.genzj.yaime.keyboard.layouts.SymbolCatalog
import info.genzj.yaime.keyboard.model.ChineseLayoutMode
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.keyboard.model.InputMode
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.keyboard.model.ShiftState
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.prefs.ImeSettings
import info.genzj.yaime.rime.PinyinCandidateFilter
import info.genzj.yaime.rime.PinyinSelectorState
import info.genzj.yaime.rime.RimeEngine
import info.genzj.yaime.rime.RimeSchema
import info.genzj.yaime.rime.RimeUiState
import info.genzj.yaime.settings.SettingsActivity
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.ui.CandidateBarView
import info.genzj.yaime.ui.CandidateDeleteOverlay
import info.genzj.yaime.ui.CandidateDragDeleteListener
import info.genzj.yaime.ui.ClipboardPanelView
import info.genzj.yaime.ui.EmojiSearchBarView
import info.genzj.yaime.ui.ExpandedCandidateView
import info.genzj.yaime.ui.HeightResizeBarView
import info.genzj.yaime.ui.KeyPopupOverlayView
import info.genzj.yaime.ui.KeyboardView
import info.genzj.yaime.ui.SymbolPanelView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Main Android InputMethodService for YaIME (Yet Another IME).
 */
class YaImeService : InputMethodService() {

    private lateinit var preferences: ImePreferences
    private lateinit var hapticController: HapticController
    private lateinit var rimeEngine: RimeEngine
    private lateinit var emojiRepository: EmojiRepository
    private lateinit var clipboardRepository: ClipboardRepository
    private val quickPasteController = QuickPasteController()
    private var clipboardManager: ClipboardManager? = null
    private val primaryClipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        syncSystemClipboard()
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var rootFrame: FrameLayout? = null
    private var mainColumn: LinearLayout? = null
    private var heightResizeBar: HeightResizeBarView? = null
    private var emojiSearchBar: EmojiSearchBarView? = null
    private var candidateBar: CandidateBarView? = null
    private var deckContainer: FrameLayout? = null
    private var keyboardView: KeyboardView? = null
    private var expandedCandidatesView: ExpandedCandidateView? = null
    private var symbolPanelView: SymbolPanelView? = null
    private var clipboardPanelView: ClipboardPanelView? = null
    private var popupOverlay: KeyPopupOverlayView? = null
    private var candidateDeleteOverlay: CandidateDeleteOverlay? = null
    private val candidateBarLoc = IntArray(2)

    private var currentMode: InputMode = InputMode.CHINESE
    private var previousMainMode: InputMode = InputMode.CHINESE
    private var shiftState: ShiftState = ShiftState.LOWER
    private var t9WordCasing: ShiftState = ShiftState.LOWER
    private var isAutoShifted: Boolean = false
    private var autoCapSuppressed: Boolean = false
    private var autoCapSuppressedCursor: Int = -1
    private var currentCursorPos: Int = -1
    private var lastShiftTapMs: Long = 0L
    private var currentEditorKind: EditorInputPolicy.EditorKind = EditorInputPolicy.EditorKind.TEXT
    private var directCommitEnglish: Boolean = false
    private var wasAutoSwitchedForEditor: Boolean = false
    private var lastEditorSignature: EditorInputPolicy.EditorSignature? = null
    private var requestedRimeSchema: RimeSchema = RimeSchema.FULL_PINYIN_26
    private var lastChineseMode: ChineseLayoutMode? = null
    private var lastRenderedChineseComposingKey: Boolean = false
    private var isCandidateExpanded: Boolean = false
    private var isResizingInline: Boolean = false
    private var isEmojiTabActive: Boolean = false
    private var isEmojiSearchActive: Boolean = false
    private var emojiSearchQuery: String = ""
    private var currentImeAction: Int = EditorInfo.IME_ACTION_NONE
    private var currentRimeState: RimeUiState = RimeUiState()
    private var selectedPinyinFilter: String? = null
    private var currentSelectorState: PinyinSelectorState =
        PinyinCandidateFilter.compute(RimeUiState(), null)
    private val composingTracker = ComposingSessionTracker()
    private val autoSpaceTracker = AutoSpaceTracker()
    private val autoCapsRefreshGuard = AutoCapsRefreshGuard()
    private var isSpaceCommitInFlight: Boolean = false

    override fun onCreate() {
        super.onCreate()
        preferences = ImePreferences(this)
        hapticController = HapticController(this)
        rimeEngine = (application as YaImeApplication).rimeEngine
        emojiRepository = EmojiRepository(this)
        clipboardRepository = ClipboardRepository(this)

        val (lastClipTs, lastClipText) = clipboardRepository.lastObservedSignature()
        quickPasteController.seedObservedSignature(lastClipTs, lastClipText)
        clipboardManager = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        runCatching { clipboardManager?.addPrimaryClipChangedListener(primaryClipChangedListener) }
        syncSystemClipboard()

        applySettings(preferences.current())

        serviceScope.launch {
            rimeEngine.initialize()
        }

        serviceScope.launch {
            emojiRepository.ensureLoaded()
            refreshEmojiPanelData()
        }

        serviceScope.launch {
            preferences.settings.collectLatest { settings ->
                applySettings(settings)
            }
        }

        serviceScope.launch {
            rimeEngine.uiState.collectLatest { state ->
                val prevState = currentRimeState
                currentRimeState = state
                selectedPinyinFilter = PinyinCandidateFilter.retainSelectionAcrossEdit(
                    previousState = prevState,
                    newState = state,
                    currentFilter = selectedPinyinFilter
                )
                renderRimeUi(state)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { clipboardManager?.removePrimaryClipChangedListener(primaryClipChangedListener) }
        clipboardPanelView?.dismissActionPopup()
        candidateDeleteOverlay?.dismiss()
        preferences.release()
        serviceScope.cancel()
    }

    override fun onCreateInputView(): View {
        val density = resources.displayMetrics.density
        val initialSettings = preferences.current()
        val palette = ThemeCatalog.resolveForContext(
            this,
            initialSettings.themeId,
            initialSettings.themeAppearanceMode
        )

        val root = ImeRootContainer(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            clipChildren = false
            clipToPadding = false
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.keyboardBackground)
            clipChildren = false
            clipToPadding = false
        }

        // Pre-seed nav-bar padding synchronously before the first measure/layout pass so the IME
        // window doesn't resize mid-show animation and strand its insets_animation leash (issue #47).
        val initialNavPadding = resolveInitialNavBarPadding()
        column.setPadding(initialNavPadding.left, 0, initialNavPadding.right, initialNavPadding.bottom)

        ViewCompat.setOnApplyWindowInsetsListener(column) { v, insets ->
            val rawNav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val fallback = if (rawNav.left == 0 && rawNav.right == 0 && rawNav.bottom == 0 && !v.isLaidOut) {
                resolveInitialNavBarPadding()
            } else {
                ImeNavBarInsetsPolicy.Padding.ZERO
            }
            val nav = ImeNavBarInsetsPolicy.resolveAppliedPadding(
                dispatchedLeft = rawNav.left,
                dispatchedRight = rawNav.right,
                dispatchedBottom = rawNav.bottom,
                isLaidOut = v.isLaidOut,
                fallbackMetricsPadding = fallback
            )
            if (v.paddingLeft != nav.left || v.paddingRight != nav.right || v.paddingBottom != nav.bottom) {
                v.setPadding(nav.left, 0, nav.right, nav.bottom)
                v.post {
                    v.requestLayout()
                    root.requestLayout()
                }
            }
            insets
        }

        // Inline height resize bar (hidden until toggled from the language key long-press menu)
        val resizeBar = HeightResizeBarView(this).apply {
            visibility = View.GONE
            hapticController = this@YaImeService.hapticController
            applyPalette(palette)
            onHeightChanged = { newDp ->
                preferences.setKeyboardHeightDp(newDp, isLandscape())
                updateDeckHeight(newDp)
            }
            onDoneClick = {
                setInlineResizeMode(false)
            }
        }

        // Inline Emoji Search bar (hidden until user taps 🔍 搜索 in Emoji tab)
        val searchBar = EmojiSearchBarView(this).apply {
            visibility = View.GONE
            applyPalette(palette)
            onBackClick = {
                hapticController.perform(HapticEvent.KEY_TAP)
                exitEmojiSearchMode(returnToEmojiTab = true)
            }
            onClearClick = {
                hapticController.perform(HapticEvent.KEY_MODIFIER)
                clearEmojiSearchQuery()
            }
            onEmojiClick = { emoji ->
                hapticController.perform(HapticEvent.KEY_TAP)
                handleEmojiSearchResultClick(emoji)
            }
        }

        val deleteOverlay = CandidateDeleteOverlay(this).apply {
            applyPalette(palette)
        }
        val dragDeleteListener = object : CandidateDragDeleteListener {
            override fun getDropZoneArmRawY(): Float {
                val bar = candidateBar ?: return 0f
                bar.getLocationOnScreen(candidateBarLoc)
                return candidateBarLoc[1] - 2f * density
            }

            override fun onCandidateDragStarted(
                originalIndex: Int,
                candidateText: String,
                rawX: Float,
                rawY: Float,
                isArmed: Boolean
            ) {
                hapticController.perform(
                    if (isArmed) HapticEvent.DELETE_ZONE_ENTER else HapticEvent.LONG_PRESS_OPEN
                )
                val bar = candidateBar ?: return
                val bottomAnchor = deckContainer ?: rootFrame ?: return
                if (isCandidateExpanded) {
                    bar.setExternalDimmedCandidateIndex(originalIndex)
                }
                deleteOverlay.showDrag(bar, bottomAnchor, candidateText, rawX, rawY, isArmed)
            }

            override fun onCandidateDragMoved(
                rawX: Float,
                rawY: Float,
                isArmed: Boolean,
                armedChanged: Boolean
            ) {
                if (armedChanged) {
                    hapticController.perform(
                        if (isArmed) HapticEvent.DELETE_ZONE_ENTER else HapticEvent.POPUP_SLIDE_STEP
                    )
                }
                deleteOverlay.updateDrag(rawX, rawY, isArmed)
            }

            override fun onCandidateDeleteConfirmed(originalIndex: Int, candidateText: String) {
                candidateBar?.setExternalDimmedCandidateIndex(null)
                deleteOverlay.hideDrag()
                hapticController.perform(HapticEvent.DELETE_CONFIRMED)
                deleteRimeCandidate(originalIndex)
            }

            override fun onCandidateDragCancelled() {
                candidateBar?.setExternalDimmedCandidateIndex(null)
                deleteOverlay.hideDrag()
            }
        }

        // Candidate / Real-Pinyin / Toolbar strip
        val candBar = CandidateBarView(this).apply {
            applyPalette(palette)
            onCandidateClick = { index ->
                hapticController.perform(HapticEvent.KEY_TAP)
                selectRimeCandidate(index)
            }
            onCandidateDragDeleteListener = dragDeleteListener
            onPinyinOptionClick = { syllable ->
                hapticController.perform(HapticEvent.KEY_TAP)
                selectedPinyinFilter = if (selectedPinyinFilter == syllable) null else syllable
                renderRimeUi(currentRimeState)
                syncInputConnectionComposing(currentRimeState, committedJustNow = false)
            }
            onExpandToggle = {
                hapticController.perform(HapticEvent.KEY_TAP)
                setCandidateExpanded(!isCandidateExpanded)
            }
            onClearClick = {
                hapticController.perform(HapticEvent.KEY_MODIFIER)
                clearRimeComposition()
            }
            onDismissClick = {
                hapticController.perform(HapticEvent.KEY_TAP)
                requestHideSelf(0)
            }
            onQuickPasteClick = {
                handleQuickPasteClick()
            }
            onQuickPasteDismissClick = {
                hapticController.perform(HapticEvent.KEY_MODIFIER)
                dismissQuickPaste()
            }
        }

        val deck = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        val kbView = KeyboardView(this).apply {
            this.palette = palette
            hapticController = this@YaImeService.hapticController
            onKeyActionListener = { action -> handleKeyAction(action) }
            onVisualStateListener = { state, keyRect ->
                updatePopupOverlay(state, keyRect)
                autoCapsRefreshGuard.onKeyPressedStateChanged(
                    pressed = state.pressedKey != null,
                    onFlushAutoCaps = { refreshAutoCapsIfNeeded() },
                    onFlushLayout = { refreshKeyboardLayout() }
                )
            }
            popupTopHeadroomPxProvider = {
                (deck.top + this.top).toFloat()
            }
        }

        val expView = ExpandedCandidateView(this).apply {
            visibility = View.GONE
            applyPalette(palette)
            onCandidateSelected = { index ->
                hapticController.perform(HapticEvent.KEY_TAP)
                setCandidateExpanded(false)
                selectRimeCandidate(index)
            }
            onCandidateDragDeleteListener = dragDeleteListener
            onLoadMoreRequested = { count ->
                serviceScope.launch { rimeEngine.loadMoreCandidates(count) }
            }
        }

        val symView = SymbolPanelView(this).apply {
            visibility = View.GONE
            applyPalette(palette)
            onSymbolSelected = { action, locked ->
                hapticController.perform(HapticEvent.KEY_TAP)
                handleKeyAction(action)
                if (!locked) {
                    switchToMode(previousMainMode)
                }
            }
            onEmojiSelected = { emoji, locked ->
                hapticController.perform(HapticEvent.KEY_TAP)
                commitEmojiAndTrackFrequency(emoji)
                if (!locked) {
                    switchToMode(previousMainMode)
                }
            }
            onEmojiCategorySelected = { category ->
                hapticController.perform(HapticEvent.KEY_TAP)
                submitEmojiData(
                    frequentTop10 = emojiRepository.getTopFrequentEmojis(),
                    category = category,
                    entries = emojiRepository.getEntriesForCategory(category)
                )
            }
            onEmojiSearchClick = {
                hapticController.perform(HapticEvent.KEY_TAP)
                enterEmojiSearchMode()
            }
            onTabChanged = { emojiTab ->
                isEmojiTabActive = emojiTab
                if (emojiTab) {
                    refreshEmojiPanelData()
                }
                if (currentMode == InputMode.SYMBOLS) {
                    candidateBar?.setModeBadge(symbolPanelBadge(emojiTab))
                }
            }
            onBackspaceClick = {
                hapticController.perform(HapticEvent.KEY_MODIFIER)
                handleBackspace()
            }
            onReturnClick = {
                hapticController.perform(HapticEvent.KEY_TAP)
                switchToMode(previousMainMode)
            }
        }

        val clipView = ClipboardPanelView(this).apply {
            visibility = View.GONE
            applyPalette(palette)
            onEntryPaste = { entry, locked ->
                hapticController.perform(HapticEvent.KEY_TAP)
                dismissQuickPaste()
                autoSpaceTracker.reset()
                currentInputConnection?.commitText(entry.text, 1)
                if (!locked) {
                    switchToMode(previousMainMode)
                }
            }
            onPinEntry = { entry ->
                hapticController.perform(HapticEvent.KEY_MODIFIER)
                clipboardRepository.pinActiveItem(entry.id, System.currentTimeMillis())
                refreshClipboardPanelData()
            }
            onUnpinEntry = { entry ->
                hapticController.perform(HapticEvent.KEY_MODIFIER)
                clipboardRepository.unpinItem(entry.id, System.currentTimeMillis())
                refreshClipboardPanelData()
            }
            onDeleteActiveEntry = { entry ->
                hapticController.perform(HapticEvent.DELETE_CONFIRMED)
                val removed = clipboardRepository.deleteActiveItem(entry.id)
                if (removed != null) {
                    quickPasteController.onActiveEntriesRemoved(listOf(removed.text))
                    renderQuickPasteBar()
                }
                refreshClipboardPanelData()
            }
            onClearActiveConfirmed = {
                hapticController.perform(HapticEvent.DELETE_CONFIRMED)
                val removed = clipboardRepository.clearActive()
                if (removed.isNotEmpty()) {
                    quickPasteController.onActiveEntriesRemoved(removed.map { it.text })
                    renderQuickPasteBar()
                }
                refreshClipboardPanelData()
            }
            onLongPressMenuOpened = {
                hapticController.perform(HapticEvent.LONG_PRESS_OPEN)
            }
            onDeleteConfirmPrompted = {
                hapticController.perform(HapticEvent.DELETE_ZONE_ENTER)
            }
            onTabChanged = {
                hapticController.perform(HapticEvent.KEY_TAP)
            }
            onBackspaceClick = {
                hapticController.perform(HapticEvent.KEY_MODIFIER)
                handleBackspace()
            }
            onReturnClick = {
                hapticController.perform(HapticEvent.KEY_TAP)
                switchToMode(previousMainMode)
            }
        }

        deck.addView(kbView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        deck.addView(expView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        deck.addView(symView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        deck.addView(clipView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val initialHeightDp = currentConfiguredHeightDp(preferences.current())
        column.addView(resizeBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(searchBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(candBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (CandidateBarView.BAR_HEIGHT_DP * density).toInt()))
        column.addView(deck, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (initialHeightDp * density).toInt()))

        val overlay = KeyPopupOverlayView(this).apply {
            this.palette = palette
        }

        root.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.bind(column, overlay)

        rootFrame = root
        mainColumn = column
        heightResizeBar = resizeBar
        emojiSearchBar = searchBar
        applyImeNavigationBarTheme(palette)
        candidateBar = candBar
        deckContainer = deck
        keyboardView = kbView
        expandedCandidatesView = expView
        symbolPanelView = symView
        clipboardPanelView = clipView
        popupOverlay = overlay
        candidateDeleteOverlay?.dismiss()
        candidateDeleteOverlay = deleteOverlay

        refreshEmojiPanelData()
        refreshClipboardPanelData()
        refreshKeyboardLayout()
        renderRimeUi(currentRimeState)
        renderQuickPasteBar()
        return root
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        autoSpaceTracker.onSessionBoundary()
        clearAutoCapSuppression()
        currentCursorPos = -1
        isAutoShifted = false
        t9WordCasing = ShiftState.LOWER
        val plan = resolveCurrentAutoCommitPlan()
        val hadActive = composingTracker.onStartInput(restarting)
        if (!restarting) {
            exitEmojiSearchMode(returnToEmojiTab = false)
        }
        if (!isEmojiSearchActive && (plan != null || hadActive)) {
            finalizeActiveCompositionInBackground(plan, finishComposingSpan = false)
        }
    }

    override fun onFinishInput() {
        super.onFinishInput()
        autoSpaceTracker.onSessionBoundary()
        clearAutoCapSuppression()
        currentCursorPos = -1
        isAutoShifted = false
        t9WordCasing = ShiftState.LOWER
        val plan = resolveCurrentAutoCommitPlan()
        val hadActive = composingTracker.onFinishInput()
        if (!isEmojiSearchActive && (plan != null || hadActive)) {
            finalizeActiveCompositionInBackground(plan, finishComposingSpan = false)
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart,
            oldSelEnd,
            newSelStart,
            newSelEnd,
            candidatesStart,
            candidatesEnd
        )
        autoSpaceTracker.onUpdateSelection(
            oldSelStart = oldSelStart,
            oldSelEnd = oldSelEnd,
            newSelStart = newSelStart,
            newSelEnd = newSelEnd,
            candidatesStart = candidatesStart,
            candidatesEnd = candidatesEnd
        )
        val newCursor = if (newSelStart == newSelEnd) newSelStart else -1
        if (newCursor != currentCursorPos) {
            currentCursorPos = newCursor
            if (autoCapSuppressed && autoCapSuppressedCursor >= 0 && currentCursorPos != autoCapSuppressedCursor) {
                clearAutoCapSuppression()
            }
        }
        val action = composingTracker.onUpdateSelection(
            oldSelStart = oldSelStart,
            oldSelEnd = oldSelEnd,
            newSelStart = newSelStart,
            newSelEnd = newSelEnd,
            candidatesStart = candidatesStart,
            candidatesEnd = candidatesEnd,
            isEmojiSearchActive = isEmojiSearchActive
        )
        when (action) {
            SelectionUpdateAction.IGNORE -> Unit
            SelectionUpdateAction.FINALIZE_WITH_FINISH_COMPOSING -> {
                val plan = resolveCurrentAutoCommitPlan()
                finalizeActiveCompositionInBackground(plan, finishComposingSpan = true)
            }
            SelectionUpdateAction.FINALIZE_RIME_ONLY -> {
                val plan = resolveCurrentAutoCommitPlan()
                finalizeActiveCompositionInBackground(plan, finishComposingSpan = false)
            }
        }
        refreshAutoCapsIfNeeded()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        hapticController.applySettings(preferences.current())
        applyThemePalette()
        setCandidateExpanded(false)
        val autoOpenResize = info?.privateImeOptions?.contains(PRIVATE_IME_OPTION_HEIGHT_RESIZE) == true
        setInlineResizeMode(autoOpenResize)
        popupOverlay?.clear()
        candidateBar?.cancelActiveCandidateDrag()
        expandedCandidatesView?.cancelActiveCandidateDrag()
        candidateDeleteOverlay?.dismiss()
        clipboardPanelView?.dismissActionPopup()
        autoCapsRefreshGuard.reset()
        isSpaceCommitInFlight = false
        symbolPanelView?.cancelActiveTouches()
        clipboardPanelView?.cancelActiveTouches()
        keyboardView?.cancelActiveTouches()
        emojiRepository.reloadFrequencies()
        clipboardRepository.reload()
        syncSystemClipboard()

        if (!restarting) {
            exitEmojiSearchMode(returnToEmojiTab = false)
        }

        if (!isEmojiSearchActive) {
            val plan = resolveCurrentAutoCommitPlan()
            selectedPinyinFilter = null
            if (plan != null || composingTracker.isComposingActive) {
                composingTracker.onComposingClearedByIme()
                finalizeActiveCompositionInBackground(plan, finishComposingSpan = false)
            }
            configureForEditor(info, restarting)
        }
        refreshEmojiPanelData()
        refreshClipboardPanelData()
        refreshAutoCapsIfNeeded()
        refreshKeyboardLayout()
        renderQuickPasteBar()
        mainColumn?.let { ViewCompat.requestApplyInsets(it) }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        mainColumn?.let { ViewCompat.requestApplyInsets(it) }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        autoSpaceTracker.onSessionBoundary()
        clearAutoCapSuppression()
        currentCursorPos = -1
        isAutoShifted = false
        t9WordCasing = ShiftState.LOWER
        val wasEmojiSearch = isEmojiSearchActive
        val plan = resolveCurrentAutoCommitPlan()
        val hadActive = composingTracker.onFinishInputView()
        exitEmojiSearchMode(returnToEmojiTab = false)
        popupOverlay?.clear()
        candidateBar?.cancelActiveCandidateDrag()
        expandedCandidatesView?.cancelActiveCandidateDrag()
        candidateDeleteOverlay?.dismiss()
        clipboardPanelView?.dismissActionPopup()
        autoCapsRefreshGuard.reset()
        isSpaceCommitInFlight = false
        symbolPanelView?.cancelActiveTouches()
        clipboardPanelView?.cancelActiveTouches()
        keyboardView?.cancelActiveTouches()
        setCandidateExpanded(false)
        setInlineResizeMode(false)
        selectedPinyinFilter = null
        lastEditorSignature = null
        if (!wasEmojiSearch && (plan != null || hadActive)) {
            finalizeActiveCompositionInBackground(plan, finishComposingSpan = !finishingInput)
        } else if (!wasEmojiSearch) {
            serviceScope.launch { rimeEngine.clearComposition() }
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        candidateBar?.cancelActiveCandidateDrag()
        expandedCandidatesView?.cancelActiveCandidateDrag()
        candidateDeleteOverlay?.dismiss()
        clipboardPanelView?.dismissActionPopup()
        applyThemePalette()
        updateDeckHeight(currentConfiguredHeightDp(preferences.current()))
        refreshKeyboardLayout()
    }

    private fun configureForEditor(info: EditorInfo?, restarting: Boolean) {
        val inputType = info?.inputType ?: InputType.TYPE_CLASS_TEXT
        val signature = EditorInputPolicy.EditorSignature(
            packageName = info?.packageName,
            fieldId = info?.fieldId ?: 0,
            inputType = inputType
        )

        currentImeAction = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION

        val transition = EditorInputPolicy.resolveEditorTransition(
            inputType = inputType,
            restarting = restarting,
            previousSignature = lastEditorSignature,
            currentSignature = signature,
            currentMode = currentMode,
            previousMainMode = previousMainMode,
            wasAutoSwitchedForEditor = wasAutoSwitchedForEditor
        )
        lastEditorSignature = signature
        currentEditorKind = transition.kind
        directCommitEnglish = transition.directCommitEnglish
        wasAutoSwitchedForEditor = transition.wasAutoSwitchedForEditor

        if (!transition.isSameRestartingEditor) {
            shiftState = ShiftState.LOWER
            t9WordCasing = ShiftState.LOWER
            isAutoShifted = false
            clearAutoCapSuppression()
        }

        val targetMode = transition.targetMode
        if (targetMode != null) {
            switchToMode(targetMode, rememberAsMainMode = false)
        } else {
            syncRimeSchemaForCurrentMode()
            refreshAutoCapsIfNeeded()
        }
    }

    private fun applySettings(settings: ImeSettings) {
        val chineseModeChanged = lastChineseMode != null && lastChineseMode != settings.chineseMode
        lastChineseMode = settings.chineseMode
        if (chineseModeChanged) {
            shiftState = ShiftState.LOWER
            isAutoShifted = false
            selectedPinyinFilter = null
        }
        hapticController.applySettings(settings)
        applyThemePalette(settings)
        updateDeckHeight(currentConfiguredHeightDp(settings))
        syncRimeSchemaForCurrentMode()
        refreshAutoCapsIfNeeded()
        refreshKeyboardLayout()
        if (currentMode == InputMode.CLIPBOARD) {
            refreshClipboardPanelData()
        }
    }

    private fun applyThemePalette(settings: ImeSettings = preferences.current()) {
        val palette = ThemeCatalog.resolveForContext(
            this,
            settings.themeId,
            settings.themeAppearanceMode
        )
        mainColumn?.setBackgroundColor(palette.keyboardBackground)
        keyboardView?.palette = palette
        popupOverlay?.palette = palette
        candidateDeleteOverlay?.applyPalette(palette)
        candidateBar?.applyPalette(palette)
        expandedCandidatesView?.applyPalette(palette)
        symbolPanelView?.applyPalette(palette)
        clipboardPanelView?.applyPalette(palette)
        emojiSearchBar?.applyPalette(palette)
        heightResizeBar?.applyPalette(palette)
        applyImeNavigationBarTheme(palette)
    }

    private fun resolveInitialNavBarPadding(): ImeNavBarInsetsPolicy.Padding {
        val imeWindow = window?.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = imeWindow?.windowManager ?: getSystemService(WindowManager::class.java)
            val rawInsets = runCatching {
                wm?.currentWindowMetrics?.windowInsets?.getInsets(WindowInsets.Type.navigationBars())
            }.getOrNull()
            val attrs = imeWindow?.attributes
            if (rawInsets != null && attrs != null) {
                val fitsNavBar = (attrs.fitInsetsTypes and WindowInsets.Type.navigationBars()) != 0
                val fitSides = attrs.fitInsetsSides
                return ImeNavBarInsetsPolicy.maskByFitInsets(
                    left = rawInsets.left,
                    right = rawInsets.right,
                    bottom = rawInsets.bottom,
                    fitsNavBar = fitsNavBar,
                    fitLeft = (fitSides and WindowInsets.Side.LEFT) != 0,
                    fitRight = (fitSides and WindowInsets.Side.RIGHT) != 0,
                    fitBottom = (fitSides and WindowInsets.Side.BOTTOM) != 0
                )
            }
            if (rawInsets != null) {
                return ImeNavBarInsetsPolicy.Padding(
                    left = rawInsets.left.coerceAtLeast(0),
                    right = rawInsets.right.coerceAtLeast(0),
                    bottom = rawInsets.bottom.coerceAtLeast(0)
                )
            }
        }
        val rootInsets = imeWindow?.decorView?.rootWindowInsets ?: return ImeNavBarInsetsPolicy.Padding.ZERO
        val nav = WindowInsetsCompat.toWindowInsetsCompat(rootInsets)
            .getInsets(WindowInsetsCompat.Type.navigationBars())
        return ImeNavBarInsetsPolicy.Padding(
            left = nav.left.coerceAtLeast(0),
            right = nav.right.coerceAtLeast(0),
            bottom = nav.bottom.coerceAtLeast(0)
        )
    }

    @Suppress("DEPRECATION")
    private fun applyImeNavigationBarTheme(palette: info.genzj.yaime.theme.ThemePalette) {
        val imeWindow = window?.window ?: return
        imeWindow.navigationBarColor = palette.keyboardBackground
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            imeWindow.navigationBarDividerColor = palette.keyboardBackground
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            imeWindow.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(imeWindow, imeWindow.decorView)
            .isAppearanceLightNavigationBars = !palette.isDark
    }

    private fun handleKeyAction(action: KeyAction) {
        candidateDeleteOverlay?.dismissToastIfShowing()
        when (action) {
            is KeyAction.RimeKey -> {
                dismissQuickPaste()
                handleRimeKey(action)
            }
            is KeyAction.CommitText -> {
                dismissQuickPaste()
                if (isEmojiSearchActive) {
                    commitRimeCompositionThen {
                        appendEmojiSearchText(action.text)
                        if (action.text.length == 1 && action.text[0].isLetter()) {
                            consumeSingleShift()
                        }
                    }
                } else {
                    commitRimeCompositionThen(directTextToAppend = action.text) { appendedInline ->
                        if (!appendedInline) {
                            commitDirectTextWithPunctuationSpacing(action.text)
                        }
                        if (action.text.length == 1 && action.text[0].isLetter()) {
                            consumeSingleShift()
                        }
                    }
                }
            }
            is KeyAction.CommitPair -> {
                dismissQuickPaste()
                if (isEmojiSearchActive) {
                    commitRimeCompositionThen {
                        appendEmojiSearchText(action.open + action.close)
                    }
                } else {
                    commitRimeCompositionThen {
                        autoSpaceTracker.reset()
                        currentInputConnection?.let { ic ->
                            ic.beginBatchEdit()
                            ic.commitText(action.open, 1)
                            ic.commitText(action.close, 0)
                            ic.endBatchEdit()
                        }
                    }
                }
            }
            KeyAction.Backspace -> {
                dismissQuickPaste()
                handleBackspace()
            }
            KeyAction.Space -> {
                dismissQuickPaste()
                handleSpace()
            }
            KeyAction.Enter -> {
                dismissQuickPaste()
                handleEnter()
            }
            KeyAction.Shift -> handleShift()
            KeyAction.ToggleCapsLock -> handleToggleCapsLock()
            KeyAction.ToggleLanguage -> toggleChineseEnglish()
            is KeyAction.SwitchMode -> switchToMode(action.mode)
            KeyAction.OpenSymbols -> {
                if (isEmojiSearchActive) {
                    exitEmojiSearchMode(returnToEmojiTab = false)
                    openSymbolPanel(selectEmoji = false)
                } else {
                    commitRimeCompositionThen { openSymbolPanel(selectEmoji = false) }
                }
            }
            KeyAction.OpenEmoji -> {
                if (isEmojiSearchActive) {
                    exitEmojiSearchMode(returnToEmojiTab = true)
                } else {
                    commitRimeCompositionThen { openSymbolPanel(selectEmoji = true) }
                }
            }
            KeyAction.OpenClipboard -> {
                if (isEmojiSearchActive) {
                    exitEmojiSearchMode(returnToEmojiTab = false)
                    openClipboardPanel()
                } else {
                    commitRimeCompositionThen { openClipboardPanel() }
                }
            }
            KeyAction.OpenSettings -> openSettingsActivity()
            KeyAction.ToggleHeightResize -> setInlineResizeMode(!isResizingInline)
            KeyAction.ReturnPreviousMode -> switchToMode(previousMainMode)
            KeyAction.ClearComposition -> clearRimeComposition()
        }
    }

    private fun handleRimeKey(action: KeyAction.RimeKey) {
        if (!isEmojiSearchActive) {
            clearAutoCapSuppression()
        }
        if (EditorInputPolicy.shouldBypassRimeForKey(directCommitEnglish, currentMode, isEmojiSearchActive)) {
            autoSpaceTracker.reset()
            currentInputConnection?.commitText(action.rawChar.toString(), 1)
            consumeSingleShift()
            return
        }
        if (!isEmojiSearchActive) {
            autoSpaceTracker.reset()
            if (currentMode == InputMode.ENGLISH &&
                !currentRimeState.isComposing &&
                isEnglishQwertyMode()
            ) {
                val textBefore = currentInputConnection?.getTextBeforeCursor(
                    EnglishInlineDirectCommitPolicy.MAX_LOOKBACK,
                    0
                )
                if (EnglishInlineDirectCommitPolicy.isInsideLiteralToken(textBefore)) {
                    currentInputConnection?.commitText(action.rawChar.toString(), 1)
                    consumeSingleShift()
                    return
                }
            }
        }

        val isQwertyEn = isEnglishQwertyMode()
        val isChineseCapsEn = isChineseCapsLockEnglishMode()
        val isT9En = currentMode == InputMode.ENGLISH && !isQwertyEn
        val prevState = currentRimeState
        if (!isEmojiSearchActive && isT9En && action.rawChar in '2'..'9') {
            val transition = EnglishT9CasingPolicy.onLetterKeyPressed(
                isComposing = prevState.isComposing,
                shiftState = shiftState,
                wordCasing = t9WordCasing
            )
            t9WordCasing = transition.wordCasing
            if (transition.consumeSingleShift) {
                consumeSingleShift()
            }
        }
        val token = composingTracker.captureToken()
        serviceScope.launch {
            val result = rimeEngine.processKey(action.keyCode)
            if (!isEmojiSearchActive && !composingTracker.isUninterruptedByExternalEvent(token)) {
                return@launch
            }
            selectedPinyinFilter = PinyinCandidateFilter.retainSelectionAcrossEdit(
                previousState = prevState,
                newState = result.uiState,
                currentFilter = selectedPinyinFilter
            )
            var committedNow = false
            if (!result.committedText.isNullOrEmpty()) {
                val out = when {
                    isChineseCapsEn -> result.committedText.uppercase()
                    isQwertyEn -> result.committedText
                    else -> applyEnglishCasingIfNeeded(result.committedText)
                }
                if (!result.uiState.isComposing) {
                    t9WordCasing = ShiftState.LOWER
                }
                if (isEmojiSearchActive) {
                    appendEmojiSearchText(out)
                } else {
                    composingTracker.onComposingClearedByIme()
                    currentInputConnection?.commitText(out, 1)
                }
                committedNow = true
                consumeSingleShift()
            } else if (!result.handled) {
                if (!result.uiState.isComposing) {
                    t9WordCasing = ShiftState.LOWER
                }
                val rawOut = if (isChineseCapsEn) {
                    action.rawChar.uppercaseChar().toString()
                } else {
                    action.rawChar.toString()
                }
                if (isEmojiSearchActive) {
                    appendEmojiSearchText(rawOut)
                } else {
                    composingTracker.onComposingClearedByIme()
                    currentInputConnection?.commitText(rawOut, 1)
                }
                committedNow = true
                consumeSingleShift()
            } else if ((isQwertyEn || isChinesePinyin26Mode()) && action.rawChar.isLetter()) {
                // Single-shift in 26-key drops back to lowercase immediately after typing one letter
                consumeSingleShift()
            }
            syncInputConnectionComposing(result.uiState, committedJustNow = committedNow)
        }
    }

    private fun handleBackspace() {
        if (!isEmojiSearchActive) {
            autoSpaceTracker.reset()
            clearAutoCapSuppression()
        }
        if (currentRimeState.isComposing) {
            val prevState = currentRimeState
            val token = composingTracker.captureToken()
            serviceScope.launch {
                val result = rimeEngine.processKey(RimeEngine.KEY_BACKSPACE)
                currentRimeState = result.uiState
                if (!isEmojiSearchActive && !composingTracker.isUninterruptedByExternalEvent(token)) {
                    return@launch
                }
                selectedPinyinFilter = PinyinCandidateFilter.retainSelectionAcrossEdit(
                    previousState = prevState,
                    newState = result.uiState,
                    currentFilter = selectedPinyinFilter
                )
                syncInputConnectionComposing(result.uiState, committedJustNow = false)
                if (!result.uiState.isComposing) {
                    t9WordCasing = ShiftState.LOWER
                    setCandidateExpanded(false)
                    refreshAutoCapsIfNeeded()
                }
            }
            return
        }
        if (isEmojiSearchActive) {
            if (emojiSearchQuery.isNotEmpty()) {
                emojiSearchQuery = BackwardDeletePolicy.deleteLastCluster(emojiSearchQuery)
                refreshEmojiSearchBar(currentRimeState)
            }
            return
        }
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            val textBefore = ic.getTextBeforeCursor(BackwardDeletePolicy.MAX_LOOKBACK, 0)
            val deleteChars = BackwardDeletePolicy.computeDeleteLengthBeforeCursor(textBefore)
            if (deleteChars > 0) {
                ic.deleteSurroundingText(deleteChars, 0)
            } else {
                ic.deleteSurroundingTextInCodePoints(1, 0)
            }
        }
        refreshAutoCapsIfNeeded()
    }

    private fun handleSpace() {
        if (isSpaceCommitInFlight) return
        if (isEmojiSearchActive) {
            if (currentRimeState.isComposing) {
                val state = currentRimeState
                if (isEnglishQwertyMode() || state.candidates.isEmpty()) {
                    isSpaceCommitInFlight = true
                    serviceScope.launch {
                        try {
                            val raw = state.rawInput
                            currentRimeState = rimeEngine.clearComposition()
                            if (raw.isNotEmpty()) {
                                appendEmojiSearchText("$raw ")
                                consumeSingleShift()
                            }
                            setCandidateExpanded(false)
                        } finally {
                            isSpaceCommitInFlight = false
                        }
                    }
                    return
                }
                val targetIdx = currentSelectorState.filteredCandidates.firstOrNull()?.originalIndex
                    ?: state.highlightedIndex
                selectRimeCandidate(targetIdx, trackSpaceCommit = true)
                return
            }
            if (emojiSearchQuery.isNotEmpty() && !emojiSearchQuery.endsWith(' ')) {
                appendEmojiSearchText(" ")
            }
            return
        }
        if (currentRimeState.isComposing) {
            val state = currentRimeState
            val isChineseCapsEn = isChineseCapsLockEnglishMode()
            if (isEnglishQwertyMode() || isChineseCapsEn) {
                val token = composingTracker.captureToken()
                isSpaceCommitInFlight = true
                serviceScope.launch {
                    try {
                        val raw = if (isChineseCapsEn) state.rawInput.uppercase() else state.rawInput
                        currentRimeState = rimeEngine.clearComposition()
                        if (!composingTracker.isUninterruptedByExternalEvent(token)) return@launch
                        if (raw.isNotEmpty()) {
                            val appendSpace = EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                                committedText = raw,
                                currentMode = currentMode,
                                directCommitEnglish = directCommitEnglish,
                                isEmojiSearchActive = false
                            )
                            composingTracker.onComposingClearedByIme()
                            commitWithOptionalAutoSpace(raw, appendSpace)
                        } else {
                            clearComposingSpan()
                        }
                        setCandidateExpanded(false)
                    } finally {
                        isSpaceCommitInFlight = false
                    }
                }
                return
            }
            if (state.candidates.isEmpty()) {
                val wordCasing = effectiveEnglishCasing()
                val token = composingTracker.captureToken()
                isSpaceCommitInFlight = true
                serviceScope.launch {
                    try {
                        val raw = state.rawInput
                        currentRimeState = rimeEngine.clearComposition()
                        t9WordCasing = ShiftState.LOWER
                        if (!composingTracker.isUninterruptedByExternalEvent(token)) return@launch
                        if (raw.isNotEmpty()) {
                            val out = if (currentMode == InputMode.ENGLISH) {
                                InlineComposingPreviewPolicy.applyEnglishCasing(raw, wordCasing)
                            } else {
                                raw
                            }
                            val appendSpace = EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                                committedText = out,
                                currentMode = currentMode,
                                directCommitEnglish = directCommitEnglish,
                                isEmojiSearchActive = false
                            )
                            composingTracker.onComposingClearedByIme()
                            commitWithOptionalAutoSpace(out, appendSpace)
                            consumeSingleShift()
                        } else {
                            clearComposingSpan()
                        }
                        setCandidateExpanded(false)
                    } finally {
                        isSpaceCommitInFlight = false
                    }
                }
                return
            }
            val targetIdx = currentSelectorState.filteredCandidates.firstOrNull()?.originalIndex
                ?: state.highlightedIndex
            selectRimeCandidate(targetIdx, trackSpaceCommit = true)
            return
        }
        autoSpaceTracker.reset()
        clearAutoCapSuppression()
        currentInputConnection?.commitText(" ", 1)
        refreshAutoCapsIfNeeded()
    }

    private fun handleEnter() {
        if (!isEmojiSearchActive) {
            autoSpaceTracker.reset()
            clearAutoCapSuppression()
        }
        if (isEmojiSearchActive) {
            if (currentRimeState.isComposing) {
                val state = currentRimeState
                if (isEnglishQwertyMode() || state.candidates.isEmpty()) {
                    selectedPinyinFilter = null
                    serviceScope.launch {
                        val raw = state.rawInput
                        rimeEngine.clearComposition()
                        if (raw.isNotEmpty()) {
                            appendEmojiSearchText(raw)
                            consumeSingleShift()
                        }
                        setCandidateExpanded(false)
                    }
                } else {
                    val targetIdx = currentSelectorState.filteredCandidates.firstOrNull()?.originalIndex
                        ?: state.highlightedIndex
                    selectRimeCandidate(targetIdx)
                }
            } else {
                refreshEmojiSearchBar(currentRimeState)
            }
            return
        }
        if (currentRimeState.isComposing) {
            selectedPinyinFilter = null
            val isChineseCapsEn = isChineseCapsLockEnglishMode()
            val raw = if (isChineseCapsEn) currentRimeState.rawInput.uppercase() else currentRimeState.rawInput
            val token = composingTracker.captureToken()
            serviceScope.launch {
                rimeEngine.clearComposition()
                t9WordCasing = ShiftState.LOWER
                if (!composingTracker.isUninterruptedByExternalEvent(token)) return@launch
                if (raw.isNotEmpty()) {
                    // commitText atomically replaces any active composing span (no duplicate preview + raw)
                    composingTracker.onComposingClearedByIme()
                    currentInputConnection?.commitText(raw, 1)
                    consumeSingleShift()
                } else {
                    clearComposingSpan()
                }
                setCandidateExpanded(false)
            }
            return
        }
        val ic = currentInputConnection ?: return
        val canPerformAction = currentImeAction != EditorInfo.IME_ACTION_NONE &&
            currentImeAction != EditorInfo.IME_ACTION_UNSPECIFIED &&
            (currentInputEditorInfo?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION == 0
        if (canPerformAction) {
            ic.performEditorAction(currentImeAction)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun exitChineseCapsLockMode() {
        shiftState = ShiftState.LOWER
        isAutoShifted = false
        lastShiftTapMs = 0L
        syncRimeSchemaForCurrentMode()
        refreshKeyboardLayout()
    }

    private fun handleShift() {
        // Shift/CapsLock can only be turned on or off before Chinese composing (not during)
        if (isActiveChinesePinyin26Composing()) return
        if (isChineseCapsLockEnglishMode()) {
            if (currentRimeState.isComposing) {
                commitRimeCompositionThen { exitChineseCapsLockMode() }
            } else {
                exitChineseCapsLockMode()
            }
            return
        }
        val now = SystemClock.uptimeMillis()
        val isT9En = !isEmojiSearchActive && isEnglishT9Mode()
        if (isAutoShifted && shiftState == ShiftState.SHIFTED) {
            // Cancel auto-capitalization without accidentally escalating to CAPS_LOCK.
            shiftState = ShiftState.LOWER
            isAutoShifted = false
            lastShiftTapMs = 0L
            autoCapSuppressed = true
            autoCapSuppressedCursor = currentCursorPos
            if (isT9En) {
                t9WordCasing = EnglishT9CasingPolicy.onShiftStateChanged(
                    newShiftState = shiftState,
                    previousWordCasing = t9WordCasing,
                    isComposing = currentRimeState.isComposing
                )
            }
            refreshKeyboardLayout()
            if (isT9En && currentRimeState.isComposing) {
                renderRimeUi(currentRimeState)
                syncInputConnectionComposing(currentRimeState, committedJustNow = false)
            }
            return
        }
        shiftState = when (shiftState) {
            ShiftState.LOWER -> ShiftState.SHIFTED
            ShiftState.SHIFTED -> if (now - lastShiftTapMs <= 500L) ShiftState.CAPS_LOCK else ShiftState.LOWER
            ShiftState.CAPS_LOCK -> ShiftState.LOWER
        }
        isAutoShifted = false
        if (shiftState == ShiftState.SHIFTED) {
            clearAutoCapSuppression()
        }
        lastShiftTapMs = if (shiftState == ShiftState.CAPS_LOCK) 0L else now
        if (isT9En) {
            t9WordCasing = EnglishT9CasingPolicy.onShiftStateChanged(
                newShiftState = shiftState,
                previousWordCasing = t9WordCasing,
                isComposing = currentRimeState.isComposing
            )
        }
        syncRimeSchemaForCurrentMode()
        refreshKeyboardLayout()
        if (isT9En && currentRimeState.isComposing) {
            renderRimeUi(currentRimeState)
            syncInputConnectionComposing(currentRimeState, committedJustNow = false)
        }
    }

    private fun handleToggleCapsLock() {
        if (isActiveChinesePinyin26Composing()) return
        if (isChineseCapsLockEnglishMode()) {
            if (currentRimeState.isComposing) {
                commitRimeCompositionThen { exitChineseCapsLockMode() }
            } else {
                exitChineseCapsLockMode()
            }
            return
        }
        val isT9En = !isEmojiSearchActive && isEnglishT9Mode()
        shiftState = if (shiftState == ShiftState.CAPS_LOCK) ShiftState.LOWER else ShiftState.CAPS_LOCK
        isAutoShifted = false
        clearAutoCapSuppression()
        lastShiftTapMs = 0L
        if (isT9En) {
            t9WordCasing = EnglishT9CasingPolicy.onShiftStateChanged(
                newShiftState = shiftState,
                previousWordCasing = t9WordCasing,
                isComposing = currentRimeState.isComposing
            )
        }
        syncRimeSchemaForCurrentMode()
        refreshKeyboardLayout()
        if (isT9En && currentRimeState.isComposing) {
            renderRimeUi(currentRimeState)
            syncInputConnectionComposing(currentRimeState, committedJustNow = false)
        }
    }

    private fun consumeSingleShift() {
        if (shiftState == ShiftState.SHIFTED) {
            shiftState = ShiftState.LOWER
            isAutoShifted = false
            if (autoCapsRefreshGuard.tryRunDeferredLayoutRefresh()) {
                refreshKeyboardLayout()
            }
        }
    }

    private fun clearAutoCapSuppression() {
        autoCapSuppressed = false
        autoCapSuppressedCursor = -1
    }

    private fun refreshAutoCapsIfNeeded() {
        if (!autoCapsRefreshGuard.tryRunAutoCapsRefresh()) {
            return
        }
        val settings = preferences.current()
        if (currentMode != InputMode.ENGLISH ||
            directCommitEnglish ||
            currentEditorKind == EditorInputPolicy.EditorKind.URI ||
            isEmojiSearchActive ||
            !settings.englishAutoCapitalize
        ) {
            if (isAutoShifted) {
                isAutoShifted = false
                if (shiftState == ShiftState.SHIFTED) {
                    shiftState = ShiftState.LOWER
                    refreshKeyboardLayout()
                }
            }
            return
        }
        if (currentRimeState.isComposing || shiftState == ShiftState.CAPS_LOCK) {
            return
        }
        if (autoCapSuppressed && (autoCapSuppressedCursor < 0 || autoCapSuppressedCursor == currentCursorPos)) {
            return
        }
        val textBefore = currentInputConnection?.getTextBeforeCursor(
            EnglishAutoCapsPolicy.MAX_LOOKBACK,
            0
        )
        val shouldCap = EnglishAutoCapsPolicy.shouldAutoCapitalize(
            enabled = true,
            currentMode = currentMode,
            directCommitEnglish = directCommitEnglish,
            isEmojiSearchActive = isEmojiSearchActive,
            isComposing = currentRimeState.isComposing,
            shiftState = shiftState,
            textBeforeCursor = textBefore,
            isUriEditor = currentEditorKind == EditorInputPolicy.EditorKind.URI
        )
        if (shouldCap) {
            if (shiftState == ShiftState.LOWER) {
                shiftState = ShiftState.SHIFTED
                isAutoShifted = true
                lastShiftTapMs = 0L
                refreshKeyboardLayout()
            }
        } else if (isAutoShifted) {
            isAutoShifted = false
            if (shiftState == ShiftState.SHIFTED) {
                shiftState = ShiftState.LOWER
                refreshKeyboardLayout()
            }
        }
    }

    private fun toggleChineseEnglish() {
        commitRimeCompositionThen {
            val next = if (currentMode == InputMode.CHINESE) InputMode.ENGLISH else InputMode.CHINESE
            switchToMode(next)
        }
    }

    private fun switchToMode(mode: InputMode, rememberAsMainMode: Boolean = true) {
        val previousMode = currentMode
        val preserveAutoSpace = (previousMode == InputMode.ENGLISH && mode == InputMode.SYMBOLS) ||
            (previousMode == InputMode.SYMBOLS && mode == InputMode.ENGLISH)
        if (!preserveAutoSpace) {
            autoSpaceTracker.reset()
        }
        if (rememberAsMainMode && (mode == InputMode.CHINESE || mode == InputMode.ENGLISH)) {
            previousMainMode = mode
            wasAutoSwitchedForEditor = false
        }
        if (previousMode != mode && shiftState == ShiftState.CAPS_LOCK && previousMode == InputMode.CHINESE && mode == InputMode.ENGLISH) {
            shiftState = ShiftState.LOWER
        }
        currentMode = mode
        t9WordCasing = ShiftState.LOWER
        selectedPinyinFilter = null
        setCandidateExpanded(false)
        popupOverlay?.clear()
        clipboardPanelView?.dismissActionPopup()
        autoCapsRefreshGuard.reset()
        isSpaceCommitInFlight = false
        symbolPanelView?.cancelActiveTouches()
        clipboardPanelView?.cancelActiveTouches()
        keyboardView?.cancelActiveTouches()

        val showSymbols = mode == InputMode.SYMBOLS
        val showClipboard = mode == InputMode.CLIPBOARD
        symbolPanelView?.visibility = if (showSymbols) View.VISIBLE else View.GONE
        clipboardPanelView?.visibility = if (showClipboard) View.VISIBLE else View.GONE
        keyboardView?.visibility = if (showSymbols || showClipboard) View.GONE else View.VISIBLE

        syncRimeSchemaForCurrentMode()
        clearAutoCapSuppression()
        if (mode == InputMode.ENGLISH) {
            refreshAutoCapsIfNeeded()
        } else if (isAutoShifted) {
            isAutoShifted = false
            if (shiftState == ShiftState.SHIFTED) {
                shiftState = ShiftState.LOWER
            }
        }
        refreshKeyboardLayout()
        renderQuickPasteBar()
    }

    private fun openClipboardPanel() {
        val nowMs = System.currentTimeMillis()
        val ttlDays = preferences.current().clipboardTtlDays
        val expired = clipboardRepository.purgeExpiredActive(ttlDays, nowMs)
        if (expired.isNotEmpty()) {
            quickPasteController.onActiveEntriesRemoved(expired.map { it.text })
        }
        switchToMode(InputMode.CLIPBOARD, rememberAsMainMode = false)
        clipboardPanelView?.selectActiveTab()
        refreshClipboardPanelData()
        candidateBar?.setModeBadge("剪贴板")
    }

    private fun refreshClipboardPanelData() {
        clipboardPanelView?.submitData(
            snapshot = clipboardRepository.snapshot(),
            ttlDays = preferences.current().clipboardTtlDays
        )
    }

    private fun syncSystemClipboard() {
        val clip = clipboardRepository.readSystemClip(clipboardManager)
        val nowMs = System.currentTimeMillis()
        when (val result = quickPasteController.onSystemClipObserved(clip, nowMs)) {
            is ClipObservationResult.Accepted -> {
                clipboardRepository.recordCopy(result.text, nowMs, result.clipTimestampMs)
                renderQuickPasteBar()
                if (currentMode == InputMode.CLIPBOARD) {
                    refreshClipboardPanelData()
                }
            }
            ClipObservationResult.Duplicate, ClipObservationResult.Ignored -> Unit
        }
    }

    private fun handleQuickPasteClick() {
        val text = quickPasteController.consumeForPaste() ?: return
        hapticController.perform(HapticEvent.KEY_TAP)
        autoSpaceTracker.reset()
        currentInputConnection?.commitText(text, 1)
        renderQuickPasteBar()
    }

    private fun dismissQuickPaste() {
        if (quickPasteController.currentText != null) {
            quickPasteController.dismiss()
            renderQuickPasteBar()
        }
    }

    private fun renderQuickPasteBar() {
        val preview = quickPasteController.currentText?.let { ClipboardStore.formatQuickPastePreview(it) }
        val suppressed = currentMode == InputMode.CLIPBOARD || isEmojiSearchActive
        candidateBar?.setQuickPasteText(preview, suppressed = suppressed)
    }

    private fun isEnglishMainMode(): Boolean = previousMainMode == InputMode.ENGLISH

    private fun resolveLocalizedContext(forMode: InputMode = currentMode): Context {
        val isEnglishInputLayout = forMode == InputMode.ENGLISH ||
            (forMode != InputMode.CHINESE && isEnglishMainMode())
        return preferences.current().uiLabelLanguage.localizedContext(
            base = this,
            isEnglishInputLayout = isEnglishInputLayout
        )
    }

    private fun symbolPanelBadge(emojiTab: Boolean, resContext: Context = resolveLocalizedContext(InputMode.SYMBOLS)): String =
        resContext.getString(if (emojiTab) R.string.badge_emoji else R.string.badge_symbols)

    private fun openSymbolPanel(selectEmoji: Boolean) {
        switchToMode(InputMode.SYMBOLS, rememberAsMainMode = false)
        val sym = symbolPanelView ?: return
        val resContext = resolveLocalizedContext(InputMode.SYMBOLS)
        sym.setLocalizedContext(resContext)
        if (selectEmoji) {
            isEmojiTabActive = true
            refreshEmojiPanelData()
            sym.selectEmojiTab()
            candidateBar?.setModeBadge(symbolPanelBadge(emojiTab = true, resContext = resContext))
        } else {
            isEmojiTabActive = false
            val targetCategoryId = SymbolCatalog.defaultCategoryId(
                usesWebSymbolTab = currentEditorKind.usesWebSymbolTab,
                isEnglishMode = isEnglishMainMode()
            )
            sym.selectSymbolCategoryById(targetCategoryId)
            candidateBar?.setModeBadge(symbolPanelBadge(emojiTab = false, resContext = resContext))
        }
    }

    private fun refreshEmojiPanelData() {
        val sym = symbolPanelView ?: return
        val cat = sym.currentEmojiCategory()
        sym.submitEmojiData(
            frequentTop10 = emojiRepository.getTopFrequentEmojis(),
            category = cat,
            entries = emojiRepository.getEntriesForCategory(cat)
        )
    }

    private fun commitEmojiAndTrackFrequency(emoji: String) {
        dismissQuickPaste()
        autoSpaceTracker.reset()
        currentInputConnection?.commitText(emoji, 1)
        val updatedTop10 = emojiRepository.recordEmojiUsed(emoji)
        symbolPanelView?.updateFrequentEmojis(updatedTop10)
    }

    private fun enterEmojiSearchMode() {
        isEmojiSearchActive = true
        emojiSearchQuery = ""
        selectedPinyinFilter = null
        setInlineResizeMode(false)
        setCandidateExpanded(false)
        emojiSearchBar?.visibility = View.VISIBLE
        switchToMode(previousMainMode, rememberAsMainMode = false)
        renderQuickPasteBar()
        serviceScope.launch {
            rimeEngine.clearComposition()
            refreshEmojiSearchBar(currentRimeState)
        }
        refreshEmojiSearchBar(RimeUiState())
    }

    private fun exitEmojiSearchMode(returnToEmojiTab: Boolean) {
        if (!isEmojiSearchActive && !returnToEmojiTab) return
        isEmojiSearchActive = false
        emojiSearchQuery = ""
        selectedPinyinFilter = null
        emojiSearchBar?.visibility = View.GONE
        serviceScope.launch { rimeEngine.clearComposition() }
        if (returnToEmojiTab) {
            openSymbolPanel(selectEmoji = true)
        } else {
            refreshKeyboardLayout()
            renderQuickPasteBar()
        }
    }

    private fun clearEmojiSearchQuery() {
        emojiSearchQuery = ""
        selectedPinyinFilter = null
        serviceScope.launch {
            rimeEngine.clearComposition()
            refreshEmojiSearchBar(currentRimeState)
        }
        refreshEmojiSearchBar(RimeUiState())
    }

    private fun appendEmojiSearchText(text: String) {
        if (text.isEmpty()) return
        emojiSearchQuery += text
        refreshEmojiSearchBar(currentRimeState)
    }

    private fun handleEmojiSearchResultClick(emoji: String) {
        commitEmojiAndTrackFrequency(emoji)
        if (currentRimeState.isComposing) {
            selectedPinyinFilter = null
            serviceScope.launch {
                rimeEngine.clearComposition()
                refreshEmojiSearchBar(currentRimeState)
            }
        } else {
            refreshEmojiSearchBar(currentRimeState)
        }
    }

    private fun refreshEmojiSearchBar(state: RimeUiState) {
        val bar = emojiSearchBar ?: return
        if (!isEmojiSearchActive) return

        val committed = emojiSearchQuery.trim()
        val isQwertyEn = isEnglishQwertyMode()
        val composingDisplay = when {
            !state.isComposing -> ""
            isQwertyEn -> state.rawInput
            state.activeSchema.isChinese -> {
                state.realPinyinHint.ifEmpty { currentSelectorState.composingText.ifEmpty { state.rawInput } }
            }
            else -> state.commitPreview.ifEmpty { state.realPinyinHint.ifEmpty { state.rawInput } }
        }

        if (committed.isEmpty() && !state.isComposing) {
            bar.renderState(
                committedQuery = "",
                composingPreview = "",
                emojis = emojiRepository.getTopFrequentEmojis(),
                isDefaultSuggestions = true
            )
            return
        }

        val liveCandidates = if (state.isComposing) {
            if (isQwertyEn) {
                buildList {
                    if (state.rawInput.isNotEmpty()) add(state.rawInput)
                    state.candidates.take(6).forEach { add(it.text) }
                }
            } else {
                val rawCands = currentSelectorState.filteredCandidates.take(10).map { it.candidate.text }
                val topLen = rawCands.firstOrNull()?.length ?: 0
                if (topLen >= 2) {
                    // Exclude single-char partial prefix fallbacks (e.g. "中" when top candidate is "中国")
                    rawCands.filter { it.length >= 2 }
                } else {
                    rawCands
                }
            }
        } else {
            emptyList()
        }

        val effectiveQuery = when {
            committed.isNotEmpty() && isQwertyEn && state.rawInput.isNotEmpty() -> "$committed ${state.rawInput}"
            committed.isNotEmpty() -> committed
            isQwertyEn -> state.rawInput
            else -> ""
        }

        val matches = emojiRepository.search(effectiveQuery, liveCandidates).map { it.emoji }
        bar.renderState(
            committedQuery = emojiSearchQuery,
            composingPreview = composingDisplay,
            emojis = matches,
            isDefaultSuggestions = false
        )
    }

    private fun syncRimeSchemaForCurrentMode() {
        val settings = preferences.current()
        val targetSchema = when (currentMode) {
            InputMode.CHINESE -> when (settings.chineseMode) {
                ChineseLayoutMode.FULL_PINYIN_26 -> if (isChineseCapsLockEnglishMode()) {
                    RimeSchema.ENGLISH_QWERTY
                } else {
                    RimeSchema.FULL_PINYIN_26
                }
                ChineseLayoutMode.LUANXU_17 -> RimeSchema.LUANXU_17
            }
            InputMode.ENGLISH -> if (EditorInputPolicy.shouldUseEnglishT9(settings.englishMode, currentEditorKind.forceEnglishQwerty)) {
                RimeSchema.ENGLISH_T9
            } else {
                RimeSchema.ENGLISH_QWERTY
            }
            InputMode.NUMPAD_9, InputMode.SYMBOLS, InputMode.CLIPBOARD -> return
        }

        if (requestedRimeSchema != targetSchema || currentRimeState.activeSchema != targetSchema) {
            requestedRimeSchema = targetSchema
            serviceScope.launch {
                rimeEngine.selectSchema(targetSchema)
            }
        }
    }

    private fun selectRimeCandidate(index: Int, trackSpaceCommit: Boolean = false) {
        candidateDeleteOverlay?.dismissToastIfShowing()
        val isQwertyEn = isEnglishQwertyMode()
        val isChineseCapsEn = isChineseCapsLockEnglishMode()
        val wordCasing = effectiveEnglishCasing()
        selectedPinyinFilter = null
        val token = composingTracker.captureToken()
        if (trackSpaceCommit) {
            isSpaceCommitInFlight = true
        }
        serviceScope.launch {
            try {
                val result = rimeEngine.selectCandidate(index)
                currentRimeState = result.uiState
                if (!isEmojiSearchActive && !composingTracker.isUninterruptedByExternalEvent(token)) {
                    return@launch
                }
                var committedNow = false
                if (!result.committedText.isNullOrEmpty()) {
                    val out = when {
                        isChineseCapsEn -> result.committedText.uppercase()
                        currentMode == InputMode.ENGLISH && !isQwertyEn ->
                            InlineComposingPreviewPolicy.applyEnglishCasing(result.committedText, wordCasing)
                        else -> result.committedText
                    }
                    if (!result.uiState.isComposing) {
                        t9WordCasing = ShiftState.LOWER
                    }
                    if (isEmojiSearchActive) {
                        appendEmojiSearchText(out)
                    } else {
                        val appendSpace = EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                            committedText = out,
                            currentMode = currentMode,
                            directCommitEnglish = directCommitEnglish,
                            isEmojiSearchActive = false
                        )
                        composingTracker.onComposingClearedByIme()
                        commitWithOptionalAutoSpace(out, appendSpace)
                    }
                    committedNow = true
                    consumeSingleShift()
                }
                syncInputConnectionComposing(result.uiState, committedJustNow = committedNow)
                if (!result.uiState.isComposing) {
                    t9WordCasing = ShiftState.LOWER
                    setCandidateExpanded(false)
                }
            } finally {
                if (trackSpaceCommit) {
                    isSpaceCommitInFlight = false
                }
            }
        }
    }

    private fun deleteRimeCandidate(index: Int) {
        val token = composingTracker.captureToken()
        serviceScope.launch {
            val result = rimeEngine.deleteCandidate(index)
            if (!isEmojiSearchActive && !composingTracker.isUninterruptedByExternalEvent(token)) {
                return@launch
            }
            syncInputConnectionComposing(result.uiState, committedJustNow = false)
            if (!result.uiState.isComposing) {
                setCandidateExpanded(false)
            }
            if (result.deletedText.isNotEmpty()) {
                candidateBar?.let { bar ->
                    candidateDeleteOverlay?.showFeedbackToast(bar, result.deletedText, result.outcome)
                }
            }
        }
    }

    private fun commitRimeCompositionThen(after: () -> Unit) {
        commitRimeCompositionThen(directTextToAppend = null) { _ -> after() }
    }

    private fun commitRimeCompositionThen(
        directTextToAppend: String?,
        after: (directTextAppended: Boolean) -> Unit
    ) {
        if (!currentRimeState.isComposing) {
            after(false)
            return
        }
        val isQwertyEn = isEnglishQwertyMode()
        val isChineseCapsEn = isChineseCapsLockEnglishMode()
        val wordCasing = effectiveEnglishCasing()
        val rawSnapshot = if (isChineseCapsEn) currentRimeState.rawInput.uppercase() else currentRimeState.rawInput
        val filteredTarget = if (selectedPinyinFilter != null) {
            currentSelectorState.filteredCandidates.firstOrNull()
        } else {
            null
        }
        val confirmedPrefixSnapshot = currentSelectorState.confirmedPrefix
        val token = composingTracker.captureToken()
        selectedPinyinFilter = null

        fun commitWordWithOptionalDirectText(word: String): Boolean {
            if (isEmojiSearchActive) {
                appendEmojiSearchText(word)
                return false
            }
            val directText = directTextToAppend
            if (directText != null) {
                autoSpaceTracker.reset()
                composingTracker.onComposingClearedByIme()
                // Single atomic commitText avoids emitting an intermediate onUpdateSelection echo
                // for `word` before `directText` arrives.
                currentInputConnection?.commitText("$word$directText", 1)
                clearAutoCapSuppression()
                return true
            }
            autoSpaceTracker.reset()
            composingTracker.onComposingClearedByIme()
            currentInputConnection?.commitText(word, 1)
            clearAutoCapSuppression()
            return false
        }

        serviceScope.launch {
            var directTextAppended = false
            if (isQwertyEn || isChineseCapsEn) {
                rimeEngine.clearComposition()
                if (!isEmojiSearchActive && !composingTracker.isUninterruptedByExternalEvent(token)) {
                    return@launch
                }
                if (rawSnapshot.isNotEmpty()) {
                    directTextAppended = commitWordWithOptionalDirectText(rawSnapshot)
                } else if (!isEmojiSearchActive) {
                    clearComposingSpan()
                }
            } else if (filteredTarget != null) {
                val selResult = rimeEngine.selectCandidate(filteredTarget.originalIndex)
                if (selResult.uiState.isComposing) {
                    rimeEngine.clearComposition()
                }
                if (!isEmojiSearchActive && !composingTracker.isUninterruptedByExternalEvent(token)) {
                    return@launch
                }
                val committed = selResult.committedText?.takeIf { it.isNotEmpty() }
                    ?: (confirmedPrefixSnapshot + filteredTarget.candidate.text)
                if (committed.isNotEmpty()) {
                    val out = if (currentMode == InputMode.ENGLISH) {
                        InlineComposingPreviewPolicy.applyEnglishCasing(committed, wordCasing)
                    } else {
                        committed
                    }
                    directTextAppended = commitWordWithOptionalDirectText(out)
                    consumeSingleShift()
                } else if (!isEmojiSearchActive) {
                    clearComposingSpan()
                }
            } else {
                val committed = rimeEngine.commitCurrentComposition()
                if (!isEmojiSearchActive && !composingTracker.isUninterruptedByExternalEvent(token)) {
                    return@launch
                }
                if (!committed.isNullOrEmpty()) {
                    val out = if (currentMode == InputMode.ENGLISH) {
                        InlineComposingPreviewPolicy.applyEnglishCasing(committed, wordCasing)
                    } else {
                        committed
                    }
                    directTextAppended = commitWordWithOptionalDirectText(out)
                    consumeSingleShift()
                } else if (!isEmojiSearchActive) {
                    clearComposingSpan()
                }
            }
            t9WordCasing = ShiftState.LOWER
            setCandidateExpanded(false)
            if (directTextAppended) {
                consumeSingleShift()
            }
            after(directTextAppended)
        }
    }

    private fun clearRimeComposition() {
        autoSpaceTracker.reset()
        t9WordCasing = ShiftState.LOWER
        selectedPinyinFilter = null
        val token = composingTracker.captureToken()
        serviceScope.launch {
            rimeEngine.clearComposition()
            if (!isEmojiSearchActive && !composingTracker.isUninterruptedByExternalEvent(token)) {
                return@launch
            }
            if (!isEmojiSearchActive) {
                clearComposingSpan()
            } else {
                refreshEmojiSearchBar(currentRimeState)
            }
            setCandidateExpanded(false)
        }
    }

    private fun clearComposingSpan() {
        composingTracker.onComposingClearedByIme()
        val ic = currentInputConnection ?: return
        ic.setComposingText("", 1)
        ic.finishComposingText()
    }

    private fun resolveCurrentAutoCommitPlan(): AutoCommitPlan? {
        return InlineComposingPreviewPolicy.resolveAutoCommitPlan(
            state = currentRimeState,
            selector = currentSelectorState,
            currentMode = currentMode,
            isEnglishQwerty = isEnglishQwertyMode(),
            shiftState = effectiveEnglishCasing(),
            isEmojiSearchActive = isEmojiSearchActive,
            isChineseCapsEnglish = isChineseCapsLockEnglishMode()
        )
    }

    private fun commitWithOptionalAutoSpace(text: String, appendSpace: Boolean) {
        val out = if (appendSpace) "$text " else text
        if (appendSpace) {
            autoSpaceTracker.onAutoSpaceCommitted(out)
        } else {
            autoSpaceTracker.reset()
        }
        currentInputConnection?.commitText(out, 1)
    }

    private fun commitDirectTextWithPunctuationSpacing(text: String) {
        val ic = currentInputConnection ?: run {
            autoSpaceTracker.reset()
            return
        }
        clearAutoCapSuppression()
        val shouldRetract = autoSpaceTracker.isArmed &&
            EnglishPunctuationSpacingPolicy.shouldRetractAutoSpaceBefore(text)
        autoSpaceTracker.reset()
        if (shouldRetract) {
            ic.beginBatchEdit()
            val hasTrailingSpace = ic.getTextBeforeCursor(1, 0)?.toString() == " "
            if (hasTrailingSpace) {
                ic.deleteSurroundingText(1, 0)
            }
            ic.commitText(text, 1)
            ic.endBatchEdit()
        } else {
            ic.commitText(text, 1)
        }
    }

    private fun finalizeActiveCompositionInBackground(
        plan: AutoCommitPlan?,
        finishComposingSpan: Boolean
    ) {
        autoSpaceTracker.reset()
        if (finishComposingSpan) {
            currentInputConnection?.finishComposingText()
        }
        selectedPinyinFilter = null
        setCandidateExpanded(false)
        if (plan?.consumeSingleShift == true) {
            consumeSingleShift()
        }
        t9WordCasing = ShiftState.LOWER
        val idleState = RimeUiState(
            isReady = currentRimeState.isReady,
            isDeploying = currentRimeState.isDeploying,
            activeSchema = currentRimeState.activeSchema
        )
        currentRimeState = idleState
        renderRimeUi(idleState)
        serviceScope.launch {
            rimeEngine.finalizeCompositionForAutoCommit(
                candidateIndex = plan?.commitCandidateIndex,
                commitToLearn = plan?.commitToLearn == true
            )
        }
    }

    private fun isChinesePinyin26Mode(): Boolean {
        return currentMode == InputMode.CHINESE &&
            preferences.current().chineseMode == ChineseLayoutMode.FULL_PINYIN_26
    }

    private fun isChineseCapsLockEnglishMode(): Boolean {
        return isChinesePinyin26Mode() &&
            shiftState == ShiftState.CAPS_LOCK &&
            !isEmojiSearchActive
    }

    private fun isActiveChinesePinyin26Composing(state: RimeUiState = currentRimeState): Boolean {
        return isChinesePinyin26Mode() &&
            !isEmojiSearchActive &&
            shiftState == ShiftState.LOWER &&
            state.activeSchema == RimeSchema.FULL_PINYIN_26 &&
            state.isComposing
    }

    private fun isEnglishQwertyMode(): Boolean {
        return currentMode == InputMode.ENGLISH &&
            (currentEditorKind.forceEnglishQwerty || preferences.current().englishMode == EnglishLayoutMode.QWERTY_26)
    }

    private fun isEnglishT9Mode(): Boolean {
        return currentMode == InputMode.ENGLISH && !isEnglishQwertyMode()
    }

    private fun effectiveEnglishCasing(): ShiftState {
        return if (isEnglishT9Mode()) {
            EnglishT9CasingPolicy.resolveEffectiveCasing(shiftState, t9WordCasing)
        } else {
            shiftState
        }
    }

    private fun shouldUppercaseEnglishCandidates(): Boolean {
        if (isChineseCapsLockEnglishMode()) return true
        return EnglishT9CasingPolicy.shouldUppercaseCandidates(
            isEnglishT9 = isEnglishT9Mode(),
            isEmojiSearchActive = isEmojiSearchActive,
            effectiveCasing = effectiveEnglishCasing()
        )
    }

    private fun applyEnglishCasingIfNeeded(text: String): String {
        if (currentMode != InputMode.ENGLISH) return text
        return InlineComposingPreviewPolicy.applyEnglishCasing(text, effectiveEnglishCasing())
    }

    private fun syncInputConnectionComposing(state: RimeUiState, committedJustNow: Boolean = false) {
        if (isEmojiSearchActive) {
            refreshEmojiSearchBar(state)
            return
        }
        val ic = currentInputConnection ?: return
        if (state.isComposing) {
            val selector = PinyinCandidateFilter.compute(state, selectedPinyinFilter)
            val preview = InlineComposingPreviewPolicy.resolveInlinePreview(
                state = state,
                selector = selector,
                currentMode = currentMode,
                isEnglishQwerty = isEnglishQwertyMode(),
                shiftState = effectiveEnglishCasing(),
                isEmojiSearchActive = false,
                isChineseCapsEnglish = isChineseCapsLockEnglishMode()
            )
            if (preview != null) {
                composingTracker.onComposingWrittenByIme()
                ic.setComposingText(preview, 1)
            }
        } else if (!committedJustNow) {
            clearComposingSpan()
        }
    }

    private fun renderRimeUi(state: RimeUiState) {
        val selector = PinyinCandidateFilter.compute(state, selectedPinyinFilter)
        selectedPinyinFilter = selector.selectedPinyin
        currentSelectorState = selector
        val uppercaseCandidates = shouldUppercaseEnglishCandidates()
        candidateBar?.renderRimeState(state, selector, uppercaseCandidates)
        if (isChinesePinyin26Mode()) {
            val wantSepKey = isActiveChinesePinyin26Composing(state)
            if (wantSepKey != lastRenderedChineseComposingKey) {
                if (autoCapsRefreshGuard.tryRunDeferredLayoutRefresh()) {
                    refreshKeyboardLayout()
                }
            }
        }
        if (isEmojiSearchActive) {
            refreshEmojiSearchBar(state)
        }
        if (isCandidateExpanded) {
            if (!state.isComposing) {
                setCandidateExpanded(false)
            } else {
                expandedCandidatesView?.submit(selector.filteredCandidates, state.hasMoreCandidates, uppercaseCandidates)
            }
        }
    }

    private fun setCandidateExpanded(expanded: Boolean) {
        isCandidateExpanded = expanded && currentRimeState.isComposing
        candidateBar?.setExpanded(isCandidateExpanded)
        expandedCandidatesView?.visibility = if (isCandidateExpanded) View.VISIBLE else View.GONE
        if (isCandidateExpanded) {
            expandedCandidatesView?.submit(
                currentSelectorState.filteredCandidates,
                currentRimeState.hasMoreCandidates,
                shouldUppercaseEnglishCandidates()
            )
            keyboardView?.visibility = View.GONE
            symbolPanelView?.visibility = View.GONE
            clipboardPanelView?.dismissActionPopup()
            clipboardPanelView?.visibility = View.GONE
        } else {
            val showSymbols = currentMode == InputMode.SYMBOLS
            val showClipboard = currentMode == InputMode.CLIPBOARD
            symbolPanelView?.visibility = if (showSymbols) View.VISIBLE else View.GONE
            clipboardPanelView?.visibility = if (showClipboard) View.VISIBLE else View.GONE
            keyboardView?.visibility = if (showSymbols || showClipboard) View.GONE else View.VISIBLE
        }
    }

    private fun setInlineResizeMode(active: Boolean) {
        if (active && isEmojiSearchActive) {
            exitEmojiSearchMode(returnToEmojiTab = false)
        }
        val changed = isResizingInline != active
        isResizingInline = active
        val bar = heightResizeBar ?: return
        if (active) {
            val landscape = isLandscape()
            bar.minHeightDp = if (landscape) ImePreferences.MIN_HEIGHT_LANDSCAPE_DP else ImePreferences.MIN_HEIGHT_PORTRAIT_DP
            bar.maxHeightDp = if (landscape) ImePreferences.MAX_HEIGHT_LANDSCAPE_DP else ImePreferences.MAX_HEIGHT_PORTRAIT_DP
            bar.defaultHeightDp = if (landscape) ImePreferences.DEFAULT_HEIGHT_LANDSCAPE_DP else ImePreferences.DEFAULT_HEIGHT_PORTRAIT_DP
            bar.currentHeightDp = currentConfiguredHeightDp(preferences.current())
            bar.visibility = View.VISIBLE
        } else {
            bar.visibility = View.GONE
        }
        if (changed) {
            refreshKeyboardLayout()
        }
    }

    private fun resolveEnterLabel(resContext: Context): String {
        if (isEmojiSearchActive) return resContext.getString(R.string.key_action_search)
        val resId = when (currentImeAction) {
            EditorInfo.IME_ACTION_SEARCH -> R.string.key_action_search
            EditorInfo.IME_ACTION_SEND -> R.string.key_action_send
            EditorInfo.IME_ACTION_GO -> R.string.key_action_go
            EditorInfo.IME_ACTION_NEXT -> R.string.key_action_next
            EditorInfo.IME_ACTION_DONE -> R.string.key_action_done
            else -> R.string.key_enter
        }
        return resContext.getString(resId)
    }

    private fun refreshKeyboardLayout() {
        val kb = keyboardView ?: return
        val settings = preferences.current()
        val resContext = resolveLocalizedContext(currentMode)
        val symbolLabel = resContext.getString(R.string.key_sym)

        val enterLabel = resolveEnterLabel(resContext)

        val badge = when {
            isEmojiSearchActive -> resContext.getString(R.string.badge_emoji_search)
            isChineseCapsLockEnglishMode() -> "EN 大写"
            currentMode == InputMode.CHINESE -> "拼音"
            currentMode == InputMode.ENGLISH -> {
                val isT9 = EditorInputPolicy.shouldUseEnglishT9(settings.englishMode, currentEditorKind.forceEnglishQwerty)
                resContext.getString(if (isT9) R.string.badge_en_t9 else R.string.badge_en_qwerty)
            }
            currentMode == InputMode.NUMPAD_9 -> resContext.getString(R.string.badge_numbers)
            currentMode == InputMode.SYMBOLS -> symbolPanelBadge(isEmojiTabActive, resContext)
            currentMode == InputMode.CLIPBOARD -> "剪贴板"
            else -> "拼音"
        }
        candidateBar?.setModeBadge(badge)

        val layout = when (currentMode) {
            InputMode.CHINESE -> when (settings.chineseMode) {
                ChineseLayoutMode.FULL_PINYIN_26 -> {
                    val showSep = isActiveChinesePinyin26Composing()
                    lastRenderedChineseComposingKey = showSep
                    Pinyin26Layout.build(
                        shiftState = shiftState,
                        isChineseComposing = showSep,
                        enterLabel = enterLabel,
                        isHeightResizeActive = isResizingInline,
                        symbolLabel = symbolLabel,
                        spaceLabel = resContext.getString(R.string.key_space)
                    )
                }
                ChineseLayoutMode.LUANXU_17 -> {
                    lastRenderedChineseComposingKey = false
                    when (settings.luanxu17GridStyle) {
                        Luanxu17GridStyle.UNIFORM_6COL ->
                            Luanxu17Layouts.buildUniform6Col(
                                showFinalsHint = settings.showLuanxuFinalsHint,
                                enterLabel = enterLabel,
                                isHeightResizeActive = isResizingInline,
                                symbolLabel = symbolLabel
                            )
                        Luanxu17GridStyle.SPLIT_3X3 ->
                            Luanxu17Layouts.buildSplit3x3(
                                showFinalsHint = settings.showLuanxuFinalsHint,
                                enterLabel = enterLabel,
                                isHeightResizeActive = isResizingInline,
                                symbolLabel = symbolLabel
                            )
                    }
                }
            }
            InputMode.ENGLISH -> if (EditorInputPolicy.shouldUseEnglishT9(settings.englishMode, currentEditorKind.forceEnglishQwerty)) {
                EnglishLayouts.buildT9(
                    shiftState = shiftState,
                    enterLabel = enterLabel,
                    isHeightResizeActive = isResizingInline,
                    symbolLabel = symbolLabel
                )
            } else {
                EnglishLayouts.buildQwerty26(
                    shiftState = shiftState,
                    enterLabel = enterLabel,
                    directCommit = EditorInputPolicy.shouldUseDirectCommitEnglishLayout(
                        directCommitEnglish = directCommitEnglish,
                        isEmojiSearchActive = isEmojiSearchActive
                    ),
                    isHeightResizeActive = isResizingInline,
                    symbolLabel = symbolLabel
                )
            }
            InputMode.NUMPAD_9 -> Numpad9Layout.build(
                enterLabel = enterLabel,
                symbolLabel = symbolLabel,
                spaceLabel = resContext.getString(R.string.key_space),
                returnLabel = resContext.getString(R.string.key_back)
            )
            InputMode.SYMBOLS -> {
                symbolPanelView?.setLocalizedContext(resContext)
                return
            }
            InputMode.CLIPBOARD -> return
        }

        kb.setKeyboardLayout(layout)
    }

    private fun updateDeckHeight(heightDp: Int) {
        val deck = deckContainer ?: return
        val px = (heightDp * resources.displayMetrics.density).toInt()
        val lp = deck.layoutParams
        if (lp != null && lp.height != px) {
            lp.height = px
            deck.layoutParams = lp
            deck.requestLayout()
        }
    }

    private fun updatePopupOverlay(
        state: info.genzj.yaime.keyboard.gesture.ActiveKeyVisualState,
        keyRectInKeyboard: RectF?
    ) {
        val overlay = popupOverlay ?: return
        val kb = keyboardView ?: return
        val deck = deckContainer ?: return
        if (keyRectInKeyboard == null || state.pressedKey == null) {
            overlay.clear()
            return
        }

        // Translate key rect from KeyboardView coordinates into rootFrame/overlay coordinates
        val offsetX = deck.left + kb.left
        val offsetY = (mainColumn?.top ?: 0) + deck.top + kb.top
        val translated = RectF(
            keyRectInKeyboard.left + offsetX,
            keyRectInKeyboard.top + offsetY,
            keyRectInKeyboard.right + offsetX,
            keyRectInKeyboard.bottom + offsetY
        )

        var popupLeft = 0f
        var popupCellW = 0f
        if (state.popupCrossGeometry == null && state.popupOptions.isNotEmpty()) {
            val (l, w) = kb.computePopupHorizontalBounds(state.pressedKey, state.popupOptions.size)
            popupLeft = l + offsetX
            popupCellW = w
        }
        overlay.updateState(
            visualState = state,
            keyRectInOverlay = translated,
            popupLeft = popupLeft,
            popupCellWidth = popupCellW,
            crossOffsetX = offsetX.toFloat(),
            crossOffsetY = offsetY.toFloat()
        )
    }

    private fun openSettingsActivity() {
        val intent = Intent(this, SettingsActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        startActivity(intent)
    }

    private fun isLandscape(): Boolean {
        return resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    private fun currentConfiguredHeightDp(settings: ImeSettings): Int {
        return if (isLandscape()) settings.keyboardHeightLandscapeDp else settings.keyboardHeightPortraitDp
    }

    /**
     * Measures strictly to [contentView]'s natural height and sizes [overlayView] to match it,
     * preventing the overlay from inflating the InputMethodService window to full-screen height.
     */
    private class ImeRootContainer(context: android.content.Context) : FrameLayout(context) {
        private var contentView: View? = null
        private var overlayView: View? = null

        fun bind(content: View, overlay: View) {
            contentView = content
            overlayView = overlay
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val content = contentView
            if (content == null) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                return
            }
            measureChildWithMargins(content, widthMeasureSpec, 0, heightMeasureSpec, 0)
            val w = content.measuredWidth
            val h = content.measuredHeight
            overlayView?.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
            )
            setMeasuredDimension(w, h)
        }
    }

    companion object {
        const val PRIVATE_IME_OPTION_HEIGHT_RESIZE = "info.genzj.yaime.height_resize=1"
    }
}
