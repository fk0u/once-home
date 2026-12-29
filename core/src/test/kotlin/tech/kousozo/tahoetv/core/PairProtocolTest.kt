package tech.kousozo.tahoetv.core

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.json.JSONObject

/** The phone's side of pairing (#180) against a fake TV that follows the launcher's /pair/request, /pair/code and /pair/status
 *  contract, using the same [PairRequests] and [PairGuard] rules. */
class PairProtocolTest {
    private val reqs = PairRequests()
    private val guard = PairGuard()
    private var kind: String? = "digits"      // what the TV answers to a phone that can type; null = an older ONCE
    private var state: String? = null         // for a phone that is in: nothing to type
    private var auth: String? = null
    private val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/pair/request") { ex ->
            auth = ex.requestHeaders.getFirst("Authorization")
            val o = JSONObject(ex.requestBody.readBytes().decodeToString())
            state?.let { return@createContext answer(ex, 200, JSONObject().put("state", it)) }
            val r = reqs.request(ex.remoteAddress.address.hostAddress, o.optString("deviceName"))!!
            answer(ex, 200, JSONObject().put("id", r.id).put("expiresIn", 120).apply { if (o.optBoolean("code")) kind?.let { put("kind", it) } })
        }
        createContext("/pair/code") { ex ->
            val o = JSONObject(ex.requestBody.readBytes().decodeToString()); val id = o.optString("id")
            when {
                reqs.pending(id) == null -> answer(ex, 410, JSONObject().put("error", "over"))
                else -> when (guard.check(o.optString("code"))) {
                    PairGuard.Result.Ok -> { reqs.close(id); answer(ex, 200, JSONObject().put("token", "secret-token").put("id", "tv-1").put("name", "Ruang tamu").put("role", "owner")) }
                    PairGuard.Result.Wrong -> answer(ex, 403, JSONObject().put("error", "wrong"))
                    else -> { reqs.close(id); answer(ex, 410, JSONObject().put("error", "over")) }
                }
            }
        }
        createContext("/pair/status") { ex ->
            answer(ex, 200, when (val st = reqs.status(ex.requestURI.query.substringAfter("id="))) {
                is PairRequests.Status.Approved -> JSONObject().put("state", "approved").put("token", st.token).put("id", "tv-1").put("name", "ONCE").put("role", "owner")
                PairRequests.Status.Pending -> JSONObject().put("state", "pending")
                PairRequests.Status.Denied -> JSONObject().put("state", "denied")
                else -> JSONObject().put("state", "expired")
            })
        }
        start()
    }
    private val host = "127.0.0.1:${srv.address.port}"
    private fun answer(ex: HttpExchange, code: Int, o: JSONObject) { val b = o.toString().toByteArray(); ex.sendResponseHeaders(code, b.size.toLong()); ex.responseBody.use { it.write(b) } }
    @AfterTest fun off() = srv.stop(0)

    @Test fun theCodeOnTheTvLetsThePhoneInWithoutAnyoneAtTheTv() {
        val a = assertNotNull(TvLink.requestPair(host, "Pixel 10"))
        assertEquals(TvLink.Code.DIGITS, a.code)
        val right = guard.current()
        assertNull(TvLink.typeCode(host, a.id, if (right == "000000") "111111" else "000000")) // a typo: the same code still counts
        val r = assertNotNull(TvLink.typeCode(host, a.id, " $right "))
        assertEquals(listOf("secret-token", "tv-1", "Ruang tamu"), listOf(r.token, r.id, r.name))
        assertFailsWith<TvLink.CodeGone> { TvLink.typeCode(host, a.id, right) } // once
    }

    @Test fun guessingEndsTheRequest() {
        val a = TvLink.requestPair(host, "Pixel 10")!!
        repeat(4) { assertNull(TvLink.typeCode(host, a.id, "xxxxxx")) }
        assertFailsWith<TvLink.CodeGone> { TvLink.typeCode(host, a.id, "xxxxxx") }
        assertTrue(guard.locked() > 0)
        assertEquals("expired", TvLink.pairStatus(host, a.id))
    }

    @Test fun okOnTheTvDoesAsWell() {
        val a = TvLink.requestPair(host, "Pixel 10")!!
        assertEquals("pending", TvLink.pairStatus(host, a.id))
        reqs.approve(a.id, "secret-token")
        val res = TvLink.pairStatus(host, a.id)
        assertEquals("secret-token", (res as TvLink.PairResult).token)
        assertEquals("tv-1", res.id)
        assertEquals("expired", TvLink.pairStatus(host, a.id)) // handed out once
    }

    @Test fun anOlderTvOnlyTakesOk() { kind = null; assertEquals(TvLink.Code.NONE, TvLink.requestPair(host, "Pixel 10")!!.code) }

    @Test fun aPhoneThatIsInAsksForTheKeysOnly() {
        kind = "hex"
        assertEquals(TvLink.Code.HEX, TvLink.requestPair(host, "Pixel 10", token = "mine")!!.code)
        assertEquals("Bearer mine", auth)
        state = "ready"; assertNull(TvLink.requestPair(host, "Pixel 10", token = "mine"))
    }

    @Test fun aTvThatIsOffSaysSo() { off(); assertEquals(I18n.get("en", "pair.unreachable"), assertFailsWith<IOException> { TvLink.requestPair(host, "Pixel 10", "en") }.message) }
}
