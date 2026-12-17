package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

// ----------------------------------------------------------------------
// Survival: endless waves of enemies
// ----------------------------------------------------------------------

/** [EnemyKind.firstWave] of a kind that never comes on its own. */
const val NEVER_WAVE = 100_000

/** The creatures of Survival mode. [firstWave] is when each kind starts to appear. */
enum class EnemyKind(
    val hebrewName: String,
    val hp: Float,
    val cadenceLo: Float,
    val cadenceHi: Float,
    val damage: Float,
    val points: Int,
    val firstWave: Int,
    val robe: Int,
    val glow: Int,
    /** Seconds of the visible rune before a spell flies. */
    val drawTime: Float,
    val intro: String,
    /** How to beat it (the "new enemy" card and the bestiary). */
    val tip: String = "",
    /** A mini-boss: alone with escorts every [SurvivalDirector.MINI_BOSS_EVERY] waves. */
    val miniBoss: Boolean = false,
    /** Drawn this much bigger. */
    val size: Float = 1f,
) {
    APPRENTICE(tr(R.string.survival_dark_apprentice), 38f, 3.6f, 4.6f, 6f, 100, 1, 0xFF4A2A6A.toInt(), 0xFFB46CFF.toInt(), 0.75f,
        tr(R.string.survival_a_beginner_wizard_fireballs_and_ice)),
    IMP(tr(R.string.survival_imp), 18f, 1.7f, 2.3f, 2.6f, 80, 3, 0xFFB8261A.toInt(), 0xFFFF8A3D.toInt(), 0.3f,
        tr(R.string.survival_a_quick_imp_casts_weak_spells_but_ve)),
    GOLEM(tr(R.string.survival_stone_golem), 70f, 5.0f, 6.0f, 9.5f, 200, 5, 0xFF6E6458.toInt(), 0xFF8FD8FF.toInt(), 1.1f,
        tr(R.string.survival_an_armored_golem_only_lightning_hurt)),
    HEALER(tr(R.string.survival_dark_healer), 32f, 3.8f, 4.6f, 3f, 160, 7, 0xFF1E5A3A.toInt(), 0xFF5CFF9A.toInt(), 0.9f,
        tr(R.string.survival_a_healer_restores_her_friends_hp_att)),
    WARLOCK(tr(R.string.survival_shadow_sorcerer), 55f, 3.0f, 3.8f, 7.5f, 260, 10, 0xFF1A1030.toInt(), 0xFFFF4AD8.toInt(), 0.6f,
        tr(R.string.survival_a_shadow_sorcerer_lightning_and_stro)),

    // ---- later waves ----
    WISP(tr(R.string.srv_wisp), 24f, 2.6f, 3.4f, 4.5f, 140, 12, 0xFF1A3A5A.toInt(), 0xFF7AF0FF.toInt(), 0.45f,
        tr(R.string.srv_wisp_intro), tr(R.string.srv_wisp_tip)),
    SKELETON(tr(R.string.srv_skeleton), 34f, 3.6f, 4.4f, 4f, 150, 13, 0xFFD8D0B8.toInt(), 0xFFFFE6A0.toInt(), 0.7f,
        tr(R.string.srv_skeleton_intro), tr(R.string.srv_skeleton_tip)),
    SLIME(tr(R.string.srv_slime), 44f, 3.8f, 4.8f, 5f, 150, 14, 0xFF3A8A2A.toInt(), 0xFFB6FF5A.toInt(), 0.8f,
        tr(R.string.srv_slime_intro), tr(R.string.srv_slime_tip)),
    /** Born when a slime bursts; never in a wave on its own. */
    SLIMELING(tr(R.string.srv_slimeling), 14f, 3.0f, 3.8f, 2.5f, 40, NEVER_WAVE, 0xFF3A8A2A.toInt(), 0xFFB6FF5A.toInt(), 0.5f,
        tr(R.string.srv_slimeling_intro), tr(R.string.srv_slimeling_tip), size = 0.6f),
    MIRROR_KNIGHT(tr(R.string.srv_mirror_knight), 60f, 3.6f, 4.4f, 8f, 260, 16, 0xFF5A6A8A.toInt(), 0xFFE0F0FF.toInt(), 0.8f,
        tr(R.string.srv_mirror_knight_intro), tr(R.string.srv_mirror_knight_tip)),
    FROST_WITCH(tr(R.string.srv_frost_witch), 40f, 3.4f, 4.2f, 5.5f, 210, 17, 0xFF2A5A8A.toInt(), 0xFFB8F4FF.toInt(), 0.7f,
        tr(R.string.srv_frost_witch_intro), tr(R.string.srv_frost_witch_tip)),
    BOMBER(tr(R.string.srv_bomber), 30f, 0f, 0f, 22f, 180, 18, 0xFF6A3A10.toInt(), 0xFFFFA030.toInt(), 0f,
        tr(R.string.srv_bomber_intro), tr(R.string.srv_bomber_tip), size = 0.85f),
    TOTEM(tr(R.string.srv_totem), 50f, 0f, 0f, 0f, 220, 19, 0xFF5A3A20.toInt(), 0xFFFF5AB4.toInt(), 0f,
        tr(R.string.srv_totem_intro), tr(R.string.srv_totem_tip)),
    NECROMANCER(tr(R.string.srv_necromancer), 42f, 4.0f, 5.0f, 6f, 280, 21, 0xFF1A2A1A.toInt(), 0xFF8AFF6A.toInt(), 1.0f,
        tr(R.string.srv_necromancer_intro), tr(R.string.srv_necromancer_tip)),
    STORM(tr(R.string.srv_storm), 52f, 2.8f, 3.6f, 6.5f, 260, 23, 0xFF2A2A5A.toInt(), 0xFFE0E6FF.toInt(), 0.5f,
        tr(R.string.srv_storm_intro), tr(R.string.srv_storm_tip)),
    ASSASSIN(tr(R.string.srv_assassin), 36f, 3.2f, 4.0f, 10f, 300, 25, 0xFF101018.toInt(), 0xFFFF3A5A.toInt(), 0.55f,
        tr(R.string.srv_assassin_intro), tr(R.string.srv_assassin_tip)),
    DRAKE(tr(R.string.srv_drake), 64f, 4.2f, 5.0f, 4.5f, 320, 27, 0xFF8A2A10.toInt(), 0xFFFF7A2A.toInt(), 0.9f,
        tr(R.string.srv_drake_intro), tr(R.string.srv_drake_tip)),
    BATS(tr(R.string.srv_bats), 26f, 1.8f, 2.4f, 3f, 160, 29, 0xFF2A1020.toInt(), 0xFFFF4A6A.toInt(), 0.35f,
        tr(R.string.srv_bats_intro), tr(R.string.srv_bats_tip)),

    // ---- mini-bosses, one every 10 waves ----
    TROLL_KING(tr(R.string.srv_troll_king), 200f, 3.4f, 4.2f, 12f, 1500, 10, 0xFF3A5A2A.toInt(), 0xFFB8FF6A.toInt(), 1.0f,
        tr(R.string.srv_troll_king_intro), tr(R.string.srv_troll_king_tip), miniBoss = true, size = 1.35f),
    BANSHEE(tr(R.string.srv_banshee), 190f, 3.0f, 3.8f, 9f, 2000, 20, 0xFF2A3A5A.toInt(), 0xFFC8E0FF.toInt(), 0.8f,
        tr(R.string.srv_banshee_intro), tr(R.string.srv_banshee_tip), miniBoss = true, size = 1.3f),
    BONE_DRAGON(tr(R.string.srv_bone_dragon), 230f, 3.6f, 4.4f, 8f, 2600, 30, 0xFFD8D0C0.toInt(), 0xFF6AFFB0.toInt(), 1.1f,
        tr(R.string.srv_bone_dragon_intro), tr(R.string.srv_bone_dragon_tip), miniBoss = true, size = 1.4f),
    DEMON_LORD(tr(R.string.srv_demon_lord), 260f, 3.2f, 4.0f, 11f, 3200, 40, 0xFF5A0A0A.toInt(), 0xFFFF3A1A.toInt(), 0.9f,
        tr(R.string.srv_demon_lord_intro), tr(R.string.srv_demon_lord_tip), miniBoss = true, size = 1.4f),
    ;

    /** Doesn't cast spells (the totem; the beetle only explodes). */
    val passive: Boolean get() = this == TOTEM || this == BOMBER
    /** Gets a "new enemy" card (with how to beat it) the first time a player ever meets it. */
    val hasCard: Boolean get() = miniBoss || (firstWave > 10 && firstWave < NEVER_WAVE)

    companion object {
        val miniBosses: List<EnemyKind> get() = entries.filter { it.miniBoss }
    }
}

