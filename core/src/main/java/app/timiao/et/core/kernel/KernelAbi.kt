package app.timiao.et.core.kernel

/**
 * ABI names the Timiao APK ships. Primary device ABI is mapped onto this set;
 * anything else is unsupported for on-device kernel overrides.
 */
public object KernelAbi {
    public const val ARM64_V8A: String = "arm64-v8a"
    public const val X86_64: String = "x86_64"

    public val SUPPORTED: Set<String> = setOf(ARM64_V8A, X86_64)

    public fun isSupported(abi: String): Boolean = abi in SUPPORTED

    /**
     * Maps [Build.SUPPORTED_ABIS]-style strings to a shipped ABI folder name.
     * Uses the first entry only (cold-replace loads one library per process).
     */
    public fun primaryOrNull(supportedAbis: Array<out String>?): String? {
        val primary = supportedAbis?.firstOrNull()?.trim().orEmpty()
        if (primary.isEmpty()) return null
        return when {
            primary == ARM64_V8A || primary.contains("arm64", ignoreCase = true) -> ARM64_V8A
            primary == X86_64 || primary.contains("x86_64", ignoreCase = true) -> X86_64
            else -> null
        }
    }
}
