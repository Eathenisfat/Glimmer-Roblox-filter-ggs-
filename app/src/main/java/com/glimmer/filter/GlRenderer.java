package com.glimmer.filter;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.function.BiConsumer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Draws the captured frames through the filter shader. */
final class GlRenderer implements GLSurfaceView.Renderer {

    interface Callback {
        /** Called on the GL thread when the capture target is ready or resized. */
        void onSurface(Surface surface, int width, int height);
    }

    static final String VERT =
            "attribute vec2 aPos;\n"
          + "attribute vec2 aTex;\n"
          + "uniform mat4 uMat;\n"
          + "uniform float uHorizon;\n"
          + "varying vec2 vTex;\n"
          + "varying vec2 vUV;\n"
          + "varying vec2 vRefl;\n"
          + "varying float vHor;\n"
          + "void main(){\n"
          + "  gl_Position = vec4(aPos, 0.0, 1.0);\n"
          + "  vTex = (uMat * vec4(aTex, 0.0, 1.0)).xy;\n"
          + "  vUV = aTex;\n"
          + "  vRefl = (uMat * vec4(aTex.x, 2.0 * uHorizon - aTex.y, 0.0, 1.0)).xy;\n"
          + "  vHor = uHorizon;\n"
          + "}\n";

    static final String FRAG =
            "#extension GL_OES_EGL_image_external : require\n"
          + "precision mediump float;\n"
          + "varying vec2 vTex;\n"
          + "varying vec2 vUV;\n"
          + "varying vec2 vRefl;\n"
          + "varying float vHor;\n"
          + "uniform samplerExternalOES uTex;\n"
          + "uniform vec2 uTexel;\n"
          + "uniform float uSharpen, uContrast, uSat, uWarm, uGlow, uVig, uBright, uShadow, uHigh;\n"
          + "uniform float uGloss, uTintS, uTintH, uGammaD, uGlowD, uHaze, uGrain, uChroma, uTime;\n"
          + "vec3 tap(vec2 o){ return texture2D(uTex, vTex + o * uTexel).rgb; }\n"
          + "void main(){\n"
          + "  vec3 c;\n"
          + "  if (uChroma > 0.001) {\n"
          + "    vec2 fr = (vUV - 0.5) * uChroma * 6.0;\n"
          + "    c = vec3(tap(fr).r, tap(vec2(0.0)).g, tap(-fr).b);\n"
          + "  } else {\n"
          + "    c = tap(vec2(0.0));\n"
          + "  }\n"
          + "  if (uSharpen > 0.001) {\n"
          + "    vec3 n = tap(vec2(0.0,-1.0)); vec3 s = tap(vec2(0.0,1.0));\n"
          + "    vec3 w = tap(vec2(-1.0,0.0)); vec3 e = tap(vec2(1.0,0.0));\n"
          + "    vec3 mn = min(c, min(min(n,w), min(e,s)));\n"
          + "    vec3 mx = max(c, max(max(n,w), max(e,s)));\n"
          + "    vec3 amp = sqrt(clamp(min(mn, 1.0 - mx) / max(mx, vec3(0.0001)), 0.0, 1.0));\n"
          + "    vec3 wgt = amp * (-1.0 / mix(8.0, 5.0, uSharpen));\n"
          + "    vec3 sh = (c + (n + s + w + e) * wgt) / (1.0 + 4.0 * wgt);\n"
          + "    c = mix(c, sh, uSharpen);\n"
          + "  }\n"
          + "  if (uGlow > 0.001) {\n"
          + "    float gs = 1.0 + uGlowD;\n"
          + "    vec3 g = vec3(0.0);\n"
          + "    g += max(tap(vec2( 5.0, 0.0) * gs) - 0.65, 0.0);\n"
          + "    g += max(tap(vec2(-5.0, 0.0) * gs) - 0.65, 0.0);\n"
          + "    g += max(tap(vec2( 0.0, 5.0) * gs) - 0.65, 0.0);\n"
          + "    g += max(tap(vec2( 0.0,-5.0) * gs) - 0.65, 0.0);\n"
          + "    g += max(tap(vec2( 3.5, 3.5) * gs) - 0.65, 0.0);\n"
          + "    g += max(tap(vec2(-3.5, 3.5) * gs) - 0.65, 0.0);\n"
          + "    g += max(tap(vec2( 3.5,-3.5) * gs) - 0.65, 0.0);\n"
          + "    g += max(tap(vec2(-3.5,-3.5) * gs) - 0.65, 0.0);\n"
          + "    c += g * 0.125 * uGlow * 1.6;\n"
          + "  }\n"
          + "  if (uGloss > 0.001 && vUV.y < vHor) {\n"
          + "    float dep = clamp((vHor - vUV.y) / max(vHor, 0.01), 0.0, 1.0);\n"
          + "    vec2 sx = vec2(2.0, 0.0) * uTexel;\n"
          + "    vec3 rf = (texture2D(uTex, vRefl).rgb + texture2D(uTex, vRefl + sx).rgb + texture2D(uTex, vRefl - sx).rgb) / 3.0;\n"
          + "    float rl = dot(rf, vec3(0.2126, 0.7152, 0.0722));\n"
          + "    float fr2 = (1.0 - dep) * (1.0 - dep);\n"
          + "    c = mix(c, rf, 0.5 * uGloss * fr2 * smoothstep(0.2, 0.7, rl)) + vec3(0.02 * uGloss * fr2);\n"
          + "  }\n"
          + "  c.r += uWarm * 0.07; c.b -= uWarm * 0.07; c.g += uWarm * 0.015;\n"
          + "  float tl = dot(clamp(c, 0.0, 1.0), vec3(0.2126, 0.7152, 0.0722));\n"
          + "  c += uShadow * 0.22 * (1.0 - smoothstep(0.0, 0.55, tl));\n"
          + "  c += uHigh * 0.22 * smoothstep(0.45, 1.0, tl);\n"
          + "  c += vec3(uTintS * 0.06, 0.0, -uTintS * 0.06) * (1.0 - smoothstep(0.0, 0.6, tl));\n"
          + "  c += vec3(uTintH * 0.06, 0.0, -uTintH * 0.06) * smoothstep(0.4, 1.0, tl);\n"
          + "  if (abs(uGammaD) > 0.001) c = pow(max(c, vec3(0.0)), vec3(1.0 / (1.0 + uGammaD)));\n"
          + "  c = (c - 0.5) * uContrast + 0.5;\n"
          + "  float l = dot(c, vec3(0.2126, 0.7152, 0.0722));\n"
          + "  c = mix(vec3(l), c, uSat);\n"
          + "  c *= uBright;\n"
          + "  c = mix(c, vec3(0.72, 0.78, 0.88), uHaze * (0.25 + 0.75 * vUV.y) * 0.5);\n"
          + "  if (uGrain > 0.001) {\n"
          + "    float nz = fract(sin(dot(vUV * 400.0 + uTime, vec2(12.9898, 78.233))) * 43758.5453);\n"
          + "    c += (nz - 0.5) * uGrain * 0.25;\n"
          + "  }\n"
          + "  float d = length((vUV - 0.5) * vec2(1.25, 1.0));\n"
          + "  c *= 1.0 - uVig * smoothstep(0.35, 0.85, d);\n"
          + "  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);\n"
          + "}\n";

