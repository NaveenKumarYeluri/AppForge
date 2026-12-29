package dev.appforge.patches.youtube.theme

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableFieldReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * Adds the AppForge theme engine to YouTube.
 *
 * - `ThemeResourcesPatch` injects color configurations for every theme into
 *   `resources.arsc`.
 * - Every Activity's `onCreate` applies the selected theme's resource config
 *   before the Activity builds its UI.
 * - The theme picker and palette previews live in AppForge Settings.
 */
@PatchMetadata(
    name = "AppForge Themes",
    description = "Adds selectable white, black and grey themes plus Material You themes with Indian accent palettes, configurable in AppForge Settings.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class, ThemeResourcesPatch::class],
    enabled = true
)
class ThemePatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val activityClasses = context.classes.toList().filter {
            !it.type.startsWith("Ldev/appforge/") && extendsActivity(context, it.type)
        }

        val applyTheme = ImmutableMethodReference(
            THEME_HELPER_CLASS,
            "applyToActivity",
            listOf("Landroid/app/Activity;"),
            "V"
        )
        // Hook only the shared base Activity implementation instead of every
        // concrete Activity. Touching every Activity rewrites several huge
        // YouTube DEX files and exhausts the Manager heap on phones.
        val onCreateOwner = findSharedActivityMethod(
            context,
            activityClasses,
            "onCreate",
            "V",
            listOf("Landroid/os/Bundle;")
        ) ?: throw PatchException("Could not locate base Activity.onCreate(Bundle) for theming")
        run {
            val mutable = SettingsRuntime.mutableMethod(
                context,
                onCreateOwner.first,
                onCreateOwner.second
            )
            val impl = mutable.implementation ?: throw PatchException("onCreate has no body")
            val thisRegister = impl.registerCount - 2
            if (thisRegister < 0) {
                throw PatchException("Activity.onCreate has no receiver register for theming")
            }
            mutable.insertInstruction(
                0,
                SettingsRuntime.singleRegisterInvoke(thisRegister, applyTheme)
            )
        }

        val attachOwner = findSharedActivityMethod(
            context,
            activityClasses,
            "attachBaseContext",
            "V",
            listOf("Landroid/content/Context;")
        ) ?: throw PatchException("Could not locate base Activity.attachBaseContext for theming")
        run {
            val mutable = SettingsRuntime.mutableMethod(
                context,
                attachOwner.first,
                attachOwner.second
            )
            val impl = mutable.implementation ?: throw PatchException("attachBaseContext has no body")
            val instructions = impl.instructions.toList()
            val superIndex = instructions.indexOfFirst { instruction ->
                if (instruction.opcode != com.android.tools.smali.dexlib2.Opcode.INVOKE_SUPER &&
                    instruction.opcode != com.android.tools.smali.dexlib2.Opcode.INVOKE_SUPER_RANGE
                ) {
                    return@indexOfFirst false
                }
                val reference =
                    (instruction as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                        ?.reference as? com.android.tools.smali.dexlib2.iface.reference.MethodReference
                reference != null &&
                    reference.name == "attachBaseContext" &&
                    reference.parameterTypes == listOf("Landroid/content/Context;")
            }
            if (superIndex < 0) {
                throw PatchException("Base attachBaseContext has no super call for theming")
            }
            val thisRegister = impl.registerCount - 2
            if (thisRegister < 0) {
                throw PatchException("attachBaseContext has no receiver register for theming")
            }
            mutable.insertInstruction(
                superIndex + 1,
                SettingsRuntime.singleRegisterInvoke(thisRegister, applyTheme)
            )
        }

        SettingsRuntime.markApplied(context, SETTING_KEY)
        injectThemeResRemapHook(context)
        injectNightModeHook(context)
        injectHardcodedColorHook(context)
        injectInterfaceThemeHook(context)
        injectPivotBarHook(context)
        injectTextDrawableBackgroundHook(context)
        injectDialogWindowHook(context)
    }

    /**
     * Hooks constructors of app Dialog subclasses so AppForgeTheme can attach
     * runtime theme listeners to dialog/bottom-sheet windows as well as the
     * main Activity decor (watch More, player settings, sort/menu sheets).
     */
    private fun injectDialogWindowHook(context: BytecodeContext) {
        val attachDialog = ImmutableMethodReference(
            THEME_HELPER_CLASS,
            "attachDialog",
            listOf("Landroid/app/Dialog;"),
            "V"
        )
        var hooked = 0
        for (classDef in context.classes.toList()) {
            if (classDef.type.startsWith("Ldev/appforge/")) continue
            if (!extendsDialog(context, classDef.type)) continue
            for (method in classDef.methods.toList()) {
                if (method.name != "<init>" ||
                    method.returnType != "V" ||
                    method.implementation == null
                ) continue
                val immutable = method.implementation!!.instructions.toList()
                var superCallIndex = -1
                for (i in immutable.indices) {
                    val instruction = immutable[i]
                    if (instruction.opcode != Opcode.INVOKE_DIRECT &&
                        instruction.opcode != Opcode.INVOKE_DIRECT_RANGE
                    ) continue
                    val ref = (instruction as? ReferenceInstruction)?.reference
                        as? MethodReference ?: continue
                    if (ref.name == "<init>" &&
                        ref.definingClass == classDef.superclass
                    ) {
                        superCallIndex = i
                        break
                    }
                }
                if (superCallIndex < 0) continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val impl = mutable.implementation ?: continue
                var parameterWords = if ((method.accessFlags and 0x8) != 0) 0 else 1
                for (parameter in method.parameterTypes) {
                    parameterWords += if (parameter == "J" || parameter == "D") 2 else 1
                }
                val thisReg = impl.registerCount - parameterWords
                if (thisReg < 0) continue
                mutable.insertInstruction(
                    superCallIndex + 1,
                    SettingsRuntime.singleRegisterInvoke(thisReg, attachDialog)
                )
                hooked++
            }
        }
    }

    private fun extendsDialog(context: BytecodeContext, type: String): Boolean {
        var current: String? = type
        var depth = 0
        while (current != null && depth < 16) {
            if (current == "Landroid/app/Dialog;" ||
                current == "Landroidx/appcompat/app/AppCompatDialog;"
            ) {
                return true
            }
            val classDef = context.findClassByType(current) ?: return false
            current = classDef.superclass
            depth++
        }
        return false
    }

    /**
     * Litho renders text through a TextDrawable (a Drawable holding a Layout and
     * CharSequence). Hook its draw(Canvas) entry so AppForgeTheme can paint an
     * accent pill background and white text for community post "Subscribe"
     * actions without replacing the drawable (preserving touch/click spans).
     */
    private fun injectTextDrawableBackgroundHook(context: BytecodeContext) {
        val beforeDraw = ImmutableMethodReference(
            THEME_HELPER_CLASS,
            "beforeTextDrawableDraw",
            listOf("Ljava/lang/Object;", "Landroid/graphics/Canvas;"),
            "V"
        )
        val hooked = HashSet<String>()
        for (classDef in context.classes.toList()) {
            if (classDef.type.startsWith("Ldev/appforge/")) continue
            if (hooked.contains(classDef.type)) continue
            val hasLayoutField = classDef.fields.any { it.type == "Landroid/text/Layout;" }
            val hasText = classDef.fields.any { it.type == "Ljava/lang/CharSequence;" }
            if (!hasLayoutField || !hasText) continue
            val drawMethod = classDef.methods.firstOrNull { method ->
                method.name == "draw" &&
                    method.returnType == "V" &&
                    method.parameterTypes == listOf("Landroid/graphics/Canvas;") &&
                    method.implementation != null
            } ?: continue
            val mutable = SettingsRuntime.mutableMethod(context, classDef, drawMethod)
            val impl = mutable.implementation ?: continue
            val thisReg = impl.registerCount - 2
            val canvasReg = impl.registerCount - 1
            if (thisReg < 0 || canvasReg < 0) continue
            val invoke = if (thisReg <= 15 && canvasReg <= 15) {
                BuilderInstruction35c(
                    Opcode.INVOKE_STATIC,
                    2,
                    thisReg,
                    canvasReg,
                    0, 0, 0,
                    beforeDraw
                )
            } else {
                com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc(
                    Opcode.INVOKE_STATIC_RANGE,
                    thisReg,
                    2,
                    beforeDraw
                )
            }
            mutable.insertInstruction(0, invoke)
            hooked.add(classDef.type)
        }
    }

    /**
     * YouTube selects its bottom navigation bar style from a light/dark state
     * that can stay dark while the Shorts player is open, leaving a black
     * PivotBar in a white theme. Remap the style id at the PivotBar entry point
     * so the bar follows the active AppForge theme.
     */
    private fun injectPivotBarHook(context: BytecodeContext) {
        val pivotBar = context.findClassByType(
            "Lcom/google/android/libraries/youtube/rendering/ui/pivotbar/PivotBar;"
        ) ?: return
        val method = pivotBar.methods.firstOrNull { candidate ->
            candidate.returnType == "V" &&
                candidate.parameterTypes == listOf("I", "Z", "Z") &&
                candidate.implementation != null
        } ?: return
        val mutable = SettingsRuntime.mutableMethod(context, pivotBar, method)
        val impl = mutable.implementation ?: return
        if (impl.registerCount < 4) return
        val styleRegister = impl.registerCount - 3
        val helper = ImmutableMethodReference(
            THEME_HELPER_CLASS,
            "adjustPivotBarStyle",
            listOf("I"),
            "I"
        )
        mutable.insertInstruction(
            0,
            SettingsRuntime.singleRegisterInvoke(styleRegister, helper)
        )
        mutable.insertInstruction(
            1,
            BuilderInstruction11x(Opcode.MOVE_RESULT, styleRegister)
        )
    }

    /**
     * YouTube's newer Litho components pick the light/dark colour baseline
     * styles from its internal USER_INTERFACE_THEME_* enum instead of the
     * Activity style resolved by AppCompat. Hook the method that applies those
     * baseline/Cairo styles so its existing style branches follow the active
     * AppForge light/dark mode. The enum class may live in another DEX, so the
     * runtime helper resolves the light/dark constant by name instead of
     * embedding a cross-dex field reference.
     */
    private fun injectInterfaceThemeHook(context: BytecodeContext) {
        val chooseTheme = ImmutableMethodReference(
            THEME_HELPER_CLASS,
            "chooseInterfaceTheme",
            listOf("Ljava/lang/Object;"),
            "Ljava/lang/Object;"
        )
        var hooked = 0
        for (classDef in context.classes.toList()) {
            if (classDef.type.startsWith("Ldev/appforge/")) continue
            for (method in classDef.methods.toList()) {
                if (method.returnType != "V" ||
                    method.parameterTypes.size != 2 ||
                    method.parameterTypes[0] != "Landroid/content/Context;" ||
                    !method.parameterTypes[1].startsWith("L") ||
                    method.implementation == null
                ) continue
                val appliesStyle = method.implementation!!.instructions.any { instruction ->
                    val reference = (instruction as? ReferenceInstruction)?.reference
                        as? MethodReference
                    reference != null &&
                        reference.definingClass == "Landroid/content/res/Resources\$Theme;" &&
                        reference.name == "applyStyle" &&
                        reference.parameterTypes == listOf("I", "Z")
                }
                if (!appliesStyle) continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val impl = mutable.implementation ?: continue
                val enumRegister = impl.registerCount - 1
                if (enumRegister < 0) continue
                val invoke = if (enumRegister <= 15) {
                    BuilderInstruction35c(
                        Opcode.INVOKE_STATIC,
                        1,
                        enumRegister,
                        0, 0, 0, 0,
                        chooseTheme
                    )
                } else {
                    com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc(
                        Opcode.INVOKE_STATIC_RANGE,
                        enumRegister,
                        1,
                        chooseTheme
                    )
                }
                mutable.insertInstruction(0, invoke)
                mutable.insertInstruction(
                    1,
                    BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, enumRegister)
                )
                mutable.insertInstruction(
                    2,
                    BuilderInstruction21c(
                        Opcode.CHECK_CAST,
                        enumRegister,
                        com.android.tools.smali.dexlib2.immutable.reference
                            .ImmutableTypeReference(method.parameterTypes[1].toString())
                    )
                )
                hooked++
            }
        }
    }

    /**
     * Some YouTube custom drawables paint hardcoded greyscale surface colours
     * in onBoundsChange(). Route those colours through AppForgeTheme so
     * drawers, chips and panels follow the active theme.
     *
     * The general idea of intercepting this drawable paint call is inspired by
     * ReVanced's YouTube theme work (see README Credits); the AppForge
     * implementation uses its own runtime luminance/polarity remapper.
     */
    private fun injectHardcodedColorHook(context: BytecodeContext) {
        val helper = ImmutableMethodReference(
            THEME_HELPER_CLASS,
            "remapPaintedColor",
            listOf("I"),
            "I"
        )
        var hooked = 0
        for (classDef in context.classes.toList()) {
            if (classDef.type.startsWith("Ldev/appforge/")) continue
            if (classDef.superclass != "Landroid/graphics/drawable/Drawable;") continue
            val method = classDef.methods.firstOrNull { candidate ->
                candidate.name == "onBoundsChange" &&
                    candidate.returnType == "V" &&
                    candidate.parameterTypes == listOf("Landroid/graphics/Rect;") &&
                    candidate.implementation != null
            } ?: continue
            val immutableInstructions = method.implementation!!.instructions.toList()
            val setColorIndex = immutableInstructions.indexOfFirst { instruction ->
                val reference =
                    (instruction as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                        ?.reference as? com.android.tools.smali.dexlib2.iface.reference.MethodReference
                reference != null &&
                    reference.definingClass == "Landroid/graphics/Paint;" &&
                    reference.name == "setColor" &&
                    reference.parameterTypes == listOf("I")
            }
            if (setColorIndex < 0) continue
            val colorRegister = (immutableInstructions[setColorIndex]
                as? com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction)
                ?.registerD ?: continue
            val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
            val impl = mutable.implementation ?: continue
            mutable.insertInstruction(
                setColorIndex,
                SettingsRuntime.singleRegisterInvoke(colorRegister, helper)
            )
            mutable.insertInstruction(
                setColorIndex + 1,
                com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x(
                    com.android.tools.smali.dexlib2.Opcode.MOVE_RESULT,
                    colorRegister
                )
            )
            hooked++
        }
    }

    /**
     * Finds the class/method in the Activity inheritance graph that is
     * inherited by the most Activity classes. Patching that single base method
     * themes the whole family of screens while keeping the number of modified
     * DEX files minimal.
     */
    private fun findSharedActivityMethod(
        context: BytecodeContext,
        activityClasses: List<com.android.tools.smali.dexlib2.iface.ClassDef>,
        methodName: String,
        returnType: String,
        parameterTypes: List<String>
    ): Pair<com.android.tools.smali.dexlib2.iface.ClassDef, com.android.tools.smali.dexlib2.iface.Method>? {
        val coverage = HashMap<String, Int>()
        val targets = HashMap<String, Pair<com.android.tools.smali.dexlib2.iface.ClassDef, com.android.tools.smali.dexlib2.iface.Method>>()
        for (activity in activityClasses) {
            var current: String? = activity.type
            var depth = 0
            while (current != null && depth < 24) {
                val classDef = context.findClassByType(current) ?: break
                val method = classDef.methods.firstOrNull {
                    it.name == methodName &&
                        it.returnType == returnType &&
                        it.parameterTypes == parameterTypes &&
                        it.implementation != null &&
                        (it.accessFlags and 0x400) == 0 // not abstract
                }
                if (method != null) {
                    coverage[classDef.type] = (coverage[classDef.type] ?: 0) + 1
                    targets[classDef.type] = classDef to method
                }
                current = classDef.superclass
                depth++
            }
        }
        val best = coverage.entries.maxByOrNull { it.value }?.key ?: return null
        return targets[best]
    }

    /**
     * YouTube resolves its Light/Dark theme style from its own theme setting
     * and passes the style resource id to setTheme(int). Remap that id so the
     * YouTube UI matches the AppForge theme's light/dark mode.
     */
    private fun injectThemeResRemapHook(context: BytecodeContext) {
        val adjustMethod = ImmutableMethodReference(
            THEME_HELPER_CLASS,
            "adjustThemeResId",
            listOf("Landroid/app/Activity;", "I"),
            "I"
        )
        var hooked = 0
        for (classDef in context.classes.toList()) {
            if (classDef.type.startsWith("Ldev/appforge/")) continue
            if (!extendsActivity(context, classDef.type)) continue
            for (method in classDef.methods.toList()) {
                if (method.name != "setTheme" ||
                    method.returnType != "V" ||
                    method.parameterTypes != listOf("I") ||
                    method.implementation == null ||
                    (method.accessFlags and 0x8) != 0
                ) {
                    continue
                }
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val impl = mutable.implementation ?: continue
                val paramReg = impl.registerCount - 1
                val thisReg = impl.registerCount - 2
                if (paramReg < 0 || thisReg < 0) continue
                // Reuse the int parameter register for the remapped style id.
                val registerCount = if (thisReg <= 15 && paramReg <= 15) {
                    com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c(
                        com.android.tools.smali.dexlib2.Opcode.INVOKE_STATIC,
                        2,
                        thisReg,
                        paramReg,
                        0, 0, 0,
                        adjustMethod
                    )
                } else {
                    com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc(
                        com.android.tools.smali.dexlib2.Opcode.INVOKE_STATIC_RANGE,
                        thisReg,
                        2,
                        adjustMethod
                    )
                }
                mutable.insertInstruction(0, registerCount)
                mutable.insertInstruction(
                    1,
                    com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x(
                        com.android.tools.smali.dexlib2.Opcode.MOVE_RESULT,
                        paramReg
                    )
                )
                hooked++
            }
        }
        if (hooked == 0) {
            throw PatchException("Could not locate Activity setTheme(int) for AppForge themes")
        }
    }

    /**
     * AppCompatDelegate chooses light/dark from the system setting unless forced.
     * Hook its private "effective night mode" getter so dark themes use YouTube's
     * dark style and light themes use its light style.
     */
    private fun injectNightModeHook(context: BytecodeContext) {
        val forcedMethod = ImmutableMethodReference(
            THEME_HELPER_CLASS,
            "getForcedNightMode",
            emptyList(),
            "I"
        )
        var hooked = 0
        for (classDef in context.classes.toList()) {
            if (classDef.type.startsWith("Ldev/appforge/")) continue
            // Find the AppCompatDelegateImpl attachBaseContext2-equivalent:
            // a Context -> Context method that obtains an int night mode and maps it.
            val contextWrapperMethod = classDef.methods.firstOrNull { method ->
                method.parameterTypes == listOf("Landroid/content/Context;") &&
                    method.returnType == "Landroid/content/Context;" &&
                    method.implementation != null
            } ?: continue
            val callsNightMap = contextWrapperMethod.implementation!!.instructions.any { instruction ->
                val reference = (instruction as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                    ?.reference as? com.android.tools.smali.dexlib2.iface.reference.MethodReference
                reference != null &&
                    reference.definingClass == classDef.type &&
                    reference.parameterTypes == listOf("Landroid/content/Context;", "I") &&
                    reference.returnType == "I"
            }
            if (!callsNightMap) continue
            // The first no-arg int method invoked from the wrapper method is the
            // effective-night-mode getter (e.g. af()/ag()).
            val getter = contextWrapperMethod.implementation!!.instructions
                .mapNotNull { instruction ->
                    val reference = (instruction as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                        ?.reference as? com.android.tools.smali.dexlib2.iface.reference.MethodReference
                    if (reference != null &&
                        reference.definingClass == classDef.type &&
                        reference.parameterTypes.isEmpty() &&
                        reference.returnType == "I"
                    ) reference else null
                }
                .firstOrNull()
                ?.let { reference ->
                    classDef.methods.firstOrNull { method ->
                        method.name == reference.name &&
                            method.parameterTypes.isEmpty() &&
                            method.returnType == "I" &&
                            method.implementation != null
                    }
                } ?: continue
            val mutable = SettingsRuntime.mutableMethod(context, classDef, getter)
            val impl = mutable.implementation ?: continue
            val reg = SettingsRuntime.scratchRegister(getter)
            val original = impl.newLabelForIndex(0)
            mutable.insertInstruction(
                0,
                com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c(
                    com.android.tools.smali.dexlib2.Opcode.INVOKE_STATIC,
                    0, 0, 0, 0, 0, 0,
                    forcedMethod
                )
            )
            mutable.insertInstruction(
                1,
                com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x(
                    com.android.tools.smali.dexlib2.Opcode.MOVE_RESULT,
                    reg
                )
            )
            mutable.insertInstruction(
                2,
                com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t(
                    com.android.tools.smali.dexlib2.Opcode.IF_EQZ,
                    reg,
                    original
                )
            )
            mutable.insertInstruction(
                3,
                com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x(
                    com.android.tools.smali.dexlib2.Opcode.RETURN,
                    reg
                )
            )
            hooked++
            break
        }
        if (hooked == 0) {
            throw PatchException("Could not locate AppCompatDelegate night-mode getter")
        }
    }

    private fun extendsActivity(context: BytecodeContext, type: String): Boolean {
        var current: String? = type
        var depth = 0
        while (current != null && depth < 24) {
            if (current == "Landroid/app/Activity;" ||
                current == "Landroidx/activity/ComponentActivity;" ||
                current.endsWith("/ComponentActivity;")
            ) {
                return true
            }
            val classDef = context.findClassByType(current)
            if (classDef == null) {
                // Framework base classes are not in the APK DEX; reach Activity via known library bases.
                return current.startsWith("Landroidx/") && current.endsWith("Activity;")
            }
            current = classDef.superclass
            depth++
        }
        return false
    }

    companion object {
        const val SETTING_KEY = "themes"
        private const val THEME_HELPER_CLASS = "Ldev/appforge/settings/AppForgeTheme;"
    }
}
