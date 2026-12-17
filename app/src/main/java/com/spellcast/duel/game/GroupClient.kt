package com.spellcast.duel.game

import com.spellcast.duel.R
import com.spellcast.duel.tr
import com.spellcast.duel.net.GroupMember
import com.spellcast.duel.net.GroupMode
import com.spellcast.duel.net.GroupMsg
import com.spellcast.duel.net.MemberRole
import com.spellcast.duel.net.NetMsg
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.max

/** A line of the live battle feed. [minor] lines (every cast) show only to spectators. */
data class FeedLine(val text: String, val color: Int, val at: Float, val minor: Boolean = false)

/** A spell in flight between two wizards (spectator view). */
data class Flight(val projId: Int, val from: Int, val target: Int, val spell: Spell, val partner: Spell?, val combo: Int, val start: Float, val duration: Float)

/** A hit / block flash on a wizard (spectator view). */
data class Burst(val target: Int, val outcome: Outcome, val damage: Float, val color: Int, val at: Float)

/**
 * What one phone knows about a group battle: the room, everyone's HP, the feed, the flights for
 * the spectator view and the results. Players also drive a [GroupBridge] (their own duel engine).
 * Messages arrive in order on one thread.
 */
class GroupClient(var myId: Int, val send: (GroupMsg) -> Unit) {
    enum class Phase { LOBBY, FIGHT, OVER }

    var code = ""
        private set
    var mode = GroupMode.FFA
        private set
    var members: List<GroupMember> = emptyList()
        private set
    /** The host's "fair battle" choice. */
    var fairPlay = true
        private set
    /** Whether spell upgrades count in this room (see [GroupMsg.Roster.upgradesCount]). */
    var upgradesCount = false
        private set
    var phase = Phase.LOBBY
        private set
    var round = 0
        private set
    var arena = 0
        private set
    /** -2 = no answer yet, -1 = the host turned us away. */
    var welcome = -2
        private set
    val hp = FloatArray(GroupMember.MAX_FIGHTERS)
    val out = HashSet<Int>()
    val feed = ArrayList<FeedLine>()
    val flights = ArrayList<Flight>()
    val bursts = ArrayList<Burst>()
    /** Recent self spells (spectator view: a ring around the caster). */
    val auras = ArrayList<Pair<Int, Pair<Spell, Float>>>()
    var over: GroupMsg.Over? = null
        private set
    /** True once the host's link is gone. */
    var hostLost = false
    var time = 0f
        private set
    /** Seconds of fight (after the countdown). */
    val fightTime: Float get() = time - fightStartAt
    private var fightStartAt = 0f

    /** The player's engine glue (null for spectators). */
    var bridge: GroupBridge? = null

    private val _rev = MutableStateFlow(0)
    /** Bumps on every change (the UI recomposes on it). */
    val rev: StateFlow<Int> = _rev

    val me: GroupMember? get() = member(myId)
    val spectating: Boolean get() = me?.fighter != true
    val fighters: List<GroupMember> get() = members.filter { it.fighter }.sortedBy { it.id }
    fun member(id: Int) = members.firstOrNull { it.id == id }
    fun name(id: Int) = member(id)?.name ?: "?"
    fun alive(id: Int) = phase != Phase.LOBBY && member(id)?.fighter == true && id !in out
    fun enemies(a: Int, b: Int) = GroupRules.enemies(mode, member(a), member(b))
    fun palette(id: Int): SpellPalette = member(id)?.let { SpellPalette.decode(it.colors) } ?: SpellPalette.DEFAULT

