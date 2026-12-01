plugins {
    kotlin("jvm") version "1.9.22"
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

repositories {
    google()
    mavenCentral()
    mavenLocal()
}

dependencies {
    // Depend on our patcher core library
    // (substituted at build time by the sibling composite build — see settings.gradle.kts)
    implementation("dev.appforge:patcher:0.1.0")

    // Dexlib2 opcodes and AST
    implementation("com.android.tools.smali:smali-dexlib2:3.0.7")

    // Testing
    testImplementation("org.junit.jupiter:junit-jupiter-api:5.10.2")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.2")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

