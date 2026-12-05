# Glimmer release notes (all versions)

Glimmer is a picture filter for Roblox on Android 14+. It only changes the picture on your screen, never the game. **It has not been tested on a real phone yet**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

**Latest version: v1.0.0.** Every version installs over the one before it (same signing key), so your settings and presets stay. The one exception: if you still have a build from before v0.1.0, uninstall it first. The `PHONE-TEST-CHECKLIST.md` file in the repo lists what to try on a phone.

| Version | In one line |
|---|---|
| **1.0.0** | Seven features that learn from how you play, help you find your look, and keep Glimmer safe after a crash |
| 0.6.0 | Ten optional picture and measuring helpers, all off by default |
| 0.5.0 | Fix for the filter flashing off on Motorola phones |
| 0.4.0 | Extra effects (ground gloss, tints, gamma, glow size, haze, grain, color fringe) |
| 0.3.2 | Notification buttons readable on any background |
| 0.3.0 | Simpler first screen, game profiles, more notification buttons, update check |
| 0.2.0 | Light/dark theme, notification buttons, bug report |
| 0.1.0 | First test version |

---

## v1.0.0 (latest): features that learn from how you play, find your look, and keep Glimmer safe after a crash

Download `Glimmer-v1.0.0.apk` and open it. It installs over older versions, so your settings, presets, profiles and past sessions stay. After installing, restart the filter.

**Every new feature is its own switch and is OFF by default**, except Crash-safe mode, which is ON (it only does something after a crash, and only after asking). The Blind test is a button: nothing runs until you tap it. With every new switch off, Glimmer behaves like v0.6.0. Glimmer still only filters the picture on your screen and reads which app is in front; it never reads Roblox's memory, game data, on-screen text or network traffic.

Look
- **Blind test: find my look** (Advanced settings > Fine tune): 6 rounds of "which looks better?" on the Preview between two unnamed looks. Each round varies two of brightness, contrast, warmth, color and sharpness, and which side is which is shuffled. Pick Left, Right or "Can't tell"; each answer narrows the values down. At the end the Preview shows no filter next to your new look, and you can **Save and use** it, just **Save** it as a preset (you name it), or **Discard** it. Your look doesn't change during the test, and Cancel stops it any time without saving.
- **Sharpen less while moving** (Smart picture): full sharpening when the picture is still, softer while you turn or run, so moving edges don't shimmer. It compares a tiny 32 x 18 copy of the screen a few times a second (a whole-screen flash or fade doesn't count), drops quickly and comes back slowly, so it doesn't flicker. It only scales the existing Sharpen value (no extra GPU work in the filter) and does nothing while Sharpen is 0. Not shown in the Preview.

Performance and network
- **Guess stutter causes:** at each hitch it notes whether the phone was hot, Android's battery saver was on, the phone was charging, the Wi-Fi signal was weak, or Glimmer was holding back effects. A past session then shows a line like "8 of 10 hitches happened when the phone was hot" with a tip. It only says so with 5 or more hitches, at least 60% of them under one condition, and when that is clearly more than how often the condition was true anyway (so charging all game isn't blamed). Otherwise: "No clear pattern." Turning it on also turns on "Record stutter details".
- **Heat fingerprint:** learns how fast your phone heats up with each look (your preset plus any heavy effects) and shows "about N min before it gets hot and slows down". It needs 10 minutes of off-the-charger play per look first ("Learning..."). "Heat by look" lists what it learned; "Forget heat data" clears it.
- **Battery cost per effect:** compares battery drain in sessions with each effect on and off and shows a rough "+N% battery per hour" for each. It needs about 3 hours of off-the-charger play first (sessions of 5 minutes or more) and says how far along you are. It's a rough guess: the game, screen brightness and signal change drain too.
- **Remember Wi-Fi networks:** keeps lag check results for each Wi-Fi network, so the result can say "This network: laggy in 3 of 5 checks". When you turn it on you choose: **A) Use Location permission** (knows the exact network) or **B) No new permission** (uses the router address; networks with the same router address may be mixed up). "Clear Wi-Fi history" forgets everything.

Safety
- **Crash-safe mode** (Help, ON by default): if Glimmer crashed last time (a Java crash, or a native crash such as a graphics driver crash that Android recorded), the next time you open it asks: "Glimmer stopped unexpectedly last time. Turn off the smart features and v1.0 features to be safe?" [Turn off] [Keep my settings]. It never changes anything without asking. Color-blind help and Visibility boost are left as they are. Swiping Glimmer away, force-stopping it or Android closing it for memory doesn't count as a crash.

