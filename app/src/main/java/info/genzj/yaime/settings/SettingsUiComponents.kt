package info.genzj.yaime.settings

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.card.MaterialCardView
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemePalette

/**
 * Shared native View scaffolding and navigation-row builders for YaIME's multi-level
 * Settings pages so every screen shares consistent spacing, insets, typography, and theming.
 */
internal class SettingsScaffold(
    val rootView: LinearLayout,
    val toolbarContainer: LinearLayout,
    val toolbar: MaterialToolbar,
    val toolbarDivider: View,
    val content: LinearLayout
) {
    fun applyChromeTheme(palette: ThemePalette) {
        toolbarContainer.setBackgroundColor(palette.toolbarBackground)
        SettingsThemeStyler.styleToolbar(toolbar, palette)
        toolbarDivider.setBackgroundColor(palette.divider)
    }
}

internal data class SettingsNavRow(
    val container: LinearLayout,
    val titleView: TextView,
    val summaryView: TextView,
    val badgeView: TextView?,
    val swatchStrip: LinearLayout?,
    val chevronView: ImageView,
    val divider: View?
)

internal object SettingsUiComponents {

    fun createScaffold(
        context: Context,
        title: String,
        onNavigateBack: (() -> Unit)? = null
    ): SettingsScaffold {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val rootView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val toolbarContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val toolbar = MaterialToolbar(context).apply {
            this.title = title
            if (onNavigateBack != null) {
                setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
                setNavigationOnClickListener { onNavigateBack() }
            }
        }
        toolbarContainer.addView(
            toolbar,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            toolbarContainer.setPadding(0, bars.top, 0, 0)
            insets
        }
        rootView.addView(
            toolbarContainer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        val toolbarDivider = View(context)
        rootView.addView(
            toolbarDivider,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
        )

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        scroll.addView(content)
        rootView.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        return SettingsScaffold(rootView, toolbarContainer, toolbar, toolbarDivider, content)
    }

    fun makeSectionCard(
        context: Context,
        parent: LinearLayout,
        title: String,
        cardsOut: MutableList<MaterialCardView>,
        titlesOut: MutableList<TextView>,
        tightContent: Boolean = false
    ): LinearLayout {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val card = MaterialCardView(context).apply {
            radius = 16f * d
            cardElevation = 0f
            strokeWidth = dp(1)
        }
        cardsOut.add(card)

        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (tightContent) {
                setPadding(0, dp(12), 0, dp(4))
            } else {
                setPadding(dp(16), dp(14), dp(16), dp(14))
            }
        }
        val titleView = TextView(context).apply {
            text = title
            textSize = if (tightContent) 13.5f else 16f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.START
            if (tightContent) {
                setPadding(dp(16), 0, dp(16), dp(6))
            } else {
                setPadding(0, 0, 0, dp(10))
            }
        }
        titlesOut.add(titleView)
        inner.addView(titleView)
        card.addView(inner)
        parent.addView(
            card,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        )
        return inner
    }

    fun addNavRow(
        context: Context,
        parent: LinearLayout,
        title: String,
        summary: String = "",
        showDivider: Boolean = true,
        includeBadge: Boolean = false,
        includeSwatches: Boolean = false,
        onClick: () -> Unit
    ): SettingsNavRow {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val selectableBg = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, selectableBg, true)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setBackgroundResource(selectableBg.resourceId)
            setPadding(dp(16), dp(13), dp(14), dp(13))
            minimumHeight = dp(58)
            setOnClickListener { onClick() }
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headline = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleView = TextView(context).apply {
            text = title
            textSize = 15.5f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headline.addView(
            titleView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        val badgeView = if (includeBadge) {
            TextView(context).apply {
                textSize = 10.5f
                setPadding(dp(6), dp(1), dp(6), dp(1))
            }.also { badge ->
                headline.addView(
                    badge,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = dp(8)
                    }
                )
            }
        } else {
            null
        }

        val summaryView = TextView(context).apply {
            text = summary
            textSize = 13f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(3), 0, 0)
            visibility = if (summary.isNotEmpty()) View.VISIBLE else View.GONE
        }

        textCol.addView(headline)
        textCol.addView(summaryView)

        row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val swatchStrip = if (includeSwatches) {
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), 0, dp(4), 0)
            }.also {
                row.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        } else {
            null
        }

        val chevronView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(
            chevronView,
            LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginStart = dp(6)
            }
        )

        parent.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val divider = if (showDivider) {
            View(context).also { div ->
                parent.addView(
                    div,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1)).apply {
                        marginStart = dp(16)
                        marginEnd = dp(16)
                    }
                )
            }
        } else {
            null
        }

        return SettingsNavRow(
            container = row,
            titleView = titleView,
            summaryView = summaryView,
            badgeView = badgeView,
            swatchStrip = swatchStrip,
            chevronView = chevronView,
            divider = divider
        )
    }

    fun styleNavRow(context: Context, row: SettingsNavRow, palette: ThemePalette, badgeAccent: Boolean = false) {
        row.titleView.setTextColor(palette.primaryText)
        row.summaryView.setTextColor(palette.secondaryText)
        row.chevronView.setImageDrawable(SettingsThemeStyler.createChevronRightDrawable(context, palette.secondaryText))
        row.divider?.setBackgroundColor(palette.divider)
        row.badgeView?.let { SettingsThemeStyler.styleBadgePill(it, palette, accent = badgeAccent) }
        row.swatchStrip?.let {
            SettingsThemeStyler.populateSwatchStrip(
                container = it,
                previewPalette = palette,
                borderColor = palette.cardStroke,
                dotSizeDp = 11,
                gapDp = 3
            )
        }
    }
}
