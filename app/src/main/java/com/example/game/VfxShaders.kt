package com.example.game

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dedicated shaders & lightweight meshes for secondary atmospheric & camera VFX:
 * - Soft contact AO shadow discs under trucks & all industrial props
 * - Persistent tire tracks & expanding concentric water ripples
 * - Volumetric additive headlight light cones
 * - Ambient weather particles (rain streaks, refinery embers, golden dust motes)
 * - Cinematic screen post-FX (sun lens flare, high-speed motion blur/chromatic edges,
 *   vignette, and dynamic water/mud lens droplets)
 *
 * Every shader keeps ZERO shared uniforms between vertex and fragment stages for strict ES 2.0 compatibility.
 */
object VfxShaders {
    // Grounded decal / soft contact AO / tire track / water ripple shader
    const val DECAL_VERT = """
        uniform mat4 uDecalMVP;
        attribute vec3 aPos;
        attribute vec2 aUv;
        varying vec2 vUv;
        void main() {
            vUv = aUv;
            gl_Position = uDecalMVP * vec4(aPos, 1.0);
        }
    """

    // mode 0 = soft radial contact AO, mode 1 = twin-lug tire track, mode 2 = concentric water ripple ring
    const val DECAL_FRAG = """
        precision mediump float;
        uniform vec4 uDecalColor;
        uniform float uDecalMode;
        uniform float uDecalPhase;
        varying vec2 vUv;

        void main() {
            vec2 p = vUv * 2.0 - 1.0;
            float r = length(p);
            float alpha = 0.0;
            vec3 col = uDecalColor.rgb;

            if (uDecalMode < 0.5) {
                // Soft feathered contact ambient occlusion disc
                alpha = pow(clamp(1.0 - r, 0.0001, 1.0), 1.85) * uDecalColor.a;
            } else if (uDecalMode < 1.5) {
                // Mud/dust tire tread mark with soft lengthwise & edge fade
                float edgeX = 1.0 - smoothstep(0.55, 1.0, abs(p.x));
                float edgeZ = 1.0 - smoothstep(0.50, 1.0, abs(p.y));
                float lug = 0.72 + 0.28 * smoothstep(-0.2, 0.4, sin(p.y * 12.0 + abs(p.x) * 4.5));
                alpha = edgeX * edgeZ * lug * uDecalColor.a;
            } else {
                // Expanding concentric water wake ripple rings
                float rad = clamp(uDecalPhase, 0.05, 0.98);
                float dOuter = abs(r - rad);
                float dInner = abs(r - rad * 0.62);
                float ring1 = exp(-(dOuter * dOuter) * 58.0);
                float ring2 = exp(-(dInner * dInner) * 72.0) * 0.55;
                float fadeOut = (1.0 - uDecalPhase) * smoothstep(0.0, 0.14, uDecalPhase);
                float edgeClip = 1.0 - smoothstep(0.90, 1.0, r);
                alpha = (ring1 + ring2) * fadeOut * edgeClip * uDecalColor.a;
            }

            if (alpha <= 0.008) discard;
            gl_FragColor = vec4(col, clamp(alpha, 0.0, 0.92));
        }
    """

    // Volumetric headlight light-cone shader (soft Fresnel edge & distance fade, additive)
    const val BEAM_VERT = """
        uniform mat4 uBeamMVP;
        uniform mat4 uBeamModel;
        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute float aT;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying float vT;
        void main() {
            vec4 wp = uBeamModel * vec4(aPos, 1.0);
            vWorldPos = wp.xyz;
            vWorldNormal = (uBeamModel * vec4(aNormal, 0.0)).xyz;
            vT = aT;
            gl_Position = uBeamMVP * vec4(aPos, 1.0);
        }
    """

