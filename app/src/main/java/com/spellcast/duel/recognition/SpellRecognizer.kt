package com.spellcast.duel.recognition

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.game.Spell
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * How strict recognition is ("רמת דיוק"). A shape is accepted when its best spell scores at
 * least [floor] and beats the second-best equipped spell by at least [margin].
 */
enum class Precision(val hebrew: String, val floor: Float, val margin: Float) {
    EASY(tr(R.string.aiwizard_easy), 0.68f, 0.03f),
    NORMAL(tr(R.string.combo_regular), 0.73f, 0.04f),
    PRECISE(tr(R.string.spellrecognizer_precise), 0.79f, 0.055f);

    companion object {
        fun byId(i: Int): Precision = entries.getOrElse(i) { EASY }
    }
}

/**
 * Result of recognizing a drawn stroke. [spell] is null when the cast fizzles; [closest] is
 * then the equipped spell it looked most like (for "כמעט!" feedback) and [ambiguous] says it
 * was rejected because two equipped spells matched about equally well.
 */
data class Recognition(
    val spell: Spell?,
    val score: Float,
    val closest: Spell? = spell,
    val second: Spell? = null,
    val secondScore: Float = 0f,
    val ambiguous: Boolean = false,
) {
    /** How close the drawing was to [closest], in percent (for the UI). */
    val percent: Int get() = SpellRecognizer.accuracyPercent(score)
}

/**
 * Spell recognition.
 *
 * 1. The stroke is cleaned ([StrokeCleaner]): pinch jitter, hand tremble and end hooks go.
 * 2. Straight lines are checked first: a vertical line is HEAL (other lines cast nothing).
 * 3. Everything else is matched with [ShapeMatcher] against the templates of the given spells
 *    only (the equipped loadout in battle), built-in variations plus the player's own drawings.
 * 4. The best spell is accepted if it scores well enough and clearly beats the second best.
 */
object SpellRecognizer {
    /** The player's precision setting. */
    @Volatile var precision: Precision = Precision.EASY

    @Volatile private var personal: Map<Spell, List<ShapeTemplate>> = emptyMap()
    @Volatile private var personalKey: Map<Spell, List<List<Pt>>> = emptyMap()

    /** Adds the player's own drawings ("למד את הצורות שלי") to the templates. */
    fun setPersonal(shapes: Map<Spell, List<List<Pt>>>) {
        if (shapes == personalKey) return
        personalKey = shapes
        personal = shapes.mapValues { (s, list) -> list.filter { it.size >= 4 }.map { ShapeTemplate(s.name, it) } }
    }

    fun templatesOf(s: Spell): List<ShapeTemplate> = SpellTemplates.bySpell[s].orEmpty() + personal[s].orEmpty()

    /** What a stroke looks like, before the loadout and precision decide. */
    class Analysis(
        /** The stroke is a straight line. */
        val isLine: Boolean,
        /** The line's spell (HEAL for a vertical line), null for any other line. */
        val line: Spell?,
        val lineScore: Float,
        /** Best template score of each scored spell, by ordinal (-1 = not scored). */
        val scores: FloatArray,
    )

    /** Recognizes [points] among [allowed] spells. [air] = drawn in the air with the camera. */
    fun recognize(
        points: List<Pt>,
        minSize: Float,
        allowed: Collection<Spell> = Spell.entries,
        air: Boolean = false,
        precision: Precision = this.precision,
    ): Recognition {
        val set = allowed.toSet()
        val a = analyze(points, minSize, set, air) ?: return Recognition(null, 0f)
        return decide(a, set, precision)
    }

    /** Cleans the stroke and scores it against [spells]; null when it's too small or short. */
    fun analyze(points: List<Pt>, minSize: Float, spells: Collection<Spell>, air: Boolean): Analysis? {
        if (points.size < 4) return null
        val b = DollarRecognizer.bounds(points)
        if (max(b[2] - b[0], b[3] - b[1]) < minSize) return null
        val clean = StrokeCleaner.clean(points, air)
        if (clean.size < 4) return null
        val scores = FloatArray(Spell.entries.size) { -1f }
        lineOf(clean)?.let { (spell, score) -> return Analysis(true, spell, score, scores) }
        val cand = ShapeMatcher.Candidate(clean)
        for (s in spells) {
            if (s in SpellTemplates.lineSpells) continue
            var best = -1f
            for (t in templatesOf(s)) best = max(best, ShapeMatcher.score(cand, t))
            scores[s.ordinal] = best
        }
        return Analysis(false, null, 0f, scores)
    }

