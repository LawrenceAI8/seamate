plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "app.seamate"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.seamate"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "CONTACT", "\"${providers.gradleProperty("seamate.contact").get()}\"")
        // Faster emulator builds: -Pabi=x86_64.
        providers.gradleProperty("abi").orNull?.let { ndk { abiFilters += it } }
    }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
}
// Hilt 2.61 brings a reader for Kotlin metadata that stops at Kotlin 2.4. This one matches the compiler. Remove it once Hilt catches up.
configurations.configureEach { resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}") }

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.coroutines.android)
    implementation(libs.maplibre)
    implementation(libs.okhttp)
    implementation(libs.location)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation)
    ksp(libs.hilt.compiler)
}