/** One enemy on the field. */
class Enemy(val id: Int, val kind: EnemyKind, var lane: Float, val maxHp: Float, var yOff: Float) {
    var hp = maxHp
    var timer = 0f
    var drawing: Spell? = null
    var drawT = 0f
    var drawTotal = 1f
    /** The enemy a healer is mending while it draws. */
    var healTarget: Enemy? = null
    var flash = 0f
    /** 0..1 fading in when the wave starts. */
    var appear = 0f
    /** 1 -> 0 after death (the body breaks apart). */
    var dying = 0f
    /** 1 -> 0 after being healed. */
    var healed = 0f
    val alive: Boolean get() = hp > 0f
    /** Mirror knight: seconds its mirror stays up. Beetle: seconds left on the fuse. */
    var guard = 0f
    /** Seconds to the next mirror / the assassin's next fade. */
    var cycle = 0f
    /** Attacks so far (mini-bosses use every third for their big move). */
    var attacks = 0
    /** Necromancer: already brought someone back. A revived enemy can't be revived again. */
    var revived = false
    var reviveTarget: Enemy? = null
    /** Assassin: 0 hidden .. 1 seen. */
    var seen = 1f
    /** 1 -> 0 after a wisp jumps. */
    var blink = 0f
    /** True while it can't be hit (the assassin in the shadows between its strikes). */
    val hidden: Boolean get() = kind == EnemyKind.ASSASSIN && drawing == null && guard <= 0f
    val drawProgress: Float get() = if (drawing == null) 0f else (drawT / drawTotal).coerceIn(0f, 1f)
}

/**
 * Runs Survival mode on top of a [DuelEngine]: the engine's foe is the whole horde (its HP is
 * the sum of the living enemies), and this class decides who attacks, who gets hit, the waves,
 * the score and the upgrades.
 */
class SurvivalDirector(val engine: DuelEngine, private val rnd: Random = GameRandom) : FoeBrain, BossRules {
    enum class State { INTRO, FIGHT, CLEARED, CHOOSING }

    /** Moments the scene shows. */
    enum class Cue { WAVE, NEW_KIND, KILL, IMMUNE, HEAL, CLEARED, COMBO, PERFECT, PERK, EVENT, BOOM, MINI_BOSS }

    /** What an enemy shot does when it lands (besides its damage). */
    private enum class Hit { ACID, FROST, BITE, SLAM }
    private val shotEffects = HashMap<Int, Hit>()

    override var onLine: ((String) -> Unit)? = null
    var onCue: ((cue: Cue, enemy: Enemy?, amount: Int, text: String?) -> Unit)? = null

    val enemies = ArrayList<Enemy>()
    var wave = 0
        internal set
    var state = State.INTRO
        private set
    private var stateTimer = 0f

    // Score
    var score = 0
        private set
    var multiplier = 1f
        private set
    var kills = 0
        private set
    var spellsCast = 0
        private set
    var killStreak = 0
        private set
    var bestStreak = 0
        private set
    var bestCombo: Combo? = null
        private set
    private var hurtThisWave = false

    // Upgrades
    val stacks = IntArray(Upgrade.entries.size)
    fun stack(u: Upgrade) = stacks[u.ordinal]
    private fun has(p: Perk) = stacks[Upgrade.of(p).ordinal] > 0
    /** The whole effect of perk [p] so far. */
    private fun total(p: Perk): Float = Upgrade.of(p).let { it.total(stack(it)) }
    /** Rerolls left for the upgrade choice (more come every 10 waves). */
    var rerolls = START_REROLLS
        private set
    private var phoenixUsed = false
    private var aegisReady = false
    private var guardLeft = 0
    private var soulKills = 0
    private var regenAcc = 0f
    private val _choice = MutableStateFlow<List<Upgrade>?>(null)
    /** Non-null while the player picks an upgrade (the engine is paused). */
    val choice: StateFlow<List<Upgrade>?> = _choice

    /**
     * Creatures the player has met before, in any run. Null: no "new enemy" cards (tests, demos).
     * When a wave brings one that is not in it, the game pauses on [firstSight] until [dismissSighting].
     */
    var knownKinds: MutableSet<EnemyKind>? = null
    private val _firstSight = MutableStateFlow<List<EnemyKind>>(emptyList())
    val firstSight: StateFlow<List<EnemyKind>> = _firstSight
    /** True while a card or the upgrade choice holds the game. */
    val holding: Boolean get() = _choice.value != null || _firstSight.value.isNotEmpty()

    /** The player read the card: the wave goes on. */
    fun dismissSighting() {
        val shown = _firstSight.value
        if (shown.isEmpty()) return
        knownKinds?.addAll(shown)
        _firstSight.value = emptyList()
        engine.paused = _choice.value != null
    }

