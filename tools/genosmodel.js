/* 0.222: Genos' looks, made again from nothing after the user's four sheets (the pieces apart, the textures, the four sides, the poses).
 * Runs INSIDE Blockbench (it opens its own "Generic Model" project): GEN.start(); GEN.head(); GEN.body(); GEN.arms(); GEN.legs(); GEN.open(); GEN.thrusters(); GEN.cannon(); GEN.furnace(); GEN.finish(),
 * then the project is saved as tools/genos_blockbench.bbmodel and tools/genosexport.py puts it into the mod.
 * Model space, in pixels: +Y up, +X HIS RIGHT, -Z ahead. Groups are named after what they follow (FighterSkin.java). In the arms "low_" = forearm, "pauldron_" = shoulder,
 * "ember_" anywhere in a name = black at rest, fire when FighterSkin.kindle lights him (genos_embers.png, the same places).
 * STILL TO COME, only when the user asks: the slits of fire on the breast (rows 2 to 5 of SHIRT, three squares from each side), the fire of the arms, the smoke.
 */
(() => {
const SIZE = 2048, K = 10;
const c = h => [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4, 6), 16)];
const HAIR = ['84693A', '9C8149', 'B0964F', 'C4AE5F', 'D8C56F', 'E8D982'].map(c), SKIN = ['BE9382', 'D6AE9C', 'E6CBB7', 'EBD6C2'].map(c), DARK = ['17181C', '23252B', '30333B', '41454F'].map(c);
const METAL = ['19181A', '272527', '383537', '4B484C', '636066', '7F7C82'].map(c), COLD = ['0C0B0D', '141316', '1D1B1F'].map(c), FIRE = ['E8641A', 'FF8A1E', 'FFA630', 'FFC648', 'FFE678'].map(c);
const CLOTH = ['93A4B2', 'B3C1CC', 'CAD6DE', 'DDE6EB', 'E9F0F3'].map(c), PANTS = ['0D0D0E', '161617', '1E1E1F', '272728', '2F2F31'].map(c), GOLD = ['B98A1C', 'D9A829', 'E6C53A', 'F2DC5A'].map(c), BOOT = ['121213', '1F1F21', '333235', '4A484D', '66646A'].map(c);
const clamp = (v, a, b) => Math.min(b, Math.max(a, v)), at = (ramp, t) => ramp[clamp(Math.round(t), 0, ramp.length - 1)];
const chance = (a, b = 0, d = 0) => { const h = Math.sin(a * 12.99 + b * 78.23 + d * 37.72) * 43758.5; return h - Math.floor(h); };
const key = s => { let h = 7; for (const q of s) h = (h * 31 + q.charCodeAt(0)) % 9973; return h; };
let cold, hot, skin, shelf, groups, texSkin, texParts;
const sheet = n => { const e = document.createElement('canvas'); e.width = e.height = n; return { e, x: e.getContext('2d') }; };

/** paint(p, n, q) -> colour | null (a hole) | [cold, hot]; p = the point in the model before it is turned, n = 'north'..., q = {u, v} from the top left of the side, {w, h} its size */
function cube(group, name, from, to, paint, o = {}) {
    const el = new Cube({ name, from, to, autouv: 0, box_uv: false, rotation: o.rot || [0, 0, 0], origin: o.pivot || [0, 0, 0] }).addTo(groups[group]).init();
    const seed = key(name.replace(/_[rl]$/, ''));
    for (const s of ['north', 'south', 'east', 'west', 'up', 'down']) {
        if ((o.not || []).includes(s)) { el.faces[s].texture = null; continue; }
        const d = [0, 1, 2].map(i => to[i] - from[i]), flat = s === 'up' || s === 'down', w = s === 'east' || s === 'west' ? d[2] : d[0], h = flat ? d[2] : d[1];
        const k = o.fine || K, W = Math.max(1, Math.round(w * k)), H = Math.max(1, Math.round(h * k));
        if (shelf[0] + W + 2 > SIZE) { shelf[0] = 0; shelf[1] += shelf[2]; shelf[2] = 0; }
        const X = shelf[0] + 1, Y = shelf[1] + 1; shelf[0] += W + 2; shelf[2] = Math.max(shelf[2], H + 2);
        if (Y + H + 1 > SIZE) throw new Error('the sheet is full at ' + name);
        for (let j = -1; j <= H; j++) for (let i = -1; i <= W; i++) {
            const u = (clamp(i, 0, W - 1) + .5) / W * w, v = (clamp(j, 0, H - 1) + .5) / H * h;
            const p = s === 'north' ? [to[0] - u, to[1] - v, from[2]] : s === 'south' ? [from[0] + u, to[1] - v, to[2]] : s === 'east' ? [to[0], to[1] - v, to[2] - u] : s === 'west' ? [from[0], to[1] - v, from[2] + u] : s === 'up' ? [from[0] + u, to[1], from[2] + v] : [from[0] + u, from[1], to[2] - v];
            let col = paint(p, s, { u, v, w, h, seed }), burn = null;
            if (col && Array.isArray(col[0])) [col, burn] = col;
            const put = (t, k) => { if (k) { t.x.fillStyle = `rgb(${k.map(Math.round)})`; t.x.fillRect(X + i, Y + j, 1, 1); } };
            put(cold, col); put(hot, burn);
        }
        el.faces[s].texture = texParts.uuid; el.faces[s].uv = [X, Y, X + W, Y + H];
    }
    return el;
}
/** The same on both sides; the picture is painted for his right one and mirrored. */
function pair(group, name, from, to, paint, o = {}) {
    const limb = group === 'arm' || group === 'leg', swap = { east: 'west', west: 'east' };
    cube(limb ? group + '_R' : group, name + '_r', from, to, paint, o);
    const rot = o.rot && [o.rot[0], -o.rot[1], -o.rot[2]], pivot = o.pivot && [-o.pivot[0], o.pivot[1], o.pivot[2]];
    cube(limb ? group + '_L' : group, name + '_l', [-to[0], from[1], from[2]], [-from[0], to[1], to[2]], (p, n, q) => paint([-p[0], p[1], p[2]], swap[n] || n, { ...q, u: q.w - q.u }), { ...o, rot, pivot, not: (o.not || []).map(s => swap[s] || s) });
}
const chart = (rows, i, j) => { const r = rows[clamp(j, 0, rows.length - 1)]; return r[clamp(i, 0, r.length - 1)]; };

