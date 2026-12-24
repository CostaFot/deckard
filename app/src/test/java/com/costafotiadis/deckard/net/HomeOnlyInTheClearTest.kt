package com.costafotiadis.deckard.net

import io.mockk.every
import io.mockk.mockk
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy

class HomeOnlyInTheClearTest {

    private val answer = mockk<Response>()

    @Test
    fun `knows the addresses that only mean something at home`() {
        listOf("127.0.0.1", "10.0.2.2", "172.16.0.9", "192.168.1.20", "169.254.3.4", "::1", "fe80::1", "fd12:3456::1").forEach {
            assertTrue(it, InetAddress.getByName(it).isHome())
        }
        listOf("8.8.8.8", "172.32.0.1", "192.169.1.1", "100.64.0.1", "2001:4860:4860::8888", "::ffff:8.8.8.8").forEach {
            assertFalse(it, InetAddress.getByName(it).isHome())
        }
    }

    @Test
    fun `lets nothing out unencrypted, whatever the address is called`() {
        assertSame(answer, HomeOnlyInTheClear.intercept(going("http://my-computer/v1", to = "192.168.1.20")))
        assertThrows(UnprotectedAddressException::class.java) { HomeOnlyInTheClear.intercept(going("http://my-computer/v1", to = "93.184.215.14")) }
    }

    @Test
    fun `a proxy at home can lead anywhere`() {
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("192.168.1.1", 8080))

        assertThrows(UnprotectedAddressException::class.java) {
            HomeOnlyInTheClear.intercept(going("http://my-computer/v1", to = "192.168.1.1", by = proxy))
        }
    }

    @Test
    fun `what is encrypted can go anywhere`() {
        assertSame(answer, HomeOnlyInTheClear.intercept(going("https://api.example.com/v1", to = "93.184.215.14")))
    }

    private fun going(url: String, to: String, by: Proxy = Proxy.NO_PROXY) = mockk<Interceptor.Chain> {
        every { request() } returns Request.Builder().url(url).build()
        every { connection()!!.route().proxy } returns by
        every { connection()!!.route().socketAddress } returns InetSocketAddress(InetAddress.getByName(to), 80)
        every { proceed(any()) } returns answer
    }
}
