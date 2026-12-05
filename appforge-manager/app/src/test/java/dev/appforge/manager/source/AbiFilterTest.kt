package dev.appforge.manager.source

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AbiFilterTest {

    private val filter = AbiFilter.forPrimaryAbi("arm64-v8a")!!

    @Test
    fun `keeps libraries for the primary ABI`() {
        assertTrue(filter("lib/arm64-v8a/libcronet.so"))
    }

    @Test
    fun `drops libraries for other ABIs`() {
        assertFalse(filter("lib/armeabi-v7a/libcronet.so"))
        assertFalse(filter("lib/x86/libcronet.so"))
        assertFalse(filter("lib/x86_64/libcronet.so"))
    }

    @Test
    fun `keeps non-library entries`() {
        assertTrue(filter("classes.dex"))
        assertTrue(filter("resources.arsc"))
        assertTrue(filter("res/drawable/icon.png"))
        assertTrue(filter("lib/"))
    }

    @Test
    fun `returns no filter when the ABI is unknown`() {
        assertNull(AbiFilter.forPrimaryAbi(null))
        assertNull(AbiFilter.forPrimaryAbi(""))
    }
}
