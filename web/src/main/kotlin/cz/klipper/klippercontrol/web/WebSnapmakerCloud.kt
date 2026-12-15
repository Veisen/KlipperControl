package cz.klipper.klippercontrol.web

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyFactory
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.withLock

open class SnapmakerCloudException(message: String, val httpStatus: Int = 502) : RuntimeException(message)
class SnapmakerSignedOutException(message: String = "Nejste přihlášeni ke Snapmaker Cloud.") : SnapmakerCloudException(message, 401)
class SnapmakerUnreachableException(message: String) : SnapmakerCloudException(message, 503)

data class SnapmakerRegionSpec(
    val id: String,
    val apiBase: String,
    val basicClient: String,
    val webLoginUrl: String
)

data class SnapmakerSession(
    val region: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtSec: Long
)

data class SnapmakerDevice(
    val id: String,
    val sn: String,
    val name: String,
    val model: String,
    val online: Boolean
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("sn", sn)
        put("name", name)
        put("model", model)
        put("online", online)
    }
}

data class SnapmakerMqttCert(
    val endpoint: String,
    val port: Int,
    val certPem: String,
    val keyPem: String,
    val clientId: String,
    val subscribeTopics: List<String> = emptyList(),
    val publishTopics: List<String> = emptyList()
)

object SnapmakerTlsSupport {
    const val AMAZON_ROOT_CA1_PEM: String = """-----BEGIN CERTIFICATE-----
MIIDQTCCAimgAwIBAgITBmyfz5m/jAo54vB4ikPmljZbyjANBgkqhkiG9w0BAQsF
ADA5MQswCQYDVQQGEwJVUzEPMA0GA1UEChMGQW1hem9uMRkwFwYDVQQDExBBbWF6
b24gUm9vdCBDQSAxMB4XDTE1MDUyNjAwMDAwMFoXDTM4MDExNzAwMDAwMFowOTEL
MAkGA1UEBhMCVVMxDzANBgNVBAoTBkFtYXpvbjEZMBcGA1UEAxMQQW1hem9uIFJv
b3QgQ0EgMTCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBALJ4gHHKeNXj
ca9HgFB0fW7Y14h29Jlo91ghYPl0hAEvrAIthtOgQ3pOsqTQNroBvo3bSMgHFzZM
9O6II8c+6zf1tRn4SWiw3te5djgdYZ6k/oI2peVKVuRF4fn9tBb6dNqcmzU5L/qw
IFAGbHrQgLKm+a/sRxmPUDgH3KKHOVj4utWp+UhnMJbulHheb4mjUcAwhmahRWa6
VOujw5H5SNz/0egwLX0tdHA114gk957EWW67c4cX8jJGKLhD+rcdqsq08p8kDi1L
93FcXmn/6pUCyziKrlA4b9v7LWIbxcceVOF34GfID5yHI9Y/QCB/IIDEgEw+OyQm
jgSubJrIqg0CAwEAAaNCMEAwDwYDVR0TAQH/BAUwAwEB/zAOBgNVHQ8BAf8EBAMC
AYYwHQYDVR0OBBYEFIQYzIU07LwMlJQuCFmcx7IQTgoIMA0GCSqGSIb3DQEBCwUA
A4IBAQCY8jdaQZChGsV2USggNiMOruYou6r4lK5IpDB/G/wkjUu0yKGX9rbxenDI
U5PMCCjjmCXPI6T53iHTfIUJrU6adTrCC2qJeHZERxhlbI1Bjjt/msv0tadQ1wUs
N+gDS63pYaACbvXy8MWy7Vu33PqUXHeeE6V/Uq2V8viTO96LXFvKWlJbYK8U90vv
o/ufQJVtMVT8QtPHRh8jrdkPSHCa2XV4cdFyQzR1bldZwgJcJmApzyMZFo6IQ6XU
5MsI+yMRQ+hDKXJioaldXgjUkK642M4UwtBV8ob2xJNDd2ZhwLnoQdeXeGADbkpy
rqXRfboQnoZsG4q5WTP468SQvvG5
-----END CERTIFICATE-----"""

    private val PEM_BLOCK_RE = Regex(
        """-----BEGIN ([A-Z0-9 ]+)-----\s*([A-Za-z0-9+/=\r\n]+?)\s*-----END \1-----"""
    )

    fun parsePemCertificates(pem: String): List<X509Certificate> {
        val factory = CertificateFactory.getInstance("X.509")
        val certs = mutableListOf<X509Certificate>()
        val matches = PEM_BLOCK_RE.findAll(pem).filter { it.groupValues[1].contains("CERTIFICATE") }.toList()
        if (matches.isEmpty()) {
            val stream = ByteArrayInputStream(pem.toByteArray(StandardCharsets.US_ASCII))
            factory.generateCertificates(stream).forEach { c ->
                if (c is X509Certificate) certs.add(c)
            }
        } else {
            for (m in matches) {
                val b64 = m.groupValues[2].replace(Regex("\\s+"), "")
                val der = Base64.getDecoder().decode(b64)
                val c = factory.generateCertificate(ByteArrayInputStream(der))
                if (c is X509Certificate) certs.add(c)
            }
        }
        require(certs.isNotEmpty()) { "V PEM řetězci nebyl nalezen žádný X.509 certifikát" }
        return certs
    }

