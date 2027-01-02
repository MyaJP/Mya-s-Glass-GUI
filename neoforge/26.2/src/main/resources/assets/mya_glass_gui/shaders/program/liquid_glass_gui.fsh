#version 150
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform CustomUniforms {
    float Time;
    vec4 Mouse;
    float ScreenWantsBlur;
    vec3 RIM_LIGHT_VEC;
    vec4 RIM_LIGHT_COLOR;
    float EPS_PIX;
    float DebugStep;
    float Pixelated;
    float PixelGridSize;
    float HoverScalePx;
    float FocusScalePx;
    float FocusBorderWidthPx;
    float FocusBorderIntensity;
    float FocusBorderSpeed;
    float VeilScale;
};

#define MAX_WIDGETS 64
layout(std140) uniform WidgetInfo {
    float Count;
    vec4 LayerRanges[16];
    vec4 LayerBounds[16];
    vec4 Rects[MAX_WIDGETS];
    vec4 Rads[MAX_WIDGETS];
    vec4 Tints[MAX_WIDGETS];
    vec4 Optics0[MAX_WIDGETS];
    vec4 Optics1[MAX_WIDGETS];
    vec4 Optics2[MAX_WIDGETS];
    vec4 Smoothings[MAX_WIDGETS];
    vec4 ScissorRects[MAX_WIDGETS];
    vec4 Shadow0[MAX_WIDGETS];
    vec4 ShadowColor[MAX_WIDGETS];
    vec4 Extra0[MAX_WIDGETS];
    vec4 ShapeBounds[MAX_WIDGETS];
    vec4 ShadowBounds[MAX_WIDGETS];
};

layout(std140) uniform BgConfig {
    float ShadowExpand;
    float ShadowFactor;
    vec2 ShadowOffset;
};

out vec4 fragColor;

struct SDFResult { float dist; vec2 normal; float aspect; int index; };

bool outsideBounds(vec2 coord, vec4 bounds) {
    return coord.x < bounds.x || coord.y < bounds.y || coord.x > bounds.z || coord.y > bounds.w;
}

vec2 screenToUV(vec2 screen, vec2 res) {
    return (screen.xy - 0.5 * res.xy) / res.y;
}

