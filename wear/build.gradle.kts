plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

android {
    namespace = "cz.klipper.klippercontrol.wear"
    compileSdk {
        version = release(37)
    }

    buildFeatures {
        compose = true
    }

    defaultConfig {
        applicationId = "cz.klipper.klippercontrol"
        minSdk = 30
        targetSdk = 37
        versionCode = 10307
        versionName = "1.3.7"
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug")
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")

    // Wear OS Compose Material 3 (latest stable 1.7.2)
    implementation("androidx.wear.compose:compose-material3:1.7.2")
    implementation("androidx.wear.compose:compose-foundation:1.7.2")
    implementation("androidx.wear.compose:compose-navigation3:1.7.2")
    implementation("androidx.wear.compose:compose-ui-tooling:1.7.2")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    // Wear OS Glance / Remote Compose Widget (Wear OS 6+)
    implementation("androidx.glance.wear:wear:1.0.0-alpha23")
    implementation("androidx.glance.wear:wear-core:1.0.0-alpha23")
    implementation("androidx.glance.wear:wear-tooling-preview:1.0.0-alpha23")
    implementation("androidx.compose.remote:remote-creation-compose:1.0.0-alpha24")
    implementation("androidx.compose.remote:remote-creation:1.0.0-alpha24")
    implementation("androidx.compose.remote:remote-core:1.0.0-alpha24")
    implementation("androidx.compose.remote:remote-tooling-preview:1.0.0-alpha24")
    implementation("androidx.wear.compose.remote:remote-material3:1.0.0-alpha16")

    // Wear OS Tiles (Wear OS 3/4/5/6 - např. Xiaomi Watch 2 Pro)
    implementation("androidx.wear.tiles:tiles:1.6.2")
    implementation("androidx.wear.protolayout:protolayout:1.4.2")
    implementation("androidx.wear.protolayout:protolayout-material:1.4.2")
    implementation("androidx.wear.tiles:tiles-tooling-preview:1.6.2")
    debugImplementation("androidx.wear.tiles:tiles-tooling:1.6.2")

    // Wearable Data Layer & direct Moonraker network client
    implementation("com.google.android.gms:play-services-wearable:20.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.11.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
}
