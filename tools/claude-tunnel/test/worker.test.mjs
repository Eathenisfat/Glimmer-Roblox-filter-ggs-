// Tests the Worker's logic with a pretend Cloudflare (no network). Run: node tools/claude-tunnel/test/worker.test.mjs
import assert from 'node:assert/strict';
import worker, { validTarget } from '../worker.js';

let failures = 0;
async function test(name, fn) {
  try { await fn(); console.log('PASS: ' + name); } catch (e) { failures++; console.error('FAIL: ' + name + '\n  ' + e.message); }
}

const env = (value) => ({ TARGET: { get: async () => value } });
const realFetch = globalThis.fetch;
let seen = null;
function fakeUpstream(status = 200, body = '{"ok":true}', headers = { 'content-type': 'application/json' }) {
  globalThis.fetch = async (url, init) => { seen = { url, init }; return new Response(body, { status, headers }); };
}

await test('validTarget accepts only plain https trycloudflare addresses', () => {
  assert.equal(validTarget('https://promo-advised-fifty-athletics.trycloudflare.com'), 'https://promo-advised-fifty-athletics.trycloudflare.com');
  assert.equal(validTarget(' https://a-b.trycloudflare.com/ '), 'https://a-b.trycloudflare.com');
  for (const bad of [null, undefined, '', 'nonsense', 'http://a.trycloudflare.com', 'https://evil.com',
    'https://a.trycloudflare.com.evil.com', 'https://trycloudflare.com', 'https://a.trycloudflare.com:8443',
    'https://user@evil.com', 'https://169.254.169.254', 'file:///etc/passwd']) {
    assert.equal(validTarget(bad), null, 'should refuse: ' + bad);
  }
});

await test('forwards a POST to /mcp with the body and the token untouched', async () => {
  fakeUpstream();
  const req = new Request('https://glimmer.me.workers.dev/mcp', {
    method: 'POST', body: '{"jsonrpc":"2.0","id":1,"method":"ping"}',
    headers: { authorization: 'Bearer SECRET', 'content-type': 'application/json', 'cf-connecting-ip': '1.2.3.4' },
  });
  const res = await worker.fetch(req, env('https://x-y.trycloudflare.com'));
  assert.equal(res.status, 200);
  assert.equal(await res.text(), '{"ok":true}');
  assert.equal(res.headers.get('x-glimmer-relay'), '1');
  assert.equal(seen.url, 'https://x-y.trycloudflare.com/mcp');
  assert.equal(seen.init.method, 'POST');
  assert.equal(seen.init.headers.get('authorization'), 'Bearer SECRET');
  assert.equal(seen.init.headers.get('cf-connecting-ip'), null);   // Cloudflare-added headers are not passed on
  assert.equal(new TextDecoder().decode(seen.init.body), '{"jsonrpc":"2.0","id":1,"method":"ping"}');
  assert.equal(seen.init.redirect, 'manual');                      // never follows redirects to somewhere else
});

await test('passes the phone\'s error answers (like 401) back as they are', async () => {
  fakeUpstream(401, 'Missing or wrong token', { 'content-type': 'text/plain', 'www-authenticate': 'Bearer' });
  const res = await worker.fetch(new Request('https://w.dev/mcp', { method: 'POST', body: '{}' }), env('https://a.trycloudflare.com'));
  assert.equal(res.status, 401);
  assert.equal(res.headers.get('www-authenticate'), 'Bearer');
});

await test('202 with no body (MCP notifications) passes through', async () => {
  fakeUpstream(202, null, {});
  const res = await worker.fetch(new Request('https://w.dev/mcp', { method: 'POST', body: '{}' }), env('https://a.trycloudflare.com'));
  assert.equal(res.status, 202);
});

await test('GET / works for a quick check, other paths and methods are refused', async () => {
  fakeUpstream(200, 'on', { 'content-type': 'text/plain' });
  assert.equal((await worker.fetch(new Request('https://w.dev/'), env('https://a.trycloudflare.com'))).status, 200);
  seen = null;
  assert.equal((await worker.fetch(new Request('https://w.dev/admin'), env('https://a.trycloudflare.com'))).status, 404);
  assert.equal((await worker.fetch(new Request('https://w.dev/mcp/../x'), env('https://a.trycloudflare.com'))).status, 404);
  assert.equal((await worker.fetch(new Request('https://w.dev/mcp', { method: 'PUT', body: 'x' }), env('https://a.trycloudflare.com'))).status, 405);
  assert.equal(seen, null, 'nothing was forwarded for refused requests');
});

await test('no tunnel saved, or a bad saved address, gives a helpful 503 and forwards nothing', async () => {
  seen = null;
  for (const v of [null, '', 'https://evil.com', 'http://a.trycloudflare.com']) {
    const res = await worker.fetch(new Request('https://w.dev/mcp', { method: 'POST', body: '{}' }), env(v));
    assert.equal(res.status, 503);
    assert.match(await res.text(), /not connected/);
  }
  assert.equal(seen, null);
});

await test('an unreachable tunnel gives a helpful 502', async () => {
  globalThis.fetch = async () => { throw new Error('connection refused'); };
  const res = await worker.fetch(new Request('https://w.dev/mcp', { method: 'POST', body: '{}' }), env('https://a.trycloudflare.com'));
  assert.equal(res.status, 502);
  assert.match(await res.text(), /restart/);
});

globalThis.fetch = realFetch;
process.exit(failures ? 1 : 0);
