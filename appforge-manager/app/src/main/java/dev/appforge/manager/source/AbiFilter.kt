package dev.appforge.manager.source

/**
 * Extraction filter that keeps native libraries for a single ABI.
 *
 * A universal YouTube APK ships `lib/` for arm64-v8a, armeabi-v7a, x86 and x86_64
 * — around 286 MB in total, while the device only ever loads one set. Dropping
 * the rest cuts the extraction size, the final APK size and the time spent
 * copying files, which matters a lot on phones with limited storage.
 *
 * The filter is a pure function so it can be unit tested.
 */
object AbiFilter {

    /**
     * @param primaryAbi The device's preferred ABI (usually `Build.SUPPORTED_ABIS[0]`).
     * @return A filter, or `null` when the ABI is unknown (keep everything).
     */
    fun forPrimaryAbi(primaryAbi: String?): ((String) -> Boolean)? {
        if (primaryAbi.isNullOrBlank()) return null

        return { entryName ->
            if (!entryName.startsWith("lib/")) {
                true
            } else {
                val abi = entryName.removePrefix("lib/").substringBefore('/')
                // Keep the "lib/" directory marker and the chosen ABI only.
                abi.isEmpty() || abi == primaryAbi
            }
        }
    }
}
