package com.spellcast.duel.fx

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.spellcast.duel.game.Element
import com.spellcast.duel.game.GraphicsQuality
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * The three stages of every attack, on top of each spell's own effects:
 * - cast: a rune circle that spins open at the hand, motes gathering into it and a charge glow;
 * - travel: an outer halo and a white-hot core around the shot, and motes shed behind it;
 * - impact: a flash, a double shockwave (one on the floor), sparks and what the element leaves
 *   behind (embers and a scorch mark, ice spikes, electric arcs, cracks, a puddle...).
 * Also the ripple on a shield (block / reflect) and a small poof for misses and fizzles.
 *
 * Every effect lives in a fixed pool (no allocation while fighting) and the amounts follow the
 * graphics quality.
 */
class AttackFx(private val density: Float, private val fx: EffectLayer) {
    var quality = GraphicsQuality.HIGH

    /** How much of everything to make at this quality. */
    val amount: Float get() = when (quality) { GraphicsQuality.LOW -> 0.4f; GraphicsQuality.MEDIUM -> 0.7f; GraphicsQuality.HIGH -> 1f }

    private fun dp(v: Float) = v * density
    private fun n(base: Float) = max(1, (base * amount).toInt())
    private fun rnd(v: Float) = (Random.nextFloat() - 0.5f) * 2f * v

    // ------------------------------------------------------------------
    // Pools
    // ------------------------------------------------------------------

    private class Rune {
        var alive = false
        var x = 0f; var y = 0f; var r = 0f; var color = 0
        var life = 0f; var max = 1f; var spin = 1f; var sides = 6; var phase = 0f
    }

    private class Glow {
        var alive = false
        var x = 0f; var y = 0f; var r = 0f; var color = 0
        var life = 0f; var max = 1f; var grow = false
    }

    private class Ripple {
        var alive = false
        var x = 0f; var y = 0f; var r0 = 0f; var r1 = 0f; var flat = 1f; var color = 0
        var life = 0f; var max = 1f; var width = 0f; var arc = 360f; var start = 0f
    }

    /** What an impact leaves on the floor for a moment. */
    private class Remain {
        var alive = false
        var kind = 0
        var x = 0f; var y = 0f; var size = 0f; var color = 0
        var life = 0f; var max = 1f; var seed = 0; var timer = 0f
    }

    private val runes = Array(24) { Rune() }
    private val glows = Array(48) { Glow() }
    private val ripples = Array(40) { Ripple() }
    private val remains = Array(32) { Remain() }

    private fun <T> take(pool: Array<T>, alive: (T) -> Boolean, life: (T) -> Float): T {
        for (p in pool) if (!alive(p)) return p
        // All busy: reuse the one closest to its end.
        var best = pool[0]
        for (p in pool) if (life(p) < life(best)) best = p
        return best
    }

    private fun rune(x: Float, y: Float, r: Float, color: Int, life: Float, sides: Int, spin: Float) {
        val o = take(runes, { it.alive }, { it.life })
        o.alive = true; o.x = x; o.y = y; o.r = r; o.color = color; o.life = life; o.max = life
        o.sides = sides; o.spin = spin; o.phase = Random.nextFloat() * 360f
    }

    private fun glow(x: Float, y: Float, r: Float, color: Int, life: Float, grow: Boolean = false) {
        val o = take(glows, { it.alive }, { it.life })
        o.alive = true; o.x = x; o.y = y; o.r = r; o.color = color; o.life = life; o.max = life; o.grow = grow
    }

    private fun ripple(
        x: Float, y: Float, r0: Float, r1: Float, color: Int, life: Float, width: Float,
        flat: Float = 1f, arc: Float = 360f, start: Float = 0f,
    ) {
        val o = take(ripples, { it.alive }, { it.life })
        o.alive = true; o.x = x; o.y = y; o.r0 = r0; o.r1 = r1; o.color = color; o.life = life; o.max = life
        o.width = width; o.flat = flat; o.arc = arc; o.start = start
    }

