package dev.learninglab.opengl;

import static android.opengl.GLES30.*;

import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.Arrays;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** 按周切换可观察的最小绘制状态，所有 GL 命令在 GLSurfaceView 的 GLThread 上执行。 */
final class PipelineRenderer implements GLSurfaceView.Renderer {
    static final String TAG = "OpenGLLab";
    static final int TRIANGLE = 0, QUAD = 1, CUBE = 2, ZERO_VIEWPORT = 3;

    private static final int[] BACKGROUND = {12, 25, 51};
    private static final int[] WARM = {230, 72, 53};
    private static final int[] COOL = {43, 210, 190};

    private static final String VERTEX = "#version 300 es\n"
        + "layout(location=0) in vec3 aPosition;\n"
        + "layout(location=1) in vec2 aUv;\n"
        + "uniform mat4 uMvp;\n"
        + "out vec2 vUv;\n"
        + "void main() { vUv = aUv; gl_Position = uMvp * vec4(aPosition, 1.0); }\n";
    private static final String SOLID_FRAGMENT = "#version 300 es\n"
        + "precision highp float;\n"
        + "uniform vec3 uColor;\n"
        + "out vec4 color;\n"
        + "void main() { color = vec4(uColor, 1.0); }\n";
    private static final String TEXTURE_FRAGMENT = "#version 300 es\n"
        + "precision highp float;\n"
        + "uniform sampler2D uTexture;\n"
        + "in vec2 vUv;\n"
        + "out vec4 color;\n"
        + "void main() { color = texture(uTexture, vUv); }\n";

    private final float[] identity = new float[16];
    private final float[] model = new float[16];
    private final float[] view = new float[16];
    private final float[] projection = new float[16];
    private final float[] modelView = new float[16];
    private final float[] mvp = new float[16];
    private final ByteBuffer sample = GlTools.bytes(4);
    private final boolean autoCheckOnStart;
    private int solidProgram, textureProgram, texture;
    private Mesh triangle, quad, cube;
    private int width, height;
    private int scene = TRIANGLE;
    private float angle = 28;
    private boolean selfCheck;
    private boolean firstFrame;

    PipelineRenderer(boolean autoCheckOnStart) {
        this.autoCheckOnStart = autoCheckOnStart;
    }

    void show(int scene) { this.scene = scene; }
    void rotate() { scene = CUBE; angle = (angle + 20) % 360; }
    void checkNextFrame() { selfCheck = true; }

    void breakShader() {
        try {
            int unexpected = GlTools.shader(GL_FRAGMENT_SHADER,
                "#version 300 es\nprecision highp float;\nout vec4 color;\n"
                + "void main() { color = missingValue; }");
            glDeleteShader(unexpected);
            throw new IllegalStateException("Driver accepted missingValue");
        } catch (GlTools.ShaderCompilationException expected) {
            Log.i(TAG, "EXPECTED_SHADER_ERROR " + expected.getMessage());
        }
    }

    @Override public void onSurfaceCreated(GL10 ignored, EGLConfig config) {
        // Context recreation invalidates every numeric handle. Recreate them in the new context.
        Log.i(TAG, "GL_VENDOR=" + glGetString(GL_VENDOR) + " GL_RENDERER=" + glGetString(GL_RENDERER)
            + " GL_VERSION=" + glGetString(GL_VERSION)
            + " GLSL=" + glGetString(GL_SHADING_LANGUAGE_VERSION));
        glDisable(GL_DITHER);
        Matrix.setIdentityM(identity, 0);
        Matrix.setLookAtM(view, 0, 0, 0, 4.8f, 0, 0, 0, 0, 1, 0);
        solidProgram = GlTools.program(VERTEX, SOLID_FRAGMENT);
        textureProgram = GlTools.program(VERTEX, TEXTURE_FRAGMENT);
        triangle = new Mesh(new float[] {-0.8f,-0.7f,0,0,0, 0.8f,-0.7f,0,1,0, 0,0.8f,0,0.5f,1}, null);
        quad = new Mesh(new float[] {-0.65f,-0.65f,0,0,0, 0.65f,-0.65f,0,1,0,
            0.65f,0.65f,0,1,1, -0.65f,0.65f,0,0,1}, new short[] {0,1,2,0,2,3});
        cube = createCube();
        texture = createChecker();
        GlTools.check("create pipeline resources");
        firstFrame = true;
    }