    const val BEAM_FRAG = """
        precision mediump float;
        uniform vec3 uBeamColor;
        uniform float uBeamIntensity;
        uniform vec3 uBeamCamPos;
        varying vec3 vWorldPos;
        varying vec3 vWorldNormal;
        varying float vT;

        void main() {
            vec3 n = normalize(vWorldNormal);
            vec3 viewDir = normalize(uBeamCamPos - vWorldPos);
            // Smooth silhouette falloff so cone edges vanish organically in the sunset fog
            float facing = abs(dot(n, viewDir));
            float edgeSoft = pow(clamp(facing, 0.0001, 1.0), 1.85);
            float nearFade = smoothstep(0.0, 0.14, vT);
            float farFade = pow(clamp(1.0 - vT, 0.0001, 1.0), 1.65);
            float coreBoost = mix(1.25, 0.55, vT);
            float a = edgeSoft * nearFade * farFade * coreBoost * uBeamIntensity;
            if (a <= 0.004) discard;
            gl_FragColor = vec4(uBeamColor * a, a);
        }
    """

    // Ambient weather particles (dust motes, rain streaks, industrial embers)
    const val WEATHER_VERT = """
        uniform mat4 uWeatherMVP;
        attribute vec3 aPos;
        attribute vec2 aUv;
        attribute vec4 aColor;
        varying vec2 vUv;
        varying vec4 vColor;
        void main() {
            vUv = aUv;
            vColor = aColor;
            gl_Position = uWeatherMVP * vec4(aPos, 1.0);
        }
    """

    const val WEATHER_FRAG = """
        precision mediump float;
        uniform float uWeatherMode;
        varying vec2 vUv;
        varying vec4 vColor;

        void main() {
            vec2 p = vUv * 2.0 - 1.0;
            float mask;
            if (uWeatherMode < 0.5) {
                // Soft glowing dust mote or ember orb
                float r = length(p);
                mask = pow(clamp(1.0 - r, 0.0001, 1.0), 2.2);
            } else {
                // Crisp tapered diagonal rain streak
                float sx = 1.0 - smoothstep(0.08, 0.42, abs(p.x));
                float sy = 1.0 - smoothstep(0.25, 1.0, abs(p.y));
                mask = sx * sy;
            }
            float a = mask * vColor.a;
            if (a <= 0.01) discard;
            gl_FragColor = vec4(vColor.rgb, a);
        }
    """

    // Fullscreen cinematic post-FX: Sun lens flare, speed lines, chromatic edge glow, vignette & lens droplets
    const val POST_FX_VERT = """
        attribute vec2 aPos;
        varying vec2 vUv;
        void main() {
            vUv = aPos * 0.5 + 0.5;
            gl_Position = vec4(aPos, 0.0, 1.0);
        }
    """

