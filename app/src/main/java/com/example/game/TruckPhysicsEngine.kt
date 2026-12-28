package com.example.game

import com.example.data.CargoShape
import com.example.data.CargoSpec
import com.example.data.GameCatalog
import com.example.data.PlayerProfile
import com.example.data.TruckSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class CargoBodyState { ON_BED, FALLING, LOST }

class CargoBody(
    val id: Int,
    val shape: CargoShape,
    val mass: Float,
    val value: Long,
    val halfW: Float,
    val halfH: Float,
    val halfL: Float,
    val colorR: Float,
    val colorG: Float,
    val colorB: Float,
    // Local coordinates on truck bed (x=right, y=up from bed floor, z=rearward)
    var localX: Float,
    var localY: Float,
    var localZ: Float,
    var localVx: Float = 0f,
    var localVy: Float = 0f,
    var localVz: Float = 0f,
    var localRoll: Float = 0f,
    var localPitch: Float = 0f,
    // World coordinates (computed every step for rendering & free flight)
    var worldX: Float = 0f,
    var worldY: Float = 0f,
    var worldZ: Float = 0f,
    var worldVx: Float = 0f,
    var worldVy: Float = 0f,
    var worldVz: Float = 0f,
    var worldRoll: Float = 0f,
    var worldPitch: Float = 0f,
    var worldYaw: Float = 0f,
    var spinX: Float = 0f,
    var spinZ: Float = 0f,
    var state: CargoBodyState = CargoBodyState.ON_BED
)

class Particle3D(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var size: Float = 0.3f,
    var life: Float = 0f,
    var maxLife: Float = 1f,
    var r: Float = 0.4f,
    var g: Float = 0.25f,
    var b: Float = 0.14f,
    var alpha: Float = 0.8f,
    var kind: Int = 0, // 0=mud clod, 1=diesel smoke, 2=tire dust plume, 3=water steam, 4=industrial silo smoke
    var rot: Float = 0f,
    var vRot: Float = 0f,
    var seed: Float = 0f
)

class TireTrackSeg(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var yaw: Float = 0f,
    var width: Float = 0.52f,
    var length: Float = 1.45f,
    var life: Float = 0f,
    var maxLife: Float = 9.0f,
    var isWet: Boolean = false
)

class WaterRipple(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var maxRadius: Float = 3.2f,
    var life: Float = 0f,
    var maxLife: Float = 1.6f
)

class WeatherParticle(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var size: Float = 0.2f,
    var alpha: Float = 0.5f,
    var phase: Float = 0f
)

class LensDroplet(
    var active: Boolean = false,
    var x: Float = 0.5f,
    var y: Float = 0.5f,
    var radius: Float = 0.03f,
    var alpha: Float = 0f,
    var speedY: Float = 0.05f,
    var life: Float = 0f,
    var maxLife: Float = 2.4f
)

class TruckEntity(
    val id: Int,
    val isPlayer: Boolean,
    val spec: TruckSpec,
    val cargoSpec: CargoSpec,
    val aiSkill: Float = 0.9f,
    val aiLaneOffset: Float = 0f,
    val powerMult: Float = 1f,
    val maxSpeedMult: Float = 1f,
    val gripMult: Float = 1f,
    val stabilityMult: Float = 1f,
    val brakeMult: Float = 1f,
    val comDrop: Float = 0f,
    val cargoFriction: Float = 0.62f,
    val railHeight: Float = 0.42f,
    val insurancePenaltyRate: Float = 1f
) {
    // World state
    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var yaw: Float = 0f      // 0 = looking along -Z
    var pitch: Float = 0f    // positive = nose up
    var roll: Float = 0f     // positive = tilt right
    var yawRate: Float = 0f
    var pitchRate: Float = 0f
    var rollRate: Float = 0f

    var steerAngle: Float = 0f
    var wheelSpin: Float = 0f
    val wheelCompression = FloatArray(6)

    // Acceleration tracking for realistic cargo inertia
    var lastLocalAx: Float = 0f
    var lastLocalAz: Float = 0f
    var lastVerticalJolt: Float = 0f

    var speed: Float = 0f
    var rpm: Float = 0.2f
    var gear: Int = 1
    var isBraking: Boolean = false
    var mudFactor: Float = 0f
    var dirtLevel: Float = 0.22f
    @Volatile var wetness: Float = 0f
    var inWater: Boolean = false
    var trackEmitAccum: Float = 0f
    var rippleEmitAccum: Float = 0f
    var progress: Float = 0f
    var trackHintIndex: Int = 0
    var finished: Boolean = false
    var finishTimeMs: Long = 0L

    var isFlipped: Boolean = false
    var flippedTimer: Float = 0f
    var rolloverCount: Int = 0
    var wasFlippedPreviously: Boolean = false
    var totalLossPenalty: Long = 0L
    var cargoBodies: MutableList<CargoBody> = mutableListOf()

    fun remainingCargoCount(): Int = cargoBodies.count { it.state == CargoBodyState.ON_BED }

    fun bedFloorLocalY(): Float = 0.92f
    fun bedCenterLocalZ(): Float = 1.48f

    fun initCargo() {
        cargoBodies.clear()
        val count = cargoSpec.itemCount
        val cols = if (count >= 6) 3 else 2
        val rows = (count + cols - 1) / cols
        val cellW = (spec.bedWidth - 0.34f) / cols
        val cellL = (spec.bedLength - 0.45f) / rows

        for (i in 0 until count) {
            val col = i % cols
            val row = i / cols
            val lx = -((cols - 1) * 0.5f) * cellW + col * cellW
            val lz = bedCenterLocalZ() - ((rows - 1) * 0.5f) * cellL + row * cellL
            val (hw, hh, hl) = when (cargoSpec.shape) {
                CargoShape.LOG -> Triple(0.24f, 0.24f, 0.68f)
                CargoShape.BARREL -> Triple(0.27f, 0.34f, 0.27f)
                CargoShape.CRATE -> Triple(0.40f, 0.36f, 0.52f)
                CargoShape.MACHINERY -> Triple(0.44f, 0.40f, 0.58f)
            }
            val ly = bedFloorLocalY() + hh + (if (i >= cols && cargoSpec.shape == CargoShape.LOG) 0.04f else 0f)
            cargoBodies.add(
                CargoBody(
                    id = i,
                    shape = cargoSpec.shape,
                    mass = cargoSpec.unitMass,
                    value = cargoSpec.unitValue,
                    halfW = hw,
                    halfH = hh,
                    halfL = hl,
                    colorR = cargoSpec.colorR * (0.9f + (i % 3) * 0.06f),
                    colorG = cargoSpec.colorG * (0.9f + (i % 2) * 0.07f),
                    colorB = cargoSpec.colorB,
                    localX = lx,
                    localY = ly,
                    localZ = lz
                )
            )
        }
        syncCargoWorldTransforms()
    }

    fun syncCargoWorldTransforms() {
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cr = cos(roll)
        val sr = sin(roll)
        val cp = cos(pitch)
        val sp = sin(pitch)

        for (c in cargoBodies) {
            if (c.state != CargoBodyState.ON_BED) continue
            // Rotate local (x, y, z) by roll (Z), pitch (X), yaw (Y)
            // Roll around Z
            val rx1 = c.localX * cr + c.localY * sr
            val ry1 = -c.localX * sr + c.localY * cr
            val rz1 = c.localZ
            // Pitch around X (positive pitch = nose at -Z goes up)
            val rx2 = rx1
            val ry2 = ry1 * cp - rz1 * sp
            val rz2 = ry1 * sp + rz1 * cp
            // Yaw around Y (yaw=0 faces -Z, positive yaw turns right? Let's match +X = right, fwd = (sin yaw, -cos yaw))
            c.worldX = x + rx2 * cy + rz2 * (-sy)
            c.worldY = y + ry2
            c.worldZ = z + rx2 * sy + rz2 * cy
            c.worldYaw = yaw
            c.worldRoll = roll + c.localRoll
            c.worldPitch = pitch + c.localPitch
        }
    }
}

