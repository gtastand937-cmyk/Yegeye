package com.uhdstream.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.min

/**
 * Full-screen native opening animation using the app's existing UHD Stream logo.
 * Plays on launch with neon glow, expanding pulse ring, spring zoom-in, and glossy shimmer sweep,
 * then smoothly fades out to reveal the app.
 */
@SuppressLint("ViewConstructor")
class LogoSplashOverlay(
    context: Context,
    private val onStartReveal: () -> Unit,
) : View(context) {

    private val bgColor = Color.rgb(4, 0, 2) // Matches ic_launcher_bg
    private val logoBitmap: Bitmap? = loadCroppedLogo()

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipPath = Path()
    private val logoRect = RectF()
    private val shimmerMatrix = Matrix()

    private var logoSize = 0f
    private var centerX = 0f
    private var centerY = 0f
    private var cornerRadius = 0f
    private var glowShader: RadialGradient? = null
    private var shimmerShader: LinearGradient? = null

    // Animation state (0..1 or derived values)
    private var logoScale = 0.56f
    private var logoAlpha = 0f
    private var logoRotation = -3.5f
    private var glowAlpha = 0f
    private var glowScale = 0.7f
    private var ring1Progress = 0f
    private var ring2Progress = 0f
    private var shimmerProgress = -1f
    private var overlayAlpha = 1f

    private val animators = mutableListOf<Animator>()
    private var revealTriggered = false
    private var dismissed = false
    private var started = false

    private val exitRunnable = Runnable { startExit() }

    init {
        isClickable = true
        isFocusable = true
        contentDescription = "UHD Stream logo"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        setOnClickListener {
            performClick()
            startExit()
        }
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    private fun loadCroppedLogo(): Bitmap? {
        return try {
            val raw = BitmapFactory.decodeResource(resources, R.drawable.ic_launcher_fg) ?: return null
            // Crop transparent outer padding so the high-res emblem fills the rounded frame crisply.
            val x = 60.coerceIn(0, raw.width - 1)
            val y = 60.coerceIn(0, raw.height - 1)
            val w = 311.coerceAtMost(raw.width - x)
            val h = 311.coerceAtMost(raw.height - y)
            if (w > 16 && h > 16) {
                Bitmap.createBitmap(raw, x, y, w, h)
            } else {
                raw
            }
        } catch (_: Throwable) {
            null
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centerX = w / 2f
        centerY = h / 2f
        logoSize = (min(w, h) * 0.44f).coerceIn(140f * resources.displayMetrics.density, 320f * resources.displayMetrics.density)
        cornerRadius = logoSize * 0.21f
        val half = logoSize / 2f
        logoRect.set(centerX - half, centerY - half, centerX + half, centerY + half)
        clipPath.reset()
        clipPath.addRoundRect(logoRect, cornerRadius, cornerRadius, Path.Direction.CW)

        glowShader = RadialGradient(
            centerX, centerY, logoSize * 1.15f,
            intArrayOf(
                Color.argb(180, 255, 39, 194),
                Color.argb(85, 168, 22, 184),
                Color.argb(0, 4, 0, 2),
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP,
        )
        glowPaint.shader = glowShader

        shimmerShader = LinearGradient(
            0f, 0f, logoSize * 0.55f, logoSize * 0.28f,
            intArrayOf(
                Color.argb(0, 255, 255, 255),
                Color.argb(115, 255, 220, 248),
                Color.argb(0, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        shimmerPaint.shader = shimmerShader
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!started) {
            started = true
            post { startEntrance() }
        }
    }

    private fun startEntrance() {
        if (dismissed) return

        val entryScale = ValueAnimator.ofFloat(0.56f, 1f).apply {
            duration = 680L
            interpolator = OvershootInterpolator(1.28f)
            addUpdateListener {
                logoScale = it.animatedValue as Float
                invalidate()
            }
        }

        val entryAlpha = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                logoAlpha = it.animatedValue as Float
                invalidate()
            }
        }

        val entryRotate = ValueAnimator.ofFloat(-3.5f, 0f).apply {
            duration = 620L
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener {
                logoRotation = it.animatedValue as Float
                invalidate()
            }
        }

        val glowIn = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val v = it.animatedValue as Float
                glowAlpha = v
                glowScale = 0.72f + 0.34f * v
                invalidate()
            }
        }

        val ring1 = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 160L
            duration = 920L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                ring1Progress = it.animatedValue as Float
                invalidate()
            }
        }

        val ring2 = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = 360L
            duration = 960L
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener {
                ring2Progress = it.animatedValue as Float
                invalidate()
            }
        }

        val shimmer = ValueAnimator.ofFloat(-0.6f, 1.6f).apply {
            startDelay = 580L
            duration = 780L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                shimmerProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    shimmerProgress = -1f
                }
            })
        }

        listOf(entryScale, entryAlpha, entryRotate, glowIn, ring1, ring2, shimmer).forEach {
            animators.add(it)
            it.start()
        }

        postDelayed(exitRunnable, 1650L)
    }

    private fun startExit() {
        if (dismissed) return
        dismissed = true
        removeCallbacks(exitRunnable)

        if (!revealTriggered) {
            revealTriggered = true
            onStartReveal()
        }

        val exitZoom = ValueAnimator.ofFloat(logoScale, logoScale * 1.12f).apply {
            duration = 460L
            interpolator = AccelerateInterpolator(1.3f)
            addUpdateListener {
                logoScale = it.animatedValue as Float
                invalidate()
            }
        }

        val exitFade = ValueAnimator.ofFloat(overlayAlpha, 0f).apply {
            duration = 460L
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                overlayAlpha = it.animatedValue as Float
                alpha = overlayAlpha
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    removeSelf()
                }
            })
        }

        animators.add(exitZoom)
        animators.add(exitFade)
        exitZoom.start()
        exitFade.start()
    }

    private fun removeSelf() {
        cancel()
        (parent as? ViewGroup)?.removeView(this)
    }

    fun cancel() {
        removeCallbacks(exitRunnable)
        animators.forEach { it.cancel() }
        animators.clear()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(bgColor)
        if (logoSize <= 0f) return

        // Expanding neon shockwave rings
        drawRing(canvas, ring1Progress, 1.0f, 3.5f * resources.displayMetrics.density)
        drawRing(canvas, ring2Progress, 0.72f, 2.2f * resources.displayMetrics.density)

        // Ambient magenta glow behind emblem
        if (glowAlpha > 0.01f && glowShader != null) {
            canvas.save()
            canvas.scale(glowScale, glowScale, centerX, centerY)
            glowPaint.alpha = (glowAlpha * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX, centerY, logoSize * 1.15f, glowPaint)
            canvas.restore()
        }

        // Animated UHD Stream logo emblem
        canvas.save()
        canvas.scale(logoScale, logoScale, centerX, centerY)
        canvas.rotate(logoRotation, centerX, centerY)

        if (logoBitmap != null) {
            canvas.save()
            canvas.clipPath(clipPath)
            logoPaint.alpha = (logoAlpha * 255).toInt().coerceIn(0, 255)
            canvas.drawBitmap(logoBitmap, null, logoRect, logoPaint)

            // Glossy diagonal light sweep across the logo
            if (shimmerProgress in -0.5f..1.5f && shimmerShader != null) {
                val dx = logoRect.left + logoSize * shimmerProgress - logoSize * 0.25f
                shimmerMatrix.setTranslate(dx, logoRect.top)
                shimmerShader?.setLocalMatrix(shimmerMatrix)
                shimmerPaint.alpha = (logoAlpha * 230).toInt().coerceIn(0, 255)
                canvas.drawRect(logoRect, shimmerPaint)
            }
            canvas.restore()
        }

        // Crisp subtle neon rim around the rounded emblem
        ringPaint.color = Color.argb((logoAlpha * 145).toInt().coerceIn(0, 255), 255, 110, 224)
        ringPaint.strokeWidth = 1.6f * resources.displayMetrics.density
        canvas.drawRoundRect(logoRect, cornerRadius, cornerRadius, ringPaint)

        canvas.restore()
    }

    private fun drawRing(canvas: Canvas, progress: Float, maxAlpha: Float, strokeW: Float) {
        if (progress <= 0.001f || progress >= 1f) return
        val fade = (1f - progress) * (1f - progress) * maxAlpha
        ringPaint.color = Color.argb((fade * 190).toInt().coerceIn(0, 255), 255, 58, 204)
        ringPaint.strokeWidth = strokeW * (1f - progress * 0.65f)
        val radius = logoSize * (0.48f + progress * 0.78f)
        canvas.drawCircle(centerX, centerY, radius, ringPaint)
    }
}