    private fun remain(kind: Int, x: Float, y: Float, size: Float, color: Int, life: Float) {
        val o = take(remains, { it.alive }, { it.life })
        o.alive = true; o.kind = kind; o.x = x; o.y = y; o.size = size; o.color = color
        o.life = life; o.max = life; o.seed = Random.nextInt(); o.timer = 0f
    }

    fun clear() {
        for (o in runes) o.alive = false
        for (o in glows) o.alive = false
        for (o in ripples) o.alive = false
        for (o in remains) o.alive = false
    }

    /** Live effects (for tests). */
    val active: Int get() = runes.count { it.alive } + glows.count { it.alive } + ripples.count { it.alive } + remains.count { it.alive }

    // ------------------------------------------------------------------
    // Stage 1: cast
    // ------------------------------------------------------------------

    /**
     * The charge-up at the hand or staff at ([x], [y]): a rune circle spins open, motes gather into
     * it and a glow swells. [power] 0..1 (a basic bolt is small, a big attack is large).
     */
    fun charge(x: Float, y: Float, element: Element, color: Int, power: Float) {
        val p = power.coerceIn(0f, 1f)
        val r = dp(38f + 30f * p)
        rune(x, y, r, color, 0.5f + 0.25f * p, sidesOf(element), if (Random.nextBoolean()) 1f else -1f)
        if (p > 0.6f && quality != GraphicsQuality.LOW) rune(x, y, r * 0.62f, lighten(color), 0.55f + 0.2f * p, sidesOf(element), -1.6f)
        glow(x, y, r * 1.5f, color, 0.38f, grow = true)
        glow(x, y, r * 0.55f, 0xFFFFFFFF.toInt(), 0.3f, grow = true)
        // Motes drawn in from all around, arriving together.
        val ps = fx.particles
        val life = 0.26f
        repeat(n(14f + 18f * p)) {
            val a = Random.nextFloat() * ParticleSystem.TWO_PI
            val d = r * (1.6f + Random.nextFloat() * 1.2f)
            val sx = x + cos(a) * d
            val sy = y + sin(a) * d
            ps.spawn(PK.GLOW, sx, sy, (x - sx) / life, (y - sy) / life, life, dp(4f), dp(9f), color, color, 0f, 0f)
        }
    }

    private fun sidesOf(e: Element) = when (e) {
        Element.FIRE, Element.LIGHT -> 3
        Element.ICE, Element.WATER -> 6
        Element.EARTH, Element.NATURE -> 4
        Element.LIGHTNING, Element.AIR -> 5
        Element.SHADOW, Element.ARCANE, Element.TIME -> 7
    }

    // ------------------------------------------------------------------
    // Stage 2: travel
    // ------------------------------------------------------------------

    /** Under the shot: a wide pulsing halo in its color. [k] is its size (1 = normal). */
    fun travelUnder(canvas: Canvas, x: Float, y: Float, color: Int, k: Float, time: Float) {
        val pulse = 0.85f + 0.15f * sin(time * 18f)
        sprite(canvas, x, y, dp(64f) * k * pulse, color, 0.28f)
    }

    /** Over the shot: a small white-hot core. */
    fun travelOver(canvas: Canvas, x: Float, y: Float, color: Int, k: Float) {
        sprite(canvas, x, y, dp(20f) * k, lighten(color), 0.65f)
        sprite(canvas, x, y, dp(10f) * k, 0xFFFFFFFF.toInt(), 0.9f)
    }