    fun parsePemPrivateKey(pem: String): PrivateKey {
        val blocks = PEM_BLOCK_RE.findAll(pem).toList()
        val keyBlock = blocks.firstOrNull { it.groupValues[1].contains("PRIVATE KEY") }
            ?: throw IllegalArgumentException("V PEM řetězci nebyl nalezen privátní klíč")
        val type = keyBlock.groupValues[1].trim()
        val der = Base64.getDecoder().decode(keyBlock.groupValues[2].replace(Regex("\\s+"), ""))

        return when (type) {
            "PRIVATE KEY" -> {
                val spec = PKCS8EncodedKeySpec(der)
                runCatching { KeyFactory.getInstance("RSA").generatePrivate(spec) }
                    .recoverCatching { KeyFactory.getInstance("EC").generatePrivate(spec) }
                    .getOrThrow()
            }
            "RSA PRIVATE KEY" -> {
                val pkcs8 = wrapPkcs1RsaInPkcs8(der)
                KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
            }
            "EC PRIVATE KEY" -> {
                val pkcs8 = wrapSec1EcInPkcs8(der)
                KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
            }
            else -> {
                val spec = PKCS8EncodedKeySpec(der)
                runCatching { KeyFactory.getInstance("RSA").generatePrivate(spec) }
                    .recoverCatching { KeyFactory.getInstance("EC").generatePrivate(spec) }
                    .getOrThrow()
            }
        }
    }

    private fun derLength(len: Int): ByteArray {
        if (len < 0x80) return byteArrayOf(len.toByte())
        val bytes = mutableListOf<Byte>()
        var rem = len
        while (rem > 0) {
            bytes.add(0, (rem and 0xFF).toByte())
            rem = rem ushr 8
        }
        return byteArrayOf((0x80 or bytes.size).toByte()) + bytes.toByteArray()
    }

    private fun derTlv(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        out.write(derLength(content.size))
        out.write(content)
        return out.toByteArray()
    }

    private fun wrapPkcs1RsaInPkcs8(pkcs1Bytes: ByteArray): ByteArray {
        // AlgorithmIdentifier: SEQUENCE { OID 1.2.840.113549.1.1.1 (rsaEncryption), NULL }
        val rsaOid = byteArrayOf(0x06, 0x09, 0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x01)
        val algId = derTlv(0x30, rsaOid + byteArrayOf(0x05, 0x00))
        val version = byteArrayOf(0x02, 0x01, 0x00)
        val privKeyOctet = derTlv(0x04, pkcs1Bytes)
        return derTlv(0x30, version + algId + privKeyOctet)
    }

    private fun wrapSec1EcInPkcs8(sec1Bytes: ByteArray): ByteArray {
        // Find curve OID inside SEC1 ECPrivateKey: SEQUENCE { INTEGER 1, OCTET STRING priv, [0] EXPLICIT OID, ... }
        val curveOidTlv = extractCurveOidFromSec1(sec1Bytes)
            ?: byteArrayOf(0x06, 0x08, 0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 0x03, 0x01, 0x07) // default prime256v1
        // id-ecPublicKey OID: 1.2.840.10045.2.1
        val ecOid = byteArrayOf(0x06, 0x07, 0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 0x02, 0x01)
        val algId = derTlv(0x30, ecOid + curveOidTlv)
        val version = byteArrayOf(0x02, 0x01, 0x00)
        val privKeyOctet = derTlv(0x04, sec1Bytes)
        return derTlv(0x30, version + algId + privKeyOctet)
    }

    private fun extractCurveOidFromSec1(sec1: ByteArray): ByteArray? {
        fun readLen(buf: ByteArray, idx: Int): Pair<Int, Int>? {
            if (idx >= buf.size) return null
            val first = buf[idx].toInt() and 0xFF
            if (first < 0x80) return first to (idx + 1)
            val count = first and 0x7F
            if (count == 0 || idx + 1 + count > buf.size) return null
            var len = 0
            for (i in 0 until count) {
                len = (len shl 8) or (buf[idx + 1 + i].toInt() and 0xFF)
            }
            return len to (idx + 1 + count)
        }
        if (sec1.isEmpty() || (sec1[0].toInt() and 0xFF) != 0x30) return null
        val (seqLen, seqStart) = readLen(sec1, 1) ?: return null
        val seqEnd = minOf(sec1.size, seqStart + seqLen)
        var pos = seqStart
        while (pos < seqEnd) {
            val tag = sec1[pos].toInt() and 0xFF
            val (len, contentStart) = readLen(sec1, pos + 1) ?: return null
            val nextPos = contentStart + len
            if (nextPos > seqEnd) return null
            if (tag == 0xA0 && len > 2 && (sec1[contentStart].toInt() and 0xFF) == 0x06) {
                return sec1.copyOfRange(contentStart, nextPos)
            }
            pos = nextPos
        }
        return null
    }

    fun buildSslSocketFactory(certPem: String, keyPem: String): SSLSocketFactory {
        val certChain = parsePemCertificates(certPem)
        val privateKey = parsePemPrivateKey(keyPem)

        val keyStore = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry("snapmaker-mqtt", privateKey, CharArray(0), certChain.toTypedArray())
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore, CharArray(0))
        }

        val rootCaCerts = parsePemCertificates(AMAZON_ROOT_CA1_PEM)
        val rootTrustStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            rootCaCerts.forEachIndexed { idx, c -> setCertificateEntry("amazon-root-$idx", c) }
        }
        val customTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(rootTrustStore)
        }
        val systemTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }

        val customTm = customTmf.trustManagers.filterIsInstance<X509TrustManager>().first()
        val systemTm = systemTmf.trustManagers.filterIsInstance<X509TrustManager>().first()

        val compositeTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                systemTm.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                try {
                    customTm.checkServerTrusted(chain, authType)
                } catch (_: CertificateException) {
                    systemTm.checkServerTrusted(chain, authType)
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> =
                customTm.acceptedIssuers + systemTm.acceptedIssuers
        }

        val ctx = SSLContext.getInstance("TLSv1.2").apply {
            init(kmf.keyManagers, arrayOf(compositeTm), null)
        }
        val baseFactory = ctx.socketFactory
        return object : SSLSocketFactory() {
            private fun configure(socket: Socket): Socket {
                if (socket is SSLSocket) {
                    val params = socket.sslParameters
                    params.endpointIdentificationAlgorithm = "HTTPS"
                    socket.sslParameters = params
                }
                return socket
            }

            override fun getDefaultCipherSuites(): Array<String> = baseFactory.defaultCipherSuites
            override fun getSupportedCipherSuites(): Array<String> = baseFactory.supportedCipherSuites
            override fun createSocket(): Socket =
                configure(baseFactory.createSocket())
            override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
                configure(baseFactory.createSocket(s, host, port, autoClose))
            override fun createSocket(host: String?, port: Int): Socket =
                configure(baseFactory.createSocket(host, port))
            override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
                configure(baseFactory.createSocket(host, port, localHost, localPort))
            override fun createSocket(host: InetAddress?, port: Int): Socket =
                configure(baseFactory.createSocket(host, port))
            override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
                configure(baseFactory.createSocket(address, port, localAddress, localPort))
        }
    }
}

