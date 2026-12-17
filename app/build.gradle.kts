import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Build number from GitHub Actions (fallback 1 for local builds). The project moved to a new
// repository whose run numbers restart at 1, while phones already have up to 1.0.69 installed,
// so builds here add VERSION_OFFSET to stay newer (keep the workflow's offset the same).
val VERSION_OFFSET = 100
val runNumber: Int = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1) + VERSION_OFFSET

android {
    namespace = "com.spellcast.duel"
    compileSdk = 35

    defaultConfig {
        // Sigil Duel is its own app: installs next to the old Spellcast instead of over it.
        applicationId = "com.sigilduel.game"
        minSdk = 26
        targetSdk = 35
        versionCode = runNumber
        versionName = "1.0.$runNumber"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            // Real phones only: keeps the APK small (MediaPipe ships big native libs).
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        create("release") {
            // Personal project: the keystore and its passwords live in the repo so that
            // every CI build is signed with the same key and updates install in place.
            storeFile = file("signing/app.jks")
            storePassword = "SpellcastStore2026"
            keyAlias = "spellcast"
            keyPassword = "SpellcastStore2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "3g"
                // Lets a balance run focus on some bosses: -DbossBalance.only=VAMPIRE,BAT_KING
                System.getProperty("bossBalance.only")?.let { v -> it.systemProperty("bossBalance.only", v) }
                System.getProperty("bossBalance.trace")?.let { v -> it.systemProperty("bossBalance.trace", v) }
                System.getProperty("bossBalance.noSig")?.let { v -> it.systemProperty("bossBalance.noSig", v) }
                System.getProperty("bossBalance.adapt")?.let { v -> it.systemProperty("bossBalance.adapt", v) }
                System.getProperty("snap.bosses")?.let { v -> it.systemProperty("snap.bosses", v) }
                System.getProperty("attack.only")?.let { v -> it.systemProperty("attack.only", v) }
                System.getProperty("rush.only")?.let { v -> it.systemProperty("rush.only", v) }
                System.getProperty("gfx.tag")?.let { v -> it.systemProperty("gfx.tag", v) }
            }
        }
    }

    androidResources {
        // The MediaPipe model must stay uncompressed so it can be memory-mapped.
        noCompress += "task"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.play.services.nearby)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.appcompat)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