    /** Small secondary motes shed behind a flying shot (call once a frame per shot). */
    fun travelMotes(x: Float, y: Float, color: Int, element: Element, dt: Float) {
        val ps = fx.particles
        val count = (dt * 60f * amount).let { if (Random.nextFloat() < it - it.toInt()) it.toInt() + 1 else it.toInt() }
        repeat(count) {
            val gx = rnd(dp(18f)); val gy = rnd(dp(18f))
            when (element) {
                Element.FIRE -> ps.spawn(PK.FIRE, x + gx, y + gy, rnd(dp(30f)), -dp(60f), 0.5f, dp(6f), dp(1f), 0xFFFFD070.toInt(), 0xFFFF3010.toInt(), 1f, -dp(40f))
                Element.ICE -> ps.spawn(PK.SPARK, x + gx, y + gy, rnd(dp(60f)), dp(40f), 0.4f, dp(2f), dp(0.5f), 0xFFE8FBFF.toInt(), 0xFFE8FBFF.toInt(), 1f, dp(200f))
                Element.LIGHTNING -> ps.spawn(PK.SPARK, x + gx, y + gy, rnd(dp(260f)), rnd(dp(260f)), 0.12f, dp(2f), dp(0.5f), 0xFFE6F6FF.toInt(), 0xFFE6F6FF.toInt(), 0f, 0f)
                Element.EARTH -> ps.spawn(PK.SMOKE, x + gx, y + gy, rnd(dp(20f)), dp(20f), 0.6f, dp(4f), dp(10f), 0xFF5A4636.toInt(), 0xFF5A4636.toInt(), 1f, dp(30f))
                Element.SHADOW -> ps.spawn(PK.SMOKE, x + gx, y + gy, rnd(dp(20f)), -dp(20f), 0.7f, dp(6f), dp(16f), 0xFF1E1230.toInt(), 0xFF1E1230.toInt(), 1f, 0f)
                else -> ps.spawn(PK.GLOW, x + gx, y + gy, rnd(dp(40f)), rnd(dp(40f)), 0.45f, dp(5f), dp(1f), color, color, 1.5f, 0f)
            }
        }
    }

    // ------------------------------------------------------------------
    // Stage 3: impact
    // ------------------------------------------------------------------

    /**
     * A layered explosion at ([x], [y]) for a hit of [strength] 0..1: flash, two shockwaves (one
     * along the floor), sparks and smoke, and what the element leaves behind.
     */
    fun impact(x: Float, y: Float, element: Element, color: Int, strength: Float) {
        val st = strength.coerceIn(0f, 1f)
        val ps = fx.particles
        // Flash: a white core and a colored bloom.
        glow(x, y, dp(60f + 80f * st), 0xFFFFFFFF.toInt(), 0.12f + 0.06f * st)
        glow(x, y, dp(120f + 140f * st), color, 0.28f + 0.12f * st)
        // Shockwaves: a fast thin white one and a slower ring along the floor.
        fx.addRing(x, y, dp(14f), dp(110f + 170f * st), 0xFFFFFFFF.toInt(), 0.28f, dp(2.5f + 2f * st))
        ripple(x, y + dp(34f), dp(20f), dp(130f + 220f * st), color, 0.5f + 0.2f * st, dp(5f + 7f * st), flat = 0.28f)
        // Sparks and debris.
        ps.sparks(x, y, n(16f + 40f * st), dp(500f + 700f * st), lighten(color), dp(2.5f), 0.45f + 0.2f * st, dp(700f))
        if (st > 0.4f) ps.smoke(x, y + dp(10f), n(3f + 6f * st), dp(26f + 20f * st), darkSmoke(element), 1.1f)
        remains(x, y, element, color, st)
    }

