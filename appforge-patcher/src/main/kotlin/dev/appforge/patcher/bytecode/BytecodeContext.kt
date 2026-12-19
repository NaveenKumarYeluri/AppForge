/**
 * # BytecodeContext — The "World View" for Bytecode Patches
 *
 * This class is the primary API surface that patch authors interact with when writing
 * [BytecodePatch][dev.appforge.patcher.patch.BytecodePatch]es. It loads **all** classes
 * from an APK's DEX files into memory and provides convenient methods to search, modify,
 * add, and replace them.
 *
 * ## How it works (big picture)
 * 1. The patcher passes the APK's DEX files to this class.
 * 2. Each DEX file is parsed with dexlib2's [DexFileFactory], and every [ClassDef] is
 *    collected into a single mutable list — [classes].
 * 3. Patch authors use finder methods ([findClass], [findClassByType]) to locate the
 *    classes they want to modify.
 * 4. Because dexlib2 returns **immutable** class definitions, the [proxy] method wraps
 *    them in mutable counterparts so patches can actually change bytecode.
 * 5. After all patches run, [writeDexFiles] serialises the (possibly modified) classes
 *    back into one or more DEX files, ready to be packed into the output APK.
 *
 * ## Example inside a patch
 * ```kotlin
 * override fun execute(context: BytecodeContext) {
 *     // Find the class we want to patch
 *     val targetClass = context.findClassByType("Lcom/example/app/AdLoader;")
 *         ?: throw PatchException("AdLoader class not found")
 *
 *     // Find a specific method within it
 *     val loadAd = context.findMethod(targetClass) { it.name == "loadAd" }
 *         ?: throw PatchException("loadAd method not found")
 *
 *     // … modify instructions …
 * }
 * ```
 */
package dev.appforge.patcher.bytecode

import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.DexFile
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import lanchon.multidexlib2.RawDexIO
import java.io.File

/**
 * Provides access to **all** classes loaded from an APK's DEX files and offers helpers
 * to search, modify, add, and replace class definitions.
 *
 * This is the context object injected into every
 * [BytecodePatch][dev.appforge.patcher.patch.BytecodePatch] before its `execute`
 * method is called.
 *
 * @param dexFiles List of DEX files extracted from the APK (e.g., `classes.dex`,
 *                 `classes2.dex`, …). Each file is parsed eagerly in the constructor.
 */
class BytecodeContext(private val dexFiles: List<File>) {

    // ── Constants ─────────────────────────────────────────────────────────────

    companion object {
        /**
         * Pool-size threshold for a single DEX write.
         *
         * multidexlib2 treats this as the maximum number of pool items before it
         * reports overflow (used when splitting into multiple DEX files). We are
         * rewriting an existing DEX, so we pass a large value to disable splitting
         * — YouTube DEX files already contain more than 65 535 strings and rely on
         * `const-string/jumbo`.
         */
        private const val MAX_POOL_SIZE = Int.MAX_VALUE
    }

    // ── Loaded classes ────────────────────────────────────────────────────────

    /**
     * All classes loaded from every DEX file, merged into a single mutable list.
     *
     * Patches can iterate, add to, or remove from this list. When [writeDexFiles] is
     * called, the current contents of this list are serialised back to DEX.
     *
     * > **Why a MutableList?** Patches sometimes need to inject entirely new classes
     * > (e.g., helper/hook classes written in Smali) or remove existing ones.
     */
    val classes: MutableList<ClassDef> = mutableListOf()

    /**
     * Internal lookup cache that maps each class's **type descriptor** (e.g.,
     * `"Lcom/example/Foo;"`) to the [ClassDef] itself. This makes [findClassByType]
     * an O(1) operation instead of an O(n) scan.
     *
     * The map is rebuilt lazily when a lookup is performed after modifications.
     */
    private var classIndex: MutableMap<String, ClassDef> = mutableMapOf()

    /** Tracks whether [classIndex] is potentially stale and needs rebuilding. */
    private var indexDirty: Boolean = false

    /**
     * Types whose class definition has been proxied or replaced by a patch.
     *
     * YouTube's largest DEX files are close to the 65 536 method/field reference
     * limit. Injecting a helper call into one of those DEX files can push an
     * existing instruction's pool index past 65 535. Modified classes are
     * therefore emitted into the trailing DEX file, which gets a fresh pool,
     * instead of being written back into the already-full original DEX.
     */
    private val modifiedTypes: MutableSet<String> = mutableSetOf()

