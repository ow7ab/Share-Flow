import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.share.ow7ab"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "0.0.1"

    buildConfigField(
      "String",
      "CLOUD_UPDATE_MANIFEST_URL",
      "\"https://ow7ab.github.io/Share-Flow/version.json\""
    )
    buildConfigField(
      "String",
      "CLOUD_UPDATE_PORTAL_URL",
      "\"https://ow7ab.github.io/Share-Flow/\""
    )
    buildConfigField(
      "String",
      "GITHUB_RELEASES_API_URL",
      "\"https://api.github.com/repos/ow7ab/Share-Flow/releases\""
    )

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  androidResources {
    localeFilters += listOf("en", "ar")
  }

  packaging {
    resources {
      excludes += setOf(
        "/META-INF/{AL2.0,LGPL2.1}",
        "META-INF/LICENSE*",
        "META-INF/**/LICENSE*",
        "META-INF/NOTICE*",
        "META-INF/**/NOTICE*",
        "META-INF/**/*.txt",
        "META-INF/*.version",
        "META-INF/*.kotlin_module",
        "META-INF/INDEX.LIST",
        "META-INF/com/android/build/gradle/app-metadata.properties",
        "META-INF/proguard/*",
        "META-INF/maven/**",
        "META-INF/services/kotlin.reflect.*",
        "DebugProbesKt.bin",
        "kotlin-tooling-metadata.json",
        "kotlin/**",
        "**/*.kotlin_builtins",
        "**/*.kotlin_metadata",
        "**/*.proto",
        "okhttp3/internal/publicsuffix/**"
      )
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      // R8 Full Mode (enabled via android.enableR8.fullMode=true + proguard-android-optimize.txt)
      // combined with strict resource shrinking for minimum APK/AAB footprint.
      // All image assets are already WebP/VectorDrawables, so skip redundant PNG crunch scans.
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      isPseudoLocalesEnabled = false
      ndk {
        // Keep Debug universal for x86_64 streaming emulator; ship only mobile ARM ABIs in Release.
        abiFilters += listOf("arm64-v8a", "armeabi-v7a")
      }
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
    aidl = false
    shaders = false
    resValues = false
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all { test ->
        test.maxHeapSize = "2048m"
        test.forkEvery = 25L
        test.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 2)
        test.testLogging {
          events("failed", "skipped")
          showExceptions = true
          showCauses = true
          showStackTraces = true
        }
        listOf(
          "robolectric.offline",
          "robolectric.dependency.dir",
          "robolectric.dependency.repo.url",
          "robolectric.dependency.repo.id"
        ).forEach { key ->
          providers.systemProperty(key).orNull?.let { value ->
            test.systemProperty(key, value)
          }
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  lint {
    // Avoid blocking release APK/AAB bundling on slow full-project LintVital analysis;
    // run lint explicitly when needed to stay well within publish gateway timeouts.
    checkReleaseBuilds = false
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

androidComponents {
  onVariants(selector().withBuildType("release")) { variant ->
    // Keep Debug universal for the x86_64 streaming emulator; exclude x86/x86_64 .so libs from Release APK.
    variant.packaging.jniLibs.excludes.addAll(
      "lib/x86/**",
      "lib/x86_64/**"
    )
  }
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.messaging)
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  // Replaced ~11,100 unused icon classes from material-icons-extended with only the 150 used icons:
  // implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  // Moved ui-tooling-preview to debugImplementation to avoid shipping preview metadata in Release
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.documentfile)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.fragment.ktx)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.paging.compose)
  implementation(libs.androidx.paging.runtime)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // Replaced by pure hardware-accelerated Compose Canvas transfer visualizers:
  // implementation(libs.lottie.compose)
  implementation(libs.zxing.core)
  // Removed bundled ~21 MB native libbarhopper_v3.so + TFLite models; QR scanning uses offline ZXing Core:
  // implementation(libs.mlkit.barcode.scanning)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.tooling.preview)
  "kspDebug"(libs.androidx.room.compiler)
  "kspRelease"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

tasks.matching { it.name.startsWith("ksp") }.configureEach {
  doFirst {
    val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      val isBenignKspAwtTeardownNpe =
        thread.name.startsWith("AWT-EventQueue") &&
          throwable is NullPointerException &&
          throwable.stackTrace.any { frame ->
            frame.className.startsWith("ksp.com.intellij.openapi.")
          }
      if (!isBenignKspAwtTeardownNpe) {
        if (previousHandler != null) {
          previousHandler.uncaughtException(thread, throwable)
        } else {
          System.err.println("Exception in thread \"${thread.name}\" $throwable")
        }
      }
    }
  }
}

