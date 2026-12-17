package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import com.spellcast.duel.audio.Haptics
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.data.InputMode
import com.spellcast.duel.fx.EffectLayer
import com.spellcast.duel.fx.MagicCircle
import com.spellcast.duel.fx.PK
import com.spellcast.duel.fx.ParticleSystem
import com.spellcast.duel.fx.RuneArt
import com.spellcast.duel.fx.Scene
import com.spellcast.duel.fx.ScreenFx
import com.spellcast.duel.fx.SkyBackground
import com.spellcast.duel.fx.WizardArt
import com.spellcast.duel.input.CastInput
import com.spellcast.duel.input.InputSource
import com.spellcast.duel.input.TwoHandPen
import com.spellcast.duel.recognition.Pt
import com.spellcast.duel.recognition.SpellRecognizer
import com.spellcast.duel.recognition.StrokeCleaner
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Practice: an animated demo traces the selected rune; the player copies it and gets
 * recognition + accuracy feedback. Successful casts detonate on a floating practice crystal.
 */
class TrainingScene(
    context: Context,
    private val casting: CastingSetup,
    private val glowColor: Int,
    private val onResult: (target: Spell, got: Spell?, accuracy: Int) -> Unit,
    /** Dual cast lesson: called with the index of each completed step. */
    private val onLessonStep: (Int) -> Unit = {},
    /** "למד את הצורות שלי": a good drawing of the target to keep as a personal template. */
    private val onTeach: (Spell, List<Pt>) -> Unit = { _, _ -> },
) : Scene {
    private val density = context.resources.displayMetrics.density
    private val fx = EffectLayer()
    private val screen = ScreenFx()
    private val sky = SkyBackground()
    private val input = CastInput { pts, src, slot -> onStroke(pts, src, slot) }
    private val handPen = TwoHandPen(input)
    private val dualCaster = DualCaster()
    private var time = 0f
    private var w = 1
    private var h = 1
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val add = com.spellcast.duel.fx.FxAssets.additive()

    var target: Spell = Spell.FIREBALL
        set(v) { field = v; demoT = 0f }

    /** Teaching mode: drawings of [target] are saved as the player's own shapes instead of cast. */
    var teach = false

    /** Spells the player may practice (the unlocked ones); the target is always added. */
    var practiceSpells: Collection<Spell> = Spell.entries

    private fun recognize(points: List<Pt>, src: InputSource) =
        SpellRecognizer.recognize(points, dp(if (src == InputSource.AIR) 50f else 40f), practiceSpells + target, air = src == InputSource.AIR)

    /** Step-by-step dual casting lesson instead of single-spell practice. */
    var dualLesson = false
        set(v) {
            if (field != v) { lessonStep = 0; demoT = 0f; dualCaster.reset() }
            field = v
        }
    /** Step-by-step combo lesson. */
    var comboLesson = false
        set(v) {
            if (field != v) { lessonStep = 0; demoT = 0f; history.clear() }
            field = v
        }
    var lessonStep = 0
        private set
    /** Recent recognized spells in the combo lesson: (spell, time). */
    private val history = ArrayList<Pair<Spell, Float>>()
    private val air get() = casting.airActive && casting.mode != InputMode.TOUCH
    private var demoT = 0f
    private var crystalFlash = 0f

    private fun dp(v: Float) = v * density
    private val demoX get() = w / 2f
    private val demoY get() = h * 0.3f
    private val demoSize get() = min(w * 0.5f, dp(190f))

    override fun onTouch(event: MotionEvent): Boolean {
        input.touchEnabled = !(casting.mode == InputMode.AIR && casting.airActive)
        return input.onTouch(event)
    }

    private fun onStroke(points: List<Pt>, src: InputSource, slot: Int) {
        if (dualLesson) { lessonStroke(points, src, slot); return }
        if (comboLesson) { comboStroke(points, src); return }
        if (teach) { teachStroke(points, src); return }
        val r = recognize(points, src)
        val acc = SpellRecognizer.accuracyPercent(r.score)
        val last = points.lastOrNull() ?: return
        val got = r.spell
        onResult(target, got, acc)
        when {
            got == null -> {
                fx.particles.smoke(last.x, last.y, 10, dp(22f), 0xFF4A4458.toInt())
                val hint = SpellRecognizer.fizzleHint(r, practiceSpells + target)
                fx.addText(w / 2f, h * 0.62f, hint ?: tr(R.string.trainingscene_poof_try_again), 0xFFB8A8D0.toInt(), dp(if (hint != null) 22f else 26f), 1.5f)
                SoundEngine.play(Sfx.FIZZLE)
                Haptics.fizzle()
            }
            got == target -> {
                val label = when {
                    acc >= 85 -> tr(R.string.trainingscene_perfect)
                    acc >= 65 -> tr(R.string.loadoutscreens_great)
                    else -> tr(R.string.trainingscene_it_worked)
                }
                fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_x_accuracy_x, label, acc), 0xFF9CFFB0.toInt(), dp(30f), 1.5f)
                celebrate(got)
            }
            else -> {
                fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_that_was_x_not_x, got.hebrewName, target.hebrewName), 0xFFFFC26A.toInt(), dp(22f), 1.5f, pop = false)
                fx.particles.burst(last.x, last.y, 30, dp(200f), got.color, dp(9f), 0.6f)
                SoundEngine.play(Sfx.WHOOSH, 0.6f)
            }
        }
    }

    // ------------------------------------------------------------------
    // Teaching the player's own shapes
    // ------------------------------------------------------------------

    private fun teachStroke(points: List<Pt>, src: InputSource) {
        val last = points.lastOrNull() ?: return
        val air = src == InputSource.AIR
        val verdict = SpellRecognizer.checkTeaching(points, dp(if (air) 50f else 40f), target, practiceSpells + target, air)
        if (verdict.ok) {
            onTeach(target, StrokeCleaner.clean(points, air))
            fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_saved_another_drawing_in_your_style), 0xFF9CFFB0.toInt(), dp(24f), 1.4f)
            celebrate(target)
        } else {
            fx.particles.smoke(last.x, last.y, 10, dp(22f), 0xFF4A4458.toInt())
            fx.addText(w / 2f, h * 0.6f, verdict.message, 0xFFFFC26A.toInt(), dp(20f), 1.8f, pop = false)
            SoundEngine.play(Sfx.FIZZLE, 0.6f)
        }
    }

    // ------------------------------------------------------------------
    // Dual cast lesson
    // ------------------------------------------------------------------

    private val lessonLeft = Spell.FIREBALL
    private val lessonRight = Spell.ICE
    private val leftX get() = w * 0.28f
    private val rightX get() = w * 0.72f
    private val pairSize get() = min(w * 0.34f, dp(150f))

    private fun lessonStroke(points: List<Pt>, src: InputSource, slot: Int) {
        val r = recognize(points, src)
        val last = points.lastOrNull() ?: return
        if (r.spell == null) {
            fx.particles.smoke(last.x, last.y, 10, dp(22f), 0xFF4A4458.toInt())
            fx.addText(last.x, last.y - dp(30f), tr(R.string.trainingscene_poof), 0xFFB8A8D0.toInt(), dp(20f), 0.9f)
            SoundEngine.play(Sfx.FIZZLE, 0.7f)
        }
        for (a in dualCaster.stroke(r.spell, slot, input.isDrawing(1 - slot))) lessonAction(a)
    }

    private fun lessonAction(a: DualCaster.Action) {
        when (lessonStep) {
            0, 1 -> {
                val want = if (lessonStep == 0) lessonLeft else lessonRight
                val got = when (a) { is DualCaster.Action.Single -> a.spell; is DualCaster.Action.Dual -> a.second }
                if (got == want || (a is DualCaster.Action.Dual && a.first == want)) {
                    celebrateAt(want, if (lessonStep == 0) leftX else rightX)
                    fx.addText(w / 2f, h * 0.6f, if (lessonStep == 0) tr(R.string.trainingscene_excellent_now_the_other_hand) else tr(R.string.trainingscene_nice_now_both_together), 0xFF9CFFB0.toInt(), dp(26f), 1.6f)
                    completeStep()
                } else {
                    fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_that_was_x_draw_x_x, got.hebrewName, want.hebrewName, want.shapeName), 0xFFFFC26A.toInt(), dp(20f), 1.6f, pop = false)
                }
            }
            2, 3 -> when (a) {
                is DualCaster.Action.Dual -> {
                    celebrateAt(a.first, leftX)
                    celebrateAt(a.second, rightX)
                    dualFlash(a.first, a.second)
                    val combo = Combo.of(a.first, a.second)
                    val gap = "%.2f".format(a.gap)
                    val line = if (combo != null) tr(R.string.trainingscene_x_empowered, combo.hebrewName) else tr(R.string.trainingscene_gap_x_s, gap)
                    fx.addText(w / 2f, h * 0.66f, line, combo?.color ?: 0xFF9CFFB0.toInt(), dp(24f), 2f, vy = -20f)
                    if (lessonStep == 2) completeStep() else onLessonStep(3)
                }
                is DualCaster.Action.Single -> {
                    fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_only_x_finish_both_shapes_together, a.spell.hebrewName), 0xFFFFC26A.toInt(), dp(20f), 1.6f, pop = false)
                    SoundEngine.play(Sfx.WHOOSH, 0.5f)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Combo lesson
    // ------------------------------------------------------------------

    private fun comboStroke(points: List<Pt>, src: InputSource) {
        val r = recognize(points, src)
        val last = points.lastOrNull() ?: return
        val got = r.spell
        if (got == null) {
            fx.particles.smoke(last.x, last.y, 10, dp(22f), 0xFF4A4458.toInt())
            fx.addText(w / 2f, h * 0.62f, tr(R.string.trainingscene_poof_try_again), 0xFFB8A8D0.toInt(), dp(22f), 1.0f)
            SoundEngine.play(Sfx.FIZZLE, 0.7f)
            return
        }
        celebrateAt(got, demoX)
        val prev = history.lastOrNull()
        history.add(got to time)
        while (history.size > 3) history.removeAt(0)
        when (lessonStep) {
            0 -> if (got == Spell.FIREBALL) {
                fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_now_quick_ice_shard), 0xFF9CFFB0.toInt(), dp(26f), 1.4f)
                completeStep()
            } else {
                fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_that_s_x_start_with_a_fireball_trian, got.hebrewName), 0xFFFFC26A.toInt(), dp(20f), 1.5f, pop = false)
            }
            1 -> when {
                got == Spell.ICE && prev != null && prev.first == Spell.FIREBALL && time - prev.second <= Spell.COMBO_WINDOW -> {
                    comboFlash(Combo.STEAM)
                    completeStep()
                }
                got == Spell.FIREBALL -> fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_the_clock_restarted_now_ice), 0xFFFFC26A.toInt(), dp(20f), 1.2f, pop = false)
                got == Spell.ICE -> {
                    fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_too_late_you_only_have_1_5_seconds_a), 0xFFFFC26A.toInt(), dp(19f), 1.8f, pop = false)
                    lessonStep = 0
                }
                else -> {
                    fx.addText(w / 2f, h * 0.6f, tr(R.string.trainingscene_that_s_x_try_again_fireball_then_ice, got.hebrewName), 0xFFFFC26A.toInt(), dp(19f), 1.6f, pop = false)
                    lessonStep = 0
                }
            }
            else -> {
                // Free play: announce any pair or legendary triple.
                val recent = history.filter { time - it.second <= Combo.TRIPLE_WINDOW }.map { it.first }
                val triple = if (recent.size == 3) Combo.triple(recent[0], recent[1], recent[2]) else null
                val pair = if (prev != null && time - prev.second <= Spell.COMBO_WINDOW) Combo.of(prev.first, got) else null
                val c = triple ?: pair
                if (c != null) {
                    comboFlash(c)
                    if (c.isTriple) { history.clear(); onLessonStep(3) }
                }
            }
        }
    }

    private fun comboFlash(c: Combo) {
        val cx = w / 2f; val cy = demoY
        fx.addText(cx, cy, c.hebrewName + "!", c.color, dp(if (c.isTriple) 54f else 46f), 2f, vy = -30f)
        fx.addText(cx, cy + dp(40f), (if (c.isTriple) tr(R.string.trainingscene_legendary_combo) else tr(R.string.trainingscene_combo)) + tr(R.string.trainingscene_x_mana, c.extraMana().toInt()), 0xFFFFE08A.toInt(), dp(18f), 2f, vy = -30f)
        fx.addRing(cx, cy, dp(20f), w * 0.6f, c.color, 0.8f, dp(8f))
        fx.addRing(cx, cy, dp(10f), w * 0.4f, c.glow, 0.6f, dp(5f))
        for (sp in c.spells) fx.particles.burst(cx, cy, 80, dp(600f), sp.color, dp(14f), 0.9f)
        screen.shake(dp(if (c.isTriple) 20f else 10f))
        if (c.isTriple) screen.slowMo(1f, 0.35f, 1.1f, cx, cy)
        screen.flash(c.color, 0.4f)
        SoundEngine.playCombo(c)
        Haptics.combo(c)
    }

    private fun comboLessonText(): Pair<String, String> = when (lessonStep) {
        0 -> tr(R.string.trainingscene_step_1_of_2_fireball) to tr(R.string.trainingscene_draw_a_triangle_right_after_it_you_l)
        1 -> tr(R.string.trainingscene_step_2_of_2_ice_shard_quick) to tr(R.string.trainingscene_draw_a_v_before_the_clock_runs_out_t)
        else -> tr(R.string.trainingscene_excellent_now_try_it_yourself) to tr(R.string.trainingscene_any_two_different_spells_in_quick_su)
    }

    private fun completeStep() {
        onLessonStep(lessonStep)
        lessonStep = (lessonStep + 1).coerceAtMost(3)
        demoT = 0f
        SoundEngine.play(Sfx.LEVEL_UP, 0.6f)
    }

    private fun dualFlash(a: Spell, b: Spell) {
        val cx = w / 2f; val cy = demoY
        fx.addText(cx, cy, "DUAL CAST!", 0xFFFFFFFF.toInt(), dp(48f), 1.6f, vy = -30f)
        fx.addText(cx, cy + dp(36f), tr(R.string.duelscreens_dual_casting), 0xFFFFE08A.toInt(), dp(24f), 1.6f, vy = -30f)
        fx.addRing(cx, cy, dp(20f), w * 0.6f, a.color, 0.7f, dp(8f))
        fx.addRing(cx, cy, dp(10f), w * 0.45f, b.color, 0.6f, dp(6f))
        fx.particles.sparks(cx, cy, 90, dp(1300f), 0xFFFFFFFF.toInt(), dp(3f), 0.7f)
        screen.shake(dp(12f))
        SoundEngine.play(Sfx.DUAL_CAST)
        Haptics.dual()
    }

    private fun celebrateAt(spell: Spell, x: Float) {
        fx.particles.burst(x, demoY, 120, dp(450f), spell.color, dp(14f), 0.8f)
        fx.particles.sparks(x, demoY, 40, dp(900f), spell.glow, dp(2.5f), 0.5f)
        fx.addRing(x, demoY, dp(20f), dp(140f), spell.color, 0.5f, dp(6f))
        Haptics.cast(spell)
        SoundEngine.play(if (spell == Spell.ICE) Sfx.ICE else Sfx.FIRE_CAST)
    }

    /** Instruction lines for the current lesson step. */
    private fun lessonText(): Pair<String, String> {
        val one = if (air) tr(R.string.trainingscene_hand) else tr(R.string.trainingscene_finger)
        return when (lessonStep) {
            0 -> tr(R.string.trainingscene_step_1_of_3_x, lessonLeft.hebrewName) to
                (if (air) tr(R.string.trainingscene_pinch_with_your_left_hand_and_draw_a) else tr(R.string.trainingscene_draw_a_triangle_with_one_finger_on_t))
            1 -> tr(R.string.trainingscene_step_2_of_3_x, lessonRight.hebrewName) to
                (if (air) tr(R.string.trainingscene_now_pinch_with_your_right_hand_and_d) else tr(R.string.trainingscene_now_draw_a_v_with_another_finger_on))
            2 -> tr(R.string.trainingscene_step_3_of_3_both_together) to
                (if (air) tr(R.string.trainingscene_pinch_with_both_hands_draw_both_shap) else tr(R.string.trainingscene_draw_with_two_fingers_at_the_same_ti))
            else -> tr(R.string.trainingscene_you_finished_the_lesson) to tr(R.string.trainingscene_dual_casting_1_5_damage_costs_the_ma, one)
        }
    }

    /** Splits [s] into lines that fit [maxW] with the current text size. */
    private fun wrap(s: String, maxW: Float): List<String> {
        val out = ArrayList<String>()
        var line = ""
        for (word in s.split(' ')) {
            val t = if (line.isEmpty()) word else "$line $word"
            if (text.measureText(t) > maxW && line.isNotEmpty()) { out.add(line); line = word } else line = t
        }
        if (line.isNotEmpty()) out.add(line)
        return out
    }

    private fun celebrate(spell: Spell) {
        val x = demoX; val y = demoY
        val ps = fx.particles
        Haptics.cast(spell)
        crystalFlash = 1f
        when (spell) {
            Spell.FIREBALL, Spell.METEOR -> {
                ps.burst(x, y, if (spell == Spell.METEOR) 400 else 160, dp(if (spell == Spell.METEOR) 1000f else 500f),
                    0xFFFFE070.toInt(), dp(18f), 1f, PK.FIRE, 0xFFFF2A10.toInt(), -dp(80f))
                ps.smoke(x, y, 16, dp(40f))
                screen.shake(dp(if (spell == Spell.METEOR) 35f else 12f))
                SoundEngine.play(if (spell == Spell.METEOR) Sfx.BIG_BOOM else Sfx.BOOM)
            }
            Spell.LIGHTNING -> {
                repeat(5) { fx.addBolt(x + (Random.nextFloat() - 0.5f) * w * 0.6f, -dp(10f), x, y, spell.color, 0.3f, dp(3f)) }
                ps.sparks(x, y, 90, dp(1200f), spell.glow, dp(2.5f), 0.5f)
                screen.flash(0xFFE6F6FF.toInt(), 0.5f)
                screen.shake(dp(10f))
                SoundEngine.play(Sfx.LIGHTNING)
            }
            Spell.ICE -> {
                ps.sparks(x, y, 90, dp(900f), 0xFFDFFBFF.toInt(), dp(3.5f), 0.7f, dp(900f))
                ps.burst(x, y, 90, dp(350f), spell.color, dp(11f), 0.9f)
                SoundEngine.play(Sfx.ICE)
            }
            Spell.SHIELD -> {
                fx.addRing(x, y, dp(30f), dp(200f), spell.color, 0.7f, dp(8f))
                fx.addRing(x, y, dp(10f), dp(140f), spell.glow, 0.5f, dp(4f))
                SoundEngine.play(Sfx.SHIELD_HUM)
            }
            Spell.VORTEX -> {
                repeat(150) {
                    val a = Random.nextFloat() * 6.283f
                    val r = dp(40f + Random.nextFloat() * 110f)
                    ps.spawn(PK.GLOW, x + cos(a) * r, y + sin(a) * r, -sin(a) * dp(420f) - cos(a) * dp(150f),
                        cos(a) * dp(420f) - sin(a) * dp(150f), 0.8f, dp(9f), dp(2f), spell.color, spell.color, 1.5f, 0f)
                }
                SoundEngine.play(Sfx.VORTEX)
            }
            Spell.HEAL -> {
                repeat(90) {
                    ps.spawn(PK.GLOW, x + (Random.nextFloat() - 0.5f) * dp(200f), y + dp(60f), 0f, -dp(80f + Random.nextFloat() * 160f),
                        1.2f, dp(10f), dp(2f), spell.color, spell.color, 0.4f, 0f)
                }
                SoundEngine.play(Sfx.HEAL)
            }
            else -> {
                ps.burst(x, y, 140, dp(500f), spell.color, dp(14f), 0.9f)
                ps.sparks(x, y, 60, dp(900f), spell.glow, dp(2.5f), 0.5f)
                SoundEngine.playSpell(spell)
            }
        }
        fx.addRing(x, y, dp(20f), dp(160f), spell.color, 0.5f, dp(6f))
    }

    override fun update(dt: Float, width: Int, height: Int) {
        w = width; h = height
        screen.update(dt)
        time += dt
        if (air) {
            input.colors[0] = CastInput.LEFT_COLOR
            input.colors[1] = CastInput.RIGHT_COLOR
            handPen.update(casting.hand?.latest?.get(), w, h)
        } else {
            val tc = CastInput.touchColors(glowColor)
            input.colors[0] = tc[0]; input.colors[1] = tc[1]
            if (input.anyHandVisible) handPen.reset()
        }
        if (dualLesson) for (a in dualCaster.update(dt, input::isDrawing)) lessonAction(a)
        demoT += dt
        crystalFlash = (crystalFlash - dt * 2f).coerceAtLeast(0f)
        // Sparkles following the demo pen(s).
        val cycle = DEMO_DRAW + DEMO_PAUSE
        val p = ((demoT % cycle) / DEMO_DRAW).coerceAtMost(1f)
        if (p < 1f) {
            for ((spell, x, size) in demoRunes()) {
                val (tx, ty) = RuneArt.tip(spell, x, demoY, size, p)
                fx.particles.spawn(PK.GLOW, tx, ty, (Random.nextFloat() - 0.5f) * dp(60f), (Random.nextFloat() - 0.5f) * dp(60f),
                    0.5f, dp(8f), dp(1f), spell.color, spell.color, 2f, 0f)
            }
        }
        input.update(dt, fx)
        fx.update(dt)
    }

    /** The rune(s) to demonstrate: (spell, center x, size). Colors follow the hand that draws them. */
    private fun demoRunes(): List<Triple<Spell, Float, Float>> = if (comboLesson) when (lessonStep) {
        0 -> listOf(Triple(Spell.FIREBALL, demoX, demoSize))
        1 -> listOf(Triple(Spell.ICE, demoX, demoSize))
        else -> emptyList()
    } else if (!dualLesson) listOf(Triple(target, demoX, demoSize)) else when (lessonStep) {
        0 -> listOf(Triple(lessonLeft, leftX, pairSize))
        1 -> listOf(Triple(lessonRight, rightX, pairSize))
        else -> listOf(Triple(lessonLeft, leftX, pairSize), Triple(lessonRight, rightX, pairSize))
    }

    override fun draw(canvas: Canvas, width: Int, height: Int) {
        w = width; h = height
        sky.draw(canvas, w, h, time, casting.airActive, density)
        canvas.save()
        screen.apply(canvas)
        val mainColor = if (dualLesson || comboLesson) 0xFFFFD54A.toInt() else target.color
        MagicCircle.draw(canvas, demoX, demoY + demoSize * 0.62f, demoSize * 0.6f, demoSize * 0.14f, mainColor, time, 0.7f)
        fx.drawUnder(canvas)

        // Practice crystal behind the demo.
        val bob = sin(time * 1.6f) * dp(6f)
        if (!dualLesson && !comboLesson) WizardArt.glowSprite(canvas, demoX, demoY + bob, demoSize * 0.75f, target.color, 0.15f + crystalFlash * 0.5f)
        if (comboLesson) drawComboWindow(canvas)

        // Animated demo: the rune(s) trace themselves, then linger.
        val cycle = DEMO_DRAW + DEMO_PAUSE
        val local = demoT % cycle
        val p = (local / DEMO_DRAW).coerceAtMost(1f)
        val fade = if (local > DEMO_DRAW + DEMO_PAUSE * 0.6f) 1f - (local - DEMO_DRAW - DEMO_PAUSE * 0.6f) / (DEMO_PAUSE * 0.4f) else 1f
        for ((spell, x, size) in demoRunes()) {
            // In the lesson the left rune uses the left hand's color and the right rune the right hand's.
            val col = if (dualLesson) input.colors[if (spell == lessonLeft) 0 else 1] else spell.color
            if (dualLesson) WizardArt.glowSprite(canvas, x, demoY + bob, size * 0.75f, col, 0.12f + crystalFlash * 0.4f)
            RuneArt.draw(canvas, spell, x, demoY, size, col, dp(5f), 1f, 0.12f)
            RuneArt.draw(canvas, spell, x, demoY, size, col, dp(5f), p, fade.coerceIn(0f, 1f))
            val (tx, ty) = RuneArt.tip(spell, x, demoY, size, p)
            if (p < 1f) {
                WizardArt.glowSprite(canvas, tx, ty, dp(28f), spell.glow, 0.9f)
                add.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(tx, ty, dp(4f), add)
            }
            // Start marker.
            val (sx, sy) = RuneArt.tip(spell, x, demoY, size, 0f)
            WizardArt.glowSprite(canvas, sx, sy, dp(14f), 0xFFFFFFFF.toInt(), 0.5f + 0.5f * sin(time * 6f))
        }

        fx.drawOver(canvas)
        input.draw(canvas, dp(5f))
        input.drawHandCursors(canvas, density, add)
        canvas.restore()

        if (dualLesson || comboLesson) {
            drawLessonText(canvas)
            screen.drawFlash(canvas, flashPaint)
            return
        }
        text.textSize = dp(26f)
        text.color = target.glow
        text.setShadowLayer(dp(10f), 0f, 0f, target.color)
        canvas.drawText("${target.hebrewName} — ${target.shapeName}", w / 2f, demoY + demoSize * 0.62f + dp(56f), text)
        text.clearShadowLayer()
        text.textSize = dp(14f)
        text.color = 0xCCFFFFFF.toInt()
        val hint = if (casting.airActive && casting.mode != InputMode.TOUCH) tr(R.string.trainingscene_pinch_thumb_finger_to_draw_in_the_ai) else tr(R.string.trainingscene_draw_the_shape_with_your_finger_on_t)
        canvas.drawText(hint, w / 2f, demoY + demoSize * 0.62f + dp(84f), text)
        text.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.6f)
        canvas.drawText(tr(R.string.trainingscene_the_blinking_dot_the_starting_point), w / 2f, demoY + demoSize * 0.62f + dp(106f), text)
        // The lesson: what the spell does and how to use it.
        text.textSize = dp(13f)
        text.color = ParticleSystem.withAlpha(target.glow, 0.85f)
        var ly = demoY + demoSize * 0.62f + dp(132f)
        canvas.drawText("${target.role.hebrewName} · ${target.elements.joinToString(" / ") { it.hebrewName }}", w / 2f, ly, text)
        text.color = 0xBBFFFFFF.toInt()
        for (line in wrap(target.description, w * 0.88f)) { ly += dp(18f); canvas.drawText(line, w / 2f, ly, text) }
        screen.drawFlash(canvas, flashPaint)
    }

    /** A ring that empties while the combo window is open. */
    private fun drawComboWindow(canvas: Canvas) {
        val (sp, at) = history.lastOrNull() ?: return
        val left = 1f - (time - at) / Spell.COMBO_WINDOW
        if (left <= 0f) return
        val r = demoSize * 0.68f
        val ring = android.graphics.RectF(demoX - r, demoY - r, demoX + r, demoY + r)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(6f); strokeCap = Paint.Cap.ROUND }
        p.color = ParticleSystem.withAlpha(sp.color, 0.25f)
        canvas.drawCircle(demoX, demoY, r, p)
        p.color = ParticleSystem.withAlpha(0xFFFFD54A.toInt(), 0.9f)
        canvas.drawArc(ring, -90f, 360f * left, false, p)
    }

    private fun drawLessonText(canvas: Canvas) {
        val (title, line) = if (comboLesson) comboLessonText() else lessonText()
        val y0 = demoY + demoSize * 0.62f + dp(56f)
        text.textSize = dp(24f)
        text.color = 0xFFFFE08A.toInt()
        text.setShadowLayer(dp(10f), 0f, 0f, 0xFFFFA040.toInt())
        canvas.drawText(title, w / 2f, y0, text)
        text.clearShadowLayer()
        text.textSize = dp(15f)
        text.color = 0xE6FFFFFF.toInt()
        drawWrapped(canvas, line, y0 + dp(30f), w * 0.9f)
        text.textSize = dp(13f)
        text.color = ParticleSystem.withAlpha(0xFFFFFFFF.toInt(), 0.65f)
        if (comboLesson) {
            canvas.drawText(tr(R.string.trainingscene_regular_combo_10_mana_strong_20_lege), w / 2f, y0 + dp(84f), text)
            canvas.drawText(tr(R.string.trainingscene_all_the_combos_are_waiting_for_you_i), w / 2f, y0 + dp(104f), text)
            return
        }
        val tip = if (air) tr(R.string.trainingscene_left_hand_blue_trail_right_hand_oran) else tr(R.string.trainingscene_each_finger_draws_in_its_own_color)
        canvas.drawText(tip, w / 2f, y0 + dp(84f), text)
        canvas.drawText(tr(R.string.trainingscene_a_spell_waiting_for_the_other_hand_w), w / 2f, y0 + dp(104f), text)
    }

    /** Draws centered text, wrapping by words onto at most two lines. */
    private fun drawWrapped(canvas: Canvas, s: String, y: Float, maxW: Float) {
        if (text.measureText(s) <= maxW) { canvas.drawText(s, w / 2f, y, text); return }
        val words = s.split(" ")
        var best = 1
        for (i in 1 until words.size) {
            if (text.measureText(words.take(i).joinToString(" ")) <= maxW) best = i
        }
        canvas.drawText(words.take(best).joinToString(" "), w / 2f, y, text)
        canvas.drawText(words.drop(best).joinToString(" "), w / 2f, y + text.textSize * 1.3f, text)
    }

    companion object {
        const val DEMO_DRAW = 1.6f
        const val DEMO_PAUSE = 1.0f
    }
}

