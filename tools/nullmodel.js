/* 0.125: Null's looks, after the user's four pictures. Runs INSIDE Blockbench (an empty "Generic Model" project): it builds the
 * cubes, paints their pictures and leaves the project open, to be looked at and saved there as tools/null_blockbench.bbmodel;
 * then tools/nullexport.py puts it into the mod. Pieces: NB.start(), NB.body(), NB.hair(), NB.finish().
 * Model space, in pixels: +Y up, +X HIS RIGHT, -Z ahead. Groups are named after what they follow (FighterSkin.java); the
 * 'base_' cubes are the body Epic Fight draws, only there to be looked at.
 */
(() => {
const SIZE = 1024, K = 4;
const c = h => [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4, 6), 16), 255];
const SKIN = [c('B98467'), c('D3A184'), c('EABF9F'), c('F5D2B5')], LINE = c('8E5F49'), SCAR = c('C68C70');
const HAIR = [c('8F89B4'), c('B9B3D4'), c('D6D1E8'), c('EBE8F5'), c('FBFAFF')], SHAVED = [c('B3ADCB'), c('C6C1DA'), c('D3CEE4')];
const SHIRT = [c('0D0D12'), c('16171E'), c('20222B'), c('2D303C'), c('3D4150')];
const PANTS = [c('777A8C'), c('9A9CAD'), c('B7B9C7'), c('CCCED9'), c('DFE0E9')];
const SASH = [c('101118'), c('1C1E28'), c('2A2D3A'), c('3B3F50')], SHOE = [c('0C0C11'), c('17181F'), c('252731'), c('3A3D4A')];

