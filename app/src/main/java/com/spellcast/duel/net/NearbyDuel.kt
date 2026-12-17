package com.spellcast.duel.net

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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

data class Endpoint(val id: String, val name: String)

sealed class LinkState {
    object Idle : LinkState()
    object Advertising : LinkState()
    object Discovering : LinkState()
    data class Authenticating(val endpointId: String, val peerName: String, val digits: String, val accepted: Boolean) : LinkState()
    data class Connected(val endpointId: String, val peerName: String) : LinkState()
    /** [left]: the other player exited on purpose (no point reconnecting). */
    data class Disconnected(val peerName: String, val left: Boolean = false) : LinkState()
    data class Failed(val message: String) : LinkState()
}

/**
 * Local duels over Google Nearby Connections (Bluetooth + Wi-Fi, no internet),
 * Strategy.P2P_POINT_TO_POINT. All callbacks arrive on the main thread.
 */
class NearbyDuel(context: Context) {
    private val app = context.applicationContext
    private val client: ConnectionsClient = Nearby.getConnectionsClient(app)
    private val main = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
    val state: StateFlow<LinkState> = _state
    private val _endpoints = MutableStateFlow<List<Endpoint>>(emptyList())
    val endpoints: StateFlow<List<Endpoint>> = _endpoints
    private val _peer = MutableStateFlow<NetMsg.Hello?>(null)
    val peer: StateFlow<NetMsg.Hello?> = _peer
    /** Increments every time a duel (re)starts; the UI navigates / resets on change. */
    private val _starts = MutableStateFlow(0)
    val starts: StateFlow<Int> = _starts
    /** The arena of the duel: the host's choice, sent before every Start (-1 = not known yet). */
    private val _arena = MutableStateFlow(-1)
    val arena: StateFlow<Int> = _arena
    /** Host only: the arena to send (set from the host's profile). */
    @Volatile var hostArena = 0
    private val _rttMs = MutableStateFlow(-1)
    val rttMs: StateFlow<Int> = _rttMs
    /** While an automatic reconnect runs: when it gives up ([now] ms); 0 when none runs. */
    private val _reconnectUntil = MutableStateFlow(0L)
    val reconnectUntil: StateFlow<Long> = _reconnectUntil
    /** Increments when a dropped duel is back on (the duel goes on where it was, it does not restart). */
    private val _resumes = MutableStateFlow(0)
    val resumes: StateFlow<Int> = _resumes
    /** Set by the duel screen while a duel runs: a drop then reconnects by itself and the duel resumes. */
    @Volatile var inDuel = false
    /** True from a drop in a duel until the link is back: the next hello resumes instead of starting over. */
    private var resumeDuel = false
    private var lastHeard = 0L
    private var snapSeq = 0
    private var lastSnapSeq = -1

    var isHost = false
        private set
    private var myName = ""
    private var myHello: NetMsg.Hello? = null
    /** This phone's hello (the one sent to the peer). */
    val localHello: NetMsg.Hello? get() = myHello

    /** Whether spell upgrades count in this duel (see [NetMsg.upgradesCount]). */
    val upgradesCount: Boolean
        get() = if (isHost) NetMsg.upgradesCount(myHello, _peer.value) else NetMsg.upgradesCount(_peer.value, myHello)
    private var endpointId: String? = null
    private var lastPeerName: String? = null
    private var reconnecting = false
    private var sentHello = false

    /** Messages for the running duel (main thread). */
    var listener: ((NetMsg) -> Unit)? = null

    // Clock sync (NTP style): offset = remote clock - local clock.
    private var clockOffset = 0L
    private val samples = ArrayDeque<Pair<Long, Long>>() // (rtt, offset)

    /** The reliable ordered channel for game messages (one per lobby session; it survives reconnects). */
    private var rel: ReliableLink? = null
    /** Whether the peer's version speaks [ReliableLink] (protocol 7+); older peers get plain messages. */
    private val peerReliable: Boolean get() = (_peer.value?.version ?: 0) >= 7

    private val relTask = object : Runnable {
        override fun run() {
            rel?.tick()
            if (_state.value is LinkState.Connected) main.postDelayed(this, 80)
        }
    }

    private fun newLink() {
        rel = ReliableLink(sendRaw = ::sendRaw, deliver = { b -> NetMsg.decode(b)?.let { handle(it) } }, clock = ::now)
            .also { NetLog.log("rel", "new link epoch=${it.epoch}") }
    }