    /**
     * Only the classes actually changed/added by patches. Keeping this small
     * map lets [writeDexFiles] release the 50k+ unchanged class objects before
     * serialising DEX pools, which used to exhaust the Manager heap on phones.
     */
    private val changedClasses: MutableMap<String, ClassDef> = linkedMapOf()

    /** Type descriptors contained in each original DEX file, in [dexFiles] order. */
    private val dexTypeSets: MutableList<Set<String>> = mutableListOf()

    /** Whether each original DEX is close enough to the 65 536 item limit to overflow. */
    private val dexNearPoolLimit: MutableList<Boolean> = mutableListOf()

    init {
        // Parse every DEX file and collect all class definitions into [classes].
        // DexFileFactory.loadDexFile reads the raw DEX binary and returns a DexFile
        // whose getClasses() yields immutable ClassDef objects.
        for (dexFile in dexFiles) {
            require(dexFile.exists()) {
                "DEX file does not exist: ${dexFile.absolutePath}"
            }

            // Opcodes.getDefault() picks the latest API-level opcode set, which is
            // usually what you want for modern APKs.
            val loaded: DexFile = DexFileFactory.loadDexFile(dexFile, Opcodes.getDefault())
            val types = mutableSetOf<String>()
            dexNearPoolLimit += dexPoolNearLimit(dexFile)

            // Add every class from this DEX file to our merged list.
            for (classDef in loaded.classes) {
                classes.add(classDef)
                types += classDef.type
                // Populate the fast-lookup index at the same time.
                classIndex[classDef.type] = classDef
            }
            dexTypeSets += types
        }
    }

    // ── Finder methods ────────────────────────────────────────────────────────

    /**
     * Finds the **first** class matching [predicate], or `null` if none match.
     *
     * Use this when you need a flexible search criterion — for example, finding a
     * class whose name contains a certain substring, or one that implements a
     * particular interface.
     *
     * ### Example
     * ```kotlin
     * // Find a class whose type contains "AdLoader"
     * val adLoader = context.findClass { it.type.contains("AdLoader") }
     * ```
     *
     * @param predicate A lambda that receives each [ClassDef] and returns `true`
     *                  for the desired class.
     * @return The first matching [ClassDef], or `null` if no class matches.
     */
    fun findClass(predicate: (ClassDef) -> Boolean): ClassDef? {
        return classes.firstOrNull(predicate)
    }

    /**
     * Finds a class by its **exact** Smali-style type descriptor.
     *
     * Type descriptors look like `"Lcom/google/android/youtube/SomeClass;"` — note the
     * leading `L`, slashes instead of dots, and trailing `;`.
     *
     * This method uses an internal index for O(1) lookups. If the class list has been
     * modified since the last lookup, the index is rebuilt automatically.
     *
     * ### Example
     * ```kotlin
     * val classDef = context.findClassByType("Lcom/example/app/MainActivity;")
     * ```
     *
     * @param type The exact Smali type descriptor (e.g., `"Lcom/example/Foo;"`).
     * @return The matching [ClassDef], or `null` if no class has that type.
     */
    fun findClassByType(type: String): ClassDef? {
        // Rebuild the index if classes have been added/removed since last lookup.
        if (indexDirty) {
            rebuildIndex()
        }
        return classIndex[type]
    }

    /**
     * Finds a method within [classDef] that matches [predicate].
     *
     * This searches both **virtual** methods (instance methods dispatched via vtable)
     * and **direct** methods (constructors, private, and static methods).
     *
     * ### Example
     * ```kotlin
     * val showAd = context.findMethod(adLoaderClass) {
     *     it.name == "showAd" && it.parameterTypes.size == 1
     * }
     * ```
     *
     * @param classDef  The class to search within.
     * @param predicate A lambda that returns `true` for the desired method.
     * @return The first matching [Method], or `null`.
     */
    fun findMethod(classDef: ClassDef, predicate: (Method) -> Boolean): Method? {
        // A ClassDef splits its methods into two groups:
        //   - directMethods:  constructors, static methods, private methods
        //   - virtualMethods: everything else (normal instance methods)
        // We search both to be thorough.
        return classDef.methods.firstOrNull(predicate)
    }

    // ── Mutation methods ──────────────────────────────────────────────────────