    private fun remains(x: Float, y: Float, e: Element, color: Int, st: Float) {
        val ps = fx.particles
        val floor = y + dp(36f)
        when (e) {
            Element.FIRE -> {
                repeat(n(12f + 26f * st)) {
                    ps.spawn(PK.FIRE, x + rnd(dp(40f)), y + rnd(dp(20f)), rnd(dp(160f)), -dp(80f + Random.nextFloat() * 160f),
                        0.8f + Random.nextFloat() * 0.8f, dp(4f + 3f * st), dp(1f), 0xFFFFE070.toInt(), 0xFFFF3010.toInt(), 1.4f, -dp(30f))
                }
                remain(SCORCH, x, floor, dp(50f + 50f * st), 0xFF1A0E08.toInt(), 1.6f)
                remain(EMBER_BED, x, floor, dp(40f + 40f * st), 0xFFFF6A20.toInt(), 1.2f)
            }
            Element.ICE -> {
                repeat(n(10f + 22f * st)) {
                    ps.spawn(PK.SPARK, x, y, rnd(dp(520f)), -dp(150f + Random.nextFloat() * 300f), 0.6f + Random.nextFloat() * 0.3f,
                        dp(3f), dp(1.5f), 0xFFE8FBFF.toInt(), 0xFFE8FBFF.toInt(), 0.8f, dp(1100f))
                }
                ps.smoke(x, floor, n(4f), dp(30f), 0xFFBFEFFF.toInt(), 1f)
                remain(ICE_SPIKES, x, floor, dp(36f + 40f * st), color, 1.5f)
                remain(FROST, x, floor, dp(60f + 50f * st), 0xFFCFF6FF.toInt(), 1.6f)
            }
            Element.LIGHTNING -> {
                repeat(n(3f + 4f * st)) {
                    val a = Random.nextFloat() * ParticleSystem.TWO_PI
                    val d = dp(60f + 120f * st)
                    fx.addBolt(x, y, x + cos(a) * d, y + sin(a) * d * 0.7f, 0xFFE6F6FF.toInt(), 0.2f, dp(2.2f))
                }
                remain(ARCS, x, y, dp(50f + 60f * st), color, 0.7f + 0.4f * st)
                remain(SCORCH, x, floor, dp(36f + 30f * st), 0xFF101820.toInt(), 1.2f)
            }
            Element.EARTH -> {
                repeat(n(10f + 20f * st)) {
                    ps.spawn(PK.SMOKE, x + rnd(dp(20f)), y, rnd(dp(360f)), -dp(120f + Random.nextFloat() * 260f), 0.7f,
                        dp(5f + 4f * st), dp(4f), 0xFF4A3828.toInt(), 0xFF4A3828.toInt(), 0.4f, dp(1200f))
                }
                ps.smoke(x, floor, n(5f + 6f * st), dp(34f), 0xFF7A6450.toInt(), 1.3f)
                remain(CRACKS, x, floor, dp(50f + 60f * st), 0xFF2A1E14.toInt(), 1.8f)
            }
            Element.WATER -> {
                repeat(n(14f + 24f * st)) {
                    ps.spawn(PK.GLOW, x, y, rnd(dp(420f)), -dp(120f + Random.nextFloat() * 280f), 0.6f, dp(5f), dp(2f),
                        0xFFBFE6FF.toInt(), 0xFFBFE6FF.toInt(), 0.6f, dp(1100f))
                }
                remain(PUDDLE, x, floor, dp(50f + 50f * st), color, 1.6f)
            }
            Element.AIR -> {
                ripple(x, y, dp(20f), dp(140f + 120f * st), 0xFFEFFFFA.toInt(), 0.45f, dp(3f), flat = 0.6f, arc = 250f, start = Random.nextFloat() * 360f)
                ripple(x, y, dp(10f), dp(100f + 90f * st), 0xFFEFFFFA.toInt(), 0.4f, dp(2f), flat = 0.5f, arc = 200f, start = Random.nextFloat() * 360f)
            }
            Element.NATURE -> {
                repeat(n(10f + 16f * st)) {
                    ps.spawn(PK.GLOW, x, y, rnd(dp(300f)), -dp(100f + Random.nextFloat() * 160f), 1.1f, dp(6f), dp(4f),
                        0xFF7BE05A.toInt(), 0xFF7BE05A.toInt(), 2.2f, dp(160f))
                }
                remain(SCORCH, x, floor, dp(40f + 30f * st), 0xFF1C2A10.toInt(), 1.2f)
            }
            Element.SHADOW -> {
                ps.smoke(x, y, n(6f + 8f * st), dp(34f + 20f * st), 0xFF140A22.toInt(), 1.4f)
                repeat(n(10f + 14f * st)) {
                    val a = Random.nextFloat() * ParticleSystem.TWO_PI
                    val d = dp(90f + 60f * st)
                    ps.spawn(PK.GLOW, x + cos(a) * d, y + sin(a) * d, -cos(a) * d * 2.5f, -sin(a) * d * 2.5f, 0.4f, dp(6f), dp(1f), color, color, 0f, 0f)
                }
                remain(POOL, x, floor, dp(55f + 45f * st), 0xFF12081E.toInt(), 1.6f)
            }
            Element.LIGHT -> {
                remain(RAYS, x, y, dp(110f + 120f * st), color, 0.55f + 0.2f * st)
                repeat(n(10f + 16f * st)) {
                    ps.spawn(PK.GLOW, x + rnd(dp(30f)), y + rnd(dp(30f)), rnd(dp(80f)), -dp(60f + Random.nextFloat() * 80f), 1f, dp(5f), dp(1f),
                        0xFFFFF4C0.toInt(), 0xFFFFF4C0.toInt(), 1f, 0f)
                }
            }
            Element.ARCANE -> {
                rune(x, y, dp(50f + 50f * st), color, 0.6f, 7, 2f)
                repeat(n(10f + 14f * st)) {
                    ps.spawn(PK.GLOW, x, y, rnd(dp(260f)), rnd(dp(260f)), 0.6f, dp(6f), dp(1f), lighten(color), color, 2.5f, 0f)
                }
            }
            Element.TIME -> remain(CLOCK, x, y, dp(60f + 50f * st), color, 0.8f)
        }
    }