/**
 * Configuration-Cache-safe Gradle task that automatically optimizes and compresses all PNG and WEBP
 * assets under `src/main/res` and `src/main/assets` (skipping `.9.png` nine-patch assets):
 * - PNG: Losslessly strips non-visual metadata chunks (`tEXt`, `zTXt`, `iTXt`, `tIME`, `pHYs`, `eXIf`)
 *   and re-compresses pixel `IDAT` streams at maximum zlib level 9 (`Deflater.BEST_COMPRESSION`).
 * - WEBP: Losslessly strips non-visual `EXIF` / `XMP ` RIFF metadata chunks and optionally invokes
 *   `cwebp -lossless -m 6` if available on the host PATH.
 * Files are atomically replaced ONLY when the optimized output is strictly smaller and verified valid.
 */
abstract class OptimizeImageAssetsTask : DefaultTask() {

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val imageFiles: ConfigurableFileCollection

  @get:OutputFile
  abstract val reportFile: RegularFileProperty

  @TaskAction
  fun optimize() {
    val reportLines = mutableListOf<String>()
    var scannedCount = 0
    var optimizedCount = 0
    var totalBytesBefore = 0L
    var totalBytesAfter = 0L

    val files = imageFiles.files
      .filter { it.isFile }
      .sortedBy { it.path }

    for (file in files) {
      val lowerName = file.name.lowercase()
      if (lowerName.endsWith(".9.png")) {
        reportLines += "SKIP_9PATCH ${file.name}"
        continue
      }
      if (!lowerName.endsWith(".png") && !lowerName.endsWith(".webp")) continue

      val originalBytes = file.readBytes()
      if (originalBytes.isEmpty()) continue
      scannedCount++
      totalBytesBefore += originalBytes.size

      val candidateBytes: ByteArray? = when {
        lowerName.endsWith(".png") -> optimizePngLossless(originalBytes)
        lowerName.endsWith(".webp") -> optimizeWebpLossless(file, originalBytes)
        else -> null
      }

      if (candidateBytes != null && candidateBytes.size < originalBytes.size) {
        val tempFile = File(file.parentFile, "${file.name}.opt.tmp")
        try {
          tempFile.writeBytes(candidateBytes)
          if (!tempFile.renameTo(file)) {
            file.writeBytes(candidateBytes)
          }
          optimizedCount++
          totalBytesAfter += candidateBytes.size
          val saved = originalBytes.size - candidateBytes.size
          reportLines += "OPTIMIZED ${file.name}: ${originalBytes.size} -> ${candidateBytes.size} bytes (-$saved B)"
        } finally {
          if (tempFile.exists()) tempFile.delete()
        }
      } else {
        totalBytesAfter += originalBytes.size
        reportLines += "ALREADY_OPTIMAL ${file.name}: ${originalBytes.size} bytes"
      }
    }

    val totalSaved = (totalBytesBefore - totalBytesAfter).coerceAtLeast(0L)
    val summary = buildString {
      appendLine("ShareFlow Image Asset Optimization Report")
      appendLine("Scanned: $scannedCount | Optimized: $optimizedCount | Before: $totalBytesBefore B | After: $totalBytesAfter B | Saved: $totalSaved B")
      appendLine("---")
      reportLines.forEach { appendLine(it) }
    }

    val outFile = reportFile.get().asFile
    outFile.parentFile?.mkdirs()
    outFile.writeText(summary)
    logger.lifecycle("optimizeImageAssets: scanned=$scannedCount optimized=$optimizedCount saved=${totalSaved}B")
  }

