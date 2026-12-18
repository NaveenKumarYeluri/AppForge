package dev.appforge.patches.youtube.settings

import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.bytecode.MutableClassDef
import dev.appforge.patcher.bytecode.MutableMethod
import dev.appforge.patcher.patch.PatchException
import java.io.File
import java.util.Base64

/**
 * Shared bridge between YouTube patches and the injected
 * `dev.appforge.settings.AppForgeSettings` helper.
 *
 * Keeping helper injection and Application.onCreate hooking in one place makes
 * every patch's runtime toggle behave the same way.
 */
internal object SettingsRuntime {

    const val HELPER_CLASS = "Ldev/appforge/settings/AppForgeSettings;"

    /** Adds the runtime settings helper classes to the DEX if not already present. */
    fun ensureHelper(context: BytecodeContext) {
        if (context.findClassByType(HELPER_CLASS) != null) return
        val helperDex = File.createTempFile("appforge-settings", ".dex")
        try {
            helperDex.writeBytes(Base64.getDecoder().decode(AppForgeSettingsDex.BASE64))
            val dex = DexFileFactory.loadDexFile(helperDex, Opcodes.getDefault())
            for (classDef in dex.classes) {
                if (context.findClassByType(classDef.type) == null) {
                    context.addClass(classDef)
                }
            }
        } finally {
            helperDex.delete()
        }
    }

    /** Schedules `AppForgeSettings.install(context)` in Application.onCreate. */
    fun injectInstall(context: BytecodeContext) {
        ensureHelper(context)
        val target = findApplicationOnCreate(context)
            ?: throw PatchException("Could not locate Application.onCreate() for settings helper")
        val mutable = mutableMethod(context, target.classDef, target.method)
        val impl = mutable.implementation
            ?: throw PatchException("Application.onCreate() has no body")
        val thisRegister = impl.registerCount - 1
        mutable.insertInstruction(
            0,
            BuilderInstruction3rc(
                Opcode.INVOKE_STATIC_RANGE,
                thisRegister,
                1,
                ImmutableMethodReference(
                    HELPER_CLASS,
                    "install",
                    listOf("Landroid/content/Context;"),
                    "V"
                )
            )
        )
    }

    /** Marks a runtime toggle as applied in this patched build. */
    fun markApplied(context: BytecodeContext, key: String) {
        injectStringCall(context, key, "markApplied")
    }

    /** Marks the patched-in default target for spoofer version selection. */
    fun markDefaultSpoofVersion(context: BytecodeContext, targetVersion: String) {
        injectStringCall(context, targetVersion, "setDefaultSpoofVersion")
    }

    private fun injectStringCall(context: BytecodeContext, value: String, methodName: String) {
        ensureHelper(context)
        val target = findApplicationOnCreate(context)
            ?: throw PatchException("Could not locate Application.onCreate() for settings helper")
        val mutable = mutableMethod(context, target.classDef, target.method)
        val impl = mutable.implementation
            ?: throw PatchException("Application.onCreate() has no body")
        // instance method with no parameters: last register is `this`
        val localCount = impl.registerCount - 1
        if (localCount < 1) {
            throw PatchException("Application.onCreate() has no scratch register for settings hook")
        }
        val scratch = 0
        mutable.insertInstruction(
            0,
            BuilderInstruction31c(
                Opcode.CONST_STRING_JUMBO,
                scratch,
                ImmutableStringReference(value)
            )
        )
        mutable.insertInstruction(
            1,
            singleRegisterInvoke(
                scratch,
                ImmutableMethodReference(
                    HELPER_CLASS,
                    methodName,
                    listOf("Ljava/lang/String;"),
                    "V"
                )
            )
        )
    }

    internal fun singleRegisterInvoke(
        register: Int,
        reference: ImmutableMethodReference,
        opcode: Opcode = Opcode.INVOKE_STATIC
    ): com.android.tools.smali.dexlib2.builder.BuilderInstruction {
        return if (register <= 15) {
            BuilderInstruction35c(
                opcode,
                1,
                register,
                0, 0, 0, 0,
                reference
            )
        } else {
            BuilderInstruction3rc(
                if (opcode == Opcode.INVOKE_STATIC) Opcode.INVOKE_STATIC_RANGE else opcode,
                register,
                1,
                reference
            )
        }
    }

    internal fun mutableMethod(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method
    ): MutableMethod {
        val mutableClass: MutableClassDef =
            context.findClassByType(classDef.type) as? MutableClassDef
                ?: context.proxy(classDef)
        val candidates = mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods
        return candidates.firstOrNull { candidate ->
            candidate.name == method.name &&
                candidate.returnType == method.returnType &&
                candidate.original.parameterTypes == method.parameterTypes &&
                candidate.original.definingClass == method.definingClass
        } ?: throw PatchException(
            "Could not find mutable method ${method.name} in ${classDef.type}"
        )
    }

    internal fun scratchRegister(method: Method): Int {
        val impl = method.implementation
            ?: throw PatchException("${method.name} has no body")
        var parameterWords = if ((method.accessFlags and 0x8) != 0) 0 else 1
        for (parameter in method.parameterTypes) {
            parameterWords += if (parameter == "J" || parameter == "D") 2 else 1
        }
        val localCount = impl.registerCount - parameterWords
        if (localCount < 1) {
            throw PatchException(
                "Method ${method.definingClass}->${method.name} has no local register for a settings guard"
            )
        }
        return 0
    }

    private data class Target(val classDef: ClassDef, val method: Method)

    private fun findApplicationOnCreate(context: BytecodeContext): Target? {
        for (classDef in context.classes.toList()) {
            if (!extendsApplication(context, classDef.type)) continue
            val method = classDef.methods.firstOrNull {
                it.name == "onCreate" &&
                    it.returnType == "V" &&
                    it.parameterTypes.isEmpty() &&
                    it.implementation != null
            }
            if (method != null) return Target(classDef, method)
        }
        return null
    }

    private fun extendsApplication(context: BytecodeContext, type: String): Boolean {
        var current: String? = type
        var depth = 0
        while (current != null && depth < 12) {
            if (current == "Landroid/app/Application;") return true
            val classDef = context.findClassByType(current) ?: return false
            current = classDef.superclass
            depth++
        }
        return false
    }
}
