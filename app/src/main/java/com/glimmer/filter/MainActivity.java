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

    private final SeekBar[] bars = new SeekBar[Prefs.NAMES.length];
    private PreviewView preview;
    private TextView status;
    private Button startStop;
    private LinearLayout customBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.load(this);
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(28));

        root.addView(text("Glimmer", 28, Color.WHITE, true));
        root.addView(text("Shader-style filters for Roblox on your phone. "
                + "Works by filtering the final picture, so it can't add real shadows or reflections.",
                14, 0xFFBBBBBB, false));

        root.addView(text("Preview (sample scene)", 18, Color.WHITE, true));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.HORIZONTAL);
        TextView l1 = text("Normal", 12, 0xFFBBBBBB, false);
        TextView l2 = text("Filtered", 12, 0xFFBBBBBB, false);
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

        status = text("", 14, 0xFFFFD166, false);
        status.setPadding(0, dp(16), 0, dp(8));
        root.addView(status);

        Button a11y = button("1. Enable accessibility service");
        a11y.setOnClickListener(v -> {
            Toast.makeText(this, "Find \"Glimmer filter overlay\" and turn it on", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        root.addView(a11y);
        root.addView(text("If it's greyed out: Settings > Apps > Glimmer > ⋮ menu > "
                + "\"Allow restricted settings\", then try again.", 12, 0xFF999999, false));

        startStop = button("2. Start filter");
        startStop.setOnClickListener(v -> toggle());
        root.addView(startStop);
        root.addView(text("Open Roblox first. When Android asks, choose \"A single app\" and pick Roblox. "
                + "Then switch to Roblox; the filter turns on and off by itself.",
                12, 0xFF999999, false));

        root.addView(text("Extras", 18, Color.WHITE, true));
        CheckBox hud = new CheckBox(this);
        hud.setText("Stats overlay in game (ping, FPS, battery, temperature, time)");
        hud.setTextColor(0xFFDDDDDD);
        hud.setChecked(Prefs.hud);
        hud.setOnCheckedChangeListener((cb, on) -> Prefs.setHud(this, on));
        root.addView(hud);
        CheckBox saver = new CheckBox(this);
        saver.setText("Auto battery/heat saver (turns off glow/sharpen when hot or low battery)");
        saver.setTextColor(0xFFDDDDDD);
        saver.setChecked(Prefs.saver);
        saver.setOnCheckedChangeListener((cb, on) -> Prefs.setSaver(this, on));
        root.addView(saver);
        root.addView(text("Ping is the connection time from your phone to Roblox, not the game "
                + "server's own number.", 12, 0xFF999999, false));

        CheckBox smart = new CheckBox(this);
        smart.setText("Smart saver (experimental): lowers effects when your FPS drops");
        smart.setTextColor(0xFFDDDDDD);
        smart.setChecked(Prefs.smart);
        smart.setOnCheckedChangeListener((cb, on) -> Prefs.setSmart(this, on));
        root.addView(smart);

        CheckBox shot = new CheckBox(this);
        shot.setText("Screenshot button in game (saves the filtered picture to Pictures/Glimmer)");
        shot.setTextColor(0xFFDDDDDD);
        shot.setChecked(Prefs.shotBtn);
        shot.setOnCheckedChangeListener((cb, on) -> Prefs.setShotBtn(this, on));
        root.addView(shot);

        CheckBox clip = new CheckBox(this);
        clip.setText("Clip button: save the last seconds of play with game sound only (no mic)");
        clip.setTextColor(0xFFDDDDDD);
        clip.setChecked(Prefs.clip);
        clip.setOnCheckedChangeListener((cb, on) -> {
            Prefs.setClip(this, on);
            if (on) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
        });
        root.addView(clip);

        final TextView clipLabel = text("Clip length: " + Prefs.clipSecs + " s", 14, 0xFFDDDDDD, false);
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
        fl.setTextColor(0xFFDDDDDD);
        fl.setChecked(Prefs.floatBtns);
        fl.setOnCheckedChangeListener((cb, on) -> Prefs.setFloatBtns(this, on));
        root.addView(fl);
        root.addView(text("Use Clip and Screenshot from the Glimmer notification (expand it), or add the "
                + "\"Glimmer clip\" and \"Glimmer screenshot\" tiles: swipe down twice, tap the pencil, "
                + "and drag them in. Changes to these options apply the next "
                + "time you start the filter. Clips are kept in memory and include the filter; "
                + "the audio is Roblox's sound only.", 12, 0xFF999999, false));

        root.addView(text("Presets", 18, Color.WHITE, true));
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
            presets.addView(p, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        root.addView(presets);

        root.addView(text("My presets", 16, Color.WHITE, true));
        customBox = new LinearLayout(this);
        customBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(customBox);
        Button save = button("+ Save current settings as preset");
        save.setAllCaps(false);
        save.setOnClickListener(v -> askName("New preset", "", name -> {
            java.util.List<Prefs.Custom> list = Prefs.loadCustom(this);
            if (list.size() >= Prefs.MAX_CUSTOM) {
                Toast.makeText(this, "You can save up to " + Prefs.MAX_CUSTOM
                        + " presets. Long-press one to delete it.", Toast.LENGTH_LONG).show();
                return;
            }
            list.add(new Prefs.Custom(name, Prefs.progress.clone()));
            Prefs.saveCustom(this, list);
            buildCustom();
        }));
        root.addView(save);
        root.addView(text("Tap a preset to use it. Long-press one of yours to update, rename or delete it.",
                12, 0xFF999999, false));
        buildCustom();

        root.addView(text("Fine tune", 18, Color.WHITE, true));
        for (int i = 0; i < Prefs.NAMES.length; i++) {
            final int idx = i;
            root.addView(text(Prefs.NAMES[i], 14, 0xFFDDDDDD, false));
            SeekBar bar = new SeekBar(this);
            bar.setMax(100);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                    if (fromUser) {
                        Prefs.set(MainActivity.this, idx, p);
                        preview.requestRender();
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            bars[i] = bar;
            root.addView(bar);
        }
        root.addView(text("Tip: if it gets laggy or hot, lower Glow first (it's the most expensive), "
                + "then Sharpen, or set everything to Off.", 12, 0xFF999999, false));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF15151C);
        sv.addView(root);
        setContentView(sv);
        syncBars();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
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
            android.graphics.Bitmap bmp = PreviewImage.fromUri(this, data.getData());
            if (bmp != null) preview.setImage(bmp);
            else Toast.makeText(this, "Couldn't open that image.", Toast.LENGTH_LONG).show();
            return;
        }
        if (req == REQ_CAPTURE && result == RESULT_OK && data != null) {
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

    /** Rebuilds the "My presets" buttons, three per row. */
    private void buildCustom() {
        customBox.removeAllViews();
        java.util.List<Prefs.Custom> list = Prefs.loadCustom(this);
        if (list.isEmpty()) {
            customBox.addView(text("None yet.", 12, 0xFF999999, false));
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
            b.setOnLongClickListener(v -> {
                customMenu(idx);
                return true;
            });
            row.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        // Pad the last row so buttons keep the same width.
        int rest = (3 - list.size() % 3) % 3;
        for (int k = 0; k < rest; k++) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
    }

    private void customMenu(int idx) {
        java.util.List<Prefs.Custom> list = Prefs.loadCustom(this);
        if (idx >= list.size()) return;
        Prefs.Custom p = list.get(idx);
        String[] items = {"Update with current settings", "Rename", "Delete"};
        new android.app.AlertDialog.Builder(this)
                .setTitle(p.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        System.arraycopy(Prefs.progress, 0, p.v, 0, p.v.length);
                        Prefs.saveCustom(this, list);
                        Toast.makeText(this, "Updated \"" + p.name + "\"", Toast.LENGTH_SHORT).show();
                    } else if (which == 1) {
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
        for (int i = 0; i < bars.length; i++) bars[i].setProgress(Prefs.progress[i]);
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
