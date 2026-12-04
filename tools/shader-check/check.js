// Compiles and test-renders Glimmer's filter shader on a computer (headless Chromium, WebGL1).
// WebGL1 uses the same shader language (GLSL ES 1.00) as the phone's OpenGL ES 2.0, so a syntax
// or type mistake shows up here instead of as a black screen on the phone.
//
// Run:   node tools/shader-check/check.js        (needs Node and Playwright with Chromium)
// Reads: app/src/main/java/com/glimmer/filter/{GlRenderer,Presets,Effects}.java
// Writes: tools/shader-check/out/presets.png  (a picture of every look; look at it!)
//
// Limits: the computer's GPU emulation always uses full precision, so a "mediump" precision
// problem that only shows on a phone GPU can't be caught. The phone's external camera-style
// texture is swapped for a normal texture, exactly like the in-app preview does.
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const JAVA = path.join(__dirname, '..', '..', 'app', 'src', 'main', 'java', 'com', 'glimmer', 'filter');

function javaString(src, name) {
  const m = src.match(new RegExp('String ' + name + '\\s*=([\\s\\S]*?);\\n'));
  if (!m) throw new Error('Could not find ' + name + ' in GlRenderer.java');
  let out = '';
  for (const piece of m[1].matchAll(/"((?:[^"\\]|\\.)*)"/g)) {
    out += piece[1].replace(/\\n/g, '\n').replace(/\\"/g, '"').replace(/\\\\/g, '\\');
  }
  return out;
}

function presets(src) {
  const names = [...src.match(/PRESET_NAMES = \{([^}]*)\}/)[1].matchAll(/"([^"]+)"/g)].map(m => m[1]);
  const body = src.match(/PRESETS = \{([\s\S]*?)\};/)[1];
  const rows = [...body.matchAll(/\{([^{}]*)\}/g)].map(m => m[1].split(',').map(Number));
  return names.map((n, i) => ({ name: n, p: rows[i] }));
}

function fxDefault(src) {
  return src.match(/DEFAULT = \{([^}]*)\}/)[1].split(',').map(Number);
}

function fxUniforms(src) {
  return [...src.match(/UNIFORMS = \{([^}]*)\}/)[1].matchAll(/"([^"]+)"/g)].map(m => m[1]);
}

// Same mappings as Prefs.map() and Effects.map(). Keep in sync with the Java files.
function map(p) {
  return [p[0] / 100, 0.6 + p[1] / 100 * 0.8, p[2] / 100 * 2, (p[3] - 50) / 50, p[4] / 100,
          p[5] / 100, 0.7 + p[6] / 100 * 0.6, (p[7] - 50) / 50, (p[8] - 50) / 50];
}
function fxMap(p) {
  return [p[0] / 100, p[1] / 100, (p[2] - 50) / 50, (p[3] - 50) / 50, (p[4] - 50) / 50 * 0.3,
          (p[5] - 50) / 50 * 0.5, p[6] / 100, p[7] / 100, p[8] / 100];
}

