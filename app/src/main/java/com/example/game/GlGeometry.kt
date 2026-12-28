package com.example.game

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class GlMesh(
    val vertexBuffer: FloatBuffer,
    val vertexCount: Int,
    val hasColor: Boolean = false
)

object GlShaders {
    // Sunset directional + hemisphere + specular + exponential fog shader
    // with procedural noise & tangent-space/triplanar normal mapping on every surface.
    const val LIT_VERT = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        uniform mat4 uLightVP;
        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute vec3 aColor;
        varying vec3 vNormal;
        varying vec3 vLocalNormal;
        varying vec3 vWorldPos;
        varying vec3 vLocalPos;
        varying vec3 vWorldT;
        varying vec3 vColor;
        varying vec4 vLightClipPos;
        void main() {
            vec3 c0 = uModel[0].xyz;
            vec3 c1 = uModel[1].xyz;
            vec3 c2 = uModel[2].xyz;
            vec3 r0 = c0 / max(length(c0), 0.0001);
            vec3 r1 = c1 / max(length(c1), 0.0001);
            vec3 r2 = c2 / max(length(c2), 0.0001);
            vec3 nL = normalize(aNormal);
            vec3 refL = abs(nL.y) < 0.85 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
            vec3 tL = normalize(cross(refL, nL));
            vec4 worldPos = uModel * vec4(aPos, 1.0);
            vWorldPos = worldPos.xyz;
            vLocalPos = aPos;
            vLocalNormal = nL;
            vNormal = normalize(r0 * nL.x + r1 * nL.y + r2 * nL.z);
            vWorldT = normalize(r0 * tL.x + r1 * tL.y + r2 * tL.z);
            vColor = aColor;
            vLightClipPos = uLightVP * worldPos;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val LIT_FRAG = """
        precision mediump float;
        uniform vec3 uSunDir;
        uniform vec3 uFogColor;
        uniform vec3 uCamPos;
        uniform vec3 uTint;
        uniform vec3 uObjScale;
        uniform float uUseVertColor;
        uniform float uGloss;
        uniform float uEmissive;
        uniform float uNoiseMode;
        uniform float uMudAmount;
        uniform float uNoiseSeed;
        uniform sampler2D uShadowTex;
        uniform float uShadowEnabled;
        uniform float uClipPlaneY;
        uniform float uClipActive;
        uniform vec4 uFogParams;
        uniform vec4 uCamLightClip;
        uniform vec4 uPbrParams;
        uniform float uWetness;
        uniform vec4 uDynLightPos[4];
        uniform vec4 uDynLightCol[4];
        uniform vec3 uDynLightDir[4];
        varying vec3 vNormal;
        varying vec3 vLocalNormal;
        varying vec3 vWorldPos;
        varying vec3 vLocalPos;
        varying vec3 vWorldT;
        varying vec3 vColor;
        varying vec4 vLightClipPos;

        float unpackDepth(vec4 rgba) {
            return rgba.r + rgba.g * (1.0 / 255.0);
        }

        float sampleSoftShadow(vec4 lightClip, float ndl) {
            if (uShadowEnabled < 0.5) return 1.0;
            vec3 proj = (lightClip.xyz / max(lightClip.w, 0.0001)) * 0.5 + 0.5;
            if (proj.z <= 0.0 || proj.z >= 1.0) return 1.0;
            vec2 edgeDist = min(proj.xy, 1.0 - proj.xy);
            float minEdge = min(edgeDist.x, edgeDist.y);
            float edgeFade = smoothstep(0.0, 0.14, minEdge);
            if (edgeFade <= 0.001) return 1.0;

            float bias = max(0.0085 * (1.0 - ndl), 0.0038);
            float r = 1.45 / 512.0;
            float sum = 0.0;
            sum += (proj.z - bias <= unpackDepth(texture2D(uShadowTex, proj.xy + vec2(-0.85, -0.35) * r))) ? 1.0 : 0.0;
            sum += (proj.z - bias <= unpackDepth(texture2D(uShadowTex, proj.xy + vec2(0.85, 0.35) * r))) ? 1.0 : 0.0;
            sum += (proj.z - bias <= unpackDepth(texture2D(uShadowTex, proj.xy + vec2(-0.35, 0.85) * r))) ? 1.0 : 0.0;
            sum += (proj.z - bias <= unpackDepth(texture2D(uShadowTex, proj.xy + vec2(0.35, -0.85) * r))) ? 1.0 : 0.0;
            return mix(1.0, sum * 0.25, edgeFade);
        }

        float hash21(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float vnoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        float fbm(vec2 p) {
            float v = 0.0;
            v += 0.50 * vnoise(p);
            v += 0.25 * vnoise(p * 2.13 + vec2(17.1, 31.7));
            v += 0.125 * vnoise(p * 4.31 + vec2(43.2, 11.9));
            return v / 0.875;
        }

        // Perturbs the world-space normal using the orthonormal tangent frame (tW, bW)
        vec3 applyWorldNormal(vec3 nW, vec3 tW, vec3 bW, float dhdu, float dhdv, float strength) {
            return normalize(nW - tW * (dhdu * strength) - bW * (dhdv * strength));
        }

        // Mode 0: Terrain / mud / rocky embankment height
        float terrainH(vec2 p) {
            return fbm(p * 0.45) * 0.65 + vnoise(p * 2.4) * 0.35;
        }

        // Mode 1: Industrial painted/rusted steel with panel seams & mud clods
        float steelH(vec2 p, float mudAmt, float seed) {
            vec2 sp = p * 3.8 + vec2(seed * 3.7, seed * 1.9);
            float micro = fbm(sp);
            float scratch = vnoise(vec2(sp.x * 6.5, sp.y * 1.2));
            float seamX = smoothstep(0.46, 0.495, abs(fract(p.x * 1.6 + seed * 0.13) - 0.5));
            float seamY = smoothstep(0.46, 0.495, abs(fract(p.y * 1.6 + seed * 0.07) - 0.5));
            float seam = max(seamX, seamY) * 0.38;
            float rivet = smoothstep(0.92, 0.97, sin(p.x * 26.0) * sin(p.y * 26.0)) * 0.22;
            float clods = fbm(sp * 1.9 + vec2(8.3, 4.1)) * mudAmt * 0.55;
            return micro * 0.42 + scratch * 0.18 - seam + rivet + clods;
        }

        // Mode 2: Heavy mud tire chevron tread lugs + sidewall grit
        float tireH(vec3 lp, float seed) {
            float ang = atan(lp.z, lp.x);
            float tread = sin(ang * 18.0 + abs(lp.y) * 14.0);
            float lug = smoothstep(-0.18, 0.32, tread);
            float sideMask = smoothstep(0.32, 0.48, length(lp.xz));
            float sideRib = smoothstep(-0.1, 0.3, sin(ang * 24.0)) * 0.28;
            float grit = vnoise(vec2(ang * 6.0, lp.y * 9.0) + vec2(seed));
            return mix(sideRib * 0.5 + grit * 0.25, lug * 0.78 + grit * 0.22, sideMask);
        }

        // Mode 3: Wood planks / logs / timber crates
        float woodH(vec2 p, float seed) {
            vec2 wp = vec2(p.x * 2.5, p.y * 1.1) + vec2(seed * 2.3);
            float fiber = fbm(vec2(wp.x * 7.2, wp.y * 1.35));
            float knots = vnoise(wp * 2.2);
            float plank = smoothstep(0.45, 0.495, abs(fract(p.x * 3.0 + 0.5) - 0.5)) * 0.50;
            return fiber * 0.65 + knots * 0.20 - plank;
        }

        // Mode 4: Industrial concrete pad, jersey barriers & hazard curbs
        float concreteH(vec2 p, float seed) {
            vec2 cp = p * 2.8 + vec2(seed * 2.9, seed * 1.4);
            float agg = fbm(cp * 2.1);
            float pit = vnoise(cp * 6.2);
            float joint = max(
                smoothstep(0.47, 0.497, abs(fract(p.x * 0.9) - 0.5)),
                smoothstep(0.47, 0.497, abs(fract(p.y * 0.9) - 0.5))
            ) * 0.42;
            float crack = 1.0 - smoothstep(0.0, 0.055, abs(fbm(cp * 1.3 + vec2(5.1)) - 0.5));
            return agg * 0.45 + pit * 0.30 - joint - crack * 0.28;
        }

        // Mode 5: Glass lenses, headlights, windshields & beacons
        float glassH(vec2 p, float seed) {
            float flutes = sin(p.x * 34.0) * 0.35 + sin(p.y * 14.0) * 0.12;
            float dust = vnoise(p * 8.5 + vec2(seed * 4.1));
            return flutes * 0.32 + dust * 0.22;
        }

        // Mode 6: Ribbed steel barrels with rolling hoops & subtle dents
        float barrelH(vec3 lp, float seed) {
            float ang = atan(lp.z, lp.x);
            float d1 = (lp.y - 0.16) * 24.0;
            float d2 = (lp.y + 0.16) * 24.0;
            float d3 = (abs(lp.y) - 0.48) * 32.0;
            float hoop1 = exp(-(d1 * d1));
            float hoop2 = exp(-(d2 * d2));
            float rimTop = exp(-(d3 * d3));
            float dent = fbm(vec2(ang * 2.5, lp.y * 3.8) + vec2(seed * 3.3)) * 0.32;
            return (hoop1 + hoop2) * 0.72 + rimTop * 0.55 + dent;
        }

        // Mode 7: Volumetric mud/smoke particle clumps
        float particleH(vec2 p, float seed) {
            return fbm(p * 4.5 + vec2(seed * 3.1)) * 0.7 + vnoise(p * 9.0) * 0.3;
        }

        void main() {
            if (uClipActive > 0.5 && vWorldPos.y < uClipPlaneY - 0.03) discard;
            vec3 n = normalize(vNormal);
            vec3 nLocal = normalize(vLocalNormal);
            vec3 baseColor = mix(uTint, vColor * uTint, uUseVertColor);
            float wearMask = clamp(1.0 - uEmissive * 1.15, 0.0, 1.0);
            float roughness = clamp(1.0 - uGloss * 0.78, 0.05, 0.98);
            float f0Base = 0.04;
            float ao = 1.0;
            float rustAmt = 0.0;
            float mudAmt = 0.0;
            float sssAmount = 0.0;
            vec3 sssColor = vec3(1.0, 0.54, 0.22);
            float upMask = smoothstep(0.50, 0.92, n.y);
            float eps = 0.032;
            vec3 physLocal = vLocalPos * uObjScale;

            vec3 refL = abs(nLocal.y) < 0.85 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
            vec3 tL = normalize(cross(refL, nLocal));
            vec3 bL = cross(nLocal, tL);

            // Normalized distance to face perimeter crease (0 at panel center, 0.5 at box/panel edge)
            float edgeDist = max(abs(dot(vLocalPos, tL)), abs(dot(vLocalPos, bL)));
            float borderCrease = smoothstep(0.32, 0.50, edgeDist);

            vec3 tW = vWorldT - n * dot(vWorldT, n);
            float tLen = length(tW);
            tW = tLen > 0.0001 ? (tW / tLen) : normalize(cross(abs(n.y) < 0.85 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0), n));
            vec3 bW = cross(n, tW);

            if (uNoiseMode < 0.5) {
                // Mode 0: Terrain, mud & rocky embankments (fast dominant-plane fBM + normal, roughness & AO)
                vec3 tw = abs(n);
                vec2 uvT = (tw.y >= tw.x && tw.y >= tw.z)
                    ? vWorldPos.xz
                    : (tw.z >= tw.x ? vec2(vWorldPos.x, vWorldPos.y * 1.8) : vec2(vWorldPos.z, vWorldPos.y * 1.8));

                float macro = fbm(uvT * 0.40);
                float micro = vnoise(vWorldPos.xz * 3.2 + vWorldPos.y * 2.4);
                float strata = vnoise(vec2(vWorldPos.y * 3.4, (vWorldPos.x + vWorldPos.z) * 0.55));
                float grunge = mix(0.70, 1.24, macro * 0.58 + micro * 0.24 + strata * 0.18);
                baseColor *= grunge;

                // Fast 3-tap finite-difference bump normal aligned to dominant plane
                float eW = 0.14;
                float h0Y = terrainH(uvT);
                float du = terrainH(uvT + vec2(eW, 0.0)) - h0Y;
                float dv = terrainH(uvT + vec2(0.0, eW)) - h0Y;
                vec3 bumpW = (tw.y >= tw.x && tw.y >= tw.z)
                    ? vec3(du, 0.0, dv)
                    : (tw.z >= tw.x ? vec3(du, dv, 0.0) : vec3(0.0, dv, du));
                n = normalize(n - bumpW * (uGloss > 0.005 ? 2.4 : 0.8));

                // Roughness map: dusty rock/gravel (0.85..0.96) vs damp dirt (0.48..0.68) vs wet puddles (0.09..0.22)
                if (uGloss > 0.005) {
                    float puddle = smoothstep(0.55, 0.74, macro) * upMask;
                    float dampDirt = smoothstep(0.35, 0.62, macro) * upMask;
                    float rockRough = mix(0.84, 0.96, micro * 0.6 + strata * 0.4);
                    roughness = mix(rockRough, mix(0.46, 0.66, micro), dampDirt * 0.75);
                    roughness = mix(roughness, mix(0.09, 0.22, micro * 0.4), puddle);
                    f0Base = mix(0.03, 0.06, puddle);
                    // Cavity AO inside low terrain dips, ruts & rock crevices
                    float wallBase = (1.0 - upMask) * 0.18;
                    ao = clamp(mix(0.48, 1.0, smoothstep(0.18, 0.78, h0Y * 0.7 + micro * 0.3)) * (1.0 - wallBase), 0.38, 1.0);
                    // Subtle warm clay/wet-mud grazing translucency
                    sssAmount = mix(0.12, 0.28, puddle + dampDirt * 0.5);
                    sssColor = mix(vec3(0.92, 0.48, 0.20), vec3(0.75, 0.36, 0.14), puddle);
                } else {
                    roughness = 1.0;
                    f0Base = 0.0;
                    ao = 0.52;
                }
            } else if (uNoiseMode < 1.5) {
                // Mode 1: Industrial painted/rusted steel + seams + mud + normal & roughness maps
                vec2 uv = vec2(dot(physLocal, tL), dot(physLocal, bL)) * 0.65;
                float h0 = steelH(uv, uMudAmount, uNoiseSeed);
                float hu = steelH(uv + vec2(eps, 0.0), uMudAmount, uNoiseSeed);
                float hv = steelH(uv + vec2(0.0, eps), uMudAmount, uNoiseSeed);
                n = applyWorldNormal(n, tW, bW, hu - h0, hv - h0, 2.4);

                vec2 lp = uv * 4.2 + vec2(uNoiseSeed * 3.7, uNoiseSeed * 1.9);
                float wear = fbm(lp);
                float scratches = vnoise(vec2(lp.x * 5.8, lp.y * 1.25));
                float seamShade = clamp(h0 + 0.35, 0.68, 1.15);
                float paintGrain = mix(0.82, 1.14, wear * 0.65 + scratches * 0.35) * seamShade;
                baseColor *= mix(1.0, paintGrain, wearMask);

                float rustMask = smoothstep(0.60, 0.83, wear) * wearMask * 0.48;
                baseColor = mix(baseColor, vec3(0.42, 0.19, 0.08), rustMask);

                float mudNoise = fbm(lp * 1.45 + vec2(8.3, 4.1));
                float heightBias = smoothstep(0.28, -0.48, vLocalPos.y);
                float mudMask = smoothstep(0.50 - uMudAmount * 0.34, 0.74 - uMudAmount * 0.20, mudNoise * (0.45 + heightBias * 0.85)) * uMudAmount * wearMask;
                baseColor = mix(baseColor, vec3(0.20, 0.12, 0.06), clamp(mudMask * 0.92, 0.0, 0.92));

                // Roughness map: satin paint (0.28..0.46), bare scratches (0.18..0.28), matte rust (0.86..0.96), wet mud core (0.18) vs dry edge (0.80)
                float paintRough = clamp(mix(0.48, 0.28, uGloss) + (wear - 0.5) * 0.18, 0.18, 0.65);
                float scratchGloss = smoothstep(0.68, 0.92, scratches) * (1.0 - rustMask);
                roughness = mix(paintRough, 0.20, scratchGloss * 0.55);
                roughness = mix(roughness, mix(0.86, 0.96, wear), rustMask);
                float mudWetCore = smoothstep(0.35, 0.80, mudNoise);
                roughness = mix(roughness, mix(0.80, 0.18, mudWetCore), clamp(mudMask, 0.0, 0.92));
                f0Base = mix(0.08, 0.04, max(rustMask, mudMask * 0.7));
                rustAmt = rustMask;
                mudAmt = mudMask;
                // Steel AO: recessed panel seams, box-edge creases, underbody self-shadowing & rust pits
                float underAO = smoothstep(-0.50, -0.05, vLocalPos.y);
                float seamAO = clamp(0.45 + h0 * 0.72, 0.38, 1.0);
                ao = clamp(seamAO * mix(0.72, 1.0, underAO) * (1.0 - borderCrease * 0.32 * wearMask) * (1.0 - rustMask * 0.28), 0.30, 1.0);
                // Opaque metal, subtle translucency only in wet mud splatters
                sssAmount = mudMask * 0.10;
                sssColor = vec3(0.68, 0.36, 0.16);
            } else if (uNoiseMode < 2.5) {
                // Mode 2: Heavy mud tires + radial tread lug normal & roughness maps
                float h0 = tireH(vLocalPos, uNoiseSeed);
                float hu = tireH(vLocalPos + tL * eps, uNoiseSeed);
                float hv = tireH(vLocalPos + bL * eps, uNoiseSeed);
                n = applyWorldNormal(n, tW, bW, hu - h0, hv - h0, 3.2);

                float ang = atan(vLocalPos.z, vLocalPos.x);
                float grit = vnoise(vec2(ang * 6.0, vLocalPos.y * 8.0) + vec2(uNoiseSeed));
                baseColor *= mix(0.62, 1.22, h0);

                float grooveMud = (1.0 - h0 * 0.70) * smoothstep(0.28, 0.74, grit + uMudAmount * 0.55) * (0.30 + uMudAmount * 0.70);
                baseColor = mix(baseColor, vec3(0.24, 0.15, 0.08), clamp(grooveMud * 0.88, 0.0, 0.88));
                // Dusty rubber lugs (0.80..0.94) vs damp mud packed in grooves (0.28..0.46)
                float rubberRough = mix(0.78, 0.94, grit * 0.65 + h0 * 0.35);
                roughness = mix(rubberRough, mix(0.28, 0.46, grit), clamp(grooveMud, 0.0, 0.9));
                f0Base = mix(0.035, 0.05, grooveMud);
                mudAmt = grooveMud;
                // Tire AO: deep shadows between tread lugs + inner wheel-hub crease
                float hubCrease = smoothstep(0.16, 0.35, length(vLocalPos.xz));
                ao = clamp(mix(0.32, 1.0, h0) * mix(0.55, 1.0, hubCrease), 0.26, 1.0);
                sssAmount = grooveMud * 0.08;
                sssColor = vec3(0.62, 0.34, 0.16);
            } else if (uNoiseMode < 3.5) {
                // Mode 3: Wood planks / logs / timber crates + normal & roughness maps
                vec2 uv = vec2(dot(physLocal, tL), dot(physLocal, bL)) * 0.85;
                float h0 = woodH(uv, uNoiseSeed);
                float hu = woodH(uv + vec2(eps, 0.0), uNoiseSeed);
                float hv = woodH(uv + vec2(0.0, eps), uNoiseSeed);
                n = applyWorldNormal(n, tW, bW, hu - h0, hv - h0, 2.7);

                baseColor *= mix(0.68, 1.20, clamp(h0 + 0.18, 0.0, 1.0));
                float dirtNoise = fbm(uv * 5.0 + vec2(uNoiseSeed));
                float dirtSplash = smoothstep(0.54 - uMudAmount * 0.25, 0.80 - uMudAmount * 0.15, dirtNoise) * uMudAmount * 0.62;
                baseColor = mix(baseColor, vec3(0.21, 0.13, 0.07), dirtSplash);
                // Rough bark/cracks (0.82..0.95), smoother worn ridges (0.52..0.68), damp dirt (0.28..0.45)
                float woodRough = mix(0.94, 0.54, clamp(h0 * 0.85 + 0.15, 0.0, 1.0));
                roughness = mix(woodRough, mix(0.28, 0.48, dirtNoise), dirtSplash);
                f0Base = 0.04;
                mudAmt = dirtSplash;
                // Wood AO: dark gaps between planks/bark furrows + crate border creases
                ao = clamp(mix(0.36, 1.0, clamp(h0 + 0.22, 0.0, 1.0)) * (1.0 - borderCrease * 0.28), 0.30, 1.0);
                // Warm amber organic resin translucency along wood ridges & splinters
                sssAmount = 0.34 * (1.0 - dirtSplash * 0.55);
                sssColor = mix(vec3(0.95, 0.50, 0.18), baseColor, 0.35);
            } else if (uNoiseMode < 4.5) {
                // Mode 4: Industrial concrete pad, jersey barriers & hazard curbs + normal & roughness maps
                vec2 uv = vec2(dot(physLocal, tL), dot(physLocal, bL)) * 0.45;
                float h0 = concreteH(uv, uNoiseSeed);
                float hu = concreteH(uv + vec2(eps * 1.4, 0.0), uNoiseSeed);
                float hv = concreteH(uv + vec2(0.0, eps * 1.4), uNoiseSeed);
                n = applyWorldNormal(n, tW, bW, hu - h0, hv - h0, 2.8);

                float blotch = fbm(uv * 1.7 + vec2(uNoiseSeed * 2.1));
                float scuff = smoothstep(0.55, 0.82, vnoise(vec2(uv.x * 5.5, uv.y * 1.6)));
                baseColor *= mix(0.68, 1.22, clamp(h0 * 0.75 + blotch * 0.35, 0.0, 1.0));
                baseColor = mix(baseColor, vec3(0.18, 0.13, 0.09), scuff * 0.22 + uMudAmount * blotch * 0.45);
                // Matte aggregate/cracks (0.82..0.96) vs oily/worn sheen blotches (0.26..0.44)
                float oilPatch = smoothstep(0.58, 0.80, blotch);
                roughness = mix(mix(0.95, 0.78, clamp(h0 + 0.35, 0.0, 1.0)), 0.28, oilPatch * 0.75 + uMudAmount * oilPatch * 0.25);
                f0Base = mix(0.035, 0.06, oilPatch);
                mudAmt = uMudAmount * blotch;
                // Concrete AO: expansion joints, cracks, ground-contact base & edge spalling
                float baseContact = smoothstep(-0.50, -0.14, vLocalPos.y);
                ao = clamp(mix(0.35, 1.0, clamp(h0 + 0.32, 0.0, 1.0)) * mix(0.62, 1.0, baseContact) * (1.0 - borderCrease * 0.24), 0.28, 1.0);
                sssAmount = 0.08;
                sssColor = vec3(0.90, 0.68, 0.44);
            } else if (uNoiseMode < 5.5) {
                // Mode 5: Glass windshields, fluted headlights, tail lights & floodlights + normal & roughness maps
                vec2 uv = vec2(dot(physLocal, tL), dot(physLocal, bL)) * 1.6;
                float h0 = glassH(uv, uNoiseSeed);
                float hu = glassH(uv + vec2(eps * 0.8, 0.0), uNoiseSeed);
                float hv = glassH(uv + vec2(0.0, eps * 0.8), uNoiseSeed);
                n = applyWorldNormal(n, tW, bW, hu - h0, hv - h0, 1.25);

                float grime = fbm(uv * 4.2 + vec2(uNoiseSeed * 3.1));
                float lensMod = mix(0.84, 1.16, h0);
                baseColor *= lensMod;
                float dustMask = smoothstep(0.52, 0.85, grime) * uMudAmount;
                baseColor = mix(baseColor, vec3(0.28, 0.22, 0.16), dustMask * 0.45);
                // Clean glass (0.06..0.14) vs frosted dusty/muddy streaks (0.42..0.76)
                roughness = mix(mix(0.06, 0.14, abs(h0)), mix(0.42, 0.76, grime), dustMask);
                f0Base = mix(0.06, 0.04, dustMask);
                mudAmt = dustMask;
                // Recessed window/lamp bezel AO
                ao = clamp(1.0 - borderCrease * 0.42 * wearMask - dustMask * 0.18, 0.48, 1.0);
                // Strong translucent backlit glow through glass windshields & fluted colored lenses
                sssAmount = mix(0.58, 0.36, dustMask);
                sssColor = mix(baseColor, vec3(1.0, 0.72, 0.38), 0.45);
            } else if (uNoiseMode < 6.5) {
                // Mode 6: Ribbed steel barrels (cargo & garage) + rolling-hoop normal & roughness maps
                float h0 = barrelH(vLocalPos, uNoiseSeed);
                float hu = barrelH(vLocalPos + tL * eps, uNoiseSeed);
                float hv = barrelH(vLocalPos + bL * eps, uNoiseSeed);
                n = applyWorldNormal(n, tW, bW, hu - h0, hv - h0, 3.0);

                float ang = atan(vLocalPos.z, vLocalPos.x);
                float chip = fbm(vec2(ang * 3.2, vLocalPos.y * 5.0) + vec2(uNoiseSeed * 2.7));
                baseColor *= mix(0.76, 1.18, clamp(h0 * 0.65 + chip * 0.35, 0.0, 1.0));
                float rust = smoothstep(0.62, 0.86, chip) * 0.45;
                float mudMask = uMudAmount * smoothstep(0.35, 0.80, chip) * 0.72;
                baseColor = mix(baseColor, vec3(0.42, 0.19, 0.09), rust);
                baseColor = mix(baseColor, vec3(0.21, 0.13, 0.07), mudMask);
                // Polished rolling hoop ridges (0.18), satin drum paint (0.34), matte rust (0.90), damp mud (0.28)
                float hoopShine = clamp(h0 - 0.35, 0.0, 1.0);
                roughness = mix(0.38, 0.18, hoopShine * 0.75);
                roughness = mix(roughness, 0.90, rust);
                roughness = mix(roughness, 0.28, mudMask * 0.65);
                f0Base = mix(0.08, 0.04, rust);
                rustAmt = rust;
                mudAmt = mudMask;
                // Barrel AO: deep creases beside rolling hoops, dents & bottom ground contact
                float rimContact = smoothstep(-0.50, -0.22, vLocalPos.y);
                ao = clamp(mix(0.46, 1.0, clamp(h0 + 0.12, 0.0, 1.0)) * mix(0.60, 1.0, rimContact), 0.34, 1.0);
                sssAmount = mudMask * 0.09;
                sssColor = vec3(0.68, 0.36, 0.16);
            } else {
                // Mode 7: Volumetric mud splashes & diesel exhaust puffs + organic normal & roughness maps
                vec2 uv = vec2(dot(vLocalPos, tL), dot(vLocalPos, bL));
                float h0 = particleH(uv, uNoiseSeed);
                float hu = particleH(uv + vec2(0.08, 0.0), uNoiseSeed);
                float hv = particleH(uv + vec2(0.0, 0.08), uNoiseSeed);
                n = applyWorldNormal(n, tW, bW, hu - h0, hv - h0, 2.2);
                baseColor *= mix(0.72, 1.26, h0);
                float luma = dot(baseColor, vec3(0.299, 0.587, 0.114));
                float isSmoke = smoothstep(0.24, 0.48, luma);
                roughness = mix(mix(0.40, 0.68, h0), 0.96, isSmoke);
                f0Base = mix(0.04, 0.01, isSmoke);
                // Particle volumetric self-occlusion
                ao = clamp(mix(0.56, 1.0, h0) * (1.0 - borderCrease * 0.22), 0.46, 1.0);
                // Forward-scattering sunset glow through diesel smoke plumes & rim translucency on mud splashes
                sssAmount = mix(0.24, 0.85, isSmoke);
                sssColor = mix(vec3(0.84, 0.42, 0.18), vec3(1.0, 0.72, 0.36), isSmoke);
            }

            // Full Cook-Torrance metallic-roughness PBR BRDF + clearcoat + sunset IBL
            float rough = clamp(roughness * uPbrParams.w, 0.04, 1.0);
            float metal = clamp(uPbrParams.x * (1.0 - max(rustAmt * 0.78, mudAmt * 0.88)), 0.0, 1.0);
            float clearcoat = clamp(uPbrParams.y * (1.0 - max(rustAmt * 0.85, mudAmt * 0.90)), 0.0, 1.0);
            float coatRough = clamp(uPbrParams.z, 0.04, 1.0);

            // Dynamic wetness when splashing through water (darkens albedo, adds glossy film)
            if (uWetness > 0.01 && uGloss > 0.005) {
                float wetEff = clamp(uWetness * wearMask, 0.0, 1.0);
                baseColor *= mix(1.0, 0.72, wetEff * 0.82);
                rough = mix(rough, 0.08, wetEff * 0.82);
                clearcoat = max(clearcoat, wetEff * 0.88);
                coatRough = mix(coatRough, 0.05, wetEff);
            }

            float alpha = rough * rough;
            float a2 = max(alpha * alpha, 0.0004);

            vec3 sunDirN = normalize(uSunDir);
            vec3 viewDir = normalize(uCamPos - vWorldPos);
            vec3 halfVec = normalize(sunDirN + viewDir);
            float ndl = max(dot(n, sunDirN), 0.0);
            float ndv = max(dot(n, viewDir), 0.001);
            float ndh = max(dot(n, halfVec), 0.0);
            float vdh = max(dot(viewDir, halfVec), 0.0);

            // Metallic F0 tint + Schlick Fresnel
            vec3 f0 = mix(vec3(f0Base), baseColor, metal);
            float fPow = pow(max(1.0 - vdh, 0.0001), 5.0);
            vec3 F = f0 + (vec3(1.0) - f0) * fPow;

            // Soft directional sunset shadow (4-tap PCF)
            float shadowVis = sampleSoftShadow(vLightClipPos, ndl);

            // GGX normal distribution + Schlick-GGX Smith geometry occlusion
            float denom = ndh * ndh * (a2 - 1.0) + 1.0;
            float ggxD = a2 / (3.14159 * max(denom * denom, 0.0001));
            float gK = ((rough + 1.0) * (rough + 1.0)) * 0.125;
            float gV = ndv / max(ndv * (1.0 - gK) + gK, 0.0001);
            float gL = ndl / max(ndl * (1.0 - gK) + gK, 0.0001);
            float ggxG = gV * gL;
            float specAO = clamp(mix(1.0, ao, 0.68), 0.25, 1.0);
            vec3 directSpec = clamp((ggxD * ggxG * F / max(4.0 * ndv * ndl, 0.001)) * ndl * specAO * shadowVis, 0.0, 3.2);

            // Secondary automotive clearcoat lobe (dielectric F0 = 0.04, masked by rust & mud)
            float coatSpec = 0.0;
            if (clearcoat > 0.01 && ndl > 0.0 && uGloss > 0.005) {
                float cAlpha = coatRough * coatRough;
                float cA2 = max(cAlpha * cAlpha, 0.0003);
                float cDenom = ndh * ndh * (cA2 - 1.0) + 1.0;
                float cD = cA2 / (3.14159 * max(cDenom * cDenom, 0.0001));
                float cF = 0.04 + 0.96 * fPow;
                float cK = ((coatRough + 1.0) * (coatRough + 1.0)) * 0.125;
                float cG = (ndv / max(ndv * (1.0 - cK) + cK, 0.0001)) * (ndl / max(ndl * (1.0 - cK) + cK, 0.0001));
                coatSpec = clamp((cD * cG * cF / max(4.0 * ndv * ndl, 0.001)) * ndl * clearcoat * specAO * shadowVis, 0.0, 2.5);
            }

            vec3 sunColor = vec3(1.22, 0.76, 0.40);
            float hemi = clamp(n.y * 0.5 + 0.5, 0.0, 1.0);
            vec3 ambient = mix(vec3(0.22, 0.13, 0.10), vec3(0.50, 0.36, 0.34), hemi) * ao;
            vec3 kD = (vec3(1.0) - F) * (1.0 - metal);
            float directAO = mix(1.0, ao, 0.30);
            // Soften shadow floor slightly so sunset shadows keep warm dusky atmosphere
            float softSunVis = mix(0.22, 1.0, shadowVis);
            vec3 lit = baseColor * kD * (ambient + sunColor * ndl * 0.98 * directAO * softSunVis);
            lit += sunColor * (directSpec + vec3(coatSpec * 0.92));

            // Fast Subsurface Scattering: view-dependent backlit translucency + soft wrap diffuse
            if (sssAmount > 0.001) {
                vec3 backDir = normalize(sunDirN + n * 0.45);
                float backDot = max(dot(viewDir, -backDir), 0.0);
                float sssTrans = pow(max(backDot, 0.0001), 3.0) * sssAmount;
                float sssWrap = max((dot(n, sunDirN) + 0.42) * (1.0 / 1.42), 0.0) * (1.0 - ndl) * sssAmount * 0.45;
                lit += sssColor * sunColor * (sssTrans + sssWrap) * mix(0.42, 1.0, shadowVis) * mix(0.58, 1.0, ao);
            }

            // Roughness-filtered sunset IBL reflections (metals tint reflections with baseColor)
            if (uGloss > 0.005) {
                vec3 reflDir = reflect(-viewDir, n);
                vec3 iblGround = vec3(0.18, 0.11, 0.08);
                vec3 iblHorizon = uFogColor * 1.15;
                vec3 iblZenith = vec3(0.38, 0.30, 0.46);
                float rUp = clamp(reflDir.y, -1.0, 1.0);
                vec3 iblRaw = rUp >= 0.0
                    ? mix(iblHorizon, iblZenith, smoothstep(0.0, 0.75, rUp))
                    : mix(iblHorizon * 0.80, iblGround, smoothstep(0.0, -0.45, rUp));
                float iblSun = pow(max(dot(reflDir, sunDirN), 0.0001), mix(26.0, 3.0, rough));
                iblRaw += vec3(1.15, 0.76, 0.40) * iblSun * mix(0.85, 0.10, rough);
                vec3 iblCol = mix(iblRaw, mix(iblHorizon, vec3(0.28, 0.20, 0.20), 0.45), rough * 0.75);
                vec3 fEnv = f0 + (max(vec3(1.0 - rough), f0) - f0) * pow(max(1.0 - ndv, 0.0001), 4.0);
                float reflSharp = mix(1.0, 0.26, rough * rough);
                lit += iblCol * fEnv * reflSharp * ao * mix(0.56, 0.96, metal);
                if (clearcoat > 0.01) {
                    float cFEnv = 0.04 + (max(1.0 - coatRough, 0.04) - 0.04) * pow(max(1.0 - ndv, 0.0001), 4.5);
                    vec3 cIbl = mix(iblRaw, iblHorizon, coatRough * 0.45);
                    lit += cIbl * cFEnv * clearcoat * ao * 0.52;
                }
            }

            // Sunset Fresnel rim light accentuating silhouettes of trucks, cargo, props & terrain crests
            if (uGloss > 0.005) {
                float rimPow = pow(max(1.0 - ndv, 0.0001), 3.2);
                float rimSun = smoothstep(-0.35, 0.85, dot(-viewDir, sunDirN)) * 0.75 + 0.25;
                float rimUp = clamp(n.y * 0.45 + 0.55, 0.25, 1.0);
                float rimStrength = (uNoiseMode < 0.5) ? 0.26 : ((uNoiseMode > 4.5 && uNoiseMode < 5.5) ? 0.62 : 0.48);
                float rimRoughFade = mix(1.0, 0.55, rough);
                float rimEmissiveMask = clamp(1.0 - uEmissive * 0.65, 0.0, 1.0);
                vec3 rimCol = mix(uFogColor, vec3(1.0, 0.74, 0.36), 0.58 + 0.28 * rimSun);
                lit += rimCol * rimPow * rimSun * rimUp * rimStrength * rimRoughFade * ao * mix(0.45, 1.0, shadowVis) * rimEmissiveMask;
            }

            // Dynamic point & spotlight illumination (headlights, brake lights, overhead floodlamps)
            for (int li = 0; li < 4; li++) {
                float lRangeInv = uDynLightPos[li].w;
                if (lRangeInv <= 0.0001) continue;
                vec3 toL = uDynLightPos[li].xyz - vWorldPos;
                float d2 = dot(toL, toL);
                float dLen = sqrt(max(d2, 0.0001));
                float dNorm = dLen * lRangeInv;
                if (dNorm >= 1.0) continue;
                vec3 lDir = toL / dLen;
                float atten = pow(max(1.0 - dNorm, 0.0001), 1.85);
                float spotCut = uDynLightCol[li].w;
                if (spotCut > 0.01) {
                    float coneDot = dot(-lDir, normalize(uDynLightDir[li]));
                    atten *= smoothstep(spotCut, min(spotCut + 0.26, 0.99), coneDot);
                }
                if (atten > 0.003) {
                    float lNdl = max(dot(n, lDir), 0.0);
                    vec3 lH = normalize(lDir + viewDir);
                    float lNdh = max(dot(n, lH), 0.0);
                    float lDenom = lNdh * lNdh * (a2 - 1.0) + 1.0;
                    float lD = a2 / (3.14159 * max(lDenom * lDenom, 0.0001));
                    float lSpec = clamp(lD * 0.16 * mix(0.28, 1.0, 1.0 - rough), 0.0, 1.8);
                    vec3 lCol = uDynLightCol[li].rgb * atten;
                    lit += (baseColor * kD * lNdl + mix(vec3(1.0), baseColor, metal) * lSpec * lNdl) * lCol;
                }
            }

            // Optional emissive (headlights, brake lights, floodlamps)
            lit += baseColor * uEmissive;

            // Exponential sunset atmospheric haze + shadowed height-based volumetric fog & god rays
            float dist = length(uCamPos - vWorldPos);
            float fogNoise = mix(0.90, 1.10, vnoise(vWorldPos.xz * 0.085));
            float baseFog = clamp(1.0 - exp(-dist * 0.0080 * fogNoise), 0.0, 0.92);
            vec3 finalCol = mix(lit, uFogColor, baseFog);

            if (uFogParams.x > 0.01 && dist > 3.5) {
                float marchDist = min(dist, 86.0);
                float startDist = min(3.2, marchDist * 0.15);
                float jitter = hash21(gl_FragCoord.xy + vec2(fract(uFogParams.w) * 19.0));
                vec3 rayDir = (vWorldPos - uCamPos) / max(dist, 0.001);
                float sunAlign = max(dot(rayDir, sunDirN), 0.0);
                // Henyey-Greenstein-inspired forward scattering phase (golden shafts toward the sun)
                float hgPhase = 0.65 + 0.90 * pow(max(sunAlign, 0.0001), 4.0);
                vec3 volSunCol = mix(uFogColor, vec3(1.0, 0.78, 0.42), 0.60);

                float fogAccum = 0.0;
                float litAccum = 0.0;
                float invSteps = 0.20;
                for (int s = 0; s < 5; s++) {
                    float fs = (float(s) + jitter) * invSteps;
                    float curDist = mix(startDist, marchDist, fs);
                    float tWorld = curDist / max(dist, 0.001);
                    vec3 sp = mix(uCamPos, vWorldPos, tWorld);
                    float hDiff = max(sp.y - uFogParams.z, 0.0);
                    float hDensity = exp(-hDiff * uFogParams.y);
                    vec2 driftUv = sp.xz * 0.042 + vec2(uFogParams.w * 0.018, -uFogParams.w * 0.011);
                    float wisp = mix(0.45, 1.35, vnoise(driftUv));
                    float stepDens = hDensity * wisp * uFogParams.x;

                    float sVis = 1.0;
                    if (uShadowEnabled > 0.5) {
                        vec4 sClip = mix(uCamLightClip, vLightClipPos, tWorld);
                        vec3 sProj = (sClip.xyz / max(sClip.w, 0.0001)) * 0.5 + 0.5;
                        if (sProj.x > 0.02 && sProj.x < 0.98 && sProj.y > 0.02 && sProj.y < 0.98 && sProj.z > 0.0 && sProj.z < 1.0) {
                            float dMap = unpackDepth(texture2D(uShadowTex, sProj.xy));
                            sVis = (sProj.z - 0.009 <= dMap) ? 1.0 : 0.22;
                        }
                    }
                    fogAccum += stepDens;
                    litAccum += stepDens * sVis;
                }
                float distRamp = smoothstep(3.5, 18.0, dist);
                float opticalDepth = (fogAccum * invSteps) * (marchDist * 0.0125) * distRamp;
                float volAlpha = clamp(1.0 - exp(-opticalDepth), 0.0, 0.72);
                float litRatio = litAccum / max(fogAccum, 0.0001);
                vec3 scatterCol = mix(uFogColor * 0.80, volSunCol * hgPhase, litRatio * 0.72);
                finalCol = mix(finalCol, scatterCol, volAlpha);
            }

            // ACES Filmic Tone Mapping (Narkowicz 2015 fit) for crisp contrast & creamy highlight roll-off
            vec3 mapped = finalCol * 1.04;
            mapped = clamp((mapped * (2.51 * mapped + 0.03)) / (mapped * (2.43 * mapped + 0.59) + 0.14), 0.0, 1.0);
            gl_FragColor = vec4(mapped, 1.0);
        }
    """

    // Fullscreen fiery sunset sky dome shader with drifting volumetric normal-lit clouds
    const val SKY_VERT = """
        attribute vec2 aPos;
        varying vec2 vUv;
        void main() {
            vUv = aPos * 0.5 + 0.5;
            gl_Position = vec4(aPos, 0.9999, 1.0);
        }
    """

    const val SKY_FRAG = """
        precision mediump float;
        uniform vec3 uSkyTop;
        uniform vec3 uSkyHorizon;
        uniform vec3 uSunDir;
        uniform vec3 uCamFwd;
        uniform vec3 uCamRight;
        uniform vec3 uCamUp;
        uniform float uTanHalfFov;
        uniform float uAspect;
        uniform float uSkyTime;
        varying vec2 vUv;

        float hash21(vec2 p) {
            p = fract(p * vec2(234.34, 435.345));
            p += dot(p, p + 34.23);
            return fract(p.x * p.y);
        }

        float vnoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        float fbm(vec2 p) {
            float v = 0.0;
            v += 0.52 * vnoise(p);
            v += 0.28 * vnoise(p * 2.07 + vec2(5.2, 1.3));
            v += 0.14 * vnoise(p * 4.13 + vec2(9.1, 7.4));
            v += 0.06 * vnoise(p * 8.21 + vec2(2.7, 3.8));
            return v;
        }

        // Volumetric cumulus cloud density at world height fraction h01 (0=base, 1=top)
        float cloudDensityAt(vec2 pXZ, float h01, float t) {
            vec2 drift = vec2(mod(t * 0.018, 64.0), mod(t * 0.008, 64.0));
            vec2 wp = mod(pXZ * 0.0022, 64.0) + drift;
            float baseShape = fbm(wp);
            float detail = vnoise(wp * 3.1 + vec2(drift.x * 1.4, -drift.y));
            float shape = baseShape * 0.78 + detail * 0.22;
            // Rounded cumulus profile: flat warm base, billowing tops
            float hProfile = smoothstep(0.0, 0.24, h01) * (1.0 - smoothstep(0.48, 1.0, h01));
            float density = smoothstep(0.42, 0.76, shape * (0.55 + 0.65 * hProfile));
            return density * hProfile;
        }

        vec3 acesToneMap(vec3 x) {
            return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
        }

        void main() {
            vec2 ndc = vUv * 2.0 - 1.0;
            vec3 rayDir = normalize(
                uCamFwd +
                uCamRight * (ndc.x * uTanHalfFov * uAspect) +
                uCamUp * (ndc.y * uTanHalfFov)
            );
            vec3 sunDirN = normalize(uSunDir);
            float sunCos = dot(rayDir, sunDirN);

            // HDR sunset atmosphere gradient
            float h = clamp(rayDir.y, 0.0, 1.0);
            float grad = pow(1.0 - h, 1.85);
            vec3 skyCol = mix(uSkyTop * 0.92, uSkyHorizon * 1.38, grad);

            // Solar Mie scattering aureole & fiery sunset disc locked to exact 3D sun direction
            float mieWide = pow(max(sunCos, 0.0), 5.0) * 0.55;
            float mieTight = pow(max(sunCos, 0.0), 42.0) * 1.65;
            float sunDisc = smoothstep(0.9968, 0.9986, sunCos);
            skyCol += vec3(1.15, 0.62, 0.22) * mieWide + vec3(1.6, 1.15, 0.55) * mieTight;
            skyCol += vec3(4.2, 3.3, 1.9) * sunDisc;

            // True 3D ray-marched volumetric cumulus clouds floating between 170m..360m altitude
            if (rayDir.y > 0.015) {
                float rY = max(rayDir.y, 0.055);
                float tBase = 170.0 / rY;
                float tTop = 360.0 / rY;
                float tStart = min(tBase, 2600.0);
                float tEnd = min(tTop, 3600.0);
                float stepLen = (tEnd - tStart) * (1.0 / 6.0);
                float jitter = hash21(gl_FragCoord.xy + vec2(fract(uSkyTime) * 13.0));

                // Dual-lobe Henyey-Greenstein forward scattering for blazing golden silver linings
                float hgForward = 0.55 + 2.15 * pow(max(sunCos, 0.0), 6.0);
                vec3 cloudShadowCol = mix(uSkyTop * 0.72, uSkyHorizon * 0.42, 0.45);
                vec3 cloudSunCol = mix(uSkyHorizon * 1.35, vec3(1.95, 1.38, 0.72), 0.65);

                float transmittance = 1.0;
                vec3 cloudLight = vec3(0.0);
                vec2 sunStepXZ = sunDirN.xz * 75.0;

                for (int i = 0; i < 6; i++) {
                    float fi = (float(i) + jitter) * (1.0 / 6.0);
                    float tRay = mix(tStart, tEnd, fi);
                    vec3 pos = rayDir * tRay;
                    float dens = cloudDensityAt(pos.xz, fi, uSkyTime);
                    if (dens > 0.008) {
                        // 1-tap directional self-shadowing sample toward the sunset sun
                        float lightDens = cloudDensityAt(pos.xz + sunStepXZ, clamp(fi + 0.18, 0.0, 1.0), uSkyTime);
                        float beerSun = exp(-lightDens * 2.6);
                        // Beer-powder approximation keeps thick sunlit edges puffy and luminous
                        float powder = 1.0 - exp(-dens * 2.8);
                        float litEnergy = mix(0.28, 1.0, beerSun) * (0.65 + 0.35 * powder);
                        vec3 sampleCol = mix(cloudShadowCol, cloudSunCol * hgForward, clamp(litEnergy, 0.0, 1.45));

                        float stepAlpha = 1.0 - exp(-dens * stepLen * 0.0085);
                        cloudLight += transmittance * sampleCol * stepAlpha;
                        transmittance *= (1.0 - stepAlpha);
                        if (transmittance < 0.04) break;
                    }
                }

                // High-altitude wispy cirrus veil catching rose-gold dusk light
                vec2 cirrusUv = mod(rayDir.xz * (1.9 / rY), 64.0) + vec2(mod(uSkyTime * 0.006, 64.0), 0.0);
                float cirrus = smoothstep(0.56, 0.90, fbm(cirrusUv * 1.4));
                float cirrusFade = smoothstep(0.14, 0.45, rayDir.y) * transmittance;
                vec3 cirrusCol = mix(uSkyHorizon * 1.15, vec3(1.5, 1.02, 0.60), 0.58);
                skyCol = mix(skyCol, cirrusCol, cirrus * cirrusFade * 0.28);

                // Smooth aerial perspective blend into horizon haze
                float horizonFade = smoothstep(0.015, 0.19, rayDir.y);
                float cloudAlpha = clamp((1.0 - transmittance) * horizonFade, 0.0, 0.96);
                skyCol = skyCol * (1.0 - cloudAlpha) + cloudLight * horizonFade;
            } else {
                // Soft warm horizon glow below horizon line for reflection continuity
                float below = clamp(-rayDir.y * 3.0, 0.0, 1.0);
                skyCol = mix(uSkyHorizon * 1.12, uSkyTop * 0.55, below);
            }

            // ACES Filmic Tone Mapping + ultra-subtle anti-banding filmic grain
            vec3 mapped = acesToneMap(skyCol * 0.95);
            float dither = (hash21(vUv * 512.0 + vec2(uSkyTime * 0.1)) - 0.5) * 0.012;
            mapped = clamp(mapped + dither, 0.0, 1.0);
            gl_FragColor = vec4(mapped, 1.0);
        }
    """

    // Directional shadow-map depth pass shaders (RG 16-bit depth packing — universal ES 2.0)
    const val SHADOW_VERT = """
        uniform mat4 uShadowMVP;
        attribute vec3 aPos;
        varying float vDepth;
        void main() {
            vec4 p = uShadowMVP * vec4(aPos, 1.0);
            vDepth = (p.z / max(p.w, 0.0001)) * 0.5 + 0.5;
            gl_Position = p;
        }
    """

    const val SHADOW_FRAG = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif
        varying float vDepth;
        void main() {
            float d = clamp(vDepth, 0.0, 0.9999);
            float s = d * 255.0;
            float hi = floor(s);
            float lo = fract(s);
            gl_FragColor = vec4(hi * (1.0 / 255.0), lo, 0.0, 1.0);
        }
    """

    // Planar reflection water shaders (zero shared uniforms between vertex & fragment)
    const val WATER_VERT = """
        uniform mat4 uMVP;
        uniform mat4 uReflVP;
        attribute vec3 aPos;
        attribute vec2 aUv;
        attribute float aEdge;
        varying vec3 vWorldPos;
        varying vec4 vReflClip;
        varying vec2 vUv;
        varying float vEdge;
        void main() {
            vWorldPos = aPos;
            vReflClip = uReflVP * vec4(aPos, 1.0);
            vUv = aUv;
            vEdge = aEdge;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val WATER_FRAG = """
        precision mediump float;
        uniform sampler2D uReflTex;
        uniform float uReflBlend;
        uniform float uTime;
        uniform float uMurkiness;
        uniform float uShoreStyle;
        uniform vec3 uCamPos;
        uniform vec3 uSunDir;
        uniform vec3 uFogColor;
        uniform vec3 uSkyTop;
        uniform vec3 uSkyHorizon;
        uniform vec4 uFogParams;
        varying vec3 vWorldPos;
        varying vec4 vReflClip;
        varying vec2 vUv;
        varying float vEdge;

        float hash21(vec2 p) {
            p = fract(p * vec2(127.1, 311.7));
            p += dot(p, p + 34.5);
            return fract(p.x * p.y);
        }

        float vnoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + vec2(1.0, 0.0));
            float c = hash21(i + vec2(0.0, 1.0));
            float d = hash21(i + vec2(1.0, 1.0));
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        float fbm(vec2 p) {
            float v = 0.0;
            v += 0.52 * vnoise(p);
            v += 0.30 * vnoise(p * 2.11 + vec2(13.7, 7.3));
            v += 0.18 * vnoise(p * 4.23 + vec2(29.1, 19.4));
            return v;
        }

        float waterH(vec2 p, float t) {
            vec2 p1 = p * 0.62 + vec2(t * 0.24, -t * 0.17);
            vec2 p2 = p * 1.38 + vec2(-t * 0.31, t * 0.21);
            float w = fbm(p1) * 0.62 + vnoise(p2) * 0.38;
            // Subtle organic concentric wind-chop modulation
            float chop = sin(p.x * 1.9 + t * 1.6) * cos(p.y * 1.6 - t * 1.2) * 0.08;
            return w + chop;
        }

        // Voronoi cellular ridge caustics with modular FP16-safe cell wrapping
        float causticCell(vec2 p, float phase) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            float md = 4.0;
            for (int y = -1; y <= 1; y++) {
                for (int x = -1; x <= 1; x++) {
                    vec2 g = vec2(float(x), float(y));
                    vec2 cell = mod(i + g, 32.0);
                    float h = hash21(cell);
                    vec2 o = 0.5 + 0.34 * sin(phase + 6.28318 * vec2(h, fract(h * 17.3 + 0.41)));
                    vec2 r = g + o - f;
                    md = min(md, dot(r, r));
                }
            }
            return pow(clamp(sqrt(md) * 1.08, 0.0, 1.0), 3.2);
        }

        void main() {
            // Organic fBM shoreline cutoff so pools blend naturally without boxy borders
            vec2 cUv = (vUv - 0.5) * 2.0;
            float radial = length(cUv);
            float shoreNoise = fbm(vWorldPos.xz * 0.19 + vec2(3.1, 7.4));
            float shoreMask;
            if (uShoreStyle > 0.5) {
                // Wide garage yard basin: organic puddles around the raised concrete pad
                shoreMask = smoothstep(1.06, 0.58, radial + (shoreNoise - 0.5) * 0.48);
            } else {
                // Track puddles & flooded low depressions
                shoreMask = smoothstep(1.02, 0.48, radial + (shoreNoise - 0.5) * 0.52);
            }
            if (shoreMask <= 0.01) discard;

            // Dual-layer animated ripple normal map
            float e = 0.14;
            float h0 = waterH(vWorldPos.xz, uTime);
            float hx = waterH(vWorldPos.xz + vec2(e, 0.0), uTime);
            float hz = waterH(vWorldPos.xz + vec2(0.0, e), uTime);
            float rippleStrength = mix(0.36, 0.85, shoreMask);
            vec3 n = normalize(vec3((h0 - hx) * rippleStrength * 3.8, 1.0, (h0 - hz) * rippleStrength * 3.8));

            vec3 viewDir = normalize(uCamPos - vWorldPos);
            vec3 sunDirN = normalize(uSunDir);
            float ndv = max(dot(n, viewDir), 0.001);

            // Fallback sky reflection when planar FBO is unavailable or distant height differs
            vec3 reflDir = reflect(-viewDir, n);
            float skyT = clamp(reflDir.y * 1.8, 0.0, 1.0);
            vec3 skyRefl = mix(uSkyHorizon, uSkyTop, pow(skyT, 0.72));
            float sunRefl = pow(max(dot(reflDir, sunDirN), 0.0), 48.0);
            skyRefl += vec3(1.0, 0.84, 0.48) * sunRefl * 0.9;

            // Projective planar reflection lookup perturbed by water ripples
            vec3 reflCol = skyRefl;
            if (uReflBlend > 0.001) {
                vec2 projUv = (vReflClip.xy / max(vReflClip.w, 0.0001)) * 0.5 + 0.5;
                float distFade = clamp(1.0 - length(uCamPos - vWorldPos) * 0.004, 0.25, 1.0);
                vec2 distort = n.xz * (0.048 * distFade);
                vec2 sampleUv = clamp(projUv + distort, vec2(0.008), vec2(0.992));
                vec3 planarCol = texture2D(uReflTex, sampleUv).rgb;
                // Keep reflection rich while ensuring valid screen-space bounds
                float inBounds = smoothstep(0.0, 0.03, projUv.x) * smoothstep(1.0, 0.97, projUv.x)
                    * smoothstep(0.0, 0.03, projUv.y) * smoothstep(1.0, 0.97, projUv.y);
                reflCol = mix(skyRefl, planarCol, uReflBlend * inBounds);
            }

            // Schlick Fresnel (boosted slightly so sunset mirror reflections pop on muddy puddles)
            float f0 = 0.08;
            float fresnel = clamp(f0 + (1.0 - f0) * pow(max(1.0 - ndv, 0.0001), 3.6), 0.14, 0.96);

            // Murky amber-brown shallow industrial water body
            vec3 shallowCol = mix(vec3(0.24, 0.18, 0.12), vec3(0.18, 0.13, 0.08), uMurkiness);
            vec3 deepCol = mix(vec3(0.07, 0.09, 0.10), vec3(0.10, 0.08, 0.05), uMurkiness);
            vec3 waterBody = mix(shallowCol, deepCol, smoothstep(0.12, 0.82, shoreMask));

            // Dual-layer refracted Voronoi water caustics (strictly inside the water surface, seamless cell-space wrap)
            vec2 caustUvA = mod(vWorldPos.xz * 0.68, 32.0) + n.xz * 0.42;
            vec2 caustUvB = mod(vWorldPos.xz * 0.96, 32.0) + n.xz * 0.36;
            float phA = mod(uTime * 1.10, 6.28318);
            float phB = mod(uTime * 1.32 + 1.9, 6.28318);
            vec2 driftA = vec2(mod(uTime * 0.16, 32.0), -mod(uTime * 0.11, 32.0));
            vec2 driftB = vec2(-mod(uTime * 0.12, 32.0), mod(uTime * 0.15, 32.0));
            float cA = causticCell(caustUvA + driftA, phA);
            float cB = causticCell(caustUvB + driftB + vec2(4.7, 2.3), phB);
            float cC = causticCell(caustUvA + driftA + vec2(0.036, 0.024), phA);
            vec3 caustWeb = vec3(
                clamp((cC * 0.68 + cB * 0.48) * 1.45, 0.0, 1.45),
                clamp((cA * 0.66 + cB * 0.52) * 1.40, 0.0, 1.40),
                clamp((cA * 0.56 + cB * 0.58) * 1.28, 0.0, 1.30)
            );
            float depthCaustMask = smoothstep(0.08, 0.42, shoreMask);
            float clarityMask = mix(1.0, 0.58, uMurkiness);
            float sunCaust = 0.55 + 0.45 * max(dot(vec3(0.0, 1.0, 0.0), sunDirN), 0.15);
            vec3 caustTint = mix(vec3(0.95, 0.88, 0.74), vec3(1.0, 0.76, 0.42), 0.62);
            float caustDistFade = clamp(1.0 - length(uCamPos - vWorldPos) * 0.010, 0.18, 1.0);
            waterBody += caustWeb * caustTint * depthCaustMask * clarityMask * sunCaust * caustDistFade * 0.72;

            vec3 col = mix(waterBody, reflCol, fresnel);

            // Crisp golden GGX-style sunset sun sparkle across water ripples
            vec3 halfVec = normalize(sunDirN + viewDir);
            float ndh = max(dot(n, halfVec), 0.0);
            float ndl = max(dot(n, sunDirN), 0.0);
            float rough = 0.09;
            float a2 = rough * rough * rough * rough;
            float denom = ndh * ndh * (a2 - 1.0) + 1.0;
            float ggxD = a2 / (3.14159 * max(denom * denom, 0.0001));
            float spec = clamp(ggxD * fresnel * ndl * 0.22, 0.0, 2.4);
            col += vec3(1.0, 0.82, 0.48) * spec;

            // Subtle warm muddy foam & wet meniscus lip at the shoreline
            float foamEdge = (1.0 - smoothstep(0.05, 0.34, shoreMask)) * smoothstep(0.32, 0.68, shoreNoise);
            col = mix(col, vec3(0.68, 0.52, 0.38), foamEdge * 0.32);

            // Match exponential atmospheric sunset haze + soft height-based volumetric mist over water
            float dist = length(uCamPos - vWorldPos);
            float fogNoise = mix(0.90, 1.10, vnoise(vWorldPos.xz * 0.085));
            float fog = clamp(1.0 - exp(-dist * 0.0080 * fogNoise), 0.0, 0.92);
            col = mix(col, uFogColor, fog);
            if (uFogParams.x > 0.01 && dist > 3.5) {
                float hDiff = max(vWorldPos.y - uFogParams.z, 0.0);
                float hDens = exp(-hDiff * uFogParams.y);
                vec2 driftUv = vWorldPos.xz * 0.042 + vec2(uFogParams.w * 0.018, -uFogParams.w * 0.011);
                float wisp = mix(0.55, 1.30, vnoise(driftUv));
                float volDist = min(dist, 86.0) * smoothstep(3.5, 18.0, dist);
                float volAlpha = clamp(1.0 - exp(-volDist * 0.0095 * hDens * wisp * uFogParams.x), 0.0, 0.65);
                vec3 rayDir = (vWorldPos - uCamPos) / max(dist, 0.001);
                float sunAlign = max(dot(rayDir, sunDirN), 0.0);
                float hgPhase = 0.65 + 0.85 * pow(max(sunAlign, 0.0001), 4.0);
                vec3 scatterCol = mix(uFogColor, vec3(1.0, 0.78, 0.42), 0.55) * hgPhase;
                col = mix(col, scatterCol, volAlpha);
            }

            // Smooth alpha fade at shore + ACES Filmic Tone Mapping aligned with sky & lit world
            vec3 mappedW = col * 1.02;
            mappedW = clamp((mappedW * (2.51 * mappedW + 0.03)) / (mappedW * (2.43 * mappedW + 0.59) + 0.14), 0.0, 1.0);
            float baseAlpha = mix(0.76, 0.94, fresnel);
            float alpha = clamp(shoreMask * baseAlpha, 0.0, 0.96);
            gl_FragColor = vec4(mappedW, alpha);
        }
    """

    // Selective emissive bloom mask shader (zero shared uniforms between vertex & fragment)
    const val EMISSIVE_VERT = """
        uniform mat4 uEmissiveMVP;
        attribute vec3 aPos;
        void main() {
            gl_Position = uEmissiveMVP * vec4(aPos, 1.0);
        }
    """

    const val EMISSIVE_FRAG = """
        precision mediump float;
        uniform vec3 uEmissiveColor;
        uniform float uEmissivePower;
        void main() {
            vec3 c = clamp(uEmissiveColor * uEmissivePower, 0.0, 1.0);
            gl_FragColor = vec4(c, 1.0);
        }
    """

    // Fullscreen quad vertex shader shared by separable Gaussian blur & additive bloom composite
    const val BLOOM_QUAD_VERT = """
        attribute vec2 aPos;
        varying vec2 vUv;
        void main() {
            vUv = aPos * 0.5 + 0.5;
            gl_Position = vec4(aPos, 0.0, 1.0);
        }
    """

    // 9-tap separable Gaussian blur shader
    const val BLUR_FRAG = """
        precision mediump float;
        uniform sampler2D uSrcTex;
        uniform vec2 uTexelStep;
        varying vec2 vUv;
        void main() {
            vec3 sum = texture2D(uSrcTex, vUv).rgb * 0.227027;
            sum += texture2D(uSrcTex, vUv + uTexelStep * 1.384615).rgb * 0.316216;
            sum += texture2D(uSrcTex, vUv - uTexelStep * 1.384615).rgb * 0.316216;
            sum += texture2D(uSrcTex, vUv + uTexelStep * 3.230769).rgb * 0.070270;
            sum += texture2D(uSrcTex, vUv - uTexelStep * 3.230769).rgb * 0.070270;
            gl_FragColor = vec4(sum, 1.0);
        }
    """

    // Soft additive bloom composite shader (preserves rich warm glow without flat clipping)
    const val BLOOM_COMP_FRAG = """
        precision mediump float;
        uniform sampler2D uBloomTex;
        uniform float uBloomStrength;
        varying vec2 vUv;
        void main() {
            vec3 b = texture2D(uBloomTex, vUv).rgb * uBloomStrength;
            vec3 soft = b / (1.0 + b * 0.38);
            gl_FragColor = vec4(soft, 1.0);
        }
    """

    fun compileProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            android.util.Log.e("GlShaders", "Link failed: ${GLES20.glGetProgramInfoLog(prog)}")
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val kind = if (type == GLES20.GL_VERTEX_SHADER) "VERT" else "FRAG"
            android.util.Log.e("GlShaders", "$kind compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}

object GlGeometry {
    private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(arr); position(0) }

    // Vertex format for lit mesh: px, py, pz, nx, ny, nz, r, g, b (9 floats/vertex)
    fun buildBox(): GlMesh {
        val d = ArrayList<Float>(36 * 9)
        fun quad(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            nx: Float, ny: Float, nz: Float,
            shade: Float
        ) {
            val pts = arrayOf(
                floatArrayOf(x0, y0, z0), floatArrayOf(x1, y1, z1), floatArrayOf(x2, y2, z2),
                floatArrayOf(x0, y0, z0), floatArrayOf(x2, y2, z2), floatArrayOf(x3, y3, z3)
            )
            for (p in pts) {
                d.add(p[0]); d.add(p[1]); d.add(p[2])
                d.add(nx); d.add(ny); d.add(nz)
                d.add(shade); d.add(shade); d.add(shade)
            }
        }
        val h = 0.5f
        quad(-h, -h, h, h, -h, h, h, h, h, -h, h, h, 0f, 0f, 1f, 0.96f)     // +Z
        quad(h, -h, -h, -h, -h, -h, -h, h, -h, h, h, -h, 0f, 0f, -1f, 0.94f) // -Z
        quad(h, -h, h, h, -h, -h, h, h, -h, h, h, h, 1f, 0f, 0f, 0.90f)     // +X
        quad(-h, -h, -h, -h, -h, h, -h, h, h, -h, h, -h, -1f, 0f, 0f, 0.88f) // -X
        quad(-h, h, h, h, h, h, h, h, -h, -h, h, -h, 0f, 1f, 0f, 1.0f)      // +Y
        quad(-h, -h, -h, h, -h, -h, h, -h, h, -h, -h, h, 0f, -1f, 0f, 0.72f) // -Y
        return GlMesh(toFloatBuffer(d.toFloatArray()), d.size / 9, hasColor = true)
    }

    // Cylinder oriented along Y axis (radius=0.5, height=1.0)
    fun buildCylinder(segments: Int = 14): GlMesh {
        val d = ArrayList<Float>(segments * 12 * 9)
        val r = 0.5f
        val hy = 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val x0 = c0 * r; val z0 = s0 * r
            val x1 = c1 * r; val z1 = s1 * r

            // Side quad
            val sPts = arrayOf(
                floatArrayOf(x0, -hy, z0, c0, 0f, s0),
                floatArrayOf(x1, -hy, z1, c1, 0f, s1),
                floatArrayOf(x1, hy, z1, c1, 0f, s1),
                floatArrayOf(x0, -hy, z0, c0, 0f, s0),
                floatArrayOf(x1, hy, z1, c1, 0f, s1),
                floatArrayOf(x0, hy, z0, c0, 0f, s0)
            )
            for (p in sPts) {
                d.add(p[0]); d.add(p[1]); d.add(p[2])
                d.add(p[3]); d.add(p[4]); d.add(p[5])
                d.add(0.95f); d.add(0.95f); d.add(0.95f)
            }
            // Top cap
            d.add(0f); d.add(hy); d.add(0f); d.add(0f); d.add(1f); d.add(0f); d.add(0.86f); d.add(0.86f); d.add(0.86f)
            d.add(x0); d.add(hy); d.add(z0); d.add(0f); d.add(1f); d.add(0f); d.add(0.86f); d.add(0.86f); d.add(0.86f)
            d.add(x1); d.add(hy); d.add(z1); d.add(0f); d.add(1f); d.add(0f); d.add(0.86f); d.add(0.86f); d.add(0.86f)
            // Bottom cap
            d.add(0f); d.add(-hy); d.add(0f); d.add(0f); d.add(-1f); d.add(0f); d.add(0.75f); d.add(0.75f); d.add(0.75f)
            d.add(x1); d.add(-hy); d.add(z1); d.add(0f); d.add(-1f); d.add(0f); d.add(0.75f); d.add(0.75f); d.add(0.75f)
            d.add(x0); d.add(-hy); d.add(z0); d.add(0f); d.add(-1f); d.add(0f); d.add(0.75f); d.add(0.75f); d.add(0.75f)
        }
        return GlMesh(toFloatBuffer(d.toFloatArray()), d.size / 9, hasColor = true)
    }

    fun buildFullscreenQuad(): FloatBuffer = toFloatBuffer(
        floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )
    )

    // Flat horizontal water sheet mesh at exact plane y = zone.waterY
    // Vertex format: px, py, pz, u, v, edge (6 floats/vertex)
    fun buildWaterQuad(zone: WaterZone, segX: Int = 6, segZ: Int = 6): GlMesh {
        val d = ArrayList<Float>(segX * segZ * 6 * 6)
        val c = cos(-zone.yaw)
        val s = sin(-zone.yaw)
        val wy = zone.waterY

        fun push(u: Float, v: Float) {
            val lx = (u * 2f - 1f) * zone.halfW
            val lz = (v * 2f - 1f) * zone.halfL
            val wx = zone.centerX + lx * c + lz * s
            val wz = zone.centerZ - lx * s + lz * c
            val edge = minOf(minOf(u, 1f - u), minOf(v, 1f - v)) * 2f
            d.add(wx); d.add(wy); d.add(wz)
            d.add(u); d.add(v); d.add(edge.coerceIn(0f, 1f))
        }

        for (iz in 0 until segZ) {
            val v0 = iz.toFloat() / segZ
            val v1 = (iz + 1).toFloat() / segZ
            for (ix in 0 until segX) {
                val u0 = ix.toFloat() / segX
                val u1 = (ix + 1).toFloat() / segX
                push(u0, v0)
                push(u1, v0)
                push(u1, v1)
                push(u0, v0)
                push(u1, v1)
                push(u0, v1)
            }
        }
        return GlMesh(toFloatBuffer(d.toFloatArray()), d.size / 6, hasColor = false)
    }

    // Builds the detailed 3D banked dirt & mud road ribbon + outer embankment walls
    fun buildTrackMesh(track: TrackData): GlMesh {
        val samples = track.samples
        val d = ArrayList<Float>((samples.size - 1) * 6 * 6 * 9)
        // Cross-section offsets normalized to halfWidth
        val latFracs = floatArrayOf(-1.85f, -1.05f, -0.5f, 0f, 0.5f, 1.05f, 1.85f)

        fun pushVert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float) {
            d.add(x); d.add(y); d.add(z)
            d.add(nx); d.add(ny); d.add(nz)
            d.add(r); d.add(g); d.add(b)
        }

        val noiseSeed = when (track.id) {
            "pantano" -> 73
            "refineria" -> 139
            else -> 29
        }

        fun vertexAt(sp: TrackSample, frac: Float): FloatArray {
            val lat = frac * sp.halfWidth
            val absLat = kotlin.math.abs(lat)
            val wallStart = sp.halfWidth - 0.5f
            val bankRaise = if (absLat > wallStart) {
                val over = (absLat - wallStart).coerceAtMost(6.5f)
                over * over * 0.22f
            } else 0f
            val x = sp.x + sp.rx * lat
            val z = sp.z + sp.rz * lat
            val bumpNoise = ProceduralNoise.signedFbm2(sp.dist * 0.24f, lat * 0.35f, octaves = 3, seed = noiseSeed)
            val bump = if (absLat < sp.halfWidth) {
                val edgeFade = 1f - (absLat / sp.halfWidth) * 0.30f
                sp.bumpAmp * (bumpNoise * 0.85f + sin(sp.dist * 0.65f + lat * 0.45f) * 0.28f) * edgeFade
            } else {
                ProceduralNoise.signedFbm2(x * 0.11f, z * 0.11f, octaves = 2, seed = noiseSeed + 19) * 0.45f
            }
            val y = sp.y + lat * sin(sp.bankRad) + bankRaise + bump

            val mudPatch = ProceduralNoise.fbm2(x * 0.075f, z * 0.075f, octaves = 3, seed = noiseSeed + 41)
            val wet = if (absLat < sp.halfWidth - 0.4f) {
                val centerWet = 1f - (absLat / sp.halfWidth) * 0.30f
                (sp.mudFactor * (0.55f + 0.75f * mudPatch) * centerWet).coerceIn(0f, 1f)
            } else {
                (sp.mudFactor * 0.35f * mudPatch).coerceIn(0f, 0.45f)
            }
            // Base ochre dirt vs deep wet mud brown vs rocky dark embankment
            var r: Float
            var g: Float
            var b: Float
            if (kotlin.math.abs(frac) > 1.02f) {
                // Embankment rock/dirt wall
                r = if (track.id == "refineria") 0.26f else if (track.id == "pantano") 0.24f else 0.46f
                g = if (track.id == "refineria") 0.20f else if (track.id == "pantano") 0.19f else 0.31f
                b = if (track.id == "refineria") 0.17f else if (track.id == "pantano") 0.13f else 0.19f
            } else {
                // Road surface blended between dry gravel & wet mud
                val dryR = if (track.id == "refineria") 0.34f else if (track.id == "pantano") 0.38f else 0.58f
                val dryG = if (track.id == "refineria") 0.27f else if (track.id == "pantano") 0.26f else 0.39f
                val dryB = if (track.id == "refineria") 0.22f else if (track.id == "pantano") 0.16f else 0.24f
                val mudR = 0.20f; val mudG = 0.13f; val mudB = 0.08f
                r = dryR + (mudR - dryR) * wet
                g = dryG + (mudG - dryG) * wet
                b = dryB + (mudB - dryB) * wet

                // Tire track ruts darker shading near frac = +-0.5
                val rut = if (kotlin.math.abs(kotlin.math.abs(frac) - 0.5f) < 0.08f) 0.78f else 1f
                // Subtle checker stripes at start & finish line
                if (sp.index in 3..5 || sp.index in (samples.size - 6)..(samples.size - 4)) {
                    val checker = ((sp.index + (if (frac >= 0f) 1 else 0)) % 2) == 0
                    if (checker) {
                        r = 0.88f; g = 0.82f; b = 0.70f
                    } else {
                        r = 0.15f; g = 0.13f; b = 0.12f
                    }
                } else {
                    r *= rut; g *= rut; b *= rut
                }
            }
            // Macro embankment-base crease Ambient Occlusion where road meets steep walls
            val absFrac = kotlin.math.abs(frac)
            val creaseAO = if (absFrac in 0.92f..1.25f) 0.70f else 1.0f
            r *= creaseAO; g *= creaseAO; b *= creaseAO

            val nx = -sp.rx * (if (frac > 1.0f) 0.42f else if (frac < -1.0f) -0.42f else sin(sp.bankRad))
            val nz = -sp.rz * (if (frac > 1.0f) 0.42f else if (frac < -1.0f) -0.42f else sin(sp.bankRad))
            return floatArrayOf(x, y, z, nx, 1.0f, nz, r, g, b)
        }

        fun triNormal(p0: FloatArray, p1: FloatArray, p2: FloatArray): FloatArray {
            val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
            val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            if (ny < 0f) {
                nx = -nx; ny = -ny; nz = -nz
            }
            val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
            return floatArrayOf(nx / len, ny / len, nz / len)
        }

        for (i in 0 until samples.size - 1) {
            val s0 = samples[i]
            val s1 = samples[i + 1]
            for (c in 0 until latFracs.size - 1) {
                val a = vertexAt(s0, latFracs[c])
                val b = vertexAt(s0, latFracs[c + 1])
                val cPt = vertexAt(s1, latFracs[c + 1])
                val dPt = vertexAt(s1, latFracs[c])
                val n1 = triNormal(a, b, cPt)
                val n2 = triNormal(a, cPt, dPt)
                pushVert(a[0], a[1], a[2], n1[0], n1[1], n1[2], a[6], a[7], a[8])
                pushVert(b[0], b[1], b[2], n1[0], n1[1], n1[2], b[6], b[7], b[8])
                pushVert(cPt[0], cPt[1], cPt[2], n1[0], n1[1], n1[2], cPt[6], cPt[7], cPt[8])
                pushVert(a[0], a[1], a[2], n2[0], n2[1], n2[2], a[6], a[7], a[8])
                pushVert(cPt[0], cPt[1], cPt[2], n2[0], n2[1], n2[2], cPt[6], cPt[7], cPt[8])
                pushVert(dPt[0], dPt[1], dPt[2], n2[0], n2[1], n2[2], dPt[6], dPt[7], dPt[8])
            }
        }
        return GlMesh(toFloatBuffer(d.toFloatArray()), d.size / 9, hasColor = true)
    }
}