class TruckPhysicsEngine(
    private val audio: AudioFeedback,
    private val onHudUpdate: (GameHudSnapshot) -> Unit
) {
    val input = TruckInput()
    val particles = Array(240) { Particle3D() }
    val tireTracks = Array(160) { TireTrackSeg() }
    val waterRipples = Array(48) { WaterRipple() }
    val weatherParticles = Array(96) { WeatherParticle() }
    val lensDroplets = Array(6) { LensDroplet() }
    private var particleCursor = 0
    private var trackCursor = 0
    private var rippleCursor = 0
    private var dropCursor = 0
    private var smokeEmitAccum = 0f
    private var weatherInitialized = false
    private val rng = Random(1337)
    @Volatile var speedNorm: Float = 0f
    @Volatile var cameraShakeNorm: Float = 0f

    var track: TrackData = TrackBuilder.build("cantera")
        private set
    val trucks: MutableList<TruckEntity> = mutableListOf()
    val playerTruck: TruckEntity? get() = trucks.firstOrNull { it.isPlayer }

    @Volatile var isGarageMode: Boolean = true
    @Volatile var isRacing: Boolean = false
    @Volatile var isPaused: Boolean = false
    @Volatile var countdownTimer: Float = 0f
    private var lastCountdownInt = -1
    @Volatile var elapsedMs: Long = 0L
    @Volatile var cameraShake: Float = 0f

    // Smoothed camera pose (updated in physics thread, read in GL render thread)
    @Volatile var camX = 0f
    @Volatile var camY = 4f
    @Volatile var camZ = 10f
    @Volatile var camLookX = 0f
    @Volatile var camLookY = 1.2f
    @Volatile var camLookZ = 0f
    @Volatile var garageOrbitAngle = 0.65f

    private var accumulator = 0f
    private var hudPushTimer = 0f
    private var alertCounter = 0
    private var latestLossAlert: CargoLossAlert? = null
    private var finishResult: RaceFinishResult? = null
    private var activeProfile: PlayerProfile = PlayerProfile()
    private var activeTrackId: String = "cantera"

    fun setupGarageShowcase(profile: PlayerProfile) {
        activeProfile = profile
        isGarageMode = true
        isRacing = false
        isPaused = false
        finishResult = null
        latestLossAlert = null
        track = TrackBuilder.build("cantera")
        trucks.clear()
        val pTruck = buildPlayerTruck(profile)
        pTruck.x = 0f
        pTruck.y = 0f
        pTruck.z = 0f
        pTruck.yaw = 0.45f
        pTruck.initCargo()
        trucks.add(pTruck)
        camX = 6.2f
        camY = 2.7f
        camZ = 6.8f
        camLookX = 0f
        camLookY = 1.3f
        camLookZ = 0f
        speedNorm = 0f
        cameraShakeNorm = 0f
        for (p in particles) p.active = false
        for (tt in tireTracks) tt.active = false
        for (wr in waterRipples) wr.active = false
        for (ld in lensDroplets) ld.active = false
        smokeEmitAccum = 0f
        weatherInitialized = false
        seedGarageAmbientSmoke()
        audio.updateEngine(0.18f, false, 0f)
    }

    fun startRace(profile: PlayerProfile, trackId: String) {
        activeProfile = profile
        activeTrackId = trackId
        track = TrackBuilder.build(trackId)
        isGarageMode = false
        isRacing = true
        isPaused = false
        countdownTimer = 3.2f
        lastCountdownInt = 4
        elapsedMs = 0L
        finishResult = null
        latestLossAlert = null
        cameraShake = 0f
        cameraShakeNorm = 0f
        speedNorm = 0f
        for (p in particles) p.active = false
        for (tt in tireTracks) tt.active = false
        for (wr in waterRipples) wr.active = false
        for (ld in lensDroplets) ld.active = false
        smokeEmitAccum = 0f
        weatherInitialized = false

        trucks.clear()
        val startSample = track.sampleAtIndex(4)
        val gridOffsets = listOf(
            Pair(-2.8f, 0f),     // Player front-left
            Pair(2.8f, -1.5f),   // AI 1 front-right
            Pair(-2.8f, -6.5f),  // AI 2 back-left
            Pair(2.8f, -8.0f)    // AI 3 back-right
        )

        val pTruck = buildPlayerTruck(profile)
        placeOnGrid(pTruck, startSample, gridOffsets[0].first, gridOffsets[0].second)
        pTruck.initCargo()
        trucks.add(pTruck)

        val aiSpecs = listOf(
            Triple(GameCatalog.trucks[0], GameCatalog.cargos[0], 0.90f),
            Triple(GameCatalog.trucks[1], GameCatalog.cargos[1], 0.98f),
            Triple(GameCatalog.trucks[2], GameCatalog.cargos[0], 1.05f)
        )
        for (idx in aiSpecs.indices) {
            val (sp, cargoSp, skill) = aiSpecs[idx]
            val ai = TruckEntity(
                id = idx + 1,
                isPlayer = false,
                spec = sp,
                cargoSpec = cargoSp,
                aiSkill = skill + (if (trackId == "refineria") 0.06f else if (trackId == "pantano") 0.03f else 0f),
                aiLaneOffset = if (idx % 2 == 0) -2.6f else 2.6f,
                powerMult = 0.96f + idx * 0.07f,
                maxSpeedMult = 0.94f + idx * 0.06f,
                gripMult = 1.05f + idx * 0.05f,
                stabilityMult = 1.15f,
                brakeMult = 1.05f,
                comDrop = 0.08f,
                cargoFriction = 0.72f,
                railHeight = 0.56f,
                insurancePenaltyRate = 0.8f
            )
            placeOnGrid(ai, startSample, gridOffsets[idx + 1].first, gridOffsets[idx + 1].second)
            ai.initCargo()
            trucks.add(ai)
        }

        // Snap camera directly behind player
        val fwdX = sin(pTruck.yaw)
        val fwdZ = -cos(pTruck.yaw)
        camX = pTruck.x - fwdX * 10.2f
        camY = pTruck.y + 4.3f
        camZ = pTruck.z - fwdZ * 10.2f
        camLookX = pTruck.x + fwdX * 5.0f
        camLookY = pTruck.y + 1.6f
        camLookZ = pTruck.z + fwdZ * 5.0f
        pushHudSnapshot()
    }

    private fun buildPlayerTruck(profile: PlayerProfile): TruckEntity {
        val spec = GameCatalog.truckById(profile.equippedTruckId)
        val cargo = GameCatalog.cargoById(profile.equippedCargoId)
        return TruckEntity(
            id = 0,
            isPlayer = true,
            spec = spec,
            cargoSpec = cargo,
            powerMult = 1f + (profile.engineLevel - 1L) * 0.14f,
            maxSpeedMult = 1f + (profile.engineLevel - 1L) * 0.09f,
            gripMult = 1f + (profile.tiresLevel - 1L) * 0.13f,
            stabilityMult = 1f + (profile.suspensionLevel - 1L) * 0.18f,
            brakeMult = 1f + (profile.brakesLevel - 1L) * 0.16f,
            comDrop = (profile.chassisLevel - 1L) * 0.065f,
            cargoFriction = cargo.baseFriction + (profile.strapsLevel - 1L) * 0.16f,
            railHeight = 0.34f + (profile.railsLevel - 1L) * 0.14f,
            insurancePenaltyRate = GameCatalog.penaltyRateForInsurance(profile.insuranceLevel)
        )
    }

    private fun placeOnGrid(t: TruckEntity, start: TrackSample, lat: Float, fwdOff: Float) {
        t.x = start.x + start.rx * lat + start.tx * fwdOff
        t.z = start.z + start.rz * lat + start.tz * fwdOff
        val g = track.queryGround(t.x, t.z, start.index)
        t.y = g.groundY + 0.04f
        t.yaw = atan2(start.tx, -start.tz)
        t.trackHintIndex = start.index
    }

    fun recoverPlayerTruck() {
        val p = playerTruck ?: return
        val g = track.queryGround(p.x, p.z, p.trackHintIndex)
        p.x = g.sample.x + g.sample.rx * (g.lateralOffset * 0.35f)
        p.z = g.sample.z + g.sample.rz * (g.lateralOffset * 0.35f)
        p.y = g.sample.y + 0.85f
        p.vx = 0f; p.vy = 0f; p.vz = 0f
        p.yaw = atan2(g.sample.tx, -g.sample.tz)
        p.roll = 0f; p.pitch = 0f
        p.rollRate = 0f; p.pitchRate = 0f; p.yawRate = 0f
        p.isFlipped = false
        p.flippedTimer = 0f
        // Slight time penalty on upright recovery
        elapsedMs += 1500L
        audio.playImpact(0.55f)
        pushHudSnapshot()
    }

    fun togglePause() {
        isPaused = !isPaused
        pushHudSnapshot()
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0f, 0.05f)
        if (isGarageMode) {
            garageOrbitAngle += dt * 0.28f
            val p = playerTruck
            if (p != null) {
                val r = 7.4f
                camX = sin(garageOrbitAngle) * r
                camZ = cos(garageOrbitAngle) * r
                camY = 2.65f + sin(garageOrbitAngle * 0.7f) * 0.25f
                camLookX = 0f
                camLookY = 1.25f
                camLookZ = 0f
                p.wheelSpin = 0f
                if (rng.nextFloat() < dt * 7.5f) {
                    spawnExhaust(p, 0.45f)
                }
            }
            emitAmbientSiloSmoke(dt)
            updateParticles(dt)
            updateWeather(dt)
            updateLensDroplets(dt)
            return
        }

        if (!isRacing || isPaused) {
            audio.updateEngine(0.15f, false, 0f)
            return
        }

        val fixedDt = 1f / 120f
        accumulator += dt
        var substeps = 0
        while (accumulator >= fixedDt && substeps < 6) {
            fixedStep(fixedDt)
            accumulator -= fixedDt
            substeps++
        }

        updateCamera(dt)
        updateWeather(dt)
        updateLensDroplets(dt)
        hudPushTimer += dt
        if (hudPushTimer >= 0.035f) {
            hudPushTimer = 0f
            pushHudSnapshot()
        }
    }

    private fun fixedStep(dt: Float) {
        if (countdownTimer > 0f) {
            countdownTimer -= dt
            val countInt = kotlin.math.ceil(countdownTimer).toInt().coerceAtLeast(0)
            if (countInt in 1..3 && countInt != lastCountdownInt) {
                lastCountdownInt = countInt
                audio.playCountdownBeep(false)
            } else if (countdownTimer <= 0f && lastCountdownInt != 0) {
                lastCountdownInt = 0
                audio.playCountdownBeep(true)
            }
            // Idle exhaust smoke during countdown
            for (t in trucks) {
                if (rng.nextFloat() < dt * 6f) spawnExhaust(t, 0.5f)
                t.syncCargoWorldTransforms()
            }
            emitAmbientSiloSmoke(dt)
            updateParticles(dt)
            return
        }

        if (finishResult == null) {
            elapsedMs += (dt * 1000f).toLong()
        }

        for (t in trucks) {
            val (throttle, brake, steerCmd) = if (t.isPlayer && !t.finished) {
                Triple(input.throttle, input.brake, input.steer)
            } else if (!t.finished) {
                computeAiControls(t)
            } else {
                Triple(0f, 0.8f, 0f)
            }
            stepTruck(t, throttle, brake, steerCmd, dt)
        }

        resolveTruckCollisions()
        emitAmbientSiloSmoke(dt)
        updateParticles(dt)
        updateVfxPools(dt)

        val p = playerTruck
        if (p != null) {
            audio.updateEngine(p.rpm, finishResult == null, p.mudFactor)
            if (p.progress >= 0.985f && !p.finished) {
                p.finished = true
                p.finishTimeMs = elapsedMs
                finishResult = computeFinishResult(p)
                audio.playFinish()
                pushHudSnapshot()
            }
        }
    }

    private fun computeAiControls(ai: TruckEntity): Triple<Float, Float, Float> {
        val sp = track.sampleAtIndex(ai.trackHintIndex)
        val lookIdx = (ai.trackHintIndex + 10).coerceAtMost(track.samples.lastIndex)
        val targetSp = track.sampleAtIndex(lookIdx)
        val tx = targetSp.x + targetSp.rx * ai.aiLaneOffset
        val tz = targetSp.z + targetSp.rz * ai.aiLaneOffset

        val dx = tx - ai.x
        val dz = tz - ai.z
        val desiredYaw = atan2(dx, -dz)
        val angleDiff = wrapAngle(desiredYaw - ai.yaw)
        val steer = (angleDiff * 2.1f).coerceIn(-1f, 1f)

        val upcomingCurve = abs(targetSp.curvature) + abs(sp.curvature)
        val targetSpeed = (ai.spec.baseMaxSpeed * ai.aiSkill * ai.maxSpeedMult *
            (1f - upcomingCurve * 16f).coerceIn(0.45f, 1f) *
            (1f - ai.mudFactor * 0.25f))

        return if (ai.isFlipped) {
            ai.flippedTimer += 1f / 120f
            if (ai.flippedTimer > 1.8f) {
                ai.roll = 0f; ai.rollRate = 0f; ai.isFlipped = false; ai.flippedTimer = 0f
                ai.y += 0.7f
            }
            Triple(0f, 0f, 0f)
        } else if (ai.speed > targetSpeed + 2f) {
            Triple(0f, 0.7f, steer)
        } else if (ai.speed < targetSpeed) {
            Triple(0.95f, 0f, steer)
        } else {
            Triple(0.45f, 0f, steer)
        }
    }

    private fun stepTruck(t: TruckEntity, throttle: Float, brake: Float, steerCmd: Float, dt: Float) {
        val g = track.queryGround(t.x, t.z, t.trackHintIndex)
        t.trackHintIndex = g.sample.index
        t.mudFactor = g.mudFactor
        val waterY = queryWaterHeight(t.x, t.z)
        t.inWater = waterY != null && t.y <= waterY + 0.55f
        if (t.inWater) {
            t.wetness = (t.wetness + dt * 2.8f).coerceAtMost(1.0f)
            if (t.speed > 1.8f) {
                t.dirtLevel = (t.dirtLevel - dt * 0.08f).coerceAtLeast(0.12f)
            }
            if (t.isPlayer && t.speed > 4.5f && rng.nextFloat() < dt * 4.5f) {
                spawnLensDroplet(isMuddy = g.mudFactor > 0.4f)
            }
        } else if (g.mudFactor > 0.42f && t.speed > 2.5f) {
            t.wetness = (t.wetness + dt * 0.25f).coerceAtMost(0.55f)
        } else {
            t.wetness = (t.wetness - dt * 0.085f).coerceAtLeast(0f)
        }
        if (g.mudFactor > 0.15f && t.speed > 1.5f) {
            t.dirtLevel = (t.dirtLevel + dt * g.mudFactor * (t.speed / 14f) * 0.14f).coerceAtMost(1.0f)
        }
        t.progress = maxOf(t.progress, g.progress)
        t.isBraking = brake > 0.1f

        val prevVx = t.vx
        val prevVz = t.vz
        val prevVy = t.vy

        // Smooth steering limited slightly at high speed
        val speedFactor = (1f - t.speed / 48f).coerceIn(0.48f, 1f)
        val targetSteer = steerCmd * 0.56f * speedFactor
        t.steerAngle += (targetSteer - t.steerAngle) * (dt * 7.5f).coerceAtMost(1f)

        val fwdX = sin(t.yaw)
        val fwdZ = -cos(t.yaw)
        val rightX = cos(t.yaw)
        val rightZ = sin(t.yaw)

        val vFwd = t.vx * fwdX + t.vz * fwdZ
        val vRight = t.vx * rightX + t.vz * rightZ
        t.speed = abs(vFwd)

        // Height/suspension contact
        val targetGroundY = g.groundY
        val heightErr = targetGroundY - t.y
        val onGround = heightErr > -0.45f

        if (onGround) {
            val springK = 56f * t.stabilityMult
            val damper = 10.5f * t.stabilityMult
            val vertAccel = heightErr * springK - t.vy * damper
            t.vy += (vertAccel - 9.81f * 0.25f) * dt
            if (t.y < targetGroundY - 0.18f) {
                t.y = targetGroundY - 0.18f
                if (t.vy < -2f) {
                    if (t.isPlayer) {
                        cameraShake = maxOf(cameraShake, (-t.vy * 0.08f).coerceAtMost(0.45f))
                        audio.playImpact((-t.vy * 0.12f).coerceIn(0.2f, 0.85f))
                    }
                    t.vy = -t.vy * 0.15f
                } else {
                    t.vy = maxOf(0f, t.vy)
                }
            }
        } else {
            t.vy -= 14.5f * dt
        }

        // Mud & surface grip modifiers
        val mudDrag = 1f + g.mudFactor * 2.2f
        val grip = t.spec.baseGrip * t.gripMult * (1f - g.mudFactor * 0.42f) * (if (t.isFlipped) 0.15f else 1f)
        val maxSpeed = t.spec.baseMaxSpeed * t.maxSpeedMult * (1f - g.mudFactor * 0.28f)

        // Drive & braking forces
        var accelFwd = 0f
        if (onGround && !t.isFlipped) {
            val remainingCargoMass = t.cargoBodies.count { it.state == CargoBodyState.ON_BED } * t.cargoSpec.unitMass
            val totalMass = t.spec.baseMass + remainingCargoMass
            val massRatio = 3800f / totalMass.coerceAtLeast(2000f)

            if (throttle > 0.02f) {
                val torqueCurve = (1f - (vFwd / maxSpeed).coerceIn(0f, 1.05f)) * 1.15f + 0.18f
                accelFwd += throttle * 13.8f * t.spec.basePower * t.powerMult * torqueCurve * massRatio
            }
            if (brake > 0.02f) {
                if (vFwd > 1.2f) {
                    accelFwd -= brake * 16.5f * t.brakeMult * grip.coerceAtLeast(0.7f)
                } else {
                    // Reverse gear
                    accelFwd -= brake * 6.5f * t.powerMult * (1f - (-vFwd / 9f).coerceIn(0f, 1f))
                }
            }
        }

        // Rolling resistance + aerodynamic + mud drag
        accelFwd -= vFwd * (0.28f * mudDrag + 0.011f * abs(vFwd))

        // Lateral tire grip (resists sideways slide, lower in mud)
        val latFriction = if (onGround) 6.6f * grip else 0.15f
        val accelRight = -vRight * latFriction

        // Apply accelerations in world space
        val newVFwd = (vFwd + accelFwd * dt).coerceIn(-9f, maxSpeed * 1.08f)
        val newVRight = vRight + accelRight * dt

        // Steering yaw response
        val turnAuthority = (vFwd / 6.5f).coerceIn(-1f, 1f) * (if (vFwd >= -0.2f) 1f else -1f)
        val targetYawRate = t.steerAngle * 1.85f * turnAuthority * grip.coerceIn(0.65f, 1.25f)
        if (onGround && !t.isFlipped) {
            t.yawRate += (targetYawRate - t.yawRate) * (dt * 7f).coerceAtMost(1f)
        } else {
            t.yawRate *= (1f - dt * 1.8f)
        }
        t.yaw = wrapAngle(t.yaw + t.yawRate * dt)

        t.vx = fwdX * newVFwd + rightX * newVRight
        t.vz = fwdZ * newVFwd + rightZ * newVRight

        t.x += t.vx * dt
        t.y += t.vy * dt
        t.z += t.vz * dt

        // Soft outer embankment containment so nobody falls out of the world
        val maxLat = g.sample.halfWidth + 5.8f
        if (abs(g.lateralOffset) > maxLat) {
            val pushSign = if (g.lateralOffset > 0f) -1f else 1f
            val push = abs(g.lateralOffset) - maxLat
            t.x += g.sample.rx * pushSign * push * 0.7f
            t.z += g.sample.rz * pushSign * push * 0.7f
            val vn = t.vx * g.sample.rx + t.vz * g.sample.rz
            if (vn * pushSign < 0f) {
                t.vx -= g.sample.rx * vn * 1.25f
                t.vz -= g.sample.rz * vn * 1.25f
                t.rollRate += pushSign * 0.7f
                if (t.isPlayer && abs(vn) > 3f) {
                    cameraShake = maxOf(cameraShake, 0.35f)
                    audio.playImpact(0.6f)
                }
            }
        }

        // Compute truck-local linear accelerations (for realistic cargo inertia & rollover torque!)
        val worldAx = (t.vx - prevVx) / dt
        val worldAz = (t.vz - prevVz) / dt
        val worldAy = (t.vy - prevVy) / dt
        t.lastLocalAx = worldAx * rightX + worldAz * rightZ
        t.lastLocalAz = -(worldAx * fwdX + worldAz * fwdZ) // positive = rearward inertia
        t.lastVerticalJolt = worldAy

        // Cargo center-of-mass shift increases rollover torque realistically!
        var cargoMassSum = 0f
        var cargoComX = 0f
        for (c in t.cargoBodies) {
            if (c.state == CargoBodyState.ON_BED) {
                cargoMassSum += c.mass
                cargoComX += c.localX * c.mass
            }
        }
        val avgCargoX = if (cargoMassSum > 1f) cargoComX / cargoMassSum else 0f

        // Surface slope target pitch & roll
        val slopeFwd = -(g.normalX * fwdX + g.normalZ * fwdZ)
        val slopeRight = g.normalX * rightX + g.normalZ * rightZ
        val groundPitchTarget = atan2(slopeFwd, g.normalY).coerceIn(-0.48f, 0.48f)
        val groundRollTarget = atan2(-slopeRight, g.normalY).coerceIn(-0.6f, 0.6f)

        // Realistic ROLL physics (centrifugal force + cargo shift + bump asymmetry -> rollover!)
        val comHeight = (1.36f - t.comDrop + (cargoMassSum / 6000f) * 0.38f).coerceAtLeast(0.75f)
        val centrifugalTorque = (t.lastLocalAx + t.yawRate * vFwd * 0.65f) * comHeight * 0.24f
        val cargoBiasTorque = avgCargoX * 1.4f
        val bumpRollTorque = sin(g.sample.dist * 0.9f + t.id) * g.sample.bumpAmp * 3.8f * (t.speed / 16f).coerceIn(0f, 1.3f)

        val antiRollK = 14.5f * t.spec.baseStability * t.stabilityMult
        val antiRollDamp = 4.6f * t.spec.baseStability * t.stabilityMult

        if (abs(t.roll) < 1.08f) {
            // Upright or leaning heavily
            val restoreTorque = (groundRollTarget - t.roll) * antiRollK
            t.rollRate += (restoreTorque + centrifugalTorque + cargoBiasTorque + bumpRollTorque - t.rollRate * antiRollDamp) * dt
            t.isFlipped = false
        } else {
            // Past tipping point (~62°): gravity pulls truck onto its side (~90°)!
            val sideTarget = if (t.roll > 0f) 1.54f else -1.54f
            t.rollRate += ((sideTarget - t.roll) * 16f - t.rollRate * 3.2f) * dt
            t.isFlipped = true
            t.vx *= (1f - dt * 1.8f)
            t.vz *= (1f - dt * 1.8f)
            if (!t.wasFlippedPreviously) {
                t.rolloverCount++
                t.wasFlippedPreviously = true
                if (t.isPlayer) {
                    cameraShake = 0.65f
                    audio.playRollover()
                }
            }
        }
        if (abs(t.roll) < 0.7f) t.wasFlippedPreviously = false
        t.roll = (t.roll + t.rollRate * dt).coerceIn(-1.72f, 1.72f)

        // Pitch physics (squat under acceleration, dive under braking)
        val accelPitchTorque = t.lastLocalAz * 0.015f / t.stabilityMult
        t.pitchRate += ((groundPitchTarget - t.pitch) * 15f + accelPitchTorque - t.pitchRate * 5.2f) * dt
        t.pitch = (t.pitch + t.pitchRate * dt).coerceIn(-0.48f, 0.48f)

        // Wheel spin, compression, gear & RPM
        t.wheelSpin += (vFwd / 0.56f) * dt
        for (w in 0 until 6) {
            val sideSign = if (w % 2 == 0) -1f else 1f
            val frontSign = if (w < 2) -1f else 1f
            val visualBounce = sin(t.wheelSpin * 2f + w) * g.sample.bumpAmp * 0.45f
            t.wheelCompression[w] = (heightErr * 0.6f + t.roll * sideSign * 0.25f + t.pitch * frontSign * 0.16f + visualBounce)
                .coerceIn(-0.24f, 0.26f)
        }

        val speedRatio = (t.speed / maxSpeed.coerceAtLeast(1f)).coerceIn(0f, 1f)
        t.gear = (1 + (speedRatio * 4.2f).toInt()).coerceIn(1, 5)
        val gearBase = (t.gear - 1) / 5f
        val localRpm = ((speedRatio - gearBase) * 4.8f + throttle * 0.25f).coerceIn(0.18f, 1.0f)
        t.rpm += (localRpm - t.rpm) * (dt * 6f).coerceAtMost(1f)

        // Update independent cargo bodies on bed & falling!
        stepCargoBodies(t, dt)

        // Particles: mud spray, tire dust/water steam & dual-stack volumetric diesel exhaust
        if (onGround && t.speed > 4f && rng.nextFloat() < dt * (8f + t.mudFactor * 26f)) {
            spawnMudSpray(t)
        }
        if (onGround && t.speed > 4.2f && rng.nextFloat() < dt * (6f + (t.speed / 12f).coerceAtMost(1.8f) * 8f)) {
            spawnTireSmoke(t, isWater = t.inWater)
        }
        if (rng.nextFloat() < dt * (7f + throttle * 14f)) {
            spawnExhaust(t, throttle)
        }

        // Persistent tire tracks behind rear wheels on dirt/mud
        if (onGround && t.speed > 2.8f) {
            t.trackEmitAccum += t.speed * dt
            if (t.trackEmitAccum >= 1.15f) {
                t.trackEmitAccum = 0f
                val rx = cos(t.yaw); val rz = sin(t.yaw)
                val fx = sin(t.yaw); val fz = -cos(t.yaw)
                val wetTrack = t.wetness > 0.25f || t.mudFactor > 0.30f
                for (side in floatArrayOf(-0.98f, 0.98f)) {
                    spawnTireTrack(
                        t.x + rx * side - fx * 1.45f,
                        g.groundY + 0.055f,
                        t.z + rz * side - fz * 1.45f,
                        t.yaw,
                        wetTrack
                    )
                }
            }
        }
        // Expanding water ripples when crossing water zones
        if (t.inWater && waterY != null) {
            t.rippleEmitAccum += dt * (1.8f + t.speed * 0.35f)
            if (t.rippleEmitAccum >= 1.0f) {
                t.rippleEmitAccum = 0f
                spawnWaterRipple(t.x, waterY + 0.025f, t.z, 2.8f + (t.speed * 0.12f).coerceAtMost(2.8f))
            }
        }
    }

    private fun stepCargoBodies(t: TruckEntity, dt: Float) {
        val bedHalfW = t.spec.bedWidth * 0.5f - 0.12f
        val bedHalfL = t.spec.bedLength * 0.5f - 0.12f
        val bedCenterZ = t.bedCenterLocalZ()
        val floorY = t.bedFloorLocalY()
        val grav = 9.81f
        val sinRoll = sin(t.roll)
        val sinPitch = sin(t.pitch)

        for (c in t.cargoBodies) {
            if (c.state == CargoBodyState.LOST) continue

            if (c.state == CargoBodyState.ON_BED) {
                // Driving force in bed coordinates = inertial force + gravity tilt component
                val fx = -t.lastLocalAx * 0.52f + sinRoll * grav * 1.35f
                val fz = t.lastLocalAz * 0.42f + sinPitch * grav * 1.15f
                val joltUp = (-t.lastVerticalJolt * 0.35f).coerceAtLeast(0f)

                val mu = t.cargoFriction * (if (c.shape == CargoShape.BARREL) 0.85f else 1f)
                val frictionAccel = mu * grav * (1f - (joltUp / 14f).coerceIn(0f, 0.72f))

                // Apply friction threshold
                val forceMag = hypot(fx, fz)
                if (forceMag > frictionAccel) {
                    val slipRatio = (forceMag - frictionAccel) / forceMag.coerceAtLeast(1e-3f)
                    c.localVx += fx * slipRatio * dt
                    c.localVz += fz * slipRatio * dt
                } else {
                    c.localVx *= (1f - dt * 8f).coerceAtLeast(0f)
                    c.localVz *= (1f - dt * 8f).coerceAtLeast(0f)
                }

                // Vertical bounce on bed bumps
                if (joltUp > 3.2f && c.localY <= floorY + c.halfH + 0.03f) {
                    c.localVy += (joltUp - 2.6f) * 0.55f
                }
                c.localVy -= grav * dt
                c.localY += c.localVy * dt
                if (c.localY < floorY + c.halfH) {
                    c.localY = floorY + c.halfH
                    c.localVy = if (c.localVy < -1.5f) -c.localVy * 0.22f else 0f
                }

                c.localX += c.localVx * dt
                c.localZ += c.localVz * dt
                c.localRoll = (c.localVx * 0.14f).coerceIn(-0.35f, 0.35f)
                c.localPitch = (c.localVz * 0.10f).coerceIn(-0.28f, 0.28f)

                val speedX = abs(c.localVx)
                val speedZ = abs(c.localVz)
                val heightAboveFloor = c.localY - (floorY + c.halfH)

                val outLeft = c.localX < -bedHalfW
                val outRight = c.localX > bedHalfW
                val outBack = c.localZ > bedCenterZ + bedHalfL
                val outFront = c.localZ < bedCenterZ - bedHalfL

                // Can cargo vault over the rail? Higher railsLevel protects cargo!
                val railSpillFactor = (t.railHeight / 0.45f)
                val spillsSide = (outLeft || outRight) && (
                    abs(t.roll) > (0.58f + railSpillFactor * 0.24f) ||
                        speedX > (1.8f + railSpillFactor * 1.4f) ||
                        heightAboveFloor > t.railHeight * 0.6f
                    )
                val spillsRear = outBack && (
                    t.pitch < -(0.28f + railSpillFactor * 0.14f) ||
                        speedZ > (2.1f + railSpillFactor * 1.5f) ||
                        heightAboveFloor > t.railHeight * 0.65f
                    )

                if (spillsSide || spillsRear || t.isFlipped) {
                    // Detach into world free-flight!
                    t.syncCargoWorldTransforms()
                    c.state = CargoBodyState.FALLING
                    val cy = cos(t.yaw)
                    val sy = sin(t.yaw)
                    val kickX = (if (outLeft) -2.2f else if (outRight) 2.2f else c.localVx)
                    val kickZ = (if (outBack) 2.2f else c.localVz)
                    c.worldVx = t.vx * 0.65f + (kickX * cy - kickZ * sy)
                    c.worldVz = t.vz * 0.65f + (kickX * sy + kickZ * cy)
                    c.worldVy = maxOf(t.vy, 1.8f) + rng.nextFloat() * 1.8f
                    c.spinX = (rng.nextFloat() - 0.5f) * 6f
                    c.spinZ = (rng.nextFloat() - 0.5f) * 6f

                    if (t.isPlayer) {
                        val penalty = (c.value * t.insurancePenaltyRate).toLong().coerceAtLeast(10L)
                        t.totalLossPenalty += penalty
                        alertCounter++
                        latestLossAlert = CargoLossAlert(
                            id = alertCounter,
                            penaltyAmount = penalty,
                            itemName = t.cargoSpec.name,
                            timestampMs = System.currentTimeMillis()
                        )
                        cameraShake = maxOf(cameraShake, 0.30f)
                        audio.playCargoLost()
                    }
                } else {
                    // Bounce cleanly inside rails
                    if (outLeft) {
                        c.localX = -bedHalfW
                        c.localVx = abs(c.localVx) * 0.32f
                    } else if (outRight) {
                        c.localX = bedHalfW
                        c.localVx = -abs(c.localVx) * 0.32f
                    }
                    if (outFront) {
                        c.localZ = bedCenterZ - bedHalfL
                        c.localVz = abs(c.localVz) * 0.25f
                    } else if (outBack) {
                        c.localZ = bedCenterZ + bedHalfL
                        c.localVz = -abs(c.localVz) * 0.32f
                    }
                }
            } else if (c.state == CargoBodyState.FALLING) {
                c.worldVy -= grav * dt
                c.worldX += c.worldVx * dt
                c.worldY += c.worldVy * dt
                c.worldZ += c.worldVz * dt
                c.worldPitch += c.spinX * dt
                c.worldRoll += c.spinZ * dt

                val cg = track.queryGround(c.worldX, c.worldZ, t.trackHintIndex)
                if (c.worldY < cg.groundY + c.halfH) {
                    c.worldY = cg.groundY + c.halfH
                    if (abs(c.worldVy) > 1.2f) {
                        c.worldVy = -c.worldVy * 0.32f
                    } else {
                        c.worldVy = 0f
                    }
                    c.worldVx *= (1f - dt * 3.8f).coerceAtLeast(0f)
                    c.worldVz *= (1f - dt * 3.8f).coerceAtLeast(0f)
                    c.spinX *= (1f - dt * 3.2f)
                    c.spinZ *= (1f - dt * 3.2f)
                }
            }
        }
        t.syncCargoWorldTransforms()
    }

    private fun resolveTruckCollisions() {
        val minDist = 3.2f
        for (i in 0 until trucks.size) {
            for (j in i + 1 until trucks.size) {
                val a = trucks[i]
                val b = trucks[j]
                val dx = b.x - a.x
                val dz = b.z - a.z
                val d = hypot(dx, dz)
                if (d in 0.01f..minDist) {
                    val nx = dx / d
                    val nz = dz / d
                    val overlap = (minDist - d) * 0.5f
                    a.x -= nx * overlap
                    a.z -= nz * overlap
                    b.x += nx * overlap
                    b.z += nz * overlap

                    val rvx = b.vx - a.vx
                    val rvz = b.vz - a.vz
                    val relN = rvx * nx + rvz * nz
                    if (relN < 0f) {
                        val impulse = -relN * 0.65f
                        a.vx -= nx * impulse
                        a.vz -= nz * impulse
                        b.vx += nx * impulse
                        b.vz += nz * impulse
                        a.rollRate += (rng.nextFloat() - 0.5f) * 1.1f
                        b.rollRate += (rng.nextFloat() - 0.5f) * 1.1f
                        if (a.isPlayer || b.isPlayer) {
                            cameraShake = maxOf(cameraShake, 0.42f)
                            audio.playImpact(0.75f)
                        }
                    }
                }
            }
        }
    }

    private fun updateCamera(dt: Float) {
        val p = playerTruck ?: return
        val fwdX = sin(p.yaw)
        val fwdZ = -cos(p.yaw)
        val dist = 9.4f + (p.speed / 28f) * 1.9f
        val targetX = p.x - fwdX * dist
        val targetZ = p.z - fwdZ * dist
        val targetY = p.y + 3.85f + (if (p.isFlipped) 1.2f else 0f)

        val smooth = (dt * 6.5f).coerceAtMost(1f)
        camX += (targetX - camX) * smooth
        camY += (targetY - camY) * smooth
        camZ += (targetZ - camZ) * smooth

        if (cameraShake > 0.01f) {
            camX += (rng.nextFloat() - 0.5f) * cameraShake * 0.45f
            camY += (rng.nextFloat() - 0.5f) * cameraShake * 0.35f
            cameraShake = (cameraShake - dt * 2.2f).coerceAtLeast(0f)
        }
        cameraShakeNorm = (cameraShake / 0.65f).coerceIn(0f, 1f)
        val targetSpeedNorm = ((p.speed - 4f) / 22f).coerceIn(0f, 1f)
        speedNorm += (targetSpeedNorm - speedNorm) * (dt * 6f).coerceAtMost(1f)

        val lSmooth = (dt * 9.5f).coerceAtMost(1f)
        camLookX += ((p.x + fwdX * 5.2f) - camLookX) * lSmooth
        camLookY += ((p.y + 1.55f) - camLookY) * lSmooth
        camLookZ += ((p.z + fwdZ * 5.2f) - camLookZ) * lSmooth
    }

    private fun spawnMudSpray(t: TruckEntity) {
        val p = particles[particleCursor]
        particleCursor = (particleCursor + 1) % particles.size
        val side = if (rng.nextBoolean()) 1f else -1f
        val rx = cos(t.yaw)
        val rz = sin(t.yaw)
        val fx = sin(t.yaw)
        val fz = -cos(t.yaw)
        p.active = true
        p.x = t.x + rx * side * 1.15f - fx * 1.8f
        p.y = t.y + 0.35f
        p.z = t.z + rz * side * 1.15f - fz * 1.8f
        p.vx = -fx * (2.5f + rng.nextFloat() * 3f) + rx * side * (0.8f + rng.nextFloat() * 1.4f)
        p.vy = 2.1f + rng.nextFloat() * 2.5f
        p.vz = -fz * (2.5f + rng.nextFloat() * 3f) + rz * side * (0.8f + rng.nextFloat() * 1.4f)
        p.size = 0.22f + t.mudFactor * 0.24f
        p.life = 0f
        p.maxLife = 0.45f + rng.nextFloat() * 0.35f
        // Darker wet mud vs ochre dust
        p.r = 0.46f - t.mudFactor * 0.22f
        p.g = 0.30f - t.mudFactor * 0.16f
        p.b = 0.16f - t.mudFactor * 0.08f
        p.alpha = 0.85f
        p.kind = 0
        p.rot = 0f
        p.vRot = 0f
        p.seed = rng.nextFloat() * 19f
    }

    private fun spawnTireSmoke(t: TruckEntity, isWater: Boolean) {
        val side = if (rng.nextBoolean()) -1f else 1f
        val p = particles[particleCursor]
        particleCursor = (particleCursor + 1) % particles.size
        val rx = cos(t.yaw); val rz = sin(t.yaw)
        val fx = sin(t.yaw); val fz = -cos(t.yaw)
        p.active = true
        p.x = t.x + rx * side * 1.12f - fx * 1.9f + (rng.nextFloat() - 0.5f) * 0.35f
        p.y = t.y + 0.55f + rng.nextFloat() * 0.25f
        p.z = t.z + rz * side * 1.12f - fz * 1.9f + (rng.nextFloat() - 0.5f) * 0.35f
        p.vx = t.vx * 0.14f - fx * (1.2f + rng.nextFloat() * 1.4f) + rx * side * (0.4f + rng.nextFloat() * 0.9f)
        p.vy = 0.85f + rng.nextFloat() * 1.15f
        p.vz = t.vz * 0.14f - fz * (1.2f + rng.nextFloat() * 1.4f) + rz * side * (0.4f + rng.nextFloat() * 0.9f)
        p.life = 0f
        p.rot = rng.nextFloat() * 6.283f
        p.vRot = (rng.nextFloat() - 0.5f) * 1.1f
        p.seed = rng.nextFloat() * 23f
        if (isWater) {
            p.kind = 3
            p.size = 1.05f + rng.nextFloat() * 0.55f
            p.maxLife = 1.15f + rng.nextFloat() * 0.55f
            p.r = 0.86f; p.g = 0.82f; p.b = 0.78f
            p.alpha = 0.52f
        } else {
            p.kind = 2
            p.size = 1.15f + t.mudFactor * 0.45f + rng.nextFloat() * 0.45f
            p.maxLife = 1.35f + rng.nextFloat() * 0.65f
            // Warm ochre quarry dust or damp swamp mist
            val dm = t.mudFactor * 0.24f
            p.r = 0.68f - dm
            p.g = 0.52f - dm * 0.9f
            p.b = 0.36f - dm * 0.75f
            p.alpha = 0.48f
        }
    }

    private fun spawnExhaust(t: TruckEntity, throttle: Float) {
        val rx = cos(t.yaw); val rz = sin(t.yaw)
        val fx = sin(t.yaw); val fz = -cos(t.yaw)
        // Alternate or burst from both chrome diesel stacks (x = ±0.95, y = 3.06, local z = -0.35)
        val sides = if (throttle > 0.65f && rng.nextFloat() < 0.45f) floatArrayOf(-0.95f, 0.95f) else floatArrayOf(if (rng.nextBoolean()) -0.95f else 0.95f)
        for (side in sides) {
            val p = particles[particleCursor]
            particleCursor = (particleCursor + 1) % particles.size
            p.active = true
            p.x = t.x + rx * side + fx * 0.35f + (rng.nextFloat() - 0.5f) * 0.14f
            p.y = t.y + 3.08f
            p.z = t.z + rz * side + fz * 0.35f + (rng.nextFloat() - 0.5f) * 0.14f
            p.vx = t.vx * 0.22f + (rng.nextFloat() - 0.5f) * 0.85f
            p.vy = 2.05f + throttle * 1.65f + rng.nextFloat() * 0.6f
            p.vz = t.vz * 0.22f + (rng.nextFloat() - 0.5f) * 0.85f
            p.size = 0.68f + throttle * 0.42f + rng.nextFloat() * 0.18f
            p.life = 0f
            p.maxLife = 1.45f + rng.nextFloat() * 0.75f
            // Rich diesel soot under hard throttle, warmer grey-smoke at idle
            val soot = throttle.coerceIn(0f, 1f) * 0.14f
            p.r = 0.34f - soot
            p.g = 0.31f - soot
            p.b = 0.30f - soot
            p.alpha = 0.48f + throttle * 0.22f
            p.kind = 1
            p.rot = rng.nextFloat() * 6.283f
            p.vRot = (rng.nextFloat() - 0.5f) * 1.35f
            p.seed = rng.nextFloat() * 29f
        }
    }

    private fun spawnSiloSmoke(x: Float, y: Float, z: Float, scale: Float, initialAge: Float = 0f) {
        val p = particles[particleCursor]
        particleCursor = (particleCursor + 1) % particles.size
        p.active = true
        p.x = x + (rng.nextFloat() - 0.5f) * scale * 0.5f
        p.y = y + initialAge * 6.5f
        p.z = z + (rng.nextFloat() - 0.5f) * scale * 0.5f
        p.vx = 0.75f + rng.nextFloat() * 0.65f
        p.vy = 1.65f + rng.nextFloat() * 0.75f
        p.vz = 0.35f + (rng.nextFloat() - 0.5f) * 0.4f
        p.size = (2.8f + rng.nextFloat() * 1.2f) * scale + initialAge * 4.5f
        p.maxLife = 4.6f + rng.nextFloat() * 1.8f
        p.life = initialAge * p.maxLife
        val shade = 0.28f + rng.nextFloat() * 0.14f
        p.r = shade + 0.05f
        p.g = shade + 0.02f
        p.b = shade
        p.alpha = 0.44f
        p.kind = 4
        p.rot = rng.nextFloat() * 6.283f
        p.vRot = (rng.nextFloat() - 0.5f) * 0.45f
        p.seed = rng.nextFloat() * 31f
    }

    private fun seedGarageAmbientSmoke() {
        val stacks = arrayOf(
            Triple(-11f, 13.6f, -14f),
            Triple(-5.2f, 10.6f, -15.5f),
            Triple(11.5f, 15.0f, -12f)
        )
        for ((sx, sy, sz) in stacks) {
            for (step in 0 until 4) {
                spawnSiloSmoke(sx, sy, sz, 1.0f, initialAge = step * 0.22f)
            }
        }
    }

    private fun emitAmbientSiloSmoke(dt: Float) {
        smokeEmitAccum += dt
        val interval = if (isGarageMode) 0.42f else 0.52f
        if (smokeEmitAccum < interval) return
        smokeEmitAccum = 0f

        if (isGarageMode) {
            when (rng.nextInt(3)) {
                0 -> spawnSiloSmoke(-11f, 13.6f, -14f, 1.0f)
                1 -> spawnSiloSmoke(-5.2f, 10.6f, -15.5f, 0.85f)
                else -> spawnSiloSmoke(11.5f, 15.0f, -12f, 1.1f)
            }
        } else {
            val cx = camLookX; val cz = camLookZ
            for (prop in track.props) {
                if (prop.kind != PropKind.SILO) continue
                val dx = prop.x - cx; val dz = prop.z - cz
                if (dx * dx + dz * dz > 95f * 95f) continue
                if (rng.nextFloat() < 0.55f) {
                    spawnSiloSmoke(prop.x, prop.y + 13.4f * prop.scale, prop.z, prop.scale.coerceIn(0.75f, 1.35f))
                }
            }
        }
    }

    private fun updateParticles(dt: Float) {
        for (p in particles) {
            if (!p.active) continue
            p.life += dt
            if (p.life >= p.maxLife) {
                p.active = false
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            when (p.kind) {
                0 -> {
                    // Mud clods obey gravity
                    p.vy -= 9.5f * dt
                }
                1 -> {
                    // Rolling diesel exhaust smoke: decelerates, catches wind, expands & rotates
                    val drag = (1f - dt * 1.15f).coerceAtLeast(0.5f)
                    p.vx = p.vx * drag + 0.45f * dt
                    p.vz = p.vz * drag + 0.20f * dt
                    p.vy *= (1f - dt * 0.28f).coerceAtLeast(0.65f)
                    p.size += dt * 1.45f
                    p.rot += p.vRot * dt
                }
                2, 3 -> {
                    // Tire dust & water steam plumes: billow outward and rise gently
                    val drag = (1f - dt * 1.6f).coerceAtLeast(0.45f)
                    p.vx *= drag
                    p.vz *= drag
                    p.vy = p.vy * (1f - dt * 0.45f) + 0.35f * dt
                    p.size += dt * (if (p.kind == 3) 1.55f else 1.75f)
                    p.rot += p.vRot * dt
                }
                else -> {
                    // Industrial silo plumes drift smoothly with sunset wind and expand hugely
                    p.vx += (1.1f - p.vx) * dt * 0.35f
                    p.vz += (0.45f - p.vz) * dt * 0.35f
                    p.size += dt * 1.85f
                    p.rot += p.vRot * dt
                }
            }
        }
    }

    private fun queryWaterHeight(x: Float, z: Float): Float? {
        for (zone in track.waterZones) {
            val dx = x - zone.centerX
            val dz = z - zone.centerZ
            val c = cos(zone.yaw)
            val s = sin(zone.yaw)
            val lx = dx * c - dz * s
            val lz = dx * s + dz * c
            if (abs(lx) <= zone.halfW * 0.92f && abs(lz) <= zone.halfL * 0.92f) {
                return zone.waterY
            }
        }
        return null
    }

    private fun spawnTireTrack(x: Float, y: Float, z: Float, yaw: Float, isWet: Boolean) {
        val seg = tireTracks[trackCursor]
        trackCursor = (trackCursor + 1) % tireTracks.size
        seg.active = true
        seg.x = x; seg.y = y; seg.z = z
        seg.yaw = yaw
        seg.width = 0.56f
        seg.length = 1.48f
        seg.life = 0f
        seg.maxLife = if (isWet) 10.5f else 7.5f
        seg.isWet = isWet
    }

    private fun spawnWaterRipple(x: Float, y: Float, z: Float, maxRadius: Float) {
        val wr = waterRipples[rippleCursor]
        rippleCursor = (rippleCursor + 1) % waterRipples.size
        wr.active = true
        wr.x = x; wr.y = y; wr.z = z
        wr.maxRadius = maxRadius
        wr.life = 0f
        wr.maxLife = 1.35f + rng.nextFloat() * 0.55f
    }

    private fun spawnLensDroplet(isMuddy: Boolean = false) {
        val d = lensDroplets[dropCursor]
        dropCursor = (dropCursor + 1) % lensDroplets.size
        d.active = true
        d.x = 0.12f + rng.nextFloat() * 0.76f
        d.y = 0.18f + rng.nextFloat() * 0.72f
        d.radius = (if (isMuddy) 0.032f else 0.024f) + rng.nextFloat() * 0.024f
        d.alpha = 0.65f + rng.nextFloat() * 0.30f
        d.speedY = 0.03f + rng.nextFloat() * 0.07f
        d.life = 0f
        d.maxLife = 2.0f + rng.nextFloat() * 1.4f
    }

    private fun updateVfxPools(dt: Float) {
        for (tt in tireTracks) {
            if (!tt.active) continue
            tt.life += dt
            if (tt.life >= tt.maxLife) tt.active = false
        }
        for (wr in waterRipples) {
            if (!wr.active) continue
            wr.life += dt
            if (wr.life >= wr.maxLife) wr.active = false
        }
        // Subtle ambient rain ripples in pantano water zones
        if (!isGarageMode && track.id == "pantano" && track.waterZones.isNotEmpty() && rng.nextFloat() < dt * 4.5f) {
            val z = track.waterZones[rng.nextInt(track.waterZones.size)]
            val rx = z.centerX + (rng.nextFloat() * 2f - 1f) * z.halfW * 0.6f
            val rz = z.centerZ + (rng.nextFloat() * 2f - 1f) * z.halfL * 0.6f
            spawnWaterRipple(rx, z.waterY + 0.02f, rz, 1.3f + rng.nextFloat() * 0.8f)
        }
    }

    private fun updateWeather(dt: Float) {
        val spanXZ = if (isGarageMode) 18f else 28f
        val isRain = !isGarageMode && track.id == "pantano"
        val isEmbers = !isGarageMode && track.id == "refineria"

        if (!weatherInitialized) {
            weatherInitialized = true
            for (wp in weatherParticles) {
                resetWeatherParticle(wp, spanXZ, isRain, isEmbers, randomY = true)
            }
        }
        for (wp in weatherParticles) {
            wp.phase += dt
            wp.x += wp.vx * dt
            wp.y += wp.vy * dt
            wp.z += wp.vz * dt
            if (isEmbers) {
                wp.x += sin(wp.phase * 2.2f) * 0.6f * dt
            }
            val dx = wp.x - camLookX
            val dz = wp.z - camLookZ
            if (abs(dx) > spanXZ || abs(dz) > spanXZ || wp.y < camLookY - 4f || wp.y > camLookY + 18f) {
                resetWeatherParticle(wp, spanXZ, isRain, isEmbers, randomY = false)
            }
        }
        if (isRain && rng.nextFloat() < dt * 0.55f) {
            spawnLensDroplet(isMuddy = false)
        }
    }

    private fun resetWeatherParticle(
        wp: WeatherParticle,
        spanXZ: Float,
        isRain: Boolean,
        isEmbers: Boolean,
        randomY: Boolean
    ) {
        wp.x = camLookX + (rng.nextFloat() * 2f - 1f) * spanXZ
        wp.z = camLookZ + (rng.nextFloat() * 2f - 1f) * spanXZ
        wp.phase = rng.nextFloat() * 6.28f
        if (isRain) {
            wp.y = if (randomY) camLookY - 2f + rng.nextFloat() * 17f else camLookY + 14f + rng.nextFloat() * 3f
            wp.vx = -1.6f
            wp.vy = -19.5f - rng.nextFloat() * 4.5f
            wp.vz = 0.8f
            wp.size = 0.65f + rng.nextFloat() * 0.35f
            wp.alpha = 0.36f + rng.nextFloat() * 0.22f
        } else if (isEmbers) {
            wp.y = if (randomY) camLookY - 2f + rng.nextFloat() * 15f else camLookY - 2f + rng.nextFloat() * 2f
            wp.vx = (rng.nextFloat() - 0.5f) * 1.8f
            wp.vy = 1.6f + rng.nextFloat() * 2.4f
            wp.vz = (rng.nextFloat() - 0.5f) * 1.8f
            wp.size = 0.14f + rng.nextFloat() * 0.14f
            wp.alpha = 0.58f + rng.nextFloat() * 0.32f
        } else {
            wp.y = if (randomY) camLookY - 1f + rng.nextFloat() * 12f else camLookY + rng.nextFloat() * 9f
            wp.vx = 0.6f + (rng.nextFloat() - 0.5f) * 0.8f
            wp.vy = 0.15f + (rng.nextFloat() - 0.5f) * 0.45f
            wp.vz = (rng.nextFloat() - 0.5f) * 0.8f
            wp.size = 0.14f + rng.nextFloat() * 0.16f
            wp.alpha = 0.28f + rng.nextFloat() * 0.26f
        }
    }

    private fun updateLensDroplets(dt: Float) {
        for (d in lensDroplets) {
            if (!d.active) continue
            d.life += dt
            d.y -= d.speedY * dt * (0.35f + d.life * 0.25f)
            if (d.life >= d.maxLife || d.y < -0.05f) {
                d.active = false
            }
        }
    }

    private fun computePosition(target: TruckEntity): Int {
        var rank = 1
        for (other in trucks) {
            if (other.id == target.id) continue
            if (other.finished && !target.finished) rank++
            else if (other.progress > target.progress) rank++
        }
        return rank.coerceIn(1, trucks.size)
    }

    private fun computeFinishResult(p: TruckEntity): RaceFinishResult {
        val trackSpec = GameCatalog.trackById(activeTrackId)
        val placement = computePosition(p)
        val remaining = p.remainingCargoCount()
        val initial = p.cargoBodies.size
        val raceBonus = (trackSpec.baseRacePrize * GameCatalog.placementBonusMultiplier(placement)).toLong()
        val fullCargoVal = initial * p.cargoSpec.unitValue
        val deliveredVal = remaining * p.cargoSpec.unitValue
        val gross = raceBonus + fullCargoVal
        val penalty = p.totalLossPenalty.coerceAtMost(fullCargoVal)
        val net = (gross - penalty).coerceAtLeast(150L)

        return RaceFinishResult(
            trackId = activeTrackId,
            truckId = p.spec.id,
            cargoId = p.cargoSpec.id,
            placement = placement,
            timeMs = p.finishTimeMs.coerceAtLeast(1000L),
            cargoInitial = initial,
            cargoDelivered = remaining,
            rollovers = p.rolloverCount,
            raceBonus = raceBonus,
            deliveredCargoValue = deliveredVal,
            grossPayout = gross,
            cargoLossPenalty = penalty,
            netPayout = net
        )
    }

    private fun pushHudSnapshot() {
        val p = playerTruck ?: return
        val trackSpec = GameCatalog.trackById(activeTrackId)
        val placement = computePosition(p)
        val estBonus = (trackSpec.baseRacePrize * GameCatalog.placementBonusMultiplier(placement)).toLong()
        val fullCargoVal = p.cargoBodies.size * p.cargoSpec.unitValue
        val estPayout = (estBonus + fullCargoVal - p.totalLossPenalty).coerceAtLeast(150L)

        val dots = trucks.map { t ->
            MinimapDot(
                x = track.toMinimapX(t.x),
                z = track.toMinimapZ(t.z),
                isPlayer = t.isPlayer,
                colorArgb = if (t.isPlayer) 0xFFFF8A33 else 0xFFE5DED5
            )
        }

        val activeAlert = latestLossAlert?.takeIf { System.currentTimeMillis() - it.timestampMs < 2400L }

        onHudUpdate(
            GameHudSnapshot(
                isRacing = isRacing,
                countdownSec = if (countdownTimer > 0f) kotlin.math.ceil(countdownTimer).toInt().coerceIn(0, 3) else 0,
                isPaused = isPaused,
                speedKmh = (p.speed * 3.6f).toInt().coerceIn(0, 140),
                gear = p.gear,
                rpmNormalized = p.rpm,
                position = placement,
                totalRacers = trucks.size,
                progress = p.progress,
                elapsedMs = elapsedMs,
                cargoInitial = p.cargoBodies.size,
                cargoRemaining = p.remainingCargoCount(),
                estimatedPayout = estPayout,
                totalLossPenalty = p.totalLossPenalty,
                rollAngleDeg = (p.roll * 180f / PI.toFloat()),
                isFlipped = p.isFlipped,
                isInMud = p.mudFactor > 0.35f,
                mudFactor = p.mudFactor,
                lastLossAlert = activeAlert,
                minimapTrack = track.minimapNormalized,
                minimapDots = dots,
                finishResult = finishResult
            )
        )
    }

    private fun wrapAngle(a: Float): Float {
        var r = a
        while (r > PI.toFloat()) r -= (2f * PI.toFloat())
        while (r < -PI.toFloat()) r += (2f * PI.toFloat())
        return r
    }
}
