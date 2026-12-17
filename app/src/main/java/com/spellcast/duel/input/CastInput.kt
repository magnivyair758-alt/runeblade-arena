package com.spellcast.duel.input

import android.graphics.Canvas
import android.view.MotionEvent
import com.spellcast.duel.audio.Haptics
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.fx.EffectLayer
import com.spellcast.duel.fx.GlowStroke
import com.spellcast.duel.fx.PK
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.recognition.Pt
import kotlin.math.hypot
import kotlin.random.Random

enum class InputSource { TOUCH, AIR }

/**
 * Collects strokes from two independent pens (two hands in the air, or two fingers on the
 * screen), renders each pen's glowing trail and reports every finished stroke with its slot.
 */
class CastInput(private val onStroke: (points: List<Pt>, source: InputSource, slot: Int) -> Unit) {

    /** A hand cursor shown while a hand is tracked in the air. */
    class Cursor {
        var visible = false
        var x = 0f
        var y = 0f
        var pinching = false
    }

    private class Pen {
        val xs = FloatArray(MAX_PTS)
        val ys = FloatArray(MAX_PTS)
        var n = 0
        var drawing = false
        var source = InputSource.TOUCH
        /** The last stroke fading out after release. */
        val fadeXs = FloatArray(MAX_PTS)
        val fadeYs = FloatArray(MAX_PTS)
        var fadeN = 0
        var fadeLife = 0f
        var sparkleTimer = 0f
        val cursor = Cursor()
        val glow = GlowStroke()
    }

    private val pens = arrayOf(Pen(), Pen())
    /** Touch pointer id per pen slot (-1 = free). */
    private val pointerOf = intArrayOf(-1, -1)

    var touchEnabled = true
    var enabled = true
        set(v) {
            if (field && !v) cancelAll()
            field = v
        }

    /** Trail color per slot (left hand / first finger, right hand / second finger). */
    val colors = intArrayOf(0xFF59C8FF.toInt(), 0xFFFFA040.toInt())

    /** Calls [f] with every [step]-th point of the strokes being drawn (live = true) and fading out. */
    fun forEachTrailPoint(step: Int, f: (x: Float, y: Float, live: Boolean) -> Unit) {
        for (p in pens) {
            var i = 0
            while (i < p.n) { f(p.xs[i], p.ys[i], true); i += step }
            if (p.fadeLife > 0f) {
                i = 0
                while (i < p.fadeN) { f(p.fadeXs[i], p.fadeYs[i], false); i += step }
            }
        }
    }

    fun cursor(slot: Int): Cursor = pens[slot].cursor
    fun isDrawing(slot: Int) = pens[slot].drawing
    val anyDrawing: Boolean get() = pens.any { it.drawing }
    val anyHandVisible: Boolean get() = pens.any { it.cursor.visible }

    /** Where the player is pointing now: the tip of a stroke being drawn, else a hand cursor (null if neither). */
    fun pointerX(): Float? {
        for (p in pens) if (p.drawing && p.n > 0) return p.xs[p.n - 1]
        for (p in pens) if (p.cursor.visible) return p.cursor.x
        return null
    }

    fun begin(slot: Int, x: Float, y: Float, src: InputSource) {
        if (!enabled) return
        val p = pens[slot]
        p.drawing = true
        p.source = src
        p.n = 0
        add(p, x, y)
        SoundEngine.setPen(true)
        Haptics.penDown()
    }

    fun move(slot: Int, x: Float, y: Float) {
        val p = pens[slot]
        if (!p.drawing) return
        if (p.n > 0 && hypot(x - p.xs[p.n - 1], y - p.ys[p.n - 1]) < 3f) return
        add(p, x, y)
    }

    fun end(slot: Int) {
        val p = pens[slot]
        if (!p.drawing) return
        p.drawing = false
        if (!anyDrawing) SoundEngine.setPen(false)
        System.arraycopy(p.xs, 0, p.fadeXs, 0, p.n)
        System.arraycopy(p.ys, 0, p.fadeYs, 0, p.n)
        p.fadeN = p.n
        p.fadeLife = 0.35f
        val pts = (0 until p.n).map { Pt(p.xs[it], p.ys[it]) }
        p.n = 0
        onStroke(pts, p.source, slot)
    }

    fun cancel(slot: Int) {
        val p = pens[slot]
        p.drawing = false
        p.n = 0
        if (!anyDrawing) SoundEngine.setPen(false)
    }

    fun cancelAll() {
        for (i in pens.indices) cancel(i)
        pointerOf.fill(-1)
    }

