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
    // Sunset directional + hemisphere + specular + exponential fog shader (per-vertex color)
    const val LIT_VERT = """
        uniform mat4 uMVP;
        uniform mat4 uModel;
        attribute vec3 aPos;
        attribute vec3 aNormal;
        attribute vec3 aColor;
        varying vec3 vNormal;
        varying vec3 vWorldPos;
        varying vec3 vColor;
        void main() {
            vec4 worldPos = uModel * vec4(aPos, 1.0);
            vWorldPos = worldPos.xyz;
            vNormal = normalize(mat3(uModel) * aNormal);
            vColor = aColor;
            gl_Position = uMVP * vec4(aPos, 1.0);
        }
    """

    const val LIT_FRAG = """
        precision mediump float;
        uniform vec3 uSunDir;
        uniform vec3 uFogColor;
        uniform vec3 uCamPos;
        uniform vec3 uTint;
        uniform float uUseVertColor;
        uniform float uGloss;
        uniform float uEmissive;
        varying vec3 vNormal;
        varying vec3 vWorldPos;
        varying vec3 vColor;
        void main() {
            vec3 n = normalize(vNormal);
            vec3 baseColor = mix(uTint, vColor * uTint, uUseVertColor);
            float ndl = max(dot(n, normalize(uSunDir)), 0.0);
            // Warm sunset direct sunlight + cool dusky sky ambient + bounce
            vec3 sunColor = vec3(1.15, 0.72, 0.36);
            float hemi = clamp(n.y * 0.5 + 0.5, 0.0, 1.0);
            vec3 ambient = mix(vec3(0.24, 0.14, 0.10), vec3(0.50, 0.36, 0.34), hemi);
            vec3 lit = baseColor * (ambient + sunColor * ndl * 0.95);

            // Wet mud / metallic specular sheen
            vec3 viewDir = normalize(uCamPos - vWorldPos);
            vec3 halfVec = normalize(normalize(uSunDir) + viewDir);
            float spec = pow(max(dot(n, halfVec), 0.0), mix(18.0, 48.0, uGloss)) * uGloss;
            lit += vec3(1.0, 0.74, 0.42) * spec * 0.58;

            // Optional emissive (headlights, brake lights, floodlamps)
            lit += baseColor * uEmissive;

            // Exponential sunset atmospheric haze
            float dist = length(uCamPos - vWorldPos);
            float fog = clamp(1.0 - exp(-dist * 0.0082), 0.0, 0.92);
            vec3 finalCol = mix(lit, uFogColor, fog);
            gl_FragColor = vec4(finalCol, 1.0);
        }
    """

    // Fullscreen fiery sunset sky dome shader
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
        uniform float uSunScreenX;
        uniform float uSunScreenY;
        varying vec2 vUv;
        void main() {
            float h = clamp(vUv.y, 0.0, 1.0);
            float grad = pow(1.0 - h, 1.7);
            vec3 col = mix(uSkyTop, uSkyHorizon, grad);

            // Dramatic horizontal sunset cloud streaks
            float cloudBand = sin(vUv.x * 11.0 + vUv.y * 6.0) * sin(vUv.y * 24.0 - vUv.x * 3.0);
            float cloudMask = smoothstep(0.18, 0.65, h) * (1.0 - smoothstep(0.70, 0.96, h));
            col += vec3(0.16, 0.07, 0.02) * clamp(cloudBand, 0.0, 1.0) * cloudMask;

            // Glowing low sunset sun disc & halo
            vec2 delta = vec2((vUv.x - uSunScreenX) * 1.65, vUv.y - uSunScreenY);
            float d = length(delta);
            float halo = exp(-d * 4.5) * 0.65;
            float disc = smoothstep(0.065, 0.048, d);
            col += vec3(1.0, 0.65, 0.25) * halo;
            col = mix(col, vec3(1.0, 0.93, 0.72), disc);

            gl_FragColor = vec4(col, 1.0);
        }
    """

    fun compileProgram(vertSrc: String, fragSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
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

        fun vertexAt(sp: TrackSample, frac: Float): FloatArray {
            val lat = frac * sp.halfWidth
            val absLat = kotlin.math.abs(lat)
            val wallStart = sp.halfWidth - 0.5f
            val bankRaise = if (absLat > wallStart) {
                val over = (absLat - wallStart).coerceAtMost(6.5f)
                over * over * 0.22f
            } else 0f
            val bump = if (absLat < sp.halfWidth) {
                sp.bumpAmp * sin(sp.dist * 0.65f + lat * 0.45f) * 0.4f
            } else 0f
            val x = sp.x + sp.rx * lat
            val z = sp.z + sp.rz * lat
            val y = sp.y + lat * sin(sp.bankRad) + bankRaise + bump

            val wet = if (absLat < sp.halfWidth - 0.3f) sp.mudFactor * (1f - (absLat / sp.halfWidth) * 0.28f) else sp.mudFactor * 0.25f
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
            val nx = -sp.rx * (if (frac > 1.0f) 0.42f else if (frac < -1.0f) -0.42f else sin(sp.bankRad))
            val nz = -sp.rz * (if (frac > 1.0f) 0.42f else if (frac < -1.0f) -0.42f else sin(sp.bankRad))
            return floatArrayOf(x, y, z, nx, 1.0f, nz, r, g, b)
        }

        for (i in 0 until samples.size - 1) {
            val s0 = samples[i]
            val s1 = samples[i + 1]
            for (c in 0 until latFracs.size - 1) {
                val a = vertexAt(s0, latFracs[c])
                val b = vertexAt(s0, latFracs[c + 1])
                val cPt = vertexAt(s1, latFracs[c + 1])
                val dPt = vertexAt(s1, latFracs[c])
                pushVert(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], a[8])
                pushVert(b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[7], b[8])
                pushVert(cPt[0], cPt[1], cPt[2], cPt[3], cPt[4], cPt[5], cPt[6], cPt[7], cPt[8])
                pushVert(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], a[8])
                pushVert(cPt[0], cPt[1], cPt[2], cPt[3], cPt[4], cPt[5], cPt[6], cPt[7], cPt[8])
                pushVert(dPt[0], dPt[1], dPt[2], dPt[3], dPt[4], dPt[5], dPt[6], dPt[7], dPt[8])
            }
        }
        return GlMesh(toFloatBuffer(d.toFloatArray()), d.size / 9, hasColor = true)
    }
}
