package ai.storyteller.filmcraft.engine.media

import ai.storyteller.filmcraft.core.model.ExportCodec
import ai.storyteller.filmcraft.core.model.ExportConfig
import ai.storyteller.filmcraft.core.model.ExportResolution
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import javax.inject.Inject
import javax.inject.Singleton

data class EncoderCapabilities(
    val maxAvcShortEdge: Int = 1080,
    val maxHevcShortEdge: Int = 1080,
    val supportsHevc: Boolean = false,
    val maxFps: Int = 60
) {
    fun supportedResolutions(codec: ExportCodec): List<ExportResolution> {
        val cap = if (codec == ExportCodec.HEVC && supportsHevc) maxHevcShortEdge else maxAvcShortEdge
        return ExportResolution.entries.filter { it.shortEdge <= cap }
    }
}

@Singleton
class DeviceCapabilities @Inject constructor() {
    val capabilities: EncoderCapabilities by lazy { queryCodecCapabilities() }

    fun clampConfig(config: ExportConfig): ExportConfig {
        val cap = capabilities
        val safeCodec = if (config.codec == ExportCodec.HEVC && !cap.supportsHevc) ExportCodec.H264 else config.codec
        val supportedRes = cap.supportedResolutions(safeCodec)
        val safeRes = if (config.resolution in supportedRes) config.resolution else supportedRes.lastOrNull() ?: ExportResolution.HD_720
        val safeFps = config.fps.coerceAtMost(cap.maxFps)
        return config.copy(codec = safeCodec, resolution = safeRes, fps = safeFps)
    }

    private fun queryCodecCapabilities(): EncoderCapabilities {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        var maxAvc = 1080
        var maxHevc = 0
        var hevcOk = false
        var maxFps = 30

        for (info in list.codecInfos) {
            if (!info.isEncoder) continue
            for (type in info.supportedTypes) {
                if (type.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)) {
                    val caps = runCatching { info.getCapabilitiesForType(type).videoCapabilities }.getOrNull() ?: continue
                    maxAvc = maxOf(maxAvc, minOf(caps.supportedWidths.upper, caps.supportedHeights.upper))
                    maxFps = maxOf(maxFps, caps.supportedFrameRates.upper.coerceAtMost(60))
                } else if (type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)) {
                    val caps = runCatching { info.getCapabilitiesForType(type).videoCapabilities }.getOrNull() ?: continue
                    hevcOk = true
                    maxHevc = maxOf(maxHevc, minOf(caps.supportedWidths.upper, caps.supportedHeights.upper))
                }
            }
        }
        return EncoderCapabilities(
            maxAvcShortEdge = maxAvc.coerceAtLeast(720),
            maxHevcShortEdge = if (hevcOk) maxHevc.coerceAtLeast(720) else 0,
            supportsHevc = hevcOk,
            maxFps = maxFps.coerceAtLeast(30)
        )
    }
}
