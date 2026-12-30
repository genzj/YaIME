package info.genzj.yaime.settings

import android.content.res.ColorStateList
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import info.genzj.yaime.R
import info.genzj.yaime.keyboard.layouts.Luanxu17Layouts
import info.genzj.yaime.keyboard.layouts.Pinyin26Layout
import info.genzj.yaime.keyboard.model.ChineseLayoutMode
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeAppearanceMode
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemeColorUtils
import info.genzj.yaime.theme.ThemePalette
import info.genzj.yaime.theme.ThemeSpec
import info.genzj.yaime.ui.KeyboardView

/**
 * 4-step Quick Setup Wizard:
 * 1. Choose preferred Chinese layout (26-Key Full Pinyin default vs Baidu Luanxu 17).
 * 2. Choose keyboard theme & appearance mode with live KeyboardView preview.
 * 3. Enable & select YaIME in Android System Settings.
 * 4. Try typing & open full SettingsActivity.
 */
class SetupWizardActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var scaffold: SettingsScaffold

    private var currentStep: SetupWizardStep = SetupWizardStep.CHOOSE_LAYOUT
    private var isSyncingUi: Boolean = false

    private lateinit var stepBadgeText: TextView
    private lateinit var stepTitleText: TextView
    private lateinit var stepSubtitleText: TextView

    private lateinit var step1Container: LinearLayout
    private lateinit var cardPinyin26: MaterialCardView
    private lateinit var cardLuanxu17: MaterialCardView
    private lateinit var luanxuGridSubBox: LinearLayout
    private lateinit var luanxuGridToggle: MaterialButtonToggleGroup
    private lateinit var btnGridUniform: MaterialButton
    private lateinit var btnGridSplit: MaterialButton

    private lateinit var step2Container: LinearLayout
    private lateinit var previewCard: MaterialCardView
    private lateinit var previewKeyboardView: KeyboardView
    private lateinit var appearanceToggle: MaterialButtonToggleGroup
    private lateinit var btnFollowSystem: MaterialButton
    private lateinit var btnForceDark: MaterialButton
    private val themeCards = LinkedHashMap<String, Pair<MaterialCardView, LinearLayout>>()

    private lateinit var step3Container: LinearLayout
    private lateinit var imeStatusTitleText: TextView
    private lateinit var enableStepStatusText: TextView
    private lateinit var selectStepStatusText: TextView
    private lateinit var enableImeBtn: MaterialButton
    private lateinit var selectImeBtn: MaterialButton

    private lateinit var step4Container: LinearLayout
    private lateinit var summaryText: TextView
    private lateinit var tryEditText: EditText
    private lateinit var moreSettingsLinkBtn: MaterialButton

    private lateinit var prevBtn: MaterialButton
    private lateinit var skipOrOpenSettingsBtn: MaterialButton
    private lateinit var nextOrFinishBtn: MaterialButton

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val primaryTexts = mutableListOf<TextView>()
    private val secondaryTexts = mutableListOf<TextView>()
    private val toggleGroups = mutableListOf<MaterialButtonToggleGroup>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)
        currentStep = SetupWizardStep.fromIndex(savedInstanceState?.getInt(STATE_STEP_INDEX, 0) ?: 0)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        scaffold = SettingsUiComponents.createScaffold(
            context = this,
            title = getString(R.string.setup_wizard_title),
            onNavigateBack = { completeAndOpenSettings() }
        )

        // Borderless Material 3 step header (visually distinct from interactive option cards below)
        val headerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(12))
        }
        val mediumSans = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        stepBadgeText = TextView(this).apply {
            textSize = 11.5f
            typeface = mediumSans
            letterSpacing = 0.04f
        }
        headerBox.addView(stepBadgeText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        stepTitleText = TextView(this).apply {
            textSize = 16f
            typeface = mediumSans
            setPadding(0, dp(2), 0, dp(3))
        }
        primaryTexts.add(stepTitleText)
        headerBox.addView(stepTitleText)

        stepSubtitleText = TextView(this).apply {
            textSize = 13f
            setLineSpacing(2f * d, 1f)
        }
        secondaryTexts.add(stepSubtitleText)
        headerBox.addView(stepSubtitleText)
        scaffold.content.addView(
            headerBox,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        buildStep1Layout(dp = ::dp, density = d)
        buildStep2Theme(dp = ::dp, density = d)
        buildStep3EnableIme(dp = ::dp, density = d)
        buildStep4Ready(dp = ::dp, density = d)

        // Bottom navigation bar inside content
        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(12))
        }
        prevBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "上一步"
            maxLines = 1
            setPadding(dp(8), paddingTop, dp(8), paddingBottom)
            setOnClickListener {
                SetupWizardController.previousStep(currentStep)?.let { prev ->
                    currentStep = prev
                    syncUiState()
                }
            }
        }
        skipOrOpenSettingsBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "跳过向导"
            maxLines = 1
            setPadding(dp(8), paddingTop, dp(8), paddingBottom)
            setOnClickListener { completeAndOpenSettings() }
        }
        nextOrFinishBtn = MaterialButton(this).apply {
            text = "下一步"
            maxLines = 1
            setPadding(dp(8), paddingTop, dp(8), paddingBottom)
            setOnClickListener {
                val next = SetupWizardController.nextStep(currentStep)
                if (next != null) {
                    currentStep = next
                    syncUiState()
                } else {
                    completeAndFinish()
                }
            }
        }
        navRow.addView(prevBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        navRow.addView(skipOrOpenSettingsBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        navRow.addView(nextOrFinishBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        scaffold.content.addView(navRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        setContentView(scaffold.rootView)
        syncUiState()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STEP_INDEX, currentStep.ordinal)
    }

    override fun onResume() {
        super.onResume()
        syncUiState()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            refreshImeSystemStatus()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
    }

    private fun buildStep1Layout(dp: (Int) -> Int, density: Float) {
        step1Container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        cardPinyin26 = makeSelectableOptionCard(
            title = "26键全拼（推荐 / 默认）",
            desc = "标准 QWERTY 26 键全拼，支持超级简拼、v→ü、纠错与中英混输；输入拼音时左下角自动切换为「分词」键，开启大写锁定时进入全大写英文词库模式。",
            density = density,
            dp = dp
        ) {
            preferences.setChineseMode(ChineseLayoutMode.FULL_PINYIN_26)
            syncUiState()
        }
        step1Container.addView(
            cardPinyin26,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        )

        cardLuanxu17 = makeSelectableOptionCard(
            title = "百度乱序17拼音",
            desc = "17 键双键声韵直击布局，大键帽低误触，支持 6 列均匀网格或左右分离+中栏标点。",
            density = density,
            dp = dp
        ) {
            preferences.setChineseMode(ChineseLayoutMode.LUANXU_17)
            syncUiState()
        }
        step1Container.addView(
            cardLuanxu17,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        )

        luanxuGridSubBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(6))
        }
        val subLabel = TextView(this).apply {
            text = "乱序17键位排布风格"
            textSize = 13f
            setPadding(0, 0, 0, dp(6))
        }
        secondaryTexts.add(subLabel)
        luanxuGridSubBox.addView(subLabel)

        luanxuGridToggle = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnGridUniform = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "6列均匀网格"
        }
        btnGridSplit = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "左右分离+中栏标点"
        }
        luanxuGridToggle.addView(btnGridUniform, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        luanxuGridToggle.addView(btnGridSplit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        luanxuGridToggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isSyncingUi) return@addOnButtonCheckedListener
            val style = if (checkedId == btnGridUniform.id) Luanxu17GridStyle.UNIFORM_6COL else Luanxu17GridStyle.SPLIT_3X3
            preferences.setLuanxu17GridStyle(style)
            refreshThemePreviewKeyboard()
        }
        toggleGroups.add(luanxuGridToggle)
        luanxuGridSubBox.addView(luanxuGridToggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        step1Container.addView(luanxuGridSubBox)

        scaffold.content.addView(step1Container, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun buildStep2Theme(dp: (Int) -> Int, density: Float) {
        step2Container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        previewCard = MaterialCardView(this).apply {
            radius = 14f * density
            cardElevation = 0f
            strokeWidth = dp(1)
        }
        sectionCards.add(previewCard)
        previewKeyboardView = KeyboardView(this).apply {
            previewOnly = true
        }
        previewCard.addView(previewKeyboardView, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(196)))
        step2Container.addView(
            previewCard,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        )

        appearanceToggle = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnFollowSystem = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "跟随系统深浅色"
        }
        btnForceDark = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "强制深色模式"
        }
        appearanceToggle.addView(btnFollowSystem, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        appearanceToggle.addView(btnForceDark, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        appearanceToggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isSyncingUi) return@addOnButtonCheckedListener
            val mode = if (checkedId == btnForceDark.id) ThemeAppearanceMode.FORCE_DARK else ThemeAppearanceMode.FOLLOW_SYSTEM
            preferences.setThemeAppearanceMode(mode)
            syncUiState()
        }
        toggleGroups.add(appearanceToggle)
        step2Container.addView(
            appearanceToggle,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        )

        ThemeCatalog.ALL.forEach { spec ->
            val card = buildThemeChoiceRow(spec, density, dp)
            step2Container.addView(
                card,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            )
        }

        scaffold.content.addView(step2Container, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun buildThemeChoiceRow(spec: ThemeSpec, density: Float, dp: (Int) -> Int): MaterialCardView {
        val card = MaterialCardView(this).apply {
            radius = 13f * density
            cardElevation = 0f
            strokeWidth = dp(1)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                preferences.setThemeId(spec.id)
                syncUiState()
            }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(11), dp(14), dp(11))
        }
        val textCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = spec.displayName
            textSize = 14.5f
            setTypeface(typeface, Typeface.BOLD)
        }
        val sub = TextView(this).apply {
            text = spec.subtitle
            textSize = 12f
        }
        primaryTexts.add(title)
        secondaryTexts.add(sub)
        textCol.addView(title)
        textCol.addView(sub)

        val swatchStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(swatchStrip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(row)
        themeCards[spec.id] = card to swatchStrip
        return card
    }

    private fun buildStep3EnableIme(dp: (Int) -> Int, density: Float) {
        step3Container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val card = MaterialCardView(this).apply {
            radius = 16f * density
            cardElevation = 0f
            strokeWidth = dp(1)
        }
        sectionCards.add(card)
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        imeStatusTitleText = TextView(this).apply {
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        }
        primaryTexts.add(imeStatusTitleText)
        inner.addView(imeStatusTitleText)

        enableStepStatusText = TextView(this).apply {
            textSize = 13.5f
            setPadding(0, 0, 0, dp(4))
        }
        selectStepStatusText = TextView(this).apply {
            textSize = 13.5f
            setPadding(0, 0, 0, dp(12))
        }
        secondaryTexts.add(enableStepStatusText)
        secondaryTexts.add(selectStepStatusText)
        inner.addView(enableStepStatusText)
        inner.addView(selectStepStatusText)

        enableImeBtn = MaterialButton(this).apply {
            text = "1. 打开系统输入法设置启用 YaIME"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }
        selectImeBtn = MaterialButton(this).apply {
            text = "2. 切换当前输入法为 YaIME"
            setOnClickListener {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }
        inner.addView(
            enableImeBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        )
        inner.addView(
            selectImeBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        card.addView(inner)
        step3Container.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scaffold.content.addView(step3Container, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun buildStep4Ready(dp: (Int) -> Int, density: Float) {
        step4Container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val card = MaterialCardView(this).apply {
            radius = 16f * density
            cardElevation = 0f
            strokeWidth = dp(1)
        }
        sectionCards.add(card)
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        summaryText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, dp(10))
        }
        primaryTexts.add(summaryText)
        inner.addView(summaryText)

        tryEditText = EditText(this).apply {
            hint = "点此试打刚才选好的中文布局与外观主题…"
            textSize = 15f
            minLines = 2
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        inner.addView(tryEditText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.addView(inner)
        step4Container.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        moreSettingsLinkBtn = MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
            text = "更多设置 ›"
            textSize = 14f
            isAllCaps = false
            minHeight = dp(40)
            insetTop = 0
            insetBottom = 0
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setOnClickListener { completeAndOpenSettings() }
        }
        step4Container.addView(
            moreSettingsLinkBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(6)
            }
        )
        scaffold.content.addView(step4Container, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun makeSelectableOptionCard(
        title: String,
        desc: String,
        density: Float,
        dp: (Int) -> Int,
        onClick: () -> Unit
    ): MaterialCardView {
        val card = MaterialCardView(this).apply {
            radius = 15f * density
            cardElevation = 0f
            strokeWidth = dp(1)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val titleView = TextView(this).apply {
            text = title
            textSize = 15.5f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(4))
        }
        val descView = TextView(this).apply {
            text = desc
            textSize = 13f
        }
        primaryTexts.add(titleView)
        secondaryTexts.add(descView)
        inner.addView(titleView)
        inner.addView(descView)
        card.addView(inner)
        return card
    }

    private fun syncUiState() {
        val s = preferences.current()
        val palette = ThemeCatalog.resolveForContext(this, s.themeId, s.themeAppearanceMode)

        stepBadgeText.text = "步骤 ${currentStep.stepNumber} / ${SetupWizardStep.TOTAL_STEPS}"
        stepTitleText.text = currentStep.title
        stepSubtitleText.text = currentStep.subtitle

        step1Container.visibility = if (currentStep == SetupWizardStep.CHOOSE_LAYOUT) View.VISIBLE else View.GONE
        step2Container.visibility = if (currentStep == SetupWizardStep.CHOOSE_THEME) View.VISIBLE else View.GONE
        step3Container.visibility = if (currentStep == SetupWizardStep.ENABLE_IME) View.VISIBLE else View.GONE
        step4Container.visibility = if (currentStep == SetupWizardStep.READY) View.VISIBLE else View.GONE

        isSyncingUi = true
        luanxuGridSubBox.visibility = if (s.chineseMode == ChineseLayoutMode.LUANXU_17) View.VISIBLE else View.GONE
        luanxuGridToggle.check(
            if (s.luanxu17GridStyle == Luanxu17GridStyle.UNIFORM_6COL) btnGridUniform.id else btnGridSplit.id
        )
        appearanceToggle.check(
            if (s.themeAppearanceMode == ThemeAppearanceMode.FORCE_DARK) btnForceDark.id else btnFollowSystem.id
        )
        isSyncingUi = false

        refreshThemePreviewKeyboard(palette)
        refreshImeSystemStatus(palette)

        val themeName = ThemeCatalog.findById(s.themeId).displayName
        summaryText.text = "当前中文方案：${SettingsSummaryFormatter.chineseSummary(s)}\n当前外观主题：$themeName"

        prevBtn.visibility = if (SetupWizardController.previousStep(currentStep) != null) View.VISIBLE else View.GONE
        if (currentStep == SetupWizardStep.READY) {
            skipOrOpenSettingsBtn.visibility = View.GONE
            nextOrFinishBtn.text = "完成"
        } else {
            skipOrOpenSettingsBtn.visibility = View.VISIBLE
            skipOrOpenSettingsBtn.text = "跳过向导"
            nextOrFinishBtn.text = "下一步"
        }

        applyTheme(palette, s.chineseMode, s.themeId)
    }

    private fun refreshThemePreviewKeyboard(palette: ThemePalette = ThemeCatalog.resolveForContext(this, preferences.current().themeId, preferences.current().themeAppearanceMode)) {
        val s = preferences.current()
        val layout = when (s.chineseMode) {
            ChineseLayoutMode.FULL_PINYIN_26 -> Pinyin26Layout.build()
            ChineseLayoutMode.LUANXU_17 -> when (s.luanxu17GridStyle) {
                Luanxu17GridStyle.UNIFORM_6COL -> Luanxu17Layouts.buildUniform6Col(s.showLuanxuFinalsHint)
                Luanxu17GridStyle.SPLIT_3X3 -> Luanxu17Layouts.buildSplit3x3(s.showLuanxuFinalsHint)
            }
        }
        previewKeyboardView.palette = palette
        previewKeyboardView.setKeyboardLayout(layout)
    }

    private fun refreshImeSystemStatus(
        palette: ThemePalette = ThemeCatalog.resolveForContext(this, preferences.current().themeId, preferences.current().themeAppearanceMode)
    ) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val isSelected = defaultIme.startsWith("$packageName/")
        val setupState = SettingsSummaryFormatter.resolveImeSetupState(isEnabled, isSelected)

        imeStatusTitleText.text = SettingsSummaryFormatter.setupStatusText(setupState)
        enableStepStatusText.text = if (isEnabled) "✓ 第 1 步：已在系统设置中启用 YaIME" else "○ 第 1 步：尚未在系统设置中启用 YaIME"
        selectStepStatusText.text = if (isSelected) "✓ 第 2 步：已将 YaIME 设为当前输入法" else "○ 第 2 步：尚未将 YaIME 设为当前输入法"

        if (!isEnabled) {
            SettingsThemeStyler.styleFilledButton(enableImeBtn, palette)
            SettingsThemeStyler.styleOutlinedButton(selectImeBtn, palette)
        } else if (!isSelected) {
            SettingsThemeStyler.styleOutlinedButton(enableImeBtn, palette)
            SettingsThemeStyler.styleFilledButton(selectImeBtn, palette)
        } else {
            SettingsThemeStyler.styleOutlinedButton(enableImeBtn, palette)
            SettingsThemeStyler.styleOutlinedButton(selectImeBtn, palette)
        }
    }

    private fun applyTheme(palette: ThemePalette, chineseMode: ChineseLayoutMode, activeThemeId: String) {
        val d = resources.displayMetrics.density
        SettingsThemeStyler.applyToWindow(this, scaffold.rootView, palette)
        scaffold.applyChromeTheme(palette)
        stepBadgeText.setTextColor(palette.accentReadable)

        sectionCards.forEach { SettingsThemeStyler.styleCard(it, palette) }
        SettingsThemeStyler.styleCard(cardPinyin26, palette, selected = chineseMode == ChineseLayoutMode.FULL_PINYIN_26)
        SettingsThemeStyler.styleCard(cardLuanxu17, palette, selected = chineseMode == ChineseLayoutMode.LUANXU_17)

        val isDark = palette.isDark
        themeCards.forEach { (themeId, pair) ->
            val (card, swatchStrip) = pair
            val spec = ThemeCatalog.findById(themeId)
            val swatchPalette = ThemeCatalog.resolvePalette(spec.id, isDark)
            SettingsThemeStyler.styleCard(card, palette, selected = themeId == activeThemeId)
            SettingsThemeStyler.populateSwatchStrip(swatchStrip, swatchPalette, palette.cardStroke)
        }

        primaryTexts.forEach { it.setTextColor(palette.primaryText) }
        secondaryTexts.forEach { it.setTextColor(palette.secondaryText) }
        toggleGroups.forEach { SettingsThemeStyler.styleToggleGroup(it, palette) }

        SettingsThemeStyler.styleOutlinedButton(prevBtn, palette)
        SettingsThemeStyler.styleOutlinedButton(skipOrOpenSettingsBtn, palette)
        SettingsThemeStyler.styleFilledButton(nextOrFinishBtn, palette)

        moreSettingsLinkBtn.backgroundTintList = ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)
        moreSettingsLinkBtn.strokeWidth = 0
        moreSettingsLinkBtn.setTextColor(palette.accentReadable)
        moreSettingsLinkBtn.rippleColor = ColorStateList.valueOf(ThemeColorUtils.withAlpha(palette.accentKeyFill, 0x22))

        tryEditText.setTextColor(palette.primaryText)
        tryEditText.setHintTextColor(palette.hintText)
        tryEditText.background = GradientDrawable().apply {
            cornerRadius = 10f * d
            setColor(palette.functionKeyFill)
            setStroke((1f * d).toInt().coerceAtLeast(1), palette.cardStroke)
        }
    }

    private fun completeAndFinish() {
        preferences.setSetupWizardCompleted(true)
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(tryEditText.windowToken, 0)
        if (intent.getBooleanExtra(EXTRA_AUTO_LAUNCHED, false)) {
            finishAffinity()
        } else {
            finish()
        }
    }

    private fun completeAndOpenSettings() {
        preferences.setSetupWizardCompleted(true)
        if (isTaskRoot) {
            startActivity(
                Intent(this, SettingsActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
        }
        finish()
    }

    companion object {
        const val EXTRA_AUTO_LAUNCHED = "auto_launched"
        private const val STATE_STEP_INDEX = "wizard_step_index"
    }
}
