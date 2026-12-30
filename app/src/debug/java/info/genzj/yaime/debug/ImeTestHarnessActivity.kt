package info.genzj.yaime.debug

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import info.genzj.yaime.clipboard.ClipboardRepository
import info.genzj.yaime.clipboard.ClipboardStore
import info.genzj.yaime.haptics.ClassicHapticDuration
import info.genzj.yaime.haptics.HapticStrength
import info.genzj.yaime.haptics.HapticTheme
import info.genzj.yaime.keyboard.emoji.EmojiFrequencyStore
import info.genzj.yaime.keyboard.model.ChineseLayoutMode
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.prefs.ImePreferences
import info.genzj.yaime.prefs.UiLabelLanguage
import info.genzj.yaime.settings.HapticSettingsActivity
import info.genzj.yaime.settings.HeightPreviewActivity
import info.genzj.yaime.settings.ThemeSettingsActivity
import info.genzj.yaime.theme.ThemeAppearanceMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * Debug-only deterministic test host for automated AVD E2E & visual-loopback testing.
 * Never compiled into release builds (lives strictly under app/src/debug/).
 */
class ImeTestHarnessActivity : AppCompatActivity() {

    private lateinit var preferences: ImePreferences
    private lateinit var hudView: TextView
    private lateinit var multiFocusActionsRow: LinearLayout
    private lateinit var submitButton: Button
    private lateinit var submitClearButton: Button
    private lateinit var editText: EditText
    private lateinit var secondaryEditText: EditText

    private var currentMode: String = "text"
    private var lastSubmittedText: String = ""
    private var imeVisible: Boolean = false
    private var imeInsetPx: Int = 0
    private var navBarInsetPx: Int = 0
    private var statusBarInsetPx: Int = 0