    fun onMessage(msg: GroupMsg) {
        when (msg) {
            is GroupMsg.Welcome -> { welcome = msg.id; if (msg.id >= 0) myId = msg.id }
            is GroupMsg.Roster -> {
                code = msg.code
                mode = GroupMode.byId(msg.mode)
                // Someone who dropped mid-battle stays listed (as disconnected) until it ends.
                members = msg.members
                fairPlay = msg.fairPlay
                upgradesCount = msg.upgradesCount
                // The host took everyone back to the room after the results.
                if (msg.lobby && phase == Phase.OVER) phase = Phase.LOBBY
            }
            is GroupMsg.Start -> {
                phase = Phase.FIGHT
                round = msg.round
                arena = msg.arena
                out.clear(); feed.clear(); flights.clear(); bursts.clear(); auras.clear()
                over = null
                for (i in hp.indices) hp[i] = if (member(i)?.fighter == true) GroupRules.MAX_HP else 0f
                fightStartAt = time + GroupRules.COUNTDOWN
                bridge?.onStart()
            }
            is GroupMsg.Cast -> onCast(msg)
            is GroupMsg.Impact -> onImpact(msg)
            is GroupMsg.HpTable -> for (i in msg.hp.indices) if (i < hp.size) hp[i] = msg.hp[i]
            is GroupMsg.Out -> {
                out.add(msg.id)
                hp.getOrNull(msg.id)?.let { hp[msg.id] = 0f }
                val line = when {
                    msg.left -> tr(R.string.groupclient_x_disconnected_and_left_the_fight, name(msg.id))
                    msg.by >= 0 -> tr(R.string.groupclient_x_was_knocked_out_by_x, name(msg.id), name(msg.by))
                    else -> tr(R.string.groupclient_x_is_out, name(msg.id))
                }
                add(line, 0xFFFF6A6A.toInt())
                bridge?.onOut(msg.id)
            }
            is GroupMsg.Over -> {
                phase = Phase.OVER
                over = msg
                add(winnerLine(msg), 0xFFFFD27A.toInt())
                bridge?.onOver(msg)
            }
            is GroupMsg.Leave -> Unit
            is GroupMsg.MyHp, is GroupMsg.Join -> Unit
        }
        _rev.value++
    }

    fun winnerLine(o: GroupMsg.Over): String =
        if (mode == GroupMode.TEAMS && o.winnerTeam >= 0) tr(R.string.groupclient_x_wins, TEAM_NAMES[o.winnerTeam])
        else o.rows.firstOrNull()?.let { tr(R.string.groupclient_x_wins, name(it.id)) } ?: tr(R.string.groupbattlescreen_the_fight_is_over)

    /** Did this phone's player win? */
    fun iWon(o: GroupMsg.Over): Boolean =
        if (mode == GroupMode.TEAMS) me?.team == o.winnerTeam else o.rows.firstOrNull()?.id == myId

    private fun onCast(c: GroupMsg.Cast) {
        val spell = Spell.byId(c.spellId) ?: return
        val partner = if (c.partnerId == NetMsg.NO_SPELL) null else Spell.byId(c.partnerId)
        val attacks = GroupRules.attacks(spell, partner, c.comboCode)
        val combo = Combo.byCode(c.comboCode)
        val color = palette(c.from).color(spell)
        when {
            attacks && c.target != c.from -> {
                val travel = max(spell.travelTime, partner?.travelTime ?: 0f).coerceAtLeast(0.6f)
                flights.add(Flight(c.projId, c.from, c.target, spell, partner, c.comboCode, time, travel))
                add(tr(R.string.groupclient_x_cast_x_x_at_x, name(c.from), spell.hebrewName, partner?.let { " + " + it.hebrewName } ?: "", name(c.target)), color, minor = true)
            }
            c.target != c.from && !enemies(c.from, c.target) && member(c.target) != null -> {
                auras.add(c.target to (spell to time))
                val verb = if (spell == Spell.HEAL || spell == Spell.BUBBLE) tr(R.string.groupclient_x_healed, name(c.from)) else tr(R.string.groupclient_x_protected, name(c.from))
                add("$verb ${name(c.target)}", 0xFF7BE07A.toInt())
            }
            else -> auras.add(c.from to (spell to time))
        }
        if (combo != null) add("💥 ${name(c.from)}: ${combo.hebrewName}!", palette(c.from).glow(spell))
        if (c.from != myId) bridge?.onCast(c, spell, partner, attacks)
    }

