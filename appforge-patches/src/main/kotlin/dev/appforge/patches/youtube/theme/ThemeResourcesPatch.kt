package dev.appforge.patches.youtube.theme

import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.ResourcePatch
import dev.appforge.patcher.resource.ResourceContext
import dev.appforge.patches.youtube.YouTubePatches
import java.io.File

/**
 * Injects the AppForge theme color configurations into `resources.arsc` and
 * embeds the theme catalog as an asset for the in-app theme picker.
 */
@PatchMetadata(
    name = "AppForge Theme Resources",
    description = "Adds theme color variants to resources.arsc and writes the theme catalog asset.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class ThemeResourcesPatch : ResourcePatch() {

    override fun execute(context: ResourceContext) {
        val arsc = File(context.resourceDir, "resources.arsc")
        if (!arsc.isFile) throw PatchException("resources.arsc not found in APK")
        val chunks = ThemeCatalog.themes.flatMap { ThemeCatalog.chunksFor(it) }
        ThemeArscWriter.inject(arsc, chunks)
        context.addFile(
            "assets/appforge_themes.json",
            ThemeCatalog.catalogJson().toByteArray(Charsets.UTF_8)
        )
    }
}
