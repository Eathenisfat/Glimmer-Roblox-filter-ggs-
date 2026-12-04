# A fixed address for the Claude connection (no computer, no domain)

A free Cloudflare quick tunnel gets a **new random address every time**. This gives Claude one address that never changes:

```
Claude  ->  https://glimmer.YOURNAME.workers.dev/mcp   (never changes)
                 |  a tiny Cloudflare Worker (worker.js) forwards to the current tunnel
                 v
        https://random-words.trycloudflare.com          (changes each time)
                 |  a tunnel running in Termux on your phone
                 v
        Glimmer on your phone
```

Each time you start the tunnel, the Termux script (`glimmer-tunnel.sh`) saves the new tunnel address in Cloudflare, so you only set up Claude once.

Everything here is free. You need a Cloudflare account, the Termux app, and Glimmer v0.4.0 or newer. I tested the Worker's logic and the script with pretend Cloudflare and tunnel programs (see `test/`), but **not against a real Cloudflare account**. Cloudflare's website changes names now and then, so a menu may be called something slightly different.

## Part 1: Cloudflare (once, about 10 minutes)

1. **Create a free account** at cloudflare.com if you don't have one.
2. **Make the Worker:** go to **Workers & Pages > Create > Create Worker**, name it `glimmer`, and deploy it. Then press **Edit code**, delete what's there, paste the whole of `worker.js` from this folder, and **Deploy**.
3. **Find your Worker's address.** It looks like `https://glimmer.YOURNAME.workers.dev`. Write it down.
4. **Make the storage:** go to **Storage & databases > KV > Create a namespace** and call it `glimmer-target`. Write down its **Namespace ID** (a long string shown in the list).
5. **Connect the storage to the Worker:** open your `glimmer` Worker > **Settings > Bindings > Add > KV namespace**. The **variable name must be exactly `TARGET`** and the namespace is `glimmer-target`. Save and deploy.
6. **Find your Account ID.** It's shown on the right side of the **Workers & Pages** overview page.
7. **Make an API token** for the phone script: **My Profile > API Tokens > Create Token > Create Custom Token**. Give it a name like `glimmer phone`, add one permission: **Account > Workers KV Storage > Edit**, limit it to your account, create it, and copy the token (you only see it once). It can only edit KV storage, nothing else.

## Part 2: Termux on the phone (once)

Termux and `cloudflared` are already installed if you followed the earlier steps. Then:

```
pkg install curl cloudflared
cd ~
curl -fsSLO https://raw.githubusercontent.com/Eathenisfat/Glimmer-Roblox-filter-ggs-/main/tools/claude-tunnel/glimmer-tunnel.sh
bash glimmer-tunnel.sh setup
```

`setup` asks for the Account ID, the KV Namespace ID, the API token (typing is hidden), your Worker address, and the port (just press Enter for 8765). It saves them in `~/.glimmer-tunnel.conf`, readable only by Termux.

Also in Android settings, set **Apps > Termux > Battery > Unrestricted**, so Android doesn't stop it while you play.

## Part 3: Claude (once)

On claude.ai: **Settings > Connectors > Add custom connector**

- **Server URL:** `https://glimmer.YOURNAME.workers.dev/mcp` (it must end in `/mcp`)
- **Sign-in method:** API key, **Send as: Authorization: Bearer**, and paste your **Glimmer token** (Glimmer app > Advanced settings > Claude connection > Copy token)

If you already added the old `trycloudflare.com` connector, remove it and add this one.

## Every session

1. Start the Glimmer filter, open Roblox, and tap **Claude: off** in the Glimmer notification so it says **Claude: on**.
2. In Termux run `bash glimmer-tunnel.sh` and leave it running (Home button to leave; don't swipe it away).
3. Wait for `READY` (up to a minute: Cloudflare's storage takes a little while to update).
4. Chat with Claude as before (use the "Copy live prompt" button in Glimmer).

To check what the Worker currently points at: `bash glimmer-tunnel.sh status`.

## If something goes wrong

Open your Worker address (without `/mcp`) in a browser. What you see tells you where it stops:

| You see | Meaning |
|---|---|
| "Missing or wrong token" | Everything works (the phone answered and wants the token). |
| "The Glimmer tunnel is not connected" (503) | The Worker has no tunnel address. Run `bash glimmer-tunnel.sh` and wait for READY. |
| "Could not reach your phone through the tunnel" (502) | The tunnel stopped, or the saved address is old. Restart the script. |
| A Cloudflare error with "1101" or "Worker threw exception" | The KV binding isn't named exactly `TARGET`, or isn't attached. Redo step 5. |
| "Not found" (404) | The path is wrong. Claude's address must end in `/mcp`. |

Also check that the notification says **Claude: on**, and that the Worker address in the script's settings matches yours.

## Safety

- Your **Glimmer token** is still the lock. The Worker passes it through and never checks or stores it. Without the token, nobody can see your game or change the filter, even though the address is public.
- The Worker only forwards to `https://<random>.trycloudflare.com` addresses and only for `/mcp` (and `/` for a quick check), so it can't be used as a general web proxy.
- The Cloudflare **API token** is stored on your phone. It can only edit KV storage. If you lose the phone, delete the token in Cloudflare.
- Turn the Glimmer connection off (notification) when you're not using it, and make a **New token** in Glimmer if you ever shared the token.

## Tests

```
node tools/claude-tunnel/test/worker.test.mjs     # the Worker's logic, with a pretend Cloudflare
bash tools/claude-tunnel/test/script.test.sh      # the Termux script, with pretend cloudflared and curl
```
