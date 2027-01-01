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

    var style = "Digital"
    private val box = RectF()

    override fun onDraw(cv: Canvas) {
        p.style = Paint.Style.FILL; p.shader = null; p.alpha = 255; p.strokeCap = Paint.Cap.ROUND
        if (style != "Digital") { gaugeDraw(cv); return }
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

    private fun gaugeDraw(cv: Canvas) {
        val x = width / 2f; val y = height / 2f; val r = min(x, y) * 0.91f
        box.set(x - r * 0.89f, y - r * 0.89f, x + r * 0.89f, y + r * 0.89f)
        val sweep = 270f * (shown / max).coerceIn(0f, 1f)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = r * 0.15f; p.color = fg; p.alpha = 40
        cv.drawArc(box, 135f, 270f, false, p)
        p.alpha = 255
        val ring = if (gauge == 0) accent else gauge
        p.color = ring
        for ((w, al) in listOf(0.14f to 25, 0.07f to 60, 0.015f to 255)) {
            p.strokeWidth = r * w; p.alpha = al
            cv.drawCircle(x, y, r * 1.08f, p)
        }
        if (gauge == 0) p.shader = SweepGradient(x, y, intArrayOf(Color.rgb(0, 230, 150), accent, Color.rgb(255, 190, 0),
            Color.rgb(255, 40, 80)), floatArrayOf(0f, 0.25f, 0.5f, 0.75f)).apply {
            setLocalMatrix(Matrix().apply { setRotate(130f, x, y) })
        }
        for ((w, al) in listOf(0.24f to 40, 0.19f to 90, 0.15f to 255)) {
            p.strokeWidth = r * w; p.alpha = al
            cv.drawArc(box, 135f, sweep, false, p)
        }
        p.shader = null
        p.color = fg; p.alpha = 90; p.strokeWidth = 2f
        for (i in 0..44) {
            val q = Math.toRadians(135.0 + i * 270.0 / 44)
            val c = cos(q).toFloat(); val n = sin(q).toFloat()
            cv.drawLine(x + r * 0.84f * c, y + r * 0.84f * n, x + r * 0.89f * c, y + r * 0.89f * n, p)
        }
        p.color = accent; p.alpha = 255
        val t = Math.toRadians(135.0 + sweep)
        p.strokeWidth = r * 0.06f
        cv.drawLine(x + (r * 0.55f) * cos(t).toFloat(), y + (r * 0.55f) * sin(t).toFloat(),
            x + (r * 0.88f) * cos(t).toFloat(), y + (r * 0.88f) * sin(t).toFloat(), p)
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.typeface = null
        p.color = fg; p.textSize = r * 0.11f; p.isFakeBoldText = true
        for (v in 0..max step 20) {
            val q = Math.toRadians(135.0 + 270.0 * v / max)
            cv.drawText("$v", x + r * 0.68f * cos(q).toFloat(), y + r * 0.68f * sin(q).toFloat(), p)
        }
        val kmh = if (unit == "mph") shown * 1.609f else shown
        val num = if (numColor != 0) numColor else if (kmh < 60) Color.rgb(0, 230, 150)
            else if (kmh < 100) Color.rgb(255, 190, 0) else Color.rgb(255, 40, 80)
        p.color = num; p.typeface = digits; p.textSize = r * 0.48f; p.isFakeBoldText = true; p.setShadowLayer(24f, 0f, 0f, num)
        if (style == "Both") cv.drawText("${shown.roundToInt()}", x, y + r * 0.12f, p)
        p.color = fg
        p.clearShadowLayer(); p.typeface = null; p.textSize = r * 0.13f; cv.drawText(unit, x, y + r * 0.34f, p)
        p.color = if (locked) Color.rgb(40, 200, 110) else Color.GRAY
        cv.drawText(if (locked) "● GPS" else "○ GPS", x, y + r * 0.78f, p)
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
