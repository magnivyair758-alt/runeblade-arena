package com.spellcast.duel.game

/**
 * Pairs strokes from the two pens into dual casts. When one hand finishes a valid shape while
 * the other is still drawing, that spell waits up to [window] seconds for the other hand.
 * Single-handed play is never delayed: if the other pen is idle the spell is cast at once.
 */
class DualCaster(private val window: Float = DuelEngine.DUAL_WINDOW) {
    sealed class Action {
        class Single(val spell: Spell) : Action()
        /** [gap] = seconds between the two hands finishing. */
        class Dual(val first: Spell, val second: Spell, val gap: Float) : Action()
    }

    private var time = 0f
    private var pending: Spell? = null
    private var pendingSlot = -1
    private var pendingAt = 0f

    val waiting: Boolean get() = pending != null

    /**
     * A pen finished a stroke. [spell] is null when it was not recognized.
     * [otherDrawing] tells whether the other pen is still mid-stroke.
     */
    fun stroke(spell: Spell?, slot: Int, otherDrawing: Boolean): List<Action> {
        val p = pending
        if (p != null && pendingSlot != slot) {
            pending = null
            return when {
                spell == null -> listOf(Action.Single(p))
                time - pendingAt <= window -> listOf(Action.Dual(p, spell, time - pendingAt))
                else -> listOf(Action.Single(p), Action.Single(spell))
            }
        }
        if (spell == null) return emptyList()
        if (otherDrawing) {
            pending = spell
            pendingSlot = slot
            pendingAt = time
            return emptyList()
        }
        return listOf(Action.Single(spell))
    }

    /** Releases a waiting spell when the window ran out or the other hand stopped drawing. */
    fun update(dt: Float, isDrawing: (Int) -> Boolean): List<Action> {
        time += dt
        val p = pending ?: return emptyList()
        if (time - pendingAt > window || !isDrawing(1 - pendingSlot)) {
            pending = null
            return listOf(Action.Single(p))
        }
        return emptyList()
    }

    fun reset() { pending = null }
}
