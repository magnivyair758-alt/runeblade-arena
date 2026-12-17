package com.spellcast.duel.game

/** What the local player did in one match (for the daily challenge). */
class MatchStats {
    var attempts = 0
    var recognized = 0
    val attackSpells = HashSet<Spell>()
    var heals = 0
    var namedCombos = 0
    var duals = 0
    var blocks = 0
    var meteorHits = 0

    fun reset() {
        attempts = 0; recognized = 0; attackSpells.clear(); heals = 0; namedCombos = 0; duals = 0; blocks = 0; meteorHits = 0
    }

    /** A drawn shape: [spell] is null when it wasn't recognized. */
    fun onAttempt(spell: Spell?) {
        attempts++
        if (spell != null) recognized++
    }

    fun onEvent(e: GameEvent) {
        when (e) {
            is GameEvent.Countdown -> reset()
            is GameEvent.Cast -> if (e.side == Side.ME) {
                for (s in listOfNotNull(e.spell, e.partner)) {
                    if (s.isProjectile) attackSpells.add(s)
                    if (s == Spell.HEAL) heals++
                }
                if (e.partner != null) duals++
                if (e.named != null) namedCombos++
            }
            is GameEvent.Impact -> {
                if (e.target == Side.ME && e.outcome == Outcome.BLOCK) blocks++
                if (e.target == Side.FOE && e.p.from == Side.ME && e.p.has(Spell.METEOR) &&
                    (e.outcome == Outcome.HIT || e.outcome == Outcome.PIERCE)) meteorHits++
            }
            else -> Unit
        }
    }
}
