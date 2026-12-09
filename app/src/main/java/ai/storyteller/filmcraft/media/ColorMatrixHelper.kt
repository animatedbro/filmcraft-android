package ai.storyteller.filmcraft.media

import ai.storyteller.filmcraft.model.ColorGrade
import ai.storyteller.filmcraft.model.CreativeLook
import androidx.compose.ui.graphics.ColorMatrix
import kotlin.math.pow

object ColorMatrixHelper {
    fun buildColorMatrix(grade: ColorGrade): ColorMatrix {
        if (!grade.enabled) return ColorMatrix()

        val matrix = ColorMatrix()

        // 1. Saturation
        val satMatrix = ColorMatrix().apply { setToSaturation(grade.saturation) }
        matrix.timesAssign(satMatrix)

        // 2. Exposure + Contrast + Temperature + Tint
        val expGain = 2f.pow(grade.exposure)
        val c = grade.contrast
        val tOffset = 128f * (1f - c)

        val rTemp = 1f + (grade.temperature * 0.18f)
        val bTemp = 1f - (grade.temperature * 0.18f)
        val gTint = 1f - (grade.tint * 0.14f)

        val basic = ColorMatrix(
            floatArrayOf(
                c * expGain * rTemp, 0f, 0f, 0f, tOffset,
                0f, c * expGain * gTint, 0f, 0f, tOffset,
                0f, 0f, c * expGain * bTemp, 0f, tOffset,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.timesAssign(basic)

        // 3. Creative Look tinting (blended by lookIntensity)
        val intensity = grade.lookIntensity.coerceIn(0f, 1f)
        if (grade.creativeLook != CreativeLook.NONE && intensity > 0.01f) {
            val look = when (grade.creativeLook) {
                CreativeLook.NONE -> floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
                CreativeLook.TEAL_ORANGE -> floatArrayOf(1.12f, 0f, -0.05f, 0f, 6f, 0f, 1.02f, 0.04f, 0f, 0f, -0.04f, 0.08f, 1.12f, 0f, 4f, 0f, 0f, 0f, 1f, 0f)
                CreativeLook.KODACHROME_64 -> floatArrayOf(1.14f, 0.04f, -0.04f, 0f, 4f, 0f, 1.04f, 0f, 0f, 2f, -0.05f, 0f, 0.94f, 0f, -4f, 0f, 0f, 0f, 1f, 0f)
                CreativeLook.NOIR_MONO -> floatArrayOf(0.33f, 0.59f, 0.11f, 0f, -8f, 0.33f, 0.59f, 0.11f, 0f, -8f, 0.33f, 0.59f, 0.11f, 0f, -8f, 0f, 0f, 0f, 1f, 0f)
                CreativeLook.GOLDEN_HOUR -> floatArrayOf(1.16f, 0.06f, 0f, 0f, 10f, 0.02f, 1.05f, 0f, 0f, 4f, 0f, 0f, 0.84f, 0f, -8f, 0f, 0f, 0f, 1f, 0f)
                CreativeLook.BLEACH_BYPASS -> floatArrayOf(0.85f, 0.25f, 0.1f, 0f, -12f, 0.15f, 0.85f, 0.2f, 0f, -12f, 0.15f, 0.2f, 0.85f, 0f, -12f, 0f, 0f, 0f, 1f, 0f)
                CreativeLook.FUJI_VELVIA -> floatArrayOf(1.12f, 0f, 0f, 0f, 0f, 0f, 1.15f, 0f, 0f, 2f, 0f, 0.04f, 1.14f, 0f, 4f, 0f, 0f, 0f, 1f, 0f)
                CreativeLook.VINTAGE_1968 -> floatArrayOf(1.04f, 0.08f, 0f, 0f, 12f, 0.04f, 0.98f, 0.04f, 0f, 8f, 0f, 0.06f, 0.82f, 0f, 14f, 0f, 0f, 0f, 1f, 0f)
                CreativeLook.CRISP_709 -> floatArrayOf(1.06f, 0f, 0f, 0f, -4f, 0f, 1.06f, 0f, 0f, -4f, 0f, 0f, 1.08f, 0f, -4f, 0f, 0f, 0f, 1f, 0f)
            }
            val identity = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
            val blended = FloatArray(20) { i -> identity[i] + (look[i] - identity[i]) * intensity }
            matrix.timesAssign(ColorMatrix(blended))
        }

        return matrix
    }
}