const GEN = {};
GEN.start = () => {
    newProject(Formats.free); Project.name = 'genos'; Project.texture_width = Project.texture_height = SIZE;
    cold = sheet(SIZE); hot = sheet(SIZE); skin = sheet(256); shelf = [0, 0, 0]; groups = {};
    texSkin = new Texture({ name: 'genos_skin.png' }).fromDataURL(skin.e.toDataURL()).add(false); texParts = new Texture({ name: 'genos_parts.png' }).fromDataURL(cold.e.toDataURL()).add(false);
    for (const [n, o] of [['head', [0, 24, 0]], ['torso', [0, 24, 0]], ['root', [0, 12, 0]], ['arm_R', [5, 22, 0]], ['arm_L', [-5, 22, 0]], ['leg_R', [2, 12, 0]], ['leg_L', [-2, 12, 0]]]) groups[n] = new Group({ name: n, origin: o }).init();
};

// ================================================================= the head
// the face, measured on the user's sheets (|x| from the middle, y): the first box that holds the point gives the colour
const FACE = [
    [1.80, 2.10, 27.18, 27.54, 'D07A12'],                                                    // the pupil, high in the iris
    [1.50, 2.40, 26.90, 27.54, 'FFF56C'], [1.45, 2.45, 26.82, 27.60, 'F8DC3C'], [1.38, 2.52, 26.76, 27.62, 'B98A1E'], // the iris: light, yellow, its amber rim
    [1.75, 3.35, 28.14, 28.56, '86703C'], [.80, 2.20, 27.70, 28.14, '7C6636'],                // the brow, two steps down to the nose
    [.80, .98, 27.16, 27.70, '1A1214'], [.98, 3.20, 26.62, 27.70, '160F12'], [3.20, 3.40, 26.96, 27.70, '1A1214'], // the black, its lower corners cut
    [.80, 3.32, 26.36, 26.62, 'DDBAA8'], [0, .13, 26.18, 26.74, 'D8B4A2'], [0, .82, 24.82, 25.24, 'D3A898'],        // the shade below, a hint of a nose, the mouth: as on the sheets
    [3.25, 4.1, 24.75, 25.5, '3A3D47'], [3.25, 4.1, 23.9, 24.75, '262930'],                    // the plates of the jaw
    [3.4, 4.1, 26.4, 28.6, 'E2C2B0'],
].map(([a, b, y0, y1, h]) => [a, b, y0, y1, c(h)]);
// a side of the head from the chin up, squares of 0.8, from the front to the back
const CHEEK = ['KKssdKKKKK', 'GGKKsKGKKK', 'ssGKdssKKh', 'sppKsEshhh', 'sppKKeshhh', 'pppmssshhh'];
const face = (x, y) => { // (x from -4 to 4, y from 24 to 32)
    const q = Math.abs(x), l = FACE.find(b => q >= b[0] && q < b[1] && y >= b[2] && y < b[3]);
    return l ? l[4] : y > 29 ? SKIN[1] : SKIN[2];
};
const cheek = (z, y) => { const l = chart(CHEEK, Math.floor((z + 4) / .8), Math.floor((y - 24) / .8)); return y > 28.8 ? HAIR[0] : { K: DARK[1], G: DARK[2], s: SKIN[2], d: c('DDBBA8'), p: SKIN[1], e: SKIN[1], E: SKIN[0], m: c('5A4A44'), h: HAIR[0] }[l]; };
/** A lock: squares of 0.8, lighter or darker in steps, darker at its end. */
const lock = tone => (p, n, q) => { const j = Math.floor((33 - p[1]) / .8), low = q.h - q.v; return at(HAIR, tone + 1.5 * (chance(j, q.seed) - .5) - (low < .8 && q.h > 2 ? .7 : 0) + (n === 'up' ? .5 : 0) - (n === 'down' ? 1 : 0)); };
// where the locks end, from his right to his left / from the front to the back; the even ones are the light ones, lying over the others
const FRINGE = [28.35, 28.7, 28.7, 29.3, 28.15, 28.65, 27.3, 29.3, 28.7, 29.3, 28.35], SIDE = [26.7, 27.6, 27.6, 28.2, 28.4, 28.4, 28.4, 26.1, 25.1, 24.6, 25.4], NAPE = [25.7, 24.9, 25.7, 24.9, 25.7, 24.9, 25.7, 24.9, 25.7, 24.9, 25.7];
GEN.head = () => {
    const H = 'head';
    cube(H, 'head', [-4, 24, -4], [4, 32, 4], (p, n) => n === 'north' ? face(p[0], p[1]) : n === 'east' || n === 'west' ? cheek(p[2], p[1]) : n === 'south' ? (p[1] < 24.18 ? SKIN[1] : p[1] < 25.7 ? DARK[p[1] < 24.8 ? 2 : 1] : HAIR[0]) : n === 'down' ? (Math.max(Math.abs(p[0]), Math.abs(p[2])) < 1.2 ? SKIN[0] : SKIN[1]) : HAIR[1], { fine: 50 });
    pair(H, 'glow_iris', [1.38, 26.76, -4.03], [2.52, 27.62, -3.97], p => face(p[0], p[1]), { fine: 50, not: ['south', 'east', 'west', 'up', 'down'] });
    // the crown: the squares run out from the middle, as on the sheet
    const crown = (p, n) => { const x = p[0], z = p[2]; if (n !== 'up') return at(HAIR, 3 + 2 * (chance(Math.floor((x + z * 1.01 + 40) / .8), Math.floor(p[1] / .6)) - .5)); const side = Math.abs(x) > Math.abs(z), i = Math.floor((side ? z : x) / .8 + 20), j = Math.floor(Math.abs(side ? x : z) / 1.2); return at(HAIR, 2.9 + 3.2 * (chance(i, j, side ? 1 : 2) - .5) - (Math.max(Math.abs(x), Math.abs(z)) < .8 ? 1 : 0)); };
    cube(H, 'hair_crown', [-4.0, 32, -4.0], [4.0, 33, 4.0], crown, { not: ['down'] }); cube(H, 'hair_rim', [-4.22, 31.0, -4.22], [4.22, 32.3, 4.22], crown, { not: ['down'] });
    const line = i => 4.4 - .8 * i;
    for (let i = 0; i < 11; i++) {
        const light = i % 2 === 0, x = line(i), t = light ? 4 : 1.7, r = .24 + (i % 4) * .015;
        cube(H, 'hair_front_' + i, [x - .8, FRINGE[i], -(light ? 4.6 : 4.35)], [x, light ? 31.4 : 32.1, -3.95], lock(t), { not: ['south'] });
        cube(H, 'hair_back_' + i, [x - .8, NAPE[i], 3.95], [x, light ? 28.9 : 32.1, light ? 4.42 : 4.32], lock(light ? 3.3 : 1.5), { not: ['north'] });
        if (light) cube(H, 'hair_back_over_' + i, [x - .8, 28.3 + (i % 4 ? 0 : .5), 4.2], [x, 31.4, 4.62], lock(4), { not: ['north'] });
        if (i > 0 && i < 10) pair(H, 'hair_side_' + i, [3.95, SIDE[i], -x], [light ? 4.6 : 4.36, light ? 31.4 : 32.1, .8 - x], lock(light ? 3.5 : 1.9), { not: ['west'] });
        else pair(H, 'hair_side_' + i, [3.95, SIDE[i], i ? 3.6 : -4.3], [4.5, 31.4, i ? 4.3 : -3.6], lock(2.4), { not: ['west'] });
        if (!light && i > 1 && i < 10) pair(H, 'hair_side_over_' + i, [4.2, Math.max(28.9, SIDE[i] + 1), -x], [4.56, 30.6 + (i % 4 === 1 ? .4 : 0), .8 - x], lock(3), { not: ['west'] });
    }
    // the flat leaves lying on the top, rising towards the back
    [[2.7, -3.6], [.1, -3.9], [-2.6, -3.5], [3.3, -1.6], [1.2, -2.0], [-1.3, -1.8], [-3.3, -1.5], [2.5, .4], [.2, .1], [-2.3, .5], [3.2, 2.0], [1.1, 2.2], [-1.2, 2.0], [-3.2, 2.2]].forEach(([x, z], i) => {
        const w = .6 + .2 * (i % 2), L = 2.1 + .3 * (i % 3), turn = x * 6 + (i % 3 - 1) * 5;
        cube(H, 'hair_leaf_' + i, [x - w, 33.02, z], [x + w, 33.16, z + L], (p, n, q) => n === 'down' ? HAIR[1] : at(HAIR, [5, 4, 3, 5][i % 4] - (q.v > q.h - .8 && n === 'up' ? 1.2 : 0)), { rot: [-(6 + 2 * (i % 3)), turn, 0], pivot: [x, 33.02, z] });
    });
};

