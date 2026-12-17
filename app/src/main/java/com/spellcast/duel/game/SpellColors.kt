package com.spellcast.duel.game


import com.spellcast.duel.R
import com.spellcast.duel.tr
/** Special looks for a spell, unlocked by playing. */
enum class ColorEffect(val id: Int, val hebrewName: String, val emoji: String) {
    NONE(0, tr(R.string.combo_regular), "🎨"),
    RAINBOW(1, tr(R.string.spell_arc), "🌈"),
    SHADOW(2, tr(R.string.spell_shadow), "🌑"),
    GOLDEN(3, tr(R.string.spellcolors_gold), "✨"),
    /** Sold only for gold coins. */
    STARDUST(4, tr(R.string.fx_stardust), "🌟"),
    BLUE_FLAME(5, tr(R.string.fx_blue_flame), "🔥"),
    AURORA(6, tr(R.string.fx_aurora), "🌌"),
    ;

    /** The price in gold coins of an effect sold in the shop, null for one earned by playing. */
    val coinPrice: Int? get() = when (this) {
        STARDUST -> 500
        BLUE_FLAME -> 700
        AURORA -> 900
        else -> null
    }

    /** Its key among the items the player owns ("e4"). */
    val ownedKey: String get() = "e$id"

    /** What unlocks the effect, in Hebrew. */
    val condition: String get() = when (this) {
        NONE -> tr(R.string.spellcolors_open)
        RAINBOW -> tr(R.string.spellcolors_7_days_in_a_row_in_the_daily_challen)
        SHADOW -> tr(R.string.gear_beat_x, Boss.SHADOW_LORD.hebrewName)
        GOLDEN -> tr(R.string.gear_beat_x, Boss.THE_VOID.hebrewName)
        STARDUST, BLUE_FLAME, AURORA -> tr(R.string.gear_buy_with_coins, coinPrice ?: 0)
    }

    companion object {
        fun byId(id: Int) = entries.firstOrNull { it.id == id } ?: NONE
    }
}

/** One spell's chosen look: a color (null = the spell's own) and an effect. */
data class SpellLook(val color: Int? = null, val effect: ColorEffect = ColorEffect.NONE) {
    val isDefault get() = color == null && effect == ColorEffect.NONE
}

/**
 * A wizard's spell colors. [color] and [glow] give the look of a spell right now (rainbow
 * cycles with time). Projectiles, trails, particles, glows and impacts all read their colors
 * through [SpellColors.current] while the scene draws one side's spells.
 */
class SpellPalette(val looks: Map<Spell, SpellLook> = emptyMap()) {
    fun look(s: Spell): SpellLook = looks[s] ?: SpellLook()

    fun color(s: Spell): Int {
        val l = looks[s] ?: return s.baseColor
        return when (l.effect) {
            ColorEffect.RAINBOW -> rainbow(s, 0f)
            ColorEffect.SHADOW -> 0xFF2A1046.toInt()
            ColorEffect.GOLDEN -> 0xFFFFC23A.toInt()
            ColorEffect.STARDUST -> 0xFFBFD8FF.toInt()
            ColorEffect.BLUE_FLAME -> 0xFF3A8CFF.toInt()
            ColorEffect.AURORA -> aurora(s, 0f)
            ColorEffect.NONE -> l.color ?: s.baseColor
        }
    }

    fun glow(s: Spell): Int {
        val l = looks[s] ?: return s.baseGlow
        return when (l.effect) {
            ColorEffect.RAINBOW -> rainbow(s, 40f)
            ColorEffect.SHADOW -> 0xFFB070FF.toInt()
            ColorEffect.GOLDEN -> 0xFFFFF4C8.toInt()
            ColorEffect.STARDUST -> 0xFFFFFFFF.toInt()
            ColorEffect.BLUE_FLAME -> 0xFFBFF0FF.toInt()
            ColorEffect.AURORA -> aurora(s, 0.3f)
            ColorEffect.NONE -> l.color?.let { SpellColors.glowOf(it) } ?: s.baseGlow
        }
    }

    fun effect(s: Spell): ColorEffect = looks[s]?.effect ?: ColorEffect.NONE

    /** Green, teal and violet, slowly shifting like northern lights. */
    private fun aurora(s: Spell, shift: Float): Int {
        val t = ((System.nanoTime() / 1_000_000L % 4000L) / 4000f + s.ordinal * 0.13f + shift) % 1f
        val hue = 150f + 130f * (0.5f + 0.5f * kotlin.math.sin(t * 6.2832f))
        return SpellColors.hsv(hue, 0.7f, 1f)
    }

    private fun rainbow(s: Spell, shift: Float): Int {
        val hue = ((System.nanoTime() / 1_000_000L % 3000L) / 3000f * 360f + s.ordinal * 47f + shift) % 360f
        return SpellColors.hsv(hue, 0.85f, 1f)
    }

