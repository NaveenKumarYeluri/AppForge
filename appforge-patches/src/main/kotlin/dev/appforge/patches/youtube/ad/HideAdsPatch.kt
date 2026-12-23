package dev.appforge.patches.youtube.ad

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ThreeRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import java.util.BitSet
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.PatchOption
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Hide Ads (full ad blocker)
 *
 * Blocks YouTube's ad surfaces independently so the user can choose what to
 * hide. The options mirror ReVanced's Ads settings page and also include
 * AppForge's in-stream video and Shorts ad controls:
 *
 * - **video** — in-stream video ad scheduling and player-bytes ad layout
 * - **creator_store_shelf** — creator store shelf under the player
 * - **end_screen_store_banner** — shopping/store banners in end screens
 * - **overlay** — fullscreen/interstitial dialogs and legacy ad containers
 * - **feed** — general promoted/ad components (Elements/Litho filter)
 * - **merchandise** — merchandise/shopping carousel banners
 * - **promotion** — paid-promotion labels/disclosures
 * - **player_popup** — popup ad engagement panels over the player
 * - **self_sponsor** — self-promotion call-to-action shelf cards
 * - **shopping_links** — shopping links in descriptions
 * - **view_products** — View Products banner/product overlay
 * - **youtube_premium** — YouTube Premium promotions/offer cards
 * - **shorts** — Shorts ads (client OS-name spoof, with `/guide` restored)
 *
 * The component filters hook YouTube's Elements converter and return an empty
 * component for matched surfaces. The approach is inspired by ReVanced's Hide
 * ads patch; the implementation locates each target by its own bytecode shape
 * so it does not copy patch code.
 */
