#version 150
// The slot highlight as the lifted lens of an iOS segmented control while it is being operated:
// clear, a little magnified, its rim pulling in what lies around it with rainbow dispersion.
// Runs after the items are drawn, so it bends them too.
uniform sampler2D Sampler0; // copy of the screen with everything under the lens

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform LensInfo {
    vec4 Rect;  // centre x, y (framebuffer px, bottom-left origin), half width, half height
    vec4 Shape; // corner radius px, px per GUI px, presence 0..1, centre magnification
};

out vec4 fragColor;

// x = signed distance, yz = outward normal. Continuous (superellipse) corners like the other glass.
vec3 shape(vec2 p, vec2 b, float r) {
    float rc = min(r * 1.28, min(b.x, b.y));
    float e = 2.0 + 0.67 * clamp((rc / max(r, 1e-6) - 1.0) / 0.28, 0.0, 1.0);
    vec2 w = abs(p) - (b - rc);
    vec2 s = vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float g = max(w.x, w.y);
    vec2 q = max(w, 0.0);
    float m = max(max(q.x, q.y), 1e-6);
    vec2 k = q / m;
    float l = m * pow(pow(k.x, e) + pow(k.y, e), 1.0 / e);
    float dist = (g > 0.0) ? l - rc : g - rc;
    vec2 n = (g > 0.0) ? normalize(pow(k, vec2(e - 1.0))) : ((w.x > w.y) ? vec2(1.0, 0.0) : vec2(0.0, 1.0));
    return vec3(dist, s * n);
}

vec3 scene(vec2 px) {
    return texture(Sampler0, px / InSize).rgb;
}

// ---- Edge light, the same as the rest of the glass (see liquid_glass_gui.fsh) --------------------------------------
const float RIM_GAIN = 78.0 / 255.0;
const float RIM_SHARP_COS = 0.1736; // cos 80 deg
const float RIM_WIDE_COS = 0.6157;  // cos(0.65 * 80 deg)

float lobe(float n, float c) {
    return clamp((abs(n) - c) / (1.0 - c), 0.0, 1.0);
}

float edgeLight(float d, float sharp, float wide, float hs, float hd) {
    float sum = 0.0;
    for (int k = 0; k < 4; k++) {
        float x = max(d + (float(k) + 0.5) * 0.25 - 0.5, 0.0);
        if (x < hs) sum += sharp * (1.0 - 0.75 * x / hs);
        if (x < hd) {
            float t = wide * (1.0 - x / hd);
            sum += t / (1.0 + 11.333 * (1.0 - t));
        }
    }
    return 0.25 * sum;
}

void main() {
    vec2 coord = gl_FragCoord.xy;
    float u = Shape.y;
    float a = Shape.z;
    vec2 p = coord - Rect.xy;
    vec3 s = shape(p, Rect.zw, Shape.x);
    float d = -s.x; // depth inside the lens
    vec2 n = s.yz;

    // Soft shadow under the lifted lens.
    float below = shape(p + vec2(0.0, 1.5 * u), Rect.zw, Shape.x).x;
    float shadow = 0.22 * a * (1.0 - smoothstep(-1.5 * u, 4.0 * u, below));
    if (d < -1.0 && shadow < 0.004) discard;
    vec3 outside = scene(coord) * (1.0 - shadow);
    if (d < -1.0) {
        fragColor = vec4(outside, 1.0);
        return;
    }

    float R = min(Rect.z, Rect.w);
    float t = clamp(1.0 - max(d, 0.0) / (0.42 * R), 0.0, 1.0);
    // The rim samples outward: neighbours are pulled in and compressed, as around the iOS lens.
    float bend = 0.5 * R * t * sqrt(t) * a;
    // The middle is lifted: slightly magnified, easing back to 1 at the rim.
    float mag = mix(1.0, Shape.w, a);
    vec2 base = Rect.xy + p / mix(mag, 1.0, t);

    vec3 col;
    if (bend > 0.3) {
        // Seven wavelengths, each bent a little differently, so edges break into a continuous rainbow.
        vec3 sum = vec3(0.0);
        vec3 norm = vec3(0.0);
        for (int k = 0; k < 7; k++) {
            float f = 1.0 + 0.6 * (float(k) / 3.0 - 1.0);
            vec3 w = k == 0 ? vec3(1.0, 0.0, 0.0) : k == 1 ? vec3(0.8, 0.3, 0.0) : k == 2 ? vec3(0.5, 0.7, 0.0)
                   : k == 3 ? vec3(0.0, 1.0, 0.2) : k == 4 ? vec3(0.0, 0.7, 0.7) : k == 5 ? vec3(0.0, 0.2, 1.0)
                   : vec3(0.4, 0.0, 0.8);
            sum += scene(base + n * bend * f) * w;
            norm += w;
        }
        col = sum / norm;
    } else {
        col = scene(base + n * bend);
    }

    float px = max(u / 3.0, 0.75);
    float dd = d / px;
    float around = dot(scene(coord + n * 6.0 * px), vec3(0.2126, 0.7152, 0.0722));
    col = mix(col, vec3(1.0), 0.03 * a);
    // Edge light from above and below, in the colour of what is under it.
    float pt = u / 2.25;
    float hd = min(8.0 * pt, 0.8 * R);
    // A rounder outline for the wide lobe, so that the corners show no diagonal seam.
    float round_ = min(max(hd * 1.3, Shape.x), R);
    vec2 q = abs(p) - (Rect.zw - round_);
    vec2 soft = (q.x > 0.0 && q.y > 0.0) ? normalize(q * sign(p)) : n;
    float alpha = edgeLight(max(d, 0.0), lobe(n.y, RIM_SHARP_COS), lobe(soft.y, RIM_WIDE_COS), max(pt, 1.0), hd);
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    float adapt = pow(max(1.0 - luma, 0.0) / (1.0 - 60.0 / 255.0), 0.3);
    col = clamp(col + alpha * a * (vec3(RIM_GAIN * adapt) + 0.35 * (col - vec3(luma))), 0.0, 1.0);
    // On bright scenery a thin grey edge on the sides, as around the iOS lens in light mode.
    float contour = 1.0 - smoothstep(0.8, 2.0, dd);
    col = mix(col, vec3(0.25), 0.30 * a * contour * (1.0 - n.y * n.y) * smoothstep(0.15, 0.6, around));

    fragColor = vec4(mix(outside, col, smoothstep(-0.75, 0.75, d)), 1.0);
}
