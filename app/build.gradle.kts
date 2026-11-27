plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.wozeky.watchlog"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.wozeky.watchlog"
        minSdk = 28
        targetSdk = 34
        versionCode = 3
        versionName = "1.2.0"
    }
    flavorDimensions += "device"
    productFlavors {
        create("wear") { dimension = "device" }
        create("phone") { dimension = "device" }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.compose.runtime:runtime:1.7.4")
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    add("wearImplementation","androidx.activity:activity-compose:1.9.3")
    add("wearImplementation",platform("androidx.compose:compose-bom:2024.10.01"))
    add("wearImplementation","androidx.compose.ui:ui")
    add("wearImplementation","androidx.compose.foundation:foundation")
    add("wearImplementation","androidx.wear.compose:compose-material:1.4.0")
    add("wearImplementation","androidx.wear.compose:compose-foundation:1.4.0")
    add("wearImplementation","androidx.wear:wear-input:1.1.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
