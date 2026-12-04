package com.glimmer.filter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Shows a sample scene: normal on the left, with the current filter on the right. */
final class PreviewView extends GLSurfaceView implements GLSurfaceView.Renderer {

    private static final float[] NEUTRAL = {0f, 1f, 1f, 0f, 0f, 0f, 1f, 0f, 0f};
    private static final float[] NEUTRAL_FX = new float[Effects.COUNT];
    // Flips Y because bitmaps are uploaded top row first.
    private static final float[] FLIP = {1, 0, 0, 0, 0, -1, 0, 0, 0, 0, 1, 0, 0, 1, 0, 1};
    private static final float[] QUAD = {-1, -1, 0, 0, 1, -1, 1, 0, -1, 1, 0, 1, 1, 1, 1, 1};

    private volatile Bitmap scene;
    private volatile Bitmap pending;
    private final FloatBuffer quad;
    private int program, aPos, aTex, uMat, uTexel, uTex;
    private int uSharpen, uContrast, uSat, uWarm, uGlow, uVig, uBright, uShadow, uHigh;
    private int[] fxLoc;
    private int[] smartLoc;
    private int texture, mapTex, lutTex, lutUploaded = -1;
    private boolean mapStale = true;
    private final float[] smart = new float[SmartFx.COUNT];
    private final float[] cbMat = new float[9];
    private static final float[] NO_CB = {1, 0, 0, 0, 1, 0, 0, 0, 1};
    private int width = 1, height = 1;

    PreviewView(Context c) {
        super(c);
        Bitmap saved = PreviewImage.loadSaved(c);
        scene = saved != null ? saved : makeScene();
        quad = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(QUAD).position(0);
        setEGLContextClientVersion(2);
        setRenderer(this);
        setRenderMode(RENDERMODE_WHEN_DIRTY);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        String frag = GlRenderer.FRAG_SMART
                .replace("#extension GL_OES_EGL_image_external : require\n", "")
                .replace("samplerExternalOES", "sampler2D");
        String vert = GlRenderer.VERT;
        program = GlRenderer.link(GlRenderer.compile(GLES20.GL_VERTEX_SHADER, vert),
                GlRenderer.compile(GLES20.GL_FRAGMENT_SHADER, frag));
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
        fxLoc = GlRenderer.locateFx(program);
        smartLoc = GlRenderer.locateSmart(program);
        mapTex = GlRenderer.makeTexture(1, LocalMap.W, LocalMap.H, GLES20.GL_LUMINANCE, flat());
        lutTex = GlRenderer.makeTexture(2, LutBuilder.WIDTH, LutBuilder.HEIGHT, GLES20.GL_RGBA,
                GlRenderer.wrap(LutBuilder.build(0)));
        lutUploaded = 0;
        mapStale = true;

        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        texture = t[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, scene, 0);
    }

    /** Show a different image (null = built-in sample). Safe to call from the UI thread. */
    void setImage(Bitmap b) {
        pending = b != null ? b : makeScene();
        requestRender();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = Math.max(2, w);
        height = Math.max(1, h);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        Bitmap next = pending;
        if (next != null) {
            pending = null;
            scene = next;
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, next, 0);
            mapStale = true;
        }
        if (mapStale) uploadMap();
        GLES20.glClearColor(0.08f, 0.08f, 0.1f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        int half = (width - 4) / 2;
        GLES20.glViewport(0, 0, half, height);
        draw(NEUTRAL, false);
        GLES20.glViewport(width - half, 0, half, height);
        draw(Prefs.values, true);
    }

    /** A brightness map of the sample picture for "Lift dark areas" (the real one comes from the screen). */
    private void uploadMap() {
        mapStale = false;
        Bitmap s = scene;
        Bitmap small = Bitmap.createScaledBitmap(s, LocalMap.W, LocalMap.H, true);
        int[] px = new int[LocalMap.COUNT];
        small.getPixels(px, 0, LocalMap.W, 0, 0, LocalMap.W, LocalMap.H);
        if (small != s) small.recycle();
        byte[] m = new byte[LocalMap.COUNT];
        for (int y = 0; y < LocalMap.H; y++) {          // map row 0 = bottom of the picture
            for (int x = 0; x < LocalMap.W; x++) {
                int c = px[(LocalMap.H - 1 - y) * LocalMap.W + x];
                m[y * LocalMap.W + x] = (byte) Math.round(SceneStats.luma((c >> 16) & 255, (c >> 8) & 255, c & 255) * 255f);
            }
        }
        GlRenderer.updateTexture(1, mapTex, LocalMap.W, LocalMap.H, GLES20.GL_LUMINANCE, GlRenderer.wrap(m));
    }

    private static java.nio.ByteBuffer flat() {
        byte[] b = new byte[LocalMap.COUNT];
        java.util.Arrays.fill(b, (byte) 128);
        return GlRenderer.wrap(b);
    }

