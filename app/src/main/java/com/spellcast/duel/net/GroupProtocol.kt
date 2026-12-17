package com.spellcast.duel.net

import com.spellcast.duel.R
import com.spellcast.duel.tr
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** Group battle rules. */
enum class GroupMode(val hebrewName: String, val sub: String) {
    /** Two teams of two: no friendly fire; heals and defenses can go to the teammate. */
    TEAMS(tr(R.string.groupprotocol_2_vs_2), tr(R.string.groupprotocol_two_teams_no_friendly_fire)),
    /** Free for all: the last wizard standing wins. */
    FFA(tr(R.string.groupprotocol_free_for_all), tr(R.string.groupprotocol_last_one_standing_wins));

    companion object {
        fun byId(id: Int) = entries.getOrElse(id) { FFA }
    }
}

enum class MemberRole { PLAYER, BOT, SPECTATOR }

/** Someone in the room. Players and bots sit in seats 0..3; spectators get ids from [GroupMember.SPECTATOR_BASE]. */
data class GroupMember(
    val id: Int,
    val name: String,
    /** Indices into WizardColors (like the duel hello). */
    val robe: Int,
    val glow: Int,
    val level: Int,
    val hat: Int = 0,
    val robeStyle: Int = 0,
    val staff: Int = 0,
    val colors: String = "",
    val role: MemberRole = MemberRole.PLAYER,
    /** 0 or 1 in 2 vs 2 (ignored in free for all). */
    val team: Int = 0,
    val connected: Boolean = true,
    /** Spell upgrades ([com.spellcast.duel.game.UpgradeSet.encode]); used only when the room isn't a fair battle. */
    val upgrades: String = "",
    /** False for an older version that doesn't know upgrades (the battle then stays fair). */
    val knowsUpgrades: Boolean = true,
) {
    val fighter: Boolean get() = role != MemberRole.SPECTATOR

    companion object {
        const val MAX_FIGHTERS = 4
        const val SPECTATOR_BASE = 8
        const val MAX_SPECTATORS = 3
    }
}

/** One player's line in the results. */
data class ResultRow(
    val id: Int,
    val place: Int,
    val damage: Float,
    val kills: Int,
    /** Combo.code of the strongest combo that hit, or 0. */
    val bestCombo: Int,
    val bestComboDamage: Float,
    val healing: Float,
)

/** The blow that ended the battle (replayed in slow motion). */
data class FinalBlow(val attacker: Int, val victim: Int, val spellId: Int, val partnerId: Int, val comboCode: Int, val damage: Float)

/**
 * Group battle messages (3–4 phones, star topology: guests talk to the host only, and the host
 * relays). Compact binary like [NetMsg], with its own type bytes and Nearby service id.
 */
sealed class GroupMsg {
    /** Guest -> host: who I am, and whether I came to play or to watch. */
    data class Join(
        val name: String, val robe: Int, val glow: Int, val level: Int,
        val hat: Int, val robeStyle: Int, val staff: Int, val colors: String,
        val spectator: Boolean, val version: Int,
        /** Null from an older version. */
        val upgrades: String? = "",
    ) : GroupMsg()
    /** Host -> guest: your member id (or -1: the room is full / the battle already started). */
    data class Welcome(val id: Int, val version: Int) : GroupMsg()
    /** Host -> all: the room ([lobby] = waiting for a battle to start, not mid-battle or on the results). */
    data class Roster(
        val code: String, val mode: Int, val members: List<GroupMember>, val lobby: Boolean = true,
        /** The host's "fair battle" choice (an older host sends none: fair). */
        val fairPlay: Boolean = true,
    ) : GroupMsg() {
        /** Upgrades count only when the host allows them and every fighter's version applies them. */
        val upgradesCount: Boolean get() = !fairPlay && members.filter { it.fighter }.all { it.knowsUpgrades }
    }
    /** Host -> all: a battle starts (countdown on every phone). */
    data class Start(val arena: Int, val round: Int) : GroupMsg()
    /** A cast by [from] aimed at [target] (an enemy, a teammate for support, or [from] itself). Relayed to all. */
    data class Cast(val from: Int, val target: Int, val projId: Int, val spellId: Int, val partnerId: Int, val comboCode: Int) : GroupMsg()
    /** Defender -> host -> all: how [attacker]'s projectile ended on [defender]. */
    data class Impact(val attacker: Int, val defender: Int, val projId: Int, val outcome: Int, val damage: Float, val newProjId: Int) : GroupMsg()
    /** Player -> host: my HP (each phone owns its wizard's HP; the host decides who is out). */
    data class MyHp(val id: Int, val hp: Float) : GroupMsg()
    /** Host -> all: every seat's HP (index = seat). */
    data class HpTable(val hp: List<Float>) : GroupMsg()
    /** Host -> all: [id] is out ([by] = who knocked them out or -1; [left] = disconnected). */
    data class Out(val id: Int, val by: Int, val left: Boolean) : GroupMsg()
    /** Host -> all: the battle is over. */
    data class Over(val rows: List<ResultRow>, val winnerTeam: Int, val mvp: Int, val blow: FinalBlow?) : GroupMsg()
    /** Anyone: I'm leaving. */
    data class Leave(val id: Int) : GroupMsg()

