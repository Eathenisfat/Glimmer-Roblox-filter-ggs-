package com.glimmer.filter;

import android.opengl.GLSurfaceView;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;

/** Picks an RGBA8888 ES2 config that video encoders can also draw into (EGL_RECORDABLE_ANDROID). */
final class RecordableChooser implements GLSurfaceView.EGLConfigChooser {
    private static final int EGL_RECORDABLE_ANDROID = 0x3142;

    @Override
    public EGLConfig chooseConfig(EGL10 egl, EGLDisplay display) {
        EGLConfig c = pick(egl, display, true);
        return c != null ? c : pick(egl, display, false);
    }

    private static EGLConfig pick(EGL10 egl, EGLDisplay display, boolean recordable) {
        int[] attrs = recordable
                ? new int[]{EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_ALPHA_SIZE, 8, EGL10.EGL_RENDERABLE_TYPE, 4,
                        EGL_RECORDABLE_ANDROID, 1, EGL10.EGL_NONE}
                : new int[]{EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                        EGL10.EGL_ALPHA_SIZE, 8, EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_NONE};
        int[] n = new int[1];
        EGLConfig[] out = new EGLConfig[1];
        if (!egl.eglChooseConfig(display, attrs, out, 1, n) || n[0] < 1) return null;
        return out[0];
    }
}