    private fun darkSmoke(e: Element) = when (e) {
        Element.ICE -> 0xFF8FB8D0.toInt()
        Element.LIGHT -> 0xFF8A7A50.toInt()
        Element.WATER -> 0xFF6A8AA8.toInt()
        Element.SHADOW -> 0xFF140A22.toInt()
        else -> 0xFF2A2333.toInt()
    }

    // ------------------------------------------------------------------
    // Blocks, reflects, misses
    // ------------------------------------------------------------------

    /**
     * A shot hits a shield at ([x], [y]): ripples run over the shield's face (towards the shot,
     * coming from above when [fromAbove]), sparks skid off to the sides. A [reflect] also sends a
     * bright streak back the way the shot came.
     */
    fun shieldHit(x: Float, y: Float, color: Int, fromAbove: Boolean, reflect: Boolean) {
        val face = if (fromAbove) 180f else 0f // arcs on the side the shot came from
        for (i in 0 until 3) {
            ripple(x, y, dp(30f + i * 12f), dp(110f + i * 34f), if (i == 0) 0xFFFFFFFF.toInt() else color,
                0.35f + i * 0.08f, dp(5f - i), flat = 0.55f, arc = 160f, start = face + 10f)
        }
        glow(x, y, dp(90f), color, 0.25f)
        val ps = fx.particles
        val dir = if (fromAbove) -1f else 1f
        // Deflected sparks: they skid along the shield's surface, left and right.
        repeat(n(26f)) {
            val side = if (Random.nextBoolean()) 1f else -1f
            ps.spawn(PK.SPARK, x + rnd(dp(20f)), y + dir * dp(10f), side * dp(300f + Random.nextFloat() * 500f), dir * dp(60f + Random.nextFloat() * 200f),
                0.35f + Random.nextFloat() * 0.2f, dp(2.5f), dp(0.8f), lighten(color), lighten(color), 1.5f, dp(500f))
        }
        if (reflect) {
            repeat(n(18f)) {
                ps.spawn(PK.SPARK, x + rnd(dp(10f)), y, rnd(dp(140f)), dir * dp(700f + Random.nextFloat() * 500f), 0.3f, dp(3f), dp(1f),
                    0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0.5f, 0f)
            }
            rune(x, y, dp(70f), color, 0.45f, 6, 3f)
        }
    }

