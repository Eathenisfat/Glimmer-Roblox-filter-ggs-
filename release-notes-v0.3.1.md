Glimmer v0.3.1 adds an optional **AI look**. **Still not tested on a phone**, so expect bugs. If something goes wrong, open Glimmer, go to Help at the bottom and tap **Send bug report**.

### Install
Download `Glimmer-v0.3.1.apk` below and open it. It installs over older versions (same signing key), so your settings and presets stay.

### What's new
- **AI look (optional, you need your own API key):** tap **AI look** in the Glimmer notification. An AI looks at one picture of your game and sets Glimmer's filter sliders to match a mood you pick: shiny/reflective ground, darker horror, bright and cheerful, cinematic, realistic, or your own words.
  - Works with **Gemini (Google)**, **ChatGPT (OpenAI)** and **Claude (Anthropic)** using your own API key, or **Ollama** running on your own computer (no key; you enter its address).
  - A ChatGPT or Claude chat subscription is *not* an API key. Get a key from the service's developer site.
  - It only sets Glimmer's sliders. It never controls the game, and the filter still can't add real reflections or shadows.
  - Nothing is sent until you tap. The picture has no filter and never includes your other apps or notifications. Keys stay on your phone and are never put in the debug log or bug reports. The service's terms apply and your key may be billed.
  - "Test connection" in the setup checks that the key, address and model name work.
- Unit tests for the AI look (each service's request and answer, safe slider limits).

Note: the app now allows plain HTTP, only so it can reach Ollama on your own network. Everything else uses HTTPS.

See `PHONE-TEST-CHECKLIST.md` in the repo for what to try.
