package app.timiao.et.update

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.timiao.et.service.TimiaoVpnService

/**
 * Applies a cold kernel replace: stop VPN, then exit the process so the next launch
 * loads the installed override via [app.timiao.et.core.kernel.KernelNativeLoader].
 *
 * Not a hot-swap — never load a new `.so` while VPN / EasyTierJNI is already active.
 */
public object KernelUpdateApply {
    /** Delay so [TimiaoVpnService.ACTION_STOP] can be delivered before the process dies. */
    private const val EXIT_DELAY_MS: Long = 400L

    /**
     * Stops VPN (best-effort) and exits this process with code 0.
     * UI / download agent should call this only after [KernelPackageStore.installFromTemp]
     * succeeds and the user confirms restart.
     */
    @JvmStatic
    public fun scheduleRestart(context: Context) {
        val appCtx = context.applicationContext
        runCatching { TimiaoVpnService.stop(appCtx) }
        Handler(Looper.getMainLooper()).postDelayed({
            Runtime.getRuntime().exit(0)
        }, EXIT_DELAY_MS)
    }
}
