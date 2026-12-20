import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    kotlin("jvm") version "2.5.0"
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
    implementation("com.android.tools.smali:smali-dexlib2:3.0.2")

    // Testing
    testImplementation("org.junit.jupiter:junit-jupiter-api:5.10.2")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.2")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "3g"
}

// Local dev helper: prints the main runtime classpath for scripts/build-local-apk.ps1.
tasks.register("printRuntimeClasspath") {
    dependsOn(tasks.named("classes"))
    doLast {
        println("RUNTIME_CLASSPATH=" + sourceSets["main"].runtimeClasspath.asPath)
    }
}

// ── Signed runtime patch bundle ─────────────────────────────────────────────
// Produces a DEX bundle plus JSON metadata. The Manager downloads this artifact
// and verifies its RSA signature before loading any classes.

val patchBundleDir = layout.buildDirectory.dir("patch-bundle")
val bundleVersion = providers.gradleProperty("bundleVersion").orElse("dev")

val generatePatchBundleManifest = tasks.register<JavaExec>("generatePatchBundleManifest") {
    dependsOn(tasks.named("classes"))
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("dev.appforge.patches.bundle.GenerateBundleManifest")
    val output = patchBundleDir.get().file("patch-bundle.json").asFile
    doFirst { output.parentFile.mkdirs() }
    args(output.absolutePath, bundleVersion.get())
}

val dexPatchBundle = tasks.register<Exec>("dexPatchBundle") {
    dependsOn(tasks.named("jar"))

    val dexDir = patchBundleDir.get().dir("dex").asFile
    val patchesJar = tasks.jar.flatMap { it.archiveFile }.get().asFile
    val runtimeJars = configurations.runtimeClasspath.get().files
        .filter { it.extension == "jar" && it != patchesJar }

    doFirst {
        val sdk = System.getenv("ANDROID_HOME")
            ?: System.getenv("ANDROID_SDK_ROOT")
            ?: error("ANDROID_HOME or ANDROID_SDK_ROOT is required to build the patch bundle")
        val isWindows = System.getProperty("os.name").contains("Windows", ignoreCase = true)
        val d8Name = if (isWindows) "d8.bat" else "d8"
        val d8 = File(sdk, "build-tools").listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.name }
            ?.asSequence()
            ?.map { File(it, d8Name) }
            ?.firstOrNull { it.isFile }
            ?: error("d8 not found under $sdk/build-tools")
        val platform = File(sdk, "platforms").listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.name }
            ?.firstOrNull()
            ?: error("No Android platform found under $sdk/platforms")
        val androidJar = File(platform, "android.jar")
        check(androidJar.isFile) { "android.jar not found at ${androidJar.absolutePath}" }

        dexDir.deleteRecursively()
        dexDir.mkdirs()

        val command = mutableListOf(
            d8.absolutePath,
            "--release",
            "--min-api", "26",
            "--lib", androidJar.absolutePath
        )
        runtimeJars.forEach { jar ->
            command += listOf("--classpath", jar.absolutePath)
        }
        command += listOf("--output", dexDir.absolutePath, patchesJar.absolutePath)
        commandLine(command)
    }
}

val buildPatchBundle = tasks.register("buildPatchBundle") {
    dependsOn(dexPatchBundle, generatePatchBundleManifest)

    val bundleFile = patchBundleDir.get().file("appforge-patch-bundle.jar").asFile
    val manifestFile = patchBundleDir.get().file("patch-bundle.json").asFile
    val dexFile = patchBundleDir.get().dir("dex").file("classes.dex").asFile

    doLast {
        check(dexFile.isFile) { "DEX output missing: ${dexFile.absolutePath}" }
        check(manifestFile.isFile) { "Bundle manifest missing: ${manifestFile.absolutePath}" }

        bundleFile.parentFile.mkdirs()
        ZipOutputStream(bundleFile.outputStream()).use { zip ->
            fun add(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            add("classes.dex", dexFile.readBytes())
            add("patch-bundle.json", manifestFile.readBytes())
        }
        println("PATCH BUNDLE ${bundleFile.absolutePath}")
    }
}

tasks.register<JavaExec>("signPatchBundle") {
    dependsOn(buildPatchBundle)
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("dev.appforge.patches.bundle.BundleSigner")

    val bundleFile = patchBundleDir.get().file("appforge-patch-bundle.jar").asFile
    val signatureFile = patchBundleDir.get().file("appforge-patch-bundle.sig").asFile

    doFirst {
        val keystore = System.getenv("CI_KEYSTORE_FILE")
            ?: error("CI_KEYSTORE_FILE is required to sign the patch bundle")
        args(
            bundleFile.absolutePath,
            signatureFile.absolutePath,
            keystore,
            System.getenv("CI_STORE_PASSWORD") ?: error("CI_STORE_PASSWORD is required"),
            System.getenv("CI_KEY_ALIAS") ?: error("CI_KEY_ALIAS is required"),
            System.getenv("CI_KEY_PASSWORD") ?: error("CI_KEY_PASSWORD is required")
        )
    }
}

