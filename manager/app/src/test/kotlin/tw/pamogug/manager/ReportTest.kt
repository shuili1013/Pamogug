package tw.pamogug.manager

import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tw.pamogug.manager.report.Answer
import tw.pamogug.manager.report.Report
import tw.pamogug.manager.report.ReportDesk
import tw.pamogug.manager.report.ReportType
import tw.pamogug.manager.report.speeds
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportTest {
    private val report = Report("id", "tw-27q2c4ae", ReportType.LIMIT, null, null, null, false, emptyList(), 60, 40, null, emptyList(), "2026-12-30", "", null, "3.0.0")

    private class Server(url: URL, val code: Int, val says: String) : HttpURLConnection(url) {
        val got = ByteArrayOutputStream()
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getOutputStream() = got
        override fun getResponseCode() = if (code == 0) throw IOException("No network") else code
        override fun getErrorStream() = says.byteInputStream()
    }

    private fun answer(code: Int, says: String = "") = ReportDesk("https://reports.example/") { Server(it, code, says) }.send(report)

    @Test fun `it sends what was filled in, and nothing about a place that was not asked for`() {
        lateinit var server: Server
        val desk = ReportDesk("https://reports.example/") { Server(it, 201, "").also { made -> server = made } }
        assertEquals(Answer.Done, desk.send(report))
        assertEquals("https://reports.example/v1/reports", server.url.toString())
        assertEquals("POST", server.requestMethod)
        val sent = JSONObject(server.got.toString())
        assertEquals("limit", sent.getString("type"))
        assertEquals(60, sent.getInt("limit"))
        assertTrue(sent.has("lat") && sent.isNull("lat") && sent.isNull("lng") && sent.isNull("accuracy"))
        assertEquals(Answer.Done, desk.takeBack("id"))
        assertEquals("DELETE https://reports.example/v1/reports/id", "${server.requestMethod} ${server.url}")
    }

    @Test fun `it says whether the server said no or nobody answered`() {
        assertEquals(Answer.Refused("often"), answer(429, """{"error":"often"}"""))
        assertEquals(Answer.Refused("full"), answer(503, """{"error":"full"}"""))
        assertEquals(Answer.Lost, answer(0))
        assertEquals(Answer.Lost, answer(500, "x"))
        // The sign-in page of a hotel's network.
        assertEquals(Answer.Lost, answer(302))
        assertEquals(Answer.Lost, answer(403, "<html>"))
    }

    @Test fun `without a server nothing offers to report`() {
        assertFalse(ReportDesk("").open)
        assertTrue(ReportDesk("https://reports.example/").open)
    }

    @Test fun `limits as the server takes them`() {
        assertTrue(speeds(60, 40, null) && speeds(60, null, "slow") && speeds(null, null, null))
        assertFalse(speeds(40, 60, null) || speeds(62, null, null) || speeds(130, null, null) || speeds(null, 40, null) || speeds(60, 40, "fast"))
    }
}
