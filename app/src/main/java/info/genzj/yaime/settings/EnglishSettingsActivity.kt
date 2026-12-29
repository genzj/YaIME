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
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog

/**
 * Second-level settings screen for English input layout and behavior options.
 */
class EnglishSettingsActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var scaffold: SettingsScaffold
    private lateinit var enGroup: MaterialButtonToggleGroup
    private lateinit var btnEn26: MaterialButton
    private lateinit var btnEn9: MaterialButton
    private lateinit var englishAutoCapSwitch: MaterialSwitch
    private var isSyncingUi: Boolean = false

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val sectionTitles = mutableListOf<TextView>()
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
            title = getString(R.string.english_settings_title),
            onNavigateBack = { finish() }
        )

        val current = preferences.current()

        val enCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "英文输入设置", sectionCards, sectionTitles
        )

        val layoutLabel = TextView(this).apply {
            text = "默认英文键盘布局"
            textSize = 13.5f
            setPadding(0, 0, 0, dp(6))
        }
        secondaryTexts.add(layoutLabel)
        enCard.addView(layoutLabel)

        enGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnEn26 = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "26键全键盘"
        }
        btnEn9 = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "9键 T9 预测"
        }
        enGroup.addView(btnEn26, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        enGroup.addView(btnEn9, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        enGroup.check(if (current.englishMode == EnglishLayoutMode.QWERTY_26) btnEn26.id else btnEn9.id)
        enGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || isSyncingUi) return@addOnButtonCheckedListener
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
                if (!isSyncingUi) {
                    preferences.setEnglishAutoCapitalize(isChecked)
                }
            }
        }
        switches.add(englishAutoCapSwitch)
        enCard.addView(
            englishAutoCapSwitch,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        setContentView(scaffold.rootView)
        applyCurrentTheme()
    }

    override fun onResume() {
        super.onResume()
        val s = preferences.current()
        isSyncingUi = true
        enGroup.check(if (s.englishMode == EnglishLayoutMode.QWERTY_26) btnEn26.id else btnEn9.id)
        englishAutoCapSwitch.isChecked = s.englishAutoCapitalize
        isSyncingUi = false
        applyCurrentTheme()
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
        secondaryTexts.forEach { it.setTextColor(palette.secondaryText) }
        toggleGroups.forEach { SettingsThemeStyler.styleToggleGroup(it, palette) }
        switches.forEach { SettingsThemeStyler.styleSwitch(it, palette) }
    }
}
