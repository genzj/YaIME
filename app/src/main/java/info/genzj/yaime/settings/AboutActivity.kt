package info.genzj.yaime.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import info.genzj.yaime.R
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Second-level About screen displaying version/build provenance, copyable diagnostics,
 * and navigation to open-source licenses and attributions.
 */
class AboutActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var scaffold: SettingsScaffold
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var aboutVersionText: TextView
    private lateinit var aboutBuildBadge: TextView
    private lateinit var aboutDetailsText: TextView
    private lateinit var licensesRow: SettingsNavRow
    private lateinit var currentBuildInfo: AppBuildInfo

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val sectionTitles = mutableListOf<TextView>()
    private val primaryTexts = mutableListOf<TextView>()
    private val secondaryTexts = mutableListOf<TextView>()
    private val outlinedButtons = mutableListOf<MaterialButton>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        scaffold = SettingsUiComponents.createScaffold(
            context = this,
            title = getString(R.string.about_settings_title),
            onNavigateBack = { finish() }
        )

        // --- 1. Version & Build Provenance ---
        val versionCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "版本与构建信息", sectionCards, sectionTitles
        )
        currentBuildInfo = BuildInfoProvider.createStaticInfo(this)

        // Move the build-type badge onto the section header row so the full version string stays on one line.
        val sectionHeader = sectionTitles.last()
        versionCard.removeView(sectionHeader)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        sectionHeader.setPadding(0, 0, 0, 0)
        aboutBuildBadge = TextView(this).apply {
            text = currentBuildInfo.buildBadgeLabel()
            textSize = 11f
            setPadding(dp(7), dp(2), dp(7), dp(2))
        }
        headerRow.addView(
            sectionHeader,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        )
        headerRow.addView(
            aboutBuildBadge,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        versionCard.addView(headerRow)

        aboutVersionText = TextView(this).apply {
            text = currentBuildInfo.headlineVersion()
            textSize = 14.5f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        }
        primaryTexts.add(aboutVersionText)
        versionCard.addView(
            aboutVersionText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        aboutDetailsText = TextView(this).apply {
            text = currentBuildInfo.formatSettingsDetails()
            textSize = 12.5f
            typeface = Typeface.MONOSPACE
            setPadding(0, 0, 0, dp(12))
            setTextIsSelectable(true)
        }
        secondaryTexts.add(aboutDetailsText)
        versionCard.addView(aboutDetailsText)

        val copyBuildBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "复制版本信息"
            setOnClickListener {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("YaIME Build Info", currentBuildInfo.formatClipboardReport()))
                Toast.makeText(this@AboutActivity, "已复制版本与构建信息", Toast.LENGTH_SHORT).show()
            }
        }
        outlinedButtons.add(copyBuildBtn)
        versionCard.addView(
            copyBuildBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        // --- 2. Open-Source Licenses & Credits ---
        val legalCard = SettingsUiComponents.makeSectionCard(
            this, scaffold.content, "开源与致谢", sectionCards, sectionTitles, tightContent = true
        )
        licensesRow = SettingsUiComponents.addNavRow(
            context = this,
            parent = legalCard,
            title = "开源许可与致谢",
            summary = "GPL-3.0 协议、第三方词库与组件、配色主题致谢",
            showDivider = false
        ) {
            startActivity(Intent(this@AboutActivity, LicensesActivity::class.java))
        }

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

        setContentView(scaffold.rootView)
        applyCurrentTheme()
    }

    override fun onResume() {
        super.onResume()
        applyCurrentTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
        uiScope.cancel()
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
        outlinedButtons.forEach { SettingsThemeStyler.styleOutlinedButton(it, palette) }
        SettingsThemeStyler.styleBadgePill(
            aboutBuildBadge,
            palette,
            accent = currentBuildInfo.isOfficialRelease && !currentBuildInfo.isDebugBuild
        )
        SettingsUiComponents.styleNavRow(this, licensesRow, palette)
    }
}
