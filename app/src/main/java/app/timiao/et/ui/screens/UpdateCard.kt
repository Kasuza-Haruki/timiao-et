package app.timiao.et.ui.screens

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.timiao.et.BuildConfig
import app.timiao.et.R
import app.timiao.et.ui.components.GlassLevel
import app.timiao.et.ui.components.PillButton
import app.timiao.et.ui.components.glass
import app.timiao.et.ui.data.AppSettings
import app.timiao.et.ui.theme.LocalGlassColors
import app.timiao.et.ui.theme.TimiaoTheme
import app.timiao.et.update.ApkUpdater
import app.timiao.et.update.KernelPackageStore
import app.timiao.et.update.KernelUpdateApply
import app.timiao.et.update.KernelUpdater
import app.timiao.et.update.UpdateChecker
import app.timiao.et.update.UpdateResult
import kotlinx.coroutines.launch

/**
 * App + kernel update card. App APK installs via the system installer.
 * Kernel packages download from Timiao stable Releases, verify sha256, then
 * cold-restart (never hot-swap while VPN is running).
 */
@Composable
fun UpdateCard(
    modifier: Modifier = Modifier,
    currentVersion: String? = null,
    currentKernel: String? = null,
) {
    val context = LocalContext.current
    val kernelStore = remember(context) { KernelPackageStore(context) }
    val version = currentVersion ?: BuildConfig.VERSION_NAME
    val kernel = currentKernel ?: kernelStore.activeTag()
    val abi = remember(kernelStore) { kernelStore.primaryAbiOrNull() }
    val checker = remember { UpdateChecker() }
    val updater = remember { ApkUpdater() }
    val kernelUpdater = remember { KernelUpdater() }
    val scope = rememberCoroutineScope()

    var appResult by remember { mutableStateOf<UpdateResult?>(null) }
    var kernelResult by remember { mutableStateOf<UpdateResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadingKernel by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(-1f) }
    var pendingApkUrl by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val url = pendingApkUrl
        pendingApkUrl = null
        if (url != null && updater.canRequestInstall(context)) {
            scope.launch {
                runDownloadAndInstall(
                    context = context,
                    updater = updater,
                    apkUrl = url,
                    setDownloading = { downloading = it },
                    setProgress = { downloadProgress = it },
                )
            }
        }
    }

    val refresh: suspend () -> Unit = {
        if (!loading && !downloading && !downloadingKernel) {
            loading = true
            try {
                val active = kernelStore.activeTag()
                appResult = checker.checkApp(version)
                val timiaoKernel = checker.checkKernel(active, abi)
                // Prefer Timiao-patched installable packages; fall back to EasyTier
                // upstream tag as informational only (no download URL).
                kernelResult = when {
                    timiaoKernel is UpdateResult.Available &&
                        !timiaoKernel.kernelUrl.isNullOrBlank() -> timiaoKernel
                    else -> {
                        val upstream = checker.checkUpstreamKernel(active)
                        if (upstream is UpdateResult.Available) upstream else timiaoKernel
                    }
                }
            } finally {
                loading = false
            }
        }
    }

    val startUpdate: (String) -> Unit = { apkUrl ->
        if (!downloading && !downloadingKernel) {
            scope.launch {
                if (!updater.canRequestInstall(context)) {
                    pendingApkUrl = apkUrl
                    Toast.makeText(
                        context,
                        context.getString(R.string.update_need_install_permission),
                        Toast.LENGTH_LONG,
                    ).show()
                    permissionLauncher.launch(updater.installPermissionSettingsIntent(context))
                    return@launch
                }
                runDownloadAndInstall(
                    context = context,
                    updater = updater,
                    apkUrl = apkUrl,
                    setDownloading = { downloading = it },
                    setProgress = { downloadProgress = it },
                )
            }
        }
    }

    val startKernelUpdate: () -> Unit = {
        val available = kernelResult as? UpdateResult.Available
        val soUrl = available?.kernelUrl
        val sha = available?.kernelSha256
        val kernelAbi = available?.kernelAbi
        val tag = available?.latest
        if (
            soUrl != null &&
            sha != null &&
            kernelAbi != null &&
            tag != null &&
            !downloading &&
            !downloadingKernel
        ) {
            scope.launch {
                runKernelDownloadAndInstall(
                    context = context,
                    kernelUpdater = kernelUpdater,
                    store = kernelStore,
                    soUrl = soUrl,
                    abi = kernelAbi,
                    tag = tag,
                    sha256 = sha,
                    setDownloading = { downloadingKernel = it },
                    setProgress = { downloadProgress = it },
                )
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(version, kernel) { refresh() }

    UpdateCardContent(
        appResult = appResult,
        kernelResult = kernelResult,
        currentVersion = version,
        currentKernel = kernel,
        loading = loading,
        downloading = downloading || downloadingKernel,
        downloadingKernel = downloadingKernel,
        downloadProgress = downloadProgress.takeIf { it >= 0f },
        onRefresh = { scope.launch { refresh() } },
        onUpdate = startUpdate,
        onKernelUpdate = startKernelUpdate,
        modifier = modifier,
    )
}

private suspend fun runDownloadAndInstall(
    context: android.content.Context,
    updater: ApkUpdater,
    apkUrl: String,
    setDownloading: (Boolean) -> Unit,
    setProgress: (Float) -> Unit,
) {
    setDownloading(true)
    setProgress(0f)
    try {
        when (
            val outcome = updater.downloadUpdate(context, apkUrl) { progress ->
                setProgress(progress ?: -1f)
            }
        ) {
            is ApkUpdater.Outcome.Downloaded -> {
                if (!updater.install(context, outcome.file)) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.update_install_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
            ApkUpdater.Outcome.NeedInstallPermission -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.update_need_install_permission),
                    Toast.LENGTH_LONG,
                ).show()
            }
            is ApkUpdater.Outcome.Failed -> {
                Toast.makeText(context, context.getString(outcome.messageRes), Toast.LENGTH_LONG).show()
            }
        }
    } finally {
        setDownloading(false)
        setProgress(-1f)
    }
}

