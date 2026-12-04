package dev.appforge.patcher.patch

import dev.appforge.patcher.resource.ManifestContext

/**
 * Base class for patches that edit the **compiled `AndroidManifest.xml`**.
 *
 * Unlike [ResourcePatch], no decoding or re-encoding is involved: the patcher
 * provides a [ManifestContext] that rewrites attribute values in place, so these
 * patches run on-device.
 *
 * ```kotlin
 * @PatchMetadata(name = "Allow backups")
 * class AllowBackupPatch : ManifestPatch() {
 *     override fun execute(context: ManifestContext) {
 *         context.requireBoolean("application", "allowBackup", true)
 *     }
 * }
 * ```
 *
 * The no-arg [execute] inherited from [Patch] is implemented here; override the
 * [ManifestContext] overload instead.
 */
abstract class ManifestPatch : Patch {

    /** The manifest being patched. Set by the patcher before [execute] runs. */
    lateinit var context: ManifestContext

    /** Implement this to edit the manifest. */
    abstract fun execute(context: ManifestContext)

    override fun execute() {
        execute(context)
    }
}
