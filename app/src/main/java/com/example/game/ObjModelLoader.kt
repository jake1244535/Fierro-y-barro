package com.example.game

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.FileNotFoundException
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Blender-compatible Wavefront .obj mesh loader plus high-detail revolved industrial models.
 *
 * All meshes share the LIT_VERT layout: px, py, pz, nx, ny, nz, r, g, b (9 floats/vertex)
 * normalized roughly to [-0.5, +0.5] so existing scale transforms drop in seamlessly.
 * Any model placed in assets/models/<name>.obj (exported from Blender with Y-up) overrides
 * the procedural fallback automatically.
 */
object ObjModelLoader {
    private const val TAG = "ObjModelLoader"

    fun loadFromAssets(context: Context, assetPath: String): GlMesh? {
        return try {
            val positions = ArrayList<FloatArray>()
            val normals = ArrayList<FloatArray>()
            val out = ArrayList<Float>()

            context.assets.open(assetPath).use { stream ->
                BufferedReader(InputStreamReader(stream)).useLines { lines ->
                    for (raw in lines) {
                        val line = raw.trim()
                        if (line.isEmpty() || line.startsWith("#")) continue
                        val parts = line.split(Regex("\\s+"))
                        when (parts[0]) {
                            "v" -> if (parts.size >= 4) {
                                positions.add(
                                    floatArrayOf(
                                        parts[1].toFloat(),
                                        parts[2].toFloat(),
                                        parts[3].toFloat()
                                    )
                                )
                            }
                            "vn" -> if (parts.size >= 4) {
                                val nx = parts[1].toFloat()
                                val ny = parts[2].toFloat()
                                val nz = parts[3].toFloat()
                                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                                normals.add(floatArrayOf(nx / len, ny / len, nz / len))
                            }
                            "f" -> if (parts.size >= 4) {
                                val verts = ArrayList<Pair<Int, Int>>(parts.size - 1)
                                for (k in 1 until parts.size) {
                                    val tok = parts[k].split("/")
                                    val vRaw = tok[0].toInt()
                                    val vi = if (vRaw < 0) positions.size + vRaw else vRaw - 1
                                    val ni = if (tok.size >= 3 && tok[2].isNotEmpty()) {
                                        val nRaw = tok[2].toInt()
                                        if (nRaw < 0) normals.size + nRaw else nRaw - 1
                                    } else {
                                        -1
                                    }
                                    verts.add(vi to ni)
                                }
                                // Fan-triangulate quads / ngons
                                for (k in 1 until verts.size - 1) {
                                    val (i0, n0) = verts[0]
                                    val (i1, n1) = verts[k]
                                    val (i2, n2) = verts[k + 1]
                                    val p0 = positions.getOrNull(i0) ?: continue
                                    val p1 = positions.getOrNull(i1) ?: continue
                                    val p2 = positions.getOrNull(i2) ?: continue

                                    val fn = computeFaceNormal(p0, p1, p2)
                                    val na = normals.getOrNull(n0) ?: fn
                                    val nb = normals.getOrNull(n1) ?: fn
                                    val nc = normals.getOrNull(n2) ?: fn
                                    pushLitVert(out, p0, na)
                                    pushLitVert(out, p1, nb)
                                    pushLitVert(out, p2, nc)
                                }
                            }
                        }
                    }
                }
            }

            if (out.isEmpty()) {
                Log.w(TAG, "Empty OBJ mesh: $assetPath")
                null
            } else {
                toGlMesh(out)
            }
        } catch (_: FileNotFoundException) {
            // Optional override asset not bundled; caller falls back to sculpted lathe mesh
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load OBJ '$assetPath': ${e.message}")
            null
        }
    }

