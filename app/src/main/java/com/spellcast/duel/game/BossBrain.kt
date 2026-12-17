package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** State of boss mechanics that the scene draws (darkness, strings, bats...). */
class BossVisuals {
    /** 0..1 darkness covering the arena (Shadow Lord). */
    var darkness = 0f
    /** Seconds left of the Puppeteer's strings (he copies what you cast). */
    var strings = 0f
    /** Bats latched onto the player. */
    var bats = 0
    /** 0..1 how hidden the boss is (Shadow Thief's smoke step). */
    var vanish = 0f
    /** 0..1 charge of the Shadow Lord's grabbing hands. */
    var grab = 0f

    // Chapter 3-4.
    /** Wind blowing the player's spells sideways: -1 (left) .. 1 (right), 0 = calm. */
    var wind = 0f
    /** Direction of the gust that is about to blow (shown before it starts). */
    var windComing = 0f
    /** Tentacles that protect the Kraken's body. */
    val tentacles = ArrayList<Tentacle>()
    /** 0..1 sandstorm hiding the boss's spells until they are close. */
    var sand = 0f
    /** Seconds the boss is stunned (Snow Giant after a perfect block). */
    var stagger = 0f
    /** Seconds the boss is slowed by the player's ice. */
    var chill = 0f
    /** Seconds of the Frost Wolf's frenzy. */
    var frenzy = 0f
    /** Spells the Mirror Demon will throw back if cast again. */
    var mirrorSpells: List<Spell> = emptyList()
    /** 0..1 the player's time is slowed (Pharaoh). */
    var timeSlow = 0f
    /** The Mummy rose again. */
    var revived = false

    // Chapter 5.
    /** 0..1 heat of the lava ground (Lava Demon): it burns the player above [LavaDemonMech.BURN_FROM]. */
    var heat = 0f
    /** The spell the Blind Prophet foresees (it misses him). */
    var foreseen: Spell? = null
    /** The spells the Mimic will copy next (most recent first). */
    var mimic: List<Spell> = emptyList()
    /** Seconds the Death Knight's armor stays cracked after a combo. */
    var crack = 0f

    fun reset() {
        darkness = 0f; strings = 0f; bats = 0; vanish = 0f; grab = 0f
        wind = 0f; windComing = 0f; tentacles.clear(); sand = 0f; stagger = 0f; chill = 0f; frenzy = 0f
        mirrorSpells = emptyList(); timeSlow = 0f; revived = false
        heat = 0f; foreseen = null; mimic = emptyList(); crack = 0f
    }
}

/** A Kraken tentacle: its own HP, hit by spells drawn over its lane. */
class Tentacle(val lane: Float, val maxHp: Float) {
    var hp = maxHp
    val alive: Boolean get() = hp > 0f
    var appear = 0f
    /** 0..1 after it was destroyed. */
    var pop = 0f
    var hitFlash = 0f
    /** 0..1 slam wind-up. */
    var raise = 0f
}

/** One visible copy of the boss (Illusionist, Shadow Lord's split). */
class BossFigure(var lane: Float, var real: Boolean) {
    var alive = true
    /** 0..1 fade-in after appearing. */
    var appear = 0f
    /** 0..1 golden shimmer that gives away the real one. */
    var shimmer = 0f
    /** 0..1 shatter animation after a fake was hit. */
    var pop = 0f
}

/**
 * Drives a boss: paced attacks with a visible rune tell, occasional shields and each boss's
 * mechanic. Chapter 1 mechanics live here; later bosses plug in a [BossMech]. Public fields
 * describe the mechanic's state for the scene to draw.
 */
