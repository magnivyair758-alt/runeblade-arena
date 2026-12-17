package com.spellcast.duel.ui

import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.data.PersonalShapes
import com.spellcast.duel.data.Profile
import com.spellcast.duel.data.Progression
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.BossBrain
import com.spellcast.duel.game.CastingSetup
import com.spellcast.duel.game.DuelEngine
import com.spellcast.duel.game.DuelScene
import com.spellcast.duel.game.Phase
import com.spellcast.duel.game.Spell
import com.spellcast.duel.game.Wizard
import com.spellcast.duel.data.InputMode
import com.spellcast.duel.recognition.DollarRecognizer
import com.spellcast.duel.recognition.Precision
import com.spellcast.duel.recognition.SpellRecognizer
import com.spellcast.duel.recognition.SpellTemplates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The loadout is enforced in battle: the scene listens only for the 7 equipped spells (in every
 * mode, boss fights included), shapes of other spells never cast, and the loadout survives a
 * save and load through DataStore.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LoadoutEnforcementTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val loadout = listOf(Spell.FIREBALL, Spell.STONE_WALL, Spell.CURSE, Spell.NOVA, Spell.BUBBLE, Spell.POISON_CLOUD, Spell.THORNS)
    private val maxLevel = Profile(xp = Progression.totalXpForLevel(60))

    private fun stroke(scene: DuelScene, spell: Spell, w: Int, h: Int) {
        val pts = DollarRecognizer.resample(SpellTemplates.canonical(spell), 40)
        val t0 = SystemClock.uptimeMillis()
        val size = 320f
        fun ev(action: Int, i: Int) = MotionEvent.obtain(t0, t0 + i * 16L, action,
            w / 2f + (pts[i].x - 0.5f) * size, h * 0.6f + (pts[i].y - 0.5f) * size, 0)
        scene.onTouch(ev(MotionEvent.ACTION_DOWN, 0))
        for (i in 1 until pts.size) scene.onTouch(ev(MotionEvent.ACTION_MOVE, i))
        scene.onTouch(ev(MotionEvent.ACTION_UP, pts.size - 1))
    }

    @Test
    fun onlyEquippedSpellsAreRecognizedAndCast() {
        val engine = DuelEngine(Wizard("אני", 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 60), Wizard("יריב", 0xFF333333.toInt(), 0xFFFFFFFF.toInt(), 60))
        val casts = ArrayList<Spell?>()
        val scene = DuelScene(context, engine, null, CastingSetup(null, InputMode.TOUCH), 60, debug = false, onCastAttempt = { casts.add(it) })
            .apply { activeSpells = loadout }
        val w = 540
        val h = 1170
        var frame = 0
        while (engine.phase.value != Phase.FIGHT && frame < 600) { scene.update(1f / 60f, w, h); frame++ }
        // A first scribble wakes the input up.
        stroke(scene, Spell.HEAL, w, h)
        repeat(30) { scene.update(1f / 60f, w, h) }
        val castBy = HashMap<Spell, Spell?>()
        for (s in Spell.entries) {
            engine.me.mana = 100f
            casts.clear()
            stroke(scene, s, w, h)
            castBy[s] = casts.lastOrNull()
            repeat(90) { scene.update(1f / 60f, w, h) }
            engine.me.hp = engine.me.maxHp
            engine.foe.hp = engine.foe.maxHp
        }
        for ((drawn, got) in castBy) {
            assertTrue("$drawn was cast as $got, which isn't equipped", got == null || got in loadout)
            if (drawn !in loadout) assertTrue("$drawn isn't equipped but was cast", got != drawn)
        }
        // Every equipped spell's own shape works.
        for (s in loadout) assertEquals("equipped $s should cast: $castBy", s, castBy[s])
        // Bosses that demand spells only see the equipped ones.
        assertEquals(loadout, engine.playerSpells)
    }

    @Test
    fun everyModeFightsWithTheSavedLoadout() {
        val profile = maxLevel.copy(loadouts = listOf(loadout.map { it.id }), activeLoadout = 0)
        assertEquals(loadout, profile.equipped)
        val engine = DuelEngine(Wizard("אני", 0, 0, 60), Wizard("בוס", 0, 0, 60))
        val casting = CastingSetup(null, InputMode.TOUCH)
        // A duel, and a boss fight (which used to add the classic spells on top).
        val duel = duelScene(context, engine, null, casting, profile, null)
        assertEquals(loadout, duel.activeSpells)
        val bossEngine = DuelEngine(Wizard("אני", 0, 0, 60), Wizard("בוס", 0, 0, 60))
        val boss = duelScene(context, bossEngine, BossBrain(bossEngine, Boss.DRAGON), casting, profile, null)
        assertEquals(loadout, boss.activeSpells)
        assertEquals(loadout, bossEngine.playerSpells)
    }

    @Test
    fun loadoutPrecisionAndPersonalShapesSurviveSaveAndLoad() = runBlocking {
        AppGraph.init(context)
        val repo = AppGraph.repo
        repo.addXp(Progression.totalXpForLevel(60))
        repo.saveLoadout(1, loadout, "אש ואבן")
        repo.setActiveLoadout(1)
        repo.setPrecision(Precision.NORMAL)
        val drawn = DollarRecognizer.resample(SpellTemplates.canonical(Spell.FIREBALL), 50).map { com.spellcast.duel.recognition.Pt(100f + it.x * 300f, 200f + it.y * 250f) }
        repeat(PersonalShapes.MAX_PER_SPELL + 2) { repo.addCustomShape(Spell.FIREBALL, drawn) }
        val p = repo.profile.first()
        assertEquals(1, p.activeLoadout)
        assertEquals(loadout, p.equipped)
        assertEquals("אש ואבן", p.loadoutName(1))
        assertEquals(Precision.NORMAL, p.precision)
        val mine = p.customShapes[Spell.FIREBALL].orEmpty()
        assertEquals(PersonalShapes.MAX_PER_SPELL, mine.size)
        // Normalized into the unit square, proportions kept.
        assertTrue(mine.all { s -> s.all { it.x in 0f..1f && it.y in 0f..1f } })
        // The recognizer takes the personal shapes as extra templates.
        SpellRecognizer.setPersonal(p.customShapes)
        val before = SpellTemplates.bySpell.getValue(Spell.FIREBALL).size
        assertEquals(before + PersonalShapes.MAX_PER_SPELL, SpellRecognizer.templatesOf(Spell.FIREBALL).size)
        repo.clearCustomShapes(Spell.FIREBALL)
        assertTrue(repo.profile.first().customShapes.isEmpty())
        SpellRecognizer.setPersonal(emptyMap())
    }

    @Test
    fun personalShapesRoundTripAsText() {
        val shape = PersonalShapes.normalize(DollarRecognizer.resample(SpellTemplates.canonical(Spell.METEOR), 60))
        val text = PersonalShapes.encode(mapOf(Spell.METEOR to listOf(shape, shape)))
        val back = PersonalShapes.decode(text)
        assertEquals(2, back.getValue(Spell.METEOR).size)
        val a = back.getValue(Spell.METEOR)[0]
        for (i in shape.indices) {
            assertEquals(shape[i].x, a[i].x, 0.002f)
            assertEquals(shape[i].y, a[i].y, 0.002f)
        }
        assertTrue(PersonalShapes.decode("garbage\n99:1,2\n0:").isEmpty())
    }
}
