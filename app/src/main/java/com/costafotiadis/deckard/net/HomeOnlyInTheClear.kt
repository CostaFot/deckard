package com.costafotiadis.deckard.net

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy

/**
 * Lets a request go out unencrypted to a computer on the phone's own network, and to nobody else.
 *
 * Android can only allow that by name, or for every address there is, so the app allows every one
 * (`network_security_config.xml`) and it is settled here. It goes by where the connection leads and not by
 * what the address says, since a name can lead anywhere. For that it has to be a network interceptor: by then
 * there is a connection, and nothing has been sent over it.
 */
internal object HomeOnlyInTheClear : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val route = checkNotNull(chain.connection()) { "This has to be a network interceptor" }.route()
        val isHome = route.proxy.type() == Proxy.Type.DIRECT && route.socketAddress.address.isHome()
        if (!chain.request().isHttps && !isHome) throw UnprotectedAddressException()
        return chain.proceed(chain.request())
    }
}

/** Thrown in place of a request that anybody between here and there could have read. */
class UnprotectedAddressException : IOException("Not encrypted, and not on this network")

/** Whether this is an address that only means something on the network the phone is on, or the phone itself. */
internal fun InetAddress.isHome(): Boolean = isLoopbackAddress || isSiteLocalAddress || isLinkLocalAddress ||
    this is Inet6Address && address.first().toInt() and UNIQUE_LOCAL_MASK == UNIQUE_LOCAL

/** `fc00::/7`, what IPv6 has in place of 192.168 and the like. Java knows only the range that came before it. */
private const val UNIQUE_LOCAL = 0xfc
private const val UNIQUE_LOCAL_MASK = 0xfe
