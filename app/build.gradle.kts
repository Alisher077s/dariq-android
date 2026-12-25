import java.net.URI

plugins {
    id("com.google.devtools.ksp")
    id("androidx.room")
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val debugApi = providers.gradleProperty("DARIQ_DEBUG_API_BASE_URL").orNull ?: "http://10.0.2.2:8080/"
require(URI(debugApi).let { it.scheme in setOf("http", "https") && it.host != null && it.userInfo == null && it.query == null && it.fragment == null }) {
    "DARIQ_DEBUG_API_BASE_URL must be an HTTP(S) URL without credentials"
}
val configuredApi = providers.gradleProperty("DARIQ_API_BASE_URL").orNull.orEmpty()
require(configuredApi.isEmpty() || URI(configuredApi).let { it.scheme == "https" && it.host != null && it.userInfo == null }) {
    "DARIQ_API_BASE_URL must use HTTPS"
}

android {
    namespace = "kz.aiu.dariq"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "kz.aiu.dariq"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$debugApi\"")
        }
        release {
            buildConfigField("String", "API_BASE_URL", "\"$configuredApi\"")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Exported schemas are versioned in git and used by MigrationTestHelper in androidTest.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("androidx.work:work-runtime:2.10.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation("androidx.room:room-testing:2.8.4")
    constraints {
        // Room 2.8 schema bundles need serialization-core 1.8; another dependency still asks for 1.7.3.
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1")
    }
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}