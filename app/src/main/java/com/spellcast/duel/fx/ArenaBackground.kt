package com.spellcast.duel.fx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.spellcast.duel.fx.ParticleSystem.Companion.withAlpha
import com.spellcast.duel.game.Arena
import com.spellcast.duel.game.GraphicsQuality
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A procedurally drawn duel arena in three parallax layers:
 *  - far: sky / back wall, rendered once into a bitmap,
 *  - mid: walls, shelves, columns and floor, rendered once into a transparent bitmap,
 *  - live: animated details (candles, crystals, books, lava, clouds...) and ambient motes.
 *
 * Its motes live in their own small pool, so big spell explosions never compete with the
 * background; when the foreground is busy ([load] near 1) the background thins itself out.
 * Sizes are relative to the width, so the same code draws the small menu previews.
 */
class ArenaBackground {
    var arena: Arena = Arena.TOWER
        set(v) { if (field != v) { field = v; dirty = true } }
    var quality: GraphicsQuality = GraphicsQuality.HIGH
        set(v) { if (field != v) { field = v; dirty = true } }
    /** Over the camera feed: draw a translucent version. */
    var camera = false
    /** 0..1: how busy the spell effects are right now. */
    var load = 0f
    /** -1..1: where the player's hand is; the layers slide a little against it. */
    var parallaxTarget = 0f

    private var dirty = true
    private var w = 0
    private var h = 0
    /** Size unit: 1/400 of the width (about 1dp on a phone). */
    private var u = 1f
    private var time = 0f
    private var parallax = 0f
    private var far: Bitmap? = null
    private var mid: Bitmap? = null
    private var res = 1f
    private var farM = 0f
    private var midM = 0f
    private var rumblePending = false
    private var rumbleTimer = 14f
    private var rumbleFlash = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val addLine = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val bmp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val src = Rect()

    private val detail get() = when (quality) { GraphicsQuality.LOW -> 0.35f; GraphicsQuality.MEDIUM -> 0.65f; GraphicsQuality.HIGH -> 1f }
    /** Spawn-rate factor: quality, thinned out while the spells are busy. */
    private val rate get() = detail * (1f - 0.75f * load.coerceIn(0f, 1f))

    // ------------------------------------------------------------------
    // Props: per-arena animated objects (candles, crystals, books, bubbles, stars...)
    // ------------------------------------------------------------------

    private class Props(cap: Int) {
        var n = 0
        val x = FloatArray(cap); val y = FloatArray(cap); val d = FloatArray(cap)
        val ph = FloatArray(cap); val s = FloatArray(cap); val c = IntArray(cap); val k = IntArray(cap)
        val pulse = FloatArray(cap)
        fun add(x0: Float, y0: Float, d0: Float, ph0: Float, s0: Float, c0: Int, k0: Int = 0) {
            if (n >= x.size) return
            x[n] = x0; y[n] = y0; d[n] = d0; ph[n] = ph0; s[n] = s0; c[n] = c0; k[n] = k0; pulse[n] = 0f; n++
        }
    }

    private val props = Props(40)
    private val stars = Props(60)
    private val clouds = Props(24)
    private val crystalPaths = ArrayList<Path>()
    private val tips = ArrayList<FloatArray>()
    private val cracks = ArrayList<Path>()
    private val beams = ArrayList<Path>()
    private var beamShader: Shader? = null
    private var lavaShader: Shader? = null
    private var cloudSprites: Array<Bitmap> = emptyArray()
    private var lavaTop = 0f
    private var floorY = 0f
    // Shooting star (tower).
    private var ssX = 0f; private var ssY = 0f; private var ssVx = 0f; private var ssVy = 0f; private var ssLife = 0f
    // Fixed spots: moon / sun / window / crater, in screen coordinates.
    private var spotX = 0f; private var spotY = 0f; private var spotR = 0f
    private val windows = FloatArray(4)

    // ------------------------------------------------------------------
    // Motes (own small particle pool)
    // ------------------------------------------------------------------

    private companion object {
        const val CAP = 220
        const val GLOW = 0
        const val EMBER = 1
        const val STREAK = 2
        const val DROP = 3
        const val PAGE = 4
        const val DEBRIS = 5
        const val RIPPLES = 8
        const val LIGHTS = 6
    }

    private var mn = 0
    private val mx = FloatArray(CAP); private val my = FloatArray(CAP)
    private val mvx = FloatArray(CAP); private val mvy = FloatArray(CAP)
    private val mlife = FloatArray(CAP); private val mmax = FloatArray(CAP)
    private val msz = FloatArray(CAP); private val mph = FloatArray(CAP); private val maux = FloatArray(CAP)
    private val mcol = IntArray(CAP); private val mkind = IntArray(CAP)

    private fun spawn(kind: Int, x: Float, y: Float, vx: Float, vy: Float, life: Float, size: Float, color: Int, aux: Float = 0f) {
        if (mn >= CAP) return
        val i = mn++
        mkind[i] = kind; mx[i] = x; my[i] = y; mvx[i] = vx; mvy[i] = vy; mlife[i] = life; mmax[i] = life
        msz[i] = size; mcol[i] = color; maux[i] = aux; mph[i] = Random.nextFloat() * 6.283f
    }

    private fun removeMote(i: Int) {
        val l = --mn
        if (i == l) return
        mkind[i] = mkind[l]; mx[i] = mx[l]; my[i] = my[l]; mvx[i] = mvx[l]; mvy[i] = mvy[l]; mlife[i] = mlife[l]; mmax[i] = mmax[l]
        msz[i] = msz[l]; mcol[i] = mcol[l]; maux[i] = maux[l]; mph[i] = mph[l]
    }

    // Water ripples (cave) and impact lights (every arena).
    private val rpx = FloatArray(RIPPLES); private val rpy = FloatArray(RIPPLES); private val rpl = FloatArray(RIPPLES)
    private var rpNext = 0
    private val lx = FloatArray(LIGHTS); private val ly = FloatArray(LIGHTS); private val ll = FloatArray(LIGHTS)
    private val lc = IntArray(LIGHTS); private val ls = FloatArray(LIGHTS)
    private var lNext = 0

    /** Number of live background motes (tests and the debug overlay). */
    val moteCount get() = mn

    /** True once after the volcano rumbles (the scene shakes the screen and plays the sound). */
    fun takeRumble(): Boolean { val r = rumblePending; rumblePending = false; return r }

    /** A spell landed at (x, y): light up the arena around it. */
    fun onImpact(x: Float, y: Float, color: Int, strength: Float) {
        val i = lNext; lNext = (lNext + 1) % LIGHTS
        lx[i] = x; ly[i] = y; lc[i] = color; ll[i] = 1f; ls[i] = strength.coerceIn(0.3f, 2f)
        if (w == 0) return
        when (arena) {
            Arena.CAVE -> {
                // Crystals ring with the hit: the closer, the brighter.
                for (k in 0 until props.n) {
                    val dx = props.x[k] * w - x; val dy = props.y[k] * h - y
                    val near = (1f - sqrt(dx * dx + dy * dy) / (w * 0.9f)).coerceIn(0f, 1f)
                    props.pulse[k] = max(props.pulse[k], min(1.2f, (0.25f + near) * strength))
                }
            }
            Arena.LIBRARY -> repeat((2 * detail).toInt() + 1) {
                spawn(PAGE, x + rnd(u * 40f), y + rnd(u * 30f), rnd(u * 120f), -u * (40f + Random.nextFloat() * 80f), 3.5f, u * (7f + Random.nextFloat() * 3f), 0xFFF2E6C8.toInt())
            }
            Arena.VOLCANO -> repeat((6 * rate).toInt() + 1) {
                spawn(EMBER, x + rnd(u * 30f), y, rnd(u * 160f), -u * (60f + Random.nextFloat() * 140f), 1.4f, u * 3f, 0xFFFFB040.toInt())
            }
            else -> Unit
        }
    }

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    fun update(dt0: Float) {
        val dt = min(dt0, 0.1f)
        time += dt
        parallax += (parallaxTarget.coerceIn(-1f, 1f) - parallax) * min(1f, dt * 1.6f)
        if (w == 0 || dirty) return
        updateMotes(dt)
        for (i in 0 until LIGHTS) ll[i] = max(0f, ll[i] - dt * 1.8f)
        for (i in 0 until RIPPLES) rpl[i] = max(0f, rpl[i] - dt * 1.4f)
        when (arena) {
            Arena.TOWER -> updateTower(dt)
            Arena.CAVE -> updateCave(dt)
            Arena.LIBRARY -> updateLibrary(dt)
            Arena.VOLCANO -> updateVolcano(dt)
            Arena.SKY -> updateSky(dt)
        }
    }

    private fun chance(perSecond: Float, dt: Float) = Random.nextFloat() < perSecond * dt
    private fun rnd(v: Float) = (Random.nextFloat() - 0.5f) * 2f * v

    private fun updateMotes(dt: Float) {
        var i = 0
        while (i < mn) {
            mlife[i] -= dt
            if (mlife[i] <= 0f) { removeMote(i); continue }
            when (mkind[i]) {
                GLOW -> mvx[i] += sin(time * 0.9f + mph[i]) * u * 6f * dt
                EMBER -> { mvx[i] += sin(time * 2.3f + mph[i]) * u * 40f * dt; mvy[i] -= u * 8f * dt }
                PAGE -> {
                    mph[i] += dt * 2.2f
                    mvx[i] += (sin(time * 1.1f + mph[i] * 0.3f) * u * 20f - mvx[i] * 0.6f) * dt
                    mvy[i] += (u * 22f - mvy[i]) * dt * 0.8f
                }
                DROP -> {
                    mvy[i] += u * 900f * dt
                    if (my[i] >= maux[i]) { splash(mx[i], maux[i]); removeMote(i); continue }
                }
                DEBRIS -> {
                    mvy[i] += u * 700f * dt
                    if (my[i] >= maux[i]) {
                        spawn(GLOW, mx[i], maux[i], rnd(u * 30f), -u * 20f, 0.8f, u * 10f, 0xFF5A2A18.toInt())
                        removeMote(i); continue
                    }
                }
            }
            mx[i] += mvx[i] * dt
            my[i] += mvy[i] * dt
            i++
        }
    }

