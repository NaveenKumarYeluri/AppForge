package dev.appforge.patches.youtube.spoof

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Guards the playback version-spoof registration and its version choices. */
class SpoofAppVersionOptionsTest {

    @Test
    fun `manager sees the supported target versions`() {
        val spoof = YouTubePatches.patchDescriptions.first { it.name == "Spoof app version" }

        assertFalse(spoof.defaultEnabled)
        assertEquals("options", spoof.factoryKind)
        assertEquals(
            listOf(
                SpoofAppVersionPatch.OPTION_19_01_34,
                SpoofAppVersionPatch.OPTION_19_26_42,
                SpoofAppVersionPatch.OPTION_19_33_37,
                SpoofAppVersionPatch.OPTION_20_40_45
            ),
            spoof.options.map { it.id }
        )
        assertEquals(
            listOf(SpoofAppVersionPatch.OPTION_20_40_45),
            spoof.options.filter { it.defaultEnabled }.map { it.id }
        )
    }

    @Test
    fun `default patch uses the recommended target`() {
        val spoof = YouTubePatches.patchDescriptions.first { it.name == "Spoof app version" }
        val defaultOptions = spoof.options.filter { it.defaultEnabled }.map { it.id }.toSet()

        assertEquals(setOf(SpoofAppVersionPatch.OPTION_20_40_45), defaultOptions)
    }
}