    /** Seconds until any enemy may attack again (the horde takes turns). */
    private var attackGap = 0f
    private var nextId = 1
    private val aimed = HashMap<Int, Enemy>()
    private var lastTarget: Enemy? = null

    val living: List<Enemy> get() = enemies.filter { it.alive }
    val hpK get() = 1f + 0.08f * (wave - 1)
    val damageK get() = min(1.9f, 1f + 0.035f * (wave - 1))
    val cadenceK get() = max(0.6f, 1f - 0.025f * (wave - 1))
    private val gap get() = max(0.7f, 2.0f - 0.075f * (wave - 1))

    init {
        engine.rules = this
        engine.foe.maxMana = 1000f
        engine.foe.manaRegen = 1000f
        startWave(1)
    }

    // ------------------------------------------------------------------
    // Waves
    // ------------------------------------------------------------------

    private fun startWave(n: Int) {
        wave = n
        enemies.clear()
        aimed.clear()
        lastTarget = null
        hurtThisWave = false
        shotEffects.clear()
        val kinds = composition(n, rnd)
        val lanes = LANES[kinds.size - 1]
        val frail = 1f - min(0.5f, total(Perk.FRAIL))
        for ((i, k) in kinds.withIndex()) {
            val back = kinds.size >= 3 && i % 2 == 1 && !k.miniBoss
            val e = Enemy(nextId++, k, lanes[i], k.hp * hpK * frail, if (back) -0.5f else 0f)
            e.timer = 1.6f + i * 0.8f + rnd.nextFloat() * 0.8f
            setUp(e)
            enemies.add(e)
        }
        syncFoe()
        state = State.INTRO
        stateTimer = INTRO_TIME
        attackGap = 0f
        val heal = total(Perk.WAVE_HEAL)
        if (heal > 0f && n > 1) engine.healPlayer(heal)
        // Opening volleys chip every enemy (never down to 0: the wave still has to be fought).
        val opening = total(Perk.OPENING) * hpK + total(Perk.STARFALL) * hpK
        if (opening > 0f) for (e in enemies) e.hp = max(1f, e.hp - opening)
        syncFoe()
        aegisReady = has(Perk.AEGIS)
        guardLeft = total(Perk.GUARD).roundToInt()
        onCue?.invoke(Cue.WAVE, null, n, null)
        enemies.firstOrNull { it.kind.miniBoss }?.let { onCue?.invoke(Cue.MINI_BOSS, it, 0, tr(R.string.srv_cue_mini_boss, it.kind.hebrewName)) }
        val fresh = EnemyKind.entries.firstOrNull { it.firstWave == n && it != EnemyKind.APPRENTICE && !it.miniBoss }
        if (fresh != null) onCue?.invoke(Cue.NEW_KIND, enemies.firstOrNull { it.kind == fresh }, 0, fresh.intro)
        knownKinds?.let { known ->
            val unseen = enemies.map { it.kind }.distinct().filter { it.hasCard && it !in known }
            if (unseen.isNotEmpty()) {
                _firstSight.value = unseen
                engine.paused = true
            }
        }
    }

    /** Starting timers of the kinds that have them. */
    private fun setUp(e: Enemy) {
        when (e.kind) {
            EnemyKind.BOMBER -> e.guard = BOMB_FUSE * max(0.7f, cadenceK) + rnd.nextFloat() * 2f
            EnemyKind.MIRROR_KNIGHT -> e.cycle = 2f + rnd.nextFloat() * 2f
            else -> Unit
        }
    }

    /** Kinds of creature seen in this run so far (the "new enemy" card shows each once ever). */
    val kindsInWave: Set<EnemyKind> get() = enemies.map { it.kind }.toSet()

    fun pick(u: Upgrade) {
        val offered = _choice.value ?: return
        if (u !in offered && !available(u)) return
        val before = stack(u)
        stacks[u.ordinal] = before + 1
        val me = engine.me
        val gain = u.total(before + 1) - u.total(before)
        when (u.perk) {
            Perk.MANA -> me.manaRegen = DuelEngine.MANA_REGEN * (1f + total(Perk.MANA))
            Perk.VITALITY -> { me.maxHp += gain; me.hp = min(me.maxHp, me.hp + gain) }
            Perk.MAX_MANA -> { me.maxMana += gain; me.mana = min(me.maxMana, me.mana + gain) }
            Perk.ARCHMAGE -> { me.maxMana += ARCHMAGE_MANA; me.mana = min(me.maxMana, me.mana + ARCHMAGE_MANA) }
            Perk.FULL_HEAL -> me.hp = me.maxHp
            Perk.TREASURE -> score += addScore(u.perk.base * wave)
            else -> Unit
        }
        nextWave()
    }

    /** No upgrade this time: a few points instead, and on to the next wave. */
    fun skip() {
        if (_choice.value == null) return
        score += skipPoints
        nextWave()
    }

    /** Points for skipping the upgrade. */
    val skipPoints: Int get() = addScore(SKIP_POINTS * wave.toFloat())

    /** Three new choices (different from the ones shown, where the pool allows). */
    fun reroll() {
        val shown = _choice.value ?: return
        if (rerolls <= 0) return
        rerolls--
        _choice.value = offers(shown.toSet())
    }

    private fun nextWave() {
        _choice.value = null
        engine.paused = false
        startWave(wave + 1)
    }

    /** Whether [u] can be offered now: not maxed, and useful with this loadout at this wave. */
    fun available(u: Upgrade): Boolean {
        if (u.tier == UpgradeTier.BONUS) return true
        if (stack(u) >= u.maxStacks) return false
        if (u.tier == UpgradeTier.LEGENDARY && wave < LEGENDARY_FROM) return false
        val spells = engine.playerSpells
        u.spell?.let { return it in spells }
        u.element?.let { el -> return spells.any { it.damage > 0f && (it.element == el || it.element2 == el) } }
        return when (u.perk) {
            Perk.CRIT_POWER -> has(Perk.CRIT)
            Perk.SHIELD -> Spell.SHIELD in spells
            Perk.GOLEM_BANE -> wave + 1 >= EnemyKind.GOLEM.firstWave
            Perk.HEALER_BANE -> wave + 1 >= EnemyKind.HEALER.firstWave
            Perk.IMP_BANE -> wave + 1 >= EnemyKind.IMP.firstWave
            Perk.WARLOCK_BANE -> wave + 1 >= EnemyKind.WARLOCK.firstWave
            else -> true
        }
    }

