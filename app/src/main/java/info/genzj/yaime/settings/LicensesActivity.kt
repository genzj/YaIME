package info.genzj.yaime.settings

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import info.genzj.yaime.R
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette

/**
 * Displays YaIME's GPL-3.0 license, third-party open-source libraries & wordlists,
 * and attributions for all adapted third-party color palette themes.
 */
class LicensesActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var rootView: LinearLayout
    private lateinit var toolbarContainer: LinearLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var toolbarDivider: View

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val sectionTitles = mutableListOf<TextView>()
    private val primaryTexts = mutableListOf<TextView>()
    private val secondaryTexts = mutableListOf<TextView>()
    private val licenseBadges = mutableListOf<TextView>()
    private val outlinedButtons = mutableListOf<MaterialButton>()
    private val itemDividers = mutableListOf<View>()
    private val monoLicenseViews = mutableListOf<TextView>()
    private val swatchContainers = mutableListOf<Pair<String, LinearLayout>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        toolbarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        toolbar = MaterialToolbar(this).apply {
            title = getString(R.string.licenses_title)
            setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
            setNavigationOnClickListener { finish() }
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

        toolbarDivider = View(this)
        rootView.addView(
            toolbarDivider,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
        )

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        // --- 1. YaIME Main License (GPL-3.0) ---
        val appCard = makeSectionCard(content, "YaIME 开源许可证")
        addCreditRow(appCard, LicensesCatalog.APP_LICENSE, showDivider = false)

        val fullLicenseText = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(10), 0, dp(4))
            visibility = View.GONE
            setTextIsSelectable(true)
        }
        monoLicenseViews.add(fullLicenseText)

        var licenseLoaded = false
        val toggleLicenseBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "查看 GNU GPL-3.0 完整正文"
            setOnClickListener {
                if (fullLicenseText.visibility == View.GONE) {
                    if (!licenseLoaded) {
                        fullLicenseText.text = readLegalAsset("legal/LICENSE")
                        licenseLoaded = true
                    }
                    fullLicenseText.visibility = View.VISIBLE
                    text = "收起 GNU GPL-3.0 正文"
                } else {
                    fullLicenseText.visibility = View.GONE
                    text = "查看 GNU GPL-3.0 完整正文"
                }
            }
        }
        outlinedButtons.add(toggleLicenseBtn)
        appCard.addView(
            toggleLicenseBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            }
        )
        appCard.addView(
            fullLicenseText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        // --- 2. Third-Party Libraries & Wordlists ---
        val libsCard = makeSectionCard(content, "第三方开源组件与词库")
        LicensesCatalog.LIBRARIES_AND_DATA.forEachIndexed { idx, item ->
            addCreditRow(libsCard, item, showDivider = idx < LicensesCatalog.LIBRARIES_AND_DATA.lastIndex)
        }

        // --- 3. Color Palette Theme Credits ---
        val themesCard = makeSectionCard(content, "配色方案致谢")
        val themeIntro = TextView(this).apply {
            text = "YaIME 内置的主题色彩系统致敬并适配了以下开源配色方案："
            textSize = 13f
            setPadding(0, 0, 0, dp(8))
        }
        secondaryTexts.add(themeIntro)
        themesCard.addView(themeIntro)

        LicensesCatalog.PALETTE_THEMES.forEachIndexed { idx, item ->
            addCreditRow(themesCard, item, showDivider = idx < LicensesCatalog.PALETTE_THEMES.lastIndex)
        }

        // --- 4. Full THIRD_PARTY_LICENSES.md ---
        val noticeCard = makeSectionCard(content, "完整第三方许可声明")
        val noticeText = TextView(this).apply {
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(10), 0, dp(4))
            visibility = View.GONE
            setTextIsSelectable(true)
        }
        monoLicenseViews.add(noticeText)

        var noticeLoaded = false
        val toggleNoticeBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "查看 THIRD_PARTY_LICENSES.md 原文"
            setOnClickListener {
                if (noticeText.visibility == View.GONE) {
                    if (!noticeLoaded) {
                        noticeText.text = readLegalAsset("legal/THIRD_PARTY_LICENSES.md")
                        noticeLoaded = true
                    }
                    noticeText.visibility = View.VISIBLE
                    text = "收起第三方许可原文"
                } else {
                    noticeText.visibility = View.GONE
                    text = "查看 THIRD_PARTY_LICENSES.md 原文"
                }
            }
        }
        outlinedButtons.add(toggleNoticeBtn)
        noticeCard.addView(
            toggleNoticeBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        noticeCard.addView(
            noticeText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        scroll.addView(content)
        rootView.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(rootView)

        applyCurrentTheme()
    }

    override fun onResume() {
        super.onResume()
        applyCurrentTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
    }

    private fun readLegalAsset(path: String): String = runCatching {
        assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrElse { "无法加载许可文件 ($path)" }

    private fun addCreditRow(parent: LinearLayout, item: LicenseCreditItem, showDivider: Boolean) {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(6))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val nameView = TextView(this).apply {
            text = item.name
            textSize = 14.5f
            setTypeface(typeface, Typeface.BOLD)
        }
        primaryTexts.add(nameView)

        val badgeView = TextView(this).apply {
            text = item.license
            textSize = 11f
            setPadding(dp(7), dp(2), dp(7), dp(2))
        }
        licenseBadges.add(badgeView)

        headerRow.addView(
            nameView,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        )
        if (item.themeId != null) {
            val swatchStrip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            swatchContainers.add(item.themeId to swatchStrip)
            headerRow.addView(
                swatchStrip,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                }
            )
        }
        headerRow.addView(
            badgeView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        row.addView(headerRow)

        val detailView = TextView(this).apply {
            text = "${item.description}\n作者：${item.author} · ${item.url}"
            textSize = 12.5f
            setPadding(0, dp(3), 0, 0)
            setTextIsSelectable(true)
        }
        secondaryTexts.add(detailView)
        row.addView(detailView)

        parent.addView(row)

        if (showDivider) {
            val divider = View(this)
            itemDividers.add(divider)
            parent.addView(
                divider,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1)).apply {
                    topMargin = dp(4)
                    bottomMargin = dp(4)
                }
            )
        }
    }

    private fun applyCurrentTheme() {
        val settings = preferences.current()
        val isDark = ThemeCatalog.isDarkMode(this, settings.themeAppearanceMode)
        val palette: ThemePalette = ThemeCatalog.resolvePalette(settings.themeId, isDark)

        SettingsThemeStyler.applyToWindow(this, rootView, palette)
        toolbarContainer.setBackgroundColor(palette.toolbarBackground)
        SettingsThemeStyler.styleToolbar(toolbar, palette)
        toolbarDivider.setBackgroundColor(palette.divider)

        sectionCards.forEach { SettingsThemeStyler.styleCard(it, palette) }
        sectionTitles.forEach { it.setTextColor(palette.primaryText) }
        primaryTexts.forEach { it.setTextColor(palette.primaryText) }
        secondaryTexts.forEach { it.setTextColor(palette.secondaryText) }
        monoLicenseViews.forEach { it.setTextColor(palette.secondaryText) }
        licenseBadges.forEach { SettingsThemeStyler.styleBadgePill(it, palette, accent = false) }
        outlinedButtons.forEach { SettingsThemeStyler.styleOutlinedButton(it, palette) }
        itemDividers.forEach { it.setBackgroundColor(palette.divider) }

        swatchContainers.forEach { (themeId, strip) ->
            val previewPalette = ThemeCatalog.resolvePalette(themeId, isDark)
            SettingsThemeStyler.populateSwatchStrip(
                container = strip,
                previewPalette = previewPalette,
                borderColor = palette.cardStroke,
                dotSizeDp = 11,
                gapDp = 3
            )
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
            setTypeface(typeface, Typeface.BOLD)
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
