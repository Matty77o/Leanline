import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}


// Build small original notification sounds as WAV resources. Keeping the synthesis here
// avoids third-party audio assets and gives each notification category its own cue.
val notificationSoundsDir = layout.buildDirectory.dir("generated/res/notificationSounds")
val generateNotificationSounds by tasks.registering {
    val output = notificationSoundsDir
    outputs.dir(output)
    doLast {
        val raw = output.get().dir("raw").asFile
        raw.mkdirs()
        val rate = 11025
        fun writeWav(name: String, seconds: Double, sample: (Double, Int) -> Double) {
            val count = (rate * seconds).toInt()
            val pcm = ByteArrayOutputStream(count * 2)
            val data = DataOutputStream(pcm)
            for (i in 0 until count) {
                val v = (sample(i.toDouble() / rate, i).coerceIn(-1.0, 1.0) * 32767.0).toInt()
                data.writeByte(v and 0xff)
                data.writeByte((v shr 8) and 0xff)
            }
            data.flush()
            val bytes = pcm.toByteArray()
            val file = raw.resolve("$name.wav")
            DataOutputStream(file.outputStream()).use { out ->
                fun ascii(s: String) = s.forEach { out.writeByte(it.code) }
                fun le16(v: Int) { out.writeByte(v and 255); out.writeByte((v shr 8) and 255) }
                fun le32(v: Int) { le16(v and 65535); le16((v ushr 16) and 65535) }
                ascii("RIFF"); le32(36 + bytes.size); ascii("WAVE")
                ascii("fmt "); le32(16); le16(1); le16(1); le32(rate)
                le32(rate * 2); le16(2); le16(16)
                ascii("data"); le32(bytes.size); out.write(bytes)
            }
        }
        fun bell(t: Double, start: Double, frequency: Double, amplitude: Double, length: Double): Double {
            val x = t - start
            if (x < 0.0 || x > length) return 0.0
            return amplitude * (sin(2.0 * PI * frequency * x) +
                0.28 * sin(2.0 * PI * frequency * 2.01 * x)) * exp(-x * 4.0)
        }
        // The water reminder sound (res/raw/water_pour.mp3) is Matthew's own recording of water being poured.
        writeWav("meal_chime", 0.9) { t, _ ->
            bell(t, 0.0, 880.0, 0.25, 0.55) + bell(t, 0.18, 1175.0, 0.20, 0.55)
        }
        writeWav("bedtime_soft", 1.5) { t, _ ->
            bell(t, 0.0, 660.0, 0.18, 0.65) + bell(t, 0.28, 523.0, 0.15, 0.75) +
                bell(t, 0.58, 392.0, 0.12, 0.85)
        }
        writeWav("weighin_ding", 0.85) { t, _ ->
            bell(t, 0.0, 740.0, 0.18, 0.45) + bell(t, 0.16, 587.0, 0.15, 0.55)
        }
        writeWav("calorie_pop", 0.55) { t, _ ->
            bell(t, 0.0, 988.0, 0.16, 0.22) + bell(t, 0.12, 1318.0, 0.13, 0.32)
        }
    }
}

// Version code = GitHub run number + 100, so every CI build installs over the previous one.
// The in-app updater compares the "buildN" in the release tag with (versionCode - 100).
val runNumber: Int = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0

