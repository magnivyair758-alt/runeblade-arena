package com.spellcast.duel.game

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/**
 * Simulates a human-ish player against every boss and checks that fights last roughly 1-3
 * minutes and that difficulty ramps up. The simulated player casts every 1.4-2.4 s (85% of
 * shapes recognized), shields about half the normal attacks and most telegraphed big attacks,
 * mostly respects the boss mechanics (waits out the mirror, uses lightning vs the flying
 * dragon, aims at skulls) and heals when low.
 */
class BossBalanceTest {
    @org.junit.After fun resetRandom() { GameRandom.source = Random.Default }

    data class Result(val won: Boolean, val seconds: Float, val bossLeft: Float = 0f, val phase: Int = 1)

    private fun fight(
        boss: Boss, seed: Int, skill: Float = 1f, difficulty: BossDifficulty = BossDifficulty.NORMAL,
        upgrades: UpgradeSet = UpgradeSet.NONE,
    ): Result {
        GameRandom.source = Random(seed * 7919 + 1)
        val level = maxOf(4, boss.spellLevel)
        val engine = DuelEngine(Wizard("me", 0, 0, level), Wizard(boss.hebrewName, boss.robe, boss.glow, 10))
        engine.me.upgrades = upgrades
        val brain = BossBrain(engine, boss, difficulty)
        val rnd = Random(seed)
        val trace = System.getProperty("bossBalance.trace") == boss.name && (seed == 17 + boss.ordinal || seed == boss.ordinal)
        var t = 0f
        var fightT = 0f
        var next = 1.5f
        val seen = HashSet<Int>()
        val pendingShield = ArrayList<Pair<Float, Int>>()
        var reactedSpecial: Any? = null
        var chain: Spell? = null
        fun cast(s: Spell, target: Int = -1, aim: Float? = null) {
            if (rnd.nextFloat() > 0.85f) return // not recognized
            // With copies on screen: aim at the shimmering one when it shows, else guess.
            val alive = brain.figures.filter { it.alive }
            val tentacles = brain.visuals.tentacles.filter { it.alive }
            val mech = brain.mech
            val targets = mech?.laneTargets.orEmpty().filter { it.alive }
            val best = mech?.bestLane()
            val lane = when {
                aim != null -> aim
                best != null -> if (rnd.nextFloat() < 0.85f * skill) best else -best
                targets.isNotEmpty() -> if (rnd.nextFloat() < 0.7f * skill) targets[rnd.nextInt(targets.size)].lane else 0f
                tentacles.isNotEmpty() -> if (rnd.nextFloat() < 0.85f * skill) tentacles[rnd.nextInt(tentacles.size)].lane else 0f
                alive.isEmpty() -> 0f
                alive.any { it.real && it.shimmer > 0.5f } && rnd.nextFloat() < 0.9f * skill -> brain.realLane
                rnd.nextFloat() < 0.35f * skill -> brain.realLane // remembers where it was
                else -> alive[rnd.nextInt(alive.size)].lane
            }
            engine.castLocal(s, level >= s.unlockLevel, target, lane)
        }
        while (engine.phase.value != Phase.OVER && t < 900f) {
            val dt = 1f / 30f
            t += dt
            if (engine.phase.value == Phase.FIGHT) {
                fightT += dt
                // Normal projectiles: shield about half of them, after a reaction delay.
                for (p in engine.incoming(Side.ME)) {
                    if (p.id in seen) continue
                    // Hidden in a sandstorm: noticed only once it shows.
                    if ((brain.mech?.shotAlpha(p) ?: 1f) < 0.5f) continue
                    seen.add(p.id)
                    val left = p.duration - p.t
                    if (boss == Boss.SNOW_GIANT && (p.kind == ShotKind.BOULDER || p.kind == ShotKind.AVALANCHE)) {
                        // Waits for the last moment (perfect) most of the time, sometimes too early.
                        if (rnd.nextFloat() < 0.85f * skill) pendingShield.add(t + (left - 0.2f - rnd.nextFloat() * 1.4f).coerceAtLeast(0f) to p.id)
                        continue
                    }
                    val chance = if (p.signature) 0.7f * skill else when (p.kind) {
                        ShotKind.NORMAL, ShotKind.DAGGER, ShotKind.SHADOW, ShotKind.SAND, ShotKind.TENTACLE, ShotKind.BOULDER, ShotKind.FROST_ORB,
                        ShotKind.LAVA, ShotKind.SCYTHE, ShotKind.CHAOS -> 0.45f
                        ShotKind.FANG -> 0.3f
                        ShotKind.BAT -> 0.25f
                        ShotKind.SKULL -> 0.2f
                        else -> if (p.kind >= ShotKind.THORN) 0.45f else 0f // older special shots: from the telegraph below
                    } * (if (p.signature) 1f else skill)
                    // A spell that only shows up close is answered in a hurry.
                    val react = if (p.progress > 0.5f) 0.25f + rnd.nextFloat() * 0.35f else 0.5f + rnd.nextFloat() * 0.5f
                    if (rnd.nextFloat() < chance && react < left + 0.1f) pendingShield.add(t + react.coerceAtMost(left - 0.1f) to p.id)
                }
                val due = pendingShield.filter { it.first <= t }
                pendingShield.removeAll(due)
                for ((_, id) in due) {
                    val p = engine.projectiles.firstOrNull { it.id == id } ?: continue
                    if (p.duration - p.t < Spell.SHIELD_DURATION && engine.me.shield <= 0f) engine.castLocal(Spell.SHIELD, true)
                    else if (engine.me.shield <= 0f) pendingShield.add(t + 0.3f to id)
                }
                // Telegraphed attacks: shield near the end of the charge most of the time.
                val sp = brain.special
                val quiet = setOf(BossBrain.Special.MIRROR, BossBrain.Special.HEAL, BossBrain.Special.TAKEOFF, BossBrain.Special.SPLIT,
                    BossBrain.Special.PUPPET, BossBrain.Special.SWARM, BossBrain.Special.GRAB, BossBrain.Special.VANISH,
                    BossBrain.Special.AVALANCHE, BossBrain.Special.GUST, BossBrain.Special.HOWL, BossBrain.Special.THAW,
                    BossBrain.Special.SANDSTORM, BossBrain.Special.REWIND, BossBrain.Special.TIME_SLOW)
                if (sp != null && sp !in quiet && !sp.quiet &&
                    brain.charge > 0.75f && reactedSpecial !== brain.warning) {
                    reactedSpecial = brain.warning
                    if (rnd.nextFloat() < 0.7f * skill) engine.castLocal(Spell.SHIELD, true)
                }
                val mirrorDanger = brain.mirrored > 0f || (sp == BossBrain.Special.MIRROR && brain.charge > 0.4f) ||
                    brain.visuals.strings > 0f || sp == BossBrain.Special.GRAB
                if (t > next) {
                    next = t + 1.4f + rnd.nextFloat()
                    if (mirrorDanger && rnd.nextFloat() < 0.75f * skill) continue
                    run turn@{
                    val mech = brain.mech
                    if (mech != null && mech.holdFire() && rnd.nextFloat() < 0.7f * skill) { next = t + 0.3f + rnd.nextFloat() * 0.3f; return@turn }
                    val counter = mech?.counterSpell()?.takeIf { !engine.me.isSealed(it) && rnd.nextFloat() < 0.6f * skill }
                    if (counter != null) {
                        if (counter == Spell.SHIELD) engine.castLocal(Spell.SHIELD, true) else cast(counter)
                        return@turn
                    }
                    val skull = engine.projectiles.firstOrNull { it.kind == ShotKind.SKULL }
                    val wind = brain.visuals.wind
                    val avoid = brain.mech?.avoid().orEmpty()
                    val usable = listOf(Spell.FIREBALL, Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING).filter { !engine.me.isSealed(it) }
                        .let { l -> if (rnd.nextFloat() < 0.85f * skill) l.filter { it !in avoid }.ifEmpty { l } else l }
                        .let { l -> if (rnd.nextFloat() < 0.85f * skill) l.filter { it !in brain.visuals.mirrorSpells && it != brain.visuals.foreseen }.ifEmpty { l } else l }
                    // Hot lava: cast again soon to cool it down.
                    if (brain.visuals.heat > 0.3f && rnd.nextFloat() < 0.7f * skill) next = t + 0.7f + rnd.nextFloat() * 0.5f
                    // Against armor: follow up quickly with a different spell to make a combo.
                    val follow = chain
                    chain = null
                    val stopClock = (sp == BossBrain.Special.REWIND || brain.visuals.timeSlow > 0.5f) && rnd.nextFloat() < 0.7f * skill
                    if (follow != null) cast(usable.filter { it != follow }.ifEmpty { usable }.let { it[rnd.nextInt(it.size)] }) else
                    when {
                        engine.me.hp < 40f && rnd.nextFloat() < 0.5f -> cast(Spell.HEAL)
                        engine.me.poison > 0f && engine.me.hp < 85f && rnd.nextFloat() < 0.45f * skill -> cast(Spell.HEAL)
                        stopClock && Spell.ICE in usable -> cast(Spell.ICE)
                        abs(wind) > 0.5f && rnd.nextFloat() < 0.5f * skill -> cast(Spell.LIGHTNING)
                        abs(wind) > 0.5f && rnd.nextFloat() < 0.7f * skill ->
                            cast(Spell.FIREBALL, aim = -wind * StormSpiritMech.WIND_SPEED * Spell.FIREBALL.travelTime + (rnd.nextFloat() - 0.5f) * 0.5f)
                        boss == Boss.FROST_WOLF && brain.visuals.chill <= 0f && rnd.nextFloat() < 0.5f * skill -> cast(Spell.ICE)
                        boss == Boss.ICE_GOLEM && rnd.nextFloat() < 0.75f * skill -> cast(Spell.FIREBALL)
                        brain.visuals.bats > 0 && rnd.nextFloat() < 0.6f * skill -> cast(Spell.LIGHTNING)
                        boss == Boss.VAMPIRE && rnd.nextFloat() < 0.6f * skill -> cast(Spell.FIREBALL)
                        skull != null && rnd.nextFloat() < 0.6f * skill -> cast(Spell.FIREBALL, skull.id)
                        brain.flying && rnd.nextFloat() < 0.75f * skill -> cast(Spell.LIGHTNING)
                        else -> {
                            val s = usable[rnd.nextInt(usable.size)]
                            cast(s)
                            val combos = boss == Boss.DEATH_KNIGHT || (boss == Boss.THE_VOID && brain.phase == 1) || brain.mech?.wantsCombos() == true
                            if (combos && rnd.nextFloat() < 0.7f * skill) { chain = s; next = t + 0.6f + rnd.nextFloat() * 0.6f }
                        }
                    }
                    }
                }
            }
            if (trace && (t * 30).toInt() % 150 == 0) println("TRACE t=${t.toInt()} sp=${brain.special} cur=${(brain.mech as? MegaMech)?.current} me=${engine.me.hp.toInt()} mana=${engine.me.mana.toInt()} slow=${engine.me.slow} boss=${engine.foe.hp.toInt()} phase=${brain.phase} tent=${brain.visuals.tentacles.map { it.hp.toInt() }} tg=${brain.mech?.laneTargets?.map { it.hp.toInt() }} fig=${brain.figures.size} poison=${engine.me.poison > 0f}")
            engine.update(dt); brain.update(dt)
            for (e in engine.events) if (trace && e is GameEvent.Impact && e.target == Side.ME && e.damage > 0f) println("TRACE   hit ${e.p.kind} ${e.p.spell} ${e.outcome} ${e.damage}")
            engine.events.clear()
        }
        return Result(engine.winner.value == Side.ME, fightT, engine.foe.hp / engine.foe.maxHp, brain.phase)
    }