    /**
     * Always three different, valid upgrades: weighted by rarity from what's left, and bonus
     * choices (full heal, treasure, a power shard) fill in when the pool runs short.
     */
    fun offers(exclude: Set<Upgrade> = emptySet()): List<Upgrade> {
        val pool = Upgrade.entries.filter { it.tier != UpgradeTier.BONUS && it !in exclude && available(it) }.toMutableList()
        val out = ArrayList<Upgrade>(3)
        while (out.size < 3 && pool.isNotEmpty()) {
            val sum = pool.sumOf { it.tier.weight.toDouble() }.toFloat()
            var r = rnd.nextFloat() * sum
            val chosen = pool.firstOrNull { r -= it.tier.weight; r <= 0f } ?: pool.last()
            pool.remove(chosen)
            out.add(chosen)
        }
        // Now and then a bonus choice even when the pool is full; always when it is short.
        val bonus = Upgrade.entries.filter { it.tier == UpgradeTier.BONUS && it !in out }.shuffled(rnd).toMutableList()
        if (out.size == 3 && rnd.nextFloat() < BONUS_CHANCE) out[2] = bonus.removeAt(0)
        while (out.size < 3) out.add(bonus.removeAt(0))
        return out
    }

    private fun addScore(points: Float): Int = (points * (1f + total(Perk.SCORE) + total(Perk.MIDAS))).toInt()

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    override fun update(dt: Float) {
        for (e in enemies) {
            e.flash = max(0f, e.flash - dt * 3f)
            e.healed = max(0f, e.healed - dt * 1.5f)
            if (e.alive) e.appear = min(1f, e.appear + dt * 1.4f) else e.dying = max(0f, e.dying - dt * 1.6f)
        }
        if (engine.phase.value != Phase.FIGHT) return
        shareOtherDamage()
        when (state) {
            State.INTRO -> {
                stateTimer -= dt
                if (stateTimer <= 0f) state = State.FIGHT
            }
            State.FIGHT -> {
                regen(dt)
                fight(dt)
                if (living.isEmpty()) waveCleared()
            }
            State.CLEARED -> {
                stateTimer -= dt
                if (stateTimer <= 0f) {
                    state = State.CHOOSING
                    _choice.value = offers()
                    engine.paused = true
                }
            }
            State.CHOOSING -> Unit
        }
        syncFoe()
    }

    /** Regeneration perks heal in whole points (one number a second, not a stream of crumbs). */
    private fun regen(dt: Float) {
        val rate = total(Perk.REGEN) + total(Perk.EVERLASTING)
        if (rate <= 0f) return
        regenAcc += rate * dt
        if (regenAcc >= 1f) {
            val n = regenAcc.toInt().toFloat()
            regenAcc -= n
            engine.healPlayer(n)
        }
    }

    private fun fight(dt: Float) {
        attackGap = max(0f, attackGap - dt)
        val foe = engine.foe
        for (e in enemies.toList()) {
            if (!e.alive) continue
            e.blink = max(0f, e.blink - dt * 2f)
            when (e.kind) {
                EnemyKind.MIRROR_KNIGHT -> if (e.guard > 0f) e.guard = max(0f, e.guard - dt) else {
                    e.cycle -= dt
                    if (e.cycle <= 0f && e.drawing == null) { e.guard = MIRROR_TIME; e.cycle = 5.5f + rnd.nextFloat() * 2f }
                }
                EnemyKind.ASSASSIN -> e.guard = max(0f, e.guard - dt)
                EnemyKind.BOMBER -> {
                    e.guard -= dt
                    if (e.guard <= 0f) { explode(e); continue }
                }
                else -> Unit
            }
            e.seen += ((if (e.hidden) 0.12f else 1f) - e.seen) * min(1f, dt * 5f)
            if (e.kind.passive) continue
            val sp = e.drawing
            if (sp != null) {
                e.drawT += dt
                if (e.drawT >= e.drawTotal) {
                    e.drawing = null
                    release(e, sp)
                }
                continue
            }
            e.timer -= dt
            if (e.timer > 0f || attackGap > 0f || !foe.canCast) continue
            // This enemy starts drawing its rune.
            val heal = if (e.kind == EnemyKind.HEALER) living.filter { it !== e && it.hp < it.maxHp * 0.85f }.minByOrNull { it.hp / it.maxHp } else null
            e.healTarget = heal
            e.reviveTarget = if (e.kind == EnemyKind.NECROMANCER && !e.revived) enemies.firstOrNull { canRevive(it) } else null
            val big = e.kind.miniBoss && (e.attacks + 1) % 3 == 0
            e.drawing = when {
                heal != null -> Spell.HEAL
                e.reviveTarget != null -> Spell.HEAL
                e.kind == EnemyKind.WARLOCK -> if (rnd.nextFloat() < 0.4f) Spell.LIGHTNING else Spell.METEOR
                e.kind == EnemyKind.GOLEM -> Spell.METEOR
                e.kind == EnemyKind.APPRENTICE -> if (rnd.nextFloat() < 0.5f) Spell.ICE else Spell.FIREBALL
                e.kind == EnemyKind.HEALER -> Spell.ICE
                else -> runeOf(e.kind, big)
            }
            e.drawT = 0f
            e.drawTotal = e.kind.drawTime * (1f + total(Perk.LONG_RUNES)) * (if (big) 1.5f else 1f)
            e.timer = (e.kind.cadenceLo + rnd.nextFloat() * (e.kind.cadenceHi - e.kind.cadenceLo)) * cadenceK * (1f + total(Perk.SLOW))
            attackGap = gap * (if (e.kind == EnemyKind.IMP) 0.5f else 1f)
        }
    }

    /** The rune is finished: the spell flies (or the healer mends a friend). */
    private fun release(e: Enemy, rune: Spell) {
        val d = e.kind.damage * damageK * (1f - min(MAX_ARMOR, total(Perk.ARMOR)))
        val healing = (e.kind == EnemyKind.HEALER || e.kind == EnemyKind.NECROMANCER) && rune == Spell.HEAL
        if (!healing) {
            if (aegisReady) {
                aegisReady = false
                onCue?.invoke(Cue.PERK, e, 0, tr(R.string.srvup_blocked))
                e.healTarget = null
                return
            }
            if (rnd.nextFloat() < min(MAX_FIZZLE, total(Perk.FIZZLE))) {
                onCue?.invoke(Cue.PERK, e, 0, tr(R.string.srvup_fizzled))
                e.healTarget = null
                return
            }
        }
        when (e.kind) {
            EnemyKind.HEALER -> {
                val t = e.healTarget
                if (rune == Spell.HEAL && t != null && t.alive) {
                    val amount = min(t.maxHp - t.hp, HEALER_HEAL * hpK)
                    t.hp += amount
                    t.healed = 1f
                    onCue?.invoke(Cue.HEAL, t, amount.toInt(), null)
                } else {
                    engine.bossCast(Spell.FIREBALL, d, 1.45f, ShotKind.FROST_ORB, lane = e.lane, mana = 0f)
                }
            }
            EnemyKind.APPRENTICE ->
                if (rune == Spell.ICE) engine.bossCast(Spell.FIREBALL, d, 1.4f, ShotKind.FROST_ORB, lane = e.lane, mana = 0f)
                else engine.bossCast(Spell.FIREBALL, d, 1.35f, lane = e.lane, mana = 0f)
            EnemyKind.IMP -> engine.bossCast(Spell.FIREBALL, d, 1.05f, curve = (rnd.nextFloat() - 0.5f) * 1.6f, lane = e.lane, mana = 0f)
            EnemyKind.GOLEM -> engine.bossCast(Spell.FIREBALL, d, 1.9f, ShotKind.BOULDER, curve = (rnd.nextFloat() - 0.5f) * 0.4f, lane = e.lane, mana = 0f)
            EnemyKind.WARLOCK ->
                if (rune == Spell.LIGHTNING) engine.bossCast(Spell.LIGHTNING, d * 0.8f, 0.75f, lane = e.lane, mana = 0f)
                else engine.bossCast(Spell.FIREBALL, d, 1.2f, ShotKind.SHADOW, lane = e.lane, mana = 0f)
            else -> releaseLater(e, rune, d)
        }
        e.healTarget = null
        e.reviveTarget = null
    }

