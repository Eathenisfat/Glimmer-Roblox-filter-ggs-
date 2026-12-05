# Phone test checklist

Run this on a real Android 14+ phone with Roblox installed. Tick each line, and note what you saw when it fails.
After a failure: Help > **Send bug report**.

## Setup
- [ ] App opens. The setup guide appears the first time.
- [ ] Accessibility service turns on (use "Allow restricted settings" if greyed out).
- [ ] "2. Start filter" > "A single app" > Roblox: the notification "Glimmer is running" appears.
- [ ] Choosing "Entire screen" is refused with a clear message.

## Filter
- [ ] Switch to Roblox: the filter shows. Leave Roblox: it hides.
- [ ] Pull down the notification bar in Roblox: the filter hides, then returns.
- [ ] Touch controls in Roblox still work with the filter on.
- [ ] Each preset (Off, Vivid, Crisp, Cinematic, Warm) looks different. Quality Low is smoother but blurrier.

## First screen (new in 0.3)
- [ ] The first screen shows: Start/Stop button, Game profile, presets, preview, then "Advanced settings".
- [ ] "Advanced settings" opens and closes, and remembers its state next time.
- [ ] Once the accessibility service is on, the step-1 button disappears and the Start button says "Start filter".

## Game profiles (new in 0.3)
- [ ] Profile > "+ New profile from current settings" makes one and switches to it.
- [ ] With a profile active, change a slider, switch to None, switch back: the change was remembered.
- [ ] A second profile with a different look: switching changes the sliders and the stats overlay checkbox.
- [ ] Manage > Rename and Delete work.

## Notification buttons (new)
- [ ] Expand the notification: you see a "Filter: ..." line, a status line, and three rows of buttons (Preset back/forward + Bright -/+; Contrast and Warmth -/+; Saver, Stats, Profile).
- [ ] Preset forward: the game look changes and the title shows the new preset name. It goes through your saved presets too.
- [ ] Preset back from "Off" wraps to the last preset.
- [ ] Bright +/-: the picture gets lighter/darker; the title number changes by 4 each tap; it stops at the ends.
- [ ] Open Glimmer: the sliders and preview match what you set in the notification.
- [ ] Contrast -/+ and Warmth -/+ change the picture; the status line under the title updates.
- [ ] "Saver: on/off" and "Stats: on/off" flip (the stats overlay appears/disappears within a second).
- [ ] "Profile >" jumps to the next profile (or says there are none).
- [ ] The notification is tall: check all three rows and Clip/Screenshot/Stop fit on your phone.
- [ ] Clip, Screenshot and Stop still work from the notification.
- [ ] The button text is readable on a light, a dark AND a grey notification background (the buttons now have their own dark background with white text).

## Theme (new)
- [ ] Appearance > Light: the whole app, dialogs, My clips and the session graphs are readable (no white text on white).
- [ ] Appearance > Dark: same, and matches how it looked before.
- [ ] Auto follows the phone's dark mode setting. The scroll position stays after switching.

## Smart saver (new)
- [ ] Turn on Smart saver. On a cool phone with low FPS (bad connection), "Saver:" does **not** appear.
- [ ] When the phone is warm (38 C or more, shown in the stats overlay) and FPS drops, "Saver: warm and low FPS..." appears.
- [ ] After about 30 seconds of cooler play the effects come back.

## Extra effects (new in 0.4)
- [ ] Advanced settings > Extra effects has 9 sliders. Ground gloss shows a soft mirrored reflection on the lower part of the screen (move Horizon height to match where the ground meets the sky in your game).
- [ ] Shadow/Highlight tint, Gamma, Glow size, Haze, Film grain and Color fringe each visibly do something; "Turn all extra effects off" restores the normal look.
- [ ] The game still looks normal with all extra effects off, and the phone doesn't get noticeably hotter or laggier with them on (try Quality Medium if it does).

## Moto Game Mode (new in 0.5)
- [ ] On a Motorola, the filter no longer flashes off every few seconds when Game Mode's panel pops up (the log has no more `com.motorola.gamemode -> roblox not in front` lines).

## Removed features (new in 0.5)
- [ ] There is no AI look, AI live or Claude connection in the app or the notification any more, and the notification has three rows of buttons.
- [ ] After updating from an older version, nothing about API keys or a Claude token is saved on the phone (they are wiped on the first start).

