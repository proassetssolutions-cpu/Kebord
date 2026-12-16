package com.example.typepaste

import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import kotlin.random.Random

/** Responsive bilingual TypePaste IME. Keystrokes and suggestions stay on-device. */
class TypePasteIME : InputMethodService() {
    private val handler = Handler(Looper.getMainLooper())
    private var typingTask: Runnable? = null
    private var arabic = true
    private var numbers = false
    private var shifted = false
    private var paletteIndex = 0
    private var root: LinearLayout? = null
    private var landscape = false
    private var rowHeight = 42
    private var compactKeys = false
    private var candidateRow: LinearLayout? = null

    private enum class Mode(val id: String) { FAST("FAST"), HUMAN("HUMAN"), SLOW("SLOW") }
    private data class Palette(val bg: String, val key: String, val accent: String, val text: String, val muted: String)
    private val palettes = listOf(
        Palette("#111827", "#263449", "#14B8A6", "#F8FAFC", "#94A3B8"),
        Palette("#102A43", "#1F4E79", "#38BDF8", "#F0F9FF", "#93C5D6"),
        Palette("#F3F6FA", "#FFFFFF", "#138A83", "#17364D", "#62788A"),
        Palette("#FFF8EF", "#FFFFFF", "#C26A32", "#44352A", "#8A7464")
    )
    private val dictionary = listOf(
        "السلام", "السلامة", "عليكم", "مرحبا", "أهلا", "شكرا", "من", "إلى", "على", "هذا", "هذه", "ذلك", "الذي", "التي", "كيف", "ماذا", "متى", "أين", "نعم", "لا", "أنا", "أنت", "هو", "هي", "نحن", "هم", "اليوم", "غدا", "الآن", "جيد", "جميل", "ممتاز", "ممكن", "لو", "سمحت", "صباح", "الخير", "مساء", "الخير", "الله", "يعطيك", "العافية", "بالتوفيق", "إن شاء الله", "شكرا جزيلا", "مرحبا بك", "السلام عليكم",
        "the", "this", "that", "there", "their", "they", "then", "think", "thanks", "hello", "help", "have", "here", "how", "what", "when", "where", "why", "who", "with", "would", "will", "you", "your", "yes", "no", "and", "are", "for", "from", "good", "great", "please", "today", "tomorrow", "time", "text", "type", "keyboard", "paste", "license", "love", "like", "know", "make", "more", "now", "can", "could", "get", "go", "going", "done", "have a", "how are you", "thank you", "good morning", "good night"
    )
    private val alternatives = mapOf(
        "ا" to listOf("أ", "إ", "آ", "ٱ", "اَ", "اُ", "اِ", "اّ"),
        "ه" to listOf("ة", "هَ", "هُ", "هِ", "هّ"), "ي" to listOf("ى", "ئ", "يَ", "يُ", "يِ"),
        "و" to listOf("ؤ", "وَ", "وُ", "وِ"), "ء" to listOf("أ", "إ", "ؤ", "ئ"),
        "a" to listOf("á", "à", "ä", "â", "æ"), "e" to listOf("é", "è", "ë", "ê"),
        "i" to listOf("í", "ì", "ï", "î"), "o" to listOf("ó", "ò", "ö", "ô", "ø"), "u" to listOf("ú", "ù", "ü", "û")
    )
    private val diacritics = listOf("َ", "ُ", "ِ", "ّ", "ْ", "ً", "ٌ", "ٍ", "ٰ")

    override fun onCreateInputView(): View {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        rebuild()
        return root!!
    }

