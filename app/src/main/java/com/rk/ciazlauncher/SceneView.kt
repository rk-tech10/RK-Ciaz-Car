package com.rk.ciazlauncher

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.*

class SceneView(c: Context, a: AttributeSet?) : View(c, a) {
    var kmh = 0f
        set(v) { field = v; invalidate() }
    var scene = "Hills"; var car = "Sedan"; var paintColor = Color.RED; var night = true
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var travel = 0f
    private var lastT = 0L
    private var demoUntil = 0L

    init {
        setOnClickListener { demoUntil = SystemClock.uptimeMillis() + 6000; invalidate() }
    }

    private fun c(s: String) = Color.parseColor(s)

    private fun ridge(cv: Canvas, base: Float, amp: Float, len: Float, shift: Float, color: Int) {
        path.reset(); path.moveTo(0f, height.toFloat())
        var x = 0f
        while (x <= width + 8) {
            path.lineTo(x, base - amp * (0.6f * sin((x + shift) / len) + 0.4f * sin((x + shift) / len * 2.3f)))
            x += 8f
        }
        path.lineTo(width.toFloat(), height.toFloat()); path.close()
        p.color = color; cv.drawPath(path, p)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        path.reset(); path.addRoundRect(0f, 0f, w, h, 26f, 26f, Path.Direction.CW)
        cv.clipPath(path)
        val now = SystemClock.uptimeMillis()
        val v = if (now < demoUntil) 60f else kmh
        if (v > 0) travel += v * (now - lastT).coerceIn(0, 60) / 1000f * h / 40f
        lastT = now
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.7f, if (night) c("#0B1033") else c("#36A9F5"),
            if (night) c("#4A2A72") else c("#CFEFFF"), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p); p.shader = null
        p.color = if (night) c("#F4F1C9") else c("#FFD23F")
        cv.drawCircle(w * 0.82f, h * 0.2f, h * 0.1f, p)
        when (scene) {
            "Seaside" -> {
                p.color = if (night) c("#0E3A66") else c("#1593D1"); cv.drawRect(0f, h * 0.45f, w, h, p)
                p.color = Color.WHITE; p.alpha = 110; p.strokeWidth = 3f
                for (i in 0..11) {
                    val x = w - (travel * 0.2f + i * w / 7f) % (w + 40)
                    val y = h * (0.5f + (i % 3) * 0.07f)
                    cv.drawLine(x, y, x + 24, y, p)
                }
                p.alpha = 255
            }
            "City" -> for (i in 0..9) {
                val x = w - (travel * 0.3f + i * w / 8f) % (w * 1.25f)
                val top = h * (0.25f + (i * 37 % 10) / 30f)
                p.color = if (night) c("#1B1E3C") else c("#6C7A96"); cv.drawRect(x, top, x + w / 10f, h * 0.72f, p)
                p.color = c("#FFD86B")
                for (r in 0..2) cv.drawRect(x + 8, top + 8 + r * 16, x + 16, top + 16 + r * 16, p)
            }
            else -> {
                ridge(cv, h * 0.55f, h * 0.14f, w / 7f, travel * 0.15f, if (night) c("#243B55") else c("#7FB77E"))
                ridge(cv, h * 0.66f, h * 0.09f, w / 11f, travel * 0.4f, if (night) c("#14452F") else c("#3E8E41"))
            }
        }
        p.color = c("#2B2E33"); cv.drawRect(0f, h * 0.72f, w, h, p)
        p.color = Color.WHITE
        val gap = w / 5f
        var x = -(travel % gap)
        while (x < w) { cv.drawRect(x, h * 0.9f, x + gap * 0.5f, h * 0.925f, p); x += gap }
        drawCar(cv, w * 0.38f, h * 0.84f, min(h * 0.5f, w * 0.22f), if (v > 0) sin(travel / 9f) * 1.5f else 0f)
        if (v > 0 && isShown) postInvalidateDelayed(40)
    }

    private fun drawCar(cv: Canvas, x: Float, ground: Float, u: Float, bob: Float) {
        val y = ground - u * 0.22f + bob
        p.color = paintColor
        path.reset()
        val roofBack = if (car == "Sedan") -0.35f else -0.85f
        val roofY = if (car == "SUV") -0.95f else -0.78f
        path.moveTo(x - u * 0.6f, y - u * 0.35f)
        path.lineTo(x + u * roofBack, y + u * roofY)
        path.lineTo(x + u * 0.45f, y + u * roofY)
        path.lineTo(x + u * 0.85f, y - u * 0.35f)
        path.close(); cv.drawPath(path, p)
        val left = if (car == "Hatchback") -0.95f else -1.2f
        cv.drawRoundRect(x + u * left, y - u * 0.4f, x + u * 1.3f, y + u * 0.05f, u * 0.18f, u * 0.18f, p)
        p.color = c("#BFE6FF")
        cv.drawRect(x - u * 0.28f, y + u * (roofY + 0.1f), x, y - u * 0.4f, p)
        cv.drawRect(x + u * 0.07f, y + u * (roofY + 0.1f), x + u * 0.42f, y - u * 0.4f, p)
        p.color = c("#FFF3A0"); cv.drawCircle(x + u * 1.22f, y - u * 0.2f, u * 0.08f, p)
        for (wx in floatArrayOf(x - u * 0.65f, x + u * 0.8f)) {
            p.color = c("#101114"); cv.drawCircle(wx, y, u * 0.27f, p)
            p.color = c("#C9CED6"); cv.drawCircle(wx, y, u * 0.14f, p)
            p.color = c("#101114"); p.strokeWidth = u * 0.04f
            for (k in 0..2) {
                val t = travel / (u * 0.27f) + k * 2.094f
                cv.drawLine(wx, y, wx + u * 0.14f * cos(t), y + u * 0.14f * sin(t), p)
            }
        }
    }
}