    @Override public void onSurfaceChanged(GL10 ignored, int width, int height) {
        this.width = width;
        this.height = height;
    }

    @Override public void onDrawFrame(GL10 ignored) {
        if (width < 1 || height < 1) return;
        boolean run = selfCheck || (firstFrame && autoCheckOnStart);
        firstFrame = false;
        selfCheck = false;
        if (run) {
            try {
                assertPixels();
                Log.i(TAG, "SELFTEST PASS");
            } catch (RuntimeException failure) {
                Log.e(TAG, "SELFTEST FAIL", failure);
            }
        }
        draw(scene);
    }

    private void draw(int kind) {
        glViewport(0, 0, kind == ZERO_VIEWPORT ? 0 : width, kind == ZERO_VIEWPORT ? 0 : height);
        glClearColor(BACKGROUND[0] / 255f, BACKGROUND[1] / 255f, BACKGROUND[2] / 255f, 1);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        if (kind == CUBE) {
            glEnable(GL_DEPTH_TEST);
            float aspect = width / (float) height;
            Matrix.perspectiveM(projection, 0, 45, aspect, 0.1f, 25);
            Matrix.setRotateM(model, 0, angle, 0.8f, 1, 0.2f);
            Matrix.multiplyMM(modelView, 0, view, 0, model, 0);
            Matrix.multiplyMM(mvp, 0, projection, 0, modelView, 0);
            glUseProgram(textureProgram);
            glUniformMatrix4fv(glGetUniformLocation(textureProgram, "uMvp"), 1, false, mvp, 0);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, texture);
            glUniform1i(glGetUniformLocation(textureProgram, "uTexture"), 0);
            cube.draw();
        } else {
            glDisable(GL_DEPTH_TEST);
            int[] color = kind == QUAD ? COOL : WARM;
            glUseProgram(solidProgram);
            glUniformMatrix4fv(glGetUniformLocation(solidProgram, "uMvp"), 1, false, identity, 0);
            glUniform3f(glGetUniformLocation(solidProgram, "uColor"),
                color[0] / 255f, color[1] / 255f, color[2] / 255f);
            (kind == QUAD ? quad : triangle).draw();
        }
    }

    private void assertPixels() {
        draw(TRIANGLE);
        requireNear("triangle center", pixel(width / 2, height / 2), WARM);
        requireNear("triangle outside", pixel(0, 0), BACKGROUND);
        draw(QUAD);
        requireNear("indexed quad center", pixel(width / 2, height / 2), COOL);
        requireNear("indexed quad outside", pixel(0, 0), BACKGROUND);
        draw(ZERO_VIEWPORT);
        requireNear("zero viewport drains fragments", pixel(width / 2, height / 2), BACKGROUND);
        breakShader();
        draw(CUBE);
        int[] center = pixel(width / 2, height / 2);
        int[] light = {238, 213, 105};
        int[] dark = {53, 105, 169};
        if (!near(center, light) && !near(center, dark)) {
            throw new IllegalStateException("cube center has no checker sample: " + Arrays.toString(center));
        }
        Log.i(TAG, "cube center " + Arrays.toString(center));
        GlTools.check("pipeline pixel checks");
    }

    private int[] pixel(int x, int y) {
        sample.position(0);
        glReadPixels(x, y, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, sample);
        return new int[] {sample.get(0) & 255, sample.get(1) & 255, sample.get(2) & 255};
    }

    private static boolean near(int[] actual, int[] expected) {
        for (int i = 0; i < 3; i++) {
            if (Math.abs(actual[i] - expected[i]) > 2) return false;
        }
        return true;
    }

    private static void requireNear(String step, int[] actual, int[] expected) {
        if (!near(actual, expected)) {
            throw new IllegalStateException(step + ": " + Arrays.toString(actual)
                + ", expected " + Arrays.toString(expected));
        }
        Log.i(TAG, step + " " + Arrays.toString(actual));
    }

    private static Mesh createCube() {
        // Face-local corners repeat positions so UV can restart on each face.
        float[][] faces = {
            {-1,-1, 1,   1,-1, 1,   1,1, 1,  -1,1, 1},
            { 1,-1,-1,  -1,-1,-1,  -1,1,-1,   1,1,-1},
            {-1,-1,-1,  -1,-1, 1,  -1,1, 1,  -1,1,-1},
            { 1,-1, 1,   1,-1,-1,   1,1,-1,   1,1, 1},
            {-1, 1, 1,   1, 1, 1,   1,1,-1,  -1,1,-1},
            {-1,-1,-1,   1,-1,-1,   1,-1,1,  -1,-1,1}
        };
        float[] uv = {0,0, 1,0, 1,1, 0,1};
        float[] vertices = new float[24 * 5];
        short[] indices = new short[36];
        int[] local = {0,1,2,0,2,3};
        for (int face = 0; face < 6; face++) {
            for (int corner = 0; corner < 4; corner++) {
                int start = (face * 4 + corner) * 5;
                System.arraycopy(faces[face], corner * 3, vertices, start, 3);
                System.arraycopy(uv, corner * 2, vertices, start + 3, 2);
            }
            for (int i = 0; i < 6; i++) {
                indices[face * 6 + i] = (short) (face * 4 + local[i]);
            }
        }
        return new Mesh(vertices, indices);
    }

    private static int createChecker() {
        int[] texture = new int[1];
        glGenTextures(1, texture, 0);
        glBindTexture(GL_TEXTURE_2D, texture[0]);
        ByteBuffer texels = GlTools.bytes(8 * 8 * 4);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                boolean light = ((x ^ y) & 1) == 0;
                texels.put((byte) (light ? 238 : 53));
                texels.put((byte) (light ? 213 : 105));
                texels.put((byte) (light ? 105 : 169));
                texels.put((byte) 255);
            }
        }
        texels.flip();
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 8, 8, 0, GL_RGBA, GL_UNSIGNED_BYTE, texels);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        return texture[0];
    }

    private static final class Mesh {
        private final int vao;
        private final int count;
        private final boolean indexed;

        Mesh(float[] vertices, short[] indices) {
            int[] handles = new int[3];
            glGenVertexArrays(1, handles, 0);
            glGenBuffers(2, handles, 1);
            vao = handles[0];
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, handles[1]);
            FloatBuffer data = GlTools.bytes(vertices.length * 4).asFloatBuffer();
            data.put(vertices).flip();
            glBufferData(GL_ARRAY_BUFFER, vertices.length * 4, data, GL_STATIC_DRAW);
            glEnableVertexAttribArray(0);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0);
            glEnableVertexAttribArray(1);
            glVertexAttribPointer(1, 2, GL_FLOAT, false, 20, 12);
            indexed = indices != null;
            count = indexed ? indices.length : vertices.length / 5;
            if (indexed) {
                glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, handles[2]);
                ShortBuffer elements = GlTools.bytes(indices.length * 2).asShortBuffer();
                elements.put(indices).flip();
                glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices.length * 2, elements, GL_STATIC_DRAW);
            } else {
                glDeleteBuffers(1, handles, 2);
            }
            glBindVertexArray(0);
        }

        void draw() {
            glBindVertexArray(vao);
            if (indexed) glDrawElements(GL_TRIANGLES, count, GL_UNSIGNED_SHORT, 0);
            else glDrawArrays(GL_TRIANGLES, 0, count);
            glBindVertexArray(0);
        }
    }
}
