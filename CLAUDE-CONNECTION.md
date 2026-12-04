# Connecting Claude to Glimmer (MCP)

This lets **Claude** look at your Roblox game and change Glimmer's filter, using your normal **Claude subscription** (no API key). It is optional and off by default.

It works the other way round from "AI look". With AI look, Glimmer sends a picture to an AI service with your API key. Here **you chat with Claude, and Claude uses Glimmer's tools** through the Model Context Protocol (MCP). Glimmer runs a small server on your phone; Claude's app connects to it.

## What Claude can and can't do

Can:
- See the game as a picture (plain, or with the filter on)
- Read the settings, change the 9 sliders and the extra effects, switch presets and profiles, turn the saver/stats overlay on or off
- Wait until the scene changes and then look again (this is how "live" works)

Can't (there is no tool for any of these):
- Control the game, tap, type or aim
- Stop the filter, save screenshots or clips, read your files or other apps
- Modify Roblox: Glimmer only changes the picture shown on your screen, and never modifies, hooks or injects into Roblox

## Turn it on

1. In Glimmer: **Advanced settings > Claude connection > Allow Claude to connect**, and read the notice.
2. Start the filter, open Roblox, then expand the Glimmer notification and tap **Claude: off** so it says **Claude: on**. It is always off when the filter starts or stops.
3. Connect Claude one of the ways below, using the **token** from the app (**Copy token**).

On your Wi-Fi the token and pictures travel over plain HTTP (not encrypted), so only use ways 1 and 2 on a network you trust, like your home Wi-Fi, never public Wi-Fi. (Way 3's tunnel adds HTTPS between Claude and the tunnel.)

The token is a long secret. Anyone who has it *while the connection is on* can see your game and change the filter. After 10 wrong tries in a minute the phone stops answering for a minute. **New token** makes the old one stop working.

## Three ways to connect

### 1. Claude Code on your computer (same Wi-Fi) — simplest
Tap **Copy Claude Code command** and paste it in a terminal once. It looks like:

```
claude mcp add --transport http glimmer http://PHONE_IP:8765/mcp --header "Authorization: Bearer YOURTOKEN"
```

Then ask Claude Code to use the glimmer tools. The AI runs in the cloud; Claude Code itself is a light command-line program, so a slow PC is fine.

### 2. Claude Desktop
Anthropic's docs say remote connectors in Claude and Claude Desktop are reached **from Anthropic's cloud**, so a phone on your Wi-Fi isn't reachable directly. Use way 3, or a local bridge such as `mcp-remote` (`npx mcp-remote http://PHONE_IP:8765/mcp --header "Authorization: Bearer YOURTOKEN"`) in Claude Desktop's config file. I have **not** tested the bridge.

### 3. Claude app or website (works from anywhere)
Anthropic's servers must reach your phone, and [custom connectors](https://support.claude.com/en/articles/11175166-custom-connectors) need a public **HTTPS** address (no custom port). So you need a tunnel. For example, with Cloudflare Tunnel on any computer on the same Wi-Fi:

```
cloudflared tunnel --url http://PHONE_IP:8765
```

It prints an `https://something.trycloudflare.com` address. In Claude: **Settings > Connectors > Add custom connector**, use that address plus `/mcp`, and add the header `Authorization: Bearer YOURTOKEN`. Custom connectors need a paid Claude plan. The tunnel only forwards traffic, so it uses very little CPU, but it has to keep running while you want Claude to reach the phone. Claude itself does **not** run on your computer. Make a **New token** afterwards if you shared the address.

**No computer, and tired of changing the address?** A free quick tunnel gets a new address every time. You can run the tunnel in Termux on the phone, and use a small free Cloudflare Worker to give Claude one address that never changes. Step-by-step: [`tools/claude-tunnel/README.md`](tools/claude-tunnel/README.md).

I haven't been able to test any of the three ways end to end.

## Live mode

MCP is request/response, so Claude can't watch by itself. The tool `glimmer_wait_for_change` waits until the scene changes and returns the new picture, so Claude can loop: wait, look, adjust a little, wait again. Tap **Copy live prompt** in the app and paste it into Claude to start that loop. Limits:
- Claude only acts while a chat turn is running, and clients may cap how many tool calls one turn can make
- Every picture uses some of Claude's context (the tools use small pictures: 384 px for waiting, 512 px otherwise), so a very long live session will fill up and need restarting
- It uses your Claude plan's usage limits

## The tools

| Tool | What it does |
|---|---|
| `glimmer_status` | Roblox in front?, current sliders/effects, presets, profiles, battery/temperature |
| `glimmer_controls` | Explains every slider and extra effect and its usable range |
| `glimmer_get_frame` | The game picture (`filtered`: with or without the filter; `max_side`) |
| `glimmer_set_look` | Change the 9 sliders (partial updates, kept in playable ranges, smooth slide) |
| `glimmer_set_effects` | Change the extra effects (ground gloss, tints, gamma, glow size, haze, grain, color fringe) |
| `glimmer_apply_preset` / `glimmer_apply_profile` | Switch preset / profile by name |
| `glimmer_set_options` | Saver on/off, stats overlay on/off |
| `glimmer_reset_effects` | All extra effects off |
| `glimmer_wait_for_change` | Live mode: wait for the scene to change, then return the new picture |

## If it doesn't connect

- Is the filter running, Roblox open, and the notification button on "Claude: on"? The tools say so if Roblox isn't in front.
- Phone and computer on the same Wi-Fi? Some routers isolate devices ("AP/client isolation") and block this.
- Right token, right address (the app shows your phone's address), and the port isn't used by another app (change it with the **Port** button).
- Some Android battery savers stop background apps; allow Glimmer to run in the background.
- Help > **Send bug report** shows which tools were called (never the token or the pictures).
