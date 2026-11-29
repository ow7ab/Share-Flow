package com.example.shareflow.data.update

import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.util.jar.JarFile

/**
 * Cryptographic X.509 signing certificate SHA-256 extractor for Android APK packages.
 *
 * Serves as a deterministic fallback when `PackageManager.getPackageArchiveInfo` or
 * `PackageManager.getPackageInfo` fails to populate `signingInfo` / `signatures` on certain
 * Android 9+ OEM builds (such as MIUI/HyperOS) or APK Signature Scheme v2/v3-only packages.
 *
 * Security invariants:
 * - Strictly validates ZIP EOCD, APK Signing Block magic (`"APK Sig Block 42"`), matching
 *   header/footer block sizes, and bounds-checked length prefixes (capped at 32 MiB).
 * - Parses every extracted DER blob through `CertificateFactory.getInstance("X.509")` before
 *   computing its SHA-256 digest.
 * - Falls back to verified v1 JAR entries (`JarFile(apkFile, verify = true)`) only if no
 *   v2/v3/v3.1 APK Signing Block certificates are present.
 */
object ApkSigningCertificateExtractor {

    private const val ZIP_EOCD_MIN_SIZE = 22
    private const val ZIP_MAX_COMMENT_LENGTH = 65_535
    private const val ZIP_EOCD_SIGNATURE = 0x06054b50
    private const val APK_SIG_BLOCK_FOOTER_SIZE = 24
    private const val APK_SIG_BLOCK_MAGIC_LO = 0x20676953204b5041L // "APK Sig "
    private const val APK_SIG_BLOCK_MAGIC_HI = 0x3234206b636f6c42L // "Block 42"
    private const val MAX_APK_SIGNING_BLOCK_BYTES = 32L * 1024L * 1024L // 32 MiB DoS cap

    internal const val APK_SIG_SCHEME_V2_BLOCK_ID = 0x7109871a
    internal const val APK_SIG_SCHEME_V3_BLOCK_ID = 0xf05368c0.toInt()
    internal const val APK_SIG_SCHEME_V31_BLOCK_ID = 0x1b93ad61

    private val SUPPORTED_SCHEME_IDS = setOf(
        APK_SIG_SCHEME_V2_BLOCK_ID,
        APK_SIG_SCHEME_V3_BLOCK_ID,
        APK_SIG_SCHEME_V31_BLOCK_ID
    )

    fun extractCertSha256Digests(apkFile: File): Set<String> {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() < ZIP_EOCD_MIN_SIZE) {
            return emptySet()
        }

        val v2v3Digests = runCatching { extractFromApkSigningBlock(apkFile) }.getOrDefault(emptySet())
        if (v2v3Digests.isNotEmpty()) {
            return v2v3Digests
        }

