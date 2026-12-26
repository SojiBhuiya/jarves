import java.security.MessageDigest
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.sojibhuiya.jarves"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sojibhuiya.jarves"
        minSdk = 26
        targetSdk = 35
        versionCode = 117
        versionName = "0.0.113"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // ---- 0.2.7: ONE fixed signing key for every installed APK.
    // Before this, `debug` had no signingConfig at all, so Gradle generated a fresh debug keystore
    // on every CI run: the certificate changed from build to build and Android refused the update
    // with "App not installed". Debug and release now share the same fixed keystore
    // (jarves-release.jks, restored from the JARVES_* secrets), so their certificates are equal
    // across runs and an APK can install over the previous one.
    signingConfigs {
        create("fixed") {
            storeFile = rootProject.file("jarves-release.jks")
            storePassword = System.getenv("JARVES_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("JARVES_KEY_ALIAS")
            keyPassword = System.getenv("JARVES_KEY_PASSWORD")
            // minSdk 26: v2/v3 are what the app is signed with; v1 is not needed.
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    // True only when the keystore file exists and its password is present, i.e. in CI.
    val hasFixedKey = rootProject.file("jarves-release.jks").exists() &&
        !System.getenv("JARVES_KEYSTORE_PASSWORD").isNullOrBlank()

    buildTypes {
        getByName("debug") {
            if (hasFixedKey) {
                signingConfig = signingConfigs.getByName("fixed")
            }
            isMinifyEnabled = false
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("fixed")
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // 0.2.20: the version cards show video thumbnails.
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Design 4 uses runInterruptible() and withTimeoutOrNull() directly, so the coroutines
    // runtime must not be left to a transitive version.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    // Host-JVM implementation for exercising the real Android org.json frame-handling path.
    testImplementation("org.json:json:20240303")
    // Exercises the REAL OkHttp transport (incl. gzip/chunked decoding) instead of a fake —
    // the gap that let the 0.2.2 "no internet connection" bug through.
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

// CI emulator runs: on software-emulated (TCG) runners the package manager
// service can vanish after boot_completed, and installing the test APK then
// fails with "cmd: Can't find service: package". A single `service check`
// is not enough: it once reported "found" 45s before the install failed.
// So probe the exact command the installer uses (`cmd package`), and probe
// it again right before the install runs. Only affects
// connectedDebugAndroidTest; unit tests and assemble are untouched.
tasks.register<Exec>("waitForEmulatorPackageService") {
    group = "verification"
    description = "Waits until the connected emulator's package service answers cmd calls."
    commandLine(
        "sh", "-c",
        "for i in \$(seq 1 60); do " +
            "if adb shell cmd package list packages >/dev/null 2>&1; then " +
            "echo 'Package service answers cmd calls.'; break; fi; " +
            "if [ \"\$i\" -eq 60 ]; then echo 'Package service did not answer in 10 minutes.'; exit 1; fi; " +
            "sleep 10; done; " +
            "sleep 60"
    )
}

tasks.register<Exec>("dumpEmulatorLogcat") {
    group = "verification"
    description = "Prints the emulator logcat errors after connected tests, for crash diagnosis."
    isIgnoreExitValue = true
    commandLine(
        "sh", "-c",
        "adb logcat -d -b main -b system -b crash -v threadtime '*:E' 2>/dev/null | tail -n 400 || true"
    )
}

tasks.matching { it.name == "connectedDebugAndroidTest" }.configureEach {
    dependsOn("waitForEmulatorPackageService")
    finalizedBy("dumpEmulatorLogcat")
    doFirst {
        project.exec {
            commandLine(
                "sh", "-c",
                "for i in \$(seq 1 30); do " +
                    "if adb shell cmd package list packages >/dev/null 2>&1; then " +
                    "echo 'Package service answers right before install.'; exit 0; fi; " +
                    "sleep 10; done; " +
                    "echo 'Package service did not answer before install.'; exit 1"
            )
        }
    }
}



// 0.0.112: exact launcher icon. Sojeeb chose the generated arc-ring image and
// wants it exactly, not a vector redraw. The push route is UTF-8 only, so the
// image travels as base64 text and is decoded here at build time into the
// generated mipmap resources; the SHA-256 must match the chosen image.
val decodeJarvesIcon by tasks.registering {
    val source = layout.projectDirectory.file("src/main/icon/jarves_icon.webp.b64")
    val outDir = layout.buildDirectory.dir("generated/icon/res/mipmap-xxxhdpi")
    inputs.file(source)
    outputs.dir(outDir)
    doLast {
        val bytes = Base64.getMimeDecoder()
            .decode(source.asFile.readText())
        val sha = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { "%02x".format(it) }
        check(sha == "00fb562a4759e858d7a69201814133a7a1c2e53b7cd68d405d93d131ad3dfd43") {
            "Jarves icon bytes changed: $sha"
        }
        val dir = outDir.get().asFile
        dir.mkdirs()
        dir.resolve("ic_launcher.webp").writeBytes(bytes)
        dir.resolve("ic_launcher_round.webp").writeBytes(bytes)
        dir.resolve("ic_launcher_foreground.webp").writeBytes(bytes)
    }
}
android.sourceSets.getByName("main") {
    res.srcDir(layout.buildDirectory.dir("generated/icon/res"))
}
tasks.named("preBuild") { dependsOn(decodeJarvesIcon) }
