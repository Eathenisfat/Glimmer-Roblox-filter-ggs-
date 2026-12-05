# Glimmer

A picture filter for Roblox on Android made by claude. Glimmer makes the game look sharper, more colorful or warmer, a bit like shaders, and can save clips and screenshots.

It only changes what you see on your screen. It never touches the game itself, so it is **not a mod or an exploit** and doesn't fake your device type. Because it works on the finished picture, it can't add real shadows or reflections.

> **Status: test version (v0.6.0).** It hasn't been tested on a phone yet, so expect bugs.

## What you need

- An Android phone with **Android 14 or newer**
- The Roblox app

## Install

1. Download the APK from [Releases](../../releases).
2. Open it and allow installing from this source if Android asks.
3. If you have an older Glimmer (from before v0.1.0), uninstall it first. Newer versions install over v0.1.0.

## Setup

A guide opens the first time you launch the app. In short:

1. **Turn on the accessibility service.** Tap "1. Enable accessibility service" and turn on "Glimmer filter overlay". This lets Glimmer draw over Roblox while your taps still reach the game. If it's greyed out: Settings > Apps > Glimmer > ⋮ menu > "Allow restricted settings".
2. **Start the filter.** Open Roblox once, come back, tap "2. Start filter", choose **"A single app"**, then pick **Roblox**. Don't pick "Entire screen". Android asks this every time.
3. **Play.** The filter turns on when Roblox is in front and hides when you leave or pull down the notification bar.

## Features

**Filter**
- Sliders: sharpen, contrast, saturation, warmth, glow, vignette, brightness, shadows, highlights
- Presets: Off, Vivid, Crisp, Cinematic, Warm
- Save your own presets, and share them as codes (`GLIMMER:Name:30,58,...`)
- Live before/after preview, with your own screenshot if you like
- Quality setting (Full, High, Medium, Low) for less lag and heat
- Light, dark or automatic app theme
- A simple first screen (Start, profile, presets, preview); everything else is under "Advanced settings"
- Game profiles: remember the look and stats overlay choice for each game
- **Extra effects:** ground gloss (a fake mirrored reflection below a horizon line), shadow and highlight tints, gamma, glow size, haze, film grain and a color fringe. They only change the picture on your screen; Glimmer never modifies, hooks or injects into Roblox.

**In game**
- Stats overlay: ping, FPS, battery, temperature, time played, battery drain per hour, 1% low FPS, battery time left, or a minimal FPS-only mode. You choose what shows, which corner, the size and the background.
- Battery/heat saver, plus an experimental smart saver that lowers effects when FPS drops and the phone is warm

**Screenshots and clips**
- Filtered screenshots in Pictures/Glimmer, optionally with the original too
- Clips of the last 10–120 seconds in Movies/Glimmer: 720p or 1080p, 30 or 60 FPS
- Clips record **Roblox's sound only, never your microphone**
- From the expanded Glimmer notification, without leaving the game: previous/next preset, brightness, contrast and warmth, saver and stats on/off, and next profile
- Use them from the Glimmer notification or the "Glimmer clip" and "Glimmer screenshot" Quick Settings tiles. Floating buttons are optional.
- My clips screen: watch, share or delete clips
- Optional vibration or sound when something saves

**Smart picture** (Advanced settings; every switch is its own and starts OFF; the ones marked heavy can lower FPS, and the saver can switch them off for you when FPS or heat gets bad)
- Auto brightness: Eases brightness up in dark scenes and down in very bright ones, smoothly with no flicker. Off by default.
- Lift dark areas (heavy): Brightens dark patches of the screen without washing out the bright parts. Off by default.
- Auto look: Blends your presets automatically from how dark, colorful and flat the scene is (simple rules, no AI). Off by default.
- Smooth jagged edges (heavy): Softens stair-step edges with an FXAA-style filter. Off by default.
- Color look: Four built-in film-style looks (Teal and orange, Faded film, Warm vintage, Cool night). Off by default.
- Color-blind help: Shifts colors for protanopia, deuteranopia or tritanopia, plus a visibility boost (heavy) that outlines objects. Off by default.