    @Test
    fun fightsLastOneToThreeMinutesAndRampUp() {
        // -DbossBalance.noSig=1 compares with the bosses' signature attacks turned off.
        BossBrain.signaturesOn = System.getProperty("bossBalance.noSig") == null
        val rates = ArrayList<Float>()
        val checks = ArrayList<() -> Unit>()
        val only = System.getProperty("bossBalance.only")?.split(",")?.toSet()
        for (boss in Boss.campaign) {
            if (only != null && boss.name !in only) { rates.add(rates.lastOrNull() ?: 1f); continue }
            val games = 40
            val results = (0 until games).map { fight(boss, it * 17 + boss.ordinal) }
            val wins = results.count { it.won }
            val sorted = results.map { it.seconds }.sorted()
            val median = sorted[games / 2]
            val winMedian = results.filter { it.won }.map { it.seconds }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
            println("BOSS ${boss.number} ${boss.name}: player wins $wins/$games, median fight ${median.toInt()} s, median win ${winMedian.toInt()} s")
            rates.add(wins / games.toFloat())
            checks.add {
                assertTrue("${boss.name} fight too short: $median", median >= 45f)
                assertTrue("${boss.name} fight too long: $median", median <= 200f)
                assertTrue("${boss.name} too hard: $wins/$games", wins >= games * 0.2f)
            }
        }
        checks.forEach { it() }
        if (only != null) return
        assertTrue("the first boss should be the easiest", rates.first() >= rates.max() - 0.05f)
        for (c in Chapter.entries) {
            val bs = c.bosses
            if (bs.size < 2) continue
            assertTrue("${c.name}: the final should be harder than the first boss", rates[bs.last().ordinal] < rates[bs.first().ordinal])
        }
        // Each chapter starts no easier than the last one's start (a smooth ramp). With 40 games a
        // win rate wobbles by about 0.08 between runs, so two of them need a margin of 0.15.
        val firsts = Chapter.entries.mapNotNull { it.bosses.firstOrNull() }.map { rates[it.ordinal] }
        for (i in 1 until firsts.size) assertTrue("chapter ${i + 1} should start harder than chapter $i", firsts[i] <= firsts[i - 1] + 0.15f)
    }

