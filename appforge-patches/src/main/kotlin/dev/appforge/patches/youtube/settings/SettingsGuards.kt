package dev.appforge.patches.youtube.settings

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.PatchException

/**
 * Bytecode guard builders that make a compile-time patch switchable at runtime.
 *
 * The guard runs before the original method body:
 *  - setting enabled -> returns the patched value (or void) immediately
 *  - setting disabled -> falls through to the untouched original YouTube code
 */
internal object SettingsGuards {

    private val IS_ENABLED = ImmutableMethodReference(
        SettingsRuntime.HELPER_CLASS,
        "isEnabled",
        listOf("Ljava/lang/String;"),
        "Z"
    )

    private val SUPPRESS_FLAG = ImmutableMethodReference(
        SettingsRuntime.HELPER_CLASS,
        "suppressPlaybackFlag",
        listOf("Z"),
        "Z"
    )

    fun guardBoolean(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        key: String,
        forcedValue: Boolean = true
    ) {
        if (method.returnType != "Z") {
            throw PatchException("Boolean guard requires a Z method: ${method.name}")
        }
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        val impl = mutable.implementation ?: return
        val reg = SettingsRuntime.scratchRegister(method)
        val original = impl.newLabelForIndex(0)
        mutable.insertInstruction(
            0,
            BuilderInstruction31c(
                Opcode.CONST_STRING_JUMBO,
                reg,
                ImmutableStringReference(key)
            )
        )
        mutable.insertInstruction(
            1,
            SettingsRuntime.singleRegisterInvoke(reg, IS_ENABLED)
        )
        mutable.insertInstruction(2, BuilderInstruction11x(Opcode.MOVE_RESULT, reg))
        mutable.insertInstruction(3, BuilderInstruction21t(Opcode.IF_EQZ, reg, original))
        mutable.insertInstruction(
            4,
            BuilderInstruction11n(Opcode.CONST_4, reg, if (forcedValue) 1 else 0)
        )
        mutable.insertInstruction(5, BuilderInstruction11x(Opcode.RETURN, reg))
    }

    fun guardVoid(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        key: String
    ) {
        if (method.returnType != "V") {
            throw PatchException("Void guard requires a V method: ${method.name}")
        }
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        val impl = mutable.implementation ?: return
        val reg = SettingsRuntime.scratchRegister(method)
        val original = impl.newLabelForIndex(0)
        mutable.insertInstruction(
            0,
            BuilderInstruction31c(
                Opcode.CONST_STRING_JUMBO,
                reg,
                ImmutableStringReference(key)
            )
        )
        mutable.insertInstruction(
            1,
            SettingsRuntime.singleRegisterInvoke(reg, IS_ENABLED)
        )
        mutable.insertInstruction(2, BuilderInstruction11x(Opcode.MOVE_RESULT, reg))
        mutable.insertInstruction(3, BuilderInstruction21t(Opcode.IF_EQZ, reg, original))
        mutable.insertInstruction(4, BuilderInstruction10x(Opcode.RETURN_VOID))
    }

    /** Like [guardVoid], but calls a helper predicate with the key string. */
    fun guardVoidAny(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        helperClass: String,
        helperMethod: String,
        key: String
    ) {
        if (method.returnType != "V") {
            throw PatchException("Void guard requires a V method: ${method.name}")
        }
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        val impl = mutable.implementation ?: return
        val reg = SettingsRuntime.scratchRegister(method)
        val original = impl.newLabelForIndex(0)
        val predicate = ImmutableMethodReference(
            helperClass,
            helperMethod,
            listOf("Ljava/lang/String;"),
            "Z"
        )
        mutable.insertInstruction(
            0,
            BuilderInstruction31c(
                Opcode.CONST_STRING_JUMBO,
                reg,
                ImmutableStringReference(key)
            )
        )
        mutable.insertInstruction(
            1,
            SettingsRuntime.singleRegisterInvoke(reg, predicate)
        )
        mutable.insertInstruction(2, BuilderInstruction11x(Opcode.MOVE_RESULT, reg))
        mutable.insertInstruction(3, BuilderInstruction21t(Opcode.IF_EQZ, reg, original))
        mutable.insertInstruction(4, BuilderInstruction10x(Opcode.RETURN_VOID))
    }

    /** Returns [staticField] when the setting is enabled, else runs the original body. */
    fun guardStaticObject(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        key: String,
        staticField: FieldReference
    ) {
        if (!method.returnType.startsWith("L")) {
            throw PatchException("Object guard requires a reference return type: ${method.name}")
        }
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        val impl = mutable.implementation ?: return
        val reg = SettingsRuntime.scratchRegister(method)
        val original = impl.newLabelForIndex(0)
        mutable.insertInstruction(
            0,
            BuilderInstruction31c(
                Opcode.CONST_STRING_JUMBO,
                reg,
                ImmutableStringReference(key)
            )
        )
        mutable.insertInstruction(
            1,
            SettingsRuntime.singleRegisterInvoke(reg, IS_ENABLED)
        )
        mutable.insertInstruction(2, BuilderInstruction11x(Opcode.MOVE_RESULT, reg))
        mutable.insertInstruction(3, BuilderInstruction21t(Opcode.IF_EQZ, reg, original))
        mutable.insertInstruction(4, BuilderInstruction21c(Opcode.SGET_OBJECT, reg, staticField))
        mutable.insertInstruction(5, BuilderInstruction11x(Opcode.RETURN_OBJECT, reg))
    }

    /**
     * Rewrites the boolean result of a feature-flag lookup according to the
     * playback-fix toggle. Must be called with the original move-result index,
     * processing matches in descending index order if a method has several.
     */
    fun filterFeatureFlagResult(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        moveResultIndex: Int,
        register: Int
    ) {
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        mutable.insertInstruction(
            moveResultIndex + 1,
            SettingsRuntime.singleRegisterInvoke(register, SUPPRESS_FLAG)
        )
        mutable.insertInstruction(
            moveResultIndex + 2,
            BuilderInstruction11x(Opcode.MOVE_RESULT, register)
        )
    }
}
