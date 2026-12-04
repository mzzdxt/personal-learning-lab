package dev.learninglab.opengl;

import static android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
import static android.opengl.GLES30.*;

import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.util.Log;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** OES -> 2D 颜色附件 -> 2D 特效附件 -> 屏幕或编码器。 */
final class VideoGl implements AutoCloseable {
    private static final String SCREEN_TRIANGLE = "#version 300 es\n"
        + "out vec2 vUv;\n"
        + "void main() {\n"
        + "  vec2 uv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));\n"
        + "  vUv = uv; gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);\n"
        + "}\n";
    private static final String EXTERNAL_FRAGMENT = "#version 300 es\n"
        + "#extension GL_OES_EGL_image_external_essl3 : require\n"
        + "precision highp float;\n"
        + "uniform samplerExternalOES uInput;\n"
        + "uniform mat4 uTransform;\n"
        + "in vec2 vUv; out vec4 color;\n"
        + "void main() {\n"
        + "  vec2 uv = (uTransform * vec4(vUv, 0.0, 1.0)).xy;\n"
        + "  color = texture(uInput, uv);\n"
        + "}\n";
    private static final String EFFECT_FRAGMENT = "#version 300 es\n"
        + "precision highp float;\n"
        + "uniform sampler2D uInput; uniform int uMode; uniform vec2 uStep;\n"
        + "in vec2 vUv; out vec4 color;\n"
        + "void main() {\n"
        + "  vec3 rgb = texture(uInput, vUv).rgb;\n"
        + "  if (uMode == 1) rgb = vec3(dot(rgb, vec3(0.2126, 0.7152, 0.0722)));\n"
        + "  if (uMode == 2) {\n"
        + "    rgb = vec3(0.0);\n"
        + "    for (int y = -2; y <= 2; ++y) for (int x = -2; x <= 2; ++x)\n"
        + "      rgb += texture(uInput, vUv + vec2(x, y) * uStep).rgb;\n"
        + "    rgb /= 25.0;\n"
        + "  }\n"
        + "  color = vec4(rgb, 1.0);\n"
        + "}\n";

    private final int width, height;
    private final Semaphore frames = new Semaphore(0);
    private final float[] transform = new float[16];
    private final int[] textures = new int[3];
    private final int[] targets = new int[2];
    private final int[] vao = new int[1];
    private int externalProgram;
    private int effectProgram;
    private SurfaceTexture surfaceTexture;
    private Surface decoderSurface;