    private fun rebuild() {
        val container = root ?: return
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val density = resources.displayMetrics.density
        val screenHeightDp = (resources.displayMetrics.heightPixels / density).toInt()
        rowHeight = if (landscape) (screenHeightDp * .11f).toInt().coerceIn(22, 30)
                    else (screenHeightDp * .055f).toInt().coerceIn(34, 44)
        val settings = getSharedPreferences("typepaste_settings", Context.MODE_PRIVATE)
        val oneHand = settings.getBoolean("one_hand", false)
        paletteIndex = (if (settings.getBoolean("dark", true)) 0 else 2) + settings.getInt("theme_variant", 0).coerceIn(0, 1)
        val side = if (oneHand) (resources.displayMetrics.widthPixels * .10f).toInt() else (8 * density).toInt()
        val estimatedKeyWidthDp = (resources.displayMetrics.widthPixels / density - side / density - 8f - 48f).coerceAtLeast(0f) / 12f
        compactKeys = estimatedKeyWidthDp < 25f
        val p = palettes[paletteIndex % palettes.size]
        candidateRow = null
        container.removeAllViews()
        container.setBackgroundColor(Color.parseColor(p.bg))
        container.setPadding(side, (4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt())

        val top = row(toolbarHeight())
        top.addView(actionButton("لصق", p.accent, 1.35f, true) { insertClipboard(Mode.FAST) })
        top.addView(actionButton("بشري", p.key, 1f) { insertClipboard(Mode.HUMAN) })
        top.addView(actionButton("بطيء", p.key, 1f) { insertClipboard(Mode.SLOW) })
        top.addView(actionButton(if (arabic) "EN" else "عربي", p.key, 1.05f) { arabic = !arabic; shifted = false; rebuild() })
        top.addView(actionButton(if (numbers) "أبج" else "123", p.key, 1.05f) { numbers = !numbers; rebuild() })
        top.addView(actionButton("◐", p.key, .7f) {
            val prefs = getSharedPreferences("typepaste_settings", Context.MODE_PRIVATE)
            prefs.edit().putInt("theme_variant", (prefs.getInt("theme_variant", 0) + 1) % 2).apply()
            rebuild()
        })
        container.addView(top)

        if (getSharedPreferences("typepaste_settings", Context.MODE_PRIVATE).getBoolean("suggestions", true)) {
            val candidates = row(candidateHeight()).apply { candidateRow = this }
            container.addView(candidates)
            updateCandidates()
        }

        if (numbers) {
            val digits = if (arabic) "١٢٣٤٥٦٧٨٩٠" else "1234567890"
            addKeyRow(container, digits.map { it.toString() }, p, rowHeight)
            addKeyRow(container, listOf("@", "#", "$", "%", "&", "-", "+", "(", ")", "/"), p, rowHeight)
            addKeyRow(container, listOf("؛", "،", "؟", "!", ":", "\"", "'", "_", "=", "€"), p, rowHeight)
        } else if (arabic) {
            // Familiar Arabic 101 key order (top, home, bottom), not alphabetic order.
            addKeyRow(container, "ضصثقفغعهخحجد".map { it.toString() }, p, rowHeight)
            addKeyRow(container, "شسيبلاتنمكط".map { it.toString() }, p, rowHeight)
            addKeyRow(container, listOf("ئ", "ء", "ؤ", "ر", "لا", "ى", "ة", "و", "ز", "ظ"), p, rowHeight)
        } else {
            val first = if (shifted) "QWERTYUIOP" else "qwertyuiop"
            val second = if (shifted) "ASDFGHJKL" else "asdfghjkl"
            val third = if (shifted) "ZXCVBNM" else "zxcvbnm"
            addKeyRow(container, first.map { it.toString() }, p, rowHeight)
            addKeyRow(container, second.map { it.toString() }, p, rowHeight, horizontalInset = 4)
            val bottom = row(rowHeight)
            bottom.addView(actionButton("⇧", p.key, 1.25f) { shifted = !shifted; rebuild() })
            third.forEach { c -> bottom.addView(keyButton(c.toString(), p, 1f)) }
            container.addView(bottom)
        }

        val controls = row(rowHeight)
        controls.addView(actionButton("?123", p.key, 1.15f) { numbers = !numbers; rebuild() })
        controls.addView(actionButton(if (arabic) "،" else ",", p.key, .8f) { commit(if (arabic) "،" else ",") })
        controls.addView(actionButton(if (arabic) "مسافة" else "space", p.key, 3.2f) { commit(" ") })
        controls.addView(actionButton(if (arabic) "؟" else ".", p.key, .8f) { commit(if (arabic) "؟" else ".") })
        controls.addView(actionButton("⌫", p.key, 1.15f) { deleteOne() })
        controls.addView(actionButton("↵", p.accent, 1f) { sendEnter() })
        container.addView(controls)
    }

    private fun toolbarHeight() = if (landscape) (rowHeight + 1).coerceAtMost(28) else (rowHeight + 2).coerceAtMost(46)
    private fun candidateHeight() = if (landscape) 20 else 25
    private fun row(height: Int): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(-1, height).apply {
            setMargins(0, if (landscape) 0 else 1, 0, if (landscape) 0 else 1)
        }
    }