    private fun splash(x: Float, y: Float) {
        val r = rpNext; rpNext = (rpNext + 1) % RIPPLES
        rpx[r] = x; rpy[r] = y; rpl[r] = 1f
        repeat(2) { spawn(GLOW, x, y, rnd(u * 40f), -u * (30f + Random.nextFloat() * 40f), 0.4f, u * 3f, 0xFF9AF0FF.toInt()) }
    }

    private fun updateTower(dt: Float) {
        // Faint violet motes, the arena's old embers.
        if (chance(5f * rate, dt)) spawn(GLOW, Random.nextFloat() * w, h + u * 6f, rnd(u * 10f), -u * (14f + Random.nextFloat() * 22f), 7f, u * (2f + Random.nextFloat() * 2f), 0xFFB46CFF.toInt())
        // Sparks rising from the candle flames.
        for (k in 0 until props.n) if (chance(0.5f * rate, dt)) {
            val (cx, cy) = candleTip(k)
            spawn(EMBER, cx, cy, rnd(u * 6f), -u * (20f + Random.nextFloat() * 20f), 1.2f, u * 1.6f * props.d[k], 0xFFFFC870.toInt())
        }
        if (ssLife > 0f) {
            ssLife -= dt; ssX += ssVx * dt; ssY += ssVy * dt
        } else if (quality != GraphicsQuality.LOW && load < 0.5f && chance(if (quality == GraphicsQuality.HIGH) 0.14f else 0.07f, dt)) {
            ssX = w * (0.1f + Random.nextFloat() * 0.6f); ssY = h * (0.03f + Random.nextFloat() * 0.18f)
            ssVx = u * (260f + Random.nextFloat() * 160f) * (if (Random.nextBoolean()) 1f else -1f); ssVy = u * (90f + Random.nextFloat() * 60f)
            ssLife = 0.7f
        }
    }

    private fun updateCave(dt: Float) {
        for (k in 0 until props.n) {
            props.pulse[k] = max(0f, props.pulse[k] - dt * 1.3f)
            // Crystals glint by themselves now and then.
            if (chance(0.06f, dt)) props.pulse[k] = max(props.pulse[k], 0.35f)
        }
        if (tips.isNotEmpty() && chance((0.5f + 1.3f * detail) * (1f - 0.5f * load), dt)) {
            val t = tips[Random.nextInt(tips.size)]
            val ox = -parallaxNow() * midM
            spawn(DROP, t[0] + ox, t[1], 0f, 0f, 5f, u * 1.6f, 0xFF9AEFFF.toInt(), aux = h * (0.84f + Random.nextFloat() * 0.13f))
        }
        if (chance(5f * rate, dt)) {
            val c = if (Random.nextBoolean()) 0xFF5CF0FF.toInt() else 0xFFB070FF.toInt()
            spawn(GLOW, Random.nextFloat() * w, h * (0.3f + Random.nextFloat() * 0.7f), rnd(u * 8f), -u * (6f + Random.nextFloat() * 14f), 6f, u * (2f + Random.nextFloat() * 2.5f), c)
        }
    }

    private fun updateLibrary(dt: Float) {
        // Dust glinting inside the light beams.
        if (beams.isNotEmpty() && chance(14f * rate, dt)) {
            val b = Random.nextInt(beams.size)
            val t = Random.nextFloat()
            val top = beamTop[b]; val bot = beamBottom[b]
            val x = top + (bot - top) * t + rnd(u * 26f * (0.5f + t))
            val y = h * (0.14f + 0.7f * t)
            spawn(GLOW, x, y, rnd(u * 5f), rnd(u * 4f), 4f + Random.nextFloat() * 3f, u * (1.4f + Random.nextFloat() * 1.6f), 0xFFFFE6B0.toInt())
        }
        if (chance(0.6f * rate, dt)) {
            val left = Random.nextBoolean()
            spawn(PAGE, if (left) w * (0.05f + Random.nextFloat() * 0.25f) else w * (0.7f + Random.nextFloat() * 0.25f), -u * 20f,
                rnd(u * 15f), u * 20f, 14f, u * (7f + Random.nextFloat() * 3f), 0xFFF2E6C8.toInt())
        }
    }

    private fun updateVolcano(dt: Float) {
        if (chance(16f * rate + 2f, dt)) {
            val c = if (Random.nextFloat() < 0.6f) 0xFFFFA040.toInt() else 0xFFFF5A14.toInt()
            spawn(EMBER, Random.nextFloat() * w, h * (0.9f + Random.nextFloat() * 0.1f), rnd(u * 20f), -u * (40f + Random.nextFloat() * 90f), 2.5f + Random.nextFloat() * 2f, u * (1.5f + Random.nextFloat() * 2f), c)
        }
        // Lava bubbles: grow, pop, come back somewhere else.
        for (k in 0 until props.n) {
            props.pulse[k] += dt / props.s[k]
            if (props.pulse[k] >= 1f) {
                props.pulse[k] = 0f
                props.x[k] = Random.nextFloat()
                if (load < 0.6f) repeat(2) { spawn(EMBER, props.x[k] * w, lavaY(props.x[k] * w), rnd(u * 40f), -u * (50f + Random.nextFloat() * 50f), 0.7f, u * 1.8f, 0xFFFFC060.toInt()) }
            }
        }
        rumbleFlash = max(0f, rumbleFlash - dt * 0.9f)
        rumbleTimer -= dt
        if (rumbleTimer <= 0f) {
            rumbleTimer = 12f + Random.nextFloat() * 8f
            rumblePending = true
            rumbleFlash = 1f
            repeat((14 * detail).toInt() + 3) {
                spawn(DEBRIS, Random.nextFloat() * w, -u * 10f, rnd(u * 20f), u * Random.nextFloat() * 80f, 3f, u * (2f + Random.nextFloat() * 3f), 0xFF2A140C.toInt(), aux = h * (0.8f + Random.nextFloat() * 0.18f))
            }
        }
    }

    private fun updateSky(dt: Float) {
        if (chance(7f * rate + 1f, dt)) {
            spawn(STREAK, w + u * 30f, h * (0.05f + Random.nextFloat() * 0.85f), -u * (240f + Random.nextFloat() * 220f), u * rnd(10f), 2.2f, u * (16f + Random.nextFloat() * 34f), 0xFFFFFFFF.toInt())
        }
        if (chance(2.5f * rate, dt)) {
            spawn(GLOW, w + u * 10f, h * (0.1f + Random.nextFloat() * 0.8f), -u * (60f + Random.nextFloat() * 60f), rnd(u * 10f), 6f, u * (1.5f + Random.nextFloat() * 2f), 0xFFFFE8A0.toInt())
        }
    }

    // ------------------------------------------------------------------
    // Draw
    // ------------------------------------------------------------------

    private fun parallaxNow() = parallax + 0.35f * sin(time * 0.12f)

