package dev.appforge.patcher.bytecode

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.iface.MethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Verifies the per-DEX writer used to serialise patched classes.
 *
 * The writer must rewrite each source DEX in place (via multidexlib2) rather than
 * re-pooling everything, otherwise large apps fail with
 * `Unsigned short value out of range`. This round-trip covers the code path on the
 * JVM without needing a real APK.
 */
class DexWriteRoundTripTest {

    @Test
    fun `rewrites string constants and persists them`() {
        val dir = Files.createTempDirectory("appforge-dex-strings").toFile()
        try {
            val sourceDex = File(dir, "classes.dex")
            val implementation: MethodImplementation = MutableMethodImplementation(1).apply {
                addInstruction(
                    BuilderInstruction21c(
                        Opcode.CONST_STRING,
                        0,
                        ImmutableStringReference("com.google.android.gms")
                    )
                )
                addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            }
            val method = ImmutableMethod(
                "Lcom/example/Foo;",
                "bar",
                null,
                "V",
                AccessFlags.PUBLIC.value,
                null,
                null,
                implementation
            )
            val classDef = ImmutableClassDef(
                "Lcom/example/Foo;",
                AccessFlags.PUBLIC.value,
                "Ljava/lang/Object;",
                null,
                null,
                null,
                null,
                listOf(method)
            )
            DexFileFactory.writeDexFile(
                sourceDex.absolutePath,
                ImmutableDexFile(Opcodes.getDefault(), listOf(classDef))
            )

            val context = BytecodeContext(listOf(sourceDex))
            val first = context.replaceStringConstants { value ->
                if (value == "com.google.android.gms") "app.revanced.android.gms" else value
            }
            val second = context.replaceStringConstants { value ->
                if (value == "com.google.android.gms") "app.revanced.android.gms" else value
            }
            assertEquals(1, first)
            assertEquals(0, second)

            val written = context.writeDexFiles(dir).first()
            val reloaded = DexFileFactory.loadDexFile(written, Opcodes.getDefault())
            val reloadedMethod = reloaded.classes
                .first { it.type == "Lcom/example/Foo;" }
                .methods.first { it.name == "bar" }
            val strings = reloadedMethod.implementation!!.instructions
                .filterIsInstance<ReferenceInstruction>()
                .mapNotNull { (it.reference as? StringReference)?.string }

            assertTrue(strings.contains("app.revanced.android.gms"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `round-trips a class through writeDexFiles`() {
        val dir = Files.createTempDirectory("appforge-dex").toFile()
        try {
            val sourceDex = File(dir, "classes.dex")

            val implementation: MethodImplementation = MutableMethodImplementation(1).apply {
                addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            }
            val method = ImmutableMethod(
                "Lcom/example/Foo;",
                "bar",
                null,
                "V",
                AccessFlags.PUBLIC.value,
                null,
                null,
                implementation
            )
            val classDef = ImmutableClassDef(
                "Lcom/example/Foo;",
                AccessFlags.PUBLIC.value,
                "Ljava/lang/Object;",
                null,
                null,
                null,
                null,
                listOf(method)
            )

            DexFileFactory.writeDexFile(
                sourceDex.absolutePath,
                ImmutableDexFile(Opcodes.getDefault(), listOf(classDef))
            )

            val context = BytecodeContext(listOf(sourceDex))
            assertEquals(1, context.classes.size)

            val written = context.writeDexFiles(dir)

            assertEquals(1, written.size)
            val reloaded = DexFileFactory.loadDexFile(written.first(), Opcodes.getDefault())
            assertTrue(reloaded.classes.any { it.type == "Lcom/example/Foo;" })
        } finally {
            dir.deleteRecursively()
        }
    }
}
