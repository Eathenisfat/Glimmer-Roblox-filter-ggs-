#!/usr/bin/env bash
# Starts a Cloudflare quick tunnel to Glimmer on this phone and tells your Cloudflare Worker
# the new tunnel address, so Claude can keep using the same fixed address.
#
# Run in Termux:
#   bash glimmer-tunnel.sh setup    (once: asks for your Cloudflare details and saves them)
#   bash glimmer-tunnel.sh          (each session: start the tunnel; leave it running)
#   bash glimmer-tunnel.sh status   (shows which tunnel address the Worker has saved)
#
# Needs: cloudflared (pkg install cloudflared) and curl. Glimmer must be running with
# "Claude: on" in its notification. Your Cloudflare API token is stored only in
# ~/.glimmer-tunnel.conf on this phone (readable only by Termux).

CONF="${GLIMMER_TUNNEL_CONF:-$HOME/.glimmer-tunnel.conf}"
LOG="${GLIMMER_TUNNEL_LOG:-$HOME/.glimmer-tunnel.log}"

say() { printf '%s\n' "$*"; }

# The first https://<random>.trycloudflare.com address found in the text on stdin.
extract_url() {
  grep -oE 'https://[a-z0-9-]+\.trycloudflare\.com' | grep -v '^https://api\.' | head -n 1
}

load_conf() {
  if [ ! -f "$CONF" ]; then
    say "No settings found. Run:  bash $0 setup"
    return 1
  fi
  # shellcheck disable=SC1090
  . "$CONF"
  for v in CF_ACCOUNT_ID CF_KV_NAMESPACE_ID CF_API_TOKEN WORKER_URL; do
    if [ -z "${!v}" ]; then say "Setting $v is missing in $CONF. Run:  bash $0 setup"; return 1; fi
  done
  PORT="${PORT:-8765}"
  WORKER_URL="${WORKER_URL%/}"
  return 0
}

setup() {
  say "Glimmer tunnel setup. Nothing is sent anywhere; this only saves a file on this phone."
  read -r -p "Cloudflare Account ID: " acc
  read -r -p "KV namespace ID: " ns
  read -r -s -p "Cloudflare API token (typing is hidden): " tok; echo
  read -r -p "Your Worker address (https://glimmer.YOURNAME.workers.dev): " wurl
  read -r -p "Glimmer port [8765]: " port
  port="${port:-8765}"
  case "$wurl" in https://*) ;; *) say "The Worker address must start with https://"; return 1;; esac
  umask 077
  {
    printf 'CF_ACCOUNT_ID=%q\n' "$acc"
    printf 'CF_KV_NAMESPACE_ID=%q\n' "$ns"
    printf 'CF_API_TOKEN=%q\n' "$tok"
    printf 'WORKER_URL=%q\n' "$wurl"
    printf 'PORT=%q\n' "$port"
  } > "$CONF"
  chmod 600 "$CONF"
  say "Saved to $CONF. Now run:  bash $0"
}

# Saves the tunnel address in Workers KV. Returns 0 on success.
save_target() {
  local url="$1" try body
  for try in 1 2 3; do
    body="$(curl -sS --max-time 20 -X PUT \
      "https://api.cloudflare.com/client/v4/accounts/$CF_ACCOUNT_ID/storage/kv/namespaces/$CF_KV_NAMESPACE_ID/values/target" \
      -H "Authorization: Bearer $CF_API_TOKEN" -H "Content-Type: text/plain" --data-binary "$url" 2>&1)"
    case "$body" in *'"success":true'*|*'"success": true'*) return 0;; esac
    say "  Couldn't save the address (try $try of 3). Cloudflare said: $(printf '%s' "$body" | head -c 200)"
    sleep "${GLIMMER_RETRY_DELAY:-3}"
  done
  return 1
}

# After saving, wait until the fixed address really reaches the phone (KV can take up to a minute).
wait_until_ready() {
  local i code
  say "  Waiting for the fixed address to start working (this can take up to a minute)..."
  for i in $(seq 1 "${GLIMMER_POLL_TRIES:-18}"); do
    code="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 "$WORKER_URL/" 2>/dev/null)"
    case "$code" in
      401) say "  READY: the phone answered (it asks for the token, which is right)."; return 0;;
      200) say "  READY: the phone answered."; return 0;;
      502|530|1033) : ;;   # the tunnel isn't up yet, or the saved address is old
    esac
    sleep "${GLIMMER_POLL_DELAY:-5}"
  done
  say "  Not ready yet (last answer: ${code:-none}). Is the filter running and does the notification say \"Claude: on\"?"
  return 1
}

run() {
  load_conf || return 1
  command -v cloudflared >/dev/null 2>&1 || { say "cloudflared isn't installed. Run:  pkg install cloudflared"; return 1; }
  command -v curl >/dev/null 2>&1 || { say "curl isn't installed. Run:  pkg install curl"; return 1; }
  command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock
  trap 'echo; echo "Stopped."; exit 0' INT TERM
  say "Starting the tunnel to Glimmer on port $PORT. Leave this running. Press Ctrl+C to stop."
  say "Fixed address for Claude: $WORKER_URL/mcp"
  while true; do
    : > "$LOG"
    local got=""
    cloudflared tunnel --no-autoupdate --protocol http2 --url "http://127.0.0.1:$PORT" 2>&1 | while IFS= read -r line; do
      printf '%s\n' "$line" >> "$LOG"
      if [ -z "$got" ]; then
        url="$(printf '%s' "$line" | extract_url)"
        if [ -n "$url" ]; then
          got="$url"
          say "Tunnel is up: $url"
          if save_target "$url"; then wait_until_ready; else say "  Could not tell the Worker about the new address."; fi
        fi
      fi
    done
    [ -n "${GLIMMER_TUNNEL_ONCE:-}" ] && return 0   # (used by the tests)
    say "The tunnel stopped. Restarting in 5 seconds (it will get a new address and tell the Worker)..."
    sleep 5
  done
}

status() {
  load_conf || return 1
  local body
  body="$(curl -sS --max-time 20 \
    "https://api.cloudflare.com/client/v4/accounts/$CF_ACCOUNT_ID/storage/kv/namespaces/$CF_KV_NAMESPACE_ID/values/target" \
    -H "Authorization: Bearer $CF_API_TOKEN" 2>&1)"
  say "Saved tunnel address: $body"
  say "Fixed address for Claude: $WORKER_URL/mcp"
}

# When sourced by the tests, only define the functions.
if [ -n "${GLIMMER_SOURCE_ONLY:-}" ]; then return 0 2>/dev/null || exit 0; fi

case "${1:-run}" in
  setup) setup ;;
  status) status ;;
  run|"") run ;;
  *) say "Use:  bash $0 [setup|status]"; exit 1 ;;
esac
