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
    // Continuous ("squircle") corner, as on Apple's cards: the curve starts earlier and is a superellipse.
    // Capsules and circles (radius = half the short side) stay round.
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

// Snell's law: how far from its entry point the view ray lands on the picture behind the glass.
float refractionShift(float d, float ior) {
    vec2 surface = bevel(d);
    float incident = atan(surface.y);
    float inside = asin(sin(incident) / ior);
    return tan(incident - inside) * (surface.x + SLAB);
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

            vec2 pShadow = screenToUV(coord + Shadow0[wi].zw, inSize);
            vec2 c = screenToUV(cPx, inSize);
            vec2 b = 0.5 * vec2(rc.z, rc.w) / inSize.y;
            vec4 rad = rr / inSize.y;

            vec3 g = sdgBox(pShadow - c, b, rad);
            float expand = max(Shadow0[wi].x, 1e-4);
            float factor = Shadow0[wi].y;
            float sh = exp(-abs(g.x) * inSize.y / expand) * 0.6 * factor;
            vec3 scol = ShadowColor[wi].rgb;
            float sa = clamp(ShadowColor[wi].a * sh * 0.30, 0.0, 0.16); // light separation shadow (Apple: lightweight separation)
            currentColor = mix(currentColor, scol, sa);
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
            tint.a = clamp(tint.a * VeilScale, 0.0, 0.6);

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
            // Size of the edge profile: full on controls from 48 pt up, scaled down on smaller ones.
            float u = Smoothings[idx].z / 18.0; // one GUI pixel in framebuffer px
            float lensR = min(0.5 * min(wrc.z, wrc.w), 24.0 * u) * clamp(refThickness / 13.15, 0.25, 1.4);
            float lensScale = max(lensR / 72.0, 0.001); // framebuffer px per model px
            float ior = clamp(1.0 + 1.25 * (refFactor - 1.0), 1.0, 2.0); // 1.5 at the default setting

            // Refraction, one index per colour (dispersion, stronger than in real glass so it can be seen).
            // Larger plates: narrower and shallower bevel, so the picture behind stays calmer.
            float depthIn = max(nmerged, 0.0) / (lensScale * mix(1.0, 0.53, large));
            float spread = mix(0.075, 0.022, large) * clamp(refDisp / 7.0, 0.0, 2.0);
            vec2 inward = -normal * lensScale * mix(1.0, 0.6, large) / inSize;
            float shift = refractionShift(depthIn, ior);
            vec4 dispPixel;
            dispPixel.r = sampleBlur(blurIndex, uvPix + inward * refractionShift(depthIn, max(ior - spread, 1.0))).r;
            dispPixel.g = sampleBlur(blurIndex, uvPix + inward * shift).g;
            dispPixel.b = sampleBlur(blurIndex, uvPix + inward * refractionShift(depthIn, ior + spread)).b;
            dispPixel.a = 1.0;

            // Saturation lift after blur. On iOS colour differences end up about 1.17 times as large as behind the
            // glass, white veil included, so the stronger the veil the more saturation it takes.
            {
                float veil = (overPanel ? underTint.a : tint.a) * 0.8;
                float glassSaturation = clamp(1.17 / max(1.0 - veil, 0.3), 1.17, 2.2);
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

            // Reflection off the edge, averaged over the pixel: the bright hairline is only a few pixels wide.
            {
                float px = max(u / 3.0, 0.75); // one framebuffer pixel at GUI scale 3
                // Finer than the screenshot's pixels: Minecraft's controls are much shorter than iOS ones, and a monitor pixel
                // is far bigger than a phone pixel. The same width on every shape, as on iOS.
                float edgeScale = 0.4 * px;
                float light = 0.0;
                for (int k = 0; k < 4; k++) {
                    float d = max(nmerged + (float(k) + 0.5) * 0.25 - 0.5, 0.02) / edgeScale;
                    light += min(edgeReflection(d, normal, ior), 0.92);
                }
                float strength = clamp(refFresFac / 0.2, 0.0, 2.0); // 1.0 at the default setting
                // The reflected light takes a little of the colour around, where there is enough of it to matter.
                vec3 near = sampleBlur(blurIndex, uvPix + normal * 10.0 * px / inSize).rgb;
                float around = dot(near, vec3(0.2126, 0.7152, 0.0722));
                vec3 hue = near / max(max(max(near.r, near.g), near.b), 0.001);
                vec3 lightColor = mix(vec3(1.0), hue, 0.3 * smoothstep(0.08, 0.35, around));
                // iOS adds less edge light the brighter the glass under it is: (1 - luma)^0.3, added on top (50/255 on
                // black, about 27/255 near white, as measured on iOS devices). The level was fitted on a 60/255 body.
                float body = dot(outColor.rgb, vec3(0.2126, 0.7152, 0.0722));
                float adapt = pow(max(1.0 - body, 0.0) / (1.0 - 60.0 / 255.0), 0.3);
                float amount = clamp(0.3 * light * strength, 0.0, 0.92) * (1.0 - 60.0 / 255.0) * adapt;
                outColor.rgb = min(outColor.rgb + lightColor * amount, 1.0);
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

            // A trace of shade just outside the sides, where there is no light on the edge.
            float outPx = merged * inSize.y;
            if (outPx > 0.0) currentColor *= 1.0 - 0.28 * normal.x * normal.x * (1.0 - smoothstep(0.5, 2.0, outPx));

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
