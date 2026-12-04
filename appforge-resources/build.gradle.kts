plugins {
    kotlin("jvm") version "1.9.22"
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

repositories {
    google()
    mavenCentral()
    mavenLocal()
}

dependencies {
    // The engine's ResourceDecoder SPI + ResourceContext
    implementation("dev.appforge:patcher:0.1.0")

    // Apktool provides the resource decoder and an aapt2-backed encoder.
    // NOTE: this module is desktop-only — aapt2 is an external binary and the
    // Android manager must not depend on it.
    implementation("org.apktool:apktool-lib:2.9.3")
}