    /**
     * Builds a smooth lathe/revolved Y-axis model from (radius, y, shade) profile points.
     * Used for sculpted industrial silos, ribbed 55-gallon drums, rounded mud tires & deep-dish rims.
     */
    private fun buildLatheModel(
        profile: List<Triple<Float, Float, Float>>,
        segments: Int,
        flatNormals: Boolean = false
    ): GlMesh {
        val out = ArrayList<Float>(segments * profile.size * 6 * 9)
        for (s in 0 until segments) {
            val a0 = (s.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((s + 1).toFloat() / segments) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            for (i in 0 until profile.size - 1) {
                val (r0, y0, sh0) = profile[i]
                val (r1, y1, sh1) = profile[i + 1]
                val p00 = floatArrayOf(c0 * r0, y0, s0 * r0)
                val p10 = floatArrayOf(c1 * r0, y0, s1 * r0)
                val p11 = floatArrayOf(c1 * r1, y1, s1 * r1)
                val p01 = floatArrayOf(c0 * r1, y1, s0 * r1)

                val dr = r1 - r0
                val dy = y1 - y0
                if (flatNormals || r0 < 0.001f || r1 < 0.001f) {
                    val len = sqrt(dr * dr + dy * dy).coerceAtLeast(1e-5f)
                    val nr = dy / len
                    val ny = -dr / len
                    val cMid = (c0 + c1) * 0.5f
                    val sMid = (s0 + s1) * 0.5f
                    val fn = if (r0 >= 0.001f) {
                        computeFaceNormal(p00, p10, p11)
                    } else {
                        computeFaceNormal(p00, p11, p01)
                    }
                    if (fn[0] * (cMid * nr) + fn[1] * ny + fn[2] * (sMid * nr) < 0f) {
                        fn[0] = -fn[0]; fn[1] = -fn[1]; fn[2] = -fn[2]
                    }
                    if (r0 >= 0.001f) {
                        pushLitVert(out, p00, fn, sh0)
                        pushLitVert(out, p10, fn, sh0)
                        pushLitVert(out, p11, fn, sh1)
                    }
                    if (r1 >= 0.001f) {
                        pushLitVert(out, p00, fn, sh0)
                        pushLitVert(out, p11, fn, sh1)
                        pushLitVert(out, p01, fn, sh1)
                    }
                } else {
                    // Outward profile normal perpendicular to (dr, dy)
                    val len = sqrt(dr * dr + dy * dy).coerceAtLeast(1e-5f)
                    val nr = dy / len
                    val ny = -dr / len
                    val n0 = floatArrayOf(c0 * nr, ny, s0 * nr)
                    val n1 = floatArrayOf(c1 * nr, ny, s1 * nr)
                    pushLitVert(out, p00, n0, sh0)
                    pushLitVert(out, p10, n1, sh0)
                    pushLitVert(out, p11, n1, sh1)
                    pushLitVert(out, p00, n0, sh0)
                    pushLitVert(out, p11, n1, sh1)
                    pushLitVert(out, p01, n0, sh1)
                }
            }
        }
        return toGlMesh(out)
    }

    // Industrial storage silo with flared base collar, stiffening rings, conical roof & vent cupola
    fun buildSiloDomeMesh(segments: Int = 18): GlMesh = buildLatheModel(
        profile = listOf(
            Triple(0.0f, -0.50f, 0.70f),
            Triple(0.50f, -0.50f, 0.72f),
            Triple(0.50f, -0.44f, 0.80f),
            Triple(0.46f, -0.40f, 0.90f),
            Triple(0.46f, -0.14f, 0.96f),
            Triple(0.485f, -0.12f, 1.00f),
            Triple(0.46f, -0.10f, 0.94f),
            Triple(0.46f, 0.14f, 0.96f),
            Triple(0.485f, 0.16f, 1.00f),
            Triple(0.46f, 0.18f, 0.95f),
            Triple(0.46f, 0.34f, 0.98f),
            Triple(0.50f, 0.36f, 0.92f),
            Triple(0.49f, 0.39f, 1.00f),
            Triple(0.16f, 0.48f, 1.00f),
            Triple(0.14f, 0.50f, 0.96f),
            Triple(0.0f, 0.50f, 0.92f)
        ),
        segments = segments
    )

    // 55-gallon steel drum with flared chimes, dual rolled structural hoops & recessed lid
    fun buildBarrelRibbedMesh(segments: Int = 16): GlMesh = buildLatheModel(
        profile = listOf(
            Triple(0.0f, -0.48f, 0.68f),
            Triple(0.44f, -0.48f, 0.72f),
            Triple(0.48f, -0.50f, 0.78f),
            Triple(0.50f, -0.46f, 0.88f),
            Triple(0.46f, -0.43f, 0.90f),
            Triple(0.46f, -0.20f, 0.96f),
            Triple(0.50f, -0.16f, 1.00f),
            Triple(0.46f, -0.12f, 0.94f),
            Triple(0.46f, 0.12f, 0.94f),
            Triple(0.50f, 0.16f, 1.00f),
            Triple(0.46f, 0.20f, 0.96f),
            Triple(0.46f, 0.43f, 0.94f),
            Triple(0.50f, 0.46f, 1.00f),
            Triple(0.48f, 0.50f, 0.98f),
            Triple(0.44f, 0.47f, 0.86f),
            Triple(0.0f, 0.47f, 0.82f)
        ),
        segments = segments
    )

    // Heavy off-road mud tire with chamfered sidewalls, shoulder lugs & recessed bead lip
    fun buildMudTireMesh(segments: Int = 18): GlMesh = buildLatheModel(
        profile = listOf(
            Triple(0.24f, -0.42f, 0.74f),
            Triple(0.36f, -0.48f, 0.86f),
            Triple(0.46f, -0.44f, 0.94f),
            Triple(0.50f, -0.34f, 1.00f),
            Triple(0.50f, -0.10f, 0.98f),
            Triple(0.47f, 0.00f, 0.84f),
            Triple(0.50f, 0.10f, 0.98f),
            Triple(0.50f, 0.34f, 1.00f),
            Triple(0.46f, 0.44f, 0.94f),
            Triple(0.36f, 0.48f, 0.86f),
            Triple(0.24f, 0.42f, 0.74f)
        ),
        segments = segments
    )

    // Deep-dish industrial steel rim with recessed hub dish & protruding center axle cap
    fun buildDeepRimMesh(segments: Int = 14): GlMesh = buildLatheModel(
        profile = listOf(
            Triple(0.0f, -0.44f, 0.72f),
            Triple(0.18f, -0.44f, 0.82f),
            Triple(0.24f, -0.28f, 0.78f),
            Triple(0.44f, -0.38f, 0.92f),
            Triple(0.50f, -0.48f, 1.00f),
            Triple(0.50f, 0.48f, 1.00f),
            Triple(0.44f, 0.38f, 0.92f),
            Triple(0.24f, 0.28f, 0.78f),
            Triple(0.18f, 0.44f, 0.88f),
            Triple(0.0f, 0.44f, 0.96f)
        ),
        segments = segments
    )

    // Vertical diesel exhaust stack with flared heat shield sleeve and angled tip
    fun buildExhaustStackMesh(segments: Int = 12): GlMesh = buildLatheModel(
        profile = listOf(
            Triple(0.0f, -0.50f, 0.70f),
            Triple(0.32f, -0.50f, 0.80f),
            Triple(0.32f, -0.38f, 0.88f),
            Triple(0.48f, -0.34f, 0.98f),
            Triple(0.48f, 0.22f, 1.00f),
            Triple(0.34f, 0.26f, 0.94f),
            Triple(0.34f, 0.46f, 0.98f),
            Triple(0.40f, 0.50f, 1.00f),
            Triple(0.24f, 0.50f, 0.55f),
            Triple(0.0f, 0.42f, 0.35f)
        ),
        segments = segments
    )

    private fun computeFaceNormal(p0: FloatArray, p1: FloatArray, p2: FloatArray): FloatArray {
        val ux = p1[0] - p0[0]; val uy = p1[1] - p0[1]; val uz = p1[2] - p0[2]
        val vx = p2[0] - p0[0]; val vy = p2[1] - p0[1]; val vz = p2[2] - p0[2]
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        return floatArrayOf(nx / len, ny / len, nz / len)
    }

    private fun pushLitVert(out: ArrayList<Float>, p: FloatArray, n: FloatArray, shade: Float? = null) {
        val s = shade ?: (0.82f + 0.18f * (n[1] * 0.5f + 0.5f)).coerceIn(0.68f, 1.0f)
        out.add(p[0]); out.add(p[1]); out.add(p[2])
        out.add(n[0]); out.add(n[1]); out.add(n[2])
        out.add(s); out.add(s); out.add(s)
    }

    private fun toGlMesh(out: ArrayList<Float>): GlMesh {
        val arr = out.toFloatArray()
        val buf = ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(arr); position(0) }
        return GlMesh(buf, arr.size / 9, hasColor = true)
    }
}
