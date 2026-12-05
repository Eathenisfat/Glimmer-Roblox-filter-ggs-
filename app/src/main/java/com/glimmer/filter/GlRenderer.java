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
        /**
         * Called on the GL thread when the capture target is ready or resized. {@code releaseOld}, when not
         * null, frees the previous capture target: run it only AFTER the capture was switched to {@code surface}.
         */
        void onSurface(Surface surface, int width, int height, Runnable releaseOld);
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
          + "#ifdef GL_FRAGMENT_PRECISION_HIGH\n"
          + "#define HP highp\n"
          + "#else\n"
          + "#define HP mediump\n"
          + "#endif\n"
          + "varying vec2 vTex;\n"
          + "varying vec2 vUV;\n"
          + "varying vec2 vRefl;\n"
          + "varying float vHor;\n"
          + "uniform samplerExternalOES uTex;\n"
          + "#ifdef SMART\n"
          + "uniform sampler2D uMap;\n"
          + "uniform sampler2D uLut;\n"
          + "uniform mat3 uCb;\n"
          + "#endif\n"
          + "uniform vec2 uTexel;\n"
          + "uniform float uSharpen, uContrast, uSat, uWarm, uGlow, uVig, uBright, uShadow, uHigh;\n"
          + "uniform float uGloss, uTintS, uTintH, uGammaD, uGlowD, uHaze, uGrain, uChroma, uTime;\n"
          + "#ifdef SMART\n"
          + "uniform float uLocal, uFxaa, uVis, uLutAmt, uCbOn;\n"
          + "#endif\n"
          + "vec3 tap(vec2 o){ return texture2D(uTex, vTex + o * uTexel).rgb; }\n"
          + "float lum(vec3 c){ return dot(c, vec3(0.2126, 0.7152, 0.0722)); }\n"
          + "#ifdef SMART\n"
          // Color look: 16x16x16 cube unrolled to 256x16 (x = blue*16 + red, y = green), blue blended by hand.
          + "vec3 lutLook(vec3 c){\n"
          + "  c = clamp(c, 0.0, 1.0);\n"
          + "  HP float bz = c.b * 15.0;\n"
          + "  HP float s0 = floor(bz);\n"
          + "  HP float s1 = min(s0 + 1.0, 15.0);\n"
          + "  HP float fb = bz - s0;\n"
          + "  HP float px = c.r * 15.0 + 0.5;\n"
          + "  HP float v = (c.g * 15.0 + 0.5) / 16.0;\n"
          + "  vec3 a = texture2D(uLut, vec2((s0 * 16.0 + px) / 256.0, v)).rgb;\n"
          + "  vec3 b = texture2D(uLut, vec2((s1 * 16.0 + px) / 256.0, v)).rgb;\n"
          + "  return mix(a, b, fb);\n"
          + "}\n"
          + "#endif\n"
          + "void main(){\n"
          + "  vec3 c;\n"
          + "  if (uChroma > 0.001) {\n"
          + "    vec2 fr = (vUV - 0.5) * uChroma * 6.0;\n"
          + "    c = vec3(tap(fr).r, tap(vec2(0.0)).g, tap(-fr).b);\n"
          + "  } else {\n"
          + "    c = tap(vec2(0.0));\n"
          + "  }\n"
          + "#ifdef SMART\n"
          // Smooth jagged edges: FXAA-lite (corner taps, blur along the edge). Flat areas are left alone.
          + "  if (uFxaa > 0.5) {\n"
          + "    float lM = lum(c);\n"
          + "    float lNW = lum(tap(vec2(-1.0,-1.0))); float lNE = lum(tap(vec2(1.0,-1.0)));\n"
          + "    float lSW = lum(tap(vec2(-1.0,1.0)));  float lSE = lum(tap(vec2(1.0,1.0)));\n"
          + "    float lMin = min(lM, min(min(lNW, lNE), min(lSW, lSE)));\n"
          + "    float lMax = max(lM, max(max(lNW, lNE), max(lSW, lSE)));\n"
          + "    if (lMax - lMin > max(0.04, lMax * 0.125)) {\n"
          + "      vec2 dir = vec2(-((lNW + lNE) - (lSW + lSE)), (lNW + lSW) - (lNE + lSE));\n"
          + "      float dr = max((lNW + lNE + lSW + lSE) * 0.03125, 0.0078125);\n"
          + "      dir = clamp(dir / (min(abs(dir.x), abs(dir.y)) + dr), -8.0, 8.0);\n"
          + "      vec3 fa = 0.5 * (tap(dir * (1.0 / 3.0 - 0.5)) + tap(dir * (2.0 / 3.0 - 0.5)));\n"
          + "      vec3 fb = fa * 0.5 + 0.25 * (tap(dir * -0.5) + tap(dir * 0.5));\n"
          + "      float lB = lum(fb);\n"
          + "      c = (lB < lMin || lB > lMax) ? fa : fb;\n"
          + "    }\n"
          + "  }\n"
          + "#endif\n"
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
          + "#ifdef SMART\n"
          // Visibility boost: thin dark outline on the darker side of an edge (4 taps).
          + "  if (uVis > 0.001) {\n"
          + "    float l0 = lum(c);\n"
          + "    float vn = lum(tap(vec2(0.0,-1.5))); float vs = lum(tap(vec2(0.0,1.5)));\n"
          + "    float vw = lum(tap(vec2(-1.5,0.0))); float ve = lum(tap(vec2(1.5,0.0)));\n"
          + "    float edge = smoothstep(0.06, 0.25, max(abs(vn - vs), abs(vw - ve)))\n"
          + "               * smoothstep(-0.01, 0.05, (vn + vs + vw + ve) * 0.25 - l0);\n"
          + "    c *= 1.0 - uVis * 0.7 * edge;\n"
          + "  }\n"
          + "#endif\n"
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
          + "#ifdef SMART\n"
          // Lift dark areas: gain from the smoothed brightness map, mostly on dark pixels; bright ones stay.
          + "  if (uLocal > 0.001) {\n"
          + "    float lb = texture2D(uMap, vUV).r;\n"
          + "    float gain = clamp(0.45 / max(lb, 0.05), 1.0, 2.0);\n"
          + "    float m = 1.0 + (gain - 1.0) * uLocal * 0.8 * (1.0 - smoothstep(0.35, 0.9, lum(c)));\n"
          + "    c = c * m + (m - 1.0) * 0.01;\n"
          + "  }\n"
          + "#endif\n"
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
          + "#ifdef SMART\n"
          + "  if (uLutAmt > 0.001) c = mix(c, lutLook(c), uLutAmt);\n"
          + "  if (uCbOn > 0.5) c = clamp(uCb * clamp(c, 0.0, 1.0), 0.0, 1.0);\n"
          + "#endif\n"
          + "  c = mix(c, vec3(0.72, 0.78, 0.88), uHaze * (0.25 + 0.75 * vUV.y) * 0.5);\n"
          + "  if (uGrain > 0.001) {\n"
          + "    float nz = fract(sin(dot(vUV * 400.0 + uTime, vec2(12.9898, 78.233))) * 43758.5453);\n"
          + "    c += (nz - 0.5) * uGrain * 0.25;\n"
          + "  }\n"
          + "  float d = length((vUV - 0.5) * vec2(1.25, 1.0));\n"
          + "  c *= 1.0 - uVig * smoothstep(0.35, 0.85, d);\n"
          + "  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);\n"
          + "}\n";

    /**
     * Scene probe: draws the screen into a tiny 32 x 18 picture, each pixel the average of 16 taps over
     * its cell. Runs only every few frames and only while an auto feature is on.
     */
    /** The same shader with the Smart picture steps compiled in (used only while one of them is active). */
    static final String FRAG_SMART = FRAG.replace("#extension GL_OES_EGL_image_external : require\n",
            "#extension GL_OES_EGL_image_external : require\n#define SMART\n");

    static final String PROBE_FRAG =
            "#extension GL_OES_EGL_image_external : require\n"
          + "precision mediump float;\n"
          + "varying vec2 vUV;\n"
          + "uniform samplerExternalOES uTex;\n"
          + "uniform mat4 uProbeMat;\n"
          + "uniform vec2 uCell;\n"
          + "void main(){\n"
          + "  vec3 s = vec3(0.0);\n"
          + "  for (int j = 0; j < 4; j++) {\n"
          + "    for (int i = 0; i < 4; i++) {\n"
          + "      vec2 o = (vec2(float(i), float(j)) + 0.5) / 4.0 - 0.5;\n"
          + "      s += texture2D(uTex, (uProbeMat * vec4(vUV + o * uCell, 0.0, 1.0)).xy).rgb;\n"
          + "    }\n"
          + "  }\n"
          + "  gl_FragColor = vec4(s / 16.0, 1.0);\n"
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
    /** Gets (filtered, original-or-null). */
    static volatile BiConsumer<Bitmap, Bitmap> shotSink;
    private static final float[] NEUTRAL = {0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f, 0f};
    private long lastEncNs;
    private final EglOutput eglOut = new EglOutput();

    private final GLSurfaceView view;
    private final Callback callback;
    private final FloatBuffer quad;
    private final float[] texMatrix = new float[16];

    /** A linked filter program and where its uniforms are. */
    static final class Prog {
        int id, aPos, aTex, uMat, uTexel, uTex;
        final int[] sl = new int[9];   // the nine slider uniforms
        int[] fx, smartLoc;

        static Prog load(String frag) {
            Prog p = new Prog();
            p.id = build(VERT, frag);
            p.aPos = GLES20.glGetAttribLocation(p.id, "aPos");
            p.aTex = GLES20.glGetAttribLocation(p.id, "aTex");
            p.uMat = GLES20.glGetUniformLocation(p.id, "uMat");
            p.uTexel = GLES20.glGetUniformLocation(p.id, "uTexel");
            p.uTex = GLES20.glGetUniformLocation(p.id, "uTex");
            String[] n = {"uSharpen", "uContrast", "uSat", "uWarm", "uGlow", "uVig", "uBright", "uShadow", "uHigh"};
            for (int i = 0; i < 9; i++) p.sl[i] = GLES20.glGetUniformLocation(p.id, n[i]);
            p.fx = locateFx(p.id);
            p.smartLoc = locateSmart(p.id);   // -1 (ignored) in the plain program
            return p;
        }
    }
    /** Plain program = exactly the v0.5.0 picture. The Smart one is built the first time a smart step is needed. */
    private Prog legacy, smartProg;
    private boolean smartFailed;
    private final float[] smart = new float[SmartFx.COUNT];
    private final float[] cbMat = new float[9];
    private int mapTex, lutTex, lutUploaded = -1;
    private final byte[] mapBytes = new byte[LocalMap.COUNT];
    private final ByteBuffer mapBuf = ByteBuffer.allocateDirect(LocalMap.COUNT).order(ByteOrder.nativeOrder());

    // Scene probe (auto brightness, lift dark areas, auto look)
    private final AutoExposure autoExp = new AutoExposure();
    private final SceneLook sceneLook = new SceneLook();
    private final LocalMap localMap = new LocalMap();
    /** v1.0 "Sharpen less while moving": scale for the Sharpen value (exactly 1 when off). */
    private final MotionSharp motion = new MotionSharp();
    private final float[] probeLuma = new float[SceneStats.COUNT];
    private final byte[] probeBytes = new byte[SceneStats.COUNT * 4];
    private final ByteBuffer probeBuf = ByteBuffer.allocateDirect(SceneStats.COUNT * 4).order(ByteOrder.nativeOrder());
    private int probeProg, probeAPos, probeATex, probeUTex, probeUMat, probeUCell;
    // Two probe targets used in turn: we read the one drawn on the PREVIOUS probe, so glReadPixels does not
    // have to wait for the draw we just issued. The results are therefore one probe (~0.1 s) old.
    private final int[] probeFbo = new int[2], probeTex = new int[2];
    private int probeCur;
    private boolean probeHavePrev;
    private boolean probeDead, probeWasOn, mapDirty;
    private int probeFrame;
    private long lastProbeNs;
    private final float[] fxEff = new float[Effects.COUNT];
    private static final float[] NEUTRAL_FX = new float[Effects.COUNT];
    private int textureId;
    private SurfaceTexture surfaceTexture;
    private Surface surface;
    private Surface oldSurface;              // previous capture target, still in use until the switch; guarded by this
    private SurfaceTexture oldTexture;
    private int width = 1, height = 1;

    GlRenderer(GLSurfaceView view, Callback callback) {
        this.view = view;
        this.callback = callback;
        quad = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(QUAD).position(0);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        // A new GL context: the old GL objects are gone with the old context, but the old
        // SurfaceTexture / Surface are Java objects that must be released by hand. The capture may still
        // be drawing into them, so they are only released once it has switched (see onSurfaceChanged).
        synchronized (this) {
            if (oldSurface == null && oldTexture == null) {
                oldSurface = surface;
                oldTexture = surfaceTexture;
            } else {
                // Still waiting to hand over an older pair: this one was never given to the capture.
                if (surface != null) surface.release();
                if (surfaceTexture != null) surfaceTexture.release();
            }
        }
        surface = null;
        surfaceTexture = null;
        legacy = Prog.load(FRAG);
        smartProg = null;
        smartFailed = false;

        // Always-valid helper textures for the color look and the brightness map (units 1 and 2),
        // so a sampler can never point at the wrong kind of texture.
        mapTex = makeTexture(1, LocalMap.W, LocalMap.H, GLES20.GL_LUMINANCE, flatMap());
        lutTex = makeTexture(2, LutBuilder.WIDTH, LutBuilder.HEIGHT, GLES20.GL_RGBA, wrap(LutBuilder.build(0)));
        lutUploaded = 0;
        probeProg = 0; probeFbo[0] = 0; probeFbo[1] = 0; probeTex[0] = 0; probeTex[1] = 0; probeHavePrev = false;
        probeDead = false; probeWasOn = false; mapDirty = false;
        motion.reset();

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
        callback.onSurface(surface, width, height, takeOld());
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        try {
            surfaceTexture.updateTexImage();
        } catch (RuntimeException e) {
            return; // no frame yet
        }
        surfaceTexture.getTransformMatrix(texMatrix);
        // Frame timing for stutter details: only when it is switched on and Roblox is in front.
        if (FrameTimer.on()) FrameTimer.frame(surfaceTexture.getTimestamp()); else FrameTimer.idle();
        updateProbe();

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
                // Don't leave the encoder surface current (later frames would never reach the screen).
                try { eglOut.restore(); } catch (RuntimeException ignored) {}
                GLES20.glViewport(0, 0, width, height);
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
        float[] v = neutral ? NEUTRAL : Prefs.values;
        System.arraycopy(v, 0, eff, 0, Prefs.COUNT);
        if (!neutral) {
            // Auto look first (slow blend toward the presets), then auto brightness offsets (CPU only).
            if (Prefs.autoLook && Prefs.autoLookAmt > 0) sceneLook.apply(eff, Prefs.autoLookAmt / 100f);
            if (Prefs.autoExposure && !autoExp.isIdle()) {
                eff[6] = clamp(eff[6] + autoExp.dBright, 0.6f, 1.45f);
                eff[7] = clamp(eff[7] + autoExp.dShadow, -1f, 1f);
                eff[1] = clamp(eff[1] + autoExp.dContrast, 0.6f, 1.4f);
            }
        }
        if (Prefs.saver && !neutral) {
            eff[0] *= Saver.sharpScale;
            eff[4] *= Saver.glowScale;
        }
        // Sharpen less while moving (CPU only; the scale is exactly 1 when the switch is off).
        if (!neutral && Prefs.motionSharp) eff[0] *= motion.scale();
        v = eff;

        // Extra effects (all post-processing on the picture; nothing touches Roblox itself).
        float[] fx = neutral ? NEUTRAL_FX : Prefs.fxValues;
        System.arraycopy(fx, 0, fxEff, 0, Effects.COUNT);
        boolean heavyOn = !Prefs.saver || Saver.heavyOn;
        if (!neutral && !heavyOn) {
            fxEff[0] = 0f; // heavy effects off (hot, low FPS...): drop ground gloss and color fringe
            fxEff[8] = 0f;
        }

        // Smart picture. Neutral frames (the plain "before" picture) stay untouched.
        boolean useSmart = false;
        if (neutral) {
            java.util.Arrays.fill(smart, 0f);
        } else {
            SmartFx.compute(Prefs.localContrast && !probeDead, Prefs.localContrastAmt, Prefs.edgeSmooth,
                    Prefs.lutOn, Prefs.lutLook, Prefs.lutAmt, Prefs.colorBlindOn, Prefs.colorBlindMode,
                    Prefs.colorBlindAmt, Prefs.visibilityBoost, Prefs.visibilityAmt, heavyOn, smart, cbMat);
            for (int i = 0; i < SmartFx.COUNT; i++) if (smart[i] > 0f) useSmart = true;
        }
        Prog p = legacy;
        if (useSmart) {
            if (smartProg == null && !smartFailed) {
                try {
                    smartProg = Prog.load(FRAG_SMART);
                } catch (RuntimeException e) {
                    smartFailed = true;
                    DebugLog.log("Smart picture shader failed, using the plain picture: " + e.getMessage());
                }
            }
            if (smartProg != null) p = smartProg; else useSmart = false;
        }

        GLES20.glUseProgram(p.id);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glUniform1i(p.uTex, 0);
        GLES20.glUniformMatrix4fv(p.uMat, 1, false, texMatrix, 0);
        GLES20.glUniform2f(p.uTexel, 1f / width, 1f / height);
        for (int i = 0; i < 9; i++) GLES20.glUniform1f(p.sl[i], v[i]);
        setFx(p.fx, fxEff, (frames % 600) * 1.7f);

        if (useSmart) {
            int look = Prefs.lutLook;
            if (smart[SmartFx.LUT] > 0f && look != lutUploaded) {
                updateTexture(2, lutTex, LutBuilder.WIDTH, LutBuilder.HEIGHT, GLES20.GL_RGBA, wrap(LutBuilder.build(look)));
                lutUploaded = look;
            }
            // Always-valid textures on units 1 and 2 so no sampler can point at the wrong kind of texture.
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mapTex);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            setSmart(p.smartLoc, smart, cbMat);
        }

        quad.position(0);
        GLES20.glVertexAttribPointer(p.aPos, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(p.aPos);
        quad.position(2);
        GLES20.glVertexAttribPointer(p.aTex, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(p.aTex);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ---- Scene probe ----

    /**
     * Every ~6th frame, and only while auto brightness, lift dark areas, auto look or sharpen less while
     * moving is on: measures the screen in a tiny offscreen pass and updates the pure Java controllers.
     * Never throws: if anything fails the probe is switched off for good (those features then simply do
     * nothing).
     */
    private void updateProbe() {
        // Off, or on at strength 0: no offsets may stay frozen on the picture.
        if (!Prefs.autoExposure || Prefs.autoExposureAmt <= 0) autoExp.reset();
        if (!Prefs.autoLook) sceneLook.reset();
        boolean wantMap = Prefs.localContrast && Prefs.localContrastAmt > 0 && (!Prefs.saver || Saver.heavyOn);
        if (!wantMap && mapDirty) { localMap.reset(); mapDirty = false; }
        // Sharpen less while moving: only when on, with strength > 0 and some Sharpen to scale.
        boolean wantMotion = Prefs.motionSharp && Prefs.motionSharpAmt > 0 && Prefs.values[0] > 0f;
        if (!wantMotion) motion.reset();
        boolean need = !probeDead && ((Prefs.autoExposure && Prefs.autoExposureAmt > 0)
                || (Prefs.autoLook && Prefs.autoLookAmt > 0) || wantMap || wantMotion);
        if (!need) { probeWasOn = false; return; }
        if (!probeWasOn) { probeWasOn = true; probeFrame = 0; lastProbeNs = 0; probeHavePrev = false; }
        if (probeFrame++ % 6 != 0) return;
        long now = System.nanoTime();
        float dt = lastProbeNs == 0 ? 0.1f : (now - lastProbeNs) / 1e9f;
        lastProbeNs = now;
        try {
            if (!runProbe()) return;
            SceneStats st = SceneStats.from(probeBytes, SceneStats.COUNT, probeLuma);
            if (st == null) return;
            if (Prefs.autoExposure) autoExp.update(st.brightness, st.contrast, dt, Prefs.autoExposureAmt / 100f);
            if (Prefs.autoLook) sceneLook.update(st, dt);
            if (wantMotion) motion.update(probeLuma, dt, Prefs.motionSharpAmt / 100f);
            if (wantMap) {
                localMap.update(probeLuma, dt);
                localMap.toBytes(mapBytes);
                mapBuf.position(0);
                mapBuf.put(mapBytes).position(0);
                updateTexture(1, mapTex, LocalMap.W, LocalMap.H, GLES20.GL_LUMINANCE, mapBuf);
                mapDirty = true;
            }
        } catch (RuntimeException e) {
            killProbe("scene probe failed: " + e);
        }
    }

    private void killProbe(String why) {
        probeDead = true;
        DebugLog.log("Smart picture: " + why + ". Auto brightness, lift dark areas, auto look and sharpen less while moving are switched off for this run.");
        try { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); } catch (RuntimeException ignored) {}
        GLES20.glViewport(0, 0, width, height);
        autoExp.reset();
        sceneLook.reset();
        localMap.reset();
        motion.reset();
        try { updateTexture(1, mapTex, LocalMap.W, LocalMap.H, GLES20.GL_LUMINANCE, flatMap()); } catch (RuntimeException ignored) {}
    }

    /**
     * Draws the 32 x 18 probe picture into one target and reads the OTHER one (drawn last time) into
     * probeBytes. False = nothing to use yet (the very first probe only draws) or the probe failed.
     */
    private boolean runProbe() {
        for (int i = 0; i < 16 && GLES20.glGetError() != GLES20.GL_NO_ERROR; i++) { /* forget older errors; we only judge our own */ }
        if (probeFbo[0] == 0 && !createProbe()) return false;
        int cur = probeCur, prev = 1 - cur;
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, probeFbo[cur]);
        GLES20.glViewport(0, 0, SceneStats.W, SceneStats.H);
        GLES20.glUseProgram(probeProg);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glUniform1i(probeUTex, 0);
        GLES20.glUniformMatrix4fv(probeUMat, 1, false, texMatrix, 0);
        GLES20.glUniform2f(probeUCell, 1f / SceneStats.W, 1f / SceneStats.H);
        quad.position(0);
        GLES20.glVertexAttribPointer(probeAPos, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(probeAPos);
        quad.position(2);
        GLES20.glVertexAttribPointer(probeATex, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(probeATex);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        boolean read = probeHavePrev;
        if (read) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, probeFbo[prev]);
            probeBuf.position(0);
            GLES20.glReadPixels(0, 0, SceneStats.W, SceneStats.H, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, probeBuf);
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, width, height);
        int err = GLES20.glGetError();
        if (err != GLES20.GL_NO_ERROR) {
            killProbe("GL error 0x" + Integer.toHexString(err) + " in the scene probe");
            return false;
        }
        probeCur = prev;
        probeHavePrev = true;
        if (!read) return false;
        probeBuf.position(0);
        probeBuf.get(probeBytes);
        return true;
    }

    private boolean createProbe() {
        try {
            probeProg = build(VERT, PROBE_FRAG);
        } catch (RuntimeException e) {
            killProbe("scene probe shader failed (" + e.getMessage() + ")");
            return false;
        }
        probeAPos = GLES20.glGetAttribLocation(probeProg, "aPos");
        probeATex = GLES20.glGetAttribLocation(probeProg, "aTex");
        probeUTex = GLES20.glGetUniformLocation(probeProg, "uTex");
        probeUMat = GLES20.glGetUniformLocation(probeProg, "uProbeMat");
        probeUCell = GLES20.glGetUniformLocation(probeProg, "uCell");
        int[] t = new int[1];
        for (int k = 0; k < 2; k++) {
            GLES20.glGenTextures(1, t, 0);
            probeTex[k] = t[0];
            GLES20.glActiveTexture(GLES20.GL_TEXTURE3);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, probeTex[k]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, SceneStats.W, SceneStats.H, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glGenFramebuffers(1, t, 0);
            probeFbo[k] = t[0];
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, probeFbo[k]);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, probeTex[k], 0);
            int status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                freeProbe();
                killProbe("scene probe buffer is incomplete (0x" + Integer.toHexString(status) + ")");
                return false;
            }
        }
        probeCur = 0;
        probeHavePrev = false;
        return true;
    }

    /** Deletes whatever probe textures, buffers and program exist (after a failed setup). */
    private void freeProbe() {
        for (int k = 0; k < 2; k++) {
            if (probeFbo[k] != 0) GLES20.glDeleteFramebuffers(1, probeFbo, k);
            if (probeTex[k] != 0) GLES20.glDeleteTextures(1, probeTex, k);
            probeFbo[k] = 0;
            probeTex[k] = 0;
        }
        if (probeProg != 0) GLES20.glDeleteProgram(probeProg);
        probeProg = 0;
    }

    // ---- Small textures (brightness map on unit 1, color look on unit 2) ----

    static ByteBuffer wrap(byte[] b) {
        ByteBuffer bb = ByteBuffer.allocateDirect(b.length).order(ByteOrder.nativeOrder());
        bb.put(b).position(0);
        return bb;
    }

    private static ByteBuffer flatMap() {
        byte[] b = new byte[LocalMap.COUNT];
        java.util.Arrays.fill(b, (byte) 128);
        return wrap(b);
    }

    /** Makes a small linear-filtered 2D texture on a texture unit and fills it. Returns its id. */
    static int makeTexture(int unit, int w, int h, int format, ByteBuffer data) {
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, format, w, h, 0, format, GLES20.GL_UNSIGNED_BYTE, data);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        return t[0];
    }

    static void updateTexture(int unit, int tex, int w, int h, int format, ByteBuffer data) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h, format, GLES20.GL_UNSIGNED_BYTE, data);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
    }

    /** Smart picture uniforms: the five switches/strengths, then uCb, uMap, uLut. */
    static int[] locateSmart(int program) {
        int[] loc = new int[SmartFx.COUNT + 3];
        for (int i = 0; i < SmartFx.COUNT; i++) loc[i] = GLES20.glGetUniformLocation(program, SmartFx.UNIFORMS[i]);
        loc[SmartFx.COUNT] = GLES20.glGetUniformLocation(program, "uCb");
        loc[SmartFx.COUNT + 1] = GLES20.glGetUniformLocation(program, "uMap");
        loc[SmartFx.COUNT + 2] = GLES20.glGetUniformLocation(program, "uLut");
        return loc;
    }

    /** Sets the smart picture uniforms and points the two helper samplers at units 1 and 2. */
    static void setSmart(int[] loc, float[] smart, float[] cb) {
        for (int i = 0; i < SmartFx.COUNT; i++) GLES20.glUniform1f(loc[i], smart[i]);
        GLES20.glUniformMatrix3fv(loc[SmartFx.COUNT], 1, false, cb, 0);
        GLES20.glUniform1i(loc[SmartFx.COUNT + 1], 1);
        GLES20.glUniform1i(loc[SmartFx.COUNT + 2], 2);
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

    /** The previous capture target as a release job (null when there is none); clears it here. */
    private synchronized Runnable takeOld() {
        final Surface s = oldSurface;
        final SurfaceTexture t = oldTexture;
        oldSurface = null;
        oldTexture = null;
        if (s == null && t == null) return null;
        return () -> {
            if (s != null) s.release();
            if (t != null) t.release();
        };
    }

    void release() {
        try { eglOut.release(); } catch (RuntimeException ignored) {}
        Runnable old = takeOld();
        if (old != null) old.run();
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

    /** Compiles and links a program; no shader object is left behind, even when it fails. */
    static int build(String vert, String frag) {
        int vs = compile(GLES20.GL_VERTEX_SHADER, vert);
        int fs;
        try {
            fs = compile(GLES20.GL_FRAGMENT_SHADER, frag);
        } catch (RuntimeException e) {
            GLES20.glDeleteShader(vs);
            throw e;
        }
        return link(vs, fs);
    }

    /** Links two shaders, then detaches and deletes them (the program keeps what it needs). */
    static int link(int vs, int fs) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, vs);
        GLES20.glAttachShader(p, fs);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        GLES20.glDetachShader(p, vs);
        GLES20.glDetachShader(p, fs);
        GLES20.glDeleteShader(vs);
        GLES20.glDeleteShader(fs);
        if (ok[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(p);
            GLES20.glDeleteProgram(p);
            throw new RuntimeException("Program link failed: " + log);
        }
        return p;
    }
}