class SnapmakerCloudAccount(
    private val storageFile: File = File(WebDataPaths.dataDir(), "snapmaker_cloud.json"),
    private val clockSec: () -> Long = { System.currentTimeMillis() / 1000L }
) {
    companion object {
        val REGIONS: Map<String, SnapmakerRegionSpec> = mapOf(
            "global" to SnapmakerRegionSpec(
                id = "global",
                apiBase = "https://id.snapmaker.com/api",
                basicClient = "mall-app:123456",
                webLoginUrl = "https://id.snapmaker.com?from=orca"
            ),
            "cn" to SnapmakerRegionSpec(
                id = "cn",
                apiBase = "https://api.snapmaker.cn/api",
                basicClient = "app-cn:123456",
                webLoginUrl = "https://id.snapmaker.cn?from=orca"
            )
        )

        private const val REFRESH_EARLY_SEC = 120L

        fun normalizeRegion(region: String?): String {
            val low = region?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return if (low in REGIONS) low else "global"
        }

        fun passwordHash(email: String, password: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$email\$sm-nonce@$password".toByteArray(StandardCharsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun sha256Base64(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return Base64.getEncoder().encodeToString(digest)
        }

        fun extractTokenFromInput(rawInput: String): String {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return ""
            if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) || trimmed.contains("token=")) {
                val queryPart = trimmed.substringAfter("?", "").substringBefore("#")
                val fragPart = trimmed.substringAfter("#", "")
                for (part in listOf(queryPart, fragPart)) {
                    if (part.isBlank()) continue
                    for (pair in part.split('&')) {
                        val eq = pair.indexOf('=')
                        if (eq > 0) {
                            val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                            if (k == "token") {
                                val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8").trim()
                                if (v.isNotBlank()) return v
                            }
                        }
                    }
                }
            }
            return trimmed.removePrefix("Bearer ").removePrefix("bearer ").trim()
        }

        fun extractJwtExpirySec(token: String): Long? {
            val parts = token.split('.')
            if (parts.size < 2) return null
            return runCatching {
                val padded = parts[1].replace('-', '+').replace('_', '/')
                    .let { it + "=".repeat((4 - it.length % 4) % 4) }
                val json = JSONObject(String(Base64.getDecoder().decode(padded), StandardCharsets.UTF_8))
                val exp = json.optLong("exp", 0L)
                exp.takeIf { it > 1_000_000_000L }
            }.getOrNull()
        }
    }

    private val lock = ReentrantLock()

    @Volatile
    private var session: SnapmakerSession? = loadFromDisk()

    private val apiHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val uploadHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(300, TimeUnit.SECONDS)
        .build()

    fun currentSession(): SnapmakerSession? = session

    val isSignedIn: Boolean
        get() = session != null

    fun statusJson(): JSONObject {
        val s = session
        return JSONObject().apply {
            put("signedIn", s != null)
            put("region", s?.region ?: "global")
            put("email", s?.email ?: "")
            put("hasRefreshToken", s?.refreshToken?.isNotBlank() == true)
            put("expiresAtSec", s?.expiresAtSec ?: 0L)
            put("regions", JSONObject().apply {
                REGIONS.forEach { (k, spec) ->
                    put(k, JSONObject().apply {
                        put("apiBase", spec.apiBase)
                        put("webLoginUrl", spec.webLoginUrl)
                    })
                }
            })
        }
    }

    private fun loadFromDisk(): SnapmakerSession? {
        if (!storageFile.isFile) return null
        return runCatching {
            val obj = JSONObject(storageFile.readText(StandardCharsets.UTF_8))
            val access = obj.optString("access_token", "").trim()
            val email = obj.optString("email", "").trim()
            if (access.isBlank() || email.isBlank()) return null
            SnapmakerSession(
                region = normalizeRegion(obj.optString("region", "global")),
                email = email,
                accessToken = access,
                refreshToken = obj.optString("refresh_token", "").trim(),
                expiresAtSec = obj.optLong("expires_at", 0L)
            )
        }.getOrNull()
    }

    private fun saveToDisk(next: SnapmakerSession) {
        storageFile.parentFile?.mkdirs()
        val payload = JSONObject().apply {
            put("region", next.region)
            put("email", next.email)
            put("access_token", next.accessToken)
            put("refresh_token", next.refreshToken)
            put("expires_at", next.expiresAtSec)
        }.toString(2)
        val tmp = File(storageFile.parentFile, "${storageFile.name}.${System.nanoTime()}.tmp")
        tmp.writeText(payload, StandardCharsets.UTF_8)
        runCatching {
            Files.setPosixFilePermissions(tmp.toPath(), PosixFilePermissions.fromString("rw-------"))
        }
        runCatching {
            Files.move(tmp.toPath(), storageFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }.onFailure {
            Files.move(tmp.toPath(), storageFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        session = next
    }

    fun reloadFromDisk(): SnapmakerSession? = lock.withLock {
        val loaded = loadFromDisk()
        session = loaded
        loaded
    }

    fun exportSessionJson(): JSONObject? = lock.withLock {
        val s = session ?: return@withLock null
        JSONObject().apply {
            put("region", s.region)
            put("email", s.email)
            put("access_token", s.accessToken)
            put("refresh_token", s.refreshToken)
            put("expires_at", s.expiresAtSec)
        }
    }

    fun importSessionJson(obj: JSONObject?): SnapmakerSession? = lock.withLock {
        val access = obj?.optString("access_token", "")?.trim().orEmpty()
        val email = obj?.optString("email", "")?.trim().orEmpty()
        if (access.isBlank() || email.isBlank()) return@withLock session
        val next = SnapmakerSession(
            region = normalizeRegion(obj?.optString("region", "global")),
            email = email,
            accessToken = access,
            refreshToken = obj?.optString("refresh_token", "")?.trim().orEmpty(),
            expiresAtSec = obj?.optLong("expires_at", 0L) ?: 0L
        )
        saveToDisk(next)
        next
    }

    fun signOut() {
        lock.withLock {
            session = null
            runCatching { storageFile.delete() }
        }
    }

    fun signInPassword(email: String, password: String, region: String = "global"): SnapmakerSession {
        val cleanEmail = email.trim()
        val reg = normalizeRegion(region)
        if (cleanEmail.isBlank() || password.isEmpty()) {
            throw SnapmakerCloudException("Zadejte e-mail i heslo pro Snapmaker Cloud.", 400)
        }
        val next = requestToken(
            region = reg,
            email = cleanEmail,
            form = mapOf(
                "grant_type" to "password",
                "username" to cleanEmail,
                "password" to passwordHash(cleanEmail, password),
                "scope" to "profile openid"
            )
        )
        lock.withLock { saveToDisk(next) }
        return next
    }

    fun sendVerificationCode(email: String, region: String = "global") {
        val cleanEmail = email.trim()
        val reg = normalizeRegion(region)
        if (cleanEmail.isBlank()) {
            throw SnapmakerCloudException("Zadejte e-mail pro odeslání ověřovacího kódu.", 400)
        }
        callApiRaw(
            region = reg,
            method = "POST",
            path = "/common/accounts/sendVerificationCode",
            body = JSONObject().put("account", cleanEmail).put("action", "oauth"),
            token = null
        )
    }

    fun signInCode(email: String, code: String, region: String = "global"): SnapmakerSession {
        val cleanEmail = email.trim()
        val cleanCode = code.trim()
        val reg = normalizeRegion(region)
        if (cleanEmail.isBlank() || cleanCode.isBlank()) {
            throw SnapmakerCloudException("Zadejte e-mail a ověřovací kód.", 400)
        }
        val next = requestToken(
            region = reg,
            email = cleanEmail,
            form = mapOf(
                "grant_type" to "urn:ietf:params:oauth:grant-type:email",
                "email" to cleanEmail,
                "code" to cleanCode,
                "scope" to "profile openid"
            )
        )
        lock.withLock { saveToDisk(next) }
        return next
    }

    fun signInWebToken(rawTokenOrUrl: String, region: String = "global"): SnapmakerSession {
        val token = extractTokenFromInput(rawTokenOrUrl)
        val reg = normalizeRegion(region)
        if (token.isBlank()) {
            throw SnapmakerCloudException("Vložte platný Snapmaker token nebo přesměrovanou URL.", 400)
        }
        val data = callApiRaw(
            region = reg,
            method = "GET",
            path = "/common/accounts/current",
            body = null,
            token = token
        )
        val obj = data as? JSONObject ?: throw SnapmakerCloudException("Server nevrátil profil účtu.")
        val email = listOf("email", "account", "nickname", "username", "userId", "id")
            .firstNotNullOfOrNull { k -> obj.optString(k, "").trim().takeIf { it.isNotBlank() && it != "null" } }
            ?: "snapmaker-user"
        val exp = extractJwtExpirySec(token) ?: (clockSec() + 7L * 86400L)
        val next = SnapmakerSession(
            region = reg,
            email = email,
            accessToken = token,
            refreshToken = "",
            expiresAtSec = exp
        )
        lock.withLock { saveToDisk(next) }
        return next
    }

    private fun requestToken(region: String, email: String, form: Map<String, String>): SnapmakerSession {
        val spec = REGIONS[region] ?: throw SnapmakerCloudException("Neznámý region: $region", 400)
        val encodedForm = form.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val basicAuth = "Basic " + Base64.getEncoder().encodeToString(spec.basicClient.toByteArray(StandardCharsets.UTF_8))
        val req = Request.Builder()
            .url("${spec.apiBase}/oauth2/token")
            .header("Authorization", basicAuth)
            .header("Accept", "application/json")
            .post(encodedForm.toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType()))
            .build()

        val (status, answer) = executeJsonRequest(req)
        val data = answer.optJSONObject("data")
        val code = if (answer.has("code") && !answer.isNull("code")) answer.optInt("code", -1) else null
        if (status == 429 || code == 429) {
            throw SnapmakerUnreachableException("Snapmaker Cloud je zaneprázdněný (rate limit). Zkuste to za chvíli.")
        }
        if (code != null && code in 500..599) {
            throw SnapmakerUnreachableException("Snapmaker Cloud vrátil chybu serveru (code $code).")
        }
        if (status !in listOf(200, 201, 400, 401, 403) || (status in 200..299 && answer.length() == 0)) {
            throw SnapmakerUnreachableException("Snapmaker Cloud neodpověděl správně (HTTP $status).")
        }
        val refresh = data?.optString("refresh_token", "")?.trim().orEmpty()
            .ifBlank { if (form["grant_type"] == "refresh_token") form["refresh_token"].orEmpty() else "" }
        val access = data?.optString("access_token", "")?.trim().orEmpty()
        val codeOk = code == null || code == 200 || code == 0
        if (status !in 200..299 || !codeOk || access.isBlank() || refresh.isBlank()) {
            val reason = extractReason(answer, status)
            val outHttp = if (status == 400 || status == 401 || status == 403) 400 else 502
            throw SnapmakerCloudException("Snapmaker přihlášení odmítnuto: $reason", outHttp)
        }
        val expiresIn = data?.optLong("expires_in", 3600L)?.takeIf { it > 0L } ?: 3600L
        return SnapmakerSession(
            region = region,
            email = email,
            accessToken = access,
            refreshToken = refresh,
            expiresAtSec = clockSec() + expiresIn
        )
    }

    private fun refreshIfNeeded(staleToken: String? = null): SnapmakerSession {
        return lock.withLock {
            val current = session ?: throw SnapmakerSignedOutException()
            if (staleToken != null && current.accessToken != staleToken) {
                return@withLock current
            }
            val now = clockSec()
            val mustRefresh = staleToken != null || (current.expiresAtSec > 0L && now >= current.expiresAtSec - REFRESH_EARLY_SEC)
            if (!mustRefresh) return@withLock current
            if (current.refreshToken.isBlank()) {
                if (staleToken != null || (current.expiresAtSec > 0L && now >= current.expiresAtSec)) {
                    session = null
                    runCatching { storageFile.delete() }
                    throw SnapmakerSignedOutException("Platnost Snapmaker relace vypršela. Přihlaste se prosím znovu.")
                }
                return@withLock current
            }
            try {
                val refreshed = requestToken(
                    region = current.region,
                    email = current.email,
                    form = mapOf(
                        "grant_type" to "refresh_token",
                        "refresh_token" to current.refreshToken
                    )
                )
                saveToDisk(refreshed)
                refreshed
            } catch (e: SnapmakerUnreachableException) {
                throw e
            } catch (e: SnapmakerCloudException) {
                session = null
                runCatching { storageFile.delete() }
                throw SnapmakerSignedOutException("Obnovení Snapmaker přihlášení selhalo: ${e.message}")
            }
        }
    }

    private fun api(method: String, path: String, body: JSONObject? = null): Any? {
        var cur = session ?: throw SnapmakerSignedOutException()
        if (cur.expiresAtSec > 0L && clockSec() >= cur.expiresAtSec - REFRESH_EARLY_SEC) {
            cur = refreshIfNeeded()
        }
        return try {
            callApiRaw(cur.region, method, path, body, cur.accessToken)
        } catch (e: SnapmakerSignedOutException) {
            val refreshed = refreshIfNeeded(staleToken = cur.accessToken)
            callApiRaw(refreshed.region, method, path, body, refreshed.accessToken)
        }
    }

    private fun callApiRaw(region: String, method: String, path: String, body: JSONObject?, token: String?): Any? {
        val spec = REGIONS[region] ?: REGIONS.getValue("global")
        val reqBuilder = Request.Builder()
            .url("${spec.apiBase}$path")
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $token")
        }
        when (method.uppercase(Locale.ROOT)) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post((body ?: JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            else -> throw IllegalArgumentException("Nepodporovaná HTTP metoda: $method")
        }
        val (status, answer) = executeJsonRequest(reqBuilder.build())
        val code = if (answer.has("code") && !answer.isNull("code")) answer.optInt("code", -1) else null
        if (status == 401 || code == 401) {
            throw SnapmakerSignedOutException()
        }
        if (status == 429 || code == 429) {
            throw SnapmakerUnreachableException("Snapmaker Cloud je zaneprázdněný (HTTP 429). Zkuste to za chvíli.")
        }
        if (status >= 500 || status in 300..399) {
            throw SnapmakerUnreachableException("Snapmaker Cloud dočasně nedostupný (HTTP $status).")
        }
        val codeOk = code == null || code == 200 || code == 0
        val flagOk = !answer.has("isSuccess") || answer.optBoolean("isSuccess", true)
        if (status !in 200..299 || !codeOk || !flagOk) {
            throw SnapmakerCloudException("Snapmaker Cloud odmítl požadavek: ${extractReason(answer, status)}")
        }
        return answer.opt("data")
    }

    private fun executeJsonRequest(req: Request): Pair<Int, JSONObject> {
        return try {
            apiHttp.newCall(req).execute().use { res ->
                val raw = res.body.string()
                val parsed = if (raw.isBlank()) JSONObject() else runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                res.code to parsed
            }
        } catch (e: IOException) {
            throw SnapmakerUnreachableException("Chyba spojení se Snapmaker Cloud: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun extractReason(answer: JSONObject, status: Int): String {
        for (k in listOf("msg", "message", "error_description", "error")) {
            val v = answer.optString(k, "").trim()
            if (v.isNotBlank() && v != "null") return v
        }
        return "HTTP $status"
    }

    fun devices(): List<SnapmakerDevice> {
        val reqBody = JSONObject().apply {
            put("name", JSONObject.NULL)
            put("mac", JSONObject.NULL)
            put("sn", JSONObject.NULL)
            put("productName", JSONObject.NULL)
            put("productCode", JSONObject.NULL)
            put("pageIndex", JSONObject.NULL)
            put("pageRows", JSONObject.NULL)
        }
        val data = api("POST", "/user/device/list", reqBody)
        val rows = when (data) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("list") ?: JSONArray()
            else -> JSONArray()
        }
        val out = mutableListOf<SnapmakerDevice>()
        for (i in 0 until rows.length()) {
            val d = rows.optJSONObject(i) ?: continue
            val sn = d.optString("sn", "").trim()
            if (sn.isBlank()) continue
            val name = listOf("name", "deviceName", "nickname")
                .firstNotNullOfOrNull { k -> d.optString(k, "").trim().takeIf { it.isNotBlank() && it != "null" } }
                ?: sn
            val model = listOf("productName", "deviceModel", "productCode")
                .firstNotNullOfOrNull { k -> d.optString(k, "").trim().takeIf { it.isNotBlank() && it != "null" } }
                ?: d.optString("firmwareVersion", "").trim().takeIf { it.isNotBlank() && it != "null" }?.let { "FW $it" }
                ?: ""
            val id = d.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                ?: d.opt("deviceId")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                ?: ""
            val onlineRaw = d.opt("online")
            val online = onlineRaw == true || onlineRaw == 1 || onlineRaw == "1" || onlineRaw?.toString().equals("true", true)
            out.add(SnapmakerDevice(id = id, sn = sn, name = name, model = model, online = online))
        }
        return out
    }

    fun getMqttCert(): SnapmakerMqttCert {
        val d = api("GET", "/user/device/getMqttCert") as? JSONObject
            ?: throw SnapmakerCloudException("Snapmaker nevrátil certifikát pro MQTT broker.")
        fun pick(vararg keys: String): String = keys.firstNotNullOfOrNull { k ->
            d.optString(k, "").trim().takeIf { it.isNotBlank() && it != "null" }
        }.orEmpty()

        val endpoint = pick("endpoint", "ip")
        val port = d.optInt("port", 8883).takeIf { it in 1..65535 } ?: 8883
        val certPem = pick("cert", "secretId")
        val keyPem = pick("key", "secretKey")
        val clientId = pick("clientId", "clientid")
        if (endpoint.isBlank() || certPem.isBlank() || keyPem.isBlank() || clientId.isBlank()) {
            throw SnapmakerCloudException("Neúplné přihlašovací údaje pro AWS IoT MQTT broker.")
        }
        val topicsObj = d.optJSONObject("topics")
        fun parseTopicList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val t = arr.optString(i, "").trim()
                if (t.isNotBlank()) out.add(t)
            }
            return out
        }
        val subTopics = parseTopicList(topicsObj?.optJSONArray("subscribe") ?: d.optJSONArray("subscribeTopics"))
        val pubTopics = parseTopicList(topicsObj?.optJSONArray("publish") ?: d.optJSONArray("publishTopics"))
        return SnapmakerMqttCert(
            endpoint = endpoint,
            port = port,
            certPem = certPem,
            keyPem = keyPem,
            clientId = clientId,
            subscribeTopics = subTopics,
            publishTopics = pubTopics
        )
    }

    fun checkMqttAuth(deviceId: String, certId: String, sn: String) {
        val cleanCert = certId.trim()
        val cleanSn = sn.trim()
        if (cleanCert.isBlank() || cleanSn.isBlank()) return
        val qDevice = URLEncoder.encode(deviceId.trim(), "UTF-8")
        val qCert = URLEncoder.encode(cleanCert, "UTF-8")
        val qSn = URLEncoder.encode(cleanSn, "UTF-8")
        api("GET", "/user/device/checkAuth?deviceId=$qDevice&certId=$qCert&sn=$qSn")
    }

    fun uploadFileToCloud(deviceId: String, fileName: String, bytes: ByteArray): String {
        val checksum = sha256Base64(bytes)
        val createBody = JSONObject().apply {
            put("fileName", fileName)
            put("checkSum", checksum)
            put("contentType", "application/octet-stream")
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }
        val target = api("POST", "/user/device/upload/create", createBody) as? JSONObject
            ?: throw SnapmakerCloudException("Snapmaker nevrátil nahrávací adresu.")
        val presignedUrl = target.optString("url", "").trim()
        if (!presignedUrl.startsWith("https://", ignoreCase = true)) {
            throw SnapmakerCloudException("Neplatná nahrávací adresa ze Snapmaker Cloudu.")
        }
        val uploadId = target.optString("uploadId", "").trim()
        val method = target.optString("method", "PUT").trim().uppercase(Locale.ROOT).ifBlank { "PUT" }

        try {
            val putReq = Request.Builder()
                .url(presignedUrl)
                .header("Content-Type", "application/octet-stream")
                .header("x-amz-checksum-sha256", checksum)
                .method(method, bytes.toRequestBody("application/octet-stream".toMediaType()))
                .build()
            uploadHttp.newCall(putReq).execute().use { res ->
                if (res.code !in listOf(200, 201, 204)) {
                    throw SnapmakerCloudException("Nahrání do Snapmaker Cloudu selhalo (HTTP ${res.code}).")
                }
            }

            val completeBody = JSONObject(createBody.toString()).apply {
                if (uploadId.isNotBlank()) put("uploadId", uploadId)
            }
            val done = api("POST", "/user/device/upload/completed", completeBody) as? JSONObject
                ?: throw SnapmakerCloudException("Potvrzení cloudového nahrání selhalo.")
            val fileUrl = done.optString("url", "").trim()
                .ifBlank { done.optString("filePath", "").trim() }
            if (fileUrl.isBlank()) {
                throw SnapmakerCloudException("Snapmaker Cloud nevrátil výslednou URL souboru.")
            }
            return fileUrl
        } catch (t: Throwable) {
            if (uploadId.isNotBlank()) {
                runCatching {
                    api("POST", "/user/device/upload/cancel", JSONObject().put("uploadId", uploadId))
                }
            }
            throw t
        }
    }
}