    fun encode(): ByteArray {
        val bos = ByteArrayOutputStream(64)
        val o = DataOutputStream(bos)
        when (this) {
            is Join -> {
                o.writeByte(T_JOIN); o.writeUTF(name); o.writeByte(robe); o.writeByte(glow); o.writeByte(level)
                o.writeByte(hat); o.writeByte(robeStyle); o.writeByte(staff); o.writeUTF(colors); o.writeBoolean(spectator); o.writeShort(version)
                o.writeUTF(upgrades ?: "")
            }
            is Welcome -> { o.writeByte(T_WELCOME); o.writeByte(id + 1); o.writeShort(version) }
            is Roster -> {
                o.writeByte(T_ROSTER); o.writeUTF(code); o.writeByte(mode); o.writeBoolean(lobby); o.writeByte(members.size)
                for (m in members) {
                    o.writeByte(m.id); o.writeUTF(m.name); o.writeByte(m.robe); o.writeByte(m.glow); o.writeByte(m.level)
                    o.writeByte(m.hat); o.writeByte(m.robeStyle); o.writeByte(m.staff); o.writeUTF(m.colors)
                    o.writeByte(m.role.ordinal); o.writeByte(m.team); o.writeBoolean(m.connected)
                }
                // Trailing (older versions stop reading before it).
                o.writeBoolean(fairPlay)
                for (m in members) { o.writeUTF(m.upgrades); o.writeBoolean(m.knowsUpgrades) }
            }
            is Start -> { o.writeByte(T_START); o.writeByte(arena); o.writeShort(round) }
            is Cast -> { o.writeByte(T_CAST); o.writeByte(from); o.writeByte(target); o.writeInt(projId); o.writeByte(spellId); o.writeByte(partnerId); o.writeShort(comboCode) }
            is Impact -> { o.writeByte(T_IMPACT); o.writeByte(attacker + 1); o.writeByte(defender); o.writeInt(projId); o.writeByte(outcome); o.writeFloat(damage); o.writeInt(newProjId) }
            is MyHp -> { o.writeByte(T_MYHP); o.writeByte(id); o.writeFloat(hp) }
            is HpTable -> { o.writeByte(T_HP); o.writeByte(hp.size); for (v in hp) o.writeFloat(v) }
            is Out -> { o.writeByte(T_OUT); o.writeByte(id); o.writeByte(by + 1); o.writeBoolean(left) }
            is Over -> {
                o.writeByte(T_OVER); o.writeByte(rows.size)
                for (r in rows) {
                    o.writeByte(r.id); o.writeByte(r.place); o.writeFloat(r.damage); o.writeByte(r.kills)
                    o.writeShort(r.bestCombo); o.writeFloat(r.bestComboDamage); o.writeFloat(r.healing)
                }
                o.writeByte(winnerTeam + 1); o.writeByte(mvp + 1)
                o.writeBoolean(blow != null)
                blow?.let { b ->
                    o.writeByte(b.attacker + 1); o.writeByte(b.victim); o.writeByte(b.spellId); o.writeByte(b.partnerId); o.writeShort(b.comboCode); o.writeFloat(b.damage)
                }
            }
            is Leave -> { o.writeByte(T_LEAVE); o.writeByte(id) }
        }
        o.flush()
        return bos.toByteArray()
    }

    companion object {
        private const val T_JOIN = 1
        private const val T_WELCOME = 2
        private const val T_ROSTER = 3
        private const val T_START = 4
        private const val T_CAST = 5
        private const val T_IMPACT = 6
        private const val T_MYHP = 7
        private const val T_HP = 8
        private const val T_OUT = 9
        private const val T_OVER = 10
        private const val T_LEAVE = 11

        fun decode(bytes: ByteArray): GroupMsg? = try {
            val i = DataInputStream(ByteArrayInputStream(bytes))
            fun b() = i.readUnsignedByte()
            when (b()) {
                T_JOIN -> Join(
                    i.readUTF(), b(), b(), b(), b(), b(), b(), i.readUTF(), i.readBoolean(), i.readUnsignedShort(),
                    if (i.available() >= 2) i.readUTF() else null,
                )
                T_WELCOME -> Welcome(b() - 1, i.readUnsignedShort())
                T_ROSTER -> {
                    val code = i.readUTF()
                    val mode = b()
                    val lobby = i.readBoolean()
                    val n = b()
                    val members = List(n) {
                        GroupMember(
                            b(), i.readUTF(), b(), b(), b(), b(), b(), b(), i.readUTF(),
                            MemberRole.entries.getOrElse(b()) { MemberRole.SPECTATOR }, b(), i.readBoolean(),
                        )
                    }
                    if (i.available() >= 1) {
                        val fair = i.readBoolean()
                        Roster(code, mode, members.map { it.copy(upgrades = i.readUTF(), knowsUpgrades = i.readBoolean()) }, lobby, fair)
                    } else {
                        // An older host: nobody's upgrades count.
                        Roster(code, mode, members.map { it.copy(knowsUpgrades = false) }, lobby, fairPlay = true)
                    }
                }
                T_START -> Start(b(), i.readUnsignedShort())
                T_CAST -> Cast(b(), b(), i.readInt(), b(), b(), i.readUnsignedShort())
                T_IMPACT -> Impact(b() - 1, b(), i.readInt(), b(), i.readFloat(), i.readInt())
                T_MYHP -> MyHp(b(), i.readFloat())
                T_HP -> { val n = b(); HpTable(List(n) { i.readFloat() }) }
                T_OUT -> Out(b(), b() - 1, i.readBoolean())
                T_OVER -> {
                    val n = b()
                    val rows = List(n) { ResultRow(b(), b(), i.readFloat(), b(), i.readUnsignedShort(), i.readFloat(), i.readFloat()) }
                    val team = b() - 1
                    val mvp = b() - 1
                    val blow = if (i.readBoolean()) FinalBlow(b() - 1, b(), b(), b(), i.readUnsignedShort(), i.readFloat()) else null
                    Over(rows, team, mvp, blow)
                }
                T_LEAVE -> Leave(b())
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
