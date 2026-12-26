import dev.appforge.patcher.*;
import dev.appforge.patcher.patch.Patch;
import dev.appforge.patches.youtube.ad.HideAdsPatch;
import dev.appforge.patches.youtube.alternativethumbnails.AlternativeThumbnailsPatch;
import dev.appforge.patches.youtube.background.BackgroundPlayPatch;
import dev.appforge.patches.youtube.clone.CloneManifestPatch;
import dev.appforge.patches.youtube.clone.StandaloneCompatPatch;
import dev.appforge.patches.youtube.diag.DiagnosticLoggingPatch;
import dev.appforge.patches.youtube.spoof.SpoofVideoStreamsPatch;
import dev.appforge.patches.youtube.haptic.DisableHapticFeedbackPatch;
import dev.appforge.patches.youtube.captions.DisableForcedAutoCaptionsPatch;
import dev.appforge.patches.youtube.quic.DisableQuicProtocolPatch;
import dev.appforge.patches.youtube.links.OpenLinksExternallyPatch;
import dev.appforge.patches.youtube.share.ChangeShareSheetPatch;
import dev.appforge.patches.youtube.shorts.DisableResumingShortsOnStartupPatch;
import dev.appforge.patches.youtube.shorts.ShortsPatch;
import dev.appforge.patches.youtube.player.PlayerPatch;
import dev.appforge.patches.youtube.feed.FeedPatch;
import dev.appforge.patches.youtube.general.GeneralPatch;
import dev.appforge.patches.youtube.layout.DisableLayoutUpdatesPatch;
import dev.appforge.patches.youtube.misc.MiscPatch;
import dev.appforge.patches.youtube.returnyoutubedislike.ReturnYouTubeDislikePatch;
import dev.appforge.patches.youtube.sponsorblock.SponsorBlockPatch;
import dev.appforge.patches.youtube.seekbar.SeekbarPatch;
import dev.appforge.patches.youtube.swipecontrols.SwipeControlsPatch;
import dev.appforge.patches.youtube.video.VideoPatch;
import dev.appforge.patches.youtube.theme.ThemePatch;

import java.io.File;
import java.util.*;

/**
 * Local-only full APK patch harness used by scripts/build-local-apk.ps1.
 *
 * Args: <full|patch> <apkPath> <outName> <keystore|-> <suffix|-> <keystorePassword>
 * Output: %TEMP%/<outName>/patched.apk
 */
public class PatchRunner {
    public static void main(String[] args) throws Exception {
        String mode = args[0];
        String apkPath = args[1];
        String outName = args[2];
        File work = new File(System.getProperty("java.io.tmpdir"), outName);
        deleteRec(work);
        work.mkdirs();
        File output = new File(work, "patched.apk");
        File tmp = new File(work, "tmp");
        String keystore = args.length > 3 && !args[3].equals("-") ? args[3] : null;
        String suffix = args.length > 4 && !args[4].equals("-") ? args[4] : null;
        String password = args.length > 5 && !args[5].isEmpty() ? args[5] : "appforge";

        kotlin.jvm.functions.Function1<String, Boolean> filter = new kotlin.jvm.functions.Function1<String, Boolean>() {
            @Override public Boolean invoke(String name) {
                return !name.startsWith("lib/") || name.contains("arm64-v8a");
            }
        };
        PatcherConfig config = new PatcherConfig(
            new File(apkPath), output, true, tmp,
            keystore == null ? null : new File(keystore),
            password,
            null, filter, suffix);

        List<Patch> patches = new ArrayList<>();
        patches.add(new HideAdsPatch(new HashSet<String>(Arrays.asList(
                "video", "creator_store_shelf", "end_screen_store_banner", "overlay",
                "feed", "merchandise", "promotion", "player_popup", "self_sponsor",
                "shopping_links", "view_products", "youtube_premium", "shorts"))));
        patches.add(new BackgroundPlayPatch());
        patches.add(new DiagnosticLoggingPatch());
        patches.add(new SpoofVideoStreamsPatch());
        patches.add(new DisableHapticFeedbackPatch());
        patches.add(new DisableForcedAutoCaptionsPatch());
        patches.add(new DisableQuicProtocolPatch());
        patches.add(new OpenLinksExternallyPatch());
        patches.add(new ChangeShareSheetPatch());
        patches.add(new DisableResumingShortsOnStartupPatch());
        patches.add(new ShortsPatch());
        patches.add(new PlayerPatch());
        patches.add(new FeedPatch());
        patches.add(new GeneralPatch());
        patches.add(new VideoPatch());
        patches.add(new MiscPatch());
        patches.add(new SponsorBlockPatch());
        patches.add(new ReturnYouTubeDislikePatch());
        patches.add(new SwipeControlsPatch());
        patches.add(new SeekbarPatch());
        patches.add(new AlternativeThumbnailsPatch());
        patches.add(new DisableLayoutUpdatesPatch());
        patches.add(new ThemePatch());
        if ("full".equals(mode)) {
            patches.add(new CloneManifestPatch());
            patches.add(new StandaloneCompatPatch());
        }

        final long start = System.currentTimeMillis();
        Patcher.ProgressCallback cb = new Patcher.ProgressCallback() {
            public void onStepStarted(Patcher.PatchStep step, String message) {
                System.out.println("STEP " + step + " +" + (System.currentTimeMillis() - start) + "ms");
            }
            public void onPatchStarted(String patchName, int index, int total) {
                System.out.println("  PATCH " + index + "/" + total + " " + patchName + " +" + (System.currentTimeMillis() - start) + "ms");
            }
            public void onPatchCompleted(String patchName) { }
            public void onPatchFailed(String patchName, Throwable error) {
                System.out.println("  PATCH FAILED " + patchName + ": " + error);
            }
        };
        PatcherResult result = new Patcher(config).patch(patches, cb);
        System.out.println("ELAPSED=" + (System.currentTimeMillis() - start));
        System.out.println("RESULT=" + result);
        if (result instanceof PatcherResult.Failure) {
            ((PatcherResult.Failure) result).getError().printStackTrace();
            System.exit(1);
        }
        if (!(result instanceof PatcherResult.Success)) {
            if (result instanceof PatcherResult.PartialSuccess) {
                for (PatchFailure f : ((PatcherResult.PartialSuccess) result).getFailedPatches()) {
                    System.out.println("FAILED PATCH " + f.getPatchName());
                    f.getError().printStackTrace();
                }
            }
            System.exit(2);
        }
        System.out.println("OK " + output.getAbsolutePath() + " SIZE=" + output.length());
        File ext = new File(new File(work, "tmp"), "extracted");
        System.out.println("EXTRACTED=" + ext);
    }

    private static void deleteRec(File f) {
        if (!f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRec(k);
        f.delete();
    }
}