    private val controlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_QUERY_STATE -> {
                    val json = buildStateJson().toString()
                    Log.i(TAG, "state=$json")
                    setResultData(json)
                }
                ACTION_CLEAR -> {
                    editText.setText("")
                    secondaryEditText.setText("")
                    lastSubmittedText = ""
                    editText.requestFocus()
                    showSoftKeyboard()
                    updateHud()
                    setResultData(buildStateJson().toString())
                }
                ACTION_SET_TEXT -> {
                    val text = intent.getStringExtra("text") ?: ""
                    val cursor = intent.getIntExtra("cursor", text.length).coerceIn(0, text.length)
                    if (intent.getBooleanExtra("clear_secondary", true)) {
                        secondaryEditText.setText("")
                        lastSubmittedText = ""
                    }
                    editText.setText(text)
                    editText.setSelection(cursor)
                    editText.requestFocus()
                    showSoftKeyboard()
                    updateHud()
                    setResultData(buildStateJson().toString())
                }
                ACTION_QUERY_CHAR_POS -> {
                    val requestedOffset = intent.getIntExtra("offset", 0)
                    setResultData(buildCharPosJson(requestedOffset).toString())
                }
                ACTION_SHOW_IME -> {
                    editText.requestFocus()
                    showSoftKeyboard()
                    setResultData(buildStateJson().toString())
                }
                ACTION_SET_PREF -> {
                    applyPrefIntent(intent)
                    updateHud()
                    setResultData(buildStateJson().toString())
                }
                ACTION_OPEN_HEIGHT_PREVIEW -> {
                    startActivity(Intent(this@ImeTestHarnessActivity, HeightPreviewActivity::class.java))
                    setResultData(buildStateJson().toString())
                }
                ACTION_OPEN_THEME_SETTINGS -> {
                    val launch = Intent(this@ImeTestHarnessActivity, ThemeSettingsActivity::class.java)
                    if (intent.hasExtra("preview_dark")) {
                        launch.putExtra(
                            ThemeSettingsActivity.EXTRA_PREVIEW_DARK,
                            intent.getBooleanExtra("preview_dark", false)
                        )
                    }
                    if (intent.hasExtra("preview_scene")) {
                        launch.putExtra(
                            ThemeSettingsActivity.EXTRA_PREVIEW_SCENE,
                            intent.getIntExtra("preview_scene", ThemeSettingsActivity.SCENE_COMPOSING)
                        )
                    }
                    startActivity(launch)
                    setResultData(buildStateJson().toString())
                }
                ACTION_OPEN_HAPTIC_SETTINGS -> {
                    startActivity(Intent(this@ImeTestHarnessActivity, HapticSettingsActivity::class.java))
                    setResultData(buildStateJson().toString())
                }
                ACTION_SET_CLIPBOARD -> {
                    applyClipboardIntent(intent)
                    updateHud()
                    setResultData(buildStateJson().toString())
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = ImePreferences(this)

        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(36), dp(16), dp(12))
        }

        hudView = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(0x14000000)
        }

        submitButton = Button(this).apply {
            text = "提交"
            isAllCaps = false
            setOnClickListener {
                lastSubmittedText = editText.text?.toString().orEmpty()
                updateHud()
                Log.i(TAG, "submit=$lastSubmittedText state=${buildStateJson()}")
            }
        }
        submitClearButton = Button(this).apply {
            text = "提交并清空"
            isAllCaps = false
            setOnClickListener {
                lastSubmittedText = editText.text?.toString().orEmpty()
                editText.setText("")
                updateHud()
                Log.i(TAG, "submitClear=$lastSubmittedText state=${buildStateJson()}")
            }
        }
        multiFocusActionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            addView(
                submitButton,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(8)
                }
            )
            addView(
                submitClearButton,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
        }

        editText = EditText(this).apply {
            hint = "YaIME E2E Test Input"
            textSize = 20f
            gravity = Gravity.TOP or Gravity.START
            minLines = 3
            setOnEditorActionListener { v, actionId, _ ->
                if (actionId != EditorInfo.IME_ACTION_NONE &&
                    actionId != EditorInfo.IME_ACTION_UNSPECIFIED
                ) {
                    lastSubmittedText = v.text?.toString().orEmpty()
                    updateHud()
                    Log.i(TAG, "editorAction=$actionId submit=$lastSubmittedText state=${buildStateJson()}")
                    true
                } else {
                    false
                }
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    updateHud()
                    Log.i(TAG, "state=${buildStateJson()}")
                }
            })
        }

        secondaryEditText = EditText(this).apply {
            hint = "Secondary Input"
            textSize = 20f
            gravity = Gravity.TOP or Gravity.START
            minLines = 2
            visibility = View.GONE
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    updateHud()
                    Log.i(TAG, "state=${buildStateJson()}")
                }
            })
        }

        root.addView(
            hudView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        )
        root.addView(
            multiFocusActionsRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        )
        root.addView(
            editText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        root.addView(
            secondaryEditText,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(8)
            }
        )

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            imeInsetPx = ime.bottom
            navBarInsetPx = nav.bottom
            statusBarInsetPx = status.top
            v.setPadding(dp(16), status.top + dp(12), dp(16), maxOf(ime.bottom, nav.bottom) + dp(8))
            updateHud()
            insets
        }

        setContentView(root)
        applyLaunchIntent(intent)

        val filter = IntentFilter().apply {
            addAction(ACTION_QUERY_STATE)
            addAction(ACTION_CLEAR)
            addAction(ACTION_SET_TEXT)
            addAction(ACTION_QUERY_CHAR_POS)
            addAction(ACTION_SHOW_IME)
            addAction(ACTION_SET_PREF)
            addAction(ACTION_OPEN_HEIGHT_PREVIEW)
            addAction(ACTION_OPEN_THEME_SETTINGS)
            addAction(ACTION_OPEN_HAPTIC_SETTINGS)
            addAction(ACTION_SET_CLIPBOARD)
        }
        ContextCompat.registerReceiver(this, controlReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        editText.postDelayed({
            editText.requestFocus()
            showSoftKeyboard()
        }, 120L)
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(controlReceiver) }
        preferences.release()
    }

    private fun applyLaunchIntent(intent: Intent?) {
        val mode = intent?.getStringExtra("mode") ?: "text"
        val clear = intent?.getBooleanExtra("clear", false) ?: false
        currentMode = mode

        val isMultiFocus = mode == "multi_focus"
        multiFocusActionsRow.visibility = if (isMultiFocus) View.VISIBLE else View.GONE
        secondaryEditText.visibility = if (isMultiFocus) View.VISIBLE else View.GONE

        when (mode) {
            "number" -> {
                editText.inputType = InputType.TYPE_CLASS_NUMBER
                editText.imeOptions = EditorInfo.IME_ACTION_DONE
            }
            "password" -> {
                editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                editText.imeOptions = EditorInfo.IME_ACTION_GO
            }
            "password_force_ascii" -> {
                editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                editText.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_FORCE_ASCII
            }
            "uri" -> {
                editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                editText.imeOptions = EditorInfo.IME_ACTION_SEARCH
            }
            "email" -> {
                editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                editText.imeOptions = EditorInfo.IME_ACTION_NEXT
            }
            "multi_focus" -> {
                editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                editText.imeOptions = EditorInfo.IME_ACTION_NONE
                secondaryEditText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                secondaryEditText.imeOptions = EditorInfo.IME_ACTION_NONE
            }
            else -> {
                editText.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                editText.imeOptions = EditorInfo.IME_ACTION_NONE
            }
        }

        if (clear) {
            editText.setText("")
            secondaryEditText.setText("")
            lastSubmittedText = ""
        }
        editText.requestFocus()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.restartInput(editText)
        showSoftKeyboard()
        updateHud()
    }

    private fun applyPrefIntent(intent: Intent) {
        if (intent.getBooleanExtra("clear_all_prefs", false)) {
            getSharedPreferences("yaime_settings", Context.MODE_PRIVATE).edit().clear().commit()
        }
        intent.getStringExtra("chinese_mode")?.let { raw ->
            runCatching { ChineseLayoutMode.valueOf(raw) }.getOrNull()?.let {
                preferences.setChineseMode(it)
            }
        }
        if (intent.hasExtra("setup_wizard_completed")) {
            preferences.setSetupWizardCompleted(intent.getBooleanExtra("setup_wizard_completed", false))
        }
        intent.getStringExtra("grid_style")?.let { raw ->
            runCatching { Luanxu17GridStyle.valueOf(raw) }.getOrNull()?.let {
                preferences.setLuanxu17GridStyle(it)
            }
        }
        if (intent.hasExtra("finals_hint")) {
            preferences.setShowLuanxuFinalsHint(intent.getBooleanExtra("finals_hint", true))
        }
        intent.getStringExtra("english_mode")?.let { raw ->
            runCatching { EnglishLayoutMode.valueOf(raw) }.getOrNull()?.let {
                preferences.setEnglishMode(it)
            }
        }
        if (intent.hasExtra("english_auto_cap")) {
            preferences.setEnglishAutoCapitalize(intent.getBooleanExtra("english_auto_cap", true))
        }
        intent.getStringExtra("ui_label_language")?.let { raw ->
            preferences.setUiLabelLanguage(UiLabelLanguage.fromName(raw))
        }
        if (intent.hasExtra("height_portrait_dp")) {
            preferences.setKeyboardHeightDp(
                intent.getIntExtra("height_portrait_dp", ImePreferences.DEFAULT_HEIGHT_PORTRAIT_DP),
                isLandscape = false
            )
        }
        if (intent.hasExtra("haptic_enabled")) {
            preferences.setHapticEnabled(intent.getBooleanExtra("haptic_enabled", true))
        }
        intent.getStringExtra("haptic_strength")?.let { raw ->
            preferences.setHapticStrength(HapticStrength.fromName(raw))
        }
        intent.getStringExtra("haptic_theme")?.let { raw ->
            preferences.setHapticTheme(HapticTheme.fromName(raw))
        }
        intent.getStringExtra("haptic_classic_duration")?.let { raw ->
            preferences.setHapticClassicDuration(ClassicHapticDuration.fromName(raw))
        }
        if (intent.getBooleanExtra("reset_emoji_freq", false)) {
            EmojiFrequencyStore(this).clear()
        }
        intent.getStringExtra("theme_id")?.let { raw ->
            preferences.setThemeId(raw)
        }
        intent.getStringExtra("theme_appearance_mode")?.let { raw ->
            preferences.setThemeAppearanceMode(ThemeAppearanceMode.fromName(raw))
        }
        if (intent.hasExtra("clipboard_ttl_days")) {
            preferences.setClipboardTtlDays(
                intent.getIntExtra("clipboard_ttl_days", ImePreferences.DEFAULT_CLIPBOARD_TTL_DAYS)
            )
        }
        if (intent.getBooleanExtra("reset_clipboard", false)) {
            ClipboardRepository(this).clearAll()
        }
        intent.getStringExtra("seed_clipboard_active")?.let { text ->
            val ageDays = intent.getIntExtra("seed_clipboard_age_days", 0)
            val ts = System.currentTimeMillis() - ageDays.toLong() * ClipboardStore.DAY_MS - 60_000L
            ClipboardRepository(this).seedActiveItem(text, ts)
        }
        intent.getStringExtra("seed_clipboard_pinned")?.let { text ->
            val ageDays = intent.getIntExtra("seed_clipboard_age_days", 0)
            val ts = System.currentTimeMillis() - ageDays.toLong() * ClipboardStore.DAY_MS - 60_000L
            ClipboardRepository(this).seedPinnedItem(text, ts)
        }
    }

    private fun applyClipboardIntent(intent: Intent) {
        val text = intent.getStringExtra("text") ?: return
        val sensitive = intent.getBooleanExtra("sensitive", false)
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("YaIME E2E", text)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        cm.setPrimaryClip(clip)
    }

    private fun showSoftKeyboard() {
        WindowInsetsControllerCompat(window, editText).show(WindowInsetsCompat.Type.ime())
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun updateHud() {
        val dm = resources.displayMetrics
        val imeDp = (imeInsetPx / dm.density).toInt()
        val navDp = (navBarInsetPx / dm.density).toInt()
        val txt = editText.text?.toString().orEmpty().replace("\n", "\\n")
        val s = preferences.current()
        val baseHud = "mode=$currentMode | text=\"$txt\" | sel=[${editText.selectionStart}..${editText.selectionEnd}]\n" +
            "imeVisible=$imeVisible | imeInset=${imeInsetPx}px(${imeDp}dp) | nav=${navBarInsetPx}px(${navDp}dp) | cfgH=${s.keyboardHeightPortraitDp}dp | theme=${s.themeId}(${s.themeAppearanceMode.name})"
        hudView.text = if (currentMode == "multi_focus") {
            val secTxt = secondaryEditText.text?.toString().orEmpty().replace("\n", "\\n")
            val subTxt = lastSubmittedText.replace("\n", "\\n")
            "$baseHud\nsec=\"$secTxt\" | submitted=\"$subTxt\""
        } else {
            baseHud
        }
    }

    private fun buildCharPosJson(requestedOffset: Int): JSONObject {
        val textLen = editText.text?.length ?: 0
        val clamped = requestedOffset.coerceIn(0, textLen)
        val loc = IntArray(2)
        editText.getLocationOnScreen(loc)
        val layout = editText.layout
        val x: Int
        val y: Int
        if (layout != null) {
            val line = layout.getLineForOffset(clamped)
            val horiz = layout.getPrimaryHorizontal(clamped)
            val lineCenterY = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2
            x = (loc[0] + editText.totalPaddingLeft - editText.scrollX + horiz).toInt()
            y = loc[1] + editText.totalPaddingTop - editText.scrollY + lineCenterY
        } else {
            x = loc[0] + editText.totalPaddingLeft + 4
            y = loc[1] + editText.totalPaddingTop + 20
        }
        return JSONObject().apply {
            put("x", x)
            put("y", y)
            put("offset", clamped)
        }
    }

    private fun viewScreenRectArray(view: View): JSONArray? {
        if (view.visibility != View.VISIBLE || view.width <= 0 || view.height <= 0) return null
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return JSONArray().apply {
            put(loc[0])
            put(loc[1])
            put(loc[0] + view.width)
            put(loc[1] + view.height)
        }
    }

    private fun buildStateJson(): JSONObject {
        val dm = resources.displayMetrics
        val s = preferences.current()
        val focused = when {
            editText.hasFocus() -> "primary"
            secondaryEditText.hasFocus() -> "secondary"
            else -> "none"
        }
        return JSONObject().apply {
            put("mode", currentMode)
            put("text", editText.text?.toString().orEmpty())
            put("selStart", editText.selectionStart)
            put("selEnd", editText.selectionEnd)
            put("secondaryText", secondaryEditText.text?.toString().orEmpty())
            put("secondarySelStart", secondaryEditText.selectionStart)
            put("secondarySelEnd", secondaryEditText.selectionEnd)
            put("focusedField", focused)
            put("lastSubmittedText", lastSubmittedText)
            viewScreenRectArray(editText)?.let { put("primaryRect", it) }
            viewScreenRectArray(secondaryEditText)?.let { put("secondaryRect", it) }
            viewScreenRectArray(submitButton)?.let { put("submitRect", it) }
            viewScreenRectArray(submitClearButton)?.let { put("submitClearRect", it) }
            put("imeVisible", imeVisible)
            put("imeInsetPx", imeInsetPx)
            put("navBarInsetPx", navBarInsetPx)
            put("statusBarInsetPx", statusBarInsetPx)
            put("screenW", dm.widthPixels)
            put("screenH", dm.heightPixels)
            put("density", dm.density.toDouble())
            put("chineseMode", s.chineseMode.name)
            put("setupWizardCompleted", s.setupWizardCompleted)
            put("gridStyle", s.luanxu17GridStyle.name)
            put("finalsHint", s.showLuanxuFinalsHint)
            put("englishMode", s.englishMode.name)
            put("englishAutoCap", s.englishAutoCapitalize)
            put("uiLabelLanguage", s.uiLabelLanguage.name)
            put("heightPortraitDp", s.keyboardHeightPortraitDp)
            put("themeId", s.themeId)
            put("themeAppearanceMode", s.themeAppearanceMode.name)
            put("hapticEnabled", s.hapticEnabled)
            put("hapticStrength", s.hapticStrength.name)
            put("hapticTheme", s.hapticTheme.name)
            put("hapticClassicDuration", s.hapticClassicDuration.name)
            put("clipboardTtlDays", s.clipboardTtlDays)
            val snap = ClipboardRepository(this@ImeTestHarnessActivity).snapshot()
            put("clipboardActiveCount", snap.active.size)
            put("clipboardPinnedCount", snap.pinned.size)
            put("clipboardActiveTop", snap.active.firstOrNull()?.text.orEmpty())
            put("clipboardPinnedTop", snap.pinned.firstOrNull()?.text.orEmpty())
        }
    }

    companion object {
        private const val TAG = "YAIME_HARNESS"
        const val ACTION_QUERY_STATE = "info.genzj.yaime.debug.ACTION_QUERY_STATE"
        const val ACTION_CLEAR = "info.genzj.yaime.debug.ACTION_CLEAR"
        const val ACTION_SET_TEXT = "info.genzj.yaime.debug.ACTION_SET_TEXT"
        const val ACTION_QUERY_CHAR_POS = "info.genzj.yaime.debug.ACTION_QUERY_CHAR_POS"
        const val ACTION_SHOW_IME = "info.genzj.yaime.debug.ACTION_SHOW_IME"
        const val ACTION_SET_PREF = "info.genzj.yaime.debug.ACTION_SET_PREF"
        const val ACTION_OPEN_HEIGHT_PREVIEW = "info.genzj.yaime.debug.ACTION_OPEN_HEIGHT_PREVIEW"
        const val ACTION_OPEN_THEME_SETTINGS = "info.genzj.yaime.debug.ACTION_OPEN_THEME_SETTINGS"
        const val ACTION_OPEN_HAPTIC_SETTINGS = "info.genzj.yaime.debug.ACTION_OPEN_HAPTIC_SETTINGS"
        const val ACTION_SET_CLIPBOARD = "info.genzj.yaime.debug.ACTION_SET_CLIPBOARD"
    }
}
