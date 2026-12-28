package com.exteragram.messenger.exterabox

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken

/**
 * Тонкая обёртка совместимости для `ExteraBoxController` поверх `LightBoxNative` (`liblightbox.so`).
 */
object Exterabox {

    data class ProbeItem(
        val key: String,
        val nodeRawJson: String,
        val kind: String,
        val extraNodesJson: String
    )

    private val gson = Gson()

    private fun ensureLoadedOrThrow() {
        if (!LightBoxNative.ensureLoaded()) {
            throw IllegalStateException("Не удалось загрузить liblightbox.so: ${LightBoxNative.loadError ?: "unknown"}")
        }
    }

    fun coreVersion(): String {
        return if (LightBoxNative.ensureLoaded()) {
            runCatching { LightBoxNative.version() }.getOrDefault("unavailable")
        } else {
            "unavailable"
        }
    }

    fun isRunning(): Boolean {
        return LightBoxNative.isLoaded && runCatching { LightBoxNative.isRunning() }.getOrDefault(false)
    }

    fun trafficStats(): Pair<Long, Long> {
        if (!LightBoxNative.isLoaded) return 0L to 0L
        return runCatching {
            val arr = LightBoxNative.trafficStats()
            if (arr.size >= 2) arr[0].coerceAtLeast(0L) to arr[1].coerceAtLeast(0L) else 0L to 0L
        }.getOrDefault(0L to 0L)
    }

    fun start(configJson: String) {
        ensureLoadedOrThrow()
        val rc = LightBoxNative.start(configJson)
        if (rc != 0) {
            val err = runCatching { LightBoxNative.lastError() }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "lightbox start failed"
            throw IllegalStateException(err)
        }
    }

    fun stop() {
        if (LightBoxNative.isLoaded) {
            runCatching { LightBoxNative.stop() }
        }
    }

    fun resetConnections() {
        if (LightBoxNative.isLoaded) {
            runCatching { LightBoxNative.resetConnections() }
        }
    }

    fun setSystemDns(dnsList: String) {
        if (!LightBoxNative.ensureLoaded()) return
        try {
            LightBoxNative.setSystemDns(dnsList)
        } catch (_: UnsatisfiedLinkError) {
        } catch (_: Throwable) {
        }
    }

    fun flushDns() {
        if (!LightBoxNative.ensureLoaded()) return
        try {
            LightBoxNative.flushDns()
        } catch (_: UnsatisfiedLinkError) {
        } catch (_: Throwable) {
        }
    }

    fun parseInput(raw: String): String {
        ensureLoadedOrThrow()
        return LightBoxNative.parseInput(raw)
    }

    fun buildSingleNodeConfigWithAuth(
        nodeRawJson: String,
        kind: String,
        extraNodesJsonArray: String,
        listenPort: Int,
        systemDnsIp: String,
        proxyUser: String,
        proxyPass: String
    ): String {
        ensureLoadedOrThrow()
        return LightBoxNative.buildSingleNodeConfigWithAuth(
            nodeRawJson,
            kind,
            extraNodesJsonArray,
            listenPort,
            systemDnsIp,
            proxyUser,
            proxyPass
        )
    }

    fun adaptRawConfigWithAuth(
        rawConfigJson: String,
        listenPort: Int,
        systemDnsIp: String,
        proxyUser: String,
        proxyPass: String
    ): String {
        ensureLoadedOrThrow()
        return LightBoxNative.adaptRawConfigWithAuth(
            rawConfigJson,
            listenPort,
            systemDnsIp,
            proxyUser,
            proxyPass
        )
    }

    fun testNodeLatency(
        nodeRawJson: String,
        kind: String,
        extraNodesJsonArray: String,
        testUrl: String,
        timeoutMs: Int,
        systemDnsIp: String
    ): Int {
        val map = testNodesLatencyBatch(
            items = listOf(ProbeItem("single", nodeRawJson, kind, extraNodesJsonArray)),
            testUrl = testUrl,
            timeoutMs = timeoutMs,
            systemDnsIp = systemDnsIp
        )
        return map["single"] ?: -1
    }

    fun testNodesLatencyBatch(
        items: List<ProbeItem>,
        testUrl: String,
        timeoutMs: Int,
        systemDnsIp: String
    ): Map<String, Int> {
        if (items.isEmpty()) return emptyMap()
        ensureLoadedOrThrow()
        val itemsJson = gson.toJson(items)
        val rawMapJson = LightBoxNative.testNodesLatencyBatch(itemsJson, testUrl, timeoutMs, systemDnsIp)
        val obj = runCatching { JsonParser.parseString(rawMapJson).asJsonObject }.getOrNull() ?: return emptyMap()
        val out = HashMap<String, Int>(obj.size())
        for ((k, v) in obj.entrySet()) {
            if (v.isJsonPrimitive) {
                out[k] = runCatching { v.asInt }.getOrDefault(-1)
            }
        }
        return out
    }
}
