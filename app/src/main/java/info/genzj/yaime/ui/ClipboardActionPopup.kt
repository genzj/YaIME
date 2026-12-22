package info.genzj.yaime.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import info.genzj.yaime.theme.ThemePalette

/**
 * IME-safe floating action popup anchored to a long-pressed clipboard entry card.
 *
 * Uses `isFocusable = false` so the host app's editor never loses focus or InputConnection,
 * while `isTouchable = true` and `isOutsideTouchable = true` allow direct button taps and
 * clean tap-outside dismissal.
 *
 * Active entries support a two-step inline delete confirmation:
 * 1. Initial menu: `[ 📌 移入固定 ] | [ 删除 ]`
 * 2. After tapping `删除`: transitions in place to `[ 取消 ] | [ 确认删除 ]` (danger-armed)
 *
 * Pinned entries show a single action: `[ ↩ 移回活动 ]`.
 */
class ClipboardActionPopup(private val context: Context) {

    private val density = context.resources.displayMetrics.density
    private val wrapper = FrameLayout(context)
    private val cardRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val popupWindow: PopupWindow

    var onShow: (() -> Unit)? = null
    var onDismiss: (() -> Unit)? = null

    private val anchorLoc = IntArray(2)
    private val boundsLoc = IntArray(2)

    init {
        wrapper.addView(
            cardRow,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        popupWindow = PopupWindow(
            wrapper,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isFocusable = false
            isTouchable = true
            isOutsideTouchable = true
            isAttachedInDecor = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isClippingEnabled = true
            }
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = 6f * density
            animationStyle = 0
            setOnDismissListener { onDismiss?.invoke() }
        }
    }

    fun showForActive(
        anchorView: View,
        containerBoundsView: View,
        palette: ThemePalette,
        onPin: () -> Unit,
        onDeleteConfirmRequested: () -> Unit,
        onDeleteConfirmed: () -> Unit
    ) {
        if (!isAnchorReady(anchorView, containerBoundsView)) return
        dismiss()

        renderActiveInitialMenu(
            anchorView = anchorView,
            containerBoundsView = containerBoundsView,
            palette = palette,
            onPin = onPin,
            onDeleteConfirmRequested = onDeleteConfirmRequested,
            onDeleteConfirmed = onDeleteConfirmed
        )
        showOrUpdatePositioned(anchorView, containerBoundsView)
    }

