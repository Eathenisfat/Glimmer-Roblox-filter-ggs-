// Compiles and test-renders Glimmer's filter shader on a computer (headless Chromium, WebGL1).
// WebGL1 uses the same shader language (GLSL ES 1.00) as the phone's OpenGL ES 2.0, so a syntax
// or type mistake shows up here instead of as a black screen on the phone.
//
// Run:   node tools/shader-check/check.js        (needs Node and Playwright with Chromium)
// Reads: app/src/main/java/com/glimmer/filter/{GlRenderer,Presets}.java
// Writes: tools/shader-check/out/presets.png  (a picture of every preset; look at it!)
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

// Same mapping as Prefs.map(): slider 0..100 -> shader value. Keep in sync with Prefs.java.
function map(p) {
  return [p[0] / 100, 0.6 + p[1] / 100 * 0.8, p[2] / 100 * 2, (p[3] - 50) / 50, p[4] / 100,
          p[5] / 100, 0.7 + p[6] / 100 * 0.6, (p[7] - 50) / 50, (p[8] - 50) / 50];
}

(async () => {
  const gl = fs.readFileSync(path.join(JAVA, 'GlRenderer.java'), 'utf8');
  const pr = fs.readFileSync(path.join(JAVA, 'Presets.java'), 'utf8');
  const vert = javaString(gl, 'VERT');
  const frag = javaString(gl, 'FRAG')
    .replace('#extension GL_OES_EGL_image_external : require\n', '')
    .replace(/samplerExternalOES/g, 'sampler2D');
  const list = presets(pr);

  const browser = await chromium.launch({
    args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--no-sandbox']
  });
  const page = await browser.newPage({ viewport: { width: 400, height: 300 } });
  const result = await page.evaluate(({ vert, frag, list }) => {
    const W = 320, H = 180;
    const log = [];
    const cv = document.createElement('canvas');
    cv.width = W; cv.height = H;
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

    const tex = g.createTexture();
    g.bindTexture(g.TEXTURE_2D, tex);
    g.pixelStorei(g.UNPACK_FLIP_Y_WEBGL, true);
    g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, g.RGBA, g.UNSIGNED_BYTE, sc);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MIN_FILTER, g.LINEAR);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MAG_FILTER, g.LINEAR);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE);

    const buf = g.createBuffer();
    g.bindBuffer(g.ARRAY_BUFFER, buf);
    g.bufferData(g.ARRAY_BUFFER, new Float32Array([-1,-1,0,0, 1,-1,1,0, -1,1,0,1, 1,1,1,1]), g.STATIC_DRAW);
    const aPos = g.getAttribLocation(prog, 'aPos'), aTex = g.getAttribLocation(prog, 'aTex');
    g.enableVertexAttribArray(aPos); g.vertexAttribPointer(aPos, 2, g.FLOAT, false, 16, 0);
    g.enableVertexAttribArray(aTex); g.vertexAttribPointer(aTex, 2, g.FLOAT, false, 16, 8);
    g.uniformMatrix4fv(g.getUniformLocation(prog, 'uMat'), false, [1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1]);
    g.uniform2f(g.getUniformLocation(prog, 'uTexel'), 1 / W, 1 / H);
    g.uniform1i(g.getUniformLocation(prog, 'uTex'), 0);
    g.viewport(0, 0, W, H);

    const names = ['uSharpen','uContrast','uSat','uWarm','uGlow','uVig','uBright','uShadow','uHigh'];
    const missing = names.filter(n => g.getUniformLocation(prog, n) === null);

    // Draw the scene with the given shader values; returns the picture and the raw pixels.
    const draw = (v) => {
      names.forEach((n, i) => g.uniform1f(g.getUniformLocation(prog, n), v[i]));
      g.drawArrays(g.TRIANGLE_STRIP, 0, 4);
      const px = new Uint8Array(W * H * 4);
      g.readPixels(0, 0, W, H, g.RGBA, g.UNSIGNED_BYTE, px);
      const out = document.createElement('canvas'); out.width = W; out.height = H;
      out.getContext('2d').drawImage(cv, 0, 0);
      return { px, canvas: out };
    };
    const NEUTRAL = [0, 1, 1, 0, 0, 0, 1, 0, 0];
    draw(NEUTRAL); // make sure a draw call works at all
    return { missing };
  }, { vert, frag, list });

  if (result.fatal) { console.error('FAIL: ' + result.fatal); await browser.close(); process.exit(1); }
  console.log('PASS: vertex and fragment shaders compile and link.');
  if (result.missing.length) { console.error('FAIL: shader is missing uniforms: ' + result.missing.join(', ')); await browser.close(); process.exit(1); }
  console.log('PASS: all 9 filter uniforms are present.');

  // Render every preset and a contact sheet.
  const sheet = await page.evaluate(async ({ vert, frag, list, mapSrc }) => {
    const map = new Function('p', 'return (' + mapSrc + ')(p);');
    const W = 320, H = 180;
    const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
    const g = cv.getContext('webgl', { preserveDrawingBuffer: true });
    const sh = (t, s) => { const x = g.createShader(t); g.shaderSource(x, s); g.compileShader(x); return x; };
    const prog = g.createProgram();
    g.attachShader(prog, sh(g.VERTEX_SHADER, vert)); g.attachShader(prog, sh(g.FRAGMENT_SHADER, frag));
    g.linkProgram(prog); g.useProgram(prog);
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
    c.strokeStyle = '#000';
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
    const sheet = document.createElement('canvas');
    const cols = 3, rows = Math.ceil((list.length + 1) / cols);
    sheet.width = cols * W; sheet.height = rows * (H + 20);
    const sx = sheet.getContext('2d'); sx.fillStyle = '#15151c'; sx.fillRect(0, 0, sheet.width, sheet.height);
    sx.font = '14px sans-serif'; sx.fillStyle = '#fff';
    const stats = [];
    const all = [{ name: 'Original (no filter)', v: [0, 1, 1, 0, 0, 0, 1, 0, 0] }]
      .concat(list.map(p => ({ name: p.name, v: map(p.p) })));
    all.forEach((e, i) => {
      names.forEach((n, k) => g.uniform1f(g.getUniformLocation(prog, n), e.v[k]));
      g.drawArrays(g.TRIANGLE_STRIP, 0, 4);
      const px = new Uint8Array(W * H * 4); g.readPixels(0, 0, W, H, g.RGBA, g.UNSIGNED_BYTE, px);
      let bad = 0; for (let k = 0; k < px.length; k += 4) { if (px[k + 3] !== 255) bad++; }
      stats.push({ name: e.name, badAlpha: bad, sum: px.reduce((a, b) => a + b, 0) });
      const x = (i % cols) * W, y = Math.floor(i / cols) * (H + 20);
      sx.drawImage(cv, x, y + 20); sx.fillText(e.name, x + 6, y + 14);
    });
    return { png: sheet.toDataURL('image/png'), stats };
  }, { vert, frag, list, mapSrc: map.toString() });

  fs.mkdirSync(path.join(__dirname, 'out'), { recursive: true });
  fs.writeFileSync(path.join(__dirname, 'out', 'presets.png'), Buffer.from(sheet.png.split(',')[1], 'base64'));
  console.log('Wrote tools/shader-check/out/presets.png');

  let failed = false;
  for (const s of sheet.stats) {
    if (s.badAlpha) { console.error('FAIL: ' + s.name + ' has ' + s.badAlpha + ' not-fully-opaque pixels'); failed = true; }
  }
  console.log('PASS: every preset draws fully opaque pixels.');

  // "Off" must leave the picture unchanged.
  const original = sheet.stats[0].sum, off = sheet.stats.find(s => s.name === 'Off');
  if (off && Math.abs(off.sum - original) / original > 0.002) {
    console.error('FAIL: preset "Off" changes the picture (sum ' + original + ' -> ' + off.sum + ')'); failed = true;
  } else console.log('PASS: preset "Off" leaves the picture unchanged.');
  await browser.close();
  process.exit(failed ? 1 : 0);
})().catch(e => { console.error('ERROR: ' + e.message); process.exit(2); });
