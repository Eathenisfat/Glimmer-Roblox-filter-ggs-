// Compiles and test-renders Glimmer's filter shader on a computer (headless Chromium, WebGL1).
// WebGL1 uses the same shader language (GLSL ES 1.00) as the phone's OpenGL ES 2.0, so a syntax
// or type mistake shows up here instead of as a black screen on the phone.
//
// Run:   node tools/shader-check/check.js        (needs Node and Playwright with Chromium)
// Reads: app/src/main/java/com/glimmer/filter/{GlRenderer,Presets,Effects}.java, and compiles LutBuilder + ColorBlind
//        (pure Java) with javac to get the real color-look images and color-blind matrices.
// Writes: tools/shader-check/out/presets.png  (a picture of every look; look at it!)
//
// Limits: the computer's GPU emulation always uses full precision, so a "mediump" precision
// problem that only shows on a phone GPU can't be caught. The phone's external camera-style
// texture is swapped for a normal texture, exactly like the in-app preview does.
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');
const { execFileSync } = require('child_process');
const os = require('os');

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

// Compiles the pure Java classes and returns the app's real color-look images and color-blind matrices.
function javaData() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'glimmer-dump-'));
  try {
    try {
      execFileSync('javac', ['-d', dir, path.join(JAVA, 'LutBuilder.java'), path.join(JAVA, 'ColorBlind.java'),
        path.join(__dirname, 'Dump.java')], { stdio: 'pipe' });
    } catch (e) {
      throw new Error('this check needs a JDK (javac) to build the real color looks: ' + (e.code === 'ENOENT' ? 'javac was not found' : String(e.stderr || e.message)));
    }
    return JSON.parse(execFileSync('java', ['-cp', dir, 'com.glimmer.filter.Dump'], { encoding: 'utf8' }));
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
}

