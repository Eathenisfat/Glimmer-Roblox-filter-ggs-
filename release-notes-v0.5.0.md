Glimmer v0.5.0: the AI features are removed. **Still not tested on a phone**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

### Install
Download `Glimmer-v0.5.0.apk` below and open it. It installs over older versions (same signing key), so your settings and presets stay. After installing, restart the filter.

### What changed
- **Removed:** AI look and AI live (the Gemini / ChatGPT / Claude / Ollama feature that used your own API key) and the Claude connection (the server on the phone, its token, the notification button, and the Termux/Cloudflare helper).
- **Your saved keys and token are wiped** on the first start of this version, so nothing about them stays on the phone. The app no longer allows plain (non-HTTPS) network traffic either; that was only needed for Ollama.
- The notification is back to three rows of buttons.
- **Kept:** the filter and presets, game profiles, the simple main screen, extra effects (ground gloss, tints, gamma, glow size, haze, film grain, color fringe), stats overlay options, temperature graph, update check, bug report, light/dark theme, clips and screenshots.
- **Fixed:** on Motorola phones, Game Mode's panel no longer makes the filter flash off every few seconds.

### If you set up the Claude connection
You can clean up what you made: remove the `Glimmer MCP` connector in Claude's settings, delete the `glimmer` Worker, the `glimmer-target` KV namespace and the API token in your Cloudflare dashboard, and in Termux run `rm -f ~/.glimmer-tunnel.conf ~/.glimmer-tunnel.log ~/glimmer-tunnel.sh`.
