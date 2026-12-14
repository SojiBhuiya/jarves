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
        versionCode = 90
        versionName = "0.2.87"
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



// ---- 0.2.87: make a failing build say WHY, where it can be read.
// The release workflow's log is not reachable from the build sandbox, so a
// compile error or a failed assertion used to be an opaque "exit code 1".
// These two hooks re-print the reason as a GitHub `::error::` workflow command,
// which GitHub turns into a check-run annotation next to the failed step.
println("::warning::JARVES_BUILD_SCRIPT_LOADED 0.2.87")
gradle.taskGraph.afterTask { finishedTask ->
    val taskFailure = finishedTask.state.failure
    if (taskFailure != null) {
        val reason = (taskFailure.message ?: taskFailure.toString())
            .lineSequence()
            .filter { it.isNotBlank() }
            .take(25)
            .joinToString(" || ")
        println("::error::JARVES_TASK_FAILED ${finishedTask.path}: ${reason.take(1900)}")
    }
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    afterTest(
        KotlinClosure2<org.gradle.api.tasks.testing.TestDescriptor,
            org.gradle.api.tasks.testing.TestResult, Unit> { descriptor, result ->
            val failure = result.exception
            if (failure != null) {
                val reason = (failure.message ?: failure.toString()).replace("\n", " ")
                println(
                    "::error::JARVES_TEST_FAILED ${descriptor.className}.${descriptor.name}: " +
                        reason.take(900)
                )
            }
        }
    )
}
