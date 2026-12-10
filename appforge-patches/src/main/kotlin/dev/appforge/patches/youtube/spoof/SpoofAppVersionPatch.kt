package dev.appforge.patches.youtube.spoof

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableFieldReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.bytecode.MutableClassDef
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.PatchOption
import dev.appforge.patches.youtube.YouTubePatches

/**
 * Reports an older client version in YouTube's playback request.
 *
 * Some YouTube releases begin playback and then load forever because the
 * server rejects the client version that the app puts in its Innertube
 * `ClientInfo`. ReVanced worked around this with a "Spoof app version" setting;
 * this is the equivalent targeted fix. It changes only the playback request,
 * not the version shown in the app.
 *
 * The patch is opt-in: enable it in the Manager and choose one target version.
 */
@PatchMetadata(
    name = "Spoof app version",
    description = "Reports an older client version for playback. Can fix videos that start and then buffer forever.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    options = [
        PatchOption(
            id = SpoofAppVersionPatch.OPTION_19_01_34,
            label = "19.01.34 (recommended)",
            description = "Playback compatibility target used by ReVanced's workaround.",
            defaultEnabled = true
        ),
        PatchOption(
            id = SpoofAppVersionPatch.OPTION_19_26_42,
            label = "19.26.42",
            description = "Alternative target for versions where 19.01.34 does not work.",
            defaultEnabled = false
        ),
        PatchOption(
            id = SpoofAppVersionPatch.OPTION_19_33_37,
            label = "19.33.37",
            description = "Alternative target for versions where older targets do not work.",
            defaultEnabled = false
        ),
        PatchOption(
            id = SpoofAppVersionPatch.OPTION_20_40_45,
            label = "20.40.45",
            description = "Newer target that avoids old-client warnings on recent builds.",
            defaultEnabled = false
        )
    ]
)
class SpoofAppVersionPatch(
    private val enabledOptions: Set<String> = setOf(OPTION_19_01_34)
) : BytecodePatch(
    fingerprints = setOf(
        SpoofAppVersionFingerprints.playerClientInfoFingerprint,
        SpoofAppVersionFingerprints.appVersionNameFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        val targetVersion = TARGETS.firstOrNull { (option, _) -> option in enabledOptions }?.second
            ?: throw PatchException(
                "Spoof app version needs one target version; enable one of the listed versions"
            )

        val result = SpoofAppVersionFingerprints.playerClientInfoFingerprint.resultOrThrow
        val mutableClass = context.proxy(result.classDef)
        val method = (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
            .firstOrNull { it.original == result.method }
            ?: throw PatchException("Could not edit ${result.methodSignature}")

        val instructions = method.implementation?.instructions
            ?: throw PatchException("Playback client-info method has no body")

        val releaseIndex = instructions.indexOfFirst { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
            reference is FieldReference &&
                reference.definingClass == "Landroid/os/Build\$VERSION;" &&
                reference.name == "RELEASE"
        }
        if (releaseIndex <= 0) {
            throw PatchException("Could not locate the OS version field in playback client info")
        }

        // The clientVersion field is the last object field written before the
        // Build.VERSION.RELEASE read. Replace its source register with the
        // requested version; the following iput-object keeps the same target.
        val clientVersionWriteIndex = (releaseIndex - 1 downTo 0).firstOrNull { index ->
            instructions[index].opcode == Opcode.IPUT_OBJECT
        } ?: throw PatchException("Could not locate the client version field in playback client info")

        val targetRegister = (instructions[clientVersionWriteIndex] as TwoRegisterInstruction).registerA
        val clientVersionField = (instructions[clientVersionWriteIndex] as ReferenceInstruction)
            .reference as FieldReference
        method.insertInstruction(
            clientVersionWriteIndex,
            BuilderInstruction31c(
                Opcode.CONST_STRING_JUMBO,
                targetRegister,
                ImmutableStringReference(targetVersion)
            )
        )

        // The enriched ClientInfo is also used by regular browse/startup
        // requests. Keep those on the real app version so YouTube does not
        // treat the whole app as an outdated client; only playback needs the
        // spoofed version.
        restoreVersionForGeneralRequests(mutableClass, clientVersionField)
    }

    /**
     * Restores the real app version in the enriched client-info method.
     *
     * `Laikl.e()` (the player request) is also called by `Laikl.a()`, which
     * builds the client info used by normal API traffic. Without this, the
     * old playback version leaks into every request and YouTube shows a
     * forced "Update available" screen.
     */
    private fun restoreVersionForGeneralRequests(
        mutableClass: MutableClassDef,
        clientVersionField: FieldReference
    ) {
        val versionResult = SpoofAppVersionFingerprints.appVersionNameFingerprint.result ?: return
        val generalMethod = (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
            .firstOrNull {
                it.name == "a" &&
                    it.returnType == CLIENT_INFO_TYPE &&
                    it.original.parameterTypes.isEmpty()
            } ?: return
        val implementation = generalMethod.implementation ?: return
        val instructions = implementation.instructions

        val checkCastIndex = instructions.indexOfFirst { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
            reference is com.android.tools.smali.dexlib2.iface.reference.TypeReference &&
                reference.type == CLIENT_INFO_TYPE
        }
        if (checkCastIndex < 0) return

        val contextField = mutableClass.fields.firstOrNull { it.type == CONTEXT_TYPE } ?: return
        val thisRegister = implementation.registerCount - 1
        if (thisRegister <= 2) return

        val versionMethod = ImmutableMethodReference(
            versionResult.classDef.type,
            versionResult.method.name,
            versionResult.method.parameterTypes,
            versionResult.method.returnType
        )
        val contextFieldRef = ImmutableFieldReference(
            mutableClass.type,
            contextField.name,
            CONTEXT_TYPE
        )

        val insertAt = checkCastIndex + 1
        generalMethod.insertInstruction(
            insertAt,
            BuilderInstruction22c(Opcode.IGET_OBJECT, 2, thisRegister, contextFieldRef)
        )
        generalMethod.insertInstruction(
            insertAt + 1,
            BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                1,
                2,
                0,
                0,
                0,
                0,
                versionMethod
            )
        )
        generalMethod.insertInstruction(
            insertAt + 2,
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 2)
        )
        generalMethod.insertInstruction(
            insertAt + 3,
            BuilderInstruction22c(Opcode.IPUT_OBJECT, 2, 0, clientVersionField)
        )
    }

    companion object {
        const val OPTION_19_01_34 = "version_19_01_34"
        const val OPTION_19_26_42 = "version_19_26_42"
        const val OPTION_19_33_37 = "version_19_33_37"
        const val OPTION_20_40_45 = "version_20_40_45"
        private const val CLIENT_INFO_TYPE =
            "Lcom/google/protos/youtube/api/innertube/InnertubeContext\$ClientInfo;"
        private const val CONTEXT_TYPE = "Landroid/content/Context;"

        private val TARGETS = listOf(
            OPTION_19_01_34 to "19.01.34",
            OPTION_19_26_42 to "19.26.42",
            OPTION_19_33_37 to "19.33.37",
            OPTION_20_40_45 to "20.40.45"
        )
    }
}