// one row of random numbers for each name: the same model every time
let seed = 1;
const rnd = () => { seed = (seed + 0x6D2B79F5) | 0; let t = Math.imul(seed ^ (seed >>> 15), 1 | seed); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
const uni = (a, b) => a + (b - a) * rnd(), pick = a => a[Math.floor(rnd() * a.length)];
const sow = s => { seed = 7; for (const q of s) seed = Math.imul(seed ^ q.charCodeAt(0), 16777619); };
const clamp = (v, a, b) => Math.min(b, Math.max(a, v));

function sheet(w, h) { const e = document.createElement('canvas'); e.width = w; e.height = h; return { e, x: e.getContext('2d'), w, h }; }
let skin, atlas, shelf, texSkin, texParts, groups, count;

// ================================================================= the painted body (a common 64 x 64 skin, four times the size)
function region(u, v, w, h) {
    const x0 = u * K, y0 = v * K, W = w * K, H = h * K;
    const put = (x, y, col) => { if (x < 0 || y < 0 || x >= W || y >= H) return; skin.x.fillStyle = `rgb(${col[0]},${col[1]},${col[2]})`; skin.x.fillRect(x0 + x, y0 + y, 1, 1); };
    return { W, H, put, fill: (a, b, d, f, col) => { for (let y = b; y <= f; y++) for (let x = a; x <= d; x++) put(x, y, col); } };
}
const limb = (u, v, w = 4, h = 12, d = 4) => ({ right: region(u, v + d, d, h), front: region(u + d, v + d, w, h), left: region(u + d + w, v + d, d, h), back: region(u + 2 * d + w, v + d, w, h), top: region(u + d, v, w, d), bottom: region(u + d + w, v, w, d) });
function stroke(r, x0, y0, x1, y1, col, thick = 1) {
    const n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0), 1);
    for (let i = 0; i <= n; i++) for (let t = 0; t < thick; t++) r.put(Math.round(x0 + (x1 - x0) * i / n), Math.round(y0 + (y1 - y0) * i / n) + t, col);
}
function paintSkin() {
    const h = limb(0, 0, 8, 8, 8);
    for (const n in h) h[n].fill(0, 0, 31, 31, SKIN[2]);
    const f = h.front, both = (y, d, col) => { f.put(16 + d, y, col); f.put(15 - d, y, col); };
    const span = (y0, y1, d0, d1, col) => { for (let y = y0; y <= y1; y++) for (let d = d0; d <= d1; d++) both(y, d, col); };
    span(0, 1, 0, 15, HAIR[1]); span(2, 4, 0, 15, SKIN[1]); span(5, 5, 4, 15, SKIN[1]);
    span(12, 31, 15, 15, SKIN[1]); span(24, 31, 14, 14, SKIN[1]); span(28, 31, 12, 13, SKIN[1]); span(30, 31, 8, 11, SKIN[1]); // the jaw
    span(31, 31, 0, 7, SKIN[1]);
    // the brows, low towards the nose
    for (let d = 2; d <= 12; d++) { const y = 15 - Math.round((d - 2) * 0.3); both(y, d, HAIR[d < 5 ? 0 : 1]); if (d < 11) both(y - 1, d, HAIR[1]); }
    span(16, 16, 3, 5, SKIN[1]);
    // the eyes: light blue, half closed by a straight dark lid
    const lid = c('2B2536');
    span(18, 20, 4, 10, c('F3F6FC')); both(20, 10, SKIN[1]);
    span(18, 20, 5, 8, c('3E9FE0')); span(18, 18, 5, 8, c('2467B4')); span(20, 20, 6, 7, c('A6ECFF')); span(19, 19, 5, 5, c('7FD6FA')); span(19, 19, 8, 8, c('7FD6FA'));
    span(18, 19, 6, 7, c('12305F'));
    f.put(16 + 8, 18, c('FFFFFF')); f.put(15 - 5, 18, c('FFFFFF'));
    for (let d = 3; d <= 11; d++) both(d > 8 ? 16 : 17, d, lid);
    both(17, 9, lid); both(17, 10, lid); both(18, 3, lid); both(18, 11, lid); both(17, 12, lid);
    span(21, 21, 5, 9, LINE); span(22, 22, 5, 8, SKIN[1]);
    // (no nose and no mouth: the user's wish)
    // the scars: a slash over each cheek, more of them on his right
    stroke(f, 0, 22, 6, 26, SCAR); stroke(f, 2, 27, 5, 22, SCAR); stroke(f, 25, 25, 30, 23, SCAR); stroke(f, 8, 28, 9, 31, SCAR); stroke(f, 21, 7, 25, 12, SCAR);
    for (const n of ['right', 'left']) { // (q: column 0 = the back edge)
        const a = h[n], q = (x, y, col) => a.put(n === 'right' ? x : 31 - x, y, col), box = (x0, y0, x1, y1, col) => { for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) q(x, y, col); };
        box(0, 0, 31, 7, HAIR[1]); box(0, 0, 21, 12, HAIR[1]);
        for (let y = 12; y <= 25; y++) for (let x = 0; x <= 11 - Math.max(0, y - 20); x++) q(x, y, SHAVED[(x * 7 + y * 5) % 11 === 0 ? 0 : y > 21 ? 1 : 2]); // cropped short behind the ear
        box(0, 26, 10, 31, SKIN[1]); box(11, 26, 13, 31, SKIN[1]); box(10, 30, 31, 31, SKIN[1]);
        const line = (x0, y0, x1, y1) => { const m = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)); for (let i = 0; i <= m; i++) q(Math.round(x0 + (x1 - x0) * i / m), Math.round(y0 + (y1 - y0) * i / m), SCAR); };
        if (n === 'right') { line(24, 11, 29, 20); line(29, 12, 25, 21); line(23, 25, 28, 30); }
        else { line(24, 24, 30, 21); line(26, 19, 28, 27); }
    }
    const b = h.back; b.fill(0, 0, 31, 31, HAIR[1]);
    for (let y = 14; y <= 26; y++) for (let x = 0; x < 32; x++) b.put(x, y, SHAVED[(x * 7 + y * 5) % 11 === 0 ? 0 : y > 21 ? 1 : 2]);
    b.fill(0, 27, 31, 31, SKIN[1]); h.top.fill(0, 0, 31, 31, HAIR[2]); h.bottom.fill(0, 0, 31, 31, SKIN[1]);

    const t = limb(16, 16, 8, 12, 4);
    for (const n in t) t[n].fill(0, 0, 31, 47, SHIRT[1]);
    for (let y = 0; y < 4; y++) for (let x = 0; x < 32; x++) if (Math.abs(x - 15.5) < 8.5 - y * y * 0.45) t.front.put(x, y, y === 0 ? SKIN[0] : SKIN[1]); // the round neck
    for (let y = 18; y < 44; y++) { t.front.put(15, y, SHIRT[0]); t.front.put(16, y, SHIRT[0]); }
    t.top.fill(8, 3, 23, 15, SKIN[1]);

    for (const [u, v, right] of [[40, 16, true], [32, 48, false]]) {
        const a = limb(u, v);
        for (const n in a) {
            a[n].fill(0, 0, 15, 47, SKIN[2]);
            if (n === 'top') { a[n].fill(0, 0, 15, 15, SHIRT[2]); continue; }
            if (n === 'bottom') { a[n].fill(0, 0, 15, 15, SKIN[1]); continue; }
            a[n].fill(0, 0, 15, 20, SHIRT[1]); a[n].fill(0, 21, 15, 22, SKIN[0]); a[n].fill(0, 27, 15, 28, SKIN[1]); a[n].fill(0, 42, 15, 47, SKIN[1]);
        }
    }
    for (const [u, v] of [[0, 16], [16, 48]]) {
        const a = limb(u, v);
        for (const n in a) {
            a[n].fill(0, 0, 15, 47, PANTS[2]);
            if (n === 'top') continue;
            if (n === 'bottom') { a[n].fill(0, 0, 15, 15, SHOE[0]); continue; }
            a[n].fill(0, 41, 15, 42, SKIN[1]); a[n].fill(0, 43, 15, 47, SHOE[1]); a[n].fill(0, 43, 15, 43, SHOE[3]);
        }
    }
}

