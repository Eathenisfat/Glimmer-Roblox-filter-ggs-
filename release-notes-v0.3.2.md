Glimmer v0.3.2: AI live mode and clearer AI results, plus a notification fix. **Still not tested on a phone**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

### Install
Download `Glimmer-v0.3.2.apk` below and open it. It installs over older versions (same signing key), so your settings and presets stay.

### What's new
- **AI live:** a new button in the Glimmer notification. Turn it on and the AI keeps watching your game and adjusts the look as the scene changes, every 10 seconds to a minute (you choose in AI look setup). Each update is one request to your AI service, so it can use up your quota or cost money. It stops itself after 3 errors in a row and is always off when the filter starts.
- **You can now see what the AI did:** the notification says what it changed (for example `Contrast +12, Glow +20`) or why it failed. The look now slides in over about a second instead of jumping. More detail is written to the debug log (never your key).
- **Notification buttons are readable on any background:** they now have their own dark background with white text, so they no longer disappear on a grey notification.

Reminder: AI look needs your own API key (Gemini, ChatGPT or Claude), or Ollama on your own computer.

See `PHONE-TEST-CHECKLIST.md` in the repo for what to try.
