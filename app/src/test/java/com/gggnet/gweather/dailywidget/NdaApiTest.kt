package com.gggnet.gweather.dailywidget

import com.gggnet.gweather.dailywidget.data.*
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class NdaApiTest {
    private val day = "2026-12-21"
    private val config = NdaConfig(NdaEnvironment.Dev, "Bộ phận & A", "user+test", UUID.randomUUID().toString())
    private val times = """{"date":"$day","checkIn":"${day}T01:30:00Z","checkOut":"2026-12-22T00:15:00Z","isLate":false}"""
    private val tickets = """{"totalCount":3000000000,"items":[{"id":9,"code":" TK-1 ","title":"Việc","dueDate":null}]}"""

    private fun repos(profile: NdaConfig = config, handler: (Request) -> Pair<Int, String>): DailyRepositories {
        val http = InternalApis.client.newBuilder().addInterceptor {
            val (code, body) = handler(it.request())
            Response.Builder().request(it.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("test").body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return InternalApis.repositories(profile, day, http)
    }

    @Test fun legacyProductionAndSavedCustomServerRouteBothRequests() = runBlocking {
        val legacy = dailyJson.decodeFromString<NdaConfig>(
            """{"environment":"Production","tenant":"Test","username":"demo","key":"${config.key}"}""")
        assertEquals("https://api.gggnda.tech/", legacy.baseUrl)
        val previous = NdaConfig(legacy.environment, legacy.tenant, legacy.username, legacy.key,
            "https://admin.gggnda.tech/")
        assertEquals(legacy.baseUrl, previous.baseUrl)
        val custom = NdaConfig(legacy.environment, legacy.tenant, legacy.username, legacy.key,
            NdaConfig.normalizeEndpoint(" NDA.example.org:8443/Team "))
        val restored = dailyJson.decodeFromString<NdaConfig>(dailyJson.encodeToString(custom))
        assertEquals("https://nda.example.org:8443/Team/", restored.baseUrl)
        for (profile in listOf(legacy, restored)) {
            val urls = mutableListOf<String>()
            repos(profile) {
                urls.add(it.url.toString().substringBefore('?'))
                200 to if (it.url.encodedPath.endsWith("attendance")) times else tickets
            }.refresh(DailyData(), day)
            assertEquals(listOf("attendance", "tickets/pending").map { profile.baseUrl + "api/widgets/" + it }, urls)
        }
    }

    @Test fun rejectsAmbiguousOrInsecureServers() {
        assertEquals(NdaEnvironment.Production.url, NdaConfig.normalizeEndpoint("HTTPS://API.GGGNDA.TECH:443/"))
        for (invalid in listOf("", "http://nda.example", "user@nda.example", "nda.example?x=1",
            "https://nda.example#test", "nda.example:99999", "nda.example/../a", "nda.example/%2f",
            "nda.example//api", "nda.example\\other.example", "bad host.example")) {
            assertNull(invalid, NdaConfig.normalizeEndpoint(invalid))
        }
    }

    @Test fun htmlIsNotAcceptedAsWorkData() = runBlocking {
        val data = repos { 200 to "<html>NDA</html>" }.refresh(DailyData(), day)
        assertEquals(mapOf("attendance" to -1, "tickets" to -1), data.errors)
        assertTrue(ndaError(-1).contains("API NDA"))
    }

    @Test fun requestContractAndMapping() = runBlocking {
        val calls = mutableListOf<Request>()
        val result = repos {
            calls.add(it)
            200 to if (it.url.encodedPath.endsWith("attendance")) times else tickets
        }.refresh(DailyData(), day)
        assertEquals(2, calls.size)
        calls.forEach {
            assertEquals("GET", it.method)
            assertTrue(it.url.isHttps)
            assertEquals("api-dev.anhnd.me", it.url.host)
            assertEquals(listOf(config.tenant), it.url.queryParameterValues("tenant"))
            assertEquals(listOf(config.username), it.url.queryParameterValues("username"))
            assertTrue(it.headers("X-Api-Key") == listOf(config.key))
            assertNull(it.header("Authorization"))
            assertFalse(it.url.toString().contains(config.key))
        }
        assertEquals("/api/widgets/attendance", calls.first().url.encodedPath)
        assertEquals(day, calls.first().url.queryParameter("date"))
        assertEquals("/api/widgets/tickets/pending", calls.last().url.encodedPath)
        assertEquals("20", calls.last().url.queryParameter("maxResultCount"))
        assertEquals("0", calls.last().url.queryParameter("skipCount"))
        assertEquals(AttendanceData("08:30", "07:15", "Đúng giờ", false), result.attendance)
        assertEquals(WorkTicketData(3000000000L, "TK-1", "Việc"), result.tickets)
    }

    @Test fun midnightNullHolidayAndLeave() {
        assertEquals(day, attendanceDay(Instant.parse("2026-12-20T17:00:00Z")))
        fun parse(extra: String) = dailyJson.decodeFromString<AttendanceResponse>(
            """{"date":"$day","checkIn":null,"checkOut":null,"isLate":null,$extra}"""
        ).display(day)
        assertEquals("", parse(""""isAbsent":null""").status)
        assertEquals("Ngày nghỉ", parse(""""holiday":{"type":2}""").status)
        assertEquals("Nghỉ phép", parse(""""approvedLeave":[{"dayPart":0}]""").status)
        assertEquals("Đi muộn", AttendanceResponse(day, "Asia/Ho_Chi_Minh", null, null, isLate = true).display(day).status)
        assertEquals(WorkTicketData(0, null, null), TicketPage(0, emptyList()).display())
        assertEquals("#9", TicketPage(1, listOf(PendingTicket(9))).display().ticketId)
    }

    @Test fun holidayNameFallbackAndPunches() {
        fun holiday(json: String) = dailyJson.decodeFromString<AttendanceResponse>(
            """{"date":"$day","checkIn":"${day}T01:30:00Z","checkOut":null,"holiday":$json}"""
        ).display(day)
        val worked = holiday("""{"name":"  Quốc khánh  ","type":2}""")
        assertEquals("Quốc khánh", worked.detail)
        assertEquals("08:30", worked.checkIn)
        assertTrue(worked.hasHours)
        assertEquals("Nghỉ cuối tuần", holiday("""{"name":" ","type":1}""").detail)
    }

    @Test fun approvedLeaveUsesLocalTimesAndDayParts() {
        fun leave(vararg entries: Leave) = AttendanceResponse(day, checkIn = null, checkOut = null,
            approvedLeave = entries.toList()).display(day)
        assertEquals("Nghỉ cả ngày", leave(Leave(0)).detail)
        assertEquals("Nghỉ cả ngày", leave(Leave(2), Leave(1)).detail)
        assertEquals("Nghỉ buổi sáng", leave(Leave(1)).detail)
        assertEquals("Nghỉ buổi chiều", leave(Leave(2)).detail)
        assertEquals("Nghỉ 09:15–10:30", leave(Leave(3, "09:15:00.500", "10:30:00")).detail)
        assertEquals("Nghỉ theo giờ", leave(Leave(3, "bad", null)).detail)
    }

    @Test fun emptyAttendanceAndOldCacheAreSafe() {
        val empty = AttendanceResponse(day, checkIn = null, checkOut = null).display(day)
        assertFalse(empty.hasHours)
        assertTrue(empty.status.isEmpty())
        assertNull(empty.detail)
        assertEquals(empty, dailyJson.decodeFromString<AttendanceData>(
            """{"checkIn":null,"checkOut":null,"status":"","late":false}"""))
        val late = AttendanceResponse(day, checkIn = "${day}T02:00:00Z", checkOut = null, isLate = true).display(day)
        assertTrue(late.late)
        assertTrue(late.hasHours)
    }

    @Test fun rejectedAccessClearsBothSourcesWithoutParsingErrorBody() = runBlocking {
        val previous = DailyData(AttendanceData(null, null, "", false), WorkTicketData(2, null, null), day)
        for (status in listOf(401, 403)) {
            val result = repos { if (it.url.encodedPath.endsWith("attendance")) status to "" else 200 to tickets }
                .refresh(previous, day)
            assertNull(result.attendance)
            assertNull(result.tickets)
            assertEquals(status, result.errors["attendance"])
        }
    }

    @Test fun onlyTemporaryFailuresReuseCacheAndRetry() = runBlocking {
        val previous = DailyData(tickets = WorkTicketData(2, null, null))
        val result = repos { if (it.url.encodedPath.endsWith("attendance")) 404 to "" else 502 to "html" }
            .refresh(previous, day)
        assertNull(result.attendance)
        assertEquals(previous.tickets, result.tickets)
        val retried = repos { 200 to tickets }.refresh(result, day, retryOnly = true)
        assertEquals(mapOf("attendance" to 404), retried.errors)
        assertEquals(3000000000L, retried.tickets?.openCount)
    }

    @Test fun invalidKeysAndRedirects() {
        assertFalse(NdaConfig.validKey("a".repeat(31)))
        assertFalse(NdaConfig.validKey("a".repeat(513)))
        assertTrue(NdaConfig.validKey("a".repeat(512)))
        assertFalse(InternalApis.client.followRedirects)
    }
}