// ================================================================= the metal
/** A plate: squares of 0.7, lighter down the middle, a pale upper edge. */
const plate = (base = 2.1, edge = true) => (p, n, q) => {
    const i = Math.floor(q.u / .7), j = Math.floor(q.v / .7), m = 1 - Math.abs(q.u / q.w * 2 - 1);
    let t = base + 1.5 * (m - .5) + .9 * (chance(i, j, q.seed + key(n)) - .5) + .3 + (n === 'up' ? .8 : n === 'down' ? -1 : 0);
    if (edge && n !== 'up' && n !== 'down' && q.h > 1.3) t += q.v < .5 ? .7 : q.h - q.v < .35 ? -.9 : 0;
    return at(METAL, t);
};
const ember = (p, n, q) => { const i = Math.floor((p[0] + p[2] + 40) / .7), j = Math.floor(p[1] / .7), h = chance(i, j, 3); return [at(COLD, h * 2), at(FIRE, .6 + 2.8 * h)]; };

// ================================================================= the trunk: the breast 8 wide, the belly narrower (the user's wish), the shirt as on the sheet
const SHIRT = ['wlnmkkmnlw', 'wwwgkkgwww', 'lwwwwwwwwl', 'wwwwwwwwww', 'lwwwwwwwwl', 'wwwwwwwwww', 'lwwwggwwwl', 'wkgwwwkkkk', 'wknlwwknmk', 'wmkgwwgmkk', 'wklwwwwlkw', 'lwwwwgwkww'];
const FLANK = ['llkkl', 'lkkkl', 'lkkkl', 'lkkkl', 'glkgl', 'lllll', 'lwlll', 'kkgll', 'kkkgl', 'kkgll', 'gllwl', 'lwkll'], REAR = ['wlnkkkknlw', 'wwwllllwww', 'wwwwwwwwww', 'lwwwwwwwwl', 'wwwwwwwwww', 'lwwwwwwwwl', 'wwlwwwwwww', 'kwwwwwwwwk', 'kglwwwwlgk', 'gwwwwwwwkk', 'wwwwwwwlww', 'wwkwwwwwwl'];
const INK = { w: CLOTH[3], W: CLOTH[4], l: CLOTH[2], g: CLOTH[1], k: c('1A191B'), n: c('2C2A2D'), m: c('4B484C') };
const HALF = y => y > 18.4 ? 4 : y > 17.6 ? 3.65 : 3.3;
const linen = (p, n) => {
    const j = Math.floor((24 - p[1]) / .8), w = HALF(p[1] - .01), i = Math.floor((1 - p[0] / w) * 5), s = Math.floor((p[2] / 2 + 1) * 2.5);
    if (n === 'up') return Math.abs(p[0]) < 2.4 && Math.abs(p[2]) < 1.6 ? METAL[Math.abs(p[0]) < 1.4 ? 0 : 2] : CLOTH[4]; if (n === 'down') return CLOTH[0];
    const l = n === 'north' ? chart(SHIRT, i, j) : n === 'south' ? chart(REAR, 9 - i, j) : chart(FLANK, s, j), h = chance(n === 'east' || n === 'west' ? s + 20 : i, j, key(n));
    return l === 'w' && h > .8 ? CLOTH[4] : INK[l];
};
GEN.body = () => {
    const T = 'torso', R = 'root';
    cube(T, 'shirt_breast', [-4, 18.4, -2], [4, 24, 2], linen); cube(T, 'shirt_ribs', [-3.65, 17.6, -1.92], [3.65, 18.4, 1.92], linen); cube(T, 'shirt_belly', [-3.3, 14.4, -1.84], [3.3, 17.6, 1.84], linen);
    [[3.3, 1.9, .25], [1.9, .8, .12], [.8, -.9, .3], [-.9, -1.9, .1], [-2.6, -3.3, .28]].forEach(([a, b, d], i) => cube(T, 'shirt_hem_' + i, [b, 14.4 - d, -1.94], [a, 15.0, -1.6], linen, { not: ['south', 'up'] }));
    pair(T, 'shirt_strap', [2.4, 23.8, -2.06], [3.95, 24.25, 2.06], (p, n) => n === 'up' ? CLOTH[4] : CLOTH[3]);
    cube(T, 'neck', [-1.7, 23.5, -1.5], [1.7, 24.9, 1.5], (p, n) => at(METAL, Math.abs(p[0]) > .8 && Math.abs(p[0]) < 1.3 ? 3 : .6)); cube(T, 'neck_collar', [-2.4, 23.6, -1.9], [2.4, 24.3, 1.9], plate(1.3, false)); cube(T, 'neck_throat', [-.8, 22.5, -2.08], [.8, 24.1, -1.8], () => METAL[0]);
    // the back: the spine and the two vents beside it
    cube(T, 'spine', [-.75, 14.5, 1.7], [.75, 24.1, 2.16], () => METAL[0]);
    for (let i = 0; i < 7; i++) { const y = 22.3 - i * 1.28, f = y > 17.8 ? 0 : -.12; cube(T, 'spine_bone_' + i, [-1.05, y, 2.0 + f], [1.05, y + .72, 2.5 + f], plate(2.6, false)); }
    const o = { rot: [0, 0, 9], pivot: [2.5, 21, 2.4] };
    pair(T, 'vent', [1.5, 19.0, 1.95], [3.45, 22.5, 3.3], plate(2.2), o); pair(T, 'vent_ember_mouth', [2.05, 22.2, 2.15], [2.9, 23.0, 2.95], ember, o); pair(T, 'vent_back_wall', [1.7, 22.4, 2.9], [3.25, 23.15, 3.2], plate(1.6, false), o); pair(T, 'vent_front_wall', [1.7, 22.36, 2.02], [3.25, 23.1, 2.2], plate(1.6, false), o);
    // the hips, flush with the legs; the belt, its yellow cloth, one end hanging on his left
    cube(R, 'hips', [-3.72, 11.2, -1.9], [3.72, 13.8, 1.9], pants); cube(R, 'belt', [-3.5, 13.6, -1.95], [3.5, 14.5, 1.95], (p, n, q) => at(PANTS, .5 + (chance(Math.floor(q.u / .8), 1, q.seed) > .7 ? 1 : 0)));
    const gold = (p, n, q) => at(GOLD, 1.9 + 1.6 * (chance(Math.floor(q.u / .7), Math.floor(q.v / .7), q.seed) - .5) + (n === 'up' ? .6 : 0));
    cube(R, 'belt_cloth', [-1.7, 13.72, -2.08], [1.1, 14.42, -1.9], gold); cube(R, 'belt_end', [-2.35, 12.0, -2.12], [-1.65, 13.8, -1.96], gold);
};

