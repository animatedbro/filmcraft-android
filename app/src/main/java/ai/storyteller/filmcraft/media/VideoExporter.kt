package ai.storyteller.filmcraft.media

import ai.storyteller.filmcraft.model.Sequence
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val progress: Float, val statusLabel: String) : ExportState
    data class Completed(val outputUri: Uri, val fileName: String) : ExportState
    data class Failed(val message: String) : ExportState
}

class VideoExporter(private val context: Context) {
    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state.asStateFlow()

    private var activeTransformer: Transformer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null

    @OptIn(UnstableApi::class)
    fun startExport(sequence: Sequence, mediaPoolUriMap: Map<String, String>, outputFileName: String) {
        val realClips = sequence.videoClips.filter { clip ->
            val uri = mediaPoolUriMap[clip.mediaAssetId]
            uri != null && !uri.startsWith("demo://")
        }

        if (realClips.isEmpty()) {
            _state.value = ExportState.Failed(
                "Import at least one video clip from your device to export a hardware-encoded MP4."
            )
            return
        }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = if (outputFileName.endsWith(".mp4")) outputFileName else "$outputFileName.mp4"
        val outFile = File(exportDir, safeName)
        if (outFile.exists()) outFile.delete()

        val editedItems = realClips.map { clip ->
            val uri = Uri.parse(mediaPoolUriMap.getValue(clip.mediaAssetId))
            val startMs = clip.sourceInTick.toMillis().coerceAtLeast(0L)
            val endMs = clip.sourceOutTick.toMillis().coerceAtLeast(startMs + 250L)
            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build()
                )
                .build()

            EditedMediaItem.Builder(mediaItem).build()
        }

        _state.value = ExportState.Running(0.02f, "Initializing H.264 / AAC hardware encoder…")

        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopProgressPolling()
                    val galleryUri = saveToMoviesGallery(outFile, safeName)
                    _state.value = ExportState.Completed(
                        outputUri = galleryUri ?: Uri.fromFile(outFile),
                        fileName = safeName
                    )
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopProgressPolling()
                    _state.value = ExportState.Failed(
                        exportException.localizedMessage ?: "Hardware export failed"
                    )
                }
            })
            .build()

        activeTransformer = transformer
        val seq = EditedMediaItemSequence(editedItems)
        val composition = Composition.Builder(listOf(seq)).build()
        transformer.start(composition, outFile.absolutePath)
        startProgressPolling(transformer)
    }

    @OptIn(UnstableApi::class)
    private fun startProgressPolling(transformer: Transformer) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val progressState = transformer.getProgress(holder)
                if (progressState == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val p = (holder.progress / 100f).coerceIn(0f, 0.99f)
                    _state.value = ExportState.Running(p, "Encoding MP4 (${(p * 100).toInt()}%)…")
                }
                if (_state.value is ExportState.Running) {
                    mainHandler.postDelayed(this, 120L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    @OptIn(UnstableApi::class)
    fun cancel() {
        stopProgressPolling()
        activeTransformer?.cancel()
        activeTransformer = null
        _state.value = ExportState.Idle
    }

    fun resetState() {
        _state.value = ExportState.Idle
    }

    private fun saveToMoviesGallery(file: File, displayName: String): Uri? {
        if (!file.exists()) return null
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/FilmCraft")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.getOrNull()
    }
}
