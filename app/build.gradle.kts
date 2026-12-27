import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}
// Created once and kept out of git. Without it, the release build still works but its APK is unsigned.
val signingFile = rootProject.file("signing/keystore.properties")
val signing = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

android {
    namespace = "app.seamate"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.seamate"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.2"
        buildConfigField("String", "CONTACT", "\"${providers.gradleProperty("seamate.contact").get()}\"")
        // Faster emulator builds: -Pabi=x86_64.
        providers.gradleProperty("abi").orNull?.let { ndk { abiFilters += it } }
    }
    signingConfigs {
        if (signingFile.exists()) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storeType = "PKCS12"
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("password")
            enableV3Signing = true
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            if (!providers.gradleProperty("abi").isPresent) ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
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

// Every release for phones is also put into the dist folder, named after its version. Emulator builds (-Pabi) are not releases.
// An APK that is already there is never replaced: a different build needs a new version.
if (!providers.gradleProperty("abi").isPresent) {
    val built = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
    val kept = rootProject.layout.projectDirectory.file("dist/SeaMate-${android.defaultConfig.versionName}.apk").asFile
    val dist = tasks.register("distRelease") {
        doLast {
            val apk = built.get().asFile
            if (!apk.exists()) return@doLast // Without the signing key only an unsigned APK is built.
            if (!kept.exists()) apk.copyTo(kept)
            else if (!kept.readBytes().contentEquals(apk.readBytes()))
                throw GradleException("dist/${kept.name} already exists and was not replaced. Raise versionCode and versionName in app/build.gradle.kts, then build again.")
        }
    }
    tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy(dist) }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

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
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)

    testImplementation(kotlin("test-junit"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.test.junit4)
    debugImplementation(libs.compose.test.manifest)
}