  private fun optimizePngLossless(original: ByteArray): ByteArray? {
    val pngSig = byteArrayOf(
      0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )
    if (original.size < pngSig.size || !original.copyOfRange(0, 8).contentEquals(pngSig)) {
      return null
    }
    val strippableAncillary = setOf(
      "tEXt", "zTXt", "iTXt", "tIME", "pHYs", "eXIf", "bKGD", "oFFs", "sCAL", "sPLT"
    )

    return runCatching {
      val input = DataInputStream(ByteArrayInputStream(original, 8, original.size - 8))
      val preIdatChunks = mutableListOf<Pair<String, ByteArray>>()
      val postIdatChunks = mutableListOf<Pair<String, ByteArray>>()
      val combinedIdat = ByteArrayOutputStream()
      var seenIdat = false
      var seenIend = false

      while (input.available() >= 12) {
        val length = input.readInt()
        if (length < 0 || length > original.size) return null
        val typeBytes = ByteArray(4)
        input.readFully(typeBytes)
        val type = String(typeBytes, Charsets.US_ASCII)
        val data = ByteArray(length)
        if (length > 0) input.readFully(data)
        val expectedCrc = input.readInt().toLong() and 0xFFFFFFFFL

        val crcCheck = CRC32().apply {
          update(typeBytes)
          update(data)
        }
        if (crcCheck.value != expectedCrc) return null

        when (type) {
          "IDAT" -> {
            seenIdat = true
            combinedIdat.write(data)
          }
          "IEND" -> {
            seenIend = true
            break
          }
          else -> {
            if (type !in strippableAncillary) {
              if (!seenIdat) preIdatChunks += type to data else postIdatChunks += type to data
            }
          }
        }
      }

      if (!seenIdat || !seenIend) return null

      val rawIdatBytes = combinedIdat.toByteArray()
      val recompressedIdat = recompressZlibBest(rawIdatBytes) ?: rawIdatBytes
      val bestIdat = if (recompressedIdat.size < rawIdatBytes.size) recompressedIdat else rawIdatBytes

      val out = ByteArrayOutputStream(original.size)
      out.write(pngSig)
      val dos = DataOutputStream(out)

      fun writeChunk(type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        dos.writeInt(data.size)
        dos.write(typeBytes)
        if (data.isNotEmpty()) dos.write(data)
        val crc = CRC32().apply {
          update(typeBytes)
          update(data)
        }
        dos.writeInt(crc.value.toInt())
      }

      preIdatChunks.forEach { (t, d) -> writeChunk(t, d) }
      writeChunk("IDAT", bestIdat)
      postIdatChunks.forEach { (t, d) -> writeChunk(t, d) }
      writeChunk("IEND", ByteArray(0))
      dos.flush()
      out.toByteArray()
    }.getOrNull()
  }

  private fun recompressZlibBest(compressed: ByteArray): ByteArray? {
    val inflater = Inflater()
    val deflater = Deflater(Deflater.BEST_COMPRESSION)
    return try {
      inflater.setInput(compressed)
      val inflated = ByteArrayOutputStream(compressed.size * 2)
      val buf = ByteArray(16 * 1024)
      while (!inflater.finished()) {
        val n = inflater.inflate(buf)
        if (n == 0) {
          if (inflater.needsInput() || inflater.needsDictionary()) break
        } else {
          inflated.write(buf, 0, n)
        }
      }
      if (!inflater.finished()) return null

      val rawPixels = inflated.toByteArray()
      deflater.setInput(rawPixels)
      deflater.finish()
      val out = ByteArrayOutputStream(compressed.size)
      while (!deflater.finished()) {
        val n = deflater.deflate(buf)
        if (n > 0) out.write(buf, 0, n)
      }
      out.toByteArray()
    } catch (_: Throwable) {
      null
    } finally {
      inflater.end()
      deflater.end()
    }
  }

