package com.spellcast.duel.recognition

import com.spellcast.duel.game.Spell
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Confusion matrix over all 26 spell shapes: noisy drawings of every shape are recognized
 * against every other spell at once, except the few it's known to look like
 * ([SpellTemplates.similar], which the loadout screen warns about).
 */
class SpellConfusionTest {

    /**
     * A human-like drawing: the shape is resampled evenly (so curves and polygons get the same
     * noise), then randomly sized, rotated about +-14 degrees, stretched, wobbled and jittered.
     */
    private fun humanize(shape: List<Pt>, rnd: Random): List<Pt> {
        val even = DollarRecognizer.resample(shape, 40)
        val size = 300f + rnd.nextFloat() * 500f
        val rot = (rnd.nextFloat() - 0.5f) * 0.5f
        val sx = 0.8f + rnd.nextFloat() * 0.4f
        val sy = 0.8f + rnd.nextFloat() * 0.4f
        val dense = ArrayList<Pt>()
        for (i in 1 until even.size) {
            val a = even[i - 1]
            val b = even[i]
            val steps = 4 + rnd.nextInt(10)
            for (s in 0 until steps) {
                val t = s.toFloat() / steps
                dense.add(Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            }
        }
        dense.add(even.last())
        val wob = 0.025f
        var phase = rnd.nextFloat() * 6f
        return dense.map { p ->
            phase += 0.3f
            val x = (p.x - 0.5f) * sx + sin(phase) * wob + (rnd.nextFloat() - 0.5f) * 0.02f
            val y = (p.y - 0.5f) * sy + cos(phase * 1.3f) * wob + (rnd.nextFloat() - 0.5f) * 0.02f
            Pt(500f + size * (x * cos(rot) - y * sin(rot)), 900f + size * (x * sin(rot) + y * cos(rot)))
        }
    }

    /** The ways people draw each shape (start points and directions the templates cover). */
    private fun drawings(s: Spell): List<List<Pt>> {
        val c = SpellTemplates.canonical(s)
        val extra: List<List<Pt>> = when (s) {
            Spell.FIREBALL -> listOf(SpellTemplates.poly(0.05f to 0.9f, 0.5f to 0.05f, 0.95f to 0.9f, 0.05f to 0.9f))
            Spell.LIGHTNING -> listOf(SpellTemplates.poly(0.7f to 0f, 0.25f to 0.45f, 0.75f to 0.55f, 0.3f to 1f))
            Spell.SHIELD -> listOf(
                SpellTemplates.arc(0.5f, 0.5f, 0.45f, 0.45f, 0.0, -2 * Math.PI, 40),
                SpellTemplates.arc(0.5f, 0.5f, 0.45f, 0.45f, Math.PI, 2 * Math.PI, 40),
            )
            Spell.ICE, Spell.TIME_STOP -> listOf(c.reversed())
            Spell.VORTEX -> listOf(
                SpellTemplates.spiral(0.5f, 0.5f, 0.5f, 2.2, clockwise = false, outward = true),
                SpellTemplates.spiral(0.5f, 0.5f, 0.5f, 2.0, clockwise = true, outward = true, start = 0.4),
            )
            Spell.METEOR -> listOf(SpellTemplates.star(2, false))
            Spell.DECOY -> listOf(SpellTemplates.eight(-1f))
            Spell.THORNS, Spell.BLOOD_PACT -> listOf(SpellTemplates.flipX(c))
            Spell.FAMILIAR -> listOf(SpellTemplates.flipY(c))
            Spell.GRAVITY_WELL -> listOf(SpellTemplates.poly(0.5f to 0.95f, 0.05f to 0.1f, 0.95f to 0.1f, 0.5f to 0.95f))
            else -> emptyList()
        }
        return listOf(c) + extra
    }

    @Test
    fun allShapesAreDistinct() {
        val rnd = Random(42)
        val spells = Spell.entries
        val matrix = Array(spells.size) { IntArray(spells.size + 1) } // last column = fizzle
        val totals = IntArray(spells.size)
        for (s in spells) for (shape in drawings(s)) repeat(PER_SHAPE) {
            val partners = SpellTemplates.similar.mapNotNull { (a, b) -> if (a == s) b else if (b == s) a else null }
            val r = SpellRecognizer.recognize(humanize(shape, rnd), 80f, spells - partners.toSet())
            totals[s.ordinal]++
            matrix[s.ordinal][r.spell?.ordinal ?: spells.size]++
        }
        val report = StringBuilder("Confusion matrix (row = drawn, only non-zero cells):\n")
        var worst = 1f
        for (s in spells) {
            val row = matrix[s.ordinal]
            val rate = row[s.ordinal].toFloat() / totals[s.ordinal]
            worst = minOf(worst, rate)
            val wrong = row.withIndex().filter { it.value > 0 && it.index != s.ordinal }
                .joinToString(" ") { (i, n) -> "${if (i == spells.size) "FIZZLE" else spells[i].name}=$n" }
            report.append("%-13s %5.1f%%  %s\n".format(s.name, rate * 100, wrong))
        }
        println(report)
        assertTrue("Some shapes are confused:\n$report", worst >= 0.9f)
    }

    @Test
    fun equippedSetsRejectScribbles() {
        // Random loadouts of 7: scribbles should rarely become a spell.
        val rnd = Random(7)
        val loadRnd = Random(3)
        var accepted = 0
        var precise = 0
        val n = 300
        repeat(n) { i ->
            val loadout = if (i % 3 == 0) Spell.classic else Spell.entries.shuffled(loadRnd).take(Spell.LOADOUT_SIZE)
            val pts = ArrayList<Pt>()
            var x = 500f; var y = 900f; var vx = 0f; var vy = 0f
            repeat(40 + rnd.nextInt(60)) {
                vx += (rnd.nextFloat() - 0.5f) * 30f
                vy += (rnd.nextFloat() - 0.5f) * 30f
                x += vx; y += vy
                pts.add(Pt(x, y))
            }
            if (SpellRecognizer.recognize(pts, 80f, loadout, precision = Precision.EASY).spell != null) accepted++
            if (SpellRecognizer.recognize(pts, 80f, loadout, precision = Precision.PRECISE).spell != null) precise++
        }
        println("Scribbles accepted with 7 equipped: easy $accepted / $n, precise $precise / $n")
        assertTrue("Too many scribbles accepted: $accepted", accepted < n * 0.4)
        assertTrue("Too many scribbles accepted on precise: $precise", precise < n * 0.25)
    }

    @Test
    fun onlyEquippedSpellsAreRecognized() {
        val rnd = Random(11)
        val loadout = listOf(Spell.FIREBALL, Spell.SHIELD, Spell.STONE_WALL, Spell.THORNS, Spell.BUBBLE, Spell.CURSE, Spell.NOVA)
        for (s in Spell.entries) repeat(20) {
            val r = SpellRecognizer.recognize(humanize(SpellTemplates.canonical(s), rnd), 80f, loadout)
            assertTrue("$s became ${r.spell} with a loadout without it", r.spell == null || r.spell in loadout)
        }
        // Lines: a sideways line casts nothing (Wind Blade is gone), upward is Heal only when equipped.
        val side = (0..20).map { Pt(200f + it * 30f, 900f) }
        assertTrue(SpellRecognizer.recognize(side, 80f, loadout).spell == null)
        assertTrue(SpellRecognizer.recognize(side, 80f, Spell.entries).spell == null)
        val up = (0..20).map { Pt(500f, 900f - it * 30f) }
        assertTrue(SpellRecognizer.recognize(up.reversed(), 80f, loadout).spell == null)
        assertTrue(SpellRecognizer.recognize(up, 80f, loadout).spell == null)
        assertTrue(SpellRecognizer.recognize(up, 80f, Spell.classic).spell == Spell.HEAL)
    }

    companion object {
        const val PER_SHAPE = 40
    }
}
