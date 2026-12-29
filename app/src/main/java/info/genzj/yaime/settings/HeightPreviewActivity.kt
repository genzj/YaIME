package info.genzj.yaime.settings

import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import info.genzj.yaime.ime.YaImeService
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog

/**
 * Live keyboard height & input testing screen.
 *
 * Always uses the **real** YaIME keyboard (no static preview keyboard) and requests
 * YaIME's native inline height resize bar via [YaImeService.PRIVATE_IME_OPTION_HEIGHT_RESIZE]
 * so dragging atop the keyboard matches the in-app realtime height adjust experience.
 */
class HeightPreviewActivity : AppCompatActivity() {

    enum class PreviewInputMode(
        val label: String,
        val hint: String,
        val description: String,
        val inputType: Int
    ) {
        TEXT(
            label = "文本",
            hint = "点此输入中英文测试…",
            description = "普通文本模式",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        ),
        URI(
            label = "URL",
            hint = "https://example.com",
            description = "网址模式（保留当前语言；英文强制 26 键且不自动大写）",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        ),
        EMAIL(
            label = "邮箱",
            hint = "name@example.com",
            description = "邮箱模式（英文直输，不进组字）",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        ),
        NUMBER(
            label = "数字",
            hint = "输入数字测试",
            description = "数字模式（自动切换九宫格数字）",
            inputType = InputType.TYPE_CLASS_NUMBER
        )
    }

    private lateinit var preferences: ImePreferences
    private lateinit var rootView: LinearLayout
    private lateinit var toolbarContainer: LinearLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var testCard: MaterialCardView
    private lateinit var testTitleText: TextView
    private lateinit var switchImeBanner: LinearLayout
    private lateinit var switchImeText: TextView
    private lateinit var switchImeBtn: MaterialButton
    private lateinit var modeToggleGroup: MaterialButtonToggleGroup
    private val modeButtons = LinkedHashMap<PreviewInputMode, MaterialButton>()
    private lateinit var testEditText: EditText
    private lateinit var modeHintText: TextView
    private lateinit var clearBtn: MaterialButton
    private lateinit var toggleKeyboardBtn: MaterialButton
    private lateinit var tipText: TextView