    private val pingTask = object : Runnable {
        override fun run() {
            if (_state.value is LinkState.Connected) {
                if (now() - lastHeard > HEARTBEAT_TIMEOUT_MS) {
                    // Nearby can take a long time to notice a dead link: hang up and reconnect now.
                    NetLog.log("link", "heartbeat timeout (${now() - lastHeard} ms silent)")
                    endpointId?.let { runCatching { client.disconnectFromEndpoint(it) } }
                    lost()
                    return
                }
                send(NetMsg.Ping(now()))
                main.postDelayed(this, 1000)
            }
        }
    }

    fun now(): Long = SystemClock.elapsedRealtime()

    private fun setState(s: LinkState) {
        if (s != _state.value) NetLog.log("state", s.toString())
        _state.value = s
    }

    /** Seconds since the remote peer cast at [remoteTime] (its own clock). */
    fun elapsedSince(remoteTime: Long): Float {
        val local = remoteTime - clockOffset
        val ms = if (samples.isEmpty()) (_rttMs.value.coerceAtLeast(0) / 2).toLong() else now() - local
        return (ms / 1000f).coerceIn(0f, 0.4f)
    }

    val oneWaySeconds: Float get() = (_rttMs.value.coerceAtLeast(0) / 2000f).coerceIn(0f, 0.4f)

    // ------------------------------------------------------------------
    // Lobby
    // ------------------------------------------------------------------

    fun host(hello: NetMsg.Hello) {
        stop()
        NetLog.log("lobby", "host protocol=$PROTOCOL_VERSION build=${hello.appVersion}")
        newLink()
        isHost = true
        myName = hello.name
        myHello = hello
        startAdvertising()
    }

    fun join(hello: NetMsg.Hello) {
        stop()
        NetLog.log("lobby", "join protocol=$PROTOCOL_VERSION build=${hello.appVersion}")
        newLink()
        isHost = false
        myName = hello.name
        myHello = hello
        startDiscovery()
    }

