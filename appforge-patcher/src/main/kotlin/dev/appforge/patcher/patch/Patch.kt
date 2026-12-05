/**
 * # Patch — Base Interface & Metadata Annotations
 *
 * This file defines the **core contract** that every AppForge patch must fulfil, plus
 * the annotations used to describe a patch's metadata (name, description, compatible
 * apps, dependencies).
 *
 * ## How patches work (big picture)
 * 1. You create a class that implements [Patch] (usually via [BytecodePatch] or
 *    [ResourcePatch]).
 * 2. You annotate it with [@PatchMetadata][PatchMetadata] so the patcher knows its
 *    name, what apps it targets, and what other patches it depends on.
 * 3. At runtime the patcher calls [Patch.execute] — your code modifies the APK.
 * 4. After all patches run, [Patch.close] is called for cleanup.
 *
 * ## Example
 * ```kotlin
 * @PatchMetadata(
 *     name = "Disable Ads",
 *     description = "Removes all banner and interstitial ads.",
 *     compatiblePackages = [
 *         CompatiblePackage(packageName = "com.example.app", versions = ["1.0.0", "1.1.0"])
 *     ]
 * )
 * class DisableAdsPatch : BytecodePatch() {
 *     override fun execute(context: BytecodeContext) {
 *         // … patch logic here …
 *     }
 * }
 * ```
 */
package dev.appforge.patcher.patch

import kotlin.reflect.KClass

// ─────────────────────────────────────────────────────────────────────────────
// Annotations
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Metadata annotation that every patch class should carry.
 *
 * The patcher reads this at runtime (via reflection) to understand what the patch
 * does, which apps it supports, and in which order patches should be executed
 * (based on [dependencies]).
 *
 * @property name               Short, human-readable name shown in UIs (e.g., "Remove Ads").
 * @property description        One-line explanation of what the patch does.
 * @property compatiblePackages List of Android packages (apps) this patch is designed for.
 *                               Leave empty if the patch is app-agnostic.
 * @property dependencies       Other [Patch] classes that **must** run before this one.
 *                               The patcher resolves these automatically.
 * @property enabled            Whether the patch is enabled by default in a UI or CLI.
 *                               Users can still toggle it; this is just the default.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)   // must survive to runtime for reflection
annotation class PatchMetadata(
    val name: String,
    val description: String,
    val compatiblePackages: Array<CompatiblePackage> = [],
    val dependencies: Array<KClass<out Patch>> = [],
    val enabled: Boolean = true,
    /**
     * Fine-grained controls shown in the Manager (e.g. which ad types to block).
     * Patches read the chosen ids and apply only those parts.
     */
    val options: Array<PatchOption> = []
)

/**
 * A user-facing toggle belonging to a patch.
 *
 * Options let one patch expose several independent behaviours — for example the
 * Hide Ads patch can block in-stream video ads, feed ads and Shorts ads
 * separately. The Manager renders these as nested switches under the patch.
 *
 * @property id            Stable identifier read by the patch implementation.
 * @property label         Short label shown next to the switch.
 * @property description   Optional one-line explanation.
 * @property defaultEnabled Whether the option starts enabled.
 */
@Target()
@Retention(AnnotationRetention.RUNTIME)
annotation class PatchOption(
    val id: String,
    val label: String,
    val description: String = "",
    val defaultEnabled: Boolean = true
)

/**
 * Declares that a patch is compatible with a specific Android application.
 *
 * @property packageName The application's package name (e.g., `"com.google.android.youtube"`).
 * @property versions    Specific version names the patch has been tested against.
 *                        An **empty** array means "all versions are assumed compatible".
 */
@Target()   // only used inside @PatchMetadata arrays
@Retention(AnnotationRetention.RUNTIME)
annotation class CompatiblePackage(
    val packageName: String,
    val versions: Array<String> = []   // empty = all versions
)

// ─────────────────────────────────────────────────────────────────────────────
// Patch interface
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Base interface for **all** AppForge patches.
 *
 * A patch is a self-contained unit of work that transforms an APK — it might
 * modify Dalvik bytecode, edit XML resources, add new files, or any combination.
 *
 * You normally don't implement this directly. Instead, extend one of the
 * specialised abstract classes:
 * - [BytecodePatch] — for DEX / smali modifications.
 * - [ResourcePatch] — for XML, drawable, and other resource changes.
 *
 * ### Lifecycle
 * ```
 * patcher creates patch instance
 *       │
 *       ▼
 *   execute()    ← your patch logic runs here
 *       │
 *       ▼
 *    close()     ← optional cleanup (temp files, caches, etc.)
 * ```
 */
interface Patch {

    /**
     * Execute this patch's transformation logic.
     *
     * Implementations should throw [PatchException] (or a subclass) when they
     * encounter an error that prevents the patch from completing.
     *
     * @throws PatchException if the patch cannot be applied.
     */
    fun execute()

    /**
     * Optional cleanup hook called after the patch (and all dependent patches) have
     * finished executing. Use this to release temporary resources — for example,
     * deleting scratch files or closing streams.
     *
     * The default implementation does nothing, so you only need to override this
     * when your patch allocates resources that need explicit cleanup.
     */
    fun close() {
        // No-op by default — override if your patch needs cleanup.
    }
}