    const val POST_FX_FRAG = """
        precision mediump float;
        uniform vec2 uSunScreen;
        uniform float uSunVis;
        uniform float uSpeedNorm;
        uniform float uShakeNorm;
        uniform float uAspect;
        uniform float uTime;
        uniform float uPostPass;
        uniform vec4 uDrops[6];
        varying vec2 vUv;

        void main() {
            vec2 centered = (vUv - 0.5);
            vec2 aspC = vec2(centered.x * uAspect, centered.y);
            float rad = length(aspC);
            float speedFx = smoothstep(0.30, 1.0, uSpeedNorm);

            if (uPostPass < 0.5) {
                // Pass 0 (alpha-blended): Cinematic corner vignette + glossy water/mud lens droplets
                vec3 dropRgb = vec3(0.0);
                float dropA = 0.0;
                for (int i = 0; i < 6; i++) {
                    vec4 d = uDrops[i];
                    if (d.w <= 0.01) continue;
                    vec2 dv = vec2((vUv.x - d.x) * uAspect, vUv.y - d.y);
                    float dist = length(dv);
                    float r = d.z;
                    if (dist < r * 1.35) {
                        float body = 1.0 - smoothstep(r * 0.68, r, dist);
                        float rimD = dist - r * 0.82;
                        float rim = exp(-(rimD * rimD) * 6500.0);
                        float specD = length(dv - vec2(-r * 0.26, r * 0.30));
                        float spec = exp(-(specD * specD) * 5200.0);
                        vec3 dCol = mix(vec3(0.14, 0.11, 0.09), vec3(1.0, 0.90, 0.72), rim * 0.75 + spec);
                        float localA = clamp((body * 0.30 + rim * 0.45 + spec * 0.80) * d.w, 0.0, 0.82);
                        if (localA > dropA) {
                            dropA = localA;
                            dropRgb = dCol;
                        }
                    }
                }
                float vig = smoothstep(0.48, 1.08, rad) * (0.36 + speedFx * 0.14);
                vec3 outCol = mix(vec3(0.04, 0.02, 0.02), dropRgb, clamp(dropA * 1.25, 0.0, 1.0));
                float outA = clamp(max(vig, dropA), 0.0, 0.86);
                if (outA <= 0.004) discard;
                gl_FragColor = vec4(outCol, outA);
                return;
            }

            // Pass 1 (additive): Sunset anamorphic lens flare, ghost rings, radial speed lines & chromatic edge pulse
            vec3 addCol = vec3(0.0);
            if (uSunVis > 0.01) {
                vec2 sunD = vec2((vUv.x - uSunScreen.x) * uAspect, vUv.y - uSunScreen.y);
                float sd = length(sunD);
                float halo = exp(-sd * sd * 7.2) * 0.24;
                float streak = exp(-abs(sunD.y) * 34.0) * exp(-abs(sunD.x) * 1.9) * 0.32;
                addCol += vec3(1.0, 0.72, 0.34) * (halo + streak) * uSunVis;

                vec2 sunVec = vec2(0.5, 0.5) - uSunScreen;
                float g1d = length(vec2((vUv.x - (uSunScreen.x + sunVec.x * 0.72)) * uAspect, vUv.y - (uSunScreen.y + sunVec.y * 0.72))) - 0.055;
                float g2d = length(vec2((vUv.x - (uSunScreen.x + sunVec.x * 1.25)) * uAspect, vUv.y - (uSunScreen.y + sunVec.y * 1.25))) * 15.0;
                float g3d = length(vec2((vUv.x - (uSunScreen.x + sunVec.x * 1.68)) * uAspect, vUv.y - (uSunScreen.y + sunVec.y * 1.68))) - 0.095;
                float g4d = length(vec2((vUv.x - (uSunScreen.x + sunVec.x * 2.08)) * uAspect, vUv.y - (uSunScreen.y + sunVec.y * 2.08))) * 11.0;
                float g1 = exp(-(g1d * g1d) * 1400.0);
                float g2 = exp(-(g2d * g2d));
                float g3 = exp(-(g3d * g3d) * 900.0);
                float g4 = exp(-(g4d * g4d));
                addCol += vec3(1.0, 0.56, 0.26) * g1 * 0.17 * uSunVis;
                addCol += vec3(0.46, 0.85, 1.0) * g2 * 0.12 * uSunVis;
                addCol += vec3(0.95, 0.42, 0.68) * g3 * 0.12 * uSunVis;
                addCol += vec3(1.0, 0.80, 0.38) * g4 * 0.11 * uSunVis;
            }

            if (speedFx > 0.01) {
                float ang = atan(aspC.y, aspC.x);
                float rs = max(sin(ang * 26.0 + uTime * 2.6) * sin(ang * 13.0 - uTime * 1.7), 0.0);
                float rs2 = rs * rs;
                float rays = rs2 * rs2;
                float edgeMask = smoothstep(0.40, 0.90, rad);
                addCol += vec3(1.0, 0.82, 0.56) * rays * edgeMask * speedFx * 0.20;
                float chromaAmt = (speedFx * 0.12 + uShakeNorm * 0.16) * smoothstep(0.50, 0.98, rad);
                float sideBias = smoothstep(-0.3, 0.3, centered.x);
                addCol += mix(vec3(0.24, 0.58, 1.0), vec3(1.0, 0.40, 0.22), sideBias) * chromaAmt;
            } else if (uShakeNorm > 0.04) {
                float edgeMask = smoothstep(0.48, 0.96, rad);
                addCol += vec3(1.0, 0.38, 0.18) * edgeMask * uShakeNorm * 0.18;
            }

            if (dot(addCol, vec3(1.0)) <= 0.004) discard;
            gl_FragColor = vec4(clamp(addCol, 0.0, 1.0), 1.0);
        }
    """