    @Test
    fun easyModeIsEasier() {
        for (boss in listOf(Boss.DRAGON, Boss.SHADOW_LORD)) {
            val normal = (0 until 20).count { fight(boss, it * 31).won }
            val easy = (0 until 20).count { fight(boss, it * 31, difficulty = BossDifficulty.EASY).won }
            println("EASY ${boss.name}: normal $normal/20, easy $easy/20")
            assertTrue("${boss.name}: easy mode should win more", easy > normal)
        }
    }

    /**
     * The campaign is balanced without upgrades (see [fightsLastOneToThreeMinutesAndRampUp]); Hard
     * Mode assumes some: it is clearly harder than normal without them, and they clearly help.
     */
    @Test
    fun hardModeAssumesSomeUpgrades() {
        // A moderate amount: 25 levels over the five spells the simulated player uses.
        val some = spread(25)
        val boss = Boss.ICE_WITCH
        val normal = (0 until 20).count { fight(boss, it * 37).won }
        val hardBare = (0 until 20).count { fight(boss, it * 37, difficulty = BossDifficulty.HARD).won }
        val hardUp = (0 until 20).count { fight(boss, it * 37, difficulty = BossDifficulty.HARD, upgrades = some).won }
        println("HARD ${boss.name}: normal $normal/20, hard $hardBare/20, hard with upgrades $hardUp/20")
        assertTrue("Hard Mode without upgrades should be harder", hardBare < normal)
        assertTrue("upgrades should clearly help in Hard Mode", hardUp >= hardBare + 4)
        // A chapter final with upgrades: normal mode gets clearly easier.
        val finalBare = (0 until 20).count { fight(Boss.SHADOW_LORD, it * 37).won }
        val finalUp = (0 until 20).count { fight(Boss.SHADOW_LORD, it * 37, upgrades = some).won }
        println("UPGRADES SHADOW_LORD: $finalBare/20 -> $finalUp/20")
        assertTrue("upgrades should help against a final", finalUp > finalBare)
    }

