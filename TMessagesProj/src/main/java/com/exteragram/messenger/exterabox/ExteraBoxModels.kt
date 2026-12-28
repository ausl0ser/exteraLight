/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.exterabox

import android.util.LruCache
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Locale
import java.util.UUID

data class ServerNode(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var tag: String,
    var protocol: String,
    var server: String,
    var port: Int,
    var kind: String, // "outbound", "endpoint", or "raw"
    var rawJson: String,
    var extraNodesJson: String? = null,
    var subscriptionId: String? = null,
    var isRawConfig: Boolean = false,
    var latencyMs: Int = LATENCY_UNKNOWN,
    var rxBytes: Long = 0L,
    var txBytes: Long = 0L,
    var countryCode: String? = null,
    var resolvedIp: String? = null,
    @Transient internal var pingToken: Long = 0L
) {
    companion object {
        const val LATENCY_UNKNOWN = -1
        const val LATENCY_ERROR = -2
        const val LATENCY_TESTING = -3
        const val LATENCY_CONFIG = -4
        const val LATENCY_UNSUPPORTED = -5
        const val LATENCY_ENGINE = -6

        fun pingErrorLabel(ms: Int): String? = when (ms) {
            LATENCY_CONFIG -> "JSON"
            LATENCY_UNSUPPORTED -> "N/A"
            LATENCY_ENGINE -> "JNI"
            LATENCY_ERROR -> "err"
            else -> null
        }

        fun sortByPing(nodes: List<ServerNode>): List<ServerNode> {
            return nodes.sortedWith { a, b ->
                val ra = when {
                    a.latencyMs > 0 -> 0
                    pingErrorLabel(a.latencyMs) != null -> 2
                    else -> 1
                }
                val rb = when {
                    b.latencyMs > 0 -> 0
                    pingErrorLabel(b.latencyMs) != null -> 2
                    else -> 1
                }
                when {
                    ra != rb -> ra.compareTo(rb)
                    ra == 0 -> a.latencyMs.compareTo(b.latencyMs)
                    else -> 0
                }
            }
        }
    }
}

enum class ClientSpoofPreset(
    val id: String,
    val displayName: String,
    val userAgent: String,
    val appVersion: String
) {
    HAPP("happ", "Happ", "Happ/3.0.0/android", "3.0.0"),
    HIDDIFY("hiddify", "HiddifyNext", "HiddifyNext/2.5.7 (android) like ClashMeta v2ray sing-box", "2.5.7"),
    V2RAYNG("v2rayng", "v2rayNG", "v2rayNG/1.9.39", "1.9.39"),
    CLASH_META("clash", "ClashMeta", "ClashMetaForAndroid/2.11.5", "2.11.5"),
    SING_BOX("singbox", "sing-box (SFA)", "SFA/1.11.4 (1; sing-box 1.11.4; language en)", "1.11.4"),
    CUSTOM("custom", "Свой User-Agent", "", "1.0.0");

    companion object {
        fun fromId(id: String?): ClientSpoofPreset {
            if (id.isNullOrBlank()) return HAPP
            return entries.firstOrNull { it.id == id } ?: HAPP
        }
    }
}

data class SubscriptionItem(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var url: String,
    var lastUpdatedMs: Long = 0L,
    var nodeCount: Int = 0,
    var lastError: String? = null,
    var hwidEnabled: Boolean = true,
    var clientPreset: String = "",
    var customUserAgent: String = "",
    var customHwid: String = "",
    var uploadBytes: Long = -1L,
    var downloadBytes: Long = -1L,
    var totalBytes: Long = -1L,
    var expireTimestampSec: Long = -1L,
    var profileWebPageUrl: String? = null,
    var supportUrl: String? = null
)

object ProxyDisableCondition {
    const val FLAG_VPN = 1
    const val FLAG_MOBILE = 2
    const val FLAG_WIFI = 4
    const val MASK_ALL = FLAG_VPN or FLAG_MOBILE or FLAG_WIFI

