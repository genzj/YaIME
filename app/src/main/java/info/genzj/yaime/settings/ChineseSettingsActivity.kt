package info.genzj.yaime.settings

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import info.genzj.yaime.R
import info.genzj.yaime.keyboard.model.ChineseLayoutMode
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog

/**
 * Second-level settings screen for Chinese input layout options.
 */
class ChineseSettingsActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var scaffold: SettingsScaffold
    private lateinit var modeGroup: MaterialButtonToggleGroup
    private lateinit var btnPinyin26: MaterialButton
    private lateinit var btnLuanxu17: MaterialButton
    private lateinit var pinyin26Caption: TextView
    private lateinit var luanxuOptionsContainer: LinearLayout
    private lateinit var gridGroup: MaterialButtonToggleGroup
    private lateinit var btnUniform: MaterialButton
    private lateinit var btnSplit: MaterialButton
    private lateinit var finalsSwitch: MaterialSwitch
    private var isSyncingUi: Boolean = false

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val sectionTitles = mutableListOf<TextView>()
    private val primaryTexts = mutableListOf<TextView>()
    private val secondaryTexts = mutableListOf<TextView>()
    private val toggleGroups = mutableListOf<MaterialButtonToggleGroup>()
    private val switches = mutableListOf<MaterialSwitch>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        scaffold = SettingsUiComponents.createScaffold(
            context = this,
            title = getString(R.string.chinese_settings_title),
            onNavigateBack = { finish() }
        )

        val current = preferences.current()

        val lxCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "中文输入布局", sectionCards, sectionTitles
        )

        val activeSchemaLabel = TextView(this).apply {
            text = "中文输入方案"
            textSize = 13.5f
            setPadding(0, 0, 0, dp(6))
        }
        secondaryTexts.add(activeSchemaLabel)
        lxCard.addView(activeSchemaLabel)

        modeGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnPinyin26 = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "26键全拼"
        }
        btnLuanxu17 = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "百度乱序17拼音"
        }
        modeGroup.addView(btnPinyin26, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        modeGroup.addView(btnLuanxu17, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        modeGroup.check(
            if (current.chineseMode == ChineseLayoutMode.FULL_PINYIN_26) btnPinyin26.id else btnLuanxu17.id
        )
        modeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isSyncingUi) return@addOnButtonCheckedListener
            val mode = if (checkedId == btnPinyin26.id) ChineseLayoutMode.FULL_PINYIN_26 else ChineseLayoutMode.LUANXU_17
            preferences.setChineseMode(mode)
            updateModeSpecificVisibility(mode)
        }
        toggleGroups.add(modeGroup)
        lxCard.addView(
            modeGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        )

        pinyin26Caption = TextView(this).apply {
            text = "支持全拼、超级简拼、v→ü、纠错与中英混输；输入拼音时左下角自动切换为「分词」键，开启大写锁定时进入全大写英文词库模式。"
            textSize = 13f
        }
        secondaryTexts.add(pinyin26Caption)
        lxCard.addView(pinyin26Caption)

        luanxuOptionsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val gridLabel = TextView(this).apply {
            text = "键位排布风格"
            textSize = 13.5f
            setPadding(0, 0, 0, dp(6))
        }
        secondaryTexts.add(gridLabel)
        luanxuOptionsContainer.addView(gridLabel)

        gridGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnUniform = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "6列均匀网格"
        }
        btnSplit = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "左右分离+中栏标点"
        }
        gridGroup.addView(btnUniform, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        gridGroup.addView(btnSplit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        gridGroup.check(
            if (current.luanxu17GridStyle == Luanxu17GridStyle.UNIFORM_6COL) btnUniform.id else btnSplit.id
        )
        gridGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isSyncingUi) return@addOnButtonCheckedListener
            val style = if (checkedId == btnUniform.id) Luanxu17GridStyle.UNIFORM_6COL else Luanxu17GridStyle.SPLIT_3X3
            preferences.setLuanxu17GridStyle(style)
        }
        toggleGroups.add(gridGroup)
        luanxuOptionsContainer.addView(
            gridGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        )

        finalsSwitch = MaterialSwitch(this).apply {
            text = "按键上显示韵母映射提示 (如 a ia ua)"
            isChecked = current.showLuanxuFinalsHint
            setOnCheckedChangeListener { _, isChecked ->
                if (!isSyncingUi) {
                    preferences.setShowLuanxuFinalsHint(isChecked)
                }
            }
        }
        switches.add(finalsSwitch)
        luanxuOptionsContainer.addView(
            finalsSwitch,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        lxCard.addView(
            luanxuOptionsContainer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        updateModeSpecificVisibility(current.chineseMode)

        setContentView(scaffold.rootView)
        applyCurrentTheme()
    }

    override fun onResume() {
        super.onResume()
        val s = preferences.current()
        isSyncingUi = true
        modeGroup.check(if (s.chineseMode == ChineseLayoutMode.FULL_PINYIN_26) btnPinyin26.id else btnLuanxu17.id)
        gridGroup.check(if (s.luanxu17GridStyle == Luanxu17GridStyle.UNIFORM_6COL) btnUniform.id else btnSplit.id)
        finalsSwitch.isChecked = s.showLuanxuFinalsHint
        isSyncingUi = false
        updateModeSpecificVisibility(s.chineseMode)
        applyCurrentTheme()
    }

    private fun updateModeSpecificVisibility(mode: ChineseLayoutMode) {
        val isLuanxu = mode == ChineseLayoutMode.LUANXU_17
        luanxuOptionsContainer.visibility = if (isLuanxu) View.VISIBLE else View.GONE
        pinyin26Caption.visibility = if (isLuanxu) View.GONE else View.VISIBLE
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
    }

    private fun applyCurrentTheme() {
        val s = preferences.current()
        val palette = ThemeCatalog.resolveForContext(this, s.themeId, s.themeAppearanceMode)
        SettingsThemeStyler.applyToWindow(this, scaffold.rootView, palette)
        scaffold.applyChromeTheme(palette)
        sectionCards.forEach { SettingsThemeStyler.styleCard(it, palette) }
        sectionTitles.forEach { it.setTextColor(palette.primaryText) }
        primaryTexts.forEach { it.setTextColor(palette.primaryText) }
        secondaryTexts.forEach { it.setTextColor(palette.secondaryText) }
        toggleGroups.forEach { SettingsThemeStyler.styleToggleGroup(it, palette) }
        switches.forEach { SettingsThemeStyler.styleSwitch(it, palette) }
    }
}
