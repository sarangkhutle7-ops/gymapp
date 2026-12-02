plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

fun normalizeBaseUrl(raw: String): String {
    val trimmed = raw.trim()
    return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
}

val prodApiUrl: String = normalizeBaseUrl(
    System.getenv("GYMAPP_API_BASE_URL")
        ?: project.findProperty("GYMAPP_PROD_API_URL")?.toString()
        ?: "https://apexmuscle-api.onrender.com/"
)

val debugApiUrl: String = normalizeBaseUrl(
    System.getenv("GYMAPP_DEBUG_API_URL")
        ?: project.findProperty("GYMAPP_DEBUG_API_URL")?.toString()
        ?: "http://127.0.0.1:8000/"
)

// Enforce HTTPS-only non-local API URL for release builds
gradle.taskGraph.whenReady {
    val isReleaseTask = allTasks.any {
        it.name.contains("Release", ignoreCase = true)
    }
    if (isReleaseTask) {
        val lower = prodApiUrl.lowercase()
        val forbiddenHosts = listOf("localhost", "127.0.0.1", "10.0.2.2", "192.168.")
        if (!lower.startsWith("https://") || forbiddenHosts.any { lower.contains(it) }) {
            throw GradleException(
                "Release builds require a public HTTPS GYMAPP_PROD_API_URL / GYMAPP_API_BASE_URL, got: $prodApiUrl"
            )
        }
    }
}

android {
    namespace = "com.gymapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.gymapp"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "CLOUD_API_BASE_URL", "\"$prodApiUrl\"")
    }

    buildTypes {
        debug {
            // Works on physical phones via `adb reverse tcp:8000 tcp:8000` or switch to Cloud HTTPS in Debug UI
            buildConfigField("String", "API_BASE_URL", "\"$debugApiUrl\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("String", "API_BASE_URL", "\"$prodApiUrl\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.google.tink.android)
    implementation(libs.androidx.webkit)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.mpandroidchart)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