    fun draw(canvas: Canvas, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (dirty || width != w || height != h || far == null) rebuild(width, height)
        val p = parallaxNow()
        val fo = -p * farM
        val mo = -p * midM
        val camK = if (camera) 0.55f else 1f

        // Far layer.
        bmp.alpha = if (camera) 130 else 255
        rect.set(-farM + fo, 0f, w + farM + fo, h.toFloat())
        far?.let { canvas.drawBitmap(it, null, rect, bmp) }
        drawFarLive(canvas, fo, camK)

        // Mid layer (with heat shimmer over the lava).
        bmp.alpha = if (camera) 150 else 255
        mid?.let { drawMid(canvas, it, mo) }
        drawMidLive(canvas, mo, p, camK)

        // Light from spell impacts falling on the arena.
        val lightK = when (arena) { Arena.CAVE -> 0.5f; Arena.LIBRARY, Arena.TOWER -> 0.32f; Arena.VOLCANO -> 0.28f; Arena.SKY -> 0.2f } * camK
        for (i in 0 until LIGHTS) if (ll[i] > 0f) {
            glow(canvas, lx[i], ly[i], u * 170f * ls[i], lc[i], ll[i] * ll[i] * lightK)
        }
        drawMotes(canvas, camK)
        if (rumbleFlash > 0f) {
            add.shader = null
            add.color = withAlpha(0xFFFF3A0A.toInt(), rumbleFlash * 0.22f * camK)
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), add)
        }
    }

    private fun drawMid(canvas: Canvas, b: Bitmap, mo: Float) {
        val distort = arena == Arena.VOLCANO && quality == GraphicsQuality.HIGH && load < 0.4f && !camera
        if (!distort) {
            rect.set(-midM + mo, 0f, w + midM + mo, h.toFloat())
            canvas.drawBitmap(b, null, rect, bmp)
            return
        }
        // Heat haze: the lower part is drawn in thin strips that sway sideways.
        val cut = h * 0.62f
        val left = -midM + mo
        val right = w + midM + mo
        src.set(0, 0, b.width, (cut * res).toInt())
        rect.set(left, 0f, right, src.bottom / res)
        canvas.drawBitmap(b, src, rect, bmp)
        val strips = 22
        var y0 = src.bottom / res
        val stripH = (h - y0) / strips
        for (i in 0 until strips) {
            val y1 = if (i == strips - 1) h.toFloat() else y0 + stripH
            val k = (y0 - cut) / (h - cut)
            val dx = sin(time * 3.1f + i * 0.9f) * u * 2.6f * (0.3f + k)
            src.set(0, (y0 * res).toInt(), b.width, ceil(y1 * res).toInt().coerceAtMost(b.height))
            rect.set(left + dx, y0, right + dx, y1)
            canvas.drawBitmap(b, src, rect, bmp)
            y0 = y1
        }
    }

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) {
        if (a <= 0.004f) return
        add.shader = null
        add.color = withAlpha(color, a)
        rect.set(x - r, y - r, x + r, y + r)
        c.drawBitmap(FxAssets.glow, null, rect, add)
    }

    private fun drawFarLive(c: Canvas, fo: Float, k: Float) {
        when (arena) {
            Arena.TOWER -> {
                for (i in 0 until stars.n) {
                    val tw = 0.5f + 0.5f * sin(time * stars.d[i] + stars.ph[i])
                    val x = stars.x[i] * w + fo; val y = stars.y[i] * h
                    glow(c, x, y, u * 5f * stars.s[i], 0xFFCFDCFF.toInt(), (0.15f + 0.45f * tw) * k)
                    add.color = withAlpha(0xFFFFFFFF.toInt(), (0.35f + 0.65f * tw) * k)
                    c.drawCircle(x, y, u * 0.9f * stars.s[i], add)
                }
                glow(c, spotX + fo, spotY, spotR * (3.4f + 0.25f * sin(time * 0.6f)), 0xFFB8C8FF.toInt(), 0.13f * k)
                if (ssLife > 0f) {
                    val a = (ssLife / 0.7f) * k
                    addLine.shader = null
                    addLine.strokeWidth = u * 1.6f
                    addLine.color = withAlpha(0xFFFFFFFF.toInt(), a * 0.8f)
                    c.drawLine(ssX + fo, ssY, ssX + fo - ssVx * 0.12f, ssY - ssVy * 0.12f, addLine)
                    glow(c, ssX + fo, ssY, u * 8f, 0xFFDDE8FF.toInt(), a)
                }
            }
            Arena.CAVE -> glow(c, w * 0.5f + fo, h * 0.5f, w * 0.7f, 0xFF0E6A7A.toInt(), (0.12f + 0.04f * sin(time * 0.5f)) * k)
            Arena.LIBRARY -> glow(c, spotX + fo, spotY, spotR * (1.5f + 0.08f * sin(time * 0.4f)), 0xFFFFD890.toInt(), 0.18f * k)
            Arena.VOLCANO -> {
                glow(c, spotX + fo, spotY, spotR * (1f + 0.15f * sin(time * 1.3f)), 0xFFFF5A14.toInt(), (0.45f + 0.15f * sin(time * 2.1f)) * k)
                glow(c, w * 0.5f + fo, h * 0.62f, w * 0.8f, 0xFFFF3A08.toInt(), (0.1f + 0.04f * sin(time * 0.7f) + rumbleFlash * 0.15f) * k)
            }
            Arena.SKY -> {
                // Slowly turning sun rays.
                val rays = when (quality) { GraphicsQuality.LOW -> 0; GraphicsQuality.MEDIUM -> 4; GraphicsQuality.HIGH -> 7 }
                val sx = spotX + fo; val sy = spotY
                val len = h * 1.1f
                add.shader = null
                for (i in 0 until rays) {
                    val a = time * 0.035f + i * (2f * PI.toFloat() / rays)
                    val half = 0.05f + 0.015f * sin(time * 0.5f + i)
                    path.rewind()
                    path.moveTo(sx, sy)
                    path.lineTo(sx + cos(a - half) * len, sy + sin(a - half) * len)
                    path.lineTo(sx + cos(a + half) * len, sy + sin(a + half) * len)
                    path.close()
                    add.color = withAlpha(0xFFFFE4B0.toInt(), (0.03f + 0.018f * sin(time * 0.7f + i * 1.7f)) * k)
                    c.drawPath(path, add)
                }
                glow(c, sx, sy, spotR * (4f + 0.3f * sin(time * 0.5f)), 0xFFFFD890.toInt(), 0.2f * k)
                drawClouds(c, 0, fo, k)
                drawClouds(c, 1, fo * 2f, k)
            }
        }
    }

    private fun drawMidLive(c: Canvas, mo: Float, p: Float, k: Float) {
        when (arena) {
            Arena.TOWER -> {
                for (i in 0 until 2) {
                    val f = 0.25f + 0.07f * sin(time * 9f + i * 2f) + 0.05f * sin(time * 23f + i)
                    glow(c, windows[i * 2] + mo, windows[i * 2 + 1], w * 0.12f, 0xFFFF9A3A.toInt(), f * k)
                }
                for (i in 0 until props.n) drawCandle(c, i, p, k)
            }
            Arena.CAVE -> drawCrystals(c, mo, k)
            Arena.LIBRARY -> {
                val breathe = 0.75f + 0.25f * sin(time * 0.35f)
                add.shader = beamShader
                add.color = withAlpha(0xFFFFFFFF.toInt(), breathe * k)
                c.save(); c.translate(mo * 0.5f, 0f)
                for (b in beams) c.drawPath(b, add)
                c.restore()
                add.shader = null
                for (i in 0 until props.n) drawBook(c, i, p, k)
            }
            Arena.VOLCANO -> drawLava(c, mo, k)
            Arena.SKY -> drawClouds(c, 2, mo * 1.6f, k)
        }
        // Water ripples.
        for (i in 0 until RIPPLES) if (rpl[i] > 0f) {
            val t = 1f - rpl[i]
            line.shader = null
            line.strokeWidth = u * 1.2f
            line.color = withAlpha(0xFF9AEFFF.toInt(), rpl[i] * 0.6f * k)
            val rx = u * (3f + t * 18f)
            rect.set(rpx[i] - rx, rpy[i] - rx * 0.28f, rpx[i] + rx, rpy[i] + rx * 0.28f)
            c.drawOval(rect, line)
        }
    }

    private fun candleTip(i: Int): Pair<Float, Float> {
        val d = props.d[i]
        val x = props.x[i] * w - parallaxNow() * midM * (0.6f + d * 0.6f)
        val y = props.y[i] * h + sin(time * (0.9f + props.s[i]) + props.ph[i]) * u * 6f * d
        return x to (y - u * 2f * d)
    }

    private fun drawCandle(c: Canvas, i: Int, p: Float, k: Float) {
        val d = props.d[i]
        val s = u * d
        val x = props.x[i] * w - p * midM * (0.6f + d * 0.6f)
        val y = props.y[i] * h + sin(time * (0.9f + props.s[i]) + props.ph[i]) * u * 6f * d
        val f = 0.85f + 0.12f * sin(time * 17f + props.ph[i]) + 0.06f * sin(time * 31f + props.ph[i] * 2f)
        glow(c, x, y - 6f * s, 46f * s * f, 0xFFFF8A2A.toInt(), 0.13f * k)
        // Wax body with a drip.
        fill.shader = null
        fill.color = withAlpha(0xFFE8DCC0.toInt(), k)
        rect.set(x - 3.4f * s, y, x + 3.4f * s, y + 20f * s)
        c.drawRoundRect(rect, s, s, fill)
        fill.color = withAlpha(0xFFB8A888.toInt(), k)
        rect.set(x + 0.8f * s, y, x + 3.4f * s, y + 20f * s)
        c.drawRect(rect, fill)
        fill.color = withAlpha(0xFFF4ECD8.toInt(), k)
        c.drawCircle(x - 2f * s, y + 3.5f * s, 1.4f * s, fill)
        // Flame.
        val sway = sin(time * 5f + props.ph[i]) * 1.2f * s
        glow(c, x, y - 5f * s, 20f * s * f, 0xFFFFA040.toInt(), 0.5f * k)
        path.rewind()
        path.moveTo(x - 2.6f * s, y - 2f * s)
        path.quadTo(x - 2.8f * s, y - 7f * s, x + sway, y - 13f * s * f)
        path.quadTo(x + 2.8f * s, y - 7f * s, x + 2.6f * s, y - 2f * s)
        path.close()
        add.shader = null
        add.color = withAlpha(0xFFFFD27A.toInt(), 0.95f * k)
        c.drawPath(path, add)
        glow(c, x, y - 4f * s, 4f * s, 0xFFFFFFFF.toInt(), 0.8f * k)
    }

    private fun drawCrystals(c: Canvas, mo: Float, k: Float) {
        c.save()
        c.translate(mo, 0f)
        for (i in 0 until props.n) {
            val base = 0.5f + 0.5f * sin(time * 1.3f + props.ph[i])
            val pl = props.pulse[i]
            val col = props.c[i]
            glow(c, props.x[i] * w, props.y[i] * h, props.s[i] * (2f + 0.3f * base + 1.4f * pl), col, (0.14f + 0.1f * base + 0.55f * pl) * k)
            add.shader = null
            add.color = withAlpha(col, (0.1f + 0.12f * base + 0.6f * pl) * k)
            c.drawPath(crystalPaths[i], add)
        }
        c.restore()
    }

    private val beamTop = FloatArray(4)
    private val beamBottom = FloatArray(4)

    private fun drawBook(c: Canvas, i: Int, p: Float, k: Float) {
        val d = props.d[i]
        val s = u * d
        val x = props.x[i] * w - p * midM * (0.6f + d * 0.6f)
        val y = props.y[i] * h + sin(time * 0.8f + props.ph[i]) * u * 8f * d
        val tilt = sin(time * 0.45f + props.ph[i]) * 10f
        glow(c, x, y + 10f * s, 40f * s, 0xFFFFC870.toInt(), 0.12f * k)
        c.save()
        c.translate(x, y)
        c.rotate(tilt)
        val bw = 17f * s; val bh = 23f * s
        val col = props.c[i]
        fill.shader = null
        if (props.k[i] == 1) {
            // Open book with a page flapping over.
            fill.color = withAlpha(darken(col, 0.4f), k)
            rect.set(-bw - 1.5f * s, -bh / 2 - 1.5f * s, bw + 1.5f * s, bh / 2 + 1.5f * s)
            c.drawRoundRect(rect, 2f * s, 2f * s, fill)
            fill.color = withAlpha(0xFFEFE2C2.toInt(), k)
            rect.set(-bw, -bh / 2, bw, bh / 2)
            c.drawRect(rect, fill)
            line.shader = null
            line.strokeWidth = 0.8f * s
            line.color = withAlpha(0xFF9A8A6A.toInt(), k)
            for (r in 0 until 4) {
                val ly0 = -bh / 2 + bh * (0.22f + r * 0.18f)
                c.drawLine(-bw * 0.85f, ly0, -bw * 0.15f, ly0, line)
                c.drawLine(bw * 0.15f, ly0, bw * 0.85f, ly0, line)
            }
            val flap = cos(time * 2.4f + props.ph[i])
            fill.color = withAlpha(if (flap > 0f) 0xFFF8EEDA.toInt() else 0xFFD8CAA8.toInt(), k)
            rect.set(min(0f, flap * bw), -bh / 2, max(0f, flap * bw), bh / 2)
            c.drawRect(rect, fill)
            add.shader = null
            add.color = withAlpha(0xFFFFE0A0.toInt(), 0.35f * k)
            c.drawCircle(0f, -bh * 0.7f, 3f * s, add)
        } else {
            // Closed book: cover, page block and a glowing emblem.
            fill.color = withAlpha(0xFFEFE2C2.toInt(), k)
            rect.set(-bw * 0.55f, -bh / 2 + 1.5f * s, bw * 0.55f + 2.5f * s, bh / 2 - 1.5f * s)
            c.drawRect(rect, fill)
            fill.color = withAlpha(col, k)
            rect.set(-bw * 0.6f, -bh / 2, bw * 0.55f, bh / 2)
            c.drawRoundRect(rect, 2f * s, 2f * s, fill)
            fill.color = withAlpha(darken(col, 0.45f), k)
            rect.set(-bw * 0.6f, -bh / 2, -bw * 0.4f, bh / 2)
            c.drawRect(rect, fill)
            glow(c, 0f, 0f, 9f * s, 0xFFFFD080.toInt(), (0.5f + 0.3f * sin(time * 2f + props.ph[i])) * k)
        }
        c.restore()
    }

    private fun lavaY(x: Float) = lavaTop + sin(x / (u * 40f) + time * 0.8f) * u * 3f

    private fun drawLava(c: Canvas, mo: Float, k: Float) {
        // Glowing cracks in the basalt floor.
        c.save()
        c.translate(mo, 0f)
        addLine.shader = null
        for ((i, cr) in cracks.withIndex()) {
            val f = 0.55f + 0.3f * sin(time * 1.6f + i * 1.3f) + rumbleFlash * 0.3f
            addLine.strokeWidth = u * 7f
            addLine.color = withAlpha(0xFFFF3A08.toInt(), 0.16f * f * k)
            c.drawPath(cr, addLine)
            addLine.strokeWidth = u * 2.2f
            addLine.color = withAlpha(0xFFFF8A2A.toInt(), 0.7f * f * k)
            c.drawPath(cr, addLine)
        }
        c.restore()
        // The lava river along the bottom.
        path.rewind()
        path.moveTo(0f, h.toFloat())
        var x = 0f
        val step = u * 12f
        while (x <= w + step) { path.lineTo(x, lavaY(x)); x += step }
        path.lineTo(w.toFloat(), h.toFloat())
        path.close()
        fill.shader = lavaShader
        fill.color = withAlpha(0xFFFFFFFF.toInt(), k)
        c.drawPath(path, fill)
        fill.shader = null
        add.shader = null
        add.color = withAlpha(0xFFFF8A2A.toInt(), (0.12f + 0.06f * sin(time * 1.7f)) * k)
        c.drawRect(0f, lavaTop - u * 40f, w.toFloat(), h.toFloat(), add)
        for (i in 0 until props.n) {
            val t = props.pulse[i]
            val bx = props.x[i] * w
            glow(c, bx, lavaY(bx) + u * 4f, u * (4f + 9f * t), 0xFFFFE080.toInt(), (1f - t) * 0.7f * k)
        }
    }

    private fun drawClouds(c: Canvas, layer: Int, off: Float, k: Float) {
        if (cloudSprites.isEmpty()) return
        val speedK = when (layer) { 0 -> 6f; 1 -> 13f; else -> 26f }
        val alpha = when (layer) { 0 -> 0.6f; 1 -> 0.32f; else -> 0.3f }
        for (i in 0 until clouds.n) {
            if (clouds.k[i] != layer) continue
            val sp = cloudSprites[clouds.c[i] % cloudSprites.size]
            val cw = sp.width * clouds.s[i] * (u / spriteU)
            val ch = sp.height * clouds.s[i] * (u / spriteU)
            val span = w + cw * 2f
            val travel = (clouds.x[i] * span + time * u * speedK * clouds.d[i]) % span
            val x = w + cw - travel + off
            val y = clouds.y[i] * h
            bmp.alpha = (255 * alpha * k).toInt()
            rect.set(x - cw / 2, y - ch / 2, x + cw / 2, y + ch / 2)
            c.drawBitmap(sp, null, rect, bmp)
        }
        bmp.alpha = 255
    }

    private fun drawMotes(c: Canvas, k: Float) {
        add.shader = null
        addLine.shader = null
        fill.shader = null
        for (i in 0 until mn) {
            val age = mmax[i] - mlife[i]
            val fade = min(1f, min(mlife[i] / 0.5f, age / 0.4f)) * k
            val x = mx[i]; val y = my[i]
            when (mkind[i]) {
                GLOW -> {
                    glow(c, x, y, msz[i] * 3f, mcol[i], 0.35f * fade)
                    add.color = withAlpha(mcol[i], 0.8f * fade)
                    c.drawCircle(x, y, msz[i] * 0.45f, add)
                }
                EMBER -> {
                    val fl = 0.6f + 0.4f * sin(time * 14f + mph[i])
                    glow(c, x, y, msz[i] * 4f, mcol[i], 0.4f * fade * fl)
                    add.color = withAlpha(0xFFFFE8B0.toInt(), 0.9f * fade * fl)
                    c.drawCircle(x, y, msz[i] * 0.5f, add)
                }
                STREAK -> {
                    addLine.strokeWidth = u * 1.1f
                    addLine.color = withAlpha(mcol[i], 0.22f * fade)
                    val len = msz[i]
                    c.drawLine(x, y, x + len, y + sin(time * 3f + mph[i]) * u * 2f, addLine)
                }
                DROP -> {
                    addLine.strokeWidth = msz[i]
                    addLine.color = withAlpha(mcol[i], 0.75f * fade)
                    c.drawLine(x, y - min(u * 10f, mvy[i] * 0.025f), x, y, addLine)
                }
                PAGE -> {
                    c.save()
                    c.translate(x, y)
                    c.rotate(sin(mph[i] * 0.7f) * 30f)
                    c.scale(cos(mph[i]), 1f)
                    fill.color = withAlpha(mcol[i], 0.9f * fade)
                    rect.set(-msz[i] * 0.8f, -msz[i], msz[i] * 0.8f, msz[i])
                    c.drawRect(rect, fill)
                    line.strokeWidth = u * 0.6f
                    line.color = withAlpha(0xFF9A8A6A.toInt(), 0.7f * fade)
                    for (r in 0 until 3) {
                        val ly0 = -msz[i] * 0.5f + r * msz[i] * 0.45f
                        c.drawLine(-msz[i] * 0.5f, ly0, msz[i] * 0.5f, ly0, line)
                    }
                    c.restore()
                }
                DEBRIS -> {
                    fill.color = withAlpha(mcol[i], fade)
                    c.drawCircle(x, y, msz[i], fill)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Building the static layers
    // ------------------------------------------------------------------

    /** The unit cloud sprites were drawn at. */
    private var spriteU = 1f

    private fun rebuild(width: Int, height: Int) {
        w = width; h = height
        u = w / 400f
        dirty = false
        // HIGH renders the painted layers at the screen's full resolution (sharp edges, no blur when scaled).
        res = when (quality) { GraphicsQuality.LOW -> 0.5f; GraphicsQuality.MEDIUM -> 0.7f; GraphicsQuality.HIGH -> 1f }
        farM = w * 0.05f
        midM = w * 0.1f
        far?.recycle(); mid?.recycle()
        far = null; mid = null
        for (sp in cloudSprites) sp.recycle()
        cloudSprites = emptyArray()
        props.n = 0; stars.n = 0; clouds.n = 0
        crystalPaths.clear(); tips.clear(); cracks.clear(); beams.clear()
        beamShader = null; lavaShader = null
        mn = 0
        for (i in 0 until RIPPLES) rpl[i] = 0f
        rumbleFlash = 0f
        ssLife = 0f
        rumbleTimer = 8f + Random.nextFloat() * 6f
        floorY = h * 0.8f

        val fb = Bitmap.createBitmap(max(1, ceil((w + 2 * farM) * res).toInt()), max(1, ceil(h * res).toInt()), Bitmap.Config.ARGB_8888)
        val mb = Bitmap.createBitmap(max(1, ceil((w + 2 * midM) * res).toInt()), max(1, ceil(h * res).toInt()), Bitmap.Config.ARGB_8888)
        val fc = Canvas(fb).apply { scale(res, res); translate(farM, 0f) }
        val mc = Canvas(mb).apply { scale(res, res); translate(midM, 0f) }
        val rnd = Random(arena.ordinal * 7919 + 17)
        when (arena) {
            Arena.TOWER -> buildTower(fc, mc, rnd)
            Arena.CAVE -> buildCave(fc, mc, rnd)
            Arena.LIBRARY -> buildLibrary(fc, mc, rnd)
            Arena.VOLCANO -> buildVolcano(fc, mc, rnd)
            Arena.SKY -> buildSky(fc, mc, rnd)
        }
        fill.shader = null; line.shader = null; add.shader = null
        far = fb; mid = mb
    }

    private fun sky(c: Canvas, colors: IntArray, stops: FloatArray) {
        fill.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), colors, stops, Shader.TileMode.CLAMP)
        c.drawRect(-farM, 0f, w + farM, h.toFloat(), fill)
        fill.shader = null
    }

    /** Side positions keep the middle of the screen (where spells fly) clear. */
    private fun sideX(rnd: Random, inner: Float = 0.3f, outer: Float = 0.04f): Float {
        val t = outer + rnd.nextFloat() * (inner - outer)
        return if (rnd.nextBoolean()) t else 1f - t
    }

    private fun perspectiveFloor(c: Canvas, top: Float, colTop: Int, colBottom: Int, lineCol: Int, margin: Float) {
        fill.shader = LinearGradient(0f, top, 0f, h.toFloat(), colTop, colBottom, Shader.TileMode.CLAMP)
        c.drawRect(-margin, top, w + margin, h.toFloat(), fill)
        fill.shader = null
        line.shader = null
        line.color = lineCol
        line.strokeWidth = u * 1.1f
        val cx = w / 2f
        for (i in -7..7) {
            val bx = cx + i * w * 0.17f
            c.drawLine(cx + i * w * 0.17f * 0.38f, top, bx, h.toFloat(), line)
        }
        var t = 0.08f
        while (t < 1f) {
            val y = top + (h - top) * t * t
            c.drawLine(-margin, y, w + margin, y, line)
            t += 0.16f
        }
    }

    // ---------------------------- Tower ----------------------------

    private fun buildTower(fc: Canvas, mc: Canvas, rnd: Random) {
        sky(fc, intArrayOf(0xFF03051A.toInt(), 0xFF120E3C.toInt(), 0xFF1C1236.toInt(), 0xFF0A0614.toInt()), floatArrayOf(0f, 0.45f, 0.72f, 1f))
        // Nebula haze and a dust of faint stars.
        glow(fc, w * 0.25f, h * 0.28f, w * 0.7f, 0xFF4A1A8C.toInt(), 0.22f)
        glow(fc, w * 0.85f, h * 0.48f, w * 0.55f, 0xFF0E4A7A.toInt(), 0.18f)
        fill.shader = null
        repeat(260) {
            val x = rnd.nextFloat() * (w + 2 * farM) - farM
            val y = rnd.nextFloat() * rnd.nextFloat() * h * 0.72f + rnd.nextFloat() * h * 0.05f
            fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.2f + rnd.nextFloat() * 0.5f)
            fc.drawCircle(x, y, u * (0.3f + rnd.nextFloat() * 0.7f), fill)
        }
        // The moon.
        spotX = w * 0.78f; spotY = h * 0.12f; spotR = w * 0.07f
        glow(fc, spotX, spotY, spotR * 5f, 0xFFB8C8FF.toInt(), 0.22f)
        fill.shader = RadialGradient(spotX - spotR * 0.3f, spotY - spotR * 0.3f, spotR * 1.3f, 0xFFFFFAEE.toInt(), 0xFFD6D0BE.toInt(), Shader.TileMode.CLAMP)
        fc.drawCircle(spotX, spotY, spotR, fill)
        fill.shader = null
        fill.color = 0x30807A68
        for (k in 0 until 6) {
            val a = rnd.nextFloat() * 6.28f; val r = rnd.nextFloat() * spotR * 0.65f
            fc.drawCircle(spotX + cos(a) * r, spotY + sin(a) * r, spotR * (0.08f + rnd.nextFloat() * 0.14f), fill)
        }
        // Two mountain ranges, a distant castle on the back one.
        mountains(fc, rnd, h * 0.58f, h * 0.12f, 0xFF120E2E.toInt(), 9)
        val peakX = w * 0.18f; val peakY = h * 0.6f
        fill.color = 0xFF0E0A26.toInt()
        for (t in 0 until 3) {
            val tx = peakX + (t - 1) * w * 0.035f
            val th = h * (0.05f + 0.02f * (1 - abs(t - 1)))
            fc.drawRect(tx - w * 0.012f, peakY - th, tx + w * 0.012f, peakY + h * 0.02f, fill)
            path.rewind()
            path.moveTo(tx - w * 0.018f, peakY - th); path.lineTo(tx, peakY - th - h * 0.03f); path.lineTo(tx + w * 0.018f, peakY - th); path.close()
            fc.drawPath(path, fill)
            add.color = 0xCCFFC060.toInt()
            fc.drawCircle(tx, peakY - th * 0.6f, u * 1.1f, add)
        }
        mountains(fc, rnd, h * 0.68f, h * 0.08f, 0xFF09071A.toInt(), 6)

        // Stone tower walls on both sides with glowing arched windows.
        for (side in 0..1) {
            val x0 = if (side == 0) -midM else w * 0.9f
            val x1 = if (side == 0) w * 0.1f else w + midM
            fill.shader = LinearGradient(x0, 0f, x1, 0f, if (side == 0) 0xFF15112A.toInt() else 0xFF231D3E.toInt(), if (side == 0) 0xFF231D3E.toInt() else 0xFF15112A.toInt(), Shader.TileMode.CLAMP)
            mc.drawRect(x0, 0f, x1, h * 0.82f, fill)
            fill.shader = null
            line.color = 0xFF0C0A1C.toInt()
            line.strokeWidth = u * 1.2f
            val rowH = u * 13f
            var y = 0f; var row = 0
            while (y < h * 0.82f) {
                mc.drawLine(x0, y, x1, y, line)
                var bx = x0 + (if (row % 2 == 0) 0f else u * 14f)
                while (bx < x1) { mc.drawLine(bx, y, bx, y + rowH, line); bx += u * 28f }
                y += rowH; row++
            }
            line.color = 0xFF3A3262.toInt()
            line.strokeWidth = u * 1.6f
            val edge = if (side == 0) x1 else x0
            mc.drawLine(edge, 0f, edge, h * 0.82f, line)
            // Window.
            val wx = if (side == 0) w * 0.035f else w * 0.965f
            val wy = h * (if (side == 0) 0.34f else 0.46f)
            val ww = w * 0.055f; val wh = h * 0.1f
            windows[side * 2] = wx; windows[side * 2 + 1] = wy
            path.rewind()
            path.moveTo(wx - ww / 2, wy + wh / 2)
            path.lineTo(wx - ww / 2, wy - wh / 2 + ww / 2)
            path.quadTo(wx - ww / 2, wy - wh / 2, wx, wy - wh / 2)
            path.quadTo(wx + ww / 2, wy - wh / 2, wx + ww / 2, wy - wh / 2 + ww / 2)
            path.lineTo(wx + ww / 2, wy + wh / 2)
            path.close()
            fill.shader = LinearGradient(0f, wy - wh / 2, 0f, wy + wh / 2, 0xFFFFD890.toInt(), 0xFFB04A14.toInt(), Shader.TileMode.CLAMP)
            mc.drawPath(path, fill)
            fill.shader = null
            line.color = 0xFF120E22.toInt(); line.strokeWidth = u * 1.8f
            mc.drawLine(wx, wy - wh / 2, wx, wy + wh / 2, line)
            mc.drawLine(wx - ww / 2, wy + wh * 0.05f, wx + ww / 2, wy + wh * 0.05f, line)
            mc.drawPath(path, line)
        }
        // Balcony floor.
        perspectiveFloor(mc, floorY, 0xFF1E1934.toInt(), 0xFF0A0816.toInt(), 0xFF2C2648.toInt(), midM)
        line.color = 0xFF4A4078.toInt(); line.strokeWidth = u * 2f
        mc.drawLine(-midM, floorY, w + midM, floorY, line)

        // Twinkling bright stars and floating candles.
        val nStars = when (quality) { GraphicsQuality.LOW -> 14; GraphicsQuality.MEDIUM -> 28; GraphicsQuality.HIGH -> 45 }
        repeat(nStars) { stars.add(rnd.nextFloat(), rnd.nextFloat() * rnd.nextFloat() * 0.6f + 0.02f, 1.2f + rnd.nextFloat() * 2.5f, rnd.nextFloat() * 6.28f, 0.7f + rnd.nextFloat() * 1.2f, 0) }
        val nCandles = when (quality) { GraphicsQuality.LOW -> 5; GraphicsQuality.MEDIUM -> 8; GraphicsQuality.HIGH -> 12 }
        repeat(nCandles) { props.add(sideX(rnd, 0.32f, 0.12f), 0.1f + rnd.nextFloat() * 0.6f, 0.6f + rnd.nextFloat() * 0.7f, rnd.nextFloat() * 6.28f, rnd.nextFloat() * 0.6f, 0) }
    }

    private fun mountains(c: Canvas, rnd: Random, base: Float, height: Float, color: Int, peaks: Int) {
        path.rewind()
        path.moveTo(-farM, h.toFloat())
        path.lineTo(-farM, base)
        val span = w + 2 * farM
        for (i in 0..peaks) {
            val x = -farM + span * i / peaks
            val peak = base - height * (0.3f + rnd.nextFloat() * 0.7f)
            val vx = x + span / peaks / 2f
            path.lineTo(x, peak)
            if (i < peaks) path.lineTo(vx, base - height * rnd.nextFloat() * 0.25f)
        }
        path.lineTo(w + farM, h.toFloat())
        path.close()
        fill.shader = null
        fill.color = color
        c.drawPath(path, fill)
    }

    // ---------------------------- Cave ----------------------------

    private fun buildCave(fc: Canvas, mc: Canvas, rnd: Random) {
        sky(fc, intArrayOf(0xFF01050A.toInt(), 0xFF052230.toInt(), 0xFF041820.toInt(), 0xFF010508.toInt()), floatArrayOf(0f, 0.5f, 0.75f, 1f))
        glow(fc, w * 0.5f, h * 0.55f, w * 0.75f, 0xFF0A5A6A.toInt(), 0.25f)
        // Distant stalactites and specks of far crystals.
        fill.color = 0xFF04121A.toInt()
        repeat(22) {
            val x = rnd.nextFloat() * (w + 2 * farM) - farM
            val len = h * (0.05f + rnd.nextFloat() * 0.14f)
            val wd = w * (0.015f + rnd.nextFloat() * 0.03f)
            path.rewind(); path.moveTo(x - wd, 0f); path.lineTo(x, len); path.lineTo(x + wd, 0f); path.close()
            fc.drawPath(path, fill)
        }
        repeat(50) {
            val c = if (rnd.nextBoolean()) 0xFF5CF0FF.toInt() else 0xFFB070FF.toInt()
            val x = rnd.nextFloat() * (w + 2 * farM) - farM; val y = h * (0.2f + rnd.nextFloat() * 0.6f)
            glow(fc, x, y, u * (3f + rnd.nextFloat() * 5f), c, 0.35f)
        }
        // Back rocks.
        mountains(fc, rnd, h * 0.74f, h * 0.1f, 0xFF031016.toInt(), 7)

        // Side walls.
        for (side in 0..1) {
            path.rewind()
            val outer = if (side == 0) -midM else w + midM
            path.moveTo(outer, 0f)
            var y = 0f
            while (y <= h) {
                val inX = w * (0.07f + 0.05f * sin(y / h * 7f + side * 2f) + rnd.nextFloat() * 0.025f)
                path.lineTo(if (side == 0) inX else w - inX, y)
                y += h / 18f
            }
            path.lineTo(outer, h.toFloat())
            path.close()
            fill.shader = null
            fill.color = 0xFF061820.toInt()
            mc.drawPath(path, fill)
            line.color = 0x5546C8E0; line.strokeWidth = u * 1.4f
            mc.drawPath(path, line)
        }
        // Floor with stalagmites.
        path.rewind()
        path.moveTo(-midM, h.toFloat())
        var x = -midM
        while (x <= w + midM) { path.lineTo(x, floorY + h * 0.03f + rnd.nextFloat() * h * 0.015f); x += w / 14f }
        path.lineTo(w + midM, h.toFloat())
        path.close()
        fill.shader = LinearGradient(0f, floorY, 0f, h.toFloat(), 0xFF0A2630.toInt(), 0xFF02080B.toInt(), Shader.TileMode.CLAMP)
        mc.drawPath(path, fill)
        fill.shader = null
        fill.color = 0xFF072028.toInt()
        repeat(6) {
            val sx = sideX(rnd, 0.3f, 0.05f) * w
            val sh = h * (0.04f + rnd.nextFloat() * 0.06f); val sw = w * (0.02f + rnd.nextFloat() * 0.02f)
            val sy = floorY + h * 0.04f
            path.rewind(); path.moveTo(sx - sw, sy); path.quadTo(sx - sw * 0.2f, sy - sh * 0.6f, sx, sy - sh); path.quadTo(sx + sw * 0.2f, sy - sh * 0.6f, sx + sw, sy); path.close()
            mc.drawPath(path, fill)
        }
        // Big stalactites; their tips drip.
        for (i in 0 until 10) {
            val t = (i + 0.5f) / 10f
            val sx = (t * (w + midM) - midM * 0.5f) + rnd.nextFloat() * w * 0.04f
            val edge = abs(t - 0.5f) * 2f
            val len = h * (0.04f + 0.14f * edge + rnd.nextFloat() * 0.05f)
            val wd = w * (0.035f + rnd.nextFloat() * 0.04f)
            val tipX = sx + rnd.nextFloat() * wd * 0.2f
            path.rewind()
            path.moveTo(sx - wd / 2, -u * 4f)
            path.quadTo(sx - wd * 0.15f, len * 0.6f, tipX, len)
            path.quadTo(sx + wd * 0.15f, len * 0.6f, sx + wd / 2, -u * 4f)
            path.close()
            fill.shader = LinearGradient(0f, 0f, 0f, len, 0xFF16404C.toInt(), 0xFF0A2430.toInt(), Shader.TileMode.CLAMP)
            mc.drawPath(path, fill)
            fill.shader = null
            line.color = 0x7746C8E0; line.strokeWidth = u * 1.2f
            mc.drawPath(path, line)
            if (tipX in 0f..w.toFloat()) tips.add(floatArrayOf(tipX, len))
        }
        // Crystal clusters on the walls, floor and ceiling.
        val hues = intArrayOf(0xFF4AE8FF.toInt(), 0xFFB070FF.toInt(), 0xFF40FFC0.toInt(), 0xFFFF70D0.toInt())
        val n = when (quality) { GraphicsQuality.LOW -> 7; GraphicsQuality.MEDIUM -> 10; GraphicsQuality.HIGH -> 14 }
        repeat(n) { i ->
            val spot = i % 3
            val cx: Float; val cy: Float; val dir: Float
            when (spot) {
                0 -> { val left = rnd.nextBoolean(); cx = if (left) w * (0.03f + rnd.nextFloat() * 0.08f) else w * (0.89f + rnd.nextFloat() * 0.08f); cy = h * (0.2f + rnd.nextFloat() * 0.55f); dir = if (left) 0f else PI.toFloat() }
                1 -> { cx = sideX(rnd, 0.36f, 0.06f) * w; cy = floorY + h * (0.035f + rnd.nextFloat() * 0.1f); dir = -PI.toFloat() / 2f }
                else -> { cx = sideX(rnd, 0.3f, 0.1f) * w; cy = h * 0.02f; dir = PI.toFloat() / 2f }
            }
            val size = u * (24f + rnd.nextFloat() * 20f)
            val hue = hues[rnd.nextInt(hues.size)]
            val cluster = Path()
            repeat(3 + rnd.nextInt(3)) {
                val a = dir + (rnd.nextFloat() - 0.5f) * 1.3f
                val len = size * (0.6f + rnd.nextFloat() * 0.8f)
                val wd = len * 0.26f
                val ca = cos(a); val sa = sin(a); val pa = -sa; val pb = ca
                val shard = Path()
                shard.moveTo(cx + pa * wd * 0.5f, cy + pb * wd * 0.5f)
                shard.lineTo(cx + ca * len * 0.72f + pa * wd * 0.6f, cy + sa * len * 0.72f + pb * wd * 0.6f)
                shard.lineTo(cx + ca * len, cy + sa * len)
                shard.lineTo(cx + ca * len * 0.72f - pa * wd * 0.6f, cy + sa * len * 0.72f - pb * wd * 0.6f)
                shard.lineTo(cx - pa * wd * 0.5f, cy - pb * wd * 0.5f)
                shard.close()
                fill.color = withAlpha(darken(hue, 0.6f), 0.95f)
                mc.drawPath(shard, fill)
                line.color = withAlpha(hue, 0.55f); line.strokeWidth = u * 0.9f
                mc.drawLine(cx, cy, cx + ca * len, cy + sa * len, line)
                mc.drawPath(shard, line)
                cluster.addPath(shard)
            }
            crystalPaths.add(cluster)
            props.add(cx / w, cy / h, 1f, rnd.nextFloat() * 6.28f, size, hue)
        }
    }

    // ---------------------------- Library ----------------------------

    private val bookColors = intArrayOf(0xFF7A1C1C.toInt(), 0xFF1C4A2A.toInt(), 0xFF1C2E5A.toInt(), 0xFF5A3A1C.toInt(), 0xFF6A4A10.toInt(), 0xFF4A1C4A.toInt(), 0xFF2A2A2A.toInt())

    private fun buildLibrary(fc: Canvas, mc: Canvas, rnd: Random) {
        sky(fc, intArrayOf(0xFF0C0703.toInt(), 0xFF22150A.toInt(), 0xFF170D06.toInt(), 0xFF060302.toInt()), floatArrayOf(0f, 0.45f, 0.75f, 1f))
        // Distant shelves covering the back wall.
        var y = h * 0.05f
        val shelfH = u * 34f
        while (y < h * 0.8f) {
            var x = -farM
            while (x < w + farM) {
                val bw = u * (4f + rnd.nextFloat() * 5f)
                val bh = shelfH * (0.62f + rnd.nextFloat() * 0.3f)
                fill.color = bookColors[rnd.nextInt(bookColors.size)]
                fc.drawRect(x, y + shelfH - bh, x + bw - u * 0.6f, y + shelfH, fill)
                x += bw
            }
            fill.color = 0xFF2A1A0C.toInt()
            fc.drawRect(-farM, y + shelfH, w + farM, y + shelfH + u * 3f, fill)
            y += shelfH + u * 3f
        }
        fill.color = 0xA80C0703.toInt()
        fc.drawRect(-farM, 0f, w + farM, h.toFloat(), fill)
        // A tall pointed window behind the opponent.
        spotX = w * 0.5f; spotY = h * 0.16f; spotR = w * 0.32f
        val wl = w * 0.36f; val wr = w * 0.64f; val wt = h * 0.025f; val wb = h * 0.33f
        path.rewind()
        path.moveTo(wl, wb); path.lineTo(wl, wt + (wr - wl) * 0.55f)
        path.quadTo(wl, wt + (wr - wl) * 0.1f, (wl + wr) / 2, wt)
        path.quadTo(wr, wt + (wr - wl) * 0.1f, wr, wt + (wr - wl) * 0.55f)
        path.lineTo(wr, wb); path.close()
        fill.color = 0xFF2A1A0C.toInt()
        rect.set(wl - u * 6f, wt - u * 6f, wr + u * 6f, wb + u * 8f)
        fc.drawRect(rect.left, wt + (wr - wl) * 0.3f, rect.right, rect.bottom, fill)
        fill.shader = LinearGradient(0f, wt, 0f, wb, 0xFF9A8A62.toInt(), 0xFF3A3020.toInt(), Shader.TileMode.CLAMP)
        fc.drawPath(path, fill)
        fill.shader = null
        line.color = 0xFF1A1008.toInt(); line.strokeWidth = u * 2.2f
        fc.drawPath(path, line)
        for (k in 1..2) fc.drawLine(wl + (wr - wl) * k / 3f, wt + (wr - wl) * 0.25f, wl + (wr - wl) * k / 3f, wb, line)
        for (k in 1..3) fc.drawLine(wl, wt + (wr - wl) * 0.55f + (wb - wt - (wr - wl) * 0.55f) * k / 4f, wr, wt + (wr - wl) * 0.55f + (wb - wt - (wr - wl) * 0.55f) * k / 4f, line)
        fc.drawCircle((wl + wr) / 2, wt + (wr - wl) * 0.33f, (wr - wl) * 0.14f, line)
        glow(fc, spotX, h * 0.18f, w * 0.45f, 0xFFFFD890.toInt(), 0.3f)
        // Wooden floor with a rug.
        perspectiveFloor(fc, floorY, 0xFF2E1A0C.toInt(), 0xFF100804.toInt(), 0xFF1E1006.toInt(), farM)
        rect.set(w * 0.08f, h * 0.84f, w * 0.92f, h * 0.98f)
        fill.color = 0xFF5A1414.toInt()
        fc.drawOval(rect, fill)
        line.color = 0xFFB8862A.toInt(); line.strokeWidth = u * 2f
        rect.inset(u * 6f, u * 4f)
        fc.drawOval(rect, line)

        // Tall bookshelves on both sides (and a ladder).
        for (side in 0..1) {
            val x0 = if (side == 0) -midM else w * 0.83f
            val x1 = if (side == 0) w * 0.17f else w + midM
            val bottom = h * 0.88f
            fill.color = 0xFF3A2212.toInt()
            mc.drawRect(x0, 0f, x1, bottom, fill)
            val inL = x0 + u * 8f; val inR = x1 - u * 8f
            fill.color = 0xFF170C05.toInt()
            mc.drawRect(inL, 0f, inR, bottom - u * 8f, fill)
            var sy = h * 0.02f
            val sh = u * 58f
            while (sy + sh < bottom - u * 8f) {
                var bx = inL
                while (bx < inR - u * 4f) {
                    val bw = min(u * (6f + rnd.nextFloat() * 8f), inR - bx)
                    val bh = sh * (0.6f + rnd.nextFloat() * 0.32f)
                    val col = bookColors[rnd.nextInt(bookColors.size)]
                    fill.color = col
                    mc.drawRect(bx, sy + sh - bh, bx + bw - u * 0.8f, sy + sh, fill)
                    line.color = withAlpha(0xFFD8B060.toInt(), 0.5f); line.strokeWidth = u * 0.8f
                    mc.drawLine(bx + u, sy + sh - bh * 0.85f, bx + bw - u * 1.8f, sy + sh - bh * 0.85f, line)
                    mc.drawLine(bx + u, sy + sh - bh * 0.2f, bx + bw - u * 1.8f, sy + sh - bh * 0.2f, line)
                    fill.color = 0x33000000
                    mc.drawRect(bx + bw * 0.6f, sy + sh - bh, bx + bw - u * 0.8f, sy + sh, fill)
                    bx += bw
                }
                fill.color = 0xFF4A2C16.toInt()
                mc.drawRect(x0, sy + sh, x1, sy + sh + u * 5f, fill)
                line.color = 0xFF6A4424.toInt(); line.strokeWidth = u
                mc.drawLine(x0, sy + sh, x1, sy + sh, line)
                sy += sh + u * 5f
            }
            line.color = 0xFF5A3A1E.toInt(); line.strokeWidth = u * 2f
            val edge = if (side == 0) x1 else x0
            mc.drawLine(edge, 0f, edge, bottom, line)
            if (side == 1) {
                // A library ladder leaning on the right shelf.
                line.color = 0xFF6A4424.toInt(); line.strokeWidth = u * 3f
                val lx0 = w * 0.8f; val lx1 = w * 0.9f
                mc.drawLine(lx0, h * 0.86f, lx0 + w * 0.06f, h * 0.18f, line)
                mc.drawLine(lx1, h * 0.86f, lx1 + w * 0.06f, h * 0.18f, line)
                var t = 0.05f
                while (t < 1f) {
                    val ry = h * 0.86f + (h * 0.18f - h * 0.86f) * t
                    mc.drawLine(lx0 + w * 0.06f * t, ry, lx1 + w * 0.06f * t, ry, line)
                    t += 0.08f
                }
            }
        }

        // Light beams from the window.
        val nBeams = when (quality) { GraphicsQuality.LOW -> 1; GraphicsQuality.MEDIUM -> 2; GraphicsQuality.HIGH -> 3 }
        beamShader = LinearGradient(0f, h * 0.1f, 0f, h * 0.9f, 0x38FFE0A0, 0x00FFE0A0, Shader.TileMode.CLAMP)
        val tops = floatArrayOf(0.47f, 0.42f, 0.55f)
        val bottoms = floatArrayOf(0.3f, 0.12f, 0.62f)
        for (b in 0 until nBeams) {
            val tx = w * tops[b]; val bx = w * bottoms[b]
            beamTop[b] = tx; beamBottom[b] = bx
            val p = Path()
            p.moveTo(tx - w * 0.03f, h * 0.12f); p.lineTo(tx + w * 0.03f, h * 0.12f)
            p.lineTo(bx + w * 0.12f, h * 0.9f); p.lineTo(bx - w * 0.12f, h * 0.9f); p.close()
            beams.add(p)
        }
        // Floating books.
        val nBooks = when (quality) { GraphicsQuality.LOW -> 3; GraphicsQuality.MEDIUM -> 5; GraphicsQuality.HIGH -> 7 }
        repeat(nBooks) { i ->
            props.add(sideX(rnd, 0.33f, 0.2f), 0.14f + rnd.nextFloat() * 0.56f, 0.7f + rnd.nextFloat() * 0.6f, rnd.nextFloat() * 6.28f, 1f,
                bookColors[rnd.nextInt(bookColors.size - 1)], if (i % 2 == 0) 1 else 0)
        }
    }

    // ---------------------------- Volcano ----------------------------

    private fun buildVolcano(fc: Canvas, mc: Canvas, rnd: Random) {
        sky(fc, intArrayOf(0xFF080202.toInt(), 0xFF240604.toInt(), 0xFF4A1006.toInt(), 0xFF1A0402.toInt()), floatArrayOf(0f, 0.4f, 0.68f, 1f))
        // Smoke-filled sky.
        repeat(16) {
            val x = rnd.nextFloat() * (w + 2 * farM) - farM; val y = h * rnd.nextFloat() * 0.45f
            val r = w * (0.15f + rnd.nextFloat() * 0.2f)
            fill.color = withAlpha(0xFF0A0303.toInt(), 0.5f)
            rect.set(x - r, y - r * 0.6f, x + r, y + r * 0.6f)
            fc.drawBitmap(FxAssets.puff, null, rect, fill)
        }
        // Two distant volcanoes with glowing craters and lava streaks.
        spotX = w * 0.3f; spotY = h * 0.42f; spotR = w * 0.22f
        volcanoCone(fc, rnd, spotX, spotY, w * 0.55f, h * 0.66f)
        volcanoCone(fc, rnd, w * 0.84f, h * 0.5f, w * 0.38f, h * 0.68f)
        glow(fc, w * 0.5f, h * 0.66f, w * 0.9f, 0xFFFF3A08.toInt(), 0.22f)
        mountains(fc, rnd, h * 0.74f, h * 0.06f, 0xFF120302.toInt(), 8)

        // Jagged rock walls.
        for (side in 0..1) {
            path.rewind()
            val outer = if (side == 0) -midM else w + midM
            path.moveTo(outer, 0f)
            var y = 0f
            while (y <= h * 0.86f) {
                val inX = w * (0.05f + rnd.nextFloat() * 0.07f + 0.04f * sin(y / h * 5f + side))
                path.lineTo(if (side == 0) inX else w - inX, y)
                y += h / 22f
            }
            path.lineTo(outer, h * 0.86f)
            path.close()
            fill.shader = null
            fill.color = 0xFF140806.toInt()
            mc.drawPath(path, fill)
            line.color = 0xAA6A2010.toInt(); line.strokeWidth = u * 1.6f
            mc.drawPath(path, line)
        }
        // Basalt floor with dark cracks (the glow is drawn live).
        path.rewind()
        path.moveTo(-midM, h.toFloat())
        var x = -midM
        while (x <= w + midM) { path.lineTo(x, floorY + rnd.nextFloat() * h * 0.015f); x += w / 16f }
        path.lineTo(w + midM, h.toFloat())
        path.close()
        fill.shader = LinearGradient(0f, floorY, 0f, h.toFloat(), 0xFF221009.toInt(), 0xFF0A0403.toInt(), Shader.TileMode.CLAMP)
        mc.drawPath(path, fill)
        fill.shader = null
        lavaTop = h * 0.945f
        repeat(7) {
            val cp = Path()
            var cx = sideX(rnd, 0.45f, 0.05f) * w
            var cy = floorY + h * 0.02f + rnd.nextFloat() * h * 0.05f
            cp.moveTo(cx, cy)
            repeat(5) {
                cx += jitter(w * 0.05f, rnd); cy += h * (0.008f + rnd.nextFloat() * 0.015f)
                cp.lineTo(cx, min(cy, lavaTop))
            }
            line.color = 0xFF3A0C04.toInt(); line.strokeWidth = u * 3f
            mc.drawPath(cp, line)
            cracks.add(cp)
        }
        lavaShader = LinearGradient(0f, lavaTop - u * 4f, 0f, h.toFloat(), intArrayOf(0xFFFFE080.toInt(), 0xFFFF7A1A.toInt(), 0xFFB0200A.toInt()), floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP)
        val nBubbles = when (quality) { GraphicsQuality.LOW -> 3; GraphicsQuality.MEDIUM -> 5; GraphicsQuality.HIGH -> 8 }
        repeat(nBubbles) { props.add(rnd.nextFloat(), 0f, 1f, 0f, 1.2f + rnd.nextFloat() * 1.6f, 0); props.pulse[props.n - 1] = rnd.nextFloat() }
    }

    private fun jitter(v: Float, r: Random) = (r.nextFloat() - 0.5f) * 2f * v

    private fun volcanoCone(c: Canvas, rnd: Random, px: Float, py: Float, width: Float, base: Float) {
        path.rewind()
        path.moveTo(px - width / 2, base)
        path.quadTo(px - width * 0.2f, py + (base - py) * 0.3f, px - width * 0.06f, py)
        path.lineTo(px + width * 0.06f, py)
        path.quadTo(px + width * 0.2f, py + (base - py) * 0.3f, px + width / 2, base)
        path.close()
        fill.shader = null
        fill.color = 0xFF160505.toInt()
        c.drawPath(path, fill)
        glow(c, px, py, width * 0.25f, 0xFFFF6A1A.toInt(), 0.6f)
        repeat(3) {
            val p = Path()
            var x = px + jitter(width * 0.04f, rnd); var y = py
            p.moveTo(x, y)
            while (y < base - (base - py) * 0.2f) {
                x += jitter(width * 0.03f, rnd) + (x - px) * 0.08f; y += (base - py) * 0.08f
                p.lineTo(x, y)
            }
            addLine.color = 0x44FF5A14; addLine.strokeWidth = u * 3.5f
            c.drawPath(p, addLine)
            addLine.color = 0xAAFF8A2A.toInt(); addLine.strokeWidth = u * 1.1f
            c.drawPath(p, addLine)
        }
    }

    // ---------------------------- Sky temple ----------------------------

    private fun buildSky(fc: Canvas, mc: Canvas, rnd: Random) {
        sky(fc, intArrayOf(0xFF07122E.toInt(), 0xFF1A3468.toInt(), 0xFF4A4A88.toInt(), 0xFFA87890.toInt(), 0xFF5A568A.toInt()), floatArrayOf(0f, 0.35f, 0.58f, 0.7f, 1f))
        spotX = w * 0.22f; spotY = h * 0.64f; spotR = w * 0.06f
        glow(fc, spotX, spotY, w * 0.5f, 0xFFFFC880.toInt(), 0.28f)
        fill.shader = RadialGradient(spotX, spotY, spotR, 0xFFFFFFF0.toInt(), 0xFFFFE0A0.toInt(), Shader.TileMode.CLAMP)
        fc.drawCircle(spotX, spotY, spotR, fill)
        fill.shader = null
        // Faint high stars at the top.
        repeat(60) {
            fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.15f + rnd.nextFloat() * 0.35f)
            fc.drawCircle(rnd.nextFloat() * (w + 2 * farM) - farM, rnd.nextFloat() * h * 0.25f, u * (0.3f + rnd.nextFloat() * 0.5f), fill)
        }
        // Distant floating islands with tiny temples.
        floatingIsland(fc, w * 0.78f, h * 0.38f, w * 0.18f)
        floatingIsland(fc, w * 0.08f, h * 0.47f, w * 0.11f)
        // The sea of clouds below.
        fill.shader = null
        repeat(40) {
            val x = rnd.nextFloat() * (w + 2 * farM) - farM
            val y = h * (0.74f + rnd.nextFloat() * 0.26f)
            val r = w * (0.08f + rnd.nextFloat() * 0.12f)
            fill.color = withAlpha(if (rnd.nextBoolean()) 0xFFC8C0E0.toInt() else 0xFF9890C0.toInt(), 0.4f)
            rect.set(x - r, y - r * 0.55f, x + r, y + r * 0.55f)
            fc.drawBitmap(FxAssets.puff, null, rect, fill)
        }

        // Marble columns and broken architraves.
        for (side in 0..1) {
            column(mc, if (side == 0) w * 0.065f else w * 0.935f, w * 0.1f, h * 0.06f, h * 0.83f)
            column(mc, if (side == 0) -w * 0.07f else w * 1.07f, w * 0.09f, h * 0.02f, h * 0.83f)
            path.rewind()
            val sx = if (side == 0) -midM else w + midM
            val ex = if (side == 0) w * 0.27f else w * 0.73f
            path.moveTo(sx, h * 0.01f)
            path.lineTo(ex, h * 0.01f)
            path.lineTo(ex - (if (side == 0) 1 else -1) * w * 0.03f, h * 0.035f)
            path.lineTo(ex - (if (side == 0) 1 else -1) * w * 0.01f, h * 0.045f)
            path.lineTo(sx, h * 0.045f)
            path.close()
            fill.shader = LinearGradient(0f, 0f, 0f, h * 0.05f, 0xFFE0DAEC.toInt(), 0xFF8A84A8.toInt(), Shader.TileMode.CLAMP)
            mc.drawPath(path, fill)
            fill.shader = null
            line.color = 0xFFD8B060.toInt(); line.strokeWidth = u * 1.4f
            mc.drawLine(sx, h * 0.04f, ex - (if (side == 0) 1 else -1) * w * 0.012f, h * 0.04f, line)
        }
        // Marble platform with gold trim.
        perspectiveFloor(mc, h * 0.83f, 0xFF4E4A76.toInt(), 0xFF24223E.toInt(), 0xFF6A6698.toInt(), midM)
        line.color = 0xFFD8B060.toInt(); line.strokeWidth = u * 2.4f
        mc.drawLine(-midM, h * 0.83f, w + midM, h * 0.83f, line)

        // Cloud sprites in three layers.
        spriteU = u
        cloudSprites = Array(3) { cloudSprite(rnd) }
        val nFar = when (quality) { GraphicsQuality.LOW -> 3; GraphicsQuality.MEDIUM -> 5; GraphicsQuality.HIGH -> 7 }
        repeat(nFar) { clouds.add(rnd.nextFloat(), 0.6f + rnd.nextFloat() * 0.18f, 0.7f + rnd.nextFloat() * 0.6f, 0f, 0.8f + rnd.nextFloat() * 0.6f, rnd.nextInt(3), 0) }
        repeat(nFar - 1) { clouds.add(rnd.nextFloat(), 0.08f + rnd.nextFloat() * 0.4f, 0.7f + rnd.nextFloat() * 0.6f, 0f, 0.6f + rnd.nextFloat() * 0.5f, rnd.nextInt(3), 1) }
        if (quality != GraphicsQuality.LOW) repeat(nFar / 2) { clouds.add(rnd.nextFloat(), 0.9f + rnd.nextFloat() * 0.1f, 0.8f + rnd.nextFloat() * 0.5f, 0f, 1.6f + rnd.nextFloat() * 0.6f, rnd.nextInt(3), 2) }
    }

    private fun floatingIsland(c: Canvas, x: Float, y: Float, size: Float) {
        path.rewind()
        path.moveTo(x - size / 2, y)
        path.quadTo(x - size * 0.2f, y + size * 0.45f, x, y + size * 0.7f)
        path.quadTo(x + size * 0.2f, y + size * 0.45f, x + size / 2, y)
        path.close()
        fill.shader = null
        fill.color = 0xFF3A3866.toInt()
        c.drawPath(path, fill)
        fill.color = 0xFF4A6A6A.toInt()
        c.drawRect(x - size / 2, y - size * 0.04f, x + size / 2, y + size * 0.02f, fill)
        fill.color = 0xFF8A86B4.toInt()
        val tw = size * 0.5f; val th = size * 0.3f
        for (k in 0..3) c.drawRect(x - tw / 2 + k * tw / 3 - size * 0.015f, y - th, x - tw / 2 + k * tw / 3 + size * 0.015f, y - size * 0.04f, fill)
        path.rewind()
        path.moveTo(x - tw * 0.62f, y - th); path.lineTo(x, y - th - size * 0.14f); path.lineTo(x + tw * 0.62f, y - th); path.close()
        c.drawPath(path, fill)
    }

    private fun column(c: Canvas, cx: Float, cw: Float, top: Float, bottom: Float) {
        val l = cx - cw / 2; val r = cx + cw / 2
        fill.shader = LinearGradient(l, 0f, r, 0f, intArrayOf(0xFF6A6488.toInt(), 0xFFE8E2F2.toInt(), 0xFFB8B2CC.toInt(), 0xFF5A5478.toInt()), floatArrayOf(0f, 0.4f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(l, top + cw * 0.3f, r, bottom - cw * 0.3f, fill)
        line.shader = null
        line.color = 0x405A5478; line.strokeWidth = u * 1.2f
        for (k in 1..4) c.drawLine(l + cw * k / 5f, top + cw * 0.35f, l + cw * k / 5f, bottom - cw * 0.35f, line)
        // Capital and base.
        fill.shader = LinearGradient(0f, top, 0f, top + cw * 0.3f, 0xFFF0EAF8.toInt(), 0xFF9A94B8.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(l - cw * 0.18f, top, r + cw * 0.18f, top + cw * 0.3f, fill)
        fill.shader = LinearGradient(0f, bottom - cw * 0.3f, 0f, bottom, 0xFFD8D2E8.toInt(), 0xFF6A6488.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(l - cw * 0.15f, bottom - cw * 0.3f, r + cw * 0.15f, bottom, fill)
        fill.shader = null
        line.color = 0xFFD8B060.toInt(); line.strokeWidth = u * 1.4f
        c.drawLine(l - cw * 0.18f, top + cw * 0.3f, r + cw * 0.18f, top + cw * 0.3f, line)
    }

    private fun cloudSprite(rnd: Random): Bitmap {
        val bw = max(8, (u * 150f).toInt()); val bh = max(4, (u * 62f).toInt())
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val r = RectF()
        repeat(7) {
            val x = bw * (0.2f + rnd.nextFloat() * 0.6f); val y = bh * (0.55f + rnd.nextFloat() * 0.15f)
            val s = bh * (0.35f + rnd.nextFloat() * 0.2f)
            p.color = 0xCCA8A0CC.toInt()
            r.set(x - s * 1.4f, y - s, x + s * 1.4f, y + s)
            c.drawBitmap(FxAssets.puff, null, r, p)
        }
        repeat(8) {
            val x = bw * (0.18f + rnd.nextFloat() * 0.64f); val y = bh * (0.38f + rnd.nextFloat() * 0.18f)
            val s = bh * (0.3f + rnd.nextFloat() * 0.22f)
            p.color = 0xEEFFFFFF.toInt()
            r.set(x - s * 1.3f, y - s, x + s * 1.3f, y + s)
            c.drawBitmap(FxAssets.puff, null, r, p)
        }
        return b
    }

    private fun darken(c: Int, k: Float): Int {
        val r = (((c shr 16) and 0xFF) * (1f - k)).toInt()
        val g = (((c shr 8) and 0xFF) * (1f - k)).toInt()
        val b = ((c and 0xFF) * (1f - k)).toInt()
        return (c and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
    }

    /** Frees the cached bitmaps (they are rebuilt on the next draw). */
    fun release() {
        far?.recycle(); mid?.recycle(); far = null; mid = null
        for (s in cloudSprites) s.recycle()
        cloudSprites = emptyArray()
        dirty = true
    }
}
