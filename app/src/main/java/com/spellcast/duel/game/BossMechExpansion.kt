package com.spellcast.duel.game

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Something in a side lane that the player can shoot: healing flowers, egg sacs, turrets, crown jewels, wisps. */
class MechTarget(val lane: Float, val maxHp: Float, val kind: Kind) {
    enum class Kind { FLOWER, EGG, TURRET, JEWEL, WISP }

    var hp = maxHp
    val alive: Boolean get() = hp > 0f
    /** 0..1 grow-in. */
    var appear = 0f
    /** 0..1 after it was destroyed. */
    var pop = 0f
    var hitFlash = 0f
    /** Seconds since it appeared (eggs hatch, turrets reload). */
    var age = 0f
}

/**
 * Shared tools for the bosses of chapters 6-9: targets in the side lanes, spell weaknesses,
 * timed windows and short pop-up texts.
 */
abstract class ExpansionMech(b: BossBrain) : BossMech(b) {
    override val laneTargets = ArrayList<MechTarget>()
    protected val targets: ArrayList<MechTarget> get() = laneTargets

    override fun aimLanes(): List<Float>? =
        if (targets.any { it.alive }) targets.filter { it.alive }.map { it.lane } + 0f else null

    protected fun targetAt(lane: Float) = targets.firstOrNull { it.alive && abs(it.lane - lane) < 0.5f }

    /**
     * A player's spell drawn over a target hits it instead of the boss. Returns [Outcome.MISS]
     * (the boss isn't touched) or null when no target stands in that lane.
     */
    protected fun hitTarget(p: Projectile, k: Float = 1f): Outcome? {
        val t = targetAt(p.lane) ?: return null
        val dmg = p.baseDamage * p.power * k
        t.hp -= dmg
        t.hitFlash = 1f
        if (!t.alive) {
            t.hp = 0f
            brain.cue(BossBrain.Cue.TARGET_DOWN, t.lane)
            onTargetDown(t)
        } else brain.cue(BossBrain.Cue.TARGET_HIT, t.lane, dmg)
        return Outcome.MISS
    }

    open fun onTargetDown(t: MechTarget) {}

    /** A new target in a free side lane (null when both are taken). */
    protected fun spawnTarget(kind: MechTarget.Kind, hp: Float, lanes: List<Float> = SIDE_LANES): MechTarget? {
        val free = lanes.filter { l -> targets.none { it.alive && abs(it.lane - l) < 0.1f } }
        if (free.isEmpty()) return null
        val t = MechTarget(free[GameRandom.nextInt(free.size)], hp * brain.difficulty.hpK.coerceAtMost(1.15f), kind)
        targets.add(t)
        brain.cue(BossBrain.Cue.TARGET_SPAWN, t.lane)
        return t
    }

    protected fun updateTargets(dt: Float) {
        for (t in targets) {
            t.appear = min(1f, t.appear + dt * 2f)
            t.age += dt
            t.hitFlash = max(0f, t.hitFlash - dt * 4f)
            if (!t.alive) t.pop = min(1f, t.pop + dt * 2f)
        }
        targets.removeAll { !it.alive && it.pop >= 1f }
    }

    protected val aliveTargets: Int get() = targets.count { it.alive }

    /** A short text over the boss (or over the player). */
    protected fun pop(text: String, color: Int = brain.boss.theme, onMe: Boolean = false) = brain.announce(text, color, onMe)

    override fun reset() { targets.clear() }

    companion object {
        val SIDE_LANES = listOf(-1f, 1f)
        /** The three basic attacks that masks, runes and prophecies ask for. */
        val BASIC = listOf(Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING)

        /** The basic attack a player's spell counts as (null for other spells). */
        fun basicOf(p: Projectile): Spell? = BASIC.firstOrNull { p.has(it) }
            ?: when (p.spell.element) {
                Element.FIRE -> Spell.FIREBALL
                Element.ICE -> Spell.ICE
                Element.LIGHTNING -> Spell.LIGHTNING
                else -> null
            }

        fun basicOf(s: Spell): Spell? = when {
            s in BASIC -> s
            s.element == Element.FIRE -> Spell.FIREBALL
            s.element == Element.ICE -> Spell.ICE
            s.element == Element.LIGHTNING -> Spell.LIGHTNING
            else -> null
        }

        /** Wraps numbers and Latin text so they read left to right inside Hebrew. */
        fun ltr(text: String) = "\u2066$text\u2069"

        /** Hebrew name of a basic attack, with its shape. */
        fun spellCall(s: Spell): String = "${s.hebrewName} (${s.shapeName})"
    }
}

/** A multi-phase final boss: phases change at [markers] (fractions of HP, high to low). */
abstract class PhasedMech(b: BossBrain, private val markers: List<Float>) : ExpansionMech(b) {
    protected var stage = 1
        private set
    override val phase get() = stage
    override val phaseMarkers get() = markers

    /** Moves to the next phase once HP falls under its marker. Returns true on a change. */
    protected fun checkPhase(): Boolean {
        val m = markers.getOrNull(stage - 1) ?: return false
        if (hpFrac >= m) return false
        stage++
        brain.cancelSpecial()
        brain.cue(BossBrain.Cue.PHASE, 0f, stage.toFloat())
        onPhase(stage)
        return true
    }

    abstract fun onPhase(n: Int)

    override fun reset() { super.reset(); stage = 1 }
}
