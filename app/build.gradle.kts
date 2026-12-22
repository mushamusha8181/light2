plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mushamusha8181.light2"
    compileSdk = 36
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.mushamusha8181.light2"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    // Google AdMob (Google Mobile Ads SDK). Test IDs are used; see AdConfig.kt.
    implementation("com.google.android.gms:play-services-ads:24.9.0")
    // Google Play Billing: one-time (non-consumable) purchase that removes ads.
    implementation("com.android.billingclient:billing:7.0.0")
}

// Workaround: checkDebugAarMetadata fails in this VM with a Gradle NPE when
// resolving the android-aar-metadata artifact view from the local mirror
// (same issue as the navi project). The metadata check itself is advisory.
tasks.configureEach {
    if (name == "checkDebugAarMetadata" || name == "checkReleaseAarMetadata") {
        enabled = false
    }
}