// ================================================================= the parts in relief
function group(name) {
    if (groups[name]) return groups[name];
    const at = { head: [0, 24, 0], torso: [0, 12, 0], root: [0, 12, 0], arm_R: [5, 22, 0], arm_L: [-5, 22, 0], leg_R: [2, 12, 0], leg_L: [-2, 12, 0], base: [0, 0, 0] }[name];
    return groups[name] = new Group({ name, origin: at }).init();
}
const SIDES = ['north', 'south', 'east', 'west', 'up', 'down'];
function place(w, h) {
    if (shelf[0] + w > SIZE) { shelf[0] = 0; shelf[1] += shelf[2]; shelf[2] = 0; }
    const at = [shelf[0], shelf[1]];
    if (at[1] + h > SIZE) throw new Error('the picture of the parts is full');
    shelf[0] += w; shelf[2] = Math.max(shelf[2], h);
    return at;
}
/** paint(side, i, j, w, h, p) -> colour of a texel; p = its point at rest (pixels, before the turn). */
function cube(g, name, a, b, paint, turn = [0, 0, 0], pivot = null, skip = [], hair = 0.012) {
    const lo = a.map((q, i) => Math.min(q, b[i])), hi = a.map((q, i) => Math.max(q, b[i]));
    const d = hair * (count++ % 9 + 1); // (no two sides on the same plane: they would flicker)
    for (let i = 0; i < 3; i++) { lo[i] -= d; hi[i] += d; }
    const faces = {};
    for (const s of SIDES) {
        if (skip.includes(s)) { faces[s] = { uv: [0, 0, 0, 0], texture: null }; continue; }
        const ax = s === 'north' || s === 'south' ? [0, 1] : s === 'east' || s === 'west' ? [2, 1] : [0, 2];
        const w = Math.max(1, Math.round((hi[ax[0]] - lo[ax[0]]) * K)), h = Math.max(1, Math.round((hi[ax[1]] - lo[ax[1]]) * K));
        const [px, py] = place(w, h); sow(name + s);
        const im = atlas.x.createImageData(w, h);
        for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) {
            const u = (i + .5) / w, v = (j + .5) / h, p = [0, 0, 0];
            if (ax[1] === 1) p[1] = hi[1] + (lo[1] - hi[1]) * v; else { p[1] = s === 'up' ? hi[1] : lo[1]; p[2] = s === 'up' ? lo[2] + (hi[2] - lo[2]) * v : hi[2] + (lo[2] - hi[2]) * v; }
            if (s === 'north') { p[0] = hi[0] + (lo[0] - hi[0]) * u; p[2] = lo[2]; } else if (s === 'south') { p[0] = lo[0] + (hi[0] - lo[0]) * u; p[2] = hi[2]; }
            else if (s === 'east') { p[2] = hi[2] + (lo[2] - hi[2]) * u; p[0] = hi[0]; } else if (s === 'west') { p[2] = lo[2] + (hi[2] - lo[2]) * u; p[0] = lo[0]; } else p[0] = lo[0] + (hi[0] - lo[0]) * u;
            im.data.set(paint(s, i, j, w, h, p), (j * w + i) * 4);
        }
        atlas.x.putImageData(im, px, py);
        faces[s] = { uv: [px, py, px + w, py + h], texture: texParts.uuid };
    }
    return raw(g, name, lo, hi, faces, turn, pivot);
}
function raw(g, name, from, to, faces, turn, pivot) {
    const o = pivot || from.map((q, i) => (q + to[i]) / 2);
    const e = new Cube({ name, box_uv: false, autouv: 0, from, to, origin: o, rotation: turn, faces }).addTo(group(g)).init();
    for (const s of SIDES) if (faces[s].texture === null) e.faces[s].texture = null;
    return e;
}
/** As written on his right (+x), and the same on his left. */
function pair(part, name, a, b, paint, turn = [0, 0, 0], pivot = null, skip = []) {
    const limbs = part === 'arm' || part === 'leg', f = v => v && [-v[0], v[1], v[2]], flip = s => ({ east: 'west', west: 'east' }[s] || s);
    cube(limbs ? part + '_R' : part, name + '_r', a, b, paint, turn, pivot, skip);
    cube(limbs ? part + '_L' : part, name + '_l', f(a), f(b), paint, [turn[0], -turn[1], -turn[2]], f(pivot), skip.map(flip));
}
/** A rounded box: two boxes across each other, the corners left out. */
function puff(part, name, a, b, r, paint, turn, pivot, skip) {
    const go = part === 'arm' || part === 'leg' || part === 'both' ? pair : cube, g = part === 'both' ? 'torso' : part;
    go(g, name + '_x', [a[0], a[1], a[2] + r], [b[0], b[1], b[2] - r], paint, turn, pivot, skip);
    go(g, name + '_z', [a[0] + r, a[1], a[2]], [b[0] - r, b[1], b[2]], paint, turn, pivot, skip);
}