    /**
     * Adds a **new** class definition to the context.
     *
     * This is used when a patch needs to inject entirely new code — for example, a
     * helper class compiled from Smali that the patched app will call at runtime.
     *
     * ### Example
     * ```kotlin
     * // Add a helper class built from an ImmutableClassDef
     * context.addClass(myNewClassDef)
     * ```
     *
     * @param classDef The [ClassDef] to add. Its [ClassDef.type] must be unique — if
     *                 a class with the same type already exists, an
     *                 [IllegalArgumentException] is thrown.
     * @throws IllegalArgumentException if a class with the same type already exists.
     */
    fun addClass(classDef: ClassDef) {
        // Guard against duplicate types — having two classes with the same descriptor
        // would produce an invalid DEX file.
        require(findClassByType(classDef.type) == null) {
            "A class with type ${classDef.type} already exists. " +
                "Use replaceClass() if you want to substitute it."
        }

        classes.add(classDef)
        changedClasses[classDef.type] = classDef

        // Update the index directly instead of marking it dirty — cheaper for single adds.
        classIndex[classDef.type] = classDef
    }

    /**
     * Replaces an existing class definition with a new one.
     *
     * This is useful when you want to completely swap out a class — for example, when
     * you've built a modified version using [proxy] and want the patcher to use the
     * new definition when writing the output DEX.
     *
     * ### Example
     * ```kotlin
     * val mutable = context.proxy(originalClass)
     * // … modify mutable …
     * context.replaceClass(originalClass, mutable)
     * ```
     *
     * @param original    The class currently in [classes] that should be replaced.
     * @param replacement The new [ClassDef] that takes its place.
     * @throws IllegalArgumentException if [original] is not found in [classes].
     */
    fun replaceClass(original: ClassDef, replacement: ClassDef) {
        val index = classes.indexOf(original)
        require(index >= 0) {
            "Cannot replace class ${original.type} — it was not found in the class list."
        }

        classes[index] = replacement
        modifiedTypes += original.type
        modifiedTypes += replacement.type
        if (original.type != replacement.type) {
            changedClasses.remove(original.type)
        }
        changedClasses[replacement.type] = replacement

        // Update the index: remove the old entry (in case the type changed) and add the new one.
        classIndex.remove(original.type)
        classIndex[replacement.type] = replacement
    }

    // ── Proxy / mutability ────────────────────────────────────────────────────

    /**
     * Creates a **mutable proxy** of an immutable [ClassDef].
     *
     * dexlib2 returns immutable objects by default (for efficiency and thread-safety),
     * but patches need to **modify** classes — change method instructions, add fields,
     * etc. This method creates a mutable copy that you can freely edit.
     *
     * Under the hood this uses dexlib2's [ImmutableClassDef] copy constructor, which
     * deep-copies all fields, methods, and annotations into mutable collections. The
     * returned object is then automatically inserted into [classes] in place of the
     * original so that [writeDexFiles] picks up the modifications.
     *
     * ### Example
     * ```kotlin
     * val mutableClass = context.proxy(targetClass)
     * // mutableClass is already in context.classes — any mutations you make
     * // to its methods will be written to the output DEX.
     * ```
     *
     * @param classDef The immutable class definition to proxy.
     * @return A [MutableClassDef] wrapper that allows modifications.
     */
    fun proxy(classDef: ClassDef): MutableClassDef {
        val mutable = MutableClassDef(classDef)

        // Replace the original immutable class with our mutable version in the list
        // so that writeDexFiles() serialises the modified version.
        val index = classes.indexOf(classDef)
        if (index >= 0) {
            classes[index] = mutable
            classIndex[mutable.type] = mutable
        } else {
            // If the class wasn't found (shouldn't happen normally), add it.
            classes.add(mutable)
            classIndex[mutable.type] = mutable
            indexDirty = true
        }
        modifiedTypes += mutable.type
        changedClasses[mutable.type] = mutable

        return mutable
    }

    // ── Serialisation ─────────────────────────────────────────────────────────

