/* 0.187: Muichiro's hat (the user's three pictures): a wide black cone of ribs that sinks to its rim, a rolled edge, a cord under the chin, bowed forward.
 * Built INSIDE Blockbench (an empty "Generic Model" project, 1002 x 422): HAT.build(), saved there as tools/muichiro_hat.bbmodel; tools/muichirohair.py
 * reads that file and puts it on his head (python tools/muichiroskin.py). Space of the model, pixels: +Y up, +X HIS RIGHT, -Z ahead; the head is 8 wide, y 24 to 32.
 * MID, BOW, WIDE, HIGH, SINK are also in muichirohair.py (HAT): what of the hair would come through the hat is pressed under it. Change both.
 */
window.HAT = (() => {
const W = 1002, H = 422, N = 48, MID = [0, 32.5, -.3], BOW = 14 * Math.PI / 180, WIDE = 10.6, HIGH = 5.5, SINK = 1.2;
const put = (r, h, g) => { const x = r * Math.sin(g), z = -r * Math.cos(g); return [MID[0] + x, MID[1] + h * Math.cos(BOW) + z * Math.sin(BOW), MID[2] + z * Math.cos(BOW) - h * Math.sin(BOW)]; };
const cone = r => HIGH * Math.pow(Math.max(0, 1 - r / WIDE), SINK);
let seed = 7; const random = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
const clamp = (v, a, b) => Math.min(b, Math.max(a, v)), step = (a, b, v) => { const k = clamp((v - a) / (b - a), 0, 1); return k * k * (3 - 2 * k); };

function picture() {
    const e = document.createElement('canvas'); e.width = W; e.height = H; const c = e.getContext('2d'), im = c.createImageData(W, H), RIBS = 84;
    const own = Array.from({ length: RIBS }, () => [random(), random(), random()]);
    const set = (x, y, q) => { const i = (y * W + x) * 4; im.data[i] = clamp(q * .97, 0, 255); im.data[i + 1] = clamp(q * .97, 0, 255); im.data[i + 2] = clamp(q * 1.07, 0, 255); im.data[i + 3] = 255; };
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
        const u = ((x - 1) / 1000 + 1) % 1, k = Math.floor(u * RIBS), f = u * RIBS - k, [a, b, d] = own[k]; let q;
        if (y < 260) {          // the outside, from the point to the rim: strips laid like tiles, each row a little over the next
            const v = clamp((y - 1) / 257, 0, 1); q = 25 + 9 * a + 13 * Math.sin(Math.PI * f) * step(.02, .25, v);
            q -= 13 * step(.16, .03, Math.min(f, 1 - f)) * step(.05, .3, v);
            [.44, .70, .90].forEach((t, i) => { const s = v - t - .05 * ([b, d, a][i] - .5); q += s < 0 && s > -.03 ? 6 : 0; q -= 14 * step(.05, 0, s) * (s >= 0 ? 1 : 0); });
            q += 10 * step(.25, 0, v); q += 5 * Math.sin(x * 1.9 + y * .11 + 40 * a) * (1 - .5 * f) * .5;
        } else if (y < 302) {   // the rolled edge, wound with cord
            const v = (y - 261) / 40; q = 17 + 24 * Math.pow(Math.max(0, Math.sin(Math.PI * clamp(v * 1.5, 0, 1))), 1.5) + 5 * Math.sin((u * 220 + v * 1.4) * 2 * Math.PI);
        } else if (y < 402) {   // the inside: in the shade, ribs and two hoops
            const v = (y - 303) / 98; q = 12 + 7 * Math.sin(Math.PI * f) - 6 * step(.14, .03, Math.min(f, 1 - f)) + (Math.abs(v - .35) < .03 || Math.abs(v - .7) < .03 ? 9 : 0);
        } else { const v = (y - 403) / 18; q = 15 + 9 * Math.sin(Math.PI * clamp(v, 0, 1)) + 3 * Math.sin(x * .9 + y); }   // the cord
        set(x, y, q);
    }
    c.putImageData(im, 0, 0); return e.toDataURL();
}

function net(name, rows, vs, tex, around) {
    const m = new Mesh({ name, origin: [0, 0, 0], rotation: [0, 0, 0], vertices: {}, faces: {} }), key = {}, M = rows[0].length, last = around ? M : M - 1;
    const id = (r, c) => { const p = rows[r][c % M], k = p.map(v => v.toFixed(3)).join(); return key[k] || (key[k] = m.addVertices(p)[0]); };
    for (let r = 0; r + 1 < rows.length; r++) for (let c = 0; c < last; c++) {
        const at = [[r, c], [r + 1, c], [r + 1, c + 1], [r, c + 1]], q = [], uv = {};
        for (const [a, b] of at) { const i = id(a, b); if (!q.includes(i)) { q.push(i); uv[i] = around ? [1 + 1000 * b / M, vs[a]] : [vs[b], 1 + 1000 * a / (rows.length - 1)]; } }
        if (q.length > 2) m.addFaces(new MeshFace(m, { vertices: q, uv, texture: tex.uuid }));
    }
    m.addTo(Group.all.find(g => g.name === 'head')).init(); return m;
}

function build() {
    Mesh.all.slice().forEach(m => m.remove()); Group.all.slice().forEach(g => g.remove()); Texture.all.slice().forEach(t => t.remove());
    new Group({ name: 'head', origin: [0, 24, 0] }).init();
    const tex = new Texture({ name: 'muichiro_hat.png' }).fromDataURL(picture()).add(false); tex.uv_width = W; tex.uv_height = H;
    const lathe = P => P.map(([r, h]) => Array.from({ length: N }, (_, j) => put(r, h, 2 * Math.PI * j / N))), T = Array.from({ length: 13 }, (_, i) => i / 12);
    net('hat_out', lathe(T.map(t => [WIDE * t, cone(WIDE * t)])), T.map(t => 1 + 257 * t), tex, true);
    const roll = Array.from({ length: 9 }, (_, i) => i / 8); net('hat_rim', lathe(roll.map(t => { const g = 2.3 - t * 4.6; return [WIDE + .10 + .27 * Math.cos(g), .0 + .27 * Math.sin(g)]; })), roll.map(t => 261 + 40 * t), tex, true);
    const I = Array.from({ length: 9 }, (_, i) => 1 - i / 8); net('hat_in', lathe(I.map(t => [(WIDE - .05) * t, cone(WIDE * t) - .2 * (1 - t) - .06])), I.map(t => 303 + 98 * (1 - t)), tex, true);
    // the cord: out of the hat, down before the ears, under the chin
    const half = [[5.15, 33.3, -1.5], [4.95, 31, -1.6], [4.72, 28.5, -1.75], [4.40, 26, -1.95], [4.22, 24.4, -2.1], [3.75, 23.82, -2.2], [2, 23.72, -2.3]];
    const way = [...half, [0, 23.70, -2.35], ...half.slice().reverse().map(([x, y, z]) => [-x, y, z])], rows = way.map((p, i) => {
        const a = way[Math.max(0, i - 1)], b = way[Math.min(way.length - 1, i + 1)], l = Math.hypot(b[0] - a[0], b[1] - a[1]), n = [-(b[1] - a[1]) / l, (b[0] - a[0]) / l];
        return [[-1, -1], [1, -1], [1, 1], [-1, 1], [-1, -1]].map(([o, s]) => [p[0] + n[0] * o * .09, p[1] + n[1] * o * .09, p[2] + s * .27]);
    });
    net('hat_cord', rows, [403, 407, 412, 416, 420], tex, false);
    Canvas.updateAll(); return Mesh.all.map(m => [m.name, Object.keys(m.vertices).length, Object.keys(m.faces).length]);
}
return { build };
})();
