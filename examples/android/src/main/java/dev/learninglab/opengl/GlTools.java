package dev.learninglab.opengl;

import static android.opengl.GLES30.*;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

final class GlTools {
    private GlTools() {}

    static ByteBuffer bytes(int size) {
        return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
    }

    static int shader(int type, String text) {
        int shader = glCreateShader(type);
        if (shader == 0) {
            check("glCreateShader");
            throw new IllegalStateException("glCreateShader returned 0");
        }
        glShaderSource(shader, text);
        glCompileShader(shader);
        int[] status = new int[1];
        glGetShaderiv(shader, GL_COMPILE_STATUS, status, 0);
        if (status[0] != GL_TRUE) {
            String log = glGetShaderInfoLog(shader);
            glDeleteShader(shader);
            throw new ShaderCompilationException(log);
        }
        return shader;
    }

    static int program(String vertexSource, String fragmentSource) {
        int vertex = shader(GL_VERTEX_SHADER, vertexSource);
        int fragment = 0;
        int program = 0;
        try {
            fragment = shader(GL_FRAGMENT_SHADER, fragmentSource);
            program = glCreateProgram();
            glAttachShader(program, vertex);
            glAttachShader(program, fragment);
            glLinkProgram(program);
            int[] status = new int[1];
            glGetProgramiv(program, GL_LINK_STATUS, status, 0);
            if (status[0] != GL_TRUE) {
                throw new IllegalStateException("Program link failed: " + glGetProgramInfoLog(program));
            }
            glDetachShader(program, vertex);
            glDetachShader(program, fragment);
            return program;
        } catch (RuntimeException failure) {
            if (program != 0) glDeleteProgram(program);
            throw failure;
        } finally {
            glDeleteShader(vertex);
            if (fragment != 0) glDeleteShader(fragment);
        }
    }

    static void check(String work) {
        int error = glGetError();
        if (error != GL_NO_ERROR) {
            throw new IllegalStateException(work + ": GL error 0x" + Integer.toHexString(error));
        }
    }

    static boolean hasExtension(String name) {
        int[] count = new int[1];
        glGetIntegerv(GL_NUM_EXTENSIONS, count, 0);
        for (int i = 0; i < count[0]; i++) {
            if (name.equals(glGetStringi(GL_EXTENSIONS, i))) return true;
        }
        return false;
    }

    static final class ShaderCompilationException extends IllegalStateException {
        ShaderCompilationException(String log) {
            super("Shader compilation failed: " + log);
        }
    }
}