    private void draw(float[] v, boolean filtered) {
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
        GLES20.glUniform1i(uTex, 0);
        GLES20.glUniformMatrix4fv(uMat, 1, false, FLIP, 0);
        Bitmap s = scene;
        GLES20.glUniform2f(uTexel, 1f / s.getWidth(), 1f / s.getHeight());
        GLES20.glUniform1f(uSharpen, v[0]);
        GLES20.glUniform1f(uContrast, v[1]);
        GLES20.glUniform1f(uSat, v[2]);
        GLES20.glUniform1f(uWarm, v[3]);
        GLES20.glUniform1f(uGlow, v[4]);
        GLES20.glUniform1f(uVig, v[5]);
        GLES20.glUniform1f(uBright, v[6]);
        GLES20.glUniform1f(uShadow, v[7]);
        GLES20.glUniform1f(uHigh, v[8]);
        GlRenderer.setFx(fxLoc, filtered ? Prefs.fxValues : NEUTRAL_FX, 0f);
        if (filtered) {
            SmartFx.compute(Prefs.localContrast, Prefs.localContrastAmt, Prefs.edgeSmooth,
                    Prefs.lutOn, Prefs.lutLook, Prefs.lutAmt, Prefs.colorBlindOn, Prefs.colorBlindMode,
                    Prefs.colorBlindAmt, Prefs.visibilityBoost, Prefs.visibilityAmt, true, smart, cbMat);
            int look = Prefs.lutLook;
            if (smart[SmartFx.LUT] > 0f && look != lutUploaded) {
                GlRenderer.updateTexture(2, lutTex, LutBuilder.WIDTH, LutBuilder.HEIGHT, GLES20.GL_RGBA,
                        GlRenderer.wrap(LutBuilder.build(look)));
                lutUploaded = look;
            }
        } else {
            java.util.Arrays.fill(smart, 0f);
            System.arraycopy(NO_CB, 0, cbMat, 0, 9);
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mapTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GlRenderer.setSmart(smartLoc, smart, cbMat);
        quad.position(0);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(aPos);
        quad.position(2);
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(aTex);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    /** A blocky, Roblox-ish sample scene with fine detail, bright spots and flat colors. */
    private static Bitmap makeScene() {
        int w = 480, h = 270;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setAntiAlias(true);

        p.setShader(new LinearGradient(0, 0, 0, 170, 0xFF7FB8E8, 0xFFCDE6F5, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, 170, p);
        p.setShader(null);
        p.setColor(0xFFFFF3B0);
        c.drawCircle(400, 55, 28, p);                       // sun (bright)
        p.setColor(0xFFFFFFFF);
        c.drawRoundRect(60, 40, 150, 62, 11, 11, p);        // clouds
        c.drawRoundRect(90, 30, 160, 52, 11, 11, p);

        p.setColor(0xFF5BA84A);
        c.drawRect(0, 170, w, h, p);                        // grass
        p.setColor(0xFF4C9340);
        for (int x = 0; x < w; x += 16) c.drawRect(x, 170, x + 8, h, p);

        int[] cols = {0xFFD95D4E, 0xFF4E8AD9, 0xFFE6B84A, 0xFF8E6BC9};
        int[] xs = {20, 110, 210, 320};
        int[] hs = {90, 120, 80, 105};
        for (int i = 0; i < 4; i++) {                       // buildings with window grids
            p.setColor(cols[i]);
            c.drawRect(xs[i], 170 - hs[i], xs[i] + 70, 170, p);
            p.setColor(0xFF2B2B35);
            for (int wx = xs[i] + 8; wx < xs[i] + 60; wx += 16)
                for (int wy = 170 - hs[i] + 8; wy < 160; wy += 16)
                    c.drawRect(wx, wy, wx + 8, wy + 10, p);
        }

        p.setColor(0xFF8A6A4B);
        c.drawRect(0, 205, w, 215, p);                      // path with fine lines
        p.setColor(0xFF6E533A);
        for (int x = 0; x < w; x += 6) c.drawRect(x, 205, x + 1, 215, p);

        p.setColor(0xFFF2D16B);                             // character
        c.drawRect(232, 215, 256, 239, p);
        p.setColor(0xFF2E8BFF);
        c.drawRect(228, 239, 260, 265, p);
        p.setColor(0xFF2A2A2A);
        c.drawRect(236, 224, 240, 228, p);
        c.drawRect(248, 224, 252, 228, p);

        p.setColor(0xFFFF4DDB);                             // neon bits (glow)
        c.drawRect(380, 215, 392, 262, p);
        p.setColor(0xFF4DFFE3);
        c.drawRect(400, 215, 412, 262, p);
        p.setColor(0xFFFFFFFF);
        c.drawRect(300, 230, 304, 234, p);
        return b;
    }
}
