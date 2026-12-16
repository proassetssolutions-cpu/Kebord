package com.smartstudy.keyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt

class KeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onKey(key: KeyDef)
        fun onDeleteRepeat()
    }

    var listener: Listener? = null
    var rows: List<List<KeyDef>> = emptyList()
        set(value) { field = value; computeKeys(width, height); invalidate() }

    private data class PlacedKey(val key: KeyDef, val rect: RectF)

    private val placed = ArrayList<PlacedKey>()
    private var pressed: PlacedKey? = null

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val handler = Handler(Looper.getMainLooper())
    private var deleteRepeating = false
    private val repeatRunnable = object : Runnable {
        override fun run() {
            listener?.onDeleteRepeat()
            handler.postDelayed(this, 55)
        }
    }

    init {
        keyPaint.color = 0xFF272C52.toInt()
        keyPaint.style = Paint.Style.FILL
        accentPaint.color = 0xFF3D45C9.toInt()
        accentPaint.style = Paint.Style.FILL
        pressedPaint.color = 0xFF4F46E5.toInt()
        pressedPaint.style = Paint.Style.FILL
        textPaint.color = 0xFFECEFF8.toInt()
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.isFakeBoldText = true
        bgPaint.color = 0xFF14172B.toInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val rowH = dp(46f)
        val h = (rows.size * rowH + dp(10f)).roundToInt()
        setMeasuredDimension(w, h.coerceAtLeast(dp(160f).roundToInt()))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        computeKeys(w, h)
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private fun computeKeys(w: Int, h: Int) {
        placed.clear()
        if (rows.isEmpty() || w == 0) return
        val side = dp(3f)
        val gap = dp(4f)
        val rowH = dp(46f)
        var top = dp(3f)
        for (row in rows) {
            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
            val usable = w - side * 2 - gap * (row.size - 1)
            var left = side
            for (k in row) {
                val kw = usable * (k.weight / totalWeight)
                placed.add(PlacedKey(k, RectF(left, top, left + kw, top + rowH - gap)))
                left += kw + gap
            }
            top += rowH
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val corner = dp(9f)
        for (pk in placed) {
            val paint = when {
                pk === pressed -> pressedPaint
                pk.key.accent -> accentPaint
                else -> keyPaint
            }
            canvas.drawRoundRect(pk.rect, corner, corner, paint)
            textPaint.textSize = if (pk.key.type == KeyType.CHAR) dp(20f) else dp(15f)
            val cx = pk.rect.centerX()
            val cy = pk.rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(pk.key.label, cx, cy, textPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val pk = hit(event.x, event.y) ?: return true
                pressed = pk
                invalidate()
                if (pk.key.type == KeyType.DELETE) {
                    deleteRepeating = true
                    handler.postDelayed(repeatRunnable, 380)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val pk = hit(event.x, event.y)
                if (pk !== pressed && !deleteRepeating) {
                    pressed = pk
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(repeatRunnable)
                val repeatsFired = deleteRepeating
                deleteRepeating = false
                val pk = pressed
                pressed = null
                invalidate()
                if (event.actionMasked == MotionEvent.ACTION_UP && pk != null && hit(event.x, event.y) === pk) {
                    val isDelete = pk.key.type == KeyType.DELETE
                    if (!isDelete || !repeatsFired) listener?.onKey(pk.key)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun hit(x: Float, y: Float): PlacedKey? {
        for (pk in placed) if (pk.rect.contains(x, y)) return pk
        return null
    }
}
