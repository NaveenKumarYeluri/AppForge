# AppForge Patcher

The core bytecode manipulation engine for the AppForge app patching ecosystem.

> This is a **Kotlin library** (not an Android app). It is used by `appforge-patches` and `appforge-manager`.

## What It Does

The patcher takes an Android APK file, applies a set of patches (bytecode modifications and/or resource changes), then produces a new signed APK ready to install.

## Architecture

```
Input APK ──► Extract ──► Parse DEX ──► Apply Patches ──► Rebuild ──► Sign ──► Output APK
```

### Core Components

| Component | Description |
|---|---|
| `Patcher` | Main orchestrator — coordinates the entire pipeline |
| `PatcherConfig` | Configuration (input APK, output path, options) |
| `BytecodePatch` | Base class for patches that modify Java/Kotlin bytecode |
| `ResourcePatch` | Base class for patches that modify XML resources |
| `MethodFingerprint` | Pattern matcher that finds methods in obfuscated code |
| `BytecodeContext` | Provides access to all DEX classes and methods |
| `ResourceContext` | Provides access to decoded Android resources |
| `ApkBundle` | Handles APK extraction and repackaging |
| `ApkSigner` | Signs the output APK with v1 + v2 + v3 using a stable key |

## Building

```bash
# Build the library
gradle build

# Publish to local Maven (so other projects can use it)
gradle publishToMavenLocal
```

Requires **JDK 17+**.

## Usage Example

```kotlin
import dev.appforge.patcher.Patcher
import dev.appforge.patcher.PatcherConfig
import dev.appforge.patcher.PatcherResult
import java.io.File

// 1. Configure
val config = PatcherConfig(
    apkPath = File("youtube.apk"),
    outputPath = File("youtube-patched.apk"),
    packageSuffix = ".appforge"   // optional: install alongside the original
)

// 2. Create patcher and apply patches
val patcher = Patcher(config)
val result = patcher.patch(
    patches = listOf(
        HideAdsPatch(),
        BackgroundPlayPatch()
    )
)

// 3. Check result
when (result) {
    is PatcherResult.Success -> println("Done! ${result.outputApk}")
    is PatcherResult.PartialSuccess -> println("${result.failedPatches.size} patches failed")
    is PatcherResult.Failure -> println("Error: ${result.error.message}")
}
```

## Writing a Patch

```kotlin
import dev.appforge.patcher.patch.*
import dev.appforge.patcher.fingerprint.MethodFingerprint
import dev.appforge.patcher.bytecode.BytecodeContext
import com.android.tools.smali.dexlib2.Opcode

// 1. Define a fingerprint to find the target method
val showAdFingerprint = MethodFingerprint(
    returnType = "V",                           // void method
    strings = listOf("advancement_bann"),        // string in the method
    opcodes = listOf(Opcode.INVOKE_VIRTUAL, Opcode.MOVE_RESULT)
)

// 2. Create the patch
@PatchMetadata(
    name = "Hide Ads",
    description = "Removes video and banner advertisements",
    compatiblePackages = [CompatiblePackage("com.google.android.youtube")]
)
class HideAdsPatch : BytecodePatch(
    fingerprints = setOf(showAdFingerprint)
) {
    override fun execute(context: BytecodeContext) {
        // The fingerprint found our target method
        val method = showAdFingerprint.resultOrThrow.method
        
        // Make it return immediately (skip the ad display logic)
        // ... modify instructions here
    }
}
```

## Project Structure

```
src/main/kotlin/dev/appforge/patcher/
├── Patcher.kt              # Main orchestrator
├── PatcherConfig.kt         # Configuration
├── PatcherResult.kt         # Result types
├── patch/
│   ├── Patch.kt             # Base patch interface + annotations
│   ├── BytecodePatch.kt     # Bytecode modification base
│   ├── ResourcePatch.kt     # Resource modification base
│   └── PatchException.kt    # Error types
├── fingerprint/
│   ├── MethodFingerprint.kt # Pattern matching engine
│   └── FingerprintResult.kt # Match result
├── bytecode/
│   ├── BytecodeContext.kt   # DEX class/method access
│   ├── InstructionUtils.kt  # Instruction helpers
│   └── SmaliCompiler.kt     # Smali text → instructions
├── resource/
│   ├── ResourceContext.kt   # Resource file access
│   ├── ManifestContext.kt   # Compiled-manifest edits + package renames
│   ├── XmlEditor.kt         # XML manipulation
│   ├── axml/AndroidBinaryXml.kt # AXML attribute/string-pool editor
│   └── arsc/ResourceTable.kt    # resources.arsc package rename
└── apk/
    ├── ApkBundle.kt         # APK extraction/repackaging
    ├── ApkSigner.kt         # APK signing
    └── ApkAligner.kt        # APK alignment
```

## Dependencies

- **dexlib2** — DEX bytecode parsing and mutation
- **smali** — Smali text compilation
- **multidexlib2** — per-DEX writing that preserves large string pools
- **apksig** — official v1/v2/v3 APK signing
- **BouncyCastle** — keystore and certificate handling
- **Kotlin Coroutines** — async operations with progress

