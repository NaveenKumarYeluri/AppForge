plugins {
    alias(libs.plugins.kotlin.jvm)
    `maven-publish`
}

group = "dev.appforge"
version = "0.1.0"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // ── Bytecode manipulation ─────────────────────────────────
    // dexlib2: parse, inspect, and mutate DEX bytecode in memory.
    // Pinned to 3.0.2 to match multidexlib2's ABI: mixing 3.0.7 with
    // multidexlib2 3.0.2 writes corrupt debug-info parameter indices.
    implementation(libs.smali.dexlib2)
    // multidexlib2: write DEX files while preserving their pools (jumbo strings)
    implementation("io.github.canny1913:multidexlib2:3.0.2")

    // ── Resource decoding ─────────────────────────────────────
    // Apktool is only needed by the desktop `appforge-resources` module, so the
    // core engine intentionally does not pull it in (it would drag aapt2 and
    // Java AWT into the Android app).

    // ── APK signing ──────────────────────────────────────────
    // BouncyCastle: generate keystores
    implementation(libs.bouncycastle.bcpkix)
    implementation(libs.bouncycastle.bcprov)
    // apksig: official Android v1/v2/v3 APK signing implementation
    implementation("com.android.tools.build:apksig:8.2.2")

    // ── Async ─────────────────────────────────────────────────
    implementation(libs.kotlinx.coroutines.core)

    // ── Testing ───────────────────────────────────────────────
    testImplementation(libs.junit.api)
    testRuntimeOnly(libs.junit.engine)
    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
}

// Publish to local Maven so appforge-patches and appforge-manager can depend on it
publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            groupId = "dev.appforge"
            artifactId = "patcher"
            version = project.version.toString()
        }
    }
}

