package com.rk.ciazlauncher

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import kotlin.math.*

class SpeedometerView(c: Context, a: AttributeSet?) : View(c, a) {
    var speed = 0f; var max = 220; var unit = "km/h"; var locked = false
    var gauge = 0; var numColor = 0
    var accent = Color.CYAN; var fg = Color.WHITE
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val digits = Typeface.createFromAsset(c.assets, "fonts/orbitron.ttf")

    override fun onDraw(cv: Canvas) {
        val x = width / 2f; val y = height / 2f; val r = min(x, y) * 0.82f
        box.set(x - r, y - r, x + r, y + r)
        val sweep = 270f * (speed / max).coerceIn(0f, 1f)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = r * 0.08f; p.color = fg; p.alpha = 40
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
        for ((w, al) in listOf(0.24f to 30, 0.17f to 70, 0.09f to 255)) {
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
        p.strokeWidth = r * 0.03f
        cv.drawLine(x + (r * 0.55f) * cos(t).toFloat(), y + (r * 0.55f) * sin(t).toFloat(),
            x + (r * 0.88f) * cos(t).toFloat(), y + (r * 0.88f) * sin(t).toFloat(), p)
        p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER
        p.color = fg; p.textSize = r * 0.08f
        for (v in 0..max step 20) {
            val q = Math.toRadians(135.0 + 270.0 * v / max)
            cv.drawText("$v", x + r * 0.68f * cos(q).toFloat(), y + r * 0.68f * sin(q).toFloat(), p)
        }
        val kmh = if (unit == "mph") speed * 1.609f else speed
        val num = if (numColor != 0) numColor else if (kmh < 60) Color.rgb(0, 230, 150)
            else if (kmh < 100) Color.rgb(255, 190, 0) else Color.rgb(255, 40, 80)
        p.color = num; p.typeface = digits; p.textSize = r * 0.34f; p.setShadowLayer(24f, 0f, 0f, num)
        cv.drawText("${speed.roundToInt()}", x, y + r * 0.12f, p)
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
