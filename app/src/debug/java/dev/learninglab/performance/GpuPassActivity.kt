package dev.learninglab.performance

import android.app.Activity
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import java.nio.ByteBuffer
import java.util.zip.CRC32
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GpuPassActivity : Activity() {
    private lateinit var surface: GLSurfaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra("gpu_token").orEmpty()
        val passes = when (intent.getStringExtra("gpu_mode")) {
            "overdraw" -> 9
            "single" -> 1
            else -> error("Use overdraw or single")
        }
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 0, 0)
            holder.setFixedSize(512, 512)
            setRenderer(PassRenderer(token, passes) { renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY })
            keepScreenOn = true
        }
        setContentView(surface)
    }

    override fun onResume() {
        super.onResume()
        surface.onResume()
    }

    override fun onPause() {
        surface.onPause()
        super.onPause()
    }
}

private class PassRenderer(
    private val token: String,
    private val passes: Int,
    private val finished: () -> Unit,
) : GLSurfaceView.Renderer {
    private var program = 0
    private var timeUniform = -1
    private var frame = 0
    private var width = 0
    private var height = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        frame = 0
        val vertex = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragment = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertex)
        GLES30.glAttachShader(program, fragment)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        check(status[0] == GLES30.GL_TRUE) { GLES30.glGetProgramInfoLog(program) }
        GLES30.glDeleteShader(vertex)
        GLES30.glDeleteShader(fragment)
        GLES30.glUseProgram(program)
        timeUniform = GLES30.glGetUniformLocation(program, "phase")
        check(timeUniform >= 0)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DITHER)
        Log.i("GpuLab", "token=$token renderer=${GLES30.glGetString(GLES30.GL_RENDERER)}")
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width
        this.height = height
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (frame >= 60) return
        frame += 1
        val begin = SystemClock.elapsedRealtimeNanos()
        GLES30.glUniform1f(timeUniform, frame.toFloat() / 50f)
        Trace.beginSection("GpuLab/submit")
        try {
            repeat(passes) { GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3) }
        } finally {
            Trace.endSection()
        }
        val submitted = SystemClock.elapsedRealtimeNanos()
        Trace.beginSection("GpuLab/fence")
        try {
            val fence = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
            check(fence != 0L)
            val status = GLES30.glClientWaitSync(fence, GLES30.GL_SYNC_FLUSH_COMMANDS_BIT, 3_000_000_000L)
            GLES30.glDeleteSync(fence)
            check(status == GLES30.GL_ALREADY_SIGNALED || status == GLES30.GL_CONDITION_SATISFIED) { "Fence status $status" }
        } finally {
            Trace.endSection()
        }
        val end = SystemClock.elapsedRealtimeNanos()
        Log.i("GpuLab", "token=$token frame=$frame width=$width height=$height passes=$passes submit_ns=${submitted - begin} fence_ns=${end - submitted}")
        if (frame == 60) {
            val pixels = ByteBuffer.allocateDirect(width * height * 4)
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
            check(GLES30.glGetError() == GLES30.GL_NO_ERROR)
            val checksum = CRC32()
            checksum.update(pixels)
            Log.i("GpuLab", "token=$token done=true framebuffer_crc=${checksum.value}")
            finished()
        }
    }

    private fun compileShader(kind: Int, source: String): Int {
        val shader = GLES30.glCreateShader(kind)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES30.GL_TRUE) { GLES30.glGetShaderInfoLog(shader) }
        return shader
    }
}

private const val VERTEX_SHADER = """#version 300 es
void main() {
    vec2 p[3] = vec2[3](vec2(-1.0, -1.0), vec2(3.0, -1.0), vec2(-1.0, 3.0));
    gl_Position = vec4(p[gl_VertexID], 0.0, 1.0);
}
"""

private const val FRAGMENT_SHADER = """#version 300 es
precision highp float;
uniform float phase;
out vec4 color;
void main() {
    vec2 p = gl_FragCoord.xy * 0.002;
    float noise = p.x + p.y + phase;
    for (int i = 0; i < 14; ++i) {
        noise = fract(noise * 1.63 + p.x * p.y + 0.17);
    }
    color = vec4(noise, p.x, p.y, 1.0);
}
"""
