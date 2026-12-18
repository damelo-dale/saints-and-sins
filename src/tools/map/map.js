'use strict';
// Corinthio map editor. World coordinates are Minecraft blocks: x east, z south, 1 block = 1 metre.
// Elevation is kept in decimetres above the region's base (y 63), exactly as the mod reads corinthio.bin.

const $ = id => document.getElementById(id);
let M;               // metadata: eStep eW eH eOx eOz minX.. lat0 lon0 mx mz base sea
let E, H;            // original and edited elevation grids (decimetres)
let F;               // features
let edits = { version: 1, markers: [], shapes: [], features: [], terrain: [] };
let dirty = false;
// world features (legend.js): fill colour by type, outline colour by faction
const featType = id => FEATURE_TYPES.find(t => t.id === id) || FEATURE_TYPES[0];
const faction = id => FACTIONS.find(f => f.id === id) || FACTIONS[0];
let curType = FEATURE_TYPES[0].id, curFaction = FACTIONS[0].id;
function circlePts(cx, cz, r) {
  const n = Math.max(16, Math.min(64, Math.round(r / 6))), out = [];
  for (let i = 0; i < n; i++) { const a = i / n * Math.PI * 2; out.push([Math.round(cx + Math.cos(a) * r), Math.round(cz + Math.sin(a) * r)]); }
  return out;
}
const layers = {};
document.querySelectorAll('[data-layer]').forEach(c => layers[c.dataset.layer] = c.checked);

// ------------------------------------------------------------------ geometry helpers