android {
    namespace = "uk.matty77o.leanline"
    // Android 17 (API 37) when its SDK platform is installed, otherwise Android 16 (36).
    val sdkHome = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: ""
    val api37 = project.file("$sdkHome/platforms").listFiles()?.firstOrNull { f -> f.name.startsWith("android-37") }
    compileSdk = if (api37 != null) 37 else 36

    defaultConfig {
        applicationId = "uk.matty77o.leanline"
        minSdk = 26
        targetSdk = if (api37 != null) 37 else 36
        versionCode = runNumber + 100
        versionName = "4.0.0"
        buildConfigField("String", "PRIVACY_URL", "\"https://github.com/Matty77o/Lemy/blob/main/PRIVACY.md\"")
        // AdMob: Google's public test IDs unless the real ones are given (CI secrets ADMOB_APP_ID / ADMOB_BANNER_ID).
        val appId = System.getenv("ADMOB_APP_ID")?.takeIf { it.isNotBlank() } ?: "ca-app-pub-3940256099942544~3347511713"
        val banner = System.getenv("ADMOB_BANNER_ID")?.takeIf { it.isNotBlank() } ?: "ca-app-pub-3940256099942544/6300978111"
        manifestPlaceholders["admobAppId"] = appId
        buildConfigField("String", "ADMOB_BANNER", "\"$banner\"")
        buildConfigField("boolean", "ADMOB_TEST_IDS", (System.getenv("ADMOB_APP_ID").isNullOrBlank()).toString())
        // Genuine copies are signed with one of these (SHA-256 of the signing certificate). The first is Lemy's
        // own key; PLAY_SIGNING_SHA256 adds Google's app-signing key if Play signs the app with its own.
        val certs = listOf("E70536A0E1EA3C6049B445F98FBD67E97EA5FF5F829CAC29E422C4BE5CB72D55",
            System.getenv("PLAY_SIGNING_SHA256").orEmpty().replace(":", "").uppercase()).filter { it.isNotBlank() }
        buildConfigField("String", "SIGNING_CERTS", "\"${certs.joinToString(",")}\"")
        // LemyPoints community recipes database. The address is kept in the repo only encrypted (app/lemypoints.sealed,
        // AES-GCM with a key from the signing password, which only CI has). Release builds unseal it and seal it again for
        // the app, bound to Lemy's signing certificate. Builds without the password just don't have community recipes.
        buildConfigField("String", "LP_DB", "\"${lemyPointsSealed(certs.first())}\"")
    }

    // Two versions, both with Lemy Plus and adverts: "github" (sideloaded, updates itself from GitHub releases)
    // and "play" (Google Play, which doesn't allow apps to update themselves).
    flavorDimensions += "store"
    productFlavors {
        create("github") { dimension = "store" }
        create("play") { dimension = "store" }
    }

    signingConfigs {
        create("release") {
            val ks = file("leanline-release.jks")
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("LEANLINE_STORE_PASSWORD")
                keyAlias = System.getenv("LEANLINE_KEY_ALIAS")
                keyPassword = System.getenv("LEANLINE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (file("leanline-release.jks").exists()) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // Play Billing and AdMob may be built with a newer Kotlin than this project
        freeCompilerArgs += "-Xskip-metadata-version-check"
    }
    sourceSets.getByName("main").res.srcDir(notificationSoundsDir)
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isReturnDefaultValues = true; unitTests.isIncludeAndroidResources = true }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Health Connect (read-only)
    implementation("androidx.health.connect:connect-client:1.1.0")

    // On-device text recognition for workout screenshots, location for GPS walks, scheduled reminders/backups
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Household sync to your own MySQL database. 5.1.49 is the last driver that runs on Android's older java.sql,
    // and supports MySQL 8 logins (caching_sha2_password) too.
    implementation("mysql:mysql-connector-java:5.1.49")
    // QR codes for sharing LemyPoints recipes (drawing only; scanning uses ML Kit).
    implementation("com.google.zxing:core:3.5.3")

    // Google code scanner: camera barcode scanning without the app needing camera permission.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    // Lemy's exercise lock: front camera + on-device body pose to count reps (nothing recorded or uploaded)
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    // Progress photos: read on the phone only (body outline + pose), never uploaded.
    implementation("com.google.mlkit:pose-detection-accurate:18.0.0-beta5")
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("com.google.guava:guava:33.3.1-android") // CameraX hands back a Guava ListenableFuture

    // Lemy Plus purchases and adverts (with the UK consent form)
    implementation("com.android.billingclient:billing-ktx:8.3.0")
    implementation("com.google.android.gms:play-services-ads:25.4.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")
    // Crash reports (Firebase Crashlytics). Only switched on when the build has google-services.json.
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-crashlytics")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    // Draws screens in tests so screenshots can be checked without a phone
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Ensure generated WAV resources exist before Android resource processing.
tasks.named("preBuild").configure { dependsOn(generateNotificationSounds) }


// Robolectric downloads its Android framework jar at test runtime. Use Maven Central's
// canonical hostname instead of repo1.maven.org, which can fail intermittently on CI.
tasks.withType<Test>().configureEach {
    systemProperty(
        "robolectric.dependency.repo.url",
        System.getProperty("robolectric.dependency.repo.url") ?: "https://repo.maven.apache.org/maven2"
    )
}

// Firebase: google-services.json holds the project's keys, so it isn't in this public repository. CI writes it from
// the GOOGLE_SERVICES_JSON secret. Without it the app builds and runs normally, just without crash reports.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

/** Unseals the LemyPoints address with the CI signing password and seals it again for the app (see defaultConfig). */
fun lemyPointsSealed(cert: String): String {
    val pw = System.getenv("LEANLINE_STORE_PASSWORD")?.trim().orEmpty()
    val f = rootProject.file("app/lemypoints.sealed")
    if (pw.isEmpty() || !f.exists()) return ""
    return runCatching {
        fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
        fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val (n, ct) = f.readText().trim().split(":")
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.DECRYPT_MODE, javax.crypto.spec.SecretKeySpec(sha("LemyPoints-v1:$pw"), "AES"), javax.crypto.spec.GCMParameterSpec(128, hex(n)))
        c.updateAAD("lemypoints".toByteArray())
        val plain = c.doFinal(hex(ct))
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val e = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        e.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(sha("LemyPoints-app:" + cert.uppercase()), "AES"), javax.crypto.spec.GCMParameterSpec(128, iv))
        e.updateAAD("lemypoints".toByteArray())
        Base64.getEncoder().encodeToString(iv + e.doFinal(plain))
    }.getOrElse { "" }
}
