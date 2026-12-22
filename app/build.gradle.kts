plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.procam"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.procam"
        minSdk = 33          // Galaxy S24 Ultra ships with Android 14 (API 34)
        targetSdk = 35
        versionCode = 21
        versionName = "1.4.0"
    }

    // The key every RealCam APK so far was signed with (cert SHA-256 2a8922…). Building on any PC with this key
    // keeps updates installing over the app already on the phone. Debug-grade key: not for Play Store.
    // The key is not part of the public source: without it, builds are signed with the local debug key
    // (they install fine, but not as an update over the official APKs).
    val realcamKey = rootProject.file("keystore/realcam.keystore")
    signingConfigs {
        if (realcamKey.exists()) create("realcam") {
            storeFile = realcamKey
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            if (realcamKey.exists()) signingConfig = signingConfigs.getByName("realcam")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (realcamKey.exists()) "realcam" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "3g"
                (project.findProperty("skins") as String?)?.let { v -> it.systemProperty("skins", v) }
                // -Plang=en: run the English UI checks (UiSnapshotTest.en*); default Korean
                (project.findProperty("lang") as String?)?.let { v -> it.systemProperty("realcam.lang", v) }
                it.systemProperty("roborazzi.test.record", "true")
                // Optional: point Robolectric at a pre-downloaded android-all jar (-ProboOfflineDir=...)
                (project.findProperty("roboOfflineDir") as String?)?.let { dir ->
                    it.systemProperty("robolectric.offline", "true")
                    it.systemProperty("robolectric.dependency.dir", dir)
                }
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // QR code decoding (pure Java, no Play services)
    implementation("com.google.zxing:core:3.5.3")
    // 가상 조리개: on-device subject segmentation (model delivered by Google Play services, nothing leaves the phone)
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")

    // JVM UI snapshot tests (Robolectric + Roborazzi)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
