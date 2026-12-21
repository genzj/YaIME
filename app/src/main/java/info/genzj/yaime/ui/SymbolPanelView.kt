package info.genzj.yaime.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import info.genzj.yaime.keyboard.layouts.SymbolCatalog
import info.genzj.yaime.keyboard.layouts.SymbolItem
import info.genzj.yaime.keyboard.model.KeyAction

/**
 * Categorized punctuation & symbol picker opened from the 符 key in any input layout.
 */
class SymbolPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onSymbolSelected: ((KeyAction, Boolean) -> Unit)? = null
    var onBackspaceClick: (() -> Unit)? = null
    var onReturnClick: (() -> Unit)? = null

    private var palette = KeyboardThemePalette.forContext(context)
    private val density = resources.displayMetrics.density

    private val tabContainer: LinearLayout
    private val symbolRecycler: RecyclerView
    private val lockButton: TextView
    private val returnButton: TextView
    private val backspaceButton: TextView

    private val tabViews = mutableListOf<TextView>()
    private var selectedCategoryIndex = 0
    private var isLocked = false

    private val adapter = SymbolGridAdapter { item ->
        onSymbolSelected?.invoke(item.action, isLocked)
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.keyboardBackground)

        // Category tab strip
        val tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        tabContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        SymbolCatalog.categories.forEachIndexed { idx, cat ->
            val tab = TextView(context).apply {
                text = cat.title
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener { selectCategory(idx) }
            }
            tabViews.add(tab)
            tabContainer.addView(tab, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(4)
            })
        }
        tabScroll.addView(tabContainer)
        addView(tabScroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(38)))

        // Symbol grid
        symbolRecycler = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, 6)
            adapter = this@SymbolPanelView.adapter
            itemAnimator = null
            setPadding(dp(4), 0, dp(4), 0)
            clipToPadding = false
        }
        addView(symbolRecycler, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        // Bottom control bar: 返回 | 锁定 | ⌫
        val bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dp(6), dp(4), dp(6), dp(6))
        }
        returnButton = makeBottomButton("返回") { onReturnClick?.invoke() }
        lockButton = makeBottomButton("未锁定") {
            isLocked = !isLocked
            updateLockStyle()
        }
        backspaceButton = makeBottomButton("⌫") { onBackspaceClick?.invoke() }

        bottomBar.addView(returnButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1.2f).apply { marginEnd = dp(6) })
        bottomBar.addView(lockButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(6) })
        bottomBar.addView(backspaceButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(48)))

        selectCategory(0)
        applyPalette(palette)
    }

    fun applyPalette(newPalette: KeyboardThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.keyboardBackground)
        adapter.palette = palette
        adapter.notifyDataSetChanged()
        updateTabStyles()
        updateLockStyle()
        styleActionButton(returnButton, false)
        styleActionButton(backspaceButton, false)
    }

    private fun selectCategory(index: Int) {
        selectedCategoryIndex = index.coerceIn(0, SymbolCatalog.categories.lastIndex)
        adapter.submit(SymbolCatalog.categories[selectedCategoryIndex].items)
        symbolRecycler.scrollToPosition(0)
        updateTabStyles()
    }

    private fun updateTabStyles() {
        tabViews.forEachIndexed { idx, tv ->
            val active = idx == selectedCategoryIndex
            tv.setTextColor(if (active) palette.accentText else palette.secondaryText)
            tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tv.background = GradientDrawable().apply {
                cornerRadius = 16f * density
                setColor(if (active) palette.accentKeyFill else palette.functionKeyFill)
            }
        }
    }

    private fun updateLockStyle() {
        lockButton.text = if (isLocked) "已锁定" else "单次输入"
        styleActionButton(lockButton, isLocked)
    }

    private fun styleActionButton(tv: TextView, active: Boolean) {
        tv.setTextColor(if (active) palette.accentText else palette.primaryText)
        tv.background = GradientDrawable().apply {
            cornerRadius = 8f * density
            setColor(if (active) palette.accentKeyFill else palette.functionKeyFill)
        }
    }

    private fun makeBottomButton(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { onClick() }
        }
    }

    private fun dp(v: Int): Int = (v * density).toInt()

    private class SymbolGridAdapter(
        private val onClick: (SymbolItem) -> Unit
    ) : RecyclerView.Adapter<SymbolGridAdapter.VH>() {
        var palette: KeyboardThemePalette = KeyboardThemePalette.LIGHT
        private var items: List<SymbolItem> = emptyList()

        fun submit(newItems: List<SymbolItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val d = parent.resources.displayMetrics.density
            val tv = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (42 * d).toInt()
                ).apply {
                    val m = (2.5f * d).toInt()
                    setMargins(m, m, m, m)
                }
            }
            return VH(tv)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val d = holder.textView.resources.displayMetrics.density
            val item = items[position]
            holder.textView.text = item.label
            holder.textView.setTextColor(palette.primaryText)
            holder.textView.background = GradientDrawable().apply {
                cornerRadius = 7f * d
                setColor(palette.normalKeyFill)
            }
            holder.textView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size

        class VH(val textView: TextView) : RecyclerView.ViewHolder(textView)
    }
}
