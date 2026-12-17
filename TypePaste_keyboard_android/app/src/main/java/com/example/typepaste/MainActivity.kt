package com.example.typepaste

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var licenseInput: EditText
    private lateinit var status: TextView
    private lateinit var applyButton: Button
    private var initialized = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        licenseInput = findViewById(R.id.license_input)
        status = findViewById(R.id.license_status)
        applyButton = findViewById(R.id.btn_apply_license)
        findViewById<TextView>(R.id.device_id_value).text = LicenseManager.deviceId(this)

        findViewById<Button>(R.id.btn_copy_device_id).setOnClickListener {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Keyboard Pro installation ID", LicenseManager.deviceId(this)))
            Toast.makeText(this, "تم نسخ معرّف التثبيت", Toast.LENGTH_SHORT).show()
        }
        applyButton.setOnClickListener { activateLicense() }
        findViewById<Button>(R.id.btn_clear_license).setOnClickListener {
            LicenseManager.clearCache(this)
            showNoLicense("مُسحت بيانات التفعيل المحلية. رمز الترخيص يبقى مرتبطاً بهذا الجهاز؛ أدخله مجدداً للتحقق.")
        }
        findViewById<Button>(R.id.btn_enable_ime).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btn_pick_ime).setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
        bindPreference(R.id.pref_suggestions, "suggestions", true)
        bindPreference(R.id.pref_dark, "dark", true)
        bindPreference(R.id.pref_one_hand, "one_hand", false)
        bindPreference(R.id.pref_haptic, "haptic", true)
        initialized = true
    }

    private fun bindPreference(viewId: Int, key: String, default: Boolean) {
        val prefs = getSharedPreferences("typepaste_settings", MODE_PRIVATE)
        findViewById<CheckBox>(viewId).apply {
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
        }
    }

    private fun activateLicense() {
        val code = licenseInput.text.toString().trim()
        if (code.isBlank()) {
            Toast.makeText(this, "أدخل رمز التفعيل أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        applyButton.isEnabled = false
        status.text = "جارٍ التحقق من الرمز عبر خادم التراخيص…"
        worker.execute {
            val result = LicenseManager.activate(this, code)
            runOnUiThread {
                applyButton.isEnabled = true
                result.onSuccess { showLicense(it, "تم التفعيل والتحقق من الخادم") }
                    .onFailure { showNoLicense("تعذر التفعيل: ${it.message ?: "خطأ غير معروف"}") }
            }
        }
    }

    private fun verifyLicense() {
        status.text = "جارٍ التحقق من حالة الترخيص…"
        worker.execute {
            val result = LicenseManager.refresh(this)
            runOnUiThread {
                result.onSuccess { showLicense(it, "الترخيص ساري ومتحقق منه") }
                    .onFailure { showNoLicense("لا يوجد ترخيص نشط أو تعذر الاتصال. ${it.message.orEmpty()}") }
            }
        }
    }

    private fun showLicense(license: LicenseManager.License, heading: String) {
        val expiry = license.expiresAt?.let { runCatching { java.time.Instant.parse(it).toString() }.getOrDefault(it) } ?: "مدى الحياة"
        status.text = "$heading\nالمعرّف: ${license.id}\nينتهي: $expiry\nالحد الأقصى: ${license.maxChars} حرف"
    }

    private fun showNoLicense(message: String) {
        status.text = "الحالة: غير مفعّل\n$message"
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
            else "⛔ الخطوة 1: كيبورد برو غير مفعّلة بعد — اضغط زر التفعيل أعلاه"
        findViewById<TextView>(R.id.ime_status_current).text =
            if (isCurrent) "✅ الخطوة 2 مكتملة: كيبورد برو هي لوحة المفاتيح الحالية"
            else "⚠ الخطوة 2: ليست اللوحة الحالية — اضغط زر الاختيار أعلاه"
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
