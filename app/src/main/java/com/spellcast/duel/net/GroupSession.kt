package com.spellcast.duel.net

import com.spellcast.duel.game.GroupClient
import com.spellcast.duel.game.GroupHost

/** How a session reaches the other phones (Nearby on a device, in-memory in tests). */
interface GroupTransport {
    /** Host: to one guest member. */
    fun sendTo(member: Int, bytes: ByteArray)
    /** Host: to every guest. */
    fun sendAll(bytes: ByteArray)
    /** Guest: to the host. */
    fun sendHost(bytes: ByteArray)
    fun close()
}

/**
 * One phone's part in a group battle. The host phone runs the [GroupHost] and its own player's
 * [GroupClient] side by side (messages between them never leave the phone); a guest only has a
 * client that talks to the host through the [transport]. A practice room is a host session
 * without a transport (just the player and bots).
 *
 * Every message is handled through one queue, in order, never re-entrantly.
 */
class GroupSession private constructor(
    val client: GroupClient,
    val host: GroupHost?,
    var transport: GroupTransport?,
) {
    val isHost: Boolean get() = host != null
    private var join: GroupMsg.Join? = null

    /** Guest: introduces this phone to the host. */
    fun hello() { join?.let { transport?.sendHost(it.encode()) } }
    private val queue = ArrayDeque<() -> Unit>()
    private var draining = false

    private fun post(action: () -> Unit) {
        queue.addLast(action)
        if (draining) return
        draining = true
        try {
            while (queue.isNotEmpty()) queue.removeFirst()()
        } finally {
            draining = false
        }
    }

    // ------------------------------------------------------------------
    // Transport input
    // ------------------------------------------------------------------

    /** Host: a guest's bytes. Returns the member id when this was its Join (-1 when refused). */
    fun fromGuest(member: Int, bytes: ByteArray) {
        val msg = GroupMsg.decode(bytes) ?: return
        post { host?.onMessage(member, msg) }
    }

    /** Host: a new guest says who it is. Returns its member id, or -1 when it was turned away. */
    fun guestJoined(bytes: ByteArray, sendRefusal: (ByteArray) -> Unit): Int {
        val j = GroupMsg.decode(bytes) as? GroupMsg.Join ?: return -1
        if (j.version != GroupHost.PROTOCOL_VERSION) {
            sendRefusal(GroupMsg.Welcome(-1, GroupHost.PROTOCOL_VERSION).encode())
            return -1
        }
        var id = -1
        post { id = host?.join(j) ?: -1 }
        if (id < 0) sendRefusal(GroupMsg.Welcome(-1, GroupHost.PROTOCOL_VERSION).encode())
        return id
    }

    /** Host: a guest's link dropped. */
    fun guestLost(member: Int) = post { host?.disconnected(member) }

    /** Guest: bytes from the host. */
    fun fromHost(bytes: ByteArray) {
        val msg = GroupMsg.decode(bytes) ?: return
        post { client.onMessage(msg) }
    }

    /** Guest: the host is gone. */
    fun hostGone() = post { client.hostLost = true; client.touch() }

    // ------------------------------------------------------------------
    // Local
    // ------------------------------------------------------------------

    /** Every frame (host: runs the bots). */
    fun tick(dt: Float) = post {
        host?.tick(dt)
        client.tick(dt)
    }

    /** Runs [action] on the host, in order with the messages. */
    fun hostAction(action: GroupHost.() -> Unit) = post { host?.action() }

    fun close() {
        try { client.leave() } catch (_: Throwable) {}
        transport?.close()
        transport = null
    }

    companion object {
        /** A host session (with [transport] = null: a practice room with bots on this phone only). */
        fun host(me: GroupMember, code: String = GroupHost.newCode(), transport: GroupTransport? = null): GroupSession {
            lateinit var s: GroupSession
            val client = GroupClient(0) { msg -> s.post { s.host?.onMessage(0, msg) } }
            val host = GroupHost(code, out = { to, msg -> s.deliver(to, msg) })
            s = GroupSession(client, host, transport)
            s.post { host.addHost(me) }
            return s
        }

        /** A guest session: [transport] reaches the host. Call [hello] to send the Join. */
        fun guest(join: GroupMsg.Join, transport: GroupTransport): GroupSession {
            val client = GroupClient(-1) { msg -> transport.sendHost(msg.encode()) }
            return GroupSession(client, null, transport).also { it.join = join }
        }
    }

    /** Host: a message from the host logic to a member (0 = this phone's player). */
    private fun deliver(to: Int, msg: GroupMsg) {
        if (to == GroupHost.ALL || to == 0) post { client.onMessage(msg) }
        val t = transport ?: return
        when (to) {
            GroupHost.ALL -> t.sendAll(msg.encode())
            0 -> Unit
            else -> t.sendTo(to, msg.encode())
        }
    }
}
