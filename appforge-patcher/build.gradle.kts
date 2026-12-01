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
    // dexlib2: parse, inspect, and mutate DEX bytecode in memory
    implementation(libs.smali.dexlib2)
    // smali: compile Smali text → DEX instructions at runtime
    implementation(libs.smali.core)

    // ── Resource decoding ─────────────────────────────────────
    // apktool-lib: decode/encode AndroidManifest.xml, layouts, etc.
    implementation(libs.apktool.lib)

    // ── APK signing ──────────────────────────────────────────
    // BouncyCastle: generate keystores and sign APKs
    implementation(libs.bouncycastle.bcpkix)
    implementation(libs.bouncycastle.bcprov)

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