(async () => {
  const gl = fs.readFileSync(path.join(JAVA, 'GlRenderer.java'), 'utf8');
  const pr = fs.readFileSync(path.join(JAVA, 'Presets.java'), 'utf8');
  const fxSrc = fs.readFileSync(path.join(JAVA, 'Effects.java'), 'utf8');
  const vert = javaString(gl, 'VERT');
  const frag = javaString(gl, 'FRAG')
    .replace('#extension GL_OES_EGL_image_external : require\n', '')
    .replace(/samplerExternalOES/g, 'sampler2D');
  const list = presets(pr);
  const FX0 = fxDefault(fxSrc);
  const fxNames = fxUniforms(fxSrc);

  // Every look we draw: the sliders (0..100) and the extra effects (0..100).
  const fx = (o) => FX0.map((d, i) => (o[i] !== undefined ? o[i] : d));
  const NEUTRAL_SLIDERS = list[0].p; // "Off"
  const looks = [{ name: 'Original (no filter)', raw: true }]
    .concat(list.map(p => ({ name: p.name, s: p.p, f: FX0 })))
    .concat([
      { name: 'Ground gloss 70', s: NEUTRAL_SLIDERS, f: fx({ 0: 70 }) },
      { name: 'Horror: tint+haze+grain', s: [20, 62, 35, 40, 0, 35, 40, 38, 45], f: fx({ 2: 30, 3: 40, 4: 40, 6: 25, 7: 30 }) },
      { name: 'Glow wide + fringe', s: [30, 55, 60, 55, 50, 0, 50, 50, 50], f: fx({ 5: 85, 8: 40 }) },
      { name: 'Everything on', s: list[1].p, f: fx({ 0: 60, 2: 70, 3: 65, 4: 60, 5: 70, 6: 20, 7: 20, 8: 30 }) }
    ]).map(l => l.raw ? { name: l.name, s: NEUTRAL_SLIDERS, f: FX0 } : l);

  const browser = await chromium.launch({
    args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--no-sandbox']
  });
  const page = await browser.newPage({ viewport: { width: 400, height: 300 } });
  const out = await page.evaluate(({ vert, frag, looks, fxNames, mapSrc, fxMapSrc }) => {
    const map = new Function('p', 'return (' + mapSrc + ')(p);');
    const fxMap = new Function('p', 'return (' + fxMapSrc + ')(p);');
    const W = 320, H = 180;
    const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
    const g = cv.getContext('webgl', { preserveDrawingBuffer: true });
    if (!g) return { fatal: 'WebGL is not available in this browser' };
    const sh = (type, src) => {
      const s = g.createShader(type);
      g.shaderSource(s, src); g.compileShader(s);
      if (!g.getShaderParameter(s, g.COMPILE_STATUS)) throw new Error(g.getShaderInfoLog(s));
      return s;
    };
    let prog;
    try {
      prog = g.createProgram();
      g.attachShader(prog, sh(g.VERTEX_SHADER, vert));
      g.attachShader(prog, sh(g.FRAGMENT_SHADER, frag));
      g.linkProgram(prog);
      if (!g.getProgramParameter(prog, g.LINK_STATUS)) throw new Error(g.getProgramInfoLog(prog));
    } catch (e) { return { fatal: 'Shader error: ' + e.message }; }
    g.useProgram(prog);

    // Test scene: sky gradient, colored blocks, hard edges, a dark corner and bright spots.
    const sc = document.createElement('canvas'); sc.width = W; sc.height = H;
    const c = sc.getContext('2d');
    const grad = c.createLinearGradient(0, 0, 0, H);
    grad.addColorStop(0, '#7fb8e8'); grad.addColorStop(0.6, '#cde6f5'); grad.addColorStop(1, '#5ba84a');
    c.fillStyle = grad; c.fillRect(0, 0, W, H);
    ['#d95d4e', '#4e8ad9', '#e6b84a', '#8e6bc9'].forEach((col, i) => { c.fillStyle = col; c.fillRect(20 + i * 70, 90, 55, 50); });
    c.fillStyle = '#222'; c.fillRect(0, 150, W, 30);
    c.fillStyle = '#fff'; c.fillRect(250, 20, 40, 40);
    c.fillStyle = '#ff4ddb'; c.fillRect(200, 60, 12, 12);
    c.fillStyle = '#4dffe3'; c.fillRect(220, 60, 12, 12);
    c.strokeStyle = '#000'; c.lineWidth = 1;
    for (let x = 0; x < W; x += 8) { c.beginPath(); c.moveTo(x, 150); c.lineTo(x, 170); c.stroke(); }

    const tex = g.createTexture(); g.bindTexture(g.TEXTURE_2D, tex);
    g.pixelStorei(g.UNPACK_FLIP_Y_WEBGL, true);
    g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, sc);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MIN_FILTER, g.LINEAR); g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MAG_FILTER, g.LINEAR);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE); g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE);
    const buf = g.createBuffer(); g.bindBuffer(g.ARRAY_BUFFER, buf);
    g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1,-1,0,0, 1,-1,1,0, -1,1,0,1, 1,1,1,1]), g.STATIC_DRAW);
    const aPos = g.getAttribLocation(prog, 'aPos'), aTex = g.getAttribLocation(prog, 'aTex');
    g.enableVertexAttribArray(aPos); g.vertexAttribPointer(aPos, 2, g.FLOAT, false, 16, 0);
    g.enableVertexAttribArray(aTex); g.vertexAttribPointer(aTex, 2, g.FLOAT, false, 16, 8);
    g.uniformMatrix4fv(g.getUniformLocation(prog, 'uMat'), false, [1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1]);
    g.uniform2f(g.getUniformLocation(prog, 'uTexel'), 1 / W, 1 / H);
    g.uniform1i(g.getUniformLocation(prog, 'uTex'), 0);
    g.viewport(0, 0, W, H);

    const names = ['uSharpen','uContrast','uSat','uWarm','uGlow','uVig','uBright','uShadow','uHigh'];
    const missing = names.concat(fxNames, ['uTime']).filter(n => g.getUniformLocation(prog, n) === null);

    const draw = (s, f) => {
      const v = map(s), x = fxMap(f);
      names.forEach((n, i) => g.uniform1f(g.getUniformLocation(prog, n), v[i]));
      fxNames.forEach((n, i) => g.uniform1f(g.getUniformLocation(prog, n), x[i]));
      g.uniform1f(g.getUniformLocation(prog, 'uTime'), 0);
      g.drawArrays(g.TRIANGLE_STRIP, 0, 4);
      const px = new Uint8Array(W * H * 4); g.readPixels(0, 0, W, H, g.RGBA, g.UNSIGNED_BYTE, px);
      return px;
    };
    // Sum of channel values in rows [y0, y1) counted from the bottom (readPixels order).
    const rowSum = (px, y0, y1) => { let s = 0; for (let y = y0; y < y1; y++) for (let x = 0; x < W * 4; x++) s += px[y * W * 4 + x]; return s; };

    const sheet = document.createElement('canvas');
    const cols = 3, rows = Math.ceil(looks.length / cols);
    sheet.width = cols * W; sheet.height = rows * (H + 20);
    const sx = sheet.getContext('2d'); sx.fillStyle = '#15151c'; sx.fillRect(0, 0, sheet.width, sheet.height);
    sx.font = '14px sans-serif'; sx.fillStyle = '#fff';
    const stats = [];
    looks.forEach((l, i) => {
      const px = draw(l.s, l.f);
      let bad = 0; for (let k = 3; k < px.length; k += 4) if (px[k] !== 255) bad++;
      stats.push({ name: l.name, bad, sum: rowSum(px, 0, H), low: rowSum(px, 0, Math.floor(H * 0.4)), high: rowSum(px, Math.ceil(H * 0.55), H) });
      const x = (i % cols) * W, y = Math.floor(i / cols) * (H + 20);
      sx.drawImage(cv, x, y + 20); sx.fillText(l.name, x + 6, y + 14);
    });
    return { missing, stats, png: sheet.toDataURL('image/png') };
  }, { vert, frag, looks, fxNames, mapSrc: map.toString(), fxMapSrc: fxMap.toString() });

  if (out.fatal) { console.error('FAIL: ' + out.fatal); await browser.close(); process.exit(1); }
  let failed = false;
  const check = (ok, pass, fail) => { if (ok) console.log('PASS: ' + pass); else { console.error('FAIL: ' + fail); failed = true; } };

  console.log('PASS: vertex and fragment shaders compile and link.');
  check(out.missing.length === 0, 'all filter, extra-effect and time uniforms are present.', 'shader is missing uniforms: ' + out.missing.join(', '));

  fs.mkdirSync(path.join(__dirname, 'out'), { recursive: true });
  fs.writeFileSync(path.join(__dirname, 'out', 'presets.png'), Buffer.from(out.png.split(',')[1], 'base64'));
  console.log('Wrote tools/shader-check/out/presets.png');

  const bad = out.stats.filter(s => s.bad);
  check(bad.length === 0, 'every look draws fully opaque pixels.', bad.map(s => s.name + ' has ' + s.bad + ' see-through pixels').join('; '));

  const byName = n => out.stats.find(s => s.name === n);
  const orig = byName('Original (no filter)'), off = byName('Off');
  check(Math.abs(off.sum - orig.sum) / orig.sum < 0.002, 'preset "Off" (and every extra effect off) leaves the picture unchanged.',
    'preset "Off" changes the picture (' + orig.sum + ' -> ' + off.sum + ')');

  // Ground gloss must brighten the ground (low rows) and leave everything above the horizon alone.
  const gloss = byName('Ground gloss 70');
  check((gloss.low - off.low) / off.low > 0.01, 'ground gloss changes the ground area.', 'ground gloss did not change the area below the horizon');
  check(Math.abs(gloss.high - off.high) / off.high < 0.001, 'ground gloss leaves the area above the horizon unchanged.', 'ground gloss changed the area above the horizon');

  await browser.close();
  process.exit(failed ? 1 : 0);
})().catch(e => { console.error('ERROR: ' + e.message); process.exit(2); });
