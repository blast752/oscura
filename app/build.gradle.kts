import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing stays outside version control: keystore.properties (see the .sample
// file) on a dev machine, or nothing at all — CI then produces an unsigned APK.
val keystoreProperties: Properties? = rootProject.file("keystore.properties")
    .takeIf(File::exists)
    ?.let { file -> Properties().apply { file.inputStream().use(::load) } }

android {
    namespace = "com.oscura.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.oscura.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreProperties != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")

            // Every phone this app targets is 64-bit ARM (Snapdragon 8-series,
            // Dimensity 9000+, Exynos 2000+ and anything after them); 32-bit ARM
            // covers the budget long tail. Emulator ABIs remain in debug builds.
            ndk.abiFilters += listOf("arm64-v8a", "armeabi-v7a")

            // No VCS metadata inside the APK: builds stay byte-reproducible.
            vcsInfo.include = false
        }
    }

    androidResources {
        // The UI ships in Italian; drop the ~85 library locales that would ride along.
        localeFilters += "it"
    }

    dependenciesInfo {
        // Skip the Play-encrypted dependency blob: it is unreadable by anyone but
        // Google and would break reproducible/F-Droid builds.
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            // De-duplicate license metadata shipped by transitive dependencies.
            excludes += setOf(
                "META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        // Apply unscoped annotations (e.g. @StringRes on a constructor val) to both the
        // parameter and its backing field — the future default (KT-73255), set once here.
        freeCompilerArgs.add("-Xannotation-default-target=param-property")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.exifinterface)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)

    // Installs the baseline profiles shipped by Compose and friends on first run,
    // so ART reaches peak AOT-compiled performance without waiting for JIT warm-up.
    implementation(libs.androidx.profileinstaller)

    // On-device OCR (bundled model — works fully offline, no network calls).
    // PDFs and images share this pipeline; PDF rasterisation uses the platform
    // PdfRenderer and the output is written by the in-repo ImagePdfWriter.
    implementation(libs.mlkit.text.recognition)

    // The detection engine and the OOXML/PDF writers are pure JVM: the whole
    // accuracy surface is covered by local unit tests.
    testImplementation(libs.junit)
}
