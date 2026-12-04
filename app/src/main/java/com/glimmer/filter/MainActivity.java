package com.glimmer.filter;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int REQ_CAPTURE = 100;
    private static final int REQ_IMAGE = 101;
    private static final int REQ_AUDIO = 102;

    private final SeekBar[] bars = new SeekBar[Prefs.COUNT];
    private final TextView[] vals = new TextView[Prefs.COUNT];
    private final Button[] builtInBtns = new Button[Prefs.PRESET_NAMES.length];
    private final java.util.List<Button> customBtns = new java.util.ArrayList<>();
    private PreviewView preview;
    private TextView status;
    private Button startStop;
    private LinearLayout customBox;
    private LinearLayout sessionBox;

    @Override
    protected void onCreate(Bundle b) {
        DebugLog.init(this);
        Prefs.load(this);
        Theme.apply(this); // must run before super.onCreate
        super.onCreate(b);
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(28));

        root.addView(text("Glimmer", 28, Theme.title, true));
        root.addView(text("Shader-style filters for Roblox on your phone. "
                + "Works by filtering the final picture, so it can't add real shadows or reflections.",
                14, Theme.hint, false));

        root.addView(text("Preview (sample scene)", 18, Theme.title, true));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.HORIZONTAL);
        TextView l1 = text("Normal", 12, Theme.hint, false);
        TextView l2 = text("Filtered", 12, Theme.hint, false);
        l2.setGravity(Gravity.END);
        labels.addView(l1, new LinearLayout.LayoutParams(0, -2, 1f));
        labels.addView(l2, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(labels);
        preview = new PreviewView(this);
        int pw = getResources().getDisplayMetrics().widthPixels - dp(40);
        root.addView(preview, new LinearLayout.LayoutParams(pw, (int) (pw / 2f * 9f / 16f)));

        LinearLayout imgRow = new LinearLayout(this);
        imgRow.setOrientation(LinearLayout.HORIZONTAL);
        Button pick = button("Use my screenshot");
        pick.setAllCaps(false);
        pick.setOnClickListener(v -> startActivityForResult(
                new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), REQ_IMAGE));
        Button sample = button("Use sample");
        sample.setAllCaps(false);
        sample.setOnClickListener(v -> {
            PreviewImage.clear(this);
            preview.setImage(null);
        });
        imgRow.addView(pick, new LinearLayout.LayoutParams(0, -2, 1f));
        imgRow.addView(sample, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(imgRow);

        status = text("", 14, Theme.warn, false);
        status.setPadding(0, dp(16), 0, dp(8));
        root.addView(status);

        Button a11y = button("1. Enable accessibility service");
        a11y.setOnClickListener(v -> {
            Toast.makeText(this, "Find \"Glimmer filter overlay\" and turn it on", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        root.addView(a11y);
        root.addView(text("If it's greyed out: Settings > Apps > Glimmer > ⋮ menu > "
                + "\"Allow restricted settings\", then try again.", 12, Theme.small, false));

        startStop = button("2. Start filter");
        startStop.setOnClickListener(v -> toggle());
        root.addView(startStop);
        root.addView(text("Open Roblox first. When Android asks, choose \"A single app\" and pick Roblox. "
                + "Then switch to Roblox; the filter turns on and off by itself.",
                12, Theme.small, false));

        root.addView(text("Appearance", 18, Theme.title, true));
        root.addView(radioRow(Theme.NAMES, Prefs.themeMode(this), i -> {
            if (i == Prefs.themeMode(this)) return;
            Prefs.setThemeMode(this, i);
            recreate();
        }));
        root.addView(text("Auto follows your phone's light/dark setting.", 12, Theme.small, false));

        root.addView(text("Extras", 18, Theme.title, true));
        CheckBox hud = new CheckBox(this);
        hud.setText("Stats overlay in game (ping, FPS, battery, temperature, time)");
        hud.setTextColor(Theme.body);
        hud.setChecked(Prefs.hud);
        hud.setOnCheckedChangeListener((cb, on) -> Prefs.setHud(this, on));
        root.addView(hud);
        CheckBox saver = new CheckBox(this);
        saver.setText("Auto battery/heat saver (turns off glow/sharpen when hot or low battery)");
        saver.setTextColor(Theme.body);
        saver.setChecked(Prefs.saver);
        saver.setOnCheckedChangeListener((cb, on) -> Prefs.setSaver(this, on));
        root.addView(saver);
        root.addView(text("Ping is the connection time from your phone to Roblox, not the game "
                + "server's own number.", 12, Theme.small, false));

        CheckBox smart = new CheckBox(this);
        smart.setText("Smart saver (experimental): lowers effects when your FPS drops and the phone is warm");
        smart.setTextColor(Theme.body);
        smart.setChecked(Prefs.smart);
        smart.setOnCheckedChangeListener((cb, on) -> Prefs.setSmart(this, on));
        root.addView(smart);

        CheckBox shot = new CheckBox(this);
        shot.setText("Screenshot button in game (saves the filtered picture to Pictures/Glimmer)");
        shot.setTextColor(Theme.body);
        shot.setChecked(Prefs.shotBtn);
        shot.setOnCheckedChangeListener((cb, on) -> Prefs.setShotBtn(this, on));
        root.addView(shot);

        CheckBox clip = new CheckBox(this);
        clip.setText("Clip button: save the last seconds of play with game sound only (no mic)");
        clip.setTextColor(Theme.body);
        clip.setChecked(Prefs.clip);
        clip.setOnCheckedChangeListener((cb, on) -> {
            Prefs.setClip(this, on);
            if (on) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
        });
        root.addView(clip);

        final TextView clipLabel = text("Clip length: " + Prefs.clipSecs + " s", 14, Theme.body, false);
        root.addView(clipLabel);
        SeekBar clipBar = new SeekBar(this);
        clipBar.setMax(22); // 10..120 s in steps of 5
        clipBar.setProgress((Prefs.clipSecs - 10) / 5);
        clipBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int secs = 10 + p * 5;
                clipLabel.setText("Clip length: " + secs + " s");
                if (fromUser) Prefs.setClipSecs(MainActivity.this, secs);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(clipBar);
        CheckBox fl = new CheckBox(this);
        fl.setText("Also show floating buttons on screen (off = notification and Quick Settings tiles only)");
        fl.setTextColor(Theme.body);
        fl.setChecked(Prefs.floatBtns);
        fl.setOnCheckedChangeListener((cb, on) -> Prefs.setFloatBtns(this, on));
        root.addView(fl);
        root.addView(text("Use Clip and Screenshot from the Glimmer notification (expand it), or add the "
                + "\"Glimmer clip\" and \"Glimmer screenshot\" tiles: swipe down twice, tap the pencil, "
                + "and drag them in. Changes to these options apply the next "
                + "time you start the filter. Clips are kept in memory and include the filter; "
                + "the audio is Roblox's sound only.", 12, Theme.small, false));

        root.addView(text("Clip quality", 14, Theme.body, false));
        root.addView(radioRow(Prefs.CLIP_RES_NAMES, Prefs.clipRes, i -> Prefs.setInt(this, "clipRes", i)));
        root.addView(radioRow(new String[]{"30 FPS", "60 FPS"}, Prefs.clipFpsIdx,
                i -> Prefs.setInt(this, "clipFps", i)));
        root.addView(text("1080p and 60 FPS look better but use more memory while playing. "
                + "If Quality (below) is lowered, clips can't be sharper than that. "
                + "Applies the next time you start the filter.", 12, Theme.small, false));
        Button myClips = button("My clips");
        myClips.setAllCaps(false);
        myClips.setOnClickListener(v -> startActivity(new Intent(this, ClipsActivity.class)));
        root.addView(myClips);

        root.addView(check("Vibrate when a clip or screenshot saves", Prefs.vibrate,
                on -> Prefs.setBool(this, "vibrate", on)));
        root.addView(check("Play a sound when a clip or screenshot saves", Prefs.sound,
                on -> Prefs.setBool(this, "sound", on)));
        root.addView(check("Also save the screenshot without the filter", Prefs.rawShot,
                on -> Prefs.setBool(this, "rawShot", on)));

        root.addView(text("Stats overlay", 18, Theme.title, true));
        root.addView(text("Show:", 14, Theme.body, false));
        for (int i = 0; i < Prefs.HUD_ITEMS.length; i++) {
            final int idx = i;
            root.addView(check(Prefs.HUD_ITEMS[i], Prefs.hudItem[i],
                    on -> Prefs.setBool(this, "hudItem" + idx, on)));
        }
        root.addView(text("Position", 14, Theme.body, false));
        LinearLayout posA = radioRow(new String[]{Prefs.HUD_POS_NAMES[0], Prefs.HUD_POS_NAMES[1]},
                -1, null);
        LinearLayout posB = radioRow(new String[]{Prefs.HUD_POS_NAMES[2], Prefs.HUD_POS_NAMES[3]},
                -1, null);
        linkPositions((android.widget.RadioGroup) posA, (android.widget.RadioGroup) posB);
        root.addView(posA);
        root.addView(posB);
        root.addView(text("Size", 14, Theme.body, false));
        root.addView(radioRow(Prefs.HUD_SIZE_NAMES, Prefs.hudSize, i -> Prefs.setInt(this, "hudSize", i)));
        root.addView(text("Background darkness", 14, Theme.body, false));
        SeekBar bgBar = new SeekBar(this);
        bgBar.setMax(100);
        bgBar.setProgress(Prefs.hudBg);
        bgBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) Prefs.setInt(MainActivity.this, "hudBg", p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(bgBar);
        root.addView(text("These change the overlay right away, even while playing. "
                + "FPS here means how many new frames Glimmer drew each second, which follows Roblox's "
                + "FPS but drops on still screens.", 12, Theme.small, false));

        root.addView(text("Past sessions", 18, Theme.title, true));
        sessionBox = new LinearLayout(this);
        sessionBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(sessionBox);
        root.addView(text("After each game (when you stop the filter) you get FPS and ping graphs. "
                + "The last " + Sessions.KEEP + " are kept. Sessions under 20 seconds are skipped.",
                12, Theme.small, false));

        root.addView(text("Presets", 18, Theme.title, true));
        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < Prefs.PRESET_NAMES.length; i++) {
            final int idx = i;
            Button p = button(Prefs.PRESET_NAMES[i]);
            p.setAllCaps(false);
            p.setPadding(0, 0, 0, 0);
            p.setOnClickListener(v -> {
                Prefs.applyPreset(this, idx);
                syncBars();
                preview.requestRender();
            });
            p.setOnLongClickListener(v -> {
                copyText("Glimmer preset", Prefs.toCode(Prefs.PRESET_NAMES[idx], Prefs.PRESETS[idx]));
                Toast.makeText(this, "Preset code copied", Toast.LENGTH_SHORT).show();
                return true;
            });
            builtInBtns[i] = p;
            presets.addView(p, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        root.addView(presets);

        root.addView(text("My presets", 16, Theme.title, true));
        customBox = new LinearLayout(this);
        customBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(customBox);
        LinearLayout saveRow = new LinearLayout(this);
        saveRow.setOrientation(LinearLayout.HORIZONTAL);
        Button save = button("+ Save current");
        save.setAllCaps(false);
        save.setOnClickListener(v -> askName("New preset", "", name ->
                addCustom(new Prefs.Custom(name, Prefs.progress.clone()))));
        Button paste = button("Paste a code");
        paste.setAllCaps(false);
        paste.setOnClickListener(v -> askCode());
        saveRow.addView(save, new LinearLayout.LayoutParams(0, -2, 1f));
        saveRow.addView(paste, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(saveRow);
        root.addView(text("Tap a preset to use it. The one you're using is highlighted. Long-press one of "
                + "yours to copy its code, update, rename or delete it. Long-press a built-in one to copy "
                + "its code. Send a code to a friend and they can tap \"Paste a code\".",
                12, Theme.small, false));
        buildCustom();

        root.addView(text("Fine tune", 18, Theme.title, true));
        for (int i = 0; i < Prefs.NAMES.length; i++) {
            final int idx = i;
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(text(Prefs.NAMES[i], 14, Theme.body, false), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView val = text("", 14, Theme.title, true);
            val.setMinWidth(dp(44));
            val.setGravity(Gravity.END);
            head.addView(val);
            TextView reset = text("Reset", 13, Theme.link, false);
            reset.setPadding(dp(14), dp(10), dp(4), dp(4));
            reset.setOnClickListener(v -> {
                Prefs.set(this, idx, Prefs.PRESETS[0][idx]);
                syncBars();
                preview.requestRender();
            });
            head.addView(reset);
            root.addView(head);
            SeekBar bar = new SeekBar(this);
            bar.setMax(100);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                    vals[idx].setText(valueText(idx, p));
                    if (fromUser) {
                        Prefs.set(MainActivity.this, idx, p);
                        preview.requestRender();
                        highlight();
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            bars[i] = bar;
            vals[i] = val;
            root.addView(bar);
        }
        root.addView(text("Shadows up = brighter dark areas. Highlights down = softer bright areas like the sky. "
                + "Tip: if it gets laggy or hot, lower Glow first (it's the most expensive), "
                + "then Sharpen, or pick a lower Quality.", 12, Theme.small, false));

        root.addView(text("Quality", 18, Theme.title, true));
        android.widget.RadioGroup qg = new android.widget.RadioGroup(this);
        qg.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < Prefs.QUALITY_NAMES.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(1000 + i);
            rb.setText(Prefs.QUALITY_NAMES[i]);
            rb.setTextColor(Theme.body);
            qg.addView(rb, new android.widget.RadioGroup.LayoutParams(0, -2, 1f));
        }
        qg.check(1000 + Prefs.quality);
        qg.setOnCheckedChangeListener((g, id) -> Prefs.setQuality(this, id - 1000));
        root.addView(qg);
        root.addView(text("Lower quality draws the filter at a smaller size and stretches it to fit: "
                + "less lag and heat, but a bit blurrier. Screenshots and clips get smaller too. "
                + "Applies the next time you start the filter.", 12, Theme.small, false));

        root.addView(text("Help", 18, Theme.title, true));
        Button guide = button("Setup guide");
        guide.setAllCaps(false);
        guide.setOnClickListener(v -> showGuide(0));
        root.addView(guide);
        TextView bug = text("Found a bug? Ping Eathen! Tap \"Send bug report\" and pick an app "
                + "to send it to Eathen so the problem can be tracked down.", 14, Theme.warn, false);
        root.addView(bug);
        Button sendReport = button("Send bug report");
        sendReport.setAllCaps(false);
        sendReport.setOnClickListener(v -> BugReport.share(this));
        root.addView(sendReport);
        LinearLayout logRow = new LinearLayout(this);
        logRow.setOrientation(LinearLayout.HORIZONTAL);
        Button copyLog = button("Copy log");
        copyLog.setAllCaps(false);
        copyLog.setOnClickListener(v -> {
            copyText("Glimmer debug log", DebugLog.text());
            Toast.makeText(this, "Log copied. Paste it to Eathen.", Toast.LENGTH_SHORT).show();
        });
        Button showLog = button("Show log");
        showLog.setAllCaps(false);
        showLog.setOnClickListener(v -> showLog());
        Button clearLog = button("Clear");
        clearLog.setAllCaps(false);
        clearLog.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setMessage("Clear the debug log?")
                .setPositiveButton("Clear", (d, w) -> {
                    DebugLog.clear();
                    Toast.makeText(this, "Log cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show());
        logRow.addView(copyLog, new LinearLayout.LayoutParams(0, -2, 1f));
        logRow.addView(showLog, new LinearLayout.LayoutParams(0, -2, 1f));
        logRow.addView(clearLog, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(logRow);
        root.addView(text("The log only records what Glimmer did (filter on/off, which app was in front, "
                + "errors). It stays on your phone unless you copy it.", 12, Theme.small, false));

        ScrollView sv = new ScrollView(this);
        sv.setId(4242); // so the scroll position survives a theme change
        sv.setBackgroundColor(Theme.bg);
        sv.addView(root);
        setContentView(sv);
        syncBars();
        if (!Prefs.guideDone(this)) showGuide(b != null ? b.getInt("guidePage", 0) : 0);
        else if (b == null && DebugLog.takeCrashFlag(this)) offerCrashReport();
    }

    private void offerCrashReport() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("Glimmer crashed last time")
                .setMessage("Sorry about that. Want to send a bug report so it can be fixed? "
                        + "It has your phone model, Glimmer settings and the debug log. "
                        + "Nothing is sent until you pick an app.")
                .setPositiveButton("Send report", (d, w) -> BugReport.share(this))
                .setNegativeButton("Not now", null)
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("guidePage", guidePage);
    }

    @Override
    protected void onDestroy() {
        // Close the guide quietly when the screen rotates; it's reopened at the same page.
        if (guideDialog != null) guideDialog.dismiss();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Preset or brightness may have been changed from the notification.
        syncBars();
        preview.requestRender();
        refresh();
        buildSessions();
        // A game that just ended may still be saving; look again shortly.
        startStop.postDelayed(this::buildSessions, 1500);
    }

    private void toggle() {
        if (FilterService.isRunning()) {
            startService(new Intent(this, FilterService.class).setAction(FilterService.ACTION_STOP));
            startStop.postDelayed(this::refresh, 300);
            return;
        }
        if (FilterAccessibilityService.instance == null) {
            Toast.makeText(this, "Enable the accessibility service first (step 1).", Toast.LENGTH_LONG).show();
            return;
        }
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        startActivityForResult(
                mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForUserChoice()),
                REQ_CAPTURE);
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req == REQ_IMAGE && result == RESULT_OK && data != null && data.getData() != null) {
            android.net.Uri uri = data.getData();
            Toast.makeText(this, "Loading picture...", Toast.LENGTH_SHORT).show();
            // Big photos take a moment to shrink; do it off the screen thread so the app doesn't freeze.
            new Thread(() -> {
                android.graphics.Bitmap bmp = PreviewImage.fromUri(this, uri);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (bmp != null) preview.setImage(bmp);
                    else Toast.makeText(this, "Couldn't open that image.", Toast.LENGTH_LONG).show();
                });
            }, "glimmer-preview").start();
            return;
        }
        if (req == REQ_CAPTURE && result == RESULT_OK && data != null && !FilterService.isRunning()) {
            Intent i = new Intent(this, FilterService.class)
                    .setAction(FilterService.ACTION_START)
                    .putExtra(FilterService.EXTRA_RESULT_CODE, result)
                    .putExtra(FilterService.EXTRA_DATA, data);
            startForegroundService(i);
            startStop.postDelayed(this::refresh, 500);
        }
    }

    private void refresh() {
        boolean a11yOn = FilterAccessibilityService.instance != null;
        boolean running = FilterService.isRunning();
        status.setText("Accessibility service: " + (a11yOn ? "on" : "off")
                + "\nFilter: " + (running ? "running" : "stopped")
                + (running && Prefs.saver && !Saver.reason.isEmpty() ? "\nSaver: " + Saver.reason : ""));
        startStop.setText(running ? "Stop filter" : "2. Start filter");
    }

    private CheckBox check(String label, boolean on, java.util.function.Consumer<Boolean> changed) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setTextColor(Theme.body);
        cb.setChecked(on);
        cb.setOnCheckedChangeListener((v, isOn) -> changed.accept(isOn));
        return cb;
    }

    /** A row of radio buttons. @param picked index checked at the start, or -1. */
    private android.widget.RadioGroup radioRow(String[] names, int picked,
            java.util.function.IntConsumer changed) {
        android.widget.RadioGroup g = new android.widget.RadioGroup(this);
        g.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < names.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(names[i]);
            rb.setTextColor(Theme.body);
            g.addView(rb, new android.widget.RadioGroup.LayoutParams(0, -2, 1f));
            if (i == picked) rb.setChecked(true);
        }
        if (changed != null) {
            g.setOnCheckedChangeListener((gr, id) -> {
                int idx = gr.indexOfChild(gr.findViewById(id));
                if (idx >= 0) changed.accept(idx);
            });
        }
        return g;
    }

    /** Two rows (top, bottom) that act as one choice of four corners. */
    private void linkPositions(android.widget.RadioGroup top, android.widget.RadioGroup bottom) {
        int pos = Prefs.hudPos;
        ((android.widget.RadioButton) (pos < 2 ? top : bottom).getChildAt(pos % 2)).setChecked(true);
        final boolean[] busy = {false};
        top.setOnCheckedChangeListener((g, id) -> {
            if (busy[0] || id == -1) return;
            busy[0] = true; bottom.clearCheck(); busy[0] = false;
            Prefs.setInt(this, "hudPos", g.indexOfChild(g.findViewById(id)));
        });
        bottom.setOnCheckedChangeListener((g, id) -> {
            if (busy[0] || id == -1) return;
            busy[0] = true; top.clearCheck(); busy[0] = false;
            Prefs.setInt(this, "hudPos", 2 + g.indexOfChild(g.findViewById(id)));
        });
    }

    private void buildSessions() {
        if (sessionBox == null) return;
        new Thread(() -> {
            java.util.List<Sessions.Session> all = Sessions.load(this);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                sessionBox.removeAllViews();
                if (all.isEmpty()) {
                    sessionBox.addView(text("None yet. Play with the filter on, then stop it.",
                            12, Theme.small, false));
                    return;
                }
                for (Sessions.Session s : all) {
                    Button b = button(android.text.format.DateFormat.format("MMM d, h:mm a", s.startMs)
                            + "  \u00B7  " + duration(s.secs) + "  \u00B7  " + Math.round(s.avgFps) + " FPS");
                    b.setAllCaps(false);
                    b.setOnClickListener(v -> showSession(s));
                    sessionBox.addView(b);
                }
            });
        }, "glimmer-sessions").start();
    }

    private static String duration(int secs) {
        return secs >= 3600
                ? String.format(java.util.Locale.US, "%d:%02d:%02d", secs / 3600, (secs / 60) % 60, secs % 60)
                : String.format(java.util.Locale.US, "%d:%02d", secs / 60, secs % 60);
    }

    private void showSession(Sessions.Session s) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        box.addView(text("Played " + duration(s.secs), 14, Theme.title, true));
        box.addView(text("FPS: average " + Math.round(s.avgFps) + ", low " + s.lowFps
                + " (95% of the time it was at least this)", 13, Theme.good, false));
        box.addView(new GraphView(this, s.fps, Theme.good, "FPS"), new LinearLayout.LayoutParams(-1, dp(120)));
        box.addView(text(s.avgPing < 0 ? "Ping: no data"
                : "Ping: average " + s.avgPing + " ms, worst " + s.maxPing + " ms", 13, Theme.ping, false));
        box.addView(new GraphView(this, s.ping, Theme.ping, "ping"), new LinearLayout.LayoutParams(-1, dp(120)));
        box.addView(text("Left = start of the session, right = end. Gaps in ping mean it couldn't reach Roblox "
                + "or the notification bar was open.", 11, Theme.small, false));
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new android.app.AlertDialog.Builder(this)
                .setTitle(android.text.format.DateFormat.format("EEE MMM d, h:mm a", s.startMs))
                .setView(sv)
                .setPositiveButton("Close", null)
                .show();
    }

    /** Rebuilds the "My presets" buttons, three per row. */
    private void buildCustom() {
        customBox.removeAllViews();
        customBtns.clear();
        java.util.List<Prefs.Custom> list = Prefs.loadCustom(this);
        if (list.isEmpty()) {
            customBox.addView(text("None yet.", 12, Theme.small, false));
            return;
        }
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                customBox.addView(row);
            }
            final int idx = i;
            final Prefs.Custom p = list.get(i);
            Button b = button(p.name);
            b.setAllCaps(false);
            b.setSingleLine(true);
            b.setEllipsize(android.text.TextUtils.TruncateAt.END);
            b.setOnClickListener(v -> {
                Prefs.applyValues(this, p.v);
                syncBars();
                preview.requestRender();
            });
            customBtns.add(b);
            b.setOnLongClickListener(v -> {
                customMenu(idx);
                return true;
            });
            row.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        // Pad the last row so buttons keep the same width.
        int rest = (3 - list.size() % 3) % 3;
        for (int k = 0; k < rest; k++) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        if (vals[0] != null) highlight();
    }

    private void customMenu(int idx) {
        java.util.List<Prefs.Custom> list = Prefs.loadCustom(this);
        if (idx >= list.size()) return;
        Prefs.Custom p = list.get(idx);
        String[] items = {"Copy preset code", "Update with current settings", "Rename", "Delete"};
        new android.app.AlertDialog.Builder(this)
                .setTitle(p.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        copyText("Glimmer preset", Prefs.toCode(p.name, p.v));
                        Toast.makeText(this, "Preset code copied", Toast.LENGTH_SHORT).show();
                    } else if (which == 1) {
                        System.arraycopy(Prefs.progress, 0, p.v, 0, p.v.length);
                        Prefs.saveCustom(this, list);
                        highlight();
                        Toast.makeText(this, "Updated \"" + p.name + "\"", Toast.LENGTH_SHORT).show();
                    } else if (which == 2) {
                        askName("Rename preset", p.name, name -> {
                            p.name = name;
                            Prefs.saveCustom(this, list);
                            buildCustom();
                        });
                    } else {
                        new android.app.AlertDialog.Builder(this)
                                .setMessage("Delete \"" + p.name + "\"?")
                                .setPositiveButton("Delete", (d2, w2) -> {
                                    list.remove(idx);
                                    Prefs.saveCustom(this, list);
                                    buildCustom();
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                })
                .show();
    }

    private void askName(String title, String start, java.util.function.Consumer<String> done) {
        android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(true);
        in.setText(start);
        in.setSelection(start.length());
        in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(20)});
        in.setHint("Name");
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(in, new LinearLayout.LayoutParams(-1, -2));
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    String name = in.getText().toString().trim();
                    if (name.isEmpty()) name = "Preset";
                    done.accept(name);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void syncBars() {
        for (int i = 0; i < bars.length; i++) {
            bars[i].setProgress(Prefs.progress[i]);
            vals[i].setText(valueText(i, Prefs.progress[i]));
        }
        highlight();
    }

    /** Sliders that start in the middle show -50..+50 so 0 means "unchanged". */
    private static String valueText(int idx, int p) {
        boolean centered = Prefs.PRESETS[0][idx] == 50;
        if (!centered) return String.valueOf(p);
        int d = p - 50;
        return d > 0 ? "+" + d : String.valueOf(d);
    }

    /** Colors the preset button(s) that match the current sliders. */
    private void highlight() {
        int[] cur = Prefs.progress;
        int bi = Prefs.matchBuiltIn(cur);
        for (int i = 0; i < builtInBtns.length; i++) tint(builtInBtns[i], i == bi);
        java.util.List<Prefs.Custom> list = Prefs.loadCustom(this);
        for (int i = 0; i < customBtns.size() && i < list.size(); i++) {
            tint(customBtns.get(i), java.util.Arrays.equals(list.get(i).v, cur));
        }
    }

    private static void tint(Button b, boolean on) {
        b.setBackgroundTintList(on ? android.content.res.ColorStateList.valueOf(0xFF3D6FE0) : null);
        if (b.getTag() == null) b.setTag(b.getTextColors());
        if (on) b.setTextColor(Color.WHITE);
        else b.setTextColor((android.content.res.ColorStateList) b.getTag());
    }

    private void addCustom(Prefs.Custom p) {
        java.util.List<Prefs.Custom> list = Prefs.loadCustom(this);
        if (list.size() >= Prefs.MAX_CUSTOM) {
            Toast.makeText(this, "You can save up to " + Prefs.MAX_CUSTOM
                    + " presets. Long-press one to delete it.", Toast.LENGTH_LONG).show();
            return;
        }
        list.add(p);
        Prefs.saveCustom(this, list);
        buildCustom();
    }

    private void askCode() {
        android.widget.EditText in = new android.widget.EditText(this);
        in.setHint("GLIMMER:Name:30,58,...");
        android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
            CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            if (t != null && t.toString().contains("GLIMMER:")) in.setText(t);
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(in, new LinearLayout.LayoutParams(-1, -2));
        new android.app.AlertDialog.Builder(this)
                .setTitle("Paste a preset code")
                .setView(wrap)
                .setPositiveButton("Add", (d, w) -> {
                    Prefs.Custom p = Prefs.fromCode(in.getText().toString());
                    if (p == null) {
                        Toast.makeText(this, "That doesn't look like a Glimmer preset code.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    addCustom(p);
                    Prefs.applyValues(this, p.v);
                    syncBars();
                    preview.requestRender();
                    Toast.makeText(this, "Added \"" + p.name + "\"", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void copyText(String label, String text) {
        android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text));
    }

    private void showLog() {
        TextView t = new TextView(this);
        t.setText(DebugLog.text());
        t.setTextSize(11);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextColor(Theme.body);
        t.setTextIsSelectable(true);
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
        new android.app.AlertDialog.Builder(this)
                .setTitle("Debug log")
                .setView(sv)
                .setPositiveButton("Copy", (d, w) -> {
                    copyText("Glimmer debug log", DebugLog.text());
                    Toast.makeText(this, "Log copied. Paste it to Eathen.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private static final String[][] GUIDE = {
            {"Welcome to Glimmer",
             "Glimmer puts a filter over Roblox: sharper, more colorful, warmer, whatever you like. "
             + "It only changes the picture, never the game, so it's not a mod or exploit.\n\n"
             + "This takes about a minute to set up."},
            {"Step 1: Accessibility",
             "Tap \"1. Enable accessibility service\", find \"Glimmer filter overlay\" and turn it on.\n\n"
             + "This lets Glimmer draw over Roblox while your taps still go through to the game.\n\n"
             + "If it's greyed out: Settings > Apps > Glimmer > the \u22EE menu at the top > "
             + "\"Allow restricted settings\", then try again."},
            {"Step 2: Start the filter",
             "Open Roblox once, then come back here and tap \"2. Start filter\".\n\n"
             + "Android asks what to share. Pick \"A single app\", then pick Roblox. "
             + "Glimmer only ever sees Roblox, not your other apps or notifications.\n\n"
             + "Android asks this every time you start the filter. That's normal."},
            {"Step 3: Play",
             "Switch to Roblox. The filter turns on by itself when Roblox is in front, and hides "
             + "when you leave or pull down the notification bar.\n\n"
             + "Pick a preset or move the sliders here; the preview at the top shows the change."},
            {"Clips and screenshots",
             "Turn on clips under Extras. Then use the Glimmer notification (expand it) or add the "
             + "\"Glimmer clip\" and \"Glimmer screenshot\" Quick Settings tiles.\n\n"
             + "Screenshots go to Pictures/Glimmer and clips to Movies/Glimmer."},
            {"If something goes wrong",
             "Scroll to Help at the bottom. Tap \"Send bug report\" and send it to Eathen. "
             + "If Glimmer crashes, it offers to send one next time you open it.\n\n"
             + "You can open this guide again from there too."}};

    private int guidePage;
    private android.app.AlertDialog guideDialog;

    private void showGuide(int page) {
        page = Math.max(0, Math.min(GUIDE.length - 1, page));
        guidePage = page;
        final int pg = page;
        boolean last = page == GUIDE.length - 1;
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this)
                .setTitle(GUIDE[page][0] + "  (" + (page + 1) + "/" + GUIDE.length + ")")
                .setMessage(GUIDE[page][1])
                .setCancelable(false)
                .setPositiveButton(last ? "Done" : "Next", (d, w) -> {
                    guideDialog = null;
                    if (last) Prefs.setGuideDone(this); else showGuide(pg + 1);
                });
        if (page > 0) b.setNeutralButton("Back", (d, w) -> { guideDialog = null; showGuide(pg - 1); });
        if (!last) b.setNegativeButton("Skip", (d, w) -> { guideDialog = null; Prefs.setGuideDone(this); });
        guideDialog = b.show();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(10), 0, dp(4));
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private Button button(String s) {
        Button bt = new Button(this);
        bt.setText(s);
        bt.setGravity(Gravity.CENTER);
        bt.setVisibility(View.VISIBLE);
        return bt;
    }
}
