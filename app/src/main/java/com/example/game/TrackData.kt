package com.example.game

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class TrackSample(
    val index: Int,
    val s: Float,         // 0f..1f normalized distance
    val dist: Float,      // meters from start
    val x: Float,
    val y: Float,
    val z: Float,
    val tx: Float,        // forward unit tangent
    val tz: Float,
    val rx: Float,        // right unit vector (perpendicular in XZ)
    val rz: Float,
    val halfWidth: Float,
    val bankRad: Float,   // road roll bank angle
    val mudFactor: Float, // 0..1 wetness/mud depth
    val bumpAmp: Float,   // surface roughness/ruts
    val curvature: Float  // signed curvature for AI speed control
)

enum class PropKind { SILO, CRANE, GANTRY, LIGHT_POST, BARRIER, TIRE_STACK, PIPE_ARCH }

data class TrackProp(
    val kind: PropKind,
    val x: Float,
    val y: Float,
    val z: Float,
    val yaw: Float,
    val scale: Float,
    val tintR: Float,
    val tintG: Float,
    val tintB: Float
)

data class WaterZone(
    val centerX: Float,
    val centerZ: Float,
    val waterY: Float,
    val yaw: Float,
    val halfW: Float,
    val halfL: Float,
    val murkiness: Float = 0.65f,
    val shoreStyle: Float = 0f
)

data class GroundQuery(
    val sample: TrackSample,
    val groundY: Float,
    val lateralOffset: Float,
    val normalX: Float,
    val normalY: Float,
    val normalZ: Float,
    val mudFactor: Float,
    val progress: Float
)