const toLatLon = (x, z) => [M.lat0 - z / M.mz, M.lon0 + x / M.mx];
const fromLatLon = (lat, lon) => [(lon - M.lon0) * M.mx, (M.lat0 - lat) * M.mz];
/** Metres above the base (bilinear), edits included. */
function heightAt(x, z) {
  let gx = (x - M.eOx) / M.eStep, gz = (z - M.eOz) / M.eStep;
  gx = Math.max(0, Math.min(M.eW - 1.001, gx)); gz = Math.max(0, Math.min(M.eH - 1.001, gz));
  const ix = Math.floor(gx), iz = Math.floor(gz), fx = gx - ix, fz = gz - iz, i = iz * M.eW + ix;
  return ((H[i] * (1 - fx) + H[i + 1] * fx) * (1 - fz) + (H[i + M.eW] * (1 - fx) + H[i + M.eW + 1] * fx) * fz) / 10;
}
const groundY = (x, z) => M.sea + Math.round(heightAt(x, z));
function segDist(px, pz, ax, az, bx, bz) {
  const dx = bx - ax, dz = bz - az, l2 = dx * dx + dz * dz;
  const t = l2 < 1e-9 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / l2));
  return Math.hypot(ax + t * dx - px, az + t * dz - pz);
}
function inPoly(x, z, p) {     // p: flat [x,z,x,z...]
  let c = false;
  for (let i = 0, j = p.length - 2; i < p.length; j = i, i += 2)
    if ((p[i + 1] > z) !== (p[j + 1] > z) && x < (p[j] - p[i]) * (z - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) c = !c;
  return c;
}
function bboxOf(p) {
  let a = Infinity, b = Infinity, c = -Infinity, d = -Infinity;
  for (let i = 0; i < p.length; i += 2) { a = Math.min(a, p[i]); b = Math.min(b, p[i + 1]); c = Math.max(c, p[i]); d = Math.max(d, p[i + 1]); }
  return [a, b, c, d];
}
function pathOf(rings, close) {
  const P = new Path2D();
  for (const p of rings) {
    if (p.length < 4) continue;
    P.moveTo(p[0], p[1]);
    for (let i = 2; i < p.length; i += 2) P.lineTo(p[i], p[i + 1]);
    if (close) P.closePath();
  }
  return P;
}
const uid = () => Math.random().toString(36).slice(2, 10);

// ------------------------------------------------------------------ terrain edits (the mod replays these the same way: RegionData.applyMapEdits)

function applyOp(op) {
  const { eStep, eW, eH, eOx, eOz } = M;
  const i0 = Math.max(0, Math.floor((op.x - op.r - eOx) / eStep)), i1 = Math.min(eW - 1, Math.ceil((op.x + op.r - eOx) / eStep));
  const j0 = Math.max(0, Math.floor((op.z - op.r - eOz) / eStep)), j1 = Math.min(eH - 1, Math.ceil((op.z + op.r - eOz) / eStep));
  if (i0 > i1 || j0 > j1) return null;
  let snap = null, sw = 0, si0 = 0, sj0 = 0;
  if (op.t === 's') {   // smoothing averages the ground as it was before this dab
    si0 = Math.max(0, i0 - 1); sj0 = Math.max(0, j0 - 1);
    const si1 = Math.min(eW - 1, i1 + 1), sj1 = Math.min(eH - 1, j1 + 1);
    sw = si1 - si0 + 1;
    snap = new Float64Array(sw * (sj1 - sj0 + 1));
    for (let j = sj0; j <= sj1; j++) for (let i = si0; i <= si1; i++) snap[(j - sj0) * sw + (i - si0)] = H[j * eW + i];
  }
  const target = (op.y - M.sea) * 10;
  for (let j = j0; j <= j1; j++)
    for (let i = i0; i <= i1; i++) {
      const d = Math.hypot(eOx + i * eStep - op.x, eOz + j * eStep - op.z);
      if (d >= op.r) continue;
      const t = 1 - d / op.r, w = t * t * (3 - 2 * t), k = j * eW + i;
      if (op.t === 'r') H[k] += op.a * 10 * w;
      else if (op.t === 'l') H[k] -= op.a * 10 * w;
      else if (op.t === 'f') H[k] += (target - H[k]) * w * op.a;
      else if (op.t === 's') {
        let s = 0, n = 0;
        for (let dj = -1; dj <= 1; dj++) for (let di = -1; di <= 1; di++) {
          const ii = i + di, jj = j + dj;
          if (ii < 0 || jj < 0 || ii >= eW || jj >= eH) continue;
          s += snap[(jj - sj0) * sw + (ii - si0)]; n++;
        }
        H[k] += (s / n - H[k]) * w * op.a;
      }
    }
  return [i0, j0, i1, j1];
}
function rebuildTerrain() {
  for (let i = 0; i < E.length; i++) H[i] = E[i];
  for (const op of edits.terrain) applyOp(op);
  renderBase(0, 0, M.eW - 1, M.eH - 1);
  if (gl) uploadHeights(0, 0, M.eW - 1, M.eH - 1);
  drapeDirty = true;
}

// ------------------------------------------------------------------ base image: relief, colour by height, contours

const STOPS = [[400, 86, 128, 72], [800, 104, 145, 78], [1000, 132, 160, 86], [1150, 166, 170, 98], [1300, 180, 160, 110],
  [1450, 150, 132, 104], [1600, 128, 120, 110], [1750, 168, 168, 165], [1850, 225, 225, 222]];
function hypso(m) {
  if (m <= STOPS[0][0]) return STOPS[0].slice(1);
  for (let s = 1; s < STOPS.length; s++) if (m <= STOPS[s][0]) {
    const a = STOPS[s - 1], b = STOPS[s], t = (m - a[0]) / (b[0] - a[0]);
    return [a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t];
  }
  return STOPS[STOPS.length - 1].slice(1);
}
let base, baseCtx, baseImg;
function renderBase(i0, j0, i1, j1) {
  const { eW, eH, eStep } = M, px = baseImg.data;
  const L = [-0.5, -0.5, 0.7071];   // light from the north-west, 45 degrees up
  i0 = Math.max(0, i0 - 1); j0 = Math.max(0, j0 - 1); i1 = Math.min(eW - 1, i1 + 1); j1 = Math.min(eH - 1, j1 + 1);
  for (let j = j0; j <= j1; j++) {
    const jm = Math.max(0, j - 1), jp = Math.min(eH - 1, j + 1);
    for (let i = i0; i <= i1; i++) {
      const k = j * eW + i, h = H[k] / 10;
      let [r, g, b] = hypso(h + M.base);
      if (layers.shade) {
        const im = Math.max(0, i - 1), ip = Math.min(eW - 1, i + 1);
        const dx = (H[j * eW + ip] - H[j * eW + im]) / 10 / ((ip - im) * eStep) * 2.2;
        const dz = (H[jp * eW + i] - H[jm * eW + i]) / 10 / ((jp - jm) * eStep) * 2.2;
        const n = Math.hypot(dx, dz, 1), s = (-dx * L[0] - dz * L[1] + L[2]) / n;
        const f = 0.45 + 0.75 * Math.max(0, s);
        r *= f; g *= f; b *= f;
      }
      if (layers.contours && i < eW - 1 && j < eH - 1) {
        const c = Math.floor(h / 50), cr = Math.floor(H[k + 1] / 500), cd = Math.floor(H[k + eW] / 500);
        if (c !== cr || c !== cd) {
          const major = Math.floor(h / 250) !== Math.floor(H[k + 1] / 2500) || Math.floor(h / 250) !== Math.floor(H[k + eW] / 2500);
          const f = major ? 0.55 : 0.78; r *= f; g *= f; b *= f;
        }
      }
      if (layers.edited) {
        const dlt = (H[k] - E[k]) / 10;
        if (Math.abs(dlt) > 0.5) { const t = Math.min(0.55, 0.2 + Math.abs(dlt) / 40); r += (190 - r) * t; g += (90 - g) * t; b += (230 - b) * t; }
      }
      const p = k * 4;
      px[p] = r; px[p + 1] = g; px[p + 2] = b; px[p + 3] = 255;
    }
  }
  baseCtx.putImageData(baseImg, 0, 0, i0, j0, i1 - i0 + 1, j1 - j0 + 1);
  need2d = true;
}

// ------------------------------------------------------------------ features

const AREA_STYLE = {
  water: '#3f7fc4', river: '#3f7fc4', pool: '#5aa0e0',
  wood: 'rgba(28,78,34,0.30)', scrub: 'rgba(90,110,50,0.25)', wetland: 'rgba(70,110,100,0.3)',
  grass: 'rgba(130,190,90,0.35)', golf: 'rgba(120,200,100,0.4)', pitch: 'rgba(120,200,100,0.45)', cemetery: 'rgba(110,140,100,0.4)',
  farm: 'rgba(214,196,120,0.30)', treefarm: 'rgba(30,110,70,0.40)', developed: 'rgba(210,190,170,0.20)',
  parking: 'rgba(150,150,150,0.6)', plaza: 'rgba(200,200,200,0.6)', rock: 'rgba(140,140,140,0.6)', sand: 'rgba(220,210,160,0.6)',
  flowerbed: 'rgba(200,120,150,0.5)', bridge: 'rgba(160,160,160,0.7)'
};
function roadStyle(type) {
  const t = type.split(':')[1] || '';
  if (type.startsWith('waterway')) return { c: '#3b7fd0', w: t === 'river' ? 14 : t === 'canal' ? 6 : 2.5, lod: t === 'river' ? 0 : 1 };
  if (type.startsWith('railway')) return { c: '#444', w: 4, lod: 1, dash: [6, 4] };
  switch (t) {
    case 'motorway': case 'trunk': return { c: '#e9a23b', w: 13, lod: 0 };
    case 'primary': return { c: '#f0c04a', w: 12, lod: 0 };
    case 'secondary': return { c: '#f5df6c', w: 10, lod: 0 };
    case 'tertiary': return { c: '#fbfbf0', w: 9, lod: 1 };
    case 'residential': case 'unclassified': case 'living_street': return { c: '#f4f1ea', w: 7, lod: 2 };
    case 'service': return { c: '#e4e0d8', w: 4.5, lod: 3 };
    case 'track': return { c: '#b48a5a', w: 3, lod: 2, dash: [5, 3] };
    case 'footway': case 'path': case 'cycleway': case 'bridleway': case 'steps': return { c: '#d0603a', w: 1.6, lod: 2, dash: [4, 3] };
    case 'pedestrian': return { c: '#ddd', w: 5, lod: 3 };
    default: return { c: '#ccc', w: 3, lod: 3 };
  }
}
let buildings = [], areas = [], lines = [], named = [];
const TOWNS = [['Boone', 36.2168, -81.6746], ['Appalachian State', 36.2128, -81.6830], ['Blowing Rock', 36.1351, -81.6779],
  ['Banner Elk', 36.1631, -81.8715], ['Sugar Mountain', 36.1290, -81.8620], ['Seven Devils', 36.1418, -81.8090],
  ['Foscoe', 36.1590, -81.7690], ['Grandfather Mountain', 36.1000, -81.8300], ['Valle Crucis', 36.2101, -81.7779],
  ['Beech Mountain', 36.2120, -81.8770], ['Linville', 36.0660, -81.8726], ['Shulls Mill', 36.1830, -81.7490]];
let towns = [];

function prepFeatures() {
  for (const [h, name, kind, p] of F.b) if (p.length >= 6) buildings.push({ h, name, kind, p, bb: bboxOf(p), P: pathOf([p], true) });
  for (const a of F.a) {
    const [type, name, ...rings] = a;
    if (!rings.length || rings[0].length < 6) continue;
    let bb = [Infinity, Infinity, -Infinity, -Infinity];
    for (const r of rings) { const b = bboxOf(r); bb = [Math.min(bb[0], b[0]), Math.min(bb[1], b[1]), Math.max(bb[2], b[2]), Math.max(bb[3], b[3])]; }
    areas.push({ type, name, rings, bb, P: pathOf(rings, true), water: type === 'water' || type === 'river' || type === 'pool' });
  }
  // fills drawn in a sensible order: big land cover first, water last
  const order = t => ['wood', 'scrub', 'wetland', 'farm', 'treefarm', 'developed'].includes(t) ? 0 : t === 'water' || t === 'river' || t === 'pool' ? 2 : 1;
  areas.sort((a, b) => order(a.type) - order(b.type));
  for (const [type, name, bridge, p] of F.l) if (p.length >= 4) {
    const s = roadStyle(type);
    lines.push({ type, name, bridge, p, bb: bboxOf(p), P: pathOf([p], false), s, water: type.startsWith('waterway') });
  }
  lines.sort((a, b) => (b.water - a.water) || (b.s.lod - a.s.lod));
  named = F.n.map(([name, x, z]) => ({ name, x, z }));
  towns = TOWNS.map(([name, lat, lon]) => { const [x, z] = fromLatLon(lat, lon); return { name, x, z }; });
  const dl = $('places'), seen = new Set();
  for (const p of [...towns, ...named]) {
    if (seen.has(p.name)) continue;
    seen.add(p.name);
    const o = document.createElement('option'); o.value = p.name; dl.appendChild(o);
  }
}

// ------------------------------------------------------------------ 2D view

const c2 = $('map2d'), g2 = c2.getContext('2d');
const view = { x: 0, z: 0, s: 0.05 };   // centre (world) and scale (screen px per metre)
let need2d = true, dpr = 1;
let hoverWorld = null;

function resize() {
  dpr = window.devicePixelRatio || 1;
  for (const c of [c2, $('gl3d'), $('overlay3d')]) {
    c.width = Math.round(c.clientWidth * dpr) || c.width;
    c.height = Math.round(c.clientHeight * dpr) || c.height;
  }
  need2d = true; need3d = true;
}
const W2 = () => c2.width / dpr, H2 = () => c2.height / dpr;
const toScreen = (x, z) => [(x - view.x) * view.s + W2() / 2, (z - view.z) * view.s + H2() / 2];
const toWorld = (sx, sy) => [(sx - W2() / 2) / view.s + view.x, (sy - H2() / 2) / view.s + view.z];

function fitAll() {
  const w = M.maxX - M.minX, h = M.maxZ - M.minZ;
  view.x = (M.minX + M.maxX) / 2; view.z = (M.minZ + M.maxZ) / 2;
  view.s = Math.min(W2() / w, H2() / h) * 0.95;
  need2d = true;
}

function draw2d() {
  need2d = false;
  const w = W2(), h = H2(), s = view.s;
  g2.setTransform(dpr, 0, 0, dpr, 0, 0);
  g2.fillStyle = '#0e1013'; g2.fillRect(0, 0, w, h);
  const [vx0, vz0] = toWorld(0, 0), [vx1, vz1] = toWorld(w, h);
  const vis = bb => bb[2] >= vx0 && bb[0] <= vx1 && bb[3] >= vz0 && bb[1] <= vz1;
  // world transform
  g2.setTransform(dpr * s, 0, 0, dpr * s, dpr * (w / 2 - view.x * s), dpr * (h / 2 - view.z * s));
  g2.imageSmoothingEnabled = true; g2.imageSmoothingQuality = 'high';
  g2.drawImage(base, M.eOx - M.eStep / 2, M.eOz - M.eStep / 2, M.eW * M.eStep, M.eH * M.eStep);
  drawFeatures(g2, s, vis, false);
  if (layers.features) drawWorldFeatures(g2, s);
  if (layers.notes) drawShapes(g2, s);
  // screen-space overlays
  g2.setTransform(dpr, 0, 0, dpr, 0, 0);
  if (layers.labels) drawLabels(g2, s, vis);
  if (layers.notes) drawMarkers2d();
  drawDraft2d();
  drawBrush2d();
  drawScale();
}

/** Land cover, water, roads and buildings in world units (shared by the 2D view and the 3D drape). */
function drawFeatures(g, s, vis, drape) {
  const px = 1 / s;
  if (layers.landuse || layers.water) for (const a of areas) {
    if (a.water ? !layers.water : !layers.landuse) continue;
    if (!vis(a.bb)) continue;
    if (!drape && (a.bb[2] - a.bb[0]) * s < 1.5 && (a.bb[3] - a.bb[1]) * s < 1.5) continue;
    g.fillStyle = AREA_STYLE[a.type] || 'rgba(200,200,200,0.2)';
    g.fill(a.P, 'evenodd');
  }
  const lod = s < 0.08 ? 0 : s < 0.25 ? 1 : s < 0.6 ? 2 : 3;
  g.lineCap = 'round'; g.lineJoin = 'round';
  for (const l of lines) {
    if (l.water ? !layers.water : !layers.roads) continue;
    if (l.s.lod > lod || !vis(l.bb)) continue;
    g.strokeStyle = l.s.c;
    g.lineWidth = Math.max(l.s.w, (l.water ? 1.2 : 1.4) * px);
    g.setLineDash(l.s.dash && s > 0.4 ? l.s.dash.map(v => v * px * 1.5) : []);
    if (l.bridge && !l.water && s > 0.5) { g.save(); g.strokeStyle = '#333'; g.lineWidth = g.lineWidth + 2 * px; g.stroke(l.P); g.restore(); }
    g.stroke(l.P);
  }
  g.setLineDash([]);
  if (layers.buildings && (s >= 0.2 || drape)) {
    g.fillStyle = '#a9674a'; g.strokeStyle = 'rgba(40,20,10,0.7)'; g.lineWidth = px * 0.8;
    for (const b of buildings) {
      if (!vis(b.bb)) continue;
      g.fill(b.P);
      if (s > 0.8) g.stroke(b.P);
    }
  }
}

function drawLabels(g, s, vis) {
  g.textAlign = 'center'; g.textBaseline = 'middle';
  const taken = [];
  const free = (x, y, w, h) => { for (const t of taken) if (Math.abs(t[0] - x) < (t[2] + w) / 2 && Math.abs(t[1] - y) < (t[3] + h) / 2) return false; taken.push([x, y, w, h]); return true; };
  const put = (name, x, z, font, fill) => {
    const [sx, sy] = toScreen(x, z);
    if (sx < -100 || sy < -20 || sx > W2() + 100 || sy > H2() + 20) return;
    g.font = font;
    const w = g.measureText(name).width + 6;
    if (!free(sx, sy, w, 16)) return;
    g.lineWidth = 3; g.strokeStyle = 'rgba(0,0,0,0.75)'; g.strokeText(name, sx, sy);
    g.fillStyle = fill; g.fillText(name, sx, sy);
  };
  for (const t of towns) put(t.name, t.x, t.z, '600 15px system-ui', '#fff5d6');
  if (s >= 0.3) for (const n of named) put(n.name, n.x, n.z, '12px system-ui', '#e8e8e8');
  if (s >= 0.9) {
    g.font = '11px system-ui';
    for (const l of lines) if (l.name && !l.water && vis(l.bb) && l.p.length >= 4) {
      const m = (l.p.length / 4 | 0) * 2;
      put(l.name, l.p[m], l.p[m + 1], 'italic 11px system-ui', '#ffe9a8');
    }
  }
}

function drawShapes(g, s) {
  for (const sh of edits.shapes) {
    const p = sh.pts.flat();
    if (p.length < 4) continue;
    const P = pathOf([p], sh.type === 'area');
    const sel = selected && selected.obj === sh;
    if (sh.type === 'area') { g.fillStyle = hexA(sh.color, 0.22); g.fill(P); }
    g.strokeStyle = sh.color; g.lineWidth = (sel ? 4 : 2.5) / s;
    g.setLineDash(sh.type === 'area' ? [8 / s, 5 / s] : []);
    g.stroke(P);
    g.setLineDash([]);
  }
}
function hexA(hex, a) {
  const n = parseInt((hex || '#ffcc00').slice(1), 16);
  return `rgba(${n >> 16 & 255},${n >> 8 & 255},${n & 255},${a})`;
}
/** World features: translucent fill in the type's colour, outline in the holding faction's colour. `s` = px per metre. */
function drawWorldFeatures(g, s) {
  for (const f of edits.features) {
    const p = f.pts.flat();
    if (p.length < 6) continue;
    const P = pathOf([p], true), t = featType(f.type), fa = faction(f.faction);
    const sel = selected && selected.obj === f;
    g.fillStyle = hexA(t.color, sel ? 0.5 : 0.38);
    g.fill(P);
    if (sel) { g.strokeStyle = 'rgba(255,255,255,0.95)'; g.lineWidth = 7 / s; g.setLineDash([]); g.stroke(P); }
    if (fa.id === 'none') {
      g.strokeStyle = hexA(t.color, 0.95); g.lineWidth = 1.5 / s; g.setLineDash([6 / s, 4 / s]); g.stroke(P);
    } else if (fa.id === 'contested') {
      g.lineWidth = 3.5 / s;
      g.strokeStyle = '#ffffff'; g.setLineDash([]); g.stroke(P);
      g.strokeStyle = fa.color; g.setLineDash([9 / s, 7 / s]); g.stroke(P);
    } else {
      g.strokeStyle = 'rgba(0,0,0,0.6)'; g.lineWidth = 5 / s; g.setLineDash([]); g.stroke(P);
      g.strokeStyle = fa.color; g.lineWidth = 3.5 / s; g.stroke(P);
    }
    g.setLineDash([]);
  }
}
function featureLabel(g, f, sx, sy) {
  const t = featType(f.type), fa = faction(f.faction);
  g.textAlign = 'center'; g.textBaseline = 'middle';
  g.font = '700 13px system-ui';
  const title = f.name || t.name;
  g.lineWidth = 3.5; g.strokeStyle = 'rgba(0,0,0,0.85)'; g.strokeText(title, sx, sy - 7);
  g.fillStyle = '#fff'; g.fillText(title, sx, sy - 7);
  g.font = '600 11px system-ui';
  const sub = (f.name ? t.name + ' · ' : '') + fa.name;
  g.lineWidth = 3; g.strokeText(sub, sx, sy + 8);
  g.fillStyle = fa.id === 'none' ? '#d8d8d8' : fa.color; g.fillText(sub, sx, sy + 8);
}
function polyCentroid(pts) {
  let a = 0, x = 0, z = 0;
  for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
    const c = pts[j][0] * pts[i][1] - pts[i][0] * pts[j][1];
    a += c; x += (pts[j][0] + pts[i][0]) * c; z += (pts[j][1] + pts[i][1]) * c;
  }
  if (Math.abs(a) < 1e-6) return pts[0];
  return [x / (3 * a), z / (3 * a)];
}
function polyArea(pts) { let a = 0; for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) a += (pts[j][0] + pts[i][0]) * (pts[j][1] - pts[i][1]); return Math.abs(a) / 2; }
function shapeLabelPoint(sh) {
  if (sh.type === 'area') { let x = 0, z = 0; for (const [a, b] of sh.pts) { x += a; z += b; } return [x / sh.pts.length, z / sh.pts.length]; }
  return sh.pts[Math.floor(sh.pts.length / 2)];
}