// ================================================================= the arms (his right one; 3.2 thick, as in the sheet)
GEN.arms = () => {
    const A = 'arm', a = (n, f, t, p, o) => pair(A, n, f, t, p, o), slope = { rot: [0, 0, -9], pivot: [4.2, 24.4, 0] };
    a('up_core', [4.1, 18.0, -1.55], [7.25, 24.0, 1.55], plate(1.5, false)); a('up_plate_out', [6.05, 18.35, -1.68], [7.38, 20.65, 1.68], plate(2.3)); a('up_plate_in', [4.02, 18.35, -1.68], [5.45, 20.65, 1.68], plate(2.0));
    a('up_ember_line', [5.5, 18.35, -1.62], [6.0, 20.7, 1.62], ember, { not: ['east', 'west', 'up', 'down'] }); a('up_ember_line_out', [7.3, 18.35, -.32], [7.43, 20.7, .32], ember, { not: ['west'] });
    a('up_ember_ring', [3.96, 20.6, -1.75], [7.42, 21.1, 1.75], ember); a('up_joint', [4.05, 21.15, -1.9], [5.45, 22.75, 1.9], plate(1.6)); a('up_joint_eye', [4.4, 21.6, -2.0], [5.05, 22.2, 2.0], plate(3.6, false));
    a('up_ember_bend', [4.05, 22.75, -1.82], [5.95, 23.2, 1.82], ember); a('up_ember_drop', [5.5, 21.0, -1.82], [6.0, 22.9, 1.82], ember);
    a('pauldron_top', [4.15, 23.5, -1.95], [7.85, 24.6, 1.95], plate(2.6), slope); a('pauldron_side', [6.35, 21.3, -1.89], [7.97, 23.6, 1.89], plate(2.3), slope); a('pauldron_ember_dash', [6.9, 23.1, -2.0], [8.0, 23.5, 2.0], ember, slope);
    a('low_elbow', [4.5, 16.9, -1.4], [7.0, 18.5, 1.4], plate(1.2, false)); a('low_elbow_cap', [6.7, 16.75, -.95], [7.75, 18.55, .95], plate(2.9)); a('low_elbow_front', [5.15, 17.15, -1.85], [6.3, 18.35, -1.3], plate(3.0)); a('low_elbow_rear', [5.0, 16.9, 1.3], [6.5, 18.5, 1.9], plate(2.5));
    a('low_core', [4.25, 13.8, -1.45], [7.2, 17.1, 1.45], plate(1.4, false)); a('low_plate_out', [6.25, 14.15, -1.6], [7.45, 17.0, 1.6], plate(2.5)); a('low_plate_in', [4.05, 14.15, -1.6], [4.85, 17.0, 1.6], plate(2.0)); a('low_plate_mid', [5.15, 15.35, -1.62], [5.95, 17.0, 1.62], plate(1.7));
    a('low_ember_in', [4.85, 15.0, -1.54], [5.15, 17.0, 1.54], ember, { not: ['east', 'west'] }); a('low_ember_out', [5.95, 15.0, -1.54], [6.25, 17.0, 1.54], ember, { not: ['east', 'west'] }); a('low_ember_cross', [4.78, 14.95, -1.55], [6.32, 15.35, 1.55], ember); a('low_ember_stem', [5.35, 13.95, -1.56], [5.8, 15.0, 1.56], ember); a('low_ember_side', [7.36, 14.15, -.32], [7.5, 16.75, .32], ember, { not: ['west'] });
    // the closed hand: a broad back, four folded fingers, the thumb across the palm
    a('low_cuff', [4.2, 13.45, -1.68], [7.4, 14.1, 1.68], plate(3.1, false)); a('low_hand', [4.9, 11.6, -1.75], [7.4, 13.6, 1.75], plate(2.4)); a('low_hand_back', [7.3, 12.1, -1.3], [7.62, 13.4, 1.3], plate(3.2, false));
    for (let i = 0; i < 4; i++) { const z = -1.8 + i * .91; a('low_finger_' + i, [4.75, 10.95, z], [7.5, 11.75, z + .84], plate(2.0 + .7 * (i % 2), false)); a('low_finger_tip_' + i, [4.2, 11.05, z], [5.0, 12.5, z + .84], plate(2.6 - .6 * (i % 2), false)); }
    a('low_thumb', [4.1, 12.2, -2.05], [5.2, 13.9, -1.2], plate(2.8), { rot: [0, 0, 24], pivot: [4.9, 13.8, -1.6] });
};

