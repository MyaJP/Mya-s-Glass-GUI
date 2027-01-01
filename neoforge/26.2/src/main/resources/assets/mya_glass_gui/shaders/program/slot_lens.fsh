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

// ---- Optics of the glass edge -------------------------------------------------------------------------------------
// The edge is a real 3D surface: a convex squircle bevel BEVEL_W wide and BEVEL_H high on a slab SLAB thick, looked
// at straight on. Reflection is Fresnel off that surface, refraction is Snell's law through it. Lengths are in pixels
// of the iOS @3x screenshot the shape and the lights were fitted to (a 48 pt control has BEVEL_W = 38).
const float BEVEL_W = 38.0;
const float BEVEL_H = 53.0;
const float BEVEL_N = 3.16;
const float SLAB = 31.6;

// Height (x) and slope (y) of the surface at depth d in from the edge.
vec2 bevel(float d) {
    float x = clamp(d / BEVEL_W, 1e-4, 1.0);
    float a = 1.0 - pow(1.0 - x, BEVEL_N);
    float slope = BEVEL_H / BEVEL_W * pow(max(1.0 - x, 1e-6), BEVEL_N - 1.0) * pow(a, 1.0 / BEVEL_N - 1.0);
    return vec2(BEVEL_H * pow(a, 1.0 / BEVEL_N), x < 1.0 ? slope : 0.0);
}

// Light from above and below, a little behind the glass (back light): what a reflected ray ends up seeing.
float studioLight(vec3 r, float elevation, float sharpness, float power) {
    float c = cos(elevation);
    float s = r.z * sin(elevation) - 1.0;
    return power * (exp(sharpness * (r.y * c + s)) + exp(sharpness * (-r.y * c + s)));
}

float lamps(vec3 r) {
    return studioLight(r, -0.205, 1.92, 1.093)
         + studioLight(r, -1.078, 19.4, 0.680)
         + studioLight(r, -1.330, 300.0, 0.501);
}

// Share of the pixel taken by reflected light, n2 = outward direction of the edge, ior = index of refraction.
float edgeReflection(float d, vec2 n2, float ior) {
    float slope = bevel(d).y;
    float nz = inversesqrt(1.0 + slope * slope);
    vec3 normal = vec3(n2 * slope * nz, nz);
    vec3 r = reflect(vec3(0.0, 0.0, -1.0), normal);
    float f0 = (ior - 1.0) / (ior + 1.0);
    f0 *= f0;
    float fresnel = f0 + (1.0 - f0) * pow(max(1.0 - nz, 0.0), 5.0);
    // The lamps are panels above and below, none at the sides.
    float panel = 1.0 - pow(max(1.0 - n2.y * n2.y, 0.0), 0.43);
    // What the flat face reflects is already part of the veil, so only the extra from the slope counts. That also
    // keeps the middle free of seams where the nearest edge changes.
    return max(fresnel * lamps(r) - f0 * lamps(vec3(0.0, 0.0, 1.0)), 0.0) * panel;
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
    // Reflection off the edge, same surface and lights as the rest of the glass.
    float light = 0.0;
    for (int k = 0; k < 4; k++) light += min(edgeReflection(max(d + (float(k) + 0.5) * 0.25 - 0.5, 0.02) / (0.4 * px), n, 1.5), 0.92);
    // Less edge light on brighter glass, by the same rule as the rest of the glass.
    float body = dot(col, vec3(0.2126, 0.7152, 0.0722));
    float adapt = pow(max(1.0 - body, 0.0) / (1.0 - 60.0 / 255.0), 0.3);
    col = min(col + clamp(0.3 * a * light, 0.0, 0.92) * (1.0 - 60.0 / 255.0) * adapt, 1.0);
    // On bright scenery a thin grey edge on the sides, as around the iOS lens in light mode.
    float contour = 1.0 - smoothstep(0.8, 2.0, dd);
    col = mix(col, vec3(0.25), 0.30 * a * contour * (1.0 - n.y * n.y) * smoothstep(0.15, 0.6, around));

    fragColor = vec4(mix(outside, col, smoothstep(-0.75, 0.75, d)), 1.0);
}