function pin(g, sx, sy, color, name, sel) {
  g.save();
  g.translate(sx, sy);
  g.beginPath(); g.moveTo(0, 0); g.bezierCurveTo(-9, -12, -9, -22, 0, -22); g.bezierCurveTo(9, -22, 9, -12, 0, 0);
  g.fillStyle = color; g.fill();
  g.lineWidth = sel ? 3 : 1.5; g.strokeStyle = sel ? '#fff' : 'rgba(0,0,0,0.7)'; g.stroke();
  g.beginPath(); g.arc(0, -15, 3, 0, 7); g.fillStyle = 'rgba(0,0,0,0.5)'; g.fill();
  if (name) {
    g.font = '600 12px system-ui'; g.textAlign = 'left'; g.textBaseline = 'middle';
    g.lineWidth = 3; g.strokeStyle = 'rgba(0,0,0,0.8)'; g.strokeText(name, 10, -15);
    g.fillStyle = '#fff'; g.fillText(name, 10, -15);
  }
  g.restore();
}
function drawMarkers2d() {
  if (layers.features) for (const f of edits.features) {
    const [x, z] = polyCentroid(f.pts), [sx, sy] = toScreen(x, z);
    if (sx < -150 || sy < -40 || sx > W2() + 150 || sy > H2() + 40) continue;
    featureLabel(g2, f, sx, sy);
  }
  if (layers.notes) for (const sh of edits.shapes) if (sh.name) {
    const [x, z] = shapeLabelPoint(sh), [sx, sy] = toScreen(x, z);
    g2.font = '600 12px system-ui'; g2.textAlign = 'center';
    g2.lineWidth = 3; g2.strokeStyle = 'rgba(0,0,0,0.8)'; g2.strokeText(sh.name, sx, sy);
    g2.fillStyle = '#fff'; g2.fillText(sh.name, sx, sy);
  }
  if (layers.notes) for (const m of edits.markers) {
    const [sx, sy] = toScreen(m.x, m.z);
    if (sx < -50 || sy < -50 || sx > W2() + 300 || sy > H2() + 50) continue;
    pin(g2, sx, sy, m.color, m.name, selected && selected.obj === m);
  }
}
/** Outline of the shape being drawn: [points, closed, colour], or null. */
function draftOutline() {
  if (!draft) return null;
  if (draft.type === 'rect' || draft.type === 'circle') {
    if (!draft.b) return null;
    return [draftGeometry(draft), true, featType(curType).color];
  }
  const pts = hoverWorld ? [...draft.pts, hoverWorld] : draft.pts;
  return [pts, draft.type !== 'path', draft.type === 'poly' ? featType(curType).color : '#ffd34d'];
}
function draftGeometry(d) {
  const [ax, az] = d.a, [bx, bz] = d.b;
  if (d.type === 'circle') return circlePts(ax, az, Math.hypot(bx - ax, bz - az));
  return [[ax, az], [bx, az], [bx, bz], [ax, bz]];
}
function drawDraft2d() {
  const o = draftOutline();
  if (!o) return;
  const [pts, closed, color] = o;
  g2.beginPath();
  pts.forEach(([x, z], i) => { const [sx, sy] = toScreen(x, z); i ? g2.lineTo(sx, sy) : g2.moveTo(sx, sy); });
  if (closed && pts.length > 2) { g2.closePath(); if (color !== '#ffd34d') { g2.fillStyle = hexA(color, 0.3); g2.fill(); } }
  g2.strokeStyle = color; g2.lineWidth = 2; g2.setLineDash([6, 4]); g2.stroke(); g2.setLineDash([]);
  if (draft.pts) for (const [x, z] of draft.pts) { const [sx, sy] = toScreen(x, z); g2.fillStyle = color; g2.fillRect(sx - 3, sy - 3, 6, 6); }
  if (draft.type === 'rect' || draft.type === 'circle') {
    const [ax, az] = draft.a, [bx, bz] = draft.b, [sx, sy] = toScreen(bx, bz);
    const txt = draft.type === 'circle' ? `r ${Math.round(Math.hypot(bx - ax, bz - az))} m` : `${Math.round(Math.abs(bx - ax))} × ${Math.round(Math.abs(bz - az))} m`;
    g2.font = '12px system-ui'; g2.textAlign = 'left'; g2.lineWidth = 3; g2.strokeStyle = '#000'; g2.strokeText(txt, sx + 10, sy + 14);
    g2.fillStyle = '#fff'; g2.fillText(txt, sx + 10, sy + 14);
  }
}
function drawBrush2d() {
  if (!isBrush() || !hoverWorld) return;
  const [sx, sy] = toScreen(hoverWorld[0], hoverWorld[1]);
  g2.beginPath(); g2.arc(sx, sy, brush.r * view.s, 0, 7);
  g2.strokeStyle = 'rgba(255,255,255,0.9)'; g2.lineWidth = 1.5; g2.stroke();
  g2.beginPath(); g2.arc(sx, sy, brush.r * view.s * 0.5, 0, 7);
  g2.strokeStyle = 'rgba(255,255,255,0.35)'; g2.stroke();
}
function drawScale() {
  const target = 120 / view.s;
  const pow = Math.pow(10, Math.floor(Math.log10(target)));
  const m = [1, 2, 5, 10].map(k => k * pow).filter(v => v <= target).pop() || pow;
  const px = m * view.s, x = 16, y = H2() - 18;
  g2.fillStyle = 'rgba(0,0,0,0.55)'; g2.fillRect(x - 6, y - 16, px + 60, 26);
  g2.strokeStyle = '#fff'; g2.lineWidth = 2;
  g2.beginPath(); g2.moveTo(x, y - 5); g2.lineTo(x, y); g2.lineTo(x + px, y); g2.lineTo(x + px, y - 5); g2.stroke();
  g2.fillStyle = '#fff'; g2.font = '12px system-ui'; g2.textAlign = 'left'; g2.textBaseline = 'alphabetic';
  g2.fillText(m >= 1000 ? (m / 1000) + ' km' : m + ' m', x + px + 6, y);
}

// ------------------------------------------------------------------ 3D view (WebGL2): a height texture displaces a grid; the 2D map is draped over it

const cgl = $('gl3d'), ov = $('overlay3d'), go = ov.getContext('2d');
let gl = null, prog, vao, nIdx, hTex, dTex, gw, gh, FAC, hBuf;
let need3d = true, drapeDirty = true, drapeTimer = 0;
const cam = { tx: 0, ty: 0, tz: 0, dist: 9000, yaw: 0.6, pitch: 0.55 };
let exag = 1;
let lastVP = null, lastEye = null;

