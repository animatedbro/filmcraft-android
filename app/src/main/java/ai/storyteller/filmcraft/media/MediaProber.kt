package ai.storyteller.filmcraft.media

import ai.storyteller.filmcraft.engine.Tick
import ai.storyteller.filmcraft.model.MediaAsset
import ai.storyteller.filmcraft.model.MediaKind
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

class MediaProber(private val context: Context) {
    private val thumbCache = object : LruCache<String, Bitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun probeUri(uri: Uri): MediaAsset = withContext(Dispatchers.IO) {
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

        var durationMs = 4000L
        var width = 1920
        var height = 1080
        var hasAudio = kind != MediaKind.IMAGE

        if (kind != MediaKind.IMAGE) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(250L) ?: 4000L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 1920
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 1080
                hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            } catch (_: Exception) {
                // Fallback to defaults if metadata fails
            } finally {
                runCatching { retriever.release() }
            }
        }

        val palette = listOf(0xFF7C3AED, 0xFF2563EB, 0xFFDB2777, 0xFF059669, 0xFFD97706)
        val accent = if (kind == MediaKind.AUDIO) 0xFF0D9488 else palette[displayName.hashCode().and(0x7FFFFFFF) % palette.size]

        MediaAsset(
            id = UUID.randomUUID().toString(),
            uriString = uri.toString(),
            displayName = displayName,
            kind = kind,
            durationTick = Tick.fromMillis(durationMs),
            width = width,
            height = height,
            hasAudio = hasAudio,
            isDemoAsset = false,
            accentHex = accent
        )
    }

    suspend fun getThumbnail(uriString: String, timeUs: Long): Bitmap? = withContext(Dispatchers.IO) {
        if (uriString.startsWith("demo://")) return@withContext null
        val key = "$uriString@$timeUs"
        thumbCache.get(key)?.let { return@withContext it }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(uriString))
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null
            val scaled = Bitmap.createScaledBitmap(raw, 160, 90, true)
            if (scaled != raw) raw.recycle()
            thumbCache.put(key, scaled)
            scaled
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
