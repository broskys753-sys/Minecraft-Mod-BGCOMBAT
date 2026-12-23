// 0.122: Seiran's blue, a little lighter. Only what is more blue than anything else moves: whites, blacks and the reds of the ultimate stay as they are.
// The same numbers are in SeiranFx.lighter and in tools/srlight.py: change them together. Works on premultiplied colours too.
vec3 lighter(vec3 c) {
    float d = max(c.b - max(c.r, c.g), 0.0);
    return c + vec3(0.18, 0.34, 0.20) * d;
}