## Stats overlay and graphs (new in 0.3)
- [ ] "Minimal" shows only a big FPS number.
- [ ] "Battery drain per hour" is on the Show list (off by default). It shows "--%/h" for the first several minutes, then a number; "Charging" when plugged in.
- [ ] After a session, the session dialog has a temperature graph (zoomed in on the range).

## Updates (new in 0.3)
- [ ] Help > "Check for updates" says "latest version" (or shows the banner if a newer release exists). With wifi off it says it couldn't check.
- [ ] The "Check for updates when I open Glimmer" box works.

## Clips and screenshots
- [ ] Screenshot saves to Pictures/Glimmer. Clip saves to Movies/Glimmer and plays with game sound.
- [ ] My clips: watch, share, delete.

## Bug report (new)
- [ ] Help > Send bug report opens the share sheet with the report text (version, settings, log).
- [ ] Nothing is sent until you pick an app.
- [ ] After a crash, reopening Glimmer asks "Glimmer crashed last time" and offers to send a report.

## After play
- [ ] Stopping the filter after 20+ seconds adds a session with FPS and ping graphs.

## New in 0.6.0 (all new switches are OFF by default; Advanced settings > Smart picture and Performance and network)
- [ ] With every new switch off, the picture looks exactly like v0.5.0 (compare with the Preview).
- [ ] Auto brightness: walk from a bright area to a dark one; the picture eases over about a second, with no flashing or pumping.
- [ ] Lift dark areas: dark corners get brighter; bright sky does not turn grey. Note FPS before and after.
- [ ] Auto look: the look changes gently when the scene changes, not every frame.
- [ ] Smooth jagged edges: diagonal lines (rooftops, fences) look smoother, and text is not too blurry.
- [ ] Color look: each of the 4 looks is visibly different; Off looks unchanged; the slider fades it.
- [ ] Color-blind help: colors shift; a grey stays grey; Visibility boost outlines objects without strong halos.
- [ ] FPS cost: note FPS with every heavy switch on vs off. When FPS stays low, "Saver: heavy effects off (low FPS)" shows, and "heavy effects back on" appears for a few seconds when they return.
- [ ] Stutter details: after a session (with "Record stutter details" on), the session dialog shows 1% low, hitch count, pacing (Smooth / Slightly uneven / Uneven) and a frame-time graph. Old sessions open without those lines and without crashing.
- [ ] Overlay: "1% low FPS" and "Battery left" appear when ticked and show "--" before data arrives; ticking "1% low FPS" turns on "Record stutter details"; unticking "Record stutter details" unticks "1% low FPS". A steady slow game (about 15 FPS) still shows a 1% low after a few seconds; a still menu screen does not add hitches (at most one when the game switches to it). A short freeze (under 1 s) while playing at 30+ FPS shows up as a hitch.
- [ ] Heat prediction: on a warm phone "Saver: heavy effects off (heat rising)" appears and heavy effects come back after cooling, with no flapping. When you open Advanced settings the line under it may say "Checking..." for a moment with the switch greyed out; then on a supported phone the line goes away and the switch works, and on a phone without support the switch stays greyed out with "Not supported on this phone". With the Auto battery/heat saver off, the "Also needs..." line shows.
- [ ] Lag check: run it on Wi-Fi, on mobile data, and in airplane mode ("No internet connection", no run). Cancel it mid-run. Rotate the phone during a run (no crash, and the "Lag check stopped because the screen turned or you left it..." line shows under the button). Try near and far from the router. The wording makes sense and the Wi-Fi signal shows a number. Far from the router, a low "Wi-Fi speed to router" alone never makes it say Weak (only the signal in dBm does).
- [ ] Battery lines: a session of 5 minutes or more shows drain per hour and the full-charge estimate; with the phone charging they are hidden. "Battery left" on the overlay shows "Charging" while plugged in.
- [ ] Light and dark theme: all new text is readable.
- [ ] Help > Send bug report shows the new stutter / heat / lag-check lines and no Wi-Fi name or addresses.
- [ ] Installing over v0.5.0 keeps your old settings and sessions, and Android shows no new permission prompt.

