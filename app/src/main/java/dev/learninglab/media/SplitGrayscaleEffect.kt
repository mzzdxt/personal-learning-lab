package dev.learninglab.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import java.io.IOException

@OptIn(UnstableApi::class)
internal fun editorEffects(splitGrayscale: Boolean): List<Effect> =
    if (splitGrayscale) listOf(SplitGrayscaleEffect) else emptyList()

@OptIn(UnstableApi::class)
private object SplitGrayscaleEffect : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        val program = try {
            GlProgram(context, "shaders/split_grayscale.vert", "shaders/split_grayscale.frag")
        } catch (error: IOException) {
            throw VideoFrameProcessingException.from(error)
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(error)
        }
        return SplitGrayscaleProgram(program, useHdr)
    }
}

@OptIn(UnstableApi::class)
private class SplitGrayscaleProgram(
    private val program: GlProgram,
    useHdr: Boolean,
) : BaseGlShaderProgram(useHdr, 1) {
    init {
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), 4)
        val weights = if (useHdr) {
            floatArrayOf(0.2627f, 0.6780f, 0.0593f)
        } else {
            floatArrayOf(0.2126f, 0.7152f, 0.0722f)
        }
        program.setFloatsUniform("uLumaWeights", weights)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uInputTexture", inputTexId, 0)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(error, presentationTimeUs)
        }
    }

    override fun release() {
        try {
            super.release()
        } finally {
            try {
                program.delete()
            } catch (error: GlUtil.GlException) {
                throw VideoFrameProcessingException.from(error)
            }
        }
    }
}
