package info.genzj.yaime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import info.genzj.yaime.keyboard.gesture.CandidateDeleteGestureConfig
import info.genzj.yaime.keyboard.gesture.CandidateDeleteGestureTracker
import info.genzj.yaime.keyboard.gesture.CandidateDragAction
import info.genzj.yaime.rime.IndexedCandidate
import info.genzj.yaime.rime.PinyinSelectorState
import info.genzj.yaime.rime.RimeSchema
import info.genzj.yaime.rime.RimeUiState
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemeColorUtils
import info.genzj.yaime.theme.ThemePalette

/**
 * Dual-mode top bar above the keyboard:
 * - Idle: compact toolbar (brand title, layout badge, status text, dismiss button).
 * - Composing: top row with clickable Pinyin disambiguation pills (when ambiguous, e.g. se/me, ran/nan)
 *   or decoded real-pinyin hint + horizontal scrollable candidate strip + expand button.
 */
class CandidateBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var onCandidateClick: ((Int) -> Unit)? = null
    var onCandidateDragDeleteListener: CandidateDragDeleteListener? = null
    var onPinyinOptionClick: ((String) -> Unit)? = null
    var onExpandToggle: (() -> Unit)? = null
    var onClearClick: (() -> Unit)? = null
    var onDismissClick: (() -> Unit)? = null
    var onQuickPasteClick: (() -> Unit)? = null
    var onQuickPasteDismissClick: (() -> Unit)? = null

    private var palette = ThemeCatalog.resolveForContext(context)
    private val density = resources.displayMetrics.density

    private val idleToolbar: LinearLayout
    private val brandTitleText: TextView
    private val modeBadgeText: TextView
    private val statusText: TextView
    private val dismissButton: ChevronView

    private val composingContainer: LinearLayout
    private val confirmedPrefixText: TextView
    private val pinyinPillRecycler: RecyclerView
    private val pillTailDivider: View
    private val composingTailLayout: ComposingTailLayout
    private val pinyinHintText: TextView
    private val trailingInitialBadge: TextView
    private val clearButton: TextView
    private val candidateRecycler: RecyclerView
    private val expandDividerView: View
    private val expandButton: ChevronView
    private val quickPasteContainer: LinearLayout
    private val quickPasteChip: LinearLayout
    private val quickPasteIconText: TextView
    private val quickPasteTextView: TextView
    private val quickPasteDividerView: View
    private val quickPasteDismissButton: CloseXView
    private val dividerView: View

    private val pinyinAdapter = PinyinPillAdapter { syl -> onPinyinOptionClick?.invoke(syl) }
    private val candidateAdapter = CandidateStripAdapter(
        onClick = { origIdx -> onCandidateClick?.invoke(origIdx) },
        dragDeleteListenerProvider = { onCandidateDragDeleteListener }
    )
    private var isExpanded = false
    private var lastIsComposing = false
    private var lastIsBlockingStatus = false
    private var quickPastePreview: String? = null
    private var quickPasteSuppressed = false

    init {
        setBackgroundColor(palette.toolbarBackground)

        // --- Idle Toolbar ---
        idleToolbar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }

        brandTitleText = TextView(context).apply {
            text = "YaIME"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.primaryText)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        modeBadgeText = TextView(context).apply {
            text = "拼音"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.secondaryText)
            setPadding(dp(7), dp(2), dp(7), dp(2))
            background = makeModeBadgeBackground()
        }
        statusText = TextView(context).apply {
            text = ""
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.hintText)
            setPadding(dp(8), 0, dp(4), 0)
            ellipsize = TextUtils.TruncateAt.END
            maxLines = 1
        }

        dismissButton = ChevronView(
            context = context,
            halfWidthDp = DISMISS_CHEVRON_HALF_W_DP,
            halfHeightDp = DISMISS_CHEVRON_HALF_H_DP,
            strokeWidthDp = DISMISS_CHEVRON_STROKE_DP
        ).apply {
            strokeColor = palette.primaryText
            pressedFillColor = palette.punctStripPressed
            contentDescription = "隐藏键盘"
            isClickable = true
            isFocusable = true
            setOnClickListener { onDismissClick?.invoke() }
        }

        idleToolbar.addView(brandTitleText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        idleToolbar.addView(modeBadgeText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        idleToolbar.addView(statusText, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        idleToolbar.addView(
            dismissButton,
            LinearLayout.LayoutParams(dp(DISMISS_BUTTON_WIDTH_DP), LayoutParams.MATCH_PARENT)
        )

        // --- Composing Bar (Pinyin selector / hint row + Candidates row) ---
        composingContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = GONE
        }

        val pinyinRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(3), 0, dp(1))
        }
        confirmedPrefixText = TextView(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.primaryText)
            setPadding(dp(7), 0, dp(7), 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            maxWidth = dp(104)
            background = makeConfirmedPrefixBackground()
            visibility = GONE
        }
        pinyinPillRecycler = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = pinyinAdapter
            itemAnimator = null
            overScrollMode = OVER_SCROLL_NEVER
            visibility = GONE
        }
        pillTailDivider = View(context).apply {
            setBackgroundColor(pillDividerColor())
            visibility = GONE
        }
        pinyinHintText = TextView(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(highContrastAccentTextColor())
            setPadding(0, 0, dp(2), 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
        }
        trailingInitialBadge = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
            setTextColor(trailingInitialTextColor())
            setPadding(dp(7), 0, dp(7), 0)
            maxLines = 1
            background = makeTrailingInitialBackground()
            visibility = GONE
        }
        composingTailLayout = ComposingTailLayout(context, gapPx = dp(5), badgeVerticalInsetPx = dp(4)).apply {
            bind(pinyinHintText, trailingInitialBadge)
        }
        clearButton = TextView(context).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(palette.hintText)
            setOnClickListener { onClearClick?.invoke() }
        }
        pinyinRow.addView(
            confirmedPrefixText,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(6)
                topMargin = dp(1)
                bottomMargin = dp(1)
            }
        )
        pinyinRow.addView(
            pinyinPillRecycler,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        )
        pinyinRow.addView(
            pillTailDivider,
            LinearLayout.LayoutParams(dp(1).coerceAtLeast(1), dp(12)).apply {
                marginStart = dp(2)
                marginEnd = dp(8)
            }
        )
        pinyinRow.addView(
            composingTailLayout,
            LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        )
        pinyinRow.addView(clearButton, LinearLayout.LayoutParams(dp(44), LayoutParams.MATCH_PARENT))

        val candRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        candidateRecycler = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = candidateAdapter
            itemAnimator = null
            overScrollMode = OVER_SCROLL_NEVER
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(18))
        }
        expandDividerView = View(context).apply {
            setBackgroundColor(palette.divider)
        }
        expandButton = ChevronView(context).apply {
            strokeColor = palette.primaryText
            setOnClickListener { onExpandToggle?.invoke() }
        }
        candRow.addView(candidateRecycler, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        candRow.addView(expandDividerView, LinearLayout.LayoutParams(dp(1).coerceAtLeast(1), dp(18)))
        candRow.addView(expandButton, LinearLayout.LayoutParams(dp(44), LayoutParams.MATCH_PARENT))

        composingContainer.addView(pinyinRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(25)))
        composingContainer.addView(candRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(33)))

        // --- Quick Paste Bar (shown after copy until next input / paste / dismiss) ---
        quickPasteContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = GONE
        }
        quickPasteChip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(12), dp(6))
            background = makeQuickPasteChipBackground()
            contentDescription = "快速粘贴"
            setOnClickListener { onQuickPasteClick?.invoke() }
        }
        quickPasteIconText = TextView(context).apply {
            text = "📋"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            includeFontPadding = false
        }
        quickPasteTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
            setTextColor(palette.primaryText)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        quickPasteChip.addView(
            quickPasteIconText,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
        )
        quickPasteChip.addView(
            quickPasteTextView,
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        quickPasteDividerView = View(context).apply {
            setBackgroundColor(palette.divider)
        }
        quickPasteDismissButton = CloseXView(context).apply {
            strokeColor = palette.primaryText
            contentDescription = "关闭快速粘贴"
            setOnClickListener { onQuickPasteDismissClick?.invoke() }
        }
        quickPasteContainer.addView(
            quickPasteChip,
            LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = dp(10)
                marginEnd = dp(8)
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        )
        quickPasteContainer.addView(
            quickPasteDividerView,
            LinearLayout.LayoutParams(dp(1).coerceAtLeast(1), dp(20))
        )
        quickPasteContainer.addView(
            quickPasteDismissButton,
            LinearLayout.LayoutParams(dp(44), LayoutParams.MATCH_PARENT)
        )

        dividerView = View(context).apply {
            setBackgroundColor(palette.divider)
        }

        addView(idleToolbar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(composingContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(quickPasteContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(
            dividerView,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(1), Gravity.BOTTOM)
        )
    }

    fun applyPalette(newPalette: ThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.toolbarBackground)
        brandTitleText.setTextColor(palette.primaryText)
        modeBadgeText.setTextColor(palette.secondaryText)
        modeBadgeText.background = makeModeBadgeBackground()
        statusText.setTextColor(palette.hintText)
        dismissButton.strokeColor = palette.primaryText
        dismissButton.pressedFillColor = palette.punctStripPressed
        confirmedPrefixText.setTextColor(palette.primaryText)
        confirmedPrefixText.background = makeConfirmedPrefixBackground()
        pillTailDivider.setBackgroundColor(pillDividerColor())
        pinyinHintText.setTextColor(highContrastAccentTextColor())
        trailingInitialBadge.setTextColor(trailingInitialTextColor())
        trailingInitialBadge.background = makeTrailingInitialBackground()
        clearButton.setTextColor(palette.hintText)
        expandDividerView.setBackgroundColor(palette.divider)
        expandButton.strokeColor = palette.primaryText
        quickPasteChip.background = makeQuickPasteChipBackground()
        quickPasteTextView.setTextColor(palette.primaryText)
        quickPasteDividerView.setBackgroundColor(palette.divider)
        quickPasteDismissButton.strokeColor = palette.primaryText
        dividerView.setBackgroundColor(palette.divider)
        pinyinAdapter.palette = palette
        pinyinAdapter.notifyDataSetChanged()
        candidateAdapter.palette = palette
        candidateAdapter.notifyDataSetChanged()
    }

    fun setModeBadge(label: String) {
        modeBadgeText.text = label
    }

    fun setExpanded(expanded: Boolean) {
        isExpanded = expanded
        expandButton.expanded = expanded
    }

    fun cancelActiveCandidateDrag() {
        candidateAdapter.cancelActiveDrag()
    }

    fun setExternalDimmedCandidateIndex(originalIndex: Int?) {
        candidateAdapter.setExternalDimmedOriginalIndex(originalIndex)
    }

    fun setQuickPasteText(previewText: String?, suppressed: Boolean = false) {
        quickPastePreview = previewText?.takeIf { it.isNotEmpty() }
        quickPasteSuppressed = suppressed
        quickPasteTextView.text = quickPastePreview.orEmpty()
        updateBarModeVisibility()
    }

    fun renderRimeState(
        state: RimeUiState,
        selectorState: PinyinSelectorState,
        uppercaseCandidates: Boolean = false
    ) {
        if (state.isDeploying) {
            lastIsBlockingStatus = true
            lastIsComposing = false
            statusText.text = "正在部署词库…"
            updateBarModeVisibility()
            return
        }
        if (state.errorMessage != null && !state.isReady) {
            lastIsBlockingStatus = true
            lastIsComposing = false
            statusText.text = state.errorMessage
            updateBarModeVisibility()
            return
        }
        lastIsBlockingStatus = false
        lastIsComposing = state.isComposing
        statusText.text = ""

        if (state.isComposing) {
            val isLuanxu = state.activeSchema == RimeSchema.LUANXU_17
            val hasConfirmed = state.activeSchema.isChinese && selectorState.confirmedPrefix.isNotEmpty()
            confirmedPrefixText.visibility = if (hasConfirmed) VISIBLE else GONE
            if (hasConfirmed) {
                confirmedPrefixText.text = selectorState.confirmedPrefix
            }

            val showPills = selectorState.pinyinOptions.size >= 2
            val trailingHint = if (isLuanxu) selectorState.trailingInitialHint else null
            val tailCompletedText = when {
                !isLuanxu -> selectorState.displayHint.ifEmpty {
                    if (hasConfirmed) "" else state.rawInput
                }
                showPills -> selectorState.remainingSyllablesAfterLeading.joinToString(" ")
                else -> selectorState.completedSyllables.joinToString(" ")
                    .ifEmpty {
                        if (trailingHint.isNullOrEmpty() && !hasConfirmed) {
                            selectorState.displayHint.ifEmpty { state.rawInput }
                        } else {
                            ""
                        }
                    }
            }
            val hasTail = tailCompletedText.isNotEmpty() || !trailingHint.isNullOrEmpty()

            if (showPills) {
                pinyinPillRecycler.visibility = VISIBLE
                pinyinAdapter.submit(selectorState.pinyinOptions, selectorState.selectedPinyin)
                updatePillAndTailWeights(pillsTakeFullWidth = !hasTail)
                pillTailDivider.visibility = if (hasTail) VISIBLE else GONE
            } else {
                pinyinPillRecycler.visibility = GONE
                pillTailDivider.visibility = GONE
                updatePillAndTailWeights(pillsTakeFullWidth = false)
            }

            composingTailLayout.visibility = if (hasTail || !showPills) VISIBLE else GONE
            pinyinHintText.visibility = if (tailCompletedText.isNotEmpty()) VISIBLE else GONE
            pinyinHintText.text = tailCompletedText
            trailingInitialBadge.visibility = if (!trailingHint.isNullOrEmpty()) VISIBLE else GONE
            trailingInitialBadge.text = trailingHint.orEmpty()

            val topHighlightedPos = if (selectorState.selectedPinyin != null) {
                0
            } else {
                selectorState.filteredCandidates.indexOfFirst { it.originalIndex == state.highlightedIndex }
                    .coerceAtLeast(0)
            }
            candidateAdapter.submit(selectorState.filteredCandidates, topHighlightedPos, uppercaseCandidates)
            candidateRecycler.scrollToPosition(0)
        } else {
            confirmedPrefixText.visibility = GONE
            pillTailDivider.visibility = GONE
            trailingInitialBadge.visibility = GONE
            pinyinAdapter.submit(emptyList(), null)
            candidateAdapter.submit(emptyList(), 0, false)
        }
        updateBarModeVisibility()
    }

    private fun updateBarModeVisibility() {
        when {
            lastIsBlockingStatus -> {
                idleToolbar.visibility = VISIBLE
                composingContainer.visibility = GONE
                quickPasteContainer.visibility = GONE
            }
            lastIsComposing -> {
                idleToolbar.visibility = GONE
                composingContainer.visibility = VISIBLE
                quickPasteContainer.visibility = GONE
            }
            !quickPastePreview.isNullOrEmpty() && !quickPasteSuppressed -> {
                idleToolbar.visibility = GONE
                composingContainer.visibility = GONE
                quickPasteContainer.visibility = VISIBLE
            }
            else -> {
                idleToolbar.visibility = VISIBLE
                composingContainer.visibility = GONE
                quickPasteContainer.visibility = GONE
            }
        }
    }

    private fun updatePillAndTailWeights(pillsTakeFullWidth: Boolean) {
        val pillLp = pinyinPillRecycler.layoutParams as LinearLayout.LayoutParams
        val tailLp = composingTailLayout.layoutParams as LinearLayout.LayoutParams
        val targetPillW = if (pillsTakeFullWidth) 0 else LayoutParams.WRAP_CONTENT
        val targetPillWeight = if (pillsTakeFullWidth) 1f else 0f
        val targetTailW = if (pillsTakeFullWidth) LayoutParams.WRAP_CONTENT else 0
        val targetTailWeight = if (pillsTakeFullWidth) 0f else 1f
        if (pillLp.width != targetPillW || pillLp.weight != targetPillWeight) {
            pillLp.width = targetPillW
            pillLp.weight = targetPillWeight
            pinyinPillRecycler.layoutParams = pillLp
        }
        if (tailLp.width != targetTailW || tailLp.weight != targetTailWeight) {
            tailLp.width = targetTailW
            tailLp.weight = targetTailWeight
            composingTailLayout.layoutParams = tailLp
        }
    }

    private fun highContrastAccentTextColor(): Int = palette.accentReadable

    private fun trailingInitialTextColor(): Int = palette.accentSoftText

    private fun pillDividerColor(): Int {
        return ThemeColorUtils.withAlpha(palette.hintText, if (palette.isDark) 110 else 95)
    }

    private fun makeConfirmedPrefixBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(6).toFloat()
            setColor(if (palette.isDark) palette.normalKeyFill else palette.punctStripFill)
            setStroke(
                (0.8f * density).toInt().coerceAtLeast(1),
                palette.cardStroke
            )
        }
    }

    private fun makeTrailingInitialBackground(): GradientDrawable {
        val accent = palette.accentSoftText
        val tintFill = ThemeColorUtils.withAlpha(accent, if (palette.isDark) 42 else 22)
        val tintStroke = ThemeColorUtils.withAlpha(accent, if (palette.isDark) 115 else 85)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(6).toFloat()
            setColor(tintFill)
            setStroke((0.8f * density).toInt().coerceAtLeast(1), tintStroke)
        }
    }

    private fun makeModeBadgeBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(6).toFloat()
            setColor(palette.punctStripFill)
        }
    }

    private fun makeQuickPasteChipBackground(): GradientDrawable {
        val strokeColor = ThemeColorUtils.withAlpha(
            palette.accentKeyFill,
            if (palette.isDark) 135 else 100
        )
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(palette.normalKeyFill)
            setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
        }
    }

    private fun dp(value: Int): Int = (value * density).toInt()

    private class PinyinPillAdapter(
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<PinyinPillAdapter.VH>() {

        var palette: ThemePalette = ThemeCatalog.DEFAULT.light
        private var options: List<String> = emptyList()
        private var selected: String? = null

        fun submit(newOptions: List<String>, selectedOption: String?) {
            options = newOptions
            selected = selectedOption
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val d = parent.resources.displayMetrics.density
            val tv = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                minWidth = (44 * d).toInt()
                setPadding((11 * d).toInt(), 0, (11 * d).toInt(), 0)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ).apply {
                    marginEnd = (6 * d).toInt()
                    topMargin = (1 * d).toInt()
                    bottomMargin = (1 * d).toInt()
                }
            }
            return VH(tv)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val d = holder.textView.resources.displayMetrics.density
            val syl = options[position]
            val isActive = syl == selected
            val isDefaultLeading = selected == null && position == 0

            val defaultAccentText = palette.accentReadable
            val defaultAccentStroke = ThemeColorUtils.withAlpha(
                palette.accentKeyFill,
                if (palette.isDark) 140 else 115
            )

            holder.textView.text = syl
            holder.textView.typeface = if (isActive || isDefaultLeading) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            holder.textView.setTextColor(
                when {
                    isActive -> palette.accentText
                    isDefaultLeading -> defaultAccentText
                    else -> palette.primaryText
                }
            )
            holder.textView.background = GradientDrawable().apply {
                cornerRadius = 10f * d
                setColor(if (isActive) palette.accentKeyFill else palette.normalKeyFill)
                setStroke(
                    (if (isDefaultLeading) 1.0f else 0.8f).let { (it * d).toInt().coerceAtLeast(1) },
                    when {
                        isActive -> palette.accentKeyFill
                        isDefaultLeading -> defaultAccentStroke
                        else -> palette.keyStroke
                    }
                )
            }
            holder.textView.setOnClickListener { onClick(syl) }
        }

        override fun getItemCount(): Int = options.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)
    }

    private class CandidateStripAdapter(
        private val onClick: (Int) -> Unit,
        private val dragDeleteListenerProvider: () -> CandidateDragDeleteListener?
    ) : RecyclerView.Adapter<CandidateStripAdapter.VH>() {

        var palette: ThemePalette = ThemeCatalog.DEFAULT.light
        private var items: List<IndexedCandidate> = emptyList()
        private var highlightedPos: Int = 0
        private var uppercaseLabels: Boolean = false
        private var externalDimmedOriginalIndex: Int? = null
        private var activeView: View? = null
        private var activeTracker: CandidateDeleteGestureTracker? = null
        private var activeLongPressRunnable: Runnable? = null

        fun submit(
            newItems: List<IndexedCandidate>,
            highlightedPosition: Int,
            uppercaseLabels: Boolean = false
        ) {
            cancelActiveDrag()
            externalDimmedOriginalIndex = null
            items = newItems
            highlightedPos = highlightedPosition
            this.uppercaseLabels = uppercaseLabels
            notifyDataSetChanged()
        }

        fun setExternalDimmedOriginalIndex(originalIndex: Int?) {
            if (externalDimmedOriginalIndex == originalIndex) return
            externalDimmedOriginalIndex = originalIndex
            notifyDataSetChanged()
        }

        fun cancelActiveDrag() {
            val view = activeView
            val runnable = activeLongPressRunnable
            if (view != null && runnable != null) {
                view.removeCallbacks(runnable)
            }
            view?.alpha = 1f
            view?.parent?.requestDisallowInterceptTouchEvent(false)
            val action = activeTracker?.onCancel()
            activeView = null
            activeTracker = null
            activeLongPressRunnable = null
            if (action is CandidateDragAction.DragCancelled) {
                dragDeleteListenerProvider()?.onCandidateDragCancelled()
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val d = parent.resources.displayMetrics.density
            val tv = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                setPadding((13 * d).toInt(), 0, (13 * d).toInt(), 0)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            return VH(tv)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val tv = holder.textView
            tv.alpha = if (externalDimmedOriginalIndex == item.originalIndex) 0.32f else 1f
            tv.text = if (uppercaseLabels) item.candidate.text.uppercase() else item.candidate.text
            val isTop = position == highlightedPos
            tv.setTextColor(if (isTop) palette.accentReadable else palette.primaryText)
            tv.typeface = if (isTop) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

            val d = tv.resources.displayMetrics.density
            val touchSlop = ViewConfiguration.get(tv.context).scaledTouchSlop.toFloat().coerceAtLeast(6f * d)
            val tracker = CandidateDeleteGestureTracker(
                CandidateDeleteGestureConfig(
                    touchSlopPx = touchSlop,
                    // Guaranteed strictly < touchSlop * verticalDominanceRatio so upward drags engage
                    // before horizontal RecyclerView can intercept slightly diagonal drags.
                    immediateDragUpThresholdPx = touchSlop * 1.1f,
                    verticalDominanceRatio = 1.25f,
                    dropZoneDisarmHysteresisPx = 10f * d,
                    allowImmediateUpDrag = true
                )
            )
            val longPressRunnable = Runnable {
                val listener = dragDeleteListenerProvider() ?: return@Runnable
                val action = tracker.onLongPressTimeout(listener.getDropZoneArmRawY())
                if (action is CandidateDragAction.DragStarted) {
                    tv.parent?.requestDisallowInterceptTouchEvent(true)
                    tv.alpha = 0.32f
                    listener.onCandidateDragStarted(
                        originalIndex = action.candidateIndex,
                        candidateText = action.candidateText,
                        rawX = action.rawX,
                        rawY = action.rawY,
                        isArmed = action.isArmed
                    )
                }
            }

            tv.setOnTouchListener { v, event ->
                val listener = dragDeleteListenerProvider()
                if (listener == null) {
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        onClick(item.originalIndex)
                    }
                    return@setOnTouchListener true
                }
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        cancelActiveDrag()
                        activeView = v
                        activeTracker = tracker
                        activeLongPressRunnable = longPressRunnable
                        tracker.onDown(item.originalIndex, item.candidate.text, event.rawX, event.rawY)
                        v.postDelayed(longPressRunnable, LONG_PRESS_DRAG_TIMEOUT_MS)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        when (val action = tracker.onMove(event.rawX, event.rawY, listener.getDropZoneArmRawY())) {
                            CandidateDragAction.CancelPending -> {
                                v.removeCallbacks(longPressRunnable)
                            }
                            is CandidateDragAction.DragStarted -> {
                                v.removeCallbacks(longPressRunnable)
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                                v.alpha = 0.32f
                                listener.onCandidateDragStarted(
                                    originalIndex = action.candidateIndex,
                                    candidateText = action.candidateText,
                                    rawX = action.rawX,
                                    rawY = action.rawY,
                                    isArmed = action.isArmed
                                )
                            }
                            is CandidateDragAction.DragMoved -> {
                                listener.onCandidateDragMoved(
                                    rawX = action.rawX,
                                    rawY = action.rawY,
                                    isArmed = action.isArmed,
                                    armedChanged = action.armedChanged
                                )
                            }
                            else -> Unit
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        v.removeCallbacks(longPressRunnable)
                        v.alpha = 1f
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        if (activeView === v) {
                            activeView = null
                            activeTracker = null
                            activeLongPressRunnable = null
                        }
                        when (val action = tracker.onUp(event.rawX, event.rawY, listener.getDropZoneArmRawY())) {
                            is CandidateDragAction.Tap -> onClick(action.candidateIndex)
                            is CandidateDragAction.ConfirmDelete -> {
                                listener.onCandidateDeleteConfirmed(action.candidateIndex, action.candidateText)
                            }
                            CandidateDragAction.DragCancelled -> listener.onCandidateDragCancelled()
                            else -> Unit
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        v.removeCallbacks(longPressRunnable)
                        v.alpha = 1f
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        if (activeView === v) {
                            activeView = null
                            activeTracker = null
                            activeLongPressRunnable = null
                        }
                        if (tracker.onCancel() is CandidateDragAction.DragCancelled) {
                            listener.onCandidateDragCancelled()
                        }
                        true
                    }
                    else -> false
                }
            }
        }

        override fun getItemCount(): Int = items.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)

        companion object {
            private const val LONG_PRESS_DRAG_TIMEOUT_MS = 260L
        }
    }

    /**
     * Lays out `[completedSyllablesText] [trailingInitialBadge]` horizontally so the pending
     * initial badge sits snugly right after completed syllables and is never pushed off-screen
     * even when the completed syllables string is long (completed text ellipsizes from START).
     */
    private class ComposingTailLayout(
        context: Context,
        private val gapPx: Int,
        private val badgeVerticalInsetPx: Int
    ) : ViewGroup(context) {
        private lateinit var hintView: View
        private lateinit var badgeView: View

        fun bind(hint: View, badge: View) {
            hintView = hint
            badgeView = badge
            addView(hint)
            addView(badge)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val totalW = MeasureSpec.getSize(widthMeasureSpec)
            val totalH = MeasureSpec.getSize(heightMeasureSpec)
            val hMode = MeasureSpec.getMode(heightMeasureSpec)
            val badgeH = (totalH - badgeVerticalInsetPx).coerceAtLeast(0)

            var badgeW = 0
            if (badgeView.visibility != GONE) {
                badgeView.measure(
                    MeasureSpec.makeMeasureSpec(totalW, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(badgeH, MeasureSpec.EXACTLY)
                )
                badgeW = badgeView.measuredWidth
            }

            var hintW = 0
            if (hintView.visibility != GONE) {
                val reserved = if (badgeW > 0) badgeW + gapPx else 0
                val availForHint = (totalW - reserved).coerceAtLeast(0)
                hintView.measure(
                    MeasureSpec.makeMeasureSpec(availForHint, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(totalH, if (hMode == MeasureSpec.EXACTLY) MeasureSpec.EXACTLY else MeasureSpec.AT_MOST)
                )
                hintW = hintView.measuredWidth
            }

            val desiredW = when {
                hintW > 0 && badgeW > 0 -> hintW + gapPx + badgeW
                hintW > 0 -> hintW
                else -> badgeW
            }
            val finalW = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) totalW else desiredW.coerceAtMost(totalW)
            setMeasuredDimension(finalW, totalH)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val h = b - t
            var x = 0
            if (hintView.visibility != GONE) {
                val top = (h - hintView.measuredHeight) / 2
                hintView.layout(x, top, x + hintView.measuredWidth, top + hintView.measuredHeight)
                x += hintView.measuredWidth
                if (badgeView.visibility != GONE) {
                    x += gapPx
                }
            }
            if (badgeView.visibility != GONE) {
                val top = (h - badgeView.measuredHeight) / 2
                badgeView.layout(x, top, x + badgeView.measuredWidth, top + badgeView.measuredHeight)
            }
        }
    }

    /**
     * Crisp, optically centered chevron for the idle toolbar dismiss button and the
     * expand/collapse candidate grid button, avoiding Unicode glyph baseline droop (`U+2304`).
     */
    private class ChevronView(
        context: Context,
        private val halfWidthDp: Float = 5.5f,
        private val halfHeightDp: Float = 3.0f,
        private val strokeWidthDp: Float = 1.8f
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private val path = Path()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeWidthDp * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.TRANSPARENT
        }

        var strokeColor: Int = Color.BLACK
            set(value) {
                field = value
                paint.color = value
                invalidate()
            }

        var pressedFillColor: Int = Color.TRANSPARENT
            set(value) {
                field = value
                pressedPaint.color = value
                invalidate()
            }

        var expanded: Boolean = false
            set(value) {
                field = value
                invalidate()
            }

        override fun drawableStateChanged() {
            super.drawableStateChanged()
            if (pressedFillColor != Color.TRANSPARENT) {
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width * 0.5f
            val cy = height * 0.5f
            if (isPressed && pressedFillColor != Color.TRANSPARENT) {
                val radius = (minOf(width, height) * 0.5f - 6f * density).coerceAtLeast(14f * density)
                canvas.drawCircle(cx, cy, radius, pressedPaint)
            }
            val halfW = halfWidthDp * density
            val halfH = halfHeightDp * density
            path.reset()
            if (expanded) {
                path.moveTo(cx - halfW, cy + halfH)
                path.lineTo(cx, cy - halfH)
                path.lineTo(cx + halfW, cy + halfH)
            } else {
                path.moveTo(cx - halfW, cy - halfH)
                path.lineTo(cx, cy + halfH)
                path.lineTo(cx + halfW, cy - halfH)
            }
            canvas.drawPath(path, paint)
        }
    }

    /**
     * Crisp, optically centered close `X` icon matching [ChevronView]'s stroke weight and position
     * for dismissing the Quick Paste bar.
     */
    private class CloseXView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        var strokeColor: Int = Color.BLACK
            set(value) {
                field = value
                paint.color = value
                invalidate()
            }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width * 0.5f
            val cy = height * 0.5f
            val half = 5.0f * density
            canvas.drawLine(cx - half, cy - half, cx + half, cy + half, paint)
            canvas.drawLine(cx + half, cy - half, cx - half, cy + half, paint)
        }
    }

    companion object {
        const val BAR_HEIGHT_DP = 58
        const val DISMISS_BUTTON_WIDTH_DP = 48
        private const val DISMISS_CHEVRON_HALF_W_DP = 6.5f
        private const val DISMISS_CHEVRON_HALF_H_DP = 3.5f
        private const val DISMISS_CHEVRON_STROKE_DP = 2.0f
    }
}
