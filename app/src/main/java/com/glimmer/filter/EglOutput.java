package com.glimmer.filter;

import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.view.Surface;

/** A second render target (the video encoder's input surface) in the overlay's GL context. */
final class EglOutput {
    private EGLDisplay display;
    private EGLContext context;
    private EGLSurface surface;
    private Surface source;
    private EGLSurface prevDraw, prevRead;

    boolean ensure(Surface s) {
        if (s == source && surface != null) return true;
        release();
        display = EGL14.eglGetCurrentDisplay();
        context = EGL14.eglGetCurrentContext();
        int[] configId = new int[1];
        EGL14.eglQueryContext(display, context, EGL14.EGL_CONFIG_ID, configId, 0);
        int[] attrs = {EGL14.EGL_CONFIG_ID, configId[0], EGL14.EGL_NONE};
        EGLConfig[] configs = new EGLConfig[1];
        int[] n = new int[1];
        EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, n, 0);
        if (n[0] < 1) return false;
        surface = EGL14.eglCreateWindowSurface(display, configs[0], s, new int[]{EGL14.EGL_NONE}, 0);
        source = s;
        if (surface == null || surface == EGL14.EGL_NO_SURFACE) {
            surface = null;
            return false;
        }
        return true;
    }

    void begin() {
        prevDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW);
        prevRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ);
        EGL14.eglMakeCurrent(display, surface, surface, context);
    }

    void end(long presentationNs) {
        EGLExt.eglPresentationTimeANDROID(display, surface, presentationNs);
        EGL14.eglSwapBuffers(display, surface);
        EGL14.eglMakeCurrent(display, prevDraw, prevRead, context);
    }

    /** After a failed draw between begin() and end(): put the screen surface back so later frames go to the screen. */
    void restore() {
        if (display != null && prevDraw != null) EGL14.eglMakeCurrent(display, prevDraw, prevRead, context);
    }

    void release() {
        if (surface != null && display != null) {
            EGL14.eglDestroySurface(display, surface);
        }
        surface = null;
        source = null;
    }
}
