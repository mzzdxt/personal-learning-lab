package dev.learninglab.opengl

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

fun createTriangleSurface(context: Context): GLSurfaceView =
    GLSurfaceView(context).apply {
        setEGLContextClientVersion(3)
        setRenderer(TriangleRenderer())
        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
    }

class TriangleRenderer : GLSurfaceView.Renderer {
    private var program = 0
    private var vertexArray = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program = link(VERTEX, FRAGMENT)
        val arrays = IntArray(1)
        GLES30.glGenVertexArrays(1, arrays, 0)
        vertexArray = arrays[0]
        check(vertexArray != 0) { "Could not allocate a vertex array" }
        GLES30.glClearColor(0.05f, 0.10f, 0.20f, 1f)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glUseProgram(program)
        GLES30.glBindVertexArray(vertexArray)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        check(shader != 0) { "Could not allocate a shader" }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == GLES30.GL_FALSE) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            error("Shader compilation failed: $log")
        }
        return shader
    }

    private fun link(vertexSource: String, fragmentSource: String): Int {
        val vertex = compile(GLES30.GL_VERTEX_SHADER, vertexSource)
        try {
            val fragment = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
            try {
                val linked = GLES30.glCreateProgram()
                check(linked != 0) { "Could not allocate a program" }
                GLES30.glAttachShader(linked, vertex)
                GLES30.glAttachShader(linked, fragment)
                GLES30.glLinkProgram(linked)
                val status = IntArray(1)
                GLES30.glGetProgramiv(linked, GLES30.GL_LINK_STATUS, status, 0)
                if (status[0] == GLES30.GL_FALSE) {
                    val log = GLES30.glGetProgramInfoLog(linked)
                    GLES30.glDeleteProgram(linked)
                    error("Program linking failed: $log")
                }
                return linked
            } finally {
                GLES30.glDeleteShader(fragment)
            }
        } finally {
            GLES30.glDeleteShader(vertex)
        }
    }

    private companion object {
        val VERTEX = """
            #version 300 es
            void main() {
                vec2 positions[3] = vec2[3](
                    vec2(-0.8, -0.7), vec2(0.8, -0.7), vec2(0.0, 0.8)
                );
                gl_Position = vec4(positions[gl_VertexID], 0.0, 1.0);
            }
        """.trimIndent()

        val FRAGMENT = """
            #version 300 es
            precision highp float;
            out vec4 color;
            void main() {
                color = vec4(1.0, 0.0, 0.0, 1.0);
            }
        """.trimIndent()
    }
}
