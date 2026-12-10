package app.frostlauncher.core.network

import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import com.google.common.truth.Truth.assertThat
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Test

class UrlConnectionNetworkClientTest {

    private lateinit var server: TinyServer
    private val client = UrlConnectionNetworkClient(timeoutMillis = 30_000)

    @Before
    fun setUp() {
        server = TinyServer()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun ok_returnsCodeHeadersAndBody() = runBlocking {
        server.route("/a.png") { "HTTP/1.1 200 OK\r\nCache-Control: max-age=60\r\n" to "image" }
        val request = NetworkRequest(
            url = server.url("/a.png"),
            headers = NetworkHeaders.Builder().set("X-Test", "yes").build(),
        )

        val (response, body) = client.executeRequest(request) { it to it.readBody() }

        assertThat(response.code).isEqualTo(200)
        assertThat(response.headers["Cache-Control"]).isEqualTo("max-age=60")
        assertThat(body).isEqualTo("image")
        assertThat(server.requests.single()).contains("x-test: yes")
        assertThat(response.responseMillis).isAtLeast(response.requestMillis)
    }

    @Test
    fun notFound_passesTheErrorResponseOn() = runBlocking {
        server.route("/gone.png") { "HTTP/1.1 404 Not Found\r\n" to "missing" }

        val (code, body) = client.executeRequest(NetworkRequest(server.url("/gone.png"))) {
            it.code to it.readBody()
        }

        assertThat(code).isEqualTo(404)
        assertThat(body).isEqualTo("missing")
    }

    @Test
    fun redirect_isFollowed() = runBlocking {
        server.route("/old.png") { "HTTP/1.1 302 Found\r\nLocation: /new.png\r\n" to "" }
        server.route("/new.png") { "HTTP/1.1 200 OK\r\n" to "moved" }

        val (code, body) = client.executeRequest(NetworkRequest(server.url("/old.png"))) {
            it.code to it.readBody()
        }

        assertThat(code).isEqualTo(200)
        assertThat(body).isEqualTo("moved")
        assertThat(server.requests.map { it.lineSequence().first() })
            .containsExactly("GET /old.png HTTP/1.1", "GET /new.png HTTP/1.1")
            .inOrder()
    }

    @Test
    fun redirectLoop_stopsAndReturnsTheRedirect() = runBlocking {
        server.route("/loop.png") { "HTTP/1.1 302 Found\r\nLocation: /loop.png\r\n" to "" }

        val code = client.executeRequest(NetworkRequest(server.url("/loop.png"))) { it.code }

        assertThat(code).isEqualTo(302)
        // The first request plus 20 redirects, like OkHttp.
        assertThat(server.requests).hasSize(21)
    }

    @Test
    fun redirectToAnotherScheme_isNotFollowed() = runBlocking {
        server.route("/ftp.png") {
            "HTTP/1.1 301 Moved\r\nLocation: ftp://example.test/a\r\n" to ""
        }

        val code = client.executeRequest(NetworkRequest(server.url("/ftp.png"))) { it.code }

        assertThat(code).isEqualTo(301)
    }

    @Test
    fun cancelling_endsABlockedDownload() = runBlocking {
        val stalled = CompletableDeferred<Unit>()
        server.route("/slow.png") {
            stalled.complete(Unit)
            Thread.sleep(20_000)
            "HTTP/1.1 200 OK\r\n" to "late"
        }

        val load = async(Dispatchers.Default) {
            client.executeRequest(NetworkRequest(server.url("/slow.png"))) { it.code }
        }
        stalled.await()
        // Well under the 30 second read timeout: the connection is dropped, not waited out.
        withTimeout(5_000) { load.cancelAndJoin() }

        assertThat(load.isCancelled).isTrue()
    }

    private suspend fun NetworkResponse.readBody(): String {
        val buffer = Buffer()
        body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    /** Answers one request per connection; each route returns its status and headers, and body. */
    private class TinyServer : AutoCloseable {
        private val socket = ServerSocket(0)
        private val routes = ConcurrentHashMap<String, () -> Pair<String, String>>()
        val requests = CopyOnWriteArrayList<String>()

        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) {
                    val connection = try {
                        socket.accept()
                    } catch (e: java.io.IOException) {
                        break
                    }
                    thread(isDaemon = true) { serve(connection) }
                }
            }
        }

        fun url(path: String) = "http://127.0.0.1:${socket.localPort}$path"

        fun route(path: String, respond: () -> Pair<String, String>) {
            routes[path] = respond
        }

        private fun serve(connection: Socket) = connection.use {
            val reader = connection.getInputStream().bufferedReader()
            val head = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }
                .joinToString("\n")
            requests += head.lines().first() + "\n" + head.lines().drop(1).joinToString("\n") {
                it.lowercase()
            }
            val path = head.lineSequence().first().split(" ")[1]
            val (status, body) = routes[path]?.invoke() ?: ("HTTP/1.1 404 Not Found\r\n" to "")
            val bytes = body.toByteArray()
            val out = connection.getOutputStream()
            out.write(
                "${status}Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray(),
            )
            out.write(bytes)
            out.flush()
        }

        override fun close() = socket.close()
    }
}
