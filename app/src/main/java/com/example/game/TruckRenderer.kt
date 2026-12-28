package com.example.game

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.CargoShape
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sin

class TruckRenderer(
    private val engine: TruckPhysicsEngine
) : GLSurfaceView.Renderer {

    private var litProgram = 0
    private var skyProgram = 0

    // Lit shader handles
    private var uMVP = 0
    private var uModel = 0
    private var uSunDir = 0
    private var uFogColor = 0
    private var uCamPos = 0
    private var uTint = 0
    private var uUseVertColor = 0
    private var uGloss = 0
    private var uEmissive = 0
    private var aPos = 0
    private var aNormal = 0
    private var aColor = 0

    // Sky shader handles
    private var skyPos = 0
    private var uSkyTop = 0
    private var uSkyHorizon = 0
    private var uSunScreenX = 0
    private var uSunScreenY = 0

    private lateinit var boxMesh: GlMesh
    private lateinit var cylMesh: GlMesh
    private lateinit var skyQuad: FloatBuffer
    private var trackMesh: GlMesh? = null
    private var builtTrackId: String = ""

    private val viewMat = FloatArray(16)
    private val projMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val modelMat = FloatArray(16)
    private val partMat = FloatArray(16)
    private val mvpMat = FloatArray(16)

    private var lastFrameNs = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glClearColor(0.24f, 0.14f, 0.10f, 1.0f)

        litProgram = GlShaders.compileProgram(GlShaders.LIT_VERT, GlShaders.LIT_FRAG)
        uMVP = GLES20.glGetUniformLocation(litProgram, "uMVP")
        uModel = GLES20.glGetUniformLocation(litProgram, "uModel")
        uSunDir = GLES20.glGetUniformLocation(litProgram, "uSunDir")
        uFogColor = GLES20.glGetUniformLocation(litProgram, "uFogColor")
        uCamPos = GLES20.glGetUniformLocation(litProgram, "uCamPos")
        uTint = GLES20.glGetUniformLocation(litProgram, "uTint")
        uUseVertColor = GLES20.glGetUniformLocation(litProgram, "uUseVertColor")
        uGloss = GLES20.glGetUniformLocation(litProgram, "uGloss")
        uEmissive = GLES20.glGetUniformLocation(litProgram, "uEmissive")
        aPos = GLES20.glGetAttribLocation(litProgram, "aPos")
        aNormal = GLES20.glGetAttribLocation(litProgram, "aNormal")
        aColor = GLES20.glGetAttribLocation(litProgram, "aColor")

        skyProgram = GlShaders.compileProgram(GlShaders.SKY_VERT, GlShaders.SKY_FRAG)
        skyPos = GLES20.glGetAttribLocation(skyProgram, "aPos")
        uSkyTop = GLES20.glGetUniformLocation(skyProgram, "uSkyTop")
        uSkyHorizon = GLES20.glGetUniformLocation(skyProgram, "uSkyHorizon")
        uSunScreenX = GLES20.glGetUniformLocation(skyProgram, "uSunScreenX")
        uSunScreenY = GLES20.glGetUniformLocation(skyProgram, "uSunScreenY")

        boxMesh = GlGeometry.buildBox()
        cylMesh = GlGeometry.buildCylinder(14)
        skyQuad = GlGeometry.buildFullscreenQuad()
        trackMesh = null
        builtTrackId = ""
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val h = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, width, h)
        val aspect = width.toFloat() / h.toFloat()
        Matrix.perspectiveM(projMat, 0, 58f, aspect, 0.4f, 340f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now

        engine.step(dt)
        val track = engine.track
        if (trackMesh == null || builtTrackId != track.id) {
            trackMesh = GlGeometry.buildTrackMesh(track)
            builtTrackId = track.id
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Sunset Sky Backdrop
        drawSky(track)

        // 2. Setup Camera Matrices
        Matrix.setLookAtM(
            viewMat, 0,
            engine.camX, engine.camY, engine.camZ,
            engine.camLookX, engine.camLookY, engine.camLookZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMat, 0, projMat, 0, viewMat, 0)

        GLES20.glUseProgram(litProgram)
        GLES20.glUniform3f(uSunDir, track.sunDirX, track.sunDirY, track.sunDirZ)
        GLES20.glUniform3f(uFogColor, track.fogR, track.fogG, track.fogB)
        GLES20.glUniform3f(uCamPos, engine.camX, engine.camY, engine.camZ)

        // 3. Environment (Garage pad OR Racing Track + industrial props)
        if (engine.isGarageMode) {
            drawGarageEnvironment()
        } else {
            val tMesh = trackMesh
            if (tMesh != null) {
                Matrix.setIdentityM(modelMat, 0)
                drawMesh(tMesh, modelMat, 1f, 1f, 1f, useVertColor = 1f, gloss = 0.28f, emissive = 0f)
            }
            drawTrackProps(track)
        }

        // 4. Render all trucks + cargo
        val trucksSnapshot = engine.trucks.toList()
        for (t in trucksSnapshot) {
            drawTruck(t)
        }

        // 5. Particles (mud splashes & diesel exhaust smoke)
        drawParticles()
    }

    private fun drawSky(track: TrackData) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(skyProgram)
        GLES20.glUniform3f(uSkyTop, track.skyTopR, track.skyTopG, track.skyTopB)
        GLES20.glUniform3f(uSkyHorizon, track.skyHorizonR, track.skyHorizonG, track.skyHorizonB)

        val lookYaw = atan2(engine.camLookX - engine.camX, -(engine.camLookZ - engine.camZ))
        val sunYaw = atan2(track.sunDirX, -track.sunDirZ)
        var diff = sunYaw - lookYaw
        while (diff > PI.toFloat()) diff -= (2f * PI.toFloat())
        while (diff < -PI.toFloat()) diff += (2f * PI.toFloat())
        val sunScreenX = (0.5f + diff * 0.55f).coerceIn(-0.4f, 1.4f)
        GLES20.glUniform1f(uSunScreenX, sunScreenX)
        GLES20.glUniform1f(uSunScreenY, 0.36f)

        skyQuad.position(0)
        GLES20.glEnableVertexAttribArray(skyPos)
        GLES20.glVertexAttribPointer(skyPos, 2, GLES20.GL_FLOAT, false, 8, skyQuad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(skyPos)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawGarageEnvironment() {
        // Expansive muddy horizon ground
        drawBox(0f, -0.35f, 0f, 180f, 0.7f, 180f, 0.24f, 0.16f, 0.11f, gloss = 0.24f)
        // Raised industrial concrete showcase pad
        drawBox(0f, -0.05f, 0f, 11.5f, 0.18f, 11.5f, 0.32f, 0.28f, 0.25f, gloss = 0.35f)
        // Hazard perimeter rim
        drawBox(0f, -0.03f, 5.85f, 12.0f, 0.16f, 0.35f, 0.85f, 0.42f, 0.12f)
        drawBox(0f, -0.03f, -5.85f, 12.0f, 0.16f, 0.35f, 0.85f, 0.42f, 0.12f)
        // Industrial silos & gantry silhouettes behind pad
        drawCylinder( -11f, 6.5f, -14f, 5.6f, 13f, 5.6f, 0.32f, 0.24f, 0.20f, gloss = 0.25f)
        drawCylinder( -5.2f, 5.0f, -15.5f, 4.4f, 10f, 4.4f, 0.28f, 0.22f, 0.19f, gloss = 0.25f)
        drawCylinder( 11.5f, 7.2f, -12f, 6.0f, 14.5f, 6.0f, 0.34f, 0.25f, 0.19f, gloss = 0.25f)
        // Twin floodlight poles
        drawBox(-6.5f, 3.2f, -6.5f, 0.25f, 6.4f, 0.25f, 0.20f, 0.18f, 0.17f)
        drawBox(-6.5f, 6.3f, -6.2f, 1.1f, 0.35f, 0.35f, 1.0f, 0.78f, 0.42f, emissive = 0.85f)
        drawBox(6.5f, 3.2f, -6.5f, 0.25f, 6.4f, 0.25f, 0.20f, 0.18f, 0.17f)
        drawBox(6.5f, 6.3f, -6.2f, 1.1f, 0.35f, 0.35f, 1.0f, 0.78f, 0.42f, emissive = 0.85f)
        // Stacked barrels
        drawCylinder(4.6f, 0.55f, 3.8f, 0.7f, 1.1f, 0.7f, 0.18f, 0.38f, 0.50f, gloss = 0.45f)
        drawCylinder(3.8f, 0.55f, 4.3f, 0.7f, 1.1f, 0.7f, 0.74f, 0.32f, 0.12f, gloss = 0.40f)
    }

    private fun drawTrackProps(track: TrackData) {
        val cx = engine.camX
        val cz = engine.camZ
        for (p in track.props) {
            val dx = p.x - cx
            val dz = p.z - cz
            if (dx * dx + dz * dz > 190f * 190f) continue

            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, p.x, p.y, p.z)
            Matrix.rotateM(modelMat, 0, (-p.yaw * 180f / PI.toFloat()), 0f, 1f, 0f)

            when (p.kind) {
                PropKind.SILO -> {
                    drawPart(cylMesh, modelMat, 0f, 6.5f * p.scale, 0f, 5.2f * p.scale, 13f * p.scale, 5.2f * p.scale, p.tintR, p.tintG, p.tintB, gloss = 0.28f)
                    drawPart(cylMesh, modelMat, 0f, 13.1f * p.scale, 0f, 5.5f * p.scale, 0.6f, 5.5f * p.scale, 0.22f, 0.18f, 0.16f)
                }
                PropKind.CRANE -> {
                    drawPart(boxMesh, modelMat, 0f, 9f * p.scale, 0f, 1.6f, 18f * p.scale, 1.6f, 0.58f, 0.34f, 0.12f)
                    drawPart(boxMesh, modelMat, 4.5f * p.scale, 17.5f * p.scale, 0f, 12f * p.scale, 1.1f, 1.2f, 0.64f, 0.38f, 0.14f)
                }
                PropKind.GANTRY -> {
                    val span = 16.5f * p.scale
                    drawPart(boxMesh, modelMat, -span * 0.5f, 4.4f, 0f, 0.9f, 8.8f, 0.9f, 0.24f, 0.20f, 0.18f)
                    drawPart(boxMesh, modelMat, span * 0.5f, 4.4f, 0f, 0.9f, 8.8f, 0.9f, 0.24f, 0.20f, 0.18f)
                    drawPart(boxMesh, modelMat, 0f, 8.2f, 0f, span + 1.0f, 1.25f, 1.1f, p.tintR, p.tintG, p.tintB, emissive = 0.12f)
                    drawPart(boxMesh, modelMat, -3.5f, 7.6f, 0.6f, 0.8f, 0.4f, 0.3f, 1.0f, 0.82f, 0.42f, emissive = 0.8f)
                    drawPart(boxMesh, modelMat, 3.5f, 7.6f, 0.6f, 0.8f, 0.4f, 0.3f, 1.0f, 0.82f, 0.42f, emissive = 0.8f)
                }
                PropKind.PIPE_ARCH -> {
                    val span = 16.5f * p.scale
                    drawPart(boxMesh, modelMat, -span * 0.5f, 3.8f, 0f, 0.7f, 7.6f, 0.7f, p.tintR, p.tintG, p.tintB)
                    drawPart(boxMesh, modelMat, span * 0.5f, 3.8f, 0f, 0.7f, 7.6f, 0.7f, p.tintR, p.tintG, p.tintB)
                    drawPart(cylMesh, modelMat, 0f, 7.2f, 0f, 0.85f, span + 0.8f, 0.85f, p.tintR * 1.1f, p.tintG, p.tintB, rotZ = 90f, gloss = 0.38f)
                }
                PropKind.LIGHT_POST -> {
                    drawPart(boxMesh, modelMat, 0f, 3.4f, 0f, 0.24f, 6.8f, 0.24f, 0.22f, 0.19f, 0.18f)
                    drawPart(boxMesh, modelMat, 0f, 6.8f, 0f, 0.9f, 0.35f, 0.5f, p.tintR, p.tintG, p.tintB, emissive = 0.95f)
                }
                PropKind.BARRIER -> {
                    drawPart(boxMesh, modelMat, 0f, 0.5f, 0f, 0.5f, 1.0f, 3.6f, p.tintR, p.tintG, p.tintB)
                }
                PropKind.TIRE_STACK -> {
                    drawPart(cylMesh, modelMat, 0f, 0.35f, 0f, 1.25f, 0.7f, 1.25f, p.tintR, p.tintG, p.tintB)
                    drawPart(cylMesh, modelMat, 0f, 0.95f, 0f, 1.20f, 0.6f, 1.20f, p.tintR * 1.1f, p.tintG * 1.1f, p.tintB * 1.1f)
                }
            }
        }
    }

    private fun drawTruck(t: TruckEntity) {
        val sp = t.spec
        val cabR = sp.cabColorR
        val cabG = sp.cabColorG
        val cabB = sp.cabColorB

        // Soft contact shadow directly on ground
        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, t.x, t.y + 0.08f, t.z)
        Matrix.rotateM(modelMat, 0, -t.yaw * 180f / PI.toFloat(), 0f, 1f, 0f)
        drawPart(boxMesh, modelMat, 0f, 0f, 0.35f, sp.bedWidth + 0.8f, 0.04f, sp.bedLength + 3.2f, 0.06f, 0.04f, 0.03f)

        // Truck local transform (matching physics yaw/pitch/roll)
        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, t.x, t.y, t.z)
        Matrix.rotateM(modelMat, 0, -t.yaw * 180f / PI.toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMat, 0, t.pitch * 180f / PI.toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(modelMat, 0, -t.roll * 180f / PI.toFloat(), 0f, 0f, 1f)

        val bedW = sp.bedWidth
        val bedL = sp.bedLength
        val bedZ = t.bedCenterLocalZ()
        val floorY = t.bedFloorLocalY()

        // Heavy steel chassis frame rails
        drawPart(boxMesh, modelMat, -0.58f, 0.72f, 0.4f, 0.22f, 0.28f, bedL + 2.8f, 0.16f, 0.15f, 0.14f, gloss = 0.25f)
        drawPart(boxMesh, modelMat, 0.58f, 0.72f, 0.4f, 0.22f, 0.28f, bedL + 2.8f, 0.16f, 0.15f, 0.14f, gloss = 0.25f)

        // Front steel bullbar & bumper
        drawPart(boxMesh, modelMat, 0f, 0.86f, -2.55f, bedW + 0.05f, 0.42f, 0.32f, 0.22f, 0.20f, 0.19f, gloss = 0.45f)
        drawPart(boxMesh, modelMat, 0f, 1.32f, -2.62f, 1.45f, 0.55f, 0.12f, 0.26f, 0.24f, 0.22f, gloss = 0.5f)

        // Engine hood + dark grille
        drawPart(boxMesh, modelMat, 0f, 1.34f, -1.80f, 1.72f, 0.88f, 1.35f, cabR, cabG, cabB, gloss = 0.38f)
        drawPart(boxMesh, modelMat, 0f, 1.30f, -2.49f, 1.24f, 0.62f, 0.08f, 0.11f, 0.10f, 0.10f)

        // Glowing headlights
        drawPart(boxMesh, modelMat, -0.74f, 1.20f, -2.50f, 0.32f, 0.22f, 0.10f, 1.0f, 0.88f, 0.58f, emissive = 1.0f)
        drawPart(boxMesh, modelMat, 0.74f, 1.20f, -2.50f, 0.32f, 0.22f, 0.10f, 1.0f, 0.88f, 0.58f, emissive = 1.0f)

        // Main Cabin + tinted windshield + roof bar
        drawPart(boxMesh, modelMat, 0f, 1.88f, -0.82f, 1.98f, 1.65f, 1.38f, cabR, cabG, cabB, gloss = 0.40f)
        drawPart(boxMesh, modelMat, 0f, 2.22f, -1.52f, 1.76f, 0.58f, 0.08f, 0.15f, 0.20f, 0.26f, gloss = 0.90f)
        drawPart(boxMesh, modelMat, 0f, 2.22f, -0.12f, 1.56f, 0.46f, 0.08f, 0.15f, 0.20f, 0.26f, gloss = 0.75f)
        // Amber roof marker lights
        drawPart(boxMesh, modelMat, -0.52f, 2.75f, -1.18f, 0.22f, 0.12f, 0.16f, 1.0f, 0.65f, 0.16f, emissive = 0.95f)
        drawPart(boxMesh, modelMat, 0f, 2.75f, -1.18f, 0.22f, 0.12f, 0.16f, 1.0f, 0.65f, 0.16f, emissive = 0.95f)
        drawPart(boxMesh, modelMat, 0.52f, 2.75f, -1.18f, 0.22f, 0.12f, 0.16f, 1.0f, 0.65f, 0.16f, emissive = 0.95f)

        // Vertical diesel exhaust stacks behind cab
        drawPart(cylMesh, modelMat, 0.94f, 2.02f, -0.35f, 0.16f, 1.95f, 0.16f, 0.36f, 0.34f, 0.33f, gloss = 0.7f)
        drawPart(cylMesh, modelMat, -0.94f, 2.02f, -0.35f, 0.16f, 1.95f, 0.16f, 0.36f, 0.34f, 0.33f, gloss = 0.7f)

        // Flatbed floor (weathered dark wood & steel)
        drawPart(boxMesh, modelMat, 0f, floorY - 0.08f, bedZ, bedW, 0.18f, bedL, 0.30f, 0.21f, 0.14f, gloss = 0.18f)

        // Upgraded side & front rails (height visually reflects railsLevel!)
        val rH = t.railHeight.coerceIn(0.32f, 1.05f)
        drawPart(boxMesh, modelMat, -bedW * 0.5f + 0.06f, floorY + rH * 0.5f, bedZ, 0.12f, rH, bedL, 0.36f, 0.29f, 0.24f, gloss = 0.25f)
        drawPart(boxMesh, modelMat, bedW * 0.5f - 0.06f, floorY + rH * 0.5f, bedZ, 0.12f, rH, bedL, 0.36f, 0.29f, 0.24f, gloss = 0.25f)
        drawPart(boxMesh, modelMat, 0f, floorY + rH * 0.5f, bedZ - bedL * 0.5f + 0.06f, bedW, rH, 0.12f, 0.32f, 0.26f, 0.21f, gloss = 0.25f)
        drawPart(boxMesh, modelMat, 0f, floorY + rH * 0.42f, bedZ + bedL * 0.5f - 0.06f, bedW, rH * 0.84f, 0.12f, 0.32f, 0.26f, 0.21f, gloss = 0.25f)

        // Upgraded cargo straps accent bands across rails
        if (t.cargoFriction > 0.70f) {
            drawPart(boxMesh, modelMat, 0f, floorY + rH + 0.05f, bedZ - bedL * 0.22f, bedW + 0.06f, 0.08f, 0.14f, sp.accentColorR, sp.accentColorG, sp.accentColorB)
            drawPart(boxMesh, modelMat, 0f, floorY + rH + 0.05f, bedZ + bedL * 0.22f, bedW + 0.06f, 0.08f, 0.14f, sp.accentColorR, sp.accentColorG, sp.accentColorB)
        }

        // Brake / tail lights on rear bumper
        val brakeEm = if (t.isBraking) 1.4f else 0.35f
        val tailR = if (t.isBraking) 1.0f else 0.65f
        drawPart(boxMesh, modelMat, -0.78f, 0.74f, bedZ + bedL * 0.5f + 0.04f, 0.38f, 0.18f, 0.08f, tailR, 0.08f, 0.06f, emissive = brakeEm)
        drawPart(boxMesh, modelMat, 0.78f, 0.74f, bedZ + bedL * 0.5f + 0.04f, 0.38f, 0.18f, 0.08f, tailR, 0.08f, 0.06f, emissive = brakeEm)

        // Wheels (4 or 6 depending on truck spec) with suspension bounce, steering, and spin!
        val wheelPositions = if (sp.wheels >= 6) {
            listOf(
                Triple(-1.08f, -1.78f, true),
                Triple(1.08f, -1.78f, true),
                Triple(-1.08f, 1.12f, false),
                Triple(1.08f, 1.12f, false),
                Triple(-1.08f, 2.38f, false),
                Triple(1.08f, 2.38f, false)
            )
        } else {
            listOf(
                Triple(-1.04f, -1.72f, true),
                Triple(1.04f, -1.72f, true),
                Triple(-1.04f, 1.56f, false),
                Triple(1.04f, 1.56f, false)
            )
        }
        for ((idx, wp) in wheelPositions.withIndex()) {
            val (wx, wz, isFront) = wp
            val wy = 0.54f + t.wheelCompression[idx.coerceAtMost(5)]
            Matrix.setIdentityM(partMat, 0)
            Matrix.multiplyMM(partMat, 0, modelMat, 0, identityAt(wx, wy, wz), 0)
            if (isFront) {
                Matrix.rotateM(partMat, 0, -t.steerAngle * 180f / PI.toFloat(), 0f, 1f, 0f)
            }
            Matrix.rotateM(partMat, 0, t.wheelSpin * 180f / PI.toFloat(), 1f, 0f, 0f)
            Matrix.rotateM(partMat, 0, 90f, 0f, 0f, 1f)
            val tireMat = partMat.clone()
            Matrix.scaleM(tireMat, 0, 1.08f, 0.44f, 1.08f)
            drawMesh(cylMesh, tireMat, 0.12f, 0.11f, 0.10f, useVertColor = 1f, gloss = 0.18f, emissive = 0f)
            val rimMat = partMat.clone()
            Matrix.scaleM(rimMat, 0, 0.58f, 0.48f, 0.58f)
            drawMesh(cylMesh, rimMat, 0.62f, 0.52f, 0.38f, useVertColor = 1f, gloss = 0.65f, emissive = 0f)
        }

        // Draw every cargo body independently in world space!
        for (c in t.cargoBodies) {
            if (c.state == CargoBodyState.LOST) continue
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, c.worldX, c.worldY, c.worldZ)
            Matrix.rotateM(modelMat, 0, -c.worldYaw * 180f / PI.toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMat, 0, c.worldPitch * 180f / PI.toFloat(), 1f, 0f, 0f)
            Matrix.rotateM(modelMat, 0, -c.worldRoll * 180f / PI.toFloat(), 0f, 0f, 1f)

            when (c.shape) {
                CargoShape.LOG -> {
                    Matrix.rotateM(modelMat, 0, 90f, 1f, 0f, 0f)
                    Matrix.scaleM(modelMat, 0, c.halfW * 2f, c.halfL * 2f, c.halfH * 2f)
                    drawMesh(cylMesh, modelMat, c.colorR, c.colorG, c.colorB, useVertColor = 1f, gloss = 0.08f, emissive = 0f)
                }
                CargoShape.BARREL -> {
                    Matrix.scaleM(modelMat, 0, c.halfW * 2f, c.halfH * 2f, c.halfL * 2f)
                    drawMesh(cylMesh, modelMat, c.colorR, c.colorG, c.colorB, useVertColor = 1f, gloss = 0.52f, emissive = 0f)
                }
                CargoShape.CRATE -> {
                    Matrix.scaleM(modelMat, 0, c.halfW * 2f, c.halfH * 2f, c.halfL * 2f)
                    drawMesh(boxMesh, modelMat, c.colorR, c.colorG, c.colorB, useVertColor = 1f, gloss = 0.30f, emissive = 0f)
                }
                CargoShape.MACHINERY -> {
                    val m2 = modelMat.clone()
                    Matrix.scaleM(modelMat, 0, c.halfW * 2f, c.halfH * 2f, c.halfL * 2f)
                    drawMesh(boxMesh, modelMat, c.colorR, c.colorG, c.colorB, useVertColor = 1f, gloss = 0.48f, emissive = 0f)
                    drawPart(boxMesh, m2, 0f, c.halfH + 0.08f, 0f, c.halfW * 1.4f, 0.16f, c.halfL * 1.2f, 0.95f, 0.72f, 0.22f, gloss = 0.55f)
                }
            }
        }
    }

    private fun drawParticles() {
        for (p in engine.particles) {
            if (!p.active) continue
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val s = p.size * (1f - t * 0.45f)
            drawBox(p.x, p.y, p.z, s, s, s, p.r, p.g, p.b, gloss = 0.05f, emissive = 0f)
        }
    }

    private fun identityAt(x: Float, y: Float, z: Float): FloatArray {
        val m = FloatArray(16)
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, x, y, z)
        return m
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        gloss: Float = 0.15f,
        emissive: Float = 0f
    ) {
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, x, y, z)
        Matrix.scaleM(partMat, 0, sx, sy, sz)
        drawMesh(boxMesh, partMat, r, g, b, useVertColor = 1f, gloss = gloss, emissive = emissive)
    }

    private fun drawCylinder(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        gloss: Float = 0.20f
    ) {
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, x, y, z)
        Matrix.scaleM(partMat, 0, sx, sy, sz)
        drawMesh(cylMesh, partMat, r, g, b, useVertColor = 1f, gloss = gloss, emissive = 0f)
    }

    private fun drawPart(
        mesh: GlMesh,
        parent: FloatArray,
        lx: Float, ly: Float, lz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        rotZ: Float = 0f,
        gloss: Float = 0.20f,
        emissive: Float = 0f
    ) {
        System.arraycopy(parent, 0, partMat, 0, 16)
        Matrix.translateM(partMat, 0, lx, ly, lz)
        if (rotZ != 0f) Matrix.rotateM(partMat, 0, rotZ, 0f, 0f, 1f)
        Matrix.scaleM(partMat, 0, sx, sy, sz)
        drawMesh(mesh, partMat, r, g, b, useVertColor = 1f, gloss = gloss, emissive = emissive)
    }

    private fun drawMesh(
        mesh: GlMesh,
        model: FloatArray,
        r: Float, g: Float, b: Float,
        useVertColor: Float,
        gloss: Float,
        emissive: Float
    ) {
        Matrix.multiplyMM(mvpMat, 0, vpMat, 0, model, 0)
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvpMat, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0)
        GLES20.glUniform3f(uTint, r, g, b)
        GLES20.glUniform1f(uUseVertColor, useVertColor)
        GLES20.glUniform1f(uGloss, gloss)
        GLES20.glUniform1f(uEmissive, emissive)

        val stride = 9 * 4
        val buf = mesh.vertexBuffer
        buf.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(aNormal)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(6)
        GLES20.glEnableVertexAttribArray(aColor)
        GLES20.glVertexAttribPointer(aColor, 3, GLES20.GL_FLOAT, false, stride, buf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)

        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aNormal)
        GLES20.glDisableVertexAttribArray(aColor)
    }
}