const VS = `#version 300 es
precision highp float; precision highp sampler2D;
in vec2 aG;
uniform sampler2D uH; uniform mat4 uVP; uniform vec2 uO; uniform float uStep, uExag; uniform ivec2 uN;
out vec2 vUV; out vec3 vN; out float vD; out vec3 vW;
uniform vec3 uEye; uniform vec4 uMap;
float hAt(ivec2 g) { return texelFetch(uH, clamp(g, ivec2(0), uN - 1), 0).r * uExag; }
void main() {
  ivec2 g = ivec2(aG);
  float h = hAt(g);
  vec3 w = vec3(uO.x + aG.x * uStep, h, uO.y + aG.y * uStep);
  float hl = hAt(g - ivec2(1, 0)), hr = hAt(g + ivec2(1, 0)), hd = hAt(g - ivec2(0, 1)), hu = hAt(g + ivec2(0, 1));
  vN = normalize(vec3(hl - hr, 2.0 * uStep, hd - hu));
  vUV = vec2((w.x - uMap.x) / uMap.z, (w.z - uMap.y) / uMap.w);
  vW = w; vD = distance(w, uEye);
  gl_Position = uVP * vec4(w, 1.0);
}`;
const FS = `#version 300 es
precision highp float;
in vec2 vUV; in vec3 vN; in float vD; in vec3 vW;
uniform sampler2D uD; uniform float uFog;
out vec4 o;
void main() {
  vec3 c = texture(uD, vUV).rgb;
  vec3 L = normalize(vec3(-0.5, 0.8, -0.4));
  float d = max(dot(normalize(vN), L), 0.0);
  c *= 0.55 + 0.6 * d;
  float f = 1.0 - exp(-vD * uFog);
  o = vec4(mix(c, vec3(0.70, 0.80, 0.92), clamp(f, 0.0, 0.85)), 1.0);
}`;

function initGL() {
  gl = cgl.getContext('webgl2', { antialias: true });
  if (!gl) { alert('3D needs WebGL2, which this browser does not offer.'); return false; }
  const sh = (t, src) => { const s = gl.createShader(t); gl.shaderSource(s, src); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw gl.getShaderInfoLog(s); return s; };
  prog = gl.createProgram();
  gl.attachShader(prog, sh(gl.VERTEX_SHADER, VS)); gl.attachShader(prog, sh(gl.FRAGMENT_SHADER, FS));
  gl.linkProgram(prog);
  if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) throw gl.getProgramInfoLog(prog);
  FAC = Math.max(1, Math.ceil(Math.sqrt(M.eW * M.eH / 700000)));
  gw = Math.ceil(M.eW / FAC); gh = Math.ceil(M.eH / FAC);
  const g = new Float32Array(gw * gh * 2);
  for (let j = 0, k = 0; j < gh; j++) for (let i = 0; i < gw; i++) { g[k++] = i; g[k++] = j; }
  const idx = new Uint32Array((gw - 1) * (gh - 1) * 6);
  for (let j = 0, k = 0; j < gh - 1; j++) for (let i = 0; i < gw - 1; i++) {
    const a = j * gw + i, b = a + 1, c = a + gw, d = c + 1;
    idx[k++] = a; idx[k++] = c; idx[k++] = b; idx[k++] = b; idx[k++] = c; idx[k++] = d;
  }
  nIdx = idx.length;
  vao = gl.createVertexArray(); gl.bindVertexArray(vao);
  const vb = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, vb); gl.bufferData(gl.ARRAY_BUFFER, g, gl.STATIC_DRAW);
  const loc = gl.getAttribLocation(prog, 'aG'); gl.enableVertexAttribArray(loc); gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);
  const ib = gl.createBuffer(); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, idx, gl.STATIC_DRAW);
  hTex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, hTex);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  gl.texImage2D(gl.TEXTURE_2D, 0, gl.R32F, gw, gh, 0, gl.RED, gl.FLOAT, null);
  hBuf = new Float32Array(gw * gh);
  uploadHeights(0, 0, M.eW - 1, M.eH - 1);
  dTex = gl.createTexture();
  drapeDirty = true;
  return true;
}
function uploadHeights(i0, j0, i1, j1) {
  if (!gl) return;
  const a = Math.max(0, Math.floor(i0 / FAC)), b = Math.max(0, Math.floor(j0 / FAC));
  const c = Math.min(gw - 1, Math.ceil(i1 / FAC)), d = Math.min(gh - 1, Math.ceil(j1 / FAC));
  const w = c - a + 1, h = d - b + 1, sub = new Float32Array(w * h);
  for (let j = b; j <= d; j++) for (let i = a; i <= c; i++) {
    const v = H[Math.min(M.eH - 1, j * FAC) * M.eW + Math.min(M.eW - 1, i * FAC)] / 10;
    sub[(j - b) * w + (i - a)] = v;
  }
  gl.bindTexture(gl.TEXTURE_2D, hTex);
  gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
  gl.texSubImage2D(gl.TEXTURE_2D, 0, a, b, w, h, gl.RED, gl.FLOAT, sub);
  need3d = true;
}
const drapeCanvas = document.createElement('canvas');
function buildDrape() {
  drapeDirty = false;
  const max = Math.min(4096, gl.getParameter(gl.MAX_TEXTURE_SIZE));
  const ww = M.eW * M.eStep, hh = M.eH * M.eStep, k = max / Math.max(ww, hh);
  drapeCanvas.width = Math.round(ww * k); drapeCanvas.height = Math.round(hh * k);
  const g = drapeCanvas.getContext('2d');
  g.setTransform(1, 0, 0, 1, 0, 0);
  g.imageSmoothingEnabled = true;
  g.drawImage(base, 0, 0, drapeCanvas.width, drapeCanvas.height);
  const ox = M.eOx - M.eStep / 2, oz = M.eOz - M.eStep / 2;
  g.setTransform(k, 0, 0, k, -ox * k, -oz * k);
  drawFeatures(g, Math.max(k, 0.3), () => true, true);
  if (layers.features) drawWorldFeatures(g, k * 0.7);
  if (layers.notes) drawShapes(g, k * 0.7);
  gl.bindTexture(gl.TEXTURE_2D, dTex);
  gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false);
  gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, drapeCanvas);
  gl.generateMipmap(gl.TEXTURE_2D);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  const af = gl.getExtension('EXT_texture_filter_anisotropic');
  if (af) gl.texParameterf(gl.TEXTURE_2D, af.TEXTURE_MAX_ANISOTROPY_EXT, 8);
  need3d = true;
}
function scheduleDrape() { clearTimeout(drapeTimer); drapeTimer = setTimeout(() => { drapeDirty = true; need3d = true; }, 250); }

// mat4 helpers (column-major)
function persp(fov, asp, n, f) { const t = 1 / Math.tan(fov / 2); return [t / asp, 0, 0, 0, 0, t, 0, 0, 0, 0, (f + n) / (n - f), -1, 0, 0, 2 * f * n / (n - f), 0]; }
function lookAt(e, c, u) {
  let zx = e[0] - c[0], zy = e[1] - c[1], zz = e[2] - c[2]; let l = Math.hypot(zx, zy, zz); zx /= l; zy /= l; zz /= l;
  let xx = u[1] * zz - u[2] * zy, xy = u[2] * zx - u[0] * zz, xz = u[0] * zy - u[1] * zx; l = Math.hypot(xx, xy, xz); xx /= l; xy /= l; xz /= l;
  const yx = zy * xz - zz * xy, yy = zz * xx - zx * xz, yz = zx * xy - zy * xx;
  return [xx, yx, zx, 0, xy, yy, zy, 0, xz, yz, zz, 0, -(xx * e[0] + xy * e[1] + xz * e[2]), -(yx * e[0] + yy * e[1] + yz * e[2]), -(zx * e[0] + zy * e[1] + zz * e[2]), 1];
}
function mul(a, b) { const o = new Array(16); for (let i = 0; i < 4; i++) for (let j = 0; j < 4; j++) { let s = 0; for (let k = 0; k < 4; k++) s += a[k * 4 + j] * b[i * 4 + k]; o[i * 4 + j] = s; } return o; }
function inv(m) {
  const a = m, o = new Array(16);
  const b00 = a[0] * a[5] - a[1] * a[4], b01 = a[0] * a[6] - a[2] * a[4], b02 = a[0] * a[7] - a[3] * a[4], b03 = a[1] * a[6] - a[2] * a[5],
    b04 = a[1] * a[7] - a[3] * a[5], b05 = a[2] * a[7] - a[3] * a[6], b06 = a[8] * a[13] - a[9] * a[12], b07 = a[8] * a[14] - a[10] * a[12],
    b08 = a[8] * a[15] - a[11] * a[12], b09 = a[9] * a[14] - a[10] * a[13], b10 = a[9] * a[15] - a[11] * a[13], b11 = a[10] * a[15] - a[11] * a[14];
  const d = 1 / (b00 * b11 - b01 * b10 + b02 * b09 + b03 * b08 - b04 * b07 + b05 * b06);
  o[0] = (a[5] * b11 - a[6] * b10 + a[7] * b09) * d; o[1] = (a[2] * b10 - a[1] * b11 - a[3] * b09) * d;
  o[2] = (a[13] * b05 - a[14] * b04 + a[15] * b03) * d; o[3] = (a[10] * b04 - a[9] * b05 - a[11] * b03) * d;
  o[4] = (a[6] * b08 - a[4] * b11 - a[7] * b07) * d; o[5] = (a[0] * b11 - a[2] * b08 + a[3] * b07) * d;
  o[6] = (a[14] * b02 - a[12] * b05 - a[15] * b01) * d; o[7] = (a[8] * b05 - a[10] * b02 + a[11] * b01) * d;
  o[8] = (a[4] * b10 - a[5] * b08 + a[7] * b06) * d; o[9] = (a[1] * b08 - a[0] * b10 - a[3] * b06) * d;
  o[10] = (a[12] * b04 - a[13] * b02 + a[15] * b00) * d; o[11] = (a[9] * b02 - a[8] * b04 - a[11] * b00) * d;
  o[12] = (a[5] * b07 - a[4] * b09 - a[6] * b06) * d; o[13] = (a[0] * b09 - a[1] * b07 + a[2] * b06) * d;
  o[14] = (a[13] * b01 - a[12] * b03 - a[14] * b00) * d; o[15] = (a[8] * b03 - a[9] * b01 + a[10] * b00) * d;
  return o;
}
function xform(m, v) { const x = v[0], y = v[1], z = v[2], w = v[3]; return [m[0] * x + m[4] * y + m[8] * z + m[12] * w, m[1] * x + m[5] * y + m[9] * z + m[13] * w, m[2] * x + m[6] * y + m[10] * z + m[14] * w, m[3] * x + m[7] * y + m[11] * z + m[15] * w]; }

