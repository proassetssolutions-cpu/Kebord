package com.example.typepaste

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import kotlin.random.Random

/**
 * TypePaste IME — responsive bilingual keyboard.
 * ALL layout dimensions go through dp() so they map to real dp on every density.
 * Font sizes stay in sp. Keystrokes and suggestions stay on-device.
 */
class TypePasteIME : InputMethodService() {
    private val handler = Handler(Looper.getMainLooper())
    private var typingTask: Runnable? = null
    private var arabic = true
    private var numbers = false
    private var shifted = false
    private var paletteIndex = 0
    private var root: LinearLayout? = null
    private var landscape = false
    private var compactKeys = false
    private var candidateRow: LinearLayout? = null
    private var lastViewW = 0
    private var lastViewH = 0

    // ---- dp system: single source of truth for every dimension ----
    private fun dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpPx(v: Float): Float = v * resources.displayMetrics.density

    private enum class Mode(val id: String) { FAST("FAST"), HUMAN("HUMAN"), SLOW("SLOW") }
    private val palettes = KeyboardThemes.all
    private val dictionary = listOf(
        "السلام", "السلامة", "عليكم", "مرحبا", "أهلا", "شكرا", "من", "إلى", "على", "هذا", "هذه", "ذلك", "الذي", "التي", "كيف", "ماذا", "متى", "أين", "نعم", "لا", "أنا", "أنت", "هو", "هي", "نحن", "هم", "اليوم", "غدا", "الآن", "جيد", "جميل", "ممتاز", "ممكن", "لو", "سمحت", "صباح", "الخير", "مساء", "الله", "يعطيك", "العافية", "بالتوفيق", "إن شاء الله", "شكرا جزيلا", "مرحبا بك", "السلام عليكم",
        "the", "this", "that", "there", "their", "they", "then", "think", "thanks", "hello", "help", "have", "here", "how", "what", "when", "where", "why", "who", "with", "would", "will", "you", "your", "yes", "no", "and", "are", "for", "from", "good", "great", "please", "today", "tomorrow", "time", "text", "type", "keyboard", "paste", "license", "love", "like", "know", "make", "more", "now", "can", "could", "get", "go", "going", "done", "how are you", "thank you", "good morning", "good night"
    )
    private val alternatives = mapOf(
        "ا" to listOf("أ", "إ", "آ", "ٱ", "اَ", "اُ", "اِ", "اّ"),
        "ه" to listOf("ة", "هَ", "هُ", "هِ", "هّ"), "ي" to listOf("ى", "ئ", "يَ", "يُ", "يِ"),
        "و" to listOf("ؤ", "وَ", "وُ", "وِ"), "ء" to listOf("أ", "إ", "ؤ", "ئ"),
        "د" to listOf("ذ", "دَ", "دُ", "دِ"),
        "a" to listOf("á", "à", "ä", "â", "æ"), "e" to listOf("é", "è", "ë", "ê"),
        "i" to listOf("í", "ì", "ï", "î"), "o" to listOf("ó", "ò", "ö", "ô", "ø"), "u" to listOf("ú", "ù", "ü", "û")
    )
    private val diacritics = listOf("َ", "ُ", "ِ", "ّ", "ْ", "ً", "ٌ", "ٍ", "ٰ")

