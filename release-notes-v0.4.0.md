Glimmer v0.4.0: extra effects and an optional **Claude connection**. **Still not tested on a phone**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

### Install
Download `Glimmer-v0.4.0.apk` below and open it. It installs over older versions (same signing key), so your settings and presets stay.

### What's new
- **Extra effects** (Advanced settings): ground gloss (a fake mirrored reflection below a horizon line you can set), shadow and highlight tints, gamma, glow size, haze, film grain and a color fringe. They only change the picture on your screen. Glimmer never modifies, hooks or injects into Roblox.
- **Claude connection (optional, uses your Claude subscription, no API key):** Claude can look at your game and change the filter and extra effects through MCP, including a **live** loop that follows the scene. Off by default, protected by a secret token, and always off when the filter starts or stops. Claude can't control the game, stop the filter, or touch your files. Turn it on with the "Claude" button in the notification. Setup guide: `CLAUDE-CONNECTION.md` in the repo and "How to connect Claude" in the app.
- Shader check and tests extended (the shader check now also tests the new effects; the Claude server is tested with a real local connection).

Notes: the Claude connection runs a small server on your phone, only while you've turned it on. Connecting from the Claude app or website needs a tunnel (see the guide); Claude Code on your computer on the same Wi-Fi works directly. I couldn't test any of the connection ways end to end.

See `PHONE-TEST-CHECKLIST.md` in the repo for what to try.