// ----------------------------------------------------------------- what they are painted with
const flat = col => () => col;
const near = (q, line) => { // how far a point is from a bent line, and whether it lies under it
    let best = 9, under = false;
    for (let i = 0; i + 1 < line.length; i++) {
        const [ax, ay] = line[i], [bx, by] = line[i + 1], dx = bx - ax, dy = by - ay, k = clamp(((q[0] - ax) * dx + (q[1] - ay) * dy) / (dx * dx + dy * dy), 0, 1);
        const d = Math.hypot(q[0] - ax - k * dx, q[1] - ay - k * dy);
        if (d < best) { best = d; under = q[1] < ay + k * dy; }
    }
    return [best, under];
};
// the folds of the trousers: (outwards from the middle | from the front to the back, height)
const FOLD_FRONT = [[[0.9, 10.9], [2.2, 10.1], [3.4, 10.0]], [[4.9, 9.4], [3.9, 8.3], [2.9, 8.0]], [[0.4, 7.7], [1.4, 6.5], [2.6, 6.2]], [[5.2, 5.6], [4.3, 4.4], [3.2, 4.0]], [[0.8, 4.2], [1.5, 3.0], [2.4, 2.6]]];
const FOLD_BACK = [[[0.6, 10.2], [1.9, 9.1], [3.5, 8.9]], [[4.9, 7.4], [3.6, 6.3], [2.3, 6.2]], [[0.6, 4.9], [1.7, 3.7], [2.8, 3.4]]];
const FOLD_SIDE = [[[-2.6, 10.4], [-0.9, 9.3], [0.8, 9.2]], [[2.9, 7.9], [1.4, 6.6], [0.0, 6.4]], [[-3.0, 5.3], [-1.6, 4.0], [-0.2, 3.7]]];
function pants(s, i, j, w, h, p) {
    if (s === 'up') return PANTS[2]; if (s === 'down') return PANTS[1];
    const out = Math.abs(p[0]), front = s === 'north', across = front || s === 'south', q = across ? [out, p[1]] : [p[2], p[1]];
    let t = 3;
    if (across) t = out < 0.32 ? 0 : out < 0.6 ? 1 : out > 4.5 ? 2 : front && out > 1.2 && out < 3.2 ? 4 : 3; else t = p[2] < -1.4 ? 3 : p[2] > 1.7 ? 2 : 3;
    if ((s === 'west') === (p[0] > 0) && !across) t = 1;
    if (p[1] < 2.6 && (i % 4 === 1)) t -= 1;
    for (const f of across ? front ? FOLD_FRONT : FOLD_BACK : FOLD_SIDE) { const [d, under] = near(q, f); if (d < 0.13) return PANTS[1]; if (d < 0.5 && under) t = Math.min(t, 2); }
    return PANTS[clamp(t, 0, 4)];
}
function band(s, i, j, w, h, p) { // the high waist: loose, falling in straight folds
    if (s === 'up' || s === 'down') return PANTS[1];
    const a = s === 'north' || s === 'south' ? p[0] : p[2] + 7, k = ((a * 1.15) % 1 + 1) % 1;
    if (j === 0) return PANTS[4];
    return PANTS[k < 0.16 ? 1 : k < 0.42 ? 2 : k > 0.8 ? 4 : 3];
}
const shirt = (light, lines = []) => (s, i, j, w, h, p) => { // tight and black: a soft shine on what stands out
    if (s === 'down') return SHIRT[0]; if (s === 'up') return SHIRT[clamp(light + 1, 0, 4)];
    const q = [Math.abs(p[0]), p[1]];
    if (s === 'north' || s === 'south') for (const l of lines) if (near(q, l)[0] < 0.14) return SHIRT[0];
    let t = light;
    if (j < h * 0.35) t++;
    if (j >= h - 1 || i === 0 || i === w - 1) t--;
    if ((s === 'east' || s === 'west') && p[2] > 0.5) t--;
    return SHIRT[clamp(t, 0, 4)];
};
const flesh = (light = 2) => (s, i, j, w, h, p) => {
    if (s === 'down') return SKIN[0]; if (s === 'up') return SKIN[2];
    let t = light;
    if (j >= h - 1 || s === 'south' && i < w * 0.3) t = 1;
    return SKIN[t];
};
const sash = (s, i, j, w, h) => s === 'down' ? SASH[0] : SASH[j === 0 ? 3 : j === h - 1 ? 0 : (i * 3 + j * 5) % 13 === 0 ? 2 : 1];
const shoe = (s, i, j, w, h) => s === 'down' ? SHOE[0] : s === 'up' ? SHOE[2] : SHOE[j === h - 1 ? 0 : j === 0 ? 3 : 1];
/** A lock: nearly white, a thin violet line along its edges, violet underneath. (Its length runs along z, the tip at +z; up = away from the head.) */
const strand = tone => (s, i, j, w, h) => {
    if (s === 'down') return HAIR[1];
    if (s === 'up') return HAIR[w > 4 && (i === 0 || i === w - 1) ? 2 : w > 6 && i === (w >> 1) - 1 ? 3 : tone];
    return HAIR[s === 'south' ? 3 : 2];
};
const tuft = (s, i, j, w, h, p) => { const k = (Math.floor(p[0] * 2.3 + 40) * 7 + Math.floor(p[2] * 2.1 + 40) * 3) % 5; return HAIR[s === 'down' ? 0 : k === 0 ? 2 : k < 4 ? 3 : 4]; };