    private static final float[] QUAD = {
            // x, y, u, v
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f};

    /** Frames drawn so far; the HUD turns this into FPS. */
    static volatile int frames;
    private final float[] eff = new float[Prefs.COUNT];

    /** Set to ask for one filtered screenshot; delivered to shotSink on the GL thread. */
    static volatile boolean shotRequested;
    /** Set to ask for one frame without the filter, for the AI look; delivered to aiSink on the GL thread. */
    static volatile boolean aiRequested;
    static volatile java.util.function.Consumer<Bitmap> aiSink;
    /** Claude's picture request: 0 none, 1 plain frame, 2 frame with the filter. Delivered to grabSink on the GL thread. */
    static volatile int grabMode;
    static volatile java.util.function.Consumer<Bitmap> grabSink;
    /** Gets (filtered, original-or-null). */
    static volatile BiConsumer<Bitmap, Bitmap> shotSink;
    private static final float[] NEUTRAL = {0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f, 0f};
    private long lastEncNs;
    private final EglOutput eglOut = new EglOutput();

    private final GLSurfaceView view;
    private final Callback callback;
    private final FloatBuffer quad;
    private final float[] texMatrix = new float[16];

    private int[] fxLoc;
    private final float[] fxEff = new float[Effects.COUNT];
    private static final float[] NEUTRAL_FX = new float[Effects.COUNT];
    private int program, aPos, aTex, uMat, uTexel, uTex;
    private int uSharpen, uContrast, uSat, uWarm, uGlow, uVig, uBright, uShadow, uHigh;
    private int textureId;
    private SurfaceTexture surfaceTexture;
    private Surface surface;
    private int width = 1, height = 1;

