Glimmer v1.0.0: seven new features that learn from how you play, help you find your look, and keep Glimmer safe after a crash. **Not tested on a real phone**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

### Install
Download `Glimmer-v1.0.0.apk` below and open it. It installs over older versions (same signing key), so your settings, presets, profiles and past sessions stay. After installing, restart the filter.

### What's new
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

### Permissions
Glimmer now also declares **ACCESS_FINE_LOCATION** and **ACCESS_COARSE_LOCATION**. They are used only by "Remember Wi-Fi networks" option A, because Android shares the Wi-Fi name only with apps that have Location permission. Android asks only when you pick option A, never at install or launch. Glimmer never reads where you are. If you say no, allow only "Approximate", or turn Location off, it uses the router address instead and doesn't ask again by itself. To remove it later: Settings > Apps > Glimmer > Permissions. No other new permissions.

### Privacy
- Remember Wi-Fi networks stores only a salted hash (a scrambled code) of the network name or router address. The random salt is made on your phone and replaced when you tap "Clear Wi-Fi history". Network names, router addresses and IP addresses are never saved, logged or put in bug reports. Nothing is read or stored while the switch is off.
- Heat fingerprint, stutter causes and battery cost keep their numbers in small files on your phone only. The bug report shows only which of the new switches are on.

### Honest notes
- None of this has been run on a real phone. It builds, all unit tests pass (including new tests for the crash check, heat fingerprint, stutter causes, battery cost, blind test, sharpen-while-moving and Wi-Fi memory), and the shader check passes (including "sharpen scaled to 35% for motion"). Real heat readings, crash detection, the Wi-Fi name callback and how motion feels in a game are untested. See `PHONE-TEST-CHECKLIST.md`.
- Crash-safe mode couldn't be tested by crashing on purpose: the app has no debug crash trigger.
- Rotating the phone during the Blind test drops the test (nothing is saved).
- Heat fingerprint, stutter causes and battery cost are estimates that get better with more play. Battery cost in particular is rough.
- Sharpen less while moving uses the same small screen check as Auto brightness, so with it on that check runs a few times a second while you play.
