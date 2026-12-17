package com.spellcast.duel.recognition

import com.spellcast.duel.game.Spell
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Canonical shapes for every spell (unit square, y down) plus several variations each:
 * different start points, drawing directions and proportions.
 *
 * The shapes are checked by SpellConfusionTest (all 26 at once) and RecognitionBenchmarkTest
 * (thousands of sloppy drawings in random 7-spell loadouts).
 */
object SpellTemplates {

    /** The "ideal" shape of each spell, used for demos, the spellbook and the rune display. */
    fun canonical(spell: Spell): List<Pt> = when (spell) {
        Spell.FIREBALL -> poly(0.5f to 0.05f, 0.95f to 0.9f, 0.05f to 0.9f, 0.5f to 0.05f)
        Spell.LIGHTNING -> poly(0.05f to 0.15f, 0.35f to 0.85f, 0.65f to 0.15f, 0.95f to 0.85f)
        Spell.SHIELD -> arc(0.5f, 0.5f, 0.45f, 0.45f, -PI / 2, 2 * PI * 1.02, 48)
        Spell.ICE -> poly(0.1f to 0.1f, 0.5f to 0.9f, 0.9f to 0.1f)
        Spell.VORTEX -> spiral(0.5f, 0.5f, 0.47f, 2.4, clockwise = true, outward = false)
        Spell.HEAL -> poly(0.5f to 0.95f, 0.5f to 0.05f)
        Spell.METEOR -> star(0, clockwise = true)
        Spell.STONE_WALL -> battlement()
        Spell.EARTHQUAKE -> poly(0.05f to 0.05f, 0.95f to 0.05f, 0.05f to 0.95f, 0.95f to 0.95f)
        Spell.POISON_CLOUD -> sShape()
        Spell.MANA_MAGNET -> uShape()
        Spell.DECOY -> eight(1f)
        Spell.TIME_STOP -> infinity(1f)
        Spell.SHADOW_BOLT -> poly(0.05f to 0.05f, 0.95f to 0.05f, 0.38f to 0.95f)
        Spell.LIGHT_BEAM -> poly(0.1f to 0.05f, 0.1f to 0.95f, 0.9f to 0.95f)
        Spell.THORNS -> coil()
        Spell.CAGE -> flipY(uShape())
        Spell.BLOOD_PACT -> heart()
        Spell.FAMILIAR -> alpha()
        Spell.GRAVITY_WELL -> poly(0.05f to 0.1f, 0.95f to 0.1f, 0.5f to 0.95f, 0.05f to 0.1f)
        Spell.LAVA_BURST -> poly(0.05f to 0.95f, 0.5f to 0.05f, 0.95f to 0.95f)
        Spell.BLINK -> poly(0.1f to 0.95f, 0.1f to 0.05f, 0.9f to 0.05f)
        Spell.BUBBLE -> omega()
        Spell.SANDSTORM -> poly(0.05f to 0.05f, 0.95f to 0.05f, 0.05f to 0.95f, 0.95f to 0.95f, 0.05f to 0.05f)
        Spell.CURSE -> question()
        Spell.NOVA -> poly(0.5f to 0.02f, 0.98f to 0.5f, 0.5f to 0.98f, 0.02f to 0.5f, 0.5f to 0.02f)
    }

    /**
     * Shapes that sloppy drawings mix up (measured by RecognitionBenchmarkTest): the loadout
     * screen warns when both spells of a pair are equipped. With such a pair equipped, unclear
     * drawings of either fizzle instead of casting the wrong spell.
     */
    val similar: List<Pair<Spell, Spell>> = listOf(
        Spell.SANDSTORM to Spell.DECOY,
        Spell.FIREBALL to Spell.GRAVITY_WELL,
        Spell.GRAVITY_WELL to Spell.BLOOD_PACT,
        Spell.SHADOW_BOLT to Spell.CURSE,
        Spell.SHIELD to Spell.NOVA,
    )

    /** Spells recognized by the line check instead of templates (upward and sideways lines). */
    val lineSpells = setOf(Spell.HEAL)

    /** Built-in templates of each spell (lines have none). */
    val bySpell: Map<Spell, List<ShapeTemplate>> by lazy {
        build().groupBy({ it.first }, { ShapeTemplate(it.first.name, it.second) })
    }

