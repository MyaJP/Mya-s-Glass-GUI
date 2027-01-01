#version 150
// The slot highlight as the lifted lens of an iOS tab bar while it is being dragged.
// Two layers: behind, a crescent along the top and bottom of the rim shows what lies just beyond the lens; on top, the
// items and counts are read from further in, so they flare outward into a narrow band at the rim. Red and blue split there.
// Runs after the items are drawn.
uniform sampler2D Sampler0; // copy of the screen with everything under the lens
uniform sampler2D Sampler1; // copy taken before the slot contents were drawn

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform LensInfo {
    vec4 Rect;  // centre x, y (framebuffer px, bottom-left origin), half width, half height
    vec4 Shape; // corner radius px, px per GUI px, presence 0..1, content magnification
};

out vec4 fragColor;

// The warp of the contents in points of the iOS tab bar lens, 73.6 pt tall (liquid_glass_widgets, read from iOS 27 UIKit;
// direction and reach checked against device screenshots).
const float LENS_HALF_PT = 36.8;
const float FRONT_DISP = 17.5;
const float FRONT_BEVEL = 11.2;
const float SPLIT = 1.7;
const float SPLIT_BAND = 8.8;
const float OVALIZATION = 0.5;
// The crescent, in GUI px: its thickness at the very top and bottom, and how far beyond the rim it looks. It is drawn
// from the outline itself (not UIKit's bend), so that its inner edge runs parallel to the rim on a lens this small.
const float CRESCENT = 2.6;
const float CRESCENT_REACH = 1.5;

// Signed distance to the lens (negative inside) and the outward normal of the rim. The corner is the same continuous
// ("squircle") one as on the rest of the glass (sdgBox in liquid_glass_gui.fsh): it starts earlier than a circular arc
// and is a superellipse, so the curvature does not jump where it leaves the straight edge.
vec3 lensShape(vec2 p) {
    float r = min(Shape.x, min(Rect.z, Rect.w));
    float rc = min(r * 1.28, min(Rect.z, Rect.w));
    float e = 2.0 + 0.67 * clamp((rc / max(r, 1e-6) - 1.0) / 0.28, 0.0, 1.0);
    vec2 w = abs(p) - (Rect.zw - rc);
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

float lensSd(vec2 p) {
    return lensShape(p).x;
}

float profile(float depth, float bevel) {
    float t = clamp(1.0 - depth / max(bevel, 1e-3), 0.0, 1.0);
    return (1.0198039 - sqrt(1.04 - t * t)) / 0.8198039;
}

// Backdrop at `here` (inside the crescent, at `beyond` instead) with the contents read at `front` laid over it.
vec3 layered(vec2 here, vec2 beyond, float crescent, vec2 front, float reveal) {
    // The crescent takes the middle one of three samples along the way out, so that a hairline just beyond the rim
    // (the edge of the hotbar) does not show up as a speck where the crescent crosses it.
    vec2 outward = normalize(beyond - here) * Shape.y;
    vec3 near = texture(Sampler1, (beyond - 0.7 * outward) / InSize).rgb;
    vec3 mid = texture(Sampler1, (beyond + 0.3 * outward) / InSize).rgb;
    vec3 far = texture(Sampler1, (beyond + 1.3 * outward) / InSize).rgb;
    vec3 past = max(min(near, mid), min(max(near, mid), far));
    vec3 under = mix(texture(Sampler1, here / InSize).rgb, past, crescent);
    vec3 top = texture(Sampler0, front / InSize).rgb;
    vec3 diff = abs(top - texture(Sampler1, front / InSize).rgb);
    float cover = smoothstep(0.004, 0.03, max(diff.r, max(diff.g, diff.b)));
    cover *= clamp(0.5 - lensSd(front - Rect.xy), 0.0, 1.0);
    return mix(under, top, cover * reveal);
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
    float pt = u / 2.25; // a point of screen, for the rim lines
    float k = Rect.w / LENS_HALF_PT; // a point of the iOS lens, for its optics
    vec2 p = coord - Rect.xy;
    float sd = lensSd(p);
    float d = -sd; // depth inside the lens

    // Soft shadow under the lifted lens.
    float below = lensSd(p + vec2(0.0, 7.0 * pt));
    float shadow = 0.045 * a * (1.0 - smoothstep(-6.0 * pt, 8.0 * pt, below));
    if (d < -1.0 && shadow < 0.004) discard;
    vec3 outside = texture(Sampler0, coord / InSize).rgb * (1.0 - shadow);
    if (d < -1.0) {
        fragColor = vec4(outside, 1.0);
        return;
    }

    float depth = max(d, 0.0);
    vec2 n = lensShape(p).yz;
    vec2 ellipse = p / max(Rect.zw * Rect.zw, vec2(1.0));
    float len = length(ellipse);
    vec2 bent = len > 1e-6 ? normalize(mix(n, ellipse / len, OVALIZATION)) : n;

    // Behind: the crescent follows the outline and thins out toward the sides.
    // On top: magnified, then read from further in, so what reaches the rim is stretched out to it.
    float thick = CRESCENT * u * bent.y * bent.y * a;
    float crescent = (1.0 - smoothstep(thick - 0.35 * u, thick + 0.35 * u, depth)) * smoothstep(0.0, 0.5 * u, thick);
    vec2 beyond = coord + bent * (depth + CRESCENT_REACH * u);
    vec2 front = Rect.xy + p / mix(1.0, Shape.w, a) - bent * FRONT_DISP * k * a * profile(depth, FRONT_BEVEL * k);
    float reveal = mix(1.0, smoothstep(0.65 * k, 2.0 * k, depth), a);

    vec3 col;
    float split = SPLIT * k * a * clamp(1.0 - depth / (SPLIT_BAND * k), 0.0, 1.0);
    if (split > 0.2) {
        vec2 rel = p / max(Rect.zw, vec2(1.0));
        vec2 dir = vec2(rel.y, rel.x);
        float dl = length(dir);
        dir = dl > 1e-4 ? dir / dl : vec2(0.0);
        vec3 sum = vec3(0.0);
        vec3 norm = vec3(0.0);
        for (int i = 0; i < 5; i++) {
            float st = float(i) * 0.5 - 1.0;
            vec3 w = max(vec3(0.0), vec3(1.0) - abs(vec3(st) - vec3(1.0, 0.0, -1.0)) / 1.2);
            vec2 off = dir * split * 0.85 * st;
            sum += layered(coord + off, beyond + off, crescent, front + off, reveal) * w;
            norm += w;
        }
        col = sum / norm;
    } else {
        col = layered(coord, beyond, crescent, front, reveal);
    }

    // Edge light from above and below, just inside the outline, in the colour of what is under it.
    float line = max(0.55 * pt, 1.0);
    float R = min(Rect.z, Rect.w);
    float hd = min(8.0 * pt, 0.8 * R);
    float alpha = edgeLight(max(d - line, 0.0), lobe(n.y, RIM_SHARP_COS), lobe(n.y, RIM_WIDE_COS), max(pt, 1.0), hd);
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    float adapt = pow(max(1.0 - luma, 0.0) / (1.0 - 60.0 / 255.0), 0.3);
    col = clamp(col + alpha * a * (vec3(RIM_GAIN * adapt) + 0.35 * (col - vec3(luma))), 0.0, 1.0);
    // The thin dark outline all round.
    col *= 1.0 - 0.22 * a * clamp(line + 0.5 - d, 0.0, 1.0);

    fragColor = vec4(mix(outside, col, smoothstep(-0.75, 0.75, d)), 1.0);
}
