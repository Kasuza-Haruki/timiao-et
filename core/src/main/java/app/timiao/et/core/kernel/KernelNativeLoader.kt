package app.timiao.et.core.kernel

import android.os.Build
import java.io.File

/**
 * One-time EasyTier JNI load per process. Prefers a verified on-device override
 * under `filesDir/kernel/<abi>/`, otherwise falls back to the APK-bundled library.
 *
 * This is cold-replace only: a newly installed `.so` takes effect after process restart.
 * Never call [System.load] / [System.loadLibrary] for this library outside this object.
 */
public object KernelNativeLoader {
    public const val LIBRARY_NAME: String = "easytier_android_jni"

    public enum class Source {
        None,
        Override,
        Bundled,
    }

    @Volatile
    private var configuredFilesDir: File? = null

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var source: Source = Source.None

    /** Optional early pin of [Context.getFilesDir]; otherwise resolved at first load. */
    public fun configure(filesDir: File) {
        configuredFilesDir = filesDir
    }

    public fun loadSource(): Source = source

    public fun isLoaded(): Boolean = loaded

    /**
     * Loads the native library exactly once. Override load failures clear the bad
     * files and fall back to [System.loadLibrary]; only a total failure propagates.
     */
    @JvmStatic
    @Synchronized
    public fun ensureLoaded() {
        if (loaded) return

        val abi = KernelAbi.primaryOrNull(Build.SUPPORTED_ABIS)
        val filesDir = configuredFilesDir ?: applicationFilesDirOrNull()
        if (abi != null && filesDir != null) {
            val layout = KernelOverrideLayout(filesDir)
            val override = layout.validOverrideOrNull(abi)
            if (override != null) {
                try {
                    System.load(override.soFile.absolutePath)
                    loaded = true
                    source = Source.Override
                    return
                } catch (_: Throwable) {
                    layout.clear(abi)
                }
            }
        }

        System.loadLibrary(LIBRARY_NAME)
        loaded = true
        source = Source.Bundled
    }

    /** Test seam: reset load state between unit tests. Not for production callers. */
    internal fun resetForTests() {
        loaded = false
        source = Source.None
        configuredFilesDir = null
    }

    private fun applicationFilesDirOrNull(): File? = runCatching {
        val app = Class.forName("android.app.ActivityThread")
            .getMethod("currentApplication")
            .invoke(null) as? android.content.Context
        app?.applicationContext?.filesDir ?: app?.filesDir
    }.getOrNull()
}
