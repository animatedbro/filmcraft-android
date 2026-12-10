package ai.storyteller.filmcraft.engine.media

import ai.storyteller.filmcraft.core.common.DeviceHealthMonitor
import ai.storyteller.filmcraft.core.common.IoDispatcher
import ai.storyteller.filmcraft.core.model.MediaKind
import ai.storyteller.filmcraft.core.model.MediaSourceRef
import ai.storyteller.filmcraft.core.model.Tick
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class MediaProbeAndCache @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    healthMonitor: DeviceHealthMonitor
) {
    private val thumbDiskDir = File(context.cacheDir, "thumbs").apply { mkdirs() }
    private val waveDiskDir = File(context.cacheDir, "waveforms").apply { mkdirs() }
    private val proxyDiskDir = File(context.cacheDir, "proxies").apply { mkdirs() }

    private val memoryThumbs = object : LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    init {
        healthMonitor.setOnMemoryTrimListener {
            memoryThumbs.evictAll()
        }
    }

    suspend fun probeUri(uri: Uri): MediaSourceRef = withContext(ioDispatcher) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val mime = context.contentResolver.getType(uri).orEmpty()
        val displayName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "Clip"
        val kind = when {
            mime.startsWith("audio/") -> MediaKind.AUDIO
            mime.startsWith("image/") -> MediaKind.IMAGE
            else -> MediaKind.VIDEO
        }

        var durationMs = if (kind == MediaKind.IMAGE) 4000L else 1000L
        var width = 1920
        var height = 1080
        var rotation = 0
        var hasAudio = kind != MediaKind.IMAGE

        if (kind != MediaKind.IMAGE) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(250L) ?: 3000L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 1920
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 1080
                rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }
        }

        val palette = listOf(0xFF7C3AED, 0xFF2563EB, 0xFFDB2777, 0xFF059669, 0xFFD97706)
        val accent = if (kind == MediaKind.AUDIO) 0xFF0D9488 else palette[(displayName.hashCode() and 0x7FFFFFFF) % palette.size]

        MediaSourceRef(
            id = UUID.randomUUID().toString(),
            uriString = uri.toString(),
            displayName = displayName,
            kind = kind,
            durationTick = Tick.fromMillis(durationMs),
            width = width,
            height = height,
            rotationDegrees = rotation,
            hasAudio = hasAudio,
            isMissing = false,
            accentHex = accent
        )
    }

    suspend fun getThumbnail(uriString: String, timeUs: Long): Bitmap? = withContext(ioDispatcher) {
        val safeKey = "${uriString.hashCode()}_${timeUs / 250_000L}"
        memoryThumbs.get(safeKey)?.let { return@withContext it }

        val diskFile = File(thumbDiskDir, "$safeKey.jpg")
        if (diskFile.exists()) {
            BitmapFactory.decodeFile(diskFile.absolutePath)?.let { bmp ->
                memoryThumbs.put(safeKey, bmp)
                return@withContext bmp
            }
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(uriString))
            val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null
            val scaled = Bitmap.createScaledBitmap(frame, 144, 81, true)
            if (scaled != frame) frame.recycle()
            FileOutputStream(diskFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
            }
            memoryThumbs.put(safeKey, scaled)
            scaled
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun getWaveformPeaks(sourceId: String, uriString: String, buckets: Int = 64): List<Float> =
        withContext(ioDispatcher) {
            val cacheFile = File(waveDiskDir, "$sourceId.wave")
            if (cacheFile.exists()) {
                val parsed = runCatching {
                    cacheFile.readText().split(",").mapNotNull { it.toFloatOrNull() }
                }.getOrNull()
                if (!parsed.isNullOrEmpty()) return@withContext parsed
            }

            val peaks = extractAudioEnvelope(uriString, buckets)
            runCatching { cacheFile.writeText(peaks.joinToString(",")) }
            peaks
        }

    private fun extractAudioEnvelope(uriString: String, buckets: Int): List<Float> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, Uri.parse(uriString), null)
            var audioTrack = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    break
                }
            }
            if (audioTrack < 0) return List(buckets) { 0.15f }
            extractor.selectTrack(audioTrack)
            val buf = ByteBuffer.allocate(8192)
            val rawAmps = mutableListOf<Float>()
            var samples = 0
            while (samples < buckets * 4) {
                val read = extractor.readSampleData(buf, 0)
                if (read <= 0) break
                var sum = 0f
                val count = (read / 2).coerceAtMost(128)
                for (j in 0 until count) {
                    val sample = buf.getShort(j * 2).toFloat() / 32768f
                    sum += abs(sample)
                }
                rawAmps.add((sum / count.coerceAtLeast(1)).coerceIn(0.08f, 1f))
                buf.clear()
                extractor.advance()
                samples++
            }
            if (rawAmps.isEmpty()) List(buckets) { 0.25f } else {
                List(buckets) { i -> rawAmps[(i * rawAmps.size) / buckets] }
            }
        } catch (_: Exception) {
            List(buckets) { 0.3f }
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun getCacheSizeBytes(): Long =
        (thumbDiskDir.walkTopDown().sumOf { it.length() } +
            waveDiskDir.walkTopDown().sumOf { it.length() } +
            proxyDiskDir.walkTopDown().sumOf { it.length() })

    suspend fun clearCaches() = withContext(ioDispatcher) {
        memoryThumbs.evictAll()
        thumbDiskDir.deleteRecursively(); thumbDiskDir.mkdirs()
        waveDiskDir.deleteRecursively(); waveDiskDir.mkdirs()
        proxyDiskDir.deleteRecursively(); proxyDiskDir.mkdirs()
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()
}
