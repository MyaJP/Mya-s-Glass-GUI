#version 150
// The slot highlight as the lifted lens of an iOS tab bar (_UILiquidLensView): clear glass, no tint and no blur.
// It bends two layers. Behind, everything under the lens is read from further out just inside the rim, so the edge of
// the bar shows inside the lens: moved inward across the middle, curling back out to the rim at both ends. On top, while the
// lens moves, the items are magnified and read from further in near the rim, so they flare outward as it passes over
// them; at rest they are left as the game draws them, so that stack counts in the corner stay readable.
// Red and blue split across the outer band of both. Values: liquid_glass_widgets (IndicatorLensOptics), MIT.
// Runs after the items are drawn.
uniform sampler2D Sampler0; // copy of the screen with everything under the lens
uniform sampler2D Sampler1; // copy taken before the slot contents were drawn

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform LensInfo {
    vec4 Rect;  // centre x, y (framebuffer px, bottom-left origin), half width, half height
    vec4 Shape; // corner radius px, px per GUI px, presence 0..1, content magnification (0 = a slider thumb)
    vec4 Grid;  // a slot centre x, y, and the distance between slot centres x, y (px)
    vec4 Extra; // x = how much the lens is moving, y = how far it magnifies (both 0..1), z = 1 for a continuous capsule
};

out vec4 fragColor;

// The warp of the contents in points of the iOS tab bar lens, 73.6 pt tall (liquid_glass_widgets, read from iOS 27 UIKit;
// direction and reach checked against device screenshots).
const float LENS_HALF_PT = 36.8;
const float FRONT_DISP = 17.5;   // contents: read this far further in at the rim
const float FRONT_BEVEL = 11.2;
// Backdrop: read further out along the rim normal (9 pt on iOS, a little more on a lens this small), strongest just
// inside the rim and nothing at the rim itself. So a straight edge behind the lens stays flat, moved inward, and curls
// back to meet itself at the rim, and the end of a bar shows as a round end concentric with the lens, as on device.
const float BACK_DISP = 11.0;
const float BACK_RISE = 8.0;
const float BACK_BEVEL = 36.0;
// Samples stop this many GUI px outside the lens (iOS repeats the edge of its capture there).
const float BACK_MARGIN = 1.0;
const float SPLIT = 3.0;
const float SPLIT_BAND = 14.0;
const float OVALIZATION = 0.5;

