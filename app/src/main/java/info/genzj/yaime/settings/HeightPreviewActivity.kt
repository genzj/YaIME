package info.genzj.yaime.settings

import android.content.res.Configuration
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import info.genzj.yaime.haptics.HapticController
import info.genzj.yaime.keyboard.layouts.Luanxu17Layouts
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.ui.HeightResizeBarView
import info.genzj.yaime.ui.KeyboardView

/**
 * Interactive drag-and-drop live preview screen for configuring keyboard height
 * with a one-tap Reset button to restore the default value.
 */
class HeightPreviewActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var hapticController: HapticController
    private lateinit var rootView: LinearLayout
    private lateinit var toolbarContainer: LinearLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var tipText: TextView
    private lateinit var previewKeyboardView: KeyboardView
    private lateinit var resizeBar: HeightResizeBarView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)
        hapticController = HapticController(this).apply {
            applySettings(preferences.current())
        }

        val density = resources.displayMetrics.density
        val settings = preferences.current()
        val palette = ThemeCatalog.resolveForContext(this, settings.themeId, settings.themeAppearanceMode)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val initialHeightDp = if (landscape) settings.keyboardHeightLandscapeDp else settings.keyboardHeightPortraitDp

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        toolbarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        toolbar = MaterialToolbar(this).apply {
            title = "键盘高度实时预览"
            navigationIcon = SettingsThemeStyler.createBackArrowDrawable(this@HeightPreviewActivity, palette.primaryText)
            setNavigationOnClickListener { finish() }
        }
        toolbarContainer.addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            toolbarContainer.setPadding(0, bars.top, 0, 0)
            insets
        }
        rootView.addView(toolbarContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Top preview canvas simulating an app input area
        val previewCanvas = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding((24 * density).toInt(), (16 * density).toInt(), (24 * density).toInt(), (16 * density).toInt())
        }
        tipText = TextView(this).apply {
            text = "按住下方滑块上下拖动\n实时预览键盘高度，点击“重置”恢复默认值"
            gravity = Gravity.CENTER
            textSize = 15f
        }
        previewCanvas.addView(tipText)
        rootView.addView(previewCanvas, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Live drag-and-drop height resize bar
        resizeBar = HeightResizeBarView(this).apply {
            applyPalette(palette)
            hapticController = this@HeightPreviewActivity.hapticController
            minHeightDp = if (landscape) ImePreferences.MIN_HEIGHT_LANDSCAPE_DP else ImePreferences.MIN_HEIGHT_PORTRAIT_DP
            maxHeightDp = if (landscape) ImePreferences.MAX_HEIGHT_LANDSCAPE_DP else ImePreferences.MAX_HEIGHT_PORTRAIT_DP
            defaultHeightDp = if (landscape) ImePreferences.DEFAULT_HEIGHT_LANDSCAPE_DP else ImePreferences.DEFAULT_HEIGHT_PORTRAIT_DP
            currentHeightDp = initialHeightDp
            onHeightChanged = { newDp ->
                preferences.setKeyboardHeightDp(newDp, landscape)
                updatePreviewHeight(newDp)
            }
            onDoneClick = { finish() }
        }
        rootView.addView(resizeBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Actual KeyboardView rendered at exact configured height
        previewKeyboardView = KeyboardView(this).apply {
            this.palette = palette
            previewOnly = true
            val layout = when (settings.luanxu17GridStyle) {
                Luanxu17GridStyle.UNIFORM_6COL ->
                    Luanxu17Layouts.buildUniform6Col(settings.showLuanxuFinalsHint)
                Luanxu17GridStyle.SPLIT_3X3 ->
                    Luanxu17Layouts.buildSplit3x3(settings.showLuanxuFinalsHint)
            }
            setKeyboardLayout(layout)
        }
        rootView.addView(
            previewKeyboardView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (initialHeightDp * density).toInt())
        )

        setContentView(rootView)
        applyCurrentTheme()
    }

    override fun onResume() {
        super.onResume()
        hapticController.applySettings(preferences.current())
        applyCurrentTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
    }

    private fun applyCurrentTheme() {
        val settings = preferences.current()
        val palette = ThemeCatalog.resolveForContext(this, settings.themeId, settings.themeAppearanceMode)
        SettingsThemeStyler.applyToWindow(this, rootView, palette)
        toolbarContainer.setBackgroundColor(palette.toolbarBackground)
        SettingsThemeStyler.styleToolbar(toolbar, palette)
        tipText.setTextColor(palette.secondaryText)
        resizeBar.applyPalette(palette)
        previewKeyboardView.palette = palette
    }

    private fun updatePreviewHeight(dpValue: Int) {
        val px = (dpValue * resources.displayMetrics.density).toInt()
        val lp = previewKeyboardView.layoutParams
        if (lp.height != px) {
            lp.height = px
            previewKeyboardView.layoutParams = lp
            previewKeyboardView.requestLayout()
        }
    }
}
