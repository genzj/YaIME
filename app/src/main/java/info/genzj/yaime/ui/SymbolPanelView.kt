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
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import info.genzj.yaime.R
import info.genzj.yaime.keyboard.emoji.EmojiCategory
import info.genzj.yaime.keyboard.emoji.EmojiEntry
import info.genzj.yaime.keyboard.layouts.SymbolCatalog
import info.genzj.yaime.keyboard.layouts.SymbolCategory
import info.genzj.yaime.keyboard.layouts.SymbolItem
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette
import info.genzj.yaime.keyboard.model.KeyAction

/**
 * Unified Symbol (符号) & Emoji (表情) picker panel opened from the shared 符 key.
 * - Tap 符 -> opens on Tab 0 (常用 symbols)
 * - Flick up/down or long-press 符 -> opens on Tab 1 (表情 emojis)
 *
 * The Emoji tab displays:
 * - Top 10 most frequently used emojis pinned at the top of the emoji feed
 * - Category-filtered emoji grid backed by Rime-ICE's curated emoji mapping
 * - Search trigger button (🔍 搜索) + category switcher strip
 */
class SymbolPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onSymbolSelected: ((KeyAction, Boolean) -> Unit)? = null
    var onEmojiSelected: ((String, Boolean) -> Unit)? = null
    var onEmojiCategorySelected: ((EmojiCategory) -> Unit)? = null
    var onEmojiSearchClick: (() -> Unit)? = null
    var onTabChanged: ((isEmojiTab: Boolean) -> Unit)? = null
    var onBackspaceClick: (() -> Unit)? = null
    var onReturnClick: (() -> Unit)? = null

    private sealed class PanelTab {
        data class Symbols(val category: SymbolCategory) : PanelTab() {
            override fun resolveTitle(resContext: Context): String = resContext.getString(category.titleRes)
        }

        data object Emoji : PanelTab() {
            override fun resolveTitle(resContext: Context): String = resContext.getString(R.string.symbol_tab_emoji)
        }

        abstract fun resolveTitle(resContext: Context): String
    }

    private val tabs: List<PanelTab> = buildList {
        val cats = SymbolCatalog.categories
        if (cats.isNotEmpty()) add(PanelTab.Symbols(cats[0]))
        add(PanelTab.Emoji)
        for (i in 1 until cats.size) {
            add(PanelTab.Symbols(cats[i]))
        }
    }

    private var palette = ThemeCatalog.resolveForContext(context)
    private val density = resources.displayMetrics.density

    private val tabScroll: HorizontalScrollView
    private val tabContainer: LinearLayout
    private val tabViews = mutableListOf<TextView>()

    private val symbolRecycler: RecyclerView
    private val emojiContainer: LinearLayout
    private val emojiRecycler: RecyclerView
    private val emojiSearchButton: TextView
    private val emojiDivider: View
    private val emojiGridDivider: View
    private val emojiCategoryViews = mutableListOf<Pair<EmojiCategory, TextView>>()

    private val lockButton: TextView
    private val returnButton: TextView
    private val backspaceButton: TextView
    private val backspaceRepeater: RepeatableButtonHelper

    private var selectedTabIndex = 0
    private var selectedEmojiCategory: EmojiCategory = EmojiCategory.ALL
    private var isLocked = false
    private var isBackspacePressed = false
    private var localizedContext: Context = context
    private var localizedLocaleKey: String = context.resources.configuration.locales.toLanguageTags()

    private val symbolAdapter = SymbolGridAdapter { item ->
        onSymbolSelected?.invoke(item.action, isLocked)
    }

    private val emojiAdapter = EmojiFeedAdapter { emoji ->
        onEmojiSelected?.invoke(emoji, isLocked)
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.keyboardBackground)

        // 1. Top main tab strip (38dp): 常用 | 表情 | 中文 | 英文 | 网络 | 数学 | 括号 | 特殊
        tabScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        tabContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        tabs.forEachIndexed { idx, tab ->
            val tv = TextView(context).apply {
                text = tab.resolveTitle(localizedContext)
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener { selectTab(idx) }
            }
            tabViews.add(tv)
            tabContainer.addView(tv, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(4)
            })
        }
        tabScroll.addView(tabContainer)
        addView(tabScroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(TOP_TAB_HEIGHT_DP)))

        // 2. Content container holding Symbol grid OR Emoji browser
        val contentFrame = FrameLayout(context)

        val symbolLayoutManager = GridLayoutManager(context, SYMBOL_COLUMNS).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    return symbolAdapter.spanFor(position).coerceIn(1, SYMBOL_COLUMNS)
                }
            }
        }
        symbolRecycler = RecyclerView(context).apply {
            layoutManager = symbolLayoutManager
            adapter = symbolAdapter
            itemAnimator = null
            setPadding(dp(4), 0, dp(4), 0)
            clipToPadding = false
        }

        emojiContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = GONE
        }

        val emojiLayoutManager = GridLayoutManager(context, EMOJI_COLUMNS).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    return if (emojiAdapter.isFullSpan(position)) EMOJI_COLUMNS else 1
                }
            }
        }
        emojiRecycler = RecyclerView(context).apply {
            layoutManager = emojiLayoutManager
            adapter = emojiAdapter
            itemAnimator = null
            setPadding(dp(4), 0, dp(4), 0)
            clipToPadding = false
        }
        emojiContainer.addView(emojiRecycler, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        // Emoji bottom-subbar (36dp): subtle top divider + pinned [🔍 搜索] | scrollable category switcher
        val gridDivider = View(context).apply {
            setBackgroundColor(palette.divider)
        }
        emojiGridDivider = gridDivider
        emojiContainer.addView(gridDivider, LayoutParams(LayoutParams.MATCH_PARENT, dp(1)))

        val emojiToolsBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(3), dp(6), dp(3))
        }

        emojiSearchButton = TextView(context).apply {
            text = localizedContext.getString(R.string.emoji_search_button)
            contentDescription = localizedContext.getString(R.string.emoji_search_content_desc)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(9), dp(3), dp(9), dp(3))
            setOnClickListener { onEmojiSearchClick?.invoke() }
        }
        emojiToolsBar.addView(
            emojiSearchButton,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        )

        emojiDivider = View(context)
        emojiToolsBar.addView(
            emojiDivider,
            LayoutParams(dp(1), dp(20)).apply {
                marginStart = dp(5)
                marginEnd = dp(5)
            }
        )

        val catScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(18))
        }
        val catRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for (cat in EmojiCategory.browsingCategories) {
            val btn = TextView(context).apply {
                text = if (cat.iconRes != 0) localizedContext.getString(cat.iconRes) else cat.icon
                contentDescription = localizedContext.getString(cat.titleRes)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (cat == EmojiCategory.ALL) 12f else 14.5f)
                setPadding(dp(7), dp(2), dp(7), dp(2))
                minWidth = dp(31)
                setOnClickListener { selectEmojiCategory(cat) }
            }
            emojiCategoryViews.add(cat to btn)
            catRow.addView(btn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(3)
            })
        }
        catScroll.addView(catRow)
        emojiToolsBar.addView(catScroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        emojiContainer.addView(emojiToolsBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(EMOJI_CATEGORY_BAR_HEIGHT_DP)))

        contentFrame.addView(symbolRecycler, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        contentFrame.addView(emojiContainer, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(contentFrame, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        // 3. Bottom control bar (48dp): 返回 | 单次输入/已锁定 | ⌫
        val bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dp(6), dp(4), dp(6), dp(6))
        }
        returnButton = makeBottomButton(localizedContext.getString(R.string.symbol_action_back)) { onReturnClick?.invoke() }
        lockButton = makeBottomButton(localizedContext.getString(R.string.symbol_action_single)) {
            isLocked = !isLocked
            updateLockStyle()
        }
        backspaceButton = makeBottomButton("⌫") { onBackspaceClick?.invoke() }
        backspaceRepeater = RepeatableButtonHelper.attach(
            view = backspaceButton,
            onPressedChanged = { pressed ->
                isBackspacePressed = pressed
                styleBackspaceButton()
            },
            onAction = { onBackspaceClick?.invoke() }
        )

        bottomBar.addView(returnButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1.2f).apply { marginEnd = dp(6) })
        bottomBar.addView(lockButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(6) })
        bottomBar.addView(backspaceButton, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(BOTTOM_BAR_HEIGHT_DP)))

        selectTab(0)
        applyPalette(palette)
    }

    fun isEmojiTabSelected(): Boolean = tabs.getOrNull(selectedTabIndex) is PanelTab.Emoji

    fun currentEmojiCategory(): EmojiCategory = selectedEmojiCategory

    fun selectDefaultSymbolTab() {
        selectTab(0)
    }

    fun selectSymbolCategoryById(id: String): Boolean {
        val idx = tabs.indexOfFirst { it is PanelTab.Symbols && it.category.id == id }
        return if (idx >= 0) {
            selectTab(idx)
            true
        } else {
            selectTab(0)
            false
        }
    }

    fun selectEmojiTab() {
        val idx = tabs.indexOfFirst { it is PanelTab.Emoji }
        if (idx >= 0) {
            selectTab(idx)
        }
    }

    fun selectEmojiCategory(category: EmojiCategory) {
        selectedEmojiCategory = category
        updateEmojiCategoryStyles()
        onEmojiCategorySelected?.invoke(category)
    }

    fun submitEmojiData(
        frequentTop10: List<String>,
        category: EmojiCategory,
        entries: List<EmojiEntry>
    ) {
        selectedEmojiCategory = category
        emojiAdapter.submit(frequentTop10, category, entries)
        emojiRecycler.scrollToPosition(0)
        updateEmojiCategoryStyles()
    }

    fun updateFrequentEmojis(frequentTop10: List<String>) {
        emojiAdapter.updateFrequent(frequentTop10)
    }

    fun cancelActiveTouches() {
        backspaceRepeater.cancel()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) {
            backspaceRepeater.cancel()
        }
    }

    fun applyPalette(newPalette: ThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.keyboardBackground)
        symbolAdapter.palette = palette
        symbolAdapter.notifyDataSetChanged()
        emojiAdapter.palette = palette
        emojiAdapter.notifyDataSetChanged()
        updateTabStyles()
        updateEmojiCategoryStyles()
        updateEmojiSearchButtonStyle()
        emojiDivider.setBackgroundColor(palette.divider)
        emojiGridDivider.setBackgroundColor(palette.divider)
        updateLockStyle()
        styleActionButton(returnButton, false)
        styleBackspaceButton()
    }

    private fun selectTab(index: Int) {
        selectedTabIndex = index.coerceIn(0, tabs.lastIndex)
        when (val tab = tabs[selectedTabIndex]) {
            is PanelTab.Symbols -> {
                symbolRecycler.visibility = VISIBLE
                emojiContainer.visibility = GONE
                symbolAdapter.submit(tab.category.items)
                symbolRecycler.scrollToPosition(0)
                onTabChanged?.invoke(false)
            }
            PanelTab.Emoji -> {
                symbolRecycler.visibility = GONE
                emojiContainer.visibility = VISIBLE
                emojiRecycler.scrollToPosition(0)
                onTabChanged?.invoke(true)
            }
        }
        updateTabStyles()
        tabViews.getOrNull(selectedTabIndex)?.let { activeTab ->
            tabScroll.post {
                val targetX = (activeTab.left + activeTab.right - tabScroll.width) / 2
                tabScroll.scrollTo(targetX.coerceAtLeast(0), 0)
            }
        }
    }

    private fun updateTabStyles() {
        tabViews.forEachIndexed { idx, tv ->
            val active = idx == selectedTabIndex
            tv.setTextColor(if (active) palette.accentText else palette.secondaryText)
            tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tv.background = GradientDrawable().apply {
                cornerRadius = 16f * density
                setColor(if (active) palette.accentKeyFill else palette.functionKeyFill)
            }
        }
    }

    private fun updateEmojiCategoryStyles() {
        for ((cat, tv) in emojiCategoryViews) {
            val active = cat == selectedEmojiCategory
            tv.setTextColor(if (active) palette.accentText else palette.primaryText)
            tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tv.background = GradientDrawable().apply {
                cornerRadius = 14f * density
                setColor(if (active) palette.accentKeyFill else palette.functionKeyFill)
            }
        }
    }

    private fun updateEmojiSearchButtonStyle() {
        emojiSearchButton.setTextColor(palette.accentReadable)
        emojiSearchButton.background = GradientDrawable().apply {
            cornerRadius = 14f * density
            setColor(palette.normalKeyFill)
            setStroke((1f * density).toInt().coerceAtLeast(1), palette.accentKeyFill)
        }
    }

    fun setLocalizedContext(newContext: Context) {
        val newKey = newContext.resources.configuration.locales.toLanguageTags()
        if (localizedLocaleKey == newKey) return
        localizedContext = newContext
        localizedLocaleKey = newKey
        emojiAdapter.localizedContext = newContext
        emojiAdapter.notifyDataSetChanged()
        updateLocalizedLabels()
    }

    private fun updateLocalizedLabels() {
        tabViews.forEachIndexed { idx, tv ->
            tv.text = tabs[idx].resolveTitle(localizedContext)
        }
        emojiSearchButton.text = localizedContext.getString(R.string.emoji_search_button)
        emojiSearchButton.contentDescription = localizedContext.getString(R.string.emoji_search_content_desc)
        for ((cat, tv) in emojiCategoryViews) {
            tv.text = if (cat.iconRes != 0) localizedContext.getString(cat.iconRes) else cat.icon
            tv.contentDescription = localizedContext.getString(cat.titleRes)
        }
        returnButton.text = localizedContext.getString(R.string.symbol_action_back)
        updateLockStyle()
    }

    private fun updateLockStyle() {
        lockButton.text = localizedContext.getString(
            if (isLocked) R.string.symbol_action_locked else R.string.symbol_action_single
        )
        styleActionButton(lockButton, isLocked)
    }

    private fun styleActionButton(tv: TextView, active: Boolean) {
        tv.setTextColor(if (active) palette.accentText else palette.primaryText)
        tv.background = GradientDrawable().apply {
            cornerRadius = 8f * density
            setColor(if (active) palette.accentKeyFill else palette.functionKeyFill)
        }
    }

    private fun styleBackspaceButton() {
        backspaceButton.setTextColor(palette.primaryText)
        backspaceButton.background = GradientDrawable().apply {
            cornerRadius = 8f * density
            setColor(if (isBackspacePressed) palette.functionKeyPressed else palette.functionKeyFill)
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
        var palette: ThemePalette = ThemeCatalog.DEFAULT.light
        private var items: List<SymbolItem> = emptyList()

        fun spanFor(position: Int): Int = items.getOrNull(position)?.span ?: 1

        fun submit(newItems: List<SymbolItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val d = parent.resources.displayMetrics.density
            val tv = TextView(parent.context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding((4 * d).toInt(), 0, (4 * d).toInt(), 0)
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
            val textSp = when {
                item.span >= 3 && item.label.length >= 11 -> 12.5f
                item.span > 1 || item.label.length >= 3 -> 13.5f
                else -> 16f
            }
            holder.textView.text = item.label
            holder.textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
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

    private class EmojiFeedAdapter(
        private val onEmojiClick: (String) -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        var palette: ThemePalette = ThemeCatalog.DEFAULT.light
        var localizedContext: Context? = null
        private var frequentEmojis: List<String> = emptyList()
        private var category: EmojiCategory = EmojiCategory.ALL
        private var entries: List<EmojiEntry> = emptyList()

        fun isFullSpan(position: Int): Boolean = position == 0 || position == 1

        fun submit(frequent: List<String>, newCategory: EmojiCategory, newEntries: List<EmojiEntry>) {
            frequentEmojis = frequent
            category = newCategory
            entries = newEntries
            notifyDataSetChanged()
        }

        fun updateFrequent(frequent: List<String>) {
            frequentEmojis = frequent
            notifyItemChanged(0)
        }

        override fun getItemViewType(position: Int): Int = when (position) {
            0 -> VIEW_TYPE_FREQUENT
            1 -> VIEW_TYPE_HEADER
            else -> VIEW_TYPE_TILE
        }

        override fun getItemCount(): Int = 2 + entries.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val ctx = parent.context
            val d = parent.resources.displayMetrics.density
            fun dp(v: Int) = (v * d).toInt()

            return when (viewType) {
                VIEW_TYPE_FREQUENT -> {
                    val card = LinearLayout(ctx).apply {
                        orientation = VERTICAL
                        setPadding(dp(4), dp(2), dp(4), dp(2))
                        layoutParams = RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            setMargins(dp(2), dp(1), dp(2), dp(2))
                        }
                    }
                    val title = TextView(ctx).apply {
                        text = (localizedContext ?: ctx).getString(R.string.emoji_frequent_header)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(6), 0, dp(6), dp(1))
                    }
                    val row = LinearLayout(ctx).apply {
                        orientation = HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val slots = ArrayList<TextView>(10)
                    for (i in 0 until 10) {
                        val tv = TextView(ctx).apply {
                            gravity = Gravity.CENTER
                            includeFontPadding = false
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                            maxLines = 1
                        }
                        slots.add(tv)
                        row.addView(tv, LayoutParams(0, dp(31), 1f))
                    }
                    card.addView(title, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                    card.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
                    FrequentVH(card, title, slots)
                }

                VIEW_TYPE_HEADER -> {
                    val tv = TextView(ctx).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(6), dp(1), dp(6), dp(1))
                        layoutParams = RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    }
                    HeaderVH(tv)
                }

                else -> {
                    val tv = TextView(ctx).apply {
                        gravity = Gravity.CENTER
                        includeFontPadding = false
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                        layoutParams = RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(36)
                        ).apply {
                            val m = (1.5f * d).toInt()
                            setMargins(m, m, m, m)
                        }
                    }
                    TileVH(tv)
                }
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val d = holder.itemView.resources.displayMetrics.density
            when (holder) {
                is FrequentVH -> {
                    holder.title.text = (localizedContext ?: holder.itemView.context).getString(R.string.emoji_frequent_header)
                    holder.card.background = GradientDrawable().apply {
                        cornerRadius = 8f * d
                        setColor(palette.punctStripFill)
                    }
                    holder.title.setTextColor(palette.hintText)
                    for (i in holder.slots.indices) {
                        val tv = holder.slots[i]
                        val emoji = frequentEmojis.getOrNull(i)
                        if (emoji != null) {
                            tv.text = emoji
                            tv.visibility = VISIBLE
                            tv.setOnClickListener { onEmojiClick(emoji) }
                        } else {
                            tv.text = ""
                            tv.visibility = INVISIBLE
                            tv.setOnClickListener(null)
                        }
                    }
                }

                is HeaderVH -> {
                    val resCtx = localizedContext ?: holder.itemView.context
                    holder.title.text = resCtx.getString(
                        R.string.emoji_category_header_fmt,
                        resCtx.getString(category.titleRes),
                        entries.size
                    )
                    holder.title.setTextColor(palette.secondaryText)
                }

                is TileVH -> {
                    val entry = entries[position - 2]
                    holder.textView.text = entry.emoji
                    holder.textView.background = GradientDrawable().apply {
                        cornerRadius = 7f * d
                        setColor(palette.normalKeyFill)
                    }
                    holder.textView.setOnClickListener { onEmojiClick(entry.emoji) }
                }
            }
        }

        class FrequentVH(
            val card: LinearLayout,
            val title: TextView,
            val slots: List<TextView>
        ) : RecyclerView.ViewHolder(card)

        class HeaderVH(val title: TextView) : RecyclerView.ViewHolder(title)
        class TileVH(val textView: TextView) : RecyclerView.ViewHolder(textView)

        companion object {
            private const val VIEW_TYPE_FREQUENT = 0
            private const val VIEW_TYPE_HEADER = 1
            private const val VIEW_TYPE_TILE = 2
        }
    }

    companion object {
        const val TOP_TAB_HEIGHT_DP = 38
        const val EMOJI_CATEGORY_BAR_HEIGHT_DP = 34
        const val BOTTOM_BAR_HEIGHT_DP = 44
        const val SYMBOL_COLUMNS = 6
        const val EMOJI_COLUMNS = 7
    }
}
