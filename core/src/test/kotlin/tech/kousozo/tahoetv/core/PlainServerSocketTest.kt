package tech.kousozo.tahoetv.core

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertEquals

class PlainServerSocketTest {
    @Test fun `who calls is known by address, with no name to look up, and is heard and answered`() {
        PlainServerSocket().use { s ->
            s.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
            Socket("127.0.0.1", s.localPort).use { c ->
                s.accept().use { a ->
                    assertEquals("127.0.0.1/127.0.0.1", a.inetAddress.toString()) // "/127.0.0.1" would mean: name not known yet
                    assertEquals("127.0.0.1", a.inetAddress.hostAddress)
                    c.getOutputStream().write(7); assertEquals(7, a.getInputStream().read())
                    a.getOutputStream().write(8); assertEquals(8, c.getInputStream().read())
                }
            }
        }
    }
}
