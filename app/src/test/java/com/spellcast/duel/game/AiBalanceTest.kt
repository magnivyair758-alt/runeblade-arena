package com.spellcast.duel.game

import org.junit.Test
import kotlin.random.Random

/** Prints AI win rates against a simulated human (casts every 1-2 s, sometimes shields in time). */
class AiBalanceTest {
    @Test
    fun winRates() {
        for (d in Difficulty.entries) {
            var aiWins = 0
            val games = 40
            repeat(games) { g ->
                val engine = DuelEngine(Wizard("me", 0, 0, 10), Wizard("ai", 0, 0, d.level))
                val ai = AiWizard(engine, d)
                val rnd = Random(g * 31 + d.ordinal)
                var t = 0f
                var next = 1.5f
                val seen = HashSet<Int>()
                while (engine.phase.value != Phase.OVER && t < 600f) {
                    val dt = 1f / 30f
                    t += dt
                    if (engine.phase.value == Phase.FIGHT) {
                        // A human-ish player: reacts to ~45% of incoming spells with a shield after 0.6 s.
                        for (p in engine.incoming(Side.ME)) if (seen.add(p.id) && rnd.nextFloat() < 0.45f && p.duration > 0.9f) next = minOf(next, t + 0.6f).also { engine.castLocal(Spell.SHIELD, true) }
                        if (t > next) {
                            next = t + 1.0f + rnd.nextFloat()
                            val s = when {
                                engine.me.mana >= 99f -> Spell.METEOR
                                engine.me.hp < 40 && rnd.nextFloat() < 0.4f -> Spell.HEAL
                                else -> listOf(Spell.FIREBALL, Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING)[rnd.nextInt(4)]
                            }
                            engine.castLocal(s, true)
                        }
                    }
                    engine.update(dt); ai.update(dt); engine.events.clear()
                }
                if (engine.winner.value == Side.FOE) aiWins++
            }
            println("BALANCE $d: AI wins $aiWins / $games")
        }
    }
}
