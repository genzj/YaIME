package info.genzj.yaime.ui

import android.content.Context
import android.graphics.Typeface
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
import info.genzj.yaime.rime.RimeCandidate
import info.genzj.yaime.rime.RimeUiState

/**
 * Dual-mode top bar above the keyboard:
 * - Idle: compact toolbar (layout badge, live height resize button, settings button, dismiss button).
 * - Composing: real-pinyin hint strip (requirement 2.3) + horizontal scrollable candidate bar + expand button.
 */
class CandidateBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var onCandidateClick: ((Int) -> Unit)? = null
    var onExpandToggle: (() -> Unit)? = null
    var onClearClick: (() -> Unit)? = null
    var onResizeClick: (() -> Unit)? = null
    var onSettingsClick: (() -> Unit)? = null
    var onDismissClick: (() -> Unit)? = null

    private var palette = KeyboardThemePalette.forContext(context)
    private val density = resources.displayMetrics.density

    private val idleToolbar: LinearLayout
    private val modeBadgeText: TextView
    private val statusText: TextView

    private val composingContainer: LinearLayout
    private val pinyinHintText: TextView
    private val clearButton: TextView
    private val candidateRecycler: RecyclerView
    private val expandButton: TextView
    private val dividerView: View

    private val adapter = CandidateStripAdapter { index -> onCandidateClick?.invoke(index) }
    private var isExpanded = false

    init {
        setBackgroundColor(palette.toolbarBackground)

        // --- Idle Toolbar ---
        idleToolbar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
        }

        modeBadgeText = TextView(context).apply {
            text = "乱序17"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.primaryText)
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        statusText = TextView(context).apply {
            text = ""
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.hintText)
            ellipsize = TextUtils.TruncateAt.END
            maxLines = 1
        }

        val resizeBtn = makeToolbarButton("↕ 高度") { onResizeClick?.invoke() }
        val settingsBtn = makeToolbarButton("⚙") { onSettingsClick?.invoke() }
        val dismissBtn = makeToolbarButton("⌄") { onDismissClick?.invoke() }

        idleToolbar.addView(modeBadgeText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        idleToolbar.addView(statusText, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        idleToolbar.addView(resizeBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        idleToolbar.addView(settingsBtn, LinearLayout.LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        idleToolbar.addView(dismissBtn, LinearLayout.LayoutParams(dp(42), LayoutParams.MATCH_PARENT))

        // --- Composing Bar (Real Pinyin line + Candidates row) ---
        composingContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = GONE
        }

        val pinyinRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(2), dp(6), 0)
        }
        pinyinHintText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setTextColor(palette.accentKeyFill)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
        }
        clearButton = TextView(context).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.hintText)
            setPadding(dp(10), dp(1), dp(10), dp(1))
            setOnClickListener { onClearClick?.invoke() }
        }
        pinyinRow.addView(pinyinHintText, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        pinyinRow.addView(clearButton, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        val candRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        candidateRecycler = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = this@CandidateBarView.adapter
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

        composingContainer.addView(pinyinRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(18)))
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
        modeBadgeText.setTextColor(palette.primaryText)
        statusText.setTextColor(palette.hintText)
        pinyinHintText.setTextColor(palette.accentKeyFill)
        clearButton.setTextColor(palette.hintText)
        expandButton.setTextColor(palette.primaryText)
        dividerView.setBackgroundColor(palette.divider)
        adapter.palette = palette
        adapter.notifyDataSetChanged()
    }

    fun setModeBadge(label: String) {
        modeBadgeText.text = label
    }

    fun setExpanded(expanded: Boolean) {
        isExpanded = expanded
        expandButton.text = if (expanded) "⌃" else "⌄"
    }

    fun renderRimeState(state: RimeUiState) {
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
            pinyinHintText.text = state.realPinyinHint.ifEmpty { state.rawInput }
            adapter.submit(state.candidates, state.highlightedIndex)
            candidateRecycler.scrollToPosition(0)
        } else {
            idleToolbar.visibility = VISIBLE
            composingContainer.visibility = GONE
            adapter.submit(emptyList(), 0)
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

    private class CandidateStripAdapter(
        private val onClick: (Int) -> Unit
    ) : RecyclerView.Adapter<CandidateStripAdapter.VH>() {

        var palette: KeyboardThemePalette = KeyboardThemePalette.LIGHT
        private var items: List<RimeCandidate> = emptyList()
        private var highlighted: Int = 0

        fun submit(newItems: List<RimeCandidate>, highlightedIdx: Int) {
            items = newItems
            highlighted = highlightedIdx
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
            holder.textView.text = item.text
            val isTop = position == highlighted
            holder.textView.setTextColor(if (isTop) palette.accentKeyFill else palette.primaryText)
            holder.textView.typeface = if (isTop) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            holder.textView.setOnClickListener { onClick(position) }
        }

        override fun getItemCount(): Int = items.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)
    }
}