**Performance and network** (Advanced settings; off by default)
- Stutter details: Records frame times to show 1% low FPS, hitches (frames over 50 ms; freezes up to 1 second while playing count as hitches; longer pauses and still screens are skipped) and a pacing grade in Sessions, with a frame-time graph, and optionally "1% low FPS" on the stats overlay. Off by default.
- Lag check: A 15-second test that tells you if lag is from Wi-Fi, router, internet or Roblox's website (not the game servers). It's a button, not a switch: it only runs when you tap "Run lag check", and nothing runs in the background.
- Heat prediction: Turns heavy effects off a little early when the phone is heating fast (uses Android's thermal headroom forecast; needs the Auto battery/heat saver; not every phone supports it). Off by default.
- Battery time left: Estimates how long your battery will last from your drain rate, as "Battery left" on the stats overlay and as drain per hour and "a full charge lasts about X h" in Sessions. Off by default.

All of this only changes the picture on your screen or measures your phone and network; it never reads or touches Roblox's game. Untested on a real phone as of v0.6.0.

**After you play**
- FPS, ping and temperature graphs for your last 10 sessions (plus 1% low, hitches, pacing, a frame-time graph and battery drain if you turned on stutter details and played long enough)
- Update check: tells you when a newer Glimmer is on GitHub (about once a day, can be turned off)

## Privacy

- Glimmer only captures the Roblox window, never other apps or your notifications.
- Clips, screenshots, sessions and the debug log stay on your phone.
- The ping check times a connection to roblox.com while you play.
- The lag check makes a few brief TCP connections (no data is sent) to 1.1.1.1, 8.8.8.8, your router and www.roblox.com, only when you tap "Run lag check". Your Wi-Fi name, addresses and router address are never saved, logged or put in bug reports; only the headline of the last result goes in a bug report.
- Glimmer asks for two normal permissions that show no prompt, ACCESS_NETWORK_STATE and ACCESS_WIFI_STATE, to read your Wi-Fi signal and find your router for the lag check. It does not use your location.

## Problems?

Open Glimmer, scroll to **Help**, tap **Send bug report** (or **Copy log**) and send it to the developer. If Glimmer crashes it offers to send one the next time you open it. The log shows what Glimmer did (filter on/off, which app was in front, errors) and nothing else.

**Known unknowns**
- Roblox might block recording its sound. If a clip says "(sound was silent)", it probably does.
- How the notification bar is detected may differ between phones.
- FPS in Glimmer counts frames that change on screen, so it drops on still screens even when the game isn't lagging.
- Hitches and 1% low: while the game is drawing at about 30 FPS or better, a freeze of up to 1 second counts as a hitch. Longer pauses, and slow frames (over 0.25 s) on still screens or in slow games, are skipped. The first slow frame when a game switches to a still menu may count as one hitch.
- Games running under about 4 FPS show no stutter stats (every frame is too slow to tell apart from a still screen).

## Building it yourself

It's a Java Android project with no extra libraries. You need JDK 17, Gradle, and the Android SDK (platform 34, build-tools 34.0.0).

```
ANDROID_HOME=/path/to/android-sdk gradle --no-daemon assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. The source is in `app/src/main/java/com/glimmer/filter/`.

### Tests

- Unit tests (presets, profiles, smart saver, update check, battery drain, the Smart picture helpers, the heavy-effects guard, frame statistics / stutter, lag-check verdicts, heat forecast, battery estimate): `ANDROID_HOME=/path/to/android-sdk gradle --no-daemon testDebugUnitTest`
- Shader check, no phone needed: `node tools/shader-check/check.js`. It compiles the filter shader in a browser (WebGL) and draws every preset and the extra effects on a test picture, and checks that "everything off" changes nothing and that ground gloss only touches the ground (`tools/shader-check/out/presets.png`). Needs Node and Playwright with Chromium. It can't catch problems that only show on a phone's GPU.

The repo includes a debug signing key (`app/glimmer-debug.keystore`, the standard `android` password) so every build installs over the last one. It's only for test builds, not for a store release.
