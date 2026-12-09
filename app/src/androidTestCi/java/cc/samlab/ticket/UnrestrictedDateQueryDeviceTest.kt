package cc.samlab.ticket

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cc.samlab.ticket.monitor.TicketMonitorConfig
import cc.samlab.ticket.network.PhoneHttp
import cc.samlab.ticket.ui.settings.DEVELOPER_OPTIONS_PREFERENCES
import cc.samlab.ticket.ui.settings.UNRESTRICTED_DATE_SELECTION
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicReference
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UnrestrictedDateQueryDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun onlineTrainQueryAndMonitorConfigKeepTheSelectedDate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences(DEVELOPER_OPTIONS_PREFERENCES, 0)
        val original = preferences.all
        val today = LocalDate.now(ZoneId.of("Asia/Shanghai"))
        val date = today.plusYears(3).toString()
        val payload = JSONObject().put("from", "VNP").put("to", "AOH").put("date", date)
        preferences.edit().putBoolean(UNRESTRICTED_DATE_SELECTION, true)
            .putBoolean("networkEnabled", true)
            .putBoolean("lltAutoUpdate", false)
            .commit()
        var fixture: TabletPageFixture? = null
        try {
            val page = TabletPageFixture(compose)
            fixture = page
            val requestedDate = recordTrainQuery(page.activity)
            page.navigate("/train?train=G1&date=$date&source=online")
            compose.waitUntil(30_000) { requestedDate.get() == date }
            assertEquals("true", page.evaluate("location.hash.includes('date=$date')"))
            assertEquals(date, TicketMonitorConfig.parse(payload.toString(), context).date)

            val historical = today.minusDays(5).toString()
            page.navigate("/train?train=G1&date=$historical&source=online")
            compose.waitUntil(30_000) { requestedDate.get() == historical }
            compose.waitUntil(30_000) {
                compose.onAllNodesWithTag("train-query-summary").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals("true", page.evaluate("location.hash.includes('date=$historical')"))
            assertEquals("false", page.evaluate("location.hash.includes('source=llt')"))

            preferences.edit().putBoolean(UNRESTRICTED_DATE_SELECTION, false).commit()
            assertTrue(runCatching { TicketMonitorConfig.parse(payload.toString(), context) }.isFailure)
        } finally {
            val restore = preferences.edit()
            for (key in listOf(UNRESTRICTED_DATE_SELECTION, "networkEnabled", "lltAutoUpdate")) {
                val value = original[key] as? Boolean
                if (value == null) restore.remove(key) else restore.putBoolean(key, value)
            }
            restore.commit()
            fixture?.close()
        }
    }

    private fun recordTrainQuery(activity: MainActivity): AtomicReference<String?> {
        val date = AtomicReference<String?>()
        val delegate = MainActivity::class.java.getDeclaredField("phoneHttp\$delegate").apply {
            isAccessible = true
        }
        val http = (delegate.get(activity) as Lazy<*>).value as PhoneHttp
        val client = PhoneHttp::class.java.getDeclaredField("client").apply { isAccessible = true }
        val original = client.get(http) as OkHttpClient
        client.set(http, original.newBuilder().addInterceptor { chain ->
            val request = chain.request()
            val url = request.url
            val body = when (url.encodedPath) {
                "/search/v1/train/search" -> """{"data":[{"train_no":"fixture","station_train_code":"G1",
                    "from_station":"北京南","to_station":"上海虹桥"}]}"""
                "/otn/queryTrainInfo/query" -> """{"status":false}"""
                "/otn/czxx/queryByTrainNo" -> {
                    date.set(url.queryParameter("depart_date"))
                    """{"data":{"data":[{"station_name":"北京南","start_time":"08:00"},
                        {"station_name":"上海虹桥","arrive_time":"12:30"}]}}"""
                }
                "/wxxcx/wechat/main/travelServiceQrcodeTrainInfo" -> {
                    val form = request.body as FormBody
                    val fields = (0 until form.size).associate { form.name(it) to form.value(it) }
                    val compact = fields.getValue("startDay")
                    val historical = LocalDate.parse(compact, DateTimeFormatter.BASIC_ISO_DATE)
                    assertEquals("G1", fields["trainCode"])
                    assertEquals("POST", request.method)
                    date.set(historical.toString())
                    """{"status":true,"data":{"startTrainDate":"$compact","startTrainCode":"G1",
                        "trainDetail":{"stationTrainCodeAll":"G1","stopTime":[
                        {"stationName":"北京南","stationTrainCode":"G1","stationNo":"01","startTime":"0630"},
                        {"stationName":"上海虹桥","stationTrainCode":"G1","stationNo":"02","arriveTime":"1200"}]}}}"""
                }
                else -> return@addInterceptor chain.proceed(request)
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build())
        return date
    }
}