    /** "id:RRGGBB:effect,..." for saving and for the network. */
    fun encode(): String = looks.entries.filter { !it.value.isDefault }.joinToString(",") { (s, l) ->
        "${s.id}:${l.color?.let { "%06X".format(it and 0xFFFFFF) } ?: "-"}:${l.effect.id}"
    }

    fun with(s: Spell, look: SpellLook): SpellPalette = SpellPalette(if (look.isDefault) looks - s else looks + (s to look))

    override fun equals(other: Any?) = other is SpellPalette && other.looks == looks
    override fun hashCode() = looks.hashCode()

    companion object {
        val DEFAULT = SpellPalette()

        fun decode(str: String?): SpellPalette {
            if (str.isNullOrBlank()) return DEFAULT
            val out = HashMap<Spell, SpellLook>()
            for (part in str.split(',')) {
                val f = part.split(':')
                if (f.size != 3) continue
                val s = f[0].toIntOrNull()?.let { Spell.byId(it) } ?: continue
                val c = if (f[1] == "-") null else f[1].toIntOrNull(16)?.let { it or 0xFF000000.toInt() }
                val e = ColorEffect.byId(f[2].toIntOrNull() ?: 0)
                val l = SpellLook(c, e)
                if (!l.isDefault) out[s] = l
            }
            return SpellPalette(out)
        }
    }
}

/** The palette being drawn right now (per thread: the render thread and the UI never mix). */
object SpellColors {
    private val active = ThreadLocal<SpellPalette?>()

    var current: SpellPalette?
        get() = active.get()
        set(v) = active.set(v)

    /** Runs [block] with [p] as the palette, then restores the previous one. */
    inline fun <T> using(p: SpellPalette?, block: () -> T): T {
        val prev = current
        current = p
        try {
            return block()
        } finally {
            current = prev
        }
    }

    /** Ready-made colors for the picker. */
    val PRESETS: List<Pair<String, Int>> = listOf(
        tr(R.string.spellcolors_red) to 0xFFFF3B30.toInt(),
        tr(R.string.spellcolors_orange) to 0xFFFF8A1E.toInt(),
        tr(R.string.spellcolors_yellow) to 0xFFFFE040.toInt(),
        tr(R.string.spellcolors_lime) to 0xFF9BFF3A.toInt(),
        tr(R.string.spellcolors_green) to 0xFF2EE070.toInt(),
        tr(R.string.spellcolors_turquoise) to 0xFF22E0C8.toInt(),
        tr(R.string.spellcolors_sky_blue) to 0xFF5CD8FF.toInt(),
        tr(R.string.spellcolors_blue) to 0xFF3A6BFF.toInt(),
        tr(R.string.spellcolors_purple) to 0xFF9A5CFF.toInt(),
        tr(R.string.spellcolors_pink) to 0xFFFF6AD8.toInt(),
        tr(R.string.spellcolors_magenta) to 0xFFFF2E8A.toInt(),
        tr(R.string.spellcolors_white) to 0xFFF4F4FF.toInt(),
    )

    fun glowOf(c: Int): Int = lerp(c, 0xFFFFFFFF.toInt(), 0.45f)

    /** HSV to ARGB (h in degrees). */
    fun hsv(h: Float, s: Float, v: Float): Int {
        val hh = (((h % 360f) + 360f) % 360f) / 60f
        val i = hh.toInt() % 6
        val f = hh - hh.toInt()
        val p = v * (1f - s)
        val q = v * (1f - s * f)
        val t = v * (1f - s * (1f - f))
        val (r, g, b) = when (i) {
            0 -> Triple(v, t, p)
            1 -> Triple(q, v, p)
            2 -> Triple(p, v, t)
            3 -> Triple(p, q, v)
            4 -> Triple(t, p, v)
            else -> Triple(v, p, q)
        }
        return (0xFF shl 24) or ((r * 255f + 0.5f).toInt() shl 16) or ((g * 255f + 0.5f).toInt() shl 8) or (b * 255f + 0.5f).toInt()
    }

    /** The hue (0..360) of an ARGB color. */
    fun hueOf(c: Int): Float {
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val d = max - minOf(r, g, b)
        if (d <= 0f) return 0f
        val h = when (max) {
            r -> ((g - b) / d) % 6f
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
        return if (h < 0f) h + 360f else h
    }

    private fun lerp(a: Int, b: Int, t: Float): Int {
        val ar = (a shr 16) and 0xFF; val ag = (a shr 8) and 0xFF; val ab = a and 0xFF
        val br = (b shr 16) and 0xFF; val bg = (b shr 8) and 0xFF; val bb = b and 0xFF
        return (0xFF shl 24) or ((ar + (br - ar) * t).toInt() shl 16) or ((ag + (bg - ag) * t).toInt() shl 8) or (ab + (bb - ab) * t).toInt()
    }
}
