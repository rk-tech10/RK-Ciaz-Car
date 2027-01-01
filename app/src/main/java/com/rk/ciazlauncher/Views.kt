package com.rk.ciazlauncher

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import kotlin.math.*

class SpeedometerView(c: Context, a: AttributeSet?) : View(c, a) {
    private var shown = 0f
    private var anim: android.animation.ValueAnimator? = null
    var speed = 0f
        set(v) {
            if (v == field) return
            field = v
            anim?.cancel()
            anim = android.animation.ValueAnimator.ofFloat(shown, v).apply {
                duration = 900
                addUpdateListener { shown = it.animatedValue as Float; invalidate() }
                start()
            }
        }
     var max = 220; var unit = "km/h"; var locked = false
    var gauge = 0; var numColor = 0
    var accent = Color.CYAN; var fg = Color.WHITE
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val digits = Typeface.createFromAsset(c.assets, "fonts/rajdhani.ttf")

    override fun onDraw(cv: Canvas) {
        val x = width / 2f
        val kmh = if (unit == "mph") shown * 1.609f else shown
        val num = if (numColor != 0) numColor else if (kmh < 60) Color.rgb(0, 255, 170)
            else if (kmh < 100) Color.rgb(255, 196, 0) else Color.rgb(255, 40, 90)
        val label = if (gauge != 0) gauge else accent
        p.textAlign = Paint.Align.CENTER; p.typeface = digits; p.isFakeBoldText = true
        p.textSize = 100f
        val size = min(100f * width * 0.9f / p.measureText("000"), height * 0.72f)
        p.textSize = size
        val base = height / 2f + size * 0.28f
        val text = "${shown.roundToInt()}"
        p.color = num
        p.style = Paint.Style.STROKE
        for ((w, al) in listOf(0.09f to 30, 0.05f to 70)) {
            p.strokeWidth = size * w; p.alpha = al
            cv.drawText(text, x, base, p)
        }
        p.style = Paint.Style.FILL; p.alpha = 255
        p.setShadowLayer(size * 0.12f, 0f, 0f, num)
        cv.drawText(text, x, base, p)
        p.clearShadowLayer()
        if (fg == Color.BLACK) {
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = fg
            cv.drawText(text, x, base, p)
            p.style = Paint.Style.FILL
        }
        p.color = if (fg == Color.BLACK) fg else label
        p.textSize = size * 0.2f
        cv.drawText(unit.uppercase(), x, min(base + size * 0.27f, height * 0.9f), p)
        p.color = if (locked) Color.rgb(40, 220, 120) else Color.GRAY
        p.textSize = size * 0.13f
        cv.drawText(if (locked) "● GPS" else "○ SEARCHING GPS", x, kotlin.math.max(height * 0.1f, p.textSize), p)
    }
}

class AnalogClockView(c: Context, a: AttributeSet?) : View(c, a) {
    var accent = Color.CYAN; var fg = Color.WHITE
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val tick = object : Runnable {
        override fun run() { invalidate(); postDelayed(this, 1000) }
    }

    override fun onVisibilityAggregated(visible: Boolean) {
        super.onVisibilityAggregated(visible)
        removeCallbacks(tick)
        if (visible) post(tick)
    }

    override fun onDraw(cv: Canvas) {
        val x = width / 2f; val y = height / 2f; val r = min(x, y) * 0.92f
        val now = Calendar.getInstance()
        val m = now.get(Calendar.MINUTE); val s = now.get(Calendar.SECOND)
        p.color = fg
        for (i in 0 until 12) hand(cv, x, y, i * 30f, r * 0.86f, r, 3f)
        hand(cv, x, y, now.get(Calendar.HOUR) * 30f + m / 2f, 0f, r * 0.5f, 7f)
        hand(cv, x, y, m * 6f, 0f, r * 0.75f, 5f)
        p.color = accent; hand(cv, x, y, s * 6f, 0f, r * 0.82f, 2f)
    }

    private fun hand(cv: Canvas, x: Float, y: Float, deg: Float, from: Float, to: Float, w: Float) {
        val t = Math.toRadians(deg - 90.0); p.strokeWidth = w
        val cs = cos(t).toFloat(); val sn = sin(t).toFloat()
        cv.drawLine(x + from * cs, y + from * sn, x + to * cs, y + to * sn, p)
    }
}