private suspend fun runKernelDownloadAndInstall(
    context: android.content.Context,
    kernelUpdater: KernelUpdater,
    store: KernelPackageStore,
    soUrl: String,
    abi: String,
    tag: String,
    sha256: String,
    setDownloading: (Boolean) -> Unit,
    setProgress: (Float) -> Unit,
) {
    setDownloading(true)
    setProgress(0f)
    try {
        when (
            val outcome = kernelUpdater.downloadAndInstall(
                context = context,
                soUrl = soUrl,
                abi = abi,
                tag = tag,
                sha256 = sha256,
                store = store,
                onProgress = { progress -> setProgress(progress ?: -1f) },
            )
        ) {
            is KernelUpdater.Outcome.Installed -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.update_kernel_restarting),
                    Toast.LENGTH_LONG,
                ).show()
                KernelUpdateApply.scheduleRestart(context)
            }
            is KernelUpdater.Outcome.Failed -> {
                Toast.makeText(context, context.getString(outcome.messageRes), Toast.LENGTH_LONG).show()
            }
        }
    } finally {
        setDownloading(false)
        setProgress(-1f)
    }
}

@Composable
internal fun UpdateCardContent(
    appResult: UpdateResult?,
    kernelResult: UpdateResult?,
    currentVersion: String,
    currentKernel: String,
    loading: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    downloading: Boolean = false,
    downloadingKernel: Boolean = false,
    downloadProgress: Float? = null,
    onUpdate: (apkUrl: String) -> Unit = {},
    onKernelUpdate: () -> Unit = {},
) {
    val g = LocalGlassColors.current
    val app = summaryOf(appResult, loading, isKernel = false)
    val kernelSummary = summaryOf(kernelResult, loading, isKernel = true)
    val apkUrl = (appResult as? UpdateResult.Available)?.apkUrl?.takeIf { it.isNotBlank() }
    val kernelAvailable = (kernelResult as? UpdateResult.Available)
        ?.takeIf { !it.kernelUrl.isNullOrBlank() && !it.kernelSha256.isNullOrBlank() }
    val busy = loading || downloading

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(22.dp), GlassLevel.Regular)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        UpdateRow(
            title = stringResource(R.string.update_app_title),
            current = stringResource(R.string.update_current, versionLabel(currentVersion)),
            summary = app,
        )
        Spacer(Modifier.height(10.dp))
        UpdateRow(
            title = stringResource(R.string.update_kernel_title),
            current = stringResource(R.string.update_current, versionLabel(currentKernel)),
            summary = kernelSummary,
        )
        Spacer(Modifier.height(10.dp))
        // Full-width hint avoids a squeezed side-by-side line that orphans 1–2 chars.
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(15.dp),
                tint = g.muted,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(
                    when {
                        downloadingKernel -> R.string.update_downloading_kernel
                        downloading -> R.string.update_downloading
                        loading -> R.string.update_fetching
                        else -> R.string.update_hint
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = g.muted,
                modifier = Modifier.weight(1f),
            )
        }
        if (downloading) {
            Spacer(Modifier.height(8.dp))
            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (apkUrl != null) {
                PillButton(
                    text = stringResource(
                        if (downloading && !downloadingKernel) {
                            R.string.update_downloading_short
                        } else {
                            R.string.update_now
                        },
                    ),
                    onClick = { onUpdate(apkUrl) },
                    enabled = !busy,
                )
                Spacer(Modifier.width(8.dp))
            }
            if (kernelAvailable != null) {
                PillButton(
                    text = stringResource(
                        if (downloadingKernel) {
                            R.string.update_downloading_short
                        } else {
                            R.string.update_kernel_now
                        },
                    ),
                    onClick = onKernelUpdate,
                    enabled = !busy,
                )
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.weight(1f))
            PillButton(
                text = stringResource(if (loading) R.string.update_checking else R.string.update_check),
                onClick = onRefresh,
                enabled = !busy,
                secondary = true,
            )
        }
    }
}

