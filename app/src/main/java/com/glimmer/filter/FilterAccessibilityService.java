package com.glimmer.filter;

import android.accessibilityservice.AccessibilityService;
import android.graphics.PixelFormat;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Hosts the filter overlay. An accessibility overlay window is "trusted", so
 * touches pass straight through it to the game underneath.
 */
public class FilterAccessibilityService extends AccessibilityService {

    static volatile FilterAccessibilityService instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private GLSurfaceView glView;
    private GlRenderer renderer;
    private WindowManager.LayoutParams params;
    private boolean robloxInFront;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        Prefs.load(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null) return;
        String p = pkg.toString();
        // Keyboards and our own app don't change which game is "in front".
        if (p.equals(getPackageName())) {
            robloxInFront = false;
        } else if (p.equals(Prefs.TARGET_PACKAGE)) {
            robloxInFront = true;
        } else if (!p.contains("inputmethod") && !p.contains("keyboard")) {
            robloxInFront = false;
        }
        applyVisibility();
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        stopOverlay();
        instance = null;
        super.onDestroy();
    }

    void startOverlay() {
        main.post(() -> {
            if (glView != null) return;
            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            glView = new GLSurfaceView(this);
            glView.setEGLContextClientVersion(2);
            glView.setPreserveEGLContextOnPause(true);
            renderer = new GlRenderer(glView, (surface, w, h) -> main.post(() -> {
                FilterService s = FilterService.instance;
                if (s != null) s.attach(surface, w, h);
            }));
            glView.setRenderer(renderer);
            glView.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);

            params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT);
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            params.alpha = 0f; // hidden until Roblox is in front
            wm.addView(glView, params);
            applyVisibility();
        });
    }

    void stopOverlay() {
        main.post(() -> {
            if (glView != null && wm != null) {
                try { wm.removeView(glView); } catch (RuntimeException ignored) {}
            }
            if (renderer != null) renderer.release();
            glView = null;
            renderer = null;
        });
    }

    private void applyVisibility() {
        main.post(() -> {
            if (glView == null || wm == null) return;
            params.alpha = robloxInFront ? 1f : 0f;
            try { wm.updateViewLayout(glView, params); } catch (RuntimeException ignored) {}
            FilterService s = FilterService.instance;
            if (s != null) s.setActive(robloxInFront);
        });
    }
}
