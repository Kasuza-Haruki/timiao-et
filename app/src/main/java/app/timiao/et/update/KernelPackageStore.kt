package app.timiao.et.update

import android.content.Context
import android.os.Build
import app.timiao.et.core.kernel.KernelAbi
import app.timiao.et.core.kernel.KernelNativeLoader
import app.timiao.et.core.kernel.KernelOverrideLayout
import app.timiao.et.core.kernel.KernelOverridePackage
import java.io.File

/**
 * App-private store for a downloaded EasyTier JNI `.so` (cold replace after restart).
 *
 * Layout: `context.filesDir/kernel/<abi>/libeasytier_android_jni.so` + `override.meta`.
 */
public class KernelPackageStore(
    private val layout: KernelOverrideLayout,
    private val primaryAbi: String?,
    private val bundledTagProvider: () -> String,
) {
    public constructor(context: Context) : this(
        layout = KernelOverrideLayout(context.filesDir).also {
            KernelNativeLoader.configure(context.filesDir)
        },
        primaryAbi = KernelAbi.primaryOrNull(Build.SUPPORTED_ABIS),
        bundledTagProvider = { KernelTag.read(context) },
    )

    /** Verified override for the device primary ABI, or null when absent / corrupt. */
    public fun installedOverrideOrNull(): KernelOverridePackage? {
        val abi = primaryAbi ?: return null
        return layout.validOverrideOrNull(abi)
    }

    /**
     * Installs a previously downloaded temp `.so` after sha256 verification.
     * Does not load the library into this process — call [KernelUpdateApply.scheduleRestart]
     * so the next process picks it up.
     */
    public fun installFromTemp(
        file: File,
        abi: String,
        tag: String,
        sha256: String,
    ): KernelOverridePackage? = layout.installFromTemp(file, abi, tag, sha256)

    /** Removes the override for [abi], or every ABI when [abi] is null. */
    public fun clearOverride(abi: String? = primaryAbi) {
        layout.clear(abi)
    }

    /** Override tag when installed and valid; otherwise the APK-bundled [KernelTag]. */
    public fun activeTag(): String =
        installedOverrideOrNull()?.tag ?: bundledTagProvider()

    public fun primaryAbiOrNull(): String? = primaryAbi
}
