package com.spellcast.duel.game

/**
 * Every multiplier a wizard's spells get, in one place: the engine reads all spell values
 * (damage, healing, durations, statuses, combos, mana) through this, never the upgrades directly.
 * Only "חנות הקסם" upgrades change it: every player plays by the same rules.
 */
class SpellPower(val upgrades: UpgradeSet) {
    /** Every effect value: damage, healing, durations, statuses, summons, combo effects. */
    val fx: Float get() = 1f
    /** Mana cost of a spell. */
    fun mana(s: Spell): Float = upgrades.manaK(s)
    /** The extra mana a combo takes. */
    val comboMana: Float get() = 1f
    fun cooldown(s: Spell): Float = upgrades.cooldownK(s)
    /** Damage of the spell itself. */
    fun damage(s: Spell): Float = upgrades.damageK(s)
    /** The spell's main effect: duration, healing, status strength or power. */
    fun main(s: Spell): Float = upgrades.powerK(s)
    /** A named combo's strength. */
    fun combo(c: Combo): Float = upgrades.comboK(c)

    companion object {
        val NONE = SpellPower(UpgradeSet.NONE)
    }
}