    /**
     * The variations of every shape. Start points and drawing directions need no templates of
     * their own ([ShapeMatcher] tries them all), so these cover proportions and styles.
     */
    private fun build(): List<Pair<Spell, List<Pt>>> {
        val out = ArrayList<Pair<Spell, List<Pt>>>()
        fun add(spell: Spell, pts: List<Pt>) { out.add(spell to pts) }

        // Triangle: three proportions.
        add(Spell.FIREBALL, poly(0.5f to 0f, 1f to 0.9f, 0f to 0.9f, 0.5f to 0f))
        add(Spell.FIREBALL, poly(0.5f to 0f, 1f to 1f, 0f to 1f, 0.5f to 0f))
        add(Spell.FIREBALL, poly(0.5f to 0f, 0.8f to 1f, 0.2f to 1f, 0.5f to 0f))

        // Zigzag: 3, 4 and 5 strokes starting high or low, and a vertical bolt.
        for (segments in 3..5) {
            val ltr = (0..segments).map { i -> (i.toFloat() / segments) to (if (i % 2 == 0) 0.15f else 0.85f) }
            add(Spell.LIGHTNING, poly(*ltr.toTypedArray()))
            add(Spell.LIGHTNING, poly(*ltr.map { it.first to (1f - it.second) }.toTypedArray()))
        }
        add(Spell.LIGHTNING, poly(0.7f to 0f, 0.25f to 0.45f, 0.75f to 0.55f, 0.3f to 1f))
        add(Spell.LIGHTNING, poly(0.3f to 0f, 0.75f to 0.45f, 0.25f to 0.55f, 0.7f to 1f))

        // Circle and ellipses.
        add(Spell.SHIELD, arc(0.5f, 0.5f, 0.5f, 0.5f, -PI / 2, 2 * PI, 48))
        add(Spell.SHIELD, arc(0.5f, 0.5f, 0.5f, 0.38f, -PI / 2, 2 * PI, 48))
        add(Spell.SHIELD, arc(0.5f, 0.5f, 0.38f, 0.5f, -PI / 2, 2 * PI, 48))

        // V: several opening widths, and a lopsided one.
        for (w in listOf(0.5f, 0.35f, 0.25f)) add(Spell.ICE, poly((0.5f - w) to 0f, 0.5f to 1f, (0.5f + w) to 0f))
        add(Spell.ICE, poly(0.05f to 0f, 0.4f to 1f, 0.95f to 0.05f))
        add(Spell.ICE, poly(0.05f to 0.05f, 0.6f to 1f, 0.95f to 0f))

        // Spiral: both turning directions, 1.7 to 3.1 turns, eight start angles.
        for (cw in listOf(true, false)) for (turns in listOf(1.7, 2.4, 3.1)) for (k in 0 until 8) {
            add(Spell.VORTEX, spiral(0.5f, 0.5f, 0.5f, turns, cw, outward = true, start = -PI / 2 + k * PI / 4))
        }

        // Star.
        add(Spell.METEOR, star(0, clockwise = true))

        // ---- expansion shapes ----
        add(Spell.STONE_WALL, battlement())
        add(Spell.STONE_WALL, poly(0f to 1f, 0f to 0f, 0.3f to 0f, 0.3f to 0.5f, 0.7f to 0.5f, 0.7f to 0f, 1f to 0f, 1f to 1f))
        add(Spell.EARTHQUAKE, poly(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f))
        add(Spell.POISON_CLOUD, sShape())
        add(Spell.MANA_MAGNET, uShape())
        for (d in listOf(1f, -1f)) add(Spell.DECOY, eight(d))
        for (d in listOf(1f, -1f)) add(Spell.TIME_STOP, infinity(d))
        add(Spell.SHADOW_BOLT, poly(0f to 0f, 1f to 0f, 0.35f to 1f))
        add(Spell.LIGHT_BEAM, poly(0f to 0f, 0f to 1f, 1f to 1f))
        for (c in listOf(coil(), coil(2, 0.16), coil(4, 0.09), coil(3, 0.17, 0.4))) { add(Spell.THORNS, c); add(Spell.THORNS, flipX(c)) }
        add(Spell.CAGE, flipY(uShape()))
        heart().let { add(Spell.BLOOD_PACT, it); add(Spell.BLOOD_PACT, flipX(it)) }
        alpha().let { add(Spell.FAMILIAR, it); add(Spell.FAMILIAR, flipY(it)) }
        add(Spell.GRAVITY_WELL, poly(0f to 0f, 1f to 0f, 0.5f to 1f, 0f to 0f))
        add(Spell.LAVA_BURST, poly(0f to 1f, 0.5f to 0f, 1f to 1f))
        add(Spell.BLINK, poly(0f to 1f, 0f to 0f, 1f to 0f))
        add(Spell.BUBBLE, omega())
        poly(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f, 0f to 0f).let { add(Spell.SANDSTORM, it); add(Spell.SANDSTORM, flipX(it)) }
        add(Spell.CURSE, question())
        add(Spell.NOVA, poly(0.5f to 0f, 1f to 0.5f, 0.5f to 1f, 0f to 0.5f, 0.5f to 0f))

        return out
    }

    // ---- shape helpers ----

    fun poly(vararg v: Pair<Float, Float>): List<Pt> = v.map { Pt(it.first, it.second) }

    fun arc(cx: Float, cy: Float, rx: Float, ry: Float, start: Double, sweep: Double, n: Int): List<Pt> =
        (0..n).map { i ->
            val a = start + sweep * i / n
            Pt(cx + rx * cos(a).toFloat(), cy + ry * sin(a).toFloat())
        }