// ================================================================= 0.228: his right hand open, for the third ability: bent back from the wrist (the palm down along the arm, the fingers ahead, spread apart, the
// thumb to his body); in the palm the mouth of the fire. Hidden but then (FighterSkin.java: "open_" = shown in the closed hand's stead; "open_finger", "open_thumb" unfold)
GEN.open = () => {
    const A = 'arm_R', o = (n, f, t, p, q) => cube(A, 'low_open_' + n, f, t, p, q);
    o('wrist', [4.75, 12.75, -1.05], [6.95, 13.75, 1.2], plate(1.3, false));
    o('palm', [4.15, 12.15, -1.95], [7.45, 13.15, 1.45], plate(2.3)); o('palm_back', [4.75, 13.1, -1.4], [6.85, 13.42, .7], plate(3.2, false));
    // the mouth: a dark rim, the orange circle in it, round (its corners are holes)
    const disc = (r, f) => (p, n) => { const d = Math.hypot(p[0] - 5.8, p[2] + .2); return n !== 'down' ? null : d < r ? f(d) : null; };
    o('rim', [4.4, 11.98, -1.6], [7.2, 12.16, 1.2], disc(1.38, d => at(METAL, d > 1.2 ? 4.2 : .4)), { fine: 24, not: ['up', 'north', 'south', 'east', 'west'] });
    o('ember_circle', [4.6, 11.93, -1.4], [7.0, 12.1, 1.0], disc(1.12, d => [at(COLD, 1), d > .86 ? FIRE[0] : d > .62 ? FIRE[1] : d > .5 ? FIRE[0] : d > .3 ? FIRE[2] : FIRE[4]]), { fine: 24, not: ['up', 'north', 'south', 'east', 'west'] });
    // the fingers: two plates each, a dark joint between
    [[6.78, -13, 2.5], [5.94, -4, 2.85], [5.1, 4, 2.7], [4.26, 12, 2.2]].forEach(([x, turn, len], i) => {
        const q = { rot: [0, turn, 0], pivot: [x + .3, 12.6, -1.9] }, z = -1.9, half = len * .52;
        o('finger_root_' + i, [x + .06, 12.32, z - .35], [x + .58, 12.92, z + .15], () => METAL[0], q);
        o('finger_' + i, [x, 12.22, z - half], [x + .66, 12.98, z - .16], plate(2.0 + .7 * (i % 2), false), q);
        o('finger_joint_' + i, [x + .07, 12.32, z - half - .2], [x + .59, 12.88, z - half], () => METAL[0], q);
        o('finger_tip_' + i, [x + .03, 12.18, z - len], [x + .63, 12.86, z - half - .16], plate(2.9 - .6 * (i % 2), false), q);
    });
    const th = { rot: [0, 38, 0], pivot: [4.3, 12.6, .3] };
    o('thumb_root', [3.75, 12.3, -.05], [4.4, 12.95, .7], () => METAL[0], th); o('thumb', [2.75, 12.2, -.1], [3.9, 13.0, .74], plate(2.4, false), th); o('thumb_tip', [1.75, 12.16, -.04], [2.7, 12.84, .66], plate(3.0, false), th);
};

