package com.spellcast.duel.recognition

import com.spellcast.duel.game.Spell
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Realistic recognition benchmark: thousands of sloppy drawings of every shape (rotated up to
 * 25 degrees, stretched unevenly, wobbly, jittery, with overshoot, missing ends and hooks, half
 * of them "drawn in the air"), each recognized in random 7-spell loadouts that contain it.
 *
 * Measures, per precision level, how often the right spell is cast, how often it fizzles and how
 * often a wrong spell is cast.
 */
class RecognitionBenchmarkTest {

    class Tally {
        var ok = 0; var fizzle = 0; var wrong = 0
        val total get() = ok + fizzle + wrong
        fun pct(v: Int) = 100.0 * v / total.coerceAtLeast(1)
        override fun toString() = "ok %.1f%%  fizzle %.1f%%  wrong %.2f%%".format(pct(ok), pct(fizzle), pct(wrong))
    }

    @Test
    fun sloppyDrawingsInRandomLoadouts() {
        val spells = Spell.entries

        val byPrecision = Precision.entries.associateWith { Tally() }
        val perSpell = Precision.entries.associateWith { spells.associateWith { Tally() } }
        val confusions = HashMap<String, Int>()
        val loadRnd = Random(99)
        for ((i, a) in analyses.withIndex()) {
            val s = samples[i].first
            repeat(LOADOUTS_PER_SAMPLE) {
                val loadout = (listOf(s) + (spells - s).shuffled(loadRnd).take(Spell.LOADOUT_SIZE - 1)).toSet()
                for (p in Precision.entries) {
                    val r = if (a == null) Recognition(null, 0f) else SpellRecognizer.decide(a, loadout, p)
                    val t = byPrecision.getValue(p)
                    val ts = perSpell.getValue(p).getValue(s)
                    when (r.spell) {
                        s -> { t.ok++; ts.ok++ }
                        null -> { t.fizzle++; ts.fizzle++ }
                        else -> {
                            t.wrong++; ts.wrong++
                            if (p == Precision.NORMAL) confusions.merge("$s -> ${r.spell}", 1, Int::plus)
                        }
                    }
                }
            }
        }
        val report = StringBuilder("Recognition benchmark: ${samples.size} sloppy drawings x $LOADOUTS_PER_SAMPLE random loadouts (analysis $analysisMs ms)\n")
        for (p in Precision.entries) report.append("  %-7s %s\n".format(p.name, byPrecision.getValue(p)))
        report.append("Per spell (EASY | NORMAL):\n")
        for (s in spells) report.append("  %-13s %s | %s\n".format(s.name, perSpell.getValue(Precision.EASY).getValue(s), perSpell.getValue(Precision.NORMAL).getValue(s)))
        // Shapes of spells that are NOT equipped: how often they cast some equipped spell instead.
        val foreign = Precision.entries.associateWith { 0 }.toMutableMap()
        var foreignTotal = 0
        for ((i, a) in analyses.withIndex()) {
            if (i % 4 != 0) continue
            val s = samples[i].first
            repeat(4) {
                val loadout = (spells - s).shuffled(loadRnd).take(Spell.LOADOUT_SIZE).toSet()
                foreignTotal++
                for (p in Precision.entries) if (a != null && SpellRecognizer.decide(a, loadout, p).spell != null) foreign[p] = foreign.getValue(p) + 1
            }
        }
        report.append("Shapes of unequipped spells that cast something: " + Precision.entries.joinToString { "$it %.1f%%".format(100.0 * foreign.getValue(it) / foreignTotal) } + "\n")
        report.append("Wrong casts on NORMAL: " + confusions.entries.sortedByDescending { it.value }.take(15).joinToString { "${it.key}=${it.value}" })
        println(report)
        for (p in listOf(Precision.EASY, Precision.NORMAL)) {
            val t = byPrecision.getValue(p)
            assertTrue("$p accuracy too low:\n$report", t.pct(t.ok) >= 90.0)
            assertTrue("$p too many wrong casts:\n$report", t.pct(t.wrong) <= 2.0)
        }
        val precise = byPrecision.getValue(Precision.PRECISE)
        assertTrue("PRECISE too many wrong casts:\n$report", precise.pct(precise.wrong) <= 1.0)
    }