function eyePos() {
  return [cam.tx + cam.dist * Math.cos(cam.pitch) * Math.sin(cam.yaw), cam.ty + cam.dist * Math.sin(cam.pitch), cam.tz + cam.dist * Math.cos(cam.pitch) * Math.cos(cam.yaw)];
}
function draw3d() {
  need3d = false;
  if (drapeDirty) buildDrape();
  gl.viewport(0, 0, cgl.width, cgl.height);
  gl.clearColor(0.62, 0.74, 0.88, 1); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
  gl.enable(gl.DEPTH_TEST); gl.enable(gl.CULL_FACE); gl.cullFace(gl.BACK); gl.frontFace(gl.CCW);
  const eye = eyePos();
  const P = persp(0.9, cgl.width / cgl.height, Math.max(1, cam.dist * 0.005), cam.dist * 8 + 60000);
  const V = lookAt(eye, [cam.tx, cam.ty, cam.tz], [0, 1, 0]);
  const VP = mul(P, V);
  lastVP = VP; lastEye = eye;
  gl.useProgram(prog); gl.bindVertexArray(vao);
  const u = n => gl.getUniformLocation(prog, n);
  gl.uniformMatrix4fv(u('uVP'), false, new Float32Array(VP));
  gl.uniform2f(u('uO'), M.eOx, M.eOz); gl.uniform1f(u('uStep'), M.eStep * FAC); gl.uniform1f(u('uExag'), exag);
  gl.uniform2i(u('uN'), gw, gh); gl.uniform3f(u('uEye'), eye[0], eye[1], eye[2]);
  gl.uniform4f(u('uMap'), M.eOx - M.eStep / 2, M.eOz - M.eStep / 2, M.eW * M.eStep, M.eH * M.eStep);
  gl.uniform1f(u('uFog'), 1 / (cam.dist * 6 + 8000));
  gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, hTex); gl.uniform1i(u('uH'), 0);
  gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, dTex); gl.uniform1i(u('uD'), 1);
  gl.drawElements(gl.TRIANGLES, nIdx, gl.UNSIGNED_INT, 0);
  drawOverlay3d();
}
function project(x, y, z) {
  const c = xform(lastVP, [x, y, z, 1]);
  if (c[3] <= 0) return null;
  return [(c[0] / c[3] * 0.5 + 0.5) * ov.width / dpr, (0.5 - c[1] / c[3] * 0.5) * ov.height / dpr, c[3]];
}
function drawOverlay3d() {
  go.setTransform(dpr, 0, 0, dpr, 0, 0);
  go.clearRect(0, 0, ov.width, ov.height);
  if (layers.labels) {
    go.textAlign = 'center'; go.textBaseline = 'middle'; go.font = '600 14px system-ui';
    for (const t of towns) {
      const p = project(t.x, heightAt(t.x, t.z) * exag + 40, t.z);
      if (!p) continue;
      go.lineWidth = 3; go.strokeStyle = 'rgba(0,0,0,0.7)'; go.strokeText(t.name, p[0], p[1]);
      go.fillStyle = '#fff5d6'; go.fillText(t.name, p[0], p[1]);
    }
  }
  if (layers.features) for (const f of edits.features) {
    const [x, z] = polyCentroid(f.pts), p = project(x, heightAt(x, z) * exag + 15, z);
    if (p) featureLabel(go, f, p[0], p[1]);
  }
  if (layers.notes) {
    for (const sh of edits.shapes) if (sh.name) {
      const [x, z] = shapeLabelPoint(sh), p = project(x, heightAt(x, z) * exag + 10, z);
      if (!p) continue;
      go.font = '600 12px system-ui'; go.textAlign = 'center';
      go.lineWidth = 3; go.strokeStyle = 'rgba(0,0,0,0.8)'; go.strokeText(sh.name, p[0], p[1]);
      go.fillStyle = '#fff'; go.fillText(sh.name, p[0], p[1]);
    }
    for (const m of edits.markers) {
      const p = project(m.x, heightAt(m.x, m.z) * exag, m.z);
      if (p) pin(go, p[0], p[1], m.color, m.name, selected && selected.obj === m);
    }
  }
  const o = draftOutline();
  if (o) {
    const [pts, closed, color] = o;
    go.beginPath();
    let first = true;
    for (const [x, z] of closed ? [...pts, pts[0]] : pts) { const p = project(x, heightAt(x, z) * exag + 2, z); if (!p) continue; first ? go.moveTo(p[0], p[1]) : go.lineTo(p[0], p[1]); first = false; }
    go.strokeStyle = color; go.lineWidth = 2; go.setLineDash([6, 4]); go.stroke(); go.setLineDash([]);
  }
  if (isBrush() && hoverWorld) {
    go.beginPath();
    for (let a = 0; a <= 48; a++) {
      const x = hoverWorld[0] + Math.cos(a / 48 * Math.PI * 2) * brush.r, z = hoverWorld[1] + Math.sin(a / 48 * Math.PI * 2) * brush.r;
      const p = project(x, heightAt(x, z) * exag + 1, z);
      if (!p) continue;
      a ? go.lineTo(p[0], p[1]) : go.moveTo(p[0], p[1]);
    }
    go.strokeStyle = 'rgba(255,255,255,0.9)'; go.lineWidth = 1.5; go.stroke();
  }
}
/** World point under the mouse in 3D, by marching the view ray over the height field. */
function pick3d(sx, sy) {
  if (!lastVP) return null;
  const I = inv(lastVP);
  const nx = sx / (ov.width / dpr) * 2 - 1, ny = 1 - sy / (ov.height / dpr) * 2;
  const a = xform(I, [nx, ny, -1, 1]), b = xform(I, [nx, ny, 1, 1]);
  const o = [a[0] / a[3], a[1] / a[3], a[2] / a[3]], f = [b[0] / b[3], b[1] / b[3], b[2] / b[3]];
  let d = [f[0] - o[0], f[1] - o[1], f[2] - o[2]]; const len = Math.hypot(...d); d = d.map(v => v / len);
  const step = Math.max(2, cam.dist / 600);
  let t = 0, prev = 0;
  const under = t => o[1] + d[1] * t < heightAt(o[0] + d[0] * t, o[2] + d[2] * t) * exag;
  if (under(0)) return null;
  for (; t < cam.dist * 8 + 60000; t += step * (1 + t / (cam.dist * 3))) {
    if (under(t)) {
      let lo = prev, hi = t;
      for (let k = 0; k < 24; k++) { const m = (lo + hi) / 2; under(m) ? hi = m : lo = m; }
      return [o[0] + d[0] * hi, o[2] + d[2] * hi];
    }
    prev = t;
  }
  return null;
}

// ------------------------------------------------------------------ tools and editing

let mode = '2d', tool = 'select', selected = null, draft = null;
const brush = { r: 48, k: 0.3 };
const isBrush = () => ['raise', 'lower', 'flatten', 'smooth'].includes(tool);
const undoStack = [], redoStack = [];
function snapshot() { return { ms: JSON.stringify({ markers: edits.markers, shapes: edits.shapes, features: edits.features }), terrain: edits.terrain.slice() }; }
function pushUndo() { undoStack.push(snapshot()); if (undoStack.length > 200) undoStack.shift(); redoStack.length = 0; }
function restore(s) {
  const o = JSON.parse(s.ms);
  const terrainChanged = s.terrain.length !== edits.terrain.length || s.terrain[s.terrain.length - 1] !== edits.terrain[edits.terrain.length - 1];
  edits.markers = o.markers; edits.shapes = o.shapes; edits.features = o.features || []; edits.terrain = s.terrain;
  selected = null;
  if (terrainChanged) rebuildTerrain();
  changed(true);
}
function undo() { if (!undoStack.length) return; redoStack.push(snapshot()); restore(undoStack.pop()); }
function redo() { if (!redoStack.length) return; undoStack.push(snapshot()); restore(redoStack.pop()); }

function changed(shapes) {
  dirty = true;
  $('sDirty').textContent = '● unsaved changes';
  if (shapes) scheduleDrape();
  need2d = true; need3d = true;
  refreshPanel();
}

function setTool(t) {
  if (draft && t !== tool) draft = null;
  tool = t;
  document.querySelectorAll('[data-tool]').forEach(b => b.classList.toggle('on', b.dataset.tool === t));
  const st = isBrush();
  $('strength').closest('label').style.opacity = st ? 1 : 0.5;
  $('radius').closest('label').style.opacity = st ? 1 : 0.5;
  updateBrushUi();
  need2d = need3d = true;
}
function updateBrushUi() {
  brush.r = +$('radius').value;
  const v = +$('strength').value;
  $('radiusOut').textContent = brush.r + ' m';
  if (tool === 'raise' || tool === 'lower') { brush.k = v / 10; $('strengthOut').textContent = brush.k.toFixed(1) + ' m per dab'; }
  else { brush.k = v / 100; $('strengthOut').textContent = Math.round(v) + '%'; }
}

