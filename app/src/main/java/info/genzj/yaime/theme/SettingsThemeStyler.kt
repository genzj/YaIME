package info.genzj.yaime.theme

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch

/**
 * Centralized Settings UI styler ensuring all Settings screens (SettingsActivity,
 * ThemeSettingsActivity, HeightPreviewActivity) strictly follow the active [ThemePalette].
 */
object SettingsThemeStyler {

    @Suppress("DEPRECATION")
    fun applyToWindow(activity: Activity, root: View, palette: ThemePalette) {
        root.setBackgroundColor(palette.settingsBackground)
        val window = activity.window ?: return
        window.statusBarColor = palette.toolbarBackground
        window.navigationBarColor = palette.settingsBackground
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.navigationBarDividerColor = palette.settingsBackground
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !palette.isDark
        controller.isAppearanceLightNavigationBars = !palette.isDark
    }

    fun styleToolbar(toolbar: MaterialToolbar, palette: ThemePalette) {
        toolbar.setBackgroundColor(palette.toolbarBackground)
        toolbar.setTitleTextColor(palette.primaryText)
        toolbar.setSubtitleTextColor(palette.secondaryText)
        toolbar.navigationIcon?.setTint(palette.primaryText)
        toolbar.setNavigationIconTint(palette.primaryText)
    }

    fun createBackArrowDrawable(context: Context, color: Int): Drawable {
        val d = context.resources.displayMetrics.density
        val sizePx = (24f * d).toInt()
        return object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f * d
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                this.color = color
            }
            private val path = Path()

            override fun draw(canvas: Canvas) {
                val b = bounds
                val cx = b.exactCenterX()
                val cy = b.exactCenterY()
                val arm = 6.5f * d
                path.reset()
                path.moveTo(cx + arm, cy)
                path.lineTo(cx - arm, cy)
                path.moveTo(cx - 0.5f * d, cy - arm * 0.85f)
                path.lineTo(cx - arm, cy)
                path.lineTo(cx - 0.5f * d, cy + arm * 0.85f)
                canvas.drawPath(path, paint)
            }

            override fun setAlpha(alpha: Int) {
                paint.alpha = alpha
                invalidateSelf()
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                paint.colorFilter = colorFilter
                invalidateSelf()
            }