    private fun runeOf(k: EnemyKind, big: Boolean): Spell = when (k) {
        EnemyKind.WISP, EnemyKind.FROST_WITCH -> Spell.ICE
        EnemyKind.SKELETON -> Spell.THORNS
        EnemyKind.SLIME, EnemyKind.SLIMELING -> Spell.POISON_CLOUD
        EnemyKind.MIRROR_KNIGHT -> Spell.LIGHT_BEAM
        EnemyKind.NECROMANCER, EnemyKind.ASSASSIN -> Spell.SHADOW_BOLT
        EnemyKind.STORM -> Spell.LIGHTNING
        EnemyKind.DRAKE -> Spell.LAVA_BURST
        EnemyKind.BATS -> Spell.BLOOD_PACT
        EnemyKind.TROLL_KING -> if (big) Spell.EARTHQUAKE else Spell.METEOR
        EnemyKind.BANSHEE -> if (big) Spell.CURSE else Spell.SHADOW_BOLT
        EnemyKind.BONE_DRAGON -> if (big) Spell.NOVA else Spell.FIREBALL
        EnemyKind.DEMON_LORD -> if (big) Spell.FAMILIAR else Spell.FIREBALL
        else -> Spell.FIREBALL
    }

    private fun shot(spell: Spell, d: Float, travel: Float, kind: ShotKind, lane: Float, curve: Float = (rnd.nextFloat() - 0.5f) * 1.0f, hit: Hit? = null) {
        val p = engine.bossCast(spell, d, travel, kind, curve = curve, lane = lane, mana = 0f) ?: return
        if (hit != null) {
            if (shotEffects.size > 64) shotEffects.clear()
            shotEffects[p.id] = hit
        }
    }

    /** A shot a moment later, if the caster still stands and the wave goes on. */
    private fun shotLater(e: Enemy, delay: Float, block: () -> Unit) {
        engine.schedule(delay) { if (e.alive && state == State.FIGHT) block() }
    }

    /** The attacks of the creatures after wave 10 and of the mini-bosses. */
    private fun releaseLater(e: Enemy, rune: Spell, d: Float) {
        e.attacks++
        val big = e.kind.miniBoss && e.attacks % 3 == 0
        when (e.kind) {
            EnemyKind.WISP -> {
                shot(Spell.FIREBALL, d, 1.1f, ShotKind.FROST_ORB, e.lane)
                jump(e)
            }
            EnemyKind.SKELETON -> {
                shot(Spell.FIREBALL, d, 1.0f, ShotKind.DAGGER, e.lane, 0.1f)
                shotLater(e, 0.3f) { shot(Spell.FIREBALL, d, 1.0f, ShotKind.DAGGER, e.lane, -0.1f) }
            }
            EnemyKind.SLIME, EnemyKind.SLIMELING -> shot(Spell.FIREBALL, d, 1.4f, ShotKind.STINGER, e.lane, hit = Hit.ACID)
            EnemyKind.MIRROR_KNIGHT -> shot(Spell.FIREBALL, d, 1.2f, ShotKind.SCYTHE, e.lane)
            EnemyKind.FROST_WITCH -> shot(Spell.FIREBALL, d, 1.35f, ShotKind.FROST_ORB, e.lane, hit = Hit.FROST)
            EnemyKind.NECROMANCER -> {
                val t = enemies.firstOrNull { canRevive(it) }
                if (rune == Spell.HEAL && t != null) revive(e, t)
                else shot(Spell.FIREBALL, d, 1.25f, ShotKind.SHADOW, e.lane)
            }
            EnemyKind.STORM -> shot(Spell.LIGHTNING, d * 0.85f, 0.7f, ShotKind.NORMAL, e.lane)
            EnemyKind.ASSASSIN -> {
                e.guard = ASSASSIN_SEEN
                shot(Spell.FIREBALL, d, 0.9f, ShotKind.DAGGER, e.lane, 0f)
            }
            EnemyKind.DRAKE -> for (i in 0 until 3) {
                if (i == 0) shot(Spell.FIREBALL, d, 1.2f, ShotKind.NORMAL, e.lane, -0.5f)
                else shotLater(e, 0.3f * i) { shot(Spell.FIREBALL, d, 1.2f, ShotKind.NORMAL, e.lane, -0.5f + i * 0.5f) }
            }
            EnemyKind.BATS -> shot(Spell.FIREBALL, d, 0.95f, ShotKind.BAT, e.lane, hit = Hit.BITE)
            EnemyKind.TROLL_KING ->
                if (big) shot(Spell.FIREBALL, d * 1.4f, 1.6f, ShotKind.BOULDER, e.lane, 0f, Hit.SLAM)
                else shot(Spell.FIREBALL, d, 1.5f, ShotKind.BOULDER, e.lane)
            EnemyKind.BANSHEE -> {
                if (big) {
                    val spells = engine.playerSpells.filter { it.damage > 0f && !engine.me.isSealed(it) }
                    if (spells.isNotEmpty()) {
                        engine.sealSpell(Side.ME, spells[rnd.nextInt(spells.size)], BANSHEE_SEAL)
                        onCue?.invoke(Cue.EVENT, e, 0, tr(R.string.srv_cue_sealed))
                    }
                }
                shot(Spell.FIREBALL, d, 1.15f, ShotKind.SHADOW, e.lane)
            }
            EnemyKind.BONE_DRAGON ->
                if (big) for ((i, l) in floatArrayOf(-1f, 0f, 1f).withIndex()) {
                    if (i == 0) shot(Spell.FIREBALL, d, 1.3f, ShotKind.FANG, l, 0f)
                    else shotLater(e, 0.22f * i) { shot(Spell.FIREBALL, d, 1.3f, ShotKind.FANG, l, 0f) }
                } else shot(Spell.FIREBALL, d, 1.3f, ShotKind.FANG, e.lane)
            EnemyKind.DEMON_LORD -> {
                if (big) summonImp(e)
                shot(Spell.FIREBALL, d, 1.25f, ShotKind.NORMAL, e.lane)
            }
            else -> shot(Spell.FIREBALL, d, 1.3f, ShotKind.NORMAL, e.lane)
        }
    }