(async () => {
  const jd = javaData();
  const gl = fs.readFileSync(path.join(JAVA, 'GlRenderer.java'), 'utf8');
  const pr = fs.readFileSync(path.join(JAVA, 'Presets.java'), 'utf8');
  const fxSrc = fs.readFileSync(path.join(JAVA, 'Effects.java'), 'utf8');
  const vert = javaString(gl, 'VERT');
  const EXT = '#extension GL_OES_EGL_image_external : require\n';
  const fragApp = javaString(gl, 'FRAG');
  // Same as the app: the Smart variant is the same source with "#define SMART" after the #extension line.
  const frag = fragApp.replace(EXT, '').replace(/samplerExternalOES/g, 'sampler2D');
  const fragSmart = fragApp.replace(EXT, EXT + '#define SMART\n').replace(EXT, '').replace(/samplerExternalOES/g, 'sampler2D');
  const probeFrag = javaString(gl, 'PROBE_FRAG').replace(EXT, '').replace(/samplerExternalOES/g, 'sampler2D');
  const list = presets(pr);
  const FX0 = fxDefault(fxSrc);
  const fxNames = fxUniforms(fxSrc);

  // Every look we draw: the sliders (0..100) and the extra effects (0..100).
  const fx = (o) => FX0.map((d, i) => (o[i] !== undefined ? o[i] : d));
  const NEUTRAL_SLIDERS = list[0].p; // "Off"
  const SM0 = { local: 0, fxaa: 0, vis: 0, lut: 0, cb: 0, look: 0, mode: 0 };
  const sm = (o) => Object.assign({}, SM0, o);
  // v1.0 "Sharpen less while moving" scales uSharpen on the CPU: only the sharpen value differs.
  const CRISP = list.find(p => p.name === 'Crisp').p;
  const sharpOnly = (amt) => NEUTRAL_SLIDERS.map((v, i) => (i === 0 ? amt : v));
  const looks = [{ name: 'Original (no filter)', raw: true }, { name: 'Plain program: Off', legacy: true }]
    .concat(list.map(p => ({ name: p.name, s: p.p, f: FX0 })))
    .concat([
      { name: 'Ground gloss 70', s: NEUTRAL_SLIDERS, f: fx({ 0: 70 }) },
      { name: 'Horror: tint+haze+grain', s: [20, 62, 35, 40, 0, 35, 40, 38, 45], f: fx({ 2: 30, 3: 40, 4: 40, 6: 25, 7: 30 }) },
      { name: 'Glow wide + fringe', s: [30, 55, 60, 55, 50, 0, 50, 50, 50], f: fx({ 5: 85, 8: 40 }) },
      { name: 'Everything on', s: list[1].p, f: fx({ 0: 60, 2: 70, 3: 65, 4: 60, 5: 70, 6: 20, 7: 20, 8: 30 }) },
      // Smart picture (sliders and extra effects neutral, so only the new step shows)
      { name: 'Lift dark areas 70', sm: sm({ local: 0.7 }) },
      { name: 'Lift dark areas 100', sm: sm({ local: 1 }) },
      { name: 'Smooth jagged edges', sm: sm({ fxaa: 1 }) },
      { name: 'Visibility boost 100', sm: sm({ vis: 1 }) },
      { name: 'Color look: identity (Off)', sm: sm({ lut: 1, look: 0 }) },
      { name: 'Color look: Teal and orange', sm: sm({ lut: 1, look: 1 }) },
      { name: 'Color look: Faded film', sm: sm({ lut: 1, look: 2 }) },
      { name: 'Color look: Warm vintage', sm: sm({ lut: 1, look: 3 }) },
      { name: 'Color look: Cool night', sm: sm({ lut: 1, look: 4 }) },
      { name: 'Color look: Teal and orange 35%', sm: sm({ lut: 0.35, look: 1 }) },
      { name: 'Color-blind: identity matrix', sm: sm({ cb: 1, mode: 0 }) },
      { name: 'Color-blind: Protanopia', sm: sm({ cb: 1, mode: 1 }) },
      { name: 'Color-blind: Deuteranopia', sm: sm({ cb: 1, mode: 2 }) },
      { name: 'Color-blind: Tritanopia', sm: sm({ cb: 1, mode: 3 }) },
      { name: 'Black LUT but strength 0', sm: sm({ lut: 0, look: 1, blackLut: true }) },
      { name: 'Smart: all on', s: list[0].p, sm: sm({ local: 0.5, fxaa: 1, vis: 0.5, lut: 0.7, look: 1, cb: 1, mode: 2 }) },
      { name: 'Sharpen: Crisp amount', s: sharpOnly(CRISP[0]) },
      { name: 'Sharpen scaled for motion (35%)', s: sharpOnly(0.35 * CRISP[0]) },
      { name: 'Plain program: Sharpen Crisp', s: sharpOnly(CRISP[0]), plain: true },
      { name: 'Plain program: Sharpen scaled for motion (35%)', s: sharpOnly(0.35 * CRISP[0]), plain: true }
    ]).map(l => {
      if (l.raw || l.legacy) return { name: l.name, s: NEUTRAL_SLIDERS, f: FX0, sm: SM0, legacy: !!l.legacy };
      return { name: l.name, s: l.s || NEUTRAL_SLIDERS, f: l.f || FX0, sm: l.sm || SM0, legacy: !!l.plain };
    });

  const browser = await chromium.launch({
    args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--no-sandbox']
  });
  const page = await browser.newPage({ viewport: { width: 400, height: 300 } });
  const out = await page.evaluate(({ vert, frag, fragSmart, probeFrag, looks, fxNames, mapSrc, fxMapSrc, jd }) => {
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
    const build = (src) => {
      const pr = g.createProgram();
      g.attachShader(pr, sh(g.VERTEX_SHADER, vert));
      g.attachShader(pr, sh(g.FRAGMENT_SHADER, src));
      g.linkProgram(pr);
      if (!g.getProgramParameter(pr, g.LINK_STATUS)) throw new Error(g.getProgramInfoLog(pr));
      return pr;
    };
    let progL, prog, progP;
    try {
      progL = build(frag);          // plain program (exactly the v0.5.0 picture)
      prog = build(fragSmart);      // Smart picture variant
      progP = build(probeFrag);     // scene probe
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
    // For the new checks: a hard, un-smoothed diagonal (stair-steps), a grey patch and a green square.
    c.fillStyle = '#101010';
    for (let y = 0; y < 50; y++) c.fillRect(10, 10 + y, y + 1, 1);
    c.fillStyle = '#808080'; c.fillRect(295, 95, 20, 20);
    c.fillStyle = '#22cc44'; c.fillRect(150, 20, 24, 24);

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
    const IDM = [1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1];
    for (const pr of [progL, prog]) {
      g.useProgram(pr);
      g.uniformMatrix4fv(g.getUniformLocation(pr, 'uMat'), false, IDM);
      g.uniform2f(g.getUniformLocation(pr, 'uTexel'), 1 / W, 1 / H);
      g.uniform1i(g.getUniformLocation(pr, 'uTex'), 0);
      g.uniform1i(g.getUniformLocation(pr, 'uMap'), 1);
      g.uniform1i(g.getUniformLocation(pr, 'uLut'), 2);
    }
    g.useProgram(prog);
    g.viewport(0, 0, W, H);

    // Brightness map (32 x 18, row 0 = bottom) like the app builds from its scene probe, and the color-look image.
    g.pixelStorei(g.UNPACK_FLIP_Y_WEBGL, false);
    g.pixelStorei(g.UNPACK_ALIGNMENT, 1);
    const small = document.createElement('canvas'); small.width = 32; small.height = 18;
    const smc = small.getContext('2d'); smc.imageSmoothingQuality = 'high'; smc.drawImage(sc, 0, 0, 32, 18);
    const sd = smc.getImageData(0, 0, 32, 18).data, mapBytes = new Uint8Array(32 * 18);
    const rawMap = new Float32Array(32 * 18);
    for (let r = 0; r < 18; r++) for (let x = 0; x < 32; x++) {
      const i = ((17 - r) * 32 + x) * 4;
      rawMap[r * 32 + x] = 0.2126 * sd[i] + 0.7152 * sd[i + 1] + 0.0722 * sd[i + 2];
    }
    // Same 3 x 3 darkest-neighbour filter as LocalMap.toBytes() (a dark patch keeps its own edge dark).
    for (let r = 0; r < 18; r++) for (let x = 0; x < 32; x++) {
      let mn = 255;
      for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++)
        mn = Math.min(mn, rawMap[Math.max(0, Math.min(17, r + dy)) * 32 + Math.max(0, Math.min(31, x + dx))]);
      mapBytes[r * 32 + x] = Math.round(mn);
    }
    const mapTex = g.createTexture(); g.activeTexture(g.TEXTURE1); g.bindTexture(g.TEXTURE_2D, mapTex);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MIN_FILTER, g.LINEAR); g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MAG_FILTER, g.LINEAR);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE); g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE);
    g.texImage2D(g.TEXTURE_2D, 0, g.LUMINANCE, 32, 18, 0, g.LUMINANCE, g.UNSIGNED_BYTE, mapBytes);
    const lutTex = g.createTexture(); g.activeTexture(g.TEXTURE2); g.bindTexture(g.TEXTURE_2D, lutTex);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MIN_FILTER, g.LINEAR); g.texParameteri(g.TEXTURE_2D, g.TEXTURE_MAG_FILTER, g.LINEAR);
    g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_S, g.CLAMP_TO_EDGE); g.texParameteri(g.TEXTURE_2D, g.TEXTURE_WRAP_T, g.CLAMP_TO_EDGE);
    const lutBytes = jd.luts.map(b => Uint8Array.from(atob(b), ch => ch.charCodeAt(0)));
    let lutLoaded = '';
    const setLut = (key, bytes) => {
      if (lutLoaded === key) return;
      g.activeTexture(g.TEXTURE2); g.bindTexture(g.TEXTURE_2D, lutTex);
      g.texImage2D(g.TEXTURE_2D, 0, g.RGBA, 256, 16, 0, g.RGBA, g.UNSIGNED_BYTE, bytes);
      lutLoaded = key;
    };
    g.activeTexture(g.TEXTURE0);

    const names = ['uSharpen','uContrast','uSat','uWarm','uGlow','uVig','uBright','uShadow','uHigh'];
    const smartNames = ['uLocal','uFxaa','uVis','uLutAmt','uCbOn','uCb','uMap','uLut'];
    const missing = names.concat(fxNames, smartNames, ['uTime']).filter(n => g.getUniformLocation(prog, n) === null);

    const draw = (s, f, m) => {
      const P = m && m.legacy ? progL : prog;
      g.useProgram(P);
      m = m || { local: 0, fxaa: 0, vis: 0, lut: 0, cb: 0, look: 0, mode: 0 };
      g.uniform1f(g.getUniformLocation(P, 'uLocal'), m.local);
      g.uniform1f(g.getUniformLocation(P, 'uFxaa'), m.fxaa);
      g.uniform1f(g.getUniformLocation(P, 'uVis'), m.vis);
      g.uniform1f(g.getUniformLocation(P, 'uLutAmt'), m.lut);
      g.uniform1f(g.getUniformLocation(P, 'uCbOn'), m.cb);
      g.uniformMatrix3fv(g.getUniformLocation(P, 'uCb'), false, new Float32Array(jd.cb[m.mode]));
      if (m.blackLut) setLut('black', new Uint8Array(256 * 16 * 4)); else setLut('look' + m.look, lutBytes[m.look]);
      const v = map(s), x = fxMap(f);
      names.forEach((n, i) => g.uniform1f(g.getUniformLocation(P, n), v[i]));
      fxNames.forEach((n, i) => g.uniform1f(g.getUniformLocation(P, n), x[i]));
      g.uniform1f(g.getUniformLocation(P, 'uTime'), 0);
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
    const store = {};
    looks.forEach((l, i) => {
      const px = draw(l.s, l.f, Object.assign({}, l.sm, { legacy: l.legacy }));
      store[l.name] = px;
      let bad = 0; for (let k = 3; k < px.length; k += 4) if (px[k] !== 255) bad++;
      stats.push({ name: l.name, bad, sum: rowSum(px, 0, H), low: rowSum(px, 0, Math.floor(H * 0.4)), high: rowSum(px, Math.ceil(H * 0.55), H) });
      const x = (i % cols) * W, y = Math.floor(i / cols) * (H + 20);
      sx.drawImage(cv, x, y + 20); sx.fillText(l.name, x + 6, y + 14);
    });

    // ---- Smart picture measurements (regions use readPixels rows: row 0 = bottom of the picture) ----
    const P = n => store[n];
    const mean = (px, x0, y0, x1, y1) => { let s = 0, k = 0; for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) { const i = (y * W + x) * 4; s += px[i] + px[i + 1] + px[i + 2]; k += 3; } return s / k; };
    const lumaAt = (px, x, y) => { const i = (y * W + x) * 4; return 0.2126 * px[i] + 0.7152 * px[i + 1] + 0.0722 * px[i + 2]; };
    const meanAbs = (a, b, x0, y0, x1, y1) => { let s = 0, k = 0; for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) { const i = (y * W + x) * 4; for (let c = 0; c < 3; c++) { s += Math.abs(a[i + c] - b[i + c]); k++; } } return s / k; };
    const maxAbs = (a, b, x0, y0, x1, y1) => { let m = 0; for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) { const i = (y * W + x) * 4; for (let c = 0; c < 3; c++) m = Math.max(m, Math.abs(a[i + c] - b[i + c])); } return m; };
    const mid = (px, x0, y0, x1, y1) => { let k = 0; for (let y = y0; y < y1; y++) for (let x = x0; x < x1; x++) { const l = lumaAt(px, x, y); if (l > 45 && l < 150) k++; } return k; };
    const off = P('Off');
    const DARK = [0, 0, W, 8];                 // flat #222 strip at the bottom
    const WHITE = [256, 125, 284, 155];        // inside the white square
    const SKY = [100, 150, 140, 165];          // smooth sky gradient, no objects
    const DIAG = [8, 118, 64, 172];            // the stair-step diagonal
    const RING = [244, 118, 296, 166];         // around the white square (sky next to white)
    const GREY = [298, H - 112, 312, H - 98];  // grey patch
    const RED = [24, H - 135, 70, H - 95], GREEN = [152, H - 42, 172, H - 22], BLUE = [160, H - 135, 205, H - 95];
    const m = {};
    m.plainOff = maxAbs(P('Plain program: Off'), P('Original (no filter)'), 0, 0, W, H);
    const NEAR = [44, H - 52, 48, H - 48], DEEP = [12, H - 52, 17, H - 48];   // inside the dark triangle
    m.haloRim = mean(P('Lift dark areas 100'), ...DEEP) - mean(P('Lift dark areas 100'), ...NEAR);
    m.localDarkLift = mean(P('Lift dark areas 70'), ...DARK) - mean(off, ...DARK);
    m.localWhiteLift = mean(P('Lift dark areas 70'), ...WHITE) - mean(off, ...WHITE);
    m.localSkyLift = mean(P('Lift dark areas 70'), ...SKY) - mean(off, ...SKY);
    m.local100DarkLift = mean(P('Lift dark areas 100'), ...DARK) - mean(off, ...DARK);
    m.fxaaMid = [mid(off, ...DIAG), mid(P('Smooth jagged edges'), ...DIAG)];
    m.fxaaFlat = maxAbs(P('Smooth jagged edges'), off, ...DARK);
    m.fxaaFlatWhite = maxAbs(P('Smooth jagged edges'), off, ...WHITE);
    m.fxaaDiag = meanAbs(P('Smooth jagged edges'), off, ...DIAG);
    m.visRing = mean(off, ...RING) - mean(P('Visibility boost 100'), ...RING);
    m.visFlatDark = maxAbs(P('Visibility boost 100'), off, ...DARK);
    m.visFlatWhite = maxAbs(P('Visibility boost 100'), off, ...WHITE);
    m.visSky = meanAbs(P('Visibility boost 100'), off, ...SKY);
    m.lutIdentity = meanAbs(P('Color look: identity (Off)'), off, 0, 0, W, H);
    m.lutBlack0 = maxAbs(P('Black LUT but strength 0'), off, 0, 0, W, H);
    m.lutLooks = [1, 2, 3, 4].map(i => meanAbs(P(['', 'Color look: Teal and orange', 'Color look: Faded film', 'Color look: Warm vintage', 'Color look: Cool night'][i]), off, 0, 0, W, H));
    const lk = ['Color look: Teal and orange', 'Color look: Faded film', 'Color look: Warm vintage', 'Color look: Cool night'];
    m.lutPairs = []; for (let a = 0; a < 4; a++) for (let b = a + 1; b < 4; b++) m.lutPairs.push(meanAbs(P(lk[a]), P(lk[b]), 0, 0, W, H));
    m.lutHalf = meanAbs(P('Color look: Teal and orange 35%'), off, 0, 0, W, H) / m.lutLooks[0];
    m.cbIdentity = maxAbs(P('Color-blind: identity matrix'), off, 0, 0, W, H);
    const cbN = ['Color-blind: Protanopia', 'Color-blind: Deuteranopia', 'Color-blind: Tritanopia'];
    m.cbGrey = cbN.map(n => maxAbs(P(n), off, ...GREY));
    m.cbDark = cbN.map(n => maxAbs(P(n), off, ...DARK));
    m.cbRed = cbN.map(n => meanAbs(P(n), off, ...RED));
    m.cbGreen = cbN.map(n => meanAbs(P(n), off, ...GREEN));
    m.cbBlue = cbN.map(n => meanAbs(P(n), off, ...BLUE));
    m.allOnVsOff = meanAbs(P('Smart: all on'), off, 0, 0, W, H);
    // Sharpen less while moving: 35% of Crisp's sharpening, in both programs.
    const plainOff = P('Plain program: Off');
    m.sharpFull = meanAbs(P('Sharpen: Crisp amount'), off, 0, 0, W, H);
    m.sharpScaled = meanAbs(P('Sharpen scaled for motion (35%)'), off, 0, 0, W, H);
    m.sharpFullPlain = meanAbs(P('Plain program: Sharpen Crisp'), plainOff, 0, 0, W, H);
    m.sharpScaledPlain = meanAbs(P('Plain program: Sharpen scaled for motion (35%)'), plainOff, 0, 0, W, H);
    // Probe: draw the scene into 32 x 18 and compare its average with the scene's average.
    g.useProgram(progP); g.viewport(0, 0, 32, 18);
    g.uniform1i(g.getUniformLocation(progP, 'uTex'), 0);
    g.uniformMatrix4fv(g.getUniformLocation(progP, 'uProbeMat'), false, IDM);
    g.uniform2f(g.getUniformLocation(progP, 'uCell'), 1 / 32, 1 / 18);
    const pa = g.getAttribLocation(progP, 'aPos'), pt = g.getAttribLocation(progP, 'aTex');
    g.enableVertexAttribArray(pa); g.vertexAttribPointer(pa, 2, g.FLOAT, false, 16, 0);
    g.enableVertexAttribArray(pt); g.vertexAttribPointer(pt, 2, g.FLOAT, false, 16, 8);
    g.drawArrays(g.TRIANGLE_STRIP, 0, 4);
    const pp = new Uint8Array(32 * 18 * 4); g.readPixels(0, 0, 32, 18, g.RGBA, g.UNSIGNED_BYTE, pp);
    let ps = 0; for (let i = 0; i < pp.length; i += 4) ps += pp[i] + pp[i + 1] + pp[i + 2];
    m.probeMean = ps / (32 * 18 * 3); m.sceneMean = mean(off, 0, 0, W, H);
    return { missing, stats, metrics: m, png: sheet.toDataURL('image/png') };
  }, { vert, frag, fragSmart, probeFrag, looks, fxNames, mapSrc: map.toString(), fxMapSrc: fxMap.toString(), jd });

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

  // ---- Smart picture: each new effect must do nothing when off and the right thing when on ----
  const m = out.metrics, f1 = x => x.toFixed(2);
  check(m.lutBlack0 === 0, 'color look with strength 0 never samples its image (even a black one changes nothing).',
    'color look at strength 0 changed the picture by ' + m.lutBlack0 + ' (an unbound/black image could show)');
  check(m.cbIdentity <= 1, 'color-blind matrix at identity leaves the picture unchanged.', 'identity color-blind matrix changed the picture by ' + m.cbIdentity);
  check(m.lutIdentity < 0.6, 'color look "Off" (the identity image) leaves the picture unchanged (avg diff ' + f1(m.lutIdentity) + ').',
    'color look "Off" changes the picture (avg diff ' + f1(m.lutIdentity) + ')');
  check(m.lutLooks.every(d => d > 3), 'every color look visibly changes the picture (avg diff ' + m.lutLooks.map(f1).join(', ') + ').',
    'a color look barely changes the picture: ' + m.lutLooks.map(f1).join(', '));
  check(m.lutPairs.every(d => d > 2), 'the four color looks differ from each other (min diff ' + f1(Math.min(...m.lutPairs)) + ').',
    'two color looks are almost the same: ' + m.lutPairs.map(f1).join(', '));
  check(m.lutHalf > 0.25 && m.lutHalf < 0.45, 'color look strength fades smoothly (35% gives ' + f1(m.lutHalf * 100) + '% of the change).',
    'color look strength is not a smooth mix: 35% gave ' + f1(m.lutHalf * 100) + '% of the change');

  check(m.fxaaFlat === 0 && m.fxaaFlatWhite === 0, 'edge smoothing leaves flat areas exactly unchanged.',
    'edge smoothing changed a flat area (' + m.fxaaFlat + ', ' + m.fxaaFlatWhite + ')');
  check(m.fxaaMid[1] > m.fxaaMid[0] * 1.3 + 8, 'edge smoothing softens the hard diagonal edge (in-between pixels ' + m.fxaaMid[0] + ' -> ' + m.fxaaMid[1] + ').',
    'edge smoothing did not soften the diagonal edge (' + m.fxaaMid[0] + ' -> ' + m.fxaaMid[1] + ' in-between pixels)');

  check(m.visFlatDark === 0 && m.visFlatWhite === 0 && m.visSky < 0.5, 'visibility boost leaves flat areas and smooth sky unchanged.',
    'visibility boost changed flat areas (' + m.visFlatDark + ', ' + m.visFlatWhite + ', sky ' + f1(m.visSky) + ')');
  check(m.visRing > 3, 'visibility boost darkens the edges around objects (ring ' + f1(m.visRing) + ' levels darker).',
    'visibility boost did not darken the edge ring (' + f1(m.visRing) + ')');

  check(m.localDarkLift > 15 && m.localWhiteLift < 0.5 && m.localDarkLift > m.localWhiteLift * 20 && Math.abs(m.localSkyLift) < 2,
    'lift dark areas brightens the dark strip (+' + f1(m.localDarkLift) + ') far more than the white square (' + f1(m.localWhiteLift) + ') or the sky (' + f1(m.localSkyLift) + ').',
    'lift dark areas: dark ' + f1(m.localDarkLift) + ', white ' + f1(m.localWhiteLift) + ', sky ' + f1(m.localSkyLift));
  check(m.local100DarkLift > m.localDarkLift, 'lift dark areas gets stronger with the slider.', 'lift dark areas strength has no effect');

  check(m.cbGrey.every(d => d <= 1) && m.cbDark.every(d => d <= 1), 'color-blind help keeps a grey patch and the dark grey strip grey (max diff ' + Math.max(...m.cbGrey, ...m.cbDark) + ').',
    'color-blind help changed a grey: ' + m.cbGrey.concat(m.cbDark).join(', '));
  check(m.cbRed[0] > 3 && m.cbRed[1] > 3 && m.cbGreen[0] > 2 && m.cbGreen[1] > 2,
    'color-blind help (protanopia, deuteranopia) changes the red block (' + m.cbRed.slice(0, 2).map(f1).join(', ') + ') and the green square (' + m.cbGreen.slice(0, 2).map(f1).join(', ') + ').',
    'protan/deutan did not change red/green enough: red ' + m.cbRed.map(f1).join(', ') + ' green ' + m.cbGreen.map(f1).join(', '));
  check(m.cbBlue[2] > 3, 'color-blind help (tritanopia) changes the blue block (' + f1(m.cbBlue[2]) + ').', 'tritanopia did not change blue (' + f1(m.cbBlue[2]) + ')');
  check(m.allOnVsOff > 2, 'all smart picture effects together draw a changed picture.', 'all smart effects together did nothing');

  check(m.sharpScaled > 0 && m.sharpScaled < m.sharpFull && m.sharpScaledPlain > 0 && m.sharpScaledPlain < m.sharpFullPlain,
    'sharpen scaled for motion (35%) still sharpens, but less than full (smart ' + f1(m.sharpScaled) + ' < ' + f1(m.sharpFull)
      + ', plain ' + f1(m.sharpScaledPlain) + ' < ' + f1(m.sharpFullPlain) + ').',
    'sharpen scaled for motion is wrong: smart ' + f1(m.sharpScaled) + ' vs ' + f1(m.sharpFull) + ', plain '
      + f1(m.sharpScaledPlain) + ' vs ' + f1(m.sharpFullPlain));
  check(m.plainOff === 0, 'plain (v0.5.0) shader variant compiles and gives the identical picture with everything off.',
    'plain shader variant changes the picture with everything off (' + m.plainOff + ')');
  check(Math.abs(m.probeMean - m.sceneMean) < 6, 'scene probe shader compiles and its 32x18 picture averages like the scene (' + f1(m.probeMean) + ' vs ' + f1(m.sceneMean) + ').',
    'scene probe average is off: ' + f1(m.probeMean) + ' vs scene ' + f1(m.sceneMean));
  check(m.haloRim < 1, 'lift dark areas lifts the rim of a dark shape as much as its middle (rim is ' + f1(m.haloRim) + ' levels darker).',
    'lift dark areas leaves a darker rim inside a dark shape next to bright ones (' + f1(m.haloRim) + ' levels)');

  await browser.close();
  process.exit(failed ? 1 : 0);
})().catch(e => { console.error('ERROR: ' + e.message); process.exit(2); });