@Composable
private fun UpdateRow(
    title: String,
    current: String,
    summary: UpdateSummary,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = summary.status,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = summary.color,
                textAlign = TextAlign.End,
            )
        }
        Text(
            text = current,
            style = MaterialTheme.typography.labelSmall,
            color = LocalGlassColors.current.muted,
        )
        summary.detail?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (summary.color == MaterialTheme.colorScheme.primary) {
                    MaterialTheme.colorScheme.primary
                } else {
                    LocalGlassColors.current.muted
                },
            )
        }
    }
}

private data class UpdateSummary(
    val status: String,
    val detail: String?,
    val color: Color,
)

@Composable
private fun summaryOf(result: UpdateResult?, loading: Boolean, isKernel: Boolean): UpdateSummary {
    val g = LocalGlassColors.current
    val primary = MaterialTheme.colorScheme.primary
    return when (result) {
        null -> UpdateSummary(
            status = stringResource(if (loading) R.string.update_checking else R.string.update_not_checked),
            detail = null,
            color = g.muted,
        )
        is UpdateResult.Available -> UpdateSummary(
            status = stringResource(R.string.update_available),
            detail = if (isKernel) {
                if (!result.kernelUrl.isNullOrBlank()) {
                    stringResource(R.string.update_kernel_available, result.latest)
                } else {
                    stringResource(R.string.update_kernel_upstream, result.latest)
                }
            } else if (!result.apkUrl.isNullOrBlank()) {
                stringResource(R.string.update_app_available_install, result.latest)
            } else {
                stringResource(R.string.update_app_available, result.latest)
            },
            color = primary,
        )
        is UpdateResult.UpToDate -> UpdateSummary(
            status = stringResource(R.string.update_latest),
            detail = null,
            color = g.good,
        )
        UpdateResult.Unknown -> UpdateSummary(
            status = stringResource(R.string.update_unknown),
            detail = null,
            color = g.muted,
        )
    }
}

private fun versionLabel(value: String): String =
    if (value.startsWith("v", ignoreCase = true)) value else "v$value"

@Preview(showBackground = true, widthDp = 390)
@Preview(
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun UpdateCardPreview() {
    TimiaoTheme(AppSettings()) {
        Box(
            Modifier
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        ) {
            UpdateCardContent(
                appResult = UpdateResult.Available(
                    latest = "0.2.0",
                    apkUrl = "https://github.com/example/timiao-et.apk",
                ),
                kernelResult = UpdateResult.Available(
                    latest = "1.1.0",
                    kernelUrl = "https://github.com/Kasuza-Haruki/timiao-et/releases/download/v1.1.0/timiao-kernel-v1.1.0-arm64-v8a.so",
                    kernelSha256 = "a".repeat(64),
                    kernelAbi = "arm64-v8a",
                ),
                currentVersion = "0.1.0",
                currentKernel = "v2.7.1",
                loading = false,
                onRefresh = {},
            )
        }
    }
}
