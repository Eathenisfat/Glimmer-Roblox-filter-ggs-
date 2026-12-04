# Glimmer

A picture filter for Roblox on Android made by claude. Glimmer makes the game look sharper, more colorful or warmer, a bit like shaders, and can save clips and screenshots.

It only changes what you see on your screen. It never touches the game itself, so it is **not a mod or an exploit** and doesn't fake your device type. Because it works on the finished picture, it can't add real shadows or reflections.

> **Status: test version (v0.2.0).** It hasn't been tested on a phone yet, so expect bugs.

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

**In game**
- Stats overlay: ping, FPS, battery, temperature, time played. You choose what shows, which corner, the size and the background.
- Battery/heat saver, plus an experimental smart saver that lowers effects when FPS drops and the phone is warm

**Screenshots and clips**
- Filtered screenshots in Pictures/Glimmer, optionally with the original too
- Clips of the last 10–120 seconds in Movies/Glimmer: 720p or 1080p, 30 or 60 FPS
- Clips record **Roblox's sound only, never your microphone**
- Change preset (previous/next) and brightness from the expanded Glimmer notification without leaving the game
- Use them from the Glimmer notification or the "Glimmer clip" and "Glimmer screenshot" Quick Settings tiles. Floating buttons are optional.
- My clips screen: watch, share or delete clips
- Optional vibration or sound when something saves

**After you play**
- FPS and ping graphs for your last 10 sessions

## Privacy

- Glimmer only captures the Roblox window, never other apps or your notifications.
- Clips, screenshots, sessions and the debug log stay on your phone.
- The only network use is the ping check, which times a connection to roblox.com.

## Problems?

Open Glimmer, scroll to **Help**, tap **Send bug report** (or **Copy log**) and send it to the developer. If Glimmer crashes it offers to send one the next time you open it. The log shows what Glimmer did (filter on/off, which app was in front, errors) and nothing else.

**Known unknowns**
- Roblox might block recording its sound. If a clip says "(sound was silent)", it probably does.
- How the notification bar is detected may differ between phones.
- FPS in Glimmer counts frames that change on screen, so it drops on still screens even when the game isn't lagging.

## Building it yourself

It's a Java Android project with no extra libraries. You need JDK 17, Gradle, and the Android SDK (platform 34, build-tools 34.0.0).

```
ANDROID_HOME=/path/to/android-sdk gradle --no-daemon assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. The source is in `app/src/main/java/com/glimmer/filter/`.

The repo includes a debug signing key (`app/glimmer-debug.keystore`, the standard `android` password) so every build installs over the last one. It's only for test builds, not for a store release.
