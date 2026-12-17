package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * "חנות הקסם": every unlocked spell can be upgraded with magic points, with no level limit.
 *
 * Each level raises three things together: the spell's main stat (damage, duration, healing,
 * effect or power), and lowers its mana cost and cooldown. The returns diminish: the total bonus
 * at level L is `cap * (1 − 0.9^L)`, so every level gives 10% less than the one before and the
 * bonus approaches its cap without ever reaching it:
 *
 * | Level | Main stat | Mana cost | Cooldown | Cost of this level | Total spent |
 * |-------|-----------|-----------|----------|--------------------|-------------|
 * | 1     | +4.0%     | −1.0%     | −1.0%    | 100                | 100         |
 * | 5     | +16.4%    | −4.1%     | −4.1%    | 290                | 910         |
 * | 10    | +26.1%    | −6.5%     | −6.5%    | 1,060              | 4,270       |
 * | 20    | +35.1%    | −8.8%     | −8.8%    | 14,620             | 63,030      |
 * | 30    | +38.3%    | −9.6%     | −9.6%    | 201,540            | 873,000     |
 *
 * Caps: main stat +40%, mana −10%, cooldown −10% (about +60% power in total). Utility spells
 * and Nova have no mana bonus (Nova always needs a full bar) and a −20% cooldown cap instead.
 * The price of a level grows by 30% each time, so high levels take a long time.
 * Combos get half of the bonus of their spells (see [UpgradeSet.comboK]).
 */
enum class UpgradeStat(val hebrew: String) {
    DAMAGE(tr(R.string.groupbattlescreen_damage)), DURATION(tr(R.string.upgrades_duration)), HEAL(tr(R.string.spell_heal)), EFFECT(tr(R.string.upgrades_effect_strength)), POWER(tr(R.string.spellcolorsscreen_intensity)),
    MANA(tr(R.string.upgrades_mana_cost)), COOLDOWN(tr(R.string.upgrades_cooldown)),
}

/** A spell's total bonus at some level, as fractions (0.26 = 26%). */
data class UpgradeBonus(val main: Float, val mana: Float, val cooldown: Float) {
    val powerK: Float get() = 1f + main
    val manaK: Float get() = 1f - mana
    val cooldownK: Float get() = 1f - cooldown
}

object SpellUpgrades {
    /** Each level gives this share of the previous level's gain. */
    const val DECAY = 0.9
    /** The price of a level grows by this factor each time. */
    const val COST_GROWTH = 1.3
    const val BASE_COST = 100
    const val MAIN_CAP = 0.40f
    const val MANA_CAP = 0.10f
    const val COOLDOWN_CAP = 0.10f
    /** Utility spells and Nova: no cheaper mana, a bigger cooldown cut instead. */
    const val COOLDOWN_CAP_NO_MANA = 0.20f
    /** No single level ever costs more than this (keeps the numbers inside an Int). */
    private const val MAX_COST = 1_000_000_000L

    /** How far a spell is towards its caps at [level]: 1 − 0.9^level. */
    fun progress(level: Int): Float = if (level <= 0) 0f else (1.0 - DECAY.pow(level)).toFloat()

    /** Cost of going from [level] to level + 1 (rounded to 10). */
    fun cost(level: Int): Int {
        val raw = (BASE_COST * COST_GROWTH.pow(level.coerceAtLeast(0))).coerceAtMost(MAX_COST.toDouble())
        return ((raw / 10.0).roundToLong() * 10L).toInt()
    }

    /** Points spent on a spell at [level] (what a reset gives back). */
    fun spent(level: Int): Int {
        var sum = 0L
        for (i in 0 until level.coerceAtLeast(0)) {
            sum += cost(i)
            if (sum >= Int.MAX_VALUE) return Int.MAX_VALUE
        }
        return sum.toInt()
    }

    private fun noMana(s: Spell) = s.role == Role.UTILITY || s == Spell.NOVA

    fun bonus(s: Spell, level: Int): UpgradeBonus {
        val f = progress(level)
        val nm = noMana(s)
        return UpgradeBonus(
            main = MAIN_CAP * f,
            mana = if (nm) 0f else MANA_CAP * f,
            cooldown = (if (nm) COOLDOWN_CAP_NO_MANA else COOLDOWN_CAP) * f,
        )
    }

    /** The stat a spell's upgrades mostly raise. */
    fun mainStat(s: Spell): UpgradeStat = when (s.role) {
        Role.ATTACK -> UpgradeStat.DAMAGE
        Role.DEFENSE -> UpgradeStat.DURATION
        Role.HEAL -> UpgradeStat.HEAL
        Role.CONTROL -> UpgradeStat.EFFECT
        Role.UTILITY -> UpgradeStat.POWER
    }

    /** "+26.1%" / "−6.5%". */
    private fun pct(f: Float, lowers: Boolean): String =
        (if (lowers) "−" else "+") + String.format(java.util.Locale.US, "%.1f%%", f * 100f)

    /** The stat comes first: a Hebrew line must not start with a left-to-right fragment. */
    private fun part(stat: UpgradeStat, f: Float, lowers: Boolean) = "${stat.hebrew} ⁦${pct(f, lowers)}⁩"

    /** The total bonus at [level], e.g. "נזק +26.1% · עלות מאנה −6.5% (18.7 במקום 20) · זמן טעינה −6.5%". */
    fun summary(s: Spell, level: Int, examples: Boolean = true): String {
        if (level <= 0) return tr(R.string.upgrades_no_upgrades)
        val b = bonus(s, level)
        val main = mainStat(s)
        val parts = ArrayList<String>()
        parts += part(main, b.main, false) + (if (examples) example(s, main, b.main) else "")
        if (b.mana > 0f) parts += part(UpgradeStat.MANA, b.mana, true) + (if (examples) example(s, UpgradeStat.MANA, b.mana) else "")
        parts += part(UpgradeStat.COOLDOWN, b.cooldown, true)
        return parts.joinToString(" · ")
    }

