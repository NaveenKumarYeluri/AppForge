package dev.appforge.patches.youtube

import dev.appforge.patcher.patch.Patch
import dev.appforge.patches.AppPatchBundle
import dev.appforge.patches.PatchDescription
import dev.appforge.patches.patchDescription
import dev.appforge.patches.youtube.ad.HideAdsPatch
import dev.appforge.patches.youtube.alternativethumbnails.AlternativeThumbnailsPatch
import dev.appforge.patches.youtube.background.BackgroundPlayPatch
import dev.appforge.patches.youtube.captions.DisableForcedAutoCaptionsPatch
import dev.appforge.patches.youtube.clone.CloneManifestPatch
import dev.appforge.patches.youtube.clone.StandaloneCompatPatch
import dev.appforge.patches.youtube.spoof.SpoofAppVersionPatch
import dev.appforge.patches.youtube.spoof.SpoofVideoStreamsPatch
import dev.appforge.patches.youtube.diag.DiagnosticLoggingPatch
import dev.appforge.patches.youtube.haptic.DisableHapticFeedbackPatch
import dev.appforge.patches.youtube.links.OpenLinksExternallyPatch
import dev.appforge.patches.youtube.layout.DisableLayoutUpdatesPatch
import dev.appforge.patches.youtube.quic.DisableQuicProtocolPatch
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.share.ChangeShareSheetPatch
import dev.appforge.patches.youtube.shorts.DisableResumingShortsOnStartupPatch
import dev.appforge.patches.youtube.shorts.ShortsPatch
import dev.appforge.patches.youtube.feed.FeedPatch
import dev.appforge.patches.youtube.general.GeneralPatch
import dev.appforge.patches.youtube.misc.MiscPatch
import dev.appforge.patches.youtube.player.PlayerPatch
import dev.appforge.patches.youtube.returnyoutubedislike.ReturnYouTubeDislikePatch
import dev.appforge.patches.youtube.seekbar.SeekbarPatch
import dev.appforge.patches.youtube.sponsorblock.SponsorBlockPatch
import dev.appforge.patches.youtube.swipecontrols.SwipeControlsPatch
import dev.appforge.patches.youtube.theme.ThemePatch
import dev.appforge.patches.youtube.video.VideoPatch

/**
 * Patch bundle for YouTube.
 *
 * Besides listing patches this exposes the **suggested version**: the version
 * that the most patches declare compatibility with. Latest YouTube releases
 * routinely break patches, so the Manager pins and advertises this version
 * instead of letting users waste time on the newest build.
 */
object YouTubePatches : AppPatchBundle {

    /** Target package name for YouTube. */
    const val PACKAGE_NAME = "com.google.android.youtube"

    /**
     * Suggested YouTube version for patching.
     *
     * Google blocks very old clients server-side, so this must track reality —
     * and users can override it from the dashboard, because patch compatibility
     * and the device's Android version both constrain the choice.
     */
    const val TARGET_VERSION = "21.47.483"

    /** The build verified on Android 9 (the oldest supported device class). */
    const val VERSION_21_23 = "21.23.485"

    /** List of all patch classes for YouTube. */
    val allPatches: List<Class<out Patch>> = listOf(
        AppForgeSettingsPatch::class.java,
        HideAdsPatch::class.java,
        BackgroundPlayPatch::class.java,
        SpoofAppVersionPatch::class.java,
        SpoofVideoStreamsPatch::class.java,
        DisableHapticFeedbackPatch::class.java,
        DisableForcedAutoCaptionsPatch::class.java,
        DisableQuicProtocolPatch::class.java,
        OpenLinksExternallyPatch::class.java,
        ChangeShareSheetPatch::class.java,
        DisableResumingShortsOnStartupPatch::class.java,
        ShortsPatch::class.java,
        PlayerPatch::class.java,
        FeedPatch::class.java,
        GeneralPatch::class.java,
        VideoPatch::class.java,
        MiscPatch::class.java,
        SponsorBlockPatch::class.java,
        ReturnYouTubeDislikePatch::class.java,
        SwipeControlsPatch::class.java,
        SeekbarPatch::class.java,
        AlternativeThumbnailsPatch::class.java,
        DisableLayoutUpdatesPatch::class.java,
        DiagnosticLoggingPatch::class.java,
        ThemePatch::class.java
    )

    override val packageName: String = PACKAGE_NAME

    override val displayName: String = "YouTube"

    override val patchDescriptions: List<PatchDescription> = listOf(
        patchDescription(factory = { _ -> AppForgeSettingsPatch() }),
        patchDescription(factory = { options -> HideAdsPatch(options) }),
        patchDescription(factory = { _ -> BackgroundPlayPatch() }),
        patchDescription(
            defaultEnabled = false,
            factory = { options -> SpoofAppVersionPatch(options) }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> SpoofVideoStreamsPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> DisableHapticFeedbackPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> DisableForcedAutoCaptionsPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> DisableQuicProtocolPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> OpenLinksExternallyPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> ChangeShareSheetPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> DisableResumingShortsOnStartupPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> ShortsPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { options -> PlayerPatch(options) }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> FeedPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> GeneralPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> VideoPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> MiscPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> SponsorBlockPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> ReturnYouTubeDislikePatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> SwipeControlsPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> SeekbarPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> AlternativeThumbnailsPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> DisableLayoutUpdatesPatch() }
        ),
        patchDescription(
            defaultEnabled = false,
            factory = { _ -> DiagnosticLoggingPatch() }
        ),
        patchDescription(
            defaultEnabled = true,
            factory = { _ -> ThemePatch() }
        )
    )

    /** Fixes package-name assumptions that would crash the cloned app at startup. */
    override fun cloneSupportPatches(): List<Patch> = listOf(
        CloneManifestPatch(),
        StandaloneCompatPatch()
    )

    override val cloneSupportClassNames: List<String> = listOf(
        CloneManifestPatch::class.java.name,
        StandaloneCompatPatch::class.java.name
    )
}
