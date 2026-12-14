package dev.appforge.patches.youtube.ad

import dev.appforge.patcher.bytecode.BytecodeContext
import org.junit.jupiter.api.Test
import java.io.File
import java.util.zip.ZipFile

/** Temporary experiment: neutralize the ad-slot handler in the current clone. */
class AdsTmpTest {
    @Test
    fun `disable ad slot handler`() {
        val apk = File(System.getProperty("java.io.tmpdir"), "sigcheck/latest-patched.apk")
        if (!apk.exists()) return
        val work = File(System.getProperty("java.io.tmpdir"), "ads-work")
        work.deleteRecursively()
        val inDir = File(work, "in").apply { mkdirs() }
        ZipFile(apk).use { zip ->
            zip.entries().asSequence().filter { it.name.endsWith(".dex") }.forEach { entry ->
                File(inDir, entry.name).outputStream().use { out ->
                    zip.getInputStream(entry).use { it.copyTo(out) }
                }
            }
        }
        val context = BytecodeContext(
            inDir.listFiles { f -> f.extension == "dex" }!!.sortedBy { it.name }
        )
        val patch = HideAdsPatch(setOf(AD_OPTION_VIDEO))
        patch.context = context
        patch.execute()
        println("ADS PATCHED")
        val outDir = File(work, "out").apply { mkdirs() }
        context.writeDexFiles(outDir)
    }
}