    /** The wisp jumps: it swaps places with another creature, or drifts along an empty field. */
    private fun jump(e: Enemy) {
        val others = living.filter { it !== e }
        if (others.isNotEmpty()) {
            val o = others[rnd.nextInt(others.size)]
            val l = o.lane; val y = o.yOff
            o.lane = e.lane; o.yOff = e.yOff
            e.lane = l; e.yOff = y
        } else {
            var l: Float
            do { l = (rnd.nextFloat() - 0.5f) * 1.8f } while (abs(l - e.lane) < 0.5f)
            e.lane = l
        }
        e.blink = 1f
    }

    private fun canRevive(t: Enemy) = !t.alive && !t.revived && t.kind != EnemyKind.SLIMELING && !t.kind.passive && !t.kind.miniBoss && t.kind != EnemyKind.NECROMANCER

    private fun revive(n: Enemy, t: Enemy) {
        n.revived = true
        t.revived = true
        t.hp = t.maxHp * REVIVE_HP
        t.dying = 0f
        t.appear = 0f
        t.drawing = null
        t.timer = 1.5f
        t.healed = 1f
        onCue?.invoke(Cue.EVENT, t, 0, tr(R.string.srv_cue_revived, t.kind.hebrewName))
    }

    private fun summonImp(e: Enemy) {
        if (living.size >= 4) return
        val taken = living.map { it.lane }
        val lane = LANES[3].filter { l -> taken.none { abs(it - l) < 0.3f } }.minByOrNull { abs(it - e.lane) } ?: return
        val imp = Enemy(nextId++, EnemyKind.IMP, lane, EnemyKind.IMP.hp * hpK, -0.5f)
        imp.timer = 1.2f
        enemies.add(imp)
        onCue?.invoke(Cue.EVENT, imp, 0, tr(R.string.srv_cue_summon))
    }

    /** The beetle's fuse ran out: a blast at the player (a shield stops it), and it is gone. */
    private fun explode(e: Enemy) {
        val d = e.kind.damage * damageK * (1f - min(MAX_ARMOR, total(Perk.ARMOR)))
        shot(Spell.FIREBALL, d, 0.75f, ShotKind.LAVA, e.lane, 0f)
        e.hp = 0f
        e.dying = 1f
        e.drawing = null
        onCue?.invoke(Cue.BOOM, e, 0, tr(R.string.srv_cue_boom))
    }

    /** A burst slime leaves two little ones. */
    private fun split(e: Enemy) {
        for (side in intArrayOf(-1, 1)) {
            val s = Enemy(nextId++, EnemyKind.SLIMELING, (e.lane + side * 0.3f).coerceIn(-1.2f, 1.2f), EnemyKind.SLIMELING.hp * hpK, e.yOff + 0.3f)
            s.timer = 1.6f + rnd.nextFloat()
            enemies.add(s)
        }
        onCue?.invoke(Cue.EVENT, e, 0, tr(R.string.srv_cue_split))
    }

    private fun waveCleared() {
        state = State.CLEARED
        stateTimer = CLEAR_TIME
        // Spells still flying at the player fade away.
        engine.projectiles.removeAll { it.from == Side.FOE }
        var bonus = WAVE_BONUS * wave * (1f + total(Perk.WAVE_BONUS))
        if (!hurtThisWave) bonus *= 1.5f
        val points = addScore(bonus)
        score += points
        if (!hurtThisWave && has(Perk.PERFECT_HEAL)) engine.healPlayer(total(Perk.PERFECT_HEAL))
        if (wave % REROLL_EVERY == 0) rerolls++
        onCue?.invoke(if (hurtThisWave) Cue.CLEARED else Cue.PERFECT, null, points, null)
    }

    /** Keeps the engine's foe in step with the horde (its HP bar is the sum). */
    private fun syncFoe() {
        val foe = engine.foe
        var hp = 0f; var max = 0f
        for (e in enemies) { max += e.maxHp; if (e.alive) hp += e.hp }
        foe.maxHp = max(1f, max)
        foe.hp = hp
        foe.ghostHp = min(foe.ghostHp, foe.maxHp)
    }

    /** Damage that didn't come through a spell (burns, chain lightning...) hits the last target. */
    private fun shareOtherDamage() {
        var diff = living.sumOf { it.hp.toDouble() }.toFloat() - engine.foe.hp
        if (diff <= 0.01f) return
        val order = listOfNotNull(lastTarget?.takeIf { it.alive }) + living
        for (e in order) {
            if (diff <= 0f) break
            if (!e.alive || e.kind == EnemyKind.GOLEM) continue
            val part = min(e.hp, diff)
            e.hp -= part
            e.flash = max(e.flash, 0.5f)
            diff -= part
            if (!e.alive) kill(e)
        }
    }

    private fun kill(e: Enemy) {
        e.hp = 0f
        e.dying = 1f
        e.drawing = null
        kills++
        killStreak++
        bestStreak = max(bestStreak, killStreak)
        val pts = addScore(e.kind.points * (1f + 0.1f * (wave - 1)) * multiplier)
        score += pts
        multiplier = min(MAX_MULTIPLIER + total(Perk.MULT_CAP).roundToInt(), multiplier + 0.25f)
        val heal = total(Perk.VAMPIRE)
        if (heal > 0f) engine.healPlayer(heal)
        val me = engine.me
        if (has(Perk.MANA_KILL)) me.mana = min(me.maxMana, me.mana + total(Perk.MANA_KILL))
        if (has(Perk.KILL_HASTE)) { val cut = total(Perk.KILL_HASTE); for (i in me.cooldowns.indices) me.cooldowns[i] = max(0f, me.cooldowns[i] - cut) }
        if (has(Perk.SOUL_HARVEST)) soulKills++
        onCue?.invoke(Cue.KILL, e, pts, null)
        if (e.kind == EnemyKind.SLIME) split(e)
    }

    // ------------------------------------------------------------------
    // Targeting
    // ------------------------------------------------------------------

    /** The living enemy closest to [lane] (the player always hits someone). */
    fun enemyAt(lane: Float): Enemy? = living.minByOrNull { abs(it.lane - lane) }

