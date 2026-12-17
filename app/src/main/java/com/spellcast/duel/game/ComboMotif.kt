package com.spellcast.duel.game

import com.spellcast.duel.fx.PK
import kotlin.random.Random

/**
 * The procedural look of a generated combo. It is rolled from the combo's own pair of spells,
 * so the same pair always looks the same, and no two generated combos share a motif.
 */
class ComboMotif(
    val shape: Shape,
    /** Arms, spikes, petals or comets (3..8). */
    val arms: Int,
    val clockwise: Boolean,
    /** Particle kind: [PK.GLOW], [PK.SPARK] or [PK.FIRE]. */
    val kind: Int,
    /** Whether the second spell leads the colors. */
    val swap: Boolean,
    /** A second, echoing pulse. */
    val echo: Boolean,
) {
    enum class Shape { SPIRAL, STAR, PETALS, HELIX, LATTICE, COMETS, FOUNTAIN, CROWN }

    /** Everything that makes the motif look different, packed into one number. */
    val code: Int
        get() = ((((shape.ordinal * 8 + arms) * 2 + (if (clockwise) 1 else 0)) * 4 + kind) * 2 + (if (swap) 1 else 0)) * 2 + (if (echo) 1 else 0)

    companion object {
        private val KINDS = intArrayOf(PK.GLOW, PK.SPARK, PK.FIRE)

        /** Combos that get a procedural motif: the generated ones (classics and signatures have their own art). */
        fun applies(c: Combo): Boolean = !c.isClassic && !c.isTriple && c.recipe != Combo.Recipe.SIGNATURE

        /** Stable seed of a pair: spell names, so it survives reordering of the enum. */
        fun seed(c: Combo): Long = c.spells.map { it.name }.sorted().fold(0x5EEDL) { a, n -> a * 1_000_003L + n.hashCode() }

        private fun roll(r: Random) = ComboMotif(
            Shape.entries[r.nextInt(Shape.entries.size)], 3 + r.nextInt(6), r.nextBoolean(),
            KINDS[r.nextInt(KINDS.size)], r.nextBoolean(), r.nextBoolean(),
        )

        private val table: Map<Combo, ComboMotif> by lazy {
            val used = HashSet<Int>()
            val out = HashMap<Combo, ComboMotif>()
            for (c in Combo.pairs.filter(::applies).sortedBy { seed(it) }) {
                var salt = 0L
                var m: ComboMotif
                do {
                    m = roll(Random(seed(c) + salt * 7919L))
                    salt++
                } while (!used.add(m.code))
                out[c] = m
            }
            out
        }

        fun of(c: Combo): ComboMotif? = table[c]
    }
}