    /** A small, readable poof for a miss or a fizzle. */
    fun poof(x: Float, y: Float, color: Int) {
        val ps = fx.particles
        ps.smoke(x, y, n(6f), dp(18f), 0xFF5A5268.toInt(), 0.7f)
        repeat(n(8f)) {
            val a = Random.nextFloat() * ParticleSystem.TWO_PI
            ps.spawn(PK.GLOW, x, y, cos(a) * dp(90f), sin(a) * dp(90f) - dp(30f), 0.45f, dp(5f), dp(1f), color, color, 3f, 0f)
        }
        ripple(x, y, dp(6f), dp(46f), 0xFFB8A8D0.toInt(), 0.3f, dp(2f))
    }

    // ------------------------------------------------------------------
    // Update and draw
    // ------------------------------------------------------------------

    fun update(dt: Float) {
        for (o in runes) if (o.alive) { o.life -= dt; if (o.life <= 0f) o.alive = false }
        for (o in glows) if (o.alive) { o.life -= dt; if (o.life <= 0f) o.alive = false }
        for (o in ripples) if (o.alive) { o.life -= dt; if (o.life <= 0f) o.alive = false }
        for (o in remains) if (o.alive) {
            o.life -= dt
            if (o.life <= 0f) { o.alive = false; continue }
            if (o.kind == ARCS) {
                // Little arcs keep jumping out of the spot for a moment.
                o.timer -= dt
                if (o.timer <= 0f) {
                    o.timer = 0.06f + Random.nextFloat() * 0.08f
                    val a = Random.nextFloat() * ParticleSystem.TWO_PI
                    val d = o.size * (0.5f + Random.nextFloat() * 0.5f) * (o.life / o.max)
                    fx.addBolt(o.x + rnd(dp(10f)), o.y + rnd(dp(10f)), o.x + cos(a) * d, o.y + sin(a) * d * 0.7f, o.color, 0.1f, dp(1.6f))
                }
            }
        }
    }

    private val add = FxAssets.additive()
    private val stroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val flat = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val flatStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val rect = RectF()
    private val path = Path()

    private fun sprite(canvas: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) {
        add.color = ParticleSystem.withAlpha(color, a.coerceIn(0f, 1f))
        rect.set(x - r, y - r, x + r, y + r)
        canvas.drawBitmap(FxAssets.glow, null, rect, add)
    }

