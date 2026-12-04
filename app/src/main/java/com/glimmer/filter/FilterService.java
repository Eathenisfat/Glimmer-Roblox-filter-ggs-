package com.glimmer.filter;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Surface;
import android.widget.RemoteViews;
import android.widget.Toast;

/** Foreground service that owns the screen capture of the chosen app. */
public class FilterService extends Service {

    static final String ACTION_START = "com.glimmer.filter.START";
    static final String ACTION_STOP = "com.glimmer.filter.STOP";
    static final String ACTION_CLIP = "com.glimmer.filter.CLIP";
    static final String ACTION_SHOT = "com.glimmer.filter.SHOT";
    static final String ACTION_PRESET_NEXT = "com.glimmer.filter.PRESET_NEXT";
    static final String ACTION_PRESET_PREV = "com.glimmer.filter.PRESET_PREV";
    static final String ACTION_BRIGHT_UP = "com.glimmer.filter.BRIGHT_UP";
    static final String ACTION_BRIGHT_DOWN = "com.glimmer.filter.BRIGHT_DOWN";
    static final String ACTION_CONTRAST_UP = "com.glimmer.filter.CONTRAST_UP";
    static final String ACTION_CONTRAST_DOWN = "com.glimmer.filter.CONTRAST_DOWN";
    static final String ACTION_WARM_UP = "com.glimmer.filter.WARM_UP";
    static final String ACTION_WARM_DOWN = "com.glimmer.filter.WARM_DOWN";
    static final String ACTION_SAVER_TOGGLE = "com.glimmer.filter.SAVER_TOGGLE";
    static final String ACTION_HUD_TOGGLE = "com.glimmer.filter.HUD_TOGGLE";
    static final String ACTION_PROFILE_NEXT = "com.glimmer.filter.PROFILE_NEXT";
    static final String ACTION_AI = "com.glimmer.filter.AI";
    static final String ACTION_AI_LIVE = "com.glimmer.filter.AI_LIVE";
    static final String ACTION_MCP = "com.glimmer.filter.MCP_TOGGLE";
    private static final int NOTIF_ID = 1;
    /** How far one +/- tap moves a slider (0..100). */
    private static final int SLIDER_STEP = 4;
    private static final int CONTRAST = 1, WARMTH = 3;
    static final String EXTRA_RESULT_CODE = "rc";
    static final String EXTRA_DATA = "data";
    private static final String CHANNEL = "glimmer";

    static volatile FilterService instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay display;
    private Surface surface;
    private volatile boolean active; // read from the Claude connection threads too

    static boolean isRunning() {
        return instance != null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            shutdown();
            return START_NOT_STICKY;
        }
        String act = intent.getAction();
        if (ACTION_MCP.equals(act)) {
            if (projection == null) {
                if (instance != this) stopSelf();
                return START_NOT_STICKY;
            }
            toggleMcp();
            return START_NOT_STICKY;
        }
        if (ACTION_AI.equals(act) || ACTION_AI_LIVE.equals(act)) {
            if (projection == null) {
                if (instance != this) stopSelf();
                return START_NOT_STICKY;
            }
            if (ACTION_AI.equals(act)) requestAiLook(false); else toggleAiLive();
            return START_NOT_STICKY;
        }
        if (isAdjustAction(act)) {
            if (projection == null) {
                if (instance != this) stopSelf();
                return START_NOT_STICKY;
            }
            adjust(act);
            return START_NOT_STICKY;
        }
        if (ACTION_CLIP.equals(intent.getAction()) || ACTION_SHOT.equals(intent.getAction())) {
            if (projection == null) {
                // The filter isn't running (old notification or tile): nothing to save.
                toast("Start the Glimmer filter first.");
                if (instance != this) stopSelf();
                return START_NOT_STICKY;
            }
            if (ACTION_CLIP.equals(intent.getAction())) clipNow(true); else shotNow();
            return START_NOT_STICKY;
        }
        if (!ACTION_START.equals(intent.getAction()) || projection != null) {
            return START_NOT_STICKY;
        }

