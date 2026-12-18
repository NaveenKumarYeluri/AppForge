package dev.appforge.patches.youtube.spoof

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.PatchOption
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * Reports an older client version in YouTube's playback request.
 *
 * Some YouTube releases begin playback and then load forever because the
 * server rejects the client version that the app puts in its player request.
 * A community workaround is to report an older app version; this applies that
 * workaround only to the player request, not to the version shown in the app or
 * the version used by browse/startup traffic.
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
    dependencies = [AppForgeSettingsPatch::class],
    options = [
        PatchOption(
            id = SpoofAppVersionPatch.OPTION_19_01_34,
            label = "19.01.34",
            description = "Legacy target for older YouTube versions.",
            defaultEnabled = false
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
            label = "20.40.45 (recommended)",
            description = "Newer target that avoids old-client warnings on recent builds.",
            defaultEnabled = true
        )
    ]
)
class SpoofAppVersionPatch(
    private val enabledOptions: Set<String> = setOf(OPTION_20_40_45)
) : BytecodePatch(
    fingerprints = setOf(
        SpoofClientFingerprints.playerClientInfoSetterFingerprint,
        SpoofClientFingerprints.createPlayerRequestBodyFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val selected = TARGETS.filter { (option, _) -> option in enabledOptions }
        if (selected.size != 1) {
            throw PatchException(
                "Spoof app version needs exactly one target version; select one of the listed versions"
            )
        }
        val targetVersion = selected.single().second

        val setter = SpoofClientFingerprints.playerClientInfoSetterFingerprint.resultOrThrow
        val createRequest = SpoofClientFingerprints.createPlayerRequestBodyFingerprint.resultOrThrow
        val setterInstructions = setter.method.implementation?.instructions?.toList()
            ?: throw PatchException("Player client-info setter has no body")
        val createInstructions = createRequest.method.implementation?.instructions?.toList()
            ?: throw PatchException("Player request method has no body")

        val clientInfoField = setterInstructions.firstNotNullOfOrNull { instruction ->
            if (instruction.opcode != Opcode.IPUT_OBJECT) return@firstNotNullOfOrNull null
            val reference = (instruction as ReferenceInstruction).reference as? FieldReference
            reference?.takeIf { it.type == CLIENT_INFO_TYPE }
        } ?: throw PatchException("Could not locate the player request ClientInfo field")

        val versionMarkerIndex = setterInstructions.indexOfFirst { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
            reference is StringReference && reference.string == "10.29"
        }
        if (versionMarkerIndex < 0) {
            throw PatchException("Could not locate the player client-version marker")
        }
        val clientVersionField = (versionMarkerIndex + 1 until setterInstructions.size)
            .firstNotNullOfOrNull { index ->
                val instruction = setterInstructions[index]
                if (instruction.opcode != Opcode.IPUT_OBJECT) return@firstNotNullOfOrNull null
                val reference = (instruction as ReferenceInstruction).reference as? FieldReference
                reference?.takeIf {
                    it.definingClass == CLIENT_INFO_TYPE && it.type == "Ljava/lang/String;"
                }
            } ?: throw PatchException("Could not locate the player client-version field")

        val containerType = clientInfoField.definingClass
        val checkCastIndex = createInstructions.indexOfFirst { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
            instruction.opcode == Opcode.CHECK_CAST &&
                reference is TypeReference && reference.type == containerType
        }
        if (checkCastIndex < 0) {
            throw PatchException("Could not locate the player request container")
        }
        val implementation = createRequest.method.implementation!!
        if (implementation.registerCount < 6) {
            throw PatchException("Player request method has too few registers")
        }

        val containerRegister = (createInstructions[checkCastIndex] as OneRegisterInstruction).registerA
        val clientInfoRegister = 4
        val valueRegister = 5

        val mutableClass = context.proxy(createRequest.classDef)
        val mutableMethod = (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
            .firstOrNull { it.original == createRequest.method }
            ?: throw PatchException("Could not edit the player request method")

        var index = checkCastIndex + 1
        mutableMethod.insertInstruction(
            index++,
            BuilderInstruction22c(Opcode.IGET_OBJECT, clientInfoRegister, containerRegister, clientInfoField)
        )
        mutableMethod.insertInstruction(
            index++,
            BuilderInstruction22c(Opcode.IGET_OBJECT, valueRegister, clientInfoRegister, clientVersionField)
        )
        mutableMethod.insertInstruction(
            index++,
            BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                1,
                valueRegister,
                0, 0, 0, 0,
                ImmutableMethodReference(
                    SettingsRuntime.HELPER_CLASS,
                    "resolveSpoofVersion",
                    listOf("Ljava/lang/String;"),
                    "Ljava/lang/String;"
                )
            )
        )
        mutableMethod.insertInstruction(
            index++,
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, valueRegister)
        )
        mutableMethod.insertInstruction(
            index,
            BuilderInstruction22c(Opcode.IPUT_OBJECT, valueRegister, clientInfoRegister, clientVersionField)
        )

        SettingsRuntime.markDefaultSpoofVersion(context, targetVersion)
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "spoof_app_version"
        const val OPTION_19_01_34 = "version_19_01_34"
        const val OPTION_19_26_42 = "version_19_26_42"
        const val OPTION_19_33_37 = "version_19_33_37"
        const val OPTION_20_40_45 = "version_20_40_45"
        private const val CLIENT_INFO_TYPE =
            "Lcom/google/protos/youtube/api/innertube/InnertubeContext\$ClientInfo;"

        private val TARGETS = listOf(
            OPTION_19_01_34 to "19.01.34",
            OPTION_19_26_42 to "19.26.42",
            OPTION_19_33_37 to "19.33.37",
            OPTION_20_40_45 to "20.40.45"
        )
    }
}