    private fun addKeyRow(parent: LinearLayout, labels: List<String>, p: Palette, height: Int, horizontalInset: Int = 0) {
        val r = row(height)
        if (horizontalInset > 0) {
            r.setPadding((horizontalInset * resources.displayMetrics.density).toInt(), 0, (horizontalInset * resources.displayMetrics.density).toInt(), 0)
        }
        labels.forEach { label -> r.addView(keyButton(label, p, 1f)) }
        parent.addView(r)
    }

    private fun keyButton(label: String, p: Palette, weight: Float): Button = actionButton(label, p.key, weight) { commit(label) }

    private fun actionButton(label: String, color: String, weight: Float, prominent: Boolean = false, click: () -> Unit): Button = Button(this).apply {
        text = label
        val longLabel = label.length > 3
        textSize = when {
            longLabel -> if (landscape) 9.5f else 11f
            landscape -> if (compactKeys) 12f else 14f
            compactKeys -> 15f
            else -> 17f
        }
        setTextColor(Color.parseColor(palettes[paletteIndex % palettes.size].text))
        typeface = Typeface.DEFAULT_BOLD
        isAllCaps = false
        minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
        includeFontPadding = false
        setPadding(0, 0, 0, 0)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(Color.parseColor(color)); cornerRadius = (if (landscape) 7 else 10) * resources.displayMetrics.density
            setStroke((0.7f * resources.displayMetrics.density).toInt().coerceAtLeast(1), Color.parseColor(if (prominent) color else "#33415555"))
        }
        isHapticFeedbackEnabled = true
        setOnClickListener {
            animate().scaleX(.95f).scaleY(.94f).setDuration(55).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(75).start()
            }.start()
            if (getSharedPreferences("typepaste_settings", Context.MODE_PRIVATE).getBoolean("haptic", false)) {
                performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            }
            click()
        }
        setOnLongClickListener {
            val options = alternatives[label] ?: if (label.length == 1 && label[0] in 'ء'..'ي') diacritics else emptyList()
            if (options.isEmpty()) false else {
                val popup = PopupMenu(this@TypePasteIME, this)
                options.forEach { option -> popup.menu.add(option).setOnMenuItemClickListener { commit(option); true } }
                popup.show(); true
            }
        }
        layoutParams = LinearLayout.LayoutParams(0, -1, weight).apply {
            val gap = if (landscape) 1 else 2
            setMargins(gap, 0, gap, 0)
        }
    }

    /** حقول كلمات المرور: لا اقتراحات ولا تعلّم — التزاماً بالخصوصية (المراحل 3 و15). */
    private fun isSensitiveField(): Boolean {
        val ei = currentInputEditorInfo ?: return false
        if ((ei.inputType and EditorInfo.TYPE_MASK_CLASS) != EditorInfo.TYPE_CLASS_TEXT) return false
        return when (ei.inputType and EditorInfo.TYPE_MASK_VARIATION) {
            EditorInfo.TYPE_TEXT_VARIATION_PASSWORD,
            EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            EditorInfo.TYPE_TEXT_VARIATION_EMAIL_PASSWORD -> true
            else -> false
        }
    }

    private fun updateCandidates() {
        val strip = candidateRow ?: return
        strip.removeAllViews()
        if (isSensitiveField()) {
            val lock = TextView(this).apply {
                text = "🔒 حقل محمي — الاقتراحات معطّلة"
                textSize = 10f; setTextColor(Color.parseColor(palettes[paletteIndex % palettes.size].muted)); gravity = Gravity.CENTER
            }
            strip.addView(lock, LinearLayout.LayoutParams(-1, -1))
            return
        }
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        val currentWord = before.takeLastWhile { it.isLetter() || it == '\'' }
        val suggestionsEnabled = getSharedPreferences("typepaste_settings", Context.MODE_PRIVATE).getBoolean("suggestions", true)
        val suggestions = if (!suggestionsEnabled) emptyList() else if (currentWord.isNotEmpty()) {
            dictionary.asSequence().filter { it.startsWith(currentWord, ignoreCase = true) && it != currentWord }
                .distinct().take(3).toList()
        } else emptyList()
        if (suggestions.isEmpty()) {
            val hint = TextView(this).apply {
                text = if (arabic) "عربي" else "English"
                textSize = 10f; setTextColor(Color.parseColor(palettes[paletteIndex].muted)); gravity = Gravity.CENTER
            }
            strip.addView(hint, LinearLayout.LayoutParams(-1, -1))
            return
        }
        val palette = palettes[paletteIndex]
        suggestions.forEach { suggestion ->
            val button = TextView(this).apply {
                text = suggestion; textSize = if (landscape) 10f else 12f
                setTextColor(Color.parseColor(palette.text)); gravity = Gravity.CENTER
                isSingleLine = true; setOnClickListener { replaceCurrentWord(currentWord, suggestion) }
            }
            strip.addView(button, LinearLayout.LayoutParams(0, -1, 1f))
        }
    }

    private fun replaceCurrentWord(old: String, replacement: String) {
        val ic = currentInputConnection ?: return
        if (old.isNotEmpty()) ic.deleteSurroundingText(old.length, 0)
        ic.commitText("$replacement ", 1)
        updateCandidates()
    }

    private fun commit(text: String) {
        val info = currentInputEditorInfo
        if (info != null && (info.inputType and EditorInfo.TYPE_MASK_CLASS) == EditorInfo.TYPE_NULL) return
        currentInputConnection?.commitText(text, 1)
        updateCandidates()
    }

    private fun deleteOne() {
        currentInputConnection?.deleteSurroundingText(1, 0)
        updateCandidates()
    }

    private fun sendEnter() {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_ENTER))
    }

    private fun licenseOrWarn(mode: Mode): LicenseManager.License? {
        val license = LicenseManager.cached(this) ?: run {
            Toast.makeText(this, "افتح TypePaste وتحقق من الترخيص عبر الإنترنت", Toast.LENGTH_SHORT).show()
            return null
        }
        if (!license.allowsPackage(currentInputEditorInfo?.packageName)) {
            Toast.makeText(this, "التطبيق الحالي غير مسموح", Toast.LENGTH_SHORT).show(); return null
        }
        if (!license.allowsMode(mode.id)) { Toast.makeText(this, "هذا النمط غير مسموح", Toast.LENGTH_SHORT).show(); return null }
        if (!license.allowClipboard) { Toast.makeText(this, "قراءة الحافظة غير مسموحة", Toast.LENGTH_SHORT).show(); return null }
        return license
    }

    private fun insertClipboard(mode: Mode) {
        val license = licenseOrWarn(mode) ?: return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        if (text.isNullOrEmpty()) { Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show(); return }
        if (text.length > license.maxChars) { Toast.makeText(this, "النص أطول من الحد المسموح", Toast.LENGTH_SHORT).show(); return }
        val ic = currentInputConnection ?: return
        stopTyping()
        when (mode) {
            Mode.FAST -> ic.commitText(text, 1)
            Mode.HUMAN -> typeGradually(ic, text, 1, 25, 85)
            Mode.SLOW -> typeGradually(ic, text, 4, 120, 200)
        }
    }

    private fun stopTyping() { typingTask?.let(handler::removeCallbacks); typingTask = null }
    private fun typeGradually(ic: InputConnection, text: String, chunk: Int, minDelay: Long, maxDelay: Long) {
        var index = 0
        val task = object : Runnable {
            override fun run() {
                if (index >= text.length) { typingTask = null; return }
                val end = minOf(index + chunk, text.length)
                ic.commitText(text.substring(index, end), 1)
                index = end
                handler.postDelayed(this, Random.nextLong(minDelay, maxDelay))
            }
        }
        typingTask = task
        handler.postDelayed(task, 250)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        rebuild()
        updateCandidates()
        if (LicenseManager.refreshDue(this)) {
            Thread({ LicenseManager.refresh(this) }, "typepaste-license-check").start()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        rebuild()
    }

    override fun onDestroy() { stopTyping(); super.onDestroy() }
}