    /** What the next level adds on top of [level], e.g. "נזק +2.4% · עלות מאנה −0.6% · זמן טעינה −0.6%". */
    fun nextGain(s: Spell, level: Int): String {
        val now = bonus(s, level)
        val next = bonus(s, level + 1)
        val parts = ArrayList<String>()
        parts += part(mainStat(s), next.main - now.main, false)
        if (next.mana > 0f) parts += part(UpgradeStat.MANA, next.mana - now.mana, true)
        parts += part(UpgradeStat.COOLDOWN, next.cooldown - now.cooldown, true)
        return parts.joinToString(" · ")
    }

    /** A concrete example where it helps: seconds of shield, HP of healing, the new mana cost. */
    private fun example(s: Spell, stat: UpgradeStat, f: Float): String = when {
        s == Spell.SHIELD && stat == UpgradeStat.DURATION -> tr(R.string.upgrades_x_s_of_shield, fmt(Spell.SHIELD_DURATION * f))
        s == Spell.HEAL && stat == UpgradeStat.HEAL -> tr(R.string.upgrades_x_hp, fmt(Spell.HEAL_AMOUNT * f))
        stat == UpgradeStat.MANA -> tr(R.string.upgrades_x_instead_of_x, fmt(s.manaCost * (1f - f)), fmt(s.manaCost))
        else -> ""
    }

    private fun fmt(v: Float): String = when {
        kotlin.math.abs(v - Math.round(v)) < 0.05f -> "${Math.round(v)}"
        v < 1f -> String.format(java.util.Locale.US, "%.2f", v)
        else -> String.format(java.util.Locale.US, "%.1f", v)
    }
}

/** The upgrade levels a wizard fights with (empty for AI, bosses and fair duels). */
class UpgradeSet(levels: Map<Spell, Int>) {
    private val main = FloatArray(Spell.ID_SLOTS) { 1f }
    private val mana = FloatArray(Spell.ID_SLOTS) { 1f }
    private val cooldown = FloatArray(Spell.ID_SLOTS) { 1f }
    val levels: Map<Spell, Int> = levels.filterValues { it > 0 }.mapValues { it.value.coerceAtMost(MAX_LEVEL) }

    init {
        for ((s, lv) in this.levels) {
            val b = SpellUpgrades.bonus(s, lv)
            main[s.id] = b.powerK
            mana[s.id] = b.manaK
            cooldown[s.id] = b.cooldownK
        }
    }

    val isEmpty: Boolean get() = levels.isEmpty()
    fun level(s: Spell): Int = levels[s] ?: 0
    /** All levels together (shown next to a player's name in the lobby). */
    val totalLevel: Int get() = levels.values.sum()

    /** The spell's main stat multiplier: damage, duration, healing, effect or power. */
    fun powerK(s: Spell): Float = main[s.id]
    /** Damage multiplier: only attack spells upgrade their damage. */
    fun damageK(s: Spell): Float = if (s.role == Role.ATTACK) main[s.id] else 1f
    fun manaK(s: Spell): Float = mana[s.id]
    fun cooldownK(s: Spell): Float = cooldown[s.id]

    /**
     * How upgraded the wizard is overall: the average of (main stat + cheaper mana + shorter
     * cooldown) over the [n] most upgraded spells (a loadout's worth). 0 with no upgrades, about
     * 0.25 with level 5 in five spells and 0.53 with level 20 in five spells.
     */
    fun strength(n: Int = 5): Float {
        if (isEmpty) return 0f
        val top = levels.entries.sortedByDescending { it.value }.take(n)
        return top.sumOf { (s, lv) -> SpellUpgrades.bonus(s, lv).let { b -> (b.main + b.mana + b.cooldown).toDouble() } }.toFloat() / n
    }

    /** Combos get half of the bonus of their spells (on average), so they don't get out of hand. */
    fun comboK(c: Combo): Float {
        if (isEmpty) return 1f
        val avg = c.spells.map { main[it.id] - 1f }.average().toFloat()
        return 1f + avg * COMBO_SHARE
    }

    /** "id:level,id:level". */
    fun encode(): String = levels.entries.joinToString(",") { "${it.key.id}:${it.value}" }

    override fun equals(other: Any?) = other is UpgradeSet && other.levels == levels
    override fun hashCode() = levels.hashCode()

    companion object {
        const val COMBO_SHARE = 0.5f
        /** Only a guard against nonsense from another phone; nobody gets near it by playing. */
        const val MAX_LEVEL = 999
        val NONE = UpgradeSet(emptyMap())

        /** An [encode]d set (from another phone). */
        fun parse(s: String?): UpgradeSet = decode(s).let { if (it.isEmpty()) NONE else UpgradeSet(it) }

        fun decode(s: String?): Map<Spell, Int> {
            if (s.isNullOrBlank()) return emptyMap()
            val out = HashMap<Spell, Int>()
            for (part in s.split(",")) {
                val kv = part.split(":")
                if (kv.size != 2) continue
                val sp = kv[0].toIntOrNull()?.let { Spell.byId(it) } ?: continue
                val lv = kv[1].toIntOrNull()?.coerceIn(0, MAX_LEVEL) ?: continue
                if (lv > 0) out[sp] = lv
            }
            return out
        }
    }
}
