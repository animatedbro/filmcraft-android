package ai.storyteller.filmcraft.engine.media

import ai.storyteller.filmcraft.core.model.MediaClip
import ai.storyteller.filmcraft.core.model.MediaKind
import ai.storyteller.filmcraft.core.model.MediaSourceRef
import ai.storyteller.filmcraft.core.model.Sequence
import ai.storyteller.filmcraft.engine.gl.FilmCraftColorGlEffect
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared Media3 Composition builder used by both Transformer export and preview graphs,
 * guaranteeing WYSIWYG parity between preview and exported MP4.
 */
@Singleton
class CompositionBuilder @Inject constructor() {

    @OptIn(UnstableApi::class)
    fun buildExportComposition(
        sequence: Sequence,
        sources: Map<String, MediaSourceRef>
    ): Composition? {
        val videoItems = sequence.videoClips.mapNotNull { clip ->
            val src = sources[clip.sourceId] ?: return@mapNotNull null
            if (src.isMissing) return@mapNotNull null
            toEditedMediaItem(clip, src)
        }
        if (videoItems.isEmpty()) return null

        val sequences = mutableListOf(EditedMediaItemSequence(videoItems))

        val audioItems = (sequence.audioClips + sequence.voiceoverClips).mapNotNull { clip ->
            val src = sources[clip.sourceId] ?: return@mapNotNull null
            if (src.isMissing || clip.audio.muted) return@mapNotNull null
            toEditedMediaItem(clip, src, audioOnly = true)
        }
        if (audioItems.isNotEmpty()) {
            sequences += EditedMediaItemSequence(audioItems)
        }

        return Composition.Builder(sequences).build()
    }

    @OptIn(UnstableApi::class)
    fun toEditedMediaItem(
        clip: MediaClip,
        source: MediaSourceRef,
        audioOnly: Boolean = false
    ): EditedMediaItem {
        val startMs = clip.sourceInTick.toMillis().coerceAtLeast(0L)
        val endMs = clip.sourceOutTick.toMillis().coerceAtLeast(startMs + 250L)

        val mediaItemBuilder = MediaItem.Builder()
            .setUri(Uri.parse(source.uriString))

        if (source.kind != MediaKind.IMAGE) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
            )
        }

        val videoEffects = mutableListOf<Effect>()
        if (!audioOnly) {
            val tr = clip.transform
            if (tr.scale != 1f || tr.rotationDeg != 0f || tr.flipHorizontal || tr.flipVertical) {
                val sx = if (tr.flipHorizontal) -tr.scale else tr.scale
                val sy = if (tr.flipVertical) -tr.scale else tr.scale
                videoEffects += ScaleAndRotateTransformation.Builder()
                    .setScale(sx, sy)
                    .setRotationDegrees(-tr.rotationDeg)
                    .build()
            }
            val glGrade = FilmCraftColorGlEffect(clip.colorGrade)
            if (!glGrade.isNoOp(source.width, source.height)) {
                videoEffects += glGrade
            }
        }

        val builder = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setRemoveAudio(audioOnly.not() && clip.audio.muted)
            .setRemoveVideo(audioOnly)
            .setEffects(Effects(emptyList(), videoEffects))

        if (source.kind == MediaKind.IMAGE) {
            builder.setDurationUs(clip.durationTick.toMicros().coerceAtLeast(1_000_000L))
        }
        return builder.build()
    }
}
