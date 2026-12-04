package dev.appforge.patcher

import dev.appforge.patcher.patch.Patch
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class PatchPlannerTest {

    @PatchMetadata(name = "Base")
    class BasePatch : Patch {
        override fun execute() = Unit
    }

    @PatchMetadata(name = "Middle", dependencies = [BasePatch::class])
    class MiddlePatch : Patch {
        override fun execute() = Unit
    }

    @PatchMetadata(name = "Top", dependencies = [MiddlePatch::class])
    class TopPatch : Patch {
        override fun execute() = Unit
    }

    @PatchMetadata(name = "CycleA", dependencies = [CycleB::class])
    class CycleA : Patch {
        override fun execute() = Unit
    }

    @PatchMetadata(name = "CycleB", dependencies = [CycleA::class])
    class CycleB : Patch {
        override fun execute() = Unit
    }

    @Test
    fun `orders transitive dependencies before dependents`() {
        val ordered = PatchPlanner.plan(listOf(TopPatch()))

        assertEquals(
            listOf(BasePatch::class.java, MiddlePatch::class.java, TopPatch::class.java),
            ordered.map { it.javaClass }
        )
    }

    @Test
    fun `auto-includes dependencies that were not requested`() {
        val ordered = PatchPlanner.plan(listOf(MiddlePatch()))

        assertEquals(
            listOf(BasePatch::class.java, MiddlePatch::class.java),
            ordered.map { it.javaClass }
        )
    }

    @Test
    fun `keeps the caller's instance when it was requested`() {
        val top = TopPatch()

        val ordered = PatchPlanner.plan(listOf(top))

        assertSame(top, ordered.last())
    }

    @Test
    fun `rejects circular dependencies with a descriptive error`() {
        val error = assertFailsWith<PatchException> {
            PatchPlanner.plan(listOf(CycleA()))
        }

        assertEquals(true, error.message!!.contains("Circular patch dependency"))
    }
}