    fun formatMask(mask: Int): String {
        val clean = mask and MASK_ALL
        if (clean == 0) return "Выкл."
        val parts = mutableListOf<String>()
        if ((clean and FLAG_VPN) != 0) parts.add("VPN")
        if ((clean and FLAG_WIFI) != 0) parts.add("Wi-Fi")
        if ((clean and FLAG_MOBILE) != 0) parts.add("Мобильная")
        return parts.joinToString(" · ")
    }
}

data class ExteraBoxState(
    var enabled: Boolean = false,
    var routePlugins: Boolean = true,
    var selectedNodeId: String? = null,
    var nodes: MutableList<ServerNode> = mutableListOf(),
    var subscriptions: MutableList<SubscriptionItem> = mutableListOf(),
    var deviceHwid: String = "",
    var defaultClientPreset: String = ClientSpoofPreset.HAPP.id,
    var defaultCustomUserAgent: String = "",
    var defaultHwidEnabled: Boolean = true,
    var autoFailover: Boolean = false,
    var disableOnSystemVpn: Boolean = true,
    var disableConditionMask: Int = ProxyDisableCondition.FLAG_VPN,
    var tgwsCustomRelays: List<String> = emptyList(),
    var tgwsRoute: String = "/apiws",
    var tgwsDisableBuiltinRelays: Boolean = false,
    var tgwsAllowDirectFallback: Boolean = true,
    var tgwsRotationSeed: Long = 0L,
    var proxyCalls: Boolean = false,
    var autoUpdateSubsIntervalHours: Int = 0,
    var autoUpdateSubsOnStartup: Boolean = false
)

data class NodeTechInfo(
    val protocol: String,
    val transport: String?,
    val mask: String?
)

object NodeMetaExtractor {
    private val cache = LruCache<String, NodeTechInfo>(2048)

    private fun JsonObject.optString(key: String): String? {
        val el = get(key) ?: return null
        return if (el.isJsonPrimitive) runCatching { el.asString }.getOrNull() else null
    }

    private fun JsonObject.optBoolean(key: String, default: Boolean): Boolean {
        val el = get(key) ?: return default
        return if (el.isJsonPrimitive) runCatching { el.asBoolean }.getOrDefault(default) else default
    }

