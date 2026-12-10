plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

/** Gemeinsamer Code für Android und iPhone: Shops, Preisabfrage, Speicher, Oberfläche (Compose Multiplatform). */
kotlin {
    androidTarget { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    sourceSets {
        all { languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi") }
        commonMain.dependencies {
            api(compose.runtime)
            api(compose.foundation)
            api(compose.material3)
            api(compose.materialIconsExtended)
            api(compose.ui)
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")  // JSON (Speicher, JSON-LD der Shops)
            implementation("com.fleeksoft.ksoup:ksoup:0.2.6")                          // HTML-Parser (jsoup-Port, MIT)
            implementation("com.squareup.okio:okio:3.18.2")                           // Dateien auf Android und iOS
        }
        androidMain.dependencies {
            api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
            implementation("androidx.activity:activity-compose:1.10.1")
            // Barcode-/QR-Scanner der Google-Play-Dienste: die App selbst braucht keine Kamera-Berechtigung
            implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
        }
    }
}

android {
    namespace = "app.pocketactions.shared"
    compileSdk = 35
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { disable += "GradleDependency" }
}
