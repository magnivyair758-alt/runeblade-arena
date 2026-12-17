package com.spellcast.duel.fx

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.spellcast.duel.game.Boss
import kotlin.math.cos
import kotlin.math.sin

/** Procedural portraits of chapters 6-9: the Forest of Souls, the Depths, the Sky City and Beyond the Stars. */
object ExpansionBossArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val add = FxAssets.additive()
    private val addStroke = FxAssets.additive().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val rect = RectF()

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, a: Float) = WizardArt.glowSprite(c, x, y, r, color, a)
    private fun ch(p: BossPose) = if (p.charging) p.charge else 0f
    private fun bob(time: Float, s: Float) = sin(time * 2.1f) * 4f * s
    private fun lighten(c: Int, t: Float) = WizardArt.lighten(c, t)
    private fun darken(c: Int, t: Float) = WizardArt.darken(c, t)

    fun draw(c: Canvas, boss: Boss, cx: Float, cy: Float, s: Float, time: Float, hit: Float, casting: Float, pose: BossPose): Boolean {
        when (boss) {
            Boss.DRYAD -> dryad(c, cx, cy, s, time, casting)
            Boss.GHOST_HUNTER -> ghostHunter(c, cx, cy, s, time, casting)
            Boss.SPIDER_QUEEN -> spiderQueen(c, cx, cy, s, time, casting)
            Boss.SHAMAN -> shaman(c, cx, cy, s, time, casting)
            Boss.ANCIENT_TREANT -> treant(c, cx, cy, s, time, casting)
            Boss.FOREST_SPIRIT -> forestSpirit(c, cx, cy, s, time, casting)
            Boss.SIREN -> siren(c, cx, cy, s, time, casting)
            Boss.GHOST_PIRATE -> ghostPirate(c, cx, cy, s, time, casting)
            Boss.ELECTRIC_JELLYFISH -> jellyfish(c, cx, cy, s, time, casting)
            Boss.CRAB_KING -> crabKing(c, cx, cy, s, time, casting, pose)
            Boss.MAELSTROM -> maelstrom(c, cx, cy, s, time, casting)
            Boss.LEVIATHAN -> leviathan(c, cx, cy, s, time, casting, pose)
            Boss.ARCANE_ENGINEER -> engineer(c, cx, cy, s, time, casting)
            Boss.RUNE_GOLEM -> runeGolem(c, cx, cy, s, time, casting)
            Boss.GRIFFIN -> griffin(c, cx, cy, s, time, casting)
            Boss.ALCHEMIST -> alchemist(c, cx, cy, s, time, casting)
            Boss.GATEKEEPER -> gatekeeper(c, cx, cy, s, time, casting)
            Boss.SKY_KING -> skyKing(c, cx, cy, s, time, casting, pose)
            Boss.COSMIC_DEVOURER -> devourer(c, cx, cy, s, time, casting, pose)
            Boss.VOID_ORACLE -> oracle(c, cx, cy, s, time, casting)
            Boss.DARK_DOPPELGANGER -> doppelganger(c, cx, cy, s, time, casting)
            Boss.CHRONOMANCER -> chronomancer(c, cx, cy, s, time, casting)
            Boss.NEWBORN_STAR -> star(c, cx, cy, s, time, casting, pose)
            Boss.THE_VOID -> theVoid(c, cx, cy, s, time, casting, pose)
            else -> return false
        }
        if (hit > 0f) glow(c, cx, cy + 10f * s, 150f * s, 0xFFFFFFFF.toInt(), hit * 0.8f)
        return true
    }

    /** How wide a portrait is, relative to a wizard. */
    fun widthFactor(boss: Boss): Float? = when (boss) {
        Boss.SPIDER_QUEEN, Boss.CRAB_KING -> 1.4f
        Boss.ANCIENT_TREANT, Boss.MAELSTROM, Boss.COSMIC_DEVOURER -> 1.3f
        Boss.LEVIATHAN -> 1.6f
        Boss.GRIFFIN -> 1.5f
        Boss.THE_VOID -> 1.45f
        Boss.FOREST_SPIRIT, Boss.SKY_KING, Boss.RUNE_GOLEM, Boss.NEWBORN_STAR -> 1.2f
        else -> null
    }

    // ------------------------------------------------------------------
    // Shared figure: a robed body with a hood or a bare head (no pointed hat).
    // ------------------------------------------------------------------

    private fun robed(c: Canvas, cx: Float, y: Float, s: Float, robe: Int, glow: Int, time: Float, casting: Float, hood: Boolean, eyes: Boolean = true) {
        glow(c, cx, y, 110f * s, glow, 0.16f + 0.08f * sin(time * 3f) + casting * 0.2f)
        path.rewind()
        path.moveTo(cx - 20f * s, y - 18f * s)
        path.lineTo(cx + 20f * s, y - 18f * s)
        path.quadTo(cx + 36f * s, y + 30f * s, cx + 46f * s, y + 74f * s)
        path.quadTo(cx, y + 84f * s, cx - 46f * s, y + 74f * s)
        path.quadTo(cx - 36f * s, y + 30f * s, cx - 20f * s, y - 18f * s)
        path.close()
        paint.shader = LinearGradient(cx, y - 20f * s, cx, y + 80f * s, lighten(robe, 0.25f), darken(robe, 0.55f), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        paint.color = darken(robe, 0.6f)
        c.drawRect(cx - 27f * s, y + 16f * s, cx + 27f * s, y + 23f * s, paint)
        if (hood) {
            path.rewind()
            path.moveTo(cx - 26f * s, y - 10f * s)
            path.quadTo(cx - 30f * s, y - 50f * s, cx, y - 56f * s)
            path.quadTo(cx + 30f * s, y - 50f * s, cx + 26f * s, y - 10f * s)
            path.close()
            paint.color = darken(robe, 0.2f)
            c.drawPath(path, paint)
        }
        paint.color = 0xFF0A0610.toInt()
        c.drawCircle(cx, y - 26f * s, 15f * s, paint)
        if (eyes) {
            glow(c, cx - 5.5f * s, y - 26f * s, 9f * s, glow, 0.9f)
            glow(c, cx + 5.5f * s, y - 26f * s, 9f * s, glow, 0.9f)
        }
    }

    private fun staff(c: Canvas, x: Float, y0: Float, y1: Float, s: Float, wood: Int) {
        stroke.strokeWidth = 5f * s
        stroke.color = wood
        c.drawLine(x - 3f * s, y0, x, y1, stroke)
    }

    private fun leaf(c: Canvas, x: Float, y: Float, r: Float, rot: Float, color: Int) {
        c.save()
        c.rotate(rot, x, y)
        path.rewind()
        path.moveTo(x, y - r)
        path.quadTo(x + r * 0.7f, y, x, y + r)
        path.quadTo(x - r * 0.7f, y, x, y - r)
        paint.color = color
        c.drawPath(path, paint)
        c.restore()
    }

    // ------------------------------------------------------------------
    // Chapter 6: the Forest of Souls
    // ------------------------------------------------------------------

    /** 31. A woman of living wood with a crown of leaves and flowers. */
    private fun dryad(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.DRYAD
        val y = cy + bob(time, s)
        glow(c, cx, y, 140f * s, b.glow, 0.18f + casting * 0.2f)
        // Bark gown that roots into the ground.
        path.rewind()
        path.moveTo(cx - 16f * s, y - 16f * s)
        path.lineTo(cx + 16f * s, y - 16f * s)
        path.quadTo(cx + 30f * s, y + 40f * s, cx + 54f * s, y + 80f * s)
        path.lineTo(cx + 20f * s, y + 74f * s); path.lineTo(cx, y + 84f * s); path.lineTo(cx - 20f * s, y + 74f * s)
        path.lineTo(cx - 54f * s, y + 80f * s)
        path.quadTo(cx - 30f * s, y + 40f * s, cx - 16f * s, y - 16f * s)
        path.close()
        paint.shader = LinearGradient(cx, y - 16f * s, cx, y + 84f * s, 0xFF6A8A3A.toInt(), 0xFF2A1A0E.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        stroke.strokeWidth = 2f * s
        stroke.color = 0xFF3A2A16.toInt()
        for (i in -2..2) c.drawLine(cx + i * 8f * s, y, cx + i * 14f * s, y + 70f * s, stroke)
        // Branch arms.
        stroke.strokeWidth = 5f * s
        stroke.color = 0xFF5A4024.toInt()
        val wave = sin(time * 1.6f) * 6f * s
        c.drawLine(cx - 14f * s, y - 6f * s, cx - 56f * s, y - 30f * s + wave, stroke)
        c.drawLine(cx + 14f * s, y - 6f * s, cx + 56f * s, y - 30f * s - wave, stroke)
        leaf(c, cx - 60f * s, y - 36f * s + wave, 9f * s, -30f, 0xFF7ACC4A.toInt())
        leaf(c, cx + 60f * s, y - 36f * s - wave, 9f * s, 30f, 0xFF7ACC4A.toInt())
        // Face.
        paint.color = 0xFF8AA858.toInt()
        c.drawCircle(cx, y - 28f * s, 15f * s, paint)
        glow(c, cx - 5f * s, y - 29f * s, 7f * s, b.glow, 0.95f)
        glow(c, cx + 5f * s, y - 29f * s, 7f * s, b.glow, 0.95f)
        // Crown of leaves and flowers.
        for (i in 0 until 9) {
            val a = -2.6f + i * 0.65f
            leaf(c, cx + cos(a) * 24f * s, y - 34f * s + sin(a) * 24f * s, 11f * s, a * 57.3f + 90f, if (i % 2 == 0) 0xFF4FB848.toInt() else 0xFF8ADA5A.toInt())
        }
        for (i in 0 until 3) {
            val a = -2.2f + i * 0.9f + sin(time + i) * 0.05f
            paint.color = 0xFFFF9AD0.toInt()
            c.drawCircle(cx + cos(a) * 26f * s, y - 34f * s + sin(a) * 26f * s, 4.5f * s, paint)
        }
    }

    /** 32. A hooded hunter with a spirit lantern and a long bow. */
    private fun ghostHunter(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.GHOST_HUNTER
        val y = cy + bob(time, s)
        robed(c, cx, y, s, b.robe, b.glow, time, casting, hood = true)
        // A cloak edge and a quiver.
        paint.color = 0xFF4A3A24.toInt()
        rect.set(cx - 44f * s, y - 20f * s, cx - 30f * s, y + 30f * s)
        c.drawRoundRect(rect, 4f * s, 4f * s, paint)
        stroke.strokeWidth = 2f * s
        stroke.color = 0xFFD8D0B0.toInt()
        for (i in 0 until 3) c.drawLine(cx - 40f * s + i * 4f * s, y - 20f * s, cx - 42f * s + i * 4f * s, y - 32f * s, stroke)
        // The bow.
        stroke.strokeWidth = 4f * s
        stroke.color = 0xFF6A4A2A.toInt()
        rect.set(cx + 34f * s, y - 70f * s, cx + 74f * s, y + 50f * s)
        c.drawArc(rect, -90f, 180f, false, stroke)
        stroke.strokeWidth = 1.2f * s
        stroke.color = 0xFFE0E0E0.toInt()
        val pull = casting * 14f * s
        c.drawLine(cx + 54f * s, y - 70f * s, cx + 54f * s - pull, y - 10f * s, stroke)
        c.drawLine(cx + 54f * s - pull, y - 10f * s, cx + 54f * s, y + 50f * s, stroke)
        // Spirit lantern.
        val lx = cx - 56f * s
        val ly = y + 34f * s + sin(time * 2f) * 3f * s
        paint.color = 0xFF2A2A24.toInt()
        rect.set(lx - 8f * s, ly - 10f * s, lx + 8f * s, ly + 10f * s)
        c.drawRect(rect, paint)
        glow(c, lx, ly, 26f * s, b.glow, 0.9f)
    }

    /** 33. A huge spider with a crown and many glowing eyes. */
    private fun spiderQueen(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.SPIDER_QUEEN
        val y = cy + 20f * s + bob(time, s) * 0.5f
        glow(c, cx, y, 160f * s, b.glow, 0.15f + casting * 0.2f)
        // Legs.
        stroke.strokeWidth = 5f * s
        stroke.color = 0xFF1A1020.toInt()
        for (side in listOf(-1f, 1f)) for (i in 0 until 4) {
            val k = sin(time * 4f + i * 1.3f + side) * 6f * s
            val kx = cx + side * (40f + i * 12f) * s
            val ky = y - 30f * s + i * 10f * s + k
            val fx = cx + side * (70f + i * 16f) * s
            val fy = y + 40f * s + i * 8f * s
            c.drawLine(cx + side * 16f * s, y - 4f * s + i * 6f * s, kx, ky, stroke)
            c.drawLine(kx, ky, fx, fy, stroke)
        }
        // Abdomen with a marking.
        paint.shader = RadialGradient(cx, y + 30f * s, 52f * s, 0xFF4A2A5A.toInt(), 0xFF120A18.toInt(), Shader.TileMode.CLAMP)
        rect.set(cx - 44f * s, y - 4f * s, cx + 44f * s, y + 70f * s)
        c.drawOval(rect, paint)
        paint.shader = null
        paint.color = 0xFFA070E0.toInt()
        path.rewind()
        path.moveTo(cx, y + 14f * s); path.lineTo(cx + 10f * s, y + 32f * s); path.lineTo(cx, y + 50f * s); path.lineTo(cx - 10f * s, y + 32f * s); path.close()
        c.drawPath(path, paint)
        // Head.
        paint.color = 0xFF1E1226.toInt()
        c.drawCircle(cx, y - 18f * s, 24f * s, paint)
        for (i in 0 until 8) {
            val ex = cx + (i % 4 - 1.5f) * 9f * s
            val ey = y - 24f * s + (i / 4) * 9f * s
            glow(c, ex, ey, (if (i / 4 == 0) 7f else 5f) * s, b.glow, 0.95f)
        }
        // Fangs.
        paint.color = 0xFFE8E0F0.toInt()
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 6f * s, y - 2f * s); path.lineTo(cx + side * 10f * s, y + 12f * s); path.lineTo(cx + side * 2f * s, y); path.close()
            c.drawPath(path, paint)
        }
        crown(c, cx, y - 42f * s, s * 0.8f, 0xFFB880FF.toInt())
    }

    /** 34. A shaman with a feathered headdress and a bone staff. */
    private fun shaman(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.SHAMAN
        val y = cy + bob(time, s)
        robed(c, cx, y, s, b.robe, b.glow, time, casting, hood = false)
        // Feathers.
        for (i in 0 until 7) {
            val a = -2.6f + i * 0.35f + sin(time * 2f + i) * 0.04f
            val fx = cx + cos(a) * 30f * s
            val fy = y - 34f * s + sin(a) * 30f * s
            leaf(c, fx, fy, 13f * s, a * 57.3f + 90f, if (i % 2 == 0) 0xFFE0A050.toInt() else 0xFFC0402A.toInt())
        }
        paint.color = 0xFF8A4A1A.toInt()
        c.drawRect(cx - 18f * s, y - 40f * s, cx + 18f * s, y - 34f * s, paint)
        // Necklace of teeth.
        paint.color = 0xFFF0E6D0.toInt()
        for (i in -3..3) {
            path.rewind()
            val tx = cx + i * 6f * s
            path.moveTo(tx - 2f * s, y - 10f * s); path.lineTo(tx + 2f * s, y - 10f * s); path.lineTo(tx, y - 2f * s); path.close()
            c.drawPath(path, paint)
        }
        // Bone staff with a skull.
        staff(c, cx + 54f * s, y + 80f * s, y - 54f * s, s, 0xFFE0D6C0.toInt())
        paint.color = 0xFFF0E6D0.toInt()
        c.drawCircle(cx + 54f * s, y - 62f * s, 9f * s, paint)
        glow(c, cx + 51f * s, y - 63f * s, 5f * s, b.glow, 0.9f)
        glow(c, cx + 57f * s, y - 63f * s, 5f * s, b.glow, 0.9f)
        glow(c, cx + 54f * s, y - 62f * s, 30f * s, b.glow, 0.25f + casting * 0.4f)
    }

    /** 35. A giant ancient tree with a face in its bark. */
    private fun treant(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.ANCIENT_TREANT
        val sway = sin(time * 0.9f) * 4f * s
        glow(c, cx, cy, 170f * s, b.glow, 0.12f + casting * 0.2f)
        // Roots.
        stroke.strokeWidth = 8f * s
        stroke.color = 0xFF3A2814.toInt()
        for (i in -2..2) c.drawLine(cx + i * 10f * s, cy + 60f * s, cx + i * 34f * s, cy + 92f * s, stroke)
        // Trunk.
        path.rewind()
        path.moveTo(cx - 34f * s, cy + 80f * s)
        path.quadTo(cx - 26f * s, cy, cx - 30f * s + sway, cy - 60f * s)
        path.lineTo(cx + 30f * s + sway, cy - 60f * s)
        path.quadTo(cx + 26f * s, cy, cx + 34f * s, cy + 80f * s)
        path.close()
        paint.shader = LinearGradient(cx - 34f * s, cy, cx + 34f * s, cy, 0xFF3A2814.toInt(), 0xFF6A4A2A.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        stroke.strokeWidth = 2f * s
        stroke.color = 0xFF2A1A0A.toInt()
        for (i in -2..2) c.drawLine(cx + i * 10f * s, cy - 50f * s, cx + i * 11f * s, cy + 70f * s, stroke)
        // Branch arms.
        stroke.strokeWidth = 9f * s
        stroke.color = 0xFF4A3218.toInt()
        c.drawLine(cx - 26f * s, cy - 20f * s, cx - 80f * s, cy - 56f * s + sway, stroke)
        c.drawLine(cx + 26f * s, cy - 20f * s, cx + 80f * s, cy - 56f * s - sway, stroke)
        // Canopy.
        val greens = intArrayOf(0xFF2E6A2A.toInt(), 0xFF3E8A34.toInt(), 0xFF56A040.toInt())
        for (i in 0 until 9) {
            val a = 3.14f + i * 0.39f
            val r = (34f + (i % 3) * 6f) * s
            paint.color = greens[i % 3]
            c.drawCircle(cx + sway + cos(a) * 60f * s, cy - 70f * s + sin(a) * 40f * s, r, paint)
        }
        paint.color = greens[1]
        c.drawCircle(cx + sway, cy - 96f * s, 40f * s, paint)
        // Face in the bark.
        paint.color = 0xFF1A0E06.toInt()
        rect.set(cx - 18f * s, cy - 30f * s, cx - 4f * s, cy - 20f * s); c.drawOval(rect, paint)
        rect.set(cx + 4f * s, cy - 30f * s, cx + 18f * s, cy - 20f * s); c.drawOval(rect, paint)
        glow(c, cx - 11f * s, cy - 25f * s, 8f * s, b.glow, 0.95f)
        glow(c, cx + 11f * s, cy - 25f * s, 8f * s, b.glow, 0.95f)
        rect.set(cx - 14f * s, cy - 6f * s, cx + 14f * s, cy + 8f * s)
        c.drawOval(rect, paint)
    }

    /** 36. A spirit of the forest: a glowing stag-headed figure of light and mist. */
    private fun forestSpirit(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.FOREST_SPIRIT
        val y = cy + sin(time * 1.5f) * 6f * s
        glow(c, cx, y, 170f * s, b.glow, 0.25f + casting * 0.2f)
        // Misty body.
        for (i in 0 until 6) {
            val a = time * 0.7f + i
            glow(c, cx + sin(a) * 20f * s, y + 20f * s + i * 10f * s, (50f - i * 5f) * s, if (i % 2 == 0) b.glow else 0xFF5CE08A.toInt(), 0.45f)
        }
        // Head.
        paint.color = 0xFFD8FFF0.toInt()
        rect.set(cx - 14f * s, y - 46f * s, cx + 14f * s, y - 8f * s)
        c.drawOval(rect, paint)
        glow(c, cx - 5f * s, y - 30f * s, 6f * s, 0xFF0E5A3A.toInt(), 1f)
        glow(c, cx + 5f * s, y - 30f * s, 6f * s, 0xFF0E5A3A.toInt(), 1f)
        // Antlers.
        stroke.strokeWidth = 3.5f * s
        stroke.color = 0xFFE8FFF4.toInt()
        for (side in listOf(-1f, 1f)) {
            val bx = cx + side * 8f * s
            val by = y - 44f * s
            c.drawLine(bx, by, bx + side * 30f * s, by - 40f * s, stroke)
            c.drawLine(bx + side * 12f * s, by - 16f * s, bx + side * 32f * s, by - 18f * s, stroke)
            c.drawLine(bx + side * 22f * s, by - 30f * s, bx + side * 18f * s, by - 52f * s, stroke)
            c.drawLine(bx + side * 30f * s, by - 40f * s, bx + side * 44f * s, by - 48f * s, stroke)
        }
        glow(c, cx, y - 70f * s, 60f * s, b.glow, 0.3f)
        // Fireflies.
        for (i in 0 until 6) {
            val a = time * 1.2f + i * 1.05f
            glow(c, cx + cos(a) * 70f * s, y + sin(a * 1.3f) * 50f * s, 6f * s, 0xFFFFF0A0.toInt(), 0.9f)
        }
    }

    // ------------------------------------------------------------------
    // Chapter 7: the Depths of the Sea
    // ------------------------------------------------------------------

    /** 37. A siren on a wave: long hair, a shell crown and a scaled tail. */
    private fun siren(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.SIREN
        val y = cy + sin(time * 1.8f) * 5f * s
        glow(c, cx, y, 140f * s, b.glow, 0.2f + casting * 0.25f)
        // Tail.
        val sw = sin(time * 2.4f) * 10f * s
        path.rewind()
        path.moveTo(cx - 22f * s, y + 6f * s)
        path.quadTo(cx - 30f * s, y + 50f * s, cx + sw, y + 80f * s)
        path.quadTo(cx + 30f * s, y + 50f * s, cx + 22f * s, y + 6f * s)
        path.close()
        paint.shader = LinearGradient(cx, y, cx, y + 80f * s, 0xFF3AC0B0.toInt(), 0xFF0E4A6A.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Fin.
        paint.color = 0xFF5AD8E8.toInt()
        path.rewind()
        path.moveTo(cx + sw, y + 76f * s); path.lineTo(cx + sw - 26f * s, y + 92f * s); path.lineTo(cx + sw, y + 86f * s); path.lineTo(cx + sw + 26f * s, y + 92f * s); path.close()
        c.drawPath(path, paint)
        // Hair behind.
        paint.color = 0xFF1E5A8A.toInt()
        path.rewind()
        path.moveTo(cx - 18f * s, y - 40f * s)
        path.quadTo(cx - 44f * s + sin(time * 1.7f) * 6f * s, y, cx - 30f * s, y + 30f * s)
        path.lineTo(cx + 30f * s, y + 30f * s)
        path.quadTo(cx + 44f * s + sin(time * 1.5f) * 6f * s, y, cx + 18f * s, y - 40f * s)
        path.close()
        c.drawPath(path, paint)
        // Body and face.
        paint.color = 0xFFB8E0E8.toInt()
        rect.set(cx - 16f * s, y - 16f * s, cx + 16f * s, y + 14f * s)
        c.drawOval(rect, paint)
        c.drawCircle(cx, y - 30f * s, 14f * s, paint)
        glow(c, cx - 5f * s, y - 31f * s, 6f * s, b.glow, 0.95f)
        glow(c, cx + 5f * s, y - 31f * s, 6f * s, b.glow, 0.95f)
        // Singing mouth.
        paint.color = 0xFF2A4A5A.toInt()
        c.drawCircle(cx, y - 22f * s, (2f + casting * 3f) * s, paint)
        // Shell crown.
        for (i in -2..2) {
            paint.color = if (i % 2 == 0) 0xFFFFD0E0.toInt() else 0xFFFFE8F0.toInt()
            rect.set(cx + i * 7f * s - 4f * s, y - 50f * s - (2 - kotlin.math.abs(i)) * 3f * s, cx + i * 7f * s + 4f * s, y - 40f * s)
            c.drawOval(rect, paint)
        }
    }

    /** 38. A ghostly pirate captain with a tricorne hat, a hook and a cutlass. */
    private fun ghostPirate(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.GHOST_PIRATE
        val y = cy + bob(time, s)
        glow(c, cx, y, 140f * s, b.glow, 0.22f)
        robed(c, cx, y, s, b.robe, b.glow, time, casting, hood = false)
        // Coat lapels with gold buttons.
        paint.color = 0xFFE0B040.toInt()
        for (i in 0 until 3) c.drawCircle(cx, y - 6f * s + i * 12f * s, 2.5f * s, paint)
        // Beard.
        paint.color = 0xFF8AB8A8.toInt()
        path.rewind()
        path.moveTo(cx - 12f * s, y - 20f * s); path.quadTo(cx, y + 4f * s, cx + 12f * s, y - 20f * s); path.close()
        c.drawPath(path, paint)
        // Tricorne.
        paint.color = 0xFF14201E.toInt()
        path.rewind()
        path.moveTo(cx - 40f * s, y - 38f * s)
        path.quadTo(cx, y - 70f * s, cx + 40f * s, y - 38f * s)
        path.quadTo(cx, y - 48f * s, cx - 40f * s, y - 38f * s)
        c.drawPath(path, paint)
        paint.color = 0xFFF0E6D0.toInt()
        c.drawCircle(cx, y - 52f * s, 4f * s, paint)
        // Hook and cutlass.
        stroke.strokeWidth = 3f * s
        stroke.color = 0xFFC0C8C8.toInt()
        rect.set(cx - 58f * s, y + 2f * s, cx - 44f * s, y + 16f * s)
        c.drawArc(rect, 0f, 270f, false, stroke)
        c.save()
        c.rotate(-20f + casting * 30f, cx + 44f * s, y + 10f * s)
        paint.color = 0xFFD8E0E0.toInt()
        path.rewind()
        path.moveTo(cx + 44f * s, y + 10f * s); path.quadTo(cx + 80f * s, y - 20f * s, cx + 76f * s, y - 56f * s)
        path.quadTo(cx + 66f * s, y - 20f * s, cx + 40f * s, y + 4f * s); path.close()
        c.drawPath(path, paint)
        c.restore()
        // Ghostly wisps at the bottom.
        for (i in 0 until 4) glow(c, cx + (i - 1.5f) * 24f * s, y + 80f * s + sin(time * 3f + i) * 6f * s, 26f * s, b.glow, 0.35f)
    }

    /** 39. A glowing jellyfish with crackling tentacles. */
    private fun jellyfish(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.ELECTRIC_JELLYFISH
        val pulse = 1f + 0.06f * sin(time * 3f)
        val y = cy - 20f * s + sin(time * 1.2f) * 8f * s
        glow(c, cx, y, 160f * s, b.glow, 0.25f + casting * 0.3f)
        // Tentacles.
        for (i in 0 until 7) {
            val x0 = cx + (i - 3f) * 12f * s
            path.rewind()
            path.moveTo(x0, y + 20f * s)
            for (k in 1..6) path.lineTo(x0 + sin(time * 3f + i + k * 0.8f) * 8f * s, y + 20f * s + k * 16f * s)
            addStroke.strokeWidth = 3f * s
            addStroke.color = ParticleSystem.withAlpha(if (i % 2 == 0) b.glow else 0xFFFFB0FF.toInt(), 0.8f)
            c.drawPath(path, addStroke)
        }
        // Bell.
        rect.set(cx - 56f * s * pulse, y - 50f * s * pulse, cx + 56f * s * pulse, y + 40f * s)
        paint.shader = RadialGradient(cx, y - 10f * s, 60f * s, 0xDDE8B0FF.toInt(), 0x884A1A8A.toInt(), Shader.TileMode.CLAMP)
        c.drawArc(rect, 180f, 180f, true, paint)
        paint.shader = null
        addStroke.strokeWidth = 2f * s
        addStroke.color = ParticleSystem.withAlpha(0xFFFFE0FF.toInt(), 0.7f)
        for (i in 0 until 5) c.drawArc(rect.apply { inset(8f * s, 6f * s) }, 190f + i * 2f, 160f, false, addStroke)
        glow(c, cx - 14f * s, y - 10f * s, 9f * s, 0xFFFFFFFF.toInt(), 0.9f)
        glow(c, cx + 14f * s, y - 10f * s, 9f * s, 0xFFFFFFFF.toInt(), 0.9f)
        // Sparks.
        for (i in 0 until 3) {
            val a = time * 7f + i * 2.1f
            glow(c, cx + cos(a) * 60f * s, y + sin(a) * 30f * s, 8f * s, 0xFFF0D0FF.toInt(), 0.9f)
        }
    }

    /** 40. An armored crab with huge claws and a coral crown. */
    private fun crabKing(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float, pose: BossPose) {
        val b = Boss.CRAB_KING
        val y = cy + 30f * s
        glow(c, cx, y, 160f * s, b.glow, 0.15f + casting * 0.2f)
        // Legs.
        stroke.strokeWidth = 5f * s
        stroke.color = 0xFF8A2A18.toInt()
        for (side in listOf(-1f, 1f)) for (i in 0 until 3) {
            val k = sin(time * 5f + i) * 4f * s
            c.drawLine(cx + side * 30f * s, y + 10f * s + i * 8f * s, cx + side * (64f + i * 8f) * s, y + 46f * s + k, stroke)
        }
        // Claws, opened while attacking.
        val open = (casting + ch(pose)).coerceAtMost(1f)
        for (side in listOf(-1f, 1f)) {
            val ax = cx + side * 70f * s
            val ay = y - 30f * s + sin(time * 2f + side) * 4f * s
            stroke.strokeWidth = 8f * s
            stroke.color = 0xFFA0341E.toInt()
            c.drawLine(cx + side * 36f * s, y - 4f * s, ax, ay, stroke)
            paint.color = 0xFFC0402A.toInt()
            c.save()
            c.rotate(side * (-20f - open * 25f), ax, ay)
            rect.set(ax - 22f * s, ay - 34f * s, ax + 22f * s, ay)
            c.drawOval(rect, paint)
            c.restore()
            c.save()
            c.rotate(side * (20f + open * 25f), ax, ay)
            rect.set(ax - 16f * s, ay - 28f * s, ax + 16f * s, ay)
            c.drawOval(rect, paint)
            c.restore()
        }
        // Shell.
        paint.shader = RadialGradient(cx, y - 10f * s, 60f * s, 0xFFE0603A.toInt(), 0xFF6A1A0E.toInt(), Shader.TileMode.CLAMP)
        rect.set(cx - 50f * s, y - 40f * s, cx + 50f * s, y + 30f * s)
        c.drawOval(rect, paint)
        paint.shader = null
        stroke.strokeWidth = 2f * s
        stroke.color = 0xFF5A1A0E.toInt()
        for (i in -1..1) c.drawLine(cx + i * 16f * s, y - 36f * s, cx + i * 22f * s, y + 24f * s, stroke)
        // Eye stalks.
        for (side in listOf(-1f, 1f)) {
            stroke.strokeWidth = 3f * s
            stroke.color = 0xFF8A2A18.toInt()
            c.drawLine(cx + side * 12f * s, y - 36f * s, cx + side * 16f * s, y - 56f * s, stroke)
            paint.color = 0xFF14080A.toInt()
            c.drawCircle(cx + side * 16f * s, y - 58f * s, 6f * s, paint)
            glow(c, cx + side * 16f * s, y - 58f * s, 7f * s, b.glow, 0.95f)
        }
        crown(c, cx, y - 46f * s, s * 0.9f, 0xFFFF9AC0.toInt())
    }

    /** 41. A living whirlpool with an eye at its center. */
    private fun maelstrom(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.MAELSTROM
        val y = cy + 10f * s
        glow(c, cx, y, 170f * s, b.glow, 0.25f + casting * 0.2f)
        for (ring in 0 until 6) {
            val r = (90f - ring * 13f) * s
            addStroke.strokeWidth = (8f - ring) * s
            addStroke.color = ParticleSystem.withAlpha(if (ring % 2 == 0) 0xFF3AA8FF.toInt() else 0xFF9AE8FF.toInt(), 0.75f)
            rect.set(cx - r, y - r * 0.6f, cx + r, y + r * 0.6f)
            val st = (time * (120f + ring * 40f)) % 360f
            c.drawArc(rect, st, 250f, false, addStroke)
        }
        // Foam.
        for (i in 0 until 8) {
            val a = time * 2f + i * 0.785f
            glow(c, cx + cos(a) * 80f * s, y + sin(a) * 48f * s, 10f * s, 0xFFFFFFFF.toInt(), 0.6f)
        }
        // The eye.
        paint.color = 0xFF04101E.toInt()
        rect.set(cx - 22f * s, y - 12f * s, cx + 22f * s, y + 12f * s)
        c.drawOval(rect, paint)
        glow(c, cx, y, 16f * s, b.glow, 1f)
        paint.color = 0xFF020608.toInt()
        c.drawCircle(cx, y, 4f * s, paint)
    }

    /** 42. A great sea serpent rising from the waves. */
    private fun leviathan(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float, pose: BossPose) {
        val b = Boss.LEVIATHAN
        val y = cy + 10f * s
        glow(c, cx, y, 190f * s, b.glow, 0.15f + casting * 0.2f)
        // Coils out of the water.
        for (i in 0 until 3) {
            val x = cx + (i - 1) * 70f * s + (if (i == 1) 0f else 0f)
            val r = 26f * s
            rect.set(x - r * 1.4f, y + 30f * s - r, x + r * 1.4f, y + 30f * s + r)
            paint.color = if (i == 1) 0xFF1A4A6A.toInt() else 0xFF143A58.toInt()
            if (i != 1) c.drawArc(rect, 180f, 180f, true, paint)
        }
        // Neck.
        val sw = sin(time * 1.3f) * 10f * s
        path.rewind()
        path.moveTo(cx - 24f * s, y + 40f * s)
        path.quadTo(cx - 30f * s + sw, y - 10f * s, cx - 10f * s + sw, y - 50f * s)
        path.lineTo(cx + 18f * s + sw, y - 46f * s)
        path.quadTo(cx + 10f * s + sw, y - 6f * s, cx + 24f * s, y + 40f * s)
        path.close()
        paint.shader = LinearGradient(cx - 24f * s, y, cx + 24f * s, y, 0xFF0E3050.toInt(), 0xFF2A6A8A.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        // Belly scales.
        stroke.strokeWidth = 1.5f * s
        stroke.color = 0xFF8AD8E8.toInt()
        for (i in 0 until 5) c.drawLine(cx - 6f * s + sw * i / 5f, y + 30f * s - i * 16f * s, cx + 10f * s + sw * i / 5f, y + 30f * s - i * 16f * s, stroke)
        // Head.
        val hx = cx + 4f * s + sw
        val hy = y - 64f * s
        paint.color = 0xFF1A4A6A.toInt()
        rect.set(hx - 34f * s, hy - 22f * s, hx + 34f * s, hy + 20f * s)
        c.drawOval(rect, paint)
        // Jaw opens with the charge.
        val jaw = ch(pose).coerceAtLeast(casting) * 12f * s
        paint.color = 0xFF0A1A2A.toInt()
        rect.set(hx - 22f * s, hy + 4f * s, hx + 22f * s, hy + 12f * s + jaw)
        c.drawOval(rect, paint)
        // Fins.
        paint.color = 0xFF3AB8D8.toInt()
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(hx + side * 26f * s, hy - 10f * s); path.lineTo(hx + side * 54f * s, hy - 34f * s); path.lineTo(hx + side * 34f * s, hy + 4f * s); path.close()
            c.drawPath(path, paint)
        }
        glow(c, hx - 14f * s, hy - 6f * s, 9f * s, b.glow, 1f)
        glow(c, hx + 14f * s, hy - 6f * s, 9f * s, b.glow, 1f)
        // Waves at the base.
        addStroke.strokeWidth = 4f * s
        addStroke.color = ParticleSystem.withAlpha(0xFF9AE8FF.toInt(), 0.7f)
        path.rewind()
        path.moveTo(cx - 120f * s, y + 44f * s)
        for (i in 0..8) path.quadTo(cx - 120f * s + (i + 0.5f) * 30f * s, y + 36f * s + sin(time * 3f + i) * 4f * s, cx - 120f * s + (i + 1) * 30f * s, y + 44f * s)
        c.drawPath(path, addStroke)
    }

    // ------------------------------------------------------------------
    // Chapter 8: the Sky City
    // ------------------------------------------------------------------

    /** 43. An inventor with goggles, a gear backpack and a giant wrench. */
    private fun engineer(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.ARCANE_ENGINEER
        val y = cy + bob(time, s)
        // Backpack gears.
        gear(c, cx - 40f * s, y - 30f * s, 18f * s, time * 60f, 0xFFB89A50.toInt())
        gear(c, cx + 36f * s, y - 40f * s, 13f * s, -time * 90f, 0xFF9A7A40.toInt())
        robed(c, cx, y, s, b.robe, b.glow, time, casting, hood = false, eyes = false)
        // Goggles.
        paint.color = 0xFF6A4A2A.toInt()
        c.drawRect(cx - 16f * s, y - 31f * s, cx + 16f * s, y - 25f * s, paint)
        for (side in listOf(-1f, 1f)) {
            paint.color = 0xFF3A2A18.toInt()
            c.drawCircle(cx + side * 7f * s, y - 28f * s, 7f * s, paint)
            glow(c, cx + side * 7f * s, y - 28f * s, 9f * s, b.glow, 0.95f)
        }
        // Wild hair.
        paint.color = 0xFFE0E0E0.toInt()
        for (i in -2..2) c.drawCircle(cx + i * 7f * s, y - 42f * s - kotlin.math.abs(i) * -2f * s, 6f * s, paint)
        // Wrench.
        c.save()
        c.rotate(-15f + casting * 25f, cx + 48f * s, y + 20f * s)
        stroke.strokeWidth = 6f * s
        stroke.color = 0xFF9AA0A8.toInt()
        c.drawLine(cx + 48f * s, y + 20f * s, cx + 56f * s, y - 40f * s, stroke)
        rect.set(cx + 46f * s, y - 58f * s, cx + 66f * s, y - 38f * s)
        stroke.strokeWidth = 5f * s
        c.drawArc(rect, 120f, 300f, false, stroke)
        c.restore()
    }

    /** 44. A blocky stone golem carved with runes (the runes are drawn by the mechanic). */
    private fun runeGolem(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.RUNE_GOLEM
        val y = cy + sin(time * 1.2f) * 2f * s
        glow(c, cx, y, 160f * s, b.glow, 0.15f + casting * 0.3f)
        val stone = 0xFF5A5A6A.toInt()
        val dark = 0xFF3A3A48.toInt()
        // Legs.
        paint.color = dark
        rect.set(cx - 34f * s, y + 36f * s, cx - 10f * s, y + 86f * s); c.drawRoundRect(rect, 6f * s, 6f * s, paint)
        rect.set(cx + 10f * s, y + 36f * s, cx + 34f * s, y + 86f * s); c.drawRoundRect(rect, 6f * s, 6f * s, paint)
        // Torso.
        paint.shader = LinearGradient(cx, y - 40f * s, cx, y + 44f * s, lighten(stone, 0.2f), dark, Shader.TileMode.CLAMP)
        rect.set(cx - 54f * s, y - 40f * s, cx + 54f * s, y + 44f * s)
        c.drawRoundRect(rect, 12f * s, 12f * s, paint)
        paint.shader = null
        // Arms.
        val swing = sin(time * 1.5f) * 4f * s
        paint.color = stone
        rect.set(cx - 82f * s, y - 34f * s + swing, cx - 56f * s, y + 40f * s + swing); c.drawRoundRect(rect, 10f * s, 10f * s, paint)
        rect.set(cx + 56f * s, y - 34f * s - swing, cx + 82f * s, y + 40f * s - swing); c.drawRoundRect(rect, 10f * s, 10f * s, paint)
        // Head.
        rect.set(cx - 22f * s, y - 72f * s, cx + 22f * s, y - 40f * s)
        c.drawRoundRect(rect, 6f * s, 6f * s, paint)
        paint.color = 0xFF12121A.toInt()
        c.drawRect(cx - 16f * s, y - 60f * s, cx + 16f * s, y - 52f * s, paint)
        glow(c, cx - 8f * s, y - 56f * s, 8f * s, b.glow, 1f)
        glow(c, cx + 8f * s, y - 56f * s, 8f * s, b.glow, 1f)
        // Cracks with rune light.
        addStroke.strokeWidth = 2f * s
        addStroke.color = ParticleSystem.withAlpha(b.glow, 0.5f + 0.3f * sin(time * 2f))
        c.drawLine(cx - 40f * s, y - 30f * s, cx - 28f * s, y - 12f * s, addStroke)
        c.drawLine(cx + 44f * s, y + 20f * s, cx + 30f * s, y + 34f * s, addStroke)
    }

    /** 45. A griffin: an eagle's head and wings on a lion's body. */
    private fun griffin(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.GRIFFIN
        val flap = sin(time * 3.2f)
        val y = cy + flap * 6f * s
        glow(c, cx, y, 170f * s, b.glow, 0.15f + casting * 0.2f)
        // Wings.
        for (side in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(cx + side * 20f * s, y - 10f * s)
            path.quadTo(cx + side * 80f * s, y - 70f * s - flap * 20f * s, cx + side * 130f * s, y - 50f * s - flap * 30f * s)
            path.quadTo(cx + side * 100f * s, y - 10f * s, cx + side * 110f * s, y + 10f * s - flap * 10f * s)
            path.quadTo(cx + side * 60f * s, y + 6f * s, cx + side * 20f * s, y + 20f * s)
            path.close()
            paint.shader = LinearGradient(cx, y - 60f * s, cx + side * 120f * s, y, 0xFFF0D8A0.toInt(), 0xFF8A6030.toInt(), Shader.TileMode.CLAMP)
            c.drawPath(path, paint)
            paint.shader = null
            stroke.strokeWidth = 2f * s
            stroke.color = 0xFF6A4A20.toInt()
            for (i in 1..3) c.drawLine(cx + side * (30f + i * 20f) * s, y - (10f + i * 10f) * s - flap * i * 4f * s, cx + side * (40f + i * 22f) * s, y + 6f * s, stroke)
        }
        // Lion body.
        paint.color = 0xFFC8963A.toInt()
        rect.set(cx - 40f * s, y + 4f * s, cx + 40f * s, y + 60f * s)
        c.drawOval(rect, paint)
        stroke.strokeWidth = 7f * s
        stroke.color = 0xFFB07A28.toInt()
        c.drawLine(cx - 26f * s, y + 50f * s, cx - 30f * s, y + 84f * s, stroke)
        c.drawLine(cx + 26f * s, y + 50f * s, cx + 30f * s, y + 84f * s, stroke)
        // Eagle head.
        paint.color = 0xFFF6F0E0.toInt()
        c.drawCircle(cx, y - 18f * s, 22f * s, paint)
        paint.color = 0xFFE0A020.toInt()
        path.rewind()
        path.moveTo(cx - 8f * s, y - 14f * s); path.lineTo(cx + 8f * s, y - 14f * s); path.quadTo(cx + 4f * s, y + 2f * s, cx, y + 6f * s); path.close()
        c.drawPath(path, paint)
        glow(c, cx - 9f * s, y - 24f * s, 7f * s, b.glow, 1f)
        glow(c, cx + 9f * s, y - 24f * s, 7f * s, b.glow, 1f)
        paint.color = 0xFF1A1208.toInt()
        c.drawCircle(cx - 9f * s, y - 24f * s, 2.5f * s, paint)
        c.drawCircle(cx + 9f * s, y - 24f * s, 2.5f * s, paint)
    }

    /** 46. An alchemist with bubbling flasks on the belt and one in hand. */
    private fun alchemist(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.ALCHEMIST
        val y = cy + bob(time, s)
        robed(c, cx, y, s, b.robe, b.glow, time, casting, hood = true)
        val cols = intArrayOf(0xFFFF4A2A.toInt(), 0xFF6AFF4A.toInt(), 0xFF4A8AFF.toInt())
        for (i in 0 until 3) {
            val fx = cx + (i - 1) * 14f * s
            val fy = y + 28f * s
            paint.color = ParticleSystem.withAlpha(cols[i], 0.9f)
            c.drawCircle(fx, fy, 5.5f * s, paint)
            glow(c, fx, fy, 10f * s, cols[i], 0.6f)
        }
        // A flask raised in the hand.
        val hx = cx + 50f * s
        val hy = y - 16f * s - casting * 14f * s
        paint.color = 0xCCD8F0FF.toInt()
        c.drawCircle(hx, hy, 12f * s, paint)
        paint.color = ParticleSystem.withAlpha(cols[(time * 0.5f).toInt() % 3], 0.9f)
        c.drawCircle(hx, hy + 3f * s, 9f * s, paint)
        paint.color = 0xFFD8E8F0.toInt()
        c.drawRect(hx - 4f * s, hy - 22f * s, hx + 4f * s, hy - 10f * s, paint)
        for (i in 0 until 3) {
            val t = (time * 0.8f + i * 0.33f) % 1f
            glow(c, hx + sin(t * 9f + i) * 4f * s, hy - 24f * s - t * 30f * s, 5f * s, cols[i], 0.8f * (1f - t))
        }
    }

    /** 47. An armored warden with a great key and a halo of locks. */
    private fun gatekeeper(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.GATEKEEPER
        val y = cy + bob(time, s)
        glow(c, cx, y - 40f * s, 120f * s, 0xFFFFE6A0.toInt(), 0.15f)
        robed(c, cx, y, s, b.robe, b.glow, time, casting, hood = false, eyes = false)
        // Helmet.
        paint.color = 0xFF8A8098.toInt()
        rect.set(cx - 18f * s, y - 46f * s, cx + 18f * s, y - 10f * s)
        c.drawRoundRect(rect, 10f * s, 10f * s, paint)
        paint.color = 0xFF12101A.toInt()
        c.drawRect(cx - 12f * s, y - 32f * s, cx + 12f * s, y - 26f * s, paint)
        glow(c, cx, y - 29f * s, 12f * s, b.glow, 0.9f)
        // Shoulder plates.
        paint.color = 0xFF6A6078.toInt()
        c.drawCircle(cx - 24f * s, y - 12f * s, 12f * s, paint)
        c.drawCircle(cx + 24f * s, y - 12f * s, 12f * s, paint)
        // Halo.
        addStroke.strokeWidth = 3f * s
        addStroke.color = ParticleSystem.withAlpha(0xFFFFE6A0.toInt(), 0.8f)
        rect.set(cx - 26f * s, y - 64f * s, cx + 26f * s, y - 54f * s)
        c.drawOval(rect, addStroke)
        // The great key.
        stroke.strokeWidth = 6f * s
        stroke.color = 0xFFE0B040.toInt()
        c.drawLine(cx + 50f * s, y + 70f * s, cx + 54f * s, y - 30f * s, stroke)
        c.drawCircle(cx + 54f * s, y - 44f * s, 12f * s, stroke)
        c.drawLine(cx + 50f * s, y + 56f * s, cx + 64f * s, y + 56f * s, stroke)
        c.drawLine(cx + 51f * s, y + 44f * s, cx + 62f * s, y + 44f * s, stroke)
        glow(c, cx + 54f * s, y - 44f * s, 24f * s, 0xFFFFE6A0.toInt(), 0.3f + casting * 0.5f)
    }

    /** 48. A fallen king on a broken cloud: a crown, a long cape and cracked golden wings. */
    private fun skyKing(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float, pose: BossPose) {
        val b = Boss.SKY_KING
        val y = cy + sin(time * 1.4f) * 5f * s
        glow(c, cx, y, 170f * s, b.glow, 0.18f + casting * 0.2f)
        // Cracked wings.
        for (side in listOf(-1f, 1f)) {
            for (i in 0 until 4) {
                val a = -0.6f - i * 0.25f
                val len = (90f - i * 12f) * s
                stroke.strokeWidth = (10f - i * 1.5f) * s
                stroke.color = if (i == 2) 0xFF8A7A50.toInt() else 0xFFE8D090.toInt()
                c.drawLine(cx + side * 18f * s, y - 20f * s, cx + side * cos(a) * len, y - 20f * s + sin(a) * len * 0.8f, stroke)
            }
        }
        // Cape and body.
        robed(c, cx, y, s, b.robe, b.glow, time, casting, hood = false, eyes = true)
        paint.color = 0xFF8A1A2A.toInt()
        path.rewind()
        path.moveTo(cx - 22f * s, y - 16f * s); path.quadTo(cx - 60f * s, y + 40f * s, cx - 50f * s, y + 84f * s)
        path.lineTo(cx - 36f * s, y + 70f * s); path.quadTo(cx - 30f * s, y + 20f * s, cx - 14f * s, y - 10f * s); path.close()
        c.drawPath(path, paint)
        // Beard and crown.
        paint.color = 0xFFF0F0F0.toInt()
        path.rewind()
        path.moveTo(cx - 12f * s, y - 20f * s); path.quadTo(cx, y + 10f * s, cx + 12f * s, y - 20f * s); path.close()
        c.drawPath(path, paint)
        crown(c, cx, y - 44f * s, s, 0xFFFFD050.toInt())
        // Broken cloud under him.
        for (i in 0 until 5) {
            paint.color = if (i % 2 == 0) 0xFFE8E4F0.toInt() else 0xFFC8C0D8.toInt()
            c.drawCircle(cx + (i - 2) * 22f * s, y + 84f * s + (i % 2) * 4f * s, 18f * s, paint)
        }
    }

    // ------------------------------------------------------------------
    // Chapter 9: Beyond the Stars
    // ------------------------------------------------------------------

    /** 49. A dark sphere with a ring of teeth around a starry maw. */
    private fun devourer(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float, pose: BossPose) {
        val b = Boss.COSMIC_DEVOURER
        val y = cy
        glow(c, cx, y, 190f * s, b.glow, 0.2f + ch(pose) * 0.4f)
        // Nebula tendrils.
        for (i in 0 until 6) {
            val a = time * 0.4f + i * 1.047f
            path.rewind()
            path.moveTo(cx + cos(a) * 60f * s, y + sin(a) * 60f * s)
            path.quadTo(cx + cos(a + 0.4f) * 110f * s, y + sin(a + 0.4f) * 100f * s, cx + cos(a + 0.9f) * 120f * s, y + sin(a + 0.9f) * 90f * s)
            addStroke.strokeWidth = 6f * s
            addStroke.color = ParticleSystem.withAlpha(if (i % 2 == 0) b.glow else 0xFF6A4CFF.toInt(), 0.5f)
            c.drawPath(path, addStroke)
        }
        paint.shader = RadialGradient(cx, y, 70f * s, 0xFF2A1040.toInt(), 0xFF06020C.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, y, 70f * s, paint)
        paint.shader = null
        // The maw opens with the charge.
        val open = 24f + 18f * (ch(pose) + casting).coerceAtMost(1f)
        paint.color = 0xFF000000.toInt()
        c.drawCircle(cx, y + 6f * s, open * s, paint)
        for (i in 0 until 5) glow(c, cx + cos(time + i * 1.3f) * open * 0.5f * s, y + 6f * s + sin(time * 1.3f + i) * open * 0.5f * s, 4f * s, 0xFFFFFFFF.toInt(), 0.8f)
        paint.color = 0xFFF0E8F0.toInt()
        for (i in 0 until 14) {
            val a = i * 0.449f + time * 0.3f
            val tx = cx + cos(a) * (open + 4f) * s
            val ty = y + 6f * s + sin(a) * (open + 4f) * s
            path.rewind()
            path.moveTo(tx + cos(a + 1.571f) * 4f * s, ty + sin(a + 1.571f) * 4f * s)
            path.lineTo(tx - cos(a + 1.571f) * 4f * s, ty - sin(a + 1.571f) * 4f * s)
            path.lineTo(tx - cos(a) * 10f * s, ty - sin(a) * 10f * s)
            path.close()
            c.drawPath(path, paint)
        }
        // Eyes above the maw.
        for (i in -1..1) glow(c, cx + i * 22f * s, y - 44f * s + kotlin.math.abs(i) * 6f * s, 8f * s, b.glow, 1f)
    }

    /** 50. A hooded oracle with a great eye on her brow and orbiting orbs. */
    private fun oracle(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.VOID_ORACLE
        val y = cy + sin(time * 1.6f) * 6f * s
        robed(c, cx, y, s, b.robe, b.glow, time, casting, hood = true, eyes = false)
        // The third eye.
        paint.color = 0xFFE8E8FF.toInt()
        rect.set(cx - 11f * s, y - 33f * s, cx + 11f * s, y - 21f * s)
        c.drawOval(rect, paint)
        glow(c, cx, y - 27f * s, 9f * s, b.glow, 1f)
        paint.color = 0xFF0A0A20.toInt()
        c.drawCircle(cx + sin(time) * 2f * s, y - 27f * s, 3f * s, paint)
        // Orbs.
        for (i in 0 until 4) {
            val a = time * 1.3f + i * 1.571f
            val ox = cx + cos(a) * 66f * s
            val oy = y + 10f * s + sin(a) * 22f * s
            glow(c, ox, oy, 22f * s, b.glow, 0.6f)
            paint.color = 0xFF14143A.toInt()
            c.drawCircle(ox, oy, 7f * s, paint)
        }
        // Veil of stars.
        for (i in 0 until 6) glow(c, cx + (i - 2.5f) * 12f * s, y + 60f * s + sin(time * 2f + i) * 4f * s, 4f * s, 0xFFFFFFFF.toInt(), 0.7f)
    }

    /** 51. A wizard made of shadow: the player's own shape, inverted, with white eyes. */
    private fun doppelganger(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.DARK_DOPPELGANGER
        // A faint flicker between shadow and outline.
        WizardArt.draw(c, cx, cy, s, 0xFF0A0A12.toInt(), 0xFFFFFFFF.toInt(), time, 0f, casting)
        val y = cy + bob(time, s)
        addStroke.strokeWidth = 2f * s
        addStroke.color = ParticleSystem.withAlpha(b.glow, 0.5f + 0.3f * sin(time * 6f))
        path.rewind()
        path.moveTo(cx - 20f * s, y - 18f * s)
        path.quadTo(cx - 36f * s, y + 30f * s, cx - 46f * s, y + 74f * s)
        path.quadTo(cx, y + 84f * s, cx + 46f * s, y + 74f * s)
        path.quadTo(cx + 36f * s, y + 30f * s, cx + 20f * s, y - 18f * s)
        c.drawPath(path, addStroke)
        for (i in 0 until 4) {
            val a = time * 2f + i * 1.571f
            glow(c, cx + cos(a) * 50f * s, y + sin(a) * 60f * s, 18f * s, 0xFF1A1A30.toInt(), 0.8f)
        }
    }

    /** 52. A time mage with an hourglass staff and floating clock gears. */
    private fun chronomancer(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float) {
        val b = Boss.CHRONOMANCER
        WizardArt.draw(c, cx, cy, s, b.robe, b.glow, time, 0f, casting)
        val y = cy + bob(time, s)
        // Floating gears.
        gear(c, cx - 56f * s, y - 50f * s, 12f * s, time * 40f, 0xFFE0B860.toInt())
        gear(c, cx - 70f * s, y - 28f * s, 8f * s, -time * 60f, 0xFFC09840.toInt())
        // Hourglass over the staff.
        val hx = cx + 56f * s
        val hy = y - 70f * s
        paint.color = 0xFF8A6A2A.toInt()
        c.drawRect(hx - 12f * s, hy - 18f * s, hx + 12f * s, hy - 14f * s, paint)
        c.drawRect(hx - 12f * s, hy + 14f * s, hx + 12f * s, hy + 18f * s, paint)
        paint.color = 0xAAE8F0FF.toInt()
        path.rewind()
        path.moveTo(hx - 10f * s, hy - 14f * s); path.lineTo(hx + 10f * s, hy - 14f * s); path.lineTo(hx, hy)
        path.lineTo(hx + 10f * s, hy + 14f * s); path.lineTo(hx - 10f * s, hy + 14f * s); path.lineTo(hx, hy); path.close()
        c.drawPath(path, paint)
        val sand = (time * 0.2f) % 1f
        paint.color = 0xFFFFD27A.toInt()
        c.drawRect(hx - 6f * s * (1f - sand), hy - 10f * s * (1f - sand), hx + 6f * s * (1f - sand), hy - 2f * s, paint)
        c.drawRect(hx - 8f * s * sand, hy + 14f * s - 10f * s * sand, hx + 8f * s * sand, hy + 14f * s, paint)
        glow(c, hx, hy, 30f * s, b.glow, 0.3f + casting * 0.4f)
    }

    /** 53. A newborn star: a blazing sphere with a face and a corona. */
    private fun star(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float, pose: BossPose) {
        val b = Boss.NEWBORN_STAR
        val y = cy - 10f * s
        val k = 0.5f + 0.5f * ch(pose)
        glow(c, cx, y, (180f + 60f * k) * s, b.glow, 0.3f + 0.3f * k)
        // Corona rays.
        for (i in 0 until 16) {
            val a = time * 0.3f + i * 0.3927f
            val len = (70f + 20f * sin(time * 3f + i)) * s
            addStroke.strokeWidth = 4f * s
            addStroke.color = ParticleSystem.withAlpha(if (i % 2 == 0) 0xFFFFE070.toInt() else 0xFFFFA030.toInt(), 0.7f)
            c.drawLine(cx + cos(a) * 50f * s, y + sin(a) * 50f * s, cx + cos(a) * len, y + sin(a) * len, addStroke)
        }
        paint.shader = RadialGradient(cx, y, 55f * s, 0xFFFFFFF0.toInt(), 0xFFFFA020.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(cx, y, 55f * s, paint)
        paint.shader = null
        // A young face.
        paint.color = 0xFF8A4A10.toInt()
        c.drawCircle(cx - 14f * s, y - 6f * s, 5f * s, paint)
        c.drawCircle(cx + 14f * s, y - 6f * s, 5f * s, paint)
        stroke.strokeWidth = 3f * s
        stroke.color = 0xFF8A4A10.toInt()
        rect.set(cx - 12f * s, y + 2f * s, cx + 12f * s, y + 18f * s)
        c.drawArc(rect, 20f, 140f, false, stroke)
    }

    /** 54. The Void: a towering darkness with many eyes, tendrils and a crown of dying stars. */
    private fun theVoid(c: Canvas, cx: Float, cy: Float, s: Float, time: Float, casting: Float, pose: BossPose) {
        val b = Boss.THE_VOID
        val y = cy
        glow(c, cx, y, 210f * s, b.glow, 0.18f + ch(pose) * 0.3f)
        // Tendrils.
        for (i in 0 until 8) {
            val side = if (i % 2 == 0) -1f else 1f
            val k = i / 2
            path.rewind()
            path.moveTo(cx + side * 20f * s, y + 20f * s)
            path.quadTo(cx + side * (60f + k * 20f) * s, y + (40f - k * 30f) * s + sin(time * 2f + i) * 14f * s,
                cx + side * (100f + k * 10f) * s, y + (70f - k * 40f) * s + sin(time * 1.6f + i) * 20f * s)
            stroke.strokeWidth = (10f - k * 2f) * s
            stroke.color = 0xFF0A0614.toInt()
            c.drawPath(path, stroke)
            addStroke.strokeWidth = 1.5f * s
            addStroke.color = ParticleSystem.withAlpha(b.glow, 0.5f)
            c.drawPath(path, addStroke)
        }
        // Body of darkness.
        path.rewind()
        path.moveTo(cx - 50f * s, y + 90f * s)
        path.quadTo(cx - 60f * s, y - 20f * s, cx, y - 80f * s)
        path.quadTo(cx + 60f * s, y - 20f * s, cx + 50f * s, y + 90f * s)
        path.close()
        paint.shader = RadialGradient(cx, y, 90f * s, 0xFF140A28.toInt(), 0xFF020104.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, paint)
        paint.shader = null
        addStroke.strokeWidth = 2f * s
        addStroke.color = ParticleSystem.withAlpha(b.glow, 0.6f)
        c.drawPath(path, addStroke)
        // Many eyes.
        val eyes = floatArrayOf(0f, -30f, -18f, -12f, 18f, -12f, -10f, 14f, 12f, 16f, 0f, 40f)
        for (i in 0 until eyes.size / 2) {
            val blink = if (sin(time * 0.7f + i * 2.3f) > 0.95f) 0.2f else 1f
            val r = (if (i == 0) 11f else 6f) * s
            glow(c, cx + eyes[i * 2] * s, y + eyes[i * 2 + 1] * s, r * 1.6f, b.glow, 0.9f * blink)
            paint.color = 0xFFFFFFFF.toInt()
            rect.set(cx + eyes[i * 2] * s - r, y + eyes[i * 2 + 1] * s - r * 0.5f * blink, cx + eyes[i * 2] * s + r, y + eyes[i * 2 + 1] * s + r * 0.5f * blink)
            c.drawOval(rect, paint)
        }
        // Crown of dying stars.
        for (i in 0 until 7) {
            val a = -2.6f + i * 0.35f
            val sx = cx + cos(a) * 60f * s
            val sy = y - 70f * s + sin(a) * 30f * s
            glow(c, sx, sy, (8f + 4f * sin(time * 3f + i)) * s, if (i % 2 == 0) 0xFFFFFFFF.toInt() else b.glow, 0.9f)
        }
    }

    // ------------------------------------------------------------------
    // Shared bits
    // ------------------------------------------------------------------

    private fun crown(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        path.rewind()
        path.moveTo(x - 18f * s, y + 6f * s)
        path.lineTo(x - 18f * s, y - 8f * s); path.lineTo(x - 9f * s, y); path.lineTo(x, y - 14f * s)
        path.lineTo(x + 9f * s, y); path.lineTo(x + 18f * s, y - 8f * s); path.lineTo(x + 18f * s, y + 6f * s)
        path.close()
        paint.color = color
        c.drawPath(path, paint)
        glow(c, x, y - 4f * s, 8f * s, 0xFFFFFFFF.toInt(), 0.7f)
    }

    private fun gear(c: Canvas, x: Float, y: Float, r: Float, deg: Float, color: Int) {
        c.save()
        c.rotate(deg, x, y)
        paint.color = color
        for (i in 0 until 8) {
            c.save()
            c.rotate(i * 45f, x, y)
            c.drawRect(x - r * 0.22f, y - r * 1.3f, x + r * 0.22f, y - r * 0.8f, paint)
            c.restore()
        }
        c.drawCircle(x, y, r, paint)
        paint.color = darken(color, 0.6f)
        c.drawCircle(x, y, r * 0.4f, paint)
        c.restore()
    }
}