// Signed distance to the lens (negative inside) and the outward normal of the rim. The corner is the same continuous
// ("squircle") one as on the rest of the glass (sdgBox in liquid_glass_gui.fsh): it starts earlier than a circular arc
// and is a superellipse, so the curvature does not jump where it leaves the straight edge.
vec3 lensShape(vec2 p) {
    float r = min(Shape.x, min(Rect.z, Rect.w));
    // The hotbar's lens (Extra.z) is the same continuous capsule as its bar and pill (sdgBox in liquid_glass_gui.fsh).
    float hs = min(Rect.z, Rect.w);
    float hl = max(Rect.z, Rect.w);
    if (Extra.z > 0.5 && hl > hs * 1.001) {
        bool horizontal = Rect.z > Rect.w;
        vec2 a = horizontal ? abs(p) : abs(p.yx);
        float ext = min(hs * 1.28, hl);
        float power = ext / hs;
        float x = max(a.x - (hl - ext), 0.0);
        float t = max(x / ext, 1e-6);
        float sx = (t < 1.0) ? hs * pow(t, power) : hs + (x - ext);
        float ds = (t < 1.0) ? pow(t, power - 1.0) : 1.0;
        vec2 along = vec2(sx * ds, a.y);
        float len = length(along);
        vec2 cn = (len > 1e-7) ? along / len : vec2(0.0, 1.0);
        vec2 cs = vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
        return vec3(length(vec2(sx, a.y)) - hs, cs * (horizontal ? cn : cn.yx));
    }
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

// Backdrop read at `back`, with the contents at `warped` laid over it, each slot's item magnified by `zoom` about its
// own centre (as the iOS tabs are). `others` is how much of the items in other slots to show: none while the lens rests, so that
// their edges do not sit in its rim.
vec3 layered(vec2 back, vec2 warped, float reveal, float others, float zoom) {
    vec2 slot = Grid.xy + Grid.zw * floor((warped - Grid.xy) / Grid.zw + 0.5);
    vec2 front = slot + (warped - slot) / zoom;
    back = clamp(back, Rect.xy - Rect.zw - BACK_MARGIN * Shape.y, Rect.xy + Rect.zw + BACK_MARGIN * Shape.y);
    vec3 under = texture(Sampler1, back / InSize).rgb;
    reveal *= distance(slot, Grid.xy) < 1.0 ? 1.0 : others;
    // Sharpened bilinear: keeps the pixel art of a magnified item crisp without stair steps.
    vec2 t = front - 0.5;
    vec2 q = floor(t) + clamp((fract(t) - 0.5) * 2.5 + 0.5, 0.0, 1.0) + 0.5;
    vec3 top = texture(Sampler0, q / InSize).rgb;
    vec3 diff = abs(top - texture(Sampler1, q / InSize).rgb);
    float cover = smoothstep(0.004, 0.03, max(diff.r, max(diff.g, diff.b)));
    cover *= clamp(0.5 - lensSd(warped - Rect.xy), 0.0, 1.0);
    return mix(under, top, cover * reveal);
}

// ---- Slider thumb ----------------------------------------------------------------------------------------------
// UISlider's lifted thumb is a different lens from the tab bar's: clear across the middle, and only a narrow band at
// the rim reads from further inside. So the track keeps its own shape and flares into the two ends, as in an iOS 27
// screenshot (liquid_glass_widgets, ios27_parity_light). No dispersion. Points of the 37.2 pt tall thumb.
const float THUMB_HALF_PT = 18.6;
const float THUMB_DISP = 6.5;
const float THUMB_BAND = 4.5;

// ---- Rim: thin and neutral, lit from above and below -----------------------------------------------------------
const float HAIRLINE = 0.22;      // the outline darkens by this share at the sides, less toward the lit top and bottom
const float RIM_CORE = 0.30;      // crisp highlight just inside the outline
const float RIM_TAIL = 0.07;      // and its short soft falloff
const float RIM_AROUND = 0.12;    // how much of it remains at the sides
const float SHADOW = 0.12;
// The rim's faint dispersion, warm on the left and cool on the right: 5 to 8 % on white in device screenshots.
const float TINT = 0.12;
const vec3 WARM = vec3(1.0, 0.93, 0.55);
const vec3 COOL = vec3(0.55, 0.80, 1.0);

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
    float below = lensSd(p + vec2(0.0, 3.0 * k));
    float shadow = SHADOW * a * (1.0 - smoothstep(-5.0 * k, 8.0 * k, below));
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

    // The contents are bent only while the lens moves; how far they are magnified is given separately.
    float motion = Extra.x;
    float lifted = a * motion;
    float zoom = mix(1.0, Shape.w, a * Extra.y);
    float kc = 1.1 * k;
    vec2 warped = coord - bent * FRONT_DISP * kc * lifted * profile(depth, FRONT_BEVEL * kc);
    float reveal = mix(1.0, smoothstep(0.65 * kc, 2.0 * kc, depth), lifted);
    vec2 rel = p / max(Rect.zw, vec2(1.0));
    float lift = profile(depth, BACK_BEVEL * k) * smoothstep(0.0, BACK_RISE * k, depth);
    vec2 back = coord + bent * BACK_DISP * k * a * lift;
    float others = max(motion, clamp(distance(Rect.xy, Grid.xy) / (4.0 * u), 0.0, 1.0));

    vec3 col;
    bool thumb = Shape.w < 0.5;
    float split = SPLIT * k * a * clamp(1.0 - depth / (SPLIT_BAND * k), 0.0, 1.0);
    if (thumb) {
        float kt = Rect.w / THUMB_HALF_PT;
        float band = clamp(1.0 - depth / (THUMB_BAND * kt), 0.0, 1.0);
        col = texture(Sampler0, (coord - n * THUMB_DISP * kt * a * band * band) / InSize).rgb;
    } else if (split > 0.2) {
        vec2 dir = vec2(rel.y, rel.x);
        float dl = length(dir);
        dir = dl > 1e-4 ? dir / dl : vec2(0.0);
        vec3 sum = vec3(0.0);
        vec3 norm = vec3(0.0);
        for (int i = 0; i < 5; i++) {
            float st = float(i) * 0.5 - 1.0;
            vec3 w = max(vec3(0.0), vec3(1.0) - abs(vec3(st) - vec3(1.0, 0.0, -1.0)) / 1.2);
            vec2 off = dir * split * 0.85 * st;
            sum += layered(back + off, warped + off * motion, reveal, others, zoom) * w;
            norm += w;
        }
        col = sum / norm;
    } else {
        col = layered(back, warped, reveal, others, zoom);
    }

    // The native lens' shadow inside its own top edge (its silhouette pushed down), and the faint lift of clear glass.
    col *= 1.0 - 0.06 * a * smoothstep(-3.0 * k, 3.0 * k, lensSd(p + vec2(0.0, 7.0 * k)));
    col += 0.02 * a * (1.0 - col);

    float line = max(0.55 * pt, 1.0);
    float hairline = clamp(line + 0.5 - d, 0.0, 1.0);
    float across = clamp(1.0 - n.y * n.y, 0.0, 1.0);
    col *= 1.0 - a * HAIRLINE * mix(0.25, 1.0, across) * hairline;

    float vertical = abs(n.y);
    float lobes = RIM_AROUND + (1.0 - RIM_AROUND) * vertical * vertical * vertical;
    float ease = pow(clamp(1.0 - dot(col, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0), 0.3);
    float inset = max(d - line, 0.0) / pt;
    float rim = lobes * ease * (RIM_CORE * exp(-inset / 0.9) + RIM_TAIL * exp(-inset / 4.0)) * (1.0 - hairline);
    col = clamp(col + a * rim, 0.0, 1.0);
    if (!thumb) {
        col = mix(col, n.x < 0.0 ? WARM : COOL, a * TINT * abs(n.x) * exp(-inset / 2.5) * (1.0 - hairline));
    }

    fragColor = vec4(mix(outside, col, smoothstep(-0.75, 0.75, d)), 1.0);
}
