package com.rajan03jha.rjgamer

import java.io.BufferedInputStream
import java.io.InputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * फ़ोन के अंदर चलने वाला छोटा सर्वर। सिर्फ़ लोकल नेटवर्क पर; कोई क्लाउड नहीं।
 * Tiny on-phone server: serves the viewer page and exchanges the WebRTC offer/answer.
 */
class WebServer(
    private val port: Int,
    private val page: ByteArray,
    private val logo: ByteArray,
    private val key: () -> String,
    private val picture: (name: String) -> ByteArray?,
    private val answer: (offer: String) -> String?,
) {
    private var server: ServerSocket? = null
    private val pool = ThreadPoolExecutor(
        4, 4, 10, TimeUnit.SECONDS, ArrayBlockingQueue(16), ThreadPoolExecutor.DiscardOldestPolicy()
    )

    fun start() {
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(port))
        server = s
        Thread {
            while (!s.isClosed) {
                val client = runCatching { s.accept() }.getOrNull() ?: continue
                // मोबाइल डेटा / इंटरनेट से आए कनेक्शन तुरंत बंद
                if (!isLocal(client.inetAddress)) {
                    runCatching { client.close() }
                    continue
                }
                pool.execute { runCatching { client.use(::handle) } }
            }
        }.start()
    }

    /** सिर्फ़ इसी फ़ोन या लोकल नेटवर्क (Wi-Fi, hotspot, USB) का पता */
    private fun isLocal(a: InetAddress) = a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress ||
        (a is Inet6Address && (a.address[0].toInt() and 0xFE) == 0xFC)

    fun stop() {
        runCatching { server?.close() }
        pool.shutdownNow()
    }

    private fun readLine(input: InputStream): String {
        val sb = StringBuilder()
        while (sb.length < 4096) {
            val c = input.read()
            if (c < 0 || c == '\n'.code) break
            if (c != '\r'.code) sb.append(c.toChar())
        }
        return sb.toString()
    }

    private fun handle(socket: Socket) {
        socket.soTimeout = 5000
        val input = BufferedInputStream(socket.getInputStream())
        val request = readLine(input).split(" ")
        if (request.size < 2) return
        val method = request[0]
        val path = request[1].substringBefore('?')
        val query = request[1].substringAfter('?', "")

        var length = 0
        var headers = 0
        while (headers++ < 60) {
            val line = readLine(input)
            if (line.isEmpty()) break
            if (line.startsWith("content-length:", ignoreCase = true)) {
                length = line.substringAfter(':').trim().toIntOrNull() ?: 0
            }
        }

        when {
            method == "GET" && path == "/" -> send(socket, 200, "text/html; charset=utf-8", page)
            method == "GET" && path == "/logo.svg" -> send(socket, 200, "image/svg+xml", logo)
            method == "GET" && (path == "/frame" || path == "/back" || path == "/logoimg") -> {
                val given = query.split("&").firstOrNull { it.startsWith("k=") }?.substring(2) ?: ""
                val image = if (MessageDigest.isEqual(given.toByteArray(), key().toByteArray())) picture(path.drop(1)) else null
                if (image == null) send(socket, 404, "text/plain", "not found".toByteArray())
                else send(socket, 200, "image/png", image)
            }
            method == "POST" && path == "/offer" -> {
                val given = query.split("&").firstOrNull { it.startsWith("k=") }?.substring(2) ?: ""
                if (!MessageDigest.isEqual(given.toByteArray(), key().toByteArray())) {
                    Thread.sleep(1000) // अंदाज़ा लगाने वालों को धीमा करो
                    return send(socket, 403, "text/plain", "wrong key".toByteArray())
                }
                if (length !in 1..200_000) return send(socket, 400, "text/plain", "bad".toByteArray())
                val body = ByteArray(length)
                var got = 0
                while (got < length) {
                    val n = input.read(body, got, length - got)
                    if (n < 0) return
                    got += n
                }
                val sdp = answer(String(body))
                if (sdp == null) send(socket, 409, "text/plain", "busy".toByteArray())
                else send(socket, 200, "application/sdp", sdp.toByteArray())
            }
            else -> send(socket, 404, "text/plain", "not found".toByteArray())
        }
    }

    private fun send(socket: Socket, code: Int, type: String, body: ByteArray) {
        val out = socket.getOutputStream()
        out.write(
            ("HTTP/1.1 $code OK\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
                "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").toByteArray()
        )
        out.write(body)
        out.flush()
    }
}
