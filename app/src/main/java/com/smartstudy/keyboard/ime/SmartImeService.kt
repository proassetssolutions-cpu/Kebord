package com.smartstudy.keyboard.ime

import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.smartstudy.keyboard.App
import com.smartstudy.keyboard.core.GradualInputSession
import com.smartstudy.keyboard.data.ClipItem
import com.smartstudy.keyboard.data.SettingsStore
import com.smartstudy.keyboard.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SmartImeService : InputMethodService(), KeyboardView.Listener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var keyboardView: KeyboardView
    private lateinit var statusText: TextView
    private lateinit var langBtn: TextView
    private lateinit var clipBtn: TextView
    private lateinit var clipPanel: LinearLayout
    private lateinit var clipList: RecyclerView
    private lateinit var filterText: TextView
    private lateinit var gradualStrip: LinearLayout
    private lateinit var gradualStatus: TextView
    private lateinit var gradualProgress: ProgressBar
    private lateinit var pauseBtn: TextView
    private lateinit var clipAdapter: ClipPanelAdapter

    private var langAr = true
    private var shiftOn = false
    private var mode = LayoutMode.LETTERS
    private var clipOpen = false
    private var filterQuery = ""

    private var gradualSession: GradualInputSession? = null
    private var gradualJob: Job? = null
    private var speedLevel = 3
    private var chunkSize = 1

    private val repo get() = (application as App).repository
    private val settings get() = (application as App).settings

    override fun onEvaluateFullscreenMode() = false

    override fun onCreateInputView(): View {
        val d = resources.displayMetrics.density
        scope.launch {
            speedLevel = settings.currentSpeedLevel()
            chunkSize = settings.currentChunkSize()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF14172B.toInt())
        }

        // ---- tool strip ----
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * d).toInt(), (6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt())
            setBackgroundColor(0xFF0F1223.toInt())
        }
        fun tool(txt: String): TextView = TextView(this).apply {
            text = txt
            setTextColor(0xFFECEFF8.toInt())
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
        }
        clipBtn = tool("📋 الحافظة")
        val pasteBtn = tool("📥 لصق")
        langBtn = tool("EN ⇄ ع")
        val settingsBtn = tool("⚙")
        settingsBtn.setOnClickListener { openManager() }
        statusText = tool("").apply { gravity = Gravity.START; setTextColor(0xFF9AA2C8.toInt()) }
        tools.addView(clipBtn)
        tools.addView(pasteBtn)
        tools.addView(langBtn)
        tools.addView(settingsBtn)
        tools.addView(statusText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(tools)

        // ---- gradual input strip ----
        gradualStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            setBackgroundColor(0xFF1D2140.toInt())
        }
        gradualStatus = TextView(this).apply {
            setTextColor(0xFFF0B429.toInt())
            textSize = 11f
        }
        gradualProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
        }
        pauseBtn = tool("⏸").apply { setTextColor(0xFF9AA2C8.toInt()) }
        val stopBtn = tool("⏹").apply { setTextColor(0xFFEF4444.toInt()) }
        val fasterBtn = tool("⚡").apply { setTextColor(0xFF22C55E.toInt()) }
        val slowerBtn = tool("🐢").apply { setTextColor(0xFF9AA2C8.toInt()) }
        gradualStrip.addView(gradualStatus, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f))
        gradualStrip.addView(gradualProgress, LinearLayout.LayoutParams(0, (10 * d).toInt(), 1f))
        gradualStrip.addView(pauseBtn)
        gradualStrip.addView(stopBtn)
        gradualStrip.addView(slowerBtn)
        gradualStrip.addView(fasterBtn)
        root.addView(gradualStrip)
        pauseBtn.setOnClickListener { togglePause() }
        stopBtn.setOnClickListener { stopGradual("تم الإيقاف") }
        fasterBtn.setOnClickListener { changeSpeed(+1) }
        slowerBtn.setOnClickListener { changeSpeed(-1) }

        // ---- clip panel ----
        clipPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(0xFF0F1223.toInt())
        }
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (2 * d).toInt())
        }
        filterText = TextView(this).apply {
            setTextColor(0xFFECEFF8.toInt())
            textSize = 12f
            text = "🔍 اكتب للبحث داخل المحفوظات"
        }
        val saveClipBtn = tool("➕ حفظ الحالي")
        val clearFilter = tool("✕ مسح البحث")
        val closeClip = tool("▲ إغلاق")
        filterRow.addView(filterText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        filterRow.addView(saveClipBtn)
        filterRow.addView(clearFilter)
        filterRow.addView(closeClip)
        clipPanel.addView(filterRow)

        clipList = RecyclerView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (168 * d).toInt())
            setBackgroundColor(0xFF0F1223.toInt())
        }
        clipAdapter = ClipPanelAdapter(
            onInsert = { item -> insertFull(item) },
            onGradual = { item -> startGradual(item) },
            onPin = { item -> togglePin(item) }
        )
        clipList.layoutManager = LinearLayoutManager(this)
        clipList.adapter = clipAdapter
        clipPanel.addView(clipList)
        val hint = TextView(this).apply {
            setTextColor(0xFF5C6B99.toInt())
            textSize = 10f
            gravity = Gravity.CENTER
            text = "اضغط النص لإدراجه · ضغطة مطولة أو ▶ للإدخال التدريجي · ★ للتثبيت · اكتب للتصفية"
            setPadding(0, (2 * d).toInt(), 0, (6 * d).toInt())
        }
        clipPanel.addView(hint)
        root.addView(clipPanel)

        clearFilter.setOnClickListener {
            filterQuery = ""
            filterText.text = "🔍 اكتب للبحث داخل المحفوظات"
            refreshClips()
        }
        pasteBtn.setOnClickListener { pasteFromSystem() }
        saveClipBtn.setOnClickListener { saveSystemClip() }
        closeClip.setOnClickListener { toggleClipPanel() }

        // ---- keyboard ----
        keyboardView = KeyboardView(this).apply { listener = this@SmartImeService }
        root.addView(keyboardView)
        reloadLayout()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        statusText.text = ""
        shiftOn = false
        reloadLayout()
        if (clipOpen) refreshClips()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopGradual(null)
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // ---------------- keyboard events ----------------

    override fun onKey(key: KeyDef) {
        if (clipOpen && filterModeFor(key)) {
            handleFilterKey(key)
            return
        }
        val ic = currentInputConnection ?: run {
            statusText.text = "لا توجد خانة كتابة نشطة"
            return
        }
        when (key.type) {
            KeyType.CHAR -> {
                val text = if (shiftOn && !langAr) key.text.uppercase() else key.text
                commit(ic, text)
                if (shiftOn && !langAr) { shiftOn = false; reloadLayout() }
            }
            KeyType.SPACE -> commit(ic, " ")
            KeyType.DELETE -> deleteChar(ic)
            KeyType.ENTER -> handleEnter(ic)
            KeyType.SHIFT -> { shiftOn = !shiftOn; reloadLayout() }
            KeyType.LANG -> {
                langAr = !langAr
                shiftOn = false
                mode = LayoutMode.LETTERS
                reloadLayout()
            }
            KeyType.SYMBOLS -> {
                mode = if (mode == LayoutMode.SYMBOLS) LayoutMode.LETTERS else LayoutMode.SYMBOLS
                reloadLayout()
            }
            KeyType.CLIP -> toggleClipPanel()
        }
    }

    override fun onDeleteRepeat() {
        if (clipOpen && filterQuery.isNotEmpty()) {
            filterQuery = filterQuery.dropLast(1)
            updateFilterLabel()
            refreshClips()
            return
        }
        currentInputConnection?.let { deleteChar(it) }
    }

    private fun filterModeFor(key: KeyDef): Boolean =
        key.type == KeyType.CHAR || (key.type == KeyType.DELETE)

    private fun handleFilterKey(key: KeyDef) {
        when (key.type) {
            KeyType.CHAR -> {
                filterQuery += if (shiftOn && !langAr) key.text.uppercase() else key.text
                updateFilterLabel()
                refreshClips()
            }
            KeyType.DELETE -> {
                filterQuery = filterQuery.dropLast(1)
                updateFilterLabel()
                refreshClips()
            }
            else -> Unit
        }
    }

    private fun updateFilterLabel() {
        filterText.text = if (filterQuery.isEmpty()) "🔍 اكتب للبحث داخل المحفوظات" else "🔍 $filterQuery"
    }

    private fun commit(ic: InputConnection, text: String): Boolean {
        val ok = ic.commitText(text, 1)
        if (!ok) statusText.text = "⚠ هذا الحقل يرفض الإدخال"
        return ok
    }

    private fun deleteChar(ic: InputConnection) {
        val ok = ic.deleteSurroundingText(1, 0)
        if (!ok) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    }

    private fun handleEnter(ic: InputConnection) {
        val ei = currentInputEditorInfo
        val action = ei?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        when (action) {
            EditorInfo.IME_ACTION_NONE, EditorInfo.IME_ACTION_UNSPECIFIED -> {
                val cls = (ei?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
                val multiLine = cls == InputType.TYPE_CLASS_TEXT &&
                    ((ei.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) ||
                    cls == InputType.TYPE_NULL
                if (multiLine) commit(ic, "\n") else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
            else -> ic.performEditorAction(action)
        }
    }

    private fun reloadLayout() {
        if (!::keyboardView.isInitialized) return
        keyboardView.rows = KeyboardLayouts.rows(mode, langAr, shiftOn)
        langBtn.text = if (langAr) "EN ⇄ ع" else "ع ⇄ EN"
    }

    // ---------------- clip panel ----------------

    private fun toggleClipPanel() {
        clipOpen = !clipOpen
        clipPanel.visibility = if (clipOpen) View.VISIBLE else View.GONE
        clipBtn.text = if (clipOpen) "⌨ لوحة المفاتيح" else "📋 الحافظة"
        if (clipOpen) refreshClips()
    }

    private fun refreshClips() {
        scope.launch {
            val items = repo.observeClips(filterQuery).first()
            clipAdapter.submit(items)
        }
    }

    @Suppress("DEPRECATION")
    private fun systemClipText(): String? {
        val cm = getSystemService(ClipboardManager::class.java) ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val item = clip.getItemAt(0)
        val text = item.text?.toString() ?: item.coerceToText(this)?.toString()
        return if (text.isNullOrBlank()) null else text
    }

    private fun pasteFromSystem() {
        val ic = currentInputConnection
        if (ic == null) {
            statusText.text = "⚠ لا توجد خانة كتابة نشطة"
            return
        }
        val text = systemClipText()
        if (text == null) {
            statusText.text = "⚠ الحافظة فارغة — انسخ نصاً أولاً"
            return
        }
        val ok = ic.commitText(text, 1)
        statusText.text = if (ok) "✓ تم اللصق (بكتابة مباشرة — يعمل حتى حيث يُمنع اللصق)"
            else "⚠ هذا الحقل يرفض الإدخال"
    }

    private fun saveSystemClip() {
        val text = systemClipText()
        if (text == null) {
            statusText.text = "⚠ الحافظة فارغة — انسخ نصاً أولاً"
            return
        }
        scope.launch {
            repo.save(content = text)
            refreshClips()
            statusText.text = "✓ تم الحفظ في المحفوظات"
        }
    }

    private fun insertFull(item: ClipItem) {
        val ic = currentInputConnection
        if (ic == null) {
            statusText.text = "⚠ لا توجد خانة كتابة نشطة"
            return
        }
        val ok = ic.commitText(item.content, 1)
        statusText.text = if (ok) "✓ تم الإدراج" else "⚠ هذا الحقل يرفض الإدخال"
        if (ok) scope.launch { repo.touch(item.id) }
    }

    private fun togglePin(item: ClipItem) {
        scope.launch {
            repo.setPinned(item.id, !item.pinned)
            refreshClips()
        }
    }

    // ---------------- gradual input ----------------

    private fun startGradual(item: ClipItem) {
        val ic = currentInputConnection
        if (ic == null) {
            statusText.text = "⚠ افتح خانة كتابة أولاً"
            return
        }
        gradualJob?.cancel()
        val session = GradualInputSession(item.content, chunkSize, SettingsStore.delayForLevel(speedLevel))
        gradualSession = session
        gradualStrip.visibility = View.VISIBLE
        pauseBtn.text = "⏸"
        gradualStatus.text = "الإدخال التدريجي…"
        scope.launch { repo.touch(item.id) }
        gradualJob = scope.launch {
            while (!session.isDone) {
                when (session.state) {
                    GradualInputSession.State.PAUSED -> { /* idle */ }
                    GradualInputSession.State.RUNNING -> {
                        val chunk = session.next()
                        if (chunk == null) break
                        val conn = currentInputConnection
                        if (conn == null) {
                            session.stop()
                            gradualStatus.text = "⚠ انقطع الاتصال بخانة الكتابة"
                            break
                        }
                        val ok = conn.commitText(chunk, 1)
                        if (!ok) {
                            session.stop()
                            gradualStatus.text = "⚠ هذا الحقل يرفض الإدخال"
                            break
                        }
                        gradualProgress.progress = (session.progress() * 100).toInt()
                    }
                    else -> break
                }
                if (!session.isDone) delay(session.delayMs)
            }
            if (session.state == GradualInputSession.State.FINISHED) {
                gradualStatus.text = "✓ اكتمل الإدراج التدريجي"
                delay(1200)
                gradualStrip.visibility = View.GONE
            }
            gradualSession = null
        }
    }

    private fun togglePause() {
        val s = gradualSession ?: return
        if (s.state == GradualInputSession.State.RUNNING) {
            s.pause()
            pauseBtn.text = "▶"
            gradualStatus.text = "⏸ متوقف مؤقتاً"
        } else if (s.state == GradualInputSession.State.PAUSED) {
            s.resume()
            pauseBtn.text = "⏸"
            gradualStatus.text = "الإدخال التدريجي…"
        }
    }

    private fun stopGradual(message: String?) {
        gradualJob?.cancel()
        gradualJob = null
        gradualSession?.stop()
        gradualSession = null
        gradualStrip.visibility = View.GONE
        if (message != null) statusText.text = message
    }

    private fun changeSpeed(delta: Int) {
        speedLevel = (speedLevel + delta).coerceIn(SettingsStore.MIN_SPEED, SettingsStore.MAX_SPEED)
        scope.launch { settings.setSpeedLevel(speedLevel) }
        gradualSession?.let { s ->
            if (s.state == GradualInputSession.State.RUNNING || s.state == GradualInputSession.State.PAUSED) {
                gradualStatus.text = "السرعة: مستوى $speedLevel/5"
            }
        }
    }

    // settings button in tool strip opens the manager app
    override fun onWindowShown() {
        super.onWindowShown()
    }

    fun openManager() {
        val i = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(i)
    }
}
