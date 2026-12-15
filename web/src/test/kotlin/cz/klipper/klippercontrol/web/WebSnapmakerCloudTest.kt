package cz.klipper.klippercontrol.web

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class WebSnapmakerCloudTest {

    @Test
    fun passwordHash_matchesSha256OfEmailNoncePassword() {
        val email = "user@example.com"
        val pass = "secret123"
        val expected = MessageDigest.getInstance("SHA-256")
            .digest("$email\$sm-nonce@$pass".toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, SnapmakerCloudAccount.passwordHash(email, pass))
    }

    @Test
    fun sha256Base64_and_normalizeRegion_workAsExpected() {
        val payload = "hello snapmaker".toByteArray(StandardCharsets.UTF_8)
        val expected = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(payload))
        assertEquals(expected, SnapmakerCloudAccount.sha256Base64(payload))

        assertEquals("cn", SnapmakerCloudAccount.normalizeRegion("CN"))
        assertEquals("cn", SnapmakerCloudAccount.normalizeRegion(" cn "))
        assertEquals("global", SnapmakerCloudAccount.normalizeRegion("global"))
        assertEquals("global", SnapmakerCloudAccount.normalizeRegion("unknown"))
        assertEquals("global", SnapmakerCloudAccount.normalizeRegion(null))
    }

    @Test
    fun extractTokenFromInput_handlesRawBearerQueryAndFragment() {
        assertEquals("tok123", SnapmakerCloudAccount.extractTokenFromInput("tok123"))
        assertEquals("tok123", SnapmakerCloudAccount.extractTokenFromInput("Bearer tok123"))
        assertEquals(
            "abc.def.ghi",
            SnapmakerCloudAccount.extractTokenFromInput("https://id.snapmaker.com/?from=orca&token=abc.def.ghi&ok=1")
        )
        assertEquals(
            "frag=1",
            SnapmakerCloudAccount.extractTokenFromInput("https://id.snapmaker.com/callback#token=frag%3D1")
        )
        assertEquals("", SnapmakerCloudAccount.extractTokenFromInput("   "))
    }

    @Test
    fun extractJwtExpirySec_parsesExpClaim() {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256"}""".toByteArray(StandardCharsets.UTF_8))
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"42","exp":1893456000}""".toByteArray(StandardCharsets.UTF_8))
        assertEquals(1893456000L, SnapmakerCloudAccount.extractJwtExpirySec("$header.$payload.sig"))
        assertNull(SnapmakerCloudAccount.extractJwtExpirySec("not-a-jwt"))
    }

    @Test
    fun tlsSupport_parsesAmazonRootAndPkcs8AndPkcs1AndSec1Keys() {
        val certs = SnapmakerTlsSupport.parsePemCertificates(SnapmakerTlsSupport.AMAZON_ROOT_CA1_PEM)
        assertEquals(1, certs.size)

        // 1. RSA PKCS#8 ("PRIVATE KEY") & PKCS#1 ("RSA PRIVATE KEY")
        val rsaGen = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val rsaPriv = rsaGen.generateKeyPair().private
        val rsaPkcs8B64 = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(rsaPriv.encoded)
        val rsaPkcs8Pem = "-----BEGIN PRIVATE KEY-----\n$rsaPkcs8B64\n-----END PRIVATE KEY-----"
        assertNotNull(SnapmakerTlsSupport.parsePemPrivateKey(rsaPkcs8Pem))

        val rsaPkcs1Der = extractPkcs8InnerOctetString(rsaPriv.encoded)
        val rsaPkcs1B64 = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(rsaPkcs1Der)
        val rsaPkcs1Pem = "-----BEGIN RSA PRIVATE KEY-----\n$rsaPkcs1B64\n-----END RSA PRIVATE KEY-----"
        assertNotNull(SnapmakerTlsSupport.parsePemPrivateKey(rsaPkcs1Pem))

        // 2. EC PKCS#8 ("PRIVATE KEY") & SEC1 ("EC PRIVATE KEY")
        val ecGen = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        val ecPriv = ecGen.generateKeyPair().private
        val ecPkcs8B64 = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(ecPriv.encoded)
        val ecPkcs8Pem = "-----BEGIN PRIVATE KEY-----\n$ecPkcs8B64\n-----END PRIVATE KEY-----"
        assertNotNull(SnapmakerTlsSupport.parsePemPrivateKey(ecPkcs8Pem))

        val ecSec1Der = extractPkcs8InnerOctetString(ecPriv.encoded)
        val ecSec1B64 = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(ecSec1Der)
        val ecSec1Pem = "-----BEGIN EC PRIVATE KEY-----\n$ecSec1B64\n-----END EC PRIVATE KEY-----"
        assertNotNull(SnapmakerTlsSupport.parsePemPrivateKey(ecSec1Pem))

        // Also build SSLSocketFactory with parsed key & cert and verify 0-arg createSocket() for Eclipse Paho
        val sslFactory = SnapmakerTlsSupport.buildSslSocketFactory(SnapmakerTlsSupport.AMAZON_ROOT_CA1_PEM, ecSec1Pem)
        assertNotNull(sslFactory)
        sslFactory.createSocket().use { sock ->
            assertNotNull(sock)
        }
    }

    @Test
    fun printerProfile_connectionModesAndBackupRoundtrip() {
        val lan = PrinterProfile(
            id = "p1",
            name = "U1",
            host = "192.168.1.50",
            port = "7125",
            remoteUrl = "u1.example.com",
            connectionMode = PrinterConnectionMode.LAN,
            snapmakerSn = "SNU10001"
        )
        assertEquals("http://192.168.1.50:7125", lan.effectiveEndpoint())
        assertEquals(
            listOf(PrinterConnectionMode.LAN, PrinterConnectionMode.CF, PrinterConnectionMode.SNAPMAKER_CLOUD),
            lan.availableModes()
        )

        val cf = lan.withConnectionMode(PrinterConnectionMode.CF)
        assertTrue(cf.useRemote)
        assertEquals("https://u1.example.com", cf.effectiveEndpoint())

        val sm = lan.withConnectionMode(PrinterConnectionMode.SNAPMAKER_CLOUD)
        assertFalse(sm.useRemote)
        assertTrue(sm.isSnapmakerCloud)
        assertEquals("", sm.effectiveEndpoint())

        // Legacy backup without connection_mode falls back to use_remote
        val legacyJson = JSONObject().apply {
            put("profiles", JSONArray().put(JSONObject().apply {
                put("id", "legacy-1")
                put("name", "Legacy")
                put("host", "10.0.0.5")
                put("remote_url", "https://remote.example.com")
                put("use_remote", true)
            }))
            put("activeProfileId", "legacy-1")
        }.toString()
        val parsedLegacy = WebConfigStore.importBackupJson(legacyJson).getOrThrow()
        assertEquals(PrinterConnectionMode.CF, parsedLegacy.profiles.single().connectionMode)

        // Snapmaker Cloud JSON roundtrip
        val smJson = JSONObject().apply {
            put("profiles", JSONArray().put(sm.toJsonObject()))
            put("activeProfileId", sm.id)
        }.toString()
        val parsedSm = WebConfigStore.importBackupJson(smJson).getOrThrow()
        val p = parsedSm.profiles.single()
        assertEquals(PrinterConnectionMode.SNAPMAKER_CLOUD, p.connectionMode)
        assertEquals("SNU10001", p.snapmakerSn)
        assertFalse(p.useRemote)
    }

    @Test
    fun mqttLink_resolveTopicMap_supportsDefaultAndCustomTopics() {
        val defaultMap = SnapmakerMqttLink.resolveTopicMap(null, "8110026082900254P2V5")
        assertEquals("8110026082900254P2V5/request", defaultMap.requestTopic)
        assertEquals("8110026082900254P2V5/response", defaultMap.responseTopic)
        assertEquals(
            mapOf(
                "8110026082900254P2V5/response" to "response",
                "8110026082900254P2V5/status" to "status",
                "8110026082900254P2V5/notification" to "notification"
            ),
            defaultMap.subscribeByKind
        )

        // Generic leading-slash topics from getMqttCert fall back to SN-prefixed topics
        val genericCert = SnapmakerMqttCert(
            endpoint = "example.iot.us-west-1.amazonaws.com",
            port = 8883,
            certPem = "cert",
            keyPem = "key",
            clientId = "cid",
            subscribeTopics = listOf("/config/response", "/response", "/status", "/notification"),
            publishTopics = listOf("/config/request", "/request")
        )
        val genericResolved = SnapmakerMqttLink.resolveTopicMap(genericCert, "SN123")
        assertEquals("SN123/request", genericResolved.requestTopic)
        assertEquals("SN123/response", genericResolved.responseTopic)

        // When broker provides explicit SN-prefixed topics, those are honored
        val prefixedCert = SnapmakerMqttCert(
            endpoint = "example.iot.us-west-1.amazonaws.com",
            port = 8883,
            certPem = "cert",
            keyPem = "key",
            clientId = "cid",
            subscribeTopics = listOf("dev/SN123/response", "dev/SN123/status", "dev/SN123/notification"),
            publishTopics = listOf("dev/SN123/request")
        )
        val prefixedResolved = SnapmakerMqttLink.resolveTopicMap(prefixedCert, "SN123")
        assertEquals("dev/SN123/request", prefixedResolved.requestTopic)
        assertEquals("dev/SN123/response", prefixedResolved.responseTopic)
        assertEquals(
            mapOf(
                "dev/SN123/response" to "response",
                "dev/SN123/status" to "status",
                "dev/SN123/notification" to "notification"
            ),
            prefixedResolved.subscribeByKind
        )
    }

    @Test
    fun fullBackupConfigRoundtrip_preservesSlicerModeMultiAceDashboardAndConnectionMode() {
        val cfg = WebConfig(
            profiles = listOf(
                PrinterProfile(
                    id = "sm1",
                    name = "Snapmaker U1",
                    host = "192.168.1.40",
                    port = "7125",
                    remoteUrl = "u1.example.com",
                    useRemote = false,
                    connectionMode = PrinterConnectionMode.SNAPMAKER_CLOUD,
                    snapmakerSn = "8110026082900254P2V5",
                    snapmakerDeviceId = "dev-42",
                    snapmakerDeviceName = "U1 Workshop"
                )
            ),
            activeProfileId = "sm1",
            mqttConfig = MqttConfig(host = "mqtt.local", port = "1884", user = "u", pass = "p"),
            languageCode = "cs",
            snapshotIntervalMs = 800L,
            mjpegFps = 15,
            cfCamMode = "snapshot",
            autoSwitchLanCf = false,
            dashboardCards = listOf(
                DashboardCardConfig(DashboardCardIds.PRINT_STATUS, enabled = true),
                DashboardCardConfig(DashboardCardIds.CAMERA, enabled = false)
            ),
            multiacePreflight = true,
            multiaceSelect = "on_mismatch",
            multiaceTolerance = "near",
            slicerMode = "full"
        )
        val json = WebConfigStore.toJson(cfg, includeExternalStores = false)
        val parsed = WebConfigStore.parseJson(json, applyExternalStores = false).getOrThrow()

        assertEquals("sm1", parsed.activeProfileId)
        assertEquals("cs", parsed.languageCode)
        assertEquals(800L, parsed.snapshotIntervalMs)
        assertEquals(15, parsed.mjpegFps)
        assertEquals("snapshot", parsed.cfCamMode)
        assertFalse(parsed.autoSwitchLanCf)
        assertTrue(parsed.multiacePreflight)
        assertEquals("on_mismatch", parsed.multiaceSelect)
        assertEquals("near", parsed.multiaceTolerance)
        assertEquals("full", parsed.slicerMode)
        assertEquals("mqtt.local", parsed.mqttConfig.host)
        assertEquals("1884", parsed.mqttConfig.port)
        val p = parsed.profiles.single()
        assertEquals(PrinterConnectionMode.SNAPMAKER_CLOUD, p.connectionMode)
        assertEquals("8110026082900254P2V5", p.snapmakerSn)
        assertEquals("dev-42", p.snapmakerDeviceId)
        assertEquals("U1 Workshop", p.snapmakerDeviceName)
        assertFalse(parsed.dashboardCards.first { it.id == DashboardCardIds.CAMERA }.enabled)
        assertTrue(parsed.dashboardCards.first { it.id == DashboardCardIds.PRINT_STATUS }.enabled)
    }

    @Test
    fun snapmakerSession_and_webTheme_exportImportRoundtrip() {
        val tempFile = java.io.File.createTempFile("sm_cloud_test_", ".json")
        try {
            val acc1 = SnapmakerCloudAccount(tempFile)
            val payload = JSONObject().apply {
                put("region", "CN")
                put("email", "maker@example.com")
                put("access_token", "access-xyz")
                put("refresh_token", "refresh-abc")
                put("expires_at", 1900000000L)
            }
            val imported = acc1.importSessionJson(payload)
            assertNotNull(imported)
            assertEquals("cn", imported!!.region)
            assertEquals("maker@example.com", imported.email)

            val acc2 = SnapmakerCloudAccount(tempFile)
            val exported = acc2.exportSessionJson()
            assertNotNull(exported)
            assertEquals("cn", exported!!.getString("region"))
            assertEquals("access-xyz", exported.getString("access_token"))
            assertEquals("refresh-abc", exported.getString("refresh_token"))
            assertEquals(1900000000L, exported.getLong("expires_at"))
        } finally {
            tempFile.delete()
        }

        val theme = WebThemeConfig(
            presetId = "midnight",
            layoutDensity = "compact",
            navStyle = "top",
            fontFamily = "mono",
            vars = mapOf("--accent" to "#a78bfa"),
            customCss = ".card{border-radius:10px;}"
        )
        val themeRoundtrip = WebThemeStore.fromJsonObject(WebThemeStore.toJsonObject(theme))
        assertEquals(theme, themeRoundtrip)
    }

    @Test
    fun snapmakerSnapshotCrypto_handlesPlainAndEncryptedSnapshots() {
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
        assertArrayEquals(fakeJpeg, SnapmakerSnapshotCrypto.decryptSnapshot(fakeJpeg, "SN123", null, null, null))

        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
        assertArrayEquals(fakePng, SnapmakerSnapshotCrypto.decryptSnapshot(fakePng, "SN123", null, null, null))

        // Encrypt using OpenSSL-style Salted__ 16-byte prefix + PBKDF2-HMAC-SHA256(sn + pw, salt, iter, 48 bytes)
        val sn = "8110026082900254P2V5"
        val pw = "camSecretPw99"
        val saltHex = "0x0A1B2C3D4E5F6071"
        val saltBytes = SnapmakerSnapshotCrypto.decodeHexSalt(saltHex)
        assertEquals(8, saltBytes.size)
        // Odd length hex normalization
        assertArrayEquals(byteArrayOf(0x0A, 0xBC.toByte()), SnapmakerSnapshotCrypto.decodeHexSalt("abc"))

        val iterations = 1000
        val factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(
            javax.crypto.spec.PBEKeySpec((sn + pw).toCharArray(), saltBytes, iterations, 48 * 8)
        ).encoded
        val cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(derived.copyOfRange(0, 32), "AES"),
            javax.crypto.spec.IvParameterSpec(derived.copyOfRange(32, 48))
        )
        val header = "Salted__12345678".toByteArray(StandardCharsets.US_ASCII)
        assertEquals(16, header.size)
        val encrypted = header + cipher.doFinal(fakeJpeg)

        val decrypted = SnapmakerSnapshotCrypto.decryptSnapshot(encrypted, sn, pw, saltHex, iterations)
        assertArrayEquals(fakeJpeg, decrypted)

        // Wrong SN/password must fail
        var failed = false
        try {
            SnapmakerSnapshotCrypto.decryptSnapshot(encrypted, "WRONG_SN", pw, saltHex, iterations)
        } catch (_: SnapmakerCloudException) {
            failed = true
        }
        assertTrue(failed)
    }

    private fun extractPkcs8InnerOctetString(pkcs8: ByteArray): ByteArray {
        fun readLen(buf: ByteArray, idx: Int): Pair<Int, Int> {
            val first = buf[idx].toInt() and 0xFF
            if (first < 0x80) return first to (idx + 1)
            val cnt = first and 0x7F
            var len = 0
            for (i in 0 until cnt) len = (len shl 8) or (buf[idx + 1 + i].toInt() and 0xFF)
            return len to (idx + 1 + cnt)
        }
        var pos = readLen(pkcs8, 1).second // skip outer SEQUENCE
        // skip version INTEGER (0x02)
        val (vLen, vStart) = readLen(pkcs8, pos + 1)
        pos = vStart + vLen
        // skip AlgorithmIdentifier SEQUENCE (0x30)
        val (aLen, aStart) = readLen(pkcs8, pos + 1)
        pos = aStart + aLen
        // read OCTET STRING (0x04)
        assertEquals(0x04, pkcs8[pos].toInt() and 0xFF)
        val (oLen, oStart) = readLen(pkcs8, pos + 1)
        return pkcs8.copyOfRange(oStart, oStart + oLen)
    }
}
