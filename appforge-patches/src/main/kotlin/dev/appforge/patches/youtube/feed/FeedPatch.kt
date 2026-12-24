package dev.appforge.patches.youtube.feed

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.ad.HideAdsPatch
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Feed
 *
 * Ports the ReVanced Feed settings page to AppForge Settings:
 * - feed/channel/search component hiding through the shared Elements/Litho
 *   filter (shelves, cards, community posts, movies, surveys, filter bars,
 *   channel page buttons, keyword filtering and feed overflow menu filter)
 * - upload time / view count subtitle cleanup
 * - view hooks for album cards, latest videos buttons, filter bars, floating
 *   microphone button, header doodles and the search "You may like" section
 * - channel tab name filtering
 *
 * Targets are located by resolved resource IDs and bytecode shape rather than
 * hardcoded obfuscated class names. The approach is inspired by ReVanced's Feed
 * and layout component patches; implementation is independent AppForge code.
 */
@PatchMetadata(
    name = "Feed",
    description = "Feed menu options: feed cards/shelves, channel page, filter bar, keyword filtering, feed flyout menu filter, upload time/view count and doodles.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class, FeedResourcesPatch::class]
)
class FeedPatch : BytecodePatch() {

    private data class Insertion(val index: Int, val instructions: List<BuilderInstruction>)

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val failures = mutableListOf<String>()
        var hooked = 0

        try {
            HideAdsPatch().ensureElementFilter(context)
            hooked++
        } catch (error: Throwable) {
            failures += "element filter: ${error.message ?: error.javaClass.simpleName}"
        }

