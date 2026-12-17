package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.net.FinalBlow
import com.spellcast.duel.net.GroupMember
import com.spellcast.duel.net.GroupMode
import com.spellcast.duel.net.GroupMsg
import com.spellcast.duel.net.MemberRole
import com.spellcast.duel.net.ResultRow
import kotlin.math.max
import kotlin.math.min

/** Projectile ids in a group battle: every seat casts in its own range, so ids never clash between phones. */
object GroupIds {
    const val SEAT_SPAN = 10_000_000

    fun base(seat: Int): Int = seat * SEAT_SPAN

    /** The seat whose cast made projectile [id] (plain ids, combo spawns and reflections alike). */
    fun owner(id: Int): Int = if (id < 0) -1 else (castOf(id) / SEAT_SPAN).coerceIn(0, GroupMember.MAX_FIGHTERS - 1)

    /** The cast a projectile belongs to (a combo spawn's id is derived from its cast's id). */
    fun castOf(id: Int): Int {
        val spawnBase = DuelEngine.SPAWN_ID_BASE
        return when {
            id < spawnBase -> id
            id < SEAT_SPAN -> (id - spawnBase) / 16
            id < 16 * SEAT_SPAN -> id
            else -> (id - spawnBase) / 16
        }
    }
}

/** Which spells can be cast on a teammate in 2 vs 2. */
object GroupRules {
    val SUPPORT = setOf(Spell.SHIELD, Spell.HEAL, Spell.STONE_WALL, Spell.BUBBLE, Spell.VORTEX, Spell.DECOY, Spell.BLINK)
    /** Defenses an attacker sees on the wizard it targets. */
    val MIRRORED = SUPPORT + setOf(Spell.CAGE, Spell.GRAVITY_WELL, Spell.SANDSTORM)
    const val COUNTDOWN = DuelEngine.COUNTDOWN_SECONDS
    const val MAX_HP = DuelEngine.MAX_HP

    fun enemies(mode: GroupMode, a: GroupMember?, b: GroupMember?): Boolean =
        a != null && b != null && a.id != b.id && (mode == GroupMode.FFA || a.team != b.team)

    /** A cast that sends something at its target (not a pure self spell). */
    fun attacks(spell: Spell, partner: Spell?, comboCode: Int): Boolean =
        spell.isProjectile || partner?.isProjectile == true || spell == Spell.FAMILIAR || comboCode != Combo.NONE

    /** Rough damage of a cast that hits (bots resolve with this), with the attacker's upgrades. */
    fun damageOf(spell: Spell, partner: Spell?, comboCode: Int, power: SpellPower = SpellPower.NONE): Float {
        val base = if (partner != null) (spell.damage + partner.damage) * DuelEngine.DUAL_MULTIPLIER else spell.damage
        val combo = if (comboCode != Combo.NONE) Combo.byCode(comboCode) else null
        val k = when {
            combo != null -> power.combo(combo)
            partner != null -> (power.damage(spell) + power.damage(partner)) / 2f
            else -> power.damage(spell)
        }
        return (if (comboCode != Combo.NONE) base * 1.3f else base) * k
    }
}

/**
 * The host's side of a group battle: the room, the authority on who is out and who won, the
 * stats, and the bots. Everything goes out through [out] (to a member id, or [ALL]); the host
 * phone's own player is a member like any other (seat 0). Runs on one thread, with
 * [onMessage] / [tick] called in order (no re-entrancy: the session queues messages).
 */