    fun showForPinned(
        anchorView: View,
        containerBoundsView: View,
        palette: ThemePalette,
        onUnpin: () -> Unit
    ) {
        if (!isAnchorReady(anchorView, containerBoundsView)) return
        dismiss()

        cardRow.orientation = LinearLayout.HORIZONTAL
        cardRow.gravity = Gravity.CENTER_VERTICAL
        styleCard(palette)
        cardRow.removeAllViews()
        val unpinBtn = makeActionTextView(
            label = "↩ 移回活动",
            textColor = palette.primaryText,
            description = "移回活动"
        ) {
            dismiss()
            onUnpin()
        }
        cardRow.addView(
            unpinBtn,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        showOrUpdatePositioned(anchorView, containerBoundsView)
    }

    fun showClearAllConfirm(
        anchorView: View,
        containerBoundsView: View,
        palette: ThemePalette,
        onConfirmed: () -> Unit
    ) {
        if (!isAnchorReady(anchorView, containerBoundsView)) return
        dismiss()

        cardRow.orientation = LinearLayout.VERTICAL
        cardRow.gravity = Gravity.CENTER_HORIZONTAL
        styleCard(palette, strokeOverride = palette.dangerStroke)
        cardRow.removeAllViews()

        val titleView = TextView(context).apply {
            text = "清空全部活动记录？"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.primaryText)
            setPadding(dp(10), dp(5), dp(10), dp(6))
        }
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val cancelBtn = makeActionTextView(
            label = "取消",
            textColor = palette.secondaryText,
            description = "取消清空"
        ) {
            dismiss()
        }.apply {
            minWidth = dp(68)
        }
        val confirmBtn = TextView(context).apply {
            text = "确认"
            contentDescription = "确认清空活动剪贴板"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.dangerArmedText)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            minWidth = dp(68)
            minHeight = dp(38)
            background = GradientDrawable().apply {
                cornerRadius = 8f * density
                setColor(palette.dangerArmedFill)
            }
            setOnClickListener {
                dismiss()
                onConfirmed()
            }
        }
        btnRow.addView(cancelBtn)
        btnRow.addView(
            confirmBtn,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
                topMargin = dp(2)
                bottomMargin = dp(2)
            }
        )

        cardRow.addView(titleView)
        cardRow.addView(btnRow)
        showOrUpdatePositioned(anchorView, containerBoundsView)
    }

    fun dismiss() {
        if (popupWindow.isShowing) {
            runCatching { popupWindow.dismiss() }
        }
    }

    private fun renderActiveInitialMenu(
        anchorView: View,
        containerBoundsView: View,
        palette: ThemePalette,
        onPin: () -> Unit,
        onDeleteConfirmRequested: () -> Unit,
        onDeleteConfirmed: () -> Unit
    ) {
        cardRow.orientation = LinearLayout.HORIZONTAL
        cardRow.gravity = Gravity.CENTER_VERTICAL
        styleCard(palette)
        cardRow.removeAllViews()

        val pinBtn = makeActionTextView(
            label = "📌 固定",
            textColor = palette.primaryText,
            description = "移入固定"
        ) {
            dismiss()
            onPin()
        }.apply {
            minWidth = dp(72)
        }
        val divider = View(context).apply {
            setBackgroundColor(palette.divider)
        }
        val deleteBtn = makeActionTextView(
            label = "删除",
            textColor = palette.dangerText,
            description = "删除"
        ) {
            onDeleteConfirmRequested()
            renderDeleteConfirmMenu(
                anchorView = anchorView,
                containerBoundsView = containerBoundsView,
                palette = palette,
                onDeleteConfirmed = onDeleteConfirmed
            )
        }.apply {
            minWidth = dp(72)
        }

        cardRow.addView(pinBtn)
        cardRow.addView(
            divider,
            LinearLayout.LayoutParams(dp(1).coerceAtLeast(1), dp(22)).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
        )
        cardRow.addView(deleteBtn)
    }

    private fun renderDeleteConfirmMenu(
        anchorView: View,
        containerBoundsView: View,
        palette: ThemePalette,
        onDeleteConfirmed: () -> Unit
    ) {
        if (!isAnchorReady(anchorView, containerBoundsView)) {
            dismiss()
            return
        }
        cardRow.orientation = LinearLayout.HORIZONTAL
        cardRow.gravity = Gravity.CENTER_VERTICAL
        styleCard(palette, strokeOverride = palette.dangerStroke)
        cardRow.removeAllViews()

        val cancelBtn = makeActionTextView(
            label = "取消",
            textColor = palette.secondaryText,
            description = "取消删除"
        ) {
            dismiss()
        }.apply {
            minWidth = dp(64)
        }
        val confirmBtn = TextView(context).apply {
            text = "确认"
            contentDescription = "确认删除"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.dangerArmedText)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            minWidth = dp(64)
            minHeight = dp(38)
            background = GradientDrawable().apply {
                cornerRadius = 8f * density
                setColor(palette.dangerArmedFill)
            }
            setOnClickListener {
                dismiss()
                onDeleteConfirmed()
            }
        }

        cardRow.addView(cancelBtn)
        cardRow.addView(
            confirmBtn,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
                topMargin = dp(2)
                bottomMargin = dp(2)
            }
        )
        showOrUpdatePositioned(anchorView, containerBoundsView)
    }

    private fun styleCard(palette: ThemePalette, strokeOverride: Int? = null) {
        cardRow.setPadding(dp(4), dp(4), dp(4), dp(4))
        cardRow.background = GradientDrawable().apply {
            cornerRadius = 12f * density
            setColor(palette.popupSurface)
            setStroke((1f * density).toInt().coerceAtLeast(1), strokeOverride ?: palette.popupStroke)
        }
    }

    private fun makeActionTextView(
        label: String,
        textColor: Int,
        description: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            contentDescription = description
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            minHeight = dp(38)
            setOnClickListener { onClick() }
        }
    }

    private fun showOrUpdatePositioned(anchorView: View, containerBoundsView: View) {
        val maxW = (containerBoundsView.width - dp(16)).coerceAtLeast(dp(120))
        wrapper.measure(
            View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val popupW = wrapper.measuredWidth.coerceAtLeast(dp(96))
        val popupH = wrapper.measuredHeight.coerceAtLeast(dp(42))

        anchorView.getLocationOnScreen(anchorLoc)
        containerBoundsView.getLocationOnScreen(boundsLoc)

        val margin = dp(8)
        val gap = dp(6)
        val minScreenX = boundsLoc[0] + margin
        val maxScreenX = (boundsLoc[0] + containerBoundsView.width - popupW - margin).coerceAtLeast(minScreenX)
        val idealScreenX = anchorLoc[0] + (anchorView.width - popupW) / 2
        val clampedScreenX = idealScreenX.coerceIn(minScreenX, maxScreenX)
        val xOff = clampedScreenX - anchorLoc[0]

        val aboveScreenY = anchorLoc[1] - popupH - gap
        val minScreenY = boundsLoc[1] + margin
        val targetScreenY = if (aboveScreenY >= minScreenY) {
            aboveScreenY
        } else {
            val belowScreenY = anchorLoc[1] + anchorView.height + gap
            val maxScreenY = (boundsLoc[1] + containerBoundsView.height - popupH - margin).coerceAtLeast(minScreenY)
            belowScreenY.coerceAtMost(maxScreenY)
        }
        val yOff = targetScreenY - (anchorLoc[1] + anchorView.height)

        runCatching {
            if (popupWindow.isShowing) {
                popupWindow.update(anchorView, xOff, yOff, popupW, popupH)
            } else {
                popupWindow.width = popupW
                popupWindow.height = popupH
                popupWindow.showAsDropDown(anchorView, xOff, yOff)
                if (popupWindow.isShowing) {
                    onShow?.invoke()
                }
            }
        }
    }

    private fun isAnchorReady(anchorView: View, containerBoundsView: View): Boolean {
        return anchorView.isAttachedToWindow &&
            anchorView.windowToken != null &&
            anchorView.width > 0 &&
            containerBoundsView.width > 0
    }

    private fun dp(v: Int): Int = (v * density).toInt()
}
