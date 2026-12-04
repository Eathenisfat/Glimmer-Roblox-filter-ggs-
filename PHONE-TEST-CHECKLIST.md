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

## AI look (new in 0.3.1)
Needs your own API key for Gemini, ChatGPT or Claude, or Ollama running on a computer on your Wi-Fi.
- [ ] The AI look section says in orange that you need your own API key.
- [ ] Set up: pick a service, paste the key (Ollama: enter the computer's address instead), pick a style, Save. The "Before you turn this on" notice appears the first time and when you switch service.
- [ ] Switching service in the dialog shows that service's own model name and key field; what you typed for another service isn't lost.
- [ ] "Test connection" says "Works: <service> answered." If it says the model name is unknown, change the Model field (defaults: `gemini-flash-latest`, `gpt-4o-mini`, `claude-haiku-5-5`, `llava`; these were not checked against the live services).
- [ ] Ollama: with the address of your computer (not localhost) and a vision model such as llava, the test works; a wrong address gives a clear message.
- [ ] In Roblox, expand the notification and tap "AI look". The title shows "AI is looking..." then "AI is thinking...", then the look changes and the title shows "AI - <name>".
- [ ] "Shiny, reflective ground" gives a punchier, glossier look. "Horror" gives darker shadows and lower brightness.
- [ ] After the AI answers, the line under the notification title says what it did, e.g. `AI set "Wet floor": Contrast +12, Glow +20`, or why it failed. The title says "Filter: AI - <name>".
- [ ] The look changes smoothly over about a second (not a hard jump).
- [ ] **AI live** (notification, bottom row): tap it; the button says "AI live: on" and a toast warns about requests. The look updates every N seconds while you play (set N in AI look setup). Tap again to turn it off.
- [ ] Live mode turns itself off after 3 errors in a row (try it with the internet off) and says so.
- [ ] Live mode is off again after you stop and restart the filter.
- [ ] If something fails, Help > Send bug report includes the AI steps (service, HTTP code, what the AI set) but never your key.
- [ ] The AI look is saved to the active game profile, and you can still tweak the sliders afterwards.
- [ ] Tapping twice quickly or with no internet gives a clear message, not a crash.
- [ ] Without a key, the notification button says AI look needs your own API key.
- [ ] Help > Send bug report does NOT contain your key or Ollama address (it only says "key set").
- [ ] "Remove keys" clears all of them.

## Extra effects (new in 0.4)
- [ ] Advanced settings > Extra effects has 9 sliders. Ground gloss shows a soft mirrored reflection on the lower part of the screen (move Horizon height to match where the ground meets the sky in your game).
- [ ] Shadow/Highlight tint, Gamma, Glow size, Haze, Film grain and Color fringe each visibly do something; "Turn all extra effects off" restores the normal look.
- [ ] The game still looks normal with all extra effects off, and the phone doesn't get noticeably hotter or laggier with them on (try Quality Medium if it does).

## Claude connection (new in 0.4)
Needs a Claude account. Way 1 needs Claude Code on a computer on your Wi-Fi.
- [ ] Advanced settings > Claude connection: tick "Allow Claude to connect" and read the notice. The box shows your phone's address and a masked token. "Copy token" and "Copy live prompt" work.
- [ ] In the notification (4th row), "Claude: off" becomes "Claude: on" and the status line says Claude is connected. Turning the filter off turns it back off.
- [ ] From a computer on the same Wi-Fi, `curl -i http://PHONE_IP:8765/` without the token gives 401; with `-H "Authorization: Bearer TOKEN"` it says the connection is on.
- [ ] Claude Code (command from the app): "use glimmer to show me the status" works; "get a frame" shows a picture of your game.
- [ ] Claude can change the look: ask for "shiny ground" and a "darker horror" look; sliders and effects in the app update. The look slides in smoothly.
- [ ] Live: paste the live prompt; Claude keeps adjusting as you move. Stop it; nothing keeps running on the phone.
- [ ] "New token" makes the old token stop working (401).
- [ ] Wrong token 10 times quickly makes the phone answer "429" for a minute.
- [ ] Help > Send bug report shows "Claude tool: ..." lines but never the token or any picture.
- [ ] Optional: the tunnel way (see CLAUDE-CONNECTION.md) from the Claude app or website.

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