        createChannel();
        Notification n = buildNotification();
        startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent data = intent.getParcelableExtra(EXTRA_DATA, Intent.class);
        FilterAccessibilityService a11y = FilterAccessibilityService.instance;
        if (data == null || a11y == null) {
            Toast.makeText(this, "Turn on the Glimmer accessibility service first.", Toast.LENGTH_LONG).show();
            shutdown();
            return START_NOT_STICKY;
        }

        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        projection = mpm.getMediaProjection(resultCode, data);
        // Android 14 requires the callback to be registered before creating a display.
        projection.registerCallback(new MediaProjection.Callback() {
            private boolean firstVisibility = true;

            /**
             * Android reports whether the captured content is on screen. Right after you pick,
             * Glimmer is in front, so a single-app capture of Roblox is NOT visible. If Android
             * says it is visible while Glimmer is in front, you shared the entire screen, which
             * would make the filter capture itself (a smeared mirror-in-a-mirror picture).
             */
            @Override
            public void onCapturedContentVisibilityChanged(boolean visible) {
                boolean first = firstVisibility;
                firstVisibility = false;
                if (!first || !visible) return;
                main.postDelayed(() -> {
                    FilterAccessibilityService a = FilterAccessibilityService.instance;
                    String front = a != null ? a.frontPackage() : null;
                    DebugLog.log("Capture visible at start, app in front: " + front);
                    if (getPackageName().equals(front)) {
                        DebugLog.log("Looks like the entire screen was shared; stopping");
                        Toast.makeText(FilterService.this, "You shared the entire screen. Start again "
                                + "and pick \"A single app\", then Roblox.", Toast.LENGTH_LONG).show();
                        shutdown();
                    }
                }, 300);
            }

            @Override
            public void onStop() {
                DebugLog.log("Android stopped the screen capture");
                main.post(FilterService.this::shutdown);
            }
        }, main);
        instance = this;
        DebugLog.log("Filter started (clips " + (Prefs.clip ? "on" : "off") + ")");
        if (Prefs.clip) {
            ClipRecorder cr = new ClipRecorder(Prefs.clipSecs);
            try {
                cr.startAudio(this, projection);
            } catch (Exception e) {
                Toast.makeText(this, "Clips will have no sound: " + e.getMessage(), Toast.LENGTH_LONG).show();
                DebugLog.log("Clip audio failed: " + e);
            }
            ClipRecorder.current = cr;
        }
        GlRenderer.shotSink = this::saveScreenshots;
        GlRenderer.aiSink = this::onAiFrame;
        if (Prefs.sound) Feedback.preload();
        Saver.start(this);
        a11y.startOverlay();
        return START_NOT_STICKY;
    }

    private static boolean isAdjustAction(String a) {
        return ACTION_PRESET_NEXT.equals(a) || ACTION_PRESET_PREV.equals(a)
                || ACTION_BRIGHT_UP.equals(a) || ACTION_BRIGHT_DOWN.equals(a)
                || ACTION_CONTRAST_UP.equals(a) || ACTION_CONTRAST_DOWN.equals(a)
                || ACTION_WARM_UP.equals(a) || ACTION_WARM_DOWN.equals(a)
                || ACTION_SAVER_TOGGLE.equals(a) || ACTION_HUD_TOGGLE.equals(a)
                || ACTION_PROFILE_NEXT.equals(a);
    }

    /** The "Glimmer is running" notification: Clip, Screenshot, Stop, plus rows of quick settings. */
    private Notification buildNotification() {
        RemoteViews rv = new RemoteViews(getPackageName(), R.layout.notif_adjust);
        rv.setTextViewText(R.id.notif_title, aiNote != null ? aiNote : "Filter: " + presetLabel());
        String profile = Prefs.activeProfileName(this);
        rv.setTextViewText(R.id.notif_status, (mcp != null && mcp.isRunning() ? "Claude is connected (port " + mcp.port() + "). " : "")
                + (aiResult != null ? aiResult : "Bright " + signed(Prefs.progress[Presets.BRIGHTNESS] - 50)
                + "  \u00B7  Contrast " + signed(Prefs.progress[CONTRAST] - 50)
                + "  \u00B7  Warmth " + signed(Prefs.progress[WARMTH] - 50)
                + "  \u00B7  " + (profile == null ? "No profile" : profile)));
        rv.setTextViewText(R.id.notif_saver, "Saver: " + (Prefs.saver ? "on" : "off"));
        rv.setTextViewText(R.id.notif_hud, "Stats: " + (Prefs.hud ? "on" : "off"));
        rv.setTextViewText(R.id.notif_ai_live, "AI live: " + (aiLive ? "on" : "off"));
        rv.setTextViewText(R.id.notif_mcp, "Claude: " + (mcp != null && mcp.isRunning() ? "on" : "off"));
        rv.setOnClickPendingIntent(R.id.notif_prev, service(4, ACTION_PRESET_PREV));
        rv.setOnClickPendingIntent(R.id.notif_next, service(5, ACTION_PRESET_NEXT));
        rv.setOnClickPendingIntent(R.id.notif_dim, service(6, ACTION_BRIGHT_DOWN));
        rv.setOnClickPendingIntent(R.id.notif_bright, service(7, ACTION_BRIGHT_UP));
        rv.setOnClickPendingIntent(R.id.notif_contrast_dn, service(8, ACTION_CONTRAST_DOWN));
        rv.setOnClickPendingIntent(R.id.notif_contrast_up, service(9, ACTION_CONTRAST_UP));
        rv.setOnClickPendingIntent(R.id.notif_warm_dn, service(10, ACTION_WARM_DOWN));
        rv.setOnClickPendingIntent(R.id.notif_warm_up, service(11, ACTION_WARM_UP));
        rv.setOnClickPendingIntent(R.id.notif_saver, service(12, ACTION_SAVER_TOGGLE));
        rv.setOnClickPendingIntent(R.id.notif_hud, service(13, ACTION_HUD_TOGGLE));
        rv.setOnClickPendingIntent(R.id.notif_profile, service(14, ACTION_PROFILE_NEXT));
        rv.setOnClickPendingIntent(R.id.notif_ai, service(15, ACTION_AI));
        rv.setOnClickPendingIntent(R.id.notif_ai_live, service(16, ACTION_AI_LIVE));
        rv.setOnClickPendingIntent(R.id.notif_mcp, service(17, ACTION_MCP));

        Notification.Builder nb = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Glimmer is running")
                .setContentText("Expand this to change the look, or use Clip, Screenshot or Stop.")
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomBigContentView(rv)
                .setContentIntent(PendingIntent.getActivity(this, 3,
                        new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE))
                .setOnlyAlertOnce(true)
                .setOngoing(true);
        if (Prefs.clip) nb.addAction(new Notification.Action.Builder(null, "Clip", service(1, ACTION_CLIP)).build());
        nb.addAction(new Notification.Action.Builder(null, "Screenshot", service(2, ACTION_SHOT)).build());
        nb.addAction(new Notification.Action.Builder(null, "Stop", service(0, ACTION_STOP)).build());
        return nb.build();
    }

    private PendingIntent service(int code, String action) {
        return PendingIntent.getService(this, code,
                new Intent(this, FilterService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
    }

    private static String signed(int d) {
        return d > 0 ? "+" + d : String.valueOf(d);
    }

    /** Built-in presets followed by the user's saved ones. */
    private java.util.List<int[]> allPresetValues() {
        java.util.List<int[]> all = new java.util.ArrayList<>(java.util.Arrays.asList(Prefs.PRESETS));
        for (Prefs.Custom c : Prefs.loadCustom(this)) all.add(c.v);
        return all;
    }

    private String presetLabel() {
        if (aiValues != null && java.util.Arrays.equals(aiValues, Prefs.progress)) return "AI \u2013 " + aiName;
        int b = Prefs.matchBuiltIn(Prefs.progress);
        if (b >= 0) return Prefs.PRESET_NAMES[b];
        for (Prefs.Custom c : Prefs.loadCustom(this)) {
            if (java.util.Arrays.equals(c.v, Prefs.progress)) return c.name;
        }
        return "Custom";
    }

    private void nudge(int slider, int delta) {
        Prefs.set(this, slider, Presets.step(Prefs.progress[slider], delta));
    }

    /** One tap on a notification quick setting. */
    private void adjust(String act) {
        aiResult = null; // you changed something yourself, so show the normal status line again
        switch (act) {
            case ACTION_BRIGHT_UP: nudge(Presets.BRIGHTNESS, SLIDER_STEP); break;
            case ACTION_BRIGHT_DOWN: nudge(Presets.BRIGHTNESS, -SLIDER_STEP); break;
            case ACTION_CONTRAST_UP: nudge(CONTRAST, SLIDER_STEP); break;
            case ACTION_CONTRAST_DOWN: nudge(CONTRAST, -SLIDER_STEP); break;
            case ACTION_WARM_UP: nudge(WARMTH, SLIDER_STEP); break;
            case ACTION_WARM_DOWN: nudge(WARMTH, -SLIDER_STEP); break;
            case ACTION_SAVER_TOGGLE: Prefs.setSaver(this, !Prefs.saver); break;
            case ACTION_HUD_TOGGLE: Prefs.setHud(this, !Prefs.hud); break;
            case ACTION_PROFILE_NEXT: {
                int n = Prefs.loadProfiles(this).size();
                if (n == 0) { toast("No profiles yet. Make one in Glimmer."); return; }
                Prefs.selectProfile(this, Presets.cycle(n, Prefs.activeProfile, 1));
                break;
            }
            default: { // ACTION_PRESET_NEXT / ACTION_PRESET_PREV
                java.util.List<int[]> all = allPresetValues();
                int cur = Presets.indexOf(all, Prefs.progress);
                int next = Presets.cycle(all.size(), cur, ACTION_PRESET_NEXT.equals(act) ? 1 : -1);
                if (next < 0) return;
                Prefs.applyValues(this, all.get(next));
            }
        }
        DebugLog.log("Notification change: " + act.substring(act.lastIndexOf('.') + 1) + " -> "
                + presetLabel() + ", sliders " + java.util.Arrays.toString(Prefs.progress));
        getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotification());
    }

    // ---- Claude connection (MCP) ----

    private McpServer mcp;
    private final Object grabLock = new Object();

    /** Lets Claude's tools use the running filter. */
    private final GlimmerTools.Bridge toolsBridge = new GlimmerTools.Bridge() {
        @Override public boolean isActive() { return active && projection != null; }

        @Override public android.graphics.Bitmap grabFrame(boolean filtered) throws Exception {
            FilterAccessibilityService a = FilterAccessibilityService.instance;
            if (!isActive() || a == null) {
                throw new IllegalArgumentException("Roblox isn't in front right now, so there is no picture. "
                        + "Ask the player to go back to the game.");
            }
            synchronized (grabLock) {
                final android.graphics.Bitmap[] box = new android.graphics.Bitmap[1];
                final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
                GlRenderer.grabSink = b -> { box[0] = b; latch.countDown(); };
                GlRenderer.grabMode = filtered ? 2 : 1;
                a.requestGrab();
                if (!latch.await(8, java.util.concurrent.TimeUnit.SECONDS)) {
                    GlRenderer.grabMode = 0;
                    GlRenderer.grabSink = null;
                    throw new IllegalArgumentException("Couldn't grab a picture (is the screen frozen or off?). Try again.");
                }
                GlRenderer.grabSink = null;
                return box[0];
            }
        }

        @Override public void rampTo(int[] sliders, int millis) {
            main.post(() -> {
                aiResult = null;
                FilterService.this.rampTo(sliders, millis); // (the service's method, not this one)
            });
        }

        @Override public void refreshNotification() { FilterService.this.refreshNotification(); }
    };

    private void toggleMcp() {
        if (mcp != null && mcp.isRunning()) {
            stopMcp();
            toast("Claude connection is off.");
            refreshNotification();
            return;
        }
        if (!Prefs.mcpAllowed || Prefs.mcpToken.isEmpty()) {
            toast("Allow the Claude connection in Glimmer first: Advanced settings > Claude connection.");
            return;
        }
        // Opening a network port can be refused on the main thread, so do it on a background one.
        new Thread(() -> {
            McpServer s = null;
            String failure = null;
            try {
                s = new McpServer(new GlimmerTools(this, toolsBridge), Prefs.mcpToken,
                        UpdateCheck.localVersion(this), DebugLog::log);
                s.start(Prefs.mcpPort);
            } catch (java.io.IOException e) {
                DebugLog.log("MCP: couldn't start: " + e.getClass().getSimpleName());
                failure = "Couldn't start the Claude connection. Is port " + Prefs.mcpPort + " already in use?";
                s = null;
            }
            final McpServer started = s;
            final String error = failure;
            main.post(() -> {
                if (error != null) { toast(error); return; }
                if (projection == null) { started.stop(); return; } // the filter stopped meanwhile
                mcp = started;
                toast("Claude connection is on (port " + started.port() + "). Claude can now see your game and change the filter.");
                refreshNotification();
            });
        }, "glimmer-mcp-start").start();
    }

    private void stopMcp() {
        if (mcp != null) { mcp.stop(); mcp = null; }
        GlRenderer.grabMode = 0;
        GlRenderer.grabSink = null;
    }

    // ---- AI look ----

    private volatile boolean aiBusy;
    private volatile String aiNote;        // shown as the title while the AI works
    private volatile String aiResult;      // last outcome, shown under the title until you change something
    private int[] aiValues;                // the last look the AI picked, to show its name
    private String aiName = "";
    private long lastAiMs;
    private boolean aiLive;                // live mode: runtime only, always off when the filter starts
    private int aiFailures;                // errors in a row while live
    private boolean aiAuto;                // the request in flight came from live mode
    private static final int AI_MAX_SIDE = 640;
    private static final long AI_MIN_GAP_MS = 5000;
    private static final int AI_LIVE_MAX_ERRORS = 3;

    private void refreshNotification() {
        main.post(() -> getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotification()));
    }

    /** Live mode: every few seconds, ask for a new look. */
    private final Runnable liveTick = new Runnable() {
        @Override public void run() {
            if (!aiLive) return;
            if (active && !aiBusy) requestAiLook(true);
            main.postDelayed(this, AiLook.LIVE_SECS[Prefs.aiLiveIdx] * 1000L);
        }
    };

    private void toggleAiLive() {
        if (aiLive) {
            stopAiLive("AI live is off.");
            return;
        }
        if (!Prefs.aiReady()) {
            toast("AI live needs your own API key. Set it up in Glimmer: Advanced settings > AI look.");
            return;
        }
        aiLive = true;
        aiFailures = 0;
        aiResult = "AI live is on: a new picture goes to the AI "
                + AiLook.LIVE_NAMES[Prefs.aiLiveIdx] + " while you play.";
        toast("AI live on. Each update is one request, so this can use up your quota or cost money.");
        DebugLog.log("AI live on (" + AiLook.LIVE_NAMES[Prefs.aiLiveIdx] + ")");
        main.removeCallbacks(liveTick);
        main.post(liveTick);
        refreshNotification();
    }

    private void stopAiLive(String message) {
        aiLive = false;
        main.removeCallbacks(liveTick);
        DebugLog.log("AI live off: " + message);
        if (message != null) { aiResult = message; toast(message); }
        refreshNotification();
    }

    /**
     * Grab one plain frame and let the AI pick the sliders.
     * @param auto true when live mode asked (no pop-up messages for the small things)
     */
    private void requestAiLook(boolean auto) {
        if (!Prefs.aiReady()) {
            if (auto) stopAiLive("AI live stopped: it needs your own API key."); else
                toast("AI look needs your own API key. Set it up in Glimmer: Advanced settings > AI look.");
            return;
        }
        if (!active) { if (!auto) toast("Open Roblox first."); return; }
        if (aiBusy) { if (!auto) toast("The AI is still working on it..."); return; }
        long now = System.currentTimeMillis();
        if (now - lastAiMs < AI_MIN_GAP_MS) { if (!auto) toast("Wait a few seconds between AI looks."); return; }
        FilterAccessibilityService a = FilterAccessibilityService.instance;
        if (a == null) return;
        lastAiMs = now;
        aiBusy = true;
        aiAuto = auto;
        aiNote = auto ? "AI live: looking..." : "AI is looking at the game...";
        refreshNotification();
        DebugLog.log("AI look: asking for a frame (" + AiApi.NAMES[Prefs.aiProvider] + ", style "
                + AiLook.STYLE_NAMES[Prefs.aiStyle] + (auto ? ", live" : "") + ")");
        a.requestAi();
        // If no frame arrives (a frozen screen, for example), don't stay stuck.
        main.postDelayed(() -> {
            if (aiBusy && aiNote != null && aiNote.contains("looking")) {
                aiBusy = false; aiNote = null;
                DebugLog.log("AI look: no picture arrived");
                aiOutcome(null, "Couldn't grab a picture. Try again.");
            }
        }, 8000);
    }

    /** Runs on the GL thread with one frame without the filter. */
    private void onAiFrame(android.graphics.Bitmap plain) {
        try {
            sendFrameToAi(plain);
        } catch (RuntimeException | OutOfMemoryError e) {
            DebugLog.log("AI look: couldn't prepare the picture: " + e.getClass().getSimpleName());
            aiBusy = false; aiNote = null;
            aiOutcome(null, "Couldn't prepare the picture. Try again.");
        }
    }

    private void sendFrameToAi(android.graphics.Bitmap plain) {
        byte[] jpeg;
        try {
            int w = plain.getWidth(), h = plain.getHeight();
            float k = Math.min(1f, AI_MAX_SIDE / (float) Math.max(w, h));
            android.graphics.Bitmap small = k < 1f
                    ? android.graphics.Bitmap.createScaledBitmap(plain, Math.max(1, Math.round(w * k)),
                            Math.max(1, Math.round(h * k)), true)
                    : plain;
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out);
            jpeg = out.toByteArray();
            if (small != plain) small.recycle();
        } finally {
            plain.recycle();
        }
        aiNote = aiAuto ? "AI live: thinking..." : "AI is thinking...";
        refreshNotification();
        final boolean auto = aiAuto;
        new Thread(() -> askAi(jpeg, auto), "glimmer-ai").start();
    }

    private void askAi(byte[] jpeg, boolean auto) {
        String failure = null;
        AiLook.Look look = null;
        try {
            final int provider = Prefs.aiProvider;
            // Live mode also tells the AI the current sliders, so updates stay steady.
            AiApi.Request req = AiApi.build(provider, Prefs.aiModel(), Prefs.aiKey(), Prefs.aiUrl,
                    AiLook.prompt(Prefs.aiStyle, Prefs.aiCustom, auto ? Prefs.progress.clone() : null), jpeg);
            AiApi.Reply r = AiApi.call(provider, req);
            if (r.code != 200) {
                DebugLog.log("AI look failed: " + AiApi.NAMES[provider] + " HTTP " + r.code);
                failure = AiApi.explainFailure(provider, r);
            } else {
                String text = AiApi.answerText(provider, r.body);
                look = AiLook.parse(text);
                if (look == null) {
                    DebugLog.log("AI look: answer not usable: "
                            + (text == null ? "(empty or blocked)" : text.substring(0, Math.min(120, text.length()))));
                    failure = "The AI's answer wasn't usable. Try again.";
                }
            }
        } catch (Exception e) {
            DebugLog.log("AI look error: " + e.getClass().getSimpleName());
            failure = "Something went wrong with the AI look.";
        }
        final AiLook.Look result = look;
        final String error = failure;
        main.post(() -> {
            aiBusy = false;
            aiNote = null;
            if (projection == null) return;
            aiOutcome(result, error);
        });
    }

    /** Applies a look, or records the failure, and updates the notification. Main thread. */
    private void aiOutcome(AiLook.Look look, String error) {
        if (look != null) {
            aiFailures = 0;
            int[] before = Prefs.progress.clone();
            String change = AiLook.describeChange(before, look.values);
            aiResult = "AI set \"" + look.name + "\": " + change;
            aiValues = look.values.clone();
            aiName = look.name;
            DebugLog.log("AI look applied: " + look.name + " -> " + java.util.Arrays.toString(look.values)
                    + " (" + change + ")");
            if (!aiAuto) toast(aiResult);
            rampTo(look.values);
        } else {
            aiFailures++;
            aiResult = "AI failed: " + error;
            if (!aiAuto) toast(error);
            if (aiAuto && aiFailures >= AI_LIVE_MAX_ERRORS) {
                stopAiLive("AI live stopped after " + AI_LIVE_MAX_ERRORS + " errors in a row. " + error);
                return;
            }
        }
        refreshNotification();
    }

    // Slide to a new look over about a second instead of jumping, so live updates aren't jarring.
    private int[] rampFrom, rampTarget;
    private int rampStep;
    private int rampSteps = 10;
    private int rampDelay = 100;
    private static final int RAMP_STEPS = 10;
    private final Runnable rampTick = new Runnable() {
        @Override public void run() {
            rampStep++;
            int[] now = new int[rampTarget.length];
            for (int i = 0; i < now.length; i++) {
                now[i] = rampFrom[i] + Math.round((rampTarget[i] - rampFrom[i]) * (rampStep / (float) rampSteps));
            }
            Prefs.applyValues(FilterService.this, now);
            if (rampStep < rampSteps) main.postDelayed(this, rampDelay); else refreshNotification();
        }
    };

    private void rampTo(int[] target) {
        rampTo(target, RAMP_STEPS * 100);
    }

    private void rampTo(int[] target, int millis) {
        main.removeCallbacks(rampTick);
        rampSteps = Math.max(1, Math.round(millis / 100f));
        rampDelay = millis <= 0 ? 0 : Math.max(20, millis / rampSteps);
        rampFrom = Prefs.progress.clone();
        rampTarget = target.clone();
        rampStep = 0;
        main.post(rampTick);
    }

    /** The overlay's surface is ready (or resized); (re)connect the capture to it. */
    void attach(Surface s, int w, int h) {
        if (projection == null) return;
        surface = s;
        int dpi = getResources().getDisplayMetrics().densityDpi;
        if (display == null) {
            display = projection.createVirtualDisplay("glimmer", w, h, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    active ? s : null, null, null);
        } else {
            display.resize(w, h, dpi);
            if (active) display.setSurface(s);
        }
    }

    /** Only capture and render while Roblox is actually in front. */
    void setActive(boolean a) {
        boolean changed = a != active;
        active = a;
        ClipRecorder cr = ClipRecorder.current;
        if (changed && cr != null) {
            if (a) cr.requestKeyFrame(); else cr.reset();
        }
        if (display != null) display.setSurface(a ? surface : null);
    }

    /** Stop everything (used when the accessibility service is turned off). */
    void stopNow() {
        main.post(this::shutdown);
    }

    private void shutdown() {
        if (instance == this) DebugLog.log("Filter stopped");
        active = false;
        if (display != null) { display.release(); display = null; }
        if (projection != null) {
            try { projection.stop(); } catch (RuntimeException ignored) {}
            projection = null;
        }
        FilterAccessibilityService a11y = FilterAccessibilityService.instance;
        if (a11y != null) a11y.stopOverlay();
        Saver.stop(this);
        ClipRecorder cr = ClipRecorder.current;
        if (cr != null) {
            ClipRecorder.current = null;
            // Stopping the recorder can take a second; don't freeze the app while it does.
            new Thread(cr::stop, "glimmer-clip-stop").start();
        }
        GlRenderer.shotSink = null;
        GlRenderer.aiSink = null;
        aiBusy = false;
        stopMcp(); // the Claude connection is always off when the filter starts and stops
        aiLive = false; // live mode is always off when the filter starts and stops
        main.removeCallbacks(liveTick);
        main.removeCallbacks(rampTick);
        instance = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (instance == this) shutdown();
        super.onDestroy();
    }

    /** Save the last stretch of gameplay (called from the in-game button or the notification). */
    void clipNow() { clipNow(false); }

    /**
     * @param fromNotification the notification bar was pulled down to tap this, so end the clip
     *     a couple of seconds earlier (and before the bar opened) instead of at the latest frame.
     */
    void clipNow(boolean fromNotification) {
        ClipRecorder cr = ClipRecorder.current;
        if (cr == null) {
            toast("Clipping is off. Turn it on in Glimmer and restart the filter.");
            return;
        }
        toast("Saving clip...");
        long trimUs = 0;
        if (fromNotification) {
            long nowUs = System.nanoTime() / 1000;
            trimUs = 2_000_000L; // go back a couple of seconds
            long opened = FilterAccessibilityService.shadeOpenedUs;
            if (opened > 0) trimUs = Math.max(trimUs, nowUs - (opened - 1_000_000L));
        }
        DebugLog.log("Clip requested" + (fromNotification ? " from notification/tile" : ""));
        cr.save(this, Prefs.clipSecs, trimUs, (ok, msg) -> {
            DebugLog.log("Clip: " + msg);
            toast(msg);
            if (ok) Feedback.saved(this, true);
        });
    }

    void shotNow() {
        if (!active) { toast("Open Roblox first."); return; }
        FilterAccessibilityService a = FilterAccessibilityService.instance;
        if (a != null) a.requestShot();
    }

    /** @param raw the same frame without the filter, or null if that option is off. */
    private void saveScreenshots(android.graphics.Bitmap filtered, android.graphics.Bitmap raw) {
        new Thread(() -> {
            boolean ok = saveImage(filtered, "");
            if (raw != null) ok &= saveImage(raw, "_original");
            if (ok) {
                toast(raw != null ? "Saved filtered + original to Pictures/Glimmer"
                        : "Screenshot saved to Pictures/Glimmer");
                Feedback.saved(this, false);
            } else {
                toast("Couldn't save the screenshot.");
            }
        }, "glimmer-shot").start();
    }

    private boolean saveImage(android.graphics.Bitmap bmp, String suffix) {
        android.net.Uri uri = MediaOut.createImage(this, suffix);
        if (uri == null) { bmp.recycle(); return false; }
        boolean ok = false;
        try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, os);
            ok = true;
        } catch (Exception e) {
            DebugLog.log("Screenshot save failed: " + e);
        }
        if (ok) {
            try { MediaOut.publish(this, uri); } catch (RuntimeException e) { ok = false; }
        }
        if (!ok) MediaOut.discard(this, uri);
        bmp.recycle();
        return ok;
    }

    private void toast(String msg) {
        main.post(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }

    private void createChannel() {
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Glimmer", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