    /**
     * Rewrites string constants in every method for which [transform] returns a
     * different value.
     *
     * Replaced instructions are emitted as `const-string/jumbo`, so the new string
     * can live anywhere in the (possibly large) string pool. Branch offsets and
     * try/catch ranges are updated by dexlib2's mutable implementation.
     *
     * @return The number of instructions that changed.
     */
    fun replaceStringConstants(transform: (String) -> String): Int {
        var replaced = 0

        // Collect first: proxy() replaces entries in [classes] while iterating.
        val snapshot = classes.toList()
        for (classDef in snapshot) {
            fun collect(methods: Iterable<Method>): List<Pair<Int, List<Int>>> {
                val hits = mutableListOf<Pair<Int, List<Int>>>()
                methods.forEachIndexed { methodIndex, method ->
                    val implementation = method.implementation ?: return@forEachIndexed
                    val indices = implementation.instructions.mapIndexedNotNull { index, instruction ->
                        val reference = (instruction as? ReferenceInstruction)?.reference
                        val value = (reference as? StringReference)?.string
                        if (value != null && transform(value) != value) index else null
                    }
                    if (indices.isNotEmpty()) hits += methodIndex to indices
                }
                return hits
            }

            val directHits = collect(classDef.directMethods)
            val virtualHits = collect(classDef.virtualMethods)
            if (directHits.isEmpty() && virtualHits.isEmpty()) continue

            val mutableClass = proxy(classDef)
            fun apply(
                methods: List<MutableMethod>,
                hits: List<Pair<Int, List<Int>>>
            ) {
                for ((methodIndex, indices) in hits) {
                    val mutableMethod = methods.getOrNull(methodIndex) ?: continue
                    val implementation = mutableMethod.implementation ?: continue

                    for (index in indices) {
                        val current = implementation.instructions.getOrNull(index) ?: continue
                        val reference = (current as? ReferenceInstruction)?.reference
                            as? StringReference ?: continue
                        val replacement = transform(reference.string)
                        if (replacement == reference.string) continue

                        val register = (current as? OneRegisterInstruction)?.registerA
                            ?: continue

                        mutableMethod.replaceInstruction(
                            index,
                            BuilderInstruction31c(
                                Opcode.CONST_STRING_JUMBO,
                                register,
                                ImmutableStringReference(replacement)
                            )
                        )
                        replaced++
                    }
                }
            }

            apply(mutableClass.mutableDirectMethods, directHits)
            apply(mutableClass.mutableVirtualMethods, virtualHits)
        }
        return replaced
    }

    /**
     * Writes the (possibly modified) classes back to DEX files in [outputDir].
     *
     * ### Why per-DEX writing?
     * YouTube's DEX files contain more than 65 535 strings. Re-pooling every class
     * into a fresh `DexPool` reorders those strings, which pushes a plain
     * `const-string` operand above 65 535 and makes dexlib2 fail with
     * `Unsigned short value out of range`.
     *
     * Instead we rewrite **each original DEX separately** with multidexlib2's
     * `RawDexIO`, preserving its existing pool order. Only classes that changed
     * are substituted; everything else is kept as-is.
     *
     * Classes added by patches (not present in any original DEX) are appended to
     * a new trailing DEX file.
     *
     * @param outputDir Directory where DEX files are written. Created if it doesn't exist.
     * @return List of [File]s written (e.g., `[classes.dex, classes2.dex]`).
     */
    fun writeDexFiles(outputDir: File): List<File> {
        outputDir.mkdirs()

        val opcodes = Opcodes.getDefault()
        // Snapshot the classes that patches actually changed, then release the
        // tens of thousands of unchanged ClassDef objects held by `classes`.
        // Serialising a DEX allocates large pool structures; keeping every
        // original class resident at the same time pushed Android Manager runs
        // over its 512 MB heap limit during WRITING_BYTECODE.
        val changed = LinkedHashMap(changedClasses)
        classes.clear()
        classIndex.clear()
        val originalTypesAll = dexTypeSets.flatten().toSet()
        val movedTypes = mutableSetOf<String>()
        val written = mutableListOf<File>()

        dexFiles.forEachIndexed { index, sourceDex ->
            val originalTypes = dexTypeSets.getOrElse(index) { emptySet() }

            val fileName = dexFileName(index + 1)
            val output = File(outputDir, fileName)
            val modifiedInDex = originalTypes.any { it in changed }

            if (!modifiedInDex) {
                // Nothing in this DEX changed. Leave the extracted file untouched;
                // reloading and re-serialising every class is both slow and can
                // perturb pool indices in near-full YouTube DEX files.
                if (output.exists() && output.canonicalFile == sourceDex.canonicalFile) {
                    written += output
                } else {
                    sourceDex.copyTo(output, overwrite = true)
                    written += output
                }
                return@forEachIndexed
            }

            // Reload only this modified original DEX so we can keep its class
            // order (and therefore its pool order) intact.
            val moveModified = dexNearPoolLimit.getOrElse(index) { false }
            val original = DexFileFactory.loadDexFile(sourceDex, opcodes)
            val orderedClasses = original.classes.mapNotNull { classDef ->
                if (moveModified && classDef.type in changed) {
                    // Modified classes go into the trailing DEX so new helper
                    // references cannot overflow this DEX's method/field pool.
                    movedTypes += classDef.type
                    null
                } else {
                    changed[classDef.type] ?: classDef
                }
            }

            // Write to a temp file first: the source DEX is also the destination.
            val temp = File(outputDir, "$fileName.tmp")
            RawDexIO.writeRawDexFile(temp, ImmutableDexFile(opcodes, orderedClasses), MAX_POOL_SIZE)

            if (output.exists()) output.delete()
            temp.renameTo(output)
            written += output
        }

        // Classes introduced by patches or moved out of a full original DEX.
        val extras = changed.values.filter { it.type !in originalTypesAll || it.type in movedTypes }
        if (extras.isNotEmpty()) {
            val fileName = dexFileName(written.size + 1)
            val output = File(outputDir, fileName)
            val temp = File(outputDir, "$fileName.tmp")

            RawDexIO.writeRawDexFile(temp, ImmutableDexFile(opcodes, extras), MAX_POOL_SIZE)

            if (output.exists()) output.delete()
            temp.renameTo(output)
            written += output
        }

        return written
    }