    override fun onPlayerHit(p: Projectile): Outcome? {
        val e = aimed.remove(p.id)?.takeIf { it.alive } ?: enemyAt(p.lane) ?: return Outcome.MISS
        p.lane = e.lane
        if (e.kind == EnemyKind.GOLEM && !p.has(Spell.LIGHTNING) && p.kind != ShotKind.LEGENDARY) {
            e.flash = 0.4f
            onCue?.invoke(Cue.IMMUNE, e, 0, null)
            return Outcome.MISS
        }
        resists(e, p)?.let { why ->
            e.flash = 0.3f
            onCue?.invoke(Cue.EVENT, e, 0, why)
            return Outcome.MISS
        }
        if (aimed.size > 64) aimed.clear()
        aimed[p.id] = e
        return null
    }

    /** Why [e] shrugs off [p], or null when it is hit. Legendary shots get through everything. */
    fun resists(e: Enemy, p: Projectile): String? {
        if (p.kind == ShotKind.LEGENDARY) return null
        val combo = p.combo != null || p.dual
        val spells = listOfNotNull(p.spell, p.partner)
        return when {
            e.kind == EnemyKind.MIRROR_KNIGHT && e.guard > 0f && !combo -> tr(R.string.srv_cue_deflected)
            e.hidden -> tr(R.string.srv_cue_hidden)
            e.kind == EnemyKind.STORM && spells.all { it == Spell.LIGHTNING } -> tr(R.string.srv_cue_no_lightning)
            e.kind == EnemyKind.DRAKE && spells.all { it.element == Element.FIRE && it.element2 == null } -> tr(R.string.srv_cue_no_fire)
            else -> null
        }
    }

    override fun damageToBoss(p: Projectile, damage: Float): Float {
        val e = aimed.remove(p.id)?.takeIf { it.alive } ?: return 0f
        var k = 1f + damageBonus(p, e)
        if (e.kind == EnemyKind.STORM && p.has(Spell.ICE)) k *= STORM_ICE_K
        if (e.kind != EnemyKind.TOTEM && living.any { it.kind == EnemyKind.TOTEM }) {
            k *= TOTEM_K
            if (rnd.nextFloat() < 0.3f) onCue?.invoke(Cue.EVENT, e, 0, tr(R.string.srv_cue_shielded))
        }
        if (rnd.nextFloat() < min(MAX_CRIT, total(Perk.CRIT))) {
            k *= 2f + total(Perk.CRIT_POWER)
            onCue?.invoke(Cue.PERK, e, 0, tr(R.string.srvup_crit_hit))
        }
        val dealt = min(damage * k, e.hp)
        e.hp -= dealt
        e.flash = 1f
        lastTarget = e
        if (!e.alive) kill(e)
        // Some of the hit spills onto the others.
        val splash = total(Perk.SPLASH)
        if (splash > 0f) living.filter { it !== e }.minByOrNull { abs(it.lane - e.lane) }?.let { spill(it, dealt * splash, p) }
        if (has(Perk.CHAIN_STORM)) for (o in living.filter { it !== e }) spill(o, dealt * total(Perk.CHAIN_STORM), p)
        return dealt
    }

    /** Extra damage (as a share) [p] deals to [e] from every upgrade that applies. */
    fun damageBonus(p: Projectile, e: Enemy): Float {
        var k = 0f
        for (s in listOfNotNull(p.spell, p.partner)) Upgrade.forSpell(s)?.let { k += it.total(stack(it)) }
        val elements = listOfNotNull(p.spell.element, p.spell.element2, p.partner?.element, p.partner?.element2).toSet()
        for (el in elements) Upgrade.forElement(el).let { k += it.total(stack(it)) }
        k += total(Perk.ALL_DAMAGE) + total(Perk.POWER_SHARD) + total(Perk.ARCHMAGE) + soulKills * Perk.SOUL_HARVEST.base
        if (p.combo != null || p.dual) k += total(Perk.COMBO)
        if (p.dual) k += total(Perk.DUAL)
        if (e.hp < e.maxHp * EXECUTE_BELOW) k += total(Perk.EXECUTE)
        if (e.hp >= e.maxHp - 0.01f) k += total(Perk.FIRST_STRIKE)
        k += total(Perk.STREAK) * (multiplier - 1f) / 0.25f
        val me = engine.me
        if (me.hp < me.maxHp * LAST_STAND_BELOW) k += total(Perk.LAST_STAND)
        k += when (e.kind) {
            EnemyKind.GOLEM -> total(Perk.GOLEM_BANE)
            EnemyKind.HEALER -> total(Perk.HEALER_BANE)
            EnemyKind.IMP -> total(Perk.IMP_BANE)
            EnemyKind.WARLOCK -> total(Perk.WARLOCK_BANE)
            EnemyKind.APPRENTICE -> total(Perk.APPRENTICE_BANE)
            else -> 0f
        }
        return k
    }

    /** Spilled damage: golems shrug it off unless the spell carries lightning. */
    private fun spill(o: Enemy, amount: Float, p: Projectile) {
        if (!o.alive || amount <= 0f) return
        if (o.kind == EnemyKind.GOLEM && !p.has(Spell.LIGHTNING)) return
        o.hp -= min(o.hp, amount)
        o.flash = max(o.flash, 0.6f)
        if (!o.alive) kill(o)
    }

    override fun onPlayerDamaged(p: Projectile, damage: Float, outcome: Outcome) {
        val hit = shotEffects.remove(p.id)
        if (damage <= 0f) return
        hurtThisWave = true
        when (hit) {
            Hit.ACID -> engine.poison(Side.ME, ACID_DPS * damageK)
            Hit.FROST -> engine.slowDown(Side.ME, FROST_SLOW, 0.8f)
            Hit.SLAM -> {
                engine.stun(Side.ME, TROLL_STUN)
                onCue?.invoke(Cue.EVENT, null, 0, tr(R.string.srv_cue_stunned))
            }
            Hit.BITE -> {
                val l = living
                if (l.isNotEmpty()) for (o in l) {
                    val amount = min(o.maxHp - o.hp, damage * BAT_DRAIN / l.size)
                    if (amount > 0f) { o.hp += amount; o.healed = 1f }
                }
            }
            null -> Unit
        }
        // Thorns: the caster in that lane takes some of it back.
        val thorns = total(Perk.THORNS)
        if (thorns > 0f) enemyAt(p.lane)?.let { if (it.kind != EnemyKind.GOLEM) { it.hp -= min(it.hp, damage * thorns); it.flash = 0.6f; if (!it.alive) kill(it) } }
        if (guardLeft > 0) { guardLeft--; return }
        multiplier = 1f
        killStreak = 0
    }

    /** The Phoenix Feather: once per run the player rises again with half their HP. */
    override fun rescuePlayer(): Boolean {
        if (!has(Perk.PHOENIX) || phoenixUsed) return false
        phoenixUsed = true
        val me = engine.me
        me.hp = me.maxHp * Perk.PHOENIX.base
        me.ghostHp = me.hp
        onCue?.invoke(Cue.PERK, null, 0, tr(R.string.srvup_reborn))
        return true
    }