class GroupHost(
    val code: String,
    private val out: (to: Int, msg: GroupMsg) -> Unit,
    private val rnd: kotlin.random.Random = GameRandom,
) {
    enum class Phase { LOBBY, FIGHT, OVER }

    var mode = GroupMode.FFA
        private set
    var phase = Phase.LOBBY
        private set
    val members = ArrayList<GroupMember>()
    var arena = 0
    private var round = 0
    private var time = 0f
    private var fightStart = 0f

    private val hp = FloatArray(GroupMember.MAX_FIGHTERS)
    private val alive = BooleanArray(GroupMember.MAX_FIGHTERS)
    private val damage = FloatArray(GroupMember.MAX_FIGHTERS)
    private val healing = FloatArray(GroupMember.MAX_FIGHTERS)
    private val kills = IntArray(GroupMember.MAX_FIGHTERS)
    private val bestCombo = IntArray(GroupMember.MAX_FIGHTERS)
    private val bestComboDamage = FloatArray(GroupMember.MAX_FIGHTERS)
    /** When each seat went out (seconds of fight), for the ranking. */
    private val outAt = FloatArray(GroupMember.MAX_FIGHTERS)

    private data class CastRec(val from: Int, val spell: Spell, val partner: Spell?, val combo: Int)
    private val casts = HashMap<Int, CastRec>()
    private data class Hit(val attacker: Int, val rec: CastRec?, val damage: Float)
    private val lastHit = arrayOfNulls<Hit>(GroupMember.MAX_FIGHTERS)
    private var lastOut: Int = -1

    private val bots = HashMap<Int, Bot>()

    /** Called whenever the room changes (lobby UI). */
    var onChange: (() -> Unit)? = null

    fun member(id: Int) = members.firstOrNull { it.id == id }

    /** A member's upgrades as the host applies them (none in a fair battle or with an older phone). */
    fun upgradesOf(id: Int): UpgradeSet =
        if (roster().upgradesCount) UpgradeSet.parse(member(id)?.upgrades) else UpgradeSet.NONE

    /** Everything a member's spells are multiplied by, as the host applies it. */
    fun powerOf(id: Int): SpellPower =
        if (roster().upgradesCount) SpellPower(upgradesOf(id)) else SpellPower.NONE
    val fighters: List<GroupMember> get() = members.filter { it.fighter }.sortedBy { it.id }
    val spectators: List<GroupMember> get() = members.filter { !it.fighter }

    fun hpOf(seat: Int) = hp.getOrElse(seat) { 0f }
    fun isAlive(seat: Int) = alive.getOrElse(seat) { false }

    // ------------------------------------------------------------------
    // The room
    // ------------------------------------------------------------------

    /** The host's own player (seat 0). */
    fun addHost(m: GroupMember) {
        members.removeAll { it.id == 0 }
        members.add(0, m.copy(id = 0, role = MemberRole.PLAYER, team = 0))
        changed()
    }

    /** A guest asks to join. Returns its member id, or -1 when there is no room for it. */
    fun join(j: GroupMsg.Join): Int {
        val m = GroupMember(
            -1, j.name, j.robe, j.glow, j.level, j.hat, j.robeStyle, j.staff, j.colors,
            upgrades = j.upgrades ?: "", knowsUpgrades = j.upgrades != null,
        )
        val id = if (j.spectator || phase == Phase.FIGHT) {
            val used = spectators.map { it.id }.toSet()
            if (used.size >= GroupMember.MAX_SPECTATORS) return -1
            (GroupMember.SPECTATOR_BASE until GroupMember.SPECTATOR_BASE + GroupMember.MAX_SPECTATORS).first { it !in used }
        } else {
            freeSeat() ?: return -1
        }
        val role = if (id >= GroupMember.SPECTATOR_BASE) MemberRole.SPECTATOR else MemberRole.PLAYER
        members.add(m.copy(id = id, role = role, team = if (role == MemberRole.PLAYER) teamFor() else 0))
        out(id, GroupMsg.Welcome(id, PROTOCOL_VERSION))
        out(id, roster())
        if (phase == Phase.FIGHT) {
            // A spectator who arrives mid-battle catches up.
            out(id, GroupMsg.Start(arena, round))
            out(id, GroupMsg.HpTable(hp.toList()))
            for (f in fighters) if (!alive[f.id]) out(id, GroupMsg.Out(f.id, -1, !f.connected))
        }
        changed()
        return id
    }

    private fun freeSeat(): Int? {
        val used = fighters.map { it.id }.toSet()
        return (0 until GroupMember.MAX_FIGHTERS).firstOrNull { it !in used }
    }

    /** The smaller team (2 vs 2 starts balanced). */
    private fun teamFor(): Int = if (fighters.count { it.team == 0 } <= fighters.count { it.team == 1 }) 0 else 1

    fun addBot(): Boolean {
        val seat = freeSeat() ?: return false
        val look = BOT_LOOKS[seat % BOT_LOOKS.size]
        members.add(
            GroupMember(
                seat, BOT_NAMES[(seat + round) % BOT_NAMES.size], look.first, look.second, 8 + seat * 3,
                hat = BOT_HATS[seat % BOT_HATS.size], staff = BOT_STAFFS[seat % BOT_STAFFS.size],
                role = MemberRole.BOT, team = teamFor(),
            )
        )
        changed()
        return true
    }

    fun remove(id: Int) {
        if (id == 0) return
        if (members.removeAll { it.id == id }) changed()
    }

    /** "Fair battle": nobody's spell upgrades count (the default). */
    var fairPlay = false
        private set

    fun setFairPlay(on: Boolean) {
        if (phase == Phase.FIGHT || fairPlay == on) return
        fairPlay = on
        changed()
    }

    fun setMode(m: GroupMode) {
        if (phase == Phase.FIGHT) return
        mode = m
        changed()
    }

    /** Moves a fighter to the other team (2 vs 2, in the lobby). */
    fun switchTeam(id: Int) {
        val i = members.indexOfFirst { it.id == id }
        if (i < 0 || !members[i].fighter || phase == Phase.FIGHT) return
        members[i] = members[i].copy(team = 1 - members[i].team)
        changed()
    }

    /** Why the battle can't start now (Hebrew), or null when it can. */
    fun startProblem(): String? {
        val f = fighters
        if (f.size < 3) return tr(R.string.groupbattle_you_need_at_least_3_wizards_you_can)
        if (mode == GroupMode.TEAMS) {
            if (f.size != 4) return tr(R.string.groupbattle_2_vs_2_mode_needs_exactly_4_wizards)
            if (f.count { it.team == 0 } != 2) return tr(R.string.groupbattle_each_team_needs_2_wizards)
        }
        return null
    }

    private fun changed() {
        out(ALL, roster())
        onChange?.invoke()
    }

    fun roster() = GroupMsg.Roster(code, mode.ordinal, members.sortedBy { it.id }, lobby = phase == Phase.LOBBY, fairPlay = fairPlay)

    // ------------------------------------------------------------------
    // The battle
    // ------------------------------------------------------------------

    fun start(): Boolean {
        if (startProblem() != null || phase == Phase.FIGHT) return false
        round++
        members.removeAll { !it.connected }
        phase = Phase.FIGHT
        casts.clear()
        lastOut = -1
        for (i in 0 until GroupMember.MAX_FIGHTERS) {
            val f = member(i)
            val fighting = f != null && f.fighter
            hp[i] = if (fighting) GroupRules.MAX_HP else 0f
            alive[i] = fighting
            damage[i] = 0f; healing[i] = 0f; kills[i] = 0; bestCombo[i] = 0; bestComboDamage[i] = 0f; outAt[i] = 0f
            lastHit[i] = null
        }
        bots.clear()
        for (f in fighters) if (f.role == MemberRole.BOT) bots[f.id] = Bot(f.id)
        fightStart = time + GroupRules.COUNTDOWN
        out(ALL, roster())
        out(ALL, GroupMsg.Start(arena, round))
        sendHp()
        onChange?.invoke()
        return true
    }

    private val fightTime: Float get() = time - fightStart
    val fighting: Boolean get() = phase == Phase.FIGHT && time >= fightStart

    fun onMessage(from: Int, msg: GroupMsg) {
        when (msg) {
            is GroupMsg.Cast -> onCast(from, msg)
            is GroupMsg.Impact -> onImpact(msg)
            is GroupMsg.MyHp -> if (msg.id == from && phase == Phase.FIGHT && alive.getOrElse(from) { false }) {
                hp[from] = msg.hp.coerceIn(0f, GroupRules.MAX_HP)
                sendHp()
                if (hp[from] <= 0f) eliminate(from, left = false)
            }
            is GroupMsg.Leave -> disconnected(from)
            else -> Unit
        }
    }

    private fun onCast(from: Int, c: GroupMsg.Cast) {
        if (c.from != from || !fighting || !alive.getOrElse(from) { false }) return
        val spell = Spell.byId(c.spellId) ?: return
        val partner = if (c.partnerId == com.spellcast.duel.net.NetMsg.NO_SPELL) null else Spell.byId(c.partnerId)
        val rec = CastRec(from, spell, partner, c.comboCode)
        casts[c.projId] = rec
        if (casts.size > 400) casts.keys.sorted().take(200).forEach { casts.remove(it) }
        val target = member(c.target)
        val me = member(from)
        // Support for a teammate (healing counts toward MVP).
        if (target != null && c.target != from && !GroupRules.enemies(mode, me, target)) {
            if (spell == Spell.HEAL || spell == Spell.BUBBLE) healing[from] += if (spell == Spell.HEAL) Spell.HEAL_AMOUNT else Spell.BUBBLE_HEAL
        }
        out(ALL, c)
        // Bots defend themselves on the host.
        bots[c.target]?.incoming(c, rec)
    }

    private fun onImpact(i: GroupMsg.Impact) {
        if (phase != Phase.FIGHT) return
        out(ALL, i)
        val a = member(i.attacker)
        val d = member(i.defender)
        val rec = casts[i.projId] ?: casts[GroupIds.castOf(i.projId)]
        if (i.damage > 0f && GroupRules.enemies(mode, a, d)) {
            damage[i.attacker] += i.damage
            val combo = rec?.combo ?: Combo.NONE
            if (combo != Combo.NONE && i.damage > bestComboDamage[i.attacker]) {
                bestCombo[i.attacker] = combo
                bestComboDamage[i.attacker] = i.damage
            }
            lastHit[i.defender] = Hit(i.attacker, rec, i.damage)
        }
    }

    private fun eliminate(id: Int, left: Boolean) {
        if (!alive.getOrElse(id) { false }) return
        alive[id] = false
        hp[id] = 0f
        outAt[id] = fightTime
        lastOut = id
        val by = lastHit[id]?.attacker ?: -1
        if (by >= 0 && !left) kills[by]++
        bots.remove(id)
        out(ALL, GroupMsg.Out(id, if (left) -1 else by, left))
        sendHp()
        checkOver()
        onChange?.invoke()
    }

    /** A member's link dropped (or it left). */
    fun disconnected(id: Int) {
        val m = member(id) ?: return
        if (phase == Phase.FIGHT && m.fighter) {
            val i = members.indexOf(m)
            members[i] = m.copy(connected = false)
            out(ALL, roster())
            eliminate(id, left = true)
        } else {
            members.remove(m)
            changed()
        }
    }

    private fun checkOver() {
        if (phase != Phase.FIGHT) return
        val living = (0 until GroupMember.MAX_FIGHTERS).filter { alive[it] }
        val winnerTeam: Int
        when (mode) {
            GroupMode.FFA -> {
                if (living.size > 1) return
                winnerTeam = -1
            }
            GroupMode.TEAMS -> {
                val teams = living.mapNotNull { member(it)?.team }.toSet()
                if (teams.size > 1) return
                winnerTeam = teams.firstOrNull() ?: (member(lastOut)?.team ?: 0)
            }
        }
        phase = Phase.OVER
        val rows = ranking(winnerTeam)
        val mvp = rows.maxWithOrNull(compareBy<ResultRow>({ it.damage + it.kills * 20f + it.healing * 0.6f }, { -it.place }))?.id ?: -1
        val hit = lastHit.getOrNull(lastOut)
        val blow = hit?.let { h ->
            val r = h.rec
            FinalBlow(h.attacker, lastOut, r?.spell?.id ?: Spell.FIREBALL.id, r?.partner?.id ?: com.spellcast.duel.net.NetMsg.NO_SPELL, r?.combo ?: Combo.NONE, h.damage)
        }
        bots.clear()
        out(ALL, GroupMsg.Over(rows, winnerTeam, mvp, blow))
        onChange?.invoke()
    }

    private fun ranking(winnerTeam: Int): List<ResultRow> {
        val seats = fighters.map { it.id }
        fun won(id: Int) = if (mode == GroupMode.TEAMS) member(id)?.team == winnerTeam else alive[id]
        val order = seats.sortedWith(
            compareByDescending<Int> { won(it) }
                .thenByDescending { alive[it] }
                .thenByDescending { outAt[it] }
                .thenByDescending { damage[it] }
        )
        return order.mapIndexed { i, id -> ResultRow(id, i + 1, damage[id], kills[id], bestCombo[id], bestComboDamage[id], healing[id]) }
    }

    private fun sendHp() = out(ALL, GroupMsg.HpTable(hp.toList()))

    /** Back to the room after a battle (the same people, ready for another round). */
    fun toLobby() {
        phase = Phase.LOBBY
        bots.clear()
        members.removeAll { !it.connected }
        changed()
    }

    fun tick(dt: Float) {
        time += dt
        if (!fighting) return
        for (b in bots.values.toList()) b.tick(dt)
    }

    // ------------------------------------------------------------------
    // Bots
    // ------------------------------------------------------------------

    /** A simple computer wizard: attacks the weakest enemy now and then, shields and heals. */
    private inner class Bot(val seat: Int) {
        var mana = DuelEngine.START_MANA
        var next = 1.2f + rnd.nextFloat() * 1.5f
        var shieldFor = 0f
        var nextId = GroupIds.base(seat)
        private val pending = ArrayList<Pair<Float, () -> Unit>>()

        fun tick(dt: Float) {
            mana = min(DuelEngine.MAX_MANA, mana + DuelEngine.MANA_REGEN * 0.8f * dt)
            shieldFor = max(0f, shieldFor - dt)
            val due = pending.filter { it.first <= time }
            pending.removeAll(due)
            for (p in due) { if (!alive[seat]) return; p.second() }
            next -= dt
            if (next > 0f || !alive[seat]) return
            next = 1.4f + rnd.nextFloat() * 1.6f
            act()
        }

        private fun act() {
            val me = member(seat) ?: return
            val enemies = fighters.filter { alive[it.id] && GroupRules.enemies(mode, me, it) }
            if (enemies.isEmpty()) return
            // Heal itself or a hurt teammate.
            if (mana >= Spell.HEAL.manaCost && rnd.nextFloat() < 0.5f) {
                val friend = fighters.filter { alive[it.id] && !GroupRules.enemies(mode, me, it) && hp[it.id] < 45f }.minByOrNull { hp[it.id] }
                if (friend != null) { cast(Spell.HEAL, friend.id); return }
            }
            val spell = listOf(Spell.FIREBALL, Spell.FIREBALL, Spell.LIGHTNING, Spell.ICE, Spell.SHADOW_BOLT).random(rnd)
            if (mana < spell.manaCost) return
            val target = if (rnd.nextFloat() < 0.45f) enemies.minBy { hp[it.id] } else enemies.random(rnd)
            cast(spell, target.id)
        }

        private fun cast(spell: Spell, target: Int) {
            mana -= spell.manaCost
            val id = nextId
            nextId += 2
            val c = GroupMsg.Cast(seat, target, id, spell.id, com.spellcast.duel.net.NetMsg.NO_SPELL, Combo.NONE)
            onCast(seat, c)
        }

        /** Something aimed at this bot. */
        fun incoming(c: GroupMsg.Cast, rec: CastRec) {
            val spell = rec.spell
            val attacker = member(c.from)
            val friendly = !GroupRules.enemies(mode, attacker, member(seat))
            if (friendly || c.from == seat) {
                if (spell == Spell.HEAL) heal(Spell.HEAL_AMOUNT)
                if (spell == Spell.BUBBLE) heal(Spell.BUBBLE_HEAL)
                if (spell == Spell.SHIELD) shieldFor = Spell.SHIELD_DURATION
                return
            }
            if (!GroupRules.attacks(spell, rec.partner, rec.combo)) return
            val travel = max(spell.travelTime, rec.partner?.travelTime ?: 0f).coerceAtLeast(0.6f)
            // Sometimes it sees it coming and raises a shield.
            if (rnd.nextFloat() < 0.3f && mana >= Spell.SHIELD.manaCost) {
                pending.add(time + travel * 0.5f to {
                    mana -= Spell.SHIELD.manaCost
                    shieldFor = Spell.SHIELD_DURATION
                    out(ALL, GroupMsg.Cast(seat, seat, nextId.also { nextId += 2 }, Spell.SHIELD.id, com.spellcast.duel.net.NetMsg.NO_SPELL, Combo.NONE))
                })
            }
            pending.add(time + travel to { resolve(c, rec) })
        }

        private fun resolve(c: GroupMsg.Cast, rec: CastRec) {
            if (phase != Phase.FIGHT) return
            val full = GroupRules.damageOf(rec.spell, rec.partner, rec.combo, powerOf(c.from))
            val (outcome, dmg) = when {
                shieldFor > 0f && rec.spell == Spell.LIGHTNING -> Outcome.PIERCE to full * 0.4f
                shieldFor > 0f -> Outcome.BLOCK to 0f
                else -> Outcome.HIT to full
            }
            onImpact(GroupMsg.Impact(c.from, seat, c.projId, outcome.ordinal, dmg, -1))
            if (dmg > 0f) {
                hp[seat] = max(0f, hp[seat] - dmg)
                sendHp()
                if (hp[seat] <= 0f) eliminate(seat, left = false)
            }
        }

        private fun heal(amount: Float) {
            hp[seat] = min(GroupRules.MAX_HP, hp[seat] + amount)
            sendHp()
        }
    }

    companion object {
        const val ALL = -1
        const val PROTOCOL_VERSION = 1
        val BOT_NAMES = listOf(tr(R.string.groupbattle_flame_bot), tr(R.string.groupbattle_storm_bot), tr(R.string.groupbattle_frost_bot), tr(R.string.groupbattle_shadow_bot), tr(R.string.groupbattle_stone_bot), tr(R.string.groupbattle_wind_bot))
        /** (robe index, glow index) into WizardColors. */
        private val BOT_LOOKS = listOf(2 to 4, 5 to 1, 3 to 2, 6 to 5)
        private val BOT_HATS = listOf(Hat.HOOD.id, Hat.WIDE.id, Hat.HORNS.id, Hat.STARRY.id)
        private val BOT_STAFFS = listOf(Staff.WAND.id, Staff.CRYSTAL.id, Staff.SKULL.id, Staff.STORM.id)

        /** A random 4-digit room code. */
        fun newCode(rnd: kotlin.random.Random = kotlin.random.Random.Default): String = (1000 + rnd.nextInt(9000)).toString()
    }
}