// ================================================================= the pieces
const NB = {};
NB.start = () => {
    [...Outliner.root].forEach(q => q.remove()); [...Texture.all].forEach(q => q.remove());
    Project.texture_width = Project.texture_height = SIZE; Project.name = 'null';
    skin = sheet(64 * K, 64 * K); atlas = sheet(SIZE, SIZE); shelf = [0, 0, 0]; groups = {}; count = 0;
    paintSkin();
    texSkin = new Texture({ name: 'null_skin.png', id: '0' }).fromDataURL(skin.e.toDataURL()).add(false);
    texParts = new Texture({ name: 'null_parts.png', id: '1' }).fromDataURL(atlas.e.toDataURL()).add(false);
    const S = SIZE / 64, uv = (...q) => ({ uv: q.map(t => t * S), texture: texSkin.uuid });
    const base = (name, u, v, a, b, w, h, d) => raw('base', 'base_' + name, a, b, { east: uv(u, v + d, u + d, v + d + h), north: uv(u + d, v + d, u + d + w, v + d + h), west: uv(u + d + w, v + d, u + 2 * d + w, v + d + h),
        south: uv(u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h), up: uv(u + d + w, v + d, u + d, v), down: uv(u + d + w, v, u + d + 2 * w, v + d) }, [0, 0, 0]);
    base('head', 0, 0, [-4, 24, -4], [4, 32, 4], 8, 8, 8); base('body', 16, 16, [-4, 12, -2], [4, 24, 2], 8, 12, 4);
    base('arm_r', 40, 16, [4, 12, -2], [8, 24, 2], 4, 12, 4); base('arm_l', 32, 48, [-8, 12, -2], [-4, 24, 2], 4, 12, 4);
    base('leg_r', 0, 16, [0, 0, -2], [4, 12, 2], 4, 12, 4); base('leg_l', 16, 48, [-4, 0, -2], [0, 12, 2], 4, 12, 4);
};
NB.body = () => {
    const T = 'torso', R = 'root';
    // ------------------------------------------------------------- the chest, under the tight shirt
    pair(T, 'pec', [0.1, 19.7, -2.62], [3.95, 22.7, -1.9], shirt(2, [[[0.3, 20.0], [2.0, 19.8], [3.7, 20.7]]]));
    pair(T, 'pec_low', [0.35, 19.2, -2.5], [3.3, 19.9, -1.9], shirt(1));
    pair(T, 'pec_top', [0.6, 22.6, -2.42], [3.9, 23.3, -1.9], shirt(2));
    for (const [i, y] of [17.6, 16.0, 14.4].entries()) pair(T, 'ab_' + i, [0.12, y, -2.32 + i * 0.04], [1.62, y + 1.4, -1.9], shirt(2));
    pair(T, 'oblique', [1.85, 14.4, -2.2], [3.95, 18.9, -1.9], shirt(1, [[[1.9, 18.2], [3.9, 17.2]], [[1.9, 16.8], [3.9, 15.8]], [[1.9, 15.4], [3.9, 14.6]]]));
    pair(T, 'back_wing', [0.35, 18.6, 1.9], [3.98, 23.3, 2.5], shirt(2, [[[0.5, 21.5], [2.0, 20.4], [3.8, 20.9]], [[1.6, 23.2], [2.2, 21.9]]]));
    pair(T, 'back_low', [0.3, 14.2, 1.9], [2.6, 18.7, 2.3], shirt(1));
    pair(T, 'flank', [3.85, 14.4, -1.7], [4.22, 22.4, 1.7], shirt(1));
    pair(T, 'trapezius', [1.3, 23.8, -1.5], [3.9, 24.45, 1.8], shirt(2), [0, 0, -7], [1.3, 24.4, 0]);
    cube(T, 'collar_back', [-1.9, 23.6, 1.3], [1.9, 24.5, 2.25], shirt(2));
    cube(T, 'neck', [-1.8, 23.3, -1.7], [1.8, 24.9, 1.5], flesh(1), [0, 0, 0], null, ['up', 'down']);
    // ------------------------------------------------------------- the high waist, tied with a black ribbon
    puff(R, 'waistband', [-4.75, 11.3, -2.85], [4.75, 14.25, 2.85], 0.5, band);
    puff(R, 'hips', [-4.85, 9.9, -2.8], [4.85, 11.6, 2.8], 0.45, pants);
    puff(R, 'ribbon', [-4.92, 12.35, -3.02], [4.92, 13.15, 3.02], 0.5, sash);
    cube(R, 'bow_knot', [-0.5, 12.2, -3.75], [0.5, 13.3, -2.9], sash);
    pair(R, 'bow_loop', [0.35, 12.45, -3.6], [2.15, 13.35, -3.05], sash, [0, 0, 16], [0.4, 12.8, -3.3]);
    pair(R, 'bow_loop_end', [1.75, 12.3, -3.5], [2.45, 13.5, -3.1], sash, [0, 0, 16], [0.4, 12.8, -3.3]);
    pair(R, 'bow_tail', [0.15, 10.5, -3.55], [0.85, 12.6, -3.2], sash, [-4, 0, 17], [0.3, 12.6, -3.3]);
    pair(R, 'bow_tail_end', [0.25, 9.2, -3.5], [1.05, 10.7, -3.18], sash, [-4, 0, 22], [0.3, 12.6, -3.3]);
    // ------------------------------------------------------------- the arms: short sleeves full of muscle, bare below
    puff('arm', 'sleeve', [3.8, 18.9, -2.3], [8.3, 24.2, 2.3], 0.45, shirt(2));
    pair('arm', 'deltoid', [6.6, 20.4, -1.75], [8.6, 23.7, 1.75], shirt(3));
    puff('arm', 'sleeve_hem', [3.72, 18.6, -2.4], [8.4, 19.15, 2.4], 0.45, shirt(1));
    pair('arm', 'biceps', [4.3, 18.02, -2.25], [7.7, 18.75, 2.2], flesh());
    puff('arm', 'upper_skin', [3.88, 17.2, -2.12], [8.12, 18.7, 2.12], 0.4, flesh());
    puff('arm', 'forearm', [3.8, 14.7, -2.2], [8.2, 17.4, 2.2], 0.45, flesh());
    pair('arm', 'forearm_muscle', [7.4, 15.4, -1.5], [8.42, 17.3, 1.5], flesh(2));
    pair('arm', 'wrist', [3.95, 13.6, -2.08], [8.08, 14.9, 2.08], flesh(1));
    const T90 = [0, 90, 0], PV = [6, 12.8, 0]; // (the closed fingers face his side)
    const fingers = (s, i, j, w, h) => { if (s === 'down') return SKIN[0]; if (s === 'up') return SKIN[2]; const n = Math.max(3, Math.round(w / 4)); return s === 'north' || s === 'south' ? i % n === n - 1 ? LINE : SKIN[j < 2 ? 3 : j > h - 3 ? 1 : 2] : SKIN[j < 2 ? 3 : 1]; };
    pair('arm', 'palm', [3.95, 11.85, -1.95], [8.05, 13.9, 2.1], flesh(2), T90, PV);
    pair('arm', 'fingers', [3.9, 11.7, -2.45], [8.1, 13.45, 0.1], fingers, T90, PV);
    pair('arm', 'thumb', [6.5, 13.2, -2.75], [7.95, 14.3, -1.4], flesh(2), T90, PV);
    // ------------------------------------------------------------- the trousers: they widen down to the knee, hang over the calf and are gathered above the ankle
    puff('leg', 'thigh', [-0.15, 7.2, -2.75], [4.85, 12.1, 2.75], 0.5, pants);
    puff('leg', 'thigh_wide', [-0.18, 6.7, -3.0], [5.2, 9.9, 3.0], 0.6, pants);
    puff('leg', 'knee_full', [-0.2, 4.2, -3.2], [5.45, 8.0, 3.2], 0.65, pants);
    pair('leg', 'knee_fold', [2.6, 4.3, -2.6], [5.65, 7.6, 2.7], pants, [0, 0, -5], [4, 6, 0]);
    puff('leg', 'calf_full', [0.25, 2.7, -3.12], [5.35, 5.6, 3.15], 0.7, pants);
    puff('leg', 'calf_hang', [0.45, 2.05, -2.75], [4.95, 3.1, 2.85], 0.6, pants);
    pair('leg', 'calf_drop', [3.0, 2.3, -2.3], [5.25, 4.2, 2.5], pants, [0, 0, 8], [4, 3.5, 0]);
    pair('leg', 'gather', [0.0, 1.6, -2.3], [4.35, 2.3, 2.35], pants);
    // ------------------------------------------------------------- flat black shoes, the instep bare
    pair('leg', 'shoe_sole', [0.0, -0.02, -3.0], [4.0, 0.45, 2.25], shoe);
    pair('leg', 'shoe_toe', [0.12, 0.3, -2.85], [3.88, 1.05, -1.7], shoe);
    pair('leg', 'shoe_side_out', [3.6, 0.3, -2.0], [4.12, 1.15, 2.1], shoe);
    pair('leg', 'shoe_side_in', [-0.06, 0.3, -2.0], [0.4, 1.15, 2.1], shoe);
    pair('leg', 'shoe_heel', [0.1, 0.3, 1.7], [3.9, 1.4, 2.32], shoe);
    // ------------------------------------------------------------- the face
    const ear = (s, i, j, w, h) => s === 'east' || s === 'west' ? j < 2 || i === 0 || i === w - 1 ? SKIN[2] : j > h - 4 ? SKIN[1] : i > 2 && i < w - 2 ? SKIN[0] : SKIN[1] : SKIN[2];
    pair('head', 'ear', [3.9, 26.1, -0.9], [4.6, 28.8, 0.9], ear, [0, -12, 0], [4, 27, -1.2]);
};
// ----------------------------------------------------------------- the hair of the fourth picture: swept up and back in pointed locks
const V = (x, y, z) => new THREE.Vector3(x, y, z);
function lock(name, at, dir, end, out, len, wide, thick, segs, tone) { // a flat blade: broad at the root, its last pieces short and narrow
    const p = at.clone(), W = [1, 1.04, 0.84, 0.56, 0.24], H = [1, 0.87, 0.74, 0.6, 0.45], L = [0.3, 0.26, 0.2, 0.14, 0.1];
    const use = segs === 5 ? [0, 1, 2, 3, 4] : [0, 2, 3, 4], sum = use.reduce((a, q) => a + L[q], 0);
    let gone = 0;
    use.forEach((q, i) => {
        const l = len * L[q] / sum, k = gone + L[q] / sum / 2, z = dir.clone().lerp(end, k).normalize(); gone += L[q] / sum;
        const x = out.clone().cross(z).normalize(), y = z.clone().cross(x).normalize(), r = new THREE.Euler().setFromRotationMatrix(new THREE.Matrix4().makeBasis(x, y, z), 'ZYX');
        const mid = p.clone().addScaledVector(z, l / 2), w = wide * W[q] / 2, h = thick * H[q] / 2;
        cube('head', `lock_${name}_${i}`, [mid.x - w, mid.y - h, mid.z - l / 2 - 0.1], [mid.x + w, mid.y + h, mid.z + l / 2 + 0.05], strand(tone), [r.x, r.y, r.z].map(t => t * 180 / Math.PI), [mid.x, mid.y, mid.z], i ? [] : ['north'], 0.001);
        p.addScaledVector(z, l);
    });
}
/** The point of the skull (a rounded box) in a direction. */
function skull(n, grow) {
    const r = [4.2 + grow, 4.1 + grow, 4.3 + grow], c0 = V(0, 28.2, 0.1), e = 5;
    const k = Math.pow(Math.pow(Math.abs(n.x / r[0]), e) + Math.pow(Math.abs(n.y / r[1]), e) + Math.pow(Math.abs(n.z / r[2]), e), -1 / e);
    return c0.add(n.clone().multiplyScalar(k));
}
NB.hair = () => {
    // the ground the locks grow from
    cube('head', 'hair_top', [-4.1, 31.5, -3.9], [4.1, 32.5, 4.1], tuft); cube('head', 'hair_crown', [-3.3, 32.3, -3.2], [3.3, 33.1, 3.5], tuft);
    cube('head', 'hair_back', [-4.15, 28.2, 3.7], [4.15, 32.2, 4.55], tuft); cube('head', 'hair_back_low', [-3.7, 27.3, 3.7], [3.7, 28.5, 4.3], tuft);
    pair('head', 'hair_side', [3.8, 29.5, -2.6], [4.4, 32.2, 4.2], tuft); pair('head', 'hair_side_back', [3.8, 28.2, 1.1], [4.32, 29.8, 4.2], tuft);
    sow('null hair');
    const D = Math.PI / 180, bits = [];
    // rows from the forehead over the crown down to the nape: tilt of the row, locks, their half fan, length, how much they stand up, width, a lift of the tip
    const ROWS = [[-46, 5, 46, 4.0, 1.15, 2.7, 0.1], [-24, 6, 54, 4.5, 0.9, 2.7, 0.05], [2, 6, 58, 4.5, 0.72, 2.7, 0.15], [28, 7, 62, 4.4, 0.66, 2.6, 0.3], [52, 7, 62, 4.1, 0.62, 2.5, 0.4], [68, 7, 60, 3.9, 0.42, 2.5, 0.1], [84, 7, 62, 3.6, 0.34, 2.4, -0.1], [102, 6, 56, 2.7, 0.3, 2.2, -0.2]];
    ROWS.forEach(([th, n, fan, len, stand, wide, tip], r) => {
        for (let i = 0; i < n; i++) {
            const ph = ((n === 1 ? 0 : i / (n - 1) * 2 - 1) * fan + (r % 2 ? 6 : -4) + uni(-4, 4)) * D, t = (th + uni(-5, 5)) * D;
            const out = V(Math.sin(ph), Math.cos(ph) * Math.cos(t), Math.cos(ph) * Math.sin(t)), back = V(0, -Math.sin(t), Math.cos(t));
            const at = skull(out, -0.35), dir = back.clone().addScaledVector(out, stand + uni(-0.12, 0.15)).add(V(uni(-0.18, 0.18), 0, 0)).normalize();
            const end = back.clone().addScaledVector(out, stand * 0.45).add(V(uni(-0.25, 0.25) + out.x * 0.3, tip + uni(-0.1, 0.25), 0.25)).normalize();
            bits.push([`row${r}_${i}`, at, dir, end, out, len * uni(0.82, 1.15), wide * uni(0.85, 1.1), uni(0.5, 0.68), 5, pick([4, 4, 3])]);
        }
    });
    for (const sg of [1, -1]) {
        const S = sg > 0 ? 'r' : 'l';
        // the sides: combed straight back over the ears
        for (const [r, y, z0, n, len] of [[0, 31.4, -3.5, 4, 3.9], [1, 30.2, -2.9, 4, 3.6], [2, 29.0, 0.8, 3, 2.9], [3, 28.0, 1.9, 2, 2.3]])
            for (let i = 0; i < n; i++) {
                const z = z0 + i * (3.9 - z0) / n + uni(-0.15, 0.15), out = V(sg, 0.12, 0).normalize();
                bits.push([`side${r}_${i}${S}`, V(sg * 4.15, y + uni(-0.15, 0.15), z), V(sg * 0.28, r < 2 ? 0.18 : -0.12, 1).normalize(), V(sg * uni(0.3, 0.6), r < 2 ? uni(0.05, 0.4) : uni(-0.5, -0.1), 1).normalize(), out, len * uni(0.85, 1.15), uni(1.8, 2.2), 0.45, 4, pick([4, 3])]);
            }
        // before the ear a lock ends in a point
        bits.push(['temple' + S, V(sg * 4.12, 30.4, -2.3), V(sg * 0.1, -1, 0.05).normalize(), V(sg * 0.02, -1, -0.35).normalize(), V(sg, 0, 0), 2.9, 1.7, 0.4, 4, 3]);
        bits.push(['hairline' + S, V(sg * 3.5, 31.2, -3.9), V(sg * 0.5, 0.25, 0.6).normalize(), V(sg * 0.25, 0.1, 1).normalize(), V(sg * 0.8, 0.3, -0.6).normalize(), 3.4, 1.9, 0.5, 4, 4]);
    }
    // the fringe: uneven locks falling from the hairline over the forehead, down to the brows (the user wanted more of it covered)
    for (const [n, x, len, wide, bend] of [['a', -3.5, 4.1, 1.7, -0.14], ['b', -2.35, 3.5, 1.8, 0.16], ['c', -1.25, 4.2, 1.7, 0.2], ['d', -0.1, 3.7, 1.8, -0.16], ['e', 1.0, 4.4, 1.7, -0.22], ['f', 2.2, 3.6, 1.8, 0.14], ['g', 3.4, 4.2, 1.7, 0.12]])
        bits.push(['fringe_' + n, V(x, 32.3, -3.95), V(bend * 0.6, -0.6, -0.42).normalize(), V(bend * 1.5, -1, 0.14).normalize(), V(0, 0.5, -1).normalize(), len, wide, 0.42, 5, pick([4, 4, 3])]);
    for (const [n, x, len, wide, bend] of [['h', -2.9, 3.0, 1.1, -0.15], ['i', -0.6, 3.3, 1.1, 0.2], ['j', 1.6, 3.1, 1.1, -0.2], ['k', 2.9, 2.9, 1.0, 0.2]]) // thinner ones over them
        bits.push(['fringe_' + n, V(x, 32.6, -4.1), V(bend * 0.5, -0.4, -0.7).normalize(), V(bend * 1.6, -1, -0.05).normalize(), V(0, 0.7, -0.8).normalize(), len, wide, 0.32, 5, 4]);
    for (const b of bits) lock(...b);
};
NB.finish = () => {
    // two sides facing the same way on the same plane would flicker: the later box is moved out by a hair
    const still = Cube.all.filter(e => !e.rotation.some(t => t)), axis = { north: [2, 'from', -1], south: [2, 'to', 1], west: [0, 'from', -1], east: [0, 'to', 1], up: [1, 'to', 1], down: [1, 'from', -1] };
    for (let n = 0; n < 8; n++) still.forEach((e, i) => still.slice(0, i).forEach(o => {
        for (const s in axis) {
            const [k, end, d] = axis[s];
            if (e.faces[s].texture === null || o.faces[s].texture === null || Math.abs(e[end][k] - o[end][k]) > 0.035) continue;
            if ([0, 1, 2].every(q => q === k || Math.min(e.to[q], o.to[q]) - Math.max(e.from[q], o.from[q]) > 0.05)) e[end][k] = o[end][k] + d * 0.05;
        }
    }));
    texParts.fromDataURL(atlas.e.toDataURL());
    Canvas.updateAll();
    return { cubes: Cube.all.length, groups: Group.all.map(g => g.name + ':' + g.children.length), filled: shelf[1] + shelf[2] };
};
window.NB = NB;
return NB;
})();
