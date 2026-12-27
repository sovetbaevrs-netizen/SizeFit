plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.interhost.sizefit"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.interhost.sizefit"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "1.0.2"

        manifestPlaceholders["admobAppId"] = providers.gradleProperty("SIZEFIT_ADMOB_APP_ID").orNull?.takeIf { it.isNotBlank() } ?: "ca-app-pub-3940256099942544~3347511713"
        buildConfigField("boolean", "HAS_REAL_ADMOB", (manifestPlaceholders["admobAppId"] != "ca-app-pub-3940256099942544~3347511713").toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.04.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.fragment:fragment:1.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.datastore:datastore-preferences:1.1.7")

    // Google Mobile Ads (AdMob) — using official test IDs in debug/MVP
    implementation("com.google.android.gms:play-services-ads:25.6.0")
    implementation("com.yandex.android:mobileads:8.8.1")

    // Google UMP SDK for GDPR/EEA consent (required for Tier-1 EU/UK eCPM)
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")

    // Google Play In-App Review API
    implementation("com.google.android.play:review-ktx:2.0.2")

    // Media3 Transformer for 100% offline video compression
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")

    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation(project(":interhostAds"))

    testImplementation("junit:junit:4.13.2")
}