        val steps: List<Pair<String, () -> Boolean>> = listOf(
            "album cards" to { hookAlbumCards(context) },
            "latest videos button" to { hookLatestVideosButton(context) },
            "floating microphone" to { hookFloatingMicrophone(context) },
            "feed filter bar" to { hookFeedFilterBar(context) },
            "search filter bar" to { hookSearchFilterBar(context) },
            "related filter bar" to { hookRelatedFilterBar(context) },
            "show more button" to { hookShowMoreButton(context) },
            "subtitle" to { hookSubtitle(context) },
            "doodles" to { hookDoodles(context) },
            "channel tabs" to { hookChannelTabs(context) },
            "feed flyout menu" to { hookFeedFlyoutMenu(context) },
            "you may like" to { hookYouMayLikeSection(context) },
            "menu empty sheet" to { hookMenuEmptySheet(context) }
        )
        for ((name, step) in steps) {
            try {
                if (step()) {
                    hooked++
                } else {
                    failures += "$name: target not found"
                }
            } catch (error: Throwable) {
                failures += "$name: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (hooked == 0) {
            throw PatchException(
                "Could not patch any Feed target in this YouTube version" +
                    if (failures.isEmpty()) "" else ": " + failures.joinToString("; ")
            )
        }

        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    // ------------------------------------------------------------------
    // Resource based view hooks
    // ------------------------------------------------------------------

    private fun hookAlbumCards(context: BytecodeContext): Boolean {
        val layout = FeedResourceIds.albumCardLayout ?: return false
        return hookInflatedViews(context, layout, "hideAlbumCard")
    }

    private fun hookLatestVideosButton(context: BytecodeContext): Boolean {
        val contentPill = FeedResourceIds.contentPillLayout
        val bar = FeedResourceIds.barLayout
        var patched = false
        if (contentPill != null && hookInflatedViews(context, contentPill, "hideLatestVideosButton")) {
            patched = true
        }
        if (bar != null && hookInflatedViews(context, bar, "hideLatestVideosButton")) {
            patched = true
        }
        return patched
    }

    private fun hookInflatedViews(
        context: BytecodeContext,
        layoutId: Int,
        helperName: String
    ): Boolean {
        var patched = false
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val literalIndex = instructions.indexOfFirst {
                    instructionLiteral(it) == layoutId.toLong()
                }
                if (literalIndex < 0) continue
                val inflateIndex = findNextMethodCall(
                    instructions,
                    literalIndex,
                    "LayoutInflater",
                    "inflate",
                    10
                ) ?: continue
                val moveIndex = findNextMoveResultObject(instructions, inflateIndex + 1) ?: continue
                val register = (instructions[moveIndex] as OneRegisterInstruction).registerA
                applyInsertions(
                    context,
                    classDef,
                    method,
                    listOf(
                        Insertion(
                            moveIndex + 1,
                            listOf(
                                invokeStaticSingle(
                                    register,
                                    helperRef(helperName, listOf("Landroid/view/View;"), "V")
                                )
                            )
                        )
                    )
                )
                patched = true
            }
        }
        return patched
    }

    private fun hookShowMoreButton(context: BytecodeContext): Boolean {
        val ids = listOfNotNull(
            FeedResourceIds.expandButtonDownLayout,
            FeedResourceIds.expandButtonDownWideLayout
        )
        if (ids.isEmpty()) return false
        var patched = false
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val literals = instructions.mapNotNull { instructionLiteral(it) }.toSet()
                if (ids.none { it.toLong() in literals }) continue
                val insertions = mutableListOf<Insertion>()
                for (index in instructions.indices) {
                    val reference = instructionMethod(instructions[index]) ?: continue
                    if (reference.definingClass != "Landroid/view/LayoutInflater;" ||
                        reference.name != "inflate"
                    ) {
                        continue
                    }
                    val moveIndex = findNextMoveResultObject(instructions, index + 1) ?: continue
                    val register = (instructions[moveIndex] as OneRegisterInstruction).registerA
                    insertions += Insertion(
                        moveIndex + 1,
                        listOf(
                            invokeStaticSingle(
                                register,
                                helperRef("hideShowMoreButtonView", listOf("Landroid/view/View;"), "V")
                            )
                        )
                    )
                }
                if (insertions.isNotEmpty()) {
                    applyInsertions(context, classDef, method, insertions)
                    patched = true
                }
            }
        }
        return patched
    }

    private fun hookFloatingMicrophone(context: BytecodeContext): Boolean {
        val stubId = FeedResourceIds.floatingMicStub ?: return false
        var patched = false
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val literalIndex = instructions.indexOfFirst {
                    instructionLiteral(it) == stubId.toLong()
                }
                if (literalIndex < 0) continue
                val returnIndex = (literalIndex until instructions.size).firstOrNull {
                    instructions[it].opcode == Opcode.RETURN_VOID
                } ?: continue
                var fabRegister = -1
                for (index in maxOf(0, literalIndex - 24) until returnIndex) {
                    val instruction = instructions[index]
                    if (instruction.opcode != Opcode.CHECK_CAST) continue
                    val type = (instruction as? ReferenceInstruction)?.reference
                        ?.toString() ?: continue
                    if (type.contains("FloatingActionButton;")) {
                        fabRegister = (instruction as OneRegisterInstruction).registerA
                    }
                }
                if (fabRegister < 0) continue
                applyInsertions(
                    context,
                    classDef,
                    method,
                    listOf(
                        Insertion(
                            returnIndex,
                            listOf(
                                invokeStaticSingle(
                                    fabRegister,
                                    helperRef(
                                        "hideFloatingMicrophoneButton",
                                        listOf("Landroid/view/View;"),
                                        "V"
                                    )
                                )
                            )
                        )
                    )
                )
                patched = true
            }
        }
        return patched
    }

    private fun hookFeedFilterBar(context: BytecodeContext): Boolean {
        val dimen = FeedResourceIds.filterBarHeight ?: return false
        return hookDimensionPixelSize(context, listOf(dimen), "hideFeedFilterBarHeight")
    }

    private fun hookSearchFilterBar(context: BytecodeContext): Boolean {
        val container = FeedResourceIds.barContainerHeight ?: return false
        val separator = FeedResourceIds.barSeparatorHeight ?: return false
        return hookDimensionPixelSize(context, listOf(container, separator), "hideSearchFilterBarHeight")
    }

    private fun hookDimensionPixelSize(
        context: BytecodeContext,
        requiredLiterals: List<Int>,
        helperName: String
    ): Boolean {
        var patched = false
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val literals = instructions.mapNotNull { instructionLiteral(it) }.toSet()
                if (requiredLiterals.any { it.toLong() !in literals }) continue
                val insertions = mutableListOf<Insertion>()
                for (index in instructions.indices) {
                    val reference = instructionMethod(instructions[index]) ?: continue
                    if (reference.definingClass != "Landroid/content/res/Resources;" ||
                        reference.name != "getDimensionPixelSize"
                    ) {
                        continue
                    }
                    val moveIndex = findNextMoveResult(instructions, index + 1) ?: continue
                    val register = (instructions[moveIndex] as OneRegisterInstruction).registerA
                    insertions += Insertion(
                        moveIndex + 1,
                        listOf(
                            invokeStaticSingle(
                                register,
                                helperRef(helperName, listOf("I"), "I")
                            ),
                            BuilderInstruction11x(Opcode.MOVE_RESULT, register)
                        )
                    )
                }
                if (insertions.isNotEmpty()) {
                    applyInsertions(context, classDef, method, insertions)
                    patched = true
                }
            }
        }
        return patched
    }

    private fun hookRelatedFilterBar(context: BytecodeContext): Boolean {
        val layouts = listOfNotNull(
            FeedResourceIds.relatedChipCloudLayout,
            FeedResourceIds.relatedChipCloudReducedLayout
        )
        if (layouts.isEmpty()) return false
        var patched = false
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val literals = instructions.mapNotNull { instructionLiteral(it) }.toSet()
                if (layouts.none { it.toLong() in literals }) continue
                val insertions = mutableListOf<Insertion>()
                for (index in instructions.indices) {
                    val reference = instructionMethod(instructions[index]) ?: continue
                    if (reference.definingClass != "Landroid/view/LayoutInflater;" ||
                        reference.name != "inflate"
                    ) {
                        continue
                    }
                    val moveIndex = findNextMoveResultObject(instructions, index + 1) ?: continue
                    val register = (instructions[moveIndex] as OneRegisterInstruction).registerA
                    insertions += Insertion(
                        moveIndex + 1,
                        listOf(
                            invokeStaticSingle(
                                register,
                                helperRef("hideRelatedFilterBarView", listOf("Landroid/view/View;"), "V")
                            )
                        )
                    )
                }
                if (insertions.isNotEmpty()) {
                    applyInsertions(context, classDef, method, insertions)
                    patched = true
                }
            }
        }
        return patched
    }

    // ------------------------------------------------------------------
    // Feed metadata subtitle: upload time / view count
    // ------------------------------------------------------------------

    private fun hookSubtitle(context: BytecodeContext): Boolean {
        var patched = false
        val marker = "TextComponentSpec: extension with unsupported format."
        for (classDef in context.classes) {
            var hasMarker = false
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                if (implementation.instructions.any { instructionString(it) == marker }) {
                    hasMarker = true
                    break
                }
            }
            if (!hasMarker) continue
            for (method in classDef.methods) {
                if (method.returnType != "Ljava/lang/CharSequence;") continue
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val insertions = mutableListOf<Insertion>()
                for (index in instructions.indices) {
                    if (instructions[index].opcode != Opcode.RETURN_OBJECT) continue
                    val register = (instructions[index] as OneRegisterInstruction).registerA
                    insertions += Insertion(
                        index,
                        listOf(
                            invokeStaticSingle(
                                register,
                                helperRef(
                                    "transformFeedSubtitle",
                                    listOf("Ljava/lang/CharSequence;"),
                                    "Ljava/lang/CharSequence;"
                                )
                            ),
                            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, register)
                        )
                    )
                }
                if (insertions.isNotEmpty()) {
                    applyInsertions(context, classDef, method, insertions)
                    patched = true
                }
            }
        }
        return patched
    }

    // ------------------------------------------------------------------
    // Header doodles
    // ------------------------------------------------------------------

    private fun hookDoodles(context: BytecodeContext): Boolean {
        val ringo = FeedResourceIds.actionBarRingoLayout
        val ringoStub = FeedResourceIds.actionBarRingoStubLayout
        val logoId = FeedResourceIds.youtubeLogoId ?: return false
        val layouts = listOfNotNull(ringo, ringoStub)
        if (layouts.isEmpty()) return false
        var patched = false
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val literals = instructions.mapNotNull { instructionLiteral(it) }.toSet()
                if (logoId.toLong() !in literals) continue
                if (layouts.none { it.toLong() in literals }) continue
                for (index in instructions.indices) {
                    val instruction = instructions[index]
                    if (instruction.opcode != Opcode.INVOKE_VIRTUAL &&
                        instruction.opcode != Opcode.INVOKE_VIRTUAL_RANGE
                    ) {
                        continue
                    }
                    val reference = instructionMethod(instruction) ?: continue
                    if (reference.definingClass != "Landroid/widget/ImageView;" ||
                        reference.name != "setImageDrawable" ||
                        reference.parameterTypes.map { it.toString() } !=
                        listOf("Landroid/graphics/drawable/Drawable;")
                    ) {
                        continue
                    }
                    val registers = invokeRegisters(instruction)
                    if (registers.size < 2) continue
                    val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                    mutable.replaceInstruction(
                        index,
                        invokeStaticRegisters(
                            registers.take(2),
                            helperRef(
                                "applyHeaderDrawable",
                                listOf(
                                    "Landroid/widget/ImageView;",
                                    "Landroid/graphics/drawable/Drawable;"
                                ),
                                "V"
                            )
                        )
                    )
                    patched = true
                    return true
                }
            }
        }
        return patched
    }

    // ------------------------------------------------------------------
    // Channel tab filtering
    // ------------------------------------------------------------------

    private fun hookChannelTabs(context: BytecodeContext): Boolean {
        val tabMarker = "TabRenderer.content contains SectionListRenderer"

        class ModelChain(
            val modelField: FieldReference,
            val nestedType: String,
            val titleField: FieldReference
        )

        for (classDef in context.classes) {
            val hasMarker = classDef.methods.any { method ->
                method.implementation?.instructions?.any {
                    instructionString(it)?.contains(tabMarker) == true
                } == true
            }
            if (!hasMarker) continue

            for (method in classDef.methods) {
                if (method.returnType != "V") continue
                val params = method.parameterTypes.map { it.toString() }
                if (params.size != 2) continue
                if (params.none { it == "I" }) continue
                val modelIndex = params.indexOfFirst { it.startsWith("L") }
                if (modelIndex < 0) continue
                val modelType = params[modelIndex]
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                if (instructions.none {
                        val ref = instructionMethod(it)
                        ref != null && ref.returnType == "Landroid/view/View;"
                    }
                ) {
                    continue
                }
                if (localRegisterCount(method) < 1) continue

                val stringFieldCounts = LinkedHashMap<String, LinkedHashMap<String, Pair<FieldReference, Int>>>()
                for (instruction in instructions) {
                    if (instruction.opcode != Opcode.IGET_OBJECT) continue
                    val field = instructionField(instruction) ?: continue
                    if (field.type != "Ljava/lang/String;") continue
                    val owner = stringFieldCounts.getOrPut(field.definingClass) {
                        LinkedHashMap()
                    }
                    val key = field.name + ":" + field.type
                    val current = owner[key]
                    owner[key] = if (current == null) {
                        Pair(field, 1)
                    } else {
                        Pair(current.first, current.second + 1)
                    }
                }
                val stringFieldsByOwner = LinkedHashMap<String, FieldReference>()
                for ((owner, fields) in stringFieldCounts) {
                    val best = fields.values.maxByOrNull { it.second } ?: continue
                    stringFieldsByOwner[owner] = best.first
                }
                if (stringFieldsByOwner.isEmpty()) continue

                var chain: ModelChain? = null
                for (index in instructions.indices) {
                    val instruction = instructions[index]
                    if (instruction.opcode != Opcode.IGET_OBJECT) continue
                    val modelField = instructionField(instruction) ?: continue
                    if (modelField.definingClass != modelType) continue
                    if (modelField.type == "Ljava/lang/String;" ||
                        modelField.type.startsWith("[") ||
                        modelField.type == "I" ||
                        modelField.type == "J" ||
                        modelField.type == "Z"
                    ) {
                        continue
                    }
                    for (next in index + 1 until minOf(instructions.size, index + 8)) {
                        val candidate = instructions[next]
                        if (candidate.opcode != Opcode.CHECK_CAST) continue
                        val typeRef = (candidate as? ReferenceInstruction)?.reference as? TypeReference
                            ?: continue
                        val titleField = stringFieldsByOwner[typeRef.type] ?: continue
                        chain = ModelChain(modelField, typeRef.type, titleField)
                        break
                    }
                    if (chain != null) break
                }
                if (chain == null) continue

                val modelReg = parameterRegisters(method).getOrNull(modelIndex) ?: continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val mutableImpl = mutable.implementation ?: continue
                val continueLabel = mutableImpl.newLabelForIndex(0)
                val temp = 0
                val hook = listOf(
                    BuilderInstruction22c(Opcode.IGET_OBJECT, temp, modelReg, chain.modelField),
                    BuilderInstruction21c(
                        Opcode.CHECK_CAST,
                        temp,
                        ImmutableTypeReference(chain.nestedType)
                    ),
                    BuilderInstruction22c(Opcode.IGET_OBJECT, temp, temp, chain.titleField),
                    invokeStaticSingle(
                        temp,
                        helperRef(
                            "shouldHideChannelTab",
                            listOf("Ljava/lang/String;"),
                            "Z"
                        )
                    ),
                    BuilderInstruction11x(Opcode.MOVE_RESULT, temp),
                    BuilderInstruction21t(Opcode.IF_EQZ, temp, continueLabel),
                    BuilderInstruction10x(Opcode.RETURN_VOID)
                )
                hook.forEachIndexed { offset, instruction ->
                    mutable.insertInstruction(offset, instruction)
                }
                return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------
    // Feed overflow menu filter
    // ------------------------------------------------------------------

    private fun hookFeedFlyoutMenu(context: BytecodeContext): Boolean {
        val marker = "Text missing for BottomSheetMenuItem"
        var patched = false
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val hasMarker = instructions.any {
                    instructionString(it)?.contains(marker) == true
                }
                if (!hasMarker) continue
                val insertions = mutableListOf<Insertion>()
                for (index in instructions.indices) {
                    val instruction = instructions[index]
                    if (instruction.opcode != Opcode.INVOKE_STATIC &&
                        instruction.opcode != Opcode.INVOKE_STATIC_RANGE
                    ) {
                        continue
                    }
                    val reference = instructionMethod(instruction) ?: continue
                    if (reference.returnType != "Ljava/lang/CharSequence;" ||
                        reference.parameterTypes.size != 1
                    ) {
                        continue
                    }
                    val moveIndex = findNextMoveResultObject(instructions, index + 1) ?: continue
                    if (moveIndex > index + 3) continue
                    val register = (instructions[moveIndex] as OneRegisterInstruction).registerA
                    insertions += Insertion(
                        moveIndex + 1,
                        listOf(
                            invokeStaticSingle(
                                register,
                                helperRef(
                                    "filterFeedFlyoutMenuItem",
                                    listOf("Ljava/lang/CharSequence;"),
                                    "Ljava/lang/CharSequence;"
                                )
                            ),
                            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, register)
                        )
                    )
                }
                if (insertions.isNotEmpty()) {
                    applyInsertions(context, classDef, method, insertions)
                    patched = true
                }
            }
        }
        return patched
    }

    // ------------------------------------------------------------------
    // "You may like" search suggestions section
    // ------------------------------------------------------------------

    private fun hookYouMayLikeSection(context: BytecodeContext): Boolean {
        val marker = "search_with_your_voice"
        for (classDef in context.classes) {
            var hasMarker = false
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                if (implementation.instructions.any { instructionString(it) == marker }) {
                    hasMarker = true
                    break
                }
            }
            if (!hasMarker) continue
            for (method in classDef.methods) {
                if (method.returnType != "V") continue
                val params = method.parameterTypes.map { it.toString() }
                if (params.size != 1 || !params[0].startsWith("L")) continue
                val paramType = params[0]
                val paramClass = context.findClassByType(paramType) ?: continue
                var collectionFields = 0
                var stringFields = 0
                for (field in paramClass.fields) {
                    if (field.type == "Ljava/util/Collection;" ||
                        field.type == "Ljava/util/List;"
                    ) {
                        collectionFields++
                    }
                    if (field.type == "Ljava/lang/String;") stringFields++
                }
                if (collectionFields < 1 || stringFields < 2) continue
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val referencesModelCollection = instructions.any { instruction ->
                    if (instruction.opcode != Opcode.IGET_OBJECT &&
                        instruction.opcode != Opcode.IPUT_OBJECT
                    ) {
                        return@any false
                    }
                    val field = instructionField(instruction) ?: return@any false
                    field.definingClass == paramType &&
                        (field.type == "Ljava/util/Collection;" ||
                            field.type == "Ljava/util/List;" ||
                            field.type == "Ljava/lang/String;")
                }
                if (!referencesModelCollection) continue
                val paramReg = parameterRegisters(method).getOrNull(0) ?: continue
                applyInsertions(
                    context,
                    classDef,
                    method,
                    listOf(
                        Insertion(
                            0,
                            listOf(
                                invokeStaticSingle(
                                    paramReg,
                                    helperRef(
                                        "filterYouMayLikeSuggestions",
                                        listOf("Ljava/lang/Object;"),
                                        "V"
                                    )
                                )
                            )
                        )
                    )
                )
                return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------
    // Empty bottom-sheet menu handling
    // ------------------------------------------------------------------

    private fun hookMenuEmptySheet(context: BytecodeContext): Boolean {
        val marker = "MenuBottomSheetDialogFragment"
        for (dialogClass in context.classes) {
            val hasMarker = dialogClass.methods.any { method ->
                method.implementation?.instructions?.any {
                    instructionString(it)?.contains(marker) == true
                } == true
            }
            if (!hasMarker) continue
            val superType = dialogClass.superclass ?: continue
            val baseClass = context.findClassByType(superType) ?: continue
            // The base bottom-sheet fragment creates the dialog content view here;
            // Larjh/MenuBottomSheetDialogFragment overrides be() to supply the menu
            // ListView (or Optional.empty when no item was supported).
            val target = baseClass.methods.firstOrNull { method ->
                method.returnType == "Landroid/view/View;" &&
                    method.parameterTypes.map { it.toString() } == listOf(
                        "Landroid/view/LayoutInflater;",
                        "Landroid/view/ViewGroup;",
                        "Landroid/os/Bundle;"
                    )
            } ?: continue
            val implementation = target.implementation ?: continue
            if ((target.accessFlags and AccessFlags.STATIC.value) != 0) continue
            val instructions = implementation.instructions.toList()
            val paramRegs = parameterRegisters(target)
            val thisReg = implementation.registerCount - (1 + paramRegs.size)
            if (thisReg < 0) continue
            val insertions = mutableListOf<Insertion>()
            for (index in instructions.indices) {
                if (instructions[index].opcode != Opcode.RETURN_OBJECT) continue
                val viewReg = (instructions[index] as OneRegisterInstruction).registerA
                insertions += Insertion(
                    index,
                    listOf(
                        invokeStaticRegisters(
                            listOf(thisReg, viewReg),
                            helperRef(
                                "handleMenuSheetRoot",
                                listOf("Ljava/lang/Object;", "Landroid/view/View;"),
                                "V"
                            )
                        )
                    )
                )
            }
            if (insertions.isEmpty()) continue
            applyInsertions(context, baseClass, target, insertions)
            return true
        }
        return false
    }

    // ------------------------------------------------------------------
    // Bytecode helpers
    // ------------------------------------------------------------------

    private fun applyInsertions(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        insertions: List<Insertion>
    ) {
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        val grouped = insertions
            .groupBy { it.index }
            .toSortedMap(compareByDescending { it })
        for ((index, list) in grouped) {
            var offset = 0
            for (insertion in list) {
                for (instruction in insertion.instructions) {
                    mutable.insertInstruction(index + offset, instruction)
                    offset++
                }
            }
        }
    }

    private fun helperRef(
        name: String,
        parameters: List<String>,
        returnType: String
    ): ImmutableMethodReference = ImmutableMethodReference(
        HELPER_CLASS,
        name,
        parameters,
        returnType
    )

    private fun invokeStaticSingle(register: Int, reference: MethodReference): BuilderInstruction =
        BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE,
            register,
            1,
            reference
        )

    private fun invokeStaticRegisters(
        registers: List<Int>,
        reference: MethodReference
    ): BuilderInstruction {
        if (registers.size <= 5 && registers.all { it in 0..15 }) {
            val padded = registers + List(5 - registers.size) { 0 }
            return BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                registers.size,
                padded[0],
                padded[1],
                padded[2],
                padded[3],
                padded[4],
                reference
            )
        }
        val sorted = registers.sorted()
        val start = sorted.first()
        for (index in sorted.indices) {
            if (sorted[index] != start + index) {
                throw PatchException("Non-contiguous registers for helper invoke")
            }
        }
        return BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE,
            start,
            registers.size,
            reference
        )
    }

    private fun instructionLiteral(instruction: Instruction): Long? {
        return when (instruction) {
            is WideLiteralInstruction -> instruction.wideLiteral
            is NarrowLiteralInstruction -> instruction.narrowLiteral.toLong()
            else -> null
        }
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

    private fun findNextMethodCall(
        instructions: List<Instruction>,
        start: Int,
        definingClassPart: String,
        name: String,
        maxSteps: Int
    ): Int? {
        for (index in start until minOf(instructions.size, start + maxSteps)) {
            val reference = instructionMethod(instructions[index]) ?: continue
            if (reference.definingClass.contains(definingClassPart) && reference.name == name) {
                return index
            }
        }
        return null
    }

    private fun findNextMoveResultObject(instructions: List<Instruction>, start: Int): Int? {
        for (index in start until minOf(instructions.size, start + 8)) {
            if (instructions[index].opcode == Opcode.MOVE_RESULT_OBJECT) return index
        }
        return null
    }

    private fun findNextMoveResult(instructions: List<Instruction>, start: Int): Int? {
        for (index in start until minOf(instructions.size, start + 8)) {
            if (instructions[index].opcode == Opcode.MOVE_RESULT) return index
        }
        return null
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

    private fun localRegisterCount(method: Method): Int {
        val implementation = method.implementation ?: return 0
        var parameterWords = if ((method.accessFlags and AccessFlags.STATIC.value) != 0) 0 else 1
        for (parameter in method.parameterTypes) {
            parameterWords += if (parameter == "J" || parameter == "D") 2 else 1
        }
        return implementation.registerCount - parameterWords
    }

    private fun parameterRegisters(method: Method): List<Int> {
        val implementation = method.implementation ?: return emptyList()
        val widths = method.parameterTypes.map {
            if (it == "J" || it == "D") 2 else 1
        }
        val isStatic = (method.accessFlags and AccessFlags.STATIC.value) != 0
        var register = implementation.registerCount - (widths.sum() + if (isStatic) 0 else 1)
        if (!isStatic) register++
        val result = mutableListOf<Int>()
        for (width in widths) {
            result += register
            register += width
        }
        return result
    }

    companion object {
        private const val HELPER_CLASS = "Ldev/appforge/settings/AppForgeFeed;"

        val ALL_SETTING_KEYS = listOf(
            "feed_hide_album_cards",
            "feed_hide_artist_cards",
            "feed_hide_chips_shelf",
            "feed_hide_community_posts",
            "feed_hide_floating_microphone_button",
            "feed_hide_horizontal_shelves",
            "feed_hide_image_shelf",
            "feed_hide_latest_posts",
            "feed_hide_latest_videos_button",
            "feed_hide_mix_playlists",
            "feed_hide_movies_section",
            "feed_hide_notify_me_button",
            "feed_hide_show_more_button",
            "feed_hide_surveys",
            "feed_hide_ticket_shelf",
            "feed_hide_upload_time",
            "feed_hide_video_recommendation_labels",
            "feed_hide_view_count",
            "feed_hide_visual_spacer",
            "feed_hide_you_may_like_section",
            "feed_hide_youtube_doodles",
            "feed_enable_feed_flyout_menu_filter",
            "feed_flyout_menu_filter",
            "feed_enable_channel_tab_filter",
            "feed_channel_tab_filter",
            "feed_hide_channel_community_button",
            "feed_hide_channel_for_you_shelf",
            "feed_hide_channel_join_button",
            "feed_hide_channel_links_preview",
            "feed_hide_channel_members_shelf",
            "feed_hide_channel_store_button",
            "feed_hide_channel_subscribe_button",
            "feed_filter_bar_hide_in_feeds",
            "feed_filter_bar_hide_in_related_videos",
            "feed_filter_bar_hide_in_search_results",
            "feed_filter_bar_hide_in_watch_history",
            "feed_keyword_hide_home",
            "feed_keyword_hide_subscriptions",
            "feed_keyword_hide_search",
            "feed_keyword_list",
            "feed_keyword_match_whole_words"
        )
    }
}
