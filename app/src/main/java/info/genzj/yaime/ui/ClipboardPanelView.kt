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
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import info.genzj.yaime.clipboard.ClipboardEntry
import info.genzj.yaime.clipboard.ClipboardSnapshot
import info.genzj.yaime.clipboard.ClipboardStore
import info.genzj.yaime.clipboard.ClipboardTab
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette

/**
 * Native Clipboard Manager panel opened by flicking up on the `123` key in Chinese or English mode.
 *
 * Structure matches [SymbolPanelView]:
 * 1. Top tab strip (38dp): 活动 (N) | 固定 (M) + subtle retention hint
 * 2. Scrollable entry card list (or centered empty hint), supporting:
 *    - Tap to paste (auto-returns to keyboard unless locked)
 *    - Long-press to open [ClipboardActionPopup] (Active: Pin / Delete with confirmation; Pinned: Unpin)
 * 3. Bottom control bar (44dp): 返回 | 单次输入/已锁定 | ⌫
 */
class ClipboardPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onEntryPaste: ((ClipboardEntry, Boolean) -> Unit)? = null
    var onPinEntry: ((ClipboardEntry) -> Unit)? = null
    var onUnpinEntry: ((ClipboardEntry) -> Unit)? = null
    var onDeleteActiveEntry: ((ClipboardEntry) -> Unit)? = null
    var onClearActiveConfirmed: (() -> Unit)? = null
    var onLongPressMenuOpened: (() -> Unit)? = null
    var onDeleteConfirmPrompted: (() -> Unit)? = null
    var onTabChanged: ((ClipboardTab) -> Unit)? = null
    var onBackspaceClick: (() -> Unit)? = null
    var onReturnClick: (() -> Unit)? = null

    private var palette = ThemeCatalog.resolveForContext(context)
    private val density = resources.displayMetrics.density

    private val activeTabButton: TextView
    private val pinnedTabButton: TextView
    private val tabHintText: TextView
    private val clearActiveButton: TextView
    private val topDivider: View

    private val recyclerView: RecyclerView
    private val emptyStateText: TextView

    private val returnButton: TextView
    private val lockButton: TextView
    private val backspaceButton: TextView
    private val backspaceRepeater: RepeatableButtonHelper

    private val actionPopup = ClipboardActionPopup(context).apply {
        onShow = {
            recyclerView.alpha = 0.45f
        }
        onDismiss = {
            recyclerView.alpha = 1f
        }
    }
    private var selectedTab: ClipboardTab = ClipboardTab.ACTIVE
    private var isLocked: Boolean = false
    private var isBackspacePressed: Boolean = false
    private var currentSnapshot: ClipboardSnapshot = ClipboardSnapshot()
    private var currentTtlDays: Int = ImePreferences.DEFAULT_CLIPBOARD_TTL_DAYS

    private val adapter = ClipboardListAdapter(
        onTap = { entry ->
            actionPopup.dismiss()
            onEntryPaste?.invoke(entry, isLocked)
        },
        onLongPress = { anchorView, entry ->
            onLongPressMenuOpened?.invoke()
            when (selectedTab) {
                ClipboardTab.ACTIVE -> {
                    actionPopup.showForActive(
                        anchorView = anchorView,
                        containerBoundsView = this@ClipboardPanelView,
                        palette = palette,
                        onPin = { onPinEntry?.invoke(entry) },
                        onDeleteConfirmRequested = { onDeleteConfirmPrompted?.invoke() },
                        onDeleteConfirmed = { onDeleteActiveEntry?.invoke(entry) }
                    )
                }
                ClipboardTab.PINNED -> {
                    actionPopup.showForPinned(
                        anchorView = anchorView,
                        containerBoundsView = this@ClipboardPanelView,
                        palette = palette,
                        onUnpin = { onUnpinEntry?.invoke(entry) }
                    )
                }
            }
        }
    )

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.keyboardBackground)

        // 1. Top tab bar (38dp): 活动 (N) | 固定 (M) | subtle TTL/Pinned hint
        val topBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(10), dp(4))
        }
        activeTabButton = makeTabButton("活动") { selectTab(ClipboardTab.ACTIVE) }
        pinnedTabButton = makeTabButton("固定") { selectTab(ClipboardTab.PINNED) }
        tabHintText = TextView(context).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        clearActiveButton = TextView(context).apply {
            text = "清空"
            contentDescription = "清空活动剪贴板"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(4), dp(10), dp(4))
            visibility = GONE
            setOnClickListener { view ->
                onDeleteConfirmPrompted?.invoke()
                actionPopup.showClearAllConfirm(
                    anchorView = view,
                    containerBoundsView = this@ClipboardPanelView,
                    palette = palette,
                    onConfirmed = { onClearActiveConfirmed?.invoke() }
                )
            }
        }

        topBar.addView(
            activeTabButton,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
        )
        topBar.addView(
            pinnedTabButton,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        )
        topBar.addView(
            tabHintText,
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        topBar.addView(
            clearActiveButton,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(8)
            }
        )
        addView(topBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(TOP_TAB_HEIGHT_DP)))

        topDivider = View(context)
        addView(topDivider, LayoutParams(LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1)))

        // 2. Content list + empty hint
        val contentFrame = FrameLayout(context)
        recyclerView = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, GRID_COLUMNS)
            adapter = this@ClipboardPanelView.adapter
            itemAnimator = null
            setPadding(dp(4), dp(4), dp(4), dp(4))
            clipToPadding = false
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                        actionPopup.dismiss()
                    }
                }
            })
        }
        emptyStateText = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            visibility = GONE
        }
        contentFrame.addView(
            recyclerView,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
        contentFrame.addView(
            emptyStateText,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
        addView(contentFrame, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        // 3. Bottom control bar (44dp): 返回 | 单次输入/已锁定 | ⌫
        val bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(dp(6), dp(4), dp(6), dp(6))
        }
        returnButton = makeBottomButton("返回") {
            actionPopup.dismiss()
            onReturnClick?.invoke()
        }
        lockButton = makeBottomButton("单次输入") {
            actionPopup.dismiss()
            isLocked = !isLocked
            updateLockStyle()
        }
        backspaceButton = makeBottomButton("⌫") {
            actionPopup.dismiss()
            onBackspaceClick?.invoke()
        }
        backspaceRepeater = RepeatableButtonHelper.attach(
            view = backspaceButton,
            onPressedChanged = { pressed ->
                isBackspacePressed = pressed
                if (pressed) {
                    actionPopup.dismiss()
                }
                styleBackspaceButton()
            },
            onAction = {
                actionPopup.dismiss()
                onBackspaceClick?.invoke()
            }
        )

        bottomBar.addView(
            returnButton,
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1.2f).apply { marginEnd = dp(6) }
        )
        bottomBar.addView(
            lockButton,
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(6) }
        )
        bottomBar.addView(
            backspaceButton,
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        )
        addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(BOTTOM_BAR_HEIGHT_DP)))

        applyPalette(palette)
        refreshCurrentTabView(scrollToTop = false)
    }

    fun currentTab(): ClipboardTab = selectedTab

    fun selectActiveTab() {
        selectTab(ClipboardTab.ACTIVE)
    }

    fun selectTab(tab: ClipboardTab) {
        actionPopup.dismiss()
        val changed = selectedTab != tab
        selectedTab = tab
        updateTabStyles()
        refreshCurrentTabView(scrollToTop = true)
        if (changed) {
            onTabChanged?.invoke(tab)
        }
    }

    fun submitData(
        snapshot: ClipboardSnapshot,
        ttlDays: Int
    ) {
        currentSnapshot = snapshot
        currentTtlDays = ttlDays
        updateTabLabels()
        refreshCurrentTabView(scrollToTop = false)
    }

    fun dismissActionPopup() {
        actionPopup.dismiss()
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
        actionPopup.dismiss()
        setBackgroundColor(palette.keyboardBackground)
        topDivider.setBackgroundColor(palette.divider)
        tabHintText.setTextColor(palette.hintText)
        clearActiveButton.setTextColor(palette.dangerText)
        clearActiveButton.background = GradientDrawable().apply {
            cornerRadius = 14f * density
            setColor(palette.dangerSurface)
            setStroke((0.8f * density).toInt().coerceAtLeast(1), palette.dangerStroke)
        }
        emptyStateText.setTextColor(palette.hintText)
        adapter.palette = palette
        adapter.notifyDataSetChanged()
        updateTabStyles()
        updateLockStyle()
        styleActionButton(returnButton, false)
        styleBackspaceButton()
    }

    private fun updateTabLabels() {
        activeTabButton.text = "活动 (${currentSnapshot.active.size})"
        pinnedTabButton.text = "固定 (${currentSnapshot.pinned.size})"
        val showClear = selectedTab == ClipboardTab.ACTIVE && currentSnapshot.active.isNotEmpty()
        clearActiveButton.visibility = if (showClear) VISIBLE else GONE
        tabHintText.text = when {
            showClear -> "保留 ${currentTtlDays} 天"
            selectedTab == ClipboardTab.ACTIVE -> "保留 ${currentTtlDays} 天 · 长按操作"
            else -> "永久固定 · 长按移回活动"
        }
    }

    private fun refreshCurrentTabView(scrollToTop: Boolean) {
        updateTabLabels()
        val entries = when (selectedTab) {
            ClipboardTab.ACTIVE -> currentSnapshot.active
            ClipboardTab.PINNED -> currentSnapshot.pinned
        }
        adapter.submit(entries)
        if (scrollToTop && entries.isNotEmpty()) {
            recyclerView.scrollToPosition(0)
        }
        if (entries.isEmpty()) {
            recyclerView.visibility = GONE
            emptyStateText.visibility = VISIBLE
            emptyStateText.text = when (selectedTab) {
                ClipboardTab.ACTIVE -> "暂无活动剪贴板记录\n复制或剪切文本后将自动保存在这里"
                ClipboardTab.PINNED -> "暂无固定剪贴板记录\n长按活动剪贴板中的条目可移入固定"
            }
        } else {
            emptyStateText.visibility = GONE
            recyclerView.visibility = VISIBLE
        }
    }

    private fun updateTabStyles() {
        styleTabButton(activeTabButton, selectedTab == ClipboardTab.ACTIVE)
        styleTabButton(pinnedTabButton, selectedTab == ClipboardTab.PINNED)
    }

    private fun styleTabButton(tv: TextView, active: Boolean) {
        tv.setTextColor(if (active) palette.accentText else palette.secondaryText)
        tv.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        tv.background = GradientDrawable().apply {
            cornerRadius = 16f * density
            setColor(if (active) palette.accentKeyFill else palette.functionKeyFill)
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

    private fun styleBackspaceButton() {
        backspaceButton.setTextColor(palette.primaryText)
        backspaceButton.background = GradientDrawable().apply {
            cornerRadius = 8f * density
            setColor(if (isBackspacePressed) palette.functionKeyPressed else palette.functionKeyFill)
        }
    }

    private fun makeTabButton(label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(11), dp(5), dp(11), dp(5))
            setOnClickListener { onClick() }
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

    private class ClipboardListAdapter(
        private val onTap: (ClipboardEntry) -> Unit,
        private val onLongPress: (View, ClipboardEntry) -> Unit
    ) : RecyclerView.Adapter<ClipboardListAdapter.VH>() {

        var palette: ThemePalette = ThemeCatalog.DEFAULT.light
        private var entries: List<ClipboardEntry> = emptyList()

        fun submit(newEntries: List<ClipboardEntry>) {
            entries = newEntries
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val d = parent.resources.displayMetrics.density
            fun dp(v: Int) = (v * d).toInt()

            val card = LinearLayout(ctx).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                isClickable = true
                isLongClickable = true
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
            }
            val contentText = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                minLines = 2
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(1.5f * d, 1f)
            }
            card.addView(
                contentText,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            )
            return VH(card, contentText)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val entry = entries[position]
            val d = holder.card.resources.displayMetrics.density
            holder.card.background = GradientDrawable().apply {
                cornerRadius = 8f * d
                setColor(palette.normalKeyFill)
                setStroke((0.8f * d).toInt().coerceAtLeast(1), palette.keyStroke)
            }
            holder.contentText.text = ClipboardStore.formatCardPreview(entry.text)
            holder.contentText.setTextColor(palette.primaryText)

            holder.card.setOnClickListener { onTap(entry) }
            holder.card.setOnLongClickListener { view ->
                onLongPress(view, entry)
                true
            }
        }

        override fun getItemCount(): Int = entries.size

        class VH(
            val card: LinearLayout,
            val contentText: TextView
        ) : RecyclerView.ViewHolder(card)
    }

    companion object {
        const val TOP_TAB_HEIGHT_DP = 38
        const val BOTTOM_BAR_HEIGHT_DP = 44
        const val GRID_COLUMNS = 2
    }
}