    GlRenderer(GLSurfaceView view, Callback callback) {
        this.view = view;
        this.callback = callback;
        quad = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(QUAD).position(0);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        program = link(compile(GLES20.GL_VERTEX_SHADER, VERT), compile(GLES20.GL_FRAGMENT_SHADER, FRAG));
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aTex = GLES20.glGetAttribLocation(program, "aTex");
        uMat = GLES20.glGetUniformLocation(program, "uMat");
        uTexel = GLES20.glGetUniformLocation(program, "uTexel");
        uTex = GLES20.glGetUniformLocation(program, "uTex");
        uSharpen = GLES20.glGetUniformLocation(program, "uSharpen");
        uContrast = GLES20.glGetUniformLocation(program, "uContrast");
        uSat = GLES20.glGetUniformLocation(program, "uSat");
        uWarm = GLES20.glGetUniformLocation(program, "uWarm");
        uGlow = GLES20.glGetUniformLocation(program, "uGlow");
        uVig = GLES20.glGetUniformLocation(program, "uVig");
        uBright = GLES20.glGetUniformLocation(program, "uBright");
        uShadow = GLES20.glGetUniformLocation(program, "uShadow");
        uHigh = GLES20.glGetUniformLocation(program, "uHigh");
        fxLoc = locateFx(program);

        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        textureId = tex[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        surfaceTexture = new SurfaceTexture(textureId);
        surfaceTexture.setOnFrameAvailableListener(t -> view.requestRender());
        surface = new Surface(surfaceTexture);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = Math.max(1, w);
        height = Math.max(1, h);
        GLES20.glViewport(0, 0, width, height);
        surfaceTexture.setDefaultBufferSize(width, height);
        eglOut.release();
        ClipRecorder cr = ClipRecorder.current;
        if (cr != null) cr.onSize(width, height);
        callback.onSurface(surface, width, height);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        try {
            surfaceTexture.updateTexImage();
        } catch (RuntimeException e) {
            return; // no frame yet
        }
        surfaceTexture.getTransformMatrix(texMatrix);

        if (aiRequested) {
            aiRequested = false;
            drawScene(true); // the plain frame, so the AI judges the real scene
            Bitmap plain = readPixels();
            java.util.function.Consumer<Bitmap> ai = aiSink;
            if (ai != null) ai.accept(plain); else plain.recycle();
        }
        int gm = grabMode;
        if (gm != 0) {
            grabMode = 0;
            drawScene(gm == 1);
            Bitmap grabbed = readPixels();
            java.util.function.Consumer<Bitmap> gs = grabSink;
            if (gs != null) gs.accept(grabbed); else grabbed.recycle();
        }
        if (shotRequested) {
            shotRequested = false;
            // Draw the plain frame first (if wanted), read it, then the filtered one on top.
            Bitmap raw = null;
            if (Prefs.rawShot) {
                drawScene(true);
                raw = readPixels();
            }
            drawScene(false);
            Bitmap filtered = readPixels();
            BiConsumer<Bitmap, Bitmap> sink = shotSink;
            if (sink != null) sink.accept(filtered, raw);
            else { filtered.recycle(); if (raw != null) raw.recycle(); }
        } else {
            drawScene(false);
        }
        frames++;

        ClipRecorder cr = ClipRecorder.current;
        Surface vs = cr != null ? cr.videoSurface : null;
        long ts = surfaceTexture.getTimestamp();
        // Keep clips at the chosen FPS: skip frames that come too soon after the last one kept
        // (30 FPS clips, and 60 FPS clips on 90/120 Hz screens).
        boolean dueForClip = cr == null
                || ts - lastEncNs >= 1_000_000_000L / cr.fps - 4_000_000L || ts < lastEncNs;
        if (vs != null && vs.isValid() && !dueForClip) {
            // keep the encoder surface as it is; just don't send this frame
        } else if (vs != null && vs.isValid()) {
            lastEncNs = ts;
            try {
                if (eglOut.ensure(vs)) {
                    eglOut.begin();
                    GLES20.glViewport(0, 0, cr.encW, cr.encH);
                    drawScene(false);
                    eglOut.end(ts);
                    GLES20.glViewport(0, 0, width, height);
                } else {
                    cr.fail();
                }
            } catch (RuntimeException e) {
                cr.fail();
            }
        } else {
            eglOut.release();
        }
    }

    private Bitmap readPixels() {
        ByteBuffer px = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder());
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px);
        Bitmap raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        px.position(0);
        raw.copyPixelsFromBuffer(px);
        Matrix flip = new Matrix();
        flip.preScale(1f, -1f);
        Bitmap out = Bitmap.createBitmap(raw, 0, 0, width, height, flip, false);
        raw.recycle();
        return out;
    }

    private void drawScene(boolean neutral) {
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glUniform1i(uTex, 0);
        GLES20.glUniformMatrix4fv(uMat, 1, false, texMatrix, 0);
        GLES20.glUniform2f(uTexel, 1f / width, 1f / height);

        float[] v = neutral ? NEUTRAL : Prefs.values;
        System.arraycopy(v, 0, eff, 0, Prefs.COUNT);
        if (Prefs.saver && !neutral) {
            eff[0] *= Saver.sharpScale;
            eff[4] *= Saver.glowScale;
        }
        v = eff;
        GLES20.glUniform1f(uSharpen, v[0]);
        GLES20.glUniform1f(uContrast, v[1]);
        GLES20.glUniform1f(uSat, v[2]);
        GLES20.glUniform1f(uWarm, v[3]);
        GLES20.glUniform1f(uGlow, v[4]);
        GLES20.glUniform1f(uVig, v[5]);
        GLES20.glUniform1f(uBright, v[6]);
        GLES20.glUniform1f(uShadow, v[7]);
        GLES20.glUniform1f(uHigh, v[8]);

        // Extra effects (all post-processing on the picture; nothing touches Roblox itself).
        float[] fx = neutral ? NEUTRAL_FX : Prefs.fxValues;
        System.arraycopy(fx, 0, fxEff, 0, Effects.COUNT);
        if (Prefs.saver && !neutral && Saver.glowScale == 0f) {
            fxEff[0] = 0f; // when the phone is hot, drop the costly ones (ground gloss, color fringe)
            fxEff[8] = 0f;
        }
        setFx(fxLoc, fxEff, (frames % 600) * 1.7f);

        quad.position(0);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(aPos);
        quad.position(2);
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(aTex);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    /** Finds the extra-effect uniforms (plus time) in a program. */
    static int[] locateFx(int program) {
        int[] loc = new int[Effects.COUNT + 1];
        for (int i = 0; i < Effects.COUNT; i++) loc[i] = GLES20.glGetUniformLocation(program, Effects.UNIFORMS[i]);
        loc[Effects.COUNT] = GLES20.glGetUniformLocation(program, "uTime");
        return loc;
    }

    static void setFx(int[] loc, float[] fx, float time) {
        for (int i = 0; i < Effects.COUNT; i++) GLES20.glUniform1f(loc[i], fx[i]);
        GLES20.glUniform1f(loc[Effects.COUNT], time);
    }

    void release() {
        try { eglOut.release(); } catch (RuntimeException ignored) {}
        if (surface != null) surface.release();
        if (surfaceTexture != null) surfaceTexture.release();
        surface = null;
        surfaceTexture = null;
    }

    static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(s);
            GLES20.glDeleteShader(s);
            throw new RuntimeException("Shader compile failed: " + log);
        }
        return s;
    }

    static int link(int vs, int fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, vs);
        GLES20.glAttachShader(p, fs);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(p);
            GLES20.glDeleteProgram(p);
            throw new RuntimeException("Program link failed: " + log);
        }
        return p;
    }
}
