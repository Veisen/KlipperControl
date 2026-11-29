package cz.klipper.klippercontrol

import android.os.Build
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

internal fun formatWebAuthHeader(rawToken: String): String {
    val token = rawToken.trim()
    if (token.isBlank()) return ""
    return if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
        token
    } else {
        "Bearer $token"
    }
}

internal class LocalWebAuthProxy(
    targetUrl: String,
    private val authHeader: String
) {
    private val targetUri = URI(targetUrl)
    private val targetScheme = (targetUri.scheme ?: "https").lowercase()
    private val targetHost = targetUri.host.orEmpty()
    private val targetPort = when {
        targetUri.port > 0 -> targetUri.port
        targetScheme == "https" -> 443
        else -> 80
    }
    private val isHttps = targetScheme == "https"
    private val targetOrigin = buildString {
        append(targetScheme)
        append("://")
        append(targetHost)
        val isDefault = (isHttps && targetPort == 443) || (!isHttps && targetPort == 80)
        if (!isDefault) append(":$targetPort")
    }
    private val targetHostHeader = if ((isHttps && targetPort == 443) || (!isHttps && targetPort == 80)) {
        targetHost
    } else {
        "$targetHost:$targetPort"
    }

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val executor = Executors.newCachedThreadPool()
    private val serverSocket = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
    val localPort: Int = serverSocket.localPort
    private val localOrigin = "http://127.0.0.1:$localPort"

    @Volatile private var running = true

    init {
        executor.execute {
            while (running && !serverSocket.isClosed) {
                try {
                    val sock = serverSocket.accept()
                    executor.execute { handleClient(sock) }
                } catch (_: Exception) {
                    if (!running) break
                }
            }
        }
    }

    fun rewriteTargetUrl(originalUrl: String): String {
        return try {
            val u = URI(originalUrl)
            val path = u.rawPath?.takeIf { it.isNotBlank() } ?: "/"
            val query = u.rawQuery?.let { "?$it" }.orEmpty()
            val fragment = u.rawFragment?.let { "#$it" }.orEmpty()
            "$localOrigin$path$query$fragment"
        } catch (_: Exception) {
            originalUrl
        }
    }

    fun close() {
        running = false
        runCatching { serverSocket.close() }
        runCatching { executor.shutdownNow() }
    }

    private fun handleClient(clientSocket: Socket) {
        clientSocket.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val headerBlock = readHeaderBlock(input) ?: return
            val lines = headerBlock.split("\r\n")
            if (lines.isEmpty()) return

            val requestLineParts = lines[0].split(" ")
            if (requestLineParts.size < 2) return
            val method = requestLineParts[0].uppercase()
            val rawTarget = requestLineParts[1]

            val headers = mutableListOf<Pair<String, String>>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon).trim()
                    val value = line.substring(colon + 1).trim()
                    headers.add(name to value)
                }
            }

            val isWebSocket = headers.any {
                it.first.equals("Upgrade", true) && it.second.equals("websocket", true)
            }

            if (isWebSocket) {
                handleWebSocket(sock, rawTarget, headers, input, output)
                return
            }

            val contentLength = headers.firstOrNull { it.first.equals("Content-Length", true) }
                ?.second?.toIntOrNull() ?: 0
            val isChunked = headers.any {
                it.first.equals("Transfer-Encoding", true) && it.second.contains("chunked", true)
            }

            val bodyBytes = when {
                isChunked -> readChunkedBody(input)
                contentLength > 0 -> readFixedBytes(input, contentLength)
                else -> ByteArray(0)
            }

            val relativeTarget = normalizeRelativeTarget(rawTarget)

            val reqBuilder = Request.Builder().url("$targetOrigin$relativeTarget")
            var contentTypeHeader: String? = null
            for ((name, value) in headers) {
                val lower = name.lowercase()
                if (lower in SKIP_REQUEST_HEADERS) continue
                if (lower == "content-type") contentTypeHeader = value
                val rewrittenValue = when (lower) {
                    "origin" -> targetOrigin
                    "referer" -> value.replace(localOrigin, targetOrigin)
                    else -> value
                }
                reqBuilder.addHeader(name, rewrittenValue)
            }
            reqBuilder.header("Authorization", authHeader)

            val reqBody = when {
                method == "GET" || method == "HEAD" -> null
                bodyBytes.isNotEmpty() -> bodyBytes.toRequestBody(contentTypeHeader?.toMediaTypeOrNull())
                method == "POST" || method == "PUT" || method == "PATCH" -> ByteArray(0).toRequestBody(contentTypeHeader?.toMediaTypeOrNull())
                else -> null
            }
            reqBuilder.method(method, reqBody)

            try {
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val statusMsg = resp.message.ifBlank { "OK" }
                    val sb = StringBuilder()
                    sb.append("HTTP/1.1 ").append(resp.code).append(' ').append(statusMsg).append("\r\n")

                    val ctype = resp.header("Content-Type").orEmpty().lowercase()
                    val isStreaming = ctype.contains("multipart/x-mixed-replace") || ctype.contains("text/event-stream")

                    for (i in 0 until resp.headers.size) {
                        val hName = resp.headers.name(i)
                        var hVal = resp.headers.value(i)
                        val lower = hName.lowercase()
                        if (lower in SKIP_RESPONSE_HEADERS) continue
                        if (lower == "location" && hVal.startsWith(targetOrigin, ignoreCase = true)) {
                            hVal = localOrigin + hVal.substring(targetOrigin.length)
                        } else if (lower == "set-cookie") {
                            hVal = hVal.replace(Regex(";\\s*Secure", RegexOption.IGNORE_CASE), "")
                        } else if (lower == "content-security-policy") {
                            hVal = hVal.replace(Regex("upgrade-insecure-requests;?", RegexOption.IGNORE_CASE), "")
                        }
                        sb.append(hName).append(": ").append(hVal).append("\r\n")
                    }

                    if (isStreaming) {
                        sb.append("Connection: close\r\n\r\n")
                        output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                        output.flush()
                        resp.body.byteStream().use { stream ->
                            val buf = ByteArray(8192)
                            while (running) {
                                val read = stream.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                output.flush()
                            }
                        }
                    } else {
                        val respBytes = if (method == "HEAD" || resp.code == 204 || resp.code == 304) {
                            ByteArray(0)
                        } else {
                            resp.body.bytes()
                        }
                        sb.append("Content-Length: ").append(respBytes.size).append("\r\n")
                        sb.append("Connection: close\r\n\r\n")
                        output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                        if (respBytes.isNotEmpty()) output.write(respBytes)
                        output.flush()
                    }
                }
            } catch (e: Exception) {
                val msg = "Proxy error: ${e.message ?: "unknown"}".toByteArray(Charsets.UTF_8)
                val errResp = "HTTP/1.1 502 Bad Gateway\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${msg.size}\r\nConnection: close\r\n\r\n"
                runCatching {
                    output.write(errResp.toByteArray(Charsets.ISO_8859_1))
                    output.write(msg)
                    output.flush()
                }
            }
        }
    }

    private fun handleWebSocket(
        clientSock: Socket,
        rawTarget: String,
        headers: List<Pair<String, String>>,
        clientIn: InputStream,
        clientOut: OutputStream
    ) {
        val remoteSock: Socket = if (isHttps) {
            val ssl = SSLSocketFactory.getDefault().createSocket(targetHost, targetPort) as SSLSocket
            ssl.sslParameters = ssl.sslParameters.apply {
                serverNames = listOf(SNIHostName(targetHost))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    applicationProtocols = arrayOf("http/1.1")
                }
            }
            ssl.startHandshake()
            ssl
        } else {
            Socket(targetHost, targetPort)
        }

        remoteSock.use { upstream ->
            clientSock.soTimeout = 0
            upstream.soTimeout = 0
            val upstreamOut = upstream.getOutputStream()
            val upstreamIn = upstream.getInputStream()

            val relativeTarget = normalizeRelativeTarget(rawTarget)
            val sb = StringBuilder()
            sb.append("GET ").append(relativeTarget).append(" HTTP/1.1\r\n")
            sb.append("Host: ").append(targetHostHeader).append("\r\n")
            for ((name, value) in headers) {
                val lower = name.lowercase()
                if (lower == "host" || lower == "authorization") continue
                val v = if (lower == "origin") targetOrigin else value
                sb.append(name).append(": ").append(v).append("\r\n")
            }
            sb.append("Authorization: ").append(authHeader).append("\r\n\r\n")
            upstreamOut.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
            upstreamOut.flush()

            val t1 = executor.submit {
                pipeStream(clientIn, upstreamOut)
                runCatching { upstream.shutdownOutput() }
            }
            pipeStream(upstreamIn, clientOut)
            runCatching { clientSock.shutdownOutput() }
            runCatching { t1.get(2, TimeUnit.SECONDS) }
        }
    }

    private fun normalizeRelativeTarget(rawTarget: String): String {
        return if (rawTarget.startsWith("http://", true) || rawTarget.startsWith("https://", true)) {
            runCatching {
                val u = URI(rawTarget)
                val p = u.rawPath?.takeIf { it.isNotBlank() } ?: "/"
                val q = u.rawQuery?.let { "?$it" }.orEmpty()
                "$p$q"
            }.getOrDefault("/")
        } else if (rawTarget.startsWith("/")) {
            rawTarget
        } else {
            "/$rawTarget"
        }
    }

    private fun pipeStream(input: InputStream, output: OutputStream) {
        val buf = ByteArray(8192)
        try {
            while (running) {
                val n = input.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
                output.flush()
            }
        } catch (_: Exception) { }
    }

    private fun readHeaderBlock(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var state = 0
        while (out.size() < 65536) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            state = when (state) {
                0 -> if (b == '\r'.code) 1 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) break else if (b == '\r'.code) 1 else 0
                else -> 0
            }
        }
        return out.toString(Charsets.ISO_8859_1.name()).removeSuffix("\r\n\r\n")
    }

    private fun readFixedBytes(input: InputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var off = 0
        while (off < len) {
            val n = input.read(buf, off, len - off)
            if (n <= 0) break
            off += n
        }
        return if (off == len) buf else buf.copyOf(off)
    }

    private fun readChunkedBody(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val lineBuf = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b == -1) return out.toByteArray()
                if (b == '\n'.code) break
                if (b != '\r'.code) lineBuf.write(b)
            }
            val sizeHex = lineBuf.toString(Charsets.ISO_8859_1.name()).substringBefore(';').trim()
            val size = sizeHex.toIntOrNull(16) ?: break
            if (size == 0) {
                // consume trailing CRLF
                while (true) {
                    val b = input.read()
                    if (b == -1 || b == '\n'.code) break
                }
                break
            }
            out.write(readFixedBytes(input, size))
            // consume CRLF after chunk
            input.read()
            input.read()
        }
        return out.toByteArray()
    }

    companion object {
        private val SKIP_REQUEST_HEADERS = setOf(
            "host",
            "content-length",
            "connection",
            "accept-encoding",
            "authorization",
            "upgrade-insecure-requests"
        )
        private val SKIP_RESPONSE_HEADERS = setOf(
            "transfer-encoding",
            "connection",
            "keep-alive",
            "content-encoding",
            "content-length"
        )
    }
}
