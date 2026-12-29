package com.uhdstream.app

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator

/** Animated start screen: the logo settles in, a red light sweeps past and a red line opens under it. */
class LogoSplashOverlay(activity: Activity, private val onDone: () -> Unit) : View(activity) {
    private val logo = BitmapFactory.decodeResource(resources, R.drawable.uhd_logo)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private var t = 0f          // 0..1 across the whole splash
    private var finished = false
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2400
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedFraction
            alpha = if (t > 0.86f) (1f - t) / 0.14f else 1f
            invalidate()
            if (t >= 1f) finish()
        }
    }

    init {
        isClickable = true      // taps don't reach the page underneath
        anim.start()
    }

    private fun ease(from: Float, to: Float): Float {
        val x = ((t - from) / (to - from)).coerceIn(0f, 1f)
        return 1f - (1f - x) * (1f - x) * (1f - x)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawColor(Color.BLACK)

        // diagonal red light sweep
        val sweep = ease(0.15f, 0.75f)
        val x = -w * 0.6f + w * 1.9f * sweep
        glow.shader = LinearGradient(x, 0f, x + w * 0.35f, w * 0.18f,
            intArrayOf(0x00FF0A14, 0x66FF0A14, 0x00FF0A14), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, glow)

        // logo: fade and settle
        val appear = ease(0f, 0.4f)
        val size = minOf(w, h) * 0.52f * (1.16f - 0.16f * appear)
        box.set((w - size) / 2f, (h - size) / 2f, (w + size) / 2f, (h + size) / 2f)
        paint.alpha = (255 * appear).toInt()
        c.drawBitmap(logo, null, box, paint)

        // red line opening from the centre
        val half = minOf(w, h) * 0.36f * ease(0.35f, 0.75f)
        if (half > 1f) {
            val y = box.bottom + minOf(w, h) * 0.07f
            val th = resources.displayMetrics.density * 2f
            glow.shader = LinearGradient(w / 2f - half, y, w / 2f + half, y,
                intArrayOf(0x00FF0A14, 0xFFFF2A32.toInt(), 0x00FF0A14), null, Shader.TileMode.CLAMP)
            c.drawRect(w / 2f - half, y, w / 2f + half, y + th, glow)
        }
    }

    private fun finish() {
        if (finished) return
        finished = true
        post {
            (parent as? android.view.ViewGroup)?.removeView(this)
            onDone()
        }
    }

    fun cancel() {
        finished = true
        anim.cancel()
    }
}
