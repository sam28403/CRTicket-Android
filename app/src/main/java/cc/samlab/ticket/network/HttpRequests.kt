package cc.samlab.ticket.network

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal fun newHttpClientBuilder(): OkHttpClient.Builder =
    OkHttpClient.Builder()
        .addInterceptor(NetworkFeatures.interceptor)
        .eventListenerFactory(NetworkFeatures.events)

internal suspend fun OkHttpClient.awaitText(request: Request): String = suspendCancellableCoroutine { task ->
    val call = newCall(request)
    task.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (task.isActive) task.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            response.use {
                try {
                    if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                    val body = it.body.string()
                    if (task.isActive) task.resume(body)
                } catch (error: Exception) {
                    if (task.isActive) task.resumeWithException(error)
                }
            }
        }
    })
}
