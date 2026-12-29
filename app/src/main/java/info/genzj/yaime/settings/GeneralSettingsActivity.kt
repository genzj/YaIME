package info.genzj.yaime.settings

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import info.genzj.yaime.R
import info.genzj.yaime.YaImeApplication
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.prefs.UiLabelLanguage
import info.genzj.yaime.rime.RimeAssetManager
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Second-level settings screen for shared interface label language, clipboard retention,
 * and RIME engine / wordlist redeployment.
 */
class GeneralSettingsActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var scaffold: SettingsScaffold
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var uiLabelLangRow1: MaterialButtonToggleGroup
    private lateinit var uiLabelLangRow2: MaterialButtonToggleGroup
    private lateinit var btnUiLangFollowLayout: MaterialButton
    private lateinit var btnUiLangFollowSystem: MaterialButton
    private lateinit var btnUiLangForceChinese: MaterialButton
    private lateinit var btnUiLangForceEnglish: MaterialButton
    private lateinit var uiLabelLangSummaryText: TextView
    private var isSyncingUiLabelLangUi: Boolean = false

    private lateinit var clipboardTtlValueText: TextView
    private lateinit var clipboardTtlGroup: MaterialButtonToggleGroup
    private lateinit var btnTtl1: MaterialButton
    private lateinit var btnTtl3: MaterialButton
    private lateinit var btnTtl7: MaterialButton
    private lateinit var btnTtl30: MaterialButton
    private var isSyncingClipboardUi: Boolean = false

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val sectionTitles = mutableListOf<TextView>()
    private val primaryTexts = mutableListOf<TextView>()
    private val secondaryTexts = mutableListOf<TextView>()
    private val outlinedButtons = mutableListOf<MaterialButton>()
    private val toggleGroups = mutableListOf<MaterialButtonToggleGroup>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        scaffold = SettingsUiComponents.createScaffold(
            context = this,
            title = getString(R.string.general_settings_title),
            onNavigateBack = { finish() }
        )

        // --- 1. Symbol & Numpad Label Language ---
        val uiLangCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, getString(R.string.settings_ui_label_language_title), sectionCards, sectionTitles
        )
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
        uiLabelLangSummaryText = TextView(this).apply { textSize = 13f }
        secondaryTexts.add(uiLabelLangSummaryText)
        uiLangCard.addView(
            uiLabelLangSummaryText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        // --- 2. Clipboard Settings ---
        val clipboardCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "剪贴板", sectionCards, sectionTitles
        )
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
                preferences.setClipboardTtlDays(preferences.current().clipboardTtlDays - 1)
                refreshClipboardTtlUi()
            }
        }
        clipboardTtlValueText = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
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
                preferences.setClipboardTtlDays(preferences.current().clipboardTtlDays + 1)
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

        // --- 3. RIME Engine & Rime-ICE Info ---
        val rimeCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "RIME 引擎与雾凇词库", sectionCards, sectionTitles
        )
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
                Toast.makeText(this@GeneralSettingsActivity, "正在重新部署 RIME…", Toast.LENGTH_SHORT).show()
                uiScope.launch {
                    val engine = (application as YaImeApplication).rimeEngine
                    val ok = engine.redeploy()
                    btn.isEnabled = true
                    Toast.makeText(
                        this@GeneralSettingsActivity,
                        if (ok) "RIME 部署完成" else "RIME 部署失败",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        outlinedButtons.add(redeployBtn)
        rimeCard.addView(redeployBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        setContentView(scaffold.rootView)
        refreshUiLabelLanguageUi()
        refreshClipboardTtlUi()
        applyCurrentTheme()
    }

    override fun onResume() {
        super.onResume()
        refreshUiLabelLanguageUi()
        refreshClipboardTtlUi()
        applyCurrentTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
        uiScope.cancel()
    }

    private fun resolveCurrentPalette(): ThemePalette {
        val s = preferences.current()
        return ThemeCatalog.resolveForContext(this, s.themeId, s.themeAppearanceMode)
    }

    private fun applyCurrentTheme() {
        val palette = resolveCurrentPalette()
        SettingsThemeStyler.applyToWindow(this, scaffold.rootView, palette)
        scaffold.applyChromeTheme(palette)
        sectionCards.forEach { SettingsThemeStyler.styleCard(it, palette) }
        sectionTitles.forEach { it.setTextColor(palette.primaryText) }
        primaryTexts.forEach { it.setTextColor(palette.primaryText) }
        secondaryTexts.forEach { it.setTextColor(palette.secondaryText) }
        outlinedButtons.forEach { SettingsThemeStyler.styleOutlinedButton(it, palette) }
        toggleGroups.forEach { SettingsThemeStyler.styleToggleGroup(it, palette) }
        clipboardTtlValueText.background = GradientDrawable().apply {
            cornerRadius = 10f * resources.displayMetrics.density
            setColor(palette.punctStripFill)
            setStroke((1f * resources.displayMetrics.density).toInt().coerceAtLeast(1), palette.cardStroke)
        }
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
}
