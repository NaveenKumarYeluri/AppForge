package dev.appforge.patcher.apk

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertTrue

/**
 * Guards the keystore generation path.
 *
 * A property initialisation-order bug previously left the key alias `null`
 * during generation, which only crashed at runtime. Generating and saving a
 * keystore here catches that on the JVM before it reaches a device.
 */
class ApkSignerTest {

    @Test
    fun `generates and persists a debug keystore`() {
        val signer = ApkSigner()

        val file = File.createTempFile("appforge-keystore", ".p12")
        try {
            signer.saveKeystore(file)

            assertTrue(file.length() > 0, "keystore should not be empty")
        } finally {
            file.delete()
        }
    }

    @Test
    fun `reloads a saved keystore`() {
        val source = File.createTempFile("appforge-keystore", ".p12")
        try {
            ApkSigner().saveKeystore(source)

            // Constructing from the saved keystore exercises loadKeystore + alias.
            ApkSigner(keystorePath = source)
        } finally {
            source.delete()
        }
    }
}