    fun spiral(cx: Float, cy: Float, r: Float, turns: Double, clockwise: Boolean, outward: Boolean, start: Double = -PI / 2): List<Pt> {
        val n = (turns * 40).toInt()
        val pts = (0..n).map { i ->
            val t = i.toDouble() / n
            val a = start + (if (clockwise) 1 else -1) * t * turns * 2 * PI
            val rr = r * (0.12 + 0.88 * t)
            Pt(cx + (rr * cos(a)).toFloat(), cy + (rr * sin(a)).toFloat())
        }
        return if (outward) pts else pts.reversed()
    }

    /** One-stroke pentagram starting at vertex [start] (0 = top). */
    fun star(start: Int, clockwise: Boolean): List<Pt> {
        val vertices = (0..4).map { i ->
            val a = -PI / 2 + i * 2 * PI / 5
            Pt(0.5f + 0.5f * cos(a).toFloat(), 0.52f + 0.5f * sin(a).toFloat())
        }
        val step = if (clockwise) 2 else 3 // skip one vertex each time
        return (0..5).map { k -> vertices[(start + k * step) % 5] }
    }

    fun flipX(p: List<Pt>) = p.map { Pt(1f - it.x, it.y) }
    fun flipY(p: List<Pt>) = p.map { Pt(it.x, 1f - it.y) }

    /** Scales a shape into the unit square. */
    private fun fit(p: List<Pt>): List<Pt> {
        val b = DollarRecognizer.bounds(p)
        val w = (b[2] - b[0]).coerceAtLeast(1e-4f)
        val h = (b[3] - b[1]).coerceAtLeast(1e-4f)
        return p.map { Pt((it.x - b[0]) / w, (it.y - b[1]) / h) }
    }

    /** Castle wall outline: up, a tower top, down into the gap, up, the other tower, down. */
    fun battlement() = poly(0f to 1f, 0f to 0f, 0.33f to 0f, 0.33f to 0.4f, 0.67f to 0.4f, 0.67f to 0f, 1f to 0f, 1f to 1f)

    /** S: over the top bowl from the right, then around the bottom bowl. */
    fun sShape(): List<Pt> {
        val a = arc(0.5f, 0.27f, 0.42f, 0.25f, -0.35, -(PI * 1.5 - 0.35), 30)
        val b = arc(0.5f, 0.73f, 0.42f, 0.25f, -PI / 2, PI * 1.5 - 0.35, 30)
        return a + b.drop(1)
    }

    /** U with straight sides (a magnet). */
    fun uShape(): List<Pt> = listOf(Pt(0f, 0f), Pt(0f, 0.5f)) + arc(0.5f, 0.5f, 0.5f, 0.5f, PI, -PI, 24).drop(1).dropLast(1) + listOf(Pt(1f, 0.5f), Pt(1f, 0f))

    /** Upright figure eight from the top; [d] = which way the first loop goes. */
    fun eight(d: Float): List<Pt> = (0..80).map { i ->
        Pt(0.5f + d * 0.45f * sin(4 * PI * i / 80).toFloat(), 0.5f - 0.5f * cos(2 * PI * i / 80).toFloat())
    }

    /** Lying eight (infinity) from its center. */
    fun infinity(d: Float): List<Pt> = (0..80).map { i ->
        Pt(0.5f + 0.5f * sin(2 * PI * i / 80).toFloat(), 0.5f - d * 0.42f * sin(4 * PI * i / 80).toFloat())
    }

    /** Three loops drawn left to right, like a curling vine. */
    fun coil(loops: Int = 3, width: Double = 0.12, height: Double = 0.35): List<Pt> {
        val n = 40 * loops
        return (0..n).map { i ->
            val t = i.toDouble() / n
            val a = 2 * PI * loops * t
            Pt((0.1 + 0.7 * t - width * sin(a)).toFloat(), (0.9 - height * (1 - cos(a))).toFloat())
        }
    }

    /** Fish-like alpha: a loop on the left, tails crossing to the right. */
    fun alpha(): List<Pt> {
        val t0 = 1.55
        return flipX(fit((0..90).map { i ->
            val t = -t0 + 2 * t0 * i / 90
            Pt((t * t).toFloat(), (t.pow(3) - t).toFloat())
        }))
    }

    /** Heart from its bottom tip, left lobe first. */
    fun heart(): List<Pt> {
        val pts = (0..80).map { i ->
            val t = 2 * PI * i / 80
            val x = 16 * sin(t).pow(3)
            val y = 13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)
            Pt(x.toFloat(), (-y).toFloat())
        }
        return fit(pts.subList(40, 81) + pts.subList(1, 41))
    }

    /** Omega: a foot, the round body, the other foot. */
    fun omega(): List<Pt> = listOf(Pt(0f, 1f), Pt(0.3f, 1f)) + arc(0.5f, 0.45f, 0.35f, 0.45f, PI * 0.65, PI * 1.7, 36) + listOf(Pt(1f, 1f))

    /** Question mark without the dot: the hook, then straight down. */
    fun question(): List<Pt> = arc(0.5f, 0.3f, 0.4f, 0.28f, PI * 1.05, PI * 1.45, 30) + listOf(Pt(0.5f, 0.62f), Pt(0.5f, 0.95f))
}
