
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.URL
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
        // Bundle an actual field recording of slow individual drops landing in a glass.
        // Source: "Drips_slow" by zimbot, via SoundSpool/Freesound, CC BY 4.0.
        // SoundSpool mirrors the Freesound recording; discover its direct audio URL from the page.
        val pageUrl = URL("https://soundspool.com/sounds/drips-slow")
        val pageConnection = pageUrl.openConnection()
        pageConnection.connectTimeout = 20000
        pageConnection.readTimeout = 30000
        pageConnection.setRequestProperty("User-Agent", "Leanline-Android-Build/1.0")
        val page = pageConnection.getInputStream().bufferedReader().use { it.readText() }
        val audioUrl = Regex("""https?://[^\\s"'<>]+\\.(?:mp3|wav)(?:\\?[^\\s"'<>]*)?""", RegexOption.IGNORE_CASE)
            .find(page)?.value?.replace("&amp;", "&")
            ?: error("Could not find the Drips_slow audio file on SoundSpool")
        val source = raw.resolve("water_source.wav")
        val audioConnection = URL(audioUrl).openConnection()
        audioConnection.connectTimeout = 20000
        audioConnection.readTimeout = 60000
        audioConnection.setRequestProperty("User-Agent", "Leanline-Android-Build/1.0")
        audioConnection.getInputStream().use { input ->
            source.outputStream().use { output -> input.copyTo(output) }
        }
        check(source.length() > 100000L) { "The recorded glass-drip audio download is missing or unexpectedly small" }
        val waterSound = raw.resolve("water_pour.mp3")
        val trim = ProcessBuilder(
            "ffmpeg", "-y", "-v", "error", "-i", source.absolutePath,
            "-t", "4.5", "-ac", "1", "-ar", "44100", "-af", "volume=0.75",
            "-codec:a", "libmp3lame", "-b:a", "96k", waterSound.absolutePath
        ).redirectErrorStream(true).start()
        val trimOutput = trim.inputStream.bufferedReader().use { it.readText() }
        check(trim.waitFor() == 0 && waterSound.length() > 10000L) {
            "Could not package the recorded glass-drip sound with ffmpeg: $trimOutput"
        }
        source.delete()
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
    compileSdk = 36

    defaultConfig {
        applicationId = "uk.matty77o.leanline"
        minSdk = 26
        targetSdk = 35
        versionCode = runNumber + 100
        versionName = "1.0.0"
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
    kotlinOptions { jvmTarget = "17" }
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

    // Google code scanner: camera barcode scanning without the app needing camera permission.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}

// Ensure generated WAV resources exist before Android resource processing.
tasks.named("preBuild").configure { dependsOn(generateNotificationSounds) }
