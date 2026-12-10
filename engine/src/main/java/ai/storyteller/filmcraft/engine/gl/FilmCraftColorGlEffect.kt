package ai.storyteller.filmcraft.engine.gl

import ai.storyteller.filmcraft.core.model.ColorGrade
import ai.storyteller.filmcraft.core.model.CreativeLook
import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.abs

/**
 * Single-pass OpenGL ES 3.0 / 2.0 compatible GLSL shader implementing FilmCraft's
 * perceptual color grading (Exposure, Contrast, Highlights, Shadows, Temperature, Tint,
 * Saturation, Vignette, and 8 built-in Creative Looks) for both Media3 ExoPlayer preview
 * and Media3 Transformer export.
 */
@OptIn(UnstableApi::class)
class FilmCraftColorGlEffect(
    private val grade: ColorGrade
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        FilmCraftColorShaderProgram(grade, useHdr)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        if (!grade.enabled) return true
        return abs(grade.exposure) < 0.01f &&
            abs(grade.contrast - 1f) < 0.01f &&
            abs(grade.saturation - 1f) < 0.01f &&
            abs(grade.temperature) < 0.01f &&
            abs(grade.tint) < 0.01f &&
            abs(grade.highlights) < 0.01f &&
            abs(grade.shadows) < 0.01f &&
            grade.vignette < 0.01f &&
            grade.creativeLook == CreativeLook.NONE
    }
}

@OptIn(UnstableApi::class)
private class FilmCraftColorShaderProgram(
    private val grade: ColorGrade,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null

    private fun ensureProgram(): GlProgram {
        glProgram?.let { return it }
        val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        program.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )
        glProgram = program
        return program
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size =
        Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = ensureProgram()
        program.use()
        program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
        program.setFloatUniform("uExposure", grade.exposure)
        program.setFloatUniform("uContrast", grade.contrast)
        program.setFloatUniform("uSaturation", grade.saturation)
        program.setFloatUniform("uTemperature", grade.temperature)
        program.setFloatUniform("uTint", grade.tint)
        program.setFloatUniform("uHighlights", grade.highlights)
        program.setFloatUniform("uShadows", grade.shadows)
        program.setFloatUniform("uVignette", grade.vignette)
        program.setIntUniform("uLookId", grade.creativeLook.id)
        program.setFloatUniform("uLookIntensity", grade.lookIntensity)
        program.bindAttributesAndUniforms()

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    override fun release() {
        super.release()
        glProgram?.delete()
        glProgram = null
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            varying vec2 vTexSamplingCoord;

            uniform float uExposure;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uHighlights;
            uniform float uShadows;
            uniform float uVignette;
            uniform int uLookId;
            uniform float uLookIntensity;

            vec3 applyLook(vec3 rgb, int id) {
                if (id == 1) { // Teal & Orange
                    return vec3(rgb.r * 1.10 + 0.02, rgb.g * 1.01, rgb.b * 1.08 + 0.02) +
                           vec3(0.05, 0.0, -0.05) * smoothstep(0.45, 0.9, rgb.r) +
                           vec3(-0.04, 0.02, 0.05) * (1.0 - smoothstep(0.0, 0.5, dot(rgb, vec3(0.299, 0.587, 0.114))));
                } else if (id == 2) { // Kodachrome 64
                    return vec3(rgb.r * 1.12, rgb.g * 1.03, rgb.b * 0.92);
                } else if (id == 3) { // Noir Mono
                    float l = dot(rgb, vec3(0.299, 0.587, 0.114));
                    return vec3(clamp((l - 0.5) * 1.25 + 0.5, 0.0, 1.0));
                } else if (id == 4) { // Golden Hour
                    return vec3(rgb.r * 1.15 + 0.03, rgb.g * 1.05 + 0.01, rgb.b * 0.84);
                } else if (id == 5) { // Bleach Bypass
                    float l = dot(rgb, vec3(0.299, 0.587, 0.114));
                    vec3 desat = mix(rgb, vec3(l), 0.55);
                    return clamp((desat - 0.5) * 1.30 + 0.5, 0.0, 1.0);
                } else if (id == 6) { // Fuji Velvia
                    float l = dot(rgb, vec3(0.299, 0.587, 0.114));
                    return mix(vec3(l), rgb, 1.32);
                } else if (id == 7) { // Vintage 1968
                    return vec3(rgb.r * 1.04 + 0.04, rgb.g * 0.98 + 0.03, rgb.b * 0.85 + 0.05);
                } else if (id == 8) { // Crisp Rec.709
                    return clamp((rgb - 0.5) * 1.10 + 0.5, 0.0, 1.0);
                }
                return rgb;
            }

            void main() {
                vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 col = src.rgb;

                // Exposure (EV stops)
                col *= pow(2.0, uExposure);

                // Temperature & Tint
                col.r *= (1.0 + uTemperature * 0.16);
                col.b *= (1.0 - uTemperature * 0.16);
                col.g *= (1.0 - uTint * 0.12);

                // Shadows & Highlights
                float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
                float shadowMask = 1.0 - smoothstep(0.0, 0.55, luma);
                float highMask = smoothstep(0.45, 1.0, luma);
                col += shadowMask * uShadows * 0.25;
                col += highMask * uHighlights * 0.25;

                // Contrast around perceptual midpoint
                col = (col - 0.5) * uContrast + 0.5;

                // Saturation
                float l2 = dot(col, vec3(0.2126, 0.7152, 0.0722));
                col = mix(vec3(l2), col, uSaturation);

                // Creative Look
                if (uLookId > 0) {
                    vec3 looked = applyLook(clamp(col, 0.0, 1.0), uLookId);
                    col = mix(col, looked, clamp(uLookIntensity, 0.0, 1.0));
                }

                // Vignette
                if (uVignette > 0.005) {
                    float dist = distance(vTexSamplingCoord, vec2(0.5, 0.5));
                    float vig = smoothstep(0.35, 0.85, dist) * uVignette;
                    col *= (1.0 - vig);
                }

                gl_FragColor = vec4(clamp(col, 0.0, 1.0), src.a);
            }
        """
    }
}
