package info.genzj.yaime.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import info.genzj.yaime.rime.IndexedCandidate
import info.genzj.yaime.rime.PinyinSelectorState
import info.genzj.yaime.rime.RimeUiState

/**
 * Dual-mode top bar above the keyboard:
 * - Idle: compact toolbar (layout badge, live height resize button, settings button, dismiss button).
 * - Composing: top row with clickable Pinyin disambiguation pills (when ambiguous, e.g. se/me, ran/nan)
 *   or decoded real-pinyin hint + horizontal scrollable candidate strip + expand button.
 */
class CandidateBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var onCandidateClick: ((Int) -> Unit)? = null
    var onPinyinOptionClick: ((String) -> Unit)? = null
    var onExpandToggle: (() -> Unit)? = null
    var onClearClick: (() -> Unit)? = null
    var onResizeClick: (() -> Unit)? = null
    var onSettingsClick: (() -> Unit)? = null
    var onDismissClick: (() -> Unit)? = null

    private var palette = KeyboardThemePalette.forContext(context)
    private val density = resources.displayMetrics.density

    private val idleToolbar: LinearLayout
    private val brandTitleText: TextView
    private val modeBadgeText: TextView
    private val statusText: TextView

    private val composingContainer: LinearLayout
    private val pinyinHintText: TextView
    private val pinyinPillRecycler: RecyclerView
    private val clearButton: TextView
    private val candidateRecycler: RecyclerView
    private val expandButton: TextView
    private val dividerView: View

    private val pinyinAdapter = PinyinPillAdapter { syl -> onPinyinOptionClick?.invoke(syl) }
    private val candidateAdapter = CandidateStripAdapter { origIdx -> onCandidateClick?.invoke(origIdx) }
    private var isExpanded = false

    init {
        setBackgroundColor(palette.toolbarBackground)

        // --- Idle Toolbar ---
        idleToolbar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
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

        val resizeBtn = makeToolbarButton("↕ 高度") { onResizeClick?.invoke() }
        val settingsBtn = makeToolbarButton("⚙") { onSettingsClick?.invoke() }
        val dismissBtn = makeToolbarButton("⌄") { onDismissClick?.invoke() }

        idleToolbar.addView(brandTitleText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        idleToolbar.addView(modeBadgeText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        idleToolbar.addView(statusText, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        idleToolbar.addView(resizeBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        idleToolbar.addView(settingsBtn, LinearLayout.LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        idleToolbar.addView(dismissBtn, LinearLayout.LayoutParams(dp(42), LayoutParams.MATCH_PARENT))

        // --- Composing Bar (Pinyin selector / hint row + Candidates row) ---
        composingContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = GONE
        }

        val pinyinRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(4), 0)
        }
        pinyinHintText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(palette.accentKeyFill)
            setPadding(dp(4), 0, dp(4), 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
        }
        pinyinPillRecycler = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = pinyinAdapter
            itemAnimator = null
            overScrollMode = OVER_SCROLL_NEVER
            visibility = GONE
        }
        clearButton = TextView(context).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.hintText)
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener { onClearClick?.invoke() }
        }
        pinyinRow.addView(pinyinHintText, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        pinyinRow.addView(pinyinPillRecycler, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        pinyinRow.addView(clearButton, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))

        val candRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        candidateRecycler = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = candidateAdapter
            itemAnimator = null
            overScrollMode = OVER_SCROLL_NEVER
        }
        expandButton = TextView(context).apply {
            text = "⌄"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(palette.primaryText)
            setOnClickListener { onExpandToggle?.invoke() }
        }
        candRow.addView(candidateRecycler, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        candRow.addView(expandButton, LinearLayout.LayoutParams(dp(44), LayoutParams.MATCH_PARENT))

        composingContainer.addView(pinyinRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(24)))
        composingContainer.addView(candRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(34)))

        dividerView = View(context).apply {
            setBackgroundColor(palette.divider)
        }

        addView(idleToolbar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(composingContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(
            dividerView,
            LayoutParams(LayoutParams.MATCH_PARENT, dp(1), Gravity.BOTTOM)
        )
    }

    fun applyPalette(newPalette: KeyboardThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.toolbarBackground)
        brandTitleText.setTextColor(palette.primaryText)
        modeBadgeText.setTextColor(palette.secondaryText)
        modeBadgeText.background = makeModeBadgeBackground()
        statusText.setTextColor(palette.hintText)
        pinyinHintText.setTextColor(palette.accentKeyFill)
        clearButton.setTextColor(palette.hintText)
        expandButton.setTextColor(palette.primaryText)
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
        expandButton.text = if (expanded) "⌃" else "⌄"
    }

    fun renderRimeState(state: RimeUiState, selectorState: PinyinSelectorState) {
        if (state.isDeploying) {
            idleToolbar.visibility = VISIBLE
            composingContainer.visibility = GONE
            statusText.text = "正在部署词库…"
            return
        }
        if (state.errorMessage != null && !state.isReady) {
            idleToolbar.visibility = VISIBLE
            composingContainer.visibility = GONE
            statusText.text = state.errorMessage
            return
        }
        statusText.text = ""

        if (state.isComposing) {
            idleToolbar.visibility = GONE
            composingContainer.visibility = VISIBLE
            if (selectorState.pinyinOptions.size >= 2) {
                pinyinHintText.visibility = GONE
                pinyinPillRecycler.visibility = VISIBLE
                pinyinAdapter.submit(selectorState.pinyinOptions, selectorState.selectedPinyin)
            } else {
                pinyinPillRecycler.visibility = GONE
                pinyinHintText.visibility = VISIBLE
                pinyinHintText.text = selectorState.displayHint.ifEmpty { state.rawInput }
            }
            val topHighlightedPos = if (selectorState.selectedPinyin != null) {
                0
            } else {
                selectorState.filteredCandidates.indexOfFirst { it.originalIndex == state.highlightedIndex }
                    .coerceAtLeast(0)
            }
            candidateAdapter.submit(selectorState.filteredCandidates, topHighlightedPos)
            candidateRecycler.scrollToPosition(0)
        } else {
            idleToolbar.visibility = VISIBLE
            composingContainer.visibility = GONE
            pinyinAdapter.submit(emptyList(), null)
            candidateAdapter.submit(emptyList(), 0)
        }
    }

    private fun makeModeBadgeBackground(): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(6).toFloat()
            setColor(palette.punctStripFill)
        }
    }

    private fun makeToolbarButton(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(palette.secondaryText)
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int = (value * density).toInt()

    private class PinyinPillAdapter(
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<PinyinPillAdapter.VH>() {

        var palette: KeyboardThemePalette = KeyboardThemePalette.LIGHT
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

            holder.textView.text = syl
            holder.textView.typeface = if (isActive || isDefaultLeading) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            holder.textView.setTextColor(
                when {
                    isActive -> palette.accentText
                    isDefaultLeading -> palette.accentKeyFill
                    else -> palette.primaryText
                }
            )
            holder.textView.background = GradientDrawable().apply {
                cornerRadius = 10f * d
                setColor(if (isActive) palette.accentKeyFill else palette.normalKeyFill)
                setStroke((0.8f * d).toInt().coerceAtLeast(1), if (isActive) palette.accentKeyFill else palette.keyStroke)
            }
            holder.textView.setOnClickListener { onClick(syl) }
        }

        override fun getItemCount(): Int = options.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)
    }

    private class CandidateStripAdapter(
        private val onClick: (Int) -> Unit
    ) : RecyclerView.Adapter<CandidateStripAdapter.VH>() {

        var palette: KeyboardThemePalette = KeyboardThemePalette.LIGHT
        private var items: List<IndexedCandidate> = emptyList()
        private var highlightedPos: Int = 0

        fun submit(newItems: List<IndexedCandidate>, highlightedPosition: Int) {
            items = newItems
            highlightedPos = highlightedPosition
            notifyDataSetChanged()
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

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.textView.text = item.candidate.text
            val isTop = position == highlightedPos
            holder.textView.setTextColor(if (isTop) palette.accentKeyFill else palette.primaryText)
            holder.textView.typeface = if (isTop) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            holder.textView.setOnClickListener { onClick(item.originalIndex) }
        }

        override fun getItemCount(): Int = items.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)
    }

    companion object {
        const val BAR_HEIGHT_DP = 58
    }
}
