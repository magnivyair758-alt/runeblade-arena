package com.spellcast.duel.fx

import com.spellcast.duel.game.GraphicsQuality

/**
 * Keeps a fight smooth on slower phones: when the frame rate stays low for a while it lowers the
 * graphics quality one step (for this fight only; the saved setting is not touched). It never
 * raises it again during the fight, so the picture does not flicker between levels.
 */
class QualityGovernor(
    private val lowFps: Float = 42f,
    private val needSeconds: Float = 4f,
    private val warmupSeconds: Float = 3f,
) {
    private var elapsed = 0f
    private var slow = 0f

    /** Feeds one frame; returns the quality to use from now on (the same one when nothing changes). */
    fun feed(dt: Float, fps: Float, current: GraphicsQuality): GraphicsQuality {
        elapsed += dt
        // fps <= 0: no measurement (tests, the first frames).
        if (elapsed < warmupSeconds || fps <= 0f || current == GraphicsQuality.LOW) { slow = 0f; return current }
        slow = if (fps < lowFps) slow + dt else (slow - dt * 2f).coerceAtLeast(0f)
        if (slow < needSeconds) return current
        slow = 0f
        // Give the lower level a moment before judging it.
        elapsed = 0f
        return GraphicsQuality.entries[current.ordinal - 1]
    }
}