const COLORS = ['#e8b931', '#e0583a', '#4fb3e8', '#7ed957', '#c77dff', '#ff8fab', '#ffffff'];
function addMarker(x, z) {
  pushUndo();
  const m = { id: uid(), x: Math.round(x), z: Math.round(z), name: 'Note ' + (edits.markers.length + 1), kind: 'note', color: COLORS[edits.markers.length % COLORS.length], note: '' };
  edits.markers.push(m);
  select({ type: 'marker', obj: m });
  changed(false);
  setTimeout(() => { $('fName').focus(); $('fName').select(); }, 0);
}
/** A new world feature from finished geometry, in the chosen type and faction. */
function addFeature(geom, pts, circle) {
  pushUndo();
  const f = { id: uid(), geom, pts: pts.map(([x, z]) => [Math.round(x), Math.round(z)]), type: curType, faction: curFaction, name: '', note: '' };
  if (circle) { f.cx = Math.round(circle[0]); f.cz = Math.round(circle[1]); f.r = Math.round(circle[2]); }
  edits.features.push(f);
  select({ type: 'feature', obj: f });
  changed(true);
  setTimeout(() => { $('fName').focus(); }, 0);
}
function finishFeatureDrag() {
  const d = draft;
  draft = null;
  if (!d || !d.b) return;
  const [ax, az] = d.a, [bx, bz] = d.b;
  if (d.type === 'circle') {
    const r = Math.hypot(bx - ax, bz - az);
    if (r >= 4) addFeature('circle', circlePts(ax, az, r), [ax, az, r]);
  } else if (Math.abs(bx - ax) >= 4 && Math.abs(bz - az) >= 4) addFeature('rect', draftGeometry(d));
  need2d = need3d = true;
}
/** Allegiance tool: the clicked feature now belongs to the faction chosen in the picker. */
function setAllegiance(f, id) {
  if (f.faction === id) return;
  pushUndo();
  f.faction = id;
  changed(true);
  flash(`${f.name || featType(f.type).name} → ${faction(id).name}`);
}
function finishDraft() {
  if (!draft) return;
  if (draft.type === 'poly') {
    const pts = draft.pts;
    draft = null;
    if (pts.length >= 3) addFeature('poly', pts);
    need2d = need3d = true;
    return;
  }
  if (!draft.pts) { draft = null; return; }
  const min = draft.type === 'area' ? 3 : 2;
  if (draft.pts.length >= min) {
    pushUndo();
    const sh = { id: uid(), type: draft.type, pts: draft.pts.map(([x, z]) => [Math.round(x), Math.round(z)]),
      name: (draft.type === 'area' ? 'Area ' : 'Path ') + (edits.shapes.length + 1), kind: draft.type === 'area' ? 'change' : 'note',
      color: draft.type === 'area' ? '#c77dff' : '#ffd34d', note: '' };
    edits.shapes.push(sh);
    select({ type: 'shape', obj: sh });
    changed(true);
    setTimeout(() => { $('fName').focus(); $('fName').select(); }, 0);
  }
  draft = null;
  need2d = need3d = true;
}

let stroke = null;
function dab(x, z) {
  const t = { raise: 'r', lower: 'l', flatten: 'f', smooth: 's' }[tool];
  const op = { t, x: Math.round(x), z: Math.round(z), r: brush.r, a: +brush.k.toFixed(3) };
  if (t === 'f') op.y = stroke.y;
  edits.terrain.push(op);
  const bb = applyOp(op);
  if (bb) { renderBase(...bb); uploadHeights(...bb); }
}
function strokeTo(x, z) {
  const sp = Math.max(2, brush.r * 0.3);
  let dx = x - stroke.x, dz = z - stroke.z, d = Math.hypot(dx, dz);
  while (d >= sp) {
    stroke.x += dx / d * sp; stroke.z += dz / d * sp;
    dab(stroke.x, stroke.z);
    dx = x - stroke.x; dz = z - stroke.z; d = Math.hypot(dx, dz);
  }
}

/** The note (marker or shape) under a screen point, if any. */
function hitTest(sx, sy, world) {
  const scr = (x, z) => mode === '2d' ? toScreen(x, z) : project(x, heightAt(x, z) * exag, z);
  for (let i = edits.markers.length - 1; i >= 0; i--) {
    const m = edits.markers[i], p = scr(m.x, m.z);
    if (p && Math.hypot(p[0] - sx, p[1] - 12 - sy) < 13) return { type: 'marker', obj: m };
  }
  if (!world) return null;
  const tol = mode === '2d' ? 7 / view.s : cam.dist * 0.008;
  for (let i = edits.shapes.length - 1; i >= 0; i--) {
    const sh = edits.shapes[i], p = sh.pts.flat();
    for (let k = 0; k + 3 < p.length + (sh.type === 'area' ? 2 : 0); k += 2) {
      const a = k % p.length, b = (k + 2) % p.length;
      if (segDist(world[0], world[1], p[a], p[a + 1], p[b], p[b + 1]) < tol) return { type: 'shape', obj: sh };
    }
    if (sh.type === 'area' && inPoly(world[0], world[1], p)) return { type: 'shape', obj: sh };
  }
  return featureAt(world, tol);
}
/** The topmost world feature whose outline or inside is at this point. */
function featureAt(world, tol) {
  if (!layers.features || !world) return null;
  for (let i = edits.features.length - 1; i >= 0; i--) {
    const f = edits.features[i], p = f.pts.flat();
    if (inPoly(world[0], world[1], p)) return { type: 'feature', obj: f };
    for (let k = 0; k < p.length; k += 2) {
      const b = (k + 2) % p.length;
      if (segDist(world[0], world[1], p[k], p[k + 1], p[b], p[b + 1]) < tol) return { type: 'feature', obj: f };
    }
  }
  return null;
}

function select(s) {
  selected = s;
  refreshPanel();
  need2d = need3d = true;
  if (s) scheduleDrape();
}

// ------------------------------------------------------------------ right panel

function refreshPanel() {
  const ed = $('editor');
  if (!selected) ed.hidden = true;
  else {
    ed.hidden = false;
    const o = selected.obj, isF = selected.type === 'feature';
    $('selKind').textContent = selected.type === 'marker' ? 'marker' : isF ? o.geom + ' feature' : o.type;
    $('featFields').hidden = !isF;
    $('fKindLabel').hidden = isF;
    $('fColorLabel').hidden = isF;
    $('fName').placeholder = isF ? featType(o.type).name : '';
    if (isF) {
      $('fFeature').value = o.type;
      for (const b of $('fFaction').children) b.classList.toggle('on', b.dataset.id === o.faction);
    }
    if (document.activeElement !== $('fName')) $('fName').value = o.name || '';
    if (document.activeElement !== $('fKind')) $('fKind').value = o.kind || '';
    if (document.activeElement !== $('fNote')) $('fNote').value = o.note || '';
    $('fColor').value = o.color || '#e8b931';
    $('fMeta').textContent = describe(selected);
  }
  const f = $('noteFilter').value.toLowerCase();
  const all = [...edits.features.map(o => ({ type: 'feature', obj: o })),
    ...edits.markers.map(o => ({ type: 'marker', obj: o })), ...edits.shapes.map(o => ({ type: 'shape', obj: o }))];
  const ul = $('noteList');
  ul.innerHTML = '';
  let n = 0;
  for (const it of all) {
    const o = it.obj, isF = it.type === 'feature';
    const words = isF ? featType(o.type).name + ' ' + faction(o.faction).name : (o.kind || '');
    if (f && !((o.name || '') + ' ' + words + ' ' + (o.note || '')).toLowerCase().includes(f)) continue;
    n++;
    const li = document.createElement('li');
    if (selected && selected.obj === o) li.className = 'sel';
    li.innerHTML = `<span class="dot"></span><span class="n"></span><span class="k"></span>`;
    const dot = li.querySelector('.dot');
    if (isF) { dot.style.background = featType(o.type).color; dot.style.border = `2px solid ${faction(o.faction).color}`; dot.style.borderRadius = '3px'; }
    else dot.style.background = o.color;
    li.querySelector('.n').textContent = o.name || (isF ? featType(o.type).name : '(unnamed)');
    li.querySelector('.k').textContent = isF ? faction(o.faction).name : (it.type === 'marker' ? '' : o.type + ' · ') + (o.kind || '');
    li.onclick = () => { select(it); zoomTo(it); };
    ul.appendChild(li);
  }
  $('noteCount').textContent = `(${all.length})`;
}
function centerOf(it) { return it.type === 'marker' ? [it.obj.x, it.obj.z] : it.type === 'feature' ? polyCentroid(it.obj.pts) : shapeLabelPoint(it.obj); }
function describe(it) {
  const [x, z] = centerOf(it), y = groundY(x, z), [lat, lon] = toLatLon(x, z);
  let s = `x ${Math.round(x)}  y ${y}  z ${Math.round(z)}\n${(y - M.sea + M.base)} m above sea level · ${lat.toFixed(5)}, ${lon.toFixed(5)}`;
  if (it.type === 'feature') {
    const o = it.obj, a = polyArea(o.pts);
    const size = o.geom === 'circle' ? `radius ${o.r} m` : (() => { const b = bboxOf(o.pts.flat()); return `${b[2] - b[0]} × ${b[3] - b[1]} m`; })();
    s += `\n${size} · ${a >= 10000 ? (a / 10000).toFixed(2) + ' ha' : Math.round(a) + ' m²'}`;
  }
  if (it.type === 'shape') {
    const p = it.obj.pts;
    let len = 0; for (let i = 1; i < p.length; i++) len += Math.hypot(p[i][0] - p[i - 1][0], p[i][1] - p[i - 1][1]);
    if (it.obj.type === 'area') {
      let a = 0; for (let i = 0, j = p.length - 1; i < p.length; j = i++) a += (p[j][0] + p[i][0]) * (p[j][1] - p[i][1]);
      s += `\nArea ${(Math.abs(a) / 2 / 10000).toFixed(2)} ha, ${p.length} points`;
    } else s += `\nLength ${len >= 1000 ? (len / 1000).toFixed(2) + ' km' : Math.round(len) + ' m'}`;
  }
  return s;
}
function zoomTo(it) {
  const [x, z] = centerOf(it);
  goTo(x, z, it.type === 'marker' ? 1.2 : null, it);
}
function goTo(x, z, s, it) {
  if (it && (it.type === 'shape' || it.type === 'feature')) {
    const bb = bboxOf(it.obj.pts.flat());
    s = Math.min(W2() / Math.max(60, bb[2] - bb[0]), H2() / Math.max(60, bb[3] - bb[1])) * 0.7;
  }
  view.x = x; view.z = z; view.s = s || 1;
  cam.tx = x; cam.tz = z; cam.ty = heightAt(x, z) * exag; cam.dist = Math.max(300, Math.min(20000, 900 / (s || 1)));
  need2d = need3d = true;
}