class TrackData(
    val id: String,
    val samples: List<TrackSample>,
    val totalLength: Float,
    val props: List<TrackProp>,
    val fogR: Float,
    val fogG: Float,
    val fogB: Float,
    val skyTopR: Float,
    val skyTopG: Float,
    val skyTopB: Float,
    val skyHorizonR: Float,
    val skyHorizonG: Float,
    val skyHorizonB: Float,
    val sunDirX: Float,
    val sunDirY: Float,
    val sunDirZ: Float,
    val minimapNormalized: List<Pair<Float, Float>>,
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float,
    val waterZones: List<WaterZone> = emptyList()
) {
    fun sampleAtIndex(index: Int): TrackSample =
        samples[index.coerceIn(0, samples.lastIndex)]

    fun sampleAtProgress(s: Float): TrackSample {
        val target = (s.coerceIn(0f, 1f) * (samples.size - 1)).toInt()
        return samples[target.coerceIn(0, samples.lastIndex)]
    }

    fun queryGround(x: Float, z: Float, hintIndex: Int = -1): GroundQuery {
        val count = samples.size
        var bestIdx = 0
        var bestDistSq = Float.MAX_VALUE

        if (hintIndex in 0 until count) {
            val lo = (hintIndex - 26).coerceAtLeast(0)
            val hi = (hintIndex + 26).coerceAtMost(count - 1)
            for (i in lo..hi) {
                val p = samples[i]
                val dx = x - p.x
                val dz = z - p.z
                val d2 = dx * dx + dz * dz
                if (d2 < bestDistSq) {
                    bestDistSq = d2
                    bestIdx = i
                }
            }
        }
        // Fallback global search if far away from hint
        if (hintIndex < 0 || bestDistSq > 900f) {
            for (i in 0 until count step 2) {
                val p = samples[i]
                val dx = x - p.x
                val dz = z - p.z
                val d2 = dx * dx + dz * dz
                if (d2 < bestDistSq) {
                    bestDistSq = d2
                    bestIdx = i
                }
            }
            val lo = (bestIdx - 3).coerceAtLeast(0)
            val hi = (bestIdx + 3).coerceAtMost(count - 1)
            for (i in lo..hi) {
                val p = samples[i]
                val dx = x - p.x
                val dz = z - p.z
                val d2 = dx * dx + dz * dz
                if (d2 < bestDistSq) {
                    bestDistSq = d2
                    bestIdx = i
                }
            }
        }

        val sp = samples[bestIdx]
        val dx = x - sp.x
        val dz = z - sp.z
        val lat = dx * sp.rx + dz * sp.rz
        val fwd = dx * sp.tx + dz * sp.tz

        // Longitudinal slope from neighbor sample
        val next = samples[(bestIdx + 1).coerceAtMost(count - 1)]
        val prev = samples[(bestIdx - 1).coerceAtLeast(0)]
        val segLen = hypot(next.x - prev.x, next.z - prev.z).coerceAtLeast(0.5f)
        val slopeFwd = (next.y - prev.y) / segLen

        // Cross-slope from banking + embankment walls outside halfWidth
        val bankSlope = sin(sp.bankRad)
        val absLat = kotlin.math.abs(lat)
        val wallStart = sp.halfWidth - 0.5f
        val bankRaise = if (absLat > wallStart) {
            val over = (absLat - wallStart).coerceAtMost(6.5f)
            over * over * 0.22f
        } else {
            0f
        }
        val wallSlope = if (absLat > wallStart) {
            val sign = if (lat >= 0f) 1f else -1f
            val over = (absLat - wallStart).coerceAtMost(6.5f)
            sign * over * 0.44f
        } else {
            0f
        }

        // Procedural fBM tire ruts, bumps & organic mud patches on road
        val noiseSeed = when (id) {
            "pantano" -> 73
            "refineria" -> 139
            else -> 29
        }
        val bumpNoise = ProceduralNoise.signedFbm2(sp.dist * 0.24f, lat * 0.35f, octaves = 3, seed = noiseSeed)
        val rutPhase = sp.dist * 0.65f
        val bump = if (absLat < sp.halfWidth) {
            val edgeFade = 1f - (absLat / sp.halfWidth) * 0.30f
            sp.bumpAmp * (bumpNoise * 0.85f + sin(rutPhase + lat * 0.45f) * 0.28f) * edgeFade
        } else {
            // Organic rocky embankment ridges outside road shoulders
            ProceduralNoise.signedFbm2(x * 0.11f, z * 0.11f, octaves = 2, seed = noiseSeed + 19) * 0.45f
        }

        val mudPatch = ProceduralNoise.fbm2(x * 0.075f, z * 0.075f, octaves = 3, seed = noiseSeed + 41)
        val mud = if (absLat < sp.halfWidth - 0.4f) {
            val centerWet = 1f - (absLat / sp.halfWidth) * 0.30f
            val blended = sp.mudFactor * (0.55f + 0.75f * mudPatch) * centerWet
            blended.coerceIn(0f, 1f)
        } else {
            (sp.mudFactor * 0.35f * mudPatch).coerceIn(0f, 0.45f)
        }

        val y = sp.y + fwd * slopeFwd + lat * bankSlope + bankRaise + bump
        val totalCrossSlope = bankSlope + wallSlope

        // Surface normal from tangent & right slopes
        val nxRaw = -(sp.tx * slopeFwd + sp.rx * totalCrossSlope)
        val nyRaw = 1.0f
        val nzRaw = -(sp.tz * slopeFwd + sp.rz * totalCrossSlope)
        val nLen = sqrt(nxRaw * nxRaw + nyRaw * nyRaw + nzRaw * nzRaw).coerceAtLeast(1e-4f)

        val progress = ((sp.dist + fwd) / totalLength).coerceIn(0f, 1f)
        return GroundQuery(
            sample = sp,
            groundY = y,
            lateralOffset = lat,
            normalX = nxRaw / nLen,
            normalY = nyRaw / nLen,
            normalZ = nzRaw / nLen,
            mudFactor = mud,
            progress = progress
        )
    }

    fun toMinimapX(x: Float): Float = ((x - minX) / (maxX - minX).coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
    fun toMinimapZ(z: Float): Float = ((z - minZ) / (maxZ - minZ).coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
}

object TrackBuilder {
    fun build(trackId: String): TrackData {
        val sampleCount = when (trackId) {
            "pantano" -> 260
            "refineria" -> 280
            else -> 240
        }
        val length = when (trackId) {
            "pantano" -> 690f
            "refineria" -> 760f
            else -> 620f
        }
        val halfW = when (trackId) {
            "pantano" -> 7.6f
            "refineria" -> 7.2f
            else -> 8.0f
        }
        val step = length / (sampleCount - 1)

        val xs = FloatArray(sampleCount)
        val ys = FloatArray(sampleCount)
        val zs = FloatArray(sampleCount)
        val muds = FloatArray(sampleCount)
        val bumps = FloatArray(sampleCount)
        val yaws = FloatArray(sampleCount)

        var cx = 0f
        var cz = 0f
        var heading = 0f

        for (i in 0 until sampleCount) {
            val s = i.toFloat() / (sampleCount - 1)
            val kappa = when (trackId) {
                "cantera" -> (
                    0.011f * sin(s * PI * 4.0).toFloat() +
                        0.008f * sin(s * PI * 8.0 - 0.6).toFloat()
                    ) * smoothStartEnd(s)
                "pantano" -> (
                    0.016f * sin(s * PI * 5.0).toFloat() -
                        0.011f * cos(s * PI * 7.0 + 0.4).toFloat()
                    ) * smoothStartEnd(s)
                else -> (
                    0.014f * sin(s * PI * 6.0).toFloat() +
                        0.012f * sin(s * PI * 10.0 + 1.1).toFloat()
                    ) * smoothStartEnd(s)
            }
            heading += kappa * step
            xs[i] = cx
            zs[i] = cz
            yaws[i] = heading

            val elev = when (trackId) {
                "cantera" -> (
                    4.2f * sin(s * PI * 3.0).toFloat() +
                        1.8f * sin(s * PI * 9.0).toFloat()
                    ) * smoothStartEnd(s)
                "pantano" -> (
                    1.6f * sin(s * PI * 4.0).toFloat() +
                        0.9f * sin(s * PI * 11.0).toFloat()
                    ) * smoothStartEnd(s)
                else -> (
                    6.0f * sin(s * PI * 4.0).toFloat() +
                        2.5f * cos(s * PI * 8.0).toFloat() - 2.5f
                    ) * smoothStartEnd(s)
            }
            ys[i] = elev

            val mudWave = when (trackId) {
                "cantera" -> ((sin(s * PI * 7.0 - 0.8).toFloat() + 1f) * 0.5f - 0.55f).coerceAtLeast(0f) * 1.9f
                "pantano" -> (0.45f + 0.55f * sin(s * PI * 9.0 + 0.3).toFloat()).coerceIn(0.15f, 1f)
                else -> (0.28f + 0.65f * sin(s * PI * 11.0 - 0.5).toFloat()).coerceIn(0.05f, 0.95f)
            }
            muds[i] = if (s < 0.05f || s > 0.95f) 0.1f else mudWave.coerceIn(0f, 1f)

            val baseBump = when (trackId) {
                "cantera" -> 0.11f
                "pantano" -> 0.19f
                else -> 0.16f
            }
            bumps[i] = if (s < 0.04f || s > 0.96f) 0.02f else baseBump * (0.55f + 0.45f * sin(s * 34f))

            cx += sin(heading) * step
            cz -= cos(heading) * step
        }

        val samples = ArrayList<TrackSample>(sampleCount)
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE
        var maxZ = -Float.MAX_VALUE

        for (i in 0 until sampleCount) {
            val prev = (i - 1).coerceAtLeast(0)
            val next = (i + 1).coerceAtMost(sampleCount - 1)
            val dtx = xs[next] - xs[prev]
            val dtz = zs[next] - zs[prev]
            val tLen = hypot(dtx, dtz).coerceAtLeast(1e-4f)
            val tx = dtx / tLen
            val tz = dtz / tLen
            val rx = -tz
            val rz = tx

            val prevYaw = yaws[(i - 2).coerceAtLeast(0)]
            val nextYaw = yaws[(i + 2).coerceAtMost(sampleCount - 1)]
            val curvature = (nextYaw - prevYaw) / (4f * step)
            val bank = (-curvature * 5.2f).coerceIn(-0.14f, 0.14f)

            samples.add(
                TrackSample(
                    index = i,
                    s = i.toFloat() / (sampleCount - 1),
                    dist = i * step,
                    x = xs[i],
                    y = ys[i],
                    z = zs[i],
                    tx = tx,
                    tz = tz,
                    rx = rx,
                    rz = rz,
                    halfWidth = halfW,
                    bankRad = bank,
                    mudFactor = muds[i],
                    bumpAmp = bumps[i],
                    curvature = curvature
                )
            )
            if (xs[i] < minX) minX = xs[i]
            if (xs[i] > maxX) maxX = xs[i]
            if (zs[i] < minZ) minZ = zs[i]
            if (zs[i] > maxZ) maxZ = zs[i]
        }

        val props = ArrayList<TrackProp>()
        // Start and Finish gantries
        val startS = samples[2]
        props.add(TrackProp(PropKind.GANTRY, startS.x, startS.y, startS.z, atan2(startS.tx, -startS.tz), halfW / 7.5f, 0.90f, 0.44f, 0.12f))
        val finishS = samples[sampleCount - 5]
        props.add(TrackProp(PropKind.GANTRY, finishS.x, finishS.y, finishS.z, atan2(finishS.tx, -finishS.tz), halfW / 7.5f, 0.95f, 0.72f, 0.25f))

        for (i in 8 until sampleCount - 8 step 7) {
            val sp = samples[i]
            val side = if ((i / 7) % 2 == 0) 1f else -1f
            val yaw = atan2(sp.tx, -sp.tz)

            // Warning barriers on sharp curves
            if (kotlin.math.abs(sp.curvature) > 0.011f) {
                val outerSide = if (sp.curvature > 0f) -1f else 1f
                val bx = sp.x + sp.rx * outerSide * (halfW + 1.0f)
                val bz = sp.z + sp.rz * outerSide * (halfW + 1.0f)
                props.add(TrackProp(PropKind.BARRIER, bx, sp.y + 0.1f, bz, yaw, 1.0f, 0.85f, 0.35f, 0.10f))
            }

            // Tire stacks every few segments
            if (i % 14 == 0) {
                val txp = sp.x - sp.rx * side * (halfW + 1.8f)
                val tzp = sp.z - sp.rz * side * (halfW + 1.8f)
                props.add(TrackProp(PropKind.TIRE_STACK, txp, sp.y + 0.15f, tzp, yaw, 1.0f, 0.16f, 0.15f, 0.14f))
            }

            // Industrial floodlight posts
            if (i % 21 == 0) {
                val lx = sp.x + sp.rx * side * (halfW + 2.4f)
                val lz = sp.z + sp.rz * side * (halfW + 2.4f)
                props.add(TrackProp(PropKind.LIGHT_POST, lx, sp.y + 0.1f, lz, yaw, 1.0f, 0.98f, 0.70f, 0.30f))
            }

            // Large industrial silhouettes further back
            if (i % 28 == 0) {
                val dist = halfW + 11.5f + ((i * 7) % 9)
                val px = sp.x + sp.rx * side * dist
                val pz = sp.z + sp.rz * side * dist
                val kind = when {
                    trackId == "refineria" && (i / 28) % 2 == 0 -> PropKind.SILO
                    trackId == "cantera" && (i / 28) % 2 == 0 -> PropKind.CRANE
                    (i / 28) % 3 == 0 -> PropKind.SILO
                    (i / 28) % 3 == 1 -> PropKind.CRANE
                    else -> PropKind.SILO
                }
                props.add(
                    TrackProp(
                        kind = kind,
                        x = px,
                        y = sp.y - 0.5f,
                        z = pz,
                        yaw = yaw + side * 0.4f,
                        scale = 0.9f + ((i % 5) * 0.12f),
                        tintR = 0.30f + ((i % 3) * 0.05f),
                        tintG = 0.24f + ((i % 2) * 0.04f),
                        tintB = 0.20f
                    )
                )
            }

            // Overhead pipe arches in refinery & occasionally quarry
            if (trackId == "refineria" && i % 42 == 14) {
                props.add(TrackProp(PropKind.PIPE_ARCH, sp.x, sp.y, sp.z, yaw, halfW / 7.2f, 0.44f, 0.32f, 0.24f))
            }
        }

        // Build planar horizontal water zones in low muddy dips and scenic flooded shoulders
        val waterZones = ArrayList<WaterZone>()
        val usedIndices = ArrayList<Int>()
        val candidateMin = 12
        val candidateMax = sampleCount - 14
        val localMinima = ArrayList<Int>()
        for (i in candidateMin..candidateMax) {
            val y = samples[i].y
            var isMin = true
            val r = 10
            for (k in (i - r).coerceAtLeast(candidateMin)..(i + r).coerceAtMost(candidateMax)) {
                if (samples[k].y < y - 0.001f) {
                    isMin = false
                    break
                }
            }
            if (isMin && localMinima.none { kotlin.math.abs(it - i) < 34 }) {
                localMinima.add(i)
            }
        }
        val waterDepthBias = when (trackId) {
            "pantano" -> 0.16f
            "refineria" -> 0.15f
            else -> 0.13f
        }
        val murk = when (trackId) {
            "pantano" -> 0.72f
            "refineria" -> 0.56f
            else -> 0.62f
        }
        for (idx in localMinima.take(4)) {
            val sp = samples[idx]
            val yaw = atan2(sp.tx, -sp.tz)
            waterZones.add(
                WaterZone(
                    centerX = sp.x,
                    centerZ = sp.z,
                    waterY = sp.y + waterDepthBias,
                    yaw = yaw,
                    halfW = halfW * (if (trackId == "pantano") 1.95f else 1.55f),
                    halfL = if (trackId == "pantano") 24f else 19f,
                    murkiness = murk,
                    shoreStyle = 0f
                )
            )
            usedIndices.add(idx)
        }
        // Guarantee an inviting reflective puddle/crossing early in each track
        val earlyIdx = (sampleCount * 0.085f).toInt().coerceIn(10, sampleCount - 20)
        if (usedIndices.none { kotlin.math.abs(it - earlyIdx) < 22 }) {
            val sp = samples[earlyIdx]
            val yaw = atan2(sp.tx, -sp.tz)
            val laneShift = if (trackId == "cantera") halfW * 0.25f else 0f
            waterZones.add(
                WaterZone(
                    centerX = sp.x + sp.rx * laneShift,
                    centerZ = sp.z + sp.rz * laneShift,
                    waterY = sp.y + 0.10f,
                    yaw = yaw,
                    halfW = halfW * (if (trackId == "pantano") 1.85f else 1.45f),
                    halfL = if (trackId == "pantano") 20f else 15f,
                    murkiness = murk,
                    shoreStyle = 0f
                )
            )
        }
        // Scenic flooded basin flanking a muddy mid-section for wide sunset reflections
        val basinIdx = (sampleCount * 0.34f).toInt().coerceIn(20, sampleCount - 24)
        val bSp = samples[basinIdx]
        val bYaw = atan2(bSp.tx, -bSp.tz)
        waterZones.add(
            WaterZone(
                centerX = bSp.x + bSp.rx * (halfW * 1.45f),
                centerZ = bSp.z + bSp.rz * (halfW * 1.45f),
                waterY = bSp.y + 0.12f,
                yaw = bYaw,
                halfW = halfW * 1.6f,
                halfL = 22f,
                murkiness = (murk - 0.08f).coerceAtLeast(0.4f),
                shoreStyle = 0f
            )
        )

        val pad = 16f
        val minimap = ArrayList<Pair<Float, Float>>(sampleCount / 4 + 1)
        val rxMin = minX - pad
        val rxMax = maxX + pad
        val rzMin = minZ - pad
        val rzMax = maxZ + pad
        for (i in 0 until sampleCount step 4) {
            val sp = samples[i]
            val nx = ((sp.x - rxMin) / (rxMax - rxMin).coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
            val nz = ((sp.z - rzMin) / (rzMax - rzMin).coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
            minimap.add(nx to nz)
        }

        return when (trackId) {
            "pantano" -> TrackData(
                id = trackId, samples = samples, totalLength = length, props = props,
                fogR = 0.46f, fogG = 0.24f, fogB = 0.14f,
                skyTopR = 0.14f, skyTopG = 0.10f, skyTopB = 0.13f,
                skyHorizonR = 0.88f, skyHorizonG = 0.42f, skyHorizonB = 0.16f,
                sunDirX = 0.52f, sunDirY = 0.24f, sunDirZ = -0.82f,
                minimapNormalized = minimap, minX = rxMin, maxX = rxMax, minZ = rzMin, maxZ = rzMax,
                waterZones = waterZones
            )
            "refineria" -> TrackData(
                id = trackId, samples = samples, totalLength = length, props = props,
                fogR = 0.34f, fogG = 0.16f, fogB = 0.14f,
                skyTopR = 0.08f, skyTopG = 0.06f, skyTopB = 0.11f,
                skyHorizonR = 0.82f, skyHorizonG = 0.28f, skyHorizonB = 0.14f,
                sunDirX = -0.45f, sunDirY = 0.19f, sunDirZ = -0.87f,
                minimapNormalized = minimap, minX = rxMin, maxX = rxMax, minZ = rzMin, maxZ = rzMax,
                waterZones = waterZones
            )
            else -> TrackData(
                id = trackId, samples = samples, totalLength = length, props = props,
                fogR = 0.62f, fogG = 0.36f, fogB = 0.19f,
                skyTopR = 0.18f, skyTopG = 0.15f, skyTopB = 0.22f,
                skyHorizonR = 0.96f, skyHorizonG = 0.56f, skyHorizonB = 0.22f,
                sunDirX = 0.38f, sunDirY = 0.28f, sunDirZ = -0.88f,
                minimapNormalized = minimap, minX = rxMin, maxX = rxMax, minZ = rzMin, maxZ = rzMax,
                waterZones = waterZones
            )
        }
    }

    private fun smoothStartEnd(s: Float): Float {
        val a = (s / 0.12f).coerceIn(0f, 1f)
        val b = ((1f - s) / 0.10f).coerceIn(0f, 1f)
        return a * a * (3f - 2f * a) * b * b * (3f - 2f * b)
    }
}