/** Menu background: drifting rune particles, embers and a starry sky. */
class MenuScene(context: Context) : Scene {
    private val density = context.resources.displayMetrics.density
    private val sky = SkyBackground()
    private val fx = EffectLayer()
    private var time = 0f
    private var w = 1
    private var h = 1

    private class Rune(var x: Float, var y: Float, val spell: Spell, val size: Float, val speed: Float, var rot: Float, val spin: Float, val alpha: Float)
    private val runes = ArrayList<Rune>()

    private fun spawnRune(anywhere: Boolean) {
        val sp = Spell.entries.random()
        runes.add(
            Rune(
                Random.nextFloat() * w, if (anywhere) Random.nextFloat() * h else h + 60f * density, sp,
                (26f + Random.nextFloat() * 40f) * density, (14f + Random.nextFloat() * 26f) * density,
                Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 30f, 0.25f + Random.nextFloat() * 0.45f
            )
        )
    }

    override fun update(dt: Float, width: Int, height: Int) {
        val first = w == 1
        w = width; h = height
        time += dt
        if (first) repeat(14) { spawnRune(true) }
        if (runes.size < 16 && Random.nextFloat() < dt * 2f) spawnRune(false)
        for (r in runes) { r.y -= r.speed * dt; r.rot += r.spin * dt }
        runes.removeAll { it.y < -80f * density }
        if (Random.nextFloat() < dt * 18f) {
            fx.particles.spawn(PK.GLOW, Random.nextFloat() * w, h + 10f, (Random.nextFloat() - 0.5f) * 20f * density,
                -(20f + Random.nextFloat() * 50f) * density, 7f, (2f + Random.nextFloat() * 4f) * density, 1f,
                if (Random.nextBoolean()) 0xFFB46CFF.toInt() else 0xFF7FF3FF.toInt(), 0, 0f, 0f)
        }
        fx.update(dt)
    }

    override fun draw(canvas: Canvas, width: Int, height: Int) {
        sky.draw(canvas, width, height, time, false, density)
        MagicCircle.draw(canvas, width / 2f, height * 0.86f, width * 0.45f, 40f * density, 0xFFB46CFF.toInt(), time, 0.6f)
        for (r in runes) {
            canvas.save()
            canvas.rotate(r.rot, r.x, r.y)
            RuneArt.draw(canvas, r.spell, r.x, r.y, r.size, r.spell.color, 2f * density, 1f, r.alpha)
            canvas.restore()
        }
        fx.drawOver(canvas)
    }
}