    // Never use the fullscreen extract window: keep the docked keyboard everywhere.
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        rebuild()
        root!!.addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ ->
            val w = r - l; val h = b - t
            if (w > 0 && h > 0 && (Math.abs(w - lastViewW) > dp(8f) || Math.abs(h - lastViewH) > dp(8f))) {
                lastViewW = w; lastViewH = h
                rebuild()
            }
        }
        return root!!
    }

    /** Row heights derived from the real IME window budget; no fixed px anywhere. */
    private fun rebuild() {
        val container = root ?: return
        val dm = resources.displayMetrics
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val screenHdp = dm.heightPixels / dm.density
        val screenWdp = dm.widthPixels / dm.density
        val settings = getSharedPreferences("typepaste_settings", Context.MODE_PRIVATE)
        val oneHand = settings.getBoolean("one_hand", false)
        val suggestionsOn = settings.getBoolean("suggestions", true)
        paletteIndex = settings.getInt("palette_index", 0).coerceIn(0, palettes.lastIndex)
        val p = palettes[paletteIndex]

        // ---- height budget: hard cap = share of the real screen; content never exceeds it ----
        val maxTotalDp = if (landscape) screenHdp * 0.71f else screenHdp * 0.50f
        val toolbarDp = if (landscape) 34f else 42f
        var candidatesDp = if (suggestionsOn) (if (landscape) 22f else 28f) else 0f
        val padDp = 3f
        val gapDp = if (landscape) 1f else 2f
        // Five visible rows in both modes: digits + three letter/symbol rows + controls.
        val rowCount = 5
        fun totalWith(rowDp: Float, candDp: Float): Float =
            toolbarDp + candDp + padDp * 2 + rowDp * rowCount + gapDp * 2 * (rowCount + 1)
        var rowDp = (maxTotalDp - totalWith(0f, candidatesDp)) / rowCount
        val minRowDp = if (landscape) 32f else 44f
        val maxRowDp = if (landscape) 56f else 68f
        rowDp = rowDp.coerceIn(minRowDp, maxRowDp)
        // if the min clamp pushes us over the budget: drop the candidates strip first
        if (totalWith(rowDp, candidatesDp) > maxTotalDp && candidatesDp > 0f) {
            candidatesDp = 0f
            rowDp = ((maxTotalDp - totalWith(0f, 0f)) / rowCount).coerceIn(minRowDp, maxRowDp)
        }
        val rowPx = dp(rowDp)
        val toolbarPx = dp(toolbarDp)
        val gapPx = dp(gapDp)
        val padPx = dp(padDp)

        compactKeys = (screenWdp - if (oneHand) screenWdp * .10f else 0f) / 12f < 25f
        val sidePx = if (oneHand) (dm.widthPixels * .10f).toInt() else dp(3f)

        candidateRow = null
        container.removeAllViews()
        container.background = if (settings.getInt("background_style", 0) == 0) {
            GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor(p.bg), Color.parseColor(p.bgEnd)))
        } else {
            android.graphics.drawable.ColorDrawable(Color.parseColor(p.bg))
        }
        container.setPadding(sidePx, padPx, dp(3f), padPx)

        // ---- toolbar ----
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(-1, toolbarPx).apply { setMargins(0, gapPx, 0, gapPx) }
        }
        top.addView(toolButton("لصق", p.accent, 1.08f, prominent = true, rowPx = toolbarPx) { insertClipboard(Mode.FAST) })
        top.addView(toolButton("بشري", p.key, .86f, rowPx = toolbarPx) { insertClipboard(Mode.HUMAN) })
        top.addView(toolButton("بطيء", p.key, .86f, rowPx = toolbarPx) { insertClipboard(Mode.SLOW) })
        top.addView(toolButton("نسخ", p.key, .78f, rowPx = toolbarPx) { copyEditorText() })
        top.addView(toolButton(if (numbers) "أبج" else "رموز", p.key, .92f, rowPx = toolbarPx) { numbers = !numbers; rebuild() })
        top.addView(toolButton("نص", p.key, .78f, rowPx = toolbarPx) { insertClipboard(Mode.FAST, plainOnly = true) }.apply {
            contentDescription = "لصق كنص عادي دون تنسيق المصدر"
        })
        top.addView(toolButton("منسق", p.accent, .9f, rowPx = toolbarPx) { pasteFormattedClipboard() }.apply {
            contentDescription = "لصق النص المنسق من المحرر"
        })
        container.addView(top)

        // ---- candidates ----
        if (candidatesDp > 0f) {
            val candidates = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(-1, dp(candidatesDp)).apply { setMargins(0, gapPx, 0, gapPx) }
            }
            candidateRow = candidates
            container.addView(candidates)
        }

        // Keep the complete digit row visible in both letter and symbol modes.
        val digitRow = (if (arabic) "١٢٣٤٥٦٧٨٩٠" else "1234567890").map { it.toString() }
        val symbolRows = listOf(
            listOf("@", "#", "$", "%", "&", "-", "+", "(", ")", "/"),
            listOf("؛", "،", "؟", "!", ":", "\"", "'", "_", "=", "€"),
            listOf("<", ">", "[", "]", "{", "}", "\\", "|", "~", "=")
        )
        val letterRows: List<List<String>> = if (arabic) {
            listOf(
                "ضصثقفغعهخحجد".map { it.toString() },
                "شسيبلاتنمكط".map { it.toString() },
                listOf("ئ", "ء", "ؤ", "ر", "ذ", "لا", "ى", "ة", "و", "ز", "ظ")
            )
        } else {
            val first = if (shifted) "QWERTYUIOP" else "qwertyuiop"
            val second = if (shifted) "ASDFGHJKL" else "asdfghjkl"
            val third = if (shifted) "ZXCVBNM" else "zxcvbnm"
            listOf(first.map { it.toString() }, second.map { it.toString() }, third.map { it.toString() })
        }
        val keyRows = listOf(digitRow) + if (numbers) symbolRows else letterRows
        keyRows.forEachIndexed { idx, labels ->
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(-1, rowPx).apply { setMargins(0, gapPx, 0, gapPx) }
                if (idx == 2 && !numbers) setPadding(dp(2f), 0, dp(2f), 0)
            }
            labels.forEach { label -> rowView.addView(keyButton(label, p, rowPx)) }
            container.addView(rowView)
        }

        // ---- control row ----
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(-1, rowPx).apply { setMargins(0, gapPx, 0, gapPx) }
        }
        if (!numbers && !arabic) {
            controls.addView(toolButton(if (shifted) "⇧" else "⇧", p.key, 1.25f, rowPx = rowPx) { shifted = !shifted; rebuild() })
        }
        controls.addView(toolButton(if (numbers) "أبج" else "?123", p.key, 1.15f, rowPx = rowPx) { numbers = !numbers; rebuild() })
        controls.addView(toolButton("😊", p.key, .78f, rowPx = rowPx) { showEmojiPicker() })
        controls.addView(toolButton(if (arabic) "،" else ",", p.key, .8f, rowPx = rowPx) { commit(if (arabic) "،" else ",") })
        controls.addView(toolButton(
            if (arabic) "مسافة · اسحب ↔" else "space · swipe ↔", p.key, 3.2f, rowPx = rowPx,
            onSwipe = { distance -> setLanguage(isArabic = distance > 0f) }
        ) { commit(" ") })
        controls.addView(toolButton(if (arabic) "؟" else ".", p.key, .8f, rowPx = rowPx) { commit(if (arabic) "؟" else ".") })
        controls.addView(toolButton("⌫", p.key, 1.15f, rowPx = rowPx, repeat = true) { deleteOne() })
        controls.addView(toolButton("↵", p.accent, 1f, rowPx = rowPx) { sendEnter() })
        container.addView(controls)

        updateCandidates()
    }

    private fun prefs() = getSharedPreferences("typepaste_settings", Context.MODE_PRIVATE)

    private fun setLanguage(isArabic: Boolean) {
        if (arabic == isArabic) return
        arabic = isArabic
        shifted = false
        rebuild()
    }

    /** A brief, deliberately low-intensity device vibration; falls back to Android key haptics. */
    private fun performKeyFeedback(view: View) {
        if (!prefs().getBoolean("haptic", true)) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        try {
            if (vibrator?.hasVibrator() == true) {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> vibrator.vibrate(VibrationEffect.createOneShot(10, 32))
                    else -> {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(10)
                    }
                }
            } else {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            }
        } catch (_: RuntimeException) {
            view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    /** Copies the selected text, or the surrounding editor text when there is no selection. */
    private fun copyEditorText() {
        if (isSensitiveField()) {
            Toast.makeText(this, "النسخ معطّل في حقل كلمة المرور", Toast.LENGTH_SHORT).show()
            return
        }
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        val text = if (!selected.isNullOrEmpty()) selected else {
            ic.getTextBeforeCursor(100_000, 0)?.toString().orEmpty() +
                ic.getTextAfterCursor(100_000, 0)?.toString().orEmpty()
        }
        if (text.isEmpty()) {
            Toast.makeText(this, "لا يوجد نص لنسخه", Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Keyboard Pro", text))
        Toast.makeText(this, "تم نسخ النص", Toast.LENGTH_SHORT).show()
    }

    private fun showEmojiPicker() {
        val anchor = root ?: return
        val popup = PopupMenu(this, anchor)
        listOf("😀", "😂", "🥰", "😍", "😊", "😭", "😎", "🙏", "👍", "❤️", "🔥", "🎉", "✅", "✨", "🌹", "🤍")
            .forEach { emoji -> popup.menu.add(emoji).setOnMenuItemClickListener { commit(emoji); true } }
        popup.show()
    }

    /** Character key: label sized in sp from row height, padding/margins in dp, never clips Arabic. */
    private fun keyButton(label: String, p: KeyboardThemes.Palette, rowPx: Int): Button =
        toolButton(label, p.key, 1f, rowPx = rowPx, keyFont = true) { commit(label) }.apply {
            // Never show "…" on narrow screens or large font settings: one line, no ellipsis,
            // and shrink the glyph until it fits the key width (original size kept in tag).
            maxLines = 1
            isSingleLine = true
            ellipsize = null
            addOnLayoutChangeListener { v, l, _, r, _, _, _, _, _ ->
                val b = v as Button
                val original = (b.tag as? Float) ?: b.textSize.also { b.tag = it }
                val avail = (r - l - b.paddingLeft - b.paddingRight).toFloat()
                if (avail <= 0f) return@addOnLayoutChangeListener
                val minPx = 7f * resources.displayMetrics.scaledDensity
                var size = original
                b.paint.textSize = size
                while (size > minPx && b.paint.measureText(label) > avail) {
                    size -= 0.5f
                    b.paint.textSize = size
                }
                if (size != b.textSize) b.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            }
        }

    private fun toolButton(
        label: String,
        color: String,
        weight: Float,
        rowPx: Int,
        prominent: Boolean = false,
        keyFont: Boolean = false,
        repeat: Boolean = false,
        onSwipe: ((Float) -> Unit)? = null,
        click: () -> Unit
    ): Button = Button(this).apply {
        text = label
        val rowDp = rowPx / resources.displayMetrics.density
        textSize = when {
            keyFont && label.length <= 2 -> (rowDp * 0.38f).coerceIn(12f, 24f)
            keyFont -> (rowDp * 0.32f).coerceIn(11f, 20f)
            label.length > 3 -> (rowDp * 0.26f).coerceIn(9f, 15f)
            else -> (rowDp * 0.32f).coerceIn(10f, 18f)
        }
        setTextColor(Color.parseColor(palettes[paletteIndex % palettes.size].text))
        typeface = Typeface.DEFAULT_BOLD
        isAllCaps = false
        minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
        includeFontPadding = true          // never clip Arabic dots / diacritics
        stateListAnimator = null           // keep touch feedback immediate, without delayed elevation animation
        setPadding(dp(1f), dp(1f), dp(1f), dp(1f))
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(Color.parseColor(color))
            val keyRowDp = rowPx / resources.displayMetrics.density
            cornerRadius = when (prefs().getInt("button_style", 1)) {
                0 -> dpPx(keyRowDp * 0.46f) // soft capsule
                2 -> dpPx(4f)                // compact square
                else -> dpPx(if (landscape) 7f else 12f) // rounded
            }
            setStroke(dp(0.7f).coerceAtLeast(1), Color.parseColor(if (prominent) color else "#33415555"))
        }
        isHapticFeedbackEnabled = true
        var repeatFired = false
        val repeatRunnable = object : Runnable {
            override fun run() { repeatFired = true; click(); postDelayed(this, 70) }
        }
        setOnClickListener {
            animate().scaleX(.96f).scaleY(.96f).setDuration(38).withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(52).start()
            }.start()
            performKeyFeedback(this)
            if (prefs().getBoolean("key_sound", false)) playSoundEffect(SoundEffectConstants.CLICK)
            if (!repeatFired) click()
            repeatFired = false
        }
        if (repeat) {
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { repeatFired = false; v.postDelayed(repeatRunnable, 400) }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.removeCallbacks(repeatRunnable)
                        if (repeatFired) v.performClick().also { repeatFired = false }
                    }
                }
                false
            }
        } else if (onSwipe != null) {
            var startX = 0f
            var startY = 0f
            var swiped = false
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { startX = event.x; startY = event.y; swiped = false; true }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - startX
                        val dy = event.y - startY
                        if (kotlin.math.abs(dx) >= dp(36f) && kotlin.math.abs(dx) > kotlin.math.abs(dy)) swiped = true
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val dx = event.x - startX
                        val dy = event.y - startY
                        if (swiped || (kotlin.math.abs(dx) >= dp(36f) && kotlin.math.abs(dx) > kotlin.math.abs(dy))) {
                            onSwipe.invoke(dx)
                            performKeyFeedback(v)
                        } else {
                            v.performClick() // an ordinary tap still enters a space
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> true
                    else -> true
                }
            }
        }
        setOnLongClickListener {
            if (label == "⌫") {
                deleteWord(); true
            } else {
                val options = alternatives[label] ?: if (label.length == 1 && label[0] in 'ء'..'ي') diacritics else emptyList()
                if (options.isEmpty()) false else {
                    val popup = PopupMenu(this@TypePasteIME, this)
                    options.forEach { option -> popup.menu.add(option).setOnMenuItemClickListener { commit(option); true } }
                    popup.show(); true
                }
            }
        }
        layoutParams = LinearLayout.LayoutParams(0, -1, weight).apply {
            setMargins(dp(if (landscape) 0.35f else 0.7f), 0, dp(if (landscape) 0.35f else 0.7f), 0)
        }
    }

    // ---------------- suggestions ----------------

    private fun isSensitiveField(): Boolean {
        val ei = currentInputEditorInfo ?: return false
        if ((ei.inputType and EditorInfo.TYPE_MASK_CLASS) != EditorInfo.TYPE_CLASS_TEXT) return false
        return when (ei.inputType and EditorInfo.TYPE_MASK_VARIATION) {
            EditorInfo.TYPE_TEXT_VARIATION_PASSWORD,
            EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD -> true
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
        val suggestionsEnabled = prefs().getBoolean("suggestions", true)
        val suggestions = if (!suggestionsEnabled) emptyList() else if (currentWord.isNotEmpty()) {
            dictionary.asSequence().filter { it.startsWith(currentWord, ignoreCase = true) && it != currentWord }
                .distinct().take(3).toList()
        } else emptyList()
        if (suggestions.isEmpty()) {
            val hint = TextView(this).apply {
                text = if (arabic) "عربي" else "English"
                textSize = 10f; setTextColor(Color.parseColor(palettes[paletteIndex % palettes.size].muted)); gravity = Gravity.CENTER
            }
            strip.addView(hint, LinearLayout.LayoutParams(-1, -1))
            return
        }
        val palette = palettes[paletteIndex % palettes.size]
        suggestions.forEach { suggestion ->
            val button = TextView(this).apply {
                text = suggestion; textSize = if (landscape) 10f else 12f
                setTextColor(Color.parseColor(palette.text)); gravity = Gravity.CENTER
                isSingleLine = true; setOnClickListener {
                    performKeyFeedback(this)
                    replaceCurrentWord(currentWord, suggestion)
                }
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

    // ---------------- text operations ----------------

    private fun commit(text: String) {
        val ic = currentInputConnection ?: return
        val ok = ic.commitText(text, 1)
        if (!ok) Toast.makeText(this, "هذا الحقل يرفض الإدخال", Toast.LENGTH_SHORT).show()
        updateCandidates()
    }

    /** Delete one letter together with any Arabic diacritics attached to it. */
    private fun deleteOne() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(6, 0)?.toString().orEmpty()
        if (before.isEmpty()) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); return }
        var extra = 0
        var i = before.length - 1
        while (i >= 0 && Character.getType(before[i]) == Character.NON_SPACING_MARK.toInt()) { extra++; i-- }
        val ok = ic.deleteSurroundingText(1 + extra, 0)
        if (!ok) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        updateCandidates()
    }

    private fun deleteWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
        val wordLen = before.length - before.trimEnd { it.isLetterOrDigit() || it in 'ء'..'ي' }.length
        if (wordLen > 0) ic.deleteSurroundingText(wordLen, 0) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        updateCandidates()
    }

    private fun sendEnter() {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    // ---------------- licensed clipboard paste ----------------

    private fun licenseOrWarn(mode: Mode): LicenseManager.License? {
        val license = LicenseManager.cached(this) ?: run {
            Toast.makeText(this, "افتح كيبورد برو وأدخل ترخيصاً لهذا الجهاز", Toast.LENGTH_SHORT).show()
            return null
        }
        if (!license.allowsPackage(currentInputEditorInfo?.packageName)) {
            Toast.makeText(this, "التطبيق الحالي غير مسموح", Toast.LENGTH_SHORT).show(); return null
        }
        if (!license.allowsMode(mode.id)) { Toast.makeText(this, "هذا النمط غير مسموح", Toast.LENGTH_SHORT).show(); return null }
        if (!license.allowClipboard) { Toast.makeText(this, "قراءة الحافظة غير مسموحة", Toast.LENGTH_SHORT).show(); return null }
        return license
    }

    /** Requests the target editor's own Paste action so it can consume HTML styling from the clipboard. */
    private fun pasteFormattedClipboard() {
        if (licenseOrWarn(Mode.FAST) == null) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        if (!cm.hasPrimaryClip()) {
            Toast.makeText(this, "انسخ النص المنسق من صفحة المحرر أولاً", Toast.LENGTH_SHORT).show()
            return
        }
        val ic = currentInputConnection ?: return
        val handled = ic.performContextMenuAction(android.R.id.paste)
        if (handled) {
            Toast.makeText(this, "تم اللصق؛ يعتمد ظهور Arial والتنسيق على دعم التطبيق", Toast.LENGTH_SHORT).show()
            updateCandidates()
        } else {
            Toast.makeText(this, "استخدم خيار «لصق» من قائمة التطبيق؛ هذا الحقل لا يدعم اللصق المنسق", Toast.LENGTH_LONG).show()
        }
    }

    private fun insertClipboard(mode: Mode, plainOnly: Boolean = false) {
        if (licenseOrWarn(mode) == null) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        val text = copied?.let { if (plainOnly) normalizePlainText(it) else it }
        if (text.isNullOrEmpty()) { Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show(); return }
        val ic = currentInputConnection ?: return
        stopTyping()
        if (plainOnly) ic.finishComposingText()
        when (mode) {
            Mode.FAST -> {
                ic.commitText(text, 1)
                Toast.makeText(this, if (plainOnly) "تم اللصق كنص عادي" else "تم اللصق", Toast.LENGTH_SHORT).show()
            }
            Mode.HUMAN -> typeGradually(ic, text, 1, 25, 85)
            Mode.SLOW -> typeGradually(ic, text, 4, 120, 200)
        }
    }

    /** Preserve Arabic code points exactly; only convert platform line endings/NBSP. */
    private fun normalizePlainText(source: String): String =
        source.replace("\r\n", "\n").replace('\r', '\n').replace('\u00A0', ' ')

    private fun stopTyping() { typingTask?.let(handler::removeCallbacks); typingTask = null }
    private fun typeGradually(ic: InputConnection, text: String, chunk: Int, minDelay: Long, maxDelay: Long) {
        // Work by Unicode code point, not UTF-16 code unit, so emoji/supplementary characters never split.
        val codePoints = text.codePoints().toArray()
        var index = 0
        val task = object : Runnable {
            override fun run() {
                if (index >= codePoints.size) { typingTask = null; Toast.makeText(this@TypePasteIME, "اكتمل الإدراج", Toast.LENGTH_SHORT).show(); return }
                val end = minOf(index + chunk, codePoints.size)
                ic.commitText(String(codePoints, index, end - index), 1)
                index = end
                handler.postDelayed(this, Random.nextLong(minDelay, maxDelay))
            }
        }
        typingTask = task
        handler.postDelayed(task, 250)
    }

    // ---------------- lifecycle ----------------

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        rebuild()
        updateCandidates()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        rebuild()
    }

    override fun onDestroy() { stopTyping(); super.onDestroy() }
}