vec3 sdgBox(in vec2 p, in vec2 b, vec4 ra) {
    ra.xy = (p.x > 0.0) ? ra.xy : ra.zw;
    float r = (p.y > 0.0) ? ra.x : ra.y;
    // Capsules (radius = half the short side) ease along the long side only, as SwiftUI's continuous Capsule does:
    // (x / ext)^(2 ext / r) + (y / r)^2 = 1 starts with zero curvature and keeps the circle's curvature at the tip.
    float hs = min(b.x, b.y);
    float hl = max(b.x, b.y);
    if (r >= hs * 0.999 && hl > hs * 1.001) {
        bool horizontal = b.x > b.y;
        vec2 a = horizontal ? abs(p) : abs(p.yx);
        float ext = min(hs * 1.28, hl);
        float power = ext / hs;
        float x = max(a.x - (hl - ext), 0.0);
        float t = max(x / ext, 1e-6);
        float sx = (t < 1.0) ? hs * pow(t, power) : hs + (x - ext);
        float ds = (t < 1.0) ? pow(t, power - 1.0) : 1.0;
        vec2 m = vec2(sx * ds, a.y);
        float ml = length(m);
        vec2 cn = (ml > 1e-7) ? m / ml : vec2(0.0, 1.0);
        vec2 cs = vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
        return vec3(length(vec2(sx, a.y)) - hs, cs * (horizontal ? cn : cn.yx));
    }
    // Continuous ("squircle") corner, as on Apple's cards: the curve starts earlier and is a superellipse.
    // Circles stay round.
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

SDFResult opSmoothUnion(in SDFResult a, in SDFResult b, in float k) {
    if (k == 0.0) return (a.dist < b.dist) ? a : b;
    float h = clamp(0.5 + 0.5 * (a.dist - b.dist) / k, 0.0, 1.0);
    float d = mix(a.dist, b.dist, h) - k * h * (1.0 - h);
    // Midway between two facing shapes the normals cancel (mix = 0): normalize() would give NaN and draw a black line.
    vec2 nm = mix(a.normal, b.normal, h);
    float nml = length(nm);
    vec2 n = (nml > 1e-4) ? nm / nml : ((a.dist < b.dist) ? a.normal : b.normal);
    float aspect = mix(a.aspect, b.aspect, h);
    int index = (a.dist < b.dist) ? a.index : b.index;
    return SDFResult(d, n, aspect, index);
}

SDFResult opHardUnion(SDFResult a, SDFResult b) { return (a.dist < b.dist) ? a : b; }

SDFResult opHardSubtract(SDFResult a, SDFResult b) {
    float d = max(a.dist, -b.dist);
    if (d == a.dist) return a;
    return SDFResult(d, -b.normal, a.aspect, a.index);
}

float wellSdf(vec2 p, vec2 halfSize, float r) {
    return sdgBox(p, halfSize, vec4(r)).x;
}

vec4 sampleBlur(int idx, vec2 uv) {
    if (idx <= 0) return texture(Sampler1, uv);
    if (idx == 1) return texture(Sampler2, uv);
    if (idx == 2) return texture(Sampler3, uv);
    if (idx == 3) return texture(Sampler4, uv);
    return texture(Sampler5, uv);
}

SDFResult fieldWidgets(vec2 p, vec2 inSize, vec2 fragCoord, float layer) {
    int n = int(Count + 0.5);
    if (n == 0) return SDFResult(1e6, vec2(0.0), 1.0, -1);
    int layerIndex = int(layer + 0.5);
    if (layerIndex < 0 || layerIndex >= 16) return SDFResult(1e6, vec2(0.0), 1.0, -1);
    vec4 layerRange = LayerRanges[layerIndex];
    int start = int(layerRange.x + 0.5);
    int count = int(layerRange.y + 0.5);
    if (count <= 0) return SDFResult(1e6, vec2(0.0), 1.0, -1);

    SDFResult pos = SDFResult(1e6, vec2(0.0), 1.0, -1);
    bool hasPos = false;

    for (int i = 0; i < MAX_WIDGETS; i++) {
        if (i >= count) break;
        int wi = start + i;
        if (wi >= n) break;
        if (Smoothings[wi].x < 0.0) continue;
        if (DebugStep > 1.5 && outsideBounds(fragCoord, ShapeBounds[wi])) continue;

        vec4 sc = ScissorRects[wi];
        if (fragCoord.x < sc.x || fragCoord.y < sc.y || fragCoord.x > sc.z || fragCoord.y > sc.w) continue;

        vec4 rc = Rects[wi];
        vec4 rr = Rads[wi];
        vec2 cPx = vec2(rc.x + 0.5 * rc.z, rc.y + 0.5 * rc.w);
        vec2 c = screenToUV(cPx, inSize);
        vec2 b = 0.5 * vec2(rc.z, rc.w) / inSize.y;
        vec4 rad = rr / inSize.y;

        vec3 g = sdgBox(p - c, b, rad);

        vec4 extra = Extra0[wi];
        float scaleOff = (HoverScalePx * 0.18 * extra.y + min(FocusScalePx, 4.0) * 0.4 * extra.z) / inSize.y;
        float dist = g.x - scaleOff;

        float aspect = min(rc.z, rc.w) / max(rc.z, rc.w);
        SDFResult s = SDFResult(dist, g.yz, aspect, wi);

        if (!hasPos) { pos = s; hasPos = true; }
        else { pos = opSmoothUnion(pos, s, Smoothings[wi].x); }
    }

    SDFResult f = pos;

    for (int i = 0; i < MAX_WIDGETS; i++) {
        if (i >= count) break;
        int wi = start + i;
        if (wi >= n) break;
        if (Smoothings[wi].x >= 0.0) continue;

        vec4 sc = ScissorRects[wi];
        if (fragCoord.x < sc.x || fragCoord.y < sc.y || fragCoord.x > sc.z || fragCoord.y > sc.w) continue;

        vec4 rc = Rects[wi];
        vec4 rr = Rads[wi];
        vec2 cPx = vec2(rc.x + 0.5 * rc.z, rc.y + 0.5 * rc.w);
        vec2 c = screenToUV(cPx, inSize);
        vec2 b = 0.5 * vec2(rc.z, rc.w) / inSize.y;
        vec4 rad = rr / inSize.y;

        vec3 g = sdgBox(p - c, b, rad);

        vec4 extra = Extra0[wi];
        float scaleOff = (HoverScalePx * extra.y + FocusScalePx * extra.z) / inSize.y;
        float dist = g.x - scaleOff;

        float aspect = min(rc.z, rc.w) / max(rc.z, rc.w);
        SDFResult s = SDFResult(dist, g.yz, aspect, wi);

        float repulsion = -Smoothings[wi].x;
        SDFResult se = SDFResult(s.dist - repulsion, s.normal, s.aspect, s.index);
        f = opHardSubtract(f, se);
        f = opHardUnion(f, s);
    }

    return f;
}

// ---- Glass edge, as iOS builds it ---------------------------------------------------------------------------------
// Values recovered from iOS / macOS by reverse engineering (see the design notes); lengths in iOS points are mapped
// to Minecraft's controls with 1 pt = 1 GUI pixel / 2.25 (a 20 px button stands for a 44 pt one).
const float GUI_PER_PT = 1.0 / 2.25;

// Edge light: two pairs of lobes aimed straight up and down (CASDFKeyFillHighlightEffect), a sharp one 1 pt deep and
// a faint one 8 pt deep. The amplitude is what an iOS 27 control adds on a 60/255 body.
const float RIM_GAIN = 78.0 / 255.0;
const float RIM_SHARP_COS = 0.1736; // cos 80 deg
const float RIM_WIDE_COS = 0.6157;  // cos(0.65 * 80 deg)

float lobe(float n, float c) {
    return clamp((abs(n) - c) / (1.0 - c), 0.0, 1.0);
}

// Light at depth d inside the edge, averaged over the pixel. hs / hd = depth of the sharp and wide lobes in pixels.
float edgeLight(float d, float sharp, float wide, float hs, float hd) {
    float sum = 0.0;
    for (int k = 0; k < 4; k++) {
        float x = max(d + (float(k) + 0.5) * 0.25 - 0.5, 0.0);
        if (x < hs) sum += sharp * (1.0 - 0.75 * x / hs);
        if (x < hd) {
            float t = wide * (1.0 - x / hd);
            sum += t / (1.0 + 11.333 * (1.0 - t)); // amount 0.075
        }
    }
    return 0.25 * sum;
}

// Refraction: how far inward the picture is taken from, d deep into a band of width B (same profile on iOS 26 / 27).
float refractionShift(float d, float B, float A) {
    float t = clamp(1.0 - d / max(B, 0.001), 0.0, 1.0);
    return A * (1.0 - sqrt(max(1.0 - t * t, 0.0)));
}

// How much of the pixel [d - 0.5, d + 0.5] lies within [0, w].
float band(float d, float w) {
    return clamp(min(d + 0.5, w) - max(d - 0.5, 0.0), 0.0, 1.0);
}

float erfApprox(float x) {
    float a = abs(x);
    float t = 1.0 / (1.0 + 0.3275911 * a);
    float y = 1.0 - ((((1.061405429 * t - 1.453152027) * t + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-a * a);
    return x < 0.0 ? -y : y;
}

void main() {
    vec2 inSize = InSize;
    if (inSize.x <= 0.0 || inSize.y <= 0.0) inSize = vec2(textureSize(Sampler0, 0));

    vec2 coord = gl_FragCoord.xy;
    vec2 uv = coord / inSize;
    vec3 base = texture(Sampler0, uv).rgb;

    vec3 currentColor = base;
    int n = int(Count + 0.5);

    int STEP = int(DebugStep + 0.5);
    if (STEP <= 1) {
        float globalMerged = 1e6;
        for (int l = 0; l < 16; l++) {
            globalMerged = min(globalMerged, fieldWidgets(screenToUV(coord, inSize), inSize, coord, float(l)).dist);
        }
        vec3 col = (globalMerged > 0.0) ? vec3(0.9, 0.6, 0.3) : vec3(0.65, 0.85, 1.0);
        col *= 1.0 - exp(-0.03 * abs(globalMerged) * inSize.y);
        fragColor = vec4(col, 1.0);
        return;
    }

    // What this pixel already shows from lower glass, so that a hover lens bends that instead of the bare world.
    int underBlur = -1;
    vec4 underTint = vec4(0.0);
    float underDark = 0.0;
    float underRed = 0.0;

    for (int l = 0; l < 16; l++) {
        float fl = float(l);
        vec4 layerRange = LayerRanges[l];
        int start = int(layerRange.x + 0.5);
        int count = int(layerRange.y + 0.5);
        if (count <= 0) continue;
        if (outsideBounds(coord, LayerBounds[l])) continue;

        for (int i = 0; i < MAX_WIDGETS; i++) {
            if (i >= count) break;
            int wi = start + i;
            if (wi >= n) break;

            if (outsideBounds(coord, ShadowBounds[wi])) continue;

            vec4 sc = ScissorRects[wi];
            if (coord.x < sc.x || coord.y < sc.y || coord.x > sc.z || coord.y > sc.w) continue;

            vec4 rc = Rects[wi];
            vec4 rr = Rads[wi];
            vec2 cPx = vec2(rc.x + 0.5 * rc.z, rc.y + 0.5 * rc.w);

            // Bigger glass throws a deeper, wider shadow (iOS: radius 4 pt / 4 % on a 60 pt capsule, 10.7 pt / 16 % on a
            // 96 pt circle, 24 pt / 40 % from 160 pt up; black at 30 %, moved 8 pt down).
            float ptPx = Smoothings[wi].z / 18.0 * GUI_PER_PT;
            vec2 pShadow = screenToUV(coord + Shadow0[wi].zw * (16.0 / 9.0), inSize);
            vec2 c = screenToUV(cPx, inSize);
            vec2 b = 0.5 * vec2(rc.z, rc.w) / inSize.y;
            vec4 rad = rr / inSize.y;

            float shortPt = min(rc.z, rc.w) / max(ptPx, 0.001);
            float k1 = clamp((shortPt - 60.0) / 36.0, 0.0, 1.0);
            float k2 = clamp((shortPt - 96.0) / 64.0, 0.0, 1.0);
            float radiusPt = mix(mix(4.0, 10.7, k1), 24.0, k2);
            float opacity = mix(mix(0.04, 0.16, k1), 0.40, k2);

            float sdfPx = sdgBox(pShadow - c, b, rad).x * inSize.y;
            float cover = 0.5 - 0.5 * erfApprox(sdfPx / (1.4142 * radiusPt * ptPx));
            // The widget's shadow factor and colour alpha stay as multipliers (1.0 at the defaults).
            float sa = clamp(opacity * 0.30 * cover * (Shadow0[wi].y / 0.208) * ShadowColor[wi].a, 0.0, 0.35);
            currentColor = mix(currentColor, ShadowColor[wi].rgb, sa);
        }

        vec2 p = screenToUV(coord, inSize);
        SDFResult f = fieldWidgets(p, inSize, coord, fl);
        float merged = f.dist;

        if (merged < 0.01) {
            vec2 coordPix = coord;
            if (Pixelated > 0.5) {
                coordPix = floor(coord / PixelGridSize) * PixelGridSize + 0.5 * PixelGridSize;
            }
            vec2 uvPix = coordPix / inSize;

            int idx = f.index;
            if (idx < 0) continue;

            // Slot plate (not glass): one thin recessed plate per slot group, smooth and resolution-independent.
            if (Smoothings[idx].y > 0.5) {
                vec4 wr = Rects[idx];
                float u = Smoothings[idx].z / 18.0; // one GUI pixel in framebuffer px
                vec2 hs = 0.5 * wr.zw;
                vec2 pc = coord - wr.xy - hs;
                float rr0 = min(6.0 * u, min(hs.x, hs.y));
                float dwell = wellSdf(pc, hs, rr0);
                float cov = clamp(0.5 - dwell, 0.0, 1.0);
                if (cov > 0.0) {
                    // One flat, darker tone (no edge shading).
                    currentColor = mix(currentColor, vec3(0.0), 0.34 * cov);
                    // Result slot whose recipe can't be made: red wash, same rounded shape.
                    currentColor = mix(currentColor, vec3(1.0, 0.18, 0.18), Smoothings[idx].w * cov);
                    underDark = 1.0 - (1.0 - underDark) * (1.0 - 0.34 * cov);
                    underRed = max(underRed, Smoothings[idx].w * cov);
                }
                continue;
            }

            vec4 o0 = Optics0[idx];
            vec4 o1 = Optics1[idx];
            vec4 tint = Tints[idx];
            // Glass gets a faint white veil (~10% effective: 0.125 * 0.8), as on the real thing.
            // Untinted glass and dark-tinted panels all become exactly 10% white; coloured tints are kept.
            if (tint.a < 0.001) tint = vec4(1.0, 1.0, 1.0, 0.125);
            else if (dot(tint.rgb, vec3(1.0)) < 0.02) tint = vec4(1.0, 1.0, 1.0, 0.125); // every dark tint -> exactly 10% white
            vec4 extra = Extra0[idx];

            // Larger plates refract less (Apple: bigger glass = calmer).
            vec4 wrc = Rects[idx];
            float sizeFrac = min(wrc.z, wrc.w) / inSize.y;           // short side as a fraction of screen height
            float large = smoothstep(0.25, 0.55, sizeFrac);          // 0 for buttons/small panels, 1 for the big GUI plate
            // Clear / Regular / Tinted: scale the white veil. At Regular every neutral plate is 10% white, whatever its size.
            // A (nearly) opaque tint marks a prominent button, such as the blue done button: it is not capped.
            tint.a = tint.a > 0.9 ? tint.a : clamp(tint.a * VeilScale, 0.0, 0.6);

            float refThickness = o0.x;
            float refFactor = o0.y;
            float refDisp = o0.z;
            float refFresRange = o0.w;

            float refFresHard = o1.x / 100.0;
            float refFresFac = o1.y / 100.0;
            float glareRange = o1.z;
            float glareHard = o1.w / 100.0;

            float hoverK = extra.y;
            float focusK = extra.z;
            int blurIndex = int(extra.x + 0.5);
            // Lenses (hover highlight, slider knob) have a small negative smoothing.
            bool overPanel = Smoothings[idx].x < 0.0 && underBlur >= 0;
            if (overPanel) blurIndex = underBlur;

            vec2 normal = f.normal;
            float nlen = length(normal);
            if (nlen > 1e-6) normal /= nlen;

            float nmerged = -merged * inSize.y;
            float u = Smoothings[idx].z / 18.0; // one GUI pixel in framebuffer px
            float pt = u * GUI_PER_PT;          // one iOS point in framebuffer px
            bool isLens = Smoothings[idx].x < 0.0; // hover highlight, selector, slider knob: lifted, clear glass
            float shortPx = min(wrc.z, wrc.w);

            // Refraction as iOS sizes it: the band and the shift grow with the glass, up to 20 pt / 60 pt.
            float bandPx = min((isLens ? 0.36 : 0.25) * shortPx, 20.0 * pt) * clamp(refThickness / 13.15, 0.04, 1.4);
            float amountPx = min((isLens ? 0.65 : 0.50) * shortPx, 60.0 * pt) * clamp((refFactor - 1.0) / 0.4, 0.0, 2.0)
                    * clamp(refThickness / 13.15, 0.04, 1.0);
            float shift = refractionShift(max(nmerged, 0.5), bandPx, amountPx);
            vec2 inward = -normal / inSize;
            // Only lifted lenses split the colours (plain iOS glass has no dispersion filter).
            float spread = isLens ? 0.10 * clamp(refDisp / 7.0, 0.0, 2.0) : 0.0;
            vec4 dispPixel;
            if (isLens || shift < 2.0) {
                dispPixel.r = sampleBlur(blurIndex, uvPix + inward * shift * (1.0 - spread)).r;
                dispPixel.g = sampleBlur(blurIndex, uvPix + inward * shift).g;
                dispPixel.b = sampleBlur(blurIndex, uvPix + inward * shift * (1.0 + spread)).b;
            } else {
                // Where the rim squeezes the picture hard, average along the ray: iOS frosts far more than this blur
                // does, and a sharp mirrored copy of what is behind would read as a glitch.
                vec3 sum = vec3(0.0);
                for (int k = -4; k <= 4; k++) {
                    sum += sampleBlur(blurIndex, uvPix + inward * shift * (1.0 + 0.07 * float(k))).rgb;
                }
                dispPixel.rgb = sum / 9.0;
            }
            dispPixel.a = 1.0;

            // Outer refraction: the outermost 1 pt also shows what lies just outside the shape.
            if (!isLens) {
                float ring = band(nmerged, max(pt, 1.0));
                if (ring > 0.0) {
                    vec3 beyond = sampleBlur(blurIndex, uvPix + normal * min(0.2 * shortPx, 16.0 * pt) / inSize).rgb;
                    dispPixel.rgb = mix(dispPixel.rgb, beyond, 0.6 * ring);
                }
            }

            // Saturation lift after blur. On iOS colour differences end up about 1.3 times as large as behind the
            // glass, white veil included, so the stronger the veil the more saturation it takes.
            {
                float veil = (overPanel ? underTint.a : tint.a) * 0.8;
                float glassSaturation = clamp(1.3 / max(1.0 - veil, 0.3), 1.3, 2.2);
                float lum = dot(dispPixel.rgb, vec3(0.27, 0.57, 0.16));
                dispPixel.rgb = clamp(mix(vec3(lum), dispPixel.rgb, glassSaturation), 0.0, 1.0);
            }

            if (overPanel) {
                // Rebuild the panel at the bent position, then lift it a little so the highlight reads.
                dispPixel.rgb = mix(dispPixel.rgb, underTint.rgb, underTint.a * 0.8);
                dispPixel.rgb *= 1.0 - underDark;
                dispPixel.rgb = mix(dispPixel.rgb, vec3(1.0, 0.18, 0.18), underRed);
                dispPixel.rgb = mix(dispPixel.rgb, vec3(1.0), 0.10);
            }

            vec4 outColor = mix(dispPixel, vec4(tint.rgb, 1.0), tint.a * 0.8);

            // Edge light: added on the top and bottom edges, taking the colour of what is under it.
            {
                float hs = max(pt, 1.0);
                float hd = min(8.0 * pt, 0.4 * shortPx);
                // For the wide lobe, take the direction from a rounder outline so that corners show no diagonal seam.
                vec2 soft = normal;
                float round_ = min(max(hd * 1.3, Rads[idx].x), 0.5 * shortPx);
                vec2 fromCentre = coord - (wrc.xy + 0.5 * wrc.zw);
                vec2 q = abs(fromCentre) - (0.5 * wrc.zw - round_);
                if (q.x > 0.0 && q.y > 0.0) soft = normalize(q * sign(fromCentre));
                float alpha = edgeLight(nmerged, lobe(normal.y, RIM_SHARP_COS), lobe(soft.y, RIM_WIDE_COS), hs, hd);
                if (alpha > 0.0) {
                    float strength = clamp(refFresFac / 0.2, 0.0, 2.0); // 1.0 at the default setting
                    // iOS adds less light the brighter the glass under it is: (1 - luma)^0.3.
                    float luma = dot(outColor.rgb, vec3(0.2126, 0.7152, 0.0722));
                    float adapt = pow(max(1.0 - luma, 0.0) / (1.0 - 60.0 / 255.0), 0.3);
                    // The light keeps and lifts the colour under it instead of being plain white.
                    vec3 add = vec3(RIM_GAIN * adapt) + 0.35 * (outColor.rgb - vec3(luma));
                    outColor.rgb = clamp(outColor.rgb + alpha * strength * add, 0.0, 1.0);
                }
            }

            if (hoverK > 0.0001 || focusK > 0.0001) {
                vec4 rc = Rects[idx];
                vec2 pointer = clamp(Mouse.xy, rc.xy, rc.xy + rc.zw);
                float glowRadius = max(min(rc.z, rc.w) * 1.7, 1.0);
                vec2 pointerDistance = (coord - pointer) / glowRadius;
                float glow = exp(-dot(pointerDistance, pointerDistance) * 2.5);
                float rim = exp(-max(-merged * inSize.y, 0.0) / max(FocusBorderWidthPx, 0.8));
                vec2 lightDirection = normalize(RIM_LIGHT_VEC.xy + vec2(1e-5));
                float specular = pow(max(dot(normal, lightDirection), 0.0), 2.0);
                float strength = clamp(FocusBorderIntensity, 0.0, 1.0);
                float illumination = 0.025 * hoverK * glow
                        + strength * focusK * (0.065 * glow + 0.12 * rim * specular);
                vec3 lightTint = mix(vec3(1.0), tint.rgb, tint.a * 0.15);
                outColor.rgb = mix(outColor.rgb, lightTint, clamp(illumination, 0.0, 0.16));
            }

            // Glass plate of a result slot whose recipe can't be made (Pattern 1).
            outColor.rgb = mix(outColor.rgb, vec3(1.0, 0.18, 0.18), Smoothings[idx].w);

            // The thin dark line just outside the sides: a second edge light with a negative bias (0.53 pt wide, sides
            // only), stronger the darker the background.
            float outPx = merged * inSize.y;
            if (outPx > -0.5) {
                float t = lobe(normal.x, 0.2588); // cos 75 deg
                float line = t / (1.0 + 0.5 * (1.0 - t)) * band(outPx, max(0.533 * pt, 0.6));
                if (line > 0.0) currentColor *= vec3(1.0) - 0.30 * line * (vec3(3.0) - 2.0 * currentColor);
            }

            // One pixel of anti-aliasing: any wider and it swallows the bright hairline.
            float aa = clamp(0.5 - outPx, 0.0, 1.0);
            if (Smoothings[idx].x >= 0.0 && aa > 0.5) {
                underBlur = blurIndex;
                underTint = tint;
                underDark = 0.0;
                underRed = Smoothings[idx].w;
            }
            currentColor = mix(currentColor, outColor.rgb, aa);
        }
    }

    fragColor = vec4(currentColor, 1.0);
}