// ================================================================= the trousers, torn on his right leg, and the boots
const TEAR = ['p.....', 'pS....', '.Sg...', '..n...', '.p....', '.SSS..', '.SSS..', '.gS...', '.g....'];
const pants = (p, n, q) => {
    const i = Math.floor((p[0] + 20) / .7), j = Math.floor(p[1] / 1.0), k = Math.floor((p[2] + 9) / .8), side = n === 'east' || n === 'west';
    return at(PANTS, 1.9 + 1.5 * (chance(side ? k : i, j, side ? 5 : 2) - .5) - (n === 'south' ? .3 : 0) - (Math.abs(p[1] - 6.1) < .1 ? 1 : 0));
};
GEN.legs = () => {
    for (const right of [true, false]) {
        const L = right ? 'leg_R' : 'leg_L', s = right ? 1 : -1, box = (n, a, b, y0, y1, z0, z1, f, o) => cube(L, n + (right ? '_r' : '_l'), [right ? a : -b, y0, z0], [right ? b : -a, y1, z1], f, o);
        const jeans = (p, n, q) => {
            if (right && n === 'north' && p[1] < 10.26 && p[1] > 4.5) { const l = chart(TEAR, Math.floor((3.72 - p[0]) / .7), Math.floor((10.26 - p[1]) / .64)); if (l !== '.') return { p: SKIN[1], S: SKIN[2], g: c('4B4B55'), n: c('34343B') }[l]; }
            if (right && n === 'east' && p[2] < -1.2 && p[1] < 10.26 && p[1] > 9) return SKIN[1];
            return pants(p, n, q);
        };
        box('thigh', .06, 3.72, 5.7, 12.2, -1.9, 1.9, jeans); box('knee_cloth', .03, 3.76, 5.2, 6.9, -1.95, 1.95, jeans); box('shin', .1, 3.68, 2.6, 6.2, -1.86, 1.86, jeans);
        const boot = (p, n, q) => { const y = p[1], m = Math.abs(Math.abs(p[0]) - 1.9) < 1.0 || n === 'east' || n === 'west' && Math.abs(p[2]) < 1; return at(BOOT, y > 2.35 ? 2.4 + 1.2 * (chance(Math.floor(q.u / .7), 1, key(n)) - .5) : y > 2.05 ? 0 : y > 1.3 && m ? 2.6 : .8); };
        box('boot', 0, 3.8, .6, 3.0, -2.0, 2.0, boot);
        box('boot_toe', .02, 3.78, .6, 2.0, -2.8, -1.9, (p, n) => at(BOOT, n === 'up' ? (Math.abs(Math.abs(p[0]) - 1.9) < 1.1 ? 3.3 : 1.6) : p[1] > 1.3 && Math.abs(Math.abs(p[0]) - 1.9) < 1 ? 3 : .8));
        box('boot_sole', -.02, 3.84, 0, .66, -2.86, 2.06, (p, n, q) => n === 'down' ? BOOT[1] : at(BOOT, 3.6 + 1.2 * (chance(Math.floor(q.u / .7), 2, q.seed) - .5)));
    }
};

// ================================================================= 0.234: the thrusters of the ultimate, up out of both shoulders: two dark fins with a nozzle between them (the user's photo). Hidden but then
// (FighterSkin.java: "pauldron_ult_" = shown as far as client/fx/GenosUltFx.fins says, sliding up out of the shoulder)
GEN.thrusters = () => {
    const A = 'arm', a = (n, f, t, p, o) => pair(A, 'pauldron_ult_' + n, f, t, p, o), out = { rot: [0, 0, -17], pivot: [7.0, 24.4, 0] }, inn = { rot: [0, 0, 5], pivot: [5.0, 24.4, 0] };
    a('base', [4.55, 24.2, -1.5], [7.45, 25.0, 1.5], plate(1.6, false)); a('nozzle', [5.25, 24.9, -1.0], [6.75, 25.7, 1.0], plate(3.2, false)); a('ember_mouth', [5.5, 25.6, -.75], [6.5, 25.82, .75], ember);
    a('fin_out', [6.75, 24.6, -1.35], [7.45, 27.4, 1.35], plate(1.7), out); a('fin_out_top', [6.85, 27.3, -.95], [7.4, 28.9, 1.1], plate(1.2), out); a('fin_out_tip', [6.95, 28.8, -.3], [7.35, 30.0, 1.0], plate(.8, false), out);
    a('ember_fin_out', [6.68, 25.2, -.3], [6.8, 27.9, .3], ember, { ...out, not: ['east'] });
    a('fin_in', [4.6, 24.6, -1.25], [5.2, 26.9, 1.25], plate(1.7), inn); a('fin_in_top', [4.68, 26.8, -.85], [5.14, 28.2, 1.0], plate(1.1), inn);
    a('ember_fin_in', [5.16, 25.2, -.3], [5.27, 27.2, .3], ember, { ...inn, not: ['west'] });
};

// ================================================================= 0.240: the cannon his left arm turns into (the user's video): a square mouth in the hand's stead, a disc of fire in its face; six blades that spring
// out of it all round, curved ahead at their ends, two lines of fire along each. Hidden but then (FighterSkin.java: "low_gun_" slides out of the wrist, "low_blade_<n>_" unfolds from its root: client/fx/GenosCannonFx)
GEN.cannon = () => {
    const A = 'arm_L', X = -5.8, hot = (t, q) => [c('4A0E08'), c('6A160A'), c('8A200C'), c('A83010')][clamp(Math.floor(t + 1.2 * (chance(Math.floor(q.u / .8), Math.floor(q.v / .8), q.seed) - .5)), 0, 3)];
    const steel = (tone, warm) => { const f = plate(tone); return (p, n, q) => [f(p, n, q), hot(warm + (n === 'down' ? .5 : 0), q)]; };
    cube(A, 'low_gun_ember_collar', [X - 1.9, 12.9, -1.9], [X + 1.9, 13.9, 1.9], steel(3.0, .6)); cube(A, 'low_gun_ember_block', [X - 1.76, 10.7, -1.76], [X + 1.76, 13.0, 1.76], steel(2.2, 1.7)); cube(A, 'low_gun_ember_lip', [X - 1.92, 10.3, -1.92], [X + 1.92, 11.0, 1.92], steel(2.9, 1.2));
    cube(A, 'low_gun_ember_mouth', [X - 1.5, 10.22, -1.5], [X + 1.5, 10.4, 1.5], (p, n) => {
        const d = Math.hypot(p[0] - X, p[2]);
        return d > 1.4 ? null : [at(COLD, d > 1.2 ? 2 : 0), d > 1.2 ? c('7A1A08') : d > 1.02 ? FIRE[0] : d > .8 ? FIRE[1] : d > .45 ? FIRE[2] : FIRE[4]];
    }, { fine: 24, not: ['up', 'north', 'south', 'east', 'west'] });
    // the blades: four pieces each, laid along +z from the root, turned round the arm
    const LEN = [2.2, 2.2, 2.0, 1.9], WIDE = [1.15, 1.34, 1.16, .72], TILT = [-16, 2, 20, 38], rad = Math.PI / 180;
    for (let b = 0; b < 6; b++) {
        const g = 30 + b * 60, long = [1, 1.12, .92, 1, 1.12, .92][b];
        let P = [X + 1.5 * Math.sin(g * rad), 13.35, 1.5 * Math.cos(g * rad)];
        for (let i = 0; i < 4; i++) {
            const l = LEN[i] * long, w = WIDE[i] / 2, h = w * .5;
            const lines = (p, n, q) => {
                if (n === 'north' || n === 'south') return [at(METAL, 1), c('5A1808')];
                const flat = n === 'up' || n === 'down', x = (flat ? q.u / q.w : q.v / q.h), y = flat ? (n === 'up' ? q.v / q.h : 1 - q.v / q.h) : (n === 'west' ? q.u / q.w : 1 - q.u / q.w), z = Math.abs(x - .5);
                if (y < .05 || y > .95 || z > .36 || i === 3 && y > .86) return at(METAL, z > .36 ? .8 : 0);
                return z < .07 ? [at(METAL, 0), c('8A3408')] : [at(METAL, 1.8), z > .27 ? FIRE[0] : FIRE[2]];
            };
            cube(A, `low_blade_${b}_ember_${i}`, [P[0] - w, P[1] - h, P[2] - (i ? .14 : 0)], [P[0] + w, P[1] + h, P[2] + l], lines, { rot: [TILT[i], g, 0], pivot: P, fine: 18 });
            const e = TILT[i] * rad; P = [P[0] + l * Math.cos(e) * Math.sin(g * rad), P[1] - l * Math.sin(e), P[2] + l * Math.cos(e) * Math.cos(g * rad)];
        }
    }
};