    override fun onPlayerCast(spell: Spell, p: Projectile?, combo: Combo?) {
        spellsCast++
        val me = engine.me
        if (spell == Spell.SHIELD && has(Perk.SHIELD)) {
            me.shield = max(me.shield, Spell.SHIELD_DURATION * (1f + total(Perk.SHIELD)))
        }
        val haste = min(MAX_HASTE, total(Perk.HASTE) + total(Perk.TIME_LORD))
        if (haste > 0f) me.cooldowns[spell.id] *= 1f - haste
        val thrift = min(MAX_THRIFT, total(Perk.THRIFT))
        if (thrift > 0f) me.mana = min(me.maxMana, me.mana + spell.manaCost * thrift)
        if (combo != null && has(Perk.COMBO_HEAL)) engine.healPlayer(total(Perk.COMBO_HEAL))
        if (combo != null) {
            val pts = addScore(when (combo.tier) {
                Combo.Tier.REGULAR -> 50
                Combo.Tier.STRONG -> 100
                Combo.Tier.TRIPLE -> 250
            } * multiplier)
            score += pts
            if (bestCombo == null || combo.tier.ordinal >= bestCombo!!.tier.ordinal) bestCombo = combo
            onCue?.invoke(Cue.COMBO, null, pts, combo.hebrewName)
        }
    }

    /** The horde never "falls": a new wave always comes. Only the player's death ends the run. */
    override fun preventKnockout(): Boolean = true

    override fun say(m: AiLines.Moment, force: Boolean) {}

    /** Waves fully survived. */
    /** The player left the run (it counts as a fall: score, XP and records are kept). */
    var retreated = false
        private set

    /** Ends the run now, from any moment (mid-wave, paused, or while picking an upgrade). */
    fun retreat() {
        if (engine.phase.value == Phase.OVER) return
        retreated = true
        _choice.value = null
        _firstSight.value = emptyList()
        engine.concede(Side.ME)
    }

    val wavesSurvived: Int get() = if (state == State.CLEARED || state == State.CHOOSING) wave else wave - 1

    companion object {
        val ONE_AT_A_TIME = setOf(EnemyKind.TOTEM, EnemyKind.BOMBER, EnemyKind.NECROMANCER, EnemyKind.ASSASSIN)

        /** Lanes for 1..4 enemies. */
        val LANES = arrayOf(
            floatArrayOf(0f),
            floatArrayOf(-0.55f, 0.55f),
            floatArrayOf(-0.95f, 0f, 0.95f),
            floatArrayOf(-1.1f, -0.37f, 0.37f, 1.1f),
        )
        const val INTRO_TIME = 2.2f
        const val CLEAR_TIME = 1.8f
        const val WAVE_BONUS = 100
        const val MAX_MULTIPLIER = 4f
        const val HEALER_HEAL = 12f
        const val WAVE_HEAL_HP = 12f
        const val VITALITY_HP = 15f
        const val VAMPIRE_HP = 3f
        const val START_REROLLS = 2
        /** Another reroll every this many waves. */
        const val REROLL_EVERY = 10
        const val SKIP_POINTS = 60
        const val LEGENDARY_FROM = 5
        const val BONUS_CHANCE = 0.12f
        const val ARCHMAGE_MANA = 20f
        const val EXECUTE_BELOW = 0.35f
        const val LAST_STAND_BELOW = 0.35f
        // Caps, so stacking never makes the run trivial.
        const val MAX_ARMOR = 0.6f
        const val MAX_FIZZLE = 0.3f
        const val MAX_CRIT = 0.4f
        const val MAX_HASTE = 0.6f
        const val MAX_THRIFT = 0.5f
        /** A mini-boss every this many waves. */
        const val MINI_BOSS_EVERY = 10
        const val BOMB_FUSE = 11f
        const val MIRROR_TIME = 2.4f
        const val ASSASSIN_SEEN = 2.2f
        const val REVIVE_HP = 0.5f
        const val TOTEM_K = 0.6f
        const val STORM_ICE_K = 1.5f
        const val ACID_DPS = 1.2f
        const val FROST_SLOW = 3f
        const val TROLL_STUN = 1.1f
        const val BANSHEE_SEAL = 5f
        const val BAT_DRAIN = 0.8f

        /** The enemies of wave [n]: more of them, and new kinds every few waves. */
        fun composition(n: Int, rnd: Random): List<EnemyKind> {
            // Every 10 waves: a mini-boss in the middle with an escort on each side.
            if (n % MINI_BOSS_EVERY == 0) {
                val minis = EnemyKind.miniBosses
                val boss = minis[(n / MINI_BOSS_EVERY - 1) % minis.size]
                val pool = EnemyKind.entries.filter { it.firstWave <= n && !it.miniBoss && it !in ONE_AT_A_TIME && it != EnemyKind.HEALER && it != EnemyKind.SLIMELING }
                val fresh = EnemyKind.entries.firstOrNull { it.firstWave == n && !it.miniBoss }
                val a = fresh ?: pool[rnd.nextInt(pool.size)]
                val b = pool[rnd.nextInt(pool.size)]
                return listOf(a, boss, b)
            }
            val count = when {
                n == 1 -> 1
                n <= 3 -> 2
                n <= 6 -> 3
                n < 10 -> if (n % 2 == 0) 4 else 3
                else -> 4
            }
            val open = EnemyKind.entries.filter { it.firstWave <= n && !it.miniBoss }
            val out = ArrayList<EnemyKind>()
            // A kind that appears for the first time is always in its first wave.
            open.firstOrNull { it.firstWave == n }?.let { out.add(it) }
            while (out.size < count) {
                val k = open[rnd.nextInt(open.size)]
                if (k == EnemyKind.HEALER && (out.contains(EnemyKind.HEALER) || count < 2)) continue
                if (k == EnemyKind.GOLEM && out.count { it == EnemyKind.GOLEM } >= (if (n >= 12) 2 else 1)) continue
                if (k == EnemyKind.WARLOCK && out.count { it == EnemyKind.WARLOCK } >= (if (n >= 14) 2 else 1)) continue
                // One of each of these at a time, and never alone.
                if (k in ONE_AT_A_TIME && (k in out || count < 2)) continue
                out.add(k)
            }
            // A healer alone has nobody to heal.
            if (out.size == 1 && out[0] == EnemyKind.HEALER) out[0] = EnemyKind.APPRENTICE
            // At least one creature that fights.
            if (out.all { it.passive }) out[0] = EnemyKind.APPRENTICE
            out.shuffle(rnd)
            return out
        }
    }
}
