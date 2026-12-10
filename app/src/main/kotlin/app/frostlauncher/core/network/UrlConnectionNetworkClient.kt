package app.frostlauncher.core.network

import coil3.network.NetworkClient
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.buffer
import okio.source

/**
 * Downloads Coil's images with the platform's [HttpURLConnection], so the app doesn't ship a
 * second HTTP stack (OkHttp) just for artwork. Matches what Coil's OkHttp client did by default:
 * 10 second timeouts, and up to 20 redirects including between http and https, which
 * [HttpURLConnection] won't follow on its own.
 */
internal class UrlConnectionNetworkClient(private val timeoutMillis: Int = TIMEOUT_MILLIS) :
    NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (response: NetworkResponse) -> T,
    ): T {
        val body = request.body?.let { requestBody ->
            Buffer().also { requestBody.writeTo(it) }.readByteArray()
        }
        return withContext(Dispatchers.IO) {
            // Blocking reads ignore coroutine cancellation; dropping the connection ends them.
            val open = AtomicReference<HttpURLConnection?>(null)
            val canceller = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    open.getAndSet(null)?.disconnect()
                }
            }
            try {
                val (connection, requestMillis) = connect(request, body, open::set)
                val stream = connection.bodyStream()
                val response = NetworkResponse(
                    code = connection.responseCode,
                    requestMillis = requestMillis,
                    responseMillis = System.currentTimeMillis(),
                    headers = connection.networkHeaders(),
                    body = stream?.let { NetworkResponseBody(it.source().buffer()) },
                    delegate = connection,
                )
                stream.use { block(response) }
            } catch (e: IOException) {
                // A cancelled load fails here when its connection is dropped: report the
                // cancellation, not a network error.
                ensureActive()
                throw e
            } finally {
                // Finished normally: leave the connection open so it can be reused.
                open.set(null)
                canceller.cancel()
            }
        }
    }

    /** Sends [request], following redirects; returns the final connection and when it was sent. */
    private fun connect(
        request: NetworkRequest,
        body: ByteArray?,
        onOpen: (HttpURLConnection) -> Unit,
    ): Pair<HttpURLConnection, Long> {
        var url = URL(request.url)
        var method = request.method
        var redirects = 0
        while (true) {
            val requestMillis = System.currentTimeMillis()
            val connection = open(url, method, request.headers, body)
            onOpen(connection)
            val code = connection.responseCode
            val next = if (code in REDIRECT_CODES && redirects < MAX_REDIRECTS) {
                connection.getHeaderField("Location")?.let { resolve(url, it) }
            } else {
                null
            }
            // Not a redirect we can follow: Coil gets this response as it is.
            if (next == null) return connection to requestMillis
            redirects++
            url = next
            // Like OkHttp: 307 and 308 keep the method; the others become GET.
            if (code != HTTP_TEMPORARY_REDIRECT && code != HTTP_PERMANENT_REDIRECT) method = "GET"
            connection.drain()
        }
    }

    private fun resolve(base: URL, location: String): URL? = try {
        URL(base, location).takeIf { it.protocol == "http" || it.protocol == "https" }
    } catch (e: MalformedURLException) {
        null
    }

    private fun open(
        url: URL,
        method: String,
        headers: NetworkHeaders,
        body: ByteArray?,
    ): HttpURLConnection {
        val connection = url.openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = timeoutMillis
        connection.readTimeout = timeoutMillis
        connection.requestMethod = method
        headers.asMap().forEach { (name, values) ->
            values.forEach { connection.addRequestProperty(name, it) }
        }
        if (body != null && method != "GET" && method != "HEAD") {
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
        }
        return connection
    }

    private fun HttpURLConnection.bodyStream(): InputStream? = try {
        inputStream
    } catch (e: IOException) {
        // Error responses (404 and so on) come through errorStream instead.
        errorStream
    }

    private fun HttpURLConnection.networkHeaders(): NetworkHeaders {
        val builder = NetworkHeaders.Builder()
        headerFields.forEach { (name, values) ->
            // The status line is listed under a null name.
            if (name != null) values.forEach { builder.add(name, it) }
        }
        return builder.build()
    }

    /** Reads and closes a redirect's body so its connection can be reused. */
    private fun HttpURLConnection.drain() {
        try {
            bodyStream()?.use { stream ->
                val buffer = ByteArray(DRAIN_BUFFER_BYTES)
                var read: Int
                do {
                    read = stream.read(buffer)
                } while (read != -1)
            }
        } catch (e: IOException) {
            disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 10_000
        const val MAX_REDIRECTS = 20
        const val DRAIN_BUFFER_BYTES = 8 * 1024
        const val HTTP_TEMPORARY_REDIRECT = 307
        const val HTTP_PERMANENT_REDIRECT = 308
        val REDIRECT_CODES = setOf(
            HttpURLConnection.HTTP_MULT_CHOICE,
            HttpURLConnection.HTTP_MOVED_PERM,
            HttpURLConnection.HTTP_MOVED_TEMP,
            HttpURLConnection.HTTP_SEE_OTHER,
            HTTP_TEMPORARY_REDIRECT,
            HTTP_PERMANENT_REDIRECT,
        )
    }
}
