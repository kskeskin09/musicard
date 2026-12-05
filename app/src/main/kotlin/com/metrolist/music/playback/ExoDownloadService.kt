/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.metrolist.music.R
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject


@AndroidEntryPoint
class ExoDownloadService : DownloadService(
    NOTIFICATION_ID,
    1000L,
    CHANNEL_ID,
    R.string.downloading,
    0
) {
    @Inject
    lateinit var downloadUtil: DownloadUtil

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == REMOVE_ALL_PENDING_DOWNLOADS) {
            downloadManager.currentDownloads.forEach { download ->
                downloadManager.removeDownload(download.request.id)
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun getDownloadManager() = downloadUtil.downloadManager

    override fun getScheduler(): Scheduler = PlatformScheduler(this, JOB_ID)

    /** Whether this service instance is already a foreground service. */
    private var isForeground = false

    /** Whether the system refused to make this service a foreground service. */
    private var foregroundRefused = false

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int
    ): Notification {
        val notification = buildNotification(downloads, notMetRequirements)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isForeground && !foregroundRefused) {
            // Since Android 12 an app in the background may not move a service to the foreground.
            // Media3 would call startForeground() right after this method and crash the app, so try it
            // here first, where the refusal can be caught. Calling it again later is allowed.
            try {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                isForeground = true
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Timber.tag(TAG).w(e, "Not allowed to start foreground; downloading without a foreground service")
                foregroundRefused = markNotificationShown()
            }
        }
        return notification
    }

    override fun onDestroy() {
        super.onDestroy()
        // Without a foreground service the notification is not removed with the service.
        if (foregroundRefused) {
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }

    /**
     * Tells Media3 that the notification is already shown, so it only updates it through
     * NotificationManager and does not call startForeground(). The fields are kept in proguard-rules.pro.
     */
    private fun markNotificationShown(): Boolean =
        runCatching {
            val updaterField = DownloadService::class.java.getDeclaredField("foregroundNotificationUpdater")
            updaterField.isAccessible = true
            val updater = updaterField.get(this) ?: return@runCatching false
            val shownField = updater.javaClass.getDeclaredField("notificationDisplayed")
            shownField.isAccessible = true
            shownField.setBoolean(updater, true)
            true
        }.onFailure { Timber.tag(TAG).e(it, "Could not update the download notification state") }
            .getOrDefault(false)

    private fun buildNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int
    ): Notification {
        val progressNotification =
            downloadUtil.downloadNotificationHelper.buildProgressNotification(
                this,
                R.drawable.download,
                null,
                if (downloads.size == 1) {
                    Util.fromUtf8Bytes(downloads[0].request.data)
                } else {
                    resources.getQuantityString(R.plurals.n_song, downloads.size, downloads.size)
                },
                downloads,
                notMetRequirements
            )

        val cancelAction =
            Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.close),
                getString(android.R.string.cancel),
                PendingIntent.getService(
                    this,
                    0,
                    Intent(this, ExoDownloadService::class.java).setAction(
                        REMOVE_ALL_PENDING_DOWNLOADS
                    ),
                    PendingIntent.FLAG_IMMUTABLE
                )
            ).build()

        return Notification.Builder.recoverBuilder(this, progressNotification)
            .setActions(cancelAction)
            .build()
    }

    companion object {
        private const val TAG = "ExoDownloadService"
        const val CHANNEL_ID = "download"
        const val NOTIFICATION_ID = 1
        const val JOB_ID = 1
        const val REMOVE_ALL_PENDING_DOWNLOADS = "REMOVE_ALL_PENDING_DOWNLOADS"
    }
}
