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
    private Button a11yBtn;
    private TextView a11yHint;
    private CheckBox hudCheck;
    private Button profileBtn, manageBtn;
    private TextView updateBanner;
    private TextView aiStatus;
    private final SeekBar[] fxBars = new SeekBar[Effects.COUNT];
    private final TextView[] fxVals = new TextView[Effects.COUNT];
    private TextView mcpInfo;
    private CheckBox mcpAllow;
    private LinearLayout mcpBox;
    private String updatePage;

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
        saver.setOnCheckedChangeListener((cb, on) -> Prefs.setSaver(this, on));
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
            adv.addView(check(Prefs.HUD_ITEMS[i], Prefs.hudItem[i],
                    on -> Prefs.setBool(this, "hudItem" + idx, on)));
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
                + "picture on your screen. Glimmer never modifies, hooks or injects into Roblox. Claude can set "
                + "these too (see Claude connection).", 12, Theme.small, false));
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

        adv.addView(text("Claude connection (uses your Claude subscription)", 18, Theme.title, true));
        adv.addView(text("Lets Claude (the chat app or website, Claude Code, or Claude Desktop) look at your game and "
                + "change Glimmer's filter and extra effects, using your normal Claude subscription: no API key. It "
                + "works the other way round from AI look: you chat with Claude, and Claude uses Glimmer's tools. "
                + "It can only look at the picture and change Glimmer's own settings. It cannot control the game, "
                + "stop the filter, or touch your files, and Glimmer never modifies Roblox.", 12, Theme.small, false));
        mcpAllow = new CheckBox(this);
        mcpAllow.setText("Allow Claude to connect (off by default)");
        mcpAllow.setTextColor(Theme.body);
        mcpAllow.setChecked(Prefs.mcpAllowed);
        mcpAllow.setOnCheckedChangeListener((cb, on) -> {
            if (on == Prefs.mcpAllowed) return;
            if (on) {
                mcpNotice(() -> { Prefs.setMcpAllowed(this, true); refreshMcp(); },
                        () -> mcpAllow.setChecked(false));
            } else {
                Prefs.setMcpAllowed(this, false);
                refreshMcp();
            }
        });
        adv.addView(mcpAllow);
        mcpBox = new LinearLayout(this);
        mcpBox.setOrientation(LinearLayout.VERTICAL);
        mcpInfo = text("", 12, Theme.body, false);
        mcpBox.addView(mcpInfo);
        LinearLayout mcpRow1 = new LinearLayout(this);
        mcpRow1.setOrientation(LinearLayout.HORIZONTAL);
        Button copyToken = button("Copy token");
        copyToken.setAllCaps(false);
        copyToken.setOnClickListener(v -> {
            copyText("Glimmer token", Prefs.ensureMcpToken(this));
            Toast.makeText(this, "Token copied. Keep it private.", Toast.LENGTH_SHORT).show();
        });
        Button newToken = button("New token");
        newToken.setAllCaps(false);
        newToken.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                .setMessage("Make a new token? The old one stops working, so Claude needs the new one.")
                .setPositiveButton("New token", (d, w) -> { Prefs.regenerateMcpToken(this); refreshMcp(); })
                .setNegativeButton("Cancel", null)
                .show());
        Button port = button("Port");
        port.setAllCaps(false);
        port.setOnClickListener(v -> askPort());
        mcpRow1.addView(copyToken, new LinearLayout.LayoutParams(0, -2, 1f));
        mcpRow1.addView(newToken, new LinearLayout.LayoutParams(0, -2, 1f));
        mcpRow1.addView(port, new LinearLayout.LayoutParams(0, -2, 1f));
        mcpBox.addView(mcpRow1);
        LinearLayout mcpRow2 = new LinearLayout(this);
        mcpRow2.setOrientation(LinearLayout.HORIZONTAL);
        Button copyCmd = button("Copy Claude Code command");
        copyCmd.setAllCaps(false);
        copyCmd.setOnClickListener(v -> {
            copyText("Claude Code command", claudeCodeCommand());
            Toast.makeText(this, "Copied. It includes your token, so don't share it.", Toast.LENGTH_LONG).show();
        });
        Button copyLive = button("Copy live prompt");
        copyLive.setAllCaps(false);
        copyLive.setOnClickListener(v -> {
            copyText("Glimmer live prompt", livePrompt());
            Toast.makeText(this, "Copied. Paste it into Claude (you can edit the mood).", Toast.LENGTH_LONG).show();
        });
        mcpRow2.addView(copyCmd, new LinearLayout.LayoutParams(0, -2, 1f));
        mcpRow2.addView(copyLive, new LinearLayout.LayoutParams(0, -2, 1f));
        mcpBox.addView(mcpRow2);
        Button mcpGuide = button("How to connect Claude");
        mcpGuide.setAllCaps(false);
        mcpGuide.setOnClickListener(v -> showMcpGuide());
        mcpBox.addView(mcpGuide);
        mcpBox.addView(text("To use it: start the filter, then tap \"Claude: off\" in the Glimmer notification to "
                + "turn the connection on. It is always off when the filter starts or stops. Claude only sees "
                + "your game picture when it asks for it.", 12, Theme.small, false));
        adv.addView(mcpBox);
        refreshMcp();

        adv.addView(text("AI look (needs your own API key)", 18, Theme.title, true));
        TextView aiNeed = text("You need your OWN key to use this. It does nothing without one. "
                + "Works with Gemini (Google), ChatGPT (OpenAI), Claude (Anthropic), or Ollama on your own "
                + "computer (no key, but you need its address). A ChatGPT or Claude chat subscription is not "
                + "an API key: get a key from the service's developer site.", 13, Theme.warn, true);
        adv.addView(aiNeed);
        adv.addView(text("Tap \"AI look\" in the Glimmer notification and the AI sees one picture of "
                + "your game and sets Glimmer's filter sliders to match a mood you choose (shiny ground, "
                + "darker horror, ...). Turn on \"AI live\" there and it keeps updating the look as the scene "
                + "changes. It only sets Glimmer's sliders. It never controls the game, and the "
                + "filter still can't add real reflections or shadows.", 12, Theme.small, false));
        aiStatus = text("", 13, Theme.body, false);
        adv.addView(aiStatus);
        LinearLayout aiRow = new LinearLayout(this);
        aiRow.setOrientation(LinearLayout.HORIZONTAL);
        Button aiSetup = button("Set up AI look");
        aiSetup.setAllCaps(false);
        aiSetup.setOnClickListener(v -> showAiSetup());
        Button aiTest = button("Test connection");
        aiTest.setAllCaps(false);
        aiTest.setOnClickListener(v -> testAi());
        aiRow.addView(aiSetup, new LinearLayout.LayoutParams(0, -2, 1f));
        aiRow.addView(aiTest, new LinearLayout.LayoutParams(0, -2, 1f));
        adv.addView(aiRow);
        refreshAi();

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

    // ---- Claude connection (MCP) ----

    /** IPv4 addresses of this phone on the local network, e.g. 192.168.1.23. */
    private static java.util.List<String> localAddresses() {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            for (java.net.NetworkInterface ni : java.util.Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (java.net.InetAddress a : java.util.Collections.list(ni.getInetAddresses())) {
                    if (a instanceof java.net.Inet4Address && a.isSiteLocalAddress()) out.add(a.getHostAddress());
                }
            }
        } catch (java.net.SocketException ignored) {
        }
        return out;
    }

    private String phoneAddress() {
        java.util.List<String> ips = localAddresses();
        return ips.isEmpty() ? "PHONE_IP" : ips.get(0);
    }

    private String claudeCodeCommand() {
        return "claude mcp add --transport http glimmer http://" + phoneAddress() + ":" + Prefs.mcpPort
                + "/mcp --header \"Authorization: Bearer " + Prefs.ensureMcpToken(this) + "\"";
    }

    private String livePrompt() {
        String mood = Prefs.aiStyle == AiLook.CUSTOM
                ? (Prefs.aiCustom.isEmpty() ? "[describe the mood you want]" : Prefs.aiCustom)
                : AiLook.STYLE_NAMES[Prefs.aiStyle].toLowerCase(java.util.Locale.US);
        return "Use the glimmer tools to make my Roblox game look like this: " + mood + ".\n"
                + "First call glimmer_controls and glimmer_get_frame. Then follow along live: call "
                + "glimmer_wait_for_change (timeout_seconds 20). Each time the scene changes, look at the new "
                + "picture and adjust with glimmer_set_look and glimmer_set_effects, only as much as the scene needs, "
                + "so the look stays steady. Every few updates, check your work with glimmer_get_frame (filtered=true). "
                + "Keep going until I say stop. Don't ask me to do anything in the game: Glimmer only changes the picture.";
    }

    private void refreshMcp() {
        if (mcpBox == null) return;
        mcpBox.setVisibility(Prefs.mcpAllowed ? View.VISIBLE : View.GONE);
        if (mcpAllow != null && mcpAllow.isChecked() != Prefs.mcpAllowed) mcpAllow.setChecked(Prefs.mcpAllowed);
        if (!Prefs.mcpAllowed) return;
        String token = Prefs.ensureMcpToken(this);
        java.util.List<String> ips = localAddresses();
        mcpInfo.setText("Phone address on this Wi-Fi: "
                + (ips.isEmpty() ? "not on Wi-Fi" : "http://" + ips.get(0) + ":" + Prefs.mcpPort + "/mcp")
                + "\nToken: " + token.substring(0, 4) + "\u2026" + token.substring(token.length() - 4)
                + "  (Copy token to see all of it)");
    }

    /** First time: say clearly what Claude gets to see and do. */
    private void mcpNotice(Runnable agreed, Runnable declined) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("Before you allow this")
                .setMessage("When the connection is on (you turn it on in the notification) and you chat with Claude, "
                        + "Claude can ask Glimmer for a picture of your Roblox game and change Glimmer's filter "
                        + "settings. The pictures go to Claude through your own Claude account.\n\n"
                        + "Claude cannot control the game, stop the filter, use your files or other apps. Only a "
                        + "program that has your secret token can connect, and anyone who gets the token while the "
                        + "connection is on could see your game and change the filter, so keep it private. On your Wi-Fi the "
                        + "token travels without encryption (plain HTTP), so only use this on a network you trust, "
                        + "like your home Wi-Fi, never public Wi-Fi. The connection turns itself off whenever the "
                        + "filter starts or stops.")
                .setPositiveButton("I understand", (d, w) -> agreed.run())
                .setNegativeButton("Cancel", (d, w) -> declined.run())
                .setOnCancelListener(d -> declined.run())
                .show();
    }

    private void askPort() {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(Prefs.mcpPort));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(in, new LinearLayout.LayoutParams(-1, -2));
        new android.app.AlertDialog.Builder(this)
                .setTitle("Port (1024-65535)")
                .setMessage("Only change this if another app uses it. Takes effect the next time you turn the connection on.")
                .setView(wrap)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        Prefs.setMcpPort(this, Integer.parseInt(in.getText().toString().trim()));
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "That isn't a number.", Toast.LENGTH_SHORT).show();
                    }
                    refreshMcp();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showMcpGuide() {
        String ip = phoneAddress();
        TextView t = new TextView(this);
        t.setText("First: start the filter, then tap \"Claude: off\" in the Glimmer notification (it becomes "
                + "\"Claude: on\"). Your phone and computer must be on the same Wi-Fi for the first way.\n\n"
                + "1) Claude Code on your computer (same Wi-Fi)\n"
                + "Tap \"Copy Claude Code command\", paste it in a terminal once, then ask Claude Code to use the "
                + "glimmer tools. Claude Code is a light program (the AI itself runs in the cloud).\n\n"
                + "2) Claude Desktop\n"
                + "Its remote connectors are reached from Anthropic's cloud, so use way 3, or a small bridge such as "
                + "\"npx mcp-remote http://" + ip + ":" + Prefs.mcpPort + "/mcp --header Authorization:Bearer\u00A0YOURTOKEN\" "
                + "in Claude Desktop's config. I haven't tested that.\n\n"
                + "3) Claude app or website (works from anywhere)\n"
                + "Anthropic's servers must reach your phone, so you need a public HTTPS address. Run a tunnel, for "
                + "example Cloudflare Tunnel, on any computer on your Wi-Fi (it uses very little CPU): "
                + "cloudflared tunnel --url http://" + ip + ":" + Prefs.mcpPort + "\n"
                + "Then in Claude: Settings > Connectors > Add custom connector, address = the https address + /mcp, "
                + "and add the header Authorization: Bearer YOURTOKEN. Needs a paid Claude plan. Make a New token "
                + "afterwards if you shared the address.\n\n"
                + "To follow the game live, tap \"Copy live prompt\" and paste it into Claude. Claude then keeps "
                + "calling the wait tool and adjusting the look as you play.\n\n"
                + "Limits: Claude only acts while a chat is working, long chats can fill up, and I couldn't test "
                + "this on a real phone. See CLAUDE-CONNECTION.md in the repository for more.");
        t.setTextColor(Theme.body);
        t.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        new android.app.AlertDialog.Builder(this)
                .setTitle("How to connect Claude")
                .setView(sv)
                .setPositiveButton("Close", null)
                .show();
    }

    // ---- AI look ----

    private void refreshAi() {
        if (aiStatus == null) return;
        int p = Prefs.aiProvider;
        boolean hasSetup = AiApi.needsKey(p) ? !Prefs.aiKey().isEmpty() : !Prefs.aiUrl.isEmpty();
        if (!hasSetup) {
            aiStatus.setText("Not set up yet. Service: " + AiApi.NAMES[p] + ". "
                    + (AiApi.needsKey(p) ? "No key saved." : "No address saved."));
        } else {
            String style = Prefs.aiStyle == AiLook.CUSTOM
                    ? "custom: " + (Prefs.aiCustom.isEmpty() ? "(empty)" : Prefs.aiCustom)
                    : AiLook.STYLE_NAMES[Prefs.aiStyle];
            aiStatus.setText("Service: " + AiApi.NAMES[p] + (AiApi.needsKey(p) ? ", key saved" : "")
                    + ". Model: " + Prefs.aiModel() + ". Style: " + style + ". Live updates: "
                    + AiLook.LIVE_NAMES[Prefs.aiLiveIdx] + "."
                    + (Prefs.aiConsent ? "" : " (Not turned on yet: open Set up and tap Save.)"));
        }
    }

    private void showAiSetup() {
        final int n = AiApi.NAMES.length;
        // Local copies so switching service in the dialog doesn't lose what you typed for another one.
        final String[] newKeys = new String[n];
        final String[] models = Prefs.aiModels.clone();
        final int[] current = {Prefs.aiProvider};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);

        TextView need = text("You need your own API key for this. It does nothing without one.", 13, Theme.warn, true);
        box.addView(need);

        box.addView(text("Service", 13, Theme.body, true));
        final android.widget.Spinner service = new android.widget.Spinner(this);
        service.setAdapter(new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, AiApi.NAMES));
        service.setSelection(current[0]);
        box.addView(service);
        final TextView where = text("", 12, Theme.small, false);
        box.addView(where);

        final TextView keyLabel = text("API key", 13, Theme.body, true);
        box.addView(keyLabel);
        final android.widget.EditText key = new android.widget.EditText(this);
        key.setSingleLine(true);
        key.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(key);

        final TextView urlLabel = text("Address of your computer running Ollama", 13, Theme.body, true);
        box.addView(urlLabel);
        final android.widget.EditText url = new android.widget.EditText(this);
        url.setSingleLine(true);
        url.setHint("e.g. 192.168.1.5:11434");
        url.setText(Prefs.aiUrl);
        box.addView(url);
        final TextView urlHelp = text("Not \"localhost\": on a phone that means the phone itself. Use your "
                + "computer's address on the same Wi-Fi, and start Ollama so it accepts other devices "
                + "(set OLLAMA_HOST=0.0.0.0). Pick a model that can see pictures, like llava. The picture "
                + "goes to that computer over plain HTTP, so only use your own network.", 11, Theme.small, false);
        box.addView(urlHelp);

        box.addView(text("Model", 13, Theme.body, true));
        final android.widget.EditText model = new android.widget.EditText(this);
        model.setSingleLine(true);
        box.addView(model);
        box.addView(text("It must be a model that can look at pictures. Change it if the test says the name is unknown.",
                11, Theme.small, false));

        box.addView(text("Style", 13, Theme.body, true));
        final android.widget.Spinner style = new android.widget.Spinner(this);
        style.setAdapter(new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, AiLook.STYLE_NAMES));
        style.setSelection(Prefs.aiStyle);
        box.addView(style);

        box.addView(text("Your own style (used when Style is Custom)", 13, Theme.body, true));
        final android.widget.EditText custom = new android.widget.EditText(this);
        custom.setHint("e.g. spooky swamp at night, wet and glossy");
        custom.setText(Prefs.aiCustom);
        custom.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(300)});
        box.addView(custom);

        box.addView(text("Live mode: send a new picture", 13, Theme.body, true));
        final android.widget.Spinner live = new android.widget.Spinner(this);
        live.setAdapter(new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, AiLook.LIVE_NAMES));
        live.setSelection(Prefs.aiLiveIdx);
        box.addView(live);
        box.addView(text("Turn live mode on with the \"AI live\" button in the Glimmer notification. The AI "
                + "then keeps watching and adjusts the look as the scene changes. Every update is one request, "
                + "so this can use up your quota or cost money. It stops itself after 3 errors in a row, and "
                + "it is always off when the filter starts.", 11, Theme.small, false));

        // Shows the right fields for the chosen service.
        final Runnable showFor = () -> {
            int p = current[0];
            boolean ollama = !AiApi.needsKey(p);
            keyLabel.setVisibility(ollama ? View.GONE : View.VISIBLE);
            key.setVisibility(ollama ? View.GONE : View.VISIBLE);
            urlLabel.setVisibility(ollama ? View.VISIBLE : View.GONE);
            url.setVisibility(ollama ? View.VISIBLE : View.GONE);
            urlHelp.setVisibility(ollama ? View.VISIBLE : View.GONE);
            where.setText(ollama ? "Ollama runs on your own computer: free, no key. Get it at ollama.com."
                    : "Get a key at " + AiApi.KEY_WHERE[p] + ".");
            key.setText("");
            key.setHint(!Prefs.aiKeys[p].isEmpty() && newKeys[p] == null
                    ? "Saved. Leave empty to keep it" : "Paste your " + AiApi.NAMES[p] + " key");
            if (newKeys[p] != null) key.setText(newKeys[p]);
            model.setText(models[p]);
        };
        showFor.run();
        service.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (pos == current[0]) return;
                // remember what was typed for the service we're leaving
                String k = key.getText().toString().trim();
                if (!k.isEmpty()) newKeys[current[0]] = k;
                models[current[0]] = model.getText().toString();
                current[0] = pos;
                showFor.run();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new android.app.AlertDialog.Builder(this)
                .setTitle("AI look setup")
                .setView(sv)
                .setPositiveButton("Save", (d, w) -> {
                    final int p = current[0];
                    String k = key.getText().toString().trim();
                    if (!k.isEmpty()) newKeys[p] = k;
                    models[p] = model.getText().toString();
                    final String u = url.getText().toString();
                    final int st = style.getSelectedItemPosition();
                    final String cu = custom.getText().toString();
                    final int lv = live.getSelectedItemPosition();
                    boolean ok = AiApi.needsKey(p)
                            ? (newKeys[p] != null || !Prefs.aiKeys[p].isEmpty())
                            : AiApi.ollamaBase(u) != null;
                    if (!ok) {
                        Toast.makeText(this, AiApi.needsKey(p)
                                ? "You need a key for " + AiApi.NAMES[p] + " first."
                                : "Enter the address of your Ollama computer first.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Runnable save = () -> {
                        Prefs.setAi(this, p, newKeys, models, u, st, cu, lv);
                        refreshAi();
                    };
                    if (!Prefs.aiConsent || p != Prefs.aiProvider) {
                        aiNotice(p, () -> { Prefs.setAiConsent(this, true); save.run(); });
                    } else {
                        save.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Remove keys", (d, w) -> {
                    Prefs.removeAiKeys(this);
                    refreshAi();
                    Toast.makeText(this, "All keys removed from this phone.", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    /** Before first use (and when switching service): say clearly where the picture goes. */
    private void aiNotice(int provider, Runnable agreed) {
        String where = AiApi.needsKey(provider)
                ? "to " + AiApi.NAMES[provider] + ", using your key"
                : "to the computer you entered, over your own network";
        new android.app.AlertDialog.Builder(this)
                .setTitle("Before you turn this on")
                .setMessage("When you tap \"AI look\" in the Glimmer notification, Glimmer sends ONE picture "
                        + "of your Roblox game (without the filter, never your other apps or the notification "
                        + "bar) and a short instruction " + where + ".\n\n"
                        + "Nothing is sent until you tap."
                        + (AiApi.needsKey(provider)
                                ? " The service's own terms apply, and your key may be billed. "
                                : " ")
                        + "Keys are kept only on this phone and are never put in the debug log or bug reports.")
                .setPositiveButton("I understand", (d, w) -> agreed.run())
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Sends a tiny text-only message (no picture) to check the key, address and model name work. */
    private void testAi() {
        if (!Prefs.aiReady()) {
            Toast.makeText(this, "Set up AI look and tap Save first. You need your own key.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, "Testing the connection...", Toast.LENGTH_SHORT).show();
        final int provider = Prefs.aiProvider;
        final String key = Prefs.aiKey(), model = Prefs.aiModel(), url = Prefs.aiUrl;
        new Thread(() -> {
            String msg;
            try {
                AiApi.Reply r = AiApi.call(provider, AiApi.build(provider, model, key, url,
                        "Reply with the single word OK.", null));
                msg = r.code == 200 ? "Works: " + AiApi.NAMES[provider] + " answered." : AiApi.explainFailure(provider, r);
            } catch (Exception e) {
                msg = "Something went wrong with the test.";
            }
            final String shown = msg;
            runOnUiThread(() -> {
                if (!isDestroyed()) Toast.makeText(this, shown, Toast.LENGTH_LONG).show();
            });
        }, "glimmer-ai-test").start();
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
        refreshMcp();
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