    fun getTechInfo(node: ServerNode): NodeTechInfo {
        val cacheKey = "${node.id}:${node.rawJson.hashCode()}:${node.extraNodesJson?.hashCode() ?: 0}:${node.protocol}"
        cache.get(cacheKey)?.let { return it }

        val proto = node.protocol.uppercase(Locale.ROOT)
        if (node.isRawConfig || node.rawJson.isBlank()) {
            return NodeTechInfo(proto, null, if (node.isRawConfig) "JSON" else null).also {
                cache.put(cacheKey, it)
            }
        }

        var transport: String? = null
        var mask: String? = null

        try {
            val root = JsonParser.parseString(node.rawJson)
            if (root.isJsonObject) {
                val obj = root.asJsonObject

                // Transport detection (sing-box outbound "transport": { "type": "xhttp" | "ws" | "grpc" | ... })
                if (obj.has("transport") && obj.get("transport").isJsonObject) {
                    val tObj = obj.getAsJsonObject("transport")
                    val tType = tObj.optString("type")?.trim()
                    if (!tType.isNullOrBlank()) {
                        transport = tType.uppercase(Locale.ROOT)
                    }
                } else {
                    val net = obj.optString("network")?.trim()
                    if (!net.isNullOrBlank()) transport = net.uppercase(Locale.ROOT)
                }

                // Flow (e.g. xtls-rprx-vision) or protocol default transport
                if (transport == null) {
                    val flow = obj.optString("flow")?.trim()
                    transport = when {
                        !flow.isNullOrBlank() && flow.contains("vision", ignoreCase = true) -> "VISION"
                        proto in setOf("VLESS", "VMESS", "TROJAN") -> "TCP"
                        proto == "HYSTERIA2" || proto == "HY2" || proto == "TUIC" -> "QUIC"
                        proto == "MASQUE" -> "HTTP/3"
                        proto == "WIREGUARD" || proto == "AWG" -> "UDP"
                        else -> null
                    }
                }

                // Masquerading / Security detection (REALITY, ECH, TLS, SALAMANDER/OBFS, AWG/AWG2, MPORT, FRAG, DETOUR)
                if (obj.has("tls") && obj.get("tls").isJsonObject) {
                    val tls = obj.getAsJsonObject("tls")
                    val tlsEnabled = tls.optBoolean("enabled", true)
                    val realityEl = tls.get("reality")
                    val hasReality = realityEl != null && realityEl.isJsonObject &&
                        realityEl.asJsonObject.optBoolean("enabled", true)
                    val echEl = tls.get("ech")
                    val hasEch = echEl != null && echEl.isJsonObject &&
                        echEl.asJsonObject.optBoolean("enabled", true)
                    mask = when {
                        hasReality -> "REALITY"
                        tlsEnabled && hasEch -> "ECH"
                        tlsEnabled -> "TLS"
                        else -> null
                    }
                }
                if (mask == null && obj.has("obfs") && obj.get("obfs").isJsonObject) {
                    val obfsType = obj.getAsJsonObject("obfs").optString("type")?.trim()
                    mask = if (!obfsType.isNullOrBlank()) obfsType.uppercase(Locale.ROOT) else "OBFS"
                }
                val hasAwg2 = obj.has("s3") || obj.has("s4") ||
                    obj.has("i1") || obj.has("I1") ||
                    listOf("h1", "h2", "h3", "h4", "H1", "H2", "H3", "H4").any { k ->
                        obj.optString(k)?.contains('-') == true
                    }
                if (mask == null && (hasAwg2 || obj.has("jc") || obj.has("jmin") || obj.has("s1"))) {
                    mask = if (hasAwg2) "AWG2" else "AMNEZIA"
                }
                if (mask == null && obj.has("congestion_control")) {
                    mask = obj.optString("congestion_control")?.trim()?.uppercase(Locale.ROOT)
                }

                val extraBadges = mutableListOf<String>()
                if (hasAwg2 && mask != "AWG2") extraBadges.add("AWG2")
                if (obj.has("server_ports") || obj.has("mport") || obj.has("ports")) {
                    extraBadges.add("MPORT")
                }
                val hasFrag = obj.has("tls_fragment") || obj.has("fragment") ||
                    (obj.has("tls") && obj.get("tls").isJsonObject &&
                        (obj.getAsJsonObject("tls").has("fragment") || obj.getAsJsonObject("tls").has("tls_fragment")))
                if (hasFrag) extraBadges.add("FRAG")
                val detour = obj.optString("detour")?.trim() ?: obj.optString("dialerProxy")?.trim()
                if (!detour.isNullOrBlank() && !detour.equals("direct", ignoreCase = true)) {
                    extraBadges.add("DETOUR")
                } else if (!node.extraNodesJson.isNullOrBlank() && node.extraNodesJson!!.trim() != "[]") {
                    extraBadges.add("DETOUR")
                }
                if (extraBadges.isNotEmpty()) {
                    mask = if (mask.isNullOrBlank()) {
                        extraBadges.joinToString(" · ")
                    } else {
                        "$mask · ${extraBadges.joinToString(" · ")}"
                    }
                }
            }
        } catch (_: Throwable) {
        }

        val info = NodeTechInfo(proto, transport, mask)
        cache.put(cacheKey, info)
        return info
    }
}

object TrafficFormatter {
    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L)
        return when {
            b < 1024L -> "$b B"
            b < 1024L * 1024L -> String.format(Locale.US, "%.0f KB", b / 1024.0)
            b < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        val b = bytesPerSec.coerceAtLeast(0L)
        return when {
            b < 1024L -> "$b B/s"
            b < 1024L * 1024L -> String.format(Locale.US, "%.0f KB/s", b / 1024.0)
            else -> String.format(Locale.US, "%.1f MB/s", b / (1024.0 * 1024.0))
        }
    }
}