        return runCatching { extractFromVerifiedJarV1(apkFile) }.getOrDefault(emptySet())
    }

    internal fun extractFromApkSigningBlock(apkFile: File): Set<String> {
        RandomAccessFile(apkFile, "r").use { raf ->
            val fileLength = raf.length()
            val centralDirOffset = findZipCentralDirOffset(raf, fileLength) ?: return emptySet()
            if (centralDirOffset < APK_SIG_BLOCK_FOOTER_SIZE + 8L || centralDirOffset > fileLength) {
                return emptySet()
            }

            val footerBytes = ByteArray(APK_SIG_BLOCK_FOOTER_SIZE)
            raf.seek(centralDirOffset - APK_SIG_BLOCK_FOOTER_SIZE)
            raf.readFully(footerBytes)
            val footerBuf = ByteBuffer.wrap(footerBytes).order(ByteOrder.LITTLE_ENDIAN)
            val sizeOfBlockFooter = footerBuf.long
            val magicLo = footerBuf.long
            val magicHi = footerBuf.long
            if (magicLo != APK_SIG_BLOCK_MAGIC_LO || magicHi != APK_SIG_BLOCK_MAGIC_HI) {
                return emptySet()
            }
            if (sizeOfBlockFooter < APK_SIG_BLOCK_FOOTER_SIZE.toLong() ||
                sizeOfBlockFooter > MAX_APK_SIGNING_BLOCK_BYTES
            ) {
                return emptySet()
            }

            val totalBlockSize = sizeOfBlockFooter + 8L
            val blockStartOffset = centralDirOffset - totalBlockSize
            if (blockStartOffset < 0L) {
                return emptySet()
            }

            val headerSizeBytes = ByteArray(8)
            raf.seek(blockStartOffset)
            raf.readFully(headerSizeBytes)
            val sizeOfBlockHeader = ByteBuffer.wrap(headerSizeBytes).order(ByteOrder.LITTLE_ENDIAN).long
            if (sizeOfBlockHeader != sizeOfBlockFooter) {
                return emptySet()
            }

            val pairsLengthLong = sizeOfBlockFooter - APK_SIG_BLOCK_FOOTER_SIZE.toLong()
            if (pairsLengthLong <= 0L || pairsLengthLong > MAX_APK_SIGNING_BLOCK_BYTES) {
                return emptySet()
            }

            val pairsBytes = ByteArray(pairsLengthLong.toInt())
            raf.readFully(pairsBytes)
            return parseSigningBlockPairs(pairsBytes)
        }
    }

    internal fun parseSigningBlockPairs(pairsBytes: ByteArray): Set<String> {
        val buf = ByteBuffer.wrap(pairsBytes).order(ByteOrder.LITTLE_ENDIAN)
        val digests = linkedSetOf<String>()
        val certFactory = CertificateFactory.getInstance("X.509")
        val sha256 = MessageDigest.getInstance("SHA-256")

        while (buf.remaining() >= 12) {
            val pairLen = buf.long
            if (pairLen < 4L || pairLen > buf.remaining().toLong()) {
                break
            }
            val blockId = buf.int
            val valueLen = (pairLen - 4L).toInt()
            val valueEndPos = buf.position() + valueLen

            if (blockId in SUPPORTED_SCHEME_IDS) {
                val slice = buf.slice().order(ByteOrder.LITTLE_ENDIAN)
                slice.limit(valueLen)
                extractCertsFromSchemeBlock(slice, certFactory, sha256, digests)
            }
            buf.position(valueEndPos)
        }
        return digests
    }

    private fun extractCertsFromSchemeBlock(
        block: ByteBuffer,
        certFactory: CertificateFactory,
        sha256: MessageDigest,
        outDigests: MutableSet<String>
    ) {
        val signers = readLengthPrefixedSlice(block) ?: return
        while (signers.hasRemaining()) {
            val signer = readLengthPrefixedSlice(signers) ?: break
            val signedData = readLengthPrefixedSlice(signer) ?: continue
            if (readLengthPrefixedSlice(signedData) == null) continue
            val certificates = readLengthPrefixedSlice(signedData) ?: continue
            while (certificates.hasRemaining()) {
                val certSlice = readLengthPrefixedSlice(certificates) ?: break
                val derBytes = ByteArray(certSlice.remaining())
                certSlice.get(derBytes)
                if (derBytes.isEmpty()) continue
                val digestHex = runCatching {
                    val parsedCert = certFactory.generateCertificate(ByteArrayInputStream(derBytes))
                    sha256.reset()
                    sha256.digest(parsedCert.encoded).joinToString("") { "%02x".format(it) }
                }.getOrNull()
                if (digestHex != null) {
                    outDigests.add(digestHex)
                }
            }
        }
    }

    private fun readLengthPrefixedSlice(buf: ByteBuffer): ByteBuffer? {
        if (buf.remaining() < 4) return null
        val len = buf.int
        if (len < 0 || len > buf.remaining()) return null
        val start = buf.position()
        val slice = buf.slice().order(ByteOrder.LITTLE_ENDIAN)
        slice.limit(len)
        buf.position(start + len)
        return slice
    }

    private fun findZipCentralDirOffset(raf: RandomAccessFile, fileLength: Long): Long? {
        if (fileLength < ZIP_EOCD_MIN_SIZE) return null
        val maxSearchWindow = minOf(fileLength, (ZIP_EOCD_MIN_SIZE + ZIP_MAX_COMMENT_LENGTH).toLong()).toInt()
        val windowStart = fileLength - maxSearchWindow
        val tail = ByteArray(maxSearchWindow)
        raf.seek(windowStart)
        raf.readFully(tail)
        val buf = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)

        for (pos in (maxSearchWindow - ZIP_EOCD_MIN_SIZE) downTo 0) {
            if (buf.getInt(pos) == ZIP_EOCD_SIGNATURE) {
                val commentLen = buf.getShort(pos + 20).toInt() and 0xFFFF
                if (pos + ZIP_EOCD_MIN_SIZE + commentLen == maxSearchWindow) {
                    return buf.getInt(pos + 16).toLong() and 0xFFFFFFFFL
                }
            }
        }
        return null
    }

    private fun extractFromVerifiedJarV1(apkFile: File): Set<String> {
        val digests = linkedSetOf<String>()
        val sha256 = MessageDigest.getInstance("SHA-256")
        JarFile(apkFile, true).use { jar ->
            val targetEntry = jar.getJarEntry("AndroidManifest.xml")
                ?: jar.entries().asSequence().firstOrNull { entry ->
                    !entry.isDirectory && !entry.name.startsWith("META-INF/", ignoreCase = true)
                }
                ?: return emptySet()

            val discardBuffer = ByteArray(8192)
            jar.getInputStream(targetEntry).use { input ->
                while (input.read(discardBuffer) >= 0) {
                    // draining stream triggers cryptographic digest verification
                }
            }

            targetEntry.certificates?.forEach { cert ->
                runCatching {
                    sha256.reset()
                    sha256.digest(cert.encoded).joinToString("") { "%02x".format(it) }
                }.getOrNull()?.let { digests.add(it) }
            }
        }
        return digests
    }
}
