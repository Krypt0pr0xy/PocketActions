import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    id("io.github.takahirom.roborazzi")  // screenshots of the UI on the PC (tests only)
}

// Release signing key (not in git): keystore.properties next to settings.gradle.kts
val signing = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "app.pocketactions"
    compileSdk = 35

    defaultConfig {
        // Neuer Paketname ab 2.11: "app.pocketactions" stuft Google Play Protect als schädlich ein
        // (frühere Debug-Signatur + Cookie-Teilen). -Plegacy baut für den alten Namen (Daten-Export).
        applicationId = if (providers.gradleProperty("legacy").isPresent) "app.pocketactions" else "app.pocketactions.ch"
        minSdk = 28
        targetSdk = 35
        // versionCode = major * 10000 + minor * 100 + patch
        versionCode = 21200
        versionName = "2.12.0"
        // Build-Zeitpunkt (scripts/publish-apk.sh): jede veröffentlichte APK gilt als Update
        manifestPlaceholders["buildId"] = providers.gradleProperty("buildId").getOrElse("0")
        // Testversion neben der normalen App (eigene Paket-ID), z. B. für Play-Protect-Prüfungen: -Pplaytest
        providers.gradleProperty("playtest").orNull?.let { t ->
            applicationIdSuffix = "." + t.ifEmpty { "playtest" }.replace(Regex("[^a-z0-9]"), "")
            versionNameSuffix = "-test"
        }
    }

    signingConfigs {
        create("release") {
            if (signing.isNotEmpty()) {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (signing.isNotEmpty()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    // library versions are pinned to the shared offline Gradle cache
    lint { disable += "GradleDependency" }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":shared"))   // Logik, Speicher und Oberfläche, gemeinsam mit der iPhone-App
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.9.1")   // Preisprüfung im Hintergrund + Benachrichtigung
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.29.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.29.0")
    testImplementation("androidx.compose.ui:ui-test-junit4:1.10.5")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.10.5")
}

tasks.withType<Test>().configureEach {
    systemProperty("live", (project.findProperty("live") ?: "false").toString())
    testLogging { showStandardStreams = true }
}