    // Volumetric billowing smoke billboard shader:
    // - Animated domain-warped 3-octave FBM density with age-driven edge erosion
    // - Directional 2-sample self-shadowing from real screen-projected sun direction
    // - Sunset forward-scattering silver lining glow through thin smoke rims
    // Zero shared uniforms between vertex and fragment stages for strict ES 2.0 compatibility.
    const val SMOKE_VERT = """
        uniform mat4 uSmokeMVP;
        attribute vec3 aPos;
        attribute vec2 aUv;
        attribute vec4 aColor;
        attribute vec3 aParam;
        varying vec2 vUv;
        varying vec4 vColor;
        varying vec3 vParam;
        void main() {
            vUv = aUv;
            vColor = aColor;
            vParam = aParam;
            gl_Position = uSmokeMVP * vec4(aPos, 1.0);
        }
    """

    const val SMOKE_FRAG = """
        precision mediump float;
        uniform vec2 uSmokeSun2D;
        uniform vec3 uSmokeSunCol;
        uniform float uSmokeForward;
        uniform float uSmokeTime;
        varying vec2 vUv;
        varying vec4 vColor;
        varying vec3 vParam;

        float sHash(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        float sNoise(vec2 p) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            vec2 u = f * f * (3.0 - 2.0 * f);
            float a = sHash(i);
            float b = sHash(i + vec2(1.0, 0.0));
            float c = sHash(i + vec2(0.0, 1.0));
            float d = sHash(i + vec2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float sFbm(vec2 p) {
            float v = 0.0;
            float amp = 0.54;
            v += amp * sNoise(p);
            p = p * 2.07 + vec2(1.9, -1.3);
            amp *= 0.5;
            v += amp * sNoise(p);
            p = p * 2.03 + vec2(-1.4, 2.1);
            amp *= 0.5;
            v += amp * sNoise(p);
            return v;
        }

        float smokeDensity(vec2 p, float age, float seed) {
            float r = length(p);
            if (r >= 1.0) return 0.0;
            vec2 drift = vec2(seed * 3.17, -uSmokeTime * 0.22 - age * 0.85);
            vec2 warp = vec2(
                sNoise(p * 1.65 + drift + vec2(2.3, 0.7)) - 0.5,
                sNoise(p * 1.65 + drift + vec2(-1.7, 3.4)) - 0.5
            ) * 0.55;
            float billow = sFbm(p * 1.95 + warp + drift * 0.65);
            float sphere = pow(clamp(1.0 - r * r, 0.0001, 1.0), 1.35);
            float erode = mix(0.14, 0.56, age);
            float raw = sphere * (0.58 + 0.82 * billow) - erode * (1.0 - sphere * 0.45);
            return clamp(raw * 1.65, 0.0, 1.0);
        }

        void main() {
            vec2 p = vUv * 2.0 - 1.0;
            float age = clamp(vParam.x, 0.0, 1.0);
            float seed = vParam.y;
            float rot = vParam.z;
            float dens = smokeDensity(p, age, seed);
            if (dens <= 0.015) discard;

            // Un-rotate camera sun vector into billboard local UV space so lit crown stays locked to the sun
            float cr = cos(rot);
            float sr = sin(rot);
            vec2 localSun = vec2(
                uSmokeSun2D.x * cr + uSmokeSun2D.y * sr,
                -uSmokeSun2D.x * sr + uSmokeSun2D.y * cr
            );

            // Directional volumetric self-shadowing: sample density offset toward the sun
            vec2 sunStep = localSun * 0.26;
            float sunDens = smokeDensity(p + sunStep, age, seed);
            float lightTrans = exp(-sunDens * 2.35);

            // Soft spherical normal + subtle top illumination
            float zN = sqrt(max(1.0 - clamp(dot(p, p), 0.0, 0.99), 0.01));
            vec3 nApprox = normalize(vec3(p * 0.85, zN));
            float ndl = clamp(dot(nApprox.xy, localSun) * 0.55 + 0.45, 0.0, 1.0);

            // Deep charcoal-amber underside, sunlit warm rim & sunset forward-scattering silver lining
            vec3 shadowCol = vColor.rgb * vec3(0.42, 0.36, 0.36);
            vec3 litCol = mix(vColor.rgb, uSmokeSunCol, 0.34);
            vec3 col = mix(shadowCol, litCol, clamp(lightTrans * 0.72 + ndl * 0.38, 0.0, 1.0));

            float thinRim = pow(clamp(1.0 - dens, 0.0001, 1.0), 1.65) * smoothstep(0.02, 0.38, dens);
            float silverLining = thinRim * (0.30 + 0.85 * uSmokeForward) * lightTrans;
            col += uSmokeSunCol * silverLining;

            float fadeIn = smoothstep(0.0, 0.14, age);
            float fadeOut = pow(clamp(1.0 - age, 0.0001, 1.0), 1.18);
            float alpha = clamp(dens * fadeIn * fadeOut * vColor.a, 0.0, 0.88);
            if (alpha <= 0.01) discard;
            gl_FragColor = vec4(col, alpha);
        }
    """

