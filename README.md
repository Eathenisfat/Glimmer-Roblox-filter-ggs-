# Glimmer

A picture filter for Roblox on Android made by claude. Glimmer makes the game look sharper, more colorful or warmer, a bit like shaders, and can save clips and screenshots.

It only changes what you see on your screen. It never touches the game itself, so it is **not a mod or an exploit** and doesn't fake your device type. Because it works on the finished picture, it can't add real shadows or reflections.

> **Status: test version (v0.4.0).** It hasn't been tested on a phone yet, so expect bugs.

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

**In game**
- Stats overlay: ping, FPS, battery, temperature, time played, battery drain per hour, or a minimal FPS-only mode. You choose what shows, which corner, the size and the background.
- Battery/heat saver, plus an experimental smart saver that lowers effects when FPS drops and the phone is warm

**Screenshots and clips**
- Filtered screenshots in Pictures/Glimmer, optionally with the original too
- Clips of the last 10–120 seconds in Movies/Glimmer: 720p or 1080p, 30 or 60 FPS
- Clips record **Roblox's sound only, never your microphone**
- From the expanded Glimmer notification, without leaving the game: previous/next preset, brightness, contrast and warmth, saver and stats on/off, and next profile
- Use them from the Glimmer notification or the "Glimmer clip" and "Glimmer screenshot" Quick Settings tiles. Floating buttons are optional.
- My clips screen: watch, share or delete clips
- Optional vibration or sound when something saves

**After you play**
- FPS, ping and temperature graphs for your last 10 sessions
- **AI look (optional, you need your own API key):** tap "AI look" in the notification and an AI looks at one picture of your game and sets Glimmer's sliders for a mood you chose (shiny ground, darker horror, ...). Works with **Gemini (Google), ChatGPT (OpenAI), Claude (Anthropic)** using your own key, or **Ollama** on your own computer (no key, but you give its address). Turn on **AI live** in the notification and it keeps updating the look as the scene changes (each update is one request, so it can cost money or use up a quota). It only sets Glimmer's sliders; it never controls the game. Nothing is sent until you tap, or until you turn live mode on. See the privacy notes below.
- **Extra effects:** ground gloss (a fake mirrored reflection below a horizon line), shadow and highlight tints, gamma, glow size, haze, film grain and a color fringe. They only change the picture on your screen; Glimmer never modifies, hooks or injects into Roblox.
- **Claude connection (optional, uses your Claude subscription, no API key):** let Claude look at your game and change the filter and extra effects through MCP, including a "live" loop that follows the scene. Off by default and always off when the filter starts. See [CLAUDE-CONNECTION.md](CLAUDE-CONNECTION.md).
- Update check: tells you when a newer Glimmer is on GitHub (about once a day, can be turned off)

## Privacy

- Glimmer only captures the Roblox window, never other apps or your notifications.
- Clips, screenshots, sessions and the debug log stay on your phone.
- **Claude connection** (only if you allow it and turn it on in the notification): Claude can ask for pictures of your Roblox game and change Glimmer's settings, through your own Claude account. It needs your secret token; keep it private.
- **AI look is the other exception:** when you tap it, one picture of Roblox (no filter, never your other apps or notifications) and a short instruction go to the service you picked (Gemini, ChatGPT or Claude, with your own key; or your own Ollama computer over plain HTTP on your network). Nothing is sent before you tap (or turn on AI live, which sends a picture every 10 to 60 seconds, your choice). Keys are stored only on your phone and never put in the debug log or bug reports. The service's own terms apply and your key may be billed. A ChatGPT or Claude *chat subscription* is not an API key; you need a key from the developer site (Gemini: aistudio.google.com/apikey, OpenAI: platform.openai.com/api-keys, Anthropic: console.anthropic.com).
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

### Tests

- Unit tests (presets, profiles, smart saver, update check, battery drain): `ANDROID_HOME=/path/to/android-sdk gradle --no-daemon testDebugUnitTest`
- Claude tunnel helper: `node tools/claude-tunnel/test/worker.test.mjs` and `bash tools/claude-tunnel/test/script.test.sh` (pretend Cloudflare, no account needed)
- Shader check, no phone needed: `node tools/shader-check/check.js`. It compiles the filter shader in a browser (WebGL) and draws every preset and the extra effects on a test picture, and checks that "everything off" changes nothing and that ground gloss only touches the ground (`tools/shader-check/out/presets.png`). Needs Node and Playwright with Chromium. It can't catch problems that only show on a phone's GPU.

The repo includes a debug signing key (`app/glimmer-debug.keystore`, the standard `android` password) so every build installs over the last one. It's only for test builds, not for a store release.
