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
    // [v1.0 anchor F13] Coder B: REQ_LOCATION = 103 and onRequestPermissionsResult go here.
    /** "Remember Wi-Fi networks" option A: Location permission, asked only when the user picks it. */
    private static final int REQ_LOCATION = 103;
    // v1.0 (Coder B): Blind test (built only when tapped) and Wi-Fi memory views.
    private BlindTest blindTest;
    private LinearLayout blindPanel;
    private TextView blindTitle;
    private CheckBox wifiCheck;
    private TextView wifiModeLine;

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        // Only the Location answer is handled; notifications (1) and audio (REQ_AUDIO) stay as before.
        if (req != REQ_LOCATION) return;
        boolean fine = false;
        for (int i = 0; perms != null && res != null && i < perms.length && i < res.length; i++) {
            if (Manifest.permission.ACCESS_FINE_LOCATION.equals(perms[i])
                    && res[i] == android.content.pm.PackageManager.PERMISSION_GRANTED) fine = true;
        }
        if (!Prefs.wifiMemory) return;   // turned off again meanwhile
        // Denied, or only "approximate": use the router address. Never ask again by itself.
        Prefs.setInt(this, "wifiMode", fine ? 1 : 2);
        DebugLog.log("Wi-Fi memory: " + (fine ? "using the network name (Location allowed)"
                : "using the router address (Location not allowed)"));
        Toast.makeText(this, fine ? "Using the network name" : "No problem: using the router address instead.",
                Toast.LENGTH_LONG).show();
        updateWifiModeLine();
    }

    // ---- v1.0 Remember Wi-Fi networks (Coder B) ----

    /** Asked every time the switch is turned on. Cancel unticks it again. */
    private void askWifiMode() {
        final boolean[] chosen = {false};
        new android.app.AlertDialog.Builder(this)
                .setTitle("Remember Wi-Fi networks")
                .setMessage("How should Glimmer tell your Wi-Fi networks apart?\n\n"
                        + "A) Use Location permission: knows the exact network. Android only shares the Wi-Fi name "
                        + "with apps that have Location permission. Glimmer never looks at where you are, and stores "
                        + "only a scrambled code of the name.\n\n"
                        + "B) No new permission: uses your router's address. Different networks with the same router "
                        + "address may be mixed up.")
                .setPositiveButton("A) Use Location", (d, w) -> {
                    chosen[0] = true;
                    Prefs.setInt(this, "wifiMode", 2);      // until Android answers
                    Prefs.setBool(this, "wifiMemory", true);
                    updateWifiModeLine();
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
                })
                .setNegativeButton("B) No permission", (d, w) -> {
                    chosen[0] = true;
                    Prefs.setInt(this, "wifiMode", 2);
                    Prefs.setBool(this, "wifiMemory", true);
                    DebugLog.log("Wi-Fi memory: on (router address)");
                    updateWifiModeLine();
                })
                .setNeutralButton("Cancel", null)
                .setOnDismissListener(d -> {
                    if (!chosen[0] && wifiCheck != null && !isDestroyed()) wifiCheck.setChecked(false);
                })
                .show();
    }

    private void updateWifiModeLine() {
        if (wifiModeLine == null) return;
        if (!Prefs.wifiMemory) { wifiModeLine.setVisibility(View.GONE); return; }
        wifiModeLine.setVisibility(View.VISIBLE);
        boolean byName = Prefs.wifiMode == 1 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
        wifiModeLine.setText(byName ? "Telling networks apart by: network name"
                : "Telling networks apart by: router address (networks with the same router address may be "
                        + "mixed up)");
    }

    // ---- v1.0 Blind test (Coder B). Nothing is built or kept until the button is tapped. ----

    private void startBlindTest() {
        if (blindTest != null) return;
        blindTest = new BlindTest(Prefs.progress.clone(), new java.util.Random());
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        blindTitle = text("", 16, Theme.title, true);
        panel.addView(blindTitle);
        panel.addView(text("Left and right are two different looks. Names are hidden on purpose.",
                12, Theme.small, false));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"Left", "Right", "Can't tell"};
        int[] picks = {BlindTest.LEFT, BlindTest.RIGHT, BlindTest.SAME};
        for (int i = 0; i < 3; i++) {
            final int pick = picks[i];
            Button b = button(labels[i]);
            b.setAllCaps(false);
            b.setOnClickListener(v -> pickBlind(pick));
            row.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        panel.addView(row);
        Button cancel = button("Cancel");
        cancel.setAllCaps(false);
        cancel.setOnClickListener(v -> {
            DebugLog.log("Blind test cancelled");
            endBlindTest();
        });
        panel.addView(cancel);
        LinearLayout parent = (LinearLayout) preview.getParent();
        parent.addView(panel, parent.indexOfChild(preview) + 1);
        blindPanel = panel;
        DebugLog.log("Blind test started");
        showBlindRound();
        View sv = findViewById(4242);
        if (sv instanceof ScrollView) {
            sv.post(() -> ((ScrollView) sv).smoothScrollTo(0, Math.max(0, preview.getTop() - dp(40))));
        }
    }

    private static float[] shaderOf(int[] p) {
        float[] f = new float[Prefs.COUNT];
        for (int i = 0; i < f.length; i++) f[i] = p[i];
        return Presets.toShader(f);
    }

    private void showBlindRound() {
        if (blindTest == null) return;
        blindTitle.setText("Round " + blindTest.round() + " of " + BlindTest.ROUNDS + ": which looks better?");
        preview.setAB(shaderOf(blindTest.left()), shaderOf(blindTest.right()));
    }

    private void pickBlind(int choice) {
        if (blindTest == null || blindTest.done()) return;
        blindTest.pick(choice);
        if (blindTest.done()) finishBlindTest(); else showBlindRound();
    }

    private void finishBlindTest() {
        final int[] result = blindTest.result();
        preview.setAB(PreviewView.NEUTRAL, shaderOf(result));
        if (blindPanel != null) blindPanel.setVisibility(View.GONE);
        DebugLog.log("Blind test finished");
        boolean full = Prefs.loadCustom(this).size() >= Prefs.MAX_CUSTOM;
        android.app.AlertDialog.Builder db = new android.app.AlertDialog.Builder(this)
                .setTitle("Your look is ready")
                .setMessage("Left is no filter, right is your new look.")
                .setOnCancelListener(d -> endBlindTest());
        if (full) {
            Toast.makeText(this, "You have " + Prefs.MAX_CUSTOM + " presets. Delete one first.",
                    Toast.LENGTH_LONG).show();
            db.setPositiveButton("Use without saving", (d, w) -> {
                endBlindTest();
                useLook(result);
            });
        } else {
            db.setPositiveButton("Save and use", (d, w) -> {
                endBlindTest();
                saveLook(result, true);
            });
            db.setNeutralButton("Save", (d, w) -> {
                endBlindTest();
                saveLook(result, false);
            });
        }
        db.setNegativeButton("Discard", (d, w) -> endBlindTest());
        db.show();
    }

    private void saveLook(int[] result, boolean use) {
        askName("Name your look", "My look", name -> {
            java.util.List<Prefs.Custom> list = Prefs.loadCustom(this);
            if (list.size() >= Prefs.MAX_CUSTOM) {
                Toast.makeText(this, "You have " + Prefs.MAX_CUSTOM + " presets. Delete one first.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            list.add(new Prefs.Custom(name, result.clone()));
            Prefs.saveCustom(this, list);
            buildCustom();
            if (use) useLook(result);
            Toast.makeText(this, "Saved \"" + name + "\"", Toast.LENGTH_SHORT).show();
        });
    }

    private void useLook(int[] result) {
        Prefs.applyValues(this, result.clone());
        syncBars();
        preview.requestRender();
    }

    /** Removes the panel and goes back to the normal preview. Nothing is saved. */
    private void endBlindTest() {
        blindTest = null;
        if (blindPanel != null) {
            LinearLayout parent = (LinearLayout) blindPanel.getParent();
            if (parent != null) parent.removeView(blindPanel);
            blindPanel = null;
        }
        blindTitle = null;
        if (preview != null) preview.setAB(null, null);
    }

    private final SeekBar[] bars = new SeekBar[Prefs.COUNT];
    private final TextView[] vals = new TextView[Prefs.COUNT];
    private final Button[] builtInBtns = new Button[Prefs.PRESET_NAMES.length];
    private final java.util.List<Button> customBtns = new java.util.ArrayList<>();
    private PreviewView preview;
    private TextView status;
    private Button startStop;
    private LinearLayout customBox;
    private LinearLayout sessionBox;
    private Button a11yBtn;
    private TextView a11yHint;
    private CheckBox hudCheck;
    private Button profileBtn, manageBtn;
    private TextView updateBanner;
    private final SeekBar[] fxBars = new SeekBar[Effects.COUNT];
    private final TextView[] fxVals = new TextView[Effects.COUNT];
    private String updatePage;
    // Performance and network
    private CheckBox stutterCheck, lowFpsCheck;
    // v1.0 (Coder A): Guess stutter causes, Heat fingerprint status line.
    private CheckBox causeCheck;
    private TextView heatPrintLine;
    private TextView heatNeedsSaver, lowFpsNote, lagInline, lagStepText;
    private LagCheck lagCheck;
    /** A lag check was stopped because the screen was recreated (rotation, leaving it). */
    private boolean lagStopped;
    /** A lag check is running right now (started, not yet finished, failed or cancelled). */
    private boolean lagRunning;
    private android.app.AlertDialog lagProgress, lagResult;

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

        updateBanner = text("", 14, Theme.link, true);
        updateBanner.setVisibility(View.GONE);
        updateBanner.setOnClickListener(v -> openUpdatePage());
        root.addView(updateBanner);

        status = text("", 14, Theme.warn, false);
        status.setPadding(0, dp(16), 0, dp(8));
        root.addView(status);

        Button a11y = button("1. Enable accessibility service");
        a11yBtn = a11y;
        a11y.setOnClickListener(v -> {
            Toast.makeText(this, "Find \"Glimmer filter overlay\" and turn it on", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        root.addView(a11y);
        a11yHint = text("If it's greyed out: Settings > Apps > Glimmer > ⋮ menu > "
                + "\"Allow restricted settings\", then try again.", 12, Theme.small, false);
        root.addView(a11yHint);

        startStop = button("2. Start filter");
        startStop.setTextSize(18);
        startStop.setMinimumHeight(dp(64));
        startStop.setOnClickListener(v -> toggle());
        root.addView(startStop);
        root.addView(text("Open Roblox first. When Android asks, choose \"A single app\" and pick Roblox. "
                + "Then switch to Roblox; the filter turns on and off by itself.",
                12, Theme.small, false));

        root.addView(text("Game profile", 18, Theme.title, true));
        LinearLayout profRow = new LinearLayout(this);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        profileBtn = button("Profile: None");
        profileBtn.setAllCaps(false);
        profileBtn.setSingleLine(true);
        profileBtn.setEllipsize(android.text.TextUtils.TruncateAt.END);
        profileBtn.setOnClickListener(v -> pickProfile());
        manageBtn = button("Manage");
        manageBtn.setAllCaps(false);
        manageBtn.setOnClickListener(v -> manageProfile());
        profRow.addView(profileBtn, new LinearLayout.LayoutParams(0, -2, 2f));
        profRow.addView(manageBtn, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(profRow);
        root.addView(text("A profile remembers the filter look and the stats overlay switch for one game. "
                + "Pick one, and any change you make is saved to it. Switch profiles here or with the "
                + "Profile button in the Glimmer notification.", 12, Theme.small, false));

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
        // [v1.0 anchor F3 panel] Coder B: the blind test panel is inserted right under the preview (only when tapped).
        // (startBlindTest() adds it after the preview in this layout; nothing is built until then.)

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

        // Everything else lives under "Advanced settings" so the first screen stays simple.
        final LinearLayout adv = new LinearLayout(this);
        adv.setOrientation(LinearLayout.VERTICAL);
        adv.setVisibility(Prefs.advOpen ? View.VISIBLE : View.GONE);
        final Button advBtn = button(Prefs.advOpen ? "Hide advanced settings \u25B4" : "Advanced settings \u25BE");
        advBtn.setAllCaps(false);
        advBtn.setOnClickListener(v -> {
            boolean open = adv.getVisibility() != View.VISIBLE;
            adv.setVisibility(open ? View.VISIBLE : View.GONE);
            advBtn.setText(open ? "Hide advanced settings \u25B4" : "Advanced settings \u25BE");
            Prefs.setBool(this, "advOpen", open);
        });
        root.addView(advBtn);
        root.addView(adv);
        adv.addView(text("Fine tune", 18, Theme.title, true));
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
            adv.addView(head);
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
            adv.addView(bar);
        }
        adv.addView(text("Shadows up = brighter dark areas. Highlights down = softer bright areas like the sky. "
                + "Tip: if it gets laggy or hot, lower Glow first (it's the most expensive), "
                + "then Sharpen, or pick a lower Quality.", 12, Theme.small, false));
        // [v1.0 anchor F3 button] Coder B: "Blind test: find my look" button and hint go here, before "Quality".
        Button blind = button("Blind test: find my look");
        blind.setAllCaps(false);
        blind.setOnClickListener(v -> startBlindTest());
        adv.addView(blind);
        adv.addView(text("Pick the better of two pictures 6 times. Glimmer narrows down brightness, contrast, "
                + "warmth, color and sharpness and saves the result as a preset. Your current look isn't changed "
                + "unless you choose it.", 12, Theme.small, false));

        adv.addView(text("Quality", 18, Theme.title, true));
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
        adv.addView(qg);
        adv.addView(text("Lower quality draws the filter at a smaller size and stretches it to fit: "
                + "less lag and heat, but a bit blurrier. Screenshots and clips get smaller too. "
                + "Applies the next time you start the filter.", 12, Theme.small, false));

        adv.addView(text("Extras", 18, Theme.title, true));
        CheckBox hud = new CheckBox(this);
        hudCheck = hud;
        hud.setText("Stats overlay in game (ping, FPS, battery, temperature, time)");
        hud.setTextColor(Theme.body);
        hud.setChecked(Prefs.hud);
        hud.setOnCheckedChangeListener((cb, on) -> Prefs.setHud(this, on));
        adv.addView(hud);
        CheckBox saver = new CheckBox(this);
        saver.setText("Auto battery/heat saver (turns off glow/sharpen when hot or low battery)");
        saver.setTextColor(Theme.body);
        saver.setChecked(Prefs.saver);
        saver.setOnCheckedChangeListener((cb, on) -> {
            Prefs.setSaver(this, on);
            if (heatNeedsSaver != null) heatNeedsSaver.setVisibility(on ? View.GONE : View.VISIBLE);
        });
        adv.addView(saver);
        adv.addView(text("Ping is the connection time from your phone to Roblox, not the game "
                + "server's own number.", 12, Theme.small, false));

        CheckBox smart = new CheckBox(this);
        smart.setText("Smart saver (experimental): lowers effects when your FPS drops and the phone is warm");
        smart.setTextColor(Theme.body);
        smart.setChecked(Prefs.smart);
        smart.setOnCheckedChangeListener((cb, on) -> Prefs.setSmart(this, on));
        adv.addView(smart);

        CheckBox shot = new CheckBox(this);
        shot.setText("Screenshot button in game (saves the filtered picture to Pictures/Glimmer)");
        shot.setTextColor(Theme.body);
        shot.setChecked(Prefs.shotBtn);
        shot.setOnCheckedChangeListener((cb, on) -> Prefs.setShotBtn(this, on));
        adv.addView(shot);

        CheckBox clip = new CheckBox(this);
        clip.setText("Clip button: save the last seconds of play with game sound only (no mic)");
        clip.setTextColor(Theme.body);
        clip.setChecked(Prefs.clip);
        clip.setOnCheckedChangeListener((cb, on) -> {
            Prefs.setClip(this, on);
            if (on) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
        });
        adv.addView(clip);

        final TextView clipLabel = text("Clip length: " + Prefs.clipSecs + " s", 14, Theme.body, false);
        adv.addView(clipLabel);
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
        adv.addView(clipBar);
        CheckBox fl = new CheckBox(this);
        fl.setText("Also show floating buttons on screen (off = notification and Quick Settings tiles only)");
        fl.setTextColor(Theme.body);
        fl.setChecked(Prefs.floatBtns);
        fl.setOnCheckedChangeListener((cb, on) -> Prefs.setFloatBtns(this, on));
        adv.addView(fl);
        adv.addView(text("Use Clip and Screenshot from the Glimmer notification (expand it), or add the "
                + "\"Glimmer clip\" and \"Glimmer screenshot\" tiles: swipe down twice, tap the pencil, "
                + "and drag them in. Changes to these options apply the next "
                + "time you start the filter. Clips are kept in memory and include the filter; "
                + "the audio is Roblox's sound only.", 12, Theme.small, false));

        adv.addView(text("Clip quality", 14, Theme.body, false));
        adv.addView(radioRow(Prefs.CLIP_RES_NAMES, Prefs.clipRes, i -> Prefs.setInt(this, "clipRes", i)));
        adv.addView(radioRow(new String[]{"30 FPS", "60 FPS"}, Prefs.clipFpsIdx,
                i -> Prefs.setInt(this, "clipFps", i)));
        adv.addView(text("1080p and 60 FPS look better but use more memory while playing. "
                + "If Quality (below) is lowered, clips can't be sharper than that. "
                + "Applies the next time you start the filter.", 12, Theme.small, false));
        Button myClips = button("My clips");
        myClips.setAllCaps(false);
        myClips.setOnClickListener(v -> startActivity(new Intent(this, ClipsActivity.class)));
        adv.addView(myClips);

        adv.addView(check("Vibrate when a clip or screenshot saves", Prefs.vibrate,
                on -> Prefs.setBool(this, "vibrate", on)));
        adv.addView(check("Play a sound when a clip or screenshot saves", Prefs.sound,
                on -> Prefs.setBool(this, "sound", on)));
        adv.addView(check("Also save the screenshot without the filter", Prefs.rawShot,
                on -> Prefs.setBool(this, "rawShot", on)));

        adv.addView(text("Stats overlay", 18, Theme.title, true));
        adv.addView(check("Minimal: show only the FPS, in big text", Prefs.hudMinimal,
                on -> Prefs.setBool(this, "hudMinimal", on)));
        adv.addView(text("Show:", 14, Theme.body, false));
        for (int i = 0; i < Prefs.HUD_ITEMS.length; i++) {
            final int idx = i;
            CheckBox item = check(Prefs.HUD_ITEMS[i], Prefs.hudItem[i], on -> {
                Prefs.setBool(this, "hudItem" + idx, on);
                if (idx != Prefs.HUD_LOW_FPS) return;
                // The 1% low item needs frame timing, so turn "Record stutter details" on for the user.
                if (lowFpsNote != null) lowFpsNote.setVisibility(on ? View.VISIBLE : View.GONE);
                if (on) {
                    Prefs.setBool(this, "stutterOn", true);
                    if (stutterCheck != null && !stutterCheck.isChecked()) stutterCheck.setChecked(true);
                }
            });
            adv.addView(item);
            if (i == Prefs.HUD_LOW_FPS) {
                lowFpsCheck = item;
                lowFpsNote = text("Needs \"Record stutter details\" (turned on for you).", 12, Theme.small, false);
                lowFpsNote.setPadding(dp(32), 0, 0, 0);
                lowFpsNote.setVisibility(Prefs.hudItem[i] ? View.VISIBLE : View.GONE);
                adv.addView(lowFpsNote);
            }
        }
        adv.addView(text("Position", 14, Theme.body, false));
        LinearLayout posA = radioRow(new String[]{Prefs.HUD_POS_NAMES[0], Prefs.HUD_POS_NAMES[1]},
                -1, null);
        LinearLayout posB = radioRow(new String[]{Prefs.HUD_POS_NAMES[2], Prefs.HUD_POS_NAMES[3]},
                -1, null);
        linkPositions((android.widget.RadioGroup) posA, (android.widget.RadioGroup) posB);
        adv.addView(posA);
        adv.addView(posB);
        adv.addView(text("Size", 14, Theme.body, false));
        adv.addView(radioRow(Prefs.HUD_SIZE_NAMES, Prefs.hudSize, i -> Prefs.setInt(this, "hudSize", i)));
        adv.addView(text("Background darkness", 14, Theme.body, false));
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
        adv.addView(bgBar);
        adv.addView(text("These change the overlay right away, even while playing. "
                + "FPS here means how many new frames Glimmer drew each second, which follows Roblox's "
                + "FPS but drops on still screens.", 12, Theme.small, false));

        buildPerformance(adv);

        adv.addView(text("Past sessions", 18, Theme.title, true));
        sessionBox = new LinearLayout(this);
        sessionBox.setOrientation(LinearLayout.VERTICAL);
        adv.addView(sessionBox);
        adv.addView(text("After each game (when you stop the filter) you get FPS and ping graphs. "
                + "The last " + Sessions.KEEP + " are kept. Sessions under 20 seconds are skipped.",
                12, Theme.small, false));

        adv.addView(text("Extra effects", 18, Theme.title, true));
        adv.addView(text("More controls than the sliders above: a fake shiny reflection on the ground, shadow and "
                + "highlight tints, gamma, glow size, haze, film grain and a color fringe. They only change the "
                + "picture on your screen. Glimmer never modifies, hooks or injects into Roblox.", 12, Theme.small, false));
        for (int i = 0; i < Effects.COUNT; i++) {
            final int idx = i;
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(text(Effects.NAMES[i], 14, Theme.body, false), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView val = text("", 14, Theme.title, true);
            val.setMinWidth(dp(44));
            val.setGravity(Gravity.END);
            head.addView(val);
            adv.addView(head);
            adv.addView(text(Effects.HELP[i], 11, Theme.small, false));
            SeekBar bar = new SeekBar(this);
            bar.setMax(100);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                    fxVals[idx].setText(String.valueOf(p));
                    if (!fromUser) return;
                    Prefs.setFxOne(MainActivity.this, idx, p);
                    preview.requestRender();
                    int kept = Prefs.fxProgress[idx];   // some effects have a safe range
                    if (kept != p) s.setProgress(kept);
                }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            fxBars[i] = bar;
            fxVals[i] = val;
            adv.addView(bar);
        }
        Button fxReset = button("Turn all extra effects off");
        fxReset.setAllCaps(false);
        fxReset.setOnClickListener(v -> {
            Prefs.setFx(this, Effects.DEFAULT);
            syncFx();
            preview.requestRender();
        });
        adv.addView(fxReset);
        syncFx();

        buildSmartPicture(adv);

        adv.addView(text("Appearance", 18, Theme.title, true));
        adv.addView(radioRow(Theme.NAMES, Prefs.themeMode(this), i -> {
            if (i == Prefs.themeMode(this)) return;
            Prefs.setThemeMode(this, i);
            recreate();
        }));
        adv.addView(text("Auto follows your phone's light/dark setting.", 12, Theme.small, false));

        root.addView(text("Help", 18, Theme.title, true));
        Button upd = button("Check for updates");
        upd.setAllCaps(false);
        upd.setOnClickListener(v -> checkForUpdates(false));
        root.addView(upd);
        root.addView(check("Check for updates when I open Glimmer (about once a day; only asks GitHub "
                + "for the newest version number)", Prefs.autoUpdate,
                on -> Prefs.setBool(this, "autoUpdate", on)));
        // v1.0 F16 Crash-safe mode (on by default).
        root.addView(check("Crash-safe mode: after a crash, ask whether to turn off the smart and v1.0 features",
                Prefs.crashSafe, on -> Prefs.setBool(this, "crashSafe", on)));
        root.addView(text("On by default. It never changes anything without asking.", 12, Theme.small, false));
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
        if (b != null && b.getBoolean("lagStopped", false)) showLagStopped();
        if (!Prefs.guideDone(this)) {
            // First-ever launch (or first v1.0 run before the guide was finished): store the crash-check
            // baseline now, so a crash before the guide is done is reported on a later launch instead of being
            // swallowed as "first run".
            if (Prefs.lastExitSeenMs(this) < 0) { DebugLog.takeCrashFlag(this); crashExitSinceLastLook(); }
            showGuide(b != null ? b.getInt("guidePage", 0) : 0);
        }
        else if (!crashChecked) { crashChecked = true; checkLastCrash(); }
        if (b == null && Prefs.autoUpdate
                && System.currentTimeMillis() - Prefs.lastUpdateCheck(this) > 24L * 3600 * 1000) {
            checkForUpdates(true);
        }
    }

    /** @param quiet true for the automatic check: say nothing unless there is an update. */
    private void checkForUpdates(boolean quiet) {
        if (!quiet) Toast.makeText(this, "Checking for updates...", Toast.LENGTH_SHORT).show();
        UpdateCheck.run(this, info -> {
            if (isDestroyed()) return;
            if (info.ok) Prefs.setLastUpdateCheck(this, System.currentTimeMillis());
            if (info.ok && info.newer) {
                updatePage = info.page;
                updateBanner.setText("Update available: Glimmer " + info.tag + " (you have " + info.current
                        + "). Tap to open the download page.");
                updateBanner.setVisibility(View.VISIBLE);
                if (!quiet) Toast.makeText(this, "A newer version is available.", Toast.LENGTH_LONG).show();
            } else if (!quiet) {
                updateBanner.setVisibility(View.GONE);
                Toast.makeText(this, info.ok ? "You have the latest version (" + info.current + ")."
                        : "Couldn't check. Is your internet on?", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void openUpdatePage() {
        String url = updatePage != null ? updatePage
                : "https://github.com/Eathenisfat/Glimmer-Roblox-filter-ggs-/releases";
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (RuntimeException e) {
            Toast.makeText(this, "No browser found. Go to: " + url, Toast.LENGTH_LONG).show();
        }
    }



    // ---- Extra effects ----

    private void syncFx() {
        for (int i = 0; i < Effects.COUNT; i++) {
            if (fxBars[i] == null) continue;
            fxBars[i].setProgress(Prefs.fxProgress[i]);
            fxVals[i].setText(String.valueOf(Prefs.fxProgress[i]));
        }
    }


    // ---- Performance and network ----

    private void buildPerformance(LinearLayout adv) {
        adv.addView(text("Performance and network", 18, Theme.title, true));
        adv.addView(text("Tools that measure how your game runs. They only read numbers from your phone and "
                + "network. They never touch Roblox.", 12, Theme.hint, false));

        // 7. Stutter details
        stutterCheck = check("Record stutter details", Prefs.stutterOn, on -> {
            Prefs.setBool(this, "stutterOn", on);
            // Nothing is recorded while this is off, so the "1% low FPS" item (which needs it) goes off too.
            if (!on && lowFpsCheck != null && lowFpsCheck.isChecked()) lowFpsCheck.setChecked(false);
            if (!on && causeCheck != null && causeCheck.isChecked()) causeCheck.setChecked(false);
        });
        adv.addView(stutterCheck);
        adv.addView(text("While you play, remembers how smooth each frame was, so Sessions can show 1% lows, "
                + "hitches and a frame-time graph.", 12, Theme.hint, false));
        adv.addView(text("Cost: tiny, but uses a bit more memory for long sessions.", 12, Theme.small, false));
        adv.addView(text("Overlay options \"1% low FPS\" and \"Battery left\" are in the stats overlay \"Show\" "
                + "list above.", 12, Theme.small, false));

        // v1.0 F2 Guess stutter causes (needs stutter details, so it turns them on)
        causeCheck = check("Guess stutter causes", Prefs.stutterCause, on -> {
            Prefs.setBool(this, "stutterCause", on);
            if (on && stutterCheck != null && !stutterCheck.isChecked()) stutterCheck.setChecked(true);
        });
        adv.addView(causeCheck);
        adv.addView(text("Notes what was going on at each hitch (heat, battery saver, charging, weak Wi-Fi) and "
                + "shows a pattern in Past sessions.", 12, Theme.hint, false));
        adv.addView(text("Cost: tiny.", 12, Theme.small, false));

        // 9. Heat prediction
        // Android often has no headroom reading on the very first ask: show "Checking..." and ask again
        // a moment later before saying "Not supported".
        boolean heatOk = Saver.headroomSupported(this);
        CheckBox heat = check("Heat prediction", heatOk && Prefs.heatPredict, on -> Prefs.setBool(this, "heatPredict", on));
        heat.setEnabled(heatOk);
        adv.addView(heat);
        adv.addView(text("Watches how fast your phone is heating up and turns heavy effects off a little early, "
                + "before it slows itself down.", 12, Theme.hint, false));
        adv.addView(text("Cost: tiny. Works only on phones that report their heat forecast to Android.",
                12, Theme.small, false));
        if (!heatOk) {
            TextView heatState = text("Checking...", 12, Theme.small, false);
            adv.addView(heatState);
            recheckHeat(heat, heatState, 2);
        }
        heatNeedsSaver = text("Also needs \"Auto battery/heat saver\" turned on.", 12, Theme.warn, false);
        heatNeedsSaver.setVisibility(Prefs.saver ? View.GONE : View.VISIBLE);
        adv.addView(heatNeedsSaver);

        // v1.0 F1 Heat fingerprint
        adv.addView(check("Heat fingerprint", Prefs.heatPrint, on -> {
            Prefs.setBool(this, "heatPrint", on);
            refreshHeatPrintLine();
        }));
        adv.addView(text("Learns how fast your phone heats up with each look, so you know how long you can play "
                + "before it gets hot.", 12, Theme.hint, false));
        adv.addView(text("Cost: tiny. Learns only while you play.", 12, Theme.small, false));
        heatPrintLine = text("", 12, Theme.body, false);
        adv.addView(heatPrintLine);
        refreshHeatPrintLine();
        Button heatByLook = button("Heat by look");
        heatByLook.setAllCaps(false);
        heatByLook.setOnClickListener(v -> showHeatByLook());
        adv.addView(heatByLook);

        // v1.0 F8 Battery cost per effect
        adv.addView(check("Battery cost per effect", Prefs.batteryCost, on -> Prefs.setBool(this, "batteryCost", on)));
        adv.addView(text("Compares battery drain in games with each effect on and off, to guess what each one "
                + "costs.", 12, Theme.hint, false));
        adv.addView(text("Cost: tiny.", 12, Theme.small, false));
        Button seeCost = button("See battery cost");
        seeCost.setAllCaps(false);
        seeCost.setOnClickListener(v -> showBatteryCost());
        adv.addView(seeCost);

        // 8. Lag check
        adv.addView(text("Checks your Wi-Fi, your router, your internet and Roblox's website. "
                + "Takes about 15 seconds. Stay on Wi-Fi.", 12, Theme.hint, false));
        Button lagBtn = button("Run lag check");
        lagBtn.setOnClickListener(v -> runLagCheck());
        adv.addView(lagBtn);
        lagInline = text("", 12, Theme.heat, false);
        lagInline.setVisibility(View.GONE);
        adv.addView(lagInline);
        // [v1.0 anchor F13] Coder B: "Remember Wi-Fi networks" block goes here (after lagInline).
        wifiCheck = check("Remember Wi-Fi networks", Prefs.wifiMemory, on -> {
            if (on && !Prefs.wifiMemory) askWifiMode();
            else if (!on) {
                Prefs.setBool(this, "wifiMemory", false);
                updateWifiModeLine();
            }
        });
        adv.addView(wifiCheck);
        adv.addView(text("Keeps lag check results for each Wi-Fi network, so you can see if one place is often "
                + "laggy. Only a scrambled code of the network is stored.", 12, Theme.hint, false));
        adv.addView(text("Cost: none while playing. Works only when you run a lag check.", 12, Theme.small, false));
        adv.addView(text("To remove Location later: Settings > Apps > Glimmer > Permissions.", 12, Theme.small, false));
        wifiModeLine = text("", 12, Theme.small, false);
        adv.addView(wifiModeLine);
        updateWifiModeLine();
        Button clearWifi = button("Clear Wi-Fi history");
        clearWifi.setAllCaps(false);
        clearWifi.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setMessage("Forget lag check results for all Wi-Fi networks?")
                .setPositiveButton("Clear", (d, w) -> {
                    WifiSpotsFile.clear(this);
                    Prefs.newWifiSalt(this);
                    DebugLog.log("Wi-Fi memory: history cleared");
                    Toast.makeText(this, "Wi-Fi history cleared", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show());
        adv.addView(clearWifi);
    }

    /** Heat fingerprint status line: shown only when the feature is on, filled on a background thread. */
    private void refreshHeatPrintLine() {
        if (heatPrintLine == null) return;
        if (!Prefs.heatPrint) { heatPrintLine.setVisibility(View.GONE); return; }
        heatPrintLine.setVisibility(View.VISIBLE);
        heatPrintLine.setText("Current look: ...");
        new Thread(() -> {
            String line = HeatPrintFile.currentLine(this);
            runOnUiThread(() -> {
                if (!isDestroyed() && Prefs.heatPrint) heatPrintLine.setText(line);
            });
        }, "glimmer-heatprint").start();
    }

    private void showHeatByLook() {
        new Thread(() -> {
            java.util.List<String> lines = HeatPrintFile.summary(this);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(dp(20), dp(8), dp(20), dp(8));
                if (lines.isEmpty()) box.addView(text("Nothing learned yet. Play with the filter on.", 13, Theme.body, false));
                for (String l : lines) box.addView(text(l, 13, Theme.body, false));
                ScrollView sv = new ScrollView(this);
                sv.addView(box);
                new android.app.AlertDialog.Builder(this)
                        .setTitle("Heat by look")
                        .setView(sv)
                        .setPositiveButton("Close", null)
                        .setNeutralButton("Forget heat data", (d, w) -> new android.app.AlertDialog.Builder(this)
                                .setMessage("Forget everything learned about heat?")
                                .setPositiveButton("Forget", (d2, w2) -> {
                                    new Thread(() -> {
                                        HeatPrintFile.forget(this);
                                        runOnUiThread(this::refreshHeatPrintLine);
                                    }, "glimmer-heatprint").start();
                                    DebugLog.log("Heat fingerprint: data cleared");
                                })
                                .setNegativeButton("Cancel", null)
                                .show())
                        .show();
            });
        }, "glimmer-heatprint").start();
    }

    private void showBatteryCost() {
        new Thread(() -> {
            java.util.List<EffectCost.Sample> all = EffectCostFile.load(this);
            float hours = EffectCost.totalHours(all);
            String[] lines = hours >= EffectCost.MIN_HOURS ? EffectCost.lines(all) : null;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setPadding(dp(20), dp(8), dp(20), dp(8));
                if (lines == null) {
                    box.addView(text(String.format(java.util.Locale.US, "Needs about 3 h of play (now %.1f h). "
                            + "Only play off the charger counts.", hours), 13, Theme.body, false));
                } else {
                    box.addView(text(String.format(java.util.Locale.US, "Rough guess from %.1f h of play. The game, "
                            + "screen brightness and signal change drain too.", hours), 12, Theme.small, false));
                    for (String l : lines) box.addView(text(l, 13, Theme.body, false));
                }
                ScrollView sv = new ScrollView(this);
                sv.addView(box);
                new android.app.AlertDialog.Builder(this)
                        .setTitle("Battery cost per effect")
                        .setView(sv)
                        .setPositiveButton("Close", null)
                        .setNeutralButton("Forget battery data", (d, w) -> new android.app.AlertDialog.Builder(this)
                                .setMessage("Forget all battery cost data?")
                                .setPositiveButton("Forget", (d2, w2) -> {
                                    // On Sessions.IO, after any queued session save, so that save can't re-add data after the clear.
                                    final android.content.Context app = getApplicationContext();
                                    Sessions.IO.execute(() -> EffectCostFile.clear(app));
                                    DebugLog.log("Battery cost: data cleared");
                                })
                                .setNegativeButton("Cancel", null)
                                .show())
                        .show();
            });
        }, "glimmer-cost").start();
    }

    /**
     * Asks again for the heat forecast in 1.5 s; Android may answer NaN when asked twice within a second,
     * so it tries {@code triesLeft} times before saying "Not supported".
     */
    private void recheckHeat(CheckBox heat, TextView heatState, int triesLeft) {
        heatState.postDelayed(() -> {
            if (isDestroyed()) return;
            if (Saver.headroomSupported(this)) {
                heatState.setVisibility(View.GONE);
                heat.setChecked(Prefs.heatPredict);
                heat.setEnabled(true);
            } else if (triesLeft > 1) {
                recheckHeat(heat, heatState, triesLeft - 1);
            } else {
                heatState.setText("Not supported on this phone");
            }
        }, 1500);
    }

    private void dismissLag() {
        if (lagProgress != null) { lagProgress.dismiss(); lagProgress = null; }
        if (lagResult != null) { lagResult.dismiss(); lagResult = null; }
    }

    private void showLagStopped() {
        lagStopped = true;
        lagInline.setText("Lag check stopped because the screen turned or you left it. "
                + "Tap \"Run lag check\" to try again.");
        lagInline.setTextColor(Theme.small);
        lagInline.setVisibility(View.VISIBLE);
    }

    private void runLagCheck() {
        if (lagCheck != null) lagCheck.cancel();
        dismissLag();
        lagStopped = false;
        lagRunning = false;
        lagInline.setTextColor(Theme.heat);
        lagInline.setVisibility(View.GONE);
        if (!LagCheck.hasNetwork(this)) {
            Toast.makeText(this, "No internet connection", Toast.LENGTH_SHORT).show();
            lagInline.setText("Glimmer couldn't find a network. Turn on Wi-Fi or mobile data, then run the "
                    + "check again.");
            lagInline.setVisibility(View.VISIBLE);
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        lagStepText = text(LagCheck.STEP_TEXT[0], 14, Theme.body, false);
        box.addView(lagStepText);
        box.addView(text("About 15 seconds. Keep this screen open.", 12, Theme.small, false));
        android.widget.ProgressBar pb = new android.widget.ProgressBar(this);
        pb.setIndeterminate(true);
        box.addView(pb);
        final LagCheck check = new LagCheck(this);
        lagCheck = check;
        lagRunning = true;
        lagProgress = new android.app.AlertDialog.Builder(this)
                .setTitle("Lag check")
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("Cancel", (d, w) -> {
                    check.cancel();
                    lagRunning = false;
                    lagProgress = null;
                    Toast.makeText(this, "Lag check cancelled", Toast.LENGTH_SHORT).show();
                })
                .show();
        check.start(new LagCheck.Listener() {
            @Override public void onStep(int step) {
                if (isDestroyed() || lagCheck != check || lagStepText == null) return;
                lagStepText.setText(LagCheck.STEP_TEXT[Math.max(0, Math.min(3, step))]);
            }
            @Override public void onResult(LagVerdict.Result r) {
                if (isDestroyed() || lagCheck != check) return;
                lagRunning = false;
                lagStopped = false;   // it finished: nothing was stopped
                if (lagProgress != null) { lagProgress.dismiss(); lagProgress = null; }
                showLagResult(r);
            }
            @Override public void onFailed() {
                if (isDestroyed() || lagCheck != check) return;
                lagRunning = false;
                lagStopped = false;   // it finished: nothing was stopped
                if (lagProgress != null) { lagProgress.dismiss(); lagProgress = null; }
                Toast.makeText(MainActivity.this, "The lag check couldn't finish. Try again.",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private static int sevColor(int severity) {
        return severity == LagVerdict.GOOD ? Theme.good : severity == LagVerdict.WARN ? Theme.ping
                : severity == LagVerdict.NEUTRAL ? Theme.small : Theme.heat;
    }

    private void showLagResult(LagVerdict.Result r) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        box.addView(text(r.headline, 16, sevColor(r.severity), true));
        // [v1.0 anchor F13 result] Coder B: "This network: ..." summary line goes here (13sp).
        if (!r.spotLine.isEmpty()) {
            box.addView(text(r.spotLine + (r.spotFallback ? " (router address: Location is off or not allowed)" : ""),
                    13, Theme.body, false));
        }
        if (!r.noFacts.isEmpty()) box.addView(text(r.noFacts, 13, Theme.body, false));
        for (LagVerdict.Fact f : r.facts) {
            String full = "• " + f.lead + f.status + f.tail;
            android.text.SpannableString sp = new android.text.SpannableString(full);
            int from = 2 + f.lead.length();
            sp.setSpan(new android.text.style.ForegroundColorSpan(sevColor(f.severity)), from,
                    from + f.status.length(), 0);
            sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), from,
                    from + f.status.length(), 0);
            TextView t = text("", 13, Theme.body, false);
            t.setText(sp);
            t.setPadding(0, dp(4), 0, dp(2));
            box.addView(t);
        }
        box.addView(text("What to try: " + r.tryText, 13, Theme.hint, false));
        box.addView(text(LagVerdict.FOOTNOTE, 11, Theme.small, false));
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        lagResult = new android.app.AlertDialog.Builder(this)
                .setTitle("Lag check result")
                .setView(sv)
                .setNeutralButton("Run again", (d, w) -> { lagResult = null; runLagCheck(); })
                .setPositiveButton("Close", (d, w) -> lagResult = null)
                .setOnCancelListener(d -> lagResult = null)
                .show();
    }

    // ---- Smart picture ----

    private void buildSmartPicture(LinearLayout adv) {
        adv.addView(text("Smart picture", 18, Theme.title, true));
        adv.addView(text("Extra picture helpers. Each one is its own switch and starts OFF. Ones marked \"heavy\" "
                + "can lower your FPS, and Glimmer can switch them off for you when FPS or heat gets bad.",
                12, Theme.hint, false));

        // 1. Auto brightness
        pendingNote = "Not shown in the Preview, it only works while you play.";
        LinearLayout sub = smartSwitch(adv, "Auto brightness",
                "Slowly brightens dark scenes and calms very bright ones, so you don't have to keep moving the sliders.",
                "Cost: small (checks the picture a few times a second).", false, Prefs.autoExposure,
                on -> Prefs.setBool(this, "autoExposure", on));
        smartSlider(sub, Prefs.autoExposureAmt, p -> Prefs.setInt(this, "autoExposureAmt", p));

        // 2. Lift dark areas (heavy)
        sub = smartSwitch(adv, "Lift dark areas (heavy)",
                "Brightens only the dark parts of the screen, like caves and night, without washing out the bright parts.",
                "Cost: uses more GPU and may lower FPS.", true, Prefs.localContrast,
                on -> Prefs.setBool(this, "localContrast", on));
        smartSlider(sub, Prefs.localContrastAmt, p -> Prefs.setInt(this, "localContrastAmt", p));

        // 3. Auto look
        pendingNote = "Not shown in the Preview, it only works while you play.";
        sub = smartSwitch(adv, "Auto look",
                "Picks and blends your presets by itself depending on what's on screen (dark, colorful, flat). "
                        + "No AI, just simple rules.",
                "Cost: small. It changes your look on its own, so turn it off if it feels odd.", false, Prefs.autoLook,
                on -> Prefs.setBool(this, "autoLook", on));
        smartSlider(sub, Prefs.autoLookAmt, p -> Prefs.setInt(this, "autoLookAmt", p));

        // 4. Smooth jagged edges (heavy)
        smartSwitch(adv, "Smooth jagged edges (heavy)",
                "Softens stair-step edges on lines and objects. Makes the picture slightly softer.",
                "Cost: uses more GPU and may lower FPS.", true, Prefs.edgeSmooth,
                on -> Prefs.setBool(this, "edgeSmooth", on));

        // 5. Color look
        sub = smartSwitch(adv, "Color look",
                "Gives the whole picture a film-style color tint. Built-in looks only.",
                "Cost: small.", false, Prefs.lutOn, on -> Prefs.setBool(this, "lutOn", on));
        sub.addView(smartRadios(LutBuilder.NAMES, LutBuilder.INFO, Prefs.lutLook, i -> {
            Prefs.setInt(this, "lutLook", i);
            preview.requestRender();
        }));
        smartSlider(sub, Prefs.lutAmt, p -> Prefs.setInt(this, "lutAmt", p));

        // 6. Color-blind help
        sub = smartSwitch(adv, "Color-blind help",
                "Shifts colors so hard-to-tell colors stand out more. Pick the type that matches you.",
                "Cost: small.", false, Prefs.colorBlindOn, on -> Prefs.setBool(this, "colorBlindOn", on));
        sub.addView(smartRadios(ColorBlind.NAMES, ColorBlind.INFO, Prefs.colorBlindMode, i -> {
            Prefs.setInt(this, "colorBlindMode", i);
            preview.requestRender();
        }));
        smartSlider(sub, Prefs.colorBlindAmt, p -> Prefs.setInt(this, "colorBlindAmt", p));

        // 6b. Visibility boost (heavy)
        sub = smartSwitch(adv, "Visibility boost (heavy)",
                "Adds a thin dark outline around objects so they stand out from the background.",
                "Cost: uses more GPU and may lower FPS.", true, Prefs.visibilityBoost,
                on -> Prefs.setBool(this, "visibilityBoost", on));
        smartSlider(sub, Prefs.visibilityAmt, p -> Prefs.setInt(this, "visibilityAmt", p));

        // [v1.0 anchor F5] Coder B: "Sharpen less while moving" smartSwitch + slider go here, before the Tip.
        pendingNote = "Not shown in the Preview, it only works while you play.";
        sub = smartSwitch(adv, "Sharpen less while moving",
                "Keeps full sharpening when the picture is still and softens it while you turn or run, so moving "
                        + "edges don't shimmer.",
                "Cost: small (checks the picture a few times a second).", false, Prefs.motionSharp,
                on -> Prefs.setBool(this, "motionSharp", on));
        smartSlider(sub, Prefs.motionSharpAmt, p -> Prefs.setInt(this, "motionSharpAmt", p));
        sub.addView(text("Does nothing while Sharpen is 0.", 12, Theme.small, false));

        adv.addView(text("Tip: turn on one helper at a time and compare with the Preview. If FPS drops, turn off "
                + "the ones marked \"heavy\" first.", 12, Theme.small, false));
    }

    /** Optional extra small line for the next smartSwitch call. */
    private String pendingNote;

    /** A switch with a one-line explanation and a cost line; returns the box for its sub-controls. */
    private LinearLayout smartSwitch(LinearLayout adv, String label, String explain, String cost, boolean heavyCost,
            boolean on, java.util.function.Consumer<Boolean> changed) {
        LinearLayout sub = new LinearLayout(this);
        sub.setOrientation(LinearLayout.VERTICAL);
        sub.setPadding(dp(24), 0, 0, 0);
        sub.setVisibility(on ? View.VISIBLE : View.GONE);
        adv.addView(check(label, on, isOn -> {
            changed.accept(isOn);
            sub.setVisibility(isOn ? View.VISIBLE : View.GONE);
            preview.requestRender();
        }));
        adv.addView(text(explain, 12, Theme.hint, false));
        adv.addView(text(cost, 12, heavyCost ? Theme.warn : Theme.small, false));
        if (pendingNote != null) adv.addView(text(pendingNote, 12, Theme.small, false));
        pendingNote = null;
        adv.addView(sub);
        return sub;
    }

    /** "Strength: 60" slider (0-100) inside a sub-control box. */
    private void smartSlider(LinearLayout sub, int start, java.util.function.IntConsumer changed) {
        final TextView label = text("Strength: " + start, 14, Theme.body, false);
        sub.addView(label);
        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        bar.setProgress(start);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                label.setText("Strength: " + p);
                if (!fromUser) return;
                changed.accept(p);
                preview.requestRender();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        sub.addView(bar);
    }

    /** A vertical list of radio buttons: the name, and a smaller grey line of explanation under it. */
    private android.widget.RadioGroup smartRadios(String[] names, String[] info, int picked,
            java.util.function.IntConsumer changed) {
        android.widget.RadioGroup g = new android.widget.RadioGroup(this);
        g.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < names.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(View.generateViewId());
            String more = info[i].isEmpty() ? "" : "\n" + info[i];
            android.text.SpannableString t = new android.text.SpannableString(names[i] + more);
            if (!more.isEmpty()) {
                int from = names[i].length();
                t.setSpan(new android.text.style.ForegroundColorSpan(Theme.small), from, t.length(), 0);
                t.setSpan(new android.text.style.RelativeSizeSpan(0.85f), from, t.length(), 0);
            }
            rb.setText(t);
            rb.setTextColor(Theme.body);
            g.addView(rb, new android.widget.RadioGroup.LayoutParams(-1, -2));
            if (i == picked) rb.setChecked(true);
        }
        g.setOnCheckedChangeListener((gr, id) -> {
            int idx = gr.indexOfChild(gr.findViewById(id));
            if (idx >= 0) changed.accept(idx);
        });
        return g;
    }

    // ---- Game profiles ----

    private void refreshProfile() {
        if (profileBtn == null) return;
        String name = Prefs.activeProfileName(this);
        profileBtn.setText("Profile: " + (name == null ? "None" : name));
        manageBtn.setEnabled(name != null);
    }

    /** Sliders, profile button and the stats checkbox all follow the stored settings. */
    private void syncAll() {
        syncBars();
        syncFx();
        refreshProfile();
        if (hudCheck != null && hudCheck.isChecked() != Prefs.hud) hudCheck.setChecked(Prefs.hud);
    }

    private void pickProfile() {
        java.util.List<Profiles.Profile> list = Prefs.loadProfiles(this);
        int active = Prefs.activeProfile;
        String[] items = new String[list.size() + 2];
        items[0] = (active < 0 ? "\u2713 " : "") + "None (don't remember changes)";
        for (int i = 0; i < list.size(); i++) items[i + 1] = (i == active ? "\u2713 " : "") + list.get(i).name;
        items[items.length - 1] = "+ New profile from current settings";
        new android.app.AlertDialog.Builder(this)
                .setTitle("Game profile")
                .setItems(items, (d, which) -> {
                    if (which == items.length - 1) {
                        if (list.size() >= Profiles.MAX) {
                            Toast.makeText(this, "You can have up to " + Profiles.MAX + " profiles.",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        askName("New profile", "", name -> {
                            Prefs.addProfile(this, name);
                            syncAll();
                        });
                        return;
                    }
                    Prefs.selectProfile(this, which - 1);
                    syncAll();
                    preview.requestRender();
                })
                .show();
    }

    private void manageProfile() {
        final int idx = Prefs.activeProfile;
        java.util.List<Profiles.Profile> list = Prefs.loadProfiles(this);
        if (idx < 0 || idx >= list.size()) return;
        final String name = list.get(idx).name;
        new android.app.AlertDialog.Builder(this)
                .setTitle(name)
                .setItems(new String[]{"Rename", "Delete"}, (d, which) -> {
                    if (which == 0) {
                        askName("Rename profile", name, newName -> {
                            Prefs.renameProfile(this, idx, newName);
                            refreshProfile();
                        });
                    } else {
                        new android.app.AlertDialog.Builder(this)
                                .setMessage("Delete the profile \"" + name + "\"? Your current sliders stay as they are.")
                                .setPositiveButton("Delete", (d2, w2) -> {
                                    Prefs.deleteProfile(this, idx);
                                    refreshProfile();
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                })
                .show();
    }

    // ---- v1.0 F16 Crash-safe mode ----

    /**
     * Once per process: set when the crash check has actually run (not while the setup guide defers it), so a
     * rotation or recreate() in the same process skips it, but a new process (e.g. after the service crashed and
     * the screen is restored from recents with a saved state) checks again.
     */
    private static boolean crashChecked;

    /**
     * Once per process (see crashChecked). Crashed = the crash flag from the Java crash handler,
     * or a crash exit (Java or native, e.g. a GPU driver) that Android recorded since the last look.
     */
    private void checkLastCrash() {
        boolean firstV1Run = Prefs.lastExitSeenMs(this) < 0;
        boolean javaCrash = DebugLog.takeCrashFlag(this);
        boolean exitCrash = crashExitSinceLastLook();
        // First run of v1.0: a crash flag left over from an older version is cleared without asking.
        if (firstV1Run) return;
        if (!javaCrash && !exitCrash) return;
        if (Prefs.crashSafe) askCrashSafe(javaCrash ? "java" : "native");
        else offerCrashReport("Glimmer crashed last time", null);
    }

    /** Reads Android's last few exit reasons once; only REASON_CRASH and REASON_CRASH_NATIVE count. */
    private boolean crashExitSinceLastLook() {
        try {
            android.app.ActivityManager am = getSystemService(android.app.ActivityManager.class);
            if (am == null) return false;
            java.util.List<android.app.ApplicationExitInfo> list =
                    am.getHistoricalProcessExitReasons(getPackageName(), 0, 5);
            long[] ts = new long[list.size()];
            int[] reasons = new int[list.size()];
            for (int i = 0; i < ts.length; i++) {
                ts[i] = list.get(i).getTimestamp();
                reasons[i] = list.get(i).getReason();
            }
            long last = Prefs.lastExitSeenMs(this);
            if (last < 0) {
                // First run of v1.0: don't report crashes from before the update.
                Prefs.setLastExitSeenMs(this, Math.max(System.currentTimeMillis(), CrashSafe.newestSeen(0, ts)));
                return false;
            }
            boolean crashed = CrashSafe.crashedSince(last, ts, reasons,
                    android.app.ApplicationExitInfo.REASON_CRASH, android.app.ApplicationExitInfo.REASON_CRASH_NATIVE);
            long newest = CrashSafe.newestSeen(last, ts);
            if (newest != last) Prefs.setLastExitSeenMs(this, newest);
            return crashed;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void askCrashSafe(String kind) {
        DebugLog.log("Crash-safe: asked after a crash (" + kind + ")");
        new android.app.AlertDialog.Builder(this)
                .setTitle("Glimmer stopped unexpectedly last time")
                .setMessage("Turn off the smart features and v1.0 features to be safe? Your sliders, presets and "
                        + "profiles stay. You can turn things back on one at a time in Advanced settings.")
                .setCancelable(false)
                .setPositiveButton("Turn off", (d, w) -> {
                    // Color-blind help and Visibility boost stay as they are (an accessibility need).
                    for (String k : CrashSafe.TURN_OFF) if (CrashSafe.shouldTurnOff(k)) Prefs.setBool(this, k, false);
                    DebugLog.log("Crash-safe: turned off smart and v1.0 features");
                    Toast.makeText(this, "Smart and v1.0 features turned off", Toast.LENGTH_SHORT).show();
                    offerCrashReport("Send a bug report?", this::recreate);
                })
                .setNegativeButton("Keep my settings", (d, w) -> {
                    DebugLog.log("Crash-safe: kept settings");
                    offerCrashReport("Send a bug report?", null);
                })
                .show();
    }

    /**
     * The crash report offer, then {@code after} (may be null) once it is closed (used to rebuild the screen).
     * After the crash-safe question it is a single follow-up with its own title, not a second "crashed" dialog.
     */
    private void offerCrashReport(String title, Runnable after) {
        boolean followUp = !title.startsWith("Glimmer crashed");
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage((followUp ? "" : "Sorry about that. ")
                        + "Want to send a bug report so it can be fixed? "
                        + "It has your phone model, Glimmer settings and the debug log. "
                        + "Nothing is sent until you pick an app.")
                .setPositiveButton("Send report", (d, w) -> BugReport.share(this))
                .setNegativeButton("Not now", null)
                .setOnDismissListener(d -> { if (after != null && !isDestroyed()) after.run(); })
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("guidePage", guidePage);
        // A check that is still running is cancelled in onDestroy; say so on the new screen.
        // One that already finished (or failed, or was cancelled by the user) was not stopped.
        out.putBoolean("lagStopped", lagStopped || lagRunning);
    }

    @Override
    protected void onDestroy() {
        // Close the guide quietly when the screen rotates; it's reopened at the same page.
        if (guideDialog != null) guideDialog.dismiss();
        if (lagCheck != null) lagCheck.cancel();
        dismissLag();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The preset, sliders or profile may have been changed from the notification.
        syncAll();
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
        startStop.setText(running ? "Stop filter" : a11yOn ? "Start filter" : "2. Start filter");
        // Step 1 is done once the accessibility service is on, so get it out of the way.
        a11yBtn.setVisibility(a11yOn ? View.GONE : View.VISIBLE);
        a11yHint.setVisibility(a11yOn ? View.GONE : View.VISIBLE);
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
        if (s.hasFrames()) {
            box.addView(text("Smoothness: 1% low " + Math.round(s.low1) + " FPS, " + s.hitches
                    + (s.hitches == 1 ? " hitch" : " hitches"), 13, Theme.good, false));
            box.addView(text("\"1% low\" = the FPS of your worst moments. A hitch = a frame over 50 ms. Freezes up to 1 second while playing count; longer pauses and still screens are skipped.",
                    11, Theme.small, false));
            addStutterCause(box, s.cause);
            int lvl = FrameStats.pacingLevel(s.jitter);
            if (lvl >= 0) {
                String word = FrameStats.pacingWord(lvl);
                android.text.SpannableString ps = new android.text.SpannableString("Pacing: " + word);
                ps.setSpan(new android.text.style.ForegroundColorSpan(
                        lvl == 0 ? Theme.good : lvl == 1 ? Theme.ping : Theme.heat), 8, ps.length(), 0);
                TextView pt = text("", 13, Theme.body, false);
                pt.setText(ps);
                box.addView(pt);
            }
            box.addView(new GraphView(this, s.worstMs, Theme.warn, "frame time"),
                    new LinearLayout.LayoutParams(-1, dp(120)));
            box.addView(text("Frame time graph: each point is the slowest frame in that second. Lower is better, "
                    + "spikes are stutters. 16 ms = 60 FPS, 33 ms = 30 FPS.", 11, Theme.small, false));
        }
        box.addView(text(s.avgPing < 0 ? "Ping: no data"
                : "Ping: average " + s.avgPing + " ms, worst " + s.maxPing + " ms", 13, Theme.ping, false));
        box.addView(new GraphView(this, s.ping, Theme.ping, "ping"), new LinearLayout.LayoutParams(-1, dp(120)));
        float tFirst = -1, tMax = 0;
        for (float t : s.temp) {
            if (t <= 0) continue;
            if (tFirst < 0) tFirst = t;
            tMax = Math.max(tMax, t);
        }
        if (tFirst > 0) {
            box.addView(text(String.format(java.util.Locale.US, "Temperature: started at %.1f \u00B0C, peaked at %.1f \u00B0C",
                    tFirst, tMax), 13, Theme.heat, false));
            box.addView(new GraphView(this, s.temp, Theme.heat, "temperature", true),
                    new LinearLayout.LayoutParams(-1, dp(120)));
        }
        if (BatteryEstimate.showForSession(s.drain, s.secs)) {
            box.addView(text("Battery: drained about " + Math.round(s.drain) + "% per hour", 13, Theme.body, false));
            float full = BatteryEstimate.fullChargeHours(s.drain);
            box.addView(text(full > BatteryEstimate.MAX_HOURS ? "A full charge is more than 24 h of play"
                    : "A full charge is about " + BatteryEstimate.fullChargeText(s.drain) + " of play",
                    11, Theme.small, false));
        }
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

    /** v1.0 F2: "Stutter cause (a guess)" lines for a session, when it has at least a minute of data. */
    private void addStutterCause(LinearLayout box, int[] cause) {
        int[][] c = StutterCause.split(cause);
        if (c == null || c[0][1] < 60) return;
        box.addView(text("Stutter cause (a guess):", 13, Theme.body, true));
        for (String l : StutterCause.lines(c[0][0], c[0][1], c[1], c[2])) box.addView(text(l, 13, Theme.body, false));
        String tip = StutterCause.tip(c[0][0], c[0][1], c[1], c[2]);
        if (tip != null) box.addView(text(tip, 11, Theme.small, false));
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
             + "Pick a preset on the first screen. For finer control, open \"Advanced settings\". The preview shows the change."},
            {"Clips and screenshots",
             "Turn on clips under Advanced settings > Extras. Then use the Glimmer notification (expand it) or add the "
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
