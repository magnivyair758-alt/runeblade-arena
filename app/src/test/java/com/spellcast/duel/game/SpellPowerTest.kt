package com.spellcast.duel.game

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** Every player plays by the same rules: a wizard's name never changes a spell; only upgrades do. */
class SpellPowerTest {
    @After fun reset() { GameRandom.source = Random.Default }

    /** Casts [spell] as [name] and records both wizards' health and mana over the next seconds. */
    private fun castAs(name: String, spell: Spell): List<String> {
        GameRandom.source = Random(1)
        val e = DuelEngine(Wizard(name, 0, 0, 60), Wizard("Foe", 0, 0, 60))
        while (e.phase.value != Phase.FIGHT) e.update(0.1f)
        e.me.maxMana = 200f; e.me.mana = 100f; e.me.hp = 50f
        e.castLocal(spell, true)
        return List(150) { e.update(1f / 30f); "${e.me.hp},${e.me.mana},${e.foe.hp},${e.foe.mana},${e.projectiles.size}" }
    }

    @Test
    fun theNameChangesNothing() {
        for (name in listOf("גבריא555", "  גבריא555 ", "Tester", "")) {
            assertEquals(1f, Wizard(name, 0, 0, 1).power.fx)
            for (spell in Spell.entries) assertEquals("$spell as '$name'", castAs("Plain", spell), castAs(name, spell))
        }
    }

    @Test
    fun onlyUpgradesMultiply() {
        val ups = UpgradeSet(mapOf(Spell.FIREBALL to 10))
        val p = SpellPower(ups)
        assertEquals(ups.damageK(Spell.FIREBALL), p.damage(Spell.FIREBALL), 1e-5f)
        assertEquals(ups.manaK(Spell.FIREBALL), p.mana(Spell.FIREBALL), 1e-5f)
        val c = Combo.of(Spell.FIREBALL, Spell.ICE)!!
        assertEquals(ups.comboK(c), p.combo(c), 1e-5f)
        assertEquals(1f, SpellPower.NONE.damage(Spell.FIREBALL))
    }
}
