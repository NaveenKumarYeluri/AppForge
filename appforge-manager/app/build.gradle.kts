import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// ── Release signing ──────────────────────────────────────────────
// The SAME keystore must sign every build so Android treats new versions
// as seamless updates of the installed app (same signature = in-place upgrade).
//
// Priority:
//   1. CI environment variables  (keystore decoded from an encrypted GitHub Secret)
//   2. Local file ../signing/keystore.properties  (gitignored, never committed)
//   3. Fallback: debug signing (development only)
val repoRoot = rootProject.projectDir.parentFile
val keystoreProps = Properties()
val keystorePropsFile = File(repoRoot, "signing/keystore.properties")
if (keystorePropsFile.exists()) {
    keystorePropsFile.inputStream().use { keystoreProps.load(it) }
}

android {
    namespace = "dev.appforge.manager"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.appforge.manager"
        minSdk = 26
        targetSdk = 34
        versionCode = 7
        versionName = "1.5.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val ciStore = System.getenv("CI_KEYSTORE_FILE")
            if (ciStore != null) {
                // CI: keystore + passwords come from encrypted GitHub Secrets
                storeFile = file(ciStore)
                storePassword = System.getenv("CI_STORE_PASSWORD")
                keyAlias = System.getenv("CI_KEY_ALIAS")
                keyPassword = System.getenv("CI_KEY_PASSWORD")
            } else if (keystorePropsFile.exists()) {
                // Local build: read from the gitignored keystore.properties
                storeFile = File(repoRoot, keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // CI / local use the release keystore; otherwise fall back to debug signing
            signingConfig = if (signingConfigs.getByName("release").storeFile != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        // Let JVM unit tests read android.os.Build/Log stubs without Robolectric.
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/io.netty.versions.properties"
            // BouncyCastle ships multi-release JAR metadata that collides when
            // bcprov / bcutil / bcpkix are all on the classpath.
            excludes += "/META-INF/MANIFEST.MF"
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            excludes += "/META-INF/versions/9/module-info.class"
            excludes += "/META-INF/versions/**"
        }
    }
}

// Kotlin 2.x configures the JVM target here rather than via the removed
// `android.kotlinOptions` block.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // AndroidX & Jetpack Compose
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    // Local project modules / compiled libraries
    // Note: When built as part of multi-project build or via mavenLocal:
    implementation(files("../../appforge-patcher/build/libs/appforge-patcher-0.1.0.jar"))
    implementation(files("../../appforge-patches/build/libs/appforge-patches-0.1.0.jar"))

    // Dexlib2 & Smali
    implementation("com.android.tools.smali:smali-dexlib2:3.0.7")
    implementation("com.android.tools.smali:smali:3.0.7")

    // APK signing & Crypto
    implementation("org.bouncycastle:bcprov-jdk18on:1.78")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.78")
    // apksig: v1/v2/v3 APK signing (used by the patcher when re-signing outputs)
    implementation("com.android.tools.build:apksig:8.2.2")
    // ARSCLib: merge split APKs (.apkm/.xapk) into a single APK on-device
    implementation("io.github.reandroid:ARSCLib:1.3.8")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // JVM unit tests for pure logic (URL building, version selection)
    testImplementation("junit:junit:4.13.2")
    testImplementation(kotlin("test"))
}

