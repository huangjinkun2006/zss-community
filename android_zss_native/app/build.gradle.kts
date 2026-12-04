// AGP 9 has built-in Kotlin support: do not add org.jetbrains.kotlin.android.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.kos.zss.stats"
    compileSdk = 37 // androidx.compose 1.12 (miuix 0.9.4) requires >= 37

    defaultConfig {
        applicationId = "com.kos.zss.stats"
        minSdk = 33
        targetSdk = 36
        versionCode = 9
        versionName = "3.6"

        // 极光推送配置
        manifestPlaceholders["JPUSH_PKGNAME"] = applicationId.toString()
        manifestPlaceholders["JPUSH_APPKEY"] = "4594d29b8fb0cd108e05a8a7"
        manifestPlaceholders["JPUSH_CHANNEL"] = "developer-default"
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(platform(libs.compose.bom))

    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)
    implementation(libs.datastore.preferences)

    implementation(libs.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.jpush)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    debugImplementation(libs.compose.ui.tooling)

    // MIUIX (Xiaomi HyperOS) components + liquid glass blur
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.squircle)
}
