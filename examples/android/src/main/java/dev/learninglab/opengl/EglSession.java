package dev.learninglab.opengl;

import static android.opengl.EGL14.*;

import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.util.Log;
import android.view.Surface;

import java.util.ArrayList;
import java.util.List;

/** EGL 对象由创建会话的工作线程拥有。窗口对应的 Android Surface 由调用者管理。 */
final class EglSession implements AutoCloseable {
    private static final int EGL_OPENGL_ES3_BIT_KHR = 0x0040;
    private static final int EGL_RECORDABLE_ANDROID = 0x3142;
    private final List<EGLSurface> windows = new ArrayList<>();
    private EGLDisplay display = EGL_NO_DISPLAY;
    private EGLContext context = EGL_NO_CONTEXT;
    private EGLConfig config;
    private boolean initialized;

    EglSession(boolean recordable) {
        try {
            display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
            require(display != EGL_NO_DISPLAY, "eglGetDisplay");
            int[] version = new int[2];
            require(eglInitialize(display, version, 0, version, 1), "eglInitialize");
            initialized = true;
            require(eglBindAPI(EGL_OPENGL_ES_API), "eglBindAPI");
            int[] attributes = {
                EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
                EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8,
                recordable ? EGL_RECORDABLE_ANDROID : EGL_NONE, 1, EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] count = new int[1];
            require(eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0),
                "eglChooseConfig");
            if (count[0] == 0) throw new IllegalStateException("No matching EGLConfig");
            config = configs[0];
            context = eglCreateContext(display, config, EGL_NO_CONTEXT,
                new int[] {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE}, 0);
            require(context != EGL_NO_CONTEXT, "eglCreateContext");
            Log.i(PipelineRenderer.TAG, "EGL " + version[0] + "." + version[1]
                + " vendor=" + eglQueryString(display, EGL_VENDOR) + " recordable=" + recordable);
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    EGLSurface window(Surface surface) {
        EGLSurface result = eglCreateWindowSurface(display, config, surface,
            new int[] {EGL_NONE}, 0);
        require(result != EGL_NO_SURFACE, "eglCreateWindowSurface");
        windows.add(result);
        return result;
    }

    void current(EGLSurface surface) {
        require(eglMakeCurrent(display, surface, surface, context), "eglMakeCurrent");
    }

    void swap(EGLSurface surface) {
        require(eglSwapBuffers(display, surface), "eglSwapBuffers");
    }

    void presentationTime(EGLSurface surface, long timeNs) {
        require(EGLExt.eglPresentationTimeANDROID(display, surface, timeNs), "eglPresentationTimeANDROID");
    }

    private static void require(boolean ok, String operation) {
        if (!ok) {
            throw new IllegalStateException(operation + ": EGL error 0x"
                + Integer.toHexString(eglGetError()));
        }
    }

    @Override public void close() {
        if (initialized) {
            eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
            for (EGLSurface window : windows) eglDestroySurface(display, window);
            windows.clear();
            if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
            eglTerminate(display);
            eglReleaseThread();
            initialized = false;
        }
    }
}
