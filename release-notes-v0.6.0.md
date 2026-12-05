Glimmer v0.6.0: ten new helpers for the picture and for measuring how your game runs. **Still not tested on a phone**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

### Install
Download `Glimmer-v0.6.0.apk` below and open it. It installs over older versions (same signing key), so your settings, presets and past sessions stay. After installing, restart the filter.

### What's new
**Every new feature is its own switch and is OFF by default** (the lag check is a button: it only runs when you tap it). With them all off, Glimmer behaves like v0.5.0. They are in Advanced settings under "Smart picture" and "Performance and network". Glimmer only changes the picture on your screen or measures your phone and network; it never reads or touches Roblox's game.

Smart picture
- **Auto brightness:** eases brightness up in dark scenes and down in very bright ones, with no flicker.
- **Lift dark areas (heavy):** brightens dark patches without washing out the bright parts.
- **Auto look:** blends your presets automatically from how dark, colorful and flat the scene is (simple rules, no AI).
- **Smooth jagged edges (heavy):** an FXAA-style edge filter.
- **Color look:** four built-in film-style looks (Teal and orange, Faded film, Warm vintage, Cool night). No file import.
- **Color-blind help:** protanopia, deuteranopia and tritanopia modes, plus a **Visibility boost (heavy)** outline.
- When FPS stays low or the phone heats up, Glimmer can switch the heavy effects off for you and says why on the "Saver:" line ("heavy effects off (low FPS)", "(phone hot)", "(heat rising)"). It needs "Auto battery/heat saver" on.

Performance and network
- **Record stutter details:** Sessions show 1% low FPS, hitches (frames over 50 ms; freezes up to 1 second while playing count as hitches; longer pauses and still screens are skipped), a pacing grade and a frame-time graph. The stats overlay gets an optional "1% low FPS" item.
- **Lag check:** tap "Run lag check" for a 15-second test that says whether lag comes from your Wi-Fi, router, internet or Roblox's website (not the game servers), in plain words, with something to try. It runs only when you tap it.
- **Heat prediction:** uses Android's thermal forecast to turn heavy effects off a little before the phone slows itself down. Not every phone supports it; if yours doesn't, the switch is greyed out.
- **Battery time left:** a "Battery left" item on the stats overlay, and Sessions of 5 minutes or more show your drain per hour and how long a full charge would last.

### Permissions
Glimmer now also declares **ACCESS_NETWORK_STATE** and **ACCESS_WIFI_STATE**. They are normal permissions: Android shows no prompt. They are only used by the lag check to read your Wi-Fi signal and find your router. No location permission is needed. The lag check makes brief connections to 1.1.1.1, 8.8.8.8, your router and www.roblox.com, only when you tap it. Your Wi-Fi name and addresses are not saved, logged or added to bug reports.

### Honest notes
- None of this has been run on a real phone. It builds, the unit tests and the shader check pass, but real Wi-Fi readings, the heat forecast and frame timing on a phone's GPU are untested. See `PHONE-TEST-CHECKLIST.md`.
- The lag check is a simple test (TCP connection times), not a perfect one. Some routers don't answer it; Glimmer then shows "Router: didn't answer test (normal for many routers)" instead of blaming the router, and leaves those tries out of "Lost tries".
- Stutter stats: a freeze over 0.25 s only counts as a hitch while the game was drawing at about 30 FPS or better; a slower game's long freezes are skipped. Games under about 4 FPS show no stutter stats.
- The heavy effects cost GPU time. If your FPS drops, turn off the ones marked "heavy" first.