    private fun startAdvertising() {
        val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).build()
        setState(LinkState.Advertising)
        client.startAdvertising(myName, SERVICE_ID, lifecycle, options)
            .addOnFailureListener { e -> setState(LinkState.Failed(describe(e))) }
    }

    private fun startDiscovery() {
        _endpoints.value = emptyList()
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        setState(LinkState.Discovering)
        client.startDiscovery(SERVICE_ID, discovery, options)
            .addOnFailureListener { e -> setState(LinkState.Failed(describe(e))) }
    }

    fun connectTo(endpoint: Endpoint) {
        client.requestConnection(myName, endpoint.id, lifecycle)
            .addOnFailureListener { e ->
                if (_state.value !is LinkState.Connected) setState(LinkState.Failed(describe(e)))
            }
    }

    fun acceptAuth() {
        val s = _state.value as? LinkState.Authenticating ?: return
        client.acceptConnection(s.endpointId, payloads)
        setState(s.copy(accepted = true))
    }

    fun rejectAuth() {
        val s = _state.value as? LinkState.Authenticating ?: return
        client.rejectConnection(s.endpointId)
        if (isHost) setState(LinkState.Advertising) else startDiscovery()
    }

    /** The link dropped (not a goodbye): in a duel, try to get it back for [RECONNECT_WINDOW_MS]. */
    private fun lost() {
        endpointId = null
        main.removeCallbacks(pingTask)
        main.removeCallbacks(relTask)
        setState(LinkState.Disconnected(lastPeerName ?: ""))
        if (inDuel && lastPeerName != null) autoReconnect()
    }

    /** Reconnects by itself, retrying every few seconds, and gives up after [RECONNECT_WINDOW_MS]. */
    fun autoReconnect() {
        if (lastPeerName == null) return
        resumeDuel = inDuel
        _reconnectUntil.value = now() + RECONNECT_WINDOW_MS
        NetLog.log("link", "auto reconnect for ${RECONNECT_WINDOW_MS / 1000} s")
        reconnect()
        main.removeCallbacks(retryTask)
        main.postDelayed(retryTask, RETRY_MS)
    }

    private val retryTask = object : Runnable {
        override fun run() {
            val until = _reconnectUntil.value
            if (until == 0L) return
            val st = _state.value
            if (st is LinkState.Connected) return
            if (now() >= until) {
                NetLog.log("link", "auto reconnect gave up")
                _reconnectUntil.value = 0L
                runCatching { client.stopAdvertising(); client.stopDiscovery() }
                reconnecting = false
                setState(LinkState.Disconnected(lastPeerName ?: ""))
                return
            }
            // A failure (radio off, busy): start the search afresh; a search or handshake in progress is left alone.
            if (st is LinkState.Failed || st is LinkState.Disconnected) reconnect()
            main.postDelayed(this, RETRY_MS)
        }
    }

    /** Try to get the same two wizards back together after a drop. */
    fun reconnect() {
        val peerName = lastPeerName ?: return
        NetLog.log("link", "reconnect as ${if (isHost) "host" else "guest"}")
        reconnecting = true
        client.stopAllEndpoints()
        client.stopAdvertising()
        client.stopDiscovery()
        endpointId = null
        if (isHost) startAdvertising() else startDiscovery()
        lastPeerName = peerName
    }

    fun stop() {
        main.removeCallbacks(pingTask)
        main.removeCallbacks(relTask)
        main.removeCallbacks(retryTask)
        _reconnectUntil.value = 0L
        resumeDuel = false
        inDuel = false
        lastSnapSeq = -1
        try {
            if (_state.value is LinkState.Connected) send(NetMsg.Leave)
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        } catch (_: Throwable) {
        }
        endpointId = null
        reconnecting = false
        sentHello = false
        _peer.value = null
        _endpoints.value = emptyList()
        _rttMs.value = -1
        _arena.value = -1
        samples.clear()
        setState(LinkState.Idle)
    }

    /**
     * Game messages go through the reliable channel (numbered, acked, resent, in order); the handshake,
     * clock pings and the goodbye travel plain, as do all messages to a peer on an older version.
     */
    fun send(msg: NetMsg) {
        val link = rel
        val plain = msg is NetMsg.Hello || msg is NetMsg.Ping || msg is NetMsg.Pong || msg is NetMsg.Leave
        if (link != null && !plain && peerReliable) link.send(msg.encode()) else sendRaw(msg.encode())
    }

    private fun sendRaw(bytes: ByteArray) {
        val id = endpointId ?: return
        try {
            client.sendPayload(id, Payload.fromBytes(bytes))
        } catch (t: Throwable) {
            NetLog.log("error", "send: ${t.javaClass.simpleName}")
        }
    }

    /** Host only: the snapshot travels plain (a lost one is replaced by the next half a second later). */
    fun sendSnapshot(over: Boolean, hostWon: Boolean, hostHp: Float, guestHp: Float, hostMana: Float, guestMana: Float) {
        if (!isHost || !peerReliable) return
        val phase = if (over) NetMsg.SNAP_OVER else NetMsg.SNAP_FIGHT
        sendRaw(NetMsg.Snapshot(_starts.value, ++snapSeq, phase, hostWon, hostHp, guestHp, hostMana, guestMana).encode())
    }

    /** Host only: start (or restart) the duel on both phones. */
    fun startDuel() {
        if (!isHost) return
        _arena.value = hostArena
        send(NetMsg.ArenaPick(hostArena))
        send(NetMsg.Start)
        _starts.value = _starts.value + 1
    }

    // ------------------------------------------------------------------
    // Callbacks
    // ------------------------------------------------------------------

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            val ep = Endpoint(id, info.endpointName)
            _endpoints.value = _endpoints.value.filter { it.id != id } + ep
            if (reconnecting && info.endpointName == lastPeerName) connectTo(ep)
        }

        override fun onEndpointLost(id: String) {
            _endpoints.value = _endpoints.value.filter { it.id != id }
        }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            if (reconnecting && info.endpointName == lastPeerName) {
                // Same opponent coming back: no need to confirm the code again.
                client.acceptConnection(id, payloads)
                setState(LinkState.Authenticating(id, info.endpointName, info.authenticationDigits, accepted = true))
                return
            }
            setState(LinkState.Authenticating(id, info.endpointName, info.authenticationDigits, accepted = false))
        }

        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                val name = (_state.value as? LinkState.Authenticating)?.peerName ?: lastPeerName ?: "?"
                endpointId = id
                lastPeerName = name
                reconnecting = false
                lastHeard = now()
                main.removeCallbacks(retryTask)
                _reconnectUntil.value = 0L
                client.stopAdvertising()
                client.stopDiscovery()
                setState(LinkState.Connected(id, name))
                sentHello = true
                myHello?.let { send(it) }
                main.removeCallbacks(pingTask)
                main.post(pingTask)
                main.removeCallbacks(relTask)
                main.post(relTask)
            } else {
                NetLog.log("link", "connection result ${result.status.statusCode}")
                // Rejected or failed: go back to looking.
                if (isHost) startAdvertising() else startDiscovery()
            }
        }

        override fun onDisconnected(id: String) {
            if (id != endpointId) return
            NetLog.log("link", "disconnected")
            lost()
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            lastHeard = now()
            if (rel?.receive(bytes) == true) return
            handle(NetMsg.decode(bytes) ?: return)
        }

        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) = Unit
    }

    private fun handle(msg: NetMsg) {
        when (msg) {
            is NetMsg.Ping -> send(NetMsg.Pong(msg.t0, now()))
            is NetMsg.Pong -> onPong(msg)
            is NetMsg.Hello -> {
                NetLog.log("hello", "peer protocol=${msg.version} build=${msg.appVersion} fair=${msg.fairPlay}")
                _peer.value = msg
                if (!sentHello) { sentHello = true; myHello?.let { send(it) } }
                // After a reconnect: whatever the other phone missed goes again now.
                rel?.resendAll()
                if (resumeDuel && peerReliable) {
                    // Back after a drop in a duel: carry on where it was.
                    resumeDuel = false
                    NetLog.log("link", "duel resumed")
                    _resumes.value = _resumes.value + 1
                } else if (isHost) {
                    // Host starts the duel as soon as both sides know each other.
                    main.postDelayed({ if (_state.value is LinkState.Connected) startDuel() }, 600)
                }
            }
            is NetMsg.Start -> { lastSnapSeq = -1; _starts.value = _starts.value + 1 }
            is NetMsg.Snapshot -> {
                // Only the newest snapshot of the running round counts.
                if (msg.round != _starts.value || msg.seq <= lastSnapSeq) return
                lastSnapSeq = msg.seq
                listener?.invoke(msg)
            }
            is NetMsg.ArenaPick -> _arena.value = msg.arena
            is NetMsg.Leave -> {
                NetLog.log("link", "peer left")
                endpointId = null
                main.removeCallbacks(pingTask)
                main.removeCallbacks(retryTask)
                _reconnectUntil.value = 0L
                resumeDuel = false
                setState(LinkState.Disconnected(lastPeerName ?: "", left = true))
                listener?.invoke(msg)
            }
            else -> listener?.invoke(msg)
        }
    }

    private fun onPong(p: NetMsg.Pong) {
        val t3 = now()
        val rtt = t3 - p.t0
        val offset = p.t1 - (p.t0 + t3) / 2
        samples.addLast(rtt to offset)
        while (samples.size > 10) samples.removeFirst()
        // The sample with the smallest round trip gives the most reliable offset.
        val best = samples.minByOrNull { it.first } ?: return
        clockOffset = best.second
        _rttMs.value = samples.map { it.first }.average().toInt()
    }

    private fun describe(e: Exception): String {
        val code = (e as? com.google.android.gms.common.api.ApiException)?.statusCode
        NetLog.log("error", "${e.javaClass.simpleName} code=$code ${e.message ?: ""}")
        return when (code) {
            ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING, ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING ->
                tr(R.string.nearbyduel_already_searching_try_again_in_a_mom)
            ConnectionsStatusCodes.MISSING_PERMISSION_ACCESS_FINE_LOCATION, ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_SCAN,
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_ADVERTISE, ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_CONNECT,
            ConnectionsStatusCodes.MISSING_PERMISSION_NEARBY_WIFI_DEVICES ->
                tr(R.string.nearbyduel_a_permission_is_missing_allow_the_pe)
            ConnectionsStatusCodes.STATUS_BLUETOOTH_ERROR -> tr(R.string.nearbyduel_bluetooth_error_make_sure_bluetooth)
            ConnectionsStatusCodes.STATUS_RADIO_ERROR -> tr(R.string.nearbyduel_bluetooth_or_wi_fi_is_off_turn_them)
            else -> tr(R.string.nearbyduel_connection_failed_x_make_sure_blueto, code ?: e.javaClass.simpleName)
        }
    }

    companion object {
        const val SERVICE_ID = "com.spellcast.duel.arena"
        val STRATEGY: Strategy = Strategy.P2P_POINT_TO_POINT
        const val PROTOCOL_VERSION = 7
        const val HEARTBEAT_TIMEOUT_MS = 5000L
        const val RECONNECT_WINDOW_MS = 15_000L
        const val RETRY_MS = 4000L
    }
}
