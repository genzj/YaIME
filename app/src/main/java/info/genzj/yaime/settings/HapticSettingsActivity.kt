package info.genzj.yaime.settings

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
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
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import info.genzj.yaime.haptics.ClassicHapticDuration
import info.genzj.yaime.haptics.HapticController
import info.genzj.yaime.haptics.HapticEvent
import info.genzj.yaime.haptics.HapticStrength
import info.genzj.yaime.haptics.HapticTheme
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.theme.SettingsThemeStyler
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Second-level Haptic Feedback Studio for choosing simulation themes, intensity,
 * classic single-pulse duration, and testing tactile feel instantaneously.
 */
class HapticSettingsActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var hapticController: HapticController
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cadenceJob: Job? = null

    private var isSyncingUi: Boolean = false
    private var lastFeedbackStatus: String? = null

    private lateinit var rootView: LinearLayout
    private lateinit var toolbarContainer: LinearLayout
    private lateinit var toolbar: MaterialToolbar
    private lateinit var toolbarDivider: View

    private lateinit var hapticSwitch: MaterialSwitch
    private lateinit var noVibratorNotice: TextView
    private lateinit var strengthGroup: MaterialButtonToggleGroup
    private lateinit var btnStrengthLight: MaterialButton
    private lateinit var btnStrengthMedium: MaterialButton
    private lateinit var btnStrengthStrong: MaterialButton

    private lateinit var classicDurationSection: LinearLayout
    private lateinit var classicDurationGroup: MaterialButtonToggleGroup
    private lateinit var btnDurShort: MaterialButton
    private lateinit var btnDurMedium: MaterialButton
    private lateinit var btnDurLong: MaterialButton

    private lateinit var previewPanelDivider: View
    private lateinit var previewPanel: LinearLayout
    private lateinit var previewTitleText: TextView
    private lateinit var previewStatusText: TextView
    private lateinit var cadenceBtn: MaterialButton

    private val sectionCards = mutableListOf<MaterialCardView>()
    private val sectionTitles = mutableListOf<TextView>()
    private val primaryTexts = mutableListOf<TextView>()
    private val secondaryTexts = mutableListOf<TextView>()
    private val toggleGroups = mutableListOf<MaterialButtonToggleGroup>()

    private data class ThemeCardViews(
        val theme: HapticTheme,
        val card: MaterialCardView,
        val title: TextView,
        val badge: TextView,
        val desc: TextView,
        val testPill: TextView
    )

    private val themeCardViews = mutableListOf<ThemeCardViews>()

    private data class TactilePadKey(
        val view: TextView,
        val isAccent: Boolean,
        val isFunction: Boolean
    )

    private val tactilePadKeys = mutableListOf<TactilePadKey>()
    private var currentPalette: ThemePalette? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)
        hapticController = HapticController(this).apply {
            applySettings(preferences.current())
        }

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val initialSettings = preferences.current()
        val initialPalette = ThemeCatalog.resolveForContext(
            this,
            initialSettings.themeId,
            initialSettings.themeAppearanceMode
        )
        currentPalette = initialPalette

        toolbarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        toolbar = MaterialToolbar(this).apply {
            title = "触感反馈"
            navigationIcon = SettingsThemeStyler.createBackArrowDrawable(
                this@HapticSettingsActivity,
                initialPalette.primaryText
            )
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

        val settingsScroll = ScrollView(this).apply {
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(14))
        }
        val settingsContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }

        buildStrengthAndDurationCard(settingsContent)
        buildThemeSelectionCard(settingsContent)
        settingsScroll.addView(
            settingsContent,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        previewPanelDivider = View(this)
        previewPanel = buildLiveTryOutPanel()

        if (isLandscape) {
            val splitRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            splitRow.addView(settingsScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f))
            splitRow.addView(
                previewPanelDivider,
                LinearLayout.LayoutParams(dp(1).coerceAtLeast(1), ViewGroup.LayoutParams.MATCH_PARENT)
            )
            val rightScroll = ScrollView(this).apply {
                isFillViewport = true
                addView(previewPanel, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            splitRow.addView(rightScroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.85f))
            rootView.addView(splitRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        } else {
            rootView.addView(settingsScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            rootView.addView(
                previewPanelDivider,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
            )
            rootView.addView(
                previewPanel,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
        }

        setContentView(rootView)
        syncUiFromPreferences()
        applyCurrentTheme()
    }

    override fun onResume() {
        super.onResume()
        hapticController.applySettings(preferences.current())
        syncUiFromPreferences()
        applyCurrentTheme()
    }

    override fun onDestroy() {
        super.onDestroy()
        cadenceJob?.cancel()
        preferences.release()
        uiScope.cancel()
    }

    private fun buildStrengthAndDurationCard(parent: LinearLayout) {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val card = makeSectionCard(parent, "开关与强度")

        hapticSwitch = MaterialSwitch(this).apply {
            text = "启用按键振动反馈"
            setOnCheckedChangeListener { _, isChecked ->
                if (isSyncingUi) return@setOnCheckedChangeListener
                preferences.setHapticEnabled(isChecked)
                hapticController.applySettings(preferences.current())
                if (isChecked) {
                    triggerPreview(HapticEvent.KEY_MODIFIER)
                } else {
                    cadenceJob?.cancel()
                    lastFeedbackStatus = null
                    updatePreviewStatusText()
                }
                refreshThemeCardsState()
            }
        }
        card.addView(
            hapticSwitch,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        noVibratorNotice = TextView(this).apply {
            text = "当前设备未检测到振动马达，设置仍会保存但无法实际发震"
            textSize = 12f
            setPadding(0, dp(4), 0, dp(4))
            visibility = if (hapticController.hasVibrator) View.GONE else View.VISIBLE
        }
        secondaryTexts.add(noVibratorNotice)
        card.addView(noVibratorNotice)

        val strengthLabel = TextView(this).apply {
            text = "振动强度（点击即可即刻试震）"
            textSize = 13f
            setPadding(0, dp(8), 0, dp(6))
        }
        secondaryTexts.add(strengthLabel)
        card.addView(strengthLabel)

        strengthGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        btnStrengthLight = makeStrengthButton(HapticStrength.LIGHT)
        btnStrengthMedium = makeStrengthButton(HapticStrength.MEDIUM)
        btnStrengthStrong = makeStrengthButton(HapticStrength.STRONG)
        strengthGroup.addView(btnStrengthLight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        strengthGroup.addView(btnStrengthMedium, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        strengthGroup.addView(btnStrengthStrong, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        toggleGroups.add(strengthGroup)
        card.addView(
            strengthGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
    }

    private fun makeStrengthButton(strength: HapticStrength): MaterialButton =
        MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = strength.displayName
            setOnClickListener {
                preferences.setHapticStrength(strength)
                hapticController.applySettings(preferences.current())
                triggerPreview(HapticEvent.KEY_TAP)
            }
        }

    private fun makeClassicDurationButton(duration: ClassicHapticDuration): MaterialButton =
        MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = duration.shortLabel
            textSize = 12.5f
            setPadding(4, paddingTop, 4, paddingBottom)
            setOnClickListener {
                preferences.setHapticClassicDuration(duration)
                hapticController.applySettings(preferences.current())
                triggerPreview(HapticEvent.KEY_TAP)
            }
        }

    private fun buildThemeSelectionCard(parent: LinearLayout) {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val card = makeSectionCard(parent, "触感模拟主题")
        val hint = TextView(this).apply {
            text = "点击任意主题立即生效并试震对比，重复点击可再次体验"
            textSize = 12.5f
            setPadding(0, 0, 0, dp(10))
        }
        secondaryTexts.add(hint)
        card.addView(hint)

        HapticTheme.entries.forEachIndexed { idx, theme ->
            val itemCard = MaterialCardView(this).apply {
                radius = 12f * d
                cardElevation = 0f
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    preferences.setHapticTheme(theme)
                    hapticController.applySettings(preferences.current())
                    updateClassicDurationVisibility()
                    refreshThemeCardsState()
                    triggerPreview(HapticEvent.KEY_TAP)
                }
            }

            val containerCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }

            val headline = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleView = TextView(this).apply {
                text = theme.displayName
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
            }
            val badgeView = TextView(this).apply {
                text = theme.badgeLabel
                textSize = 11f
                setPadding(dp(7), dp(2), dp(7), dp(2))
            }
            val testPill = TextView(this).apply {
                text = "试震"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(9), dp(3), dp(9), dp(3))
            }
            headline.addView(
                titleView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                }
            )
            headline.addView(
                badgeView,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            headline.addView(
                View(this),
                LinearLayout.LayoutParams(0, 1, 1f)
            )
            headline.addView(
                testPill,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )

            val descView = TextView(this).apply {
                text = theme.description
                textSize = 12.5f
                setPadding(0, dp(4), 0, 0)
            }
            containerCol.addView(headline)
            containerCol.addView(descView)

            if (theme.supportsCustomDuration) {
                classicDurationSection = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, dp(10), 0, 0)
                }
                val durationLabel = TextView(this).apply {
                    text = "震动时长（点击即可试震）"
                    textSize = 12f
                    setPadding(0, 0, 0, dp(5))
                }
                secondaryTexts.add(durationLabel)
                classicDurationSection.addView(durationLabel)

                classicDurationGroup = MaterialButtonToggleGroup(this).apply {
                    isSingleSelection = true
                    isSelectionRequired = true
                }
                btnDurShort = makeClassicDurationButton(ClassicHapticDuration.SHORT)
                btnDurMedium = makeClassicDurationButton(ClassicHapticDuration.MEDIUM)
                btnDurLong = makeClassicDurationButton(ClassicHapticDuration.LONG)
                classicDurationGroup.addView(btnDurShort, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                classicDurationGroup.addView(btnDurMedium, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                classicDurationGroup.addView(btnDurLong, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                toggleGroups.add(classicDurationGroup)
                classicDurationSection.addView(
                    classicDurationGroup,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                )
                containerCol.addView(
                    classicDurationSection,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                )
            }

            itemCard.addView(containerCol)

            themeCardViews.add(
                ThemeCardViews(
                    theme = theme,
                    card = itemCard,
                    title = titleView,
                    badge = badgeView,
                    desc = descView,
                    testPill = testPill
                )
            )

            card.addView(
                itemCard,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (idx < HapticTheme.entries.lastIndex) bottomMargin = dp(8)
                }
            )
        }
    }

    private fun buildLiveTryOutPanel(): LinearLayout {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }

        val headerTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        previewTitleText = TextView(this).apply {
            text = "即刻手感体验区（按下即震）"
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        primaryTexts.add(previewTitleText)

        previewStatusText = TextView(this).apply {
            textSize = 12f
            setPadding(0, dp(2), 0, 0)
        }
        secondaryTexts.add(previewStatusText)
        headerTextCol.addView(previewTitleText)
        headerTextCol.addView(previewStatusText)

        cadenceBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "连击试震"
            textSize = 12.5f
            minHeight = dp(34)
            minimumHeight = dp(34)
            insetTop = 0
            insetBottom = 0
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setOnClickListener { playTypingCadence() }
        }

        headerRow.addView(
            headerTextCol,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
        )
        headerRow.addView(
            cadenceBtn,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        panel.addView(headerRow)

        // Row 1: 4 normal key tap pads simulating real typing on ACTION_DOWN
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        listOf("拼", "音", "手", "感").forEachIndexed { idx, label ->
            val keyView = makeTactilePadKey(
                label = label,
                event = HapticEvent.KEY_TAP,
                isFunction = false,
                isAccent = false
            )
            row1.addView(
                keyView,
                LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    if (idx < 3) marginEnd = dp(6)
                }
            )
        }
        panel.addView(
            row1,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        )

        // Row 2: Distinct interaction cues (Modifier, Flick, Long-Press)
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val row2Specs = listOf(
            Triple("功能键", HapticEvent.KEY_MODIFIER, false),
            Triple("滑动快输", HapticEvent.FLICK_TRIGGER, false),
            Triple("长按弹出", HapticEvent.LONG_PRESS_OPEN, true)
        )
        row2Specs.forEachIndexed { idx, (label, event, accent) ->
            val keyView = makeTactilePadKey(
                label = label,
                event = event,
                isFunction = !accent,
                isAccent = accent
            )
            row2.addView(
                keyView,
                LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                    if (idx < row2Specs.lastIndex) marginEnd = dp(6)
                }
            )
        }
        panel.addView(
            row2,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        return panel
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeTactilePadKey(
        label: String,
        event: HapticEvent,
        isFunction: Boolean,
        isAccent: Boolean
    ): TextView {
        val view = TextView(this).apply {
            text = label
            textSize = if (isFunction || isAccent) 13f else 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
        }
        val spec = TactilePadKey(view = view, isAccent = isAccent, isFunction = isFunction)
        tactilePadKeys.add(spec)

        view.setOnTouchListener { v, motionEvent ->
            when (motionEvent.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    styleTactilePadKey(spec, pressed = true)
                    triggerPreview(event)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    styleTactilePadKey(spec, pressed = false)
                    v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    styleTactilePadKey(spec, pressed = false)
                    true
                }
                else -> false
            }
        }
        return view
    }

    private fun playTypingCadence() {
        cadenceJob?.cancel()
        val settings = preferences.current()
        if (!settings.hapticEnabled) {
            lastFeedbackStatus = "触感反馈已关闭，请先开启上方开关"
            updatePreviewStatusText()
            return
        }
        cadenceJob = uiScope.launch {
            val sequence = listOf(
                HapticEvent.KEY_TAP,
                HapticEvent.KEY_TAP,
                HapticEvent.KEY_TAP,
                HapticEvent.KEY_MODIFIER
            )
            sequence.forEachIndexed { idx, event ->
                val pad = tactilePadKeys.getOrNull(if (idx < 3) idx else 4)
                if (pad != null) styleTactilePadKey(pad, pressed = true)
                hapticController.performPreview(event)
                lastFeedbackStatus = "连击试震 (${idx + 1}/${sequence.size}) · ${formatActiveProfile()}"
                updatePreviewStatusText()
                delay(70L)
                if (pad != null) styleTactilePadKey(pad, pressed = false)
                if (idx < sequence.lastIndex) delay(55L)
            }
        }
    }

    private fun triggerPreview(event: HapticEvent) {
        cadenceJob?.cancel()
        val settings = preferences.current()
        if (!settings.hapticEnabled) {
            lastFeedbackStatus = "触感反馈已关闭，请先开启上方开关"
            updatePreviewStatusText()
            return
        }
        hapticController.performPreview(event)
        lastFeedbackStatus = "刚刚触发：${event.displayName} · ${formatActiveProfile()}"
        updatePreviewStatusText()
    }

    private fun formatActiveProfile(): String {
        val s = preferences.current()
        return if (s.hapticTheme.supportsCustomDuration) {
            "${s.hapticTheme.displayName} · ${s.hapticStrength.displayName} · ${s.hapticClassicDuration.shortLabel}"
        } else {
            "${s.hapticTheme.displayName} · ${s.hapticStrength.displayName}"
        }
    }

    private fun syncUiFromPreferences() {
        val s = preferences.current()
        isSyncingUi = true
        hapticSwitch.isChecked = s.hapticEnabled
        strengthGroup.check(
            when (s.hapticStrength) {
                HapticStrength.LIGHT -> btnStrengthLight.id
                HapticStrength.MEDIUM -> btnStrengthMedium.id
                HapticStrength.STRONG -> btnStrengthStrong.id
            }
        )
        classicDurationGroup.check(
            when (s.hapticClassicDuration) {
                ClassicHapticDuration.SHORT -> btnDurShort.id
                ClassicHapticDuration.MEDIUM -> btnDurMedium.id
                ClassicHapticDuration.LONG -> btnDurLong.id
            }
        )
        isSyncingUi = false
        updateClassicDurationVisibility()
        refreshThemeCardsState()
        updatePreviewStatusText()
    }

    private fun updateClassicDurationVisibility() {
        val showClassic = preferences.current().hapticTheme.supportsCustomDuration
        classicDurationSection.visibility = if (showClassic) View.VISIBLE else View.GONE
    }

    private fun updatePreviewStatusText() {
        val s = preferences.current()
        previewStatusText.text = when {
            !s.hapticEnabled -> "触感反馈已关闭，开启上方开关即可体验"
            lastFeedbackStatus != null -> lastFeedbackStatus
            else -> "当前配置：${formatActiveProfile()}"
        }
    }

    private fun applyCurrentTheme() {
        val settings = preferences.current()
        val palette = ThemeCatalog.resolveForContext(this, settings.themeId, settings.themeAppearanceMode)
        currentPalette = palette

        SettingsThemeStyler.applyToWindow(this, rootView, palette)
        toolbarContainer.setBackgroundColor(palette.toolbarBackground)
        SettingsThemeStyler.styleToolbar(toolbar, palette)
        toolbarDivider.setBackgroundColor(palette.divider)

        sectionCards.forEach { SettingsThemeStyler.styleCard(it, palette) }
        sectionTitles.forEach { it.setTextColor(palette.primaryText) }
        primaryTexts.forEach { it.setTextColor(palette.primaryText) }
        secondaryTexts.forEach { it.setTextColor(palette.secondaryText) }
        toggleGroups.forEach { SettingsThemeStyler.styleToggleGroup(it, palette) }
        SettingsThemeStyler.styleSwitch(hapticSwitch, palette)
        SettingsThemeStyler.styleOutlinedButton(cadenceBtn, palette)

        previewPanelDivider.setBackgroundColor(palette.divider)
        previewPanel.setBackgroundColor(palette.keyboardBackground)

        refreshThemeCardsState()
        tactilePadKeys.forEach { styleTactilePadKey(it, pressed = false) }
    }

    private fun refreshThemeCardsState() {
        val palette = currentPalette ?: return
        val activeTheme = preferences.current().hapticTheme
        themeCardViews.forEach { item ->
            val selected = item.theme == activeTheme
            SettingsThemeStyler.styleCard(item.card, palette, selected = selected)
            item.title.setTextColor(palette.primaryText)
            item.desc.setTextColor(palette.secondaryText)
            SettingsThemeStyler.styleBadgePill(item.badge, palette, accent = selected)
            SettingsThemeStyler.styleBadgePill(item.testPill, palette, accent = selected)
            item.testPill.text = if (selected) "当前 · 试震" else "试震"
        }
    }

    private fun styleTactilePadKey(spec: TactilePadKey, pressed: Boolean) {
        val palette = currentPalette ?: return
        val d = resources.displayMetrics.density
        val fill = when {
            spec.isAccent -> if (pressed) palette.accentKeyPressed else palette.accentKeyFill
            spec.isFunction -> if (pressed) palette.functionKeyPressed else palette.functionKeyFill
            else -> if (pressed) palette.normalKeyPressed else palette.normalKeyFill
        }
        val textColor = when {
            spec.isAccent -> palette.accentText
            else -> palette.primaryText
        }
        spec.view.setTextColor(textColor)
        spec.view.background = GradientDrawable().apply {
            cornerRadius = 10f * d
            setColor(fill)
            setStroke((1f * d).toInt().coerceAtLeast(1), palette.cardStroke)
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
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.START
            setPadding(0, 0, 0, dp(8))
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
