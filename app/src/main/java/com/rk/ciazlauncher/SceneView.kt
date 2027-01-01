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

    var backAlpha = 150; var sky = 0

    private fun c(s: String) = Color.parseColor(s)

    private fun quad(cv: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, x4: Float, y4: Float, color: Int) {
        path.reset(); path.moveTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.lineTo(x4, y4); path.close()
        p.color = color; cv.drawPath(path, p)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val now = SystemClock.uptimeMillis()
        val v = if (now < demoUntil) 60f else kmh
        if (v > 0) travel = (travel + v * (now - lastT).coerceIn(0, 60) / 120000f) % 1f
        lastT = now
        path.reset(); path.addRoundRect(0f, 0f, w, h, 26f, 26f, Path.Direction.CW)
        cv.clipPath(path)
        val hz = h * 0.34f; val mid = w / 2f
        p.color = if (sky != 0) sky else if (night) c("#1A1450") else c("#6EC6FF"); p.alpha = backAlpha
        cv.drawRect(0f, 0f, w, hz, p)
        p.color = if (scene == "City") c("#3A3F52") else if (night) c("#0F3B2A") else c("#4CAF50"); p.alpha = backAlpha
        cv.drawRect(0f, hz, w, h, p)
        if (scene == "Seaside") {
            p.color = c("#1583C7"); p.alpha = backAlpha
            cv.drawRect(0f, hz, mid, h, p)
        }
        p.color = if (night) c("#F4F1C9") else c("#FFD23F")
        cv.drawCircle(w * 0.8f, hz * 0.4f, w * 0.06f, p)
        quad(cv, mid - w * 0.04f, hz, mid + w * 0.04f, hz, mid + w * 0.48f, h, mid - w * 0.48f, h, c("#30343B"))
        p.color = c("#FFD54F"); p.strokeWidth = 4f
        cv.drawLine(mid - w * 0.04f, hz, mid - w * 0.48f, h, p)
        cv.drawLine(mid + w * 0.04f, hz, mid + w * 0.48f, h, p)
        for (i in 0..5) {
            val a = (i / 6f + travel) % 1f
            val t = a * a
            val y = hz + (h - hz) * t
            val t2 = (a + 0.07f) * (a + 0.07f)
            val y2 = hz + (h - hz) * t2
            quad(cv, mid - w * 0.012f * t, y, mid + w * 0.012f * t, y, mid + w * 0.012f * t2, y2, mid - w * 0.012f * t2, y2, Color.WHITE)
            for (side in intArrayOf(-1, 1)) roadside(cv, mid + side * w * (0.08f + 0.52f * t), y, w * (0.02f + 0.16f * t), side)
        }
        drawCar(cv, mid, h * 0.95f + if (v > 0) sin(now / 70f) * 1.5f else 0f, min(w * 0.17f, h * 0.15f))
        if (v > 0 && isShown) postInvalidateDelayed(33)
    }

    private fun roadside(cv: Canvas, x: Float, y: Float, u: Float, side: Int) {
        if (scene == "City") {
            p.color = c("#6C7A96"); cv.drawRect(x - u, y - u * 3f, x + u, y, p)
            p.color = c("#FFD86B")
            for (r in 0..2) cv.drawRect(x - u * 0.5f, y - u * (2.6f - r * 0.8f), x + u * 0.5f, y - u * (2.3f - r * 0.8f), p)
        } else if (scene != "Seaside" || side > 0) {
            p.color = c("#8D5A35"); cv.drawRect(x - u * 0.15f, y - u * 1.4f, x + u * 0.15f, y, p)
            p.color = if (scene == "Seaside") c("#2EBD6B") else c("#2E8B45")
            cv.drawCircle(x, y - u * 1.9f, u * 0.8f, p)
        }
    }

    private fun drawCar(cv: Canvas, x: Float, ground: Float, u: Float) {
        val top = if (car == "SUV") 1.9f else if (car == "Hatchback") 1.7f else 1.55f
        p.color = c("#0B0C0F")
        cv.drawRoundRect(x - u * 1.1f, ground - u * 0.5f, x - u * 0.6f, ground, 8f, 8f, p)
        cv.drawRoundRect(x + u * 0.6f, ground - u * 0.5f, x + u * 1.1f, ground, 8f, 8f, p)
        quad(cv, x - u * 0.9f, ground - u, x - u * 0.6f, ground - u * top, x + u * 0.6f, ground - u * top,
            x + u * 0.9f, ground - u, paintColor)
        cv.drawRoundRect(x - u * 1.2f, ground - u * 1.1f, x + u * 1.2f, ground - u * 0.25f, u * 0.22f, u * 0.22f, p)
        quad(cv, x - u * 0.7f, ground - u * 1.08f, x - u * 0.5f, ground - u * (top - 0.1f), x + u * 0.5f, ground - u * (top - 0.1f),
            x + u * 0.7f, ground - u * 1.08f, c("#BFE6FF"))
        p.color = c("#FF1744")
        cv.drawRect(x - u * 1.05f, ground - u * 0.85f, x - u * 0.65f, ground - u * 0.65f, p)
        cv.drawRect(x + u * 0.65f, ground - u * 0.85f, x + u * 1.05f, ground - u * 0.65f, p)
        p.color = Color.WHITE
        cv.drawRect(x - u * 0.35f, ground - u * 0.65f, x + u * 0.35f, ground - u * 0.43f, p)
    }
}
