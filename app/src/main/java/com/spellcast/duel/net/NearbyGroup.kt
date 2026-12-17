package com.spellcast.duel.net

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A room found nearby: its 4-digit code and the host's name. */
data class GroupRoom(val endpointId: String, val code: String, val hostName: String)

/**
 * Group battles over Google Nearby Connections, Strategy.P2P_STAR: the host is the hub and
 * every other phone (players and spectators) connects to it only. No internet needed.
 * Both sides accept connections without the digits screen: the room code shown on the host
 * and picked on the guest is the confirmation. Callbacks arrive on the main thread.
 */
class NearbyGroup(context: Context) : GroupTransport {
    private val client: ConnectionsClient = Nearby.getConnectionsClient(context.applicationContext)

    sealed class State {
        object Idle : State()
        object Hosting : State()
        object Searching : State()
        data class Connecting(val room: GroupRoom) : State()
        data class Joined(val room: GroupRoom) : State()
        data class Lost(val message: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state
    private val _rooms = MutableStateFlow<List<GroupRoom>>(emptyList())
    val rooms: StateFlow<List<GroupRoom>> = _rooms
    /** The running session (host or guest). */
    private val _session = MutableStateFlow<GroupSession?>(null)
    val session: StateFlow<GroupSession?> = _session

    private var isHost = false
    private var join: GroupMsg.Join? = null
    private var hostEndpoint: String? = null
    /** Host: member id <-> endpoint. */
    private val endpoints = HashMap<Int, String>()
    private val members = HashMap<String, Int>()
    private val connected = HashSet<String>()
    /** Host: the endpoint whose Join is being handled (its Welcome goes there). */
    private var joining: String? = null

    // ------------------------------------------------------------------
    // Host
    // ------------------------------------------------------------------

    /** Opens a room on this phone: the session runs here, guests connect to it. */
    fun host(me: GroupMember): GroupSession {
        stop()
        isHost = true
        val s = GroupSession.host(me, transport = this)
        _session.value = s
        val code = s.host!!.code
        val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).build()
        _state.value = State.Hosting
        client.startAdvertising("$code|${me.name}", SERVICE_ID, lifecycle, options)
            .addOnFailureListener { e -> _state.value = State.Lost(describe(e)) }
        return s
    }

    // ------------------------------------------------------------------
    // Guest
    // ------------------------------------------------------------------

    /** Looks for rooms; [j] is sent once connected (as a player or a spectator). */
    fun search(j: GroupMsg.Join) {
        stop()
        isHost = false
        join = j
        _rooms.value = emptyList()
        _state.value = State.Searching
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        client.startDiscovery(SERVICE_ID, discovery, options)
            .addOnFailureListener { e -> _state.value = State.Lost(describe(e)) }
    }

    fun connect(room: GroupRoom) {
        _state.value = State.Connecting(room)
        client.requestConnection(join?.name ?: "?", room.endpointId, lifecycle)
            .addOnFailureListener { e -> if (_state.value is State.Connecting) _state.value = State.Lost(describe(e)) }
    }

    // ------------------------------------------------------------------
    // GroupTransport
    // ------------------------------------------------------------------

    override fun sendTo(member: Int, bytes: ByteArray) {
        val ep = endpoints[member] ?: joining ?: return
        send(listOf(ep), bytes)
    }

    override fun sendAll(bytes: ByteArray) = send(members.keys.filter { it in connected }, bytes)

    override fun sendHost(bytes: ByteArray) {
        hostEndpoint?.let { send(listOf(it), bytes) }
    }

    private fun send(to: List<String>, bytes: ByteArray) {
        if (to.isEmpty()) return
        try {
            client.sendPayload(to, Payload.fromBytes(bytes))
        } catch (_: Throwable) {
        }
    }

    override fun close() = stop()

    fun stop() {
        try {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        } catch (_: Throwable) {
        }
        endpoints.clear(); members.clear(); connected.clear()
        hostEndpoint = null
        joining = null
        _rooms.value = emptyList()
        _state.value = State.Idle
        val s = _session.value
        _session.value = null
        if (s != null && s.transport === this) s.transport = null
    }

    /** Stops accepting new phones once the battle runs (the host keeps its links). */
    fun stopAdvertising() {
        try { client.stopAdvertising() } catch (_: Throwable) {}
    }

    // ------------------------------------------------------------------
    // Callbacks
    // ------------------------------------------------------------------

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            val parts = info.endpointName.split("|", limit = 2)
            if (parts.size != 2) return
            _rooms.value = _rooms.value.filter { it.endpointId != id } + GroupRoom(id, parts[0], parts[1])
        }

        override fun onEndpointLost(id: String) {
            _rooms.value = _rooms.value.filter { it.endpointId != id }
        }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            // The room code is the confirmation: accept on both sides.
            client.acceptConnection(id, payloads)
        }

        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (result.status.statusCode != ConnectionsStatusCodes.STATUS_OK) {
                if (!isHost) _state.value = State.Lost(tr(R.string.nearbygroup_couldn_t_join_the_room_try_again))
                return
            }
            if (isHost) {
                connected.add(id)
                return
            }
            val room = (_state.value as? State.Connecting)?.room ?: _rooms.value.firstOrNull { it.endpointId == id } ?: GroupRoom(id, "", "")
            hostEndpoint = id
            client.stopDiscovery()
            _state.value = State.Joined(room)
            GroupSession.guest(join ?: return, this@NearbyGroup).also { _session.value = it; it.hello() }
        }

        override fun onDisconnected(id: String) {
            if (isHost) {
                connected.remove(id)
                val m = members.remove(id) ?: return
                endpoints.remove(m)
                _session.value?.guestLost(m)
            } else if (id == hostEndpoint) {
                hostEndpoint = null
                _session.value?.hostGone()
                _state.value = State.Lost(tr(R.string.nearbygroup_lost_contact_with_the_host))
            }
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            val s = _session.value ?: return
            if (!isHost) { s.fromHost(bytes); return }
            val m = members[id]
            if (m != null) { s.fromGuest(m, bytes); return }
            // A new phone's first message is its Join.
            joining = id
            val mid = s.guestJoined(bytes) { refusal -> send(listOf(id), refusal) }
            joining = null
            if (mid >= 0) {
                members[id] = mid
                endpoints[mid] = id
                // It missed the room as it was: send it now.
                s.host?.let { send(listOf(id), it.roster().encode()) }
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ client.disconnectFromEndpoint(id) }, 800)
            }
        }

        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) = Unit
    }

    private fun describe(e: Exception): String {
        val code = (e as? com.google.android.gms.common.api.ApiException)?.statusCode
        return when (code) {
            ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING, ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING -> tr(R.string.nearbyduel_already_searching_try_again_in_a_mom)
            ConnectionsStatusCodes.STATUS_BLUETOOTH_ERROR -> tr(R.string.nearbyduel_bluetooth_error_make_sure_bluetooth)
            ConnectionsStatusCodes.STATUS_RADIO_ERROR -> tr(R.string.nearbyduel_bluetooth_or_wi_fi_is_off_turn_them)
            else -> tr(R.string.nearbyduel_connection_failed_x_make_sure_blueto, code ?: e.javaClass.simpleName)
        }
    }

    companion object {
        const val SERVICE_ID = "com.spellcast.duel.group"
        val STRATEGY: Strategy = Strategy.P2P_STAR
    }
}