Permissions
- Glimmer now also declares **ACCESS_FINE_LOCATION** and **ACCESS_COARSE_LOCATION**. They are used only by "Remember Wi-Fi networks" option A, because Android shares the Wi-Fi name only with apps that have Location permission. Android asks only when you pick option A, never at install or launch. Glimmer never reads where you are. If you say no, allow only "Approximate", or turn Location off, it uses the router address instead and doesn't ask again by itself. To remove it later: Settings > Apps > Glimmer > Permissions. No other new permissions.

Privacy
- Remember Wi-Fi networks stores only a salted hash (a scrambled code) of the network name or router address. The random salt is made on your phone and replaced when you tap "Clear Wi-Fi history". Network names, router addresses and IP addresses are never saved, logged or put in bug reports. Nothing is read or stored while the switch is off.
- Heat fingerprint, stutter causes and battery cost keep their numbers in small files on your phone only. The bug report shows only which of the new switches are on.

Honest notes
- None of this has been run on a real phone. It builds, all unit tests pass, and the shader check passes. Real heat readings, crash detection, the Wi-Fi name callback and how motion feels in a game are untested.
- Crash-safe mode couldn't be tested by crashing on purpose: the app has no debug crash trigger.
- Rotating the phone during the Blind test drops the test (nothing is saved).
- Heat fingerprint, stutter causes and battery cost are estimates that get better with more play. Battery cost in particular is rough.
- Sharpen less while moving uses the same small screen check as Auto brightness, so with it on that check runs a few times a second while you play.

---

## v0.6.0: ten new helpers for the picture and for measuring how your game runs

**Every new feature is its own switch and is OFF by default** (the lag check is a button: it only runs when you tap it). With them all off, Glimmer behaves like v0.5.0. They are in Advanced settings under "Smart picture" and "Performance and network".

Smart picture
- **Auto brightness:** eases brightness up in dark scenes and down in very bright ones, with no flicker.
- **Lift dark areas (heavy):** brightens dark patches without washing out the bright parts.
- **Auto look:** blends your presets automatically from how dark, colorful and flat the scene is (simple rules).
- **Smooth jagged edges (heavy):** an FXAA-style edge filter.
- **Color look:** four built-in film-style looks (Teal and orange, Faded film, Warm vintage, Cool night). No file import.
- **Color-blind help:** protanopia, deuteranopia and tritanopia modes, plus a **Visibility boost (heavy)** outline.
- When FPS stays low or the phone heats up, Glimmer can switch the heavy effects off for you and says why on the "Saver:" line ("heavy effects off (low FPS)", "(phone hot)", "(heat rising)"). It needs "Auto battery/heat saver" on.

Performance and network
- **Record stutter details:** Sessions show 1% low FPS, hitches (frames over 50 ms; freezes up to 1 second while playing count as hitches; longer pauses and still screens are skipped), a pacing grade and a frame-time graph. The stats overlay gets an optional "1% low FPS" item.
- **Lag check:** tap "Run lag check" for a 15-second test that says whether lag comes from your Wi-Fi, router, internet or Roblox's website (not the game servers), in plain words, with something to try. It runs only when you tap it.
- **Heat prediction:** uses Android's thermal forecast to turn heavy effects off a little before the phone slows itself down. Not every phone supports it; if yours doesn't, the switch is greyed out.
- **Battery time left:** a "Battery left" item on the stats overlay, and Sessions of 5 minutes or more show your drain per hour and how long a full charge would last.

Permissions
- Glimmer now also declares **ACCESS_NETWORK_STATE** and **ACCESS_WIFI_STATE**. They are normal permissions: Android shows no prompt. They are only used by the lag check to read your Wi-Fi signal and find your router. The lag check makes brief connections to 1.1.1.1, 8.8.8.8, your router and www.roblox.com, only when you tap it. Your Wi-Fi name and addresses are not saved, logged or added to bug reports.

Honest notes
- The lag check is a simple test (TCP connection times), not a perfect one. Some routers don't answer it; Glimmer then shows "Router: didn't answer test (normal for many routers)" instead of blaming the router, and leaves those tries out of "Lost tries".
- Stutter stats: a freeze over 0.25 s only counts as a hitch while the game was drawing at about 30 FPS or better; a slower game's long freezes are skipped. Games under about 4 FPS show no stutter stats.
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