    /**
     * Every pair of shapes that sloppy drawings make ambiguous (the other spell scoring within
     * the EASY margin of the right one) more than 5% of the time is in [SpellTemplates.similar],
     * so the loadout screen warns about it.
     */
    @Test
    fun similarShapeWarningsCoverRealConfusion() {
        val spells = Spell.entries
        val amb = Array(spells.size) { IntArray(spells.size) }
        val count = IntArray(spells.size)
        for ((i, a) in analyses.withIndex()) {
            val s = samples[i].first
            count[s.ordinal]++
            if (a == null || a.isLine) continue
            val own = a.scores[s.ordinal]
            if (own < 0f) continue // a line spell drawn too crooked to count as a line
            for (o in spells) if (o != s && a.scores[o.ordinal] > own - Precision.EASY.margin) amb[s.ordinal][o.ordinal]++
        }
        val report = StringBuilder("Most ambiguous pairs:\n")
        val missing = ArrayList<String>()
        val pairs = spells.flatMap { a -> spells.filter { it.ordinal > a.ordinal }.map { a to it } }
            .map { (a, b) -> Triple(a, b, (amb[a.ordinal][b.ordinal] + amb[b.ordinal][a.ordinal]).toFloat() / (count[a.ordinal] + count[b.ordinal])) }
            .sortedByDescending { it.third }
        for ((a, b, r) in pairs.take(12)) {
            val listed = SpellTemplates.similar.any { it == a to b || it == b to a }
            report.append("  %-13s %-13s %5.1f%%  %s\n".format(a, b, r * 100, if (listed) "warned" else ""))
            if (r > 0.05f && !listed) missing.add("$a/$b")
        }
        println(report)
        assertTrue("Confusable pairs without a warning: $missing\n$report", missing.isEmpty())
    }

    companion object {
        const val PER_SPELL = 160
        const val LOADOUTS_PER_SAMPLE = 12

        /** (spell, seed, drawn in the air) */
        val samples: List<Triple<Spell, Int, Boolean>> by lazy {
            var seed = 1
            Spell.entries.flatMap { s -> (0 until PER_SPELL).map { Triple(s, seed++, it % 2 == 1) } }
        }
        var analysisMs = 0L

        /** Every sample analyzed once against all spells; loadouts and precision decide later. */
        val analyses: List<SpellRecognizer.Analysis?> by lazy {
            val t0 = System.currentTimeMillis()
            samples.parallelStream().map { (s, sd, air) ->
                SpellRecognizer.analyze(SloppyDrawer.draw(s, Random(sd), air), 80f, Spell.entries, air)
            }.toList().also { analysisMs = System.currentTimeMillis() - t0 }
        }
    }
}

/** Generates human-like sloppy drawings of spell shapes. */
object SloppyDrawer {

    /** The ways people draw each shape: the canonical one plus common styles. */
    fun styles(s: Spell): List<List<Pt>> {
        val c = SpellTemplates.canonical(s)
        val extra: List<List<Pt>> = when (s) {
            Spell.LIGHTNING -> listOf(
                SpellTemplates.poly(0.7f to 0f, 0.25f to 0.45f, 0.75f to 0.55f, 0.3f to 1f),
                SpellTemplates.poly(0f to 0.85f, 0.25f to 0.15f, 0.5f to 0.85f, 0.75f to 0.15f, 1f to 0.85f),
            )
            Spell.SHIELD -> listOf(SpellTemplates.arc(0.5f, 0.5f, 0.45f, 0.4f, 0.0, -2 * PI, 40))
            Spell.VORTEX -> listOf(
                SpellTemplates.spiral(0.5f, 0.5f, 0.5f, 2.0, clockwise = false, outward = true, start = 0.7),
                SpellTemplates.spiral(0.5f, 0.5f, 0.5f, 2.8, clockwise = true, outward = true, start = 2.0),
            )
            Spell.DECOY -> listOf(SpellTemplates.eight(-1f))
            Spell.THORNS, Spell.BLOOD_PACT -> listOf(SpellTemplates.flipX(c))
            Spell.FAMILIAR -> listOf(SpellTemplates.flipY(c))
            else -> emptyList()
        }
        return listOf(c) + extra
    }

