# Glimmer release notes (all versions)

Glimmer is a picture filter for Roblox on Android 14+. It only changes the picture on your screen, never the game. **It has not been tested on a real phone yet**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

**Latest version: v1.0.0.** Every version installs over the one before it (same signing key), so your settings and presets stay. The one exception: if you still have a build from before v0.1.0, uninstall it first. The `PHONE-TEST-CHECKLIST.md` file in the repo lists what to try on a phone.

| Version | In one line |
|---|---|
| **1.0.0** | Ten optional picture and measuring helpers, all off by default |
| 0.5.0 | Fix for the filter flashing off on Motorola phones |
| 0.4.0 | Extra effects (ground gloss, tints, gamma, glow size, haze, grain, color fringe) |
| 0.3.2 | Notification buttons readable on any background |
| 0.3.0 | Simpler first screen, game profiles, more notification buttons, update check |
| 0.2.0 | Light/dark theme, notification buttons, bug report |
| 0.1.0 | First test version |

---

## v1.0.0 (latest): ten new helpers for the picture and for measuring how your game runs

Download `Glimmer-v1.0.0.apk` and open it. It installs over older versions, so your settings, presets and past sessions stay. After installing, restart the filter.

**Every new feature is its own switch and is OFF by default.** With them all off, Glimmer behaves like v0.5.0. They are in Advanced settings under "Smart picture" and "Performance and network". Glimmer only changes or measures what is on your screen; it never touches Roblox.

Smart picture
- **Auto brightness:** eases brightness up in dark scenes and down in very bright ones, with no flicker.
- **Lift dark areas (heavy):** brightens dark patches without washing out the bright parts.
- **Auto look:** blends your presets automatically from how dark, colorful and flat the scene is (simple rules).
- **Smooth jagged edges (heavy):** an FXAA-style edge filter.
- **Color look:** four built-in film-style looks (Teal and orange, Faded film, Warm vintage, Cool night). No file import.
- **Color-blind help:** protanopia, deuteranopia and tritanopia modes, plus a **Visibility boost (heavy)** outline.
- When FPS stays low or the phone heats up, Glimmer can switch the heavy effects off for you and says why on the "Saver:" line ("heavy effects off (low FPS)", "(phone hot)", "(heat rising)"). It needs "Auto battery/heat saver" on.

Performance and network
- **Record stutter details:** Sessions show 1% low FPS, hitches (frames over 50 ms), a pacing grade and a frame-time graph. The stats overlay gets an optional "1% low FPS" item.
- **Lag check:** tap "Run lag check" for a 15-second test that says whether lag comes from your Wi-Fi, router, internet or Roblox, in plain words, with something to try. It runs only when you tap it.
- **Heat prediction:** uses Android's thermal forecast to turn heavy effects off a little before the phone slows itself down. Not every phone supports it; if yours doesn't, the switch is greyed out.
- **Battery time left:** a "Battery left" item on the stats overlay, and Sessions of 5 minutes or more show your drain per hour and how long a full charge would last.

Permissions
- Glimmer now also declares **ACCESS_NETWORK_STATE** and **ACCESS_WIFI_STATE**. They are normal permissions: Android shows no prompt. They are only used by the lag check to read your Wi-Fi signal and find your router. No location permission is needed. The lag check makes brief connections to 1.1.1.1, 8.8.8.8, your router and www.roblox.com, only when you tap it. Your Wi-Fi name and addresses are not saved, logged or added to bug reports.

Honest notes
- None of this has been run on a real phone. It builds, the unit tests and the shader check pass, but real Wi-Fi readings, the heat forecast and frame timing on a phone's GPU are untested.
- The lag check is a simple test (TCP connection times), not a perfect one. Some routers don't answer it; Glimmer says so instead of blaming the router.
- The heavy effects cost GPU time. If your FPS drops, turn off the ones marked "heavy" first.

---

## v0.5.0: Motorola fix

- **Fixed:** on Motorola phones, Game Mode's panel no longer makes the filter flash off every few seconds.
- Glimmer only uses secure (HTTPS) network connections.

## v0.4.0: extra effects

- **Extra effects** (Advanced settings): ground gloss (a fake mirrored reflection below a horizon line you can set), shadow and highlight tints, gamma, glow size, haze, film grain and a color fringe. They only change the picture on your screen. Glimmer never modifies, hooks or injects into Roblox.
- The shader check and the tests were extended to cover the extra effects.

## v0.3.2: readable notification buttons

- **Notification buttons readable on any background:** they have their own dark background with white text, so they no longer disappear on a grey notification.

## v0.3.0: simpler first screen, profiles, update check

- **Simpler first screen:** Start/Stop, game profile, presets and the preview. Everything else is under **Advanced settings**.
- **Game profiles:** a profile remembers the filter look and the stats overlay switch for one game. Pick one and your changes are saved to it.
- **More in the notification:** contrast and warmth +/-, saver on/off, stats on/off, and next profile, next to the existing preset and brightness buttons.
- **Stats overlay:** new "battery drain per hour" item and a minimal FPS-only mode.
- **Temperature graph** in your past sessions.
- **Update check:** a button in Help, plus a quiet once-a-day check when you open Glimmer (can be turned off).
- For developers: a shader check that runs on a computer (`tools/shader-check`) and more unit tests.

## v0.2.0: theme, notification buttons, bug report

- **Theme:** Auto, Light or Dark (Appearance section).
- **Notification buttons:** expand the Glimmer notification to go to the previous/next preset or change brightness without leaving the game.
- **Smarter smart saver:** it lowers effects only when FPS is low *and* the phone is warm.
- **Send bug report:** one tap in Help shares your log and settings. After a crash, Glimmer offers to send a report the next time you open it.
- Unit tests for preset codes, preset cycling and the smart saver.

## v0.1.0: first test version

If an older Glimmer is installed, uninstall it first (older builds used a different signing key). Future versions install over this one.

- Filters: sharpen, contrast, saturation, warmth, glow, vignette, brightness, shadows, highlights
- Presets (Off, Vivid, Crisp, Cinematic, Warm), your own presets, and shareable preset codes
- Quality setting for less lag and heat
- In-game stats overlay (ping, FPS, battery, temperature, time played), with options for what shows, position, size and background
- Battery/heat saver and an experimental smart saver
- Filtered screenshots (optionally also the original) in Pictures/Glimmer
- Clips of the last 10–120 seconds with Roblox's sound only (never the mic), 720p/1080p, 30/60 FPS, in Movies/Glimmer
- A My clips screen to watch, share and delete clips
- FPS and ping graphs for your last 10 sessions
- Debug log and setup guide
- Known unknowns: whether Roblox allows its sound to be recorded (if clips say "(sound was silent)", it probably doesn't), and how notification-bar detection behaves on different phones.
