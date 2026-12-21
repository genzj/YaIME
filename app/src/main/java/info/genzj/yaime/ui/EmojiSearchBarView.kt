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
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette

/**
 * Inline Emoji Search bar shown above [CandidateBarView] while the user types Chinese or English
 * queries using YaIME's own keyboard without losing focus from the host app's editor.
 */
class EmojiSearchBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onBackClick: (() -> Unit)? = null
    var onClearClick: (() -> Unit)? = null
    var onEmojiClick: ((String) -> Unit)? = null

    private var palette = ThemeCatalog.resolveForContext(context)
    private var lastCombinedQuery: String = ""
    private val density = resources.displayMetrics.density

    private val backButton: TextView
    private val searchBoxContainer: LinearLayout
    private val searchIconText: TextView
    private val queryTextView: TextView
    private val clearButton: TextView
    private val resultsRecycler: RecyclerView
    private val emptyHintText: TextView
    private val dividerView: View

    private val resultsAdapter = EmojiResultAdapter { emoji ->
        onEmojiClick?.invoke(emoji)
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.toolbarBackground)

        // Row 1 (40dp): [ ← ] [ 🔍  query text  ✕ ]
        val queryRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(8), dp(4))
        }

        backButton = TextView(context).apply {
            text = "←"
            contentDescription = "返回表情面板"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { onBackClick?.invoke() }
        }

        searchBoxContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(6), 0)
        }

        searchIconText = TextView(context).apply {
            text = "🔍"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, 0, dp(6), 0)
        }

        queryTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            gravity = Gravity.CENTER_VERTICAL
        }

        clearButton = TextView(context).apply {
            text = "✕"
            contentDescription = "清空搜索"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(6), 0, dp(6), 0)
            visibility = GONE
            setOnClickListener { onClearClick?.invoke() }
        }

        searchBoxContainer.addView(searchIconText, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        searchBoxContainer.addView(queryTextView, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        searchBoxContainer.addView(clearButton, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))

        queryRow.addView(backButton, LayoutParams(dp(40), LayoutParams.MATCH_PARENT))
        queryRow.addView(searchBoxContainer, LayoutParams(0, dp(32), 1f))
        addView(queryRow, LayoutParams(LayoutParams.MATCH_PARENT, dp(QUERY_ROW_HEIGHT_DP)))

        // Row 2 (48dp): Horizontal scrollable emoji results strip
        val resultsFrame = FrameLayout(context)
        resultsRecycler = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = resultsAdapter
            itemAnimator = null
            overScrollMode = OVER_SCROLL_NEVER
            setPadding(dp(6), dp(3), dp(6), dp(3))
            clipToPadding = false
        }
        emptyHintText = TextView(context).apply {
            text = "未找到相关表情"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            visibility = GONE
        }
        resultsFrame.addView(resultsRecycler, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        resultsFrame.addView(emptyHintText, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(resultsFrame, LayoutParams(LayoutParams.MATCH_PARENT, dp(RESULTS_ROW_HEIGHT_DP)))

        dividerView = View(context)
        addView(dividerView, LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))

        applyPalette(palette)
        renderState(committedQuery = "", composingPreview = "", emojis = emptyList(), isDefaultSuggestions = true)
    }

    fun applyPalette(newPalette: ThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.toolbarBackground)
        backButton.setTextColor(palette.primaryText)
        queryTextView.setTextColor(if (lastCombinedQuery.isEmpty()) palette.hintText else palette.primaryText)
        clearButton.setTextColor(palette.hintText)
        emptyHintText.setTextColor(palette.hintText)
        dividerView.setBackgroundColor(palette.divider)
        searchBoxContainer.background = GradientDrawable().apply {
            cornerRadius = 16f * density
            setColor(palette.normalKeyFill)
            setStroke((1.2f * density).toInt().coerceAtLeast(1), palette.accentKeyFill)
        }
        resultsAdapter.palette = palette
        resultsAdapter.notifyDataSetChanged()
    }

    fun renderState(
        committedQuery: String,
        composingPreview: String,
        emojis: List<String>,
        isDefaultSuggestions: Boolean
    ) {
        val combined = buildString {
            append(committedQuery)
            if (composingPreview.isNotEmpty()) {
                if (committedQuery.isNotEmpty() && !committedQuery.endsWith(' ')) {
                    append(' ')
                }
                append(composingPreview)
            }
        }

        lastCombinedQuery = combined
        if (combined.isEmpty()) {
            queryTextView.text = "搜索表情（中文 / 英文）"
            queryTextView.setTextColor(palette.hintText)
            clearButton.visibility = GONE
        } else {
            queryTextView.text = "$combined▏"
            queryTextView.setTextColor(palette.primaryText)
            clearButton.visibility = VISIBLE
        }

        resultsAdapter.submit(emojis)
        if (emojis.isEmpty() && !isDefaultSuggestions) {
            resultsRecycler.visibility = GONE
            emptyHintText.visibility = VISIBLE
        } else {
            resultsRecycler.visibility = VISIBLE
            emptyHintText.visibility = GONE
            if (emojis.isNotEmpty()) {
                resultsRecycler.scrollToPosition(0)
            }
        }
    }

    private fun dp(v: Int): Int = (v * density).toInt()

    private class EmojiResultAdapter(
        private val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<EmojiResultAdapter.VH>() {

        var palette: ThemePalette = ThemeCatalog.DEFAULT.light
        private var items: List<String> = emptyList()

        fun submit(newItems: List<String>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val d = parent.resources.displayMetrics.density
            val tv = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                layoutParams = RecyclerView.LayoutParams((44 * d).toInt(), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                    marginEnd = (4 * d).toInt()
                }
            }
            return VH(tv)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val d = holder.textView.resources.displayMetrics.density
            val emoji = items[position]
            holder.textView.text = emoji
            holder.textView.background = GradientDrawable().apply {
                cornerRadius = 8f * d
                setColor(palette.normalKeyFill)
            }
            holder.textView.setOnClickListener { onClick(emoji) }
        }

        override fun getItemCount(): Int = items.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)
    }

    companion object {
        const val QUERY_ROW_HEIGHT_DP = 40
        const val RESULTS_ROW_HEIGHT_DP = 48
        const val TOTAL_HEIGHT_DP = QUERY_ROW_HEIGHT_DP + RESULTS_ROW_HEIGHT_DP + 1
    }
}
