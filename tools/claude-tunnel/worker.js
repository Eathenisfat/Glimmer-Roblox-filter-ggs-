// Glimmer relay: a Cloudflare Worker that gives your phone a fixed web address.
//
// Claude connects to this Worker (an address that never changes). The Worker forwards each
// request to whichever quick tunnel address is current, which the Termux script saves in
// Workers KV (binding name: TARGET, key: "target") every time it starts a tunnel.
//
// The Worker does not check passwords. Glimmer on the phone still checks your token, which
// this Worker passes through untouched. It only ever forwards to https://<random>.trycloudflare.com
// and only for /mcp (and / for a quick check), so it can't be used as a general web proxy.

const ALLOWED_PATHS = ['/', '/mcp', '/mcp/'];
const ALLOWED_METHODS = ['GET', 'POST', 'DELETE'];
// Headers that belong to this hop only, or that Cloudflare adds itself.
const DROP_REQUEST = ['host', 'content-length', 'connection', 'cf-connecting-ip', 'cf-ipcountry', 'cf-ray',
  'cf-visitor', 'x-forwarded-for', 'x-forwarded-proto', 'x-real-ip', 'cdn-loop'];
const DROP_RESPONSE = ['connection', 'transfer-encoding', 'content-encoding', 'content-length'];

/** Only plain https addresses on trycloudflare.com are accepted as the target. */
export function validTarget(value) {
  if (typeof value !== 'string') return null;
  let u;
  try { u = new URL(value.trim()); } catch (e) { return null; }
  if (u.protocol !== 'https:') return null;
  if (!/^[a-z0-9-]+\.trycloudflare\.com$/.test(u.hostname)) return null;
  if (u.port) return null;
  return u.origin;
}

function text(status, body) {
  return new Response(body, { status, headers: { 'content-type': 'text/plain; charset=utf-8' } });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (!ALLOWED_METHODS.includes(request.method)) return text(405, 'Method not allowed');
    if (!ALLOWED_PATHS.includes(url.pathname)) return text(404, 'Not found');

    const target = validTarget(await env.TARGET.get('target', { cacheTtl: 30 }));
    if (!target) {
      return text(503, 'The Glimmer tunnel is not connected. Start glimmer-tunnel.sh in Termux, with the filter running and "Claude: on" in the notification.');
    }

    const headers = new Headers();
    for (const [k, v] of request.headers) {
      if (!DROP_REQUEST.includes(k.toLowerCase())) headers.set(k, v);
    }
    const body = request.method === 'GET' || request.method === 'DELETE' ? undefined : await request.arrayBuffer();

    let upstream;
    try {
      upstream = await fetch(target + url.pathname + url.search, {
        method: request.method, headers, body, redirect: 'manual',
      });
    } catch (e) {
      return text(502, 'Could not reach your phone through the tunnel. It may have stopped: restart glimmer-tunnel.sh in Termux.');
    }

    const out = new Headers();
    for (const [k, v] of upstream.headers) {
      if (!DROP_RESPONSE.includes(k.toLowerCase())) out.set(k, v);
    }
    out.set('x-glimmer-relay', '1');
    return new Response(upstream.body, { status: upstream.status, headers: out });
  },
};
