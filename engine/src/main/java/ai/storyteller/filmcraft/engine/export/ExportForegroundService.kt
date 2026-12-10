package ai.storyteller.filmcraft.engine.export

import ai.storyteller.filmcraft.core.model.ExportConfig
import ai.storyteller.filmcraft.engine.media.CompositionBuilder
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

@AndroidEntryPoint
class ExportForegroundService : Service() {

    @Inject lateinit var exportController: ExportController
    @Inject lateinit var compositionBuilder: CompositionBuilder

    private val mainHandler = Handler(Looper.getMainLooper())
    private var transformer: Transformer? = null
    private var progressRunnable: Runnable? = null
    private var startTimeMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                cancelActive()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val notif = buildProgressNotification(0, "Preparing export…")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
                } else {
                    startForeground(NOTIF_ID, notif)
                }
                runExport()
            }
        }
        return START_NOT_STICKY
    }

    @OptIn(UnstableApi::class)
    private fun runExport() {
        val project = exportController.pendingProject
        val config = exportController.pendingConfig
        if (project == null || config == null) {
            exportController.updateState(ExportJobState.Failed("No project queued for export."))
            stopSelf()
            return
        }

        val sourceMap = project.sources.associateBy { it.id }
        val composition = compositionBuilder.buildExportComposition(project.sequence, sourceMap)
        if (composition == null) {
            exportController.updateState(ExportJobState.Failed("Add at least one video clip to export."))
            stopSelf()
            return
        }

        val tempDir = File(cacheDir, "exports_tmp").apply { mkdirs() }
        val safeName = if (config.fileName.endsWith(".mp4", ignoreCase = true)) config.fileName else "${config.fileName}.mp4"
        val tempFile = File(tempDir, "tmp_${System.currentTimeMillis()}.mp4")
        if (tempFile.exists()) tempFile.delete()

        val encoderFactory = DefaultEncoderFactory.Builder(this)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate((config.bitrateMbps * 1_000_000f).toInt())
                    .build()
            )
            .setEnableFallback(true)
            .build()

        startTimeMs = System.currentTimeMillis()
        val activeTransformer = Transformer.Builder(this)
            .setVideoMimeType(config.codec.mimeType)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(comp: Composition, result: ExportResult) {
                    stopPolling()
                    val publishedUri = publishToGallery(tempFile, safeName)
                    tempFile.delete()
                    if (publishedUri != null) {
                        exportController.updateState(ExportJobState.Completed(publishedUri, safeName))
                        postCompletedNotification(publishedUri, safeName)
                    } else {
                        exportController.updateState(ExportJobState.Failed("Failed to save MP4 to Gallery."))
                    }
                    stopSelf()
                }

                override fun onError(comp: Composition, result: ExportResult, ex: ExportException) {
                    stopPolling()
                    tempFile.delete()
                    exportController.updateState(
                        ExportJobState.Failed(ex.localizedMessage ?: "Hardware export failed.")
                    )
                    stopSelf()
                }
            })
            .build()

        transformer = activeTransformer
        activeTransformer.start(composition, tempFile.absolutePath)
        startPolling(activeTransformer, config)
    }

    @OptIn(UnstableApi::class)
    private fun startPolling(active: Transformer, config: ExportConfig) {
        val holder = ProgressHolder()
        val r = object : Runnable {
            override fun run() {
                val state = active.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val pct = holder.progress.coerceIn(0, 99)
                    val elapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000f).coerceAtLeast(0.5f)
                    val eta = if (pct > 3) ((elapsedSec / (pct / 100f)) - elapsedSec).toInt().coerceAtLeast(0) else 0
                    val label = "Exporting ${config.resolution.label} ($pct%)"
                    exportController.updateState(ExportJobState.Running(pct / 100f, eta, label))
                    val mgr = getSystemService(NotificationManager::class.java)
                    mgr?.notify(NOTIF_ID, buildProgressNotification(pct, "$label • ETA ${eta}s"))
                }
                mainHandler.postDelayed(this, 250L)
            }
        }
        progressRunnable = r
        mainHandler.post(r)
    }

    private fun stopPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    @OptIn(UnstableApi::class)
    private fun cancelActive() {
        stopPolling()
        transformer?.cancel()
        transformer = null
    }

    private fun publishToGallery(tempFile: File, displayName: String): Uri? {
        if (!tempFile.exists()) return null
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/FilmCraft")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
            }
            uri
        }.onFailure {
            runCatching { contentResolver.delete(uri, null, null) }
        }.getOrNull()
    }

    private fun ensureNotificationChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "FilmCraft Video Export",
            NotificationManager.IMPORTANCE_LOW
        )
        mgr.createNotificationChannel(channel)
    }

    private fun buildProgressNotification(progressPct: Int, text: String): Notification {
        val cancelIntent = Intent(this, ExportForegroundService::class.java).apply { action = ACTION_CANCEL }
        val cancelPi = PendingIntent.getService(
            this, 1, cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FilmCraft Export")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .setProgress(100, progressPct, progressPct == 0)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPi)
            .build()
    }

    private fun postCompletedNotification(uri: Uri, name: String) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pi = PendingIntent.getActivity(
            this, 2, viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Export Complete")
            .setContentText("$name saved to Movies/FilmCraft")
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID + 1, notif)
    }

    override fun onDestroy() {
        cancelActive()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "ai.storyteller.filmcraft.action.START_EXPORT"
        const val ACTION_CANCEL = "ai.storyteller.filmcraft.action.CANCEL_EXPORT"
        private const val CHANNEL_ID = "filmcraft_export_channel"
        private const val NOTIF_ID = 4201
    }
}