    private fun onImpact(i: GroupMsg.Impact) {
        val outcome = Outcome.entries.getOrElse(i.outcome) { Outcome.HIT }
        val f = flights.firstOrNull { it.projId == i.projId }
        if (f != null) flights.remove(f)
        val spell = f?.spell
        val color = if (spell != null) palette(i.attacker).color(spell) else 0xFFFFFFFF.toInt()
        bursts.add(Burst(i.defender, outcome, i.damage, color, time))
        val what = spell?.hebrewName ?: tr(R.string.groupclient_the_spell)
        when (outcome) {
            Outcome.HIT, Outcome.PIERCE -> if (i.damage > 0f) add(
                tr(R.string.groupclient_x_hit_x_x_damage, name(i.attacker), name(i.defender), i.damage.toInt()),
                color, minor = i.damage < 15f,
            )
            Outcome.REFLECT -> add(tr(R.string.groupclient_x_sent_x_back_to_x, name(i.defender), what, name(i.attacker)), 0xFF9AD8FF.toInt())
            Outcome.MISS -> Unit
            else -> if (i.damage <= 0f) add(tr(R.string.groupclient_x_blocked_x_s_x, name(i.defender), what, name(i.attacker)), 0xFF9AD8FF.toInt(), minor = true)
            else add(tr(R.string.groupclient_x_broke_x_s_defense_x_damage, name(i.attacker), name(i.defender), i.damage.toInt()), color)
        }
        if (i.attacker == myId) bridge?.onImpact(i, outcome)
    }

    private fun add(text: String, color: Int, minor: Boolean = false) {
        feed.add(FeedLine(text, color, time, minor))
        while (feed.size > 60) feed.removeAt(0)
    }

    fun tick(dt: Float) {
        time += dt
        flights.removeAll { time > it.start + it.duration + 0.4f }
        bursts.removeAll { time > it.at + 1.2f }
        auras.removeAll { time > it.second.second + 1.5f }
        bridge?.tick()
    }

    fun leave() = send(GroupMsg.Leave(myId))

    /** Things changed outside a message (the bridge picked a new target...). */
    fun touch() { _rev.value++ }

    companion object {
        val TEAM_NAMES = listOf(tr(R.string.groupclient_red_team), tr(R.string.groupclient_blue_team))
        val TEAM_COLORS = listOf(0xFFFF5A5A.toInt(), 0xFF4AA8FF.toInt())
    }
}

/**
 * A player's own duel engine in a group battle. The engine's FOE is a stand-in for the wizard
 * being targeted (it takes their name, look and HP); attacks from anyone come in from the top.
 * Each phone owns its wizard's HP and resolves what hits it (it knows its own shields), and
 * reports both to the host, which decides who is out.
 */
class GroupBridge(val client: GroupClient) : DuelNet {
    lateinit var engine: DuelEngine
    /** The enemy the player's attacks go to. */
    var attackTarget = -1
        private set
    /** A teammate the player's heals and defenses go to (2 vs 2), or null for itself. */
    var supportTarget: Int? = null
        private set
    /** Who attacked the player last (the avatar bar flashes them). */
    var lastAttacker = -1
        private set
    var lastAttackedAt = -10f
        private set
    private var sentHp = -1f
    private val myId get() = client.myId

    override val isHost: Boolean get() = false

    fun attach(e: DuelEngine) {
        engine = e
        e.supportElsewhere = { s -> supports(s) }
        e.setIdBase(GroupIds.base(myId))
    }

    private fun supports(s: Spell): Boolean {
        val t = supportTarget ?: return false
        return t != myId && s in GroupRules.SUPPORT && client.alive(t)
    }

    override fun sendCast(projId: Int, spell: Spell, partner: Spell?, comboCode: Int) {
        val target = if (partner == null && supports(spell)) supportTarget!! else if (attackTarget >= 0) attackTarget else myId
        client.send(GroupMsg.Cast(myId, target, projId, spell.id, partner?.id ?: NetMsg.NO_SPELL, comboCode))
    }

    override fun sendImpact(projId: Int, outcome: Outcome, damage: Float, newProjId: Int) {
        client.send(GroupMsg.Impact(GroupIds.owner(projId), myId, projId, outcome.ordinal, damage, newProjId))
    }

    override fun sendHp(hostHp: Float, guestHp: Float) = Unit
    override fun sendGameOver(hostWon: Boolean) = Unit

