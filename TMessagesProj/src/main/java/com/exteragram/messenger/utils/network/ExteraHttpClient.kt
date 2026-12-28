/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.utils.network

import com.exteragram.messenger.exterabox.ExteraBoxController
import okhttp3.Credentials
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

object ExteraHttpClient {
    private fun isLoopbackIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val nums = IntArray(4)
        for (i in 0..3) {
            val p = parts[i]
            if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return false
            val v = p.toIntOrNull() ?: return false
            if (v !in 0..255) return false
            nums[i] = v
        }
        return nums[0] == 127
    }

    private fun isLocalHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val norm = host.trim('[', ']').trimEnd('.')
        return isLoopbackIpv4(norm) ||
            "localhost".equals(norm, ignoreCase = true) ||
            "::1" == norm
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .proxySelector(object : ProxySelector() {
                override fun select(uri: URI?): List<Proxy> {
                    if (isLocalHost(uri?.host)) {
                        return listOf(Proxy.NO_PROXY)
                    }
                    val port = ExteraBoxController.getInstance().getPluginProxyPort()
                    return if (port in 1..65535) {
                        listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)))
                    } else {
                        listOf(Proxy.NO_PROXY)
                    }
                }

                override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
                    // Fallback handled by caller
                }
            })
            .proxyAuthenticator { _, response ->
                val port = ExteraBoxController.getInstance().getPluginProxyPort()
                val session = ExteraBoxController.getInstance().activeSession
                if (port <= 0 || session.port != port) return@proxyAuthenticator null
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
            .build()
    }
}