    VideoGl(int width, int height, Handler callbacks) {
        this.width = width;
        this.height = height;
        try {
            if (!GlTools.hasExtension("GL_OES_EGL_image_external_essl3")) {
                throw new IllegalStateException("设备缺少 GL_OES_EGL_image_external_essl3");
            }
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_DITHER);
            glGenVertexArrays(1, vao, 0);
            glBindVertexArray(vao[0]);
            externalProgram = GlTools.program(SCREEN_TRIANGLE, EXTERNAL_FRAGMENT);
            effectProgram = GlTools.program(SCREEN_TRIANGLE, EFFECT_FRAGMENT);
            glGenTextures(3, textures, 0);
            glGenFramebuffers(2, targets, 0);
            glBindTexture(GL_TEXTURE_EXTERNAL_OES, textures[0]);
            parameters(GL_TEXTURE_EXTERNAL_OES);
            surfaceTexture = new SurfaceTexture(textures[0]);
            surfaceTexture.setOnFrameAvailableListener(ignored -> frames.release(), callbacks);
            decoderSurface = new Surface(surfaceTexture);
            for (int i = 0; i < targets.length; i++) {
                glBindTexture(GL_TEXTURE_2D, textures[i + 1]);
                parameters(GL_TEXTURE_2D);
                glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, width, height);
                glBindFramebuffer(GL_FRAMEBUFFER, targets[i]);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                    GL_TEXTURE_2D, textures[i + 1], 0);
                int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
                if (status != GL_FRAMEBUFFER_COMPLETE) {
                    throw new IllegalStateException("RGBA8 FBO status 0x" + Integer.toHexString(status));
                }
            }
            glBindFramebuffer(GL_FRAMEBUFFER, 0);
            GlTools.check("create video frame buffers");
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    Surface decoderSurface() { return decoderSurface; }

    void awaitAndProcessFrame(int mode, BooleanSupplier cancelled) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!frames.tryAcquire(50, TimeUnit.MILLISECONDS)) {
            VideoJob.checkCancelled(cancelled);
            if (System.nanoTime() >= deadline) {
                throw new IllegalStateException("等待 SurfaceTexture 帧回调超时");
            }
        }
        surfaceTexture.updateTexImage();
        surfaceTexture.getTransformMatrix(transform);

        glBindFramebuffer(GL_FRAMEBUFFER, targets[0]);
        glViewport(0, 0, width, height);
        bindInput(externalProgram, GL_TEXTURE_EXTERNAL_OES, textures[0]);
        glUniformMatrix4fv(glGetUniformLocation(externalProgram, "uTransform"), 1, false, transform, 0);
        glDrawArrays(GL_TRIANGLES, 0, 3);

        glBindFramebuffer(GL_FRAMEBUFFER, targets[1]);
        drawEffect(textures[1], mode);
    }

    void present(int targetWidth, int targetHeight) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, targetWidth, targetHeight);
        glClearColor(0, 0, 0, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        double scale = Math.min(targetWidth / (double) width, targetHeight / (double) height);
        int fitWidth = Math.max(1, Math.min(targetWidth, (int) Math.round(scale * width)));
        int fitHeight = Math.max(1, Math.min(targetHeight, (int) Math.round(scale * height)));
        glViewport((targetWidth - fitWidth) / 2, (targetHeight - fitHeight) / 2, fitWidth, fitHeight);
        drawEffect(textures[2], 0);
    }

    void logFirstFrame() {
        glBindFramebuffer(GL_FRAMEBUFFER, targets[1]);
        ByteBuffer data = GlTools.bytes(4);
        int[][] positions = {{width / 4, height * 3 / 4}, {width * 3 / 4, height * 3 / 4},
            {width / 4, height / 4}, {width * 3 / 4, height / 4}};
        int[][] rgb = new int[4][3];
        for (int i = 0; i < positions.length; i++) {
            data.position(0);
            glReadPixels(positions[i][0], positions[i][1], 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, data);
            for (int j = 0; j < 3; j++) rgb[i][j] = data.get(j) & 255;
        }
        GlTools.check("read effect attachment");
        Log.i(PipelineRenderer.TAG, "VIDEO_EFFECT_RGB TL/TR/BL/BR=" + Arrays.deepToString(rgb)
            + " sourceTextureTimeNs=" + surfaceTexture.getTimestamp());
    }

    private void drawEffect(int texture, int mode) {
        bindInput(effectProgram, GL_TEXTURE_2D, texture);
        glUniform1i(glGetUniformLocation(effectProgram, "uMode"), mode);
        glUniform2f(glGetUniformLocation(effectProgram, "uStep"), 1f / width, 1f / height);
        glDrawArrays(GL_TRIANGLES, 0, 3);
    }

    private static void bindInput(int program, int type, int texture) {
        glUseProgram(program);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(type, texture);
        glUniform1i(glGetUniformLocation(program, "uInput"), 0);
    }

    private static void parameters(int target) {
        glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(target, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(target, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(target, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    @Override public void close() {
        if (decoderSurface != null) decoderSurface.release();
        if (surfaceTexture != null) surfaceTexture.release();
        glDeleteFramebuffers(targets.length, targets, 0);
        glDeleteTextures(textures.length, textures, 0);
        glDeleteVertexArrays(vao.length, vao, 0);
        if (externalProgram != 0) glDeleteProgram(externalProgram);
        if (effectProgram != 0) glDeleteProgram(effectProgram);
    }
}