    // Unit horizontal quad in XZ (y = 0, span [-0.5..+0.5]) with UVs [0..1]
    // Vertex format: px, py, pz, u, v (5 floats/vertex)
    fun buildDecalQuad(): GlMesh {
        val h = 0.5f
        val data = floatArrayOf(
            -h, 0f, -h, 0f, 0f,
             h, 0f, -h, 1f, 0f,
             h, 0f,  h, 1f, 1f,
            -h, 0f, -h, 0f, 0f,
             h, 0f,  h, 1f, 1f,
            -h, 0f,  h, 0f, 1f
        )
        return GlMesh(toFloatBuffer(data), 6, hasColor = false)
    }

    // Tapered hollow volumetric light cone extending along -Z from origin (apex at z=0, open end at z=-1)
    // Vertex format: px, py, pz, nx, ny, nz, t (7 floats/vertex)
    fun buildHeadlightConeMesh(segments: Int = 14): GlMesh {
        val out = ArrayList<Float>(segments * 6 * 7)
        val r0 = 0.14f
        val r1 = 1.65f
        val len = 1.0f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            // Cone wall normals tilt slightly outward along +Z
            val nx0 = c0 * 0.90f; val ny0 = s0 * 0.90f
            val nx1 = c1 * 0.90f; val ny1 = s1 * 0.90f
            val nz = 0.43f

            fun push(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, t: Float) {
                out.add(x); out.add(y); out.add(z)
                out.add(nx); out.add(ny); out.add(nz)
                out.add(t)
            }

            push(c0 * r0, s0 * r0, 0f, nx0, ny0, nz, 0f)
            push(c1 * r0, s1 * r0, 0f, nx1, ny1, nz, 0f)
            push(c1 * r1, s1 * r1, -len, nx1, ny1, nz, 1f)

            push(c0 * r0, s0 * r0, 0f, nx0, ny0, nz, 0f)
            push(c1 * r1, s1 * r1, -len, nx1, ny1, nz, 1f)
            push(c0 * r1, s0 * r1, -len, nx0, ny0, nz, 1f)
        }
        return GlMesh(toFloatBuffer(out.toFloatArray()), out.size / 7, hasColor = false)
    }

    private fun toFloatBuffer(arr: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(arr); position(0) }
}
