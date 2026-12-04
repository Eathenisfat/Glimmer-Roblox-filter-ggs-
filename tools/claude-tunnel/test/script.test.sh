#!/usr/bin/env bash
# Tests glimmer-tunnel.sh with pretend cloudflared and curl programs (no network).
# Run: bash tools/claude-tunnel/test/script.test.sh
HERE="$(cd "$(dirname "$0")" && pwd)"
SCRIPT="$HERE/../glimmer-tunnel.sh"
fail=0
ok()   { echo "PASS: $1"; }
bad()  { echo "FAIL: $1"; fail=1; }
check() { if eval "$2"; then ok "$1"; else bad "$1"; fi; }

T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
mkdir -p "$T/bin" "$T/home"

# ---- address extraction, using lines copied from a real cloudflared run ----
export GLIMMER_SOURCE_ONLY=1
. "$SCRIPT"
unset GLIMMER_SOURCE_ONLY
REAL_LOG='2026-12-04T20:47:20Z INF Requesting new quick Tunnel on trycloudflare.com...
2026-12-04T20:47:24Z INF |  https://promo-advised-fifty-athletics.trycloudflare.com                                  |
2026-12-04T20:47:24Z INF Thank you for trying Cloudflare Tunnel (https://www.cloudflare.com/website-terms/) https://developers.cloudflare.com/cloudflare-one/connections/connect-apps'
check "finds the tunnel address in a real log" '[ "$(printf "%s" "$REAL_LOG" | extract_url)" = "https://promo-advised-fifty-athletics.trycloudflare.com" ]'
check "ignores other web addresses in the log" '[ -z "$(printf "%s" "https://www.cloudflare.com/website-terms/ https://api.trycloudflare.com" | extract_url)" ]'
check "finds nothing when there is no address" '[ -z "$(printf "%s" "just text" | extract_url)" ]'

# ---- pretend programs ----
cat > "$T/bin/cloudflared" <<'FAKE'
#!/usr/bin/env bash
echo "$@" > "$T/cloudflared.args"
echo "2026-12-04T20:47:20Z INF Requesting new quick Tunnel on trycloudflare.com..."
echo "2026-12-04T20:47:24Z INF |  https://test-tunnel-one.trycloudflare.com  |"
echo "2026-12-04T20:47:34Z INF Registered tunnel connection"
FAKE
cat > "$T/bin/curl" <<'FAKE'
#!/usr/bin/env bash
echo "$*" >> "$T/curl.log"
case "$*" in
  *"-X PUT"*) if [ -n "$FAKE_KV_FAIL" ]; then echo '{"success":false,"errors":[{"message":"bad token"}]}'; else echo '{"success":true,"errors":[],"messages":[],"result":null}'; fi ;;
  *"-w"*)     echo "${FAKE_WORKER_CODE:-401}" ;;
  *)          echo "https://test-tunnel-one.trycloudflare.com" ;;
esac
FAKE
chmod +x "$T/bin/cloudflared" "$T/bin/curl"
export T PATH="$T/bin:$PATH" HOME="$T/home" GLIMMER_TUNNEL_CONF="$T/home/conf" GLIMMER_TUNNEL_LOG="$T/home/log" GLIMMER_TUNNEL_ONCE=1 GLIMMER_POLL_DELAY=0 GLIMMER_RETRY_DELAY=0 GLIMMER_POLL_TRIES=3

# ---- setup writes a private settings file ----
printf 'acc123\nns456\nSECRET-TOKEN\nhttps://glimmer.me.workers.dev\n9000\n' | bash "$SCRIPT" setup >/dev/null
check "setup saves the settings" 'grep -q "CF_ACCOUNT_ID=acc123" "$GLIMMER_TUNNEL_CONF" && grep -q "PORT=9000" "$GLIMMER_TUNNEL_CONF"'
check "settings file is private (600)" '[ "$(stat -c %a "$GLIMMER_TUNNEL_CONF")" = "600" ]'
printf 'a\nb\nc\nhttp://not-https.example\n\n' | bash "$SCRIPT" setup >/dev/null 2>&1
check "setup refuses a Worker address that isn't https" '! grep -q "not-https" "$GLIMMER_TUNNEL_CONF"'

# ---- a normal run ----
rm -f "$T/curl.log"
out="$(bash "$SCRIPT" 2>&1)"
check "tunnel started on the saved port with http2" 'grep -q -- "--url http://127.0.0.1:9000" "$T/cloudflared.args" && grep -q -- "--protocol http2" "$T/cloudflared.args"'
check "saved the new address in KV with the right account, namespace and token" \
  'grep -q "accounts/acc123/storage/kv/namespaces/ns456/values/target" "$T/curl.log" && grep -q "Bearer SECRET-TOKEN" "$T/curl.log" && grep -q -- "--data-binary https://test-tunnel-one.trycloudflare.com" "$T/curl.log"'
check "waited for the fixed address and reported READY" 'printf "%s" "$out" | grep -q "READY"'
check "tells you the fixed address to give Claude" 'printf "%s" "$out" | grep -q "https://glimmer.me.workers.dev/mcp"'
check "never prints the API token" '! printf "%s" "$out" | grep -q "SECRET-TOKEN"'

# ---- failures are reported, not hidden ----
out="$(FAKE_KV_FAIL=1 bash "$SCRIPT" 2>&1)"
check "reports it when Cloudflare refuses the new address" 'printf "%s" "$out" | grep -q "Couldn.t save the address" && printf "%s" "$out" | grep -q "Could not tell the Worker"'
out="$(FAKE_WORKER_CODE=530 bash "$SCRIPT" 2>&1)"
check "says so when the fixed address never starts working" 'printf "%s" "$out" | grep -q "Not ready yet"'

# ---- no settings ----
rm -f "$GLIMMER_TUNNEL_CONF"
out="$(bash "$SCRIPT" 2>&1)"; code=$?
check "asks you to run setup when there are no settings" '[ $code -ne 0 ] && printf "%s" "$out" | grep -q "setup"'

exit $fail
