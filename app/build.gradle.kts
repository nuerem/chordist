plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.room)
    alias(libs.plugins.ksp)
}

// GitHub coordinates for the in-app updater: CI env wins, then the local
// git remote, then the upstream defaults.
val remoteUrl = runCatching {
    providers.exec { commandLine("git", "remote", "get-url", "origin") }
        .standardOutput.asText.get().trim()
}.getOrDefault("")
val remoteSlug = remoteUrl.removeSuffix(".git")
    .substringAfterLast("github.com").substringAfterLast("github.com:")
    .trimStart('/', ':')
val slugParts = remoteSlug.split("/").filter { it.isNotBlank() }
val ghOwner: String = System.getenv("GITHUB_OWNER")
    ?: project.findProperty("githubOwner")?.toString()
    ?: slugParts.getOrElse(slugParts.size - 2) { "nuerem" }
val ghRepo: String = System.getenv("GITHUB_REPOSITORY")?.substringAfter("/")
    ?: project.findProperty("githubRepo")?.toString()
    ?: slugParts.getOrElse(slugParts.size - 1) { "chordist" }

android {
    namespace = "com.fretflow.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fretflow.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = project.findProperty("appVersionName")?.toString() ?: "2.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("String", "GITHUB_OWNER", "\"" + ghOwner + "\"")
        buildConfigField("String", "GITHUB_REPO", "\"" + ghRepo + "\"")
    }

    // Release signing: environment-provided keystore when present, otherwise
    // the debug key so the release APK is always installable.
    val releaseKeystore = System.getenv("RELEASE_KEYSTORE")?.takeIf { it.isNotBlank() }
    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: ""
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (releaseKeystore != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

// Exclude only the app runtime/compile classpaths: KSP keeps its own
// coroutines copy for processing, the APK ships the vendored SDK jar once.
configurations.matching { val n = it.name.lowercase(); n.contains("runtimeclasspath") || n.contains("compileclasspath") }
    .configureEach {
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-js")
    }

room {
    schemaDirectory("$projectDir/schemas")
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
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    // Coroutines CORE is vendored from the Android SDK in CI (see workflow).
    // coroutines-android cannot be resolved through this repo's mirrors, so
    // Dispatchers.Main is provided by our own MainDispatcherFactory service
    // (core/util/MainDispatcher.kt + META-INF/services registration). Without
    // it the app dies at first composition with NoClassDefFoundError.
    implementation(fileTree("libs") { include("*.jar"); exclude("junit*.jar"); exclude("hamcrest*.jar") })
    debugImplementation(libs.androidx.compose.ui.tooling)
    // Instrumented launch smoke test (emulator): Compose UI test on the real activity.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    // JUnit is vendored from the Gradle distribution in CI (Maven Central blocked).
    testImplementation(fileTree("libs") { include("junit*.jar"); include("hamcrest*.jar") })
}