// ================================================================= 0.242: the furnace of the fourth ultimate (the user's video): his forearms become one block before his breast, a row of lights at each end,
// ten blades like needles out of it (black, two lines of fire), nozzles between them, two great discs of fire in its middle. Hidden but then. FighterSkin.java: "rig_<nn>_" = part nn; each grows out of its
// root (ROOTS there: the same numbers as here); it follows the breast. How far, how hot: client/fx/GenosFurnaceFx.rig
GEN.furnace = () => {
    const T = 'torso', Y = 19.6, Z = -6.6, rad = Math.PI / 180, name = (n, w) => `rig_${String(n).padStart(2, '0')}_ember_${w}`;
    const mix3 = (a, b, k) => a.map((v, i) => v + (b[i] - v) * k);
    const disc = (x, y, r, rim) => (p) => { const d = Math.hypot(p[0] - x, p[1] - y) / r; return d > 1 ? null : d > rim ? [at(METAL, 1), c('5A1A0A')] : [at(COLD, 1), d > rim * .82 ? c('C43A0C') : d > rim * .6 ? FIRE[0] : d > rim * .3 ? FIRE[1] : FIRE[3]]; };
    const front = ['south', 'east', 'west', 'up', 'down'];
    // 0: the block itself, a seam along it, dark; round the two discs it glows red
    cube(T, name(0, 'bar'), [-7.9, Y - 2.6, Z - 1.6], [7.9, Y + 2.6, Z + 2.3], (p, n, q) => {
        const m = plate(1.3)(p, n, q), d = Math.min(Math.hypot(p[0] - 3.5, p[1] - Y), Math.hypot(p[0] + 3.5, p[1] - Y)), edge = n === 'north' && (Math.abs(p[1] - Y) > 2.3 || Math.abs(Math.abs(p[0]) - 7.7) < .2);
        return n !== 'north' ? [m, m] : [edge ? at(METAL, 3) : m, edge ? c('8A2408') : d < 3.6 ? mix3(c('E8460C'), c('6A1406'), clamp((d - 2) / 1.6, 0, 1)) : c('5A1206')];
    }, { fine: 12 });
    for (const k of [1, -1]) {
        // 1: the ends: four large lights, two rows of small ones
        const w = k > 0 ? 'r' : 'l', X = (a, b) => k > 0 ? [a, b] : [-b, -a], box = (n, what, x0, x1, y0, y1, z0, z1, paint, o) => { const [a, b] = X(x0, x1); return cube(T, name(n, what + '_' + w), [a, y0, z0], [b, y1, z1], paint, o); };
        box(1, 'end', 7.7, 12.9, Y - 2.75, Y + 2.75, Z - 1.75, Z + 2.4, (p, n, q) => {
            const m = plate(1.8)(p, n, q); if (n !== 'north') return [m, m];
            const x = p[0] * k, y = p[1] - Y;
            for (let i = 0; i < 4; i++) { const d = Math.hypot(x - 11.4, y + 1.95 - 1.3 * i); if (d < .56) return [at(COLD, 1), d < .3 ? FIRE[3] : FIRE[1]]; if (d < .72) return [at(METAL, 0), c('6A1C08')]; }
            for (let i = 0; i < 4; i++) for (const a of [8.5, 9.8]) if (Math.hypot(x - a, y + 1.95 - 1.3 * i) < .22) return [at(COLD, 1), FIRE[1]];
            return [m, m];
        }, { fine: 16 });
        box(1, 'cap', 12.8, 13.3, Y - 1.9, Y + 1.9, Z - 1.1, Z + 1.7, plate(3));
        // 2..11: the blades: root, angle (0 = up, + = outwards), length
        [[8.4, 22.0, 34, 6.6], [4.3, 22.0, -3, 7.0], [13.0, Y, 92, 4.4], [8.9, 17.2, 136, 6.6], [5.0, 17.2, 178, 5.6]].forEach(([x, y, g, L], i) => {
            const n = 2 + 2 * i + (k < 0 ? 1 : 0), P = [x * k, y, Z], o = { rot: [0, 0, -g * k], pivot: P, fine: 20 }, blade = (y0, y1, W, D, tip) => cube(T, name(n, 'blade' + (tip ? 2 : 1)), [P[0] - W, y + y0, Z - D], [P[0] + W, y + y1, Z + D], (p, f, q) => {
                if (f !== 'north' && f !== 'south') return [at(METAL, .4), at(METAL, .4)];
                const a = Math.abs(p[0] - P[0]), v = p[1] - y; if (tip && Math.hypot(a, Math.max(0, v - y1 + W)) > W) return null;
                return a > W - .2 || v > y1 - .28 && tip ? at(METAL, .2) : a < .09 ? [at(METAL, .4), c('7A2A08')] : [at(METAL, 2.6), v % 1.7 < .14 ? FIRE[0] : FIRE[2]];
            }, o);
            blade(-.4, L * .5, .78, .42, false); blade(L * .5 - .1, L, .62, .32, true);
        });
        // 12..15: the lit nozzles between the upper blades; 16..19: the dark ones farther out; 20..23: a disc at each end and at the foot of the lower blades
        const nozzle = (n, x, y, r, z) => { box(n, 'tube', x - r * .7, x + r * .7, y - r * .7, y + r * .7, z, z + 1.6, plate(1.2)); box(n, 'disc', x - r, x + r, y - r, y + r, z - .16, z, disc(x * k, y, r, .82), { fine: 22, not: front }); };
        const m = k > 0 ? 0 : 1;
        nozzle(12 + m, 9.4, 23.9, 1.15, Z - 1.0); nozzle(14 + m, 3.3, 24.0, 1.2, Z - 1.0);
        for (const [n, x, y] of [[16, 6.7, 25.3], [18, 12.4, 24.1]]) {
            box(n + m, 'shell', x - 1.35, x + 1.35, y - .95, y + 1.0, Z + .4, Z + 2.6, plate(.9)); box(n + m, 'peak', x - .9, x + .9, y + .9, y + 1.6, Z + .7, Z + 2.4, plate(.5));
            box(n + m, 'disc', x - .75, x + .75, y - .8, y + .7, Z + .2, Z + .4, disc(x * k, y - .05, .74, .62), { fine: 22, not: front }); box(n + m, 'stalk', x - .3, x + .3, 21.8, y - .8, Z + 1.0, Z + 1.7, plate(1));
        }
        nozzle(20 + m, 15.6, Y, 1.45, Z - 1.33); nozzle(22 + m, 9.0, 16.6, 1.15, Z - 1.9);
        // 24: the two great discs
        box(24, 'disc', 3.5 - 2.1, 3.5 + 2.1, Y - 2.1, Y + 2.1, Z - 1.86, Z - 1.6, p => { const d = Math.hypot(p[0] - 3.5 * k, p[1] - Y); return d > 2.05 ? null : [at(COLD, 1), d > 1.85 ? c('F0500C') : d > 1.5 ? FIRE[1] : d > 1.0 ? FIRE[2] : FIRE[3]]; }, { fine: 24, not: front });
    }
};

