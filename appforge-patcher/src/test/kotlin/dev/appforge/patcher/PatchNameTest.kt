package dev.appforge.patcher

import dev.appforge.patcher.patch.Patch
import dev.appforge.patcher.patch.PatchMetadata
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * Regression test for reading patch metadata.
 *
 * The previous implementation used `patch::class.annotations`, which throws
 * `KotlinReflectionNotSupportedError` on Android (no kotlin-reflect). The test
 * classpath has no kotlin-reflect either, so this test fails the same way.
 */
class PatchNameTest {

    @PatchMetadata(name = "Friendly Name", description = "test")
    class NamedPatch : Patch {
        override fun execute() = Unit
    }

    class UnnamedPatch : Patch {
        override fun execute() = Unit
    }

    @Test
    fun `uses the metadata name when present`() {
        assertEquals("Friendly Name", Patcher.getPatchName(NamedPatch()))
    }

    @Test
    fun `falls back to the simple class name`() {
        assertEquals("UnnamedPatch", Patcher.getPatchName(UnnamedPatch()))
    }
}
