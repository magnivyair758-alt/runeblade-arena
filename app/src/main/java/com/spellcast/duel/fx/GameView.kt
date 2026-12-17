package com.spellcast.duel.fx

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View

/** Something that is simulated and drawn every frame inside a [GameView]. */
interface Scene {
    /** [dt] in seconds (real time, clamped). */
    fun update(dt: Float, width: Int, height: Int)
    fun draw(canvas: Canvas, width: Int, height: Int)
    fun onTouch(event: MotionEvent): Boolean = false
}

/**
 * A hardware-accelerated View driven by Choreographer at the display refresh rate.
 * All game simulation runs on the main thread, synchronized with drawing.
 */
class GameView(context: Context) : View(context), Choreographer.FrameCallback {
    var scene: Scene? = null
    private var lastFrameNs = 0L
    private var running = false

    /** Smoothed frames per second, for the debug overlay. */
    var fps = 60f
        private set

    init {
        isClickable = true
        isFocusable = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    // Robolectric fires Choreographer vsyncs instantly, so tests use a timed loop instead.
    private val underTest = android.os.Build.FINGERPRINT == "robolectric"
    private val testTick = object : Runnable {
        override fun run() {
            if (!running) return
            doFrame(android.os.SystemClock.uptimeMillis() * 1_000_000L)
        }
    }

    fun start() {
        if (running) return
        running = true
        lastFrameNs = 0L
        postNext()
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        removeCallbacks(testTick)
    }

    private fun postNext() {
        if (underTest) postDelayed(testTick, 16) else Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        val dt = if (lastFrameNs == 0L) 1f / 60f else ((frameTimeNanos - lastFrameNs) / 1e9f)
        lastFrameNs = frameTimeNanos
        val clamped = dt.coerceIn(0.001f, 0.05f)
        if (dt > 0f) fps += ((1f / dt.coerceAtLeast(0.001f)) - fps) * 0.05f
        if (width > 0 && height > 0) scene?.update(clamped, width, height)
        invalidate()
        postNext()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        scene?.draw(canvas, width, height)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        return scene?.onTouch(event) ?: false
    }
}
