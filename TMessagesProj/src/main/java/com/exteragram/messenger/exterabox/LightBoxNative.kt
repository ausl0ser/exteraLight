package com.exteragram.messenger.exterabox

/**
 * JNI-мост к нативному Rust-ядру LightBox (`liblightbox.so`).
 */
object LightBoxNative {

    private const val LIBRARY = "lightbox"

    @Volatile
    var isLoaded: Boolean = false
        private set

    @Volatile
    var loadError: String? = null
        private set

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (isLoaded) return true
        loadError = null
        return try {
            System.loadLibrary(LIBRARY)
            isLoaded = true
            true
        } catch (t: Throwable) {
            loadError = t.message ?: t.toString()
            false
        }
    }

    @JvmStatic
    external fun version(): String

    @JvmStatic
    external fun isRunning(): Boolean

    @JvmStatic
    external fun lastError(): String

    @JvmStatic
    external fun recentLogs(): String

    @JvmStatic
    external fun trafficStats(): LongArray

    @JvmStatic
    external fun start(configJson: String): Int

    @JvmStatic
    external fun stop()

    @JvmStatic
    external fun resetConnections()

    @JvmStatic
    external fun setSystemDns(dnsList: String)

    @JvmStatic
    external fun flushDns()

    @JvmStatic
    external fun parseInput(raw: String): String

    @JvmStatic
    external fun buildSingleNodeConfigWithAuth(
        nodeRawJson: String,
        kind: String,
        extraNodesJson: String,
        listenPort: Int,
        systemDnsIp: String,
        proxyUser: String,
        proxyPass: String
    ): String

    @JvmStatic
    external fun adaptRawConfigWithAuth(
        rawConfigJson: String,
        listenPort: Int,
        systemDnsIp: String,
        proxyUser: String,
        proxyPass: String
    ): String

    @JvmStatic
    external fun testNodesLatencyBatch(
        itemsJson: String,
        testUrl: String,
        timeoutMs: Int,
        systemDnsIp: String
    ): String
}
