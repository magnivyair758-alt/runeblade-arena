package com.spellcast.duel.input

import kotlin.math.PI
import kotlin.math.abs

/**
 * One Euro Filter (Casiez, Roussel & Vogel, 2012): an adaptive low-pass filter.
 * Slow movement -> strong smoothing (less jitter); fast movement -> less lag.
 */
class OneEuroFilter(
    private val minCutoff: Float = 1.2f,
    private val beta: Float = 0.012f,
    private val dCutoff: Float = 1.0f,
) {
    private var xPrev = 0f
    private var dxPrev = 0f
    private var tPrev = -1.0
    private var initialized = false

    fun reset() { initialized = false; tPrev = -1.0 }

    /** [t] is the time in seconds. */
    fun filter(x: Float, t: Double): Float {
        if (!initialized) {
            initialized = true
            xPrev = x; dxPrev = 0f; tPrev = t
            return x
        }
        val dt = (t - tPrev).toFloat().coerceAtLeast(1e-3f)
        tPrev = t
        val dx = (x - xPrev) / dt
        val edx = lowpass(dx, dxPrev, alpha(dt, dCutoff))
        dxPrev = edx
        val cutoff = minCutoff + beta * abs(edx)
        val result = lowpass(x, xPrev, alpha(dt, cutoff))
        xPrev = result
        return result
    }

    private fun alpha(dt: Float, cutoff: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoff)
        return 1f / (1f + tau / dt)
    }

    private fun lowpass(x: Float, prev: Float, a: Float) = a * x + (1f - a) * prev
}