function bindPanel() {
  const edit = (k, v) => { if (!selected) return; if (selected.obj[k] === v) return; if (!editing) { pushUndo(); editing = true; } selected.obj[k] = v; changed(selected.type !== 'marker'); };
  // feature type and allegiance of the selected feature
  const sel = $('fFeature');
  for (const t of FEATURE_TYPES) { const o = document.createElement('option'); o.value = t.id; o.textContent = t.name; sel.appendChild(o); }
  sel.addEventListener('change', e => { edit('type', e.target.value); editing = false; });
  fillPicker($('fFaction'), FACTIONS, true, id => { if (selected && selected.type === 'feature') setAllegiance(selected.obj, id); });
  let editing = false;
  for (const [id, k] of [['fName', 'name'], ['fKind', 'kind'], ['fNote', 'note']]) {
    $(id).addEventListener('input', e => edit(k, e.target.value));
    $(id).addEventListener('blur', () => editing = false);
  }
  $('fColor').addEventListener('input', e => { edit('color', e.target.value); editing = false; });
  $('fDel').onclick = deleteSelected;
  $('fGo').onclick = () => selected && zoomTo(selected);
  $('fTp').onclick = () => {
    if (!selected) return;
    const [x, z] = centerOf(selected);
    const cmd = `/tp @s ${Math.round(x)} ${groundY(x, z) + 2} ${Math.round(z)}`;
    navigator.clipboard.writeText(cmd).then(() => flash('Copied ' + cmd), () => prompt('Teleport command', cmd));
  };
  $('noteFilter').addEventListener('input', refreshPanel);
}
function deleteSelected() {
  if (!selected) return;
  pushUndo();
  const o = selected.obj;
  edits.markers = edits.markers.filter(m => m !== o);
  edits.shapes = edits.shapes.filter(s => s !== o);
  edits.features = edits.features.filter(s => s !== o);
  selected = null;
  changed(true);
}
/** A row of colour-swatch buttons (feature types fill, factions ring). */
function fillPicker(el, items, ring, onPick) {
  el.innerHTML = '';
  for (const it of items) {
    const b = document.createElement('button');
    b.dataset.id = it.id;
    b.title = it.name;
    b.innerHTML = `<span class="sw${ring ? ' ring' : ''}"></span><span></span>`;
    b.firstChild.style[ring ? 'borderColor' : 'background'] = it.color;
    b.lastChild.textContent = it.name;
    b.onclick = () => onPick(it.id);
    el.appendChild(b);
  }
}
function markPicker(el, id) { for (const b of el.children) b.classList.toggle('on', b.dataset.id === id); }
function buildLegend() {
  const L = $('legend');
  L.innerHTML = '';
  const col = (title, items, ring) => {
    const d = document.createElement('div');
    d.innerHTML = `<h4>${title}</h4>`;
    for (const it of items) {
      const r = document.createElement('div'); r.className = 'it';
      r.innerHTML = `<span class="sw${ring ? ' ring' : ''}"></span><span></span>`;
      r.firstChild.style[ring ? 'borderColor' : 'background'] = ring ? it.color : hexA(it.color, 0.7);
      r.lastChild.textContent = it.name;
      d.appendChild(r);
    }
    L.appendChild(d);
  };
  col('Feature (fill)', FEATURE_TYPES, false);
  col('Allegiance (outline)', FACTIONS, true);
  L.hidden = !layers.legend;
}
function flash(msg) { $('sHover').textContent = msg; setTimeout(() => { if ($('sHover').textContent === msg) $('sHover').textContent = ''; }, 2500); }

// ------------------------------------------------------------------ input

function worldAt(sx, sy) { return mode === '2d' ? toWorld(sx, sy) : pick3d(sx, sy); }
function localXY(e) { const r = (mode === '2d' ? c2 : ov).getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; }

let drag = null, hoverTimer = 0;
function onDown(e) {
  const [sx, sy] = localXY(e), w = worldAt(sx, sy);
  if (e.button === 2 || e.button === 1) { drag = { kind: mode === '2d' ? 'pan' : 'pan3', sx, sy, moved: 0 }; return; }
  if (e.button !== 0) return;
  if (tool === 'select') {
    const hit = hitTest(sx, sy, w);
    if (hit) {
      select(hit);
      if (hit.type === 'marker') drag = { kind: 'move', obj: hit.obj, sx, sy, moved: 0, undone: false };
      else if (hit.type === 'feature' && w) drag = { kind: 'moveFeature', obj: hit.obj, last: w, sx, sy, moved: 0, undone: false };
      else drag = { kind: mode === '2d' ? 'pan' : 'orbit', sx, sy, moved: 0 };
    } else drag = { kind: mode === '2d' ? 'pan' : 'orbit', sx, sy, moved: 0, clear: true };
  } else if (tool === 'allegiance') {
    const hit = featureAt(w, mode === '2d' ? 7 / view.s : cam.dist * 0.008);
    if (hit) { select(hit); setAllegiance(hit.obj, curFaction); }
    else drag = { kind: mode === '2d' ? 'pan' : 'orbit', sx, sy, moved: 0 };
  } else if (tool === 'rect' || tool === 'circle') {
    if (!w) return;
    draft = { type: tool, a: w, b: null };
    drag = { kind: 'shapeDrag', sx, sy, moved: 0 };
  } else if (tool === 'poly') {
    if (!w) return;
    if (!draft) draft = { type: 'poly', pts: [] };
    if (e.detail >= 2) { finishDraft(); return; }
    draft.pts.push(w);
    need2d = need3d = true;
  } else if (tool === 'marker') {
    if (w) addMarker(w[0], w[1]);
  } else if (tool === 'path' || tool === 'area') {
    if (!w) return;
    if (!draft) draft = { type: tool, pts: [] };
    if (e.detail >= 2) { finishDraft(); return; }
    draft.pts.push(w);
    need2d = need3d = true;
  } else if (isBrush()) {
    if (!w) return;
    pushUndo();
    stroke = { x: w[0], z: w[1], y: groundY(w[0], w[1]) };
    dab(w[0], w[1]);
    changed(false);
    drag = { kind: 'brush', sx, sy, moved: 0 };
  }
}
function onMove(e) {
  const [sx, sy] = localXY(e);
  if (drag) {
    const dx = sx - drag.sx, dy = sy - drag.sy;
    drag.moved += Math.abs(dx) + Math.abs(dy);
    if (drag.kind === 'pan') { view.x -= dx / view.s; view.z -= dy / view.s; need2d = true; }
    else if (drag.kind === 'orbit') { cam.yaw -= dx * 0.005; cam.pitch = Math.max(0.06, Math.min(1.53, cam.pitch + dy * 0.005)); need3d = true; }
    else if (drag.kind === 'pan3') {
      // grab-the-ground panning: right is (cos yaw, -sin yaw), forward (away from the camera) is (-sin yaw, -cos yaw)
      const k = cam.dist * 0.0016, sn = Math.sin(cam.yaw), cs = Math.cos(cam.yaw), fk = 1 / Math.max(0.3, Math.sin(cam.pitch));
      cam.tx += -dx * k * cs + dy * k * fk * -sn;
      cam.tz += dx * k * sn + dy * k * fk * -cs;
      cam.ty = heightAt(cam.tx, cam.tz) * exag;
      need3d = true;
    } else if (drag.kind === 'move') {
      const w = worldAt(sx, sy);
      if (w && drag.moved > 3) {
        if (!drag.undone) { pushUndo(); drag.undone = true; }
        drag.obj.x = Math.round(w[0]); drag.obj.z = Math.round(w[1]);
        changed(false);
      }
    } else if (drag.kind === 'moveFeature') {
      const w = worldAt(sx, sy);
      if (w && drag.moved > 3) {
        if (!drag.undone) { pushUndo(); drag.undone = true; }
        const dx = Math.round(w[0] - drag.last[0]), dz = Math.round(w[1] - drag.last[1]);
        if (dx || dz) {
          for (const p of drag.obj.pts) { p[0] += dx; p[1] += dz; }
          if (drag.obj.geom === 'circle') { drag.obj.cx += dx; drag.obj.cz += dz; }
          drag.last = [drag.last[0] + dx, drag.last[1] + dz];
          dirty = true; $('sDirty').textContent = '● unsaved changes';
          need2d = need3d = true;
        }
      }
    } else if (drag.kind === 'shapeDrag') {
      const w = worldAt(sx, sy);
      if (w) draft.b = w;
      need2d = need3d = true;
    }
    drag.sx = sx; drag.sy = sy;
  }
  const w = (drag && (drag.kind === 'pan' || drag.kind === 'orbit' || drag.kind === 'pan3')) ? null : worldAt(sx, sy);
  hoverWorld = w;
  if (drag && drag.kind === 'brush' && w) { strokeTo(w[0], w[1]); }
  if (w) {
    const y = groundY(w[0], w[1]), [lat, lon] = toLatLon(w[0], w[1]);
    $('sPos').textContent = `x ${Math.round(w[0])}  y ${y}  z ${Math.round(w[1])}   ·   ${y - M.sea + M.base} m   ·   ${lat.toFixed(5)}, ${lon.toFixed(5)}`;
    clearTimeout(hoverTimer);
    hoverTimer = setTimeout(() => describeHover(w), 120);
  }
  if (isBrush() || draft) { need2d = true; need3d = true; }
}
function onUp() {
  if (drag && drag.clear && drag.moved < 4) select(null);
  if (drag && drag.kind === 'brush') { stroke = null; scheduleDrape(); }
  if (drag && drag.kind === 'move' && drag.undone) scheduleDrape();
  if (drag && drag.kind === 'moveFeature' && drag.undone) changed(true);
  if (drag && drag.kind === 'shapeDrag') finishFeatureDrag();
  drag = null;
}
function describeHover([x, z]) {
  let what = '';
  for (const b of buildings) if (x >= b.bb[0] && x <= b.bb[2] && z >= b.bb[1] && z <= b.bb[3] && inPoly(x, z, b.p)) { what = (b.name || 'Building') + (b.h ? ` · ${b.h} m tall` : ''); break; }
  if (!what) {
    let best = 12, bl = null;
    for (const l of lines) {
      if (!l.name || x < l.bb[0] - 12 || x > l.bb[2] + 12 || z < l.bb[1] - 12 || z > l.bb[3] + 12) continue;
      for (let k = 0; k + 3 < l.p.length; k += 2) { const d = segDist(x, z, l.p[k], l.p[k + 1], l.p[k + 2], l.p[k + 3]); if (d < best) { best = d; bl = l; } }
    }
    if (bl) what = bl.name;
  }
  if (!what) for (let i = areas.length - 1; i >= 0; i--) {
    const a = areas[i];
    if (!a.name || x < a.bb[0] || x > a.bb[2] || z < a.bb[1] || z > a.bb[3]) continue;
    if (a.rings.some(r => inPoly(x, z, r))) { what = a.name; break; }
  }
  $('sHover').textContent = what;
}
function onWheel(e) {
  e.preventDefault();
  const f = Math.exp(-e.deltaY * 0.0015);
  if (mode === '2d') {
    const [sx, sy] = localXY(e), [wx, wz] = toWorld(sx, sy);
    view.s = Math.max(0.01, Math.min(16, view.s * f));
    const [nx, nz] = toWorld(sx, sy);
    view.x += wx - nx; view.z += wz - nz;
    need2d = true;
  } else {
    cam.dist = Math.max(60, Math.min(60000, cam.dist / f));
    need3d = true;
  }
}