@PatchMetadata(
    name = "Hide Ads",
    description = "Full ad blocker with independent controls for video, creator store shelf, end screen store banner, fullscreen ads, general ads, merchandise banners, paid promotion label, player popup ads, self sponsored cards, shopping links, view products banner, YouTube Premium promotions and Shorts ads.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class, HideAdsResourcePatch::class],
    options = [
        PatchOption(
            id = AD_OPTION_VIDEO,
            label = "In-stream video ads",
            description = "Ads played before or during a video, including ad media prefetch."
        ),
        PatchOption(
            id = AD_OPTION_CREATOR_STORE_SHELF,
            label = "Hide creator store shelf",
            description = "Creator store shelf shown below the video player."
        ),
        PatchOption(
            id = AD_OPTION_END_SCREEN_STORE_BANNER,
            label = "Hide end screen store banner",
            description = "Shopping/store banners shown in video end screens."
        ),
        PatchOption(
            id = AD_OPTION_OVERLAY,
            label = "Hide fullscreen ads",
            description = "Interstitial/fullscreen ad dialogs and legacy ad containers."
        ),
        PatchOption(
            id = AD_OPTION_FEED,
            label = "Hide general ads",
            description = "Promoted cards, carousels and general ad components in feeds and search."
        ),
        PatchOption(
            id = AD_OPTION_MERCHANDISE,
            label = "Hide merchandise banners",
            description = "Merchandise and shopping carousel banners."
        ),
        PatchOption(
            id = AD_OPTION_PROMOTION,
            label = "Hide paid promotion label",
            description = "Paid promotion and sponsored disclosure labels."
        ),
        PatchOption(
            id = AD_OPTION_PLAYER_POPUP,
            label = "Hide player popup ads",
            description = "Popup ad panels opened over the video player."
        ),
        PatchOption(
            id = AD_OPTION_SELF_SPONSOR,
            label = "Hide self sponsored cards",
            description = "Self-promotion call-to-action shelf cards."
        ),
        PatchOption(
            id = AD_OPTION_SHOPPING_LINKS,
            label = "Hide shopping links",
            description = "Shopping links in the video description."
        ),
        PatchOption(
            id = AD_OPTION_VIEW_PRODUCTS,
            label = "Hide view products banner",
            description = "View Products banner and product overlay in the player."
        ),
        PatchOption(
            id = AD_OPTION_YOUTUBE_PREMIUM,
            label = "Hide YouTube Premium promotions",
            description = "YouTube Premium promo statements, banners and offer cards."
        ),
        PatchOption(
            id = AD_OPTION_SHORTS,
            label = "Shorts ads",
            description = "Ads served between Shorts."
        )
    ]
)
class HideAdsPatch(
    private val enabledOptions: Set<String> = DEFAULT_OPTIONS
) : BytecodePatch(
    fingerprints = buildSet {
        if (AD_OPTION_VIDEO in enabledOptions) {
            add(HideAdsFingerprints.videoAdTriggerFingerprint)
            add(HideAdsFingerprints.playerBytesAdLayoutFingerprint)
        }
    },
    // Optional surfaces may be missing on some versions; apply what exists.
    requireAllFingerprints = false
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val appliedKeys = linkedSetOf<String>()
        val failures = mutableListOf<String>()

        if (AD_OPTION_VIDEO in enabledOptions) {
            try {
                var guarded = 0
                listOf(
                    HideAdsFingerprints.videoAdTriggerFingerprint,
                    HideAdsFingerprints.playerBytesAdLayoutFingerprint
                ).forEach { fingerprint ->
                    val result = fingerprint.result ?: return@forEach
                    try {
                        SettingsGuards.guardVoid(
                            context,
                            result.classDef,
                            result.method,
                            SETTING_VIDEO
                        )
                        guarded++
                    } catch (error: Throwable) {
                        failures += "video(${fingerprint.describe}): ${error.message}"
                    }
                }
                if (guarded > 0) {
                    appliedKeys += SETTING_VIDEO
                } else {
                    failures += "video: no verified ad methods found"
                }
            } catch (error: Throwable) {
                failures += "video: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        val filterOptions = listOf(
            AD_OPTION_FEED to SETTING_FEED,
            AD_OPTION_PROMOTION to SETTING_PROMOTION,
            AD_OPTION_CREATOR_STORE_SHELF to SETTING_CREATOR_STORE_SHELF,
            AD_OPTION_MERCHANDISE to SETTING_MERCHANDISE,
            AD_OPTION_SELF_SPONSOR to SETTING_SELF_SPONSOR,
            AD_OPTION_SHOPPING_LINKS to SETTING_SHOPPING_LINKS,
            AD_OPTION_VIEW_PRODUCTS to SETTING_VIEW_PRODUCTS,
            AD_OPTION_YOUTUBE_PREMIUM to SETTING_YOUTUBE_PREMIUM
        ).filter { it.first in enabledOptions }
        var elementFilterHooked = false
        if (filterOptions.isNotEmpty()) {
            try {
                ensureElementFilter(context)
                elementFilterHooked = true
                for ((_, key) in filterOptions) {
                    appliedKeys += key
                }
            } catch (error: Throwable) {
                failures += "component filter: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_FEED in enabledOptions) {
            try {
                val attributionId = AdResourceIds.adAttributionId
                if (attributionId != null && hookAdAttributionView(context, attributionId)) {
                    appliedKeys += SETTING_FEED
                } else if (!elementFilterHooked) {
                    failures += "general ads: no ad attribution layout found"
                }
            } catch (error: Throwable) {
                if (!elementFilterHooked) {
                    failures += "general ads attribution: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }

        if (AD_OPTION_SHORTS in enabledOptions) {
            try {
                if (hookShortsAds(context)) {
                    appliedKeys += SETTING_SHORTS
                } else {
                    failures += "shorts: ad-free client OS hook not found"
                }
            } catch (error: Throwable) {
                failures += "shorts: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_OVERLAY in enabledOptions) {
            try {
                var overlayHooks = 0
                if (hookFullscreenDialog(context)) overlayHooks++
                if (hookInterstitialContainer(context)) overlayHooks++
                if (overlayHooks > 0) {
                    appliedKeys += SETTING_OVERLAY
                } else {
                    failures += "fullscreen ads: no dialog/interstitial hook found"
                }
            } catch (error: Throwable) {
                failures += "fullscreen ads: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_PROMOTION in enabledOptions) {
            try {
                if (hookShortsPaidPromotionLabel(context)) {
                    appliedKeys += SETTING_PROMOTION
                } else if (!elementFilterHooked) {
                    failures += "paid promotion: label hook not found"
                }
            } catch (error: Throwable) {
                if (!elementFilterHooked) {
                    failures += "paid promotion: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }

        if (AD_OPTION_END_SCREEN_STORE_BANNER in enabledOptions) {
            try {
                if (hookEndScreenStoreBanner(context)) {
                    appliedKeys += SETTING_END_SCREEN_STORE_BANNER
                } else {
                    failures += "end screen store banner: target not found"
                }
            } catch (error: Throwable) {
                failures += "end screen store banner: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_PLAYER_POPUP in enabledOptions) {
            try {
                if (hookPlayerPopupAds(context)) {
                    appliedKeys += SETTING_PLAYER_POPUP_ADS
                } else {
                    failures += "player popup ads: target not found"
                }
            } catch (error: Throwable) {
                failures += "player popup ads: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_YOUTUBE_PREMIUM in enabledOptions) {
            try {
                if (hookYouTubePremiumOffer(context)) {
                    appliedKeys += SETTING_YOUTUBE_PREMIUM
                } else if (!elementFilterHooked) {
                    failures += "YouTube Premium promotions: target not found"
                }
            } catch (error: Throwable) {
                if (!elementFilterHooked) {
                    failures += "YouTube Premium promotions: ${error.message ?: error.javaClass.simpleName}"
                }
            }
        }

        if (appliedKeys.isEmpty()) {
            throw PatchException(
                "None of the selected ad surfaces could be patched in this YouTube version" +
                    if (failures.isEmpty()) "" else ": " + failures.joinToString("; ")
            )
        }

        for (key in appliedKeys) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    // ---------------------------------------------------------------------
    // General ads: Elements/Litho component filter
    // ---------------------------------------------------------------------

    /**
     * Installs the Elements converter hook once per patch context so the
     * Shorts patch can reuse it when Hide Ads is not selected.
     */
    internal fun ensureElementFilter(context: BytecodeContext) {
        synchronized(installedFilterContexts) {
            if (installedFilterContexts.containsKey(context)) return
        }
        installElementFilter(context)
        synchronized(installedFilterContexts) {
            installedFilterContexts[context] = true
        }
    }

    private fun installElementFilter(context: BytecodeContext) {
        val createMethod = findElementCreateMethod(context)
            ?: throw PatchException("Could not locate the Elements component converter")
        val createClass = context.findClassByType(createMethod.definingClass)
            ?: throw PatchException("Could not resolve component converter class")
        val contextClass = findConversionContextClass(context, createMethod)
            ?: throw PatchException("Could not locate the Elements conversion context")
        val pathBuilderField = contextClass.fields.singleOrNull {
            it.type == "Ljava/lang/StringBuilder;"
        } ?: throw PatchException("Conversion context has no path builder field")
        val identifierField = findIdentifierField(contextClass)
            ?: throw PatchException("Could not locate conversion context identifier field")
        val emptyComponent = findEmptyComponentTarget(context, createMethod)
            ?: throw PatchException("Could not locate the empty Elements component builder")

        val parameterTypes = createMethod.parameterTypes.map { it.toString() }
        val parameterRegisters = parameterRegisters(createMethod)
        val engineIndex = parameterTypes.indexOf(emptyComponent.builderMethod.parameterTypes[0].toString())
        val contextIndex = parameterTypes.indexOf(contextClass.type)
        if (engineIndex < 0 || contextIndex < 0) {
            throw PatchException("Unexpected component converter parameter layout")
        }
        val engineRegister = parameterRegisters[engineIndex]
        val contextRegister = parameterRegisters[contextIndex]
        val elementRegister = parameterRegisters.getOrNull(2)
        val elementType = parameterTypes.getOrNull(2)
        val elementBytesMethod = if (elementType != null) {
            findElementBytesMethod(context, elementType)
        } else {
            null
        }
        val elementBytesRef = elementBytesMethod?.let {
            ImmutableMethodReference(it.definingClass, it.name, emptyList(), "[B")
        }

        val originalImpl = createMethod.implementation
            ?: throw PatchException("Component converter has no body")
        val totalParameterWords = 1 + parameterTypes.sumOf { type ->
            if (type == "J" || type == "D") 2 else 1
        }
        val localRegisters = originalImpl.registerCount - totalParameterWords
        if (localRegisters < 5) {
            throw PatchException("Component converter has too few local registers")
        }

        val originalInstructions = originalImpl.instructions.toList()
        val returnIndices = originalInstructions.withIndex()
            .filter { it.value.opcode == Opcode.RETURN_OBJECT }
            .map { it.index }
        if (returnIndices.isEmpty()) {
            throw PatchException("Component converter has no object return")
        }

        val isFilteredRef = if (elementBytesRef != null && elementRegister != null) {
            ImmutableMethodReference(
                AD_HELPER_CLASS,
                "isFiltered",
                listOf(
                    "Ljava/lang/StringBuilder;",
                    "Ljava/lang/String;",
                    "Ljava/lang/Object;",
                    "[B"
                ),
                "Z"
            )
        } else {
            ImmutableMethodReference(
                AD_HELPER_CLASS,
                "isFiltered",
                listOf(
                    "Ljava/lang/StringBuilder;",
                    "Ljava/lang/String;",
                    "Ljava/lang/Object;"
                ),
                "Z"
            )
        }
        val emptyBuilderRef = ImmutableMethodReference(
            emptyComponent.emptyClass.type,
            emptyComponent.builderMethod.name,
            emptyComponent.builderMethod.parameterTypes.map { it.toString() },
            emptyComponent.builderMethod.returnType
        )

        val mutable = SettingsRuntime.mutableMethod(context, createClass, createMethod)
        for (returnIndex in returnIndices.sortedDescending()) {
            val returnRegister =
                (originalInstructions[returnIndex] as? OneRegisterInstruction)?.registerA
                    ?: throw PatchException("Unsupported component return instruction")
            val base = findFreeRegisterGroup(localRegisters, 5, returnRegister)
                ?: throw PatchException("No free register group for ad filter hook")
            val impl = mutable.implementation
                ?: throw PatchException("Component converter has no mutable body")
            val keepLabel = impl.newLabelForIndex(returnIndex)

            val injected = mutableListOf<BuilderInstruction>()
            // vBase+2 = conversion context; vBase = path builder, vBase+1 = identifier
            injected += BuilderInstruction22x(Opcode.MOVE_OBJECT_FROM16, base + 2, contextRegister)
            injected += BuilderInstruction22c(
                Opcode.IGET_OBJECT,
                base,
                base + 2,
                pathBuilderField as FieldReference
            )
            injected += BuilderInstruction22c(
                Opcode.IGET_OBJECT,
                base + 1,
                base + 2,
                identifierField
            )
            if (elementBytesRef != null && elementRegister != null) {
                // vBase+3 = raw element proto bytes for buffer checks.
                injected += invokeInterfaceSingle(elementRegister, elementBytesRef)
                injected += BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, base + 3)
                injected += BuilderInstruction3rc(
                    Opcode.INVOKE_STATIC_RANGE,
                    base,
                    4,
                    isFilteredRef
                )
                injected += BuilderInstruction11x(Opcode.MOVE_RESULT, base + 4)
                injected += BuilderInstruction21t(Opcode.IF_EQZ, base + 4, keepLabel)
            } else {
                injected += BuilderInstruction3rc(
                    Opcode.INVOKE_STATIC_RANGE,
                    base,
                    3,
                    isFilteredRef
                )
                injected += BuilderInstruction11x(Opcode.MOVE_RESULT, base + 3)
                injected += BuilderInstruction21t(Opcode.IF_EQZ, base + 3, keepLabel)
            }
            // Filtered: build an EmptyComponent wrapping component and return it.
            injected += BuilderInstruction22x(Opcode.MOVE_OBJECT_FROM16, base, engineRegister)
            injected += BuilderInstruction3rc(
                Opcode.INVOKE_STATIC_RANGE,
                base,
                1,
                emptyBuilderRef
            )
            injected += BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, base)
            injected += BuilderInstruction22c(
                Opcode.IGET_OBJECT,
                base,
                base,
                emptyComponent.holderField
            )
            injected += BuilderInstruction11x(Opcode.RETURN_OBJECT, base)
            injected.forEachIndexed { offset, instruction ->
                mutable.insertInstruction(returnIndex + offset, instruction)
            }
        }

        // Element buffers are read directly from the current element in the
        // converter return hook above, so no global buffer hook is needed.
    }

    private fun findElementBytesMethod(
        context: BytecodeContext,
        elementType: String
    ): Method? {
        val visited = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(elementType)
        while (queue.isNotEmpty()) {
            val type = queue.removeFirst()
            if (!visited.add(type)) continue
            val classDef = context.findClassByType(type) ?: continue
            val direct = classDef.methods.firstOrNull { method ->
                method.name == "f" &&
                    method.returnType == "[B" &&
                    method.parameterTypes.isEmpty()
            }
            if (direct != null) return direct
            val fallback = classDef.methods.firstOrNull { method ->
                method.returnType == "[B" &&
                    method.parameterTypes.isEmpty()
            }
            if (fallback != null) return fallback
            for (parent in classDef.interfaces) queue.add(parent.toString())
            classDef.superclass?.let { queue.add(it) }
        }
        return null
    }

    private fun invokeInterfaceSingle(
        register: Int,
        reference: MethodReference
    ): BuilderInstruction {
        return if (register <= 15) {
            BuilderInstruction35c(
                Opcode.INVOKE_INTERFACE,
                1,
                register,
                0, 0, 0, 0,
                reference
            )
        } else {
            BuilderInstruction3rc(
                Opcode.INVOKE_INTERFACE_RANGE,
                register,
                1,
                reference
            )
        }
    }

    private fun findElementCreateMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                val strings = methodStrings(method)
                if ("Element missing type" in strings &&
                    "Element missing correct type extension" in strings
                ) {
                    return method
                }
            }
        }
        return null
    }

    private fun findConversionContextClass(
        context: BytecodeContext,
        createMethod: Method
    ): ClassDef? {
        for (parameter in createMethod.parameterTypes) {
            val classDef = context.findClassByType(parameter.toString()) ?: continue
            val fields = classDef.fields.toList()
            if (fields.any { it.type == "Ljava/lang/StringBuilder;" } &&
                fields.any { it.type == "Ljava/lang/String;" }
            ) {
                return classDef
            }
        }
        return null
    }

    /**
     * The conversion context's toString() prints `${'$'}{... identifierProperty=...}`.
     * Trace the value appended after that label back to its String field.
     */
    private fun findIdentifierField(contextClass: ClassDef): FieldReference? {
        val toStringMethod = contextClass.methods.firstOrNull { method ->
            method.name == "toString" &&
                method.parameterTypes.isEmpty() &&
                method.returnType == "Ljava/lang/String;" &&
                method.implementation != null
        } ?: return null
        val instructions = toStringMethod.implementation!!.instructions.toList()
        val markerIndex = instructions.indexOfFirst { instruction ->
            instructionString(instruction)?.contains("identifierProperty") == true
        }
        if (markerIndex < 0) return null

        for (index in markerIndex + 1 until instructions.size) {
            val instruction = instructions[index]
            if (instruction.opcode != Opcode.INVOKE_VIRTUAL) continue
            val reference = instructionMethod(instruction) ?: continue
            if (reference.definingClass != "Ljava/lang/StringBuilder;" ||
                reference.name != "append" ||
                reference.parameterTypes != listOf("Ljava/lang/String;")
            ) {
                continue
            }
            val registers = invokeRegisters(instruction)
            if (registers.size < 2) continue
            val field = traceStringRegisterSource(
                instructions,
                index,
                registers[1],
                contextClass.type
            )
            if (field != null) return field
        }
        return null
    }

    private fun traceStringRegisterSource(
        instructions: List<Instruction>,
        beforeIndex: Int,
        startRegister: Int,
        contextType: String
    ): FieldReference? {
        var register = startRegister
        for (index in beforeIndex - 1 downTo 0) {
            val instruction = instructions[index]
            val written = instructionWriteRegister(instruction)
            if (written != register) continue
            val field = instructionField(instruction)
            if (field != null) {
                return field.takeIf {
                    it.definingClass == contextType && it.type == "Ljava/lang/String;"
                }
            }
            if (instruction.opcode.name.startsWith("MOVE")) {
                val source = (instruction as? TwoRegisterInstruction)?.registerB
                if (source != null) {
                    register = source
                    continue
                }
            }
            return null
        }
        return null
    }

    private data class EmptyComponentTarget(
        val emptyClass: ClassDef,
        val builderMethod: Method,
        val holderField: FieldReference
    )

    private fun findEmptyComponentTarget(
        context: BytecodeContext,
        createMethod: Method
    ): EmptyComponentTarget? {
        val createParameterTypes = createMethod.parameterTypes.map { it.toString() }.toSet()
        for (classDef in context.classes) {
            val hasEmptyName = classDef.methods.any { method ->
                method.name == "<init>" &&
                    method.parameterTypes.isEmpty() &&
                    method.implementation?.instructions?.any {
                        instructionString(it) == "EmptyComponent"
                    } == true
            }
            if (!hasEmptyName) continue
            val staticMethods = classDef.methods.filter { method ->
                (method.accessFlags and AccessFlags.STATIC.value) != 0 &&
                    method.name != "<clinit>" &&
                    method.name != "<init>" &&
                    method.implementation != null
            }
            for (builderMethod in staticMethods) {
                if (builderMethod.parameterTypes.size != 1) continue
                val engineType = builderMethod.parameterTypes[0].toString()
                if (engineType !in createParameterTypes) continue
                val holderClass =
                    context.findClassByType(builderMethod.returnType) ?: continue
                val matchingFields = holderClass.fields.filter { it.type == classDef.type }
                if (matchingFields.size != 1) continue
                return EmptyComponentTarget(
                    classDef,
                    builderMethod,
                    matchingFields[0]
                )
            }
        }
        return null
    }

    private fun findProtoBufferMethod(context: BytecodeContext): Method? {
        val pattern = listOf(
            Opcode.IF_EQZ,
            Opcode.IPUT,
            Opcode.INVOKE_VIRTUAL,
            Opcode.MOVE_RESULT,
            Opcode.SUB_INT_2ADDR,
            Opcode.IPUT,
            Opcode.IGET_OBJECT,
            Opcode.INVOKE_VIRTUAL,
            Opcode.MOVE_RESULT,
            Opcode.IPUT,
            Opcode.RETURN_VOID,
            Opcode.CONST_4,
            Opcode.IPUT,
            Opcode.IPUT,
            Opcode.GOTO
        )
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V" ||
                    method.parameterTypes.size != 2 ||
                    method.parameterTypes[0] != "I" ||
                    method.parameterTypes[1] != "Ljava/nio/ByteBuffer;" ||
                    method.implementation == null
                ) {
                    continue
                }
                val instructions = method.implementation!!.instructions.toList()
                val opcodes = instructions.map { it.opcode }.filter { it != Opcode.NOP }
                if (!containsContiguous(opcodes, pattern)) continue
                val usesByteBuffer = instructions.any { instruction ->
                    val reference = instructionMethod(instruction)
                    reference?.definingClass == "Ljava/nio/ByteBuffer;"
                }
                if (!usesByteBuffer) continue
                return method
            }
        }
        return null
    }

    // ---------------------------------------------------------------------
    // Shorts ads: client OS-name spoof + guide endpoint restore
    // ---------------------------------------------------------------------

    private fun hookShortsAds(context: BytecodeContext): Boolean {
        val osNameMethod = findOsNameSelectionMethod(context) ?: return false
        val osNameClass = context.findClassByType(osNameMethod.definingClass) ?: return false
        val osInstructions = osNameMethod.implementation?.instructions?.toList() ?: return false
        val automotiveIndex = osInstructions.indexOfFirst {
            instructionString(it) == "Android Automotive"
        }
        if (automotiveIndex <= 0) return false
        var conditionIndex = -1
        for (index in automotiveIndex - 1 downTo maxOf(0, automotiveIndex - 6)) {
            if (osInstructions[index].opcode == Opcode.IF_EQZ) {
                conditionIndex = index
                break
            }
        }
        if (conditionIndex < 0) return false
        val conditionRegister =
            (osInstructions[conditionIndex] as? OneRegisterInstruction)?.registerA
                ?: return false

        // Locate everything for the guide override before modifying bytecode.
        val clientInfoMethod = findClientInfoBuilderMethod(context) ?: return false
        val builderType = clientInfoMethod.returnType
        val guideClass = findGuideEndpointClass(context, builderType) ?: return false
        val builderGetter = findClientInfoBuilderGetter(context, guideClass, builderType)
            ?: return false
        val requestBodyMethod = findGuideRequestBodyMethod(guideClass) ?: return false

        val osMutable = SettingsRuntime.mutableMethod(context, osNameClass, osNameMethod)
        osMutable.insertInstruction(
            conditionIndex,
            invokeStaticSingle(
                conditionRegister,
                ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "shortsAdsEnabled",
                    listOf("Z"),
                    "Z"
                )
            )
        )
        osMutable.insertInstruction(
            conditionIndex + 1,
            BuilderInstruction11x(Opcode.MOVE_RESULT, conditionRegister)
        )

        val guideMutable = SettingsRuntime.mutableMethod(
            context,
            guideClass,
            requestBodyMethod
        )
        val thisRegister = thisRegister(requestBodyMethod)
        if (thisRegister < 0) return false
        val getterRef = ImmutableMethodReference(
            builderGetter.first.type,
            builderGetter.second.name,
            emptyList(),
            builderGetter.second.returnType
        )
        val fixRef = ImmutableMethodReference(
            AD_HELPER_CLASS,
            "fixGuideClientInfo",
            listOf("Ljava/lang/Object;"),
            "V"
        )
        val bodyInstructions = requestBodyMethod.implementation?.instructions?.toList()
            ?: return false
        val insertIndex = if (bodyInstructions.size == 1 &&
            bodyInstructions[0].opcode == Opcode.RETURN_VOID
        ) {
            0
        } else {
            bodyInstructions.indices.lastOrNull {
                bodyInstructions[it].opcode == Opcode.RETURN_VOID
            } ?: return false
        }
        val hook = listOf(
            invokeVirtualSingle(thisRegister, getterRef),
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, thisRegister),
            invokeStaticSingle(thisRegister, fixRef)
        )
        hook.forEachIndexed { offset, instruction ->
            guideMutable.insertInstruction(insertIndex + offset, instruction)
        }
        return true
    }

    private fun findOsNameSelectionMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                val strings = methodStrings(method)
                if ("Android Automotive" in strings &&
                    ("Android Wear" in strings || "ChromeOS" in strings)
                ) {
                    return method
                }
            }
        }
        return null
    }

    private fun findClientInfoBuilderMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                if (!method.returnType.startsWith("L")) continue
                var hasBrand = false
                var hasManufacturer = false
                var hasModel = false
                var hasRelease = false
                var hasSdk = false
                for (instruction in method.implementation!!.instructions) {
                    val field = instructionField(instruction) ?: continue
                    when {
                        field.definingClass == "Landroid/os/Build;" && field.name == "BRAND" ->
                            hasBrand = true
                        field.definingClass == "Landroid/os/Build;" &&
                            field.name == "MANUFACTURER" -> hasManufacturer = true
                        field.definingClass == "Landroid/os/Build;" && field.name == "MODEL" ->
                            hasModel = true
                        field.definingClass == "Landroid/os/Build\$VERSION;" &&
                            field.name == "RELEASE" -> hasRelease = true
                        field.definingClass == "Landroid/os/Build\$VERSION;" &&
                            field.name == "SDK_INT" -> hasSdk = true
                    }
                }
                if (hasBrand && hasManufacturer && hasModel && hasRelease && hasSdk) {
                    return method
                }
            }
        }
        return null
    }

    private fun findGuideEndpointClass(
        context: BytecodeContext,
        builderType: String
    ): ClassDef? {
        for (classDef in context.classes) {
            val hasGuideConstructor = classDef.methods.any { method ->
                method.name == "<init>" &&
                    method.implementation?.instructions?.any {
                        instructionString(it) == "guide"
                    } == true
            }
            if (!hasGuideConstructor) continue
            if (findClientInfoBuilderGetter(context, classDef, builderType) != null) {
                return classDef
            }
        }
        return null
    }

    private fun findClientInfoBuilderGetter(
        context: BytecodeContext,
        startClass: ClassDef,
        builderType: String
    ): Pair<ClassDef, Method>? {
        var current: ClassDef? = startClass
        var depth = 0
        while (current != null && depth < 12) {
            val method = current.methods.firstOrNull { candidate ->
                candidate.name != "<init>" &&
                    candidate.name != "<clinit>" &&
                    (candidate.accessFlags and AccessFlags.STATIC.value) == 0 &&
                    candidate.returnType == builderType &&
                    candidate.parameterTypes.isEmpty() &&
                    candidate.implementation != null
            }
            if (method != null) return current to method
            current = current.superclass?.let { context.findClassByType(it) }
            depth++
        }
        return null
    }

    private fun findGuideRequestBodyMethod(classDef: ClassDef): Method? {
        return classDef.methods.firstOrNull { method ->
            method.returnType == "V" &&
                method.parameterTypes.isEmpty() &&
                (method.accessFlags and AccessFlags.PROTECTED.value) != 0 &&
                (method.accessFlags and AccessFlags.FINAL.value) != 0 &&
                method.implementation != null &&
                method.implementation!!.instructions.any {
                    it.opcode == Opcode.RETURN_VOID
                }
        }
    }

    // ---------------------------------------------------------------------
    // Fullscreen / overlay ads
    // ---------------------------------------------------------------------

    private fun hookFullscreenDialog(context: BytecodeContext): Boolean {
        val method = findFullscreenDialogMethod(context) ?: return false
        val classDef = context.findClassByType(method.definingClass) ?: return false
        val instructions = method.implementation?.instructions?.toList() ?: return false
        val showReference = instructions.firstNotNullOfOrNull { instruction ->
            val reference = instructionMethod(instruction) ?: return@firstNotNullOfOrNull null
            reference.takeIf {
                it.name == "show" &&
                    it.returnType == "V" &&
                    it.parameterTypes.isEmpty()
            }
        } ?: return false
        val dialogClass = showReference.definingClass
        val dialogStoreIndex = instructions.indices.reversed().firstOrNull { index ->
            val instruction = instructions[index]
            if (instruction.opcode != Opcode.IPUT_OBJECT) return@firstOrNull false
            val field = instructionField(instruction) ?: return@firstOrNull false
            field.type == dialogClass && field.definingClass == method.definingClass
        } ?: return false
        val dialogRegister = (instructions[dialogStoreIndex] as? TwoRegisterInstruction)
            ?.registerA ?: return false
        val parameterRegister = parameterRegisters(method).firstOrNull() ?: return false

        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        mutable.insertInstruction(
            dialogStoreIndex,
            invokeStaticSingle(
                dialogRegister,
                ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "dismissFullscreenDialog",
                    listOf("Ljava/lang/Object;"),
                    "V"
                )
            )
        )
        mutable.insertInstruction(
            0,
            invokeStaticSingle(
                parameterRegister,
                ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "checkFullscreenDialog",
                    listOf("[B"),
                    "V"
                )
            )
        )
        return true
    }

    private fun findFullscreenDialogMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V" || method.implementation == null) continue
                val parameterTypes = method.parameterTypes.map { it.toString() }
                if (parameterTypes.size != 2 ||
                    parameterTypes[0] != "[B" ||
                    !parameterTypes[1].startsWith("L")
                ) {
                    continue
                }
                val instructions = method.implementation!!.instructions.toList()
                val hasShow = instructions.any { instruction ->
                    val reference = instructionMethod(instruction) ?: return@any false
                    reference.name == "show" &&
                        reference.returnType == "V" &&
                        reference.parameterTypes.isEmpty()
                }
                val hasWindowAnimations = instructions.any { instruction ->
                    val reference = instructionMethod(instruction) ?: return@any false
                    reference.definingClass == "Landroid/view/Window;" &&
                        reference.name == "setWindowAnimations"
                }
                if (hasShow && hasWindowAnimations) return method
            }
        }
        return null
    }

    private fun hookInterstitialContainer(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                val instructions = method.implementation!!.instructions.toList()
                val hasOverlayString = instructions.any {
                    instructionString(it) == "overlay_controller_param"
                }
                if (!hasOverlayString) continue
                val findViewIndex = instructions.indexOfFirst { instruction ->
                    val reference = instructionMethod(instruction) ?: return@indexOfFirst false
                    reference.name == "findViewById" &&
                        reference.returnType == "Landroid/view/View;"
                }
                if (findViewIndex < 0) continue
                val moveIndex = (findViewIndex + 1 until instructions.size)
                    .firstOrNull { instructions[it].opcode == Opcode.MOVE_RESULT_OBJECT }
                    ?: continue
                val viewRegister =
                    (instructions[moveIndex] as? OneRegisterInstruction)?.registerA
                        ?: continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                mutable.insertInstruction(
                    moveIndex + 1,
                    invokeStaticSingle(
                        viewRegister,
                        ImmutableMethodReference(
                            AD_HELPER_CLASS,
                            "hideFullscreenAdView",
                            listOf("Landroid/view/View;"),
                            "V"
                        )
                    )
                )
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------------
    // Paid promotion labels
    // ---------------------------------------------------------------------

    private fun hookShortsPaidPromotionLabel(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "Landroid/widget/TextView;") continue
                if (method.parameterTypes.map { it.toString() } !=
                    listOf("Landroid/view/View;", "Z")
                ) {
                    continue
                }
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val looksLikeBadgeLabelBinder = instructions.any { instruction ->
                    val reference = instructionMethod(instruction) ?: return@any false
                    reference.name == "findViewById" &&
                        reference.returnType == "Landroid/view/View;"
                } && instructions.any { instruction ->
                    val reference = instructionMethod(instruction) ?: return@any false
                    reference.definingClass == "Landroid/widget/TextView;" &&
                        reference.name == "setVisibility"
                }
                if (!looksLikeBadgeLabelBinder) continue
                val returnIndices = instructions.indices.filter {
                    instructions[it].opcode == Opcode.RETURN_OBJECT
                }
                if (returnIndices.isEmpty()) continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val hideRef = ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "hidePaidPromotionLabel",
                    listOf("Landroid/widget/TextView;"),
                    "V"
                )
                for (returnIndex in returnIndices.sortedDescending()) {
                    val register =
                        (instructions[returnIndex] as? OneRegisterInstruction)?.registerA
                            ?: continue
                    mutable.insertInstruction(
                        returnIndex,
                        invokeStaticSingle(register, hideRef)
                    )
                }
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------------
    // General ads: ad-attribution layout hiding
    // ---------------------------------------------------------------------

    private fun hookAdAttributionView(context: BytecodeContext, resourceId: Int): Boolean {
        var hooked = 0
        val helperRef = ImmutableMethodReference(
            AD_HELPER_CLASS,
            "hideAdAttributionView",
            listOf("Landroid/view/View;"),
            "V"
        )
        for (classDef in context.classes.toList()) {
            for (method in classDef.methods.toList()) {
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val insertions = mutableListOf<Pair<Int, Int>>()
                for (index in 0 until instructions.size - 1) {
                    val literal =
                        (instructions[index] as? NarrowLiteralInstruction)?.narrowLiteral
                            ?: continue
                    if (literal != resourceId) continue
                    val next = instructions[index + 1]
                    if (next.opcode != Opcode.INVOKE_VIRTUAL) continue
                    val reference = instructionMethod(next) ?: continue
                    if (reference.name != "findViewById" ||
                        reference.parameterTypes.map { it.toString() } != listOf("I") ||
                        reference.returnType != "Landroid/view/View;"
                    ) {
                        continue
                    }
                    val registers = invokeRegisters(next)
                    if (registers.isEmpty()) continue
                    insertions += (index + 1) to registers[0]
                }
                if (insertions.isEmpty()) continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                for ((insertIndex, receiverRegister) in insertions.sortedByDescending { it.first }) {
                    mutable.insertInstruction(
                        insertIndex,
                        invokeStaticSingle(receiverRegister, helperRef)
                    )
                    hooked++
                }
            }
        }
        return hooked > 0
    }

    // ---------------------------------------------------------------------
    // End screen store banner
    // ---------------------------------------------------------------------

    private fun hookEndScreenStoreBanner(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V" ||
                    method.parameterTypes.isNotEmpty() ||
                    method.implementation == null
                ) {
                    continue
                }
                if ((method.accessFlags and AccessFlags.PUBLIC.value) == 0 ||
                    (method.accessFlags and AccessFlags.FINAL.value) == 0
                ) {
                    continue
                }
                val instructions = method.implementation!!.instructions.toList()
                var hasFindView = false
                var hasRemoveAll = false
                var addCount = 0
                for (instruction in instructions) {
                    val reference = instructionMethod(instruction) ?: continue
                    if (reference.name == "findViewById") hasFindView = true
                    if (reference.name == "removeAllViews") hasRemoveAll = true
                    if (reference.name == "add" &&
                        reference.parameterTypes.map { it.toString() } ==
                        listOf("Ljava/lang/Object;") &&
                        reference.returnType == "Z"
                    ) {
                        addCount++
                    }
                }
                if (!hasFindView || !hasRemoveAll || addCount < 2) continue

                val addIndex = instructions.indices.reversed().firstOrNull { index ->
                    val instruction = instructions[index]
                    if (instruction.opcode != Opcode.INVOKE_VIRTUAL) return@firstOrNull false
                    val reference = instructionMethod(instruction) ?: return@firstOrNull false
                    reference.name == "add" &&
                        reference.parameterTypes.map { it.toString() } ==
                        listOf("Ljava/lang/Object;") &&
                        reference.returnType == "Z"
                } ?: return false
                val registers = invokeRegisters(instructions[addIndex])
                if (registers.size < 2) return false
                val helperRef = ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "hideEndScreenStoreBanner",
                    listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
                    "V"
                )
                val replacement: BuilderInstruction = if (registers[0] <= 15 && registers[1] <= 15) {
                    BuilderInstruction35c(
                        Opcode.INVOKE_STATIC,
                        2,
                        registers[0],
                        registers[1],
                        0, 0, 0,
                        helperRef
                    )
                } else if (registers[1] == registers[0] + 1) {
                    BuilderInstruction3rc(
                        Opcode.INVOKE_STATIC_RANGE,
                        registers[0],
                        2,
                        helperRef
                    )
                } else {
                    return false
                }
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                mutable.replaceInstruction(addIndex, replacement)
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------------
    // Player popup ad panels
    // ---------------------------------------------------------------------

    private fun hookPlayerPopupAds(context: BytecodeContext): Boolean {
        val marker =
            "EngagementPanelController: cannot show EngagementPanel before EngagementPanelController.init() has been called."
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                if (!method.returnType.startsWith("L")) continue
                if (marker !in methodStrings(method)) continue
                val implementation = method.implementation!!
                val localCount = localRegisterCount(method)
                if (localCount < 1) return false
                val instructions = implementation.instructions.toList()
                val calls = mutableListOf<Pair<Int, Int>>()
                for ((index, instruction) in instructions.withIndex()) {
                    if (instruction.opcode != Opcode.INVOKE_DIRECT &&
                        instruction.opcode != Opcode.INVOKE_DIRECT_RANGE
                    ) {
                        continue
                    }
                    val reference = instructionMethod(instruction) ?: continue
                    if (reference.name != "<init>") continue
                    val parameters = reference.parameterTypes.map { it.toString() }
                    if (parameters.size != 3 ||
                        !parameters[0].startsWith("L") ||
                        parameters[1] != "Ljava/lang/String;" ||
                        !parameters[2].startsWith("L")
                    ) {
                        continue
                    }
                    val registers = invokeRegisters(instruction)
                    if (registers.size < 4) continue
                    // [constructed object, panel map, panel id, panel controller]
                    calls += index to registers[2]
                }
                if (calls.isEmpty()) continue

                val liveIn = computeLiveIn(
                    instructions,
                    implementation.registerCount
                ) ?: return false
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val helperRef = ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "isPlayerPopupAd",
                    listOf("Ljava/lang/String;"),
                    "Z"
                )
                var hooked = 0
                for ((callIndex, panelIdRegister) in calls.sortedByDescending { it.first }) {
                    val live = liveIn.getOrNull(callIndex) ?: continue
                    var scratch = -1
                    for (register in 0 until localCount) {
                        if (register != panelIdRegister && !live.get(register)) {
                            scratch = register
                            break
                        }
                    }
                    if (scratch < 0) continue
                    val impl = mutable.implementation ?: break
                    val keepLabel = impl.newLabelForIndex(callIndex)
                    val injected = listOf(
                        invokeStaticSingle(panelIdRegister, helperRef),
                        BuilderInstruction11x(Opcode.MOVE_RESULT, scratch),
                        BuilderInstruction21t(Opcode.IF_EQZ, scratch, keepLabel),
                        BuilderInstruction11n(Opcode.CONST_4, scratch, 0),
                        BuilderInstruction11x(Opcode.RETURN_OBJECT, scratch)
                    )
                    injected.forEachIndexed { offset, instruction ->
                        mutable.insertInstruction(callIndex + offset, instruction)
                    }
                    hooked++
                }
                return hooked > 0
            }
        }
        return false
    }

    // ---------------------------------------------------------------------
    // YouTube Premium promotion offer module
    // ---------------------------------------------------------------------

    private fun hookYouTubePremiumOffer(context: BytecodeContext): Boolean {
        val classDef = context.classes.firstOrNull {
            it.type.endsWith("/CompactYpcOfferModuleView;")
        } ?: return false
        val method = classDef.methods.firstOrNull { candidate ->
            candidate.name == "onMeasure" &&
                candidate.returnType == "V" &&
                candidate.parameterTypes.map { it.toString() } == listOf("I", "I") &&
                candidate.implementation != null
        } ?: return false
        val localCount = localRegisterCount(method)
        val thisReg = thisRegister(method)
        if (localCount < 3 || thisReg < 0 || thisReg > 15) return false
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        val impl = mutable.implementation ?: return false
        val normalLabel = impl.newLabelForIndex(0)
        val helperRef = ImmutableMethodReference(
            AD_HELPER_CLASS,
            "isYouTubePremiumPromotionHidden",
            emptyList(),
            "Z"
        )
        val setMeasuredDimensionRef = ImmutableMethodReference(
            classDef.type,
            "setMeasuredDimension",
            listOf("I", "I"),
            "V"
        )
        val injected = listOf(
            BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                0, 0, 0, 0, 0, 0,
                helperRef
            ),
            BuilderInstruction11x(Opcode.MOVE_RESULT, 0),
            BuilderInstruction21t(Opcode.IF_EQZ, 0, normalLabel),
            BuilderInstruction11n(Opcode.CONST_4, 1, 0),
            BuilderInstruction11n(Opcode.CONST_4, 2, 0),
            BuilderInstruction35c(
                Opcode.INVOKE_VIRTUAL,
                3,
                thisReg,
                1,
                2,
                0, 0,
                setMeasuredDimensionRef
            ),
            BuilderInstruction10x(Opcode.RETURN_VOID)
        )
        injected.forEachIndexed { offset, instruction ->
            mutable.insertInstruction(offset, instruction)
        }
        return true
    }

    // ---------------------------------------------------------------------
    // Bytecode helpers
    // ---------------------------------------------------------------------

    private fun localRegisterCount(method: Method): Int {
        val implementation = method.implementation ?: return 0
        val parameterWords = method.parameterTypes.sumOf {
            if (it == "J" || it == "D") 2 else 1
        } + if ((method.accessFlags and AccessFlags.STATIC.value) == 0) 1 else 0
        return implementation.registerCount - parameterWords
    }

    private fun instructionRegisters(instruction: Instruction): Set<Int> {
        val result = linkedSetOf<Int>()
        when {
            instruction is FiveRegisterInstruction -> {
                val all = listOf(
                    instruction.registerC,
                    instruction.registerD,
                    instruction.registerE,
                    instruction.registerF,
                    instruction.registerG
                )
                for (index in 0 until instruction.registerCount.coerceAtMost(5)) {
                    result += all[index]
                }
            }
            instruction is RegisterRangeInstruction -> {
                val start = instruction.startRegister
                for (register in start until start + instruction.registerCount) {
                    result += register
                }
            }
            instruction is TwoRegisterInstruction -> {
                result += instruction.registerA
                result += instruction.registerB
                if (instruction is ThreeRegisterInstruction) result += instruction.registerC
            }
            instruction is OneRegisterInstruction -> result += instruction.registerA
        }
        return result
    }

    /**
     * Backward dataflow liveness over the method's instructions. Returns
     * live-in register bitsets by instruction index, or null when a branch
     * target/switch cannot be resolved safely.
     */
    private fun computeLiveIn(
        instructions: List<Instruction>,
        registerCount: Int
    ): List<BitSet>? {
        val count = instructions.size
        if (count == 0 || registerCount <= 0) return null
        val addresses = IntArray(count)
        var address = 0
        for (index in 0 until count) {
            addresses[index] = address
            address += instructions[index].opcode.format.size / 2
        }
        val addressToIndex = HashMap<Int, Int>()
        for (index in 0 until count) addressToIndex[addresses[index]] = index

        val successors = Array(count) { mutableListOf<Int>() }
        for (index in 0 until count) {
            val instruction = instructions[index]
            val opcode = instruction.opcode
            val opcodeName = opcode.name
            when {
                opcodeName.startsWith("return") || opcode == Opcode.THROW -> Unit
                opcode == Opcode.GOTO ||
                    opcode == Opcode.GOTO_16 ||
                    opcode == Opcode.GOTO_32 -> {
                    val target = branchTarget(instruction, addresses[index], addressToIndex)
                        ?: return null
                    successors[index] += target
                }
                opcodeName.startsWith("if-") -> {
                    val target = branchTarget(instruction, addresses[index], addressToIndex)
                        ?: return null
                    successors[index] += target
                    if (index + 1 < count) successors[index] += index + 1
                }
                opcode == Opcode.PACKED_SWITCH || opcode == Opcode.SPARSE_SWITCH -> return null
                else -> if (index + 1 < count) successors[index] += index + 1
            }
        }

        val uses = Array(count) { BitSet(registerCount) }
        val defs = Array(count) { BitSet(registerCount) }
        for (index in 0 until count) {
            val (useSet, defSet) = instructionUseDef(instructions[index], registerCount)
            uses[index] = useSet
            defs[index] = defSet
        }

        val liveIn = Array(count) { BitSet(registerCount) }
        val liveOut = Array(count) { BitSet(registerCount) }
        var changed = true
        while (changed) {
            changed = false
            for (index in count - 1 downTo 0) {
                val out = BitSet(registerCount)
                for (successor in successors[index]) {
                    out.or(liveIn[successor])
                }
                val input = out.clone() as BitSet
                input.andNot(defs[index])
                input.or(uses[index])
                if (out != liveOut[index] || input != liveIn[index]) {
                    liveOut[index] = out
                    liveIn[index] = input
                    changed = true
                }
            }
        }
        return liveIn.toList()
    }

    private fun branchTarget(
        instruction: Instruction,
        instructionAddress: Int,
        addressToIndex: Map<Int, Int>
    ): Int? {
        val offset = (instruction as? OffsetInstruction)?.codeOffset ?: return null
        return addressToIndex[instructionAddress + offset]
    }

    private fun instructionUseDef(
        instruction: Instruction,
        registerCount: Int
    ): Pair<BitSet, BitSet> {
        val uses = BitSet(registerCount)
        val defs = BitSet(registerCount)
        for (register in instructionRegisters(instruction)) {
            if (register in 0 until registerCount) uses.set(register)
        }
        val opcode = instruction.opcode
        val name = opcode.name
        val noDef = name.startsWith("return") ||
            name.startsWith("if-") ||
            name == "throw" ||
            name.startsWith("monitor") ||
            name == "check-cast" ||
            name.startsWith("iput") ||
            name.startsWith("sput") ||
            name.startsWith("aput") ||
            name == "fill-array-data" ||
            name.startsWith("invoke") ||
            name.startsWith("filled-new-array") ||
            name == "nop" ||
            name.startsWith("goto") ||
            name == "packed-switch" ||
            name == "sparse-switch"
        val one = instruction as? OneRegisterInstruction ?: return uses to defs
        if (noDef) return uses to defs
        val destination = one.registerA
        if (destination !in 0 until registerCount) return uses to defs
        defs.set(destination)
        if (!name.endsWith("/2addr")) uses.clear(destination)
        return uses to defs
    }

    private fun parameterRegisters(method: Method): List<Int> {
        val implementation = method.implementation ?: return emptyList()
        val widths = method.parameterTypes.map {
            if (it == "J" || it == "D") 2 else 1
        }
        val isStatic = (method.accessFlags and AccessFlags.STATIC.value) != 0
        var register = implementation.registerCount -
            (widths.sum() + if (isStatic) 0 else 1)
        if (!isStatic) register++
        val result = mutableListOf<Int>()
        for (width in widths) {
            result += register
            register += width
        }
        return result
    }

    private fun thisRegister(method: Method): Int {
        if ((method.accessFlags and AccessFlags.STATIC.value) != 0) return -1
        val implementation = method.implementation ?: return -1
        val widths = method.parameterTypes.sumOf {
            if (it == "J" || it == "D") 2 else 1
        }
        return implementation.registerCount - (widths + 1)
    }

    private fun findFreeRegisterGroup(
        localCount: Int,
        size: Int,
        avoid: Int
    ): Int? {
        if (localCount < size) return null
        for (base in 0..(localCount - size)) {
            if (avoid in base until base + size) continue
            return base
        }
        return null
    }

    private fun invokeStaticSingle(
        register: Int,
        reference: MethodReference
    ): BuilderInstruction {
        return BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE,
            register,
            1,
            reference
        )
    }

    private fun invokeVirtualSingle(
        register: Int,
        reference: MethodReference
    ): BuilderInstruction {
        return if (register <= 15) {
            BuilderInstruction35c(
                Opcode.INVOKE_VIRTUAL,
                1,
                register,
                0, 0, 0, 0,
                reference
            )
        } else {
            BuilderInstruction3rc(
                Opcode.INVOKE_VIRTUAL_RANGE,
                register,
                1,
                reference
            )
        }
    }

    private fun invokeRegisters(instruction: Instruction): List<Int> {
        val five = instruction as? FiveRegisterInstruction
        if (five != null) {
            val count = five.registerCount
            val registers = listOf(
                five.registerC,
                five.registerD,
                five.registerE,
                five.registerF,
                five.registerG
            )
            return if (count in 0..5) registers.take(count) else emptyList()
        }
        val range = instruction as? RegisterRangeInstruction ?: return emptyList()
        val start = range.startRegister
        return (start until start + range.registerCount).toList()
    }

    private fun instructionWriteRegister(instruction: Instruction): Int? {
        val one = instruction as? OneRegisterInstruction
        if (one != null) return one.registerA
        val two = instruction as? TwoRegisterInstruction
        if (two != null) return two.registerA
        return null
    }

    private fun instructionString(instruction: Instruction): String? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return (reference as? StringReference)?.string
    }

    private fun instructionMethod(instruction: Instruction): MethodReference? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return reference as? MethodReference
    }

    private fun instructionField(instruction: Instruction): FieldReference? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return reference as? FieldReference
    }

    private fun methodStrings(method: Method): Set<String> {
        val result = mutableSetOf<String>()
        val implementation = method.implementation ?: return result
        for (instruction in implementation.instructions) {
            instructionString(instruction)?.let { result += it }
        }
        return result
    }

    private fun containsContiguous(haystack: List<Opcode>, needle: List<Opcode>): Boolean {
        if (needle.isEmpty() || haystack.size < needle.size) return false
        outer@ for (start in 0..(haystack.size - needle.size)) {
            for (offset in needle.indices) {
                if (haystack[start + offset] != needle[offset]) continue@outer
            }
            return true
        }
        return false
    }

    companion object {
        private val installedFilterContexts =
            java.util.IdentityHashMap<BytecodeContext, Boolean>()
        val DEFAULT_OPTIONS = setOf(
            AD_OPTION_VIDEO,
            AD_OPTION_CREATOR_STORE_SHELF,
            AD_OPTION_END_SCREEN_STORE_BANNER,
            AD_OPTION_OVERLAY,
            AD_OPTION_FEED,
            AD_OPTION_MERCHANDISE,
            AD_OPTION_PROMOTION,
            AD_OPTION_PLAYER_POPUP,
            AD_OPTION_SELF_SPONSOR,
            AD_OPTION_SHOPPING_LINKS,
            AD_OPTION_VIEW_PRODUCTS,
            AD_OPTION_YOUTUBE_PREMIUM,
            AD_OPTION_SHORTS
        )
        const val SETTING_VIDEO = "hide_ads_video"
        const val SETTING_FEED = "hide_ads_feed"
        const val SETTING_SHORTS = "hide_ads_shorts"
        const val SETTING_OVERLAY = "hide_ads_overlay"
        const val SETTING_PROMOTION = "hide_ads_promotion"
        const val SETTING_CREATOR_STORE_SHELF = "hide_ads_creator_store_shelf"
        const val SETTING_END_SCREEN_STORE_BANNER = "hide_ads_end_screen_store_banner"
        const val SETTING_MERCHANDISE = "hide_ads_merchandise_banners"
        const val SETTING_PLAYER_POPUP_ADS = "hide_ads_player_popup_ads"
        const val SETTING_SELF_SPONSOR = "hide_ads_self_sponsor_cards"
        const val SETTING_SHOPPING_LINKS = "hide_ads_shopping_links"
        const val SETTING_VIEW_PRODUCTS = "hide_ads_view_products_banner"
        const val SETTING_YOUTUBE_PREMIUM = "hide_ads_youtube_premium_promotions"
        private const val AD_HELPER_CLASS = "Ldev/appforge/settings/AppForgeAds;"
    }
}

/** Option ids shared with [PatchMetadata] and the Manager UI. */
const val AD_OPTION_VIDEO = "video"
const val AD_OPTION_FEED = "feed"
const val AD_OPTION_SHORTS = "shorts"
const val AD_OPTION_OVERLAY = "overlay"
const val AD_OPTION_PROMOTION = "promotion"
const val AD_OPTION_CREATOR_STORE_SHELF = "creator_store_shelf"
const val AD_OPTION_END_SCREEN_STORE_BANNER = "end_screen_store_banner"
const val AD_OPTION_MERCHANDISE = "merchandise"
const val AD_OPTION_PLAYER_POPUP = "player_popup"
const val AD_OPTION_SELF_SPONSOR = "self_sponsor"
const val AD_OPTION_SHOPPING_LINKS = "shopping_links"
const val AD_OPTION_VIEW_PRODUCTS = "view_products"
const val AD_OPTION_YOUTUBE_PREMIUM = "youtube_premium"