            override fun setTint(tintColor: Int) {
                paint.color = tintColor
                invalidateSelf()
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

            override fun getIntrinsicWidth(): Int = sizePx
            override fun getIntrinsicHeight(): Int = sizePx
        }
    }

    fun createChevronRightDrawable(context: Context, color: Int): Drawable {
        val d = context.resources.displayMetrics.density
        val sizePx = (20f * d).toInt()
        return object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.9f * d
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                this.color = color
            }
            private val path = Path()

            override fun draw(canvas: Canvas) {
                val b = bounds
                val cx = b.exactCenterX()
                val cy = b.exactCenterY()
                val halfW = 3.2f * d
                val halfH = 5.4f * d
                path.reset()
                path.moveTo(cx - halfW, cy - halfH)
                path.lineTo(cx + halfW, cy)
                path.lineTo(cx - halfW, cy + halfH)
                canvas.drawPath(path, paint)
            }

            override fun setAlpha(alpha: Int) {
                paint.alpha = alpha
                invalidateSelf()
            }

            override fun setColorFilter(colorFilter: ColorFilter?) {
                paint.colorFilter = colorFilter
                invalidateSelf()
            }

            override fun setTint(tintColor: Int) {
                paint.color = tintColor
                invalidateSelf()
            }

            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

            override fun getIntrinsicWidth(): Int = sizePx
            override fun getIntrinsicHeight(): Int = sizePx
        }
    }

    fun styleCard(card: MaterialCardView, palette: ThemePalette, selected: Boolean = false) {
        val d = card.resources.displayMetrics.density
        card.setCardBackgroundColor(palette.cardBackground)
        card.strokeColor = if (selected) palette.accentKeyFill else palette.cardStroke
        card.strokeWidth = ((if (selected) 2f else 1f) * d).toInt().coerceAtLeast(1)
    }

    fun styleFilledButton(button: MaterialButton, palette: ThemePalette) {
        button.backgroundTintList = ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled),
                intArrayOf(android.R.attr.state_pressed),
                intArrayOf()
            ),
            intArrayOf(
                palette.functionKeyFill,
                palette.accentKeyPressed,
                palette.accentKeyFill
            )
        )
        button.setTextColor(
            ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(palette.hintText, palette.accentText)
            )
        )
        button.rippleColor = ColorStateList.valueOf(ThemeColorUtils.withAlpha(palette.accentText, 0x33))
        button.strokeWidth = 0
    }

    fun styleOutlinedButton(button: MaterialButton, palette: ThemePalette) {
        val d = button.resources.displayMetrics.density
        button.backgroundTintList = ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_pressed),
                intArrayOf()
            ),
            intArrayOf(
                palette.normalKeyPressed,
                palette.cardBackground
            )
        )
        button.setTextColor(
            ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(palette.hintText, palette.accentReadable)
            )
        )
        button.strokeColor = ColorStateList.valueOf(palette.cardStroke)
        button.strokeWidth = (1f * d).toInt().coerceAtLeast(1)
        button.rippleColor = ColorStateList.valueOf(ThemeColorUtils.withAlpha(palette.accentKeyFill, 0x26))
    }

    fun styleToggleGroup(group: MaterialButtonToggleGroup, palette: ThemePalette) {
        val d = group.resources.displayMetrics.density
        val strokePx = (1f * d).toInt().coerceAtLeast(1)
        val bgTint = ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled),
                intArrayOf(android.R.attr.state_checked),
                intArrayOf(android.R.attr.state_pressed),
                intArrayOf()
            ),
            intArrayOf(
                palette.functionKeyFill,
                palette.accentKeyFill,
                palette.functionKeyPressed,
                palette.functionKeyFill
            )
        )
        val textColors = ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled),
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            ),
            intArrayOf(
                palette.hintText,
                palette.accentText,
                palette.primaryText
            )
        )
        val strokeColors = ColorStateList(
            arrayOf(
                intArrayOf(-android.R.attr.state_enabled),
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            ),
            intArrayOf(
                palette.cardStroke,
                palette.accentKeyFill,
                palette.cardStroke
            )
        )
        val ripple = ColorStateList.valueOf(ThemeColorUtils.withAlpha(palette.accentKeyFill, 0x28))

        for (i in 0 until group.childCount) {
            val btn = group.getChildAt(i) as? MaterialButton ?: continue
            btn.backgroundTintList = bgTint
            btn.setTextColor(textColors)
            btn.strokeColor = strokeColors
            btn.strokeWidth = strokePx
            btn.rippleColor = ripple
        }
    }

    fun styleSwitch(sw: MaterialSwitch, palette: ThemePalette) {
        sw.setTextColor(palette.primaryText)
        sw.trackTintList = ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            ),
            intArrayOf(
                palette.accentKeyFill,
                palette.functionKeyFill
            )
        )
        sw.thumbTintList = ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            ),
            intArrayOf(
                palette.accentText,
                palette.secondaryText
            )
        )
        sw.trackDecorationTintList = ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            ),
            intArrayOf(
                palette.accentKeyFill,
                palette.cardStroke
            )
        )
    }

    fun styleBadgePill(
        badge: TextView,
        palette: ThemePalette,
        accent: Boolean = false
    ) {
        val d = badge.resources.displayMetrics.density
        badge.setTextColor(if (accent) palette.accentText else palette.secondaryText)
        badge.background = GradientDrawable().apply {
            cornerRadius = 10f * d
            setColor(if (accent) palette.accentKeyFill else palette.punctStripFill)
            if (!accent) {
                setStroke((0.8f * d).toInt().coerceAtLeast(1), palette.cardStroke)
            }
        }
    }

    /**
     * Populates a horizontal container with crisp circular color dots previewing [previewPalette].
     */
    fun populateSwatchStrip(
        container: LinearLayout,
        previewPalette: ThemePalette,
        borderColor: Int,
        dotSizeDp: Int = 14,
        gapDp: Int = 5
    ) {
        val ctx = container.context
        val d = ctx.resources.displayMetrics.density
        val sizePx = (dotSizeDp * d).toInt()
        val gapPx = (gapDp * d).toInt()
        val strokePx = (1f * d).toInt().coerceAtLeast(1)

        container.removeAllViews()
        val colors = previewPalette.swatchColors()
        colors.forEachIndexed { idx, color ->
            val dot = View(ctx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    setStroke(strokePx, borderColor)
                }
            }
            val lp = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                if (idx < colors.lastIndex) marginEnd = gapPx
            }
            container.addView(dot, lp)
        }
    }
}