function setMode(m) {
  if (m === mode) return;
  if (m === '3d' && !gl && !initGL()) return;
  // carry the view across
  if (m === '3d') { cam.tx = view.x; cam.tz = view.z; cam.ty = heightAt(view.x, view.z) * exag; cam.dist = Math.max(400, Math.min(40000, 700 / view.s)); }
  else { view.x = cam.tx; view.z = cam.tz; view.s = Math.max(0.01, Math.min(16, 700 / cam.dist)); }
  mode = m;
  c2.hidden = m !== '2d'; cgl.hidden = ov.hidden = m !== '3d';
  document.querySelectorAll('[data-view]').forEach(b => b.classList.toggle('on', b.dataset.view === m));
  resize();
}

function bindInput() {
  for (const c of [c2, ov]) {
    c.addEventListener('mousedown', onDown);
    c.addEventListener('wheel', onWheel, { passive: false });
    c.addEventListener('contextmenu', e => e.preventDefault());
    c.addEventListener('mouseleave', () => { hoverWorld = null; need2d = need3d = true; });
  }
  window.addEventListener('mousemove', onMove);
  window.addEventListener('mouseup', onUp);
  window.addEventListener('resize', resize);
  document.querySelectorAll('[data-tool]').forEach(b => b.onclick = () => setTool(b.dataset.tool));
  document.querySelectorAll('[data-view]').forEach(b => b.onclick = () => setMode(b.dataset.view));
  document.querySelectorAll('[data-layer]').forEach(c => c.onchange = () => {
    layers[c.dataset.layer] = c.checked;
    if (['shade', 'contours', 'edited'].includes(c.dataset.layer)) renderBase(0, 0, M.eW - 1, M.eH - 1);
    if (c.dataset.layer === 'legend') $('legend').hidden = !c.checked;
    drapeDirty = true; need2d = need3d = true;
  });
  $('radius').oninput = $('strength').oninput = () => { updateBrushUi(); need2d = need3d = true; };
  $('exag').oninput = () => { exag = +$('exag').value; $('exagOut').textContent = exag + '×'; cam.ty = heightAt(cam.tx, cam.tz) * exag; need3d = true; };
  $('undo').onclick = undo; $('redo').onclick = redo;
  $('save').onclick = save;
  $('export').onclick = () => {
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([JSON.stringify(edits, null, 1)], { type: 'application/json' }));
    a.download = 'map-edits.json'; a.click();
  };
  $('import').onclick = () => $('importFile').click();
  $('importFile').onchange = async e => {
    const f = e.target.files[0]; if (!f) return;
    try {
      const o = JSON.parse(await f.text());
      pushUndo();
      edits = normalize(o);
      selected = null;
      rebuildTerrain();
      changed(true);
    } catch (err) { alert('That file is not a map-edits file: ' + err); }
    e.target.value = '';
  };
  $('helpBtn').onclick = () => $('help').hidden = false;
  $('helpClose').onclick = () => { $('help').hidden = true; localStorage.setItem('corinthioMapHelp', '1'); };
  $('search').addEventListener('change', e => {
    const q = e.target.value.trim().toLowerCase(); if (!q) return;
    const hit = towns.find(t => t.name.toLowerCase() === q) || named.find(n => n.name.toLowerCase() === q)
      || towns.find(t => t.name.toLowerCase().includes(q)) || named.find(n => n.name.toLowerCase().includes(q));
    if (hit) { goTo(hit.x, hit.z, towns.includes(hit) ? 0.25 : 1.2); flash(hit.name); }
    else flash('No place called "' + e.target.value + '"');
  });
  window.addEventListener('keydown', e => {
    const typing = ['INPUT', 'TEXTAREA'].includes(document.activeElement.tagName);
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 's') { e.preventDefault(); save(); return; }
    if (typing) { if (e.key === 'Escape') document.activeElement.blur(); return; }
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z') { e.preventDefault(); e.shiftKey ? redo() : undo(); return; }
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'y') { e.preventDefault(); redo(); return; }
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    const k = e.key.toLowerCase();
    const map = { v: 'select', m: 'marker', p: 'path', a: 'area', r: 'raise', l: 'lower', f: 'flatten', s: 'smooth', b: 'rect', c: 'circle', g: 'poly', y: 'allegiance' };
    if (map[k]) setTool(map[k]);
    else if (k === 't') setMode(mode === '2d' ? '3d' : '2d');
    else if (k === 'enter') finishDraft();
    else if (k === 'escape') { if (draft) { draft = null; need2d = need3d = true; } else select(null); }
    else if (k === 'backspace' && draft && draft.pts) { draft.pts.pop(); if (!draft.pts.length) draft = null; need2d = need3d = true; }
    else if (k === 'delete' || k === 'backspace') deleteSelected();
    else if (k === '[' || k === ']') { $('radius').value = +$('radius').value + (k === ']' ? 8 : -8); updateBrushUi(); need2d = need3d = true; }
  });
  // browsers may drop big canvases in background tabs: repaint when the page or the canvas comes back
  base.addEventListener('contextrestored', () => renderBase(0, 0, M.eW - 1, M.eH - 1));
  c2.addEventListener('contextrestored', () => need2d = true);
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) return;
    if (baseCtx.getImageData(M.eW >> 1, M.eH >> 1, 1, 1).data[3] === 0) renderBase(0, 0, M.eW - 1, M.eH - 1);
    need2d = need3d = true;
  });
  window.addEventListener('beforeunload', e => { if (dirty) { e.preventDefault(); e.returnValue = ''; } });
}

function normalize(o) {
  const n = { version: 1, markers: [], shapes: [], features: [], terrain: [] };
  for (const f of o.features || []) if (Array.isArray(f.pts) && f.pts.length >= 3) {
    const g = { id: f.id || uid(), geom: ['rect', 'circle'].includes(f.geom) ? f.geom : 'poly', pts: f.pts,
      type: f.type || FEATURE_TYPES[0].id, faction: f.faction || 'none', name: f.name || '', note: f.note || '' };
    if (g.geom === 'circle') { g.cx = +f.cx; g.cz = +f.cz; g.r = +f.r; }
    n.features.push(g);
  }
  for (const m of o.markers || []) n.markers.push({ id: m.id || uid(), x: +m.x, z: +m.z, name: m.name || '', kind: m.kind || 'note', color: m.color || '#e8b931', note: m.note || '' });
  for (const s of o.shapes || []) if (Array.isArray(s.pts)) n.shapes.push({ id: s.id || uid(), type: s.type === 'area' ? 'area' : 'path', pts: s.pts, name: s.name || '', kind: s.kind || '', color: s.color || '#ffd34d', note: s.note || '' });
  for (const t of o.terrain || []) if ('rlfs'.includes(t.t)) n.terrain.push(t);
  return n;
}

async function save() {
  try {
    const r = await fetch('/data/edits', { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(edits, null, 1) });
    if (!r.ok) throw new Error(await r.text());
    dirty = false;
    $('sDirty').textContent = '';
    flash('Saved map-edits.json');
  } catch (err) { alert('Could not save: ' + err.message + '\nIs the map server (gradlew corinthioMap) still running?'); }
}

// ------------------------------------------------------------------ start

function frame() {
  if (mode === '2d' && need2d) draw2d();
  if (mode === '3d' && gl && need3d) draw3d();
  requestAnimationFrame(frame);
}

(async function main() {
  try {
    M = await (await fetch('/data/meta')).json();
    const [eb, fj, ej] = await Promise.all([
      fetch('/data/elev').then(r => r.arrayBuffer()),
      fetch('/data/features').then(r => r.json()),
      fetch('/data/edits').then(r => r.json())]);
    E = new Int16Array(eb);
    H = new Float32Array(E.length);
    F = fj;
    edits = normalize(ej);
    prepFeatures();
    base = document.createElement('canvas'); base.width = M.eW; base.height = M.eH;
    baseCtx = base.getContext('2d'); baseImg = baseCtx.createImageData(M.eW, M.eH);
    for (let i = 0; i < E.length; i++) H[i] = E[i];
    for (const op of edits.terrain) applyOp(op);
    renderBase(0, 0, M.eW - 1, M.eH - 1);
    bindInput(); bindPanel();
    fillPicker($('featPick'), FEATURE_TYPES, false, id => {
      curType = id; markPicker($('featPick'), id);
      if (!['rect', 'circle', 'poly'].includes(tool)) setTool('rect');
      need2d = need3d = true;
    });
    fillPicker($('facPick'), FACTIONS, true, id => {
      curFaction = id; markPicker($('facPick'), id);
      if (tool !== 'allegiance' && !['rect', 'circle', 'poly'].includes(tool)) setTool('allegiance');
    });
    markPicker($('featPick'), curType); markPicker($('facPick'), curFaction);
    buildLegend();
    resize(); fitAll(); setTool('select'); refreshPanel();
    $('exagOut').textContent = '1×';
    $('loading').remove();
    // link to a view: #at=x,z,zoom (zoom = screen pixels per block) and &3d
    const hash = new URLSearchParams(location.hash.slice(1));
    if (hash.has('at')) { const [x, z, s] = hash.get('at').split(',').map(Number); goTo(x, z, s || 1); }
    if (hash.has('3d')) setMode('3d');
    if (!localStorage.getItem('corinthioMapHelp') && !hash.has('nohelp')) $('help').hidden = false;
    requestAnimationFrame(frame);
  } catch (err) {
    $('loading').textContent = 'Could not load the map: ' + err + ' (start it with: gradlew corinthioMap)';
    console.error(err);
  }
})();
