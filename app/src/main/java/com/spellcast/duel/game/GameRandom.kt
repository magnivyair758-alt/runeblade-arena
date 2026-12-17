package com.spellcast.duel.game

import kotlin.random.Random

/**
 * The random source for game logic (bosses, the AI, the engine). Tests swap [source] for a
 * seeded one so a simulated fight repeats exactly; visuals keep using [Random.Default].
 */
object GameRandom : Random() {
    @Volatile var source: Random = Random.Default
    override fun nextBits(bitCount: Int): Int = source.nextBits(bitCount)
}