    /** Mega bosses: 15-25% wins without upgrades, 3-6 minute fights (a margin for the 20-game wobble). */
    @Test
    fun megaBossesAreHardButWinnable() {
        val only = System.getProperty("bossBalance.only")?.split(",")?.toSet()
        val checks = ArrayList<() -> Unit>()
        for (boss in Boss.megas) {
            if (only != null && boss.name !in only) continue
            val games = 30
            val results = (0 until games).map { fight(boss, it * 13 + boss.ordinal) }
            val wins = results.count { it.won }
            val median = results.map { it.seconds }.sorted()[games / 2]
            val winMedian = results.filter { it.won }.map { it.seconds }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
            val left = results.filter { !it.won }.map { it.bossLeft }.average()
            val phases = results.groupingBy { it.phase }.eachCount().toSortedMap()
            println("MEGA ${boss.name}: player wins $wins/$games, median fight ${median.toInt()} s, median win ${winMedian.toInt()} s, boss left ${"%.2f".format(left)}, phases $phases")
            checks.add {
                assertTrue("${boss.name} too easy: $wins/$games", wins <= games * 0.32f)
                assertTrue("${boss.name} too hard: $wins/$games", wins >= games * 0.1f)
                assertTrue("${boss.name} fight too short: $median", median >= 150f)
                assertTrue("${boss.name} fight too long: $median", median <= 400f)
            }
        }
        checks.forEach { it() }
    }

