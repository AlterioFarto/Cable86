package com.example.tvsim

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import kotlin.random.Random

class StaticNoiseView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var noiseBitmap: Bitmap? = null
    private val pixels = IntArray(NOISE_WIDTH * NOISE_HEIGHT)
    private val dstRect = RectF()
    private val random = Random.Default

    private val handler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stop() }

    private var animating = false
    private var glitchAlpha = 1f

    init {
        visibility = View.GONE
    }

    fun playStatic(durationMs: Long = STATIC_DURATION_MS) {
        alpha = 1f
        visibility = View.VISIBLE
        animating = true
        handler.removeCallbacks(stopRunnable)
        handler.postDelayed(stopRunnable, durationMs)
        invalidate()
    }

    fun playGlitches() {
        alpha = GLITCH_ALPHA_MIN + random.nextFloat() * (GLITCH_ALPHA_MAX - GLITCH_ALPHA_MIN)
        val durationMs = GLITCH_DURATION_MIN + random.nextInt(GLITCH_DURATION_MAX - GLITCH_DURATION_MIN + 1)
        visibility = View.VISIBLE
        animating = true
        handler.removeCallbacks(stopRunnable)
        handler.postDelayed(stopRunnable, durationMs.toLong())
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = noiseBitmap
        if (!animating || bitmap == null) return

        for (i in pixels.indices) {
            when (random.nextInt(3)) {
                0 -> pixels[i] = Color.BLACK
                1 -> pixels[i] = Color.WHITE
                else -> {
                    val gray = random.nextInt(256)
                    pixels[i] = Color.rgb(gray, gray, gray)
                }
            }
        }
        bitmap.setPixels(pixels, 0, NOISE_WIDTH, 0, 0, NOISE_WIDTH, NOISE_HEIGHT)

        dstRect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawBitmap(bitmap, null, dstRect, null)

        if (animating) {
            postInvalidateOnAnimation()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (noiseBitmap == null) {
            noiseBitmap = Bitmap.createBitmap(NOISE_WIDTH, NOISE_HEIGHT, Bitmap.Config.ARGB_8888)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animating = false
        handler.removeCallbacks(stopRunnable)
        noiseBitmap?.recycle()
        noiseBitmap = null
    }

    private fun stop() {
        animating = false
        visibility = View.GONE
    }

    private companion object {
        const val NOISE_WIDTH = 200
        const val NOISE_HEIGHT = 150
        const val STATIC_DURATION_MS = 300L
        const val GLITCH_ALPHA_MIN = 0.15f
        const val GLITCH_ALPHA_MAX = 0.4f
        const val GLITCH_DURATION_MIN = 100
        const val GLITCH_DURATION_MAX = 800
    }
}