// ================================================================= the painted body (what is seen in first person: the right arm; the rest is under the pieces)
function paintSkin() {
    const k = 4, region = (u, v, w, h, f) => { for (let y = 0; y < h * k; y++) for (let x = 0; x < w * k; x++) { skin.x.fillStyle = `rgb(${f((x + .5) / k, (y + .5) / k).map(Math.round)})`; skin.x.fillRect(u * k + x, v * k + y, 1, 1); } };
    const limb = (u, v, w, h, d, f) => { for (const [n, a, b, W, H] of [['right', u, v + d, d, h], ['front', u + d, v + d, w, h], ['left', u + d + w, v + d, d, h], ['back', u + 2 * d + w, v + d, w, h], ['top', u + d, v, w, d], ['bottom', u + d + w, v, w, d]]) region(a, b, W, H, (x, y) => f(n, x, y, W, H)); };
    limb(0, 0, 8, 8, 8, (n, x, y) => n === 'front' ? face(4 - x, 32 - y) : n === 'bottom' ? SKIN[1] : HAIR[2]);
    limb(16, 16, 8, 12, 4, (n, x, y) => y > 9.6 ? PANTS[2] : CLOTH[3]);
    const arm = (n, x, y, w, h) => { if (n === 'top' || n === 'bottom') return at(METAL, 2 + (n === 'bottom' ? (x % 1 < .25 ? -2 : 1) : 0)); const q = y < 3.4 ? [y, 3.4] : y < 6 ? [y - 3.4, 2.6] : y < 9.6 ? [y - 6, 3.6] : [y - 9.6, 2.4]; if (q[0] < .3 && y > .5) return COLD[1]; if (y > 9.9 && x % 1 < .25) return METAL[1]; return plate(2.4)([0, 0, 0], n, { u: x, v: q[0], w, h: q[1], seed: Math.floor(y / 3) }); };
    limb(40, 16, 4, 12, 4, arm); limb(32, 48, 4, 12, 4, arm);
    const leg = (n, x, y) => y > 10.4 ? BOOT[1] : at(PANTS, 1.5 + chance(Math.floor(x), Math.floor(y))); limb(0, 16, 4, 12, 4, leg); limb(16, 48, 4, 12, 4, leg);
}
GEN.finish = () => {
    paintSkin();
    // two sides facing the same way on the same plane would flicker: the later box is moved out by a hair
    const still = Cube.all.filter(e => !e.rotation.some(t => t)), axis = { north: [2, 'from', -1], south: [2, 'to', 1], west: [0, 'from', -1], east: [0, 'to', 1], up: [1, 'to', 1], down: [1, 'from', -1] };
    let moved = 0;
    for (let n = 0; n < 6; n++) still.forEach((e, i) => still.slice(0, i).forEach(o => {
        for (const s in axis) {
            const [k, end, d] = axis[s];
            if (!e.faces[s].texture || !o.faces[s].texture || Math.abs(e[end][k] - o[end][k]) > 0.02) continue;
            if ([0, 1, 2].every(q => q === k || Math.min(e.to[q], o.to[q]) - Math.max(e.from[q], o.from[q]) > 0.05)) { e[end][k] = o[end][k] + d * 0.03; moved++; }
        }
    }));
    texSkin.fromDataURL(skin.e.toDataURL()); texParts.fromDataURL(cold.e.toDataURL()); new Texture({ name: 'genos_embers.png' }).fromDataURL(hot.e.toDataURL()).add(false);
    Canvas.updateAll();
    return { cubes: Cube.all.length, moved, groups: Group.all.map(g => g.name + ':' + g.children.length), filled: shelf[1] + shelf[2] };
};
window.GEN = GEN;
return GEN;
})();