class SnapmakerMqttLink(
    private val account: SnapmakerCloudAccount,
    val sn: String,
    deviceId: String = "",
    private val onUnsolicitedMessage: (topic: String, payload: String) -> Unit,
    private val onConnectionStateChanged: (connected: Boolean, message: String) -> Unit
) {
    data class TopicMap(
        val subscribeByKind: Map<String, String>,
        val requestTopic: String,
        val responseTopic: String
    )

    companion object {
        private const val RPC_TIMEOUT_MS = 15_000L
        private const val RETRY_COOLDOWN_MS = 10_000L
        private val TOPIC_KINDS = setOf("response", "status", "notification")

        fun resolveTopicMap(cert: SnapmakerMqttCert?, sn: String): TopicMap {
            val cleanSn = sn.trim()
            fun isPlainForSn(topic: String): Boolean =
                topic.contains(cleanSn) &&
                    topic.length <= 256 &&
                    !topic.contains('+') &&
                    !topic.contains('#') &&
                    !topic.contains('\u0000')

            val subMap = linkedMapOf<String, String>()
            for (t in cert?.subscribeTopics.orEmpty()) {
                if (!isPlainForSn(t)) continue
                val kind = t.substringAfterLast('/')
                if (kind in TOPIC_KINDS) {
                    subMap[t] = kind
                }
            }
            if ("response" !in subMap.values) {
                subMap.clear()
                subMap["$cleanSn/response"] = "response"
                subMap["$cleanSn/status"] = "status"
                subMap["$cleanSn/notification"] = "notification"
            }
            val pubCandidates = cert?.publishTopics.orEmpty().filter { isPlainForSn(it) }
            val reqTopic = pubCandidates.firstOrNull { it.endsWith("/request") }
                ?: pubCandidates.firstOrNull()
                ?: "$cleanSn/request"
            val respTopic = subMap.entries.firstOrNull { it.value == "response" }?.key ?: "$cleanSn/response"
            return TopicMap(
                subscribeByKind = subMap,
                requestTopic = reqTopic,
                responseTopic = respTopic
            )
        }
    }

    private val connectLock = ReentrantLock()
    private val reqCounter = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableFuture<JSONObject>>()

    @Volatile private var resolvedDeviceId: String = deviceId.trim()
    @Volatile private var mqttClient: MqttClient? = null
    @Volatile private var cachedCert: SnapmakerMqttCert? = null
    @Volatile private var activeTopics: TopicMap = resolveTopicMap(null, sn)
    @Volatile private var lastFailedAtMs: Long = 0L
    @Volatile private var lastFailureMsg: String = ""
    @Volatile private var tlsFailures: Int = 0
    @Volatile private var closed: Boolean = false

    val isConnected: Boolean
        get() = !closed && (mqttClient?.isConnected == true)

    fun ensureConnected(): MqttClient {
        if (closed) throw SnapmakerCloudException("Snapmaker Cloud relace byla ukončena.")
        if (!account.isSignedIn) throw SnapmakerSignedOutException()
        mqttClient?.takeIf { it.isConnected }?.let { return it }

        return connectLock.withLock {
            if (closed) throw SnapmakerCloudException("Snapmaker Cloud relace byla ukončena.")
            if (!account.isSignedIn) throw SnapmakerSignedOutException()
            mqttClient?.takeIf { it.isConnected }?.let { return@withLock it }

            val now = System.currentTimeMillis()
            if (lastFailedAtMs > 0L && now - lastFailedAtMs < RETRY_COOLDOWN_MS) {
                throw SnapmakerUnreachableException("Snapmaker Cloud MQTT selhalo ($lastFailureMsg)")
            }

            try {
                val cert = cachedCert ?: account.getMqttCert()
                val socketFactory = SnapmakerTlsSupport.buildSslSocketFactory(cert.certPem, cert.keyPem)
                cachedCert = cert

                if (resolvedDeviceId.isBlank()) {
                    resolvedDeviceId = runCatching {
                        account.devices().firstOrNull { it.sn.equals(sn, ignoreCase = true) }?.id.orEmpty()
                    }.getOrDefault("")
                }
                account.checkMqttAuth(resolvedDeviceId, cert.clientId, sn)

                val topicMap = resolveTopicMap(cert, sn)
                activeTopics = topicMap

                val brokerUri = "ssl://${cert.endpoint}:${cert.port}"
                val client = MqttClient(brokerUri, cert.clientId, MemoryPersistence())
                client.timeToWait = 10_000L
                client.setCallback(object : MqttCallback {
                    override fun connectionLost(cause: Throwable?) {
                        failPendingForDisconnect("Spojení se Snapmaker Cloud bylo přerušeno")
                        if (!closed && mqttClient === client) {
                            onConnectionStateChanged(false, "Snapmaker Cloud odpojeno: ${cause?.message ?: "spojení ztraceno"}")
                        }
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) {
                        val t = topic.orEmpty()
                        val raw = message?.payload?.toString(StandardCharsets.UTF_8).orEmpty()
                        if (raw.isBlank()) return
                        handleIncoming(t, raw)
                    }

                    override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                })

                val opts = MqttConnectOptions().apply {
                    this.socketFactory = socketFactory
                    isCleanSession = true
                    keepAliveInterval = 60
                    connectionTimeout = 10
                    isAutomaticReconnect = false
                    isHttpsHostnameVerificationEnabled = true
                }
                client.connect(opts)
                try {
                    val subTopics = topicMap.subscribeByKind.keys.toTypedArray()
                    val subQos = IntArray(subTopics.size) { 0 }
                    client.subscribe(subTopics, subQos)
                } catch (subErr: Throwable) {
                    runCatching { client.disconnectForcibly(500) }
                    runCatching { client.close() }
                    throw subErr
                }

                mqttClient = client
                lastFailedAtMs = 0L
                lastFailureMsg = ""
                tlsFailures = 0
                onConnectionStateChanged(true, "Snapmaker Cloud broker připojen ($sn)")
                client
            } catch (e: MqttException) {
                val isAuthOrTls = e.reasonCode == MqttException.REASON_CODE_FAILED_AUTHENTICATION.toInt() ||
                    e.reasonCode == MqttException.REASON_CODE_NOT_AUTHORIZED.toInt() ||
                    e.reasonCode == MqttException.REASON_CODE_CONNECTION_LOST.toInt() ||
                    (e.cause?.javaClass?.name?.contains("SSL", ignoreCase = true) == true)
                tlsFailures = if (isAuthOrTls) tlsFailures + 1 else 0
                if (isAuthOrTls && tlsFailures >= 2) {
                    cachedCert = null
                    tlsFailures = 0
                }
                lastFailedAtMs = System.currentTimeMillis()
                lastFailureMsg = e.cause?.message?.takeIf { it.isNotBlank() } ?: e.message ?: "MQTT ${e.reasonCode}"
                throw SnapmakerUnreachableException("Snapmaker Cloud MQTT chyba: $lastFailureMsg")
            } catch (e: SnapmakerCloudException) {
                lastFailedAtMs = System.currentTimeMillis()
                lastFailureMsg = e.message ?: "Chyba"
                throw e
            } catch (e: Throwable) {
                cachedCert = null
                lastFailedAtMs = System.currentTimeMillis()
                lastFailureMsg = e.message ?: e.javaClass.simpleName
                throw SnapmakerUnreachableException("Snapmaker Cloud TLS/MQTT chyba: $lastFailureMsg")
            }
        }
    }

    private fun handleIncoming(topic: String, raw: String) {
        if (topic == activeTopics.responseTopic || topic.endsWith("/response")) {
            val json = runCatching { JSONObject(raw) }.getOrNull()
            if (json != null && json.has("id")) {
                val id = json.optInt("id", -1)
                val waiter = pending.remove(id)
                if (waiter != null) {
                    waiter.complete(json)
                    return
                }
            }
        }
        onUnsolicitedMessage(topic, raw)
    }

    private fun failPendingForDisconnect(reason: String) {
        val err = SnapmakerUnreachableException(reason)
        val keys = pending.keys.toList()
        for (k in keys) {
            pending.remove(k)?.completeExceptionally(err)
        }
    }

    fun call(method: String, params: JSONObject = JSONObject(), timeoutMs: Long = RPC_TIMEOUT_MS): JSONObject {
        val client = ensureConnected()
        val id = reqCounter.getAndIncrement()
        val future = CompletableFuture<JSONObject>()
        pending[id] = future
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", method)
            put("params", params)
            put("id", id)
        }
        try {
            val msg = MqttMessage(payload.toString().toByteArray(StandardCharsets.UTF_8)).apply {
                qos = 0
                isRetained = false
            }
            client.publish(activeTopics.requestTopic, msg)
            return future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            throw SnapmakerUnreachableException("Tiskárna ($sn) neodpověděla přes Snapmaker Cloud v časovém limitu.")
        } catch (e: MqttException) {
            throw SnapmakerUnreachableException("Odeslání přes Snapmaker Cloud selhalo: ${e.message ?: e.reasonCode}")
        } catch (e: java.util.concurrent.ExecutionException) {
            val cause = e.cause
            if (cause is SnapmakerCloudException) throw cause
            throw SnapmakerUnreachableException(cause?.message ?: "Chyba komunikace se Snapmaker Cloud")
        } finally {
            pending.remove(id)
        }
    }

    fun close() {
        val clientToClose = connectLock.withLock {
            closed = true
            cachedCert = null
            val c = mqttClient
            mqttClient = null
            c
        }
        failPendingForDisconnect("Snapmaker Cloud odpojeno")
        if (clientToClose != null) {
            Thread({
                runCatching { if (clientToClose.isConnected) clientToClose.disconnectForcibly(500) }
                runCatching { clientToClose.close() }
            }, "snapmaker-mqtt-close").apply { isDaemon = true }.start()
        }
    }
}

