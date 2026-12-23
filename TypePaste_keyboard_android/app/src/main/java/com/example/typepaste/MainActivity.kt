package com.example.typepaste

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var licenseInput: EditText
    private lateinit var status: TextView
    private lateinit var applyButton: Button
    private lateinit var editor: EditText
    private var initialized = false

    private fun settings() = getSharedPreferences("typepaste_settings", MODE_PRIVATE)
    private fun dp(value: Float) = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#EAF0F6")
        window.navigationBarColor = Color.parseColor("#F3F6FA")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        setContentView(R.layout.activity_main)
        licenseInput = findViewById(R.id.license_input)
        status = findViewById(R.id.license_status)
        applyButton = findViewById(R.id.btn_apply_license)
        editor = findViewById(R.id.editor_text)
        findViewById<TextView>(R.id.device_id_value).text = LicenseManager.requestCode(this)

        findViewById<Button>(R.id.btn_copy_device_id).setOnClickListener {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Keyboard Pro request code", LicenseManager.requestCode(this)))
            Toast.makeText(this, "تم نسخ رمز الطلب — ألصقه في تطبيق التراخيص", Toast.LENGTH_SHORT).show()
        }
        applyButton.setOnClickListener { activateLicense() }
        findViewById<Button>(R.id.btn_clear_license).setOnClickListener {
            LicenseManager.clearCache(this)
            licenseInput.text.clear()
            showNoLicense("مُسح الترخيص المحفوظ من هذا الهاتف.")
        }
        findViewById<Button>(R.id.btn_enable_ime).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btn_pick_ime).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
        bindPreference(R.id.pref_suggestions, "suggestions", true)
        bindPreference(R.id.pref_one_hand, "one_hand", false)
        bindPreference(R.id.pref_haptic, "haptic", true)
        bindPreference(R.id.pref_sound, "key_sound", false)
        setupThemePicker()
        setupButtonStylePicker()
        setupBackgroundPicker()
        renderKeyboardPreview()
        setupEditor()
        findViewById<Button>(R.id.btn_home_setup).setOnClickListener { startKeyboardSetup() }
        findViewById<Button>(R.id.btn_home_appearance).setOnClickListener { selectTab(R.id.section_appearance) }
        findViewById<Button>(R.id.btn_home_editor).setOnClickListener { selectTab(R.id.section_editor) }
        findViewById<TextView>(R.id.nav_home).setOnClickListener { selectTab(R.id.section_home) }
        findViewById<TextView>(R.id.nav_appearance).setOnClickListener { selectTab(R.id.section_appearance) }
        findViewById<TextView>(R.id.nav_editor).setOnClickListener { selectTab(R.id.section_editor) }
        findViewById<TextView>(R.id.nav_settings).setOnClickListener { selectTab(R.id.section_settings) }
        selectTab(R.id.section_home)
        initialized = true
    }

    private fun selectTab(selectedSection: Int) {
        val sections = listOf(R.id.section_home, R.id.section_appearance, R.id.section_editor, R.id.section_settings)
        sections.forEach { id ->
            val section = findViewById<View>(id)
            section.animate().cancel()
            if (id == selectedSection) {
                section.alpha = 0f
                section.visibility = View.VISIBLE
                section.animate().alpha(1f).setDuration(180).start()
            } else {
                section.visibility = View.GONE
            }
        }
        val navIds = listOf(R.id.nav_home, R.id.nav_appearance, R.id.nav_editor, R.id.nav_settings)
        val selectedNav = when (selectedSection) {
            R.id.section_appearance -> R.id.nav_appearance
            R.id.section_editor -> R.id.nav_editor
            R.id.section_settings -> R.id.nav_settings
            else -> R.id.nav_home
        }
        navIds.forEach { id ->
            val tab = findViewById<TextView>(id)
            val active = id == selectedNav
            tab.setTextColor(Color.parseColor(if (active) "#087F78" else "#718395"))
            tab.background = rounded(if (active) "#EAF8F5" else "#FFFFFF", if (active) "#EAF8F5" else "#FFFFFF")
        }
        findViewById<android.widget.ScrollView>(R.id.app_scroll).smoothScrollTo(0, 0)
    }

    private fun startKeyboardSetup() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val enabled = imm.enabledInputMethodList.any { it.id.startsWith(packageName) }
        if (!enabled) startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) else imm.showInputMethodPicker()
    }

    private fun bindPreference(viewId: Int, key: String, default: Boolean) {
        val prefs = settings()
        findViewById<CheckBox>(viewId).apply {
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
        }
    }

    private fun setupThemePicker() {
        val row = findViewById<LinearLayout>(R.id.theme_choices)
        row.removeAllViews()
        val selected = settings().getInt("palette_index", 0).coerceIn(0, KeyboardThemes.all.lastIndex)
        KeyboardThemes.all.forEachIndexed { index, palette ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(7f), dp(7f), dp(7f), dp(6f))
                background = rounded(if (index == selected) "#EAF8F5" else "#FFFFFF", if (index == selected) "#108F87" else "#E4EAF2")
                layoutParams = LinearLayout.LayoutParams(dp(82f), dp(72f)).apply {
                    setMargins(dp(3f), dp(2f), dp(5f), dp(2f))
                }
            }
            val swatch = View(this).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.parseColor(palette.bg), Color.parseColor(palette.bgEnd))).apply { cornerRadius = dp(10f).toFloat() }
                layoutParams = LinearLayout.LayoutParams(-1, dp(31f))
            }
            val name = TextView(this).apply {
                text = palette.name
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#29465B"))
                setPadding(0, dp(3f), 0, 0)
            }
            card.addView(swatch)
            card.addView(name)
            card.setOnClickListener {
                settings().edit().putInt("palette_index", index).apply()
                setupThemePicker()
                renderKeyboardPreview()
            }
            row.addView(card)
        }
    }

    private fun setupButtonStylePicker() {
        renderOptionChips(
            R.id.button_style_choices,
            listOf("كبسولة" to 0, "ناعم" to 1, "مربع" to 2),
            "button_style",
            default = 1
        )
    }

    private fun setupBackgroundPicker() {
        renderOptionChips(
            R.id.background_choices,
            listOf("تدرّج" to 0, "سادة" to 1),
            "background_style",
            default = 0
        )
    }

    private fun renderOptionChips(containerId: Int, options: List<Pair<String, Int>>, prefKey: String, default: Int) {
        val row = findViewById<LinearLayout>(containerId)
        row.removeAllViews()
        val current = settings().getInt(prefKey, default)
        options.forEach { (label, value) ->
            val chip = TextView(this).apply {
                text = label
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
                background = rounded(if (current == value) "#EAF8F5" else "#FFFFFF", if (current == value) "#108F87" else "#E4EAF2")
                setTextColor(if (current == value) Color.parseColor("#087F78") else Color.parseColor("#43566A"))
                layoutParams = LinearLayout.LayoutParams(-2, dp(42f)).apply { setMargins(0, 0, dp(8f), 0) }
            }
            chip.setOnClickListener {
                settings().edit().putInt(prefKey, value).apply()
                when (prefKey) {
                    "button_style" -> setupButtonStylePicker()
                    "background_style" -> setupBackgroundPicker()
                    "editor_font" -> setupEditorFontPicker()
                    "editor_size" -> setupEditorSizePicker()
                }
                renderKeyboardPreview()
                if (prefKey.startsWith("editor_")) applyEditorStyle()
            }
            row.addView(chip)
        }
    }

    private fun setupEditor() {
        setupEditorFontPicker()
        setupEditorSizePicker()
        setupEditorFormatButtons()
        applyEditorStyle()
        findViewById<Button>(R.id.btn_editor_paste).setOnClickListener { pasteClipboardIntoEditor() }
        findViewById<Button>(R.id.btn_editor_copy_rich).setOnClickListener { copyFormattedEditorText() }
        findViewById<Button>(R.id.btn_editor_copy_plain).setOnClickListener { copyPlainEditorText() }
        findViewById<Button>(R.id.btn_editor_clear).setOnClickListener {
            editor.text.clear()
            Toast.makeText(this, "تم مسح النص", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupEditorFontPicker() {
        renderOptionChips(R.id.editor_font_choices, listOf("Arial" to 0, "Sans" to 1, "Serif" to 2), "editor_font", 0)
    }

    private fun setupEditorSizePicker() {
        renderOptionChips(R.id.editor_size_choices, listOf("14" to 14, "16" to 16, "18" to 18, "20" to 20), "editor_size", 16)
    }

    private fun setupEditorFormatButtons() {
        val row = findViewById<LinearLayout>(R.id.editor_style_buttons)
        row.removeAllViews()
        listOf("B" to "editor_bold", "I" to "editor_italic", "U" to "editor_underline").forEach { (label, key) ->
            val active = settings().getBoolean(key, false)
            val button = TextView(this).apply {
                text = label
                textSize = 16f
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (active) Color.WHITE else Color.parseColor("#176B69"))
                background = rounded(if (active) "#108F87" else "#EAF8F5", if (active) "#108F87" else "#D1EAE5")
                layoutParams = LinearLayout.LayoutParams(dp(48f), dp(42f)).apply { setMargins(0, 0, dp(7f), 0) }
            }
            if (label == "U") button.paintFlags = button.paintFlags or Paint.UNDERLINE_TEXT_FLAG
            button.setOnClickListener {
                settings().edit().putBoolean(key, !settings().getBoolean(key, false)).apply()
                setupEditorFormatButtons()
                applyEditorStyle()
            }
            row.addView(button)
        }
    }

    private fun applyEditorStyle() {
        val prefs = settings()
        val fontName = when (prefs.getInt("editor_font", 0)) { 1 -> "sans-serif"; 2 -> "serif"; else -> "sans-serif" }
        var style = Typeface.NORMAL
        if (prefs.getBoolean("editor_bold", false)) style = style or Typeface.BOLD
        if (prefs.getBoolean("editor_italic", false)) style = style or Typeface.ITALIC
        editor.typeface = Typeface.create(fontName, style)
        editor.textSize = prefs.getInt("editor_size", 16).toFloat()
        editor.paintFlags = if (prefs.getBoolean("editor_underline", false)) {
            editor.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        } else {
            editor.paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
        }
    }

    private fun pasteClipboardIntoEditor() {
        val clip = (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        val source = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        if (source.isNullOrEmpty()) {
            Toast.makeText(this, "الحافظة فارغة أو لا تحتوي نصاً", Toast.LENGTH_SHORT).show()
            return
        }
        // Keep every letter and combining mark as copied. Only standardize platform line endings and NBSP.
        val safeText = source.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ')
        editor.setText(safeText)
        editor.setSelection(editor.text.length)
        applyEditorStyle()
        Toast.makeText(this, "أُدرج النص في المحرر دون تنسيق PDF", Toast.LENGTH_SHORT).show()
    }

    private fun copyPlainEditorText() {
        val text = editor.text?.toString().orEmpty()
        if (text.isEmpty()) {
            Toast.makeText(this, "لا يوجد نص لنسخه", Toast.LENGTH_SHORT).show()
            return
        }
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("Keyboard Pro plain text", text))
        Toast.makeText(this, "نُسخ النص العادي", Toast.LENGTH_SHORT).show()
    }

    private fun copyFormattedEditorText() {
        val plain = editor.text?.toString().orEmpty()
        if (plain.isEmpty()) {
            Toast.makeText(this, "ألصق النص أو اكتبه أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        val prefs = settings()
        val font = when (prefs.getInt("editor_font", 0)) { 1 -> "sans-serif"; 2 -> "serif"; else -> "Arial, sans-serif" }
        val css = buildString {
            append("font-family:").append(font).append(';')
            append("font-size:").append(prefs.getInt("editor_size", 16)).append("px;")
            append("font-weight:").append(if (prefs.getBoolean("editor_bold", false)) "bold" else "normal").append(';')
            append("font-style:").append(if (prefs.getBoolean("editor_italic", false)) "italic" else "normal").append(';')
            append("text-decoration:").append(if (prefs.getBoolean("editor_underline", false)) "underline" else "none").append(';')
            append("white-space:pre-wrap;")
        }
        val body = plain.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\n", "<br>\n")
        val html = "<html><body><div dir=\"auto\" style=\"$css\">$body</div></body></html>"
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newHtmlText("Keyboard Pro formatted text", plain, html))
        Toast.makeText(this, "نُسخ النص بخط Arial وتنسيقه. الصقه بزر «منسق»", Toast.LENGTH_LONG).show()
    }

    private fun renderKeyboardPreview() {
        val preview = findViewById<LinearLayout>(R.id.keyboard_preview)
        preview.removeAllViews()
        val paletteIndex = settings().getInt("palette_index", 0).coerceIn(0, KeyboardThemes.all.lastIndex)
        val palette = KeyboardThemes.all[paletteIndex]
        preview.background = if (settings().getInt("background_style", 0) == 0) {
            GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor(palette.bg), Color.parseColor(palette.bgEnd))).apply { cornerRadius = dp(15f).toFloat() }
        } else {
            rounded(palette.bg, palette.bg)
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf("ض", "س", "م", "ب").forEach { label ->
            val key = TextView(this).apply {
                text = label
                textSize = 17f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor(palette.text))
                background = keyShape(palette.key)
                layoutParams = LinearLayout.LayoutParams(0, dp(38f), .82f).apply { setMargins(dp(2f), 0, dp(2f), 0) }
            }
            row.addView(key)
        }
        val space = TextView(this).apply {
            text = "مسافة  ·  اسحب للتبديل"
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(palette.text))
            background = keyShape(palette.key)
            layoutParams = LinearLayout.LayoutParams(0, dp(38f), 2.45f).apply { setMargins(dp(2f), 0, dp(2f), 0) }
        }
        row.addView(space)
        preview.addView(row, LinearLayout.LayoutParams(-1, -1))
    }

    private fun keyShape(color: String): GradientDrawable {
        val style = settings().getInt("button_style", 1)
        val corner = when (style) { 0 -> dp(18f).toFloat(); 2 -> dp(4f).toFloat(); else -> dp(11f).toFloat() }
        return GradientDrawable().apply {
            setColor(Color.parseColor(color))
            cornerRadius = corner
            setStroke(dp(1f), Color.parseColor("#553B5268"))
        }
    }

    private fun rounded(fill: String, stroke: String): GradientDrawable = GradientDrawable().apply {
        setColor(Color.parseColor(fill))
        cornerRadius = dp(14f).toFloat()
        setStroke(dp(1f), Color.parseColor(stroke))
    }

    private fun activateLicense() {
        val code = licenseInput.text.toString().trim()
        if (code.isBlank()) {
            Toast.makeText(this, "ألصق رمز الترخيص أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        applyButton.isEnabled = false
        status.text = "جارٍ التحقق محلياً…"
        val result = LicenseManager.activate(this, code)
        applyButton.isEnabled = true
        result.onSuccess { showLicense(it, "تم التفعيل على هذا الجهاز") }
            .onFailure { showNoLicense("تعذر التفعيل: ${it.message ?: "رمز غير صالح"}") }
    }

    private fun verifyLicense() {
        val result = LicenseManager.refresh(this)
        result.onSuccess { showLicense(it, "الترخيص محفوظ وصالح على هذا الجهاز") }
            .onFailure { showNoLicense("لا يوجد ترخيص صالح محفوظ. ألصق الرمز الخاص بهذا الجهاز.") }
    }

    private fun showLicense(license: LicenseManager.License, heading: String) {
        val owner = license.issuedTo.takeIf { it.isNotBlank() }?.let { "\nالعميل: $it" }.orEmpty()
        status.text = "$heading$owner\nالمعرّف: ${license.id}\nالمدة: مدى الحياة\nحد النص: غير محدود"
        findViewById<TextView>(R.id.home_license_status).text = "✦ الترخيص مفعل على هذا الجهاز — مدى الحياة"
    }

    private fun showNoLicense(message: String) {
        status.text = "الحالة: غير مفعّل\n$message"
        findViewById<TextView>(R.id.home_license_status).text = "الترخيص غير مفعل — التفعيل مطلوب لأزرار اللصق"
    }

    override fun onResume() {
        super.onResume()
        refreshImeStatus()
        if (initialized) verifyLicense()
    }

    private fun refreshImeStatus() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val enabled = imm.enabledInputMethodList.any { it.id.startsWith(packageName) }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val isCurrent = current.contains(packageName, ignoreCase = true)
        findViewById<TextView>(R.id.ime_status_enabled).text =
            if (enabled) "✅ الخطوة 1 مكتملة: كيبورد برو مفعّلة في النظام"
            else "⛔ الخطوة 1: اضغط الزر أدناه لتفعيلها"
        findViewById<TextView>(R.id.ime_status_current).text =
            if (isCurrent) "✅ الخطوة 2 مكتملة: كيبورد برو هي لوحة المفاتيح الحالية"
            else "⚠ الخطوة 2: اخترها كلوحة حالية من الزر أدناه"
        findViewById<TextView>(R.id.home_setup_status).text = if (enabled && isCurrent)
            "✅ كيبورد برو جاهزة! افتح أي تطبيق واكتب براحتك."
        else
            "أهلاً بك! اضغط «إعداد لوحة المفاتيح» لإكمال خطوات بسيطة ثم ابدأ الكتابة."
    }
}
