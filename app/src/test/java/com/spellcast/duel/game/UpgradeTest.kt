package com.spellcast.duel.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "חנות הקסם": upgrade tracks, their caps, and what they do in a fight. */
class UpgradeTest {
    private fun wizard(name: String) = Wizard(name, 0xFF5B2A9E.toInt(), 0xFF7FF3FF.toInt(), 60)

    private fun fight(up: Map<Spell, Int> = emptyMap()): DuelEngine {
        val e = DuelEngine(wizard("me"), wizard("foe"))
        e.me.upgrades = UpgradeSet(up)
        while (e.phase.value != Phase.FIGHT) e.update(0.1f)
        e.me.mana = 100f; e.foe.mana = 100f
        e.events.clear()
        return e
    }

    private fun DuelEngine.run(seconds: Float) = repeat((seconds * 60).toInt()) { update(1f / 60f) }

    @Test
    fun upgradesHaveNoLimitAndDiminishingReturns() {
        // The curve: cap × (1 − 0.9^level).
        val f = Spell.FIREBALL
        assertEquals(0.04f, SpellUpgrades.bonus(f, 1).main, 0.0005f)
        assertEquals(0.164f, SpellUpgrades.bonus(f, 5).main, 0.0005f)
        assertEquals(0.261f, SpellUpgrades.bonus(f, 10).main, 0.0005f)
        assertEquals(0.351f, SpellUpgrades.bonus(f, 20).main, 0.0005f)
        assertEquals(0.041f, SpellUpgrades.bonus(f, 5).mana, 0.0005f)
        for (s in Spell.entries) {
            var prevGain = Float.MAX_VALUE
            var prev = SpellUpgrades.bonus(s, 0)
            for (lv in 1..200) {
                val b = SpellUpgrades.bonus(s, lv)
                val gain = b.main - prev.main
                // Every level helps, a little less than the one before, and the cap is never reached.
                assertTrue("$s $lv", gain > 0f || lv > 100)
                assertTrue("$s $lv", gain <= prevGain + 1e-6f)
                assertTrue("$s $lv", b.main < SpellUpgrades.MAIN_CAP + 1e-6f)
                assertTrue("$s $lv", b.mana <= SpellUpgrades.MANA_CAP && b.cooldown <= SpellUpgrades.COOLDOWN_CAP_NO_MANA)
                // In total never more than about +60% power.
                assertTrue("$s $lv", b.main + b.mana + b.cooldown <= 0.6f + 1e-6f)
                prevGain = gain; prev = b
            }
            assertTrue(SpellUpgrades.summary(s, 7).isNotBlank())
            assertTrue(SpellUpgrades.nextGain(s, 7).isNotBlank())
            if (s.role != Role.ATTACK) assertEquals(1f, UpgradeSet(mapOf(s to 30)).damageK(s))
        }
        // Nova needs a full bar: no mana bonus, a bigger cooldown cut instead.
        assertEquals(0f, SpellUpgrades.bonus(Spell.NOVA, 10).mana)
        assertEquals(0.2f * SpellUpgrades.progress(10), SpellUpgrades.bonus(Spell.NOVA, 10).cooldown, 1e-5f)

        // Costs grow by 30% a level, and stay sane at absurd levels.
        assertEquals(listOf(100, 130, 170, 220, 290), (0 until 5).map { SpellUpgrades.cost(it) })
        assertEquals(910, SpellUpgrades.spent(5))
        assertEquals(4270, SpellUpgrades.spent(10))
        for (lv in 1..120) assertTrue(SpellUpgrades.cost(lv) >= SpellUpgrades.cost(lv - 1))
        assertTrue(SpellUpgrades.cost(500) > 0)
        assertTrue(SpellUpgrades.spent(500) > 0)
        // Level 20 in one spell takes more points than all the XP to level 60.
        assertTrue(SpellUpgrades.spent(20) > com.spellcast.duel.data.Progression.totalXpForLevel(60))

        assertEquals("ללא שדרוגים", SpellUpgrades.summary(Spell.FIREBALL, 0))
        // Round trip, with levels above the old limit of 5.
        val set = UpgradeSet(mapOf(Spell.FIREBALL to 3, Spell.SHIELD to 27, Spell.HEAL to 0))
        assertEquals(set, UpgradeSet(UpgradeSet.decode(set.encode())))
        assertEquals(mapOf(Spell.FIREBALL to 3, Spell.SHIELD to 27), set.levels)
        assertEquals(30, set.totalLevel)
    }

    @Test
    fun upgradesChangeTheFightAndCombosGetHalf() {
        val b5 = SpellUpgrades.bonus(Spell.FIREBALL, 5)
        // Fireball level 5: +16.4% damage, 4.1% cheaper, 4.1% shorter cooldown.
        val e = fight(mapOf(Spell.FIREBALL to 5))
        e.castLocal(Spell.FIREBALL, true)
        assertEquals(100f - 20f * b5.manaK, e.me.mana, 0.01f)
        assertEquals(0.8f * b5.cooldownK, e.me.cooldowns[Spell.FIREBALL.id], 0.01f)
        e.run(1.6f)
        assertEquals(100f - 14f * b5.powerK, e.foe.hp, 0.05f)

        // Shield level 5 lasts 16.4% longer; without upgrades 2 s.
        val s = fight(mapOf(Spell.SHIELD to 5))
        s.castLocal(Spell.SHIELD, true)
        assertEquals(2f * b5.powerK, s.me.shield, 0.01f)
        val plain = fight()
        plain.castLocal(Spell.SHIELD, true)
        assertEquals(2f, plain.me.shield, 0.01f)

        // Heal level 3: +10.8%.
        val h = fight(mapOf(Spell.HEAL to 3))
        h.me.hp = 50f
        h.castLocal(Spell.HEAL, true)
        assertEquals(50f + 16f * 1.1084f, h.me.hp, 0.05f)

        // Combos: half of the average bonus of their spells.
        val set = UpgradeSet(mapOf(Spell.FIREBALL to 5, Spell.ICE to 5))
        assertEquals(1f + b5.main * 0.5f, set.comboK(Combo.of(Spell.FIREBALL, Spell.ICE)!!), 0.001f)
        assertEquals(1f + b5.main / 2f * 0.5f, set.comboK(Combo.of(Spell.FIREBALL, Spell.SHIELD)!!), 0.001f)
        assertEquals(1f, UpgradeSet.NONE.comboK(Combo.STEAM), 0f)

        // Stone Wall keeps 2 charges with upgrades (only a dual cast gives a third).
        val w = fight(mapOf(Spell.STONE_WALL to 5))
        w.castLocal(Spell.STONE_WALL, true)
        assertEquals(Spell.WALL_CHARGES, w.me.wallCharges)
        assertEquals(Spell.WALL_TIME * b5.powerK, w.me.wall, 0.01f)
    }
}
