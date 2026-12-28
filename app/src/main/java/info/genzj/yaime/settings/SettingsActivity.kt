package info.genzj.yaime.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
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
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import info.genzj.yaime.R
import info.genzj.yaime.YaImeApplication
import info.genzj.yaime.haptics.HapticController
import info.genzj.yaime.haptics.HapticEvent
import info.genzj.yaime.haptics.HapticStrength
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.prefs.UiLabelLanguage
import info.genzj.yaime.rime.RimeAssetManager
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeAppearanceMode
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Minimal, modern Material 3 Settings & Onboarding activity for YaIME.
 * Dynamically styled to follow the user's selected YaIME color palette.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var hapticController: HapticController
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var rootView: LinearLayout
    private lateinit var toolbarContainer: LinearLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var toolbarDivider: View
    private lateinit var setupStatusText: TextView
    private lateinit var themeSummaryText: TextView
    private lateinit var themeVariantBadge: TextView
    private lateinit var themeSubHintText: TextView
    private lateinit var themeSwatchStrip: LinearLayout
    private lateinit var themeAppearanceGroup: MaterialButtonToggleGroup
    private lateinit var btnThemeFollowSystem: MaterialButton
    private lateinit var btnThemeForceDark: MaterialButton
    private var isSyncingThemeAppearanceUi: Boolean = false
    private lateinit var heightSummaryText: TextView
    private lateinit var englishAutoCapSwitch: MaterialSwitch
    private var isSyncingEnglishUi: Boolean = false
    private lateinit var uiLabelLangRow1: MaterialButtonToggleGroup
    private lateinit var uiLabelLangRow2: MaterialButtonToggleGroup
    private lateinit var btnUiLangFollowLayout: MaterialButton
    private lateinit var btnUiLangFollowSystem: MaterialButton
    private lateinit var btnUiLangForceChinese: MaterialButton
    private lateinit var btnUiLangForceEnglish: MaterialButton
    private lateinit var uiLabelLangSummaryText: TextView
    private var isSyncingUiLabelLangUi: Boolean = false
    private lateinit var hapticSwitch: MaterialSwitch
    private lateinit var hapticThemeSummaryText: TextView
    private lateinit var hapticThemeBadge: TextView
    private lateinit var hapticGroup: MaterialButtonToggleGroup
    private lateinit var btnHapticLight: MaterialButton
    private lateinit var btnHapticMed: MaterialButton
    private lateinit var btnHapticStrong: MaterialButton
    private var isSyncingHapticUi: Boolean = false
    private lateinit var clipboardTtlValueText: TextView
    private lateinit var clipboardTtlGroup: MaterialButtonToggleGroup
    private lateinit var btnTtl1: MaterialButton
    private lateinit var btnTtl3: MaterialButton
    private lateinit var btnTtl7: MaterialButton
    private lateinit var btnTtl30: MaterialButton
    private var isSyncingClipboardUi: Boolean = false
    private lateinit var aboutVersionText: TextView
    private lateinit var aboutBuildBadge: TextView
    private lateinit var aboutDetailsText: TextView
    private lateinit var currentBuildInfo: AppBuildInfo

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val sectionTitles = mutableListOf<TextView>()
    private val primaryTexts = mutableListOf<TextView>()
    private val secondaryTexts = mutableListOf<TextView>()
    private val filledButtons = mutableListOf<MaterialButton>()
    private val outlinedButtons = mutableListOf<MaterialButton>()
    private val toggleGroups = mutableListOf<MaterialButtonToggleGroup>()
    private val switches = mutableListOf<MaterialSwitch>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)
        hapticController = HapticController(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        toolbarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        toolbar = MaterialToolbar(this).apply {
            title = "YaIME 设置"
        }
        toolbarContainer.addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            toolbarContainer.setPadding(0, bars.top, 0, 0)
            insets
        }
        rootView.addView(toolbarContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        toolbarDivider = View(this)
        rootView.addView(toolbarDivider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1)))

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        // --- 1. Setup / Enable IME Card ---
        val setupCard = makeSectionCard(content, "启用输入法")
        setupStatusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, dp(10))
        }
        secondaryTexts.add(setupStatusText)
        setupCard.addView(setupStatusText)

        val setupButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val enableBtn = MaterialButton(this).apply {
            text = "系统设置中启用"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }
        val selectBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "切换为 YaIME"
            setOnClickListener {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }
        filledButtons.add(enableBtn)
        outlinedButtons.add(selectBtn)
        setupButtons.addView(enableBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        setupButtons.addView(selectBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        setupCard.addView(setupButtons)

        val current = preferences.current()
        hapticController.applySettings(current)

        // --- 2. Appearance & Theme Card ---
        val themeCard = makeSectionCard(content, "外观主题")
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val themeInfoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val themeHeadline = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        themeSummaryText = TextView(this).apply {
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        primaryTexts.add(themeSummaryText)
        themeVariantBadge = TextView(this).apply {
            textSize = 11.5f
            setPadding(dp(7), dp(2), dp(7), dp(2))
        }
        themeHeadline.addView(themeSummaryText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(8)
        })
        themeHeadline.addView(themeVariantBadge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        themeSubHintText = TextView(this).apply {
            textSize = 12.5f
            setPadding(0, dp(3), 0, 0)
        }
        secondaryTexts.add(themeSubHintText)

        themeInfoCol.addView(themeHeadline)
        themeInfoCol.addView(themeSubHintText)

        themeSwatchStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, 0, 0)
        }
        themeRow.addView(themeInfoCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        themeRow.addView(themeSwatchStrip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        themeCard.addView(themeRow)

        themeAppearanceGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnThemeFollowSystem = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = ThemeAppearanceMode.FOLLOW_SYSTEM.displayName
        }
        btnThemeForceDark = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = ThemeAppearanceMode.FORCE_DARK.displayName
        }
        themeAppearanceGroup.addView(btnThemeFollowSystem, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        themeAppearanceGroup.addView(btnThemeForceDark, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        themeAppearanceGroup.check(
            if (current.themeAppearanceMode == ThemeAppearanceMode.FORCE_DARK) {
                btnThemeForceDark.id
            } else {
                btnThemeFollowSystem.id
            }
        )
        themeAppearanceGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isSyncingThemeAppearanceUi) return@addOnButtonCheckedListener
            val mode = if (checkedId == btnThemeForceDark.id) {
                ThemeAppearanceMode.FORCE_DARK
            } else {
                ThemeAppearanceMode.FOLLOW_SYSTEM
            }
            if (preferences.current().themeAppearanceMode != mode) {
                preferences.setThemeAppearanceMode(mode)
                hapticController.perform(HapticEvent.KEY_TAP)
                applyCurrentTheme()
            }
        }
        toggleGroups.add(themeAppearanceGroup)
        themeCard.addView(
            themeAppearanceGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        )

        val openThemeBtn = MaterialButton(this).apply {
            text = "选择主题并预览"
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, ThemeSettingsActivity::class.java))
            }
        }
        filledButtons.add(openThemeBtn)
        themeCard.addView(openThemeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 3. Chinese Input Layout Settings ---
        val lxCard = makeSectionCard(content, "中文输入布局")

        val activeSchemaLabel = TextView(this).apply {
            text = "当前方案：百度乱序17拼音"
            textSize = 14f
            setPadding(0, 0, 0, dp(8))
        }
        primaryTexts.add(activeSchemaLabel)
        lxCard.addView(activeSchemaLabel)

        val gridLabel = TextView(this).apply {
            text = "键位排布风格"
            textSize = 13.5f
            setPadding(0, 0, 0, dp(6))
        }
        secondaryTexts.add(gridLabel)
        lxCard.addView(gridLabel)

        val gridGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val btnUniform = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "6列均匀网格"
        }
        val btnSplit = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "左右分离+中栏标点"
        }
        gridGroup.addView(btnUniform, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        gridGroup.addView(btnSplit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        gridGroup.check(
            if (current.luanxu17GridStyle == Luanxu17GridStyle.UNIFORM_6COL) btnUniform.id else btnSplit.id
        )
        gridGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val style = if (checkedId == btnUniform.id) Luanxu17GridStyle.UNIFORM_6COL else Luanxu17GridStyle.SPLIT_3X3
            preferences.setLuanxu17GridStyle(style)
        }
        toggleGroups.add(gridGroup)
        lxCard.addView(gridGroup, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        val finalsSwitch = MaterialSwitch(this).apply {
            text = "按键上显示韵母映射提示 (如 a ia ua)"
            isChecked = current.showLuanxuFinalsHint
            setOnCheckedChangeListener { _, isChecked ->
                preferences.setShowLuanxuFinalsHint(isChecked)
            }
        }
        switches.add(finalsSwitch)
        lxCard.addView(finalsSwitch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 4. English Input Settings ---
        val enCard = makeSectionCard(content, "英文输入")
        val enGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val btnEn26 = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "26键全键盘"
        }
        val btnEn9 = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "9键 T9 预测"
        }
        enGroup.addView(btnEn26, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        enGroup.addView(btnEn9, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        enGroup.check(if (current.englishMode == EnglishLayoutMode.QWERTY_26) btnEn26.id else btnEn9.id)
        enGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val mode = if (checkedId == btnEn26.id) EnglishLayoutMode.QWERTY_26 else EnglishLayoutMode.T9_9
            preferences.setEnglishMode(mode)
        }
        toggleGroups.add(enGroup)
        enCard.addView(
            enGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        )

        englishAutoCapSwitch = MaterialSwitch(this).apply {
            text = "句首自动大写"
            isChecked = current.englishAutoCapitalize
            setOnCheckedChangeListener { _, isChecked ->
                if (!isSyncingEnglishUi) {
                    preferences.setEnglishAutoCapitalize(isChecked)
                }
            }
        }
        switches.add(englishAutoCapSwitch)
        enCard.addView(
            englishAutoCapSwitch,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        // --- 4b. Symbol & Numpad Label Language ---
        val uiLangCard = makeSectionCard(content, getString(R.string.settings_ui_label_language_title))
        uiLabelLangRow1 = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = false
        }
        uiLabelLangRow2 = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = false
        }
        btnUiLangFollowLayout = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = getString(UiLabelLanguage.FOLLOW_INPUT_LAYOUT.displayNameRes)
        }
        btnUiLangFollowSystem = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = getString(UiLabelLanguage.FOLLOW_SYSTEM.displayNameRes)
        }
        btnUiLangForceChinese = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = getString(UiLabelLanguage.FORCE_CHINESE.displayNameRes)
        }
        btnUiLangForceEnglish = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = getString(UiLabelLanguage.FORCE_ENGLISH.displayNameRes)
        }
        uiLabelLangRow1.addView(btnUiLangFollowLayout, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        uiLabelLangRow1.addView(btnUiLangFollowSystem, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        uiLabelLangRow2.addView(btnUiLangForceChinese, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        uiLabelLangRow2.addView(btnUiLangForceEnglish, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        fun selectUiLabelLanguage(lang: UiLabelLanguage) {
            if (isSyncingUiLabelLangUi) return
            preferences.setUiLabelLanguage(lang)
            refreshUiLabelLanguageUi()
        }
        btnUiLangFollowLayout.setOnClickListener { selectUiLabelLanguage(UiLabelLanguage.FOLLOW_INPUT_LAYOUT) }
        btnUiLangFollowSystem.setOnClickListener { selectUiLabelLanguage(UiLabelLanguage.FOLLOW_SYSTEM) }
        btnUiLangForceChinese.setOnClickListener { selectUiLabelLanguage(UiLabelLanguage.FORCE_CHINESE) }
        btnUiLangForceEnglish.setOnClickListener { selectUiLabelLanguage(UiLabelLanguage.FORCE_ENGLISH) }

        toggleGroups.add(uiLabelLangRow1)
        toggleGroups.add(uiLabelLangRow2)
        uiLangCard.addView(
            uiLabelLangRow1,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        )
        uiLangCard.addView(
            uiLabelLangRow2,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        )
        uiLabelLangSummaryText = TextView(this).apply {
            textSize = 13f
        }
        secondaryTexts.add(uiLabelLangSummaryText)
        uiLangCard.addView(
            uiLabelLangSummaryText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        // --- 5. Keyboard Height Preview ---
        val heightCard = makeSectionCard(content, "键盘高度")
        heightSummaryText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, dp(10))
        }
        secondaryTexts.add(heightSummaryText)
        heightCard.addView(heightSummaryText)
        val openHeightBtn = MaterialButton(this).apply {
            text = "拖动调整并实时预览高度"
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, HeightPreviewActivity::class.java))
            }
        }
        filledButtons.add(openHeightBtn)
        heightCard.addView(openHeightBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 6. Haptic Feedback ---
        val hapticCard = makeSectionCard(content, "触感反馈")
        hapticSwitch = MaterialSwitch(this).apply {
            text = "启用按键振动反馈"
            isChecked = current.hapticEnabled
            setOnCheckedChangeListener { _, isChecked ->
                if (isSyncingHapticUi) return@setOnCheckedChangeListener
                preferences.setHapticEnabled(isChecked)
                hapticController.applySettings(preferences.current())
                if (isChecked) hapticController.performPreview(HapticEvent.KEY_MODIFIER)
                refreshHapticSummary()
            }
        }
        switches.add(hapticSwitch)
        hapticCard.addView(hapticSwitch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        val hapticHeadline = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        hapticThemeSummaryText = TextView(this).apply {
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        primaryTexts.add(hapticThemeSummaryText)
        hapticThemeBadge = TextView(this).apply {
            textSize = 11.5f
            setPadding(dp(7), dp(2), dp(7), dp(2))
        }
        hapticHeadline.addView(
            hapticThemeSummaryText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            }
        )
        hapticHeadline.addView(
            hapticThemeBadge,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        hapticCard.addView(hapticHeadline)

        hapticGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        fun makeQuickStrengthBtn(strength: HapticStrength): MaterialButton =
            MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId()
                text = strength.displayName
                setOnClickListener {
                    preferences.setHapticStrength(strength)
                    hapticController.applySettings(preferences.current())
                    hapticController.performPreview(HapticEvent.KEY_TAP)
                    refreshHapticSummary()
                }
            }
        btnHapticLight = makeQuickStrengthBtn(HapticStrength.LIGHT)
        btnHapticMed = makeQuickStrengthBtn(HapticStrength.MEDIUM)
        btnHapticStrong = makeQuickStrengthBtn(HapticStrength.STRONG)
        hapticGroup.addView(btnHapticLight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hapticGroup.addView(btnHapticMed, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hapticGroup.addView(btnHapticStrong, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hapticGroup.check(
            when (current.hapticStrength) {
                HapticStrength.LIGHT -> btnHapticLight.id
                HapticStrength.MEDIUM -> btnHapticMed.id
                HapticStrength.STRONG -> btnHapticStrong.id
            }
        )
        toggleGroups.add(hapticGroup)
        hapticCard.addView(hapticGroup, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        val openHapticStudioBtn = MaterialButton(this).apply {
            text = "选择触感主题并即刻体验"
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, HapticSettingsActivity::class.java))
            }
        }
        filledButtons.add(openHapticStudioBtn)
        hapticCard.addView(openHapticStudioBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 7. Clipboard Settings ---
        val clipboardCard = makeSectionCard(content, "剪贴板")
        val clipboardDesc = TextView(this).apply {
            text = "活动剪贴板最多保留 30 条记录。打开剪贴板前自动清理超过保留天数的活动记录，固定剪贴板不受影响。"
            textSize = 13f
            setPadding(0, 0, 0, dp(10))
        }
        secondaryTexts.add(clipboardDesc)
        clipboardCard.addView(clipboardDesc)

        clipboardTtlGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = false
        }
        fun makeTtlPresetBtn(days: Int): MaterialButton =
            MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId()
                text = "${days}天"
                setOnClickListener {
                    if (isSyncingClipboardUi) return@setOnClickListener
                    preferences.setClipboardTtlDays(days)
                    refreshClipboardTtlUi()
                }
            }
        btnTtl1 = makeTtlPresetBtn(1)
        btnTtl3 = makeTtlPresetBtn(3)
        btnTtl7 = makeTtlPresetBtn(7)
        btnTtl30 = makeTtlPresetBtn(30)
        clipboardTtlGroup.addView(btnTtl1, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        clipboardTtlGroup.addView(btnTtl3, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        clipboardTtlGroup.addView(btnTtl7, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        clipboardTtlGroup.addView(btnTtl30, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        toggleGroups.add(clipboardTtlGroup)
        clipboardCard.addView(
            clipboardTtlGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        )

        val ttlStepperRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val btnTtlMinus = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "−"
            textSize = 18f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                val cur = preferences.current().clipboardTtlDays
                preferences.setClipboardTtlDays(cur - 1)
                refreshClipboardTtlUi()
            }
        }
        clipboardTtlValueText = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { showCustomClipboardTtlDialog() }
        }
        primaryTexts.add(clipboardTtlValueText)
        val btnTtlPlus = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "+"
            textSize = 18f
            minWidth = 0
            minimumWidth = 0
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                val cur = preferences.current().clipboardTtlDays
                preferences.setClipboardTtlDays(cur + 1)
                refreshClipboardTtlUi()
            }
        }
        outlinedButtons.add(btnTtlMinus)
        outlinedButtons.add(btnTtlPlus)
        ttlStepperRow.addView(btnTtlMinus, LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT))
        ttlStepperRow.addView(
            clipboardTtlValueText,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
                marginEnd = dp(8)
            }
        )
        ttlStepperRow.addView(btnTtlPlus, LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT))
        clipboardCard.addView(ttlStepperRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 8. RIME Engine & Rime-ICE Info ---
        val rimeCard = makeSectionCard(content, "RIME 引擎与雾凇词库")
        val rev = RimeAssetManager(this).readBundledRimeIceRevision()
        val infoText = TextView(this).apply {
            text = "引擎：RIME (librime + librime-lua)\n词库来源：iDvel/rime-ice ($rev)\n内置方案：百度乱序17拼音 · 英文全键盘 · 英文 T9"
            textSize = 13f
            setPadding(0, 0, 0, dp(10))
        }
        secondaryTexts.add(infoText)
        rimeCard.addView(infoText)

        val redeployBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "重新部署 RIME 词库"
            setOnClickListener { btn ->
                btn.isEnabled = false
                Toast.makeText(this@SettingsActivity, "正在重新部署 RIME…", Toast.LENGTH_SHORT).show()
                uiScope.launch {
                    val engine = (application as YaImeApplication).rimeEngine
                    val ok = engine.redeploy()
                    btn.isEnabled = true
                    Toast.makeText(
                        this@SettingsActivity,
                        if (ok) "RIME 部署完成" else "RIME 部署失败",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        outlinedButtons.add(redeployBtn)
        rimeCard.addView(redeployBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 8. About, Build Provenance & Open-Source Licenses ---
        val aboutCard = makeSectionCard(content, "关于与开源许可")
        currentBuildInfo = BuildInfoProvider.createStaticInfo(this)

        val aboutHeadline = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        aboutVersionText = TextView(this).apply {
            text = currentBuildInfo.headlineVersion()
            textSize = 14.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        primaryTexts.add(aboutVersionText)

        aboutBuildBadge = TextView(this).apply {
            text = currentBuildInfo.buildBadgeLabel()
            textSize = 11f
            setPadding(dp(7), dp(2), dp(7), dp(2))
        }
        aboutHeadline.addView(
            aboutVersionText,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        )
        aboutHeadline.addView(
            aboutBuildBadge,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        aboutCard.addView(aboutHeadline)

        aboutDetailsText = TextView(this).apply {
            text = currentBuildInfo.formatSettingsDetails()
            textSize = 12.5f
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(0, 0, 0, dp(10))
            setTextIsSelectable(true)
        }
        secondaryTexts.add(aboutDetailsText)
        aboutCard.addView(aboutDetailsText)

        val aboutButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val licensesBtn = MaterialButton(this).apply {
            text = "开源许可与致谢"
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, LicensesActivity::class.java))
            }
        }
        val copyBuildBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "复制版本信息"
            setOnClickListener {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("YaIME Build Info", currentBuildInfo.formatClipboardReport()))
                Toast.makeText(this@SettingsActivity, "已复制版本与构建信息", Toast.LENGTH_SHORT).show()
            }
        }
        filledButtons.add(licensesBtn)
        outlinedButtons.add(copyBuildBtn)
        aboutButtons.addView(
            licensesBtn,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        )
        aboutButtons.addView(
            copyBuildBtn,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        aboutCard.addView(aboutButtons)

        uiScope.launch {
            val (abi, sha256) = withContext(Dispatchers.IO) {
                BuildInfoProvider.resolveNativeLibInfo(applicationContext)
            }
            currentBuildInfo = currentBuildInfo.copy(
                nativeLibAbi = abi,
                nativeLibSha256 = sha256 ?: "unavailable"
            )
            aboutDetailsText.text = currentBuildInfo.formatSettingsDetails()
        }

        scroll.addView(content)
        rootView.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(rootView)

        refreshHapticSummary()
        refreshClipboardTtlUi()
        applyCurrentTheme()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        applyCurrentTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
        uiScope.cancel()
    }

    private fun resolveCurrentPalette(): ThemePalette {
        val settings = preferences.current()
        return ThemeCatalog.resolveForContext(this, settings.themeId, settings.themeAppearanceMode)
    }

    private fun applyCurrentTheme() {
        val settings = preferences.current()
        val appearanceMode = settings.themeAppearanceMode
        val isDark = ThemeCatalog.isDarkMode(this, appearanceMode)
        val spec = ThemeCatalog.findById(settings.themeId)
        val palette = spec.palette(isDark)

        SettingsThemeStyler.applyToWindow(this, rootView, palette)
        toolbarContainer.setBackgroundColor(palette.toolbarBackground)
        SettingsThemeStyler.styleToolbar(toolbar, palette)
        toolbarDivider.setBackgroundColor(palette.divider)

        sectionCards.forEach { SettingsThemeStyler.styleCard(it, palette) }
        sectionTitles.forEach { it.setTextColor(palette.primaryText) }
        primaryTexts.forEach { it.setTextColor(palette.primaryText) }
        secondaryTexts.forEach { it.setTextColor(palette.secondaryText) }
        filledButtons.forEach { SettingsThemeStyler.styleFilledButton(it, palette) }
        outlinedButtons.forEach { SettingsThemeStyler.styleOutlinedButton(it, palette) }
        toggleGroups.forEach { SettingsThemeStyler.styleToggleGroup(it, palette) }
        switches.forEach { SettingsThemeStyler.styleSwitch(it, palette) }

        themeSummaryText.text = spec.displayName
        themeVariantBadge.text = when (appearanceMode) {
            ThemeAppearanceMode.FORCE_DARK -> "${spec.variantLabel(true)} · 强制深色"
            ThemeAppearanceMode.FOLLOW_SYSTEM -> "${spec.variantLabel(isDark)} · ${if (isDark) "深色" else "浅色"}"
        }
        themeSubHintText.text = when (appearanceMode) {
            ThemeAppearanceMode.FORCE_DARK -> "已强制深色，键盘与设置均使用深色配色"
            ThemeAppearanceMode.FOLLOW_SYSTEM -> "随系统深浅色切换，键盘与设置统一配色"
        }
        SettingsThemeStyler.styleBadgePill(themeVariantBadge, palette, accent = false)
        SettingsThemeStyler.styleBadgePill(hapticThemeBadge, palette, accent = false)
        clipboardTtlValueText.background = GradientDrawable().apply {
            cornerRadius = 10f * resources.displayMetrics.density
            setColor(palette.punctStripFill)
            setStroke((1f * resources.displayMetrics.density).toInt().coerceAtLeast(1), palette.cardStroke)
        }
        SettingsThemeStyler.styleBadgePill(
            aboutBuildBadge,
            palette,
            accent = currentBuildInfo.isOfficialRelease && !currentBuildInfo.isDebugBuild
        )
        SettingsThemeStyler.populateSwatchStrip(
            container = themeSwatchStrip,
            previewPalette = palette,
            borderColor = palette.cardStroke,
            dotSizeDp = 14,
            gapDp = 4
        )
    }

    private fun refreshStatus() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val isSelected = defaultIme.startsWith("$packageName/")

        setupStatusText.text = when {
            isEnabled && isSelected -> "状态：已启用并设为当前输入法 ✓"
            isEnabled -> "状态：已在系统启用，点击“切换为 YaIME”即可使用"
            else -> "状态：尚未启用，请先在系统设置中开启 YaIME"
        }

        val s = preferences.current()
        isSyncingThemeAppearanceUi = true
        themeAppearanceGroup.check(
            if (s.themeAppearanceMode == ThemeAppearanceMode.FORCE_DARK) {
                btnThemeForceDark.id
            } else {
                btnThemeFollowSystem.id
            }
        )
        isSyncingThemeAppearanceUi = false
        heightSummaryText.text = "竖屏：${s.keyboardHeightPortraitDp} dp · 横屏：${s.keyboardHeightLandscapeDp} dp"
        isSyncingEnglishUi = true
        englishAutoCapSwitch.isChecked = s.englishAutoCapitalize
        isSyncingEnglishUi = false
        refreshUiLabelLanguageUi()
        hapticController.applySettings(s)
        isSyncingHapticUi = true
        hapticSwitch.isChecked = s.hapticEnabled
        hapticGroup.check(
            when (s.hapticStrength) {
                HapticStrength.LIGHT -> btnHapticLight.id
                HapticStrength.MEDIUM -> btnHapticMed.id
                HapticStrength.STRONG -> btnHapticStrong.id
            }
        )
        isSyncingHapticUi = false
        refreshHapticSummary()
        refreshClipboardTtlUi()
    }

    private fun refreshUiLabelLanguageUi() {
        val lang = preferences.current().uiLabelLanguage
        isSyncingUiLabelLangUi = true
        uiLabelLangRow1.clearChecked()
        uiLabelLangRow2.clearChecked()
        when (lang) {
            UiLabelLanguage.FOLLOW_INPUT_LAYOUT -> uiLabelLangRow1.check(btnUiLangFollowLayout.id)
            UiLabelLanguage.FOLLOW_SYSTEM -> uiLabelLangRow1.check(btnUiLangFollowSystem.id)
            UiLabelLanguage.FORCE_CHINESE -> uiLabelLangRow2.check(btnUiLangForceChinese.id)
            UiLabelLanguage.FORCE_ENGLISH -> uiLabelLangRow2.check(btnUiLangForceEnglish.id)
        }
        uiLabelLangSummaryText.text = getString(lang.summaryRes)
        isSyncingUiLabelLangUi = false
    }

    private fun refreshClipboardTtlUi() {
        val days = preferences.current().clipboardTtlDays
        isSyncingClipboardUi = true
        clipboardTtlValueText.text = "保留 $days 天（点击自定义）"
        val matchId = when (days) {
            1 -> btnTtl1.id
            3 -> btnTtl3.id
            7 -> btnTtl7.id
            30 -> btnTtl30.id
            else -> View.NO_ID
        }
        if (matchId == View.NO_ID) {
            clipboardTtlGroup.clearChecked()
        } else {
            clipboardTtlGroup.check(matchId)
        }
        isSyncingClipboardUi = false
    }

    private fun showCustomClipboardTtlDialog() {
        val d = resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val palette = resolveCurrentPalette()
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(preferences.current().clipboardTtlDays.toString())
            setSelection(text.length)
            hint = "${ImePreferences.MIN_CLIPBOARD_TTL_DAYS}–${ImePreferences.MAX_CLIPBOARD_TTL_DAYS}"
            setTextColor(palette.primaryText)
            setHintTextColor(palette.hintText)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * d).toInt(), pad, 0)
            addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("自定义活动剪贴板保留天数")
            .setMessage("范围：${ImePreferences.MIN_CLIPBOARD_TTL_DAYS} 至 ${ImePreferences.MAX_CLIPBOARD_TTL_DAYS} 天（默认 ${ImePreferences.DEFAULT_CLIPBOARD_TTL_DAYS} 天）")
            .setView(container)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定") { _, _ ->
                val parsed = input.text?.toString()?.trim()?.toIntOrNull()
                if (parsed == null) {
                    Toast.makeText(this, "请输入有效天数", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val clamped = ImePreferences.clampClipboardTtlDays(parsed)
                preferences.setClipboardTtlDays(clamped)
                refreshClipboardTtlUi()
            }
            .create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
                cornerRadius = 20f * d
                setColor(palette.cardBackground)
                setStroke((1f * d).toInt().coerceAtLeast(1), palette.cardStroke)
            })
            dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.setTextColor(palette.primaryText)
            dialog.findViewById<TextView>(android.R.id.message)?.setTextColor(palette.secondaryText)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(palette.accentReadable)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(palette.secondaryText)
        }
        dialog.show()
    }

    private fun refreshHapticSummary() {
        val s = preferences.current()
        hapticThemeSummaryText.text = "当前主题：${s.hapticTheme.displayName}"
        hapticThemeBadge.text = buildString {
            if (!s.hapticEnabled) append("已关闭 · ")
            append(s.hapticTheme.badgeLabel)
            if (s.hapticTheme.supportsCustomDuration) {
                append(" · ")
                append(s.hapticClassicDuration.shortLabel)
            }
        }
    }

    private fun makeSectionCard(parent: LinearLayout, title: String): LinearLayout {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val card = MaterialCardView(this).apply {
            radius = 16f * d
            cardElevation = 0f
            strokeWidth = dp(1)
        }
        sectionCards.add(card)
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val titleView = TextView(this).apply {
            text = title
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            gravity = Gravity.START
            setPadding(0, 0, 0, dp(10))
        }
        sectionTitles.add(titleView)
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
}
