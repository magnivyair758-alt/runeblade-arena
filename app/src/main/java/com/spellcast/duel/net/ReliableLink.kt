package com.spellcast.duel.net

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * A reliable, ordered channel over an unreliable byte transport (Nearby payloads can be lost,
 * duplicated or arrive late around a reconnect).
 *
 * Every game message is wrapped in a frame `[T_DATA, epoch, seq, ack, payload]`:
 * - `seq` numbers this side's messages 1, 2, 3, ...
 * - `ack` is the highest seq received in order from the other side (a cumulative ack).
 * Messages wait in [unacked] until acked and are sent again every [resendMs]; the receiver drops
 * duplicates, holds early messages until the gap is filled and delivers them in order.
 * Lone acks travel as `[T_ACK, epoch, ack]`.
 *
 * `epoch` is a random number per link: a frame from a different epoch than the one seen before
 * means the other phone started afresh (the app restarted), so the receive side starts over.
 *
 * Pure Kotlin (no Android): the owner calls [tick] regularly and passes in a clock.
 */
class ReliableLink(
    private val sendRaw: (ByteArray) -> Unit,
    private val deliver: (ByteArray) -> Unit,
    private val clock: () -> Long,
    val epoch: Int = 1 + (Math.random() * (Int.MAX_VALUE - 1)).toInt(),
    private val resendMs: Long = RESEND_MS,
) {
    private class Pending(val seq: Int, val frame: ByteArray, var sentAt: Long, var sends: Int)

    private var nextSeq = 1
    private val unacked = ArrayDeque<Pending>()
    /** The next seq expected from the other side. */
    private var expected = 1
    private var peerEpoch = 0
    private val early = sortedMapOf<Int, ByteArray>()
    private var ackDue = false

    var resends = 0
        private set
    var duplicates = 0
        private set
    val pending: Int get() = unacked.size

    fun send(payload: ByteArray) {
        val seq = nextSeq++
        val frame = frame(seq, payload)
        unacked.addLast(Pending(seq, frame, clock(), 1))
        ackDue = false
        sendRaw(frame)
    }

    /** Returns true if [bytes] was a frame of this layer (handled), false for any other message. */
    fun receive(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val type = bytes[0].toInt() and 0xFF
        if (type != T_DATA && type != T_ACK) return false
        try {
            val i = DataInputStream(ByteArrayInputStream(bytes, 1, bytes.size - 1))
            val ep = i.readInt()
            if (ep != peerEpoch) {
                if (peerEpoch != 0) NetLog.log("rel", "peer epoch changed: receive side starts over")
                peerEpoch = ep
                expected = 1
                early.clear()
            }
            if (type == T_ACK) {
                onAck(i.readInt())
                return true
            }
            val seq = i.readInt()
            onAck(i.readInt())
            val payload = ByteArray(i.available()).also { i.readFully(it) }
            ackDue = true
            when {
                seq < expected || early.containsKey(seq) -> duplicates++
                seq == expected -> {
                    expected++
                    deliver(payload)
                    while (true) {
                        val next = early.remove(expected) ?: break
                        expected++
                        deliver(next)
                    }
                }
                else -> if (early.size < MAX_EARLY) early[seq] = payload
            }
        } catch (_: Throwable) {
            // A torn frame: ignore it; the sender will send it again.
        }
        return true
    }

    /** Call often (every frame or every 50-100 ms): resends what is overdue and sends a due ack. */
    fun tick() {
        val now = clock()
        var sentData = false
        for (p in unacked) {
            if (now - p.sentAt >= resendMs * minOf(p.sends, 4)) {
                p.sentAt = now
                p.sends++
                resends++
                // Refresh the piggybacked ack: the stored frame carries the ack from when it was made.
                sendRaw(withAck(p.frame))
                sentData = true
            }
        }
        if (ackDue && !sentData) sendAck()
        ackDue = false
    }

    /** After a reconnect: send everything that was not acked yet, right away. */
    fun resendAll() {
        val now = clock()
        for (p in unacked) {
            p.sentAt = now
            p.sends = 1
            resends++
            sendRaw(withAck(p.frame))
        }
        sendAck()
    }

    private fun onAck(ack: Int) {
        while (unacked.isNotEmpty() && unacked.first().seq <= ack) unacked.removeFirst()
    }

    private fun sendAck() {
        val bos = ByteArrayOutputStream(9)
        DataOutputStream(bos).apply { writeByte(T_ACK); writeInt(epoch); writeInt(expected - 1); flush() }
        sendRaw(bos.toByteArray())
    }

    private fun frame(seq: Int, payload: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream(13 + payload.size)
        DataOutputStream(bos).apply {
            writeByte(T_DATA); writeInt(epoch); writeInt(seq); writeInt(expected - 1); write(payload); flush()
        }
        return bos.toByteArray()
    }

    private fun withAck(frame: ByteArray): ByteArray {
        val a = expected - 1
        val f = frame.copyOf()
        f[9] = (a ushr 24).toByte(); f[10] = (a ushr 16).toByte(); f[11] = (a ushr 8).toByte(); f[12] = a.toByte()
        return f
    }

    companion object {
        /** Frame type bytes; they follow [NetMsg]'s own types, which older versions ignore. */
        const val T_DATA = 40
        const val T_ACK = 41
        const val RESEND_MS = 250L
        private const val MAX_EARLY = 512
    }
}
