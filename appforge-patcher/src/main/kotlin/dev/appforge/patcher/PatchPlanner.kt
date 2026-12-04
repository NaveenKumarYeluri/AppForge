package dev.appforge.patcher

import dev.appforge.patcher.patch.Patch
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata

/**
 * Orders a set of patches so that **dependencies always run first**.
 *
 * `@PatchMetadata.dependencies` has always been part of the public API, but the
 * patcher previously ignored it. This planner closes that gap:
 *
 * - dependencies that were not requested are **instantiated and included**,
 * - the output is topologically sorted (dependencies before dependents),
 * - requested order is preserved among independent patches,
 * - dependency cycles are rejected with a descriptive error.
 *
 * Example:
 * ```kotlin
 * @PatchMetadata(name = "Download", dependencies = [BackgroundPlayPatch::class])
 * class DownloadPatch : BytecodePatch()
 *
 * PatchPlanner.plan(listOf(DownloadPatch()))  // → [BackgroundPlayPatch, DownloadPatch]
 * ```
 */
object PatchPlanner {

    /**
     * Resolves the dependency closure of [requested] and returns execution order.
     *
     * @throws PatchException if a dependency cannot be instantiated or a cycle exists.
     */
    fun plan(requested: List<Patch>): List<Patch> {
        // Instances keyed by concrete class. `putIfAbsent` keeps the caller's instance.
        val byClass = LinkedHashMap<Class<*>, Patch>()
        requested.forEach { byClass.putIfAbsent(it.javaClass, it) }

        // Expand the closure breadth-first so newly discovered dependencies are
        // themselves inspected for further dependencies.
        val queue = ArrayDeque<Class<*>>(requested.map { it.javaClass })
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (dependency in dependenciesOf(current)) {
                if (dependency !in byClass) {
                    byClass[dependency] = instantiate(dependency)
                    queue.addLast(dependency)
                }
            }
        }

        // Direct dependencies restricted to classes we actually have.
        val edges: Map<Class<*>, List<Class<*>>> = byClass.keys.associateWith { cls ->
            dependenciesOf(cls).filter { it in byClass }.distinct()
        }

        val ordered = mutableListOf<Patch>()
        val visited = mutableSetOf<Class<*>>()
        val onStack = LinkedHashSet<Class<*>>()

        // Depth-first post-order: dependencies are appended before their dependent.
        fun visit(cls: Class<*>) {
            if (cls in visited) return
            if (!onStack.add(cls)) {
                val chain = onStack.joinToString(" → ") { it.simpleName }
                throw PatchException("Circular patch dependency detected: $chain → ${cls.simpleName}")
            }
            edges[cls].orEmpty().forEach { visit(it) }
            onStack.remove(cls)
            visited.add(cls)
            ordered.add(byClass.getValue(cls))
        }

        byClass.keys.forEach { visit(it) }
        return ordered
    }

    private fun dependenciesOf(cls: Class<*>): List<Class<*>> =
        cls.getAnnotation(PatchMetadata::class.java)?.dependencies?.map { it.java } ?: emptyList()

    private fun instantiate(cls: Class<*>): Patch = try {
        cls.getDeclaredConstructor().newInstance() as Patch
    } catch (e: Exception) {
        throw PatchException(
            "Cannot instantiate dependency patch '${cls.simpleName}'. " +
                "Patches used in @PatchMetadata.dependencies must have a public no-arg constructor.",
            e
        )
    }
}