    private fun add(p: Pen, x: Float, y: Float) {
        if (p.n >= MAX_PTS) return
        p.xs[p.n] = x; p.ys[p.n] = y; p.n++
    }

    private fun slotOfPointer(id: Int) = pointerOf.indexOf(id)

    fun onTouch(e: MotionEvent): Boolean {
        if (!touchEnabled || !enabled) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                val id = e.getPointerId(idx)
                // First finger takes slot 0, a second simultaneous finger slot 1.
                val slot = (0 until 2).firstOrNull { pointerOf[it] == -1 && !pens[it].drawing }
                if (slot != null) {
                    pointerOf[slot] = id
                    begin(slot, e.getX(idx), e.getY(idx), InputSource.TOUCH)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val slot = slotOfPointer(e.getPointerId(i))
                    if (slot < 0 || pens[slot].source != InputSource.TOUCH) continue
                    for (h in 0 until e.historySize) move(slot, e.getHistoricalX(i, h), e.getHistoricalY(i, h))
                    move(slot, e.getX(i), e.getY(i))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val slot = slotOfPointer(e.getPointerId(e.actionIndex))
                if (slot >= 0) {
                    pointerOf[slot] = -1
                    if (pens[slot].source == InputSource.TOUCH) end(slot)
                }
            }
            MotionEvent.ACTION_CANCEL -> cancelAll()
        }
        return true
    }

    fun update(dt: Float, fx: EffectLayer) {
        for ((slot, p) in pens.withIndex()) {
            if (p.fadeLife > 0f) p.fadeLife -= dt
            p.sparkleTimer += dt
            if (p.drawing && p.n > 0 && p.sparkleTimer > 0.016f) {
                p.sparkleTimer = 0f
                val x = p.xs[p.n - 1]; val y = p.ys[p.n - 1]
                val color = colors[slot]
                fx.particles.spawn(
                    PK.GLOW, x, y, (Random.nextFloat() - 0.5f) * 120f, (Random.nextFloat() - 0.5f) * 120f,
                    0.5f, 10f + Random.nextFloat() * 8f, 1f, color, color, 2f, 40f
                )
                fx.particles.spawn(
                    PK.SPARK, x, y, (Random.nextFloat() - 0.5f) * 500f, (Random.nextFloat() - 0.5f) * 500f,
                    0.3f, 3f, 1f, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 3f, 300f
                )
            }
        }
    }

    fun draw(canvas: Canvas, width: Float) {
        for ((slot, p) in pens.withIndex()) {
            val color = colors[slot]
            if (p.fadeLife > 0f && p.fadeN > 1) {
                p.glow.draw(canvas, p.fadeXs, p.fadeYs, p.fadeN, color, width, (p.fadeLife / 0.35f).coerceIn(0f, 1f))
            }
            if (p.drawing && p.n > 1) p.glow.draw(canvas, p.xs, p.ys, p.n, color, width)
        }
    }

    /** Hand cursors: glowing orbs in each hand's color that get brighter while pinching. */
    fun drawHandCursors(canvas: Canvas, density: Float, paint: android.graphics.Paint) {
        for ((slot, p) in pens.withIndex()) {
            val c = p.cursor
            if (!c.visible) continue
            val color = colors[slot]
            val r = (if (c.pinching) 16f else 11f) * density
            paint.color = ParticleSystem.withAlpha(color, if (c.pinching) 0.35f else 0.18f)
            canvas.drawCircle(c.x, c.y, r * 2.4f, paint)
            paint.color = ParticleSystem.withAlpha(color, if (c.pinching) 0.9f else 0.55f)
            canvas.drawCircle(c.x, c.y, r, paint)
            paint.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), if (c.pinching) 1f else 0.6f)
            canvas.drawCircle(c.x, c.y, r * 0.4f, paint)
        }
    }

    companion object {
        const val MAX_PTS = 1024
        const val LEFT = 0
        const val RIGHT = 1
        /** Color of the user's left hand trail. */
        const val LEFT_COLOR = 0xFF59C8FF.toInt()
        /** Color of the user's right hand trail. */
        const val RIGHT_COLOR = 0xFFFFA040.toInt()

        /** Touch trail colors: the first finger keeps the wizard's glow, the second contrasts with it. */
        fun touchColors(glow: Int): IntArray {
            val r = (glow shr 16) and 0xFF
            val b = glow and 0xFF
            val second = if (r > b) LEFT_COLOR else RIGHT_COLOR
            return intArrayOf(glow, second)
        }
    }
}