    /** Picks the spell among [allowed] with the margin rule of [precision]. */
    fun decide(a: Analysis, allowed: Set<Spell>, precision: Precision): Recognition {
        if (a.isLine) {
            val s = a.line?.takeIf { it in allowed }
            // A line spell that isn't equipped stays [closest], for "not in your loadout" feedback.
            return if (s != null) Recognition(s, max(a.lineScore, precision.floor), s)
            else Recognition(null, a.lineScore, a.line)
        }
        var best: Spell? = null
        var s1 = -1f
        var second: Spell? = null
        var s2 = 0f
        for (s in allowed) {
            val v = a.scores[s.ordinal]
            if (v < 0f) continue
            if (v > s1) { second = best; s2 = max(s1, 0f); best = s; s1 = v } else if (v > s2) { second = s; s2 = v }
        }
        if (best == null) return Recognition(null, 0f, null)
        val clear = s1 - s2 >= precision.margin
        return if (s1 >= precision.floor && clear) Recognition(best, s1, best, second, s2)
        else Recognition(null, s1, best, second, s2, ambiguous = s1 >= precision.floor && !clear)
    }

    /** Returns (spell, score) if the stroke is a straight line (spell null for other lines), else null. */
    private fun lineOf(points: List<Pt>): Pair<Spell?, Float>? {
        val first = points.first()
        val last = points.last()
        val chord = DollarRecognizer.dist(first, last)
        if (chord <= 0f) return null
        // Path length on a coarse copy, so hand jitter doesn't count as curvature.
        val step = max(1, points.size / 10)
        val coarse = points.filterIndexed { i, _ -> i % step == 0 } + last
        val length = DollarRecognizer.pathLength(coarse)
        if (length <= 0f) return null
        val straightness = chord / length
        val dx = (last.x - first.x) / chord
        val dy = (last.y - first.y) / chord
        var maxDev = 0f
        for (p in points) {
            val dev = abs((p.x - first.x) * dy - (p.y - first.y) * dx)
            if (dev > maxDev) maxDev = dev
        }
        if (!(straightness > 0.88f && maxDev < chord * 0.15f)) return null
        val side = abs(last.x - first.x)
        val vertical = abs(first.y - last.y)
        val score = (straightness * (1f - maxDev / chord)).coerceIn(0f, 1f)
        // Either direction: a vertical line is HEAL; sideways and diagonal lines cast nothing.
        return if (side < vertical * 0.75f) Spell.HEAL to score else null to score
    }

    /** Whether a drawing may be kept as one of the player's own shapes, and why not. */
    data class TeachVerdict(val ok: Boolean, val message: String)

    /**
     * Checks a drawing for "למד את הצורות שלי": it may be in the player's own style, but it must
     * still look like [target] (not like a straight line or more like another of [spells]),
     * so personal shapes can't make two spells collide.
     */
    fun checkTeaching(points: List<Pt>, minSize: Float, target: Spell, spells: Collection<Spell>, air: Boolean): TeachVerdict {
        if (target in SpellTemplates.lineSpells) return TeachVerdict(false, tr(R.string.spellrecognizer_straight_lines_are_always_recognized))
        val a = analyze(points, minSize, spells + target, air) ?: return TeachVerdict(false, tr(R.string.spellrecognizer_the_drawing_is_too_small_draw_bigger))
        if (a.isLine) return TeachVerdict(false, tr(R.string.spellrecognizer_that_s_a_straight_line_draw_x_x, target.hebrewName, target.shapeName))
        val own = a.scores[target.ordinal]
        val rival = spells.filter { it != target && a.scores[it.ordinal] >= 0f }.maxByOrNull { a.scores[it.ordinal] }
        if (rival != null && a.scores[rival.ordinal] > own + 0.02f) return TeachVerdict(false, tr(R.string.spellrecognizer_that_looks_more_like_x_try_again, rival.hebrewName))
        if (own < 0.5f) return TeachVerdict(false, tr(R.string.spellrecognizer_too_far_from_x_try_again, target.shapeName))
        return TeachVerdict(true, "")
    }

    /** Accuracy in percent for UI feedback. */
    fun accuracyPercent(score: Float): Int = (((score - 0.3f) / 0.65f).coerceIn(0f, 1f) * 100).toInt()

    /**
     * What to tell the player after a fizzle, so they can learn: which equipped spell it was
     * closest to and how close ("כמעט! 68% כדור אש"), or that it matched two spells, or that the
     * shape belongs to a spell that isn't equipped. Null when it looked like nothing.
     */
    fun fizzleHint(r: Recognition, equipped: Collection<Spell>): String? {
        val c = r.closest ?: return null
        if (r.spell != null) return null
        return when {
            c !in equipped -> tr(R.string.spellrecognizer_x_isn_t_in_your_loadout, c.hebrewName)
            r.ambiguous && r.second != null -> tr(R.string.spellrecognizer_between_x_and_x_draw_more_clearly, c.hebrewName, r.second.hebrewName)
            r.percent >= 30 -> tr(R.string.spellrecognizer_almost_x_x, r.percent, c.hebrewName)
            else -> null
        }
    }

    /** Pairs of spells in [loadout] whose shapes are easy to mix up (see [SpellTemplates.similar]). */
    fun similarPairs(loadout: List<Spell>): List<Pair<Spell, Spell>> =
        SpellTemplates.similar.filter { (a, b) -> a in loadout && b in loadout }

    /** Smallest size, in px, a shape must have. */
    fun minSizeFor(air: Boolean, density: Float) = density * (if (air) 50f else 40f)

}