    private var currentMode: PreviewInputMode = PreviewInputMode.TEXT
    private var isImeVisible: Boolean = false
    private var isSyncingModeUi: Boolean = false
    private var hasAutoShownIme: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)

        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val settings = preferences.current()
        val palette = ThemeCatalog.resolveForContext(this, settings.themeId, settings.themeAppearanceMode)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        toolbarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        toolbar = MaterialToolbar(this).apply {
            title = "键盘高度与输入测试"
            navigationIcon = SettingsThemeStyler.createBackArrowDrawable(this@HeightPreviewActivity, palette.primaryText)
            setNavigationOnClickListener { finish() }
        }
        toolbarContainer.addView(
            toolbar,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val imeShown = insets.isVisible(WindowInsetsCompat.Type.ime()) && ime.bottom > bars.bottom
            v.setPadding(bars.left, 0, bars.right, maxOf(bars.bottom, ime.bottom))
            toolbarContainer.setPadding(0, bars.top, 0, 0)
            updateImeVisibility(imeShown)
            insets
        }
        rootView.addView(
            toolbarContainer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        val contentScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val contentCanvas = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(if (landscape) 8 else 14), dp(16), dp(if (landscape) 8 else 16))
        }

        testCard = MaterialCardView(this).apply {
            radius = 16f * density
            cardElevation = 0f
            strokeWidth = dp(1)
        }
        val cardInner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(10))
        }

        testTitleText = TextView(this).apply {
            text = "输入测试区"
            textSize = 13.5f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        }
        cardInner.addView(testTitleText)

        // Optional inline hint shown only if another IME is currently selected
        switchImeBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 0, 0, dp(10))
        }
        switchImeText = TextView(this).apply {
            text = "当前未切换为 YaIME，请先切换后使用真实键盘与顶部高度滑块。"
            textSize = 12.5f
            setPadding(0, 0, 0, dp(8))
        }
        switchImeBtn = MaterialButton(this).apply {
            text = "切换为 YaIME"
            setOnClickListener {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }
        switchImeBanner.addView(switchImeText)
        switchImeBanner.addView(
            switchImeBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        cardInner.addView(switchImeBanner)

        // Equal-width 4-mode input-type switcher (Text / URL / Email / Number)
        modeToggleGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        PreviewInputMode.entries.forEach { mode ->
            val btn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId()
                text = mode.label
                textSize = 12.5f
                insetTop = 0
                insetBottom = 0
                minHeight = dp(36)
                minimumHeight = dp(36)
                minWidth = 0
                minimumWidth = 0
                maxLines = 1
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
            modeButtons[mode] = btn
            modeToggleGroup.addView(
                btn,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }
        modeToggleGroup.check(modeButtons.getValue(currentMode).id)
        modeToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isSyncingModeUi) return@addOnButtonCheckedListener
            val selected = modeButtons.entries.firstOrNull { it.value.id == checkedId }?.key ?: return@addOnButtonCheckedListener
            if (selected != currentMode) {
                currentMode = selected
                applyInputMode(restartIme = true)
            }
        }
        cardInner.addView(
            modeToggleGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        )

        testEditText = EditText(this).apply {
            id = View.generateViewId()
            textSize = 15f
            gravity = Gravity.TOP or Gravity.START
            minLines = if (landscape) 1 else 2
            maxLines = if (landscape) 2 else 4
            setPadding(dp(12), dp(10), dp(12), dp(10))
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            privateImeOptions = YaImeService.PRIVATE_IME_OPTION_HEIGHT_RESIZE
        }
        cardInner.addView(
            testEditText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        )

        modeHintText = TextView(this).apply {
            textSize = 12f
            setPadding(dp(2), 0, 0, dp(6))
        }
        cardInner.addView(modeHintText)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        clearBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "清空"
            textSize = 12f
            insetTop = 0
            insetBottom = 0
            minHeight = dp(34)
            minimumHeight = dp(34)
            setPadding(dp(12), dp(2), dp(12), dp(2))
            setOnClickListener {
                testEditText.text?.clear()
            }
        }
        toggleKeyboardBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "弹出键盘"
            textSize = 12f
            insetTop = 0
            insetBottom = 0
            minHeight = dp(34)
            minimumHeight = dp(34)
            setPadding(dp(12), dp(2), dp(12), dp(2))
            setOnClickListener {
                if (isImeVisible) {
                    hideSoftKeyboard()
                } else {
                    showSoftKeyboard()
                }
            }
        }
        actionsRow.addView(
            clearBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        )
        actionsRow.addView(
            toggleKeyboardBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        cardInner.addView(actionsRow)

        testCard.addView(cardInner)
        contentCanvas.addView(
            testCard,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(if (landscape) 6 else 12)
            }
        )

        tipText = TextView(this).apply {
            text = "直接在键盘顶部拖动滑块实时调整高度\n切换上方标签可测试文本、URL、邮箱与数字"
            gravity = Gravity.CENTER
            textSize = 13f
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        contentCanvas.addView(tipText)
        contentScroll.addView(contentCanvas)
        rootView.addView(contentScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(rootView)
        applyInputMode(restartIme = false)
        syncActiveImeBanner()
        applyCurrentTheme()

        if (isYaImeActive() && !hasAutoShownIme) {
            hasAutoShownIme = true
            testEditText.post { showSoftKeyboard() }
        }
    }

    override fun onResume() {
        super.onResume()
        syncActiveImeBanner()
        applyCurrentTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
    }

    private fun isYaImeActive(): Boolean {
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        return defaultIme.startsWith("$packageName/")
    }

    private fun syncActiveImeBanner() {
        switchImeBanner.visibility = if (isYaImeActive()) View.GONE else View.VISIBLE
    }

    private fun updateImeVisibility(visible: Boolean) {
        if (isImeVisible == visible) return
        isImeVisible = visible
        toggleKeyboardBtn.text = if (visible) "收起键盘" else "弹出键盘"
    }

    private fun showSoftKeyboard() {
        testEditText.requestFocus()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(testEditText, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideSoftKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(testEditText.windowToken, 0)
        testEditText.clearFocus()
    }

    private fun applyInputMode(restartIme: Boolean) {
        val selEnd = testEditText.selectionEnd.coerceAtLeast(0)
        testEditText.isSingleLine = currentMode != PreviewInputMode.TEXT
        testEditText.inputType = currentMode.inputType
        testEditText.typeface = Typeface.DEFAULT
        testEditText.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        testEditText.privateImeOptions = YaImeService.PRIVATE_IME_OPTION_HEIGHT_RESIZE
        testEditText.hint = currentMode.hint
        testEditText.minLines = if (currentMode == PreviewInputMode.TEXT) {
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 1 else 2
        } else {
            1
        }
        testEditText.maxLines = if (currentMode == PreviewInputMode.TEXT) {
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) 2 else 4
        } else {
            1
        }
        val textLen = testEditText.text?.length ?: 0
        testEditText.setSelection(selEnd.coerceAtMost(textLen))

        modeHintText.text = "当前：${currentMode.description}"

        if (restartIme) {
            if (isImeVisible && testEditText.hasFocus()) {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.restartInput(testEditText)
            } else {
                showSoftKeyboard()
            }
        }
    }

    private fun applyCurrentTheme() {
        val settings = preferences.current()
        val palette = ThemeCatalog.resolveForContext(this, settings.themeId, settings.themeAppearanceMode)
        val d = resources.displayMetrics.density
        SettingsThemeStyler.applyToWindow(this, rootView, palette)
        toolbarContainer.setBackgroundColor(palette.toolbarBackground)
        SettingsThemeStyler.styleToolbar(toolbar, palette)
        SettingsThemeStyler.styleCard(testCard, palette)
        testTitleText.setTextColor(palette.accentReadable)
        switchImeText.setTextColor(palette.secondaryText)
        SettingsThemeStyler.styleFilledButton(switchImeBtn, palette)
        SettingsThemeStyler.styleToggleGroup(modeToggleGroup, palette)
        testEditText.setTextColor(palette.primaryText)
        testEditText.setHintTextColor(palette.hintText)
        testEditText.background = GradientDrawable().apply {
            cornerRadius = 12f * d
            setColor(palette.punctStripFill)
            setStroke((1f * d).toInt().coerceAtLeast(1), palette.cardStroke)
        }
        modeHintText.setTextColor(palette.secondaryText)
        SettingsThemeStyler.styleOutlinedButton(clearBtn, palette)
        SettingsThemeStyler.styleOutlinedButton(toggleKeyboardBtn, palette)
        tipText.setTextColor(palette.secondaryText)
    }
}
