package com.spellcast.duel.recognition

import com.spellcast.duel.game.Spell
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class SpellRecognizerTest {

    /** Simulates a human drawing: random size, slight rotation/stretch, wobble and uneven sampling. */
    private fun humanize(shape: List<Pt>, rnd: Random): List<Pt> {
        val size = 300f + rnd.nextFloat() * 500f
        val rot = (rnd.nextFloat() - 0.5f) * 0.5f // about +-14 degrees
        val sx = 0.8f + rnd.nextFloat() * 0.4f
        val sy = 0.8f + rnd.nextFloat() * 0.4f
        val dense = ArrayList<Pt>()
        for (i in 1 until shape.size) {
            val a = shape[i - 1]
            val b = shape[i]
            val steps = 4 + rnd.nextInt(10)
            for (s in 0 until steps) {
                val t = s.toFloat() / steps
                dense.add(Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            }
        }
        dense.add(shape.last())
        val wob = 0.025f
        var phase = rnd.nextFloat() * 6f
        return dense.map { p ->
            phase += 0.3f
            val x = (p.x - 0.5f) * sx + sin(phase) * wob + (rnd.nextFloat() - 0.5f) * 0.02f
            val y = (p.y - 0.5f) * sy + cos(phase * 1.3f) * wob + (rnd.nextFloat() - 0.5f) * 0.02f
            Pt(
                500f + size * (x * cos(rot) - y * sin(rot)),
                900f + size * (x * sin(rot) + y * cos(rot))
            )
        }
    }

    @Test
    fun recognizesHumanizedShapes() {
        val rnd = Random(42)
        val variants = mapOf(
            Spell.FIREBALL to listOf(SpellTemplates.canonical(Spell.FIREBALL),
                SpellTemplates.poly(0.05f to 0.9f, 0.5f to 0.05f, 0.95f to 0.9f, 0.05f to 0.9f)),
            Spell.LIGHTNING to listOf(SpellTemplates.canonical(Spell.LIGHTNING),
                SpellTemplates.poly(0.7f to 0f, 0.25f to 0.45f, 0.75f to 0.55f, 0.3f to 1f)),
            Spell.SHIELD to listOf(SpellTemplates.canonical(Spell.SHIELD),
                SpellTemplates.arc(0.5f, 0.5f, 0.45f, 0.45f, 0.0, -2 * Math.PI, 40)),
            Spell.ICE to listOf(SpellTemplates.canonical(Spell.ICE)),
            Spell.VORTEX to listOf(SpellTemplates.canonical(Spell.VORTEX),
                SpellTemplates.spiral(0.5f, 0.5f, 0.5f, 2.2, clockwise = false, outward = true)),
            Spell.HEAL to listOf(SpellTemplates.canonical(Spell.HEAL)),
            Spell.METEOR to listOf(SpellTemplates.canonical(Spell.METEOR), SpellTemplates.star(2, false)),
        )
        val report = StringBuilder()
        var worst = 1f
        for ((spell, shapes) in variants) {
            var ok = 0
            var total = 0
            val wrong = HashMap<String, Int>()
            for (shape in shapes) repeat(150) {
                val r = SpellRecognizer.recognize(humanize(shape, rnd), 80f)
                total++
                if (r.spell == spell) ok++ else wrong.merge(r.spell?.name ?: "FIZZLE(${r.closest})", 1, Int::plus)
            }
            val rate = ok.toFloat() / total
            worst = minOf(worst, rate)
            report.append("$spell: ${"%.1f".format(rate * 100)}%  wrong=$wrong\n")
        }
        println(report)
        assertTrue("Recognition too weak:\n$report", worst >= 0.9f)
    }

    /**
     * Random scribbles with the default loadout. Easy precision is forgiving on purpose, so it
     * accepts more of them (smooth random strokes are often nearly straight lines = Heal).
     */
    @Test
    fun rejectsMostScribbles() {
        val rnd = Random(7)
        val n = 400
        val strokes = (0 until n).map {
            val pts = ArrayList<Pt>()
            var x = 500f; var y = 900f
            var vx = 0f; var vy = 0f
            repeat(40 + rnd.nextInt(60)) {
                vx += (rnd.nextFloat() - 0.5f) * 30f
                vy += (rnd.nextFloat() - 0.5f) * 30f
                x += vx; y += vy
                pts.add(Pt(x, y))
            }
            pts
        }
        val limits = mapOf(Precision.EASY to 0.45, Precision.NORMAL to 0.38, Precision.PRECISE to 0.3)
        for ((p, limit) in limits) {
            val hits = HashMap<String, Int>()
            var accepted = 0
            for (pts in strokes) {
                val r = SpellRecognizer.recognize(pts, 80f, Spell.classic, precision = p)
                if (r.spell != null) { accepted++; hits.merge(r.spell.name, 1, Int::plus) }
            }
            println("Scribbles accepted on $p: $accepted / $n  $hits")
            assertTrue("Too many scribbles accepted on $p: $accepted $hits", accepted < n * limit)
        }
    }

    @Test
    fun verticalLinesAreHealEitherWay() {
        val down = (0..20).map { Pt(500f, 300f + it * 30f) }
        assertTrue(SpellRecognizer.recognize(down, 80f).spell == Spell.HEAL)
        assertTrue(SpellRecognizer.recognize(down.reversed(), 80f).spell == Spell.HEAL)
        // A diagonal line is neither Heal nor Wind Blade.
        val diag = (0..20).map { Pt(300f + it * 30f, 300f + it * 30f) }
        assertTrue(SpellRecognizer.recognize(diag, 80f).spell == null)
    }

    private fun drawn(s: Spell, size: Float = 300f) =
        DollarRecognizer.resample(SpellTemplates.canonical(s), 50).map { Pt(400f + it.x * size, 600f + it.y * size) }

    @Test
    fun teachingKeepsOnlyDrawingsThatLookLikeTheSpell() {
        val all = Spell.entries
        assertTrue(SpellRecognizer.checkTeaching(drawn(Spell.METEOR), 80f, Spell.METEOR, all, false).ok)
        // Another spell's shape, a straight line, a line spell and a tiny scribble are refused.
        assertTrue(!SpellRecognizer.checkTeaching(drawn(Spell.ICE), 80f, Spell.METEOR, all, false).ok)
        assertTrue(!SpellRecognizer.checkTeaching(drawn(Spell.HEAL), 80f, Spell.METEOR, all, false).ok)
        assertTrue(!SpellRecognizer.checkTeaching(drawn(Spell.HEAL), 80f, Spell.HEAL, all, false).ok)
        assertTrue(!SpellRecognizer.checkTeaching(drawn(Spell.METEOR, 30f), 80f, Spell.METEOR, all, false).ok)
    }

    @Test
    fun personalShapesTeachAnOddStyle() {
        // Someone whose "lightning" is a row of curly loops (nothing like the built-in zigzag).
        val style = SpellTemplates.coil().map { Pt(400f + it.x * 300f, 500f + it.y * 300f) }
        val loadout = Spell.classic
        val before = SpellRecognizer.recognize(style, 80f, loadout, precision = Precision.PRECISE)
        SpellRecognizer.setPersonal(mapOf(Spell.LIGHTNING to listOf(com.spellcast.duel.data.PersonalShapes.normalize(style))))
        try {
            val after = SpellRecognizer.recognize(style.map { Pt(it.x * 1.1f + 20f, it.y * 0.95f) }, 80f, loadout, precision = Precision.PRECISE)
            println("odd style before=$before after=$after")
            assertTrue("the odd style isn't lightning before teaching: $before", before.spell != Spell.LIGHTNING)
            assertTrue("personal shape should be recognized: $after", after.spell == Spell.LIGHTNING)
        } finally {
            SpellRecognizer.setPersonal(emptyMap())
        }
    }

    @Test
    fun fizzleTellsWhichSpellItWasCloseTo() {
        val loadout = listOf(Spell.FIREBALL, Spell.SHIELD)
        val near = Recognition(null, 0.7f, Spell.FIREBALL, Spell.SHIELD, 0.4f)
        assertTrue(SpellRecognizer.fizzleHint(near, loadout)!!.startsWith("כמעט! "))
        assertTrue(SpellRecognizer.fizzleHint(near, loadout)!!.endsWith("% כדור אש"))
        val both = Recognition(null, 0.85f, Spell.FIREBALL, Spell.SHIELD, 0.84f, ambiguous = true)
        assertTrue(SpellRecognizer.fizzleHint(both, loadout)!!.contains("מגן"))
        val notMine = Recognition(null, 0.9f, Spell.HEAL)
        assertTrue(SpellRecognizer.fizzleHint(notMine, loadout) == "ריפוי לא בערכה שלך")
        assertTrue(SpellRecognizer.fizzleHint(Recognition(null, 0.2f, Spell.FIREBALL), loadout) == null)
        assertTrue(SpellRecognizer.fizzleHint(Recognition(Spell.FIREBALL, 0.9f), loadout) == null)
    }
}
