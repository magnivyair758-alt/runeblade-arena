package com.spellcast.duel.game

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.data.InputMode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Renders key moments to PNG files (app/build/snapshots) for visual review. Not an assertion test. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SnapshotTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val dir = File("build/snapshots").apply { mkdirs() }

    private fun save(bmp: Bitmap, name: String) {
        // Downscale to keep files small.
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        FileOutputStream(File(dir, "$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun survivalMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val engine = DuelEngine(Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 10), Wizard("הלגיון", 0, 0xFFB46CFF.toInt(), 10))
        val d = SurvivalDirector(engine, kotlin.random.Random(5))
        val scene = DuelScene(context, engine, d, CastingSetup(null, InputMode.TOUCH), 10, false, {})
        fun run(frames: Int) = repeat(frames) { engine.me.hp = 100f; engine.me.mana = 100f; engine.me.cooldowns.fill(0f); scene.update(1f / 60f, w, h) }
        fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, "survival_$name") }
        run(200); shot("1_wave1")
        run(160)
        // A full wave of four different enemies.
        d.enemies.clear()
        val kinds = listOf(EnemyKind.GOLEM, EnemyKind.HEALER, EnemyKind.IMP, EnemyKind.WARLOCK)
        for ((i, k) in kinds.withIndex()) d.enemies.add(Enemy(50 + i, k, SurvivalDirector.LANES[3][i], k.hp, if (i % 2 == 1) -0.5f else 0f).also { it.appear = 1f; it.timer = 0.3f + i * 0.6f })
        engine.foe.hp = d.enemies.sumOf { it.hp.toDouble() }.toFloat()
        d.enemies[2].hp = 6f
        engine.foe.hp -= 12f
        run(50); shot("2_four_enemies")
        engine.castLocal(Spell.FIREBALL, true, lane = SurvivalDirector.LANES[3][2])
        run(30); shot("3_spell_to_imp")
        run(60); shot("4_imp_down")
        engine.castLocal(Spell.FIREBALL, true, lane = SurvivalDirector.LANES[3][0])
        run(80); shot("5_golem_immune")
        for (e in d.enemies) e.hp = 0f
        engine.foe.hp = 0f
        run(40); shot("6_wave_cleared")
    }

    /** The creatures of the later waves, four at a time, then each mini-boss with its escort. */
    @Test
    fun survivalCreatureMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val groups = listOf(
            listOf(EnemyKind.WISP, EnemyKind.SKELETON, EnemyKind.SLIME, EnemyKind.MIRROR_KNIGHT),
            listOf(EnemyKind.FROST_WITCH, EnemyKind.BOMBER, EnemyKind.TOTEM, EnemyKind.NECROMANCER),
            listOf(EnemyKind.STORM, EnemyKind.ASSASSIN, EnemyKind.DRAKE, EnemyKind.BATS),
            listOf(EnemyKind.SKELETON, EnemyKind.TROLL_KING, EnemyKind.SLIME),
            listOf(EnemyKind.WISP, EnemyKind.BANSHEE, EnemyKind.DRAKE),
            listOf(EnemyKind.STORM, EnemyKind.BONE_DRAGON, EnemyKind.SKELETON),
            listOf(EnemyKind.BATS, EnemyKind.DEMON_LORD, EnemyKind.MIRROR_KNIGHT),
        )
        for ((g, kinds) in groups.withIndex()) {
            val engine = DuelEngine(Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 30), Wizard("הלגיון", 0, 0xFFB46CFF.toInt(), 10))
            val d = SurvivalDirector(engine, kotlin.random.Random(5 + g))
            val scene = DuelScene(context, engine, d, CastingSetup(null, InputMode.TOUCH), 30, false, {})
            fun run(frames: Int) = repeat(frames) { engine.me.hp = 100f; engine.me.mana = 100f; engine.me.cooldowns.fill(0f); scene.update(1f / 60f, w, h) }
            fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, "creatures_${g + 1}_$name") }
            run(360)
            d.enemies.clear()
            val lanes = SurvivalDirector.LANES[kinds.size - 1]
            for ((i, k) in kinds.withIndex()) d.enemies.add(Enemy(50 + i, k, lanes[i], k.hp * 3f, if (k.miniBoss) 0f else if (i % 2 == 1) -0.5f else 0f).also {
                it.appear = 1f
                it.timer = 0.4f + i * 0.5f
                if (k == EnemyKind.BOMBER) it.guard = 6f
                if (k == EnemyKind.MIRROR_KNIGHT && g == 0) it.guard = 3f
                if (k.miniBoss) it.attacks = 2
            })
            engine.foe.hp = d.enemies.sumOf { it.hp.toDouble() }.toFloat()
            run(40); shot("a")
            run(70); shot("b_casting")
            run(50); shot("c_attacks")
        }
    }

    @Test
    fun arenaMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (q in listOf(GraphicsQuality.HIGH, GraphicsQuality.LOW)) for (arena in Arena.entries) {
            if (q == GraphicsQuality.LOW && arena != Arena.VOLCANO && arena != Arena.SKY) continue
            val engine = DuelEngine(
                Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 30),
                Wizard("מורבק", Difficulty.HARD.robe, Difficulty.HARD.glow, 30),
            )
            val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 30, false, {})
            scene.graphics = q
            scene.arena = arena
            fun run(frames: Int) = repeat(frames) { engine.me.hp = 100f; engine.foe.hp = 100f; scene.update(1f / 60f, w, h) }
            fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, name) }
            val tag = "arena_${arena.ordinal + 1}_${arena.name.lowercase()}" + if (q == GraphicsQuality.LOW) "_low" else ""
            run(400); shot("${tag}_a")
            engine.me.mana = 100f; engine.foe.mana = 100f
            engine.castLocal(Spell.FIREBALL, true)
            engine.castFoe(Spell.LIGHTNING)
            run(46); shot("${tag}_b_impacts")
        }
    }

    /** Every expansion spell: in flight (attacks) or as a state on the caster, plus its outcome. */
    @Test
    fun newSpellMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (sp in Spell.entries.filter { !it.isClassic }) {
            val engine = DuelEngine(Wizard("אני", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 60), Wizard("מורבק", Difficulty.HARD.robe, Difficulty.HARD.glow, 60))
            val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 60, false, {}).apply { activeSpells = Spell.entries }
            fun run(frames: Int) = repeat(frames) { scene.update(1f / 60f, w, h) }
            fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, "s_${sp.id}_${sp.name.lowercase()}_$name") }
            fun refill() { engine.me.mana = 100f; engine.foe.mana = 100f; engine.me.cooldowns.fill(0f); engine.foe.cooldowns.fill(0f) }
            run(230); refill()
            if (sp.isProjectile) {
                engine.castLocal(sp, true)
                run((sp.travelTime * 60 * 0.55f).toInt().coerceAtLeast(3)); shot("a_flight")
                run((sp.travelTime * 60 * 0.45f).toInt() + 6); shot("b_impact")
            } else {
                // The foe gets it, so its state is drawn on the opponent; then my fireball tests it.
                if (sp == Spell.CAGE || sp == Spell.STONE_WALL || sp == Spell.BLINK || sp == Spell.DECOY || sp == Spell.BUBBLE || sp == Spell.GRAVITY_WELL) {
                    engine.castFoe(sp); run(4); refill()
                    engine.castLocal(Spell.FIREBALL, true)
                    run(30); shot("a_state")
                    run(40); shot("b_outcome")
                } else {
                    if (sp == Spell.TIME_STOP) { engine.castFoe(Spell.FIREBALL); run(30) }
                    if (sp == Spell.MANA_MAGNET || sp == Spell.BLOOD_PACT) engine.me.mana = 40f
                    engine.castLocal(sp, true)
                    run(8); shot("a_cast")
                    run(50); shot("b_after")
                }
            }
        }
    }

    @Test
    fun customColorMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val me = SpellPalette.DEFAULT.with(Spell.FIREBALL, SpellLook(0xFF2EE070.toInt())).with(Spell.ICE, SpellLook(null, ColorEffect.RAINBOW))
        val foe = SpellPalette.DEFAULT.with(Spell.LIGHTNING, SpellLook(null, ColorEffect.GOLDEN)).with(Spell.FIREBALL, SpellLook(null, ColorEffect.SHADOW))
        val engine = DuelEngine(
            Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 30, palette = me),
            Wizard("מורבק", Difficulty.HARD.robe, Difficulty.HARD.glow, 30, Difficulty.HARD.gear, foe),
        )
        val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 30, false, {})
        fun run(frames: Int) = repeat(frames) { scene.update(1f / 60f, w, h) }
        fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, name) }
        run(220)
        fun refill() { engine.me.mana = 100f; engine.foe.mana = 100f; engine.me.cooldowns.fill(0f); engine.foe.cooldowns.fill(0f) }
        refill()
        engine.castLocal(Spell.FIREBALL, true)
        engine.castFoe(Spell.LIGHTNING)
        run(16); shot("colors_1_green_fire_gold_lightning")
        run(40); shot("colors_2_impacts")
        refill()
        engine.castLocal(Spell.ICE, true)
        engine.castFoe(Spell.FIREBALL)
        run(24); shot("colors_3_rainbow_ice_shadow_fire")
        run(40); shot("colors_4_impacts")
        // The gold-coin trail effects.
        engine.me.palette = SpellPalette.DEFAULT.with(Spell.FIREBALL, SpellLook(null, ColorEffect.BLUE_FLAME)).with(Spell.ICE, SpellLook(null, ColorEffect.STARDUST))
        engine.foe.palette = SpellPalette.DEFAULT.with(Spell.LIGHTNING, SpellLook(null, ColorEffect.AURORA))
        refill()
        engine.castLocal(Spell.FIREBALL, true)
        engine.castFoe(Spell.LIGHTNING)
        run(16); shot("colors_5_blueflame_aurora")
        refill()
        engine.castLocal(Spell.ICE, true)
        run(18); shot("colors_6_stardust")
        run(30); shot("colors_7_impacts")
    }

    @Test
    fun duelMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val engine = DuelEngine(
            Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 30),
            Wizard("מורבק", Difficulty.HARD.robe, Difficulty.HARD.glow, 30),
        )
        val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 30, false, {})
        fun run(frames: Int) = repeat(frames) { scene.update(1f / 60f, w, h) }
        fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, name) }

        run(20); shot("01_countdown")
        run(200)
        engine.me.mana = 100f; engine.foe.mana = 100f
        engine.castLocal(Spell.FIREBALL, true)
        engine.castFoe(Spell.LIGHTNING)
        run(18); shot("02_fireball_lightning")
        run(30); shot("03_impacts")
        engine.foe.drawing = Spell.METEOR; engine.foe.drawProgress = 0.6f
        engine.castLocal(Spell.SHIELD, true)
        engine.me.cooldowns.fill(0f); engine.me.mana = 100f
        engine.castLocal(Spell.ICE, true)
        run(20); shot("04_shield_ice_combo")
        engine.foe.drawing = null
        run(90)
        engine.foe.mana = 100f; engine.foe.cooldowns.fill(0f)
        engine.castFoe(Spell.METEOR)
        run(100); shot("05_meteor_falling")
        run(22); shot("06_meteor_impact")
        run(60)
        engine.foe.hp = 5f
        engine.me.mana = 100f; engine.me.cooldowns.fill(0f)
        engine.castLocal(Spell.FIREBALL, true)
        run(79); shot("07_knockout")
        run(30); shot("08_knockout_later")
    }

    @Test
    fun comboMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val engine = DuelEngine(
            Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 30),
            Wizard("אלדרה", Difficulty.MEDIUM.robe, Difficulty.MEDIUM.glow, 30),
        )
        val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 30, false, {})
        fun run(frames: Int) = repeat(frames) { scene.update(1f / 60f, w, h) }
        fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, name) }
        fun refill() { engine.me.mana = 100f; engine.foe.mana = 100f; engine.me.cooldowns.fill(0f); engine.foe.cooldowns.fill(0f) }
        run(220)
        refill()
        engine.castLocal(Spell.FIREBALL, true); run(10); engine.castLocal(Spell.LIGHTNING, true)
        run(12); shot("20_firestorm_cast")
        run(60); shot("21_firestorm_rain")
        refill()
        engine.castFoe(Spell.FIREBALL); run(10); engine.castFoe(Spell.ICE)
        run(20); shot("22_steam_on_me")
        run(200); refill()
        engine.castLocal(Spell.SHIELD, true); run(10); engine.castLocal(Spell.VORTEX, true)
        engine.castFoe(Spell.HEAL); run(10); engine.castFoe(Spell.SHIELD)
        run(30); shot("23_mirror_and_sanctuary")
        run(200); refill()
        engine.castLocal(Spell.ICE, true); run(10); engine.castLocal(Spell.LIGHTNING, true)
        run(80); shot("24_shatter")
        run(8); shot("25_shatter_later")
        run(200); refill(); engine.me.dualCooldown = 0f
        engine.castDualLocal(Spell.FIREBALL, Spell.LIGHTNING, true, true)
        run(8); shot("26_dual_cast")
        run(16); shot("27_dual_projectile")
    }

    /** Every new combo and triple: the cast moment and its lasting effect. */
    @Test
    fun allComboMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // The classic combos, every signature combo and triple, and one generated combo of each recipe.
        val sample = Combo.entries.filter { it.isClassic }.drop(5) + Combo.signatures.filter { !it.isClassic && it.recipe == Combo.Recipe.SIGNATURE } +
            Combo.pairs.filter { !it.isSignature }.groupBy { it.recipe }.values.map { it.first() } +
            Combo.pairs.filter { it.recipe == Combo.Recipe.AMBUSH }.take(2)
        for (c in sample) {
            val engine = DuelEngine(
                Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 60),
                Wizard("אלדרה", Difficulty.MEDIUM.robe, Difficulty.MEDIUM.glow, 30),
            )
            val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 60, false, {})
            fun run(frames: Int) = repeat(frames) { engine.me.mana = 100f; engine.me.maxMana = 160f; scene.update(1f / 60f, w, h) }
            fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, name) }
            run(280)
            engine.me.mana = 160f
            engine.me.hp = 22f
            // Something flying at me, for shields, blizzard, black hole and ice age.
            engine.foe.mana = 100f; engine.castFoe(Spell.FIREBALL)
            for ((i, sp) in c.spells.withIndex()) {
                if (i > 0) run(40)
                engine.me.mana = 160f
                engine.castLocal(sp, true)
            }
            val n = "c%03d_%s".format(c.ordinal, c.name.lowercase())
            run(10); shot("${n}_a")
            run(if (c.has(Spell.METEOR)) 80 else 45); shot("${n}_b")
        }
    }

    @Test
    fun trainingAndMenu() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val t = TrainingScene(context, CastingSetup(null, InputMode.TOUCH), 0xFF7FF3FF.toInt(), onResult = { _, _, _ -> })
        t.target = Spell.METEOR
        repeat(70) { t.update(1f / 60f, w, h) }
        t.draw(canvas, w, h); save(bmp, "10_training")
        t.dualLesson = true
        repeat(50) { t.update(1f / 60f, w, h) }
        canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
        t.draw(canvas, w, h); save(bmp, "12_dual_lesson")
        t.comboLesson = true
        repeat(50) { t.update(1f / 60f, w, h) }
        canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
        t.draw(canvas, w, h); save(bmp, "13_combo_lesson")
        val m = MenuScene(context)
        repeat(120) { m.update(1f / 60f, w, h) }
        m.draw(canvas, w, h); save(bmp, "11_menu_bg")
    }

    @Test
    fun gearSheet() {
        // Every hat, robe and staff on a wizard, one sheet per slot.
        val cell = 260
        fun sheet(name: String, n: Int, draw: (Canvas, Int, Float, Float) -> Unit) {
            val cols = 5
            val rows = (n + cols - 1) / cols
            val bmp = Bitmap.createBitmap(cell * cols, cell * rows, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(0xFF0A0614.toInt())
            for (i in 0 until n) draw(canvas, i, (i % cols) * cell + cell / 2f - 12f, (i / cols) * cell + cell / 2f + 20f)
            save(bmp, "gear_$name")
        }
        val robe = 0xFF5B2A9E.toInt()
        val glow = 0xFF7FF3FF.toInt()
        sheet("hats", Hat.entries.size) { c, i, x, y -> com.spellcast.duel.fx.WizardArt.draw(c, x, y, 1.1f, robe, glow, 1.3f, 0f, 0f, Gear(hat = Hat.entries[i])) }
        sheet("robes", RobeStyle.entries.size) { c, i, x, y -> com.spellcast.duel.fx.WizardArt.draw(c, x, y, 1.1f, robe, glow, 1.3f, 0f, 0f, Gear(robe = RobeStyle.entries[i])) }
        sheet("staffs", Staff.entries.size) { c, i, x, y -> com.spellcast.duel.fx.WizardArt.draw(c, x, y, 1.1f, robe, glow, 1.3f, 0f, 0f, Gear(staff = Staff.entries[i])) }
        // Every matching set worn whole (with its aura), at a moment where the runes are spread out.
        sheet("sets", GearSet.entries.size) { c, i, x, y ->
            val set = GearSet.entries[i]
            com.spellcast.duel.fx.WizardArt.draw(c, x, y, 1.1f, robe, glow, 2.1f, 0f, 0f, Gear(set.hat, set.robe, set.staff))
        }
    }

    @Test
    fun bossMoments() {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val only = System.getProperty("snap.bosses")?.split(",")?.filter { it.isNotBlank() }
        for (boss in Boss.entries.filter { only == null || it.name in only }) {
            val engine = DuelEngine(
                Wizard("גבריאל", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 10),
                Wizard(boss.hebrewName, boss.robe, boss.glow, 10),
            )
            val brain = BossBrain(engine, boss)
            val scene = DuelScene(context, engine, brain, CastingSetup(null, InputMode.TOUCH), 10, false, {})
            fun run(frames: Int) = repeat(frames) { engine.me.hp = 100f; engine.me.mana = 100f; scene.update(1f / 60f, w, h) }
            fun until(max: Int, cond: () -> Boolean): Boolean { repeat(max) { run(1); if (cond()) return true }; return false }
            fun shot(name: String) { canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); scene.draw(canvas, w, h); save(bmp, "b${boss.number}_$name") }
            run(200)
            when (boss) {
                Boss.FIRE_APPRENTICE -> {
                    until(600) { engine.foe.drawing != null && engine.foe.drawProgress > 0.6f }; shot("telegraph")
                    until(600) { engine.projectiles.any { it.from == Side.FOE && it.progress > 0.5f } }; shot("fireball")
                }
                Boss.ICE_WITCH -> {
                    until(3600) { engine.projectiles.count { it.from == Side.FOE } >= 3 }; run(8); shot("burst")
                }
                Boss.LIGHTNING_LORD -> {
                    until(1200) { brain.special == BossBrain.Special.BIG_STRIKE && brain.charge > 0.7f }; shot("big_strike_warning")
                    until(300) { engine.projectiles.any { it.kind == ShotKind.BIG_STRIKE && it.progress > 0.5f } }; shot("big_strike")
                }
                Boss.MIRROR_SPIRIT -> {
                    until(900) { brain.special == BossBrain.Special.MIRROR && brain.charge > 0.6f }; shot("mirror_warning")
                    until(300) { brain.mirrored > 1f }; shot("mirrored")
                }
                Boss.NECROMANCER -> {
                    until(900) { engine.projectiles.any { it.kind == ShotKind.SKULL && it.progress > 0.35f } }; shot("skulls")
                    engine.foe.hp = 150f
                    until(3600) { brain.special == BossBrain.Special.HEAL && brain.charge > 0.6f }; shot("ritual")
                }
                Boss.DRAGON -> {
                    run(30); shot("idle")
                    until(900) { brain.special == BossBrain.Special.BREATH && brain.charge > 0.75f }; shot("breath_charge")
                    until(200) { engine.projectiles.any { it.kind == ShotKind.BREATH && it.progress > 0.5f } }; shot("breath")
                    engine.foe.hp = engine.foe.maxHp * 0.6f
                    until(600) { brain.flying && brain.altitude > 0.95f }; run(30)
                    engine.me.cooldowns.fill(0f); engine.castLocal(Spell.FIREBALL, true)
                    until(200) { engine.projectiles.isEmpty() || engine.projectiles.all { it.from == Side.FOE } }; run(4); shot("flying_miss")
                    until(1200) { brain.special == BossBrain.Special.DIVE && brain.charge > 0.6f }; shot("dive")
                    engine.foe.hp = engine.foe.maxHp * 0.25f
                    run(150); shot("enraged")
                    engine.foe.hp = 3f
                    engine.me.cooldowns.fill(0f); engine.castLocal(Spell.LIGHTNING, true)
                    until(600) { engine.phase.value == Phase.OVER }; run(60); shot("victory_fireworks")
                }
                Boss.SHADOW_THIEF -> {
                    run(30); shot("idle")
                    until(900) { engine.projectiles.any { it.kind == ShotKind.DAGGER && it.progress > 0.5f } }; shot("dagger")
                    until(1200) { brain.special == BossBrain.Special.VANISH && brain.charge > 0.6f }; shot("vanish")
                }
                Boss.PUPPETEER -> {
                    run(30); shot("idle")
                    until(1200) { brain.visuals.strings > 2f }
                    engine.castLocal(Spell.FIREBALL, true); run(30); shot("strings")
                }
                Boss.ILLUSIONIST -> {
                    until(600) { brain.figures.size == 3 && brain.figures.any { it.real && it.shimmer > 0.7f } }; shot("copies")
                    engine.foe.shield = 0f
                    engine.castLocal(Spell.LIGHTNING, true, lane = brain.figures.first { !it.real }.lane)
                    until(120) { brain.figures.any { !it.alive && it.pop > 0.2f } }; shot("fake_pop")
                }
                Boss.VAMPIRE -> {
                    run(30); shot("idle")
                    until(1200) { brain.special == BossBrain.Special.BITE && brain.charge > 0.7f }; shot("bite")
                }
                Boss.BAT_KING -> {
                    run(30); shot("idle")
                    until(1200) { engine.projectiles.count { it.kind == ShotKind.BAT && it.progress > 0.3f } >= 3 }; shot("swarm")
                    until(400) { brain.visuals.bats >= 2 }; run(20); shot("latched")
                }
                Boss.SHADOW_LORD -> {
                    run(120); engine.castLocal(Spell.FIREBALL, true); run(30); shot("darkness")
                    engine.foe.hp = engine.foe.maxHp * 0.6f
                    until(600) { brain.figures.size == 3 && brain.figures.any { it.real && it.shimmer > 0.7f } }; run(10); shot("split")
                    engine.foe.hp = engine.foe.maxHp * 0.3f
                    until(1200) { brain.special == BossBrain.Special.GRAB && brain.charge > 0.75f }; shot("grab")
                }
                Boss.SNOW_GIANT -> {
                    until(1200) { brain.special == BossBrain.Special.AVALANCHE && brain.charge > 0.6f }; shot("avalanche_warning")
                    until(300) { engine.projectiles.any { it.kind == ShotKind.AVALANCHE && it.progress > 0.5f } }; shot("avalanche")
                    brain.visuals.stagger = 3f; run(20); shot("stagger")
                }
                Boss.STORM_SPIRIT -> {
                    until(1200) { brain.special == BossBrain.Special.GUST && brain.charge > 0.5f }; shot("gust_warning")
                    until(300) { kotlin.math.abs(brain.visuals.wind) > 0.8f }
                    engine.castLocal(Spell.FIREBALL, true); run(45); shot("wind")
                }
                Boss.FROST_WOLF -> {
                    until(1200) { engine.projectiles.count { it.kind == ShotKind.FANG } >= 2 }; shot("bites")
                    brain.visuals.chill = 5f; run(20); shot("chilled")
                }
                Boss.ICE_QUEEN -> {
                    engine.castLocal(Spell.LIGHTNING, true)
                    until(1200) { brain.special == BossBrain.Special.SEAL && brain.charge > 0.6f }; shot("seal_aim")
                    engine.sealSpell(Side.ME, Spell.FIREBALL, 8f); run(20); shot("sealed")
                }
                Boss.ICE_GOLEM -> {
                    run(30); shot("idle")
                    until(1200) { brain.special == BossBrain.Special.THAW && brain.charge > 0.5f }; shot("refreeze")
                }
                Boss.FROZEN_KRAKEN -> {
                    run(60); shot("tentacles")
                    until(900) { engine.projectiles.any { it.kind == ShotKind.TENTACLE && it.progress > 0.4f } }; shot("lash")
                    brain.visuals.tentacles.forEach { it.hp = 0f }; run(150); shot("body")
                }
                Boss.SAND_GUARDIAN -> {
                    until(1500) { brain.visuals.sand > 0.9f && engine.projectiles.any { it.from == Side.FOE && it.progress > 0.75f } }; shot("sandstorm")
                }
                Boss.MIRROR_DEMON -> {
                    engine.castLocal(Spell.FIREBALL, true); run(40); shot("memory")
                }
                Boss.TIME_WIZARD -> {
                    until(1200) { brain.special == BossBrain.Special.REWIND && brain.charge > 0.5f }; shot("rewind")
                }
                Boss.MUMMY -> {
                    run(30); shot("idle")
                    engine.foe.hp = 0.5f; engine.damageBoss(1f); run(40); shot("revived")
                }
                Boss.GIANT_SCORPION -> {
                    until(1200) { brain.special == BossBrain.Special.STING && brain.charge > 0.7f }; shot("sting_warning")
                    engine.poison(Side.ME, 2f); run(40); shot("poisoned")
                }
                Boss.PHARAOH -> {
                    until(1200) { engine.projectiles.any { it.kind == ShotKind.SUNBEAM && it.progress > 0.3f } }; shot("sunbeam")
                    engine.foe.hp = engine.foe.maxHp * 0.6f
                    until(1200) { brain.visuals.sand > 0.9f }; shot("sands")
                    engine.foe.hp = engine.foe.maxHp * 0.3f
                    until(1200) { brain.visuals.timeSlow > 0.9f }; run(10); shot("time_slow")
                }
                Boss.LAVA_DEMON -> {
                    run(30); shot("idle")
                    until(600) { brain.visuals.heat > 0.8f }; shot("lava")
                    until(1500) { brain.special == BossBrain.Special.ERUPTION && brain.charge > 0.7f }; shot("eruption")
                }
                Boss.TWINS -> {
                    run(30); shot("twins")
                    until(1200) { brain.special == BossBrain.Special.TWIN_STRIKE && brain.charge > 0.6f }; run(60)
                    until(200) { engine.projectiles.any { it.kind == ShotKind.TWIN && it.progress > 0.4f } }; shot("twin_strike")
                    val m = brain.mech as TwinsMech
                    engine.foe.hp -= m.hp[0]; m.hp[0] = 0f; run(60); shot("one_down")
                }
                Boss.SPELL_MIMIC -> {
                    engine.castLocal(Spell.ICE, true); run(20); engine.me.cooldowns.fill(0f); engine.castLocal(Spell.FIREBALL, true)
                    until(600) { engine.foe.drawing != null && engine.foe.drawProgress > 0.6f }; shot("copy")
                }
                Boss.BLIND_PROPHET -> {
                    repeat(3) { engine.me.cooldowns.fill(0f); engine.castLocal(Spell.FIREBALL, true); run(30) }
                    run(30); shot("foreseen")
                    until(1500) { brain.special == BossBrain.Special.VISION && brain.charge > 0.6f }; shot("vision")
                }
                Boss.DEATH_KNIGHT -> {
                    run(30); shot("idle")
                    until(1200) { brain.special == BossBrain.Special.DEATH_STRIKE && brain.charge > 0.7f }; shot("death_strike")
                    brain.visuals.crack = 3f; run(10); shot("cracked")
                }
                Boss.CHAOS_GOD -> {
                    run(30); shot("idle")
                    until(1500) { brain.flying && brain.altitude > 0.9f }; run(20); shot("flying")
                    engine.foe.hp = engine.foe.maxHp * 0.7f
                    until(900) { brain.figures.size == 3 && brain.figures.any { it.real && it.shimmer > 0.7f } }; run(30); shot("shadows")
                    engine.foe.hp = engine.foe.maxHp * 0.45f
                    run(90); shot("tentacles")
                    brain.visuals.tentacles.forEach { it.hp = 0f }
                    engine.foe.hp = engine.foe.maxHp * 0.2f
                    until(1500) { brain.visuals.timeSlow > 0.9f }; run(10); shot("time_slow")
                    engine.foe.hp = 1f; engine.damageBoss(2f)
                    run(90); shot("cinematic_a")
                    run(70); shot("cinematic_b")
                    run(120); shot("cinematic_c")
                }
                else -> {
                    // Chapters 6-9: the boss, its special's telegraph and its attack in flight.
                    run(30); shot("idle")
                    if (until(2400) { brain.special != null && brain.charge > 0.6f }) shot("special")
                    if (until(1200) { engine.projectiles.any { it.from == Side.FOE && it.progress > 0.45f } }) shot("attack")
                    if (boss.isFinal || boss.isMega) {
                        for ((i, m) in brain.phaseMarkers.withIndex()) {
                            engine.foe.hp = engine.foe.maxHp * (m - 0.05f)
                            run(240); shot("phase${i + 2}")
                        }
                    }
                }
            }
        }
    }
}
