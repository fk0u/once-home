package tech.kousozo.tahoetv.core

import java.net.Inet6Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** A server socket whose callers already carry a name: their own address. The TV's web server asks for the name of whoever calls before
 *  it reads a word; on a home network whose router does not answer that, every request took over 4 s and phones did not find the TV. */
class PlainServerSocket : ServerSocket() {
    override fun accept(): Socket = Caller().also { implAccept(it) }

    private class Caller : Socket() {
        override fun getInetAddress(): InetAddress? = super.getInetAddress()?.let { a ->
            if (a is Inet6Address) Inet6Address.getByAddress(a.hostAddress, a.address, a.scopeId) else InetAddress.getByAddress(a.hostAddress, a.address)
        }
    }
}