    /**
     * Upgrades spread over the five spells the simulated player uses (fireball, ice, lightning,
     * shield, heal), [total] levels in all.
     */
    private fun spread(total: Int): UpgradeSet {
        val used = listOf(Spell.FIREBALL, Spell.ICE, Spell.LIGHTNING, Spell.SHIELD, Spell.HEAL)
        return UpgradeSet(used.withIndex().associate { (i, s) -> s to total / used.size + if (i < total % used.size) 1 else 0 })
    }

    private fun wins(boss: Boss, games: Int, total: Int, difficulty: BossDifficulty = BossDifficulty.NORMAL, skill: Float = 1f) =
        (0 until games).count { fight(boss, it * 23 + boss.ordinal, skill, difficulty, spread(total)).won }

    /**
     * The campaign at 0, 10, 25, 50 and 100 total upgrade levels: upgrades always help, but even a
     * heavily upgraded wizard still has to play well against chapter finals, Hard Mode and the
     * mega bosses, and those two expect a moderate amount of upgrades.
     */
    @Test
    fun upgradeLevelsHelpButNeverTrivialize() {
        val levels = listOf(0, 10, 25, 50, 100)
        val only = System.getProperty("bossBalance.only")?.split(",")?.toSet()
        System.getProperty("bossBalance.adapt")?.split(",")?.let { BossBrain.ADAPT_HP = it[0].toFloat(); BossBrain.ADAPT_DAMAGE = it[1].toFloat() }
        val checks = ArrayList<() -> Unit>()
        val games = 20
        fun row(label: String, boss: Boss, difficulty: BossDifficulty, skill: Float = 1f): List<Int> {
            val r = levels.map { wins(boss, games, it, difficulty, skill) }
            println("SWEEP $label ${boss.name}: " + levels.zip(r).joinToString("  ") { (l, w) -> "$l→$w/$games" })
            return r
        }
        for (c in Chapter.entries) {
            val final = c.bosses.lastOrNull() ?: continue
            if (only != null && final.name !in only) continue
            val r = row("FINAL", final, BossDifficulty.NORMAL)
            val sloppy = wins(final, games, 100, skill = 0.6f)
            println("SWEEP SLOPPY ${final.name}: 100→$sloppy/$games")
            checks.add {
                assertTrue("${final.name}: upgrades should help ($r)", r[3] > r[0])
                assertTrue("${final.name}: 100 levels must not make it trivial ($r)", r[4] <= games * 0.9f)
                assertTrue("${final.name}: careless play with 100 levels still loses sometimes ($sloppy)", sloppy <= games * 0.85f)
            }
        }
        for (boss in listOf(Boss.ICE_WITCH, Chapter.entries[4].bosses[1])) {
            if (only != null && boss.name !in only) continue
            val r = row("HARD", boss, BossDifficulty.HARD)
            checks.add {
                assertTrue("${boss.name} Hard Mode expects upgrades ($r)", r[2] >= r[0] + 3)
                assertTrue("${boss.name} Hard Mode with 25 levels is winnable ($r)", r[2] >= games * 0.25f)
                assertTrue("${boss.name} Hard Mode stays hard with 100 levels ($r)", r[4] <= games * 0.85f)
            }
        }
        for (boss in Boss.megas) {
            if (only != null && boss.name !in only) continue
            val r = row("MEGA", boss, BossDifficulty.NORMAL)
            checks.add {
                assertTrue("${boss.name}: mega bosses expect upgrades ($r)", r[2] >= r[0] + 2)
                assertTrue("${boss.name}: still a fight with 100 levels ($r)", r[4] <= games * 0.85f)
            }
        }
        checks.forEach { it() }
    }
}
