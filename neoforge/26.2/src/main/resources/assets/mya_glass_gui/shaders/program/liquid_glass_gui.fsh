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
    vec2 w = abs(p) - (b - r);
    vec2 s = vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float g = max(w.x, w.y);
    vec2 q = max(w, 0.0);
    float l = length(q);
    float dist = (g > 0.0) ? l - r : g - r;
    vec2 n = (g > 0.0) ? (q / max(l, 1e-6)) : ((w.x > w.y) ? vec2(1.0, 0.0) : vec2(0.0, 1.0));
    return vec3(dist, s * n);
}

float wellSdf(vec2 p, vec2 halfSize, float r) {
    vec2 q = abs(p) - (halfSize - vec2(r));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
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

vec4 sampleBlur(int idx, vec2 uv) {
    if (idx <= 0) return texture(Sampler1, uv);
    if (idx == 1) return texture(Sampler2, uv);
    if (idx == 2) return texture(Sampler3, uv);
    if (idx == 3) return texture(Sampler4, uv);
    return texture(Sampler5, uv);
}

// Composites one flat surface over "under" at framebuffer position q.
// Smoothings.y: 1 = dark well, 2 = light matte panel, 3 = white card, 4 = grey fill; .z = 18 GUI px; .w = red wash.
vec3 applyFlat(int idx, vec2 q, vec2 inSize, vec3 under) {
    float kind = Smoothings[idx].y;
    vec4 wr = Rects[idx];
    float u = Smoothings[idx].z / 18.0; // one GUI pixel in framebuffer px
    vec2 hs = 0.5 * wr.zw;
    vec2 pc = q - wr.xy - hs;
    bool matte = kind > 1.5 && kind < 2.5;
    // Panels and tabs keep their own corner radius; wells are always 6 GUI px.
    float rr = matte ? min(Rads[idx].x, min(hs.x, hs.y)) : min(6.0 * u, min(hs.x, hs.y));
    float d = wellSdf(pc, hs, rr);
    float cov = clamp(0.5 - d, 0.0, 1.0);
    if (cov <= 0.0) return under;
    if (matte) {
        // iOS light mode: systemGroupedBackground (#F2F2F7) as a frosted material, separator-coloured hairline.
        vec3 frost = sampleBlur(int(Extra0[idx].x + 0.5), q / inSize).rgb;
        frost = mix(frost, vec3(0.949, 0.949, 0.969), 0.86);
        float hair = 1.0 - clamp(abs(d + 0.35 * u) / (0.35 * u) - 0.4, 0.0, 1.0);
        frost = mix(frost, vec3(0.235, 0.235, 0.263), 0.22 * hair);
        return mix(under, frost, cov);
    }
    if (kind > 3.5) {
        under = mix(under, vec3(0.463, 0.463, 0.502), 0.12 * cov); // iOS tertiary fill
    } else if (kind > 2.5) {
        under = mix(under, vec3(1.0), cov); // white card, as in an iOS grouped list
    } else {
        under = mix(under, vec3(0.0), 0.34 * cov);
    }
    // Result slot whose recipe can't be made: red wash, same rounded shape.
    return mix(under, vec3(1.0, 0.18, 0.18), Smoothings[idx].w * cov);
}

// What a glass widget refracts at q: the blurred screen, plus any Pattern 3 panel and wells lying there.
vec3 underGlass(int blurIndex, vec2 uvq, vec2 inSize) {
    vec3 seen = sampleBlur(blurIndex, uvq).rgb;
    vec2 q = uvq * inSize;
    int n = int(Count + 0.5);
    bool onPanel = false;
    for (int i = 0; i < MAX_WIDGETS; i++) {
        if (i >= n) break;
        float kind = Smoothings[i].y;
        if (kind < 1.5) continue;
        vec2 rel = q - Rects[i].xy;
        if (rel.x < 0.0 || rel.y < 0.0 || rel.x > Rects[i].z || rel.y > Rects[i].w) continue;
        if (kind < 2.5) onPanel = true;
        else if (!onPanel) continue;
        seen = applyFlat(i, q, inSize, seen);
    }
    return seen;
}

// True where a Pattern 3 panel (or matte tab) covers the framebuffer position q.
bool onMatte(vec2 q) {
    int n = int(Count + 0.5);
    for (int i = 0; i < MAX_WIDGETS; i++) {
        if (i >= n) break;
        float kind = Smoothings[i].y;
        if (kind < 1.5 || kind > 2.5) continue;
        vec2 rel = q - Rects[i].xy;
        if (rel.x >= 0.0 && rel.y >= 0.0 && rel.x <= Rects[i].z && rel.y <= Rects[i].w) return true;
    }
    return false;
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

            // Flat surfaces (not glass): slot wells and Pattern 3's frosted panels.
            if (Smoothings[idx].y > 0.5) {
                currentColor = applyFlat(idx, coord, inSize, currentColor);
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

            // Larger plates read as more opaque and refract less (Apple: bigger glass = frostier, calmer).
            vec4 wrc = Rects[idx];
            float sizeFrac = min(wrc.z, wrc.w) / inSize.y;           // short side as a fraction of screen height
            float large = smoothstep(0.25, 0.55, sizeFrac);          // 0 for buttons/small panels, 1 for the big GUI plate
            // Clear / Regular / Tinted: scale the white veil. Large plates get a little extra frost.
            tint.a = clamp(tint.a * VeilScale + (tint.rgb.r > 0.99 && tint.rgb.g > 0.99 && tint.rgb.b > 0.99 ? 0.05 * large : 0.0), 0.0, 0.6);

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

            vec2 normal = f.normal;
            float nlen = length(normal);
            if (nlen > 1e-6) normal /= nlen;

            float nmerged = -merged * inSize.y;
            float xR = 1.0 - nmerged / max(refThickness, 1e-6);
            float thetaI = asin(pow(clamp(xR, 0.0, 1.0), 2.0));
            float thetaT = asin((1.0 / max(refFactor, 1e-6)) * sin(thetaI));
            float edgeFactor = -tan(thetaT - thetaI);
            if (nmerged >= refThickness) edgeFactor = 0.0;

            vec2 refrOffset = -normal * edgeFactor * 0.08 * mix(1.0, 0.55, large) * vec2(inSize.y / inSize.x, 1.0);
            vec4 blurred = vec4(underGlass(blurIndex, uvPix + refrOffset, inSize), 1.0);

            vec4 dispPixel;
            {
                const float NR = 0.985;
                const float NG = 1.000;
                const float NB = 1.015;
                dispPixel.r = underGlass(blurIndex, uvPix + refrOffset * (1.0 - (NR - 1.0) * refDisp), inSize).r;
                dispPixel.g = underGlass(blurIndex, uvPix + refrOffset * (1.0 - (NG - 1.0) * refDisp), inSize).g;
                dispPixel.b = underGlass(blurIndex, uvPix + refrOffset * (1.0 - (NB - 1.0) * refDisp), inSize).b;
                dispPixel.a = 1.0;
            }

            // Saturation lift after blur (Apple-like glass makes what is behind it richer; reproductions use x1.3-1.6).
            {
                const float GLASS_SATURATION = 1.35;
                float lum = dot(dispPixel.rgb, vec3(0.2126, 0.7152, 0.0722));
                dispPixel.rgb = clamp(mix(vec3(lum), dispPixel.rgb, GLASS_SATURATION), 0.0, 1.0);
            }

            vec4 outColor = mix(dispPixel, vec4(tint.rgb, 1.0), tint.a * 0.8);

            // Edge highlight: a thin, crisp specular rim instead of a wide milky ring (closer to Apple's Liquid Glass).
            const float RIM_THIN = 2.5;      // >1 makes the rim thinner
            const float RIM_FRES_MIX = 0.10; // was 0.7
            const float RIM_GLARE_MIX = 0.07; // was 0.25
            float fresnelFactor = clamp(pow(1.0 + merged * inSize.y / 1500.0 * RIM_THIN * pow(500.0 / max(refFresRange, 1e-6), 2.0) + refFresHard, 5.0), 0.0, 1.0);
            vec3 fresTint = mix(vec3(1.0), tint.rgb, tint.a * 0.5);
            outColor = mix(outColor, vec4(fresTint, 1.0), fresnelFactor * refFresFac * RIM_FRES_MIX * nlen);

            float glareGeo = clamp(pow(1.0 + merged * inSize.y / 1500.0 * RIM_THIN * pow(500.0 / max(glareRange, 1e-6), 2.0) + glareHard, 5.0), 0.0, 1.0);
            vec3 glareMix = mix(blurred.rgb, tint.rgb, tint.a * 0.5);
            outColor.rgb = mix(outColor.rgb, glareMix, RIM_GLARE_MIX * glareGeo * nlen);

            // Directional edge, as on the real thing: horizontal edges (top/bottom) catch light and turn white,
            // vertical edges (left/right) fall dark. The top edge is brighter than the bottom one.
            {
                float px = max(inSize.y / 1080.0, 0.25);
                float d = nmerged / px;
                float hz = clamp(abs(normal.y), 0.0, 1.0);
                float vt = clamp(abs(normal.x), 0.0, 1.0);
                float topBias = (normal.y > 0.0) ? 1.0 : 0.6;
                // Black rim is the outermost ~1px; the white highlight starts just inside it.
                float blackBand = 1.0 - smoothstep(0.9, 1.4, d);
                float whiteIn = smoothstep(0.9, 1.4, d);
                float thin = whiteIn * (1.0 - smoothstep(1.9, 2.4, d)); // crisp ~1px white band
                float thin2 = smoothstep(1.9, 2.4, d) * (1.0 - smoothstep(2.9, 3.4, d)); // second 1px white band, right inside the first
                float lightAmt = clamp(hz * hz * ((normal.y > 0.0) ? 0.60 : 0.48) * (thin + thin2 / 3.0), 0.0, 0.9); // top 60%/20%, bottom 48%/16%
                outColor.rgb = mix(outColor.rgb, vec3(1.0), lightAmt);
                outColor.rgb *= 1.0 - 0.35 * vt * vt * blackBand; // soft dark 1px on the vertical edges (was almost pure black)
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

            // Glass on the light panel: a grey pill with a soft edge, like the iOS tab bar selection.
            if (onMatte(Rects[idx].xy + 0.5 * Rects[idx].zw)) {
                float inward = nmerged / max(inSize.y / 1080.0, 0.25);
                float edge = 1.0 - smoothstep(1.0, 6.0, inward);
                outColor.rgb *= 0.93 - 0.12 * edge;
            }

            // Glass plate of a result slot whose recipe can't be made (Pattern 1).
            outColor.rgb = mix(outColor.rgb, vec3(1.0, 0.18, 0.18), Smoothings[idx].w);

            float aa = smoothstep(0.001, -0.001, merged);
            currentColor = mix(currentColor, outColor.rgb, aa);
        }
    }

    fragColor = vec4(currentColor, 1.0);
}
