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
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.DexFile
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore
import com.android.tools.smali.dexlib2.writer.pool.DexPool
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
class BytecodeContext(dexFiles: List<File>) {

    // ── Constants ─────────────────────────────────────────────────────────────

    companion object {
        /**
         * Maximum number of method references allowed in a single DEX file.
         * The Dalvik/ART specification limits a DEX file to 65 536 method IDs.
         * When we exceed this, we must split into multiple DEX files (multi-dex).
         */
        private const val MAX_METHOD_REFS_PER_DEX = 65536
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

            // Add every class from this DEX file to our merged list.
            for (classDef in loaded.classes) {
                classes.add(classDef)
                // Populate the fast-lookup index at the same time.
                classIndex[classDef.type] = classDef
            }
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

        return mutable
    }

    // ── Serialisation ─────────────────────────────────────────────────────────

    /**
     * Writes all classes back to DEX files in [outputDir].
     *
     * If the total number of method references exceeds [MAX_METHOD_REFS_PER_DEX]
     * (65 536), the classes are automatically split across multiple DEX files
     * (`classes.dex`, `classes2.dex`, `classes3.dex`, …). This is the standard
     * Android **multi-dex** approach.
     *
     * ### How the split works
     * We fill a [DexPool] until it approaches the method-reference limit, then flush
     * it to a file and start a new pool. This is a simplified heuristic — the Android
     * build tools use a more sophisticated algorithm, but this works for patching.
     *
     * @param outputDir Directory where DEX files are written. Created if it doesn't exist.
     * @return List of [File]s written (e.g., `[classes.dex, classes2.dex]`).
     */
    fun writeDexFiles(outputDir: File): List<File> {
        // Ensure the output directory exists.
        outputDir.mkdirs()

        val writtenFiles = mutableListOf<File>()

        // We use a simple strategy: try to fit all classes into one DEX first.
        // If the DexPool reports too many method references, we split.
        var dexIndex = 1           // 1 → "classes.dex", 2 → "classes2.dex", …
        var currentPool = DexPool(Opcodes.getDefault())
        var methodCount = 0        // rough estimate of method references in current pool

        for (classDef in classes) {
            // Estimate the method references this class contributes.
            // Each method definition is at least one method reference, and method
            // bodies may reference additional methods (invoke-* instructions).
            // For simplicity, we count defined methods as a lower-bound proxy.
            val classMethodCount = classDef.methods.count()

            // Check if adding this class would push us over the limit.
            if (methodCount + classMethodCount > MAX_METHOD_REFS_PER_DEX && methodCount > 0) {
                // Flush the current pool to a file and start a new one.
                val dexFile = writeDexPool(currentPool, outputDir, dexIndex)
                writtenFiles.add(dexFile)
                dexIndex++
                currentPool = DexPool(Opcodes.getDefault())
                methodCount = 0
            }

            // Intern (add) the class into the current pool.
            currentPool.internClass(classDef)
            methodCount += classMethodCount
        }

        // Flush any remaining classes in the last pool.
        if (methodCount > 0 || writtenFiles.isEmpty()) {
            val dexFile = writeDexPool(currentPool, outputDir, dexIndex)
            writtenFiles.add(dexFile)
        }

        return writtenFiles
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Writes a single [DexPool] to a file within [outputDir].
     *
     * @param pool     The populated DexPool to serialise.
     * @param outputDir Target directory.
     * @param index    1-based index: 1 → `classes.dex`, 2 → `classes2.dex`, etc.
     * @return The written [File].
     */
    private fun writeDexPool(pool: DexPool, outputDir: File, index: Int): File {
        // Android convention: the first DEX is "classes.dex", subsequent ones are
        // "classes2.dex", "classes3.dex", etc.
        val fileName = if (index == 1) "classes.dex" else "classes$index.dex"
        val outputFile = File(outputDir, fileName)

        // DexPool.writeTo expects a DataStore. MemoryDataStore buffers in memory,
        // which is fine for the sizes we deal with (a few MB per DEX).
        val dataStore = MemoryDataStore()
        pool.writeTo(dataStore)

        // Write the in-memory buffer to disk.
        outputFile.writeBytes(dataStore.data)

        return outputFile
    }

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