    /** Floor marks: under the wizards and the shots. */
    fun drawUnder(canvas: Canvas) {
        for (o in remains) {
            if (!o.alive) continue
            val t = 1f - o.life / o.max
            val fade = if (t > 0.6f) (1f - t) / 0.4f else 1f
            val s = o.size
            when (o.kind) {
                SCORCH, POOL -> {
                    flat.color = ParticleSystem.withAlpha(o.color, 0.55f * fade)
                    rect.set(o.x - s, o.y - s * 0.26f, o.x + s, o.y + s * 0.26f)
                    canvas.drawBitmap(FxAssets.puff, null, rect, flat)
                }
                EMBER_BED -> {
                    val flick = 0.75f + 0.25f * sin((o.life + o.seed % 7) * 23f)
                    add.color = ParticleSystem.withAlpha(o.color, 0.45f * fade * flick)
                    rect.set(o.x - s, o.y - s * 0.22f, o.x + s, o.y + s * 0.22f)
                    canvas.drawBitmap(FxAssets.glow, null, rect, add)
                }
                FROST, PUDDLE -> {
                    add.color = ParticleSystem.withAlpha(o.color, 0.32f * fade)
                    rect.set(o.x - s, o.y - s * 0.25f, o.x + s, o.y + s * 0.25f)
                    canvas.drawBitmap(FxAssets.glow, null, rect, add)
                    if (o.kind == PUDDLE) {
                        // A ring spreading on the water.
                        stroke.color = ParticleSystem.withAlpha(0xFFE0F4FF.toInt(), 0.5f * fade)
                        stroke.strokeWidth = dp(1.5f)
                        val rr = s * (0.3f + 0.7f * t)
                        rect.set(o.x - rr, o.y - rr * 0.25f, o.x + rr, o.y + rr * 0.25f)
                        canvas.drawOval(rect, stroke)
                    }
                }
                CRACKS -> {
                    flatStroke.color = ParticleSystem.withAlpha(o.color, 0.8f * fade)
                    flatStroke.strokeWidth = dp(2.5f)
                    val rng = Random(o.seed)
                    val grow = (t * 6f).coerceAtMost(1f)
                    repeat(7) {
                        val a = rng.nextFloat() * ParticleSystem.TWO_PI
                        var px = o.x; var py = o.y
                        path.reset(); path.moveTo(px, py)
                        val len = s * (0.5f + rng.nextFloat() * 0.5f) * grow
                        for (k in 1..3) {
                            val aa = a + (rng.nextFloat() - 0.5f) * 0.7f
                            px += cos(aa) * len / 3f; py += sin(aa) * len / 3f * 0.3f
                            path.lineTo(px, py)
                        }
                        canvas.drawPath(path, flatStroke)
                    }
                }
                ICE_SPIKES -> {
                    val rng = Random(o.seed)
                    val rise = (t * 8f).coerceAtMost(1f)
                    repeat(7) {
                        val ox = (rng.nextFloat() - 0.5f) * s * 1.8f
                        val hgt = s * (0.4f + rng.nextFloat() * 0.7f) * rise * (1f - kotlin.math.abs(ox) / (s * 1.4f))
                        val wd = s * 0.12f
                        val lean = (rng.nextFloat() - 0.5f) * hgt * 0.5f
                        path.reset()
                        path.moveTo(o.x + ox - wd, o.y); path.lineTo(o.x + ox + lean, o.y - hgt); path.lineTo(o.x + ox + wd, o.y); path.close()
                        flat.color = ParticleSystem.withAlpha(0xFFBFEFFF.toInt(), 0.75f * fade)
                        canvas.drawPath(path, flat)
                        flatStroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.85f * fade)
                        flatStroke.strokeWidth = dp(1.2f)
                        canvas.drawLine(o.x + ox, o.y, o.x + ox + lean, o.y - hgt, flatStroke)
                    }
                }
            }
        }
    }

    /** Flashes, rune circles, shockwave ripples and light effects: over everything. */
    fun drawOver(canvas: Canvas) {
        for (o in glows) {
            if (!o.alive) continue
            val t = 1f - o.life / o.max
            val (r, a) = if (o.grow) o.r * (0.3f + 0.7f * t) to (if (t < 0.7f) 0.9f else (1f - t) / 0.3f * 0.9f)
            else o.r * (0.7f + 0.3f * t) to (1f - t) * (1f - t)
            sprite(canvas, o.x, o.y, r, o.color, a)
        }
        for (o in ripples) {
            if (!o.alive) continue
            val t = 1f - o.life / o.max
            val ease = 1f - (1f - t) * (1f - t)
            val r = o.r0 + (o.r1 - o.r0) * ease
            rect.set(o.x - r, o.y - r * o.flat, o.x + r, o.y + r * o.flat)
            stroke.color = ParticleSystem.withAlpha(o.color, (1f - t) * 0.35f)
            stroke.strokeWidth = o.width * 2.6f * (1f - t * 0.5f)
            canvas.drawArc(rect, o.start, o.arc, false, stroke)
            stroke.color = ParticleSystem.withAlpha(o.color, 1f - t)
            stroke.strokeWidth = o.width * (1f - t * 0.6f)
            canvas.drawArc(rect, o.start, o.arc, false, stroke)
        }
        for (o in runes) if (o.alive) drawRune(canvas, o)
        for (o in remains) {
            if (!o.alive) continue
            val t = 1f - o.life / o.max
            val fade = 1f - t
            when (o.kind) {
                RAYS -> {
                    val rng = Random(o.seed)
                    stroke.strokeWidth = dp(5f)
                    repeat(10) {
                        val a = rng.nextFloat() * ParticleSystem.TWO_PI
                        val len = o.size * (0.5f + rng.nextFloat() * 0.5f) * (0.4f + 0.6f * t)
                        stroke.color = ParticleSystem.withAlpha(o.color, 0.7f * fade)
                        canvas.drawLine(o.x + cos(a) * len * 0.2f, o.y + sin(a) * len * 0.2f, o.x + cos(a) * len, o.y + sin(a) * len, stroke)
                    }
                }
                CLOCK -> {
                    // A clock face that winds backwards and fades.
                    val r = o.size * (0.6f + 0.4f * t)
                    stroke.color = ParticleSystem.withAlpha(o.color, 0.8f * fade)
                    stroke.strokeWidth = dp(3f)
                    canvas.drawCircle(o.x, o.y, r, stroke)
                    stroke.strokeWidth = dp(2f)
                    for (i in 0 until 12) {
                        val a = i / 12f * ParticleSystem.TWO_PI
                        canvas.drawLine(o.x + cos(a) * r * 0.82f, o.y + sin(a) * r * 0.82f, o.x + cos(a) * r, o.y + sin(a) * r, stroke)
                    }
                    val hand = -t * 12f
                    stroke.strokeWidth = dp(3f)
                    canvas.drawLine(o.x, o.y, o.x + cos(hand) * r * 0.75f, o.y + sin(hand) * r * 0.75f, stroke)
                    canvas.drawLine(o.x, o.y, o.x + cos(hand / 12f) * r * 0.5f, o.y + sin(hand / 12f) * r * 0.5f, stroke)
                }
            }
        }
    }

    /** A rune circle: two rings, a star of [Rune.sides] points and glyph ticks, spinning. */
    private fun drawRune(canvas: Canvas, o: Rune) {
        val t = 1f - o.life / o.max
        val open = if (t < 0.25f) t / 0.25f else 1f
        val a = if (t > 0.6f) (1f - t) / 0.4f else 1f
        val r = o.r * (0.45f + 0.55f * (1f - (1f - open) * (1f - open)))
        val rot = o.phase + o.spin * t * 220f
        sprite(canvas, o.x, o.y, r * 1.4f, o.color, 0.25f * a)
        stroke.color = ParticleSystem.withAlpha(o.color, 0.9f * a)
        stroke.strokeWidth = dp(2.2f)
        canvas.drawCircle(o.x, o.y, r, stroke)
        stroke.strokeWidth = dp(1.3f)
        canvas.drawCircle(o.x, o.y, r * 0.78f, stroke)
        // The star, drawn as a polygon that skips points.
        val pts = o.sides
        val step = if (pts >= 5) 2 else 1
        path.reset()
        for (i in 0..pts) {
            val k = (i * step) % pts
            val ang = Math.toRadians((rot + k * 360f / pts).toDouble())
            val px = o.x + cos(ang).toFloat() * r * 0.76f
            val py = o.y + sin(ang).toFloat() * r * 0.76f
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        stroke.color = ParticleSystem.withAlpha(lighten(o.color), 0.75f * a)
        canvas.drawPath(path, stroke)
        // Glyphs: little marks between the rings, turning the other way.
        stroke.strokeWidth = dp(2f)
        stroke.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.8f * a)
        for (i in 0 until 12) {
            val ang = Math.toRadians((-rot * 0.7f + i * 30f).toDouble())
            val c = cos(ang).toFloat(); val s = sin(ang).toFloat()
            val r1 = r * 0.82f; val r2 = r * (if (i % 3 == 0) 0.97f else 0.9f)
            canvas.drawLine(o.x + c * r1, o.y + s * r1, o.x + c * r2, o.y + s * r2, stroke)
        }
    }

    private fun lighten(c: Int) = ParticleSystem.lerpColor(c, 0xFFFFFFFF.toInt(), 0.5f)

    companion object {
        private const val SCORCH = 0
        private const val EMBER_BED = 1
        private const val ICE_SPIKES = 2
        private const val FROST = 3
        private const val ARCS = 4
        private const val CRACKS = 5
        private const val PUDDLE = 6
        private const val POOL = 7
        private const val RAYS = 8
        private const val CLOCK = 9
    }
}