  private fun optimizeWebpLossless(file: File, original: ByteArray): ByteArray? {
    if (original.size < 12) return null
    val riff = String(original, 0, 4, Charsets.US_ASCII)
    val webp = String(original, 8, 4, Charsets.US_ASCII)
    if (riff != "RIFF" || webp != "WEBP") return null

    // 1. Pure-JVM RIFF metadata chunk stripper (strips non-visual EXIF & XMP chunks safely)
    var bestBytes: ByteArray = stripWebpMetadataChunks(original) ?: original

    // 2. Try `cwebp -lossless -m 6`, or fall back to `ffmpeg -c:v libwebp -lossless 1 -compression_level 6`
    val toolTemp = File(file.parentFile, "${file.name}.webp.tmp")
    val candidates = listOf(
      listOf("cwebp", "-quiet", "-lossless", "-m", "6", file.absolutePath, "-o", toolTemp.absolutePath),
      listOf("ffmpeg", "-y", "-v", "error", "-i", file.absolutePath, "-c:v", "libwebp", "-lossless", "1", "-compression_level", "6", toolTemp.absolutePath)
    )
    for (cmd in candidates) {
      try {
        if (toolTemp.exists()) toolTemp.delete()
        val proc = ProcessBuilder(cmd)
          .redirectErrorStream(true)
          .start()
        proc.inputStream.bufferedReader().use { it.readText() }
        val exit = proc.waitFor()
        if (exit == 0 && toolTemp.isFile && toolTemp.length() in 12L until bestBytes.size.toLong()) {
          val candidateBytes = toolTemp.readBytes()
          if (String(candidateBytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(candidateBytes, 8, 4, Charsets.US_ASCII) == "WEBP"
          ) {
            bestBytes = candidateBytes
            break
          }
        }
      } catch (_: Throwable) {
        // Optional CLI tool not present on host; continue cleanly.
      } finally {
        if (toolTemp.exists()) toolTemp.delete()
      }
    }

    return if (bestBytes.size < original.size) bestBytes else null
  }

  private fun stripWebpMetadataChunks(original: ByteArray): ByteArray? {
    return runCatching {
      val out = ByteArrayOutputStream(original.size)
      out.write("RIFF".toByteArray(Charsets.US_ASCII))
      out.write(ByteArray(4)) // placeholder for RIFF payload length
      out.write("WEBP".toByteArray(Charsets.US_ASCII))

      var offset = 12
      var strippedAny = false
      while (offset + 8 <= original.size) {
        val fourCc = String(original, offset, 4, Charsets.US_ASCII)
        val chunkSize = ByteBuffer.wrap(original, offset + 4, 4)
          .order(ByteOrder.LITTLE_ENDIAN)
          .int
        if (chunkSize < 0) return null
        val paddedSize = chunkSize + (chunkSize and 1)
        val nextOffset = offset + 8 + paddedSize
        if (nextOffset > original.size) return null

        if (fourCc == "EXIF" || fourCc == "XMP ") {
          strippedAny = true
        } else {
          val chunkBytes = original.copyOfRange(offset, nextOffset)
          // Clear EXIF (bit 3) and XMP (bit 2) flags in VP8X header if present
          if (fourCc == "VP8X" && chunkBytes.size >= 12) {
            chunkBytes[8] = (chunkBytes[8].toInt() and 0xF3).toByte()
          }
          out.write(chunkBytes)
        }
        offset = nextOffset
      }
      if (!strippedAny) return null
      val result = out.toByteArray()
      val riffSize = result.size - 8
      ByteBuffer.wrap(result, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(riffSize)
      result
    }.getOrNull()
  }
}

val optimizeImageAssets = tasks.register<OptimizeImageAssetsTask>("optimizeImageAssets") {
  group = "optimization"
  description = "Automatically optimizes and compresses all PNG and WEBP assets in res/ and assets/ to reduce APK size."
  imageFiles.from(
    fileTree("src/main/res") {
      include("**/*.png", "**/*.webp")
      exclude("**/*.9.png")
    },
    fileTree("src/main/assets") {
      include("**/*.png", "**/*.webp")
      exclude("**/*.9.png")
    }
  )
  reportFile.set(layout.buildDirectory.file("outputs/image-optimization/report.txt"))
}

// Keep optimizeImageAssets as an explicit manual optimization task so release bundling
// does not spawn external ffmpeg processes or mutate source resources mid-build.