object SnapmakerSnapshotCrypto {
    fun isPlainImage(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val isJpeg = (bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xD8 &&
            (bytes[2].toInt() and 0xFF) == 0xFF
        val isPng = (bytes[0].toInt() and 0xFF) == 0x89 &&
            bytes[1].toInt() == 0x50 &&
            bytes[2].toInt() == 0x4E &&
            bytes[3].toInt() == 0x47
        return isJpeg || isPng
    }

    fun decodeHexSalt(saltHex: String): ByteArray {
        var clean = saltHex.trim()
        if (clean.startsWith("0x", ignoreCase = true)) clean = clean.substring(2)
        clean = clean.replace(Regex("\\s+"), "").lowercase(Locale.ROOT)
        if (clean.isEmpty()) return ByteArray(0)
        if (clean.length % 2 != 0) clean = "0$clean"
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "Invalid hex character in salt" }
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    fun decryptSnapshot(
        rawBytes: ByteArray,
        sn: String,
        pw: String?,
        saltHex: String?,
        iterations: Int?
    ): ByteArray {
        if (isPlainImage(rawBytes)) return rawBytes
        val cleanPw = pw.orEmpty()
        val cleanSalt = saltHex.orEmpty()
        val iter = iterations ?: 0
        if (cleanPw.isBlank() || cleanSalt.isBlank() || iter <= 0) {
            throw SnapmakerCloudException("Snímek z kamery je šifrovaný a chybí dešifrovací parametry.")
        }
        if (rawBytes.size <= 16) {
            throw SnapmakerCloudException("Neplatná velikost šifrovaného snímku (${rawBytes.size} B).")
        }
        val passwordChars = (sn + cleanPw).toCharArray()
        val saltBytes = decodeHexSalt(cleanSalt)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passwordChars, saltBytes, iter, 48 * 8)
        val derived = factory.generateSecret(spec).encoded
        val keyBytes = derived.copyOfRange(0, 32)
        val ivBytes = derived.copyOfRange(32, 48)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            IvParameterSpec(ivBytes)
        )
        val plain = try {
            cipher.doFinal(rawBytes, 16, rawBytes.size - 16)
        } catch (e: Exception) {
            throw SnapmakerCloudException("Dešifrování snímku selhalo (${e.message ?: "bad key"})")
        }
        if (!isPlainImage(plain)) {
            throw SnapmakerCloudException("Dešifrovaný snímek není platný obrázek JPEG/PNG.")
        }
        return plain
    }
}
