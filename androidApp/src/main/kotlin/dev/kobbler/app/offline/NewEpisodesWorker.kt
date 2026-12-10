package dev.kobbler.app.offline

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.kobbler.app.platform.Settings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Carries downloads on while the app is closed: new episodes of followed shows, and a queue
 * a lost connection left unfinished.
 */
class NewEpisodesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Settings.init(applicationContext)
        val engine = Offline.engine ?: return Result.success()
        if (engine.store.index.value.subscriptions.isEmpty() && engine.store.index.value.items.isEmpty()) return Result.success()
        if (!engine.attachStoredProfile()) return Result.success()
        // What the process last knew may be from before the network came back.
        engine.reachability.check()
        engine.maintenance.runOnce()
        when (engine.backgroundRun(graceMs = 0).first()) {
            BackgroundRun.Done -> return Result.success()
            BackgroundRun.AwaitNetwork -> return Result.retry()
            BackgroundRun.Run -> Unit
        }
        ensureDownloadChannel(applicationContext)
        // From the background Android may refuse the foreground promotion; a plain worker still
        // gets its ten minutes, and a retry picks up what is left.
        val promoted = runCatching { setForeground(foregroundInfo()) }.isSuccess
        val ended = withTimeoutOrNull(if (promoted) MaxRunMs else PlainRunMs) { engine.backgroundRun().first { it != BackgroundRun.Run } }
        return if (ended == BackgroundRun.Done) Result.success() else Result.retry()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo()

    private fun foregroundInfo(): ForegroundInfo {
        val engine = Offline.engine
        val notification = downloadNotification(applicationContext, engine?.store?.index?.value, engine?.downloader?.active?.value)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(DownloadNotificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(DownloadNotificationId, notification)
        }
    }

    companion object {
        private const val WorkName = "offline-new-episodes"
        private const val ResumeName = "offline-resume"
        private const val MaxRunMs = 4 * 60 * 60 * 1000L
        private const val PlainRunMs = 9 * 60 * 1000L

        fun schedule(context: Context) {
            val app = context.applicationContext
            BackgroundDownloads.onPolicyChanged = { enqueue(app, ExistingPeriodicWorkPolicy.UPDATE) }
            enqueue(app, ExistingPeriodicWorkPolicy.KEEP)
        }

        /** The queue outlived the connection: carry on once there is a network again, app open or not. */
        fun resumeOnNetwork(context: Context) {
            val request = OneTimeWorkRequestBuilder<NewEpisodesWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(ResumeName, ExistingWorkPolicy.KEEP, request)
        }

        private fun enqueue(context: Context, policy: ExistingPeriodicWorkPolicy) {
            val network = if (BackgroundDownloads.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val request = PeriodicWorkRequestBuilder<NewEpisodesWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WorkName, policy, request)
        }
    }
}
