/**
 * # ResourcePatch — Abstract Base for APK Resource Modifications
 *
 * Extend this class when your patch needs to modify **Android resources** — XML
 * layouts, string values, drawable assets, the Android manifest, and so on.
 *
 * The patcher decodes resources using Apktool before your patch runs, and re-encodes
 * them afterward, so you work with human-readable XML files instead of binary blobs.
 *
 * ## Minimal example
 * ```kotlin
 * @PatchMetadata(
 *     name = "Custom Branding",
 *     description = "Replaces the app name with 'MyApp'."
 * )
 * class CustomBrandingPatch : ResourcePatch() {
 *     override fun execute(context: ResourceContext) {
 *         // Edit res/values/strings.xml to change the app name
 *         context.xmlEditor("res/values/strings.xml").use { editor ->
 *             val document = editor.file
 *             // … modify the DOM …
 *         }
 *     }
 * }
 * ```
 *
 * ## When to use ResourcePatch vs BytecodePatch
 * | Use **ResourcePatch** when …           | Use **BytecodePatch** when …           |
 * |----------------------------------------|----------------------------------------|
 * | Changing XML layouts or drawables      | Modifying Java/Kotlin method behaviour |
 * | Editing string resources               | Hooking or replacing method calls       |
 * | Modifying the AndroidManifest          | Injecting new smali classes             |
 */
package dev.appforge.patcher.patch

import dev.appforge.patcher.resource.ResourceContext

/**
 * Abstract base class for patches that modify **APK resources**.
 *
 * Subclasses must override [execute] (the one that receives a [ResourceContext]).
 * The no-arg [execute] inherited from [Patch] is already implemented and delegates
 * to your version automatically.
 */
abstract class ResourcePatch : Patch {

    /**
     * The resource context for the APK being patched.
     *
     * This is set by the patcher **before** [execute] is called. It provides
     * helpers for opening XML files, copying assets, and editing the manifest.
     *
     * > **Note for beginners:** `lateinit` means this property is assigned later
     * > by the patcher — not at construction time. Accessing it before the patcher
     * > sets it will throw an `UninitializedPropertyAccessException`.
     */
    lateinit var context: ResourceContext

    /**
     * Implement this to apply your resource modifications.
     *
     * By the time this method is called, [context] has been set and all resources
     * have been decoded into the working directory.
     *
     * @param context The [ResourceContext] providing access to decoded resources.
     * @throws PatchException if the patch cannot be applied.
     */
    abstract fun execute(context: ResourceContext)

    /**
     * Internal entry point called by the patcher. You should **not** override this;
     * override [execute(ResourceContext)] instead.
     *
     * This method simply delegates to your [execute(ResourceContext)] implementation.
     */
    override fun execute() {
        // Delegate to the resource-aware execute method.
        // Unlike BytecodePatch, there are no fingerprints to resolve — resource
        // patches work directly with decoded files.
        execute(context)
    }
}
