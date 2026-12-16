package com.example.shareflow.network.qr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import com.example.shareflow.core.common.Clock
import com.example.shareflow.domain.model.HotspotSecurityType
import com.example.shareflow.domain.model.SmartConnectionErrorCode
import com.example.shareflow.domain.model.SmartStrategyType
import com.example.shareflow.network.TransferProtocol
import com.example.shareflow.network.security.AndroidDeviceIdentityManager
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartQrPairingProtocolTest {

    private class FakeClock(initial: Long = 1_760_000_000_000L) : Clock {
        val now = AtomicLong(initial)
        override fun nowEpochMillis(): Long = now.get()
        fun advanceBy(millis: Long) {
            now.addAndGet(millis)
        }
    }

    @Test
    fun `v3 signed URI and manual SF3 code round-trip preserves all fields and verifies ECDSA signature`() {
        val clock = FakeClock()
        val receiverIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val senderIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val receiverProtocol = SmartQrPairingProtocol(receiverIdentity, clock)
        val senderProtocol = SmartQrPairingProtocol(senderIdentity, clock)

        val payload = receiverProtocol.createSessionPayload(
            displayName = "Pixel Receiver",
            serviceName = "ShareFlow-ABCD-1234",
            servicePort = 45678,
            preferredStrategy = SmartStrategyType.LOCAL_ONLY_HOTSPOT,
            ssid = "AndroidShare_9912",
            passphrase = "s3cr3tPassphrase!99",
            securityType = HotspotSecurityType.WPA2_PSK,
            hostAddressHint = "192.168.137.1",
            ttlMillis = 120_000L
        )

        val uri = receiverProtocol.encodeToUri(payload)
        assertTrue(SmartQrPairingProtocol.isSmartV3Payload(uri))

        val parsedFromUri = senderProtocol.parseAndValidate(
            rawInput = uri,
            localDeviceId = senderIdentity.getLocalIdentity().deviceId
        )
        assertTrue("Expected valid URI parse, got $parsedFromUri", parsedFromUri is SmartQrParseResult.Valid)
        val decodedUri = (parsedFromUri as SmartQrParseResult.Valid).payload
        assertEquals(TransferProtocol.SMART_QR_PROTOCOL_VERSION, decodedUri.protocolVersion)
        assertEquals(payload.sessionId, decodedUri.sessionId)
        assertEquals(payload.deviceId, decodedUri.deviceId)
        assertEquals("AndroidShare_9912", decodedUri.ssid)
        assertEquals("s3cr3tPassphrase!99", decodedUri.passphrase)
        assertEquals(HotspotSecurityType.WPA2_PSK, decodedUri.securityType)
        assertEquals(45678, decodedUri.servicePort)
        assertEquals(payload.pairingToken, decodedUri.pairingToken)
        assertEquals(payload.ephemeralPublicKey, decodedUri.ephemeralPublicKey)

        // Manual SF3-... code round-trip
        val manualCode = receiverProtocol.encodeManualPairingCode(payload)
        assertTrue(manualCode.startsWith(SmartQrPairingProtocol.MANUAL_CODE_PREFIX))
        assertTrue(SmartQrPairingProtocol.isSmartV3Payload(manualCode))

        val parsedFromManual = senderProtocol.parseAndValidate(
            rawInput = manualCode,
            localDeviceId = senderIdentity.getLocalIdentity().deviceId
        )
        assertTrue("Expected valid manual code parse, got $parsedFromManual", parsedFromManual is SmartQrParseResult.Valid)
        assertEquals(payload.sessionId, (parsedFromManual as SmartQrParseResult.Valid).payload.sessionId)
    }

    @Test
    fun `rejects expired tampered replayed invalid and self-paired QR codes`() {
        val clock = FakeClock()
        val receiverIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val senderIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val receiverProtocol = SmartQrPairingProtocol(receiverIdentity, clock)
        val senderProtocol = SmartQrPairingProtocol(senderIdentity, clock)

        val payload = receiverProtocol.createSessionPayload(
            displayName = "Galaxy Receiver",
            serviceName = "ShareFlow-TEST-0001",
            servicePort = 41234,
            preferredStrategy = SmartStrategyType.LOCAL_ONLY_HOTSPOT,
            ssid = "LocalShare_77",
            passphrase = "UniqueSecretPassword88",
            securityType = HotspotSecurityType.WPA2_PSK,
            ttlMillis = 30_000L
        )
        val uri = receiverProtocol.encodeToUri(payload)

        // 1. Self-pairing rejection
        val selfRes = receiverProtocol.parseAndValidate(
            rawInput = uri,
            localDeviceId = receiverIdentity.getLocalIdentity().deviceId
        )
        assertTrue(selfRes is SmartQrParseResult.Rejected)
        assertEquals(SmartConnectionErrorCode.SELF_PAIRING, (selfRes as SmartQrParseResult.Rejected).errorCode)

        // 2. Tampered port rejected by ECDSA signature verification
        val tamperedUri = uri.replace("port=41234", "port=49999")
        val tamperedRes = senderProtocol.parseAndValidate(
            rawInput = tamperedUri,
            localDeviceId = senderIdentity.getLocalIdentity().deviceId
        )
        assertTrue(tamperedRes is SmartQrParseResult.Rejected)
        assertEquals(SmartConnectionErrorCode.TAMPERED_QR, (tamperedRes as SmartQrParseResult.Rejected).errorCode)

        // 3. Invalid URI / garbage input rejected
        val invalidRes = senderProtocol.parseAndValidate(
            rawInput = "https://example.com/not-shareflow",
            localDeviceId = senderIdentity.getLocalIdentity().deviceId
        )
        assertTrue(invalidRes is SmartQrParseResult.Rejected)
        assertEquals(SmartConnectionErrorCode.INVALID_QR, (invalidRes as SmartQrParseResult.Rejected).errorCode)

        // 4. Single-use replay rejected after markConsumedOnSender
        val firstValid = senderProtocol.parseAndValidate(
            rawInput = uri,
            localDeviceId = senderIdentity.getLocalIdentity().deviceId
        )
        assertTrue(firstValid is SmartQrParseResult.Valid)
        senderProtocol.markConsumedOnSender(payload.sessionId)

        val replayRes = senderProtocol.parseAndValidate(
            rawInput = uri,
            localDeviceId = senderIdentity.getLocalIdentity().deviceId
        )
        assertTrue(replayRes is SmartQrParseResult.Rejected)
        assertEquals(SmartConnectionErrorCode.REPLAYED_QR, (replayRes as SmartQrParseResult.Rejected).errorCode)

        // 5. Expired QR rejected
        val freshPayload = receiverProtocol.createSessionPayload(
            displayName = "Galaxy Receiver",
            serviceName = "ShareFlow-TEST-0002",
            servicePort = 41235,
            preferredStrategy = SmartStrategyType.EXISTING_LOCAL_WIFI,
            ttlMillis = 15_000L
        )
        val freshUri = receiverProtocol.encodeToUri(freshPayload)
        clock.advanceBy(20_000L)
        val expiredRes = senderProtocol.parseAndValidate(
            rawInput = freshUri,
            localDeviceId = senderIdentity.getLocalIdentity().deviceId
        )
        assertTrue(expiredRes is SmartQrParseResult.Rejected)
        assertEquals(SmartConnectionErrorCode.STALE_OR_EXPIRED_QR, (expiredRes as SmartQrParseResult.Rejected).errorCode)
    }

    @Test
    fun `redacted summary never leaks secrets and QR bitmap encodes and decodes cleanly`() {
        val receiverIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val protocol = SmartQrPairingProtocol(receiverIdentity)
        val payload = protocol.createSessionPayload(
            displayName = "ShareFlow Pro",
            serviceName = "ShareFlow-BMP-01",
            servicePort = 42000,
            preferredStrategy = SmartStrategyType.LOCAL_ONLY_HOTSPOT,
            ssid = "AndroidShare_555",
            passphrase = "DO_NOT_LOG_THIS_PASSWORD_123",
            securityType = HotspotSecurityType.WPA2_PSK
        )

        val redacted = payload.toRedactedSummary()
        assertFalse("Redacted summary must never contain passphrase", redacted.contains("DO_NOT_LOG_THIS_PASSWORD_123"))
        assertFalse("Redacted summary must never contain pairing token", redacted.contains(payload.pairingToken))

        val uri = protocol.encodeToUri(payload)
        val bitmap = QrCodeCodec.renderQrBitmap(payload = uri, sizePx = 512)
        assertNotNull("QR bitmap should render cleanly", bitmap)
        val decoded = QrCodeCodec.decodeFromBitmap(bitmap!!)
        bitmap.recycle()
        assertEquals(uri, decoded)
    }

    @Test
    fun `qr bitmap round-trip handles short payloads and long V3 signed URIs across sizes`() {
        val receiverIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val senderIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val receiverProtocol = SmartQrPairingProtocol(receiverIdentity)
        val senderProtocol = SmartQrPairingProtocol(senderIdentity)

        // Short payloads
        val shortPayloads = listOf(
            "SF3-SHORT",
            "shareflow://pair?v=2&host=192.168.43.1&port=48721&tok=tok123",
            "https://shareflow.local/ping"
        )
        for (shortPayload in shortPayloads) {
            val bmp = QrCodeCodec.renderQrBitmap(payload = shortPayload, sizePx = 320)
            assertNotNull("Short payload should render bitmap", bmp)
            try {
                assertEquals(shortPayload, QrCodeCodec.decodeFromBitmap(bmp!!))
            } finally {
                bmp?.recycle()
            }
        }

        // Long signed V3 URI across all supported render sizes
        val v3Payload = receiverProtocol.createSessionPayload(
            displayName = "ShareFlow Long Receiver Device",
            serviceName = "ShareFlow-LONG-9988",
            servicePort = 45901,
            preferredStrategy = SmartStrategyType.LOCAL_ONLY_HOTSPOT,
            ssid = "DIRECT-SF-AndroidShare_9988",
            passphrase = "VeryLongGeneratedPassphraseForV3Testing_9876",
            securityType = HotspotSecurityType.WPA2_PSK,
            hostAddressHint = "192.168.49.1"
        )
        val v3Uri = receiverProtocol.encodeToUri(v3Payload)
        assertTrue("Expected long V3 URI >= 550 chars", v3Uri.length >= 550)

        for (sizePx in listOf(256, 384, 512, 768, 960, 1024)) {
            val bitmap = QrCodeCodec.renderQrBitmap(payload = v3Uri, sizePx = sizePx)
            assertNotNull("V3 URI bitmap at sizePx=$sizePx must render", bitmap)
            try {
                val decoded = QrCodeCodec.decodeFromBitmap(bitmap!!)
                assertEquals("Failed decode at sizePx=$sizePx", v3Uri, decoded)
                val validated = senderProtocol.parseAndValidate(
                    rawInput = decoded!!,
                    localDeviceId = senderIdentity.getLocalIdentity().deviceId
                )
                assertTrue("Decoded V3 QR must pass ECDSA validation at sizePx=$sizePx", validated is SmartQrParseResult.Valid)
            } finally {
                bitmap?.recycle()
            }
        }
    }

    @Test
    fun `qr bitmap round-trip preserves UTF-8 Arabic names and special URL characters`() {
        val receiverIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val senderIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val receiverProtocol = SmartQrPairingProtocol(receiverIdentity)
        val senderProtocol = SmartQrPairingProtocol(senderIdentity)

        val arabicPayload = receiverProtocol.createSessionPayload(
            displayName = "جهاز أحمد — مشاركة سريعة",
            serviceName = "ShareFlow-AR-01",
            servicePort = 43210,
            preferredStrategy = SmartStrategyType.LOCAL_ONLY_HOTSPOT,
            ssid = "AndroidAP_مشاركة+سريعة",
            passphrase = "P@ss+w0rd&%#!=?99",
            securityType = HotspotSecurityType.WPA2_PSK,
            hostAddressHint = "192.168.43.1"
        )
        val arabicUri = receiverProtocol.encodeToUri(arabicPayload)
        val arabicBmp = QrCodeCodec.renderQrBitmap(payload = arabicUri, sizePx = 512)
        assertNotNull(arabicBmp)
        try {
            val decodedUri = QrCodeCodec.decodeFromBitmap(arabicBmp!!)
            assertEquals(arabicUri, decodedUri)
            val parsed = senderProtocol.parseAndValidate(
                rawInput = decodedUri!!,
                localDeviceId = senderIdentity.getLocalIdentity().deviceId
            )
            assertTrue("Arabic/special V3 QR must parse & verify ECDSA", parsed is SmartQrParseResult.Valid)
            val validPayload = (parsed as SmartQrParseResult.Valid).payload
            assertEquals("جهاز أحمد — مشاركة سريعة", validPayload.displayName)
            assertEquals("AndroidAP_مشاركة+سريعة", validPayload.ssid)
            assertEquals("P@ss+w0rd&%#!=?99", validPayload.passphrase)
        } finally {
            arabicBmp?.recycle()
        }

        // Direct raw UTF-8 Arabic + special chars string (without URL encoding)
        val rawUtf8 = "مشاركة الملفات ⚡ جهاز + أندرويد & إرسال=سريع?نعم/لا#1"
        val rawBmp = QrCodeCodec.renderQrBitmap(payload = rawUtf8, sizePx = 512)
        assertNotNull(rawBmp)
        try {
            assertEquals(rawUtf8, QrCodeCodec.decodeFromBitmap(rawBmp!!))
        } finally {
            rawBmp?.recycle()
        }
    }

    @Test
    fun `repeated V3 QR bitmap encode and decode succeeds reliably across 50 fresh sessions`() {
        val receiverIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val protocol = SmartQrPairingProtocol(receiverIdentity)

        repeat(50) { index ->
            val payload = protocol.createSessionPayload(
                displayName = "Device #$index",
                serviceName = "ShareFlow-REP-$index",
                servicePort = 42000 + index,
                preferredStrategy = SmartStrategyType.LOCAL_ONLY_HOTSPOT,
                ssid = "AndroidShare_${100 + index}",
                passphrase = "SessionSecret_${index}_!@#",
                securityType = HotspotSecurityType.WPA2_PSK
            )
            val uri = protocol.encodeToUri(payload)
            val bitmap = QrCodeCodec.renderQrBitmap(payload = uri, sizePx = 512)
            assertNotNull("Iteration $index failed to render QR bitmap", bitmap)
            try {
                val decoded = QrCodeCodec.decodeFromBitmap(bitmap!!)
                assertEquals("Iteration $index failed QR decode round-trip", uri, decoded)
            } finally {
                bitmap?.recycle()
            }
        }
    }

    @Test
    fun `qr bitmap codec handles null recycled blank invalid inputs and normal transformations`() {
        // Null, invalid, blank, and recycled inputs
        assertNull(QrCodeCodec.renderQrBitmap(payload = "", sizePx = 512))
        assertNull(QrCodeCodec.renderQrBitmap(payload = "   ", sizePx = 512))
        assertNull(QrCodeCodec.renderQrBitmap(payload = "shareflow://pair?v=3", sizePx = 0))
        assertNull(QrCodeCodec.renderQrBitmap(payload = "shareflow://pair?v=3", sizePx = -100))
        assertNull(QrCodeCodec.decodeFromBitmap(null))

        val blankBitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        try {
            assertNull(QrCodeCodec.decodeFromBitmap(blankBitmap))
        } finally {
            blankBitmap.recycle()
        }
        assertNull("Recycled bitmap must safely return null", QrCodeCodec.decodeFromBitmap(blankBitmap))

        // Transformations on a long V3 QR bitmap: PNG round-trip, 90-deg rotation, padded screenshot, and upscaling
        val receiverIdentity = AndroidDeviceIdentityManager(preferAndroidKeystore = false)
        val protocol = SmartQrPairingProtocol(receiverIdentity)
        val payload = protocol.createSessionPayload(
            displayName = "Transform Tester",
            serviceName = "ShareFlow-XFM-01",
            servicePort = 44555,
            preferredStrategy = SmartStrategyType.LOCAL_ONLY_HOTSPOT,
            ssid = "AndroidShare_XFM",
            passphrase = "TransformPassphrase_42",
            securityType = HotspotSecurityType.WPA2_PSK
        )
        val uri = protocol.encodeToUri(payload)
        val baseBitmap = QrCodeCodec.renderQrBitmap(payload = uri, sizePx = 512)!!
        try {
            // 1. PNG compression/decompression (exact gallery share path)
            val pngBytes = ByteArrayOutputStream().use { out ->
                baseBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
            val pngDecodedBmp = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.size)
            assertNotNull(pngDecodedBmp)
            try {
                assertEquals(uri, QrCodeCodec.decodeFromBitmap(pngDecodedBmp!!))
            } finally {
                pngDecodedBmp?.recycle()
            }

            // 2. 90-degree clockwise pixel rotation
            val w = baseBitmap.width
            val h = baseBitmap.height
            val srcPx = IntArray(w * h)
            baseBitmap.getPixels(srcPx, 0, w, 0, 0, w, h)
            val rotPx = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    rotPx[x * h + (h - 1 - y)] = srcPx[y * w + x]
                }
            }
            val rotatedBmp = Bitmap.createBitmap(rotPx, h, w, Bitmap.Config.ARGB_8888)
            try {
                assertEquals(uri, QrCodeCodec.decodeFromBitmap(rotatedBmp))
            } finally {
                rotatedBmp.recycle()
            }

            // 3. Screenshot-style padded canvas around QR bitmap
            val paddedBmp = Bitmap.createBitmap(720, 900, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(paddedBmp)
                canvas.drawColor(Color.rgb(244, 246, 250))
                canvas.drawBitmap(baseBitmap, 104f, 190f, null)
                assertEquals(uri, QrCodeCodec.decodeFromBitmap(paddedBmp))
            } finally {
                paddedBmp.recycle()
            }

            // 4. Nearest-neighbor downscale/upscale
            val scaledBmp = Bitmap.createScaledBitmap(baseBitmap, 720, 720, false)
            try {
                assertEquals(uri, QrCodeCodec.decodeFromBitmap(scaledBmp))
            } finally {
                scaledBmp.recycle()
            }
        } finally {
            baseBitmap.recycle()
        }
    }
}
