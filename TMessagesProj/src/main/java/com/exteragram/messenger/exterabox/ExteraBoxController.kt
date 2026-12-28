/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.exterabox

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import androidx.core.content.ContextCompat
import com.exteragram.messenger.exteralight.ExteraCryptoHelper
import com.exteragram.messenger.proxy.ProxyController
import com.exteragram.messenger.utils.network.ExteraHttpClient
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import okhttp3.Credentials
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildConfig
import org.telegram.messenger.FileLog
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.ConnectionsManager
import org.telegram.ui.Components.ForegroundDetector
import org.telegram.utils.proxy.ProxySettings
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class ExteraBoxController private constructor() {

    interface StateListener {
        fun onExteraBoxStateChanged()
    }

    interface TrafficListener {
        fun onExteraBoxTrafficUpdated(rxSpeedBps: Long, txSpeedBps: Long, nodeRxTotal: Long, nodeTxTotal: Long)
    }

    companion object {
        private const val PREFS_NAME = "exterabox_prefs"
        private const val KEY_STATE = "state_json"
        private const val KEY_PROXY_SNAPSHOT = "proxy_snapshot_enc"
        private const val STATE_FILE_NAME = "exterabox_state.enc"
        private val PING_TEST_URLS = listOf(
            "https://www.gstatic.com/generate_204",
            "https://cp.cloudflare.com/generate_204",
            "https://connectivitycheck.android.com/generate_204"
        )
        private const val ACTIVE_PING_INTERVAL_MS = 60_000L
        private const val NETWORK_CALLBACK_DEBOUNCE_MS = 450L
        private const val POST_HANDOVER_HEALTH_CHECK_DELAY_MS = 1_200L
        private const val LONG_BACKGROUND_PING_THRESHOLD_MS = 15_000L
        private const val HIGH_LATENCY_THRESHOLD_MS = 3_500
        private const val SOFT_FAILOVER_CANDIDATE_RTT_MS = 1_000
        private const val FAILOVER_COOLDOWN_MS = 30_000L
        private const val TRANSPORT_BIT_WIFI = 1
        private const val TRANSPORT_BIT_CELLULAR = 2
        private const val TRANSPORT_BIT_ETHERNET = 4
        private const val TRANSPORT_BIT_VPN = 8
        private const val TRANSPORT_BIT_OTHER = 16
        private const val MAX_SUBSCRIPTION_BODY_BYTES = 4 * 1024 * 1024
        private const val MAX_MANUAL_IMPORT_CHARS = 2 * 1024 * 1024
        private const val MAX_SUBSCRIPTION_NODES = 2000
        private const val MAX_LABEL_CHARS = 80
        const val BUILTIN_TGWS_NODE_ID = "builtin_tgws_default"
        const val BUILTIN_TGWS_TYPE = "tgws"
        const val DEFAULT_TGWS_ROUTE = "/apiws"
        const val MAX_TGWS_RELAYS = 32
        const val MAX_TGWS_RELAY_LEN = 256
        const val MAX_TGWS_ROUTE_LEN = 128
        private const val BUILTIN_TGWS_RAW_JSON = """{"type":"tgws","tag":"proxy","ws_route":"/apiws","disable_builtin_relays":false,"allow_direct_fallback":true}"""
        private val LEGACY_FREE_SUB_URLS: Set<String> = BuildConfig.EXTERA_LEGACY_FREE_URLS
            .split(',')
            .map { it.trim().trimEnd('/').lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
        private val ALLOWED_RAW_TOP_KEYS = setOf("outbounds", "endpoints", "dns", "route")
        private val SENSITIVE_SPOOF_HEADERS = listOf(
            "x-hwid", "x-device-os", "x-ver-os", "x-device-model", "x-device-locale", "x-app-version"
        )

        @JvmStatic
        fun isBuiltinTgwsNode(node: ServerNode?): Boolean =
            node != null && (node.id == BUILTIN_TGWS_NODE_ID || node.protocol.equals(BUILTIN_TGWS_TYPE, ignoreCase = true))

        @JvmStatic
        fun createBuiltinTgwsNode(rawJson: String = BUILTIN_TGWS_RAW_JSON): ServerNode = ServerNode(
            id = BUILTIN_TGWS_NODE_ID,
            name = "TGWS · Встроенный",
            tag = "proxy",
            protocol = BUILTIN_TGWS_TYPE,
            server = "kws.web.telegram.org",
            port = 443,
            kind = "outbound",
            rawJson = rawJson,
            subscriptionId = null,
            isRawConfig = false
        )

        @Volatile
        private var instance: ExteraBoxController? = null

        @JvmStatic
        fun getInstance(): ExteraBoxController {
            return instance ?: synchronized(this) {
                instance ?: ExteraBoxController().also { instance = it }
            }
        }

        internal fun isBlockedAddress(addr: InetAddress): Boolean {
            if (addr.isLoopbackAddress ||
                addr.isSiteLocalAddress ||
                addr.isLinkLocalAddress ||
                addr.isAnyLocalAddress ||
                addr.isMulticastAddress
            ) {
                return true
            }
            val bytes = addr.address
            if (bytes.size == 4) {
                return isBlockedIpv4Bytes(bytes[0].toInt() and 0xFF, bytes[1].toInt() and 0xFF, bytes[2].toInt() and 0xFF)
            }
            if (bytes.size == 16) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                if ((b0 and 0xFE) == 0xFC) return true
                if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
                var isV4Mapped = true
                for (i in 0 until 10) {
                    if (bytes[i].toInt() != 0) {
                        isV4Mapped = false
                        break
                    }
                }
                if (isV4Mapped && (bytes[10].toInt() and 0xFF) == 0xFF && (bytes[11].toInt() and 0xFF) == 0xFF) {
                    return isBlockedIpv4Bytes(bytes[12].toInt() and 0xFF, bytes[13].toInt() and 0xFF, bytes[14].toInt() and 0xFF)
                }
                // NAT64 well-known prefix 64:ff9b::/96
                if (b0 == 0x00 && b1 == 0x64 &&
                    (bytes[2].toInt() and 0xFF) == 0xFF && (bytes[3].toInt() and 0xFF) == 0x9B &&
                    (4 until 12).all { bytes[it].toInt() == 0 }
                ) {
                    return true
                }
                // 6to4 prefix 2002::/16
                if (b0 == 0x20 && b1 == 0x02) return true
            }
            return false
        }

        private fun isBlockedIpv4Bytes(b0: Int, b1: Int, b2: Int): Boolean {
            if (b0 == 0 || b0 == 10 || b0 == 127) return true
            if (b0 == 169 && b1 == 254) return true
            if (b0 == 172 && b1 in 16..31) return true
            if (b0 == 192 && b1 == 168) return true
            if (b0 == 100 && b1 in 64..127) return true
            if (b0 == 192 && b1 == 0 && b2 == 0) return true
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true
            if (b0 >= 224) return true
            return false
        }

        private fun parseIpv4Literal(host: String): ByteArray? {
            val parts = host.split('.')
            if (parts.isEmpty() || parts.size > 4) return null
            val values = LongArray(parts.size)
            for (i in parts.indices) {
                val part = parts[i]
                if (part.isEmpty()) return null
                val (radix, digits) = when {
                    part.startsWith("0x", ignoreCase = true) -> 16 to part.substring(2)
                    part.length > 1 && part.startsWith("0") -> 8 to part.substring(1)
                    else -> 10 to part
                }
                if (digits.isEmpty() || !digits.all { ch -> ch.digitToIntOrNull(radix) != null }) return null
                val v = digits.toLongOrNull(radix) ?: return null
                if (v < 0L) return null
                values[i] = v
            }
            val out = ByteArray(4)
            when (values.size) {
                1 -> {
                    val v = values[0]
                    if (v > 0xFFFFFFFFL) return null
                    out[0] = ((v shr 24) and 0xFF).toByte()
                    out[1] = ((v shr 16) and 0xFF).toByte()
                    out[2] = ((v shr 8) and 0xFF).toByte()
                    out[3] = (v and 0xFF).toByte()
                }
                2 -> {
                    if (values[0] > 0xFFL || values[1] > 0xFFFFFFL) return null
                    out[0] = values[0].toByte()
                    out[1] = ((values[1] shr 16) and 0xFF).toByte()
                    out[2] = ((values[1] shr 8) and 0xFF).toByte()
                    out[3] = (values[1] and 0xFF).toByte()
                }
                3 -> {
                    if (values[0] > 0xFFL || values[1] > 0xFFL || values[2] > 0xFFFFL) return null
                    out[0] = values[0].toByte()
                    out[1] = values[1].toByte()
                    out[2] = ((values[2] shr 8) and 0xFF).toByte()
                    out[3] = (values[2] and 0xFF).toByte()
                }
                4 -> {
                    for (i in 0..3) {
                        if (values[i] > 0xFFL) return null
                        out[i] = values[i].toByte()
                    }
                }
            }
            return out
        }

        private fun parseIpv6Literal(host: String): ByteArray? {
            val halves = host.split("::", limit = 3)
            if (halves.size > 2) return null
            val leftGroups = mutableListOf<Int>()
            val rightGroups = mutableListOf<Int>()

            fun parsePart(part: String, target: MutableList<Int>, allowIpv4Tail: Boolean): Boolean {
                if (part.isEmpty()) return true
                val tokens = part.split(':')
                for (i in tokens.indices) {
                    val tok = tokens[i]
                    if (tok.isEmpty()) return false
                    if (tok.contains('.')) {
                        if (!allowIpv4Tail || i != tokens.lastIndex) return false
                        val v4 = parseIpv4Literal(tok) ?: return false
                        target.add(((v4[0].toInt() and 0xFF) shl 8) or (v4[1].toInt() and 0xFF))
                        target.add(((v4[2].toInt() and 0xFF) shl 8) or (v4[3].toInt() and 0xFF))
                    } else {
                        if (tok.length > 4 || !tok.all { it.digitToIntOrNull(16) != null }) return false
                        target.add(tok.toInt(16))
                    }
                }
                return true
            }

            if (halves.size == 1) {
                if (!parsePart(halves[0], leftGroups, allowIpv4Tail = true)) return null
                if (leftGroups.size != 8) return null
            } else {
                if (!parsePart(halves[0], leftGroups, allowIpv4Tail = false)) return null
                if (!parsePart(halves[1], rightGroups, allowIpv4Tail = true)) return null
                if (leftGroups.size + rightGroups.size >= 8) return null
            }

            val groups = IntArray(8)
            for (i in leftGroups.indices) groups[i] = leftGroups[i]
            val rightStart = 8 - rightGroups.size
            for (i in rightGroups.indices) groups[rightStart + i] = rightGroups[i]

            val out = ByteArray(16)
            for (i in 0..7) {
                out[i * 2] = ((groups[i] shr 8) and 0xFF).toByte()
                out[i * 2 + 1] = (groups[i] and 0xFF).toByte()
            }
            return out
        }

        internal fun isBlockedOrLocalHost(rawHost: String): Boolean {
            val host = rawHost.trim().lowercase(Locale.ROOT).trimEnd('.').trim('[', ']')
            if (host.isEmpty()) return true
            if (host == "localhost" ||
                host.endsWith(".localhost") ||
                host.endsWith(".local") ||
                host.endsWith(".internal")
            ) return true
            if (host.contains(':')) {
                if (host.contains('%')) return true
                val bytes = parseIpv6Literal(host) ?: return true
                return isBlockedAddress(InetAddress.getByAddress(bytes))
            }
            val ipv4Bytes = parseIpv4Literal(host)
            if (ipv4Bytes != null) {
                return isBlockedAddress(InetAddress.getByAddress(ipv4Bytes))
            }
            return false
        }
    }

    data class ProxySession(
        val port: Int = 0,
        val user: String = "",
        val pass: String = ""
    )

    data class NetworkSignature(
        val networkHandle: Long,
        val transportMask: Int,
        val dnsServers: List<String>,
        val hasV4: Boolean,
        val hasV6: Boolean,
        val validated: Boolean
    )

    private data class ProxySnapshot(
        val type: String = ProxySettings.Type.SOCKS5.name,
        val address: String = "",
        val port: Int = 0,
        val user: String = "",
        val password: String = "",
        val secret: String = "",
        val enabled: Boolean = false
    ) {
        fun toProxySettings(): ProxySettings? {
            val resolvedType = runCatching { ProxySettings.Type.valueOf(type) }
                .getOrDefault(ProxySettings.Type.SOCKS5)
            val built = ProxySettings.builder()
                .setType(resolvedType)
                .setAddress(address)
                .setPort(port)
                .setUser(user)
                .setPassword(password)
                .setSecret(secret)
                .build()
            return built.takeIf { it.isValid }
        }

        fun matches(other: ProxySnapshot): Boolean =
            enabled == other.enabled &&
                type == other.type &&
                address == other.address &&
                port == other.port &&
                user == other.user &&
                password == other.password &&
                secret == other.secret
    }

    private val gson = Gson()
    private val listeners = CopyOnWriteArraySet<StateListener>()
    private val trafficListeners = CopyOnWriteArraySet<TrafficListener>()
    private val proxyBridgeListeners = CopyOnWriteArraySet<(Int, String, String) -> Unit>()
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ExteraBoxExec").apply { isDaemon = true }
    }
    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ExteraBoxIo").apply { isDaemon = true }
    }
    private val subExecutor = ThreadPoolExecutor(2, 2, 30L, TimeUnit.SECONDS, LinkedBlockingQueue()) { r ->
        Thread(r, "ExteraBoxSub").apply { isDaemon = true }
    }.apply {
        allowCoreThreadTimeOut(true)
    }
    private val pingExecutor = ThreadPoolExecutor(4, 4, 30L, TimeUnit.SECONDS, LinkedBlockingQueue()) { r ->
        Thread(r, "ExteraBoxPing").apply { isDaemon = true }
    }.apply {
        allowCoreThreadTimeOut(true)
    }
    private val savePending = AtomicBoolean(false)
    private val saveFlushRunnable = Runnable {
        ioExecutor.execute {
            savePending.set(false)
            saveStateSync()
        }
    }
    private val opGeneration = AtomicLong(0L)
    private val pingSequence = AtomicLong()
    private val networkGeneration = AtomicLong()
    private var runningNode: ServerNode? = null // serial executor only
    private val secureRandom = SecureRandom()

    private val stateLock = Any()
    private val ioWriteLock = Any()
    private var stateRevision: Long = 0L
    private var lastWrittenRevision: Long = -1L
    private var state = ExteraBoxState()
    @Volatile
    private var loaded = false
    @Volatile
    private var loadFailed = false
    @Volatile
    private var enabledCached = false
    @Volatile
    private var routePluginsCached = true
    @Volatile
    private var autoFailoverCached = false
    @Volatile
    private var disableOnSystemVpnCached = true
    @Volatile
    private var disableConditionMaskCached: Int = ProxyDisableCondition.FLAG_VPN
    @Volatile
    private var proxyCallsCached = false
    @Volatile
    private var autoUpdateSubsIntervalHoursCached: Int = 0
    @Volatile
    private var autoUpdateSubsOnStartupCached: Boolean = false
    @Volatile
    private var pausedBySystemVpnCached = false
    @Volatile
    private var pausedReasonMaskCached: Int = 0
    @Volatile
    private var selectedNodeNameCached: String? = null
    @Volatile
    private var selectedNodeLatencyCached: Int = ServerNode.LATENCY_UNKNOWN
    @Volatile
    private var hasNodesCached: Boolean = false
    private val lifecycleLock = Any()
    private val vpnCallbackRegistered = AtomicBoolean(false)
    private val dozeReceiverRegistered = AtomicBoolean(false)
    @Volatile
    private var dozeReceiver: BroadcastReceiver? = null
    @Volatile
    private var vpnNetworkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile
    private var defaultNetworkCallback: ConnectivityManager.NetworkCallback? = null
    private val networkPauseSyncRunnable = Runnable {
        checkSystemVpnAndSync()
    }
    private val networkDebounceRunnable = Runnable {
        executor.execute { evaluateNetworkStateChange() }
    }
    private val postHandoverHealthCheckRunnable = Runnable {
        if (!runningCached || pausedBySystemVpnCached) return@Runnable
        postHandoverHealthCheckPending.set(true)
        pingSelectedNodeSilent(force = true, resetOnFailure = true)
    }
    @Volatile
    private var lastObservedTransportMask: Int = -1
    @Volatile
    private var lastNetworkSignature: NetworkSignature? = null
    @Volatile
    private var networkLostAtMs: Long = 0L
    private val networkChangedInBackground = AtomicBoolean(false)
    private val dozeExitedPendingReset = AtomicBoolean(false)
    private val postHandoverHealthCheckPending = AtomicBoolean(false)
    private val consecutiveSelectedFailures = AtomicInteger(0)
    private val consecutiveHighLatency = AtomicInteger(0)
    @Volatile
    private var lastAutoFailoverSwitchMs: Long = 0L
    @Volatile
    private var savedProxySnapshot: ProxySnapshot? = null
    @Volatile
    private var savedProxySnapshotLoaded = false
    @Volatile
    private var monarchProxyActive = false
    private val proxySnapshotLock = Any()

    @Volatile
    var currentRxSpeedBps: Long = 0L
        private set

    @Volatile
    var currentTxSpeedBps: Long = 0L
        private set

    @Volatile
    private var runningCached: Boolean = false

    @Volatile
    private var cachedRoutePluginsPort: Int = 0

    @Volatile
    var activeSession: ProxySession = ProxySession()
        private set

    val activePort: Int
        get() = activeSession.port

    val activeProxyUser: String
        get() = activeSession.user

    val activeProxyPass: String
        get() = activeSession.pass

    private val lifecycleRegistered = AtomicBoolean(false)

    @Volatile
    private var lastBackgroundAtMs: Long = 0L

    @Volatile
    private var lastStartElapsedMs: Long = 0L

    @Volatile
    private var lastStartedDnsIp: String? = null

    private val failoverInProgress = AtomicBoolean(false)

    @Volatile
    private var lastFailoverCheckMs: Long = 0L

    private val selectedPingInProgress = AtomicBoolean(false)

    @Volatile
    private var lastSelectedPingElapsedMs: Long = 0L

    private val subAutoUpdateInProgress = AtomicBoolean(false)

    @Volatile
    private var lastSubAutoUpdateAttemptMs: Long = 0L

    private val subAutoUpdateTicker: Runnable = object : Runnable {
        override fun run() {
            if (autoUpdateSubsIntervalHoursCached > 0) {
                checkAutoUpdateSubscriptions(isStartup = false)
                rescheduleSubAutoUpdateTicker()
            }
        }
    }

    private val selectedPingTicker: Runnable = object : Runnable {
        override fun run() {
            val detector = ForegroundDetector.getInstance()
            if (detector != null && detector.isBackground) {
                return
            }
            if (isRunning() && !pausedBySystemVpnCached) {
                pingSelectedNodeSilent(force = true)
                AndroidUtilities.cancelRunOnUIThread(this)
                AndroidUtilities.runOnUIThread(this, ACTIVE_PING_INTERVAL_MS)
            }
        }
    }

    private val foregroundListener = object : ForegroundDetector.Listener {
        override fun onBecameForeground() {
            handleBecameForeground()
        }

        override fun onBecameBackground() {
            lastBackgroundAtMs = SystemClock.elapsedRealtime()
            stopSelectedPingTicker()
        }
    }

    @Volatile
    private var trafficActive = false
    private var lastUidRx = -1L
    private var lastUidTx = -1L
    private var lastTrafficSampleMs = 0L
    private var trafficSaveCounter = 0

    private val trafficRunnable = object : Runnable {
        override fun run() {
            if (!trafficActive || trafficListeners.isEmpty()) {
                trafficActive = false
                return
            }
            sampleTrafficNow(flushSave = false)
            if (trafficActive && trafficListeners.isNotEmpty()) {
                AndroidUtilities.runOnUIThread(this, 1000L)
            }
        }
    }

    @Volatile
    var isConnecting: Boolean = false
        private set

    @Volatile
    var lastError: String? = null
        private set

    private val directHttpClient: OkHttpClient by lazy {
        ExteraHttpClient.client.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .proxyAuthenticator(okhttp3.Authenticator.NONE)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .dns { hostname ->
                val addrs = okhttp3.Dns.SYSTEM.lookup(hostname)
                val safe = addrs.filter { !isBlockedAddress(it) }
                if (safe.isEmpty()) {
                    throw java.net.UnknownHostException("Blocked local/private address for $hostname")
                }
                safe
            }
            .addInterceptor { chain ->
                var req = chain.request()
                val initialScheme = req.url.scheme
                val initialHost = req.url.host
                val initialPort = req.url.port
                var resp = chain.proceed(req)
                var redirects = 0
                while (resp.isRedirect && redirects < 4) {
                    val loc = resp.header("Location") ?: break
                    val nextUrl = req.url.resolve(loc) ?: break
                    val nextScheme = nextUrl.scheme
                    if (nextScheme != "https" && nextScheme != "http") break
                    if (initialScheme == "https" && nextScheme == "http") {
                        resp.close()
                        throw java.io.IOException("Blocked HTTPS->HTTP downgrade redirect")
                    }
                    try {
                        validateSubscriptionUrl(nextUrl.toString())
                    } catch (e: IllegalArgumentException) {
                        resp.close()
                        throw java.io.IOException("Blocked redirect URL: ${e.message}", e)
                    }
                    resp.close()
                    val sameOrigin = nextScheme == initialScheme &&
                        nextUrl.host.equals(initialHost, ignoreCase = true) &&
                        nextUrl.port == initialPort
                    val nextBuilder = req.newBuilder().url(nextUrl)
                    if (!sameOrigin) {
                        for (h in SENSITIVE_SPOOF_HEADERS) {
                            nextBuilder.removeHeader(h)
                        }
                        nextBuilder.removeHeader("Authorization")
                    }
                    req = nextBuilder.build()
                    resp = chain.proceed(req)
                    redirects++
                }
                resp
            }
            .build()
    }

    fun addListener(listener: StateListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: StateListener) {
        listeners.remove(listener)
    }

    fun addTrafficListener(listener: TrafficListener) {
        trafficListeners.add(listener)
        if (isRunning()) {
            AndroidUtilities.runOnUIThread { startTrafficTickerIfNeeded() }
        }
    }

    fun removeTrafficListener(listener: TrafficListener) {
        trafficListeners.remove(listener)
        if (trafficListeners.isEmpty() && trafficActive) {
            sampleTrafficNow(flushSave = true)
            AndroidUtilities.runOnUIThread {
                if (trafficListeners.isEmpty()) {
                    trafficActive = false
                    AndroidUtilities.cancelRunOnUIThread(trafficRunnable)
                }
            }
        }
    }

    private fun startTrafficMonitor() {
        ioExecutor.execute {
            val (rx, tx) = Exterabox.trafficStats()
            lastUidRx = rx
            lastUidTx = tx
            lastTrafficSampleMs = SystemClock.elapsedRealtime()
            trafficSaveCounter = 0
            currentRxSpeedBps = 0L
            currentTxSpeedBps = 0L
            AndroidUtilities.runOnUIThread {
                startTrafficTickerIfNeeded()
            }
        }
    }

    private fun startTrafficTickerIfNeeded() {
        if (trafficListeners.isEmpty()) {
            trafficActive = false
            AndroidUtilities.cancelRunOnUIThread(trafficRunnable)
            return
        }
        if (!trafficActive) {
            trafficActive = true
            AndroidUtilities.runOnUIThread(trafficRunnable, 1000L)
        }
    }

    private fun stopTrafficMonitor(accountFinalDelta: Boolean = false) {
        AndroidUtilities.runOnUIThread {
            trafficActive = false
            AndroidUtilities.cancelRunOnUIThread(trafficRunnable)
        }
        sampleTrafficNow(flushSave = true, accountFinalDelta = accountFinalDelta)
    }

    private fun sampleTrafficNow(flushSave: Boolean = false, accountFinalDelta: Boolean = false) {
        ioExecutor.execute {
            val nowMs = SystemClock.elapsedRealtime()
            val (nowRx, nowTx) = Exterabox.trafficStats()
            if (lastTrafficSampleMs == 0L) {
                lastUidRx = nowRx
                lastUidTx = nowTx
                lastTrafficSampleMs = nowMs
                return@execute
            }

            val elapsedMs = (nowMs - lastTrafficSampleMs).coerceAtLeast(100L)
            var rxDelta = 0L
            var txDelta = 0L
            if (lastUidRx >= 0L && nowRx >= lastUidRx) rxDelta = nowRx - lastUidRx
            if (lastUidTx >= 0L && nowTx >= lastUidTx) txDelta = nowTx - lastUidTx

            lastUidRx = nowRx
            lastUidTx = nowTx
            lastTrafficSampleMs = nowMs

            val running = isRunning()
            val rxSpeed = if (running) (rxDelta * 1000L) / elapsedMs else 0L
            val txSpeed = if (running) (txDelta * 1000L) / elapsedMs else 0L
            currentRxSpeedBps = rxSpeed
            currentTxSpeedBps = txSpeed
            if (!running && !accountFinalDelta) {
                rxDelta = 0L
                txDelta = 0L
            }

            var nodeRxTotal = 0L
            var nodeTxTotal = 0L
            synchronized(stateLock) {
                val id = state.selectedNodeId ?: state.nodes.firstOrNull()?.id
                val node = if (id != null) state.nodes.firstOrNull { it.id == id } else null
                if (node != null) {
                    if (rxDelta > 0L) node.rxBytes += rxDelta
                    if (txDelta > 0L) node.txBytes += txDelta
                    if (rxDelta > 0L || txDelta > 0L) stateRevision++
                    nodeRxTotal = node.rxBytes
                    nodeTxTotal = node.txBytes
                }
            }

            trafficSaveCounter++
            if (flushSave || (trafficSaveCounter >= 180 && (rxDelta > 0L || txDelta > 0L))) {
                trafficSaveCounter = 0
                saveStateSync()
            }

            if (trafficListeners.isNotEmpty()) {
                val totalSumRx = nodeRxTotal
                val totalSumTx = nodeTxTotal
                AndroidUtilities.runOnUIThread {
                    trafficListeners.forEach {
                        it.onExteraBoxTrafficUpdated(rxSpeed, txSpeed, totalSumRx, totalSumTx)
                    }
                }
            }
        }
    }

    fun resetNodeTraffic(nodeId: String) {
        ensureLoaded()
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.nodes.firstOrNull { it.id == nodeId }?.apply {
                rxBytes = 0L
                txBytes = 0L
                stateRevision++
            }
        }
        saveState()
        notifyStateChanged()
    }

    fun registerPythonProxyListener(callback: (Int, String, String) -> Unit) {
        proxyBridgeListeners.add(callback)
        val port = getPluginProxyPort()
        val session = activeSession
        if (port > 0) {
            runCatching { callback(port, session.user, session.pass) }
        }
    }

    fun unregisterPythonProxyListener(callback: (Int, String, String) -> Unit) {
        proxyBridgeListeners.remove(callback)
    }

    private fun notifyStateChanged() {
        AndroidUtilities.runOnUIThread {
            listeners.forEach { it.onExteraBoxStateChanged() }
        }
    }

    private fun notifyPythonProxyChanged() {
        val port = getPluginProxyPort()
        val session = activeSession
        proxyBridgeListeners.forEach { cb ->
            runCatching { cb(port, session.user, session.pass) }.onFailure { FileLog.e("ExteraBox python proxy notify error", it) }
        }
    }

    private fun stateFile(): File = File(ApplicationLoader.applicationContext.filesDir, STATE_FILE_NAME)

    private fun updateFlagCachesLocked() {
        enabledCached = state.enabled
        routePluginsCached = state.routePlugins
        autoFailoverCached = state.autoFailover
        val mask = state.disableConditionMask and ProxyDisableCondition.MASK_ALL
        state.disableConditionMask = mask
        state.disableOnSystemVpn = (mask and ProxyDisableCondition.FLAG_VPN) != 0
        disableConditionMaskCached = mask
        disableOnSystemVpnCached = state.disableOnSystemVpn
        proxyCallsCached = state.proxyCalls
        autoUpdateSubsIntervalHoursCached = state.autoUpdateSubsIntervalHours.coerceIn(0, 168)
        autoUpdateSubsOnStartupCached = state.autoUpdateSubsOnStartup
        val selId = state.selectedNodeId
        val selNode = if (selId != null) {
            state.nodes.firstOrNull { it.id == selId } ?: state.nodes.firstOrNull()
        } else {
            state.nodes.firstOrNull()
        }
        selectedNodeNameCached = selNode?.name
        selectedNodeLatencyCached = selNode?.latencyMs ?: ServerNode.LATENCY_UNKNOWN
        hasNodesCached = state.nodes.isNotEmpty()
    }

    private fun retryRecoverIfLoadFailedLocked() {
        if (!loadFailed) return
        try {
            val file = stateFile()
            var raw: String? = if (file.exists()) file.readText(Charsets.UTF_8) else null
            if (raw.isNullOrBlank()) {
                val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                raw = prefs.getString(KEY_STATE, null)
            }
            when (ExteraCryptoHelper.decryptStrict(raw)) {
                is ExteraCryptoHelper.DecryptResult.Ok,
                is ExteraCryptoHelper.DecryptResult.Empty -> {
                    loadFailed = false
                }
                is ExteraCryptoHelper.DecryptResult.Error -> {
                    // The key can no longer decrypt the stored state (keystore key is gone). Keep a copy and
                    // start fresh, otherwise every later change would be dropped by saveStateSync().
                    try {
                        val f = stateFile()
                        if (f.exists()) {
                            val corrupt = File(f.parentFile, "$STATE_FILE_NAME.corrupt")
                            if (!f.renameTo(corrupt)) f.delete()
                        }
                        val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        val legacyRaw = prefs.getString(KEY_STATE, null)
                        if (!legacyRaw.isNullOrBlank()) {
                            prefs.edit().putString("state_json_corrupt", legacyRaw).remove(KEY_STATE).commit()
                        } else {
                            prefs.edit().remove(KEY_STATE).commit()
                        }
                    } catch (_: Throwable) {
                    }
                    loadFailed = false
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(stateLock) {
            if (loaded) return
            var migratedFromLegacyPrefs = false
            try {
                val file = stateFile()
                var raw: String? = if (file.exists()) file.readText(Charsets.UTF_8) else null
                if (raw.isNullOrBlank()) {
                    val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    raw = prefs.getString(KEY_STATE, null)
                    if (!raw.isNullOrBlank()) {
                        migratedFromLegacyPrefs = true
                    }
                }
                when (val res = ExteraCryptoHelper.decryptStrict(raw)) {
                    is ExteraCryptoHelper.DecryptResult.Ok -> {
                        val parsed = gson.fromJson(res.value, ExteraBoxState::class.java)
                        if (parsed != null) {
                            val rawNodes: MutableList<ServerNode>? = parsed.nodes
                            val rawSubs: MutableList<SubscriptionItem>? = parsed.subscriptions
                            if (rawNodes == null) parsed.nodes = mutableListOf()
                            if (rawSubs == null) parsed.subscriptions = mutableListOf()
                            if (applyRawJsonMigrations(res.value, parsed)) {
                                migratedFromLegacyPrefs = true
                            }
                            state = parsed
                        }
                    }
                    is ExteraCryptoHelper.DecryptResult.Empty -> {
                        state = ExteraBoxState()
                    }
                    is ExteraCryptoHelper.DecryptResult.Error -> {
                        FileLog.e("ExteraBox: decrypt state failed, preserving existing file", res.cause)
                        loadFailed = true
                        state = ExteraBoxState()
                        updateFlagCachesLocked()
                        loaded = true
                        return
                    }
                }
            } catch (e: Exception) {
                FileLog.e("ExteraBox: failed to load state", e)
                loadFailed = true
                state = ExteraBoxState()
                updateFlagCachesLocked()
                loaded = true
                return
            }
            var needsSave = migratedFromLegacyPrefs
            val rawDeviceHwid: String? = state.deviceHwid
            val migratedFromPreHwid = rawDeviceHwid.isNullOrBlank()
            if (migratedFromPreHwid) {
                state.deviceHwid = generateDefaultHwid()
                state.defaultHwidEnabled = true
                needsSave = true
            }
            val rawDefaultPreset: String? = state.defaultClientPreset
            if (rawDefaultPreset.isNullOrBlank()) {
                state.defaultClientPreset = ClientSpoofPreset.HAPP.id
                needsSave = true
            }
            val rawDefaultCustomUa: String? = state.defaultCustomUserAgent
            if (rawDefaultCustomUa == null) {
                state.defaultCustomUserAgent = ""
                needsSave = true
            }
            state.subscriptions.forEach { sub ->
                val cp: String? = sub.clientPreset
                if (cp == null) {
                    sub.clientPreset = ""
                    needsSave = true
                }
                val cua: String? = sub.customUserAgent
                if (cua == null) {
                    sub.customUserAgent = ""
                    needsSave = true
                }
                val ch: String? = sub.customHwid
                if (ch == null) {
                    sub.customHwid = ""
                    needsSave = true
                }
                if (migratedFromPreHwid) {
                    sub.hwidEnabled = true
                    sub.uploadBytes = -1L
                    sub.downloadBytes = -1L
                    sub.totalBytes = -1L
                    sub.expireTimestampSec = -1L
                    needsSave = true
                }
            }
            if (ensureTgwsDefaultsLocked(state)) {
                needsSave = true
            }
            if (stripLegacyFreeNl3Locked(state)) {
                needsSave = true
            }
            state.nodes.forEach { it.latencyMs = ServerNode.LATENCY_UNKNOWN }
            if (ensureBuiltinTgwsLocked(state)) {
                needsSave = true
            }
            updateFlagCachesLocked()
            if (needsSave) {
                stateRevision++
            }
            loaded = true
            if (needsSave) {
                saveStateAsync()
            }
        }
    }

    private fun generateDefaultHwid(): String {
        return try {
            val androidId = Settings.Secure.getString(
                ApplicationLoader.applicationContext.contentResolver,
                Settings.Secure.ANDROID_ID
            )
            if (!androidId.isNullOrBlank()) {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest("$androidId:exterabox".toByteArray(Charsets.UTF_8))
                digest.take(8).joinToString("") { "%02X".format(it) }
            } else {
                UUID.randomUUID().toString().replace("-", "").take(16).uppercase(Locale.ROOT)
            }
        } catch (_: Throwable) {
            UUID.randomUUID().toString().replace("-", "").take(16).uppercase(Locale.ROOT)
        }
    }

    private fun saveState() {
        if (savePending.compareAndSet(false, true)) {
            AndroidUtilities.cancelRunOnUIThread(saveFlushRunnable)
            AndroidUtilities.runOnUIThread(saveFlushRunnable, 500L)
        }
    }

    private fun saveStateSync() {
        val json: String
        val revision: Long
        synchronized(stateLock) {
            if (loadFailed) return
            revision = stateRevision
            json = gson.toJson(state)
        }
        synchronized(ioWriteLock) {
            if (revision < lastWrittenRevision) return
            try {
                val encrypted = ExteraCryptoHelper.encryptStrict(json) ?: return
                val target = stateFile()
                val tmp = File(target.parentFile, "$STATE_FILE_NAME.tmp")
                tmp.writeText(encrypted, Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(encrypted, Charsets.UTF_8)
                    tmp.delete()
                }
                lastWrittenRevision = revision
                val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                if (prefs.contains(KEY_STATE)) {
                    prefs.edit().remove(KEY_STATE).apply()
                }
            } catch (e: Exception) {
                FileLog.e("ExteraBox: failed to save state", e)
            }
        }
    }

    private fun saveStateAsync() {
        saveState()
    }

    private fun updatePluginProxyPortCache() {
        val route = enabledCached && routePluginsCached
        val port = activeSession.port
        cachedRoutePluginsPort = if (route && port in 1..65535 && runningCached) port else 0
    }

    fun isLoaded(): Boolean = loaded

    fun preloadAsync() {
        if (loaded) return
        ioExecutor.execute {
            val wasLoaded = loaded
            ensureLoaded()
            if (!wasLoaded) {
                notifyStateChanged()
            }
        }
    }

    fun getSelectedNodeNameFast(): String? {
        if (!loaded) {
            preloadAsync()
            return null
        }
        return selectedNodeNameCached
    }

    fun getSubscriptionNameFast(subId: String): String? {
        if (!loaded) {
            preloadAsync()
            return null
        }
        return synchronized(stateLock) {
            state.subscriptions.firstOrNull { it.id == subId }?.name
        }
    }

    fun isEnabledFast(): Boolean = enabledCached

    fun isEnabled(): Boolean {
        if (!loaded && android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            ensureLoaded()
        }
        return enabledCached
    }

    fun isRoutePlugins(): Boolean = routePluginsCached

    fun isAutoFailover(): Boolean = autoFailoverCached

    fun isDisableOnSystemVpn(): Boolean = disableOnSystemVpnCached

    fun getDisableConditionMask(): Int = disableConditionMaskCached

    fun isProxyCalls(): Boolean = proxyCallsCached

    fun getAutoUpdateSubsIntervalHours(): Int = autoUpdateSubsIntervalHoursCached

    fun isAutoUpdateSubsOnStartup(): Boolean = autoUpdateSubsOnStartupCached

    fun isPausedBySystemVpn(): Boolean = pausedBySystemVpnCached

    fun isPausedByAutoCondition(): Boolean = pausedReasonMaskCached != 0

    fun getPauseReasonMask(): Int = disableConditionMaskCached and getActivePauseConditionMask()

    fun getPauseReasonLabel(): String? {
        val activeMask = pausedReasonMaskCached
        if (activeMask == 0) return null
        return ProxyDisableCondition.formatMask(activeMask)
    }

    fun hasNodesFast(): Boolean = hasNodesCached

    fun getSelectedNodeLatencyFast(): Int = selectedNodeLatencyCached

    fun getActivePauseConditionMask(): Int {
        return try {
            val cm = ApplicationLoader.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return 0
            val active = cm.activeNetwork ?: return 0
            val caps = cm.getNetworkCapabilities(active) ?: return 0
            extractPauseConditionFlags(caps)
        } catch (_: Throwable) {
            0
        }
    }

    private fun extractPauseConditionFlags(caps: NetworkCapabilities): Int {
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
            return ProxyDisableCondition.FLAG_VPN
        }
        var flags = 0
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            flags = flags or ProxyDisableCondition.FLAG_MOBILE
        }
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            flags = flags or ProxyDisableCondition.FLAG_WIFI
        }
        return flags
    }

    fun isSystemVpnActive(): Boolean =
        (getActivePauseConditionMask() and ProxyDisableCondition.FLAG_VPN) != 0

    fun getVoipProxy(): org.telegram.messenger.voip.Instance.Proxy? {
        if (!proxyCallsCached || !isRunning() || pausedBySystemVpnCached) return null
        val s = activeSession
        if (s.port !in 1..65535) return null
        return org.telegram.messenger.voip.Instance.Proxy("127.0.0.1", s.port, s.user, s.pass)
    }

    fun getSubscriptionName(subId: String): String? {
        ensureLoaded()
        return synchronized(stateLock) {
            state.subscriptions.firstOrNull { it.id == subId }?.name
        }
    }

    fun getStateSnapshot(): ExteraBoxState {
        ensureLoaded()
        synchronized(stateLock) {
            val relaysCopy: List<String> = (state.tgwsCustomRelays as List<String>?).orEmpty().toList()
            return ExteraBoxState(
                enabled = state.enabled,
                routePlugins = state.routePlugins,
                selectedNodeId = state.selectedNodeId,
                nodes = state.nodes.map { it.copy() }.toMutableList(),
                subscriptions = state.subscriptions.map { it.copy() }.toMutableList(),
                deviceHwid = state.deviceHwid,
                defaultClientPreset = state.defaultClientPreset,
                defaultCustomUserAgent = state.defaultCustomUserAgent,
                defaultHwidEnabled = state.defaultHwidEnabled,
                autoFailover = state.autoFailover,
                disableOnSystemVpn = state.disableOnSystemVpn,
                disableConditionMask = state.disableConditionMask and ProxyDisableCondition.MASK_ALL,
                tgwsCustomRelays = relaysCopy,
                tgwsRoute = normalizeTgwsRoute(state.tgwsRoute),
                tgwsDisableBuiltinRelays = state.tgwsDisableBuiltinRelays,
                tgwsAllowDirectFallback = state.tgwsAllowDirectFallback,
                tgwsRotationSeed = state.tgwsRotationSeed,
                proxyCalls = state.proxyCalls,
                autoUpdateSubsIntervalHours = state.autoUpdateSubsIntervalHours,
                autoUpdateSubsOnStartup = state.autoUpdateSubsOnStartup
            )
        }
    }

    fun getEffectiveHwid(sub: SubscriptionItem? = null): String {
        ensureLoaded()
        synchronized(stateLock) {
            val custom = sub?.customHwid?.trim()
            if (!custom.isNullOrEmpty()) return custom
            if (state.deviceHwid.isBlank()) {
                state.deviceHwid = generateDefaultHwid()
                stateRevision++
            }
            return state.deviceHwid
        }
    }

    fun getEffectiveClientPreset(sub: SubscriptionItem? = null): ClientSpoofPreset {
        ensureLoaded()
        synchronized(stateLock) {
            val id = sub?.clientPreset?.takeIf { it.isNotBlank() } ?: state.defaultClientPreset
            return ClientSpoofPreset.fromId(id)
        }
    }

    fun getEffectiveUserAgent(sub: SubscriptionItem? = null): String {
        ensureLoaded()
        synchronized(stateLock) {
            val preset = getEffectiveClientPreset(sub)
            if (preset == ClientSpoofPreset.CUSTOM) {
                val subUa = sub?.customUserAgent?.trim()
                if (!subUa.isNullOrEmpty()) return subUa
                val globalUa = state.defaultCustomUserAgent.trim()
                if (globalUa.isNotEmpty()) return globalUa
                return ClientSpoofPreset.HAPP.userAgent
            }
            return preset.userAgent
        }
    }

    fun setGlobalSpoofSettings(
        hwidEnabled: Boolean,
        deviceHwid: String,
        presetId: String,
        customUserAgent: String
    ) {
        ensureLoaded()
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.defaultHwidEnabled = hwidEnabled
            state.deviceHwid = deviceHwid.trim().take(128).ifBlank { generateDefaultHwid() }
            state.defaultClientPreset = ClientSpoofPreset.fromId(presetId).id
            state.defaultCustomUserAgent = customUserAgent.trim().take(256)
            stateRevision++
        }
        saveState()
        notifyStateChanged()
    }

    fun regenerateDeviceHwid(): String {
        ensureLoaded()
        val next = UUID.randomUUID().toString().replace("-", "").take(16).uppercase(Locale.ROOT)
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.deviceHwid = next
            stateRevision++
        }
        saveState()
        notifyStateChanged()
        return next
    }

    fun updateSubscriptionSpoofSettings(
        subId: String,
        hwidEnabled: Boolean,
        clientPreset: String,
        customUserAgent: String,
        customHwid: String
    ) {
        ensureLoaded()
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.subscriptions.firstOrNull { it.id == subId }?.apply {
                this.hwidEnabled = hwidEnabled
                this.clientPreset = clientPreset.trim()
                this.customUserAgent = customUserAgent.trim().take(256)
                this.customHwid = customHwid.trim().take(128)
                stateRevision++
            }
        }
        saveState()
        notifyStateChanged()
    }

    fun getSelectedNode(): ServerNode? {
        ensureLoaded()
        synchronized(stateLock) {
            val id = state.selectedNodeId ?: return state.nodes.firstOrNull()
            return state.nodes.firstOrNull { it.id == id } ?: state.nodes.firstOrNull()
        }
    }

    fun getPluginProxyPort(): Int {
        return cachedRoutePluginsPort
    }

    fun isRunningFast(): Boolean = runningCached

    fun isRunning(): Boolean = runningCached && Exterabox.isRunning()

    fun initOnStartup() {
        ensureLifecycleRegistered()
        executor.execute {
            ensureLoaded()
            val hasSelected = synchronized(stateLock) { getSelectedNode() != null }
            val shouldStart = synchronized(stateLock) { state.enabled && hasSelected }
            val pauseMask = getPauseReasonMask()
            if (shouldStart) {
                if (pauseMask != 0) {
                    pausedReasonMaskCached = pauseMask
                    pausedBySystemVpnCached = true
                    notifyStateChanged()
                } else {
                    pausedReasonMaskCached = 0
                    pausedBySystemVpnCached = false
                    startAsync()
                }
            } else if (hasSelected && pauseMask == 0) {
                pingSelectedNodeSilent(force = true)
            }
            rescheduleSubAutoUpdateTicker()
            if (autoUpdateSubsOnStartupCached || autoUpdateSubsIntervalHoursCached > 0) {
                AndroidUtilities.runOnUIThread({ checkAutoUpdateSubscriptions(isStartup = true) }, 3_500L)
            }
        }
    }

    private fun schedulePauseConditionSync(delayMs: Long = NETWORK_CALLBACK_DEBOUNCE_MS) {
        AndroidUtilities.cancelRunOnUIThread(networkPauseSyncRunnable)
        AndroidUtilities.runOnUIThread(networkPauseSyncRunnable, delayMs)
    }

    private fun scheduleNetworkEvaluate(delayMs: Long = NETWORK_CALLBACK_DEBOUNCE_MS) {
        AndroidUtilities.cancelRunOnUIThread(networkDebounceRunnable)
        AndroidUtilities.runOnUIThread(networkDebounceRunnable, delayMs)
    }

    private fun schedulePostHandoverHealthCheck(delayMs: Long = POST_HANDOVER_HEALTH_CHECK_DELAY_MS) {
        AndroidUtilities.cancelRunOnUIThread(postHandoverHealthCheckRunnable)
        AndroidUtilities.runOnUIThread(postHandoverHealthCheckRunnable, delayMs)
    }

    private fun isAppInBackground(): Boolean {
        val detector = ForegroundDetector.getInstance()
        return detector != null && detector.isBackground
    }

    private fun clearPendingPingStatesAndNotify() {
        var changedUi = false
        synchronized(stateLock) {
            state.nodes.forEach {
                it.pingToken = 0L
                if (it.latencyMs == ServerNode.LATENCY_TESTING) {
                    it.latencyMs = ServerNode.LATENCY_UNKNOWN
                    changedUi = true
                }
            }
            if (changedUi) {
                updateFlagCachesLocked()
            }
        }
        if (changedUi) {
            notifyStateChanged()
        }
    }

    private fun createDefaultNetworkCallback(): ConnectivityManager.NetworkCallback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                lastObservedTransportMask = getActivePauseConditionMask()
                scheduleNetworkEvaluate()
            }

            override fun onLost(network: Network) {
                lastObservedTransportMask = -1
                scheduleNetworkEvaluate()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                lastObservedTransportMask = getActivePauseConditionMask()
                scheduleNetworkEvaluate()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                scheduleNetworkEvaluate()
            }
        }

    private fun createVpnNetworkCallback(): ConnectivityManager.NetworkCallback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                lastObservedTransportMask = getActivePauseConditionMask()
                schedulePauseConditionSync()
            }

            override fun onLost(network: Network) {
                lastObservedTransportMask = -1
                schedulePauseConditionSync()
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val cur = getActivePauseConditionMask()
                if (cur != lastObservedTransportMask) {
                    lastObservedTransportMask = cur
                    schedulePauseConditionSync()
                }
            }
        }

    private fun handleDeviceIdleModeChanged() {
        try {
            val pm = ApplicationLoader.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                ?: return
            if (pm.isDeviceIdleMode) return
            if (!loaded || !enabledCached || pausedBySystemVpnCached) return
            val inBackground = isAppInBackground()
            executor.execute {
                try {
                    if (!isRunning() || activeSession.port !in 1..65535) {
                        if (inBackground) {
                            dozeExitedPendingReset.set(true)
                        }
                        return@execute
                    }
                    val dnsList = getActiveSystemDnsList()
                    if (dnsList.isNotEmpty() && dnsList != lastStartedDnsIp) {
                        Exterabox.setSystemDns(dnsList)
                        lastStartedDnsIp = dnsList
                    }
                    Exterabox.flushDns()
                    Exterabox.resetConnections()
                    dozeExitedPendingReset.set(false)
                    postHandoverHealthCheckPending.set(true)
                    AndroidUtilities.runOnUIThread {
                        for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                            try {
                                if (AccountInstance.getInstance(a).userConfig.isClientActivated) {
                                    ConnectionsManager.getInstance(a).resumeNetworkMaybe()
                                }
                            } catch (_: Throwable) {
                            }
                        }
                    }
                    pingSelectedNodeSilent(force = true, resetOnFailure = true)
                } catch (t: Throwable) {
                    if (inBackground) {
                        dozeExitedPendingReset.set(true)
                    }
                    FileLog.e("ExteraBox: doze exit recovery failed", t)
                }
            }
        } catch (t: Throwable) {
            FileLog.e("ExteraBox: handleDeviceIdleModeChanged error", t)
        }
    }

    private fun ensureLifecycleRegistered() {
        synchronized(lifecycleLock) {
            if (!lifecycleRegistered.get()) {
                val detector = ForegroundDetector.getInstance()
                if (detector != null && lifecycleRegistered.compareAndSet(false, true)) {
                    detector.addListener(foregroundListener)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                dozeReceiverRegistered.compareAndSet(false, true)
            ) {
                try {
                    val receiver = object : BroadcastReceiver() {
                        override fun onReceive(context: Context?, intent: Intent?) {
                            if (intent?.action != PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED) return
                            handleDeviceIdleModeChanged()
                        }
                    }
                    val filter = IntentFilter(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
                    ContextCompat.registerReceiver(
                        ApplicationLoader.applicationContext,
                        receiver,
                        filter,
                        ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                    dozeReceiver = receiver
                } catch (t: Throwable) {
                    dozeReceiverRegistered.set(false)
                    FileLog.e("ExteraBox: register doze receiver failed", t)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                vpnCallbackRegistered.compareAndSet(false, true)
            ) {
                try {
                    val cm = ApplicationLoader.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    if (cm == null) {
                        vpnCallbackRegistered.set(false)
                        return
                    }
                    lastObservedTransportMask = getActivePauseConditionMask()
                    lastNetworkSignature = readActiveNetworkSignature()

                    val defaultCb = createDefaultNetworkCallback()
                    defaultNetworkCallback = defaultCb
                    cm.registerDefaultNetworkCallback(defaultCb)

                    val vpnCb = createVpnNetworkCallback()
                    vpnNetworkCallback = vpnCb
                    val vpnReq = NetworkRequest.Builder()
                        .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                        .build()
                    cm.registerNetworkCallback(vpnReq, vpnCb)
                } catch (t: Throwable) {
                    unregisterNetworkCallbacks()
                    FileLog.e("ExteraBox: register network callbacks failed", t)
                }
            }
        }
    }

    private fun unregisterNetworkCallbacks() {
        synchronized(lifecycleLock) {
            AndroidUtilities.cancelRunOnUIThread(networkPauseSyncRunnable)
            AndroidUtilities.cancelRunOnUIThread(networkDebounceRunnable)
            AndroidUtilities.cancelRunOnUIThread(postHandoverHealthCheckRunnable)
            val cm = try {
                ApplicationLoader.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            } catch (_: Throwable) {
                null
            }
            val dcb = defaultNetworkCallback
            defaultNetworkCallback = null
            val vcb = vpnNetworkCallback
            vpnNetworkCallback = null
            if (cm != null) {
                if (dcb != null) runCatching { cm.unregisterNetworkCallback(dcb) }
                if (vcb != null) runCatching { cm.unregisterNetworkCallback(vcb) }
            }
            vpnCallbackRegistered.set(false)
            val dr = dozeReceiver
            dozeReceiver = null
            if (dr != null) {
                runCatching { ApplicationLoader.applicationContext.unregisterReceiver(dr) }
            }
            dozeReceiverRegistered.set(false)
        }
    }

    fun checkSystemVpnAndSync() {
        checkSystemVpnAndSyncInternal()
    }

    private fun checkSystemVpnAndSyncInternal(): Boolean {
        if (!loaded) {
            executor.execute {
                ensureLoaded()
                checkSystemVpnAndSyncInternal()
            }
            return false
        }
        val reasonMask = getPauseReasonMask()
        val shouldPause = reasonMask != 0
        val shouldBeEnabled = synchronized(stateLock) { state.enabled && getSelectedNode() != null }
        if (shouldPause) {
            val prevMask = pausedReasonMaskCached
            pausedReasonMaskCached = reasonMask
            val needStop = !pausedBySystemVpnCached || isRunning() || isConnecting
            pausedBySystemVpnCached = true
            if (needStop) {
                stopAsync()
            } else if (prevMask != reasonMask) {
                notifyStateChanged()
            }
            return true
        } else if (pausedBySystemVpnCached || pausedReasonMaskCached != 0) {
            pausedReasonMaskCached = 0
            pausedBySystemVpnCached = false
            if (shouldBeEnabled) {
                startAsync()
                return true
            } else {
                notifyStateChanged()
            }
        }
        return false
    }

    private fun evaluateNetworkStateChange() {
        ensureLifecycleRegistered()
        if (!loaded) {
            ensureLoaded()
        }
        val pauseHandled = checkSystemVpnAndSyncInternal()
        val currentSig = readActiveNetworkSignature()
        if (currentSig == null) {
            if (networkLostAtMs == 0L) {
                networkLostAtMs = SystemClock.elapsedRealtime()
            }
            lastNetworkSignature = null
            if (isAppInBackground()) {
                networkChangedInBackground.set(true)
            }
            AndroidUtilities.cancelRunOnUIThread(postHandoverHealthCheckRunnable)
            networkGeneration.incrementAndGet()
            clearPendingPingStatesAndNotify()
            // Не подменяем DNS на 1.1.1.1 и не перезапускаем ядро при отсутствии сети.
            return
        }

        val prevSig = lastNetworkSignature
        val returnedAfterLoss = networkLostAtMs > 0L
        if (returnedAfterLoss) {
            networkLostAtMs = 0L
        }
        val dnsCsv = currentSig.dnsServers.joinToString(",")
        val linkChanged = prevSig != null && (
            currentSig.networkHandle != prevSig.networkHandle ||
                currentSig.transportMask != prevSig.transportMask
            )
        val dnsChanged = prevSig == null || currentSig.dnsServers != prevSig.dnsServers
        val familyChanged = prevSig != null && (
            currentSig.hasV4 != prevSig.hasV4 ||
                currentSig.hasV6 != prevSig.hasV6
            )
        val validatedJustNow = prevSig != null && currentSig.validated && !prevSig.validated
        if (!returnedAfterLoss && !linkChanged && !dnsChanged && !familyChanged && !validatedJustNow) {
            return
        }

        lastNetworkSignature = currentSig
        val inBackground = isAppInBackground()
        if (inBackground && (returnedAfterLoss || linkChanged || dnsChanged || familyChanged)) {
            networkChangedInBackground.set(true)
        }
        if (pauseHandled || pausedBySystemVpnCached) {
            return
        }

        if ((returnedAfterLoss || linkChanged || familyChanged) && autoUpdateSubsIntervalHoursCached > 0) {
            checkAutoUpdateSubscriptions(isStartup = false)
        }

        val shouldRun = synchronized(stateLock) { state.enabled && getSelectedNode() != null }
        if (!shouldRun || isConnecting) return

        val cur = activeSession
        val now = SystemClock.elapsedRealtime()
        if (!isRunning() || cur.port !in 1..65535) {
            if (now - lastStartElapsedMs >= 1500L || !isRunning()) {
                startAsync()
            }
            return
        }

        if (dnsChanged && !linkChanged && !returnedAfterLoss && !familyChanged) {
            // Изменились только DNS-серверы на том же интерфейсе — обновляем без разрыва TCP и без рестарта ядра.
            if (dnsCsv.isNotEmpty()) {
                Exterabox.setSystemDns(dnsCsv)
                lastStartedDnsIp = dnsCsv
            }
            return
        }

        if (returnedAfterLoss || linkChanged || familyChanged) {
            networkGeneration.incrementAndGet()
            clearPendingPingStatesAndNotify()
            if (dnsCsv.isNotEmpty()) {
                Exterabox.setSystemDns(dnsCsv)
                lastStartedDnsIp = dnsCsv
            }
            Exterabox.flushDns()
            runCatching { Exterabox.resetConnections() }
            applyTelegramProxy(true, cur.port, cur.user, cur.pass)
            postHandoverHealthCheckPending.set(true)
            startSelectedPingTicker()
            schedulePostHandoverHealthCheck()
        } else if (validatedJustNow) {
            if (lastSelectedPingElapsedMs == 0L || selectedNodeLatencyCached <= 0) {
                schedulePostHandoverHealthCheck()
            }
        }
    }

    private fun handleBecameForeground() {
        if (!loaded) {
            executor.execute {
                ensureLoaded()
                AndroidUtilities.runOnUIThread { handleBecameForeground() }
            }
            return
        }
        if (autoUpdateSubsIntervalHoursCached > 0) {
            checkAutoUpdateSubscriptions(isStartup = false)
            rescheduleSubAutoUpdateTicker()
        }
        val shouldRun = synchronized(stateLock) { state.enabled && getSelectedNode() != null }
        if (!shouldRun) return
        if (getPauseReasonMask() != 0) {
            checkSystemVpnAndSync()
            return
        } else if (pausedBySystemVpnCached || pausedReasonMaskCached != 0) {
            pausedReasonMaskCached = 0
            pausedBySystemVpnCached = false
        }

        val bgAt = lastBackgroundAtMs
        lastBackgroundAtMs = 0L
        val now = SystemClock.elapsedRealtime()
        val bgDurationMs = if (bgAt > 0L) (now - bgAt).coerceAtLeast(0L) else 0L
        val netChangedInBg = networkChangedInBackground.getAndSet(false)
        val dozeExited = dozeExitedPendingReset.getAndSet(false)
        val session = activeSession

        if (!runningCached || session.port !in 1..65535) {
            if (!isConnecting && (now - lastStartElapsedMs >= 1500L || !runningCached)) {
                startAsync()
            }
        } else if (netChangedInBg || dozeExited) {
            executor.execute {
                val cur = activeSession
                if (!isRunning() || cur.port !in 1..65535) return@execute
                val dnsList = getActiveSystemDnsList()
                if (dnsList.isNotEmpty() && dnsList != lastStartedDnsIp) {
                    Exterabox.setSystemDns(dnsList)
                    lastStartedDnsIp = dnsList
                }
                Exterabox.flushDns()
                Exterabox.resetConnections()
                applyTelegramProxy(true, cur.port, cur.user, cur.pass)
                postHandoverHealthCheckPending.set(true)
                startSelectedPingTicker()
                pingSelectedNodeSilent(force = true, resetOnFailure = true)
            }
        } else {
            applyTelegramProxy(true, session.port, session.user, session.pass)
            startSelectedPingTicker()
            if (bgDurationMs >= LONG_BACKGROUND_PING_THRESHOLD_MS) {
                pingSelectedNodeSilent(force = true, resetOnFailure = true)
            } else if (now - lastSelectedPingElapsedMs >= ACTIVE_PING_INTERVAL_MS || selectedNodeLatencyCached <= 0) {
                pingSelectedNodeSilent(force = false)
            }
        }
    }

    fun onNetworkChanged(isOnline: Boolean) {
        ensureLifecycleRegistered()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && defaultNetworkCallback != null) {
            // Единый debounce 450 мс: не теряем последнее состояние и избегаем дублирующих вызовов из ApplicationLoader.
            scheduleNetworkEvaluate()
            return
        }
        if (!isOnline) {
            scheduleNetworkEvaluate(delayMs = 0L)
            return
        }
        scheduleNetworkEvaluate()
    }

    fun setEnabled(enabled: Boolean) {
        ensureLoaded()
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.enabled = enabled
            enabledCached = enabled
            stateRevision++
        }
        saveState()
        if (enabled) {
            val pauseMask = getPauseReasonMask()
            if (pauseMask != 0) {
                pausedReasonMaskCached = pauseMask
                pausedBySystemVpnCached = true
                stopAsync()
            } else {
                pausedReasonMaskCached = 0
                pausedBySystemVpnCached = false
                startAsync()
            }
        } else {
            pausedReasonMaskCached = 0
            pausedBySystemVpnCached = false
            stopAsync()
        }
    }

    fun setRoutePlugins(route: Boolean) {
        ensureLoaded()
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.routePlugins = route
            routePluginsCached = route
            stateRevision++
        }
        updatePluginProxyPortCache()
        saveStateAsync()
        notifyPythonProxyChanged()
        notifyStateChanged()
    }

    fun setAutoFailover(enabled: Boolean) {
        ensureLoaded()
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.autoFailover = enabled
            autoFailoverCached = enabled
            stateRevision++
        }
        saveStateAsync()
        notifyStateChanged()
    }

    fun setDisableOnSystemVpn(enabled: Boolean) {
        ensureLoaded()
        val nextMask = synchronized(stateLock) {
            val current = state.disableConditionMask and ProxyDisableCondition.MASK_ALL
            if (enabled) current or ProxyDisableCondition.FLAG_VPN else current and ProxyDisableCondition.FLAG_VPN.inv()
        }
        setDisableConditionMask(nextMask)
    }

    fun setDisableConditionMask(mask: Int) {
        ensureLoaded()
        val clean = mask and ProxyDisableCondition.MASK_ALL
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.disableConditionMask = clean
            state.disableOnSystemVpn = (clean and ProxyDisableCondition.FLAG_VPN) != 0
            disableConditionMaskCached = clean
            disableOnSystemVpnCached = state.disableOnSystemVpn
            stateRevision++
        }
        saveStateAsync()
        checkSystemVpnAndSync()
        notifyStateChanged()
    }

    fun setProxyCalls(enabled: Boolean) {
        ensureLoaded()
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.proxyCalls = enabled
            proxyCallsCached = enabled
            stateRevision++
        }
        saveStateAsync()
        notifyStateChanged()
    }

    fun setAutoUpdateSubsIntervalHours(hours: Int) {
        ensureLoaded()
        val clamped = hours.coerceIn(0, 168)
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.autoUpdateSubsIntervalHours = clamped
            autoUpdateSubsIntervalHoursCached = clamped
            stateRevision++
        }
        saveStateAsync()
        rescheduleSubAutoUpdateTicker()
        notifyStateChanged()
        if (clamped > 0) {
            checkAutoUpdateSubscriptions(isStartup = false)
        }
    }

    fun setAutoUpdateSubsOnStartup(enabled: Boolean) {
        ensureLoaded()
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.autoUpdateSubsOnStartup = enabled
            autoUpdateSubsOnStartupCached = enabled
            stateRevision++
        }
        saveStateAsync()
        notifyStateChanged()
    }

    private fun rescheduleSubAutoUpdateTicker() {
        AndroidUtilities.runOnUIThread {
            AndroidUtilities.cancelRunOnUIThread(subAutoUpdateTicker)
            val hours = autoUpdateSubsIntervalHoursCached
            if (hours > 0) {
                val intervalMs = minOf(hours * 3_600_000L, 15 * 60_000L)
                AndroidUtilities.runOnUIThread(subAutoUpdateTicker, intervalMs)
            }
        }
    }

    fun checkAutoUpdateSubscriptions(isStartup: Boolean = false) {
        ioExecutor.execute {
            try {
                ensureLoaded()
                val elapsed = SystemClock.elapsedRealtime()
                if (!isStartup && elapsed - lastSubAutoUpdateAttemptMs < 30_000L) {
                    return@execute
                }
                val intervalHours = autoUpdateSubsIntervalHoursCached
                val onStartup = autoUpdateSubsOnStartupCached
                if (isStartup && !onStartup && intervalHours <= 0) {
                    return@execute
                }
                if (!isStartup && intervalHours <= 0) {
                    return@execute
                }
                val subs = synchronized(stateLock) { state.subscriptions.map { it.copy() } }
                if (subs.isEmpty()) return@execute

                val nowWall = System.currentTimeMillis()
                val intervalMs = intervalHours * 3_600_000L
                val dueSubs = subs.filter { sub ->
                    val age = nowWall - sub.lastUpdatedMs
                    val dueStartup = isStartup && onStartup && age >= 60_000L
                    val dueInterval = intervalHours > 0 && age >= intervalMs
                    dueStartup || dueInterval
                }
                if (dueSubs.isEmpty()) return@execute
                if (!subAutoUpdateInProgress.compareAndSet(false, true)) return@execute

                lastSubAutoUpdateAttemptMs = elapsed
                val remaining = AtomicInteger(dueSubs.size)
                val doneOne: () -> Unit = {
                    if (remaining.decrementAndGet() == 0) {
                        lastSubAutoUpdateAttemptMs = SystemClock.elapsedRealtime()
                        subAutoUpdateInProgress.set(false)
                    }
                }
                for (sub in dueSubs) {
                    try {
                        refreshSubscription(sub.id) { _, _ -> doneOne() }
                    } catch (_: Throwable) {
                        doneOne()
                    }
                }
            } catch (t: Throwable) {
                subAutoUpdateInProgress.set(false)
                FileLog.e("ExteraBox: auto update subs error", t)
            }
        }
    }

    data class DcPingEntry(
        val dcId: Int,
        val host: String,
        val directMs: Int,
        val proxyMs: Int
    )

    data class DcDiagnosticsResult(
        val entries: List<DcPingEntry>,
        val exitIp: String?,
        val exitCountry: String?,
        val exitCountryCode: String?,
        val proxyRunning: Boolean
    )

    fun runDcDiagnosticsAsync(callback: (DcDiagnosticsResult) -> Unit) {
        subExecutor.execute {
            val dcs = listOf(
                1 to "149.154.175.53",
                2 to "149.154.167.51",
                3 to "149.154.175.100",
                4 to "149.154.167.91",
                5 to "91.108.56.130"
            )
            val proxyActive = isRunning() && activeSession.port in 1..65535
            val session = activeSession
            val results = arrayOfNulls<DcPingEntry>(dcs.size)
            val latch = java.util.concurrent.CountDownLatch(dcs.size)
            dcs.forEachIndexed { idx, (dcId, ip) ->
                pingExecutor.execute {
                    try {
                        val direct = measureDirectTcpMs(ip, 443, 2500)
                        val viaProxy = if (proxyActive) {
                            measureSocks5TcpMs(session.port, session.user, session.pass, ip, 443, 3500)
                        } else {
                            -1
                        }
                        results[idx] = DcPingEntry(dcId, ip, direct, viaProxy)
                    } catch (_: Throwable) {
                        results[idx] = DcPingEntry(dcId, ip, -2, if (proxyActive) -2 else -1)
                    } finally {
                        latch.countDown()
                    }
                }
            }
            var exitIp: String? = null
            var exitCountry: String? = null
            var exitCode: String? = null
            try {
                val clientBuilder = ExteraHttpClient.client.newBuilder()
                    .connectTimeout(4, TimeUnit.SECONDS)
                    .readTimeout(4, TimeUnit.SECONDS)
                    .callTimeout(6, TimeUnit.SECONDS)
                    .followRedirects(false)
                    .followSslRedirects(false)
                if (proxyActive) {
                    // Local mixed inbound also speaks HTTP; use a per-client authenticator instead of the
                    // JVM-wide java.net.Authenticator default.
                    clientBuilder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", session.port)))
                    if (session.user.isNotEmpty() && session.pass.isNotEmpty()) {
                        clientBuilder.proxyAuthenticator { _, response ->
                            if (response.request.header("Proxy-Authorization") == null) {
                                response.request.newBuilder()
                                    .header("Proxy-Authorization", Credentials.basic(session.user, session.pass))
                                    .build()
                            } else {
                                null
                            }
                        }
                    } else {
                        clientBuilder.proxyAuthenticator(okhttp3.Authenticator.NONE)
                    }
                } else {
                    clientBuilder.proxy(Proxy.NO_PROXY)
                    clientBuilder.proxyAuthenticator(okhttp3.Authenticator.NONE)
                }
                val req = Request.Builder()
                    .url("https://ipwho.is/")
                    .header("User-Agent", "exteraLight/" + org.telegram.messenger.BuildConfig.BUILD_VERSION_STRING)
                    .build()
                clientBuilder.build().newCall(req).execute().use { resp ->
                    val body = resp.body?.let { readBoundedBody(it, 8192) }
                    if (resp.isSuccessful && !body.isNullOrBlank()) {
                        val obj = JsonParser.parseString(body).asJsonObject
                        if (obj.has("ip") && !obj.get("ip").isJsonNull) exitIp = obj.get("ip").asString
                        if (obj.has("country") && !obj.get("country").isJsonNull) exitCountry = obj.get("country").asString
                        if (obj.has("country_code") && !obj.get("country_code").isJsonNull) exitCode = obj.get("country_code").asString
                    }
                }
            } catch (_: Throwable) {
            }
            runCatching { latch.await(8, TimeUnit.SECONDS) }
            val entries = dcs.mapIndexed { idx, (dcId, ip) ->
                results[idx] ?: DcPingEntry(dcId, ip, -2, if (proxyActive) -2 else -1)
            }
            val res = DcDiagnosticsResult(entries, exitIp, exitCountry, exitCode, proxyActive)
            AndroidUtilities.runOnUIThread { callback(res) }
        }
    }

    private fun measureDirectTcpMs(host: String, port: Int, timeoutMs: Int): Int {
        return try {
            val start = SystemClock.elapsedRealtime()
            java.net.Socket().use { s ->
                s.connect(InetSocketAddress(host, port), timeoutMs)
            }
            (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
        } catch (_: Throwable) {
            -2
        }
    }

    private fun measureSocks5TcpMs(
        proxyPort: Int,
        user: String,
        pass: String,
        targetHost: String,
        targetPort: Int,
        timeoutMs: Int
    ): Int {
        return try {
            val start = SystemClock.elapsedRealtime()
            java.net.Socket().use { s ->
                s.soTimeout = timeoutMs
                s.connect(InetSocketAddress("127.0.0.1", proxyPort), timeoutMs)
                val out = s.getOutputStream()
                val inp = s.getInputStream()
                val useAuth = user.isNotEmpty() || pass.isNotEmpty()
                if (useAuth) {
                    out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
                } else {
                    out.write(byteArrayOf(0x05, 0x01, 0x00))
                }
                out.flush()
                val ver = inp.read()
                val method = inp.read()
                if (ver != 0x05) return -2
                if (method == 0x02) {
                    val uBytes = user.toByteArray(Charsets.UTF_8)
                    val pBytes = pass.toByteArray(Charsets.UTF_8)
                    val authBuf = ByteArray(3 + uBytes.size + pBytes.size)
                    authBuf[0] = 0x01
                    authBuf[1] = uBytes.size.toByte()
                    System.arraycopy(uBytes, 0, authBuf, 2, uBytes.size)
                    authBuf[2 + uBytes.size] = pBytes.size.toByte()
                    System.arraycopy(pBytes, 0, authBuf, 3 + uBytes.size, pBytes.size)
                    out.write(authBuf)
                    out.flush()
                    val aVer = inp.read()
                    val aStatus = inp.read()
                    if (aVer != 0x01 || aStatus != 0x00) return -2
                } else if (method != 0x00) {
                    return -2
                }
                val ipBytes = InetAddress.getByName(targetHost).address
                val reqBuf = ByteArray(6 + ipBytes.size)
                reqBuf[0] = 0x05
                reqBuf[1] = 0x01
                reqBuf[2] = 0x00
                reqBuf[3] = if (ipBytes.size == 4) 0x01 else 0x04
                System.arraycopy(ipBytes, 0, reqBuf, 4, ipBytes.size)
                reqBuf[4 + ipBytes.size] = ((targetPort shr 8) and 0xFF).toByte()
                reqBuf[5 + ipBytes.size] = (targetPort and 0xFF).toByte()
                out.write(reqBuf)
                out.flush()
                val rVer = inp.read()
                val rRep = inp.read()
                if (rVer != 0x05 || rRep != 0x00) return -2
            }
            (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
        } catch (_: Throwable) {
            -2
        }
    }

    fun exportStateJsonForBackup(): String {
        ensureLoaded()
        return synchronized(stateLock) { gson.toJson(state) }
    }

    fun importStateJsonFromBackup(json: String): Boolean {
        ensureLoaded()
        return try {
            val parsed = gson.fromJson(json, ExteraBoxState::class.java) ?: return false
            applyRawJsonMigrations(json, parsed)
            val clean = sanitizeImportedState(parsed)
            synchronized(stateLock) {
                retryRecoverIfLoadFailedLocked()
                state = clean
                updateFlagCachesLocked()
                stateRevision++
            }
            pausedReasonMaskCached = 0
            pausedBySystemVpnCached = false
            // Imported servers must never start routing traffic without an explicit user action.
            stopAsync()
            saveStateSync()
            notifyStateChanged()
            true
        } catch (t: Throwable) {
            FileLog.e("ExteraBox: importStateJsonFromBackup failed", t)
            false
        }
    }

    /** Gson bypasses Kotlin null-safety and every validation, so rebuild the state from checked values. */
    private fun sanitizeImportedState(src: ExteraBoxState): ExteraBoxState {
        val subs = mutableListOf<SubscriptionItem>()
        val subIds = HashSet<String>()
        val rawSubs: List<SubscriptionItem?>? = src.subscriptions
        for (s in rawSubs.orEmpty().take(200)) {
            if (s == null) continue
            val id: String? = s.id
            val url: String? = s.url
            if (id.isNullOrBlank() || url.isNullOrBlank()) continue
            val okUrl = try { validateSubscriptionUrl(url) } catch (_: Throwable) { continue }
            if (isLegacyFreeNl3Url(okUrl)) continue
            val name: String? = s.name
            val cp: String? = s.clientPreset
            val cua: String? = s.customUserAgent
            val ch: String? = s.customHwid
            subs.add(
                SubscriptionItem(
                    id = id,
                    name = (name ?: "").trim().take(MAX_LABEL_CHARS).ifBlank { "Подписка" },
                    url = okUrl,
                    lastUpdatedMs = 0L,
                    nodeCount = s.nodeCount.coerceAtLeast(0),
                    lastError = null,
                    hwidEnabled = s.hwidEnabled,
                    clientPreset = cp ?: "",
                    customUserAgent = (cua ?: "").take(256),
                    customHwid = (ch ?: "").take(128)
                )
            )
            subIds.add(id)
        }
        val nodes = mutableListOf<ServerNode>()
        val seenNodeIds = HashSet<String>()
        val rawNodes: List<ServerNode?>? = src.nodes
        for (n in rawNodes.orEmpty().take(MAX_SUBSCRIPTION_NODES)) {
            if (n == null) continue
            val id: String? = n.id
            val rawJson: String? = n.rawJson
            if (id.isNullOrBlank() || rawJson.isNullOrBlank()) continue
            if (rawJson.length > MAX_MANUAL_IMPORT_CHARS) continue
            val extraJson: String? = n.extraNodesJson
            if (extraJson != null && extraJson.length > MAX_MANUAL_IMPORT_CHARS) continue
            val subId: String? = n.subscriptionId
            if (subId != null && subId !in subIds) continue
            if (!seenNodeIds.add(id)) continue
            val isRaw = n.isRawConfig
            val cleanRaw = if (isRaw) {
                try { sanitizeRawJsonKotlin(rawJson) } catch (_: Throwable) { continue }
            } else {
                rawJson
            }
            val name: String? = n.name
            val tag: String? = n.tag
            val proto: String? = n.protocol
            val server: String? = n.server
            val kind: String? = n.kind
            nodes.add(
                ServerNode(
                    id = id,
                    name = (name ?: "").trim().take(MAX_LABEL_CHARS).ifBlank { "Сервер" },
                    tag = tag ?: "",
                    protocol = proto ?: "",
                    server = server ?: "",
                    port = n.port,
                    kind = if (isRaw) "raw" else (if (kind == "endpoint") "endpoint" else "outbound"),
                    rawJson = cleanRaw,
                    extraNodesJson = extraJson,
                    subscriptionId = subId,
                    isRawConfig = isRaw,
                    countryCode = n.countryCode,
                    resolvedIp = null
                )
            )
        }
        val sel: String? = src.selectedNodeId
        val preset: String? = src.defaultClientPreset
        val hwid: String? = src.deviceHwid
        val customUa: String? = src.defaultCustomUserAgent
        val cleanMask = src.disableConditionMask and ProxyDisableCondition.MASK_ALL
        val cleanRelays = sanitizeTgwsRelays(src.tgwsCustomRelays)
        val cleanRoute = normalizeTgwsRoute(src.tgwsRoute)
        val cleanDisableBuiltin = src.tgwsDisableBuiltinRelays
        val cleanAllowDirect = if (cleanDisableBuiltin && cleanRelays.isEmpty() && !src.tgwsAllowDirectFallback) {
            true
        } else {
            src.tgwsAllowDirectFallback
        }
        val cleanSeed = if (src.tgwsRotationSeed > 0L) src.tgwsRotationSeed else computeInstallSeed()
        val result = ExteraBoxState(
            enabled = false,
            routePlugins = src.routePlugins,
            selectedNodeId = sel?.takeIf { id -> nodes.any { it.id == id } } ?: nodes.firstOrNull()?.id,
            nodes = nodes,
            subscriptions = subs,
            deviceHwid = hwid?.trim()?.take(128)?.ifBlank { null } ?: generateDefaultHwid(),
            defaultClientPreset = ClientSpoofPreset.fromId(preset).id,
            defaultCustomUserAgent = (customUa ?: "").take(256),
            defaultHwidEnabled = src.defaultHwidEnabled,
            autoFailover = src.autoFailover,
            disableOnSystemVpn = (cleanMask and ProxyDisableCondition.FLAG_VPN) != 0,
            disableConditionMask = cleanMask,
            tgwsCustomRelays = cleanRelays,
            tgwsRoute = cleanRoute,
            tgwsDisableBuiltinRelays = cleanDisableBuiltin,
            tgwsAllowDirectFallback = cleanAllowDirect,
            tgwsRotationSeed = cleanSeed,
            proxyCalls = src.proxyCalls,
            autoUpdateSubsIntervalHours = src.autoUpdateSubsIntervalHours.coerceIn(0, 168),
            autoUpdateSubsOnStartup = src.autoUpdateSubsOnStartup
        )
        stripLegacyFreeNl3Locked(result)
        ensureBuiltinTgwsLocked(result)
        return result
    }

    fun selectAndStart(nodeId: String) {
        ensureLoaded()
        synchronized(stateLock) {
            if (state.nodes.none { it.id == nodeId }) return
            retryRecoverIfLoadFailedLocked()
            state.selectedNodeId = nodeId
            state.enabled = true
            updateFlagCachesLocked()
            stateRevision++
        }
        consecutiveSelectedFailures.set(0)
        consecutiveHighLatency.set(0)
        postHandoverHealthCheckPending.set(false)
        saveState()
        startAsync()
    }

    private fun generateRandomHex(bytesCount: Int): String {
        val bytes = ByteArray(bytesCount)
        secureRandom.nextBytes(bytes)
        val hex = CharArray(bytesCount * 2)
        val chars = "0123456789abcdef"
        for (i in 0 until bytesCount) {
            val v = bytes[i].toInt() and 0xFF
            hex[i * 2] = chars[v ushr 4]
            hex[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(hex)
    }

    private fun sanitizeRawJsonKotlin(rawJson: String): String {
        val el = try {
            JsonParser.parseString(rawJson)
        } catch (t: Throwable) {
            throw IllegalArgumentException("Некорректный JSON конфигурации", t)
        }
        if (!el.isJsonObject) {
            throw IllegalArgumentException("JSON-конфиг должен быть объектом { ... }")
        }
        val src = el.asJsonObject
        val dst = JsonObject()
        for (k in ALLOWED_RAW_TOP_KEYS) {
            src.get(k)?.let { dst.add(k, it) }
        }
        return dst.toString()
    }

    fun startAsync(onResult: ((Boolean, String?) -> Unit)? = null) {
        ensureLifecycleRegistered()
        ensureLoaded()
        val node = getSelectedNode()
        if (node == null) {
            synchronized(stateLock) {
                state.enabled = false
                updateFlagCachesLocked()
                stateRevision++
            }
            saveState()
            lastError = "Нет добавленных серверов"
            notifyStateChanged()
            AndroidUtilities.runOnUIThread { onResult?.invoke(false, lastError) }
            return
        }

        val gen = opGeneration.incrementAndGet()
        isConnecting = true
        lastError = null
        notifyStateChanged()

        executor.execute {
            if (opGeneration.get() != gen) {
                AndroidUtilities.runOnUIThread { onResult?.invoke(false, null) }
                return@execute
            }
            try {
                val dnsList = getActiveSystemDnsList()
                val configDnsArg = firstDnsOrFallback(dnsList)
                val proxyUser = generateRandomHex(8)
                val proxyPass = generateRandomHex(16)
                val cleanedRaw = if (node.isRawConfig) sanitizeRawJsonKotlin(node.rawJson) else null

                var boundPort = 0
                var lastStartErr: Throwable? = null
                for (attempt in 0..2) {
                    if (opGeneration.get() != gen) {
                        AndroidUtilities.runOnUIThread { onResult?.invoke(false, null) }
                        return@execute
                    }
                    val candidatePort = pickFreePort()
                    val configJson = if (cleanedRaw != null) {
                        Exterabox.adaptRawConfigWithAuth(cleanedRaw, candidatePort, configDnsArg, proxyUser, proxyPass)
                    } else {
                        Exterabox.buildSingleNodeConfigWithAuth(
                            node.rawJson,
                            node.kind,
                            node.extraNodesJson ?: "",
                            candidatePort,
                            configDnsArg,
                            proxyUser,
                            proxyPass
                        )
                    }
                    try {
                        Exterabox.start(configJson)
                        boundPort = candidatePort
                        lastStartErr = null
                        break
                    } catch (startErr: Throwable) {
                        lastStartErr = startErr
                        if (attempt == 2 || startErr.message?.startsWith("bind ") != true) throw startErr
                    }
                }
                if (boundPort <= 0) {
                    throw (lastStartErr ?: IllegalStateException("Failed to start proxy"))
                }
                if (dnsList.isNotEmpty()) {
                    Exterabox.setSystemDns(dnsList)
                }

                if (opGeneration.get() != gen) {
                    runCatching { Exterabox.stop() }
                    AndroidUtilities.runOnUIThread { onResult?.invoke(false, null) }
                    return@execute
                }

                val cancelled = synchronized(stateLock) {
                    if (opGeneration.get() != gen) {
                        true
                    } else {
                        activeSession = ProxySession(boundPort, proxyUser, proxyPass)
                        runningNode = node.copy()
                        runningCached = true
                        isConnecting = false
                        lastError = null
                        lastStartedDnsIp = dnsList.ifEmpty { null }
                        lastNetworkSignature = readActiveNetworkSignature()
                        lastStartElapsedMs = SystemClock.elapsedRealtime()
                        updatePluginProxyPortCache()
                        false
                    }
                }
                consecutiveSelectedFailures.set(0)
                consecutiveHighLatency.set(0)
                if (cancelled) {
                    runCatching { Exterabox.stop() }
                    AndroidUtilities.runOnUIThread { onResult?.invoke(false, null) }
                    return@execute
                }

                applyTelegramProxy(true, boundPort, proxyUser, proxyPass)
                startTrafficMonitor()
                notifyPythonProxyChanged()
                notifyStateChanged()
                if (!isBuiltinTgwsNode(node)) {
                    resolveNodeLocationAsync(node.id, node.server)
                }
                pingSelectedNodeSilent(force = true)
                startSelectedPingTicker()
                AndroidUtilities.runOnUIThread { onResult?.invoke(true, null) }
            } catch (e: Throwable) {
                FileLog.e("ExteraBox: start failed", e)
                if (opGeneration.get() == gen) {
                    val previous = runningNode
                    val restored = synchronized(stateLock) {
                        if (previous != null && isRunning() && state.nodes.any { it.sameProfile(previous) }) {
                            state.selectedNodeId = previous.id
                            state.enabled = true
                            lastError = e.message ?: e.toString()
                            isConnecting = false
                            updateFlagCachesLocked()
                            stateRevision++
                            true
                        } else false
                    }
                    if (restored) {
                        saveState()
                        notifyStateChanged()
                        AndroidUtilities.runOnUIThread { onResult?.invoke(false, e.message ?: e.toString()) }
                        return@execute
                    }
                    runningNode = null
                    runCatching { Exterabox.stop() }
                    synchronized(stateLock) {
                        activeSession = ProxySession()
                        runningCached = false
                        isConnecting = false
                        lastError = e.message ?: e.toString()
                        state.enabled = false
                        updateFlagCachesLocked()
                        updatePluginProxyPortCache()
                        stateRevision++
                    }
                    saveState()
                    applyTelegramProxy(false, 0, "", "")
                    notifyPythonProxyChanged()
                    notifyStateChanged()
                }
                AndroidUtilities.runOnUIThread { onResult?.invoke(false, e.message ?: e.toString()) }
            }
        }
    }

    fun stopAsync(onDone: (() -> Unit)? = null) {
        stopSelectedPingTicker()
        val gen = opGeneration.incrementAndGet()
        val wasRunning = runningCached
        synchronized(stateLock) {
            isConnecting = false
            runningCached = false
            updatePluginProxyPortCache()
        }
        notifyStateChanged()
        executor.execute {
            stopTrafficMonitor(accountFinalDelta = wasRunning)
            if (opGeneration.get() != gen) {
                AndroidUtilities.runOnUIThread { onDone?.invoke() }
                return@execute
            }
            runCatching { Exterabox.stop() }.onFailure { FileLog.e("ExteraBox: stop error", it) }
            val stillCurrent = synchronized(stateLock) {
                if (opGeneration.get() != gen) {
                    false
                } else {
                    activeSession = ProxySession()
                    runningNode = null
                    runningCached = false
                    updatePluginProxyPortCache()
                    true
                }
            }
            if (!stillCurrent) {
                AndroidUtilities.runOnUIThread { onDone?.invoke() }
                return@execute
            }
            applyTelegramProxy(false, 0, "", "")
            notifyPythonProxyChanged()
            notifyStateChanged()
            AndroidUtilities.runOnUIThread { onDone?.invoke() }
        }
    }

    private fun readCurrentUserProxySnapshot(): ProxySnapshot {
        val prefs = MessagesController.getGlobalMainSettings()
        val enabled = prefs.getBoolean("proxy_enabled", false)
        val settings = ProxyController.getInstance().currentProxy?.settings?.takeIf { it.isValid }
            ?: ProxySettings.fromSharedPreferences(prefs)
        return ProxySnapshot(
            type = settings.type.name,
            address = settings.address,
            port = settings.port,
            user = settings.user,
            password = settings.password,
            secret = settings.secret,
            enabled = enabled
        )
    }

    private fun ensureProxySnapshotLoadedLocked() {
        if (savedProxySnapshotLoaded) return
        savedProxySnapshotLoaded = true
        try {
            val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_PROXY_SNAPSHOT, null)
            if (raw.isNullOrBlank()) return
            when (val res = ExteraCryptoHelper.decryptStrict(raw)) {
                is ExteraCryptoHelper.DecryptResult.Ok -> {
                    val parsed = gson.fromJson(res.value, ProxySnapshot::class.java)
                    if (parsed != null) {
                        savedProxySnapshot = parsed
                        monarchProxyActive = true
                    }
                }
                else -> {
                    prefs.edit().remove(KEY_PROXY_SNAPSHOT).apply()
                }
            }
        } catch (_: Throwable) {
            savedProxySnapshot = null
        }
    }

    private fun persistProxySnapshotLocked(snapshot: ProxySnapshot?) {
        savedProxySnapshot = snapshot
        try {
            val prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (snapshot == null) {
                prefs.edit().remove(KEY_PROXY_SNAPSHOT).apply()
            } else {
                val enc = ExteraCryptoHelper.encryptStrict(gson.toJson(snapshot))
                if (enc != null) {
                    prefs.edit().putString(KEY_PROXY_SNAPSHOT, enc).apply()
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun applyTelegramProxy(
        enableBuiltIn: Boolean,
        port: Int,
        proxyUser: String = activeSession.user,
        proxyPass: String = activeSession.pass
    ) {
        AndroidUtilities.runOnUIThread {
            try {
                if (enableBuiltIn && port > 0) {
                    val currentSnap = readCurrentUserProxySnapshot()
                    val isOurLocalMonarch = currentSnap.enabled &&
                        currentSnap.address == "127.0.0.1" &&
                        currentSnap.port == port &&
                        currentSnap.user == proxyUser
                    if (!isOurLocalMonarch) {
                        synchronized(proxySnapshotLock) {
                            ensureProxySnapshotLoadedLocked()
                            val existing = savedProxySnapshot
                            if (!monarchProxyActive || existing == null || !currentSnap.matches(existing)) {
                                persistProxySnapshotLocked(currentSnap)
                            }
                            monarchProxyActive = true
                        }
                    }
                    val settings = ProxySettings.builder()
                        .setType(ProxySettings.Type.SOCKS5)
                        .setAddress("127.0.0.1")
                        .setPort(port)
                        .setUser(proxyUser)
                        .setPassword(proxyPass)
                        .build()
                    ConnectionsManager.setProxySettings(true, settings)
                    for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                        if (AccountInstance.getInstance(a).userConfig.isClientActivated) {
                            ConnectionsManager.getInstance(a).checkConnection()
                        }
                    }
                } else {
                    val currentSnap = readCurrentUserProxySnapshot()
                    val snapshotToRestore: ProxySnapshot?
                    synchronized(proxySnapshotLock) {
                        ensureProxySnapshotLoadedLocked()
                        snapshotToRestore = savedProxySnapshot
                        persistProxySnapshotLocked(null)
                        monarchProxyActive = false
                    }
                    if (snapshotToRestore != null && currentSnap.matches(snapshotToRestore)) {
                        val restored = if (snapshotToRestore.enabled) snapshotToRestore.toProxySettings() else null
                        if (restored != null) {
                            ConnectionsManager.setProxySettings(true, restored)
                        } else {
                            ConnectionsManager.setProxySettings(false, null)
                        }
                    } else {
                        // Пользователь вручную изменил настройки прокси или снимок отсутствует — не затираем его выбор.
                        val currentSettings = if (currentSnap.enabled) currentSnap.toProxySettings() else null
                        if (currentSettings != null) {
                            ConnectionsManager.setProxySettings(true, currentSettings)
                        } else {
                            ConnectionsManager.setProxySettings(false, null)
                        }
                    }
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged)
            } catch (e: Throwable) {
                FileLog.e("ExteraBox: applyTelegramProxy failed", e)
            }
        }
    }

    private fun pickFreePort(): Int {
        return ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
    }

    private fun extractTransportMask(caps: NetworkCapabilities): Int {
        var mask = 0
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) mask = mask or TRANSPORT_BIT_WIFI
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) mask = mask or TRANSPORT_BIT_CELLULAR
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) mask = mask or TRANSPORT_BIT_ETHERNET
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) mask = mask or TRANSPORT_BIT_VPN
        if (mask == 0) mask = TRANSPORT_BIT_OTHER
        return mask
    }

    private fun extractValidDnsServers(linkProps: LinkProperties?): List<String> {
        val servers = linkProps?.dnsServers ?: return emptyList()
        val v4 = LinkedHashSet<String>()
        val v6 = LinkedHashSet<String>()
        for (addr in servers) {
            if (addr.isLoopbackAddress || addr.isAnyLocalAddress || addr.isLinkLocalAddress || addr.isMulticastAddress) {
                continue
            }
            val host = addr.hostAddress?.substringBefore('%')?.trim().orEmpty()
            if (host.isEmpty()) continue
            if (addr is Inet4Address) {
                v4.add(host)
            } else {
                v6.add(host)
            }
        }
        val out = ArrayList<String>(v4.size + v6.size)
        out.addAll(v4)
        out.addAll(v6)
        return out
    }

    private fun readActiveNetworkSignature(): NetworkSignature? {
        return try {
            val cm = ApplicationLoader.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null
            val active = cm.activeNetwork ?: return null
            val caps = cm.getNetworkCapabilities(active)
            val linkProps = cm.getLinkProperties(active)
            val transportMask = if (caps != null) extractTransportMask(caps) else TRANSPORT_BIT_OTHER
            val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            val dnsServers = extractValidDnsServers(linkProps)
            var hasV4 = false
            var hasV6 = false
            linkProps?.linkAddresses?.forEach { la ->
                val addr = la.address
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    hasV4 = true
                } else if (addr is Inet6Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                    hasV6 = true
                }
            }
            NetworkSignature(
                networkHandle = active.networkHandle,
                transportMask = transportMask,
                dnsServers = dnsServers,
                hasV4 = hasV4,
                hasV6 = hasV6,
                validated = validated
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun getActiveSystemDnsList(): String {
        return try {
            val cm = ApplicationLoader.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return ""
            val network = cm.activeNetwork ?: return ""
            val linkProps = cm.getLinkProperties(network) ?: return ""
            extractValidDnsServers(linkProps).joinToString(",")
        } catch (_: Throwable) {
            ""
        }
    }

    private fun firstDnsOrFallback(dnsCsv: String): String {
        return dnsCsv.substringBefore(',').trim().ifEmpty { "1.1.1.1" }
    }

    // --- Import & Subscriptions ---

    private data class GoParsedNode(
        val name: String = "",
        val tag: String = "",
        val protocol: String = "",
        val server: String = "",
        val port: Int = 0,
        val kind: String = "outbound",
        val rawJson: String = "",
        val extraNodes: List<String>? = null
    )

    fun importKeysOrConfig(rawInput: String, customName: String? = null, callback: (Int, String?) -> Unit) {
        ensureLoaded()
        val trimmedInput = rawInput.trim()
        if (trimmedInput.isEmpty()) {
            AndroidUtilities.runOnUIThread { callback(0, "Пустая конфигурация") }
            return
        }
        if (trimmedInput.length > MAX_MANUAL_IMPORT_CHARS) {
            AndroidUtilities.runOnUIThread { callback(0, "Конфигурация слишком большая (> 2 МБ)") }
            return
        }
        executor.execute {
            try {
                val parsedJson = Exterabox.parseInput(trimmedInput)
                val listType = object : TypeToken<List<GoParsedNode>>() {}.type
                val parsed: List<GoParsedNode> = gson.fromJson<List<GoParsedNode>?>(parsedJson, listType) ?: emptyList()
                if (parsed.isEmpty()) {
                    AndroidUtilities.runOnUIThread { callback(0, "Серверы не найдены") }
                    return@execute
                }
                val safeCustom = customName?.trim()?.take(MAX_LABEL_CHARS)
                val newNodes = parsed.take(MAX_SUBSCRIPTION_NODES).mapIndexed { idx, gn ->
                    val displayName = if (!safeCustom.isNullOrBlank()) {
                        if (parsed.size == 1) safeCustom else "$safeCustom #${idx + 1}"
                    } else {
                        gn.name.ifBlank { gn.tag.ifBlank { gn.protocol.uppercase() } }.take(MAX_LABEL_CHARS)
                    }
                    ServerNode(
                        name = displayName,
                        tag = gn.tag,
                        protocol = gn.protocol,
                        server = gn.server,
                        port = gn.port,
                        kind = gn.kind,
                        rawJson = gn.rawJson,
                        extraNodesJson = if (!gn.extraNodes.isNullOrEmpty()) gson.toJson(gn.extraNodes.map { JsonParser.parseString(it) }) else null,
                        subscriptionId = null,
                        isRawConfig = false
                    )
                }
                synchronized(stateLock) {
                    retryRecoverIfLoadFailedLocked()
                    state.nodes.addAll(newNodes)
                    if (state.selectedNodeId == null) {
                        state.selectedNodeId = newNodes.first().id
                    }
                    updateFlagCachesLocked()
                    stateRevision++
                }
                saveState()
                notifyStateChanged()
                AndroidUtilities.runOnUIThread { callback(newNodes.size, null) }
            } catch (e: Throwable) {
                FileLog.e("ExteraBox: importKeysOrConfig failed", e)
                val errMsg = formatParseError(e, "Ошибка разбора конфигурации")
                AndroidUtilities.runOnUIThread { callback(0, errMsg) }
            }
        }
    }

    fun importRawJsonConfig(name: String, rawJson: String, callback: (Boolean, String?) -> Unit) {
        ensureLoaded()
        val trimmedJson = rawJson.trim()
        if (trimmedJson.isEmpty()) {
            AndroidUtilities.runOnUIThread { callback(false, "Пустой JSON-конфиг") }
            return
        }
        if (trimmedJson.length > MAX_MANUAL_IMPORT_CHARS) {
            AndroidUtilities.runOnUIThread { callback(false, "JSON-конфиг слишком большой (> 2 МБ)") }
            return
        }
        executor.execute {
            try {
                val cleanedJson = sanitizeRawJsonKotlin(trimmedJson)
                Exterabox.adaptRawConfigWithAuth(cleanedJson, 20808, "1.1.1.1", "", "")
                val node = ServerNode(
                    name = name.trim().take(MAX_LABEL_CHARS).ifBlank { "JSON Конфиг" },
                    tag = "custom-json",
                    protocol = "json",
                    server = "custom",
                    port = 0,
                    kind = "raw",
                    rawJson = cleanedJson,
                    isRawConfig = true
                )
                synchronized(stateLock) {
                    retryRecoverIfLoadFailedLocked()
                    state.nodes.add(node)
                    if (state.selectedNodeId == null) {
                        state.selectedNodeId = node.id
                    }
                    updateFlagCachesLocked()
                    stateRevision++
                }
                saveState()
                notifyStateChanged()
                AndroidUtilities.runOnUIThread { callback(true, null) }
            } catch (e: Throwable) {
                FileLog.e("ExteraBox: importRawJsonConfig failed", e)
                AndroidUtilities.runOnUIThread { callback(false, e.message ?: "Некорректный JSON-конфиг") }
            }
        }
    }

    private fun validateSubscriptionUrl(rawUrl: String): String {
        val clean = rawUrl.trim()
        val uri = runCatching { java.net.URI(clean) }.getOrNull()
            ?: throw IllegalArgumentException("Некорректный URL подписки")
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')?.trim('[', ']')
        if ((scheme != "http" && scheme != "https") || host.isNullOrBlank()) {
            throw IllegalArgumentException("Разрешены только http/https ссылки подписок")
        }
        if (isBlockedOrLocalHost(host)) {
            throw IllegalArgumentException("Локальные и приватные адреса подписок запрещены")
        }
        return clean
    }

    private fun sanitizeHeaderValue(raw: String, fallback: String): String {
        val cleaned = buildString(raw.length) {
            for (ch in raw) {
                val code = ch.code
                if (code in 0x20..0x7E) append(ch)
            }
        }.trim()
        return cleaned.ifEmpty { fallback }
    }

    private fun readBoundedBody(body: okhttp3.ResponseBody, maxBytes: Int): String {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var total = 0
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(chunk)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("Подписка слишком большая (> ${maxBytes / (1024 * 1024)} МБ)")
                }
                buffer.write(chunk, 0, read)
            }
        }
        return buffer.toString(Charsets.UTF_8.name())
    }

    fun findSubscriptionByUrl(url: String): SubscriptionItem? {
        ensureLoaded()
        val clean = url.trim().trimEnd('/')
        return synchronized(stateLock) {
            state.subscriptions.firstOrNull {
                it.url.trim().trimEnd('/').equals(clean, ignoreCase = true)
            }?.copy()
        }
    }

    private fun isLegacyFreeNl3Url(url: String?): Boolean {
        if (LEGACY_FREE_SUB_URLS.isEmpty()) return false
        val clean = url?.trim()?.trimEnd('/')?.lowercase() ?: return false
        return clean in LEGACY_FREE_SUB_URLS
    }

    private fun stripLegacyFreeNl3Locked(st: ExteraBoxState): Boolean {
        val legacySubIds = st.subscriptions
            .filter { isLegacyFreeNl3Url(it.url) }
            .map { it.id }
            .toSet()
        if (legacySubIds.isEmpty()) return false
        val selected = st.selectedNodeId?.let { selId -> st.nodes.firstOrNull { it.id == selId } }
        val wasSelectedLegacy = selected?.subscriptionId != null && selected.subscriptionId in legacySubIds
        st.subscriptions.removeAll { it.id in legacySubIds }
        st.nodes.removeAll { it.subscriptionId != null && it.subscriptionId in legacySubIds }
        if (wasSelectedLegacy) {
            st.selectedNodeId = null
        }
        return true
    }

    private fun computeInstallSeed(): Long {
        return try {
            val base = Settings.Secure.getString(
                ApplicationLoader.applicationContext.contentResolver,
                Settings.Secure.ANDROID_ID
            )?.takeIf { it.isNotBlank() } ?: generateDefaultHwid()
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$base:tgws_rotation_seed".toByteArray(Charsets.UTF_8))
            var value = 0L
            for (i in 0 until 8) {
                value = (value shl 8) or (digest[i].toLong() and 0xFFL)
            }
            val positive = value and Long.MAX_VALUE
            if (positive == 0L) 1L else positive
        } catch (_: Throwable) {
            1L
        }
    }

    private fun hasInvalidHttpTokenChars(value: String): Boolean {
        for (ch in value) {
            val code = ch.code
            if (code <= 0x20 || code >= 0x7F) return true
        }
        return false
    }

    private fun validateTgwsRoute(raw: String?): Result<String> {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return Result.success(DEFAULT_TGWS_ROUTE)
        if (trimmed.length > MAX_TGWS_ROUTE_LEN) {
            return Result.failure(IllegalArgumentException("Путь ws_route слишком длинный (макс. $MAX_TGWS_ROUTE_LEN симв.)"))
        }
        if (!trimmed.startsWith('/')) {
            return Result.failure(IllegalArgumentException("Путь ws_route должен начинаться с '/'"))
        }
        if (hasInvalidHttpTokenChars(trimmed)) {
            return Result.failure(IllegalArgumentException("Путь ws_route содержит недопустимые символы или пробелы"))
        }
        return Result.success(trimmed)
    }

    private fun normalizeTgwsRoute(raw: String?): String =
        validateTgwsRoute(raw).getOrDefault(DEFAULT_TGWS_ROUTE)

    private fun validateTgwsHost(rawHost: String): Result<String> {
        val clean = rawHost.trim().trim('[', ']').trimEnd('.').lowercase(Locale.ROOT)
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("Пустой хост ретранслятора"))
        }
        if (hasInvalidHttpTokenChars(clean)) {
            return Result.failure(IllegalArgumentException("Хост '$clean' содержит недопустимые символы"))
        }
        if (clean == "localhost" ||
            clean.endsWith(".localhost") ||
            clean.endsWith(".local") ||
            clean.endsWith(".internal")
        ) {
            return Result.failure(IllegalArgumentException("Локальный адрес '$clean' запрещён"))
        }
        val isIpLiteral = if (clean.contains(':')) {
            parseIpv6Literal(clean) != null
        } else {
            parseIpv4Literal(clean) != null
        }
        if (isIpLiteral) {
            if (isBlockedOrLocalHost(clean)) {
                return Result.failure(IllegalArgumentException("Приватный или зарезервированный IP '$clean' запрещён"))
            }
            return Result.success(clean)
        }
        if (clean.contains(':') || !clean.contains('.')) {
            return Result.failure(IllegalArgumentException("Укажите корректный домен (FQDN) или публичный IP: '$clean'"))
        }
        if (clean.contains("..") || clean.startsWith('-') || clean.endsWith('-')) {
            return Result.failure(IllegalArgumentException("Некорректный домен ретранслятора: '$clean'"))
        }
        if (!clean.all { it.isLetterOrDigit() || it == '.' || it == '-' }) {
            return Result.failure(IllegalArgumentException("Домен '$clean' содержит недопустимые символы"))
        }
        return Result.success(clean)
    }

    private fun validateTgwsRelayEntry(raw: String): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Пустая запись ретранслятора"))
        }
        if (trimmed.length > MAX_TGWS_RELAY_LEN) {
            return Result.failure(IllegalArgumentException("Адрес ретранслятора слишком длинный (макс. $MAX_TGWS_RELAY_LEN симв.)"))
        }
        if (hasInvalidHttpTokenChars(trimmed)) {
            return Result.failure(IllegalArgumentException("Адрес '$trimmed' содержит пробелы или недопустимые символы"))
        }
        if (trimmed.contains("://")) {
            val uri = runCatching { java.net.URI(trimmed) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Некорректный URL: '$trimmed'"))
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            if (scheme != "wss" && scheme != "ws") {
                return Result.failure(IllegalArgumentException("Поддерживаются только схемы ws:// и wss:// ('$trimmed')"))
            }
            if (!uri.rawUserInfo.isNullOrEmpty()) {
                return Result.failure(IllegalArgumentException("URL ретранслятора не должен содержать логин/пароль"))
            }
            if (uri.rawFragment != null) {
                return Result.failure(IllegalArgumentException("URL ретранслятора не должен содержать фрагмент '#'"))
            }
            val host = uri.host
                ?: return Result.failure(IllegalArgumentException("В URL не указан хост: '$trimmed'"))
            if (uri.port != -1 && uri.port !in 1..65535) {
                return Result.failure(IllegalArgumentException("Некорректный порт ретранслятора: '${uri.port}'"))
            }
            if (host.startsWith('.') || host.contains("..")) {
                return Result.failure(IllegalArgumentException("Некорректный домен ретранслятора: '$trimmed'"))
            }
            validateTgwsHost(host).onFailure { return Result.failure(it) }
            val path = uri.rawPath.orEmpty()
            if (path.isNotEmpty() && path != "/" && !path.startsWith('/')) {
                return Result.failure(IllegalArgumentException("Некорректный путь в URL: '$trimmed'"))
            }
            return Result.success(trimmed)
        }
        if (!trimmed.contains(':') && !trimmed.contains('/') && !trimmed.contains('?') && !trimmed.contains('#')) {
            if (trimmed.startsWith('.') || trimmed.contains("..")) {
                return Result.failure(IllegalArgumentException("Некорректный домен ретранслятора: '$trimmed'"))
            }
            return validateTgwsHost(trimmed)
        }
        // host:port, host/route или host:port/route
        val uri = runCatching { java.net.URI("wss://$trimmed") }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Некорректный адрес ретранслятора: '$trimmed'"))
        if (!uri.rawUserInfo.isNullOrEmpty()) {
            return Result.failure(IllegalArgumentException("Адрес ретранслятора не должен содержать логин/пароль"))
        }
        if (uri.rawFragment != null) {
            return Result.failure(IllegalArgumentException("Адрес ретранслятора не должен содержать '#'"))
        }
        val host = uri.host
            ?: return Result.failure(IllegalArgumentException("Не удалось определить хост в '$trimmed'"))
        if (uri.port != -1 && uri.port !in 1..65535) {
            return Result.failure(IllegalArgumentException("Некорректный порт ретранслятора: '${uri.port}'"))
        }
        if (host.startsWith('.') || host.contains("..")) {
            return Result.failure(IllegalArgumentException("Некорректный домен ретранслятора: '$trimmed'"))
        }
        validateTgwsHost(host).onFailure { return Result.failure(it) }
        return Result.success(trimmed)
    }

    private fun sanitizeTgwsRelays(rawList: List<String?>?): List<String> {
        if (rawList.isNullOrEmpty()) return emptyList()
        val seen = HashSet<String>()
        val out = mutableListOf<String>()
        for (item in rawList) {
            if (out.size >= MAX_TGWS_RELAYS) break
            val clean = item?.trim().orEmpty()
            if (clean.isEmpty()) continue
            val validated = validateTgwsRelayEntry(clean).getOrNull() ?: continue
            val dedupKey = validated.lowercase(Locale.ROOT)
            if (seen.add(dedupKey)) {
                out.add(validated)
            }
        }
        return out
    }

    private fun applyRawJsonMigrations(rawJson: String, parsed: ExteraBoxState): Boolean {
        var changed = false
        try {
            val el = JsonParser.parseString(rawJson)
            if (el.isJsonObject) {
                val obj = el.asJsonObject
                val hasMask = obj.has("disableConditionMask") && !obj.get("disableConditionMask").isJsonNull
                val hasLegacy = obj.has("disableOnSystemVpn") && !obj.get("disableOnSystemVpn").isJsonNull
                if (!hasMask) {
                    val mask = if (hasLegacy) {
                        if (parsed.disableOnSystemVpn) ProxyDisableCondition.FLAG_VPN else 0
                    } else {
                        ProxyDisableCondition.FLAG_VPN
                    }
                    parsed.disableConditionMask = mask
                    parsed.disableOnSystemVpn = (mask and ProxyDisableCondition.FLAG_VPN) != 0
                    changed = true
                } else {
                    val clamped = parsed.disableConditionMask and ProxyDisableCondition.MASK_ALL
                    if (clamped != parsed.disableConditionMask) {
                        parsed.disableConditionMask = clamped
                        changed = true
                    }
                    val syncVpn = (clamped and ProxyDisableCondition.FLAG_VPN) != 0
                    if (parsed.disableOnSystemVpn != syncVpn) {
                        parsed.disableOnSystemVpn = syncVpn
                        changed = true
                    }
                }
                if (!obj.has("tgwsAllowDirectFallback") || obj.get("tgwsAllowDirectFallback").isJsonNull) {
                    parsed.tgwsAllowDirectFallback = true
                    changed = true
                }
            }
        } catch (_: Throwable) {
        }
        return changed
    }

    private fun ensureTgwsDefaultsLocked(st: ExteraBoxState): Boolean {
        var changed = false
        val rawRelays: List<String>? = st.tgwsCustomRelays
        val cleanRelays = sanitizeTgwsRelays(rawRelays)
        if (rawRelays == null || rawRelays != cleanRelays) {
            st.tgwsCustomRelays = cleanRelays
            changed = true
        }
        val rawRoute: String? = st.tgwsRoute
        val cleanRoute = normalizeTgwsRoute(rawRoute)
        if (rawRoute == null || rawRoute != cleanRoute) {
            st.tgwsRoute = cleanRoute
            changed = true
        }
        if (st.tgwsRotationSeed <= 0L) {
            st.tgwsRotationSeed = computeInstallSeed()
            changed = true
        }
        if (st.tgwsDisableBuiltinRelays && st.tgwsCustomRelays.isEmpty() && !st.tgwsAllowDirectFallback) {
            st.tgwsAllowDirectFallback = true
            changed = true
        }
        return changed
    }

    private fun buildBuiltinTgwsRawJson(st: ExteraBoxState): String {
        val obj = JsonObject()
        obj.addProperty("type", BUILTIN_TGWS_TYPE)
        obj.addProperty("tag", "proxy")
        obj.addProperty("ws_route", normalizeTgwsRoute(st.tgwsRoute))
        val relays = sanitizeTgwsRelays(st.tgwsCustomRelays)
        if (relays.isNotEmpty()) {
            val arr = JsonArray()
            relays.forEach { arr.add(it) }
            obj.add("relays", arr)
        }
        obj.addProperty("disable_builtin_relays", st.tgwsDisableBuiltinRelays)
        obj.addProperty("allow_direct_fallback", st.tgwsAllowDirectFallback)
        val seed = if (st.tgwsRotationSeed > 0L) st.tgwsRotationSeed else computeInstallSeed()
        obj.addProperty("rotation_seed", seed)
        return obj.toString()
    }

    fun updateTgwsSettings(
        customRelays: List<String>,
        route: String,
        disableBuiltin: Boolean,
        allowDirectFallback: Boolean
    ): Result<Unit> {
        ensureLoaded()
        val validatedRoute = validateTgwsRoute(route).getOrElse { return Result.failure(it) }
        val nonEmpty = customRelays.map { it.trim() }.filter { it.isNotEmpty() }
        if (nonEmpty.size > MAX_TGWS_RELAYS) {
            return Result.failure(IllegalArgumentException("Слишком много ретрансляторов (макс. $MAX_TGWS_RELAYS)"))
        }
        val cleanRelays = mutableListOf<String>()
        val seen = HashSet<String>()
        for (entry in nonEmpty) {
            val valid = validateTgwsRelayEntry(entry).getOrElse { return Result.failure(it) }
            if (seen.add(valid.lowercase(Locale.ROOT))) {
                cleanRelays.add(valid)
            }
        }
        if (disableBuiltin && cleanRelays.isEmpty() && !allowDirectFallback) {
            return Result.failure(
                IllegalArgumentException("Нельзя отключить встроенный пул и прямой fallback без своих ретрансляторов")
            )
        }
        var isBuiltinActive = false
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.tgwsCustomRelays = cleanRelays
            state.tgwsRoute = validatedRoute
            state.tgwsDisableBuiltinRelays = disableBuiltin
            state.tgwsAllowDirectFallback = allowDirectFallback
            if (state.tgwsRotationSeed <= 0L) {
                state.tgwsRotationSeed = computeInstallSeed()
            }
            ensureBuiltinTgwsLocked(state)
            stateRevision++
            val sel = state.selectedNodeId?.let { id -> state.nodes.firstOrNull { it.id == id } }
            isBuiltinActive = state.enabled && sel?.id == BUILTIN_TGWS_NODE_ID
        }
        val shouldRestart = isBuiltinActive && getPauseReasonMask() == 0
        saveStateAsync()
        notifyStateChanged()
        if (shouldRestart) {
            startAsync()
        }
        return Result.success(Unit)
    }

    private fun ensureBuiltinTgwsLocked(st: ExteraBoxState): Boolean {
        var changed = false
        val targetRawJson = buildBuiltinTgwsRawJson(st)
        val existingIdx = st.nodes.indexOfFirst { it.id == BUILTIN_TGWS_NODE_ID }
        if (existingIdx < 0) {
            st.nodes.add(0, createBuiltinTgwsNode(targetRawJson))
            changed = true
        } else {
            val node = st.nodes[existingIdx]
            if (node.protocol != BUILTIN_TGWS_TYPE) {
                node.protocol = BUILTIN_TGWS_TYPE
                changed = true
            }
            if (node.tag != "proxy") {
                node.tag = "proxy"
                changed = true
            }
            if (node.kind != "outbound") {
                node.kind = "outbound"
                changed = true
            }
            if (node.rawJson != targetRawJson) {
                node.rawJson = targetRawJson
                changed = true
            }
            if (node.extraNodesJson != null) {
                node.extraNodesJson = null
                changed = true
            }
            if (node.subscriptionId != null) {
                node.subscriptionId = null
                changed = true
            }
            if (node.isRawConfig) {
                node.isRawConfig = false
                changed = true
            }
            if (node.server.isBlank()) {
                node.server = "kws.web.telegram.org"
                changed = true
            }
            if (node.port <= 0) {
                node.port = 443
                changed = true
            }
            if (node.name.isBlank()) {
                node.name = "TGWS · Встроенный"
                changed = true
            }
        }
        val selId = st.selectedNodeId
        if (selId.isNullOrBlank() || st.nodes.none { it.id == selId }) {
            st.selectedNodeId = BUILTIN_TGWS_NODE_ID
            changed = true
        }
        return changed
    }

    fun addSubscription(
        name: String,
        url: String,
        hwidEnabled: Boolean? = null,
        clientPreset: String = "",
        customUserAgent: String = "",
        customHwid: String = "",
        callback: (Int, String?) -> Unit
    ) {
        ensureLoaded()
        val cleanUrl = try {
            validateSubscriptionUrl(url)
        } catch (e: IllegalArgumentException) {
            AndroidUtilities.runOnUIThread { callback(0, e.message ?: "Некорректный URL") }
            return
        }
        val cleanName = name.trim().take(MAX_LABEL_CHARS).ifBlank {
            runCatching { java.net.URI(cleanUrl).host ?: "Подписка" }.getOrDefault("Подписка").take(MAX_LABEL_CHARS)
        }
        val effectiveHwidEnabled = hwidEnabled ?: synchronized(stateLock) { state.defaultHwidEnabled }
        val sub = SubscriptionItem(
            name = cleanName,
            url = cleanUrl,
            hwidEnabled = effectiveHwidEnabled,
            clientPreset = clientPreset.trim(),
            customUserAgent = customUserAgent.trim().take(256),
            customHwid = customHwid.trim().take(128)
        )
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.subscriptions.add(sub)
            stateRevision++
        }
        saveState()
        notifyStateChanged()
        refreshSubscription(sub.id, callback)
    }

    private data class SubscriptionHeadersMeta(
        val uploadBytes: Long = -1L,
        val downloadBytes: Long = -1L,
        val totalBytes: Long = -1L,
        val expireTimestampSec: Long = -1L,
        val profileTitle: String? = null,
        val profileWebPageUrl: String? = null,
        val supportUrl: String? = null
    )

    private fun parseSubscriptionHeaders(headers: okhttp3.Headers): SubscriptionHeadersMeta {
        var upload = -1L
        var download = -1L
        var total = -1L
        var expire = -1L

        headers["subscription-userinfo"]?.let { raw ->
            raw.split(';').forEach { part ->
                val kv = part.trim().split('=', limit = 2)
                if (kv.size == 2) {
                    val key = kv[0].trim().lowercase(Locale.ROOT)
                    val value = kv[1].trim().toLongOrNull() ?: return@forEach
                    when (key) {
                        "upload" -> upload = value
                        "download" -> download = value
                        "total" -> total = value
                        "expire" -> expire = value
                    }
                }
            }
        }

        val rawTitle = headers["profile-title"]?.trim()
        val decodedTitle = if (!rawTitle.isNullOrBlank()) {
            if (rawTitle.startsWith("base64:", ignoreCase = true)) {
                runCatching {
                    val b64 = rawTitle.substring(7).trim()
                    String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8).trim()
                }.getOrNull()
            } else {
                rawTitle
            }
        } else null

        val webPage = headers["profile-web-page-url"]?.trim()?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
        val support = headers["support-url"]?.trim()?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }

        return SubscriptionHeadersMeta(
            uploadBytes = upload,
            downloadBytes = download,
            totalBytes = total,
            expireTimestampSec = expire,
            profileTitle = decodedTitle?.take(MAX_LABEL_CHARS)?.takeIf { it.isNotBlank() },
            profileWebPageUrl = webPage,
            supportUrl = support
        )
    }

    private fun extractHttpErrorMessage(code: Int, rawBody: String?): String {
        val trimmed = rawBody?.trim().orEmpty()
        if (trimmed.isNotEmpty()) {
            if (trimmed.startsWith("{")) {
                runCatching {
                    val obj = JsonParser.parseString(trimmed).asJsonObject
                    val msg = obj.get("detail")?.asString
                        ?: obj.get("message")?.asString
                        ?: obj.get("error")?.asString
                    if (!msg.isNullOrBlank()) return "HTTP $code: ${msg.take(160)}"
                }
            }
            if (!trimmed.startsWith("<")) {
                return "HTTP $code: ${trimmed.lineSequence().firstOrNull()?.take(160).orEmpty()}"
            }
        }
        return "HTTP $code"
    }

    private fun formatParseError(e: Throwable, fallback: String): String {
        val msg = e.message?.trim().orEmpty()
        if (msg.isEmpty()) return fallback
        val low = msg.lowercase(Locale.ROOT)
        return when {
            low.contains("happ://crypt") || low.contains("encrypted happ") ->
                "Сервер вернул зашифрованную подписку Happ (happ://crypt). Смените пресет клиента в настройках подписки (например, на sing-box или v2rayNG)"
            low.contains("returned html page") ->
                "Сервер вернул HTML-страницу вместо подписки. Проверьте URL или пресет User-Agent"
            low.contains("clash/mihomo yaml") ->
                "Формат Clash/Mihomo YAML не поддерживается. Смените пресет клиента на Happ, sing-box или v2rayNG"
            low.contains("unsupported protocols:") -> {
                val idx = msg.indexOf("unsupported protocols:", ignoreCase = true)
                val tail = if (idx >= 0) msg.substring(idx + "unsupported protocols:".length).trim().trimEnd(')') else ""
                if (tail.isNotEmpty()) {
                    "Подходящие серверы не найдены (в подписке только неподдерживаемые протоколы: $tail)"
                } else {
                    "Подходящие серверы не найдены (неподдерживаемый протокол)"
                }
            }
            low.contains("no valid server nodes found") ->
                "В подписке не найдено поддерживаемых серверов"
            else -> msg
        }
    }

    private fun isHappEncryptedBody(rawBody: String): Boolean {
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("happ://crypt", ignoreCase = true)) return true
        if (!trimmed.contains("://") && !trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            val decoded = runCatching {
                val clean = trimmed.filterNot { it.isWhitespace() }
                String(Base64.decode(clean, Base64.DEFAULT), Charsets.UTF_8).trim()
            }.getOrNull()
            if (!decoded.isNullOrEmpty() && decoded.startsWith("happ://crypt", ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun mergeSubscriptionMeta(primary: SubscriptionHeadersMeta, fallback: SubscriptionHeadersMeta): SubscriptionHeadersMeta {
        return SubscriptionHeadersMeta(
            uploadBytes = if (fallback.uploadBytes >= 0L) fallback.uploadBytes else primary.uploadBytes,
            downloadBytes = if (fallback.downloadBytes >= 0L) fallback.downloadBytes else primary.downloadBytes,
            totalBytes = if (fallback.totalBytes >= 0L) fallback.totalBytes else primary.totalBytes,
            expireTimestampSec = if (fallback.expireTimestampSec >= 0L) fallback.expireTimestampSec else primary.expireTimestampSec,
            profileTitle = fallback.profileTitle ?: primary.profileTitle,
            profileWebPageUrl = fallback.profileWebPageUrl ?: primary.profileWebPageUrl,
            supportUrl = fallback.supportUrl ?: primary.supportUrl
        )
    }

    private fun fetchSubscriptionResponse(
        validatedUrl: String,
        preset: ClientSpoofPreset,
        userAgent: String,
        hwidEnabled: Boolean,
        hwid: String
    ): Pair<String, SubscriptionHeadersMeta> {
        val reqBuilder = Request.Builder()
            .url(validatedUrl)
            .header("User-Agent", sanitizeHeaderValue(userAgent, "exteraLight"))

        if (hwidEnabled && validatedUrl.startsWith("https://", ignoreCase = true)) {
            val model = sanitizeHeaderValue("${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}", "Android")
            val osVer = sanitizeHeaderValue(Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "14", "14")
            val lang = sanitizeHeaderValue(Locale.getDefault().language.ifBlank { "en" }, "en")
            if (hwid.isNotEmpty()) {
                reqBuilder.header("x-hwid", hwid)
            }
            reqBuilder
                .header("x-device-os", "Android")
                .header("x-ver-os", osVer)
                .header("x-device-model", model)
                .header("x-device-locale", lang)
                .header("x-app-version", sanitizeHeaderValue(preset.appVersion, "1.0"))
        }

        return directHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = runCatching { resp.body?.let { readBoundedBody(it, 4096) } }.getOrNull()
                throw IllegalStateException(extractHttpErrorMessage(resp.code, errBody))
            }
            val respBody = resp.body ?: throw IllegalStateException("Пустой ответ")
            val headersMeta = parseSubscriptionHeaders(resp.headers)
            readBoundedBody(respBody, MAX_SUBSCRIPTION_BODY_BYTES) to headersMeta
        }
    }

    fun refreshSubscription(subId: String, callback: ((Int, String?) -> Unit)? = null) {
        ensureLoaded()
        val sub = synchronized(stateLock) { state.subscriptions.firstOrNull { it.id == subId }?.copy() }
            ?: run {
                AndroidUtilities.runOnUIThread { callback?.invoke(0, "Подписка не найдена") }
                return
            }

        subExecutor.execute {
            try {
                val validatedUrl = validateSubscriptionUrl(sub.url)
                val userAgent = sanitizeHeaderValue(getEffectiveUserAgent(sub), "exteraLight")
                val preset = getEffectiveClientPreset(sub)
                val hwid = sanitizeHeaderValue(getEffectiveHwid(sub), "")

                var (body, meta) = fetchSubscriptionResponse(
                    validatedUrl = validatedUrl,
                    preset = preset,
                    userAgent = userAgent,
                    hwidEnabled = sub.hwidEnabled,
                    hwid = hwid
                )

                val listType = object : TypeToken<List<GoParsedNode>>() {}.type
                var parsed: List<GoParsedNode>? = null

                if (preset == ClientSpoofPreset.HAPP && isHappEncryptedBody(body)) {
                    for (fbPreset in listOf(ClientSpoofPreset.SING_BOX, ClientSpoofPreset.V2RAYNG)) {
                        val fbRes = runCatching {
                            val (fbBody, fbMeta) = fetchSubscriptionResponse(
                                validatedUrl = validatedUrl,
                                preset = fbPreset,
                                userAgent = fbPreset.userAgent,
                                hwidEnabled = sub.hwidEnabled,
                                hwid = hwid
                            )
                            val fbJson = Exterabox.parseInput(fbBody.trim())
                            val fbNodes = gson.fromJson<List<GoParsedNode>?>(fbJson, listType) ?: emptyList()
                            if (fbNodes.isEmpty()) error("empty")
                            Triple(fbBody, mergeSubscriptionMeta(meta, fbMeta), fbNodes)
                        }.getOrNull()
                        if (fbRes != null) {
                            body = fbRes.first
                            meta = fbRes.second
                            parsed = fbRes.third
                            break
                        }
                    }
                }

                val finalParsed = parsed ?: run {
                    val parsedJson = try {
                        Exterabox.parseInput(body.trim())
                    } catch (pe: Throwable) {
                        FileLog.w("ExteraBox: parse subscription failed (len=${body.length}, preset=${preset.id}): ${pe.message}")
                        throw pe
                    }
                    gson.fromJson<List<GoParsedNode>?>(parsedJson, listType) ?: emptyList()
                }
                if (finalParsed.isEmpty()) {
                    throw IllegalStateException("В подписке не найдено серверов")
                }

                val newNodes = finalParsed.take(MAX_SUBSCRIPTION_NODES).map { gn ->
                    ServerNode(
                        name = gn.name.ifBlank { gn.tag.ifBlank { gn.protocol.uppercase() } }.take(MAX_LABEL_CHARS),
                        tag = gn.tag,
                        protocol = gn.protocol,
                        server = gn.server,
                        port = gn.port,
                        kind = gn.kind,
                        rawJson = gn.rawJson,
                        extraNodesJson = if (!gn.extraNodes.isNullOrEmpty()) gson.toJson(gn.extraNodes.map { JsonParser.parseString(it) }) else null,
                        subscriptionId = sub.id,
                        isRawConfig = false
                    )
                }

                var shouldRestart = false
                var shouldStop = false
                val urlHost = runCatching { java.net.URI(validatedUrl).host }.getOrNull()
                synchronized(stateLock) {
                    retryRecoverIfLoadFailedLocked()
                    val prevSelected = state.nodes.firstOrNull { it.id == state.selectedNodeId }
                    val wasFromThisSub = prevSelected?.subscriptionId == sub.id
                    val prevTag = prevSelected?.tag
                    val prevName = prevSelected?.name

                    val oldNodesByTag = HashMap<String, ServerNode>()
                    val oldNodesByName = HashMap<String, ServerNode>()
                    state.nodes.filter { it.subscriptionId == sub.id }.forEach { old ->
                        if (old.tag.isNotBlank()) oldNodesByTag.putIfAbsent(old.tag, old)
                        if (old.name.isNotBlank()) oldNodesByName.putIfAbsent(old.name, old)
                    }
                    val usedOldIds = HashSet<String>()
                    val mergedNodes = newNodes.map { nn ->
                        val old = (oldNodesByTag[nn.tag] ?: oldNodesByName[nn.name])
                            ?.takeIf { it.id !in usedOldIds }
                        if (old != null) {
                            usedOldIds.add(old.id)
                            val updated = nn.copy(id = old.id)
                            if (updated.rawJson == old.rawJson && updated.extraNodesJson == old.extraNodesJson &&
                                old.latencyMs != ServerNode.LATENCY_TESTING) updated.latencyMs = old.latencyMs
                            updated.rxBytes = old.rxBytes
                            updated.txBytes = old.txBytes
                            updated.countryCode = old.countryCode
                            updated.resolvedIp = old.resolvedIp
                            updated
                        } else {
                            nn
                        }
                    }

                    state.nodes.removeAll { it.subscriptionId == sub.id }
                    state.nodes.addAll(mergedNodes)

                    if (wasFromThisSub) {
                        val replacement = mergedNodes.firstOrNull { it.tag == prevTag || it.name == prevName }
                            ?: mergedNodes.firstOrNull()
                        state.selectedNodeId = replacement?.id
                        if (state.enabled) {
                            if (replacement == null) {
                                state.enabled = false
                                shouldStop = true
                            } else if (prevSelected == null ||
                                prevSelected.rawJson != replacement.rawJson ||
                                prevSelected.extraNodesJson != replacement.extraNodesJson ||
                                prevSelected.kind != replacement.kind
                            ) {
                                shouldRestart = true
                            }
                        }
                    } else if (state.selectedNodeId == null) {
                        state.selectedNodeId = mergedNodes.firstOrNull()?.id
                    }
                    updateFlagCachesLocked()

                    state.subscriptions.firstOrNull { it.id == sub.id }?.apply {
                        lastUpdatedMs = System.currentTimeMillis()
                        nodeCount = mergedNodes.size
                        lastError = null
                        if (meta.uploadBytes >= 0L) uploadBytes = meta.uploadBytes
                        if (meta.downloadBytes >= 0L) downloadBytes = meta.downloadBytes
                        if (meta.totalBytes >= 0L) totalBytes = meta.totalBytes
                        if (meta.expireTimestampSec >= 0L) expireTimestampSec = meta.expireTimestampSec
                        if (!meta.profileWebPageUrl.isNullOrBlank()) profileWebPageUrl = meta.profileWebPageUrl
                        if (!meta.supportUrl.isNullOrBlank()) supportUrl = meta.supportUrl
                        if (!meta.profileTitle.isNullOrBlank() && (name == urlHost || name == "Подписка")) {
                            name = meta.profileTitle
                        }
                    }
                    stateRevision++
                }
                saveState()
                notifyStateChanged()
                if (shouldStop) {
                    stopAsync()
                } else if (shouldRestart) {
                    val pauseMask = getPauseReasonMask()
                    if (pauseMask != 0) {
                        pausedReasonMaskCached = pauseMask
                        pausedBySystemVpnCached = true
                        notifyStateChanged()
                    } else {
                        pausedReasonMaskCached = 0
                        pausedBySystemVpnCached = false
                        startAsync()
                    }
                }
                AndroidUtilities.runOnUIThread { callback?.invoke(newNodes.size, null) }
            } catch (e: Throwable) {
                FileLog.e("ExteraBox: refreshSubscription failed", e)
                val errMsg = formatParseError(e, "Ошибка загрузки подписки")
                synchronized(stateLock) {
                    retryRecoverIfLoadFailedLocked()
                    state.subscriptions.firstOrNull { it.id == sub.id }?.apply {
                        lastError = errMsg
                        stateRevision++
                    }
                }
                saveState()
                notifyStateChanged()
                AndroidUtilities.runOnUIThread { callback?.invoke(0, errMsg) }
            }
        }
    }

    fun renameSubscription(subId: String, newName: String) {
        ensureLoaded()
        val safeName = newName.trim().take(MAX_LABEL_CHARS).ifBlank { return }
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            state.subscriptions.firstOrNull { it.id == subId }?.apply {
                name = safeName
                stateRevision++
            }
        }
        saveState()
        notifyStateChanged()
    }

    fun deleteSubscription(subId: String) {
        ensureLoaded()
        var stopNeeded = false
        var restartNeeded = false
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            val selected = state.nodes.firstOrNull { it.id == state.selectedNodeId }
            state.subscriptions.removeAll { it.id == subId }
            state.nodes.removeAll { it.subscriptionId == subId }
            if (selected?.subscriptionId == subId) {
                state.selectedNodeId = state.nodes.firstOrNull()?.id
                if (state.enabled) {
                    if (state.selectedNodeId != null) {
                        restartNeeded = true
                    } else {
                        state.enabled = false
                        stopNeeded = true
                    }
                }
            }
            updateFlagCachesLocked()
            stateRevision++
        }
        saveState()
        when {
            stopNeeded -> stopAsync()
            restartNeeded -> {
                val pauseMask = getPauseReasonMask()
                if (pauseMask != 0) {
                    pausedReasonMaskCached = pauseMask
                    pausedBySystemVpnCached = true
                    notifyStateChanged()
                } else {
                    pausedReasonMaskCached = 0
                    pausedBySystemVpnCached = false
                    startAsync()
                }
            }
            else -> notifyStateChanged()
        }
    }

    fun renameNode(nodeId: String, newName: String) {
        if (nodeId == BUILTIN_TGWS_NODE_ID) return
        ensureLoaded()
        val safeName = newName.trim().take(MAX_LABEL_CHARS).ifBlank { return }
        var changed = false
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            val target = state.nodes.firstOrNull { it.id == nodeId }
            if (target != null && !isBuiltinTgwsNode(target)) {
                target.name = safeName
                stateRevision++
                updateFlagCachesLocked()
                changed = true
            }
        }
        if (!changed) return
        saveState()
        notifyStateChanged()
    }

    fun deleteNode(nodeId: String) {
        if (nodeId == BUILTIN_TGWS_NODE_ID) return
        ensureLoaded()
        var restartNeeded = false
        var stopNeeded = false
        synchronized(stateLock) {
            retryRecoverIfLoadFailedLocked()
            val wasSelected = state.selectedNodeId == nodeId
            state.nodes.removeAll { it.id == nodeId }
            if (wasSelected) {
                state.selectedNodeId = state.nodes.firstOrNull()?.id
                if (state.enabled) {
                    if (state.selectedNodeId != null) {
                        restartNeeded = true
                    } else {
                        state.enabled = false
                        stopNeeded = true
                    }
                }
            }
            updateFlagCachesLocked()
            stateRevision++
        }
        saveState()
        when {
            stopNeeded -> stopAsync()
            restartNeeded -> {
                val pauseMask = getPauseReasonMask()
                if (pauseMask != 0) {
                    pausedReasonMaskCached = pauseMask
                    pausedBySystemVpnCached = true
                    notifyStateChanged()
                } else {
                    pausedReasonMaskCached = 0
                    pausedBySystemVpnCached = false
                    startAsync()
                }
            }
            else -> notifyStateChanged()
        }
    }

    // --- Ping / Latency ---

    private fun startSelectedPingTicker() {
        AndroidUtilities.runOnUIThread {
            val detector = ForegroundDetector.getInstance()
            if (detector != null && detector.isBackground) return@runOnUIThread
            AndroidUtilities.cancelRunOnUIThread(selectedPingTicker)
            if (isRunning() && !pausedBySystemVpnCached) {
                AndroidUtilities.runOnUIThread(selectedPingTicker, ACTIVE_PING_INTERVAL_MS)
            }
        }
    }

    private fun stopSelectedPingTicker() {
        AndroidUtilities.cancelRunOnUIThread(selectedPingTicker)
    }

    private fun ServerNode.sameProfile(other: ServerNode) =
        id == other.id && kind == other.kind && rawJson == other.rawJson && extraNodesJson == other.extraNodesJson

    private fun ServerNode.probeItem() =
        Exterabox.ProbeItem(id, rawJson, if (isRawConfig) "raw" else kind, extraNodesJson.orEmpty())

    private fun Int?.asLatency(): Int = when {
        this == null -> ServerNode.LATENCY_ENGINE
        this > 0 || this == ServerNode.LATENCY_CONFIG || this == ServerNode.LATENCY_UNSUPPORTED -> this
        else -> ServerNode.LATENCY_ERROR
    }

    private fun publishPingLocked(snapshot: ServerNode, ms: Int): Boolean {
        val current = state.nodes.firstOrNull { it.sameProfile(snapshot) && it.pingToken == snapshot.pingToken } ?: return false
        if (current.latencyMs != ms) {
            current.latencyMs = ms
            stateRevision++
        }
        return true
    }

    fun pingSelectedNodeSilent(force: Boolean = false, resetOnFailure: Boolean = false) {
        if (!loaded) {
            pingExecutor.execute {
                ensureLoaded()
                pingSelectedNodeSilent(force, resetOnFailure)
            }
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastSelectedPingElapsedMs < 10_000L) return
        if (!selectedPingInProgress.compareAndSet(false, true)) return

        val nodeToPing: ServerNode?
        var changedToTesting = false
        synchronized(stateLock) {
            val id = state.selectedNodeId
            val found = if (id != null) {
                state.nodes.firstOrNull { it.id == id } ?: state.nodes.firstOrNull()
            } else {
                state.nodes.firstOrNull()
            }
            if (found != null && found.latencyMs == ServerNode.LATENCY_UNKNOWN) {
                found.latencyMs = ServerNode.LATENCY_TESTING
                updateFlagCachesLocked()
                changedToTesting = true
            }
            nodeToPing = found?.takeUnless { !changedToTesting && it.latencyMs == ServerNode.LATENCY_TESTING }
                ?.also { it.pingToken = pingSequence.incrementAndGet() }?.copy()
        }
        if (nodeToPing == null) {
            selectedPingInProgress.set(false)
            return
        }
        if (changedToTesting) {
            notifyStateChanged()
        }

        try {
            pingExecutor.execute {
                try {
                    val ms = measureNodeLatencyWithFallback(nodeToPing)
                    lastSelectedPingElapsedMs = SystemClock.elapsedRealtime()
                    val published = synchronized(stateLock) {
                        val ok = publishPingLocked(nodeToPing, ms)
                        updateFlagCachesLocked()
                        ok
                    }
                    notifyStateChanged()
                    if (published && isRunning() && !pausedBySystemVpnCached && ms != ServerNode.LATENCY_ENGINE) {
                        if (ms > 0) {
                            consecutiveSelectedFailures.set(0)
                            postHandoverHealthCheckPending.set(false)
                            if (ms > HIGH_LATENCY_THRESHOLD_MS) {
                                val highCount = consecutiveHighLatency.incrementAndGet()
                                if (autoFailoverCached && highCount >= 2) {
                                    checkFailoverIfNeededAsync(softMode = true, forceImmediateAfterHandover = false)
                                }
                            } else {
                                consecutiveHighLatency.set(0)
                            }
                        } else {
                            val failCount = consecutiveSelectedFailures.incrementAndGet()
                            val afterHandover = postHandoverHealthCheckPending.getAndSet(false)
                            val canReset = ms != ServerNode.LATENCY_CONFIG && ms != ServerNode.LATENCY_UNSUPPORTED
                            if (canReset && (resetOnFailure || failCount >= 2 || afterHandover)) {
                                runCatching { Exterabox.resetConnections() }
                            }
                            if (autoFailoverCached && (failCount >= 2 || afterHandover)) {
                                checkFailoverIfNeededAsync(softMode = false, forceImmediateAfterHandover = afterHandover)
                            }
                        }
                    }
                } finally {
                    selectedPingInProgress.set(false)
                }
            }
        } catch (t: Throwable) {
            selectedPingInProgress.set(false)
            FileLog.e("ExteraBox: silent ping submit error", t)
        }
    }

    fun pingNode(nodeId: String, onDone: ((Int) -> Unit)? = null) {
        ensureLoaded()
        val node = synchronized(stateLock) {
            val found = state.nodes.firstOrNull { it.id == nodeId } ?: return
            found.latencyMs = ServerNode.LATENCY_TESTING
            found.pingToken = pingSequence.incrementAndGet()
            updateFlagCachesLocked()
            found.copy()
        }
        notifyStateChanged()

        pingExecutor.execute {
            val latency = measureNodeLatency(node)
            synchronized(stateLock) {
                publishPingLocked(node, latency)
                updateFlagCachesLocked()
            }
            saveState()
            notifyStateChanged()
            AndroidUtilities.runOnUIThread { onDone?.invoke(latency) }
        }
    }

    fun pingAllNodes(onAllDone: (() -> Unit)? = null) {
        pingNodes(filterSubId = null, matchAll = true, onAllDone = onAllDone)
    }

    fun pingSubscriptionNodes(subId: String?, onAllDone: (() -> Unit)? = null) {
        pingNodes(filterSubId = subId, matchAll = false, onAllDone = onAllDone)
    }

    private fun pingNodes(filterSubId: String?, matchAll: Boolean, onAllDone: (() -> Unit)?) {
        ensureLoaded()
        val snapshot = synchronized(stateLock) {
            val targets = if (matchAll) state.nodes else state.nodes.filter { it.subscriptionId == filterSubId }
            targets.forEach {
                it.pingToken = pingSequence.incrementAndGet()
                it.latencyMs = ServerNode.LATENCY_TESTING
            }
            updateFlagCachesLocked()
            targets.map { it.copy() }
        }
        notifyStateChanged()
        if (snapshot.isEmpty()) {
            AndroidUtilities.runOnUIThread { onAllDone?.invoke() }
            return
        }

        val systemDns = firstDnsOrFallback(getActiveSystemDnsList())
        pingExecutor.execute {
            var anySuccess = false
            for (chunk in snapshot.chunked(32)) {
                val live = synchronized(stateLock) {
                    chunk.filter { node -> state.nodes.any { it.sameProfile(node) && it.pingToken == node.pingToken } }
                }
                if (live.isEmpty()) continue
                val resMap = runCatching {
                    Exterabox.testNodesLatencyBatch(live.map { it.probeItem() }, PING_TEST_URLS[0], 5000, systemDns)
                }.onFailure { FileLog.e("LightBox: batch failed", it) }.getOrDefault(emptyMap())
                synchronized(stateLock) {
                    for (node in live) {
                        val ms = resMap[node.id].asLatency()
                        if (publishPingLocked(node, ms) && ms > 0) anySuccess = true
                    }
                    updateFlagCachesLocked()
                }
                notifyStateChanged()
            }
            if (!anySuccess) {
                val logs = runCatching { LightBoxNative.recentLogs() }.getOrDefault("")
                if (logs.isNotBlank()) {
                    FileLog.e("LightBox recentLogs:\n$logs")
                }
            }

            saveState()
            notifyStateChanged()
            AndroidUtilities.runOnUIThread { onAllDone?.invoke() }
        }
    }

    fun connectFastest(callback: (ServerNode?, String?) -> Unit) {
        connectFastestIn(subId = null, matchAll = true, callback = callback)
    }

    fun connectFastestInSubscription(subId: String?, callback: (ServerNode?, String?) -> Unit) {
        connectFastestIn(subId = subId, matchAll = false, callback = callback)
    }

    private fun connectFastestIn(subId: String?, matchAll: Boolean, callback: (ServerNode?, String?) -> Unit) {
        val generation = opGeneration.get()
        val network = networkGeneration.get()
        pingNodes(filterSubId = subId, matchAll = matchAll) {
            if (opGeneration.get() != generation || network != networkGeneration.get()) {
                callback(null, "Проверка отменена")
                return@pingNodes
            }
            val best = synchronized(stateLock) {
                state.nodes
                    .filter { (matchAll || it.subscriptionId == subId) && it.latencyMs >= 0 }
                    .minByOrNull { it.latencyMs }
            }
            if (best == null) {
                callback(null, "Ни один сервер не ответил")
                return@pingNodes
            }
            selectAndStart(best.id)
            callback(best, null)
        }
    }

    private fun measureNodeLatency(
        node: ServerNode,
        systemDns: String = getActiveSystemDnsList(),
        testUrl: String = PING_TEST_URLS[0]
    ): Int {
        val dnsArg = firstDnsOrFallback(systemDns)
        return try {
            Exterabox.testNodesLatencyBatch(listOf(node.probeItem()), testUrl, 5000, dnsArg)[node.id].asLatency()
        } catch (e: Throwable) {
            FileLog.e("LightBox: ping error", e)
            ServerNode.LATENCY_ENGINE
        }
    }

    private fun measureNodeLatencyWithFallback(
        node: ServerNode,
        systemDns: String = getActiveSystemDnsList()
    ): Int {
        var lastResult = ServerNode.LATENCY_ERROR
        for (url in PING_TEST_URLS) {
            val ms = measureNodeLatency(node, systemDns, url)
            if (ms > 0 ||
                ms == ServerNode.LATENCY_ENGINE ||
                ms == ServerNode.LATENCY_CONFIG ||
                ms == ServerNode.LATENCY_UNSUPPORTED
            ) {
                return ms
            }
            lastResult = ms
        }
        return lastResult
    }

    fun resolveNodeLocationAsync(nodeId: String, @Suppress("UNUSED_PARAMETER") serverHost: String) {
        pingExecutor.execute {
            try {
                val session = activeSession
                if (!isRunning() || session.port !in 1..65535) return@execute
                val alreadyResolved = synchronized(stateLock) {
                    val existing = state.nodes.firstOrNull { it.id == nodeId }
                    existing != null && !existing.countryCode.isNullOrBlank()
                }
                if (alreadyResolved) return@execute

                val tunneledClient = ExteraHttpClient.client.newBuilder()
                    .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", session.port)))
                    .proxyAuthenticator { _, response ->
                        if (session.user.isNotEmpty() && session.pass.isNotEmpty() &&
                            response.request.header("Proxy-Authorization") == null
                        ) {
                            response.request.newBuilder()
                                .header("Proxy-Authorization", Credentials.basic(session.user, session.pass))
                                .build()
                        } else {
                            null
                        }
                    }
                    .connectTimeout(12, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .followRedirects(false)
                    .followSslRedirects(false)
                    .build()

                var country: String? = null
                var exitIp: String? = null
                val req = Request.Builder()
                    .url("https://api.country.is/")
                    .header("Accept", "application/json")
                    .build()
                runCatching {
                    tunneledClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val body = resp.body?.let { readBoundedBody(it, 4096) } ?: return@use
                        val obj = JsonParser.parseString(body).asJsonObject
                        val c = obj.get("country")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.uppercase(Locale.ROOT)
                            ?.takeIf { it.length == 2 }
                        val ip = obj.get("ip")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
                            ?.takeIf { it.matches(Regex("^[0-9a-fA-F.:]+$")) }
                        if (c != null) {
                            country = c
                            exitIp = ip
                        }
                    }
                }
                if (country == null) {
                    val fallbackReq = Request.Builder()
                        .url("https://ipwho.is/")
                        .header("Accept", "application/json")
                        .build()
                    runCatching {
                        tunneledClient.newCall(fallbackReq).execute().use { resp ->
                            if (!resp.isSuccessful) return@use
                            val body = resp.body?.let { readBoundedBody(it, 4096) } ?: return@use
                            val obj = JsonParser.parseString(body).asJsonObject
                            val c = obj.get("country_code")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.uppercase(Locale.ROOT)
                                ?.takeIf { it.length == 2 }
                            val ip = obj.get("ip")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
                                ?.takeIf { it.matches(Regex("^[0-9a-fA-F.:]+$")) }
                            if (c != null) {
                                country = c
                                exitIp = ip
                            }
                        }
                    }
                }
                if (country != null) {
                    synchronized(stateLock) {
                        state.nodes.firstOrNull { it.id == nodeId }?.apply {
                            if (exitIp != null) this.resolvedIp = exitIp
                            this.countryCode = country
                            stateRevision++
                        }
                    }
                    saveState()
                    notifyStateChanged()
                }
            } catch (t: Throwable) {
                FileLog.d("ExteraBox: GeoIP resolve skipped: ${t.message}")
            }
        }
    }

    @JvmOverloads
    fun checkFailoverIfNeededAsync(
        softMode: Boolean = false,
        forceImmediateAfterHandover: Boolean = false
    ) {
        val now = SystemClock.elapsedRealtime()
        val allowBypassCooldown = forceImmediateAfterHandover && !softMode
        if (!allowBypassCooldown && now - lastAutoFailoverSwitchMs < FAILOVER_COOLDOWN_MS) return
        if (!allowBypassCooldown && now - lastFailoverCheckMs < 10_000L) return
        if (!failoverInProgress.compareAndSet(false, true)) return
        lastFailoverCheckMs = now
        val generation = opGeneration.get()
        val network = networkGeneration.get()
        fun stillCurrent() = generation == opGeneration.get() && network == networkGeneration.get() && autoFailoverCached
        fun switchIfCurrent(candidate: ServerNode) {
            if (stillCurrent() && synchronized(stateLock) { state.enabled && state.nodes.any { it.sameProfile(candidate) } }) {
                lastAutoFailoverSwitchMs = SystemClock.elapsedRealtime()
                consecutiveSelectedFailures.set(0)
                consecutiveHighLatency.set(0)
                selectAndStart(candidate.id)
            }
        }

        try {
            pingExecutor.execute {
                var delegatedToCandidates = false
                try {
                    val current = synchronized(stateLock) {
                        if (!state.enabled || !state.autoFailover) null
                        else {
                            val id = state.selectedNodeId
                            if (id == null) null else state.nodes.firstOrNull { it.id == id }?.copy()
                        }
                    } ?: return@execute

                    val systemDns = getActiveSystemDnsList()
                    val currentLatency = measureNodeLatencyWithFallback(current, systemDns)
                    if (!stillCurrent() || currentLatency == ServerNode.LATENCY_ENGINE) return@execute
                    if (!softMode && currentLatency > 0) {
                        consecutiveSelectedFailures.set(0)
                        if (currentLatency > HIGH_LATENCY_THRESHOLD_MS) {
                            consecutiveHighLatency.incrementAndGet()
                        } else {
                            consecutiveHighLatency.set(0)
                        }
                        synchronized(stateLock) {
                            if (stillCurrent()) publishPingLocked(current, currentLatency)
                            updateFlagCachesLocked()
                        }
                        return@execute
                    }
                    if (softMode && currentLatency in 1..HIGH_LATENCY_THRESHOLD_MS) {
                        consecutiveSelectedFailures.set(0)
                        consecutiveHighLatency.set(0)
                        synchronized(stateLock) {
                            if (stillCurrent()) publishPingLocked(current, currentLatency)
                            updateFlagCachesLocked()
                        }
                        return@execute
                    }
                    val effectiveSoftMode = softMode && currentLatency > 0

                    val candidates = synchronized(stateLock) {
                        val sameSub = if (current.subscriptionId != null) {
                            state.nodes.filter { it.id != current.id && it.subscriptionId == current.subscriptionId }
                        } else {
                            emptyList()
                        }
                        val pool = sameSub.ifEmpty { state.nodes.filter { it.id != current.id } }
                        ServerNode.sortByPing(pool).take(10).map { it.copy() }
                    }
                    if (candidates.isEmpty()) return@execute

                    val remaining = AtomicInteger(candidates.size)
                    val lock = Any()
                    val bestRef = AtomicReference<Pair<ServerNode, Int>?>(null)
                    val switchedEarly = AtomicBoolean(false)
                    delegatedToCandidates = true

                    for (cand in candidates) {
                        try {
                            pingExecutor.execute {
                                try {
                                    val ms = measureNodeLatency(cand, systemDns, PING_TEST_URLS[0])
                                    synchronized(stateLock) {
                                        if (stillCurrent()) publishPingLocked(cand, ms)
                                        updateFlagCachesLocked()
                                    }
                                    val acceptable = if (effectiveSoftMode) {
                                        ms in 1 until SOFT_FAILOVER_CANDIDATE_RTT_MS
                                    } else {
                                        ms > 0
                                    }
                                    if (acceptable) {
                                        synchronized(lock) {
                                            val prev = bestRef.get()
                                            if (prev == null || ms < prev.second) {
                                                bestRef.set(cand to ms)
                                            }
                                        }
                                        if (ms < 400 && switchedEarly.compareAndSet(false, true)) {
                                            switchIfCurrent(cand)
                                        }
                                    }
                                } finally {
                                    if (remaining.decrementAndGet() == 0) {
                                        if (!switchedEarly.get()) {
                                            bestRef.get()?.first?.let { bestNode ->
                                                switchIfCurrent(bestNode)
                                            }
                                        }
                                        failoverInProgress.set(false)
                                    }
                                }
                            }
                        } catch (submitErr: Throwable) {
                            FileLog.e("ExteraBox: failover candidate submit error", submitErr)
                            if (remaining.decrementAndGet() == 0) {
                                if (!switchedEarly.get()) {
                                    bestRef.get()?.first?.let { bestNode ->
                                        switchIfCurrent(bestNode)
                                    }
                                }
                                failoverInProgress.set(false)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    FileLog.e("ExteraBox: failover check error", t)
                } finally {
                    if (!delegatedToCandidates) {
                        failoverInProgress.set(false)
                    }
                }
            }
        } catch (t: Throwable) {
            failoverInProgress.set(false)
            FileLog.e("ExteraBox: failover submit error", t)
        }
    }
}
