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
- [ ] The button text is readable in light and dark phone modes.

## Theme (new)
- [ ] Appearance > Light: the whole app, dialogs, My clips and the session graphs are readable (no white text on white).
- [ ] Appearance > Dark: same, and matches how it looked before.
- [ ] Auto follows the phone's dark mode setting. The scroll position stays after switching.

## Smart saver (new)
- [ ] Turn on Smart saver. On a cool phone with low FPS (bad connection), "Saver:" does **not** appear.
- [ ] When the phone is warm (38 C or more, shown in the stats overlay) and FPS drops, "Saver: warm and low FPS..." appears.
- [ ] After about 30 seconds of cooler play the effects come back.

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
