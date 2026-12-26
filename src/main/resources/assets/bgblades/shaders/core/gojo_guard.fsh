#version 150

// 0.125: the contour of Gojo's parry, from the silhouette of his whole model on the screen. Two passes give the exact
// distance from it in pixels: first along the row (row by row the nearest point of him), then down the column.
uniform sampler2D Sampler0;
uniform vec4 Guard; // width of the line, of the glow beyond it (pixels), strength of the glow, 0 = first pass / 1 = second

in vec4 col;
out vec4 fragColor;

const int N = 64;

float at(ivec2 p) {
    ivec2 s = textureSize(Sampler0, 0);
    if (p.x < 0 || p.y < 0 || p.x >= s.x || p.y >= s.y) return 0.0;
    return texelFetch(Sampler0, p, 0).r;
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    float reach = Guard.x + Guard.y + 1.0, hop = max(1.0, reach / float(N));
    if (Guard.w < 0.5) { // red: 1 = on him ... 0 = nothing within reach
        float near = 0.0;
        for (int i = 0; i <= N; i++) {
            float d = float(i) * hop;
            if (d > reach) break;
            int k = int(d + 0.5);
            if (max(at(p + ivec2(k, 0)), at(p - ivec2(k, 0))) > 0.5) { near = 1.0 - 0.95 * d / reach; break; }
        }
        fragColor = vec4(near, 0.0, 0.0, 1.0);
        return;
    }
    float best = 1e9;
    for (int i = 0; i <= N; i++) {
        float d = float(i) * hop;
        if (d > reach || d >= best) break;
        int k = int(d + 0.5);
        float r = max(at(p + ivec2(0, k)), at(p - ivec2(0, k)));
        if (r > 0.02) best = min(best, length(vec2((1.0 - r) / 0.95 * reach, d)));
    }
    if (best > reach) discard;
    float o = clamp((best - Guard.x) / Guard.y, 0.0, 1.0), glow = Guard.z * (1.0 - o) * (1.0 - o);
    float a = col.a * mix(1.0, glow, smoothstep(Guard.x - 0.5, Guard.x + 0.8, best));
    if (a < 0.004) discard;
    fragColor = vec4(col.rgb, a);
}