    private fun dexPoolNearLimit(dexFile: File): Boolean {
        return try {
            val header = ByteArray(0x60)
            dexFile.inputStream().use { input ->
                var total = 0
                while (total < header.size) {
                    val read = input.read(header, total, header.size - total)
                    if (read < 0) break
                    total += read
                }
                if (total < header.size) return false
            }
            fun uint(offset: Int): Long =
                (header[offset].toLong() and 0xff) or
                    ((header[offset + 1].toLong() and 0xff) shl 8) or
                    ((header[offset + 2].toLong() and 0xff) shl 16) or
                    ((header[offset + 3].toLong() and 0xff) shl 24)
            val typeCount = uint(0x40)
            val fieldCount = uint(0x50)
            val methodCount = uint(0x58)
            typeCount > 60_000L || fieldCount > 60_000L || methodCount > 60_000L
        } catch (_: Throwable) {
            false
        }
    }

    private fun dexFileName(index: Int): String =
        if (index == 1) "classes.dex" else "classes$index.dex"

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Rebuilds the [classIndex] from the current contents of [classes].
     * Called lazily when a lookup is performed after modifications.
     */
    private fun rebuildIndex() {
        classIndex = classes.associateBy { it.type }.toMutableMap()
        indexDirty = false
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// MutableClassDef — Mutable wrapper around an immutable ClassDef
// ─────────────────────────────────────────────────────────────────────────────

/**
 * A **mutable** wrapper around dexlib2's immutable [ClassDef].
 *
 * dexlib2 returns read-only objects when parsing DEX files — you can inspect them
 * but not change them. This class copies every property into mutable collections
 * so that patches can:
 * - Add, remove, or replace **methods**.
 * - Add, remove, or replace **fields**.
 * - Modify **annotations**, **interfaces**, and **access flags**.
 *
 * ## Why not use dexlib2's `ImmutableClassDef` directly?
 * `ImmutableClassDef` is, well, immutable. We need mutable lists for methods and
 * fields so patches can modify them in place. This wrapper bridges that gap.
 *
 * @param original The immutable [ClassDef] to copy from.
 */
class MutableClassDef(
    private val original: ClassDef
) : ClassDef {

    /** The Smali-style type descriptor (e.g., `"Lcom/example/Foo;"`). Immutable. */
    override fun getType(): String = original.type

    /** Access flags (public, final, abstract, etc.). Mutable so patches can change visibility. */
    var mutableAccessFlags: Int = original.accessFlags
    override fun getAccessFlags(): Int = mutableAccessFlags

    /** Superclass type descriptor, or `null` for `java.lang.Object`. */
    override fun getSuperclass(): String? = original.superclass

    /** List of implemented interfaces. Mutable so patches can add/remove interfaces. */
    val mutableInterfaces: MutableList<String> = original.interfaces.toMutableList()
    override fun getInterfaces(): List<String> = mutableInterfaces

    /** Source file name (debug info). */
    override fun getSourceFile(): String? = original.sourceFile

    /** Class-level annotations. */
    override fun getAnnotations(): Set<com.android.tools.smali.dexlib2.iface.Annotation> =
        original.annotations

    /**
     * Static field definitions. Mutable so patches can add/remove static fields.
     */
    val mutableStaticFields: MutableList<com.android.tools.smali.dexlib2.iface.Field> =
        original.staticFields.toMutableList()
    override fun getStaticFields(): Iterable<com.android.tools.smali.dexlib2.iface.Field> =
        mutableStaticFields

    /**
     * Instance field definitions. Mutable so patches can add/remove instance fields.
     */
    val mutableInstanceFields: MutableList<com.android.tools.smali.dexlib2.iface.Field> =
        original.instanceFields.toMutableList()
    override fun getInstanceFields(): Iterable<com.android.tools.smali.dexlib2.iface.Field> =
        mutableInstanceFields

    /**
     * All fields (static + instance). Returns a combined view.
     */
    override fun getFields(): Iterable<com.android.tools.smali.dexlib2.iface.Field> =
        mutableStaticFields + mutableInstanceFields

    /**
     * Direct methods (constructors, private, static), wrapped in mutable views.
     */
    val mutableDirectMethods: MutableList<MutableMethod> =
        original.directMethods.map { MutableMethod(it) }.toMutableList()
    override fun getDirectMethods(): Iterable<Method> = mutableDirectMethods.map { it.toImmutable() }

    /**
     * Virtual methods (normal instance methods), wrapped in mutable views.
     */
    val mutableVirtualMethods: MutableList<MutableMethod> =
        original.virtualMethods.map { MutableMethod(it) }.toMutableList()
    override fun getVirtualMethods(): Iterable<Method> = mutableVirtualMethods.map { it.toImmutable() }

    /**
     * All methods (direct + virtual), converted to immutable form for DEX output.
     */
    override fun getMethods(): Iterable<Method> =
        mutableDirectMethods.map { it.toImmutable() } + mutableVirtualMethods.map { it.toImmutable() }

    /**
     * Finds a mutable method by [name] in both the direct and virtual tables.
     *
     * @return The [MutableMethod] view, or `null` if no method has that name.
     */
    fun findMutableMethod(name: String): MutableMethod? =
        mutableDirectMethods.firstOrNull { it.name == name }
            ?: mutableVirtualMethods.firstOrNull { it.name == name }

    /**
     * Validates the class reference. Required by dexlib2's `Reference` interface
     * (inherited via `ClassDef` → `TypeReference`). Delegates to the original,
     * which was already validated when the DEX file was parsed.
     */
    override fun validateReference() = original.validateReference()

    // ── CharSequence members ─────────────────────────────────────
    // `ClassDef` extends `TypeReference`, which extends `CharSequence` — a type
    // reference *is* its Smali descriptor string (e.g. "Lcom/example/Foo;").
    // Delegate all three abstract members to the original class's type.

    /** Length of the Smali type descriptor string. */
    override val length: Int
        get() = original.type.length

    /** Character at [index] in the Smali type descriptor string. */
    override fun get(index: Int): Char = original.type[index]

    /** Subsequence of the Smali type descriptor string. */
    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
        original.type.subSequence(startIndex, endIndex)

    /**
     * Compares type descriptors lexicographically. Required by the `Comparable`
     * supertype of dexlib2's `ClassDef`. Delegate to the descriptor strings.
     */
    override fun compareTo(other: CharSequence): Int = original.type.compareTo(other.toString())

    // ── Identity ─────────────────────────────────────────────────
    // dexlib2 specifies that a ClassDef's identity is solely its type descriptor:
    // equality holds iff the descriptors are equal, and the hash is the
    // descriptor's hash. Delegating keeps MutableClassDef interchangeable with
    // the immutable ClassDef instances inside dexlib2's sets and maps.

    /** Returns the Smali type descriptor, per the [CharSequence] contract. */
    override fun toString(): String = original.type

    override fun equals(other: Any?): Boolean = when (other) {
        is ClassDef -> original.type == other.type
        is CharSequence -> original.type == other.toString()
        else -> false
    }

    override fun hashCode(): Int = original.type.hashCode()
}
