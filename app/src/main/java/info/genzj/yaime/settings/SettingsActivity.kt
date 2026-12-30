package info.genzj.yaime.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog

/**
 * Multi-level Material 3 Settings hub for YaIME.
 * Groups input languages, appearance/behavior, system keyboard access, and About/licenses
 * into scannable navigation rows with live summaries.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var scaffold: SettingsScaffold

    private lateinit var setupCard: MaterialCardView
    private lateinit var setupStatusText: TextView
    private lateinit var enableBtn: MaterialButton
    private lateinit var selectBtn: MaterialButton
    private lateinit var selectBtnParams: LinearLayout.LayoutParams

    private lateinit var chineseRow: SettingsNavRow
    private lateinit var englishRow: SettingsNavRow
    private lateinit var themeRow: SettingsNavRow
    private lateinit var heightRow: SettingsNavRow
    private lateinit var hapticRow: SettingsNavRow
    private lateinit var generalRow: SettingsNavRow
    private lateinit var wizardRow: SettingsNavRow
    private lateinit var systemImeRow: SettingsNavRow
    private lateinit var aboutRow: SettingsNavRow
    private lateinit var buildInfoSummary: AppBuildInfo
    private var hasCheckedAutoWizard: Boolean = false

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val sectionTitles = mutableListOf<TextView>()
    private val secondaryTexts = mutableListOf<TextView>()
    private val filledButtons = mutableListOf<MaterialButton>()
    private val outlinedButtons = mutableListOf<MaterialButton>()
    private val navRows = mutableListOf<SettingsNavRow>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)
        buildInfoSummary = BuildInfoProvider.createStaticInfo(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        scaffold = SettingsUiComponents.createScaffold(
            context = this,
            title = "YaIME 设置",
            onNavigateBack = null
        )

        // --- 1. Conditional Setup / Enable IME Card (hidden once enabled & active) ---
        val setupInner = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "启用输入法", sectionCards, sectionTitles
        )
        setupCard = sectionCards.last()

        setupStatusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, dp(10))
        }
        secondaryTexts.add(setupStatusText)
        setupInner.addView(setupStatusText)

        val setupButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        enableBtn = MaterialButton(this).apply {
            text = "系统设置中启用"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }
        selectBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "切换为 YaIME"
            setOnClickListener {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }
        filledButtons.add(enableBtn)
        outlinedButtons.add(selectBtn)
        setupButtons.addView(
            enableBtn,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        )
        selectBtnParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        setupButtons.addView(selectBtn, selectBtnParams)
        setupInner.addView(setupButtons)

        val wizardLaunchBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "启动快速设置向导"
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, SetupWizardActivity::class.java))
            }
        }
        outlinedButtons.add(wizardLaunchBtn)
        setupInner.addView(
            wizardLaunchBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        )

        // --- 2. Input & Languages ---
        val inputCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "输入与语言", sectionCards, sectionTitles, tightContent = true
        )
        chineseRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = inputCard,
            title = "中文输入",
            showDivider = true
        ) {
            startActivity(Intent(this@SettingsActivity, ChineseSettingsActivity::class.java))
        }
        englishRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = inputCard,
            title = "英文输入",
            showDivider = false
        ) {
            startActivity(Intent(this@SettingsActivity, EnglishSettingsActivity::class.java))
        }
        navRows.add(chineseRow)
        navRows.add(englishRow)

        // --- 3. Appearance & Behavior ---
        val appearanceCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "外观与行为", sectionCards, sectionTitles, tightContent = true
        )
        themeRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = appearanceCard,
            title = "外观主题",
            showDivider = true,
            includeSwatches = true
        ) {
            startActivity(Intent(this@SettingsActivity, ThemeSettingsActivity::class.java))
        }
        heightRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = appearanceCard,
            title = "键盘高度与输入测试",
            showDivider = true
        ) {
            startActivity(Intent(this@SettingsActivity, HeightPreviewActivity::class.java))
        }
        hapticRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = appearanceCard,
            title = "触感反馈",
            showDivider = true
        ) {
            startActivity(Intent(this@SettingsActivity, HapticSettingsActivity::class.java))
        }
        generalRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = appearanceCard,
            title = "通用与剪贴板",
            showDivider = false
        ) {
            startActivity(Intent(this@SettingsActivity, GeneralSettingsActivity::class.java))
        }
        navRows.add(themeRow)
        navRows.add(heightRow)
        navRows.add(hapticRow)
        navRows.add(generalRow)

        // --- 4. System & About ---
        val systemCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "系统与关于", sectionCards, sectionTitles, tightContent = true
        )
        wizardRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = systemCard,
            title = "快速设置向导",
            summary = "重新选择首选中文布局、外观主题与启用引导",
            showDivider = true
        ) {
            startActivity(Intent(this@SettingsActivity, SetupWizardActivity::class.java))
        }
        systemImeRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = systemCard,
            title = "系统输入法与键盘设置",
            summary = "启用、停用或管理已安装的输入法",
            showDivider = true
        ) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        aboutRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = systemCard,
            title = "关于与开源许可",
            summary = buildInfoSummary.headlineVersion(),
            showDivider = false,
            includeBadge = true
        ) {
            startActivity(Intent(this@SettingsActivity, AboutActivity::class.java))
        }
        aboutRow.badgeView?.text = buildInfoSummary.buildBadgeLabel()
        navRows.add(wizardRow)
        navRows.add(systemImeRow)
        navRows.add(aboutRow)

        setContentView(scaffold.rootView)
        refreshStatusAndSummaries()
        applyCurrentTheme()
        maybeAutoLaunchSetupWizard()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshStatusAndSummaries()
        applyCurrentTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
    }

    private fun maybeAutoLaunchSetupWizard() {
        if (hasCheckedAutoWizard) return
        hasCheckedAutoWizard = true
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val isSelected = defaultIme.startsWith("$packageName/")
        val setupState = SettingsSummaryFormatter.resolveImeSetupState(isEnabled, isSelected)
        if (SetupWizardController.shouldAutoLaunchWizard(preferences.current().setupWizardCompleted, setupState)) {
            startActivity(
                Intent(this, SetupWizardActivity::class.java).apply {
                    putExtra(SetupWizardActivity.EXTRA_AUTO_LAUNCHED, true)
                }
            )
        }
    }

    private fun refreshStatusAndSummaries() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val isSelected = defaultIme.startsWith("$packageName/")

        val setupState = SettingsSummaryFormatter.resolveImeSetupState(isEnabled, isSelected)
        setupCard.visibility = if (SettingsSummaryFormatter.shouldShowSetupCard(setupState)) View.VISIBLE else View.GONE
        setupStatusText.text = SettingsSummaryFormatter.setupStatusText(setupState)
        enableBtn.visibility = if (setupState == ImeSetupState.NOT_ENABLED) View.VISIBLE else View.GONE
        selectBtn.layoutParams = selectBtnParams.apply {
            marginStart = 0
        }

        val s = preferences.current()
        val isDark = ThemeCatalog.isDarkMode(this, s.themeAppearanceMode)
        val themeSpec = ThemeCatalog.findById(s.themeId)

        setRowSummary(chineseRow, SettingsSummaryFormatter.chineseSummary(s))
        setRowSummary(englishRow, SettingsSummaryFormatter.englishSummary(s))
        setRowSummary(themeRow, SettingsSummaryFormatter.themeSummary(themeSpec.displayName, s.themeAppearanceMode, isDark))
        setRowSummary(heightRow, SettingsSummaryFormatter.heightSummary(s))
        setRowSummary(hapticRow, SettingsSummaryFormatter.hapticSummary(s))
        setRowSummary(
            generalRow,
            SettingsSummaryFormatter.generalSummary(
                getString(s.uiLabelLanguage.displayNameRes),
                s.clipboardTtlDays
            )
        )
    }

    private fun setRowSummary(row: SettingsNavRow, text: String) {
        row.summaryView.text = text
        row.summaryView.visibility = if (text.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun applyCurrentTheme() {
        val s = preferences.current()
        val palette = ThemeCatalog.resolveForContext(this, s.themeId, s.themeAppearanceMode)

        SettingsThemeStyler.applyToWindow(this, scaffold.rootView, palette)
        scaffold.applyChromeTheme(palette)

        sectionCards.forEach { SettingsThemeStyler.styleCard(it, palette) }
        sectionTitles.forEachIndexed { idx, title ->
            title.setTextColor(if (idx == 0) palette.primaryText else palette.accentReadable)
        }
        secondaryTexts.forEach { it.setTextColor(palette.secondaryText) }
        filledButtons.forEach { SettingsThemeStyler.styleFilledButton(it, palette) }

        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val isEnabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        if (isEnabled) {
            SettingsThemeStyler.styleFilledButton(selectBtn, palette)
        } else {
            outlinedButtons.forEach { SettingsThemeStyler.styleOutlinedButton(it, palette) }
        }

        val isOfficial = buildInfoSummary.isOfficialRelease && !buildInfoSummary.isDebugBuild
        navRows.forEach { row ->
            SettingsUiComponents.styleNavRow(
                context = this,
                row = row,
                palette = palette,
                badgeAccent = (row === aboutRow) && isOfficial
            )
        }
    }
}