    fun draw(s: Spell, rnd: Random, air: Boolean): List<Pt> {
        val styles = styles(s)
        val base = styles[rnd.nextInt(styles.size)]
        var pts = DollarRecognizer.resample(base, 80)
        // Start point of closed shapes and drawing direction.
        if (ShapeMatcher.isClosed(base) && rnd.nextFloat() < 0.7f) {
            val loop = pts.dropLast(1)
            val k = rnd.nextInt(loop.size)
            pts = loop.drop(k) + loop.take(k) + loop[k]
        }
        if (rnd.nextFloat() < 0.5f) pts = pts.reversed()
        // Missing ends.
        if (rnd.nextFloat() < 0.3f) pts = pts.drop(rnd.nextInt(1, 7))
        if (rnd.nextFloat() < 0.3f) pts = pts.dropLast(rnd.nextInt(1, 7))
        // Overshoot past the end (and sometimes before the start).
        fun extend(p: List<Pt>): List<Pt> {
            val a = p[p.size - 3]; val b = p.last()
            val d = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-4f)
            val len = 0.03f + rnd.nextFloat() * 0.09f
            return p + (1..3).map { i -> Pt(b.x + (b.x - a.x) / d * len * i / 3, b.y + (b.y - a.y) / d * len * i / 3) }
        }
        if (rnd.nextFloat() < 0.3f) pts = extend(pts)
        if (rnd.nextFloat() < 0.15f) pts = extend(pts.reversed()).reversed()
        // Wobble across the path.
        val amp = rnd.nextFloat() * 0.04f
        val f1 = 1f + rnd.nextFloat() * 2f; val f2 = 3f + rnd.nextFloat() * 4f
        val p1 = rnd.nextFloat() * 6.28f; val p2 = rnd.nextFloat() * 6.28f
        pts = pts.mapIndexed { i, p ->
            val a = pts[maxOf(0, i - 1)]; val b = pts[minOf(pts.size - 1, i + 1)]
            val d = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-4f)
            val nx = -(b.y - a.y) / d; val ny = (b.x - a.x) / d
            val t = i.toFloat() / pts.size
            val off = amp * (sin(2 * PI.toFloat() * f1 * t + p1) + 0.5f * sin(2 * PI.toFloat() * f2 * t + p2))
            Pt(p.x + nx * off, p.y + ny * off)
        }
        // Hooks at the ends (the hand settling into or out of the stroke).
        fun hook(p: List<Pt>): List<Pt> {
            val a = p[p.size - 3]; val b = p.last()
            val dir = Math.atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble()) + (if (rnd.nextBoolean()) 1 else -1) * (PI * (0.55 + rnd.nextDouble() * 0.4))
            val len = 0.03f + rnd.nextFloat() * 0.04f
            return p + (1..3).map { i -> Pt(b.x + cos(dir).toFloat() * len * i / 3, b.y + sin(dir).toFloat() * len * i / 3) }
        }
        if (rnd.nextFloat() < 0.35f) pts = hook(pts)
        if (rnd.nextFloat() < 0.35f) pts = hook(pts.reversed()).reversed()
        // Uneven stretch and rotation up to 25 degrees.
        val sx = 0.7f + rnd.nextFloat() * 0.6f
        val sy = 0.7f + rnd.nextFloat() * 0.6f
        val rot = Math.toRadians((rnd.nextDouble() * 2 - 1) * 25.0).toFloat()
        val cs = cos(rot); val sn = sin(rot)
        pts = pts.map { p ->
            val x = (p.x - 0.5f) * sx; val y = (p.y - 0.5f) * sy
            Pt(x * cs - y * sn, x * sn + y * cs)
        }
        // Uneven sampling with jitter.
        val jit = rnd.nextFloat() * 0.012f
        val dense = ArrayList<Pt>()
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            val steps = 1 + rnd.nextInt(4)
            for (k in 0 until steps) {
                val t = k.toFloat() / steps
                dense.add(Pt(a.x + (b.x - a.x) * t + (rnd.nextFloat() - 0.5f) * 2 * jit, a.y + (b.y - a.y) * t + (rnd.nextFloat() - 0.5f) * 2 * jit))
            }
        }
        dense.add(pts.last())
        // Air: a couple of stray points from the pinch moment.
        if (air) {
            repeat(rnd.nextInt(3)) { dense.add(0, Pt(dense[0].x + (rnd.nextFloat() - 0.5f) * 0.06f, dense[0].y + (rnd.nextFloat() - 0.5f) * 0.06f)) }
            repeat(rnd.nextInt(3)) { val l = dense.last(); dense.add(Pt(l.x + (rnd.nextFloat() - 0.5f) * 0.06f, l.y + (rnd.nextFloat() - 0.5f) * 0.06f)) }
        }
        val size = 250f + rnd.nextFloat() * 350f
        return dense.map { Pt(540f + it.x * size, 900f + it.y * size) }
    }
}