    /** Picks who to attack (an enemy) or who to support (a teammate, or the player itself). */
    fun select(id: Int) {
        if (!client.alive(id)) return
        if (id == myId) { supportTarget = null; client.touch(); return }
        if (client.enemies(myId, id)) {
            if (attackTarget != id) { attackTarget = id; reskin() }
        } else {
            supportTarget = if (supportTarget == id) null else id
        }
        client.touch()
    }

    /** A member's upgrades, when they count in this room. */
    private fun upgradesOf(id: Int): UpgradeSet =
        if (client.upgradesCount) UpgradeSet.parse(client.member(id)?.upgrades) else UpgradeSet.NONE


    /** The player's own upgrades (set by the screen); they count only when the room allows them. */
    var myUpgrades: UpgradeSet = UpgradeSet.NONE

    fun onStart() {
        engine.me.upgrades = if (client.upgradesCount) myUpgrades else UpgradeSet.NONE
        engine.foe.upgrades = UpgradeSet.NONE
        engine.restart()
        engine.setIdBase(GroupIds.base(myId))
        supportTarget = null
        attackTarget = -1
        lastAttacker = -1
        sentHp = -1f
        retarget()
    }

    private fun retarget() {
        val enemies = client.fighters.filter { client.alive(it.id) && client.enemies(myId, it.id) }
        attackTarget = enemies.minByOrNull { (it.id - myId + 8) % 8 }?.id ?: -1
        reskin()
    }

    /** The stand-in foe takes the target's name, look and HP. */
    private fun reskin() {
        val m = client.member(attackTarget) ?: return
        val f = engine.foe
        f.reset()
        f.name = m.name
        f.robe = com.spellcast.duel.data.WizardColors.allRobes.getOrElse(m.robe) { f.robe }
        f.glow = com.spellcast.duel.data.WizardColors.allGlows.getOrElse(m.glow) { f.glow }
        f.level = m.level
        f.gear = Gear.of(m.hat, m.robeStyle, m.staff)
        f.palette = SpellPalette.decode(m.colors)
        f.hp = client.hp[attackTarget]
    }

    fun onCast(c: GroupMsg.Cast, spell: Spell, partner: Spell?, attacks: Boolean) {
        if (!client.alive(myId)) return
        val enemy = client.enemies(c.from, myId)
        when {
            c.target == myId && enemy && attacks -> {
                engine.foe.upgrades = upgradesOf(c.from)
                engine.remoteCast(c.projId, spell, partner, c.comboCode, ELAPSED)
                lastAttacker = c.from
                lastAttackedAt = client.time
            }
            c.target == myId && !enemy -> engine.grantSupport(spell, c.projId, SpellPower(upgradesOf(c.from)))
            // The wizard we aim at raised a defense: show it on the stand-in.
            !attacks && partner == null && c.from == attackTarget && spell in GroupRules.MIRRORED &&
                (c.target == c.from || client.enemies(c.from, c.target)) -> {
                    engine.foe.upgrades = upgradesOf(c.from)
                    engine.remoteCast(c.projId, spell, null, c.comboCode, 0f)
                }
        }
    }

    fun onImpact(i: GroupMsg.Impact, outcome: Outcome) {
        engine.remoteImpact(i.projId, outcome, i.damage, i.newProjId, ELAPSED)
    }

    fun onOut(id: Int) {
        if (id == myId) {
            engine.forceKnockout(Side.ME)
            return
        }
        if (supportTarget == id) supportTarget = null
        if (id == attackTarget) retarget()
    }

    fun onOver(o: GroupMsg.Over) {
        if (client.alive(myId) && client.iWon(o)) engine.forceKnockout(Side.FOE)
    }

    /** Every frame: report the player's HP, and show the target's HP on the stand-in. */
    fun tick() {
        if (client.phase != GroupClient.Phase.FIGHT) return
        if (client.alive(myId)) {
            val hp = engine.me.hp
            if (abs(hp - sentHp) > 0.05f) {
                sentHp = hp
                client.send(GroupMsg.MyHp(myId, hp))
            }
        }
        if (attackTarget >= 0) {
            val f = engine.foe
            f.maxHp = GroupRules.MAX_HP
            f.hp = client.hp[attackTarget]
        }
    }

    companion object {
        /** Assumed seconds a relayed cast has already flown (two short hops). */
        const val ELAPSED = 0.08f
    }
}
