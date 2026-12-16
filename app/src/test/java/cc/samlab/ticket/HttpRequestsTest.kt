package cc.samlab.ticket

import cc.samlab.ticket.network.awaitText

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpRequestsTest {
    private val request = Request.Builder().url("https://example.invalid/").build()

    private fun client(code: Int) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("fixture")
                .body("时刻表".toResponseBody())
                .build()
        }
        .build()

    @Test
    fun readsSuccessfulBodyAndReportsHttpStatus() = runBlocking {
        assertEquals("时刻表", client(200).awaitText(request))
        val failure = runCatching { client(503).awaitText(request) }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals("HTTP 503", failure?.message)
    }

    @Test
    fun cancellingTheCoroutineCancelsTheCall() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        lateinit var call: Call
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                call = chain.call()
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                throw IOException("Cancelled")
            }
            .build()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { client.awaitText(request) }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            job.cancelAndJoin()
            assertTrue(call.isCanceled())
        } finally {
            release.countDown()
        }
    }
}