## New in 1.0.0 (every new switch is OFF by default, except Crash-safe mode which is ON)
- [ ] With every new switch off, the picture, FPS and battery look exactly like v0.6.0. Installing over v0.6.0 keeps settings, presets and sessions.
- [ ] Crash-safe mode (F16): crashing Glimmer on purpose is **not testable** (there is no debug crash trigger in the app). If it ever crashes for real, the next fresh launch asks "Glimmer stopped unexpectedly last time" with [Turn off] / [Keep my settings], then offers the bug report. [Turn off] turns off the smart and v1.0 switches but leaves Color-blind help and Visibility boost as they were. The question does not show again after rotating, and the first launch after updating to v1.0 does not report older crashes. Swiping Glimmer away or force-stopping it does not count as a crash. After [Turn off] or [Keep my settings] there is only one follow-up, titled "Send a bug report?" (not a second "crashed" dialog). It is also asked when the phone killed the service and you reopen Glimmer from the recent apps list (not only on a fresh launch). With Crash-safe mode off, only the old crash report offer shows.
- [ ] Heat fingerprint (F1): with it on, play off the charger. The line under it and "Heat by look" say "Learning... (N of 10 min)" until 10 minutes per look, then "about N min before it gets hot and slows down" (or "Stays cool"). Playing while charging adds nothing. "Forget heat data" empties the list.
- [ ] Guess stutter causes (F2): ticking it also ticks "Record stutter details"; unticking stutter details unticks it. After a session with at least a minute of data, the session shows "Stutter cause (a guess):" with a line like "8 of 10 hitches happened when the phone was hot" only when there were 5+ hitches and a clear pattern; otherwise "No clear pattern." or "Too few hitches to guess a cause." Charging all game: hitches while charging are not blamed on charging (it was true the whole time), so it says "No clear pattern." unless another condition stands out.
- [ ] Battery cost per effect (F8): "See battery cost" says "Needs about 3 h of play (now X h)" until 3 h of off-charger play in sessions of 5+ minutes with a usable drain; after that, one "rough" line per effect. "Forget battery data" works.
- [ ] Blind test (F3): Advanced settings > Fine tune > "Blind test: find my look". The screen scrolls to the Preview and a panel appears under it. Each of the 6 rounds shows two clearly different halves; [Left], [Right] and [Can't tell] move to the next round. Your sliders and the live filter do not change during the test. After round 6 the Preview shows no filter | your new look; [Save and use] asks for a name, adds the preset and applies it; [Save] only adds it; [Discard] saves nothing. [Cancel] mid-test removes the panel and saves nothing. With 20 presets already saved, it says "You have 20 presets. Delete one first." and offers only [Use without saving] / [Discard]. Rotating the phone during the test just drops it (expected), with no crash. Answering [Can't tell] in all 6 rounds keeps your current look (e.g. Sharpen 0 stays 0).
- [ ] Sharpen less while moving (F5): with Sharpen at Crisp's level, standing still looks as sharp as before; turning the camera or running softens edges a bit and the sharpness comes back about a second after you stop, without flickering. A screen flash or fade does not soften it. At strength 0, or with Sharpen at 0, nothing changes. Note FPS with it on vs off (it should be the same).
- [ ] Remember Wi-Fi networks (F13): turning it on shows the A/B choice every time; [Cancel] or Back unticks it. A) asks for Location: allowing precise location shows "Using the network name"; denying, or allowing only "Approximate", shows "No problem: using the router address instead." and it never asks again by itself. B) never asks for any permission. The line under the switch shows which way is used.
- [ ] Wi-Fi memory results: run the lag check on Wi-Fi a few times. The result shows "This network: first check here", then "no lag in N checks" or "laggy in K of N checks". On a second Wi-Fi network the count starts again. With option A and Location turned off in quick settings, the line ends with "(router address: Location is off)". On mobile data there is no such line. "Clear Wi-Fi history" asks first, then the next check says "first check here" again.
- [ ] Privacy: Help > Copy log and Send bug report contain no Wi-Fi name, router address, IP address, hash or salt (only "Wi-Fi memory: recorded (location)" or "(router)" and the mode number). After removing Location in Settings > Apps > Glimmer > Permissions, option A falls back to the router address without crashing.
- [ ] Android shows the Location prompt only after picking option A, never at install or launch.
- [ ] Light and dark theme: all new text is readable.