class BossBrain(
    val engine: DuelEngine,
    val boss: Boss,
    val difficulty: BossDifficulty = BossDifficulty.NORMAL,
) : FoeBrain, BossRules {
    override var onLine: ((String) -> Unit)? = null

    /** What the boss is charging up (drawn as a telegraph). */
    enum class Special(
        /** Not an attack to shield against (a summon, a stance, a spell to interrupt...). */
        val quiet: Boolean = false,
    ) {
        BIG_STRIKE, MIRROR, HEAL, BREATH, DIVE, TAKEOFF,
        // Chapter 2.
        VANISH, PUPPET, SPLIT, BITE, SWARM, GRAB,
        // Chapter 3.
        AVALANCHE, GUST, HOWL, SEAL, THAW, SLAM,
        // Chapter 4.
        SANDSTORM, REWIND, WRAP, STING, SUNBEAM, TIME_SLOW,
        // Chapter 5.
        ERUPTION, TWIN_STRIKE, VISION, DEATH_STRIKE,
        // Chapter 6.
        BLOOM(true), HUNT, BROOD(true), MASK(true), SEASON(true), SOUL_STORM,
        // Chapter 7.
        SONG(true), GHOST(true), BROADSIDE, PULSE, CLAW_SMASH, WHIRL(true), SUBMERGE(true), DEEP_BITE, TIDAL,
        // Chapter 8.
        BUILD(true), RUNE_SLAM, SCREECH(true), ELIXIR(true), GATE(true), DEBRIS, DECREE(true),
        // Chapter 9.
        STAR_BEAM, PROPHECY(true), DOOM, SWAP(true), AGE(true), SUPERNOVA, VOID_PULL(true),
    }

    /** One-off mechanic moments for the scene (effects and sounds). */
    enum class Cue {
        MANA_STOLEN, ILLUSION_POP, SPELL_COPIED, BATS_CLEARED, BAT_LATCHED, SPELLS_GRABBED,
        PHASE, FIRE_WEAK, LIFESTEAL, SPLIT, VANISHED,
        // Chapter 3.
        STAGGER, EARLY_BLOCK, WIND_MISS, CHILLED, SEALED, ARMOR, ARMOR_BROKEN, TENTACLE_HIT, TENTACLE_DOWN, BODY_IMMUNE, TENTACLES_RISE,
        // Chapter 4.
        REPEAT_REFLECT, REWIND, REWIND_BROKEN, REVIVE, POISONED, TIME_SLOWED, TIME_FREED,
        // Chapter 5.
        LAVA_BURN, TWIN_DOWN, TWIN_REVIVE, FORESEEN, ARMOR_CRACKED, ARMOR_HOLDS, MIMIC_COPY, AIR_MISS,
        // Chapters 6-9.
        TARGET_SPAWN, TARGET_HIT, TARGET_DOWN, WEAK_HIT, RESISTED, CLEANSED, ABSORBED, SNATCHED,
        SUBMERGED, SURFACED, DAZED, SUCCESS, FAILED, DRAIN,
        /** A signature attack was released ([amount] = its pattern's ordinal). */
        SIGNATURE,
    }

    var special: Special? = null
        private set
    /** Charge progress of [special], 0..1. */
    var charge = 0f
        private set
    /** A warning for the player, shown big on screen. */
    var warning: String? = null
        private set
    var warningLife = 0f
        private set
    /** Mirror Spirit: seconds left in the mirror state. */
    var mirrored = 0f
        private set
    /** Dragon: 0 = on the ground, 1 = flying high. */
    var altitude = 0f
        internal set
    var dragonPhase = 1
        internal set
    val enraged: Boolean get() = boss == Boss.DRAGON && dragonPhase == 3
    /** Seconds of actual fighting (for stars and hints). */
    var fightTime = 0f
        internal set
    /** Fires once per special/attack so the scene can play effects: (kind, true when released). */
    var onSpecial: ((Special, Boolean) -> Unit)? = null
    /** Mechanic moments: (cue, lane, amount). */
    var onCue: ((Cue, Float, Float) -> Unit)? = null
    /** A short pop-up text: (text, color, over the player instead of the boss). */
    var onAnnounce: ((String, Int, Boolean) -> Unit)? = null

    val visuals = BossVisuals()
    /** Copies of the boss on screen; empty = the boss alone in the center. */
    val figures = ArrayList<BossFigure>()

    /** The plug-in mechanic of a boss after chapter 1. */
    val mech: BossMech? = BossMech.create(this)

    /** Current phase (1-based) of a multi-phase boss. */
    val phase: Int get() = if (boss == Boss.DRAGON) dragonPhase else mech?.phase ?: 1
    /** HP fractions where the boss changes phase (shown on the HP bar). */
    val phaseMarkers: List<Float> get() = if (boss == Boss.DRAGON) listOf(PHASE2, PHASE3) else mech?.phaseMarkers ?: emptyList()

    internal val foe get() = engine.foe
    internal val me get() = engine.me

    private var attackTimer = 2.2f
    private var specialTimer = 999f
    private var specialTime = 0f
    private var specialTotal = 1f
    /** How long the current special charges, in seconds (for the charge-up sound). */
    val specialDuration: Float get() = specialTotal
    private var drawing: Spell? = null
    private var drawTime = 0f
    private var drawTotal = 1f
    private val queued = ArrayList<Pair<Float, () -> Unit>>()
    /** The boss's named signature attacks ([BossSignatures]); one replaces some normal attacks. */
    val signatures: List<Signature> = BossSignatures.of(boss)
    /** The signature attack being drawn now (its name is on screen), if any. */
    var signature: Signature? = null
        private set
    private var lastSignature: Signature? = null
    private var attacksSinceSignature = 0
    /** Signature attacks released this fight (tests). */
    var signaturesUsed = 0
        internal set
    private val seen = HashSet<Int>()
    private val pendingDefense = ArrayList<Pair<Float, Int>>()
    private var lineCooldown = 0f
    private var saidLowHp = false
    private var ritualHp = 0f
    private var landedTimer = 0f
    private var flyTimer = 0f
    private var hintTimer = HINT_FIRST
    /** Player projectiles cast while the Mirror Spirit was mirrored (they will bounce back). */
    private val doomed = HashSet<Int>()
    private val knownMine = HashSet<Int>()

    init {
        engine.rules = this
        setupStats()
        specialTimer = firstSpecialDelay()
        mech?.reset()
    }

    /**
     * Chapter finals and mega bosses adapt partly to an upgraded wizard (more HP, a little more
     * damage), so upgrades help there without making the fight trivial. Hard Mode doesn't adapt:
     * it is tuned to expect a moderate amount of upgrades instead.
     */
    private val adapts: Boolean get() = (boss.isFinal || boss.isMega) && difficulty == BossDifficulty.NORMAL
    private val upgradeStrength: Float get() = if (adapts) engine.me.upgrades.strength() else 0f

    /** This fight's damage multiplier: the difficulty's, plus the adaptation to upgrades. */
    val damageK: Float get() = difficulty.damageK * (1f + ADAPT_DAMAGE * upgradeStrength)

    private fun setupStats() {
        val hp = boss.maxHp * difficulty.hpK * (1f + ADAPT_HP * upgradeStrength)
        foe.maxHp = hp
        foe.hp = hp
        foe.ghostHp = hp
        foe.maxMana = BOSS_MANA
        foe.manaRegen = BOSS_MANA_REGEN
    }

    fun reset() {
        setupStats()
        special = null; charge = 0f; warning = null; warningLife = 0f
        mirrored = 0f; altitude = 0f; dragonPhase = 1; fightTime = 0f; hintTimer = HINT_FIRST
        attackTimer = 2.2f; specialTimer = firstSpecialDelay()
        drawing = null; queued.clear(); seen.clear(); pendingDefense.clear()
        signature = null; lastSignature = null; attacksSinceSignature = 0; signaturesUsed = 0
        saidLowHp = false; doomed.clear(); knownMine.clear(); landedTimer = 0f; flyTimer = 0f
        figures.clear()
        visuals.reset()
        mech?.reset()
        outFor = 0f; unseenFor = 0f
    }

    private fun firstSpecialDelay() = mech?.firstSpecial() ?: when (boss) {
        Boss.LIGHTNING_LORD -> BIG_STRIKE_EVERY - BIG_STRIKE_CHARGE
        Boss.MIRROR_SPIRIT -> 5f
        Boss.NECROMANCER -> 4f
        Boss.DRAGON -> 7f
        else -> 999f
    }

    // ------------------------------------------------------------------
    // Tools for mechanics
    // ------------------------------------------------------------------

    /** A boss attack with this fight's damage multiplier. */
    fun cast(
        spell: Spell, damage: Float, travel: Float, kind: ShotKind = ShotKind.NORMAL,
        curve: Float = (GameRandom.nextFloat() - 0.5f) * 1.2f, lane: Float = 0f, mana: Float = spell.manaCost,
    ): Projectile? = engine.bossCast(spell, damage * damageK, travel, kind, curve, lane, mana)

    /** Runs [action] after [delay] seconds (cleared on reset). */
    fun later(delay: Float, action: () -> Unit) { queued.add(delay to action) }

    fun warn(text: String, seconds: Float) { warning = text; warningLife = seconds }

    fun bark(line: String) { lineCooldown = 3f; onLine?.invoke(line) }

    fun cue(c: Cue, lane: Float = 0f, amount: Float = 0f) { onCue?.invoke(c, lane, amount) }

    fun announce(text: String, color: Int, onMe: Boolean = false) { onAnnounce?.invoke(text, color, onMe) }

    /** Starts charging [sp] for [seconds] (normal attacks wait), with an optional warning. */
    fun beginSpecial(sp: Special, seconds: Float, warningText: String? = null) {
        special = sp
        specialTime = 0f
        specialTotal = seconds
        charge = 0f
        drawing = null
        foe.drawing = null
        if (warningText != null) warn(warningText, seconds)
        onSpecial?.invoke(sp, false)
    }

    /** Cancels the special being charged (phase changes). */
    fun cancelSpecial() { special = null; charge = 0f; drawing = null; foe.drawing = null }

    /** The next special starts in [seconds]. */
    fun nextSpecialIn(seconds: Float) { specialTimer = seconds }

    /** The next special starts in [seconds] at the latest. */
    fun specialWithin(seconds: Float) { specialTimer = min(specialTimer, seconds) }

    /** Delays the next normal attack. */
    fun delayAttack(seconds: Float) { attackTimer = max(attackTimer, seconds) }

    /** Replaces the figures with [n] copies in random lanes; one of them is real. */
    fun split(n: Int) {
        figures.clear()
        val lanes = when (n) {
            2 -> listOf(-0.6f, 0.6f)
            3 -> listOf(-1f, 0f, 1f)
            else -> listOf(0f)
        }
        val real = GameRandom.nextInt(lanes.size)
        for ((i, l) in lanes.withIndex()) figures.add(BossFigure(l, i == real))
        cue(Cue.SPLIT)
    }

    /** The figure a projectile in [lane] reaches, if any. */
    fun figureAt(lane: Float): BossFigure? =
        figures.filter { it.alive }.minByOrNull { abs(it.lane - lane) }?.takeIf { abs(it.lane - lane) < 0.5f }

    /** Lane of the real figure (0 when the boss stands alone). */
    val realLane: Float get() = figures.firstOrNull { it.real }?.lane ?: 0f

    /** A random living figure's lane (attacks come from every copy). */
    fun randomLane(): Float = figures.filter { it.alive }.randomOrNull()?.lane ?: 0f

    // ------------------------------------------------------------------
    // Lines
    // ------------------------------------------------------------------

    override fun say(m: AiLines.Moment, force: Boolean) {
        if (!force && lineCooldown > 0f) return
        if (!force && GameRandom.nextFloat() > 0.5f) return
        lineCooldown = 4f
        onLine?.invoke(BossLines.pick(boss, m))
    }

    // ------------------------------------------------------------------
    // Rules
    // ------------------------------------------------------------------

    override fun onPlayerHit(p: Projectile): Outcome? {
        mech?.let { return it.onPlayerHit(p) }
        if (boss == Boss.MIRROR_SPIRIT && (mirrored > 0f || p.id in doomed)) return Outcome.REFLECT
        if (boss == Boss.DRAGON && altitude > 0.5f && !p.has(Spell.LIGHTNING)) return Outcome.MISS
        return null
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float = mech?.damageToBoss(p, damage) ?: damage

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) { if (!p.signature) mech?.onPlayerDamaged(p, damage, outcome) }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) { mech?.onPlayerCast(spell, p, combo) }

    override fun preventKnockout(): Boolean = mech?.preventKnockout() ?: false

    /** The Dragon is up in the air (only lightning hits). */
    val flying: Boolean get() = altitude > 0.5f

    // ------------------------------------------------------------------
    // Safety: a boss never stays hidden or out of reach for long
    // ------------------------------------------------------------------

    /** Only lightning reaches a flying boss: without it in the loadout, flight is out of reach. */
    private val canHitFlying: Boolean get() = Spell.LIGHTNING in engine.playerSpells
    /** Seconds the boss stays out of reach on purpose (0 when it can be hit); the scene shows it. */
    val hiddenLeft: Float get() = mech?.hiddenLeft ?: 0f
    /** Nothing the player casts can hurt the boss right now. */
    val outOfReach: Boolean
        get() = hiddenLeft > 0f || (flying && !canHitFlying) || (figures.isNotEmpty() && figures.none { it.real && it.alive })
    private var outFor = 0f
    private var unseenFor = 0f
    /** How many times the safety rule had to bring the boss back (tests read it). */
    var reveals = 0
        private set

    /** The scene reports how much of the boss shows (0..1) every frame. */
    fun noteVisibility(visible: Float, dt: Float) {
        unseenFor = if (visible < 0.3f && engine.phase.value == Phase.FIGHT) unseenFor + dt else 0f
    }

    /**
     * The safety rule: a boss that was hidden or out of reach for [MAX_OUT_OF_REACH] seconds (a
     * mechanic that went wrong) comes back at once, visible and hittable.
     */
    fun forceReveal() {
        outFor = 0f; unseenFor = 0f
        reveals++
        mech?.reveal()
        visuals.vanish = 0f
        if (altitude > 0f && (mech == null || boss == Boss.DRAGON)) {
            if (special == Special.TAKEOFF || special == Special.DIVE) cancelSpecial()
            altitude = 0f
            landedTimer = LANDED_AFTER_REVEAL
        }
        if (figures.isNotEmpty() && figures.none { it.real && it.alive }) figures.clear()
        for (f in figures) if (f.real) { f.alive = true; f.appear = 1f; f.pop = 0f }
        warn(tr(R.string.bossbrain_the_boss_is_exposed_strike_now), 2.2f)
    }

    private fun watchReach(dt: Float) {
        outFor = if (outOfReach) outFor + dt else 0f
        if (outFor > MAX_OUT_OF_REACH || unseenFor > MAX_OUT_OF_REACH) forceReveal()
    }

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    override fun update(dt: Float) {
        lineCooldown -= dt
        warningLife = max(0f, warningLife - dt)
        if (warningLife <= 0f) warning = null
        for (f in figures) {
            f.appear = min(1f, f.appear + dt * 2.5f)
            if (!f.alive) f.pop = min(1f, f.pop + dt * 2f)
        }
        figures.removeAll { !it.alive && it.pop >= 1f }
        if (engine.phase.value != Phase.FIGHT) { foe.drawing = null; return }
        fightTime += dt

        if (!saidLowHp && foe.hp < foe.maxHp * 0.3f) { saidLowHp = true; say(AiLines.Moment.LOW_HP, force = true) }
        updateHint(dt)

        // Delayed actions (burst spikes, ...).
        if (queued.isNotEmpty()) {
            val due = queued.filter { it.first <= dt }
            queued.replaceAll { (it.first - dt) to it.second }
            queued.removeAll { it.first <= 0f }
            due.forEach { it.second() }
        }

        val m = mech
        if (m != null) m.update(dt) else when (boss) {
            Boss.MIRROR_SPIRIT -> updateMirror(dt)
            Boss.DRAGON -> updateDragonPhases(dt)
            else -> Unit
        }
        if (m?.defends ?: (boss != Boss.DRAGON && boss != Boss.MIRROR_SPIRIT)) planDefense(dt)
        watchReach(dt)

        // The special timer runs all the time (the big strike really comes every 15 s).
        if (special == null) specialTimer -= dt

        // A special that is charging blocks normal attacks.
        if (special != null) {
            specialTime += dt
            charge = (specialTime / specialTotal).coerceIn(0f, 1f)
            if (special == Special.HEAL && foe.hp < ritualHp - 0.5f) {
                special = null; charge = 0f
                bark(tr(R.string.bossbrain_no_the_ritual_is_broken))
                warn(tr(R.string.bossbrain_you_broke_the_healing_ritual), 1.6f)
                return
            }
            if (specialTime >= specialTotal) releaseSpecial()
            return
        }

        if (drawing != null) {
            drawTime += dt
            foe.drawProgress = (drawTime / drawTotal).coerceIn(0f, 1f)
            if (drawTime >= drawTotal) {
                val s = drawing!!
                drawing = null
                foe.drawing = null
                val sig = signature
                if (sig != null) {
                    // The signature takes the place of the normal attack: same damage (a little more), new shots.
                    signature = null
                    val before = engine.projectiles.mapTo(HashSet()) { it.id }
                    if (m != null) m.fire(s) else fire(s)
                    val fresh = engine.projectiles.filter { it.from == Side.FOE && it.id !in before }
                    engine.projectiles.removeAll(fresh.toSet())
                    val replaced = fresh.sumOf { it.baseDamage.toDouble() }.toFloat() / damageK
                    // From where the replaced attack came (a tentacle, a twin...).
                    fireSignature(sig, if (replaced > 0f) replaced * SIG_BONUS else SIG_DAMAGE, fresh.firstOrNull()?.lane ?: 0f)
                } else if (m != null) m.fire(s) else fire(s)
            }
            return
        }

        if (specialTimer <= 0f && startSpecial()) return

        attackTimer -= dt
        if (attackTimer <= 0f) {
            val (lo, hi) = m?.cadence() ?: cadence()
            attackTimer = (lo + GameRandom.nextFloat() * (hi - lo)) * difficulty.cadenceK
            val s = m?.chooseAttack() ?: chooseAttack()
            if (s != null) {
                if (foe.mana >= s.manaCost) {
                    startDrawing(s)
                    pickSignature()?.let { sig ->
                        // A signature attack: a longer, named tell.
                        signature = sig
                        drawTotal = max(drawTotal, SIG_TELL)
                        warn(sig.name + "! " + sig.pattern.tip, drawTotal + 0.6f)
                    }
                } else attackTimer = 0.4f // wait for mana
            }
        }
    }

    /** Shows the boss's hint when the player seems stuck (and again later if still stuck). */
    private fun updateHint(dt: Float) {
        hintTimer -= dt
        if (hintTimer > 0f || warning != null || special != null) return
        val bossFrac = foe.hp / foe.maxHp
        val struggling = (fightTime > 40f && bossFrac > 0.75f) || (me.hp < me.maxHp * 0.35f && bossFrac > 0.5f)
        if (!struggling) return
        warn(boss.hint, 5f)
        hintTimer = HINT_AGAIN
    }

    /** Seconds between attacks. */
    private fun cadence(): Pair<Float, Float> = when (boss) {
        Boss.FIRE_APPRENTICE -> 3.8f to 4.8f
        Boss.ICE_WITCH -> 3.8f to 4.8f
        Boss.LIGHTNING_LORD -> 2.4f to 3.2f
        Boss.MIRROR_SPIRIT -> 2.4f to 3.2f
        Boss.NECROMANCER -> 3.4f to 4.2f
        Boss.DRAGON -> when {
            dragonPhase == 3 -> 2.2f to 2.8f
            flying -> 2.8f to 3.4f
            else -> 3.0f to 3.8f
        }
        else -> 3.2f to 4f
    }

    private fun chooseAttack(): Spell? = when (boss) {
        Boss.FIRE_APPRENTICE -> Spell.FIREBALL
        Boss.ICE_WITCH -> Spell.ICE
        Boss.LIGHTNING_LORD -> if (GameRandom.nextFloat() < 0.8f) Spell.LIGHTNING else Spell.FIREBALL
        Boss.MIRROR_SPIRIT -> if (mirrored > 0f) null else if (GameRandom.nextBoolean()) Spell.ICE else Spell.FIREBALL
        else -> Spell.FIREBALL
    }

    private fun startDrawing(spell: Spell) {
        drawing = spell
        drawTime = 0f
        drawTotal = mech?.drawTime() ?: when (boss) {
            Boss.FIRE_APPRENTICE -> 0.9f
            Boss.LIGHTNING_LORD -> 0.35f
            Boss.DRAGON -> if (enraged) 0.35f else 0.5f
            else -> 0.6f
        }
        foe.drawing = spell
        foe.drawProgress = 0f
    }

    /** About one attack in four, after the opening, is one of the boss's signature attacks. */
    private fun pickSignature(): Signature? {
        if (!signaturesOn || signatures.isEmpty() || fightTime < SIG_FIRST || special != null) return null
        attacksSinceSignature++
        // Not right before a special (the player needs the shield for it), unless specials come all the time.
        if (specialTimer < SIG_SPECIAL_GAP && attacksSinceSignature < 6) return null
        if (attacksSinceSignature < 3 || (attacksSinceSignature < 5 && GameRandom.nextFloat() > 0.45f)) return null
        attacksSinceSignature = 0
        val pool = signatures.filter { it != lastSignature }.ifEmpty { signatures }
        return pool[GameRandom.nextInt(pool.size)].also { lastSignature = it }
    }

    /** Releases a signature attack: its shots, their timing, lanes and curves. */
    private fun fireSignature(sig: Signature, total: Float, from: Float = 0f) {
        signaturesUsed++
        // The shares of each pattern add up to about 1.2-1.5 (some shots usually miss or are blocked).
        val d = total * BossSignatures.damageK(boss) / SIG_SHARES.getValue(sig.pattern)
        fun shot(delay: Float, share: Float, travel: Float, curve: Float, lane: Float = 0f) {
            val l = if (from == 0f) lane else (from + lane * 0.3f).coerceIn(-1f, 1f)
            val go = { cast(sig.spell, d * share, travel, sig.shot, curve = curve, lane = l, mana = 0f)?.signature = true }
            if (delay <= 0f) go() else queued.add(delay to { go() })
        }
        when (sig.pattern) {
            SigPattern.FAN -> for (i in -1..1) shot(0f, 0.42f, 1.4f, i * 0.75f)
            SigPattern.CHAIN -> for (i in 0 until 4) shot(i * 0.28f, 0.3f, 1.2f, (GameRandom.nextFloat() - 0.5f) * 0.4f)
            SigPattern.ZIGZAG -> for (i in 0 until 3) shot(i * 0.35f, 0.4f, 1.5f, if (i % 2 == 0) 0.9f else -0.9f)
            SigPattern.PINCER -> for (c in listOf(-1.25f, 1.25f)) shot(0f, 0.58f, 1.5f, c)
            SigPattern.SPIRAL -> for (i in 0 until 5) shot(i * 0.22f, 0.26f, 1.4f, -1f + i * 0.5f)
            SigPattern.SNIPE -> shot(0f, 1.15f, 0.8f, 0f)
            SigPattern.HEAVY -> shot(0f, 1.55f, 2.3f, 0f)
            SigPattern.DELAYED -> { shot(0f, 0.6f, 1.3f, -0.4f); shot(1.0f, 0.6f, 0.9f, 0.4f) }
            SigPattern.RAIN -> for ((i, lane) in listOf(-0.6f, 0f, 0.6f).withIndex()) shot(i * 0.2f, 0.4f, 1.3f, 0f, lane)
            SigPattern.CROSS -> { shot(0f, 0.4f, 1.4f, -0.95f); shot(0f, 0.4f, 1.4f, 0.95f); shot(0.5f, 0.35f, 1.3f, 0f) }
            SigPattern.WAVE -> for (i in 0 until 5) shot(i * 0.18f, 0.25f, 1.4f, kotlin.math.sin(i * 1.3f) * 0.7f)
            SigPattern.ORBIT -> for (i in 0 until 4) shot(i * 0.15f, 0.32f, 1.9f, if (i % 2 == 0) 1.6f else -1.6f)
        }
        cue(Cue.SIGNATURE, 0f, sig.pattern.ordinal.toFloat())
    }

    /** Releases a normal attack (chapter 1). */
    private fun fire(s: Spell) {
        when (boss) {
            Boss.FIRE_APPRENTICE -> cast(Spell.FIREBALL, 7f, 1.8f)
            Boss.ICE_WITCH -> {
                if (GameRandom.nextFloat() < 0.4f) {
                    // A burst of three ice spikes.
                    bark(listOf(tr(R.string.bossbrain_three_shards_three_winters), tr(R.string.bossbrain_dance_splinters)).random(GameRandom))
                    for (i in 0 until 3) {
                        val curve = (i - 1) * 0.5f
                        queued.add(i * 0.3f to { cast(Spell.ICE, 3.5f, 1.5f, curve = curve, mana = 8f) })
                    }
                } else cast(Spell.ICE, 5f, 1.5f)
            }
            Boss.LIGHTNING_LORD -> if (s == Spell.LIGHTNING) cast(Spell.LIGHTNING, 4f, 0.65f) else cast(Spell.FIREBALL, 7f, 1.2f)
            Boss.MIRROR_SPIRIT -> cast(s, 9f, 1.4f)
            Boss.NECROMANCER -> cast(Spell.FIREBALL, 7f, 1.4f)
            Boss.DRAGON -> cast(Spell.FIREBALL, if (enraged) 9f else 8f, if (flying) 1.1f else 1.3f)
            else -> cast(s, 7f, 1.4f)
        }
    }

    // ------------------------------------------------------------------
    // Specials
    // ------------------------------------------------------------------

    private fun startSpecial(): Boolean {
        mech?.let { return it.startSpecial() }
        val sp: Special = when (boss) {
            Boss.LIGHTNING_LORD -> Special.BIG_STRIKE
            Boss.MIRROR_SPIRIT -> Special.MIRROR
            Boss.NECROMANCER -> if (GameRandom.nextFloat() < 0.55f || foe.hp > foe.maxHp * 0.85f) Special.MIRROR /* skulls */ else Special.HEAL
            Boss.DRAGON -> when {
                dragonPhase == 2 && flying -> Special.DIVE
                dragonPhase == 2 -> Special.TAKEOFF
                else -> Special.BREATH
            }
            else -> return false
        }
        // The Necromancer reuses MIRROR as "summon skulls" (no charge needed).
        if (boss == Boss.NECROMANCER && sp == Special.MIRROR) {
            summonSkulls()
            specialTimer = 5.5f + GameRandom.nextFloat() * 2f
            return false
        }
        val total = when (sp) {
            Special.BIG_STRIKE -> BIG_STRIKE_CHARGE
            Special.MIRROR -> MIRROR_WARN
            Special.HEAL -> 1.8f
            Special.BREATH -> if (enraged) 1.2f else 1.6f
            Special.DIVE -> 1.4f
            Special.TAKEOFF -> 1.5f
            else -> 1f
        }
        if (sp == Special.HEAL) ritualHp = foe.hp
        when (sp) {
            Special.BIG_STRIKE -> bark(listOf(tr(R.string.bossbrain_skies_give_me_strength), tr(R.string.bossbrain_feel_the_storm)).random(GameRandom))
            Special.HEAL -> bark(tr(R.string.bossbrain_souls_give_me_back_my_power))
            Special.BREATH -> bark(listOf(tr(R.string.bossmechchaos_burn), tr(R.string.bossbrain_the_ancient_fire_will_devour_you)).random(GameRandom))
            Special.TAKEOFF -> bark(tr(R.string.bossbrain_the_sky_belongs_to_me))
            else -> Unit
        }
        beginSpecial(sp, total, when (sp) {
            Special.BIG_STRIKE -> tr(R.string.bossbrain_a_giant_bolt_is_charging_raise_a_shi)
            Special.MIRROR -> tr(R.string.bossbrain_the_spirit_starts_to_shimmer)
            Special.HEAL -> tr(R.string.bossbrain_a_healing_ritual_hit_him_to_break_it)
            Special.BREATH -> tr(R.string.bossbrain_the_dragon_breathes_in_raise_a_shiel)
            Special.DIVE -> tr(R.string.bossbrain_the_dragon_dives_raise_a_shield)
            Special.TAKEOFF -> tr(R.string.bossbrain_the_dragon_takes_off_in_the_air_only)
            else -> null
        })
        if (sp == Special.TAKEOFF) warningLife = 2.5f
        return true
    }

    private fun releaseSpecial() {
        val sp = special ?: return
        special = null
        charge = 0f
        val m = mech
        if (m != null) {
            m.releaseSpecial(sp)
            onSpecial?.invoke(sp, true)
            return
        }
        when (sp) {
            Special.BIG_STRIKE -> {
                cast(Spell.LIGHTNING, BIG_STRIKE_DAMAGE, 0.5f, ShotKind.BIG_STRIKE, curve = 0f, mana = 30f)
                specialTimer = BIG_STRIKE_EVERY - BIG_STRIKE_CHARGE
            }
            Special.MIRROR -> {
                mirrored = MIRROR_TIME
                bark(listOf(tr(R.string.bossbrain_now_everything_comes_back), tr(R.string.bossbrain_look_at_yourself)).random(GameRandom))
                specialTimer = MIRROR_TIME + 3.5f + GameRandom.nextFloat() * 1.5f
            }
            Special.HEAL -> {
                engine.healFoe(NECRO_HEAL)
                specialTimer = 3f + GameRandom.nextFloat() * 2f
            }
            Special.BREATH -> {
                cast(Spell.FIREBALL, BREATH_DAMAGE, 0.6f, ShotKind.BREATH, curve = 0f, mana = 30f)
                specialTimer = if (enraged) 6f + GameRandom.nextFloat() * 1.5f else 9f + GameRandom.nextFloat() * 2f
            }
            Special.DIVE -> {
                cast(Spell.FIREBALL, DIVE_DAMAGE, 0.8f, ShotKind.DIVE, curve = 0f, mana = 25f)
                landedTimer = LANDED_TIME
                specialTimer = 999f
                queued.add(0.8f to { warn(tr(R.string.bossmechchaos_he_s_on_the_ground_attack_now), 2f) })
            }
            Special.TAKEOFF -> {
                flyTimer = 0f
                specialTimer = 7f + GameRandom.nextFloat() * 2f
            }
            else -> Unit
        }
        onSpecial?.invoke(sp, true)
    }

    private fun summonSkulls() {
        val n = if (foe.hp < foe.maxHp * 0.5f) 3 else 2
        bark(listOf(tr(R.string.bossbrain_rise_skulls), tr(R.string.bossbrain_the_bones_are_hungry), tr(R.string.bossbrain_go_to_him_my_children)).random(GameRandom))
        warn(tr(R.string.bossbrain_skulls_draw_an_attack_spell_on_a_sku), 2.2f)
        for (i in 0 until n) {
            val curve = (i - (n - 1) / 2f) * 0.9f + (GameRandom.nextFloat() - 0.5f) * 0.2f
            queued.add(i * 0.6f to { cast(Spell.FIREBALL, SKULL_DAMAGE, SKULL_TRAVEL, ShotKind.SKULL, curve, mana = 8f) })
        }
    }

    // ------------------------------------------------------------------
    // Chapter 1 mechanics
    // ------------------------------------------------------------------

    private fun updateMirror(dt: Float) {
        if (mirrored > 0f) {
            // Spells the player casts during the mirror state are doomed to bounce back.
            for (p in engine.projectiles) if (p.from == Side.ME && knownMine.add(p.id)) doomed.add(p.id)
            mirrored = max(0f, mirrored - dt)
        } else {
            for (p in engine.projectiles) if (p.from == Side.ME) knownMine.add(p.id)
        }
    }

    private fun updateDragonPhases(dt: Float) {
        val frac = foe.hp / foe.maxHp
        if (dragonPhase == 1 && frac < PHASE2) {
            dragonPhase = 2
            cancelSpecial()
            specialTimer = 0.5f // take off right away
            bark(tr(R.string.bossbrain_you_annoy_me))
        } else if (dragonPhase == 2 && frac < PHASE3) {
            dragonPhase = 3
            cancelSpecial()
            specialTimer = 3f
            landedTimer = 0f
            warn(tr(R.string.bossbrain_the_dragon_is_furious), 2.5f)
            bark(tr(R.string.bossbrain_enough_now_you_ll_see_the_fury_of_a))
            onSpecial?.invoke(Special.BREATH, false)
        }
        // Altitude follows the state: flying in phase 2 except while landed after a dive.
        val wantUp = dragonPhase == 2 && landedTimer <= 0f && (special == null || special == Special.DIVE) && flyTimerReady()
        val target = if (special == Special.DIVE) 0.7f - charge * 0.7f else if (wantUp) 1f else 0f
        altitude += (target - altitude) * min(1f, dt * (if (special == Special.DIVE) 6f else 2f))
        if (special == Special.TAKEOFF) altitude = max(altitude, charge)
        if (landedTimer > 0f) {
            landedTimer -= dt
            if (landedTimer <= 0f && dragonPhase == 2) specialTimer = 0.3f // take off again
        }
        if (flying) flyTimer += dt
    }

    private fun flyTimerReady() = special != Special.TAKEOFF || charge > 0f

    /** Bosses sometimes shield against the player's projectiles. */
    private fun planDefense(dt: Float) {
        val chance = (mech?.defenseChance ?: when (boss) {
            Boss.FIRE_APPRENTICE -> 0.12f
            Boss.ICE_WITCH -> 0.25f
            Boss.LIGHTNING_LORD -> 0.2f
            Boss.NECROMANCER -> 0.2f
            else -> 0f
        }) * (if (foe.steam > 0f) 0.5f else 1f)
        for (p in engine.incoming(Side.FOE)) {
            if (p.targetId >= 0 || !seen.add(p.id)) continue
            if (GameRandom.nextFloat() < chance) pendingDefense.add((0.35f + GameRandom.nextFloat() * 0.35f) * (if (foe.steam > 0f) 2f else 1f) to p.id)
        }
        val ready = pendingDefense.filter { it.first <= 0f }
        pendingDefense.replaceAll { (it.first - dt) to it.second }
        for (r in ready) {
            pendingDefense.remove(r)
            if (special != null) continue
            if (engine.incoming(Side.FOE).any { it.id == r.second } && foe.shield <= 0f && foe.vortex <= 0f) {
                engine.bossDefend(if (boss == Boss.LIGHTNING_LORD && GameRandom.nextFloat() < 0.3f) Spell.VORTEX else Spell.SHIELD)
            }
        }
    }

    companion object {
        /** Adaptation to upgrades: boss HP and damage grow by these shares of [UpgradeSet.strength]. */
        var ADAPT_HP = 0.35f
        var ADAPT_DAMAGE = 0.15f
        const val BIG_STRIKE_EVERY = 15f
        /** The longest a boss may stay hidden or out of reach before the safety rule brings it back. */
        const val MAX_OUT_OF_REACH = 8f
        /** After the safety rule pulls a flying boss down, it stays on the ground this long. */
        const val LANDED_AFTER_REVEAL = 5f
        const val BIG_STRIKE_CHARGE = 3f
        const val BIG_STRIKE_DAMAGE = 20f
        const val MIRROR_WARN = 0.9f
        const val MIRROR_TIME = 2.2f
        const val NECRO_HEAL = 18f
        const val SKULL_DAMAGE = 6f
        const val SKULL_TRAVEL = 4.5f
        const val BREATH_DAMAGE = 15f
        const val DIVE_DAMAGE = 16f
        const val LANDED_TIME = 4.5f
        const val PHASE2 = 0.65f
        const val PHASE3 = 0.3f
        /** Bosses follow the mana rules with a bigger pool and faster regen. */
        const val BOSS_MANA = 150f
        const val BOSS_MANA_REGEN = 16f
        const val HINT_FIRST = 25f
        /** Signature attacks: the tell (seconds), the first one's earliest time, the damage of a normal attack they share out. */
        const val SIG_TELL = 1.0f
        const val SIG_FIRST = 10f
        const val SIG_SPECIAL_GAP = 4f
        const val SIG_DAMAGE = 7f
        /** A signature deals a little less than the attack it replaces: its shots are spread out and harder to block. */
        const val SIG_BONUS = 0.9f
        /** Off only in balance comparisons. */
        @JvmStatic var signaturesOn = true
        /** The sum of the shot shares of each pattern ([fireSignature]), to keep its total damage. */
        private val SIG_SHARES = mapOf(
            SigPattern.FAN to 1.26f, SigPattern.CHAIN to 1.2f, SigPattern.ZIGZAG to 1.2f, SigPattern.PINCER to 1.16f,
            SigPattern.SPIRAL to 1.3f, SigPattern.SNIPE to 1.15f, SigPattern.HEAVY to 1.55f, SigPattern.DELAYED to 1.2f,
            SigPattern.RAIN to 1.2f, SigPattern.CROSS to 1.15f, SigPattern.WAVE to 1.25f, SigPattern.ORBIT to 1.28f,
        )
        const val HINT_AGAIN = 40f
    }
}
