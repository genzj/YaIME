package info.genzj.yaime.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import info.genzj.yaime.haptics.HapticController
import info.genzj.yaime.haptics.HapticEvent
import info.genzj.yaime.haptics.HapticStrength
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.rime.RimeAssetManager
import info.genzj.yaime.rime.RimeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Minimal, modern Material 3 Settings & Onboarding activity for YaIME.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var hapticController: HapticController
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var setupStatusText: TextView
    private lateinit var heightSummaryText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)
        hapticController = HapticController(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val toolbar = MaterialToolbar(this).apply {
            title = "YaIME 设置"
        }
        root.addView(toolbar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(24))
        }

        // --- 1. Setup / Enable IME Card ---
        val setupCard = makeSectionCard(content, "启用输入法")
        setupStatusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, dp(10))
        }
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
        setupButtons.addView(enableBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        setupButtons.addView(selectBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        setupCard.addView(setupButtons)

        val current = preferences.current()
        hapticController.enabled = current.hapticEnabled
        hapticController.strength = current.hapticStrength

        // --- 2. Chinese Input Layout Settings ---
        val lxCard = makeSectionCard(content, "中文输入布局")

        val activeSchemaLabel = TextView(this).apply {
            text = "当前方案：百度乱序17拼音"
            textSize = 14f
            setPadding(0, 0, 0, dp(8))
        }
        lxCard.addView(activeSchemaLabel)

        val gridLabel = TextView(this).apply {
            text = "键位排布风格"
            textSize = 14f
            setPadding(0, 0, 0, dp(6))
        }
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
        lxCard.addView(finalsSwitch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 3. English Layout Settings ---
        val enCard = makeSectionCard(content, "英文输入布局")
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
        enCard.addView(enGroup, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 4. Keyboard Height Preview ---
        val heightCard = makeSectionCard(content, "键盘高度")
        heightSummaryText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, dp(10))
        }
        heightCard.addView(heightSummaryText)
        val openHeightBtn = MaterialButton(this).apply {
            text = "拖动调整并实时预览高度"
            setOnClickListener {
                startActivity(Intent(this@SettingsActivity, HeightPreviewActivity::class.java))
            }
        }
        heightCard.addView(openHeightBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 5. Haptic Feedback ---
        val hapticCard = makeSectionCard(content, "触感反馈")
        val hapticSwitch = MaterialSwitch(this).apply {
            text = "启用按键振动反馈"
            isChecked = current.hapticEnabled
            setOnCheckedChangeListener { _, isChecked ->
                preferences.setHapticEnabled(isChecked)
                hapticController.enabled = isChecked
                if (isChecked) hapticController.perform(HapticEvent.KEY_MODIFIER)
            }
        }
        hapticCard.addView(hapticSwitch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })

        val hapticGroup = MaterialButtonToggleGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val btnLight = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "轻"
        }
        val btnMed = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "中"
        }
        val btnStrong = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            id = View.generateViewId()
            text = "强"
        }
        hapticGroup.addView(btnLight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hapticGroup.addView(btnMed, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hapticGroup.addView(btnStrong, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hapticGroup.check(
            when (current.hapticStrength) {
                HapticStrength.LIGHT -> btnLight.id
                HapticStrength.MEDIUM -> btnMed.id
                HapticStrength.STRONG -> btnStrong.id
            }
        )
        hapticGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val str = when (checkedId) {
                btnLight.id -> HapticStrength.LIGHT
                btnStrong.id -> HapticStrength.STRONG
                else -> HapticStrength.MEDIUM
            }
            preferences.setHapticStrength(str)
            hapticController.strength = str
            hapticController.perform(HapticEvent.KEY_TAP)
        }
        hapticCard.addView(hapticGroup, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- 6. RIME Engine & Rime-ICE Info ---
        val rimeCard = makeSectionCard(content, "RIME 引擎与雾凇词库")
        val rev = RimeAssetManager(this).readBundledRimeIceRevision()
        val infoText = TextView(this).apply {
            text = "引擎：RIME (librime + librime-lua)\n词库来源：iDvel/rime-ice ($rev)\n内置方案：百度乱序17拼音 · 英文全键盘 · 英文 T9"
            textSize = 13f
            setPadding(0, 0, 0, dp(10))
        }
        rimeCard.addView(infoText)

        val redeployBtn = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "重新部署 RIME 词库"
            setOnClickListener { btn ->
                btn.isEnabled = false
                Toast.makeText(this@SettingsActivity, "正在重新部署 RIME…", Toast.LENGTH_SHORT).show()
                uiScope.launch {
                    val engine = RimeEngine(this@SettingsActivity)
                    val ok = engine.redeploy()
                    engine.shutdown()
                    btn.isEnabled = true
                    Toast.makeText(
                        this@SettingsActivity,
                        if (ok) "RIME 部署完成" else "RIME 部署失败",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
        rimeCard.addView(redeployBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        preferences.release()
        uiScope.cancel()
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
        heightSummaryText.text = "竖屏：${s.keyboardHeightPortraitDp} dp · 横屏：${s.keyboardHeightLandscapeDp} dp"
    }

    private fun makeSectionCard(parent: LinearLayout, title: String): LinearLayout {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val card = MaterialCardView(this).apply {
            radius = 16f * d
            cardElevation = 0f
            strokeWidth = dp(1)
        }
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
