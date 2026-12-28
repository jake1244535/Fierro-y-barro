package com.example.game

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.data.CargoShape
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class TruckRenderer(
    private val context: Context,
    private val engine: TruckPhysicsEngine
) : GLSurfaceView.Renderer {

    private var litProgram = 0
    private var skyProgram = 0
    private var shadowProgram = 0
    private var waterProgram = 0
    private var emissiveProgram = 0
    private var blurProgram = 0
    private var bloomCompProgram = 0
    private var decalProgram = 0
    private var beamProgram = 0
    private var weatherProgram = 0
    private var postFxProgram = 0
    private var smokeProgram = 0

    // Lit shader handles
    private var uMVP = 0
    private var uModel = 0
    private var uLightVP = 0
    private var uSunDir = 0
    private var uFogColor = 0
    private var uCamPos = 0
    private var uTint = 0
    private var uObjScale = 0
    private var uUseVertColor = 0
    private var uGloss = 0
    private var uEmissive = 0
    private var uNoiseMode = 0
    private var uMudAmount = 0
    private var uNoiseSeed = 0
    private var uShadowTex = 0
    private var uShadowEnabled = 0
    private var uClipPlaneY = 0
    private var uClipActive = 0
    private var uFogParams = 0
    private var uCamLightClip = 0
    private var uPbrParams = 0
    private var uWetness = 0
    private var uDynLightPos = 0
    private var uDynLightCol = 0
    private var uDynLightDir = 0
    private var aPos = 0
    private var aNormal = 0
    private var aColor = 0

    // Shadow shader handles
    private var uShadowMVP = 0
    private var sPos = 0

    // Water shader handles
    private var wMVP = 0
    private var wReflVP = 0
    private var wReflTex = 0
    private var wReflBlend = 0
    private var wTime = 0
    private var wMurkiness = 0
    private var wShoreStyle = 0
    private var wCamPos = 0
    private var wSunDir = 0
    private var wFogColor = 0
    private var wSkyTop = 0
    private var wSkyHorizon = 0
    private var wFogParams = 0
    private var wPos = 0
    private var wUv = 0
    private var wEdge = 0

    // Shadow map FBO (RGBA-packed RG depth — fast 512x512 universal OpenGL ES 2.0)
    private val shadowSize = 512
    private var shadowFbo = 0
    private var shadowTex = 0
    private var shadowDepthRb = 0
    private var shadowReady = false
    private var isShadowPass = false
    private var renderedFrames = 0

    // Planar reflection FBO (384x256 RGBA color + 16-bit depth — smooth & fast ES 2.0)
    private val reflW = 384
    private val reflH = 256
    private var reflFbo = 0
    private var reflTex = 0
    private var reflDepthRb = 0
    private var reflReady = false
    private var isReflectionPass = false

    // Selective emissive bloom shaders & ping-pong FBOs (288x162 linear RGBA + depth occluder buffer)
    private var eMVP = 0
    private var eColor = 0
    private var ePower = 0
    private var ePos = 0
    private var bSrcTex = 0
    private var bTexelStep = 0
    private var bPos = 0
    private var cBloomTex = 0
    private var cBloomStrength = 0
    private var cPos = 0
    private val bloomW = 288
    private val bloomH = 162
    private var bloomFboA = 0
    private var bloomTexA = 0
    private var bloomDepthRb = 0
    private var bloomFboB = 0
    private var bloomTexB = 0
    private var bloomReady = false
    private var isEmissivePass = false

    // Sky shader handles
    private var skyPos = 0
    private var uSkyTop = 0
    private var uSkyHorizon = 0
    private var uSkySunDir = 0
    private var uSkyCamFwd = 0
    private var uSkyCamRight = 0
    private var uSkyCamUp = 0
    private var uSkyTanHalfFov = 0
    private var uSkyAspect = 0
    private var uSkyTime = 0

    // Decal (contact AO / tire tracks / water ripples) handles
    private var dMVP = 0
    private var dColor = 0
    private var dMode = 0
    private var dPhase = 0
    private var dPos = 0
    private var dUv = 0

    // Volumetric headlight cone handles
    private var bmMVP = 0
    private var bmModel = 0
    private var bmColor = 0
    private var bmIntensity = 0
    private var bmCamPos = 0
    private var bmPos = 0
    private var bmNormal = 0
    private var bmT = 0

    // Weather particles handles
    private var wtMVP = 0
    private var wtMode = 0
    private var wtPos = 0
    private var wtUv = 0
    private var wtColor = 0

    // Cinematic post-FX handles
    private var pfSunScreen = 0
    private var pfSunVis = 0
    private var pfSpeedNorm = 0
    private var pfShakeNorm = 0
    private var pfAspect = 0
    private var pfTime = 0
    private var pfPostPass = 0
    private var pfDrops = 0
    private var pfPos = 0

    // Volumetric smoke billboard handles
    private var smMVP = 0
    private var smSun2D = 0
    private var smSunCol = 0
    private var smForward = 0
    private var smTime = 0
    private var smPos = 0
    private var smUv = 0
    private var smColor = 0
    private var smParam = 0

    private lateinit var boxMesh: GlMesh
    private lateinit var cylMesh: GlMesh
    private lateinit var truckCabMesh: GlMesh
    private lateinit var truckHoodMesh: GlMesh
    private lateinit var barrierMesh: GlMesh
    private lateinit var crateMesh: GlMesh
    private lateinit var siloMesh: GlMesh
    private lateinit var barrelMesh: GlMesh
    private lateinit var tireMesh: GlMesh
    private lateinit var rimMesh: GlMesh
    private lateinit var exhaustMesh: GlMesh
    private lateinit var decalQuadMesh: GlMesh
    private lateinit var headlightConeMesh: GlMesh
    private lateinit var skyQuad: FloatBuffer
    private lateinit var weatherBuf: FloatBuffer
    private lateinit var smokeBuf: FloatBuffer
    private lateinit var garageWaterZone: WaterZone
    private lateinit var garageWaterMesh: GlMesh
    private var trackMesh: GlMesh? = null
    private var trackWaterMeshes: List<Pair<WaterZone, GlMesh>> = emptyList()
    private var builtTrackId: String = ""

    private val viewMat = FloatArray(16)
    private val reflViewMat = FloatArray(16)
    private val reflVPMat = FloatArray(16)
    private val projMat = FloatArray(16)
    private val vpMat = FloatArray(16)
    private val lightViewMat = FloatArray(16)
    private val lightProjMat = FloatArray(16)
    private val lightVPMat = FloatArray(16)
    private val modelMat = FloatArray(16)
    private val partMat = FloatArray(16)
    private val mvpMat = FloatArray(16)
    private val camWorldVec = FloatArray(4)
    private val camLightClipVec = FloatArray(4)
    private val sunWorldVec = FloatArray(4)
    private val sunClipVec = FloatArray(4)
    private val dynLightPosArr = FloatArray(16)
    private val dynLightColArr = FloatArray(16)
    private val dynLightDirArr = FloatArray(12)
    private val dropsUniformArr = FloatArray(24)
    private val weatherArr = FloatArray(96 * 6 * 9)
    private val smokeArr = FloatArray(240 * 6 * 12)
    private val smokeIdx = IntArray(240)
    private val smokeDist2 = FloatArray(240)
    private var currentWetness = 0f
    private var currentFovDeg = 58f
    private var currentTanHalfFov = 0.554309f
    private var fogVolStrength = 0f
    private var fogHeightFalloff = 0.30f
    private var fogBaseY = 0f

    private var viewportW = 1
    private var viewportH = 1
    private var lastFrameNs = 0L
    private var elapsedSec = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glClearColor(0.24f, 0.14f, 0.10f, 1.0f)

        litProgram = GlShaders.compileProgram(GlShaders.LIT_VERT, GlShaders.LIT_FRAG)
        uMVP = GLES20.glGetUniformLocation(litProgram, "uMVP")
        uModel = GLES20.glGetUniformLocation(litProgram, "uModel")
        uLightVP = GLES20.glGetUniformLocation(litProgram, "uLightVP")
        uSunDir = GLES20.glGetUniformLocation(litProgram, "uSunDir")
        uFogColor = GLES20.glGetUniformLocation(litProgram, "uFogColor")
        uCamPos = GLES20.glGetUniformLocation(litProgram, "uCamPos")
        uTint = GLES20.glGetUniformLocation(litProgram, "uTint")
        uObjScale = GLES20.glGetUniformLocation(litProgram, "uObjScale")
        uUseVertColor = GLES20.glGetUniformLocation(litProgram, "uUseVertColor")
        uGloss = GLES20.glGetUniformLocation(litProgram, "uGloss")
        uEmissive = GLES20.glGetUniformLocation(litProgram, "uEmissive")
        uNoiseMode = GLES20.glGetUniformLocation(litProgram, "uNoiseMode")
        uMudAmount = GLES20.glGetUniformLocation(litProgram, "uMudAmount")
        uNoiseSeed = GLES20.glGetUniformLocation(litProgram, "uNoiseSeed")
        uShadowTex = GLES20.glGetUniformLocation(litProgram, "uShadowTex")
        uShadowEnabled = GLES20.glGetUniformLocation(litProgram, "uShadowEnabled")
        uClipPlaneY = GLES20.glGetUniformLocation(litProgram, "uClipPlaneY")
        uClipActive = GLES20.glGetUniformLocation(litProgram, "uClipActive")
        uFogParams = GLES20.glGetUniformLocation(litProgram, "uFogParams")
        uCamLightClip = GLES20.glGetUniformLocation(litProgram, "uCamLightClip")
        uPbrParams = GLES20.glGetUniformLocation(litProgram, "uPbrParams")
        uWetness = GLES20.glGetUniformLocation(litProgram, "uWetness")
        uDynLightPos = GLES20.glGetUniformLocation(litProgram, "uDynLightPos")
        uDynLightCol = GLES20.glGetUniformLocation(litProgram, "uDynLightCol")
        uDynLightDir = GLES20.glGetUniformLocation(litProgram, "uDynLightDir")
        aPos = GLES20.glGetAttribLocation(litProgram, "aPos")
        aNormal = GLES20.glGetAttribLocation(litProgram, "aNormal")
        aColor = GLES20.glGetAttribLocation(litProgram, "aColor")

        shadowProgram = GlShaders.compileProgram(GlShaders.SHADOW_VERT, GlShaders.SHADOW_FRAG)
        uShadowMVP = GLES20.glGetUniformLocation(shadowProgram, "uShadowMVP")
        sPos = GLES20.glGetAttribLocation(shadowProgram, "aPos")

        waterProgram = GlShaders.compileProgram(GlShaders.WATER_VERT, GlShaders.WATER_FRAG)
        wMVP = GLES20.glGetUniformLocation(waterProgram, "uMVP")
        wReflVP = GLES20.glGetUniformLocation(waterProgram, "uReflVP")
        wReflTex = GLES20.glGetUniformLocation(waterProgram, "uReflTex")
        wReflBlend = GLES20.glGetUniformLocation(waterProgram, "uReflBlend")
        wTime = GLES20.glGetUniformLocation(waterProgram, "uTime")
        wMurkiness = GLES20.glGetUniformLocation(waterProgram, "uMurkiness")
        wShoreStyle = GLES20.glGetUniformLocation(waterProgram, "uShoreStyle")
        wCamPos = GLES20.glGetUniformLocation(waterProgram, "uCamPos")
        wSunDir = GLES20.glGetUniformLocation(waterProgram, "uSunDir")
        wFogColor = GLES20.glGetUniformLocation(waterProgram, "uFogColor")
        wSkyTop = GLES20.glGetUniformLocation(waterProgram, "uSkyTop")
        wSkyHorizon = GLES20.glGetUniformLocation(waterProgram, "uSkyHorizon")
        wFogParams = GLES20.glGetUniformLocation(waterProgram, "uFogParams")
        wPos = GLES20.glGetAttribLocation(waterProgram, "aPos")
        wUv = GLES20.glGetAttribLocation(waterProgram, "aUv")
        wEdge = GLES20.glGetAttribLocation(waterProgram, "aEdge")

        skyProgram = GlShaders.compileProgram(GlShaders.SKY_VERT, GlShaders.SKY_FRAG)
        skyPos = GLES20.glGetAttribLocation(skyProgram, "aPos")
        uSkyTop = GLES20.glGetUniformLocation(skyProgram, "uSkyTop")
        uSkyHorizon = GLES20.glGetUniformLocation(skyProgram, "uSkyHorizon")
        uSkySunDir = GLES20.glGetUniformLocation(skyProgram, "uSunDir")
        uSkyCamFwd = GLES20.glGetUniformLocation(skyProgram, "uCamFwd")
        uSkyCamRight = GLES20.glGetUniformLocation(skyProgram, "uCamRight")
        uSkyCamUp = GLES20.glGetUniformLocation(skyProgram, "uCamUp")
        uSkyTanHalfFov = GLES20.glGetUniformLocation(skyProgram, "uTanHalfFov")
        uSkyAspect = GLES20.glGetUniformLocation(skyProgram, "uAspect")
        uSkyTime = GLES20.glGetUniformLocation(skyProgram, "uSkyTime")

        emissiveProgram = GlShaders.compileProgram(GlShaders.EMISSIVE_VERT, GlShaders.EMISSIVE_FRAG)
        eMVP = GLES20.glGetUniformLocation(emissiveProgram, "uEmissiveMVP")
        eColor = GLES20.glGetUniformLocation(emissiveProgram, "uEmissiveColor")
        ePower = GLES20.glGetUniformLocation(emissiveProgram, "uEmissivePower")
        ePos = GLES20.glGetAttribLocation(emissiveProgram, "aPos")

        blurProgram = GlShaders.compileProgram(GlShaders.BLOOM_QUAD_VERT, GlShaders.BLUR_FRAG)
        bSrcTex = GLES20.glGetUniformLocation(blurProgram, "uSrcTex")
        bTexelStep = GLES20.glGetUniformLocation(blurProgram, "uTexelStep")
        bPos = GLES20.glGetAttribLocation(blurProgram, "aPos")

        bloomCompProgram = GlShaders.compileProgram(GlShaders.BLOOM_QUAD_VERT, GlShaders.BLOOM_COMP_FRAG)
        cBloomTex = GLES20.glGetUniformLocation(bloomCompProgram, "uBloomTex")
        cBloomStrength = GLES20.glGetUniformLocation(bloomCompProgram, "uBloomStrength")
        cPos = GLES20.glGetAttribLocation(bloomCompProgram, "aPos")

        decalProgram = GlShaders.compileProgram(VfxShaders.DECAL_VERT, VfxShaders.DECAL_FRAG)
        dMVP = GLES20.glGetUniformLocation(decalProgram, "uDecalMVP")
        dColor = GLES20.glGetUniformLocation(decalProgram, "uDecalColor")
        dMode = GLES20.glGetUniformLocation(decalProgram, "uDecalMode")
        dPhase = GLES20.glGetUniformLocation(decalProgram, "uDecalPhase")
        dPos = GLES20.glGetAttribLocation(decalProgram, "aPos")
        dUv = GLES20.glGetAttribLocation(decalProgram, "aUv")

        beamProgram = GlShaders.compileProgram(VfxShaders.BEAM_VERT, VfxShaders.BEAM_FRAG)
        bmMVP = GLES20.glGetUniformLocation(beamProgram, "uBeamMVP")
        bmModel = GLES20.glGetUniformLocation(beamProgram, "uBeamModel")
        bmColor = GLES20.glGetUniformLocation(beamProgram, "uBeamColor")
        bmIntensity = GLES20.glGetUniformLocation(beamProgram, "uBeamIntensity")
        bmCamPos = GLES20.glGetUniformLocation(beamProgram, "uBeamCamPos")
        bmPos = GLES20.glGetAttribLocation(beamProgram, "aPos")
        bmNormal = GLES20.glGetAttribLocation(beamProgram, "aNormal")
        bmT = GLES20.glGetAttribLocation(beamProgram, "aT")

        weatherProgram = GlShaders.compileProgram(VfxShaders.WEATHER_VERT, VfxShaders.WEATHER_FRAG)
        wtMVP = GLES20.glGetUniformLocation(weatherProgram, "uWeatherMVP")
        wtMode = GLES20.glGetUniformLocation(weatherProgram, "uWeatherMode")
        wtPos = GLES20.glGetAttribLocation(weatherProgram, "aPos")
        wtUv = GLES20.glGetAttribLocation(weatherProgram, "aUv")
        wtColor = GLES20.glGetAttribLocation(weatherProgram, "aColor")

        postFxProgram = GlShaders.compileProgram(VfxShaders.POST_FX_VERT, VfxShaders.POST_FX_FRAG)
        pfSunScreen = GLES20.glGetUniformLocation(postFxProgram, "uSunScreen")
        pfSunVis = GLES20.glGetUniformLocation(postFxProgram, "uSunVis")
        pfSpeedNorm = GLES20.glGetUniformLocation(postFxProgram, "uSpeedNorm")
        pfShakeNorm = GLES20.glGetUniformLocation(postFxProgram, "uShakeNorm")
        pfAspect = GLES20.glGetUniformLocation(postFxProgram, "uAspect")
        pfTime = GLES20.glGetUniformLocation(postFxProgram, "uTime")
        pfPostPass = GLES20.glGetUniformLocation(postFxProgram, "uPostPass")
        pfDrops = GLES20.glGetUniformLocation(postFxProgram, "uDrops")
        pfPos = GLES20.glGetAttribLocation(postFxProgram, "aPos")

        smokeProgram = GlShaders.compileProgram(VfxShaders.SMOKE_VERT, VfxShaders.SMOKE_FRAG)
        smMVP = GLES20.glGetUniformLocation(smokeProgram, "uSmokeMVP")
        smSun2D = GLES20.glGetUniformLocation(smokeProgram, "uSmokeSun2D")
        smSunCol = GLES20.glGetUniformLocation(smokeProgram, "uSmokeSunCol")
        smForward = GLES20.glGetUniformLocation(smokeProgram, "uSmokeForward")
        smTime = GLES20.glGetUniformLocation(smokeProgram, "uSmokeTime")
        smPos = GLES20.glGetAttribLocation(smokeProgram, "aPos")
        smUv = GLES20.glGetAttribLocation(smokeProgram, "aUv")
        smColor = GLES20.glGetAttribLocation(smokeProgram, "aColor")
        smParam = GLES20.glGetAttribLocation(smokeProgram, "aParam")

        initShadowFbo()
        initReflectionFbo()
        initBloomFbos()

        boxMesh = GlGeometry.buildBox()
        cylMesh = GlGeometry.buildCylinder(14)
        truckCabMesh = ObjModelLoader.loadFromAssets(context, "models/truck_cab.obj") ?: boxMesh
        truckHoodMesh = ObjModelLoader.loadFromAssets(context, "models/truck_hood.obj") ?: boxMesh
        barrierMesh = ObjModelLoader.loadFromAssets(context, "models/jersey_barrier.obj") ?: boxMesh
        crateMesh = ObjModelLoader.loadFromAssets(context, "models/cargo_crate.obj") ?: boxMesh
        siloMesh = ObjModelLoader.loadFromAssets(context, "models/silo_dome.obj") ?: ObjModelLoader.buildSiloDomeMesh()
        barrelMesh = ObjModelLoader.loadFromAssets(context, "models/barrel_ribbed.obj") ?: ObjModelLoader.buildBarrelRibbedMesh()
        tireMesh = ObjModelLoader.loadFromAssets(context, "models/wheel_tire.obj") ?: ObjModelLoader.buildMudTireMesh()
        rimMesh = ObjModelLoader.loadFromAssets(context, "models/wheel_rim.obj") ?: ObjModelLoader.buildDeepRimMesh()
        exhaustMesh = ObjModelLoader.loadFromAssets(context, "models/exhaust_stack.obj") ?: ObjModelLoader.buildExhaustStackMesh()
        decalQuadMesh = VfxShaders.buildDecalQuad()
        headlightConeMesh = VfxShaders.buildHeadlightConeMesh(14)
        skyQuad = GlGeometry.buildFullscreenQuad()
        weatherBuf = ByteBuffer.allocateDirect(weatherArr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        smokeBuf = ByteBuffer.allocateDirect(smokeArr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        garageWaterZone = WaterZone(
            centerX = 0f,
            centerZ = 0f,
            waterY = 0.022f,
            yaw = 0f,
            halfW = 24f,
            halfL = 24f,
            murkiness = 0.48f,
            shoreStyle = 1f
        )
        garageWaterMesh = GlGeometry.buildWaterQuad(garageWaterZone, segX = 6, segZ = 6)
        trackMesh = null
        trackWaterMeshes = emptyList()
        builtTrackId = ""
        renderedFrames = 0
        lastFrameNs = System.nanoTime()
    }

    private fun initShadowFbo() {
        shadowReady = false
        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        shadowFbo = fbos[0]

        val texs = IntArray(1)
        GLES20.glGenTextures(1, texs, 0)
        shadowTex = texs[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTex)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            shadowSize, shadowSize, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val rbs = IntArray(1)
        GLES20.glGenRenderbuffers(1, rbs, 0)
        shadowDepthRb = rbs[0]
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, shadowDepthRb)
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, shadowSize, shadowSize)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, shadowTex, 0)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, shadowDepthRb)

        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        shadowReady = (status == GLES20.GL_FRAMEBUFFER_COMPLETE)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0)
    }

    private fun initReflectionFbo() {
        reflReady = false
        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        reflFbo = fbos[0]

        val texs = IntArray(1)
        GLES20.glGenTextures(1, texs, 0)
        reflTex = texs[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, reflTex)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            reflW, reflH, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val rbs = IntArray(1)
        GLES20.glGenRenderbuffers(1, rbs, 0)
        reflDepthRb = rbs[0]
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, reflDepthRb)
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, reflW, reflH)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, reflFbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, reflTex, 0)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, reflDepthRb)

        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        reflReady = (status == GLES20.GL_FRAMEBUFFER_COMPLETE)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0)
    }

    private fun initBloomFbos() {
        bloomReady = false
        val fbos = IntArray(2)
        GLES20.glGenFramebuffers(2, fbos, 0)
        bloomFboA = fbos[0]
        bloomFboB = fbos[1]

        val texs = IntArray(2)
        GLES20.glGenTextures(2, texs, 0)
        bloomTexA = texs[0]
        bloomTexB = texs[1]
        for (tId in texs) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tId)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                bloomW, bloomH, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        val rbs = IntArray(1)
        GLES20.glGenRenderbuffers(1, rbs, 0)
        bloomDepthRb = rbs[0]
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, bloomDepthRb)
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, bloomW, bloomH)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, bloomTexA, 0)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, bloomDepthRb)
        val okA = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboB)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, bloomTexB, 0)
        val okB = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE

        bloomReady = okA && okB
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        Matrix.perspectiveM(projMat, 0, 58f, aspect, 0.4f, 340f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now
        elapsedSec += dt

        engine.step(dt)
        val track = engine.track
        if (!engine.isGarageMode && (trackMesh == null || builtTrackId != track.id)) {
            trackMesh = GlGeometry.buildTrackMesh(track)
            trackWaterMeshes = track.waterZones.map { z -> z to GlGeometry.buildWaterQuad(z, segX = 6, segZ = 6) }
            builtTrackId = track.id
        }

        val trucksSnapshot = engine.trucks.toList()

        // Pick active planar reflection plane for this frame
        val activeWaterZone: WaterZone? = if (engine.isGarageMode) {
            garageWaterZone
        } else {
            var best: WaterZone? = null
            var bestDistSq = 150f * 150f
            for ((z, _) in trackWaterMeshes) {
                val dx = z.centerX - engine.camLookX
                val dz = z.centerZ - engine.camLookZ
                val d2 = dx * dx + dz * dz
                if (d2 < bestDistSq && engine.camY > z.waterY + 0.15f) {
                    bestDistSq = d2
                    best = z
                }
            }
            best
        }

        // Skip offscreen shadow & reflection passes on frame 0 so SurfaceSyncGroup receives the first frame immediately
        val useShadows = shadowReady && renderedFrames > 0
        if (useShadows) {
            renderShadowPass(track, trucksSnapshot)
        }
        val useReflection = reflReady && renderedFrames > 0 && activeWaterZone != null
        if (useReflection && activeWaterZone != null) {
            renderReflectionPass(track, trucksSnapshot, activeWaterZone.waterY, useShadows)
        }
        renderedFrames++

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Dynamic speed-sense FOV + Camera Matrices + 3D Volumetric Cloud Sunset Sky
        val targetFov = if (engine.isGarageMode) 56f else 58f + engine.speedNorm * 7.5f
        currentFovDeg += (targetFov - currentFovDeg) * (dt * 6f).coerceAtMost(1f)
        currentTanHalfFov = tan((currentFovDeg * 0.5f) * PI.toFloat() / 180f)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        Matrix.perspectiveM(projMat, 0, currentFovDeg, aspect, 0.4f, 340f)

        Matrix.setLookAtM(
            viewMat, 0,
            engine.camX, engine.camY, engine.camZ,
            engine.camLookX, engine.camLookY, engine.camLookZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMat, 0, projMat, 0, viewMat, 0)
        drawSky(track, viewMat)

        // Situational volumetric fog: thickest in humid swamp basins & refinery dips, light in garage & quarry ridges
        if (renderedFrames <= 1) {
            fogVolStrength = 0f
        } else if (engine.isGarageMode) {
            fogVolStrength = 0.42f
            fogHeightFalloff = 0.46f
            fogBaseY = 0.0f
        } else {
            val basinBonus = if (activeWaterZone != null) {
                val dx = activeWaterZone.centerX - engine.camLookX
                val dz = activeWaterZone.centerZ - engine.camLookZ
                val d = kotlin.math.sqrt(dx * dx + dz * dz)
                (1f - (d / 48f)).coerceIn(0f, 1f) * 0.35f
            } else 0f
            val lowElevBonus = ((-engine.camLookY) * 0.08f).coerceIn(0f, 0.30f)
            when (track.id) {
                "pantano" -> {
                    fogVolStrength = (0.95f + basinBonus + lowElevBonus).coerceAtMost(1.45f)
                    fogHeightFalloff = 0.26f
                    fogBaseY = activeWaterZone?.waterY ?: (engine.camLookY - 1.4f)
                }
                "refineria" -> {
                    fogVolStrength = (0.78f + basinBonus * 0.85f + lowElevBonus).coerceAtMost(1.28f)
                    fogHeightFalloff = 0.22f
                    fogBaseY = activeWaterZone?.waterY ?: (engine.camLookY - 1.6f)
                }
                else -> {
                    // Quarry ("cantera"): subtle sunset dust mist mainly in low valleys
                    fogVolStrength = (0.40f + basinBonus * 0.7f + lowElevBonus).coerceAtMost(0.95f)
                    fogHeightFalloff = 0.34f
                    fogBaseY = activeWaterZone?.waterY ?: (engine.camLookY - 1.8f)
                }
            }
        }
        camWorldVec[0] = engine.camX
        camWorldVec[1] = engine.camY
        camWorldVec[2] = engine.camZ
        camWorldVec[3] = 1f
        Matrix.multiplyMV(camLightClipVec, 0, lightVPMat, 0, camWorldVec, 0)

        GLES20.glUseProgram(litProgram)
        GLES20.glUniform3f(uSunDir, track.sunDirX, track.sunDirY, track.sunDirZ)
        GLES20.glUniform3f(uFogColor, track.fogR, track.fogG, track.fogB)
        GLES20.glUniform3f(uCamPos, engine.camX, engine.camY, engine.camZ)
        GLES20.glUniformMatrix4fv(uLightVP, 1, false, lightVPMat, 0)
        GLES20.glUniform1f(uClipPlaneY, -9999f)
        GLES20.glUniform1f(uClipActive, 0f)
        GLES20.glUniform4f(uFogParams, fogVolStrength, fogHeightFalloff, fogBaseY, elapsedSec)
        GLES20.glUniform4f(uCamLightClip, camLightClipVec[0], camLightClipVec[1], camLightClipVec[2], camLightClipVec[3])
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTex)
        GLES20.glUniform1i(uShadowTex, 0)
        GLES20.glUniform1f(uShadowEnabled, if (useShadows) 1f else 0f)
        uploadDynamicLights(track, trucksSnapshot)

        // 3. Environment (Garage pad OR Racing Track + industrial props)
        currentWetness = 0f
        if (engine.isGarageMode) {
            drawGarageEnvironment()
        } else {
            val tMesh = trackMesh
            if (tMesh != null) {
                Matrix.setIdentityM(modelMat, 0)
                drawMesh(tMesh, modelMat, 1f, 1f, 1f, useVertColor = 1f, gloss = 0.28f, emissive = 0f, material = PbrMaterials.TERRAIN_MUD)
            }
            drawTrackProps(track)
        }

        // 3b. Soft contact ambient occlusion discs under props/trucks + persistent tire tracks
        if (renderedFrames > 1) {
            drawContactShadowsAndTracks(track, trucksSnapshot)
        }

        // 4. Render all trucks + cargo (with dynamic water wetness)
        GLES20.glUseProgram(litProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTex)
        for (t in trucksSnapshot) {
            currentWetness = t.wetness
            drawTruck(t)
        }
        currentWetness = 0f

        // 5. Planar Reflection Water Sheets + expanding water wake ripples
        drawWaterZones(track, activeWaterZone, useReflection)
        if (renderedFrames > 1) {
            drawWaterRipples()
        }

        // 6. Particles: opaque mud clods + volumetric FBM billboard smoke plumes
        GLES20.glUseProgram(litProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTex)
        drawParticles()
        if (renderedFrames > 1) {
            drawVolumetricSmoke(track)
        }

        // 6b. Volumetric headlight cones + ambient track weather (rain / embers / sunset dust motes)
        if (renderedFrames > 1) {
            drawHeadlightCones(track, trucksSnapshot)
            drawWeatherParticles(track)
        }

        // 7. Selective depth-occluded emissive bloom (headlights, markers, brake lights, floodlamps, posts)
        if (bloomReady && renderedFrames > 1) {
            renderAndCompositeBloom(track, trucksSnapshot)
        }

        // 8. Cinematic Post-FX (lens flare, speed lines, chromatic edge, vignette & lens droplets)
        if (renderedFrames > 1) {
            drawPostFx(track)
        }
    }

    private fun renderAndCompositeBloom(track: TrackData, trucksSnapshot: List<TruckEntity>) {
        // Pass A: Render depth occluders + emissive lights only into bloomFboA
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA)
        GLES20.glViewport(0, 0, bloomW, bloomH)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glClearColor(0.24f, 0.14f, 0.10f, 1.0f)

        GLES20.glUseProgram(emissiveProgram)
        isEmissivePass = true
        if (engine.isGarageMode) {
            drawGarageEnvironment()
        } else {
            val tMesh = trackMesh
            if (tMesh != null) {
                Matrix.setIdentityM(modelMat, 0)
                drawMesh(tMesh, modelMat, 1f, 1f, 1f, useVertColor = 1f, gloss = 0.28f, emissive = 0f, material = PbrMaterials.TERRAIN_MUD)
            }
            drawTrackProps(track)
        }
        for (t in trucksSnapshot) {
            drawTruck(t)
        }
        isEmissivePass = false
        GLES20.glColorMask(true, true, true, true)

        // Pass B: Two-iteration separable Gaussian blur (tight core + wide sunset halo)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(blurProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1i(bSrcTex, 0)

        skyQuad.position(0)
        GLES20.glEnableVertexAttribArray(bPos)
        GLES20.glVertexAttribPointer(bPos, 2, GLES20.GL_FLOAT, false, 8, skyQuad)

        val invW = 1f / bloomW.toFloat()
        val invH = 1f / bloomH.toFloat()
        val radii = floatArrayOf(1.1f, 2.35f)
        for (r in radii) {
            // Horizontal: A -> B
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboB)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomTexA)
            GLES20.glUniform2f(bTexelStep, invW * r, 0f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            // Vertical: B -> A
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomTexB)
            GLES20.glUniform2f(bTexelStep, 0f, invH * r)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
        GLES20.glDisableVertexAttribArray(bPos)

        // Pass C: Soft additive composite back onto main framebuffer
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)

        GLES20.glUseProgram(bloomCompProgram)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomTexA)
        GLES20.glUniform1i(cBloomTex, 0)
        GLES20.glUniform1f(cBloomStrength, if (engine.isGarageMode) 1.35f else 1.55f)

        skyQuad.position(0)
        GLES20.glEnableVertexAttribArray(cPos)
        GLES20.glVertexAttribPointer(cPos, 2, GLES20.GL_FLOAT, false, 8, skyQuad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(cPos)

        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun renderReflectionPass(
        track: TrackData,
        trucksSnapshot: List<TruckEntity>,
        waterY: Float,
        useShadows: Boolean
    ) {
        val reflCamY = 2f * waterY - engine.camY
        val reflLookY = 2f * waterY - engine.camLookY
        Matrix.setLookAtM(
            reflViewMat, 0,
            engine.camX, reflCamY, engine.camZ,
            engine.camLookX, reflLookY, engine.camLookZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(reflVPMat, 0, projMat, 0, reflViewMat, 0)

        // Temporarily swap vpMat so drawPart/drawMesh render into the mirrored camera
        val savedVp = vpMat.clone()
        System.arraycopy(reflVPMat, 0, vpMat, 0, 16)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, reflFbo)
        GLES20.glViewport(0, 0, reflW, reflH)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        drawSky(track, reflViewMat)

        GLES20.glUseProgram(litProgram)
        GLES20.glUniform3f(uSunDir, track.sunDirX, track.sunDirY, track.sunDirZ)
        GLES20.glUniform3f(uFogColor, track.fogR, track.fogG, track.fogB)
        GLES20.glUniform3f(uCamPos, engine.camX, reflCamY, engine.camZ)
        GLES20.glUniformMatrix4fv(uLightVP, 1, false, lightVPMat, 0)
        GLES20.glUniform1f(uClipPlaneY, waterY)
        GLES20.glUniform1f(uClipActive, 1f)
        GLES20.glUniform4f(uFogParams, 0f, 0.3f, 0f, elapsedSec)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, shadowTex)
        GLES20.glUniform1i(uShadowTex, 0)
        GLES20.glUniform1f(uShadowEnabled, if (useShadows) 1f else 0f)
        uploadDynamicLights(track, trucksSnapshot)

        isReflectionPass = true
        currentWetness = 0f
        if (engine.isGarageMode) {
            drawGarageEnvironment()
        } else {
            val tMesh = trackMesh
            if (tMesh != null) {
                Matrix.setIdentityM(modelMat, 0)
                drawMesh(tMesh, modelMat, 1f, 1f, 1f, useVertColor = 1f, gloss = 0.28f, emissive = 0f, material = PbrMaterials.TERRAIN_MUD)
            }
            drawTrackProps(track)
        }
        for (t in trucksSnapshot) {
            drawTruck(t)
        }
        isReflectionPass = false

        System.arraycopy(savedVp, 0, vpMat, 0, 16)
    }

    private fun drawWaterZones(track: TrackData, activeWaterZone: WaterZone?, useReflection: Boolean) {
        val list = if (engine.isGarageMode) {
            listOf(garageWaterZone to garageWaterMesh)
        } else {
            trackWaterMeshes
        }
        if (list.isEmpty()) return

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)

        GLES20.glUseProgram(waterProgram)
        GLES20.glUniformMatrix4fv(wMVP, 1, false, vpMat, 0)
        GLES20.glUniformMatrix4fv(wReflVP, 1, false, reflVPMat, 0)
        GLES20.glUniform1f(wTime, elapsedSec)
        GLES20.glUniform3f(wCamPos, engine.camX, engine.camY, engine.camZ)
        GLES20.glUniform3f(wSunDir, track.sunDirX, track.sunDirY, track.sunDirZ)
        GLES20.glUniform3f(wFogColor, track.fogR, track.fogG, track.fogB)
        GLES20.glUniform3f(wSkyTop, track.skyTopR, track.skyTopG, track.skyTopB)
        GLES20.glUniform3f(wSkyHorizon, track.skyHorizonR, track.skyHorizonG, track.skyHorizonB)
        GLES20.glUniform4f(wFogParams, fogVolStrength, fogHeightFalloff, fogBaseY, elapsedSec)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, reflTex)
        GLES20.glUniform1i(wReflTex, 1)

        val stride = 6 * 4
        val activeY = activeWaterZone?.waterY ?: 0f
        for ((zone, mesh) in list) {
            val dx = zone.centerX - engine.camX
            val dz = zone.centerZ - engine.camZ
            if (!engine.isGarageMode && dx * dx + dz * dz > 195f * 195f) continue

            val heightDiff = kotlin.math.abs(zone.waterY - activeY)
            val reflBlend = if (!useReflection) {
                0f
            } else {
                (1f - (heightDiff / 1.4f)).coerceIn(0f, 1f)
            }
            GLES20.glUniform1f(wReflBlend, reflBlend)
            GLES20.glUniform1f(wMurkiness, zone.murkiness)
            GLES20.glUniform1f(wShoreStyle, zone.shoreStyle)

            val buf = mesh.vertexBuffer
            buf.position(0)
            GLES20.glEnableVertexAttribArray(wPos)
            GLES20.glVertexAttribPointer(wPos, 3, GLES20.GL_FLOAT, false, stride, buf)
            buf.position(3)
            GLES20.glEnableVertexAttribArray(wUv)
            GLES20.glVertexAttribPointer(wUv, 2, GLES20.GL_FLOAT, false, stride, buf)
            buf.position(5)
            GLES20.glEnableVertexAttribArray(wEdge)
            GLES20.glVertexAttribPointer(wEdge, 1, GLES20.GL_FLOAT, false, stride, buf)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)

            GLES20.glDisableVertexAttribArray(wPos)
            GLES20.glDisableVertexAttribArray(wUv)
            GLES20.glDisableVertexAttribArray(wEdge)
        }

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun renderShadowPass(track: TrackData, trucksSnapshot: List<TruckEntity>) {
        // Compute tight directional orthographic light box snapped to texel grid
        val halfSpan = if (engine.isGarageMode) 18f else 42f
        val snap = (halfSpan * 2f) / shadowSize.toFloat()
        val fx = kotlin.math.floor(engine.camLookX / snap) * snap
        val fy = engine.camLookY
        val fz = kotlin.math.floor(engine.camLookZ / snap) * snap

        val sl = kotlin.math.sqrt(
            track.sunDirX * track.sunDirX +
                track.sunDirY * track.sunDirY +
                track.sunDirZ * track.sunDirZ
        ).coerceAtLeast(0.001f)
        val sdx = track.sunDirX / sl
        val sdy = track.sunDirY / sl
        val sdz = track.sunDirZ / sl

        Matrix.orthoM(lightProjMat, 0, -halfSpan, halfSpan, -halfSpan, halfSpan, 4f, 185f)
        Matrix.setLookAtM(
            lightViewMat, 0,
            fx + sdx * 85f, fy + sdy * 85f, fz + sdz * 85f,
            fx, fy, fz,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(lightVPMat, 0, lightProjMat, 0, lightViewMat, 0)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFbo)
        GLES20.glViewport(0, 0, shadowSize, shadowSize)
        GLES20.glClearColor(1f, 1f, 1f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glClearColor(0.24f, 0.14f, 0.10f, 1.0f)

        GLES20.glUseProgram(shadowProgram)
        isShadowPass = true
        if (engine.isGarageMode) {
            drawGarageEnvironment()
        } else {
            drawTrackProps(track)
        }
        for (t in trucksSnapshot) {
            drawTruck(t)
        }
        isShadowPass = false
    }

    private fun drawSky(track: TrackData, viewMatrix: FloatArray) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(skyProgram)
        GLES20.glUniform3f(uSkyTop, track.skyTopR, track.skyTopG, track.skyTopB)
        GLES20.glUniform3f(uSkyHorizon, track.skyHorizonR, track.skyHorizonG, track.skyHorizonB)
        GLES20.glUniform3f(uSkySunDir, track.sunDirX, track.sunDirY, track.sunDirZ)
        // Extract orthonormal world-space camera basis from LookAt view matrix rows
        GLES20.glUniform3f(uSkyCamRight, viewMatrix[0], viewMatrix[4], viewMatrix[8])
        GLES20.glUniform3f(uSkyCamUp, viewMatrix[1], viewMatrix[5], viewMatrix[9])
        GLES20.glUniform3f(uSkyCamFwd, -viewMatrix[2], -viewMatrix[6], -viewMatrix[10])
        GLES20.glUniform1f(uSkyTanHalfFov, currentTanHalfFov)
        GLES20.glUniform1f(uSkyAspect, viewportW.toFloat() / viewportH.toFloat())
        GLES20.glUniform1f(uSkyTime, elapsedSec)

        skyQuad.position(0)
        GLES20.glEnableVertexAttribArray(skyPos)
        GLES20.glVertexAttribPointer(skyPos, 2, GLES20.GL_FLOAT, false, 8, skyQuad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(skyPos)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawGarageEnvironment() {
        if (!isShadowPass && !isReflectionPass) {
            // Expansive muddy horizon ground lowered slightly so the flooded yard water plane sits cleanly above it
            drawBox(0f, -0.39f, 0f, 180f, 0.7f, 180f, 0.24f, 0.16f, 0.11f, gloss = 0.24f, noiseMode = 0f, noiseSeed = 1.0f, material = PbrMaterials.GROUND_DIRT)
            // Raised industrial concrete showcase pad (top at y = +0.04f, dry above water at y = +0.022f)
            drawBox(0f, -0.05f, 0f, 11.5f, 0.18f, 11.5f, 0.32f, 0.28f, 0.25f, gloss = 0.32f, noiseMode = 4f, mudAmount = 0.22f, noiseSeed = 2.4f, material = PbrMaterials.CONCRETE)
        }
        // Hazard perimeter rim (weathered concrete/paint + normal map)
        drawBox(0f, -0.03f, 5.85f, 12.0f, 0.16f, 0.35f, 0.85f, 0.42f, 0.12f, gloss = 0.25f, noiseMode = 4f, mudAmount = 0.28f, noiseSeed = 3.1f, material = PbrMaterials.CONCRETE)
        drawBox(0f, -0.03f, -5.85f, 12.0f, 0.16f, 0.35f, 0.85f, 0.42f, 0.12f, gloss = 0.25f, noiseMode = 4f, mudAmount = 0.28f, noiseSeed = 3.7f, material = PbrMaterials.CONCRETE)
        // Sculpted domed industrial silos behind pad (riveted rusted steel + PBR metallic-roughness)
        drawModel(siloMesh, -11f, 6.7f, -14f, 5.8f, 13.4f, 5.8f, 0.34f, 0.26f, 0.22f, gloss = 0.32f, noiseMode = 1f, mudAmount = 0.35f, noiseSeed = 4.2f, material = PbrMaterials.RUSTED_STRUCTURE)
        drawModel(siloMesh, -5.2f, 5.2f, -15.5f, 4.6f, 10.4f, 4.6f, 0.30f, 0.24f, 0.20f, gloss = 0.32f, noiseMode = 1f, mudAmount = 0.35f, noiseSeed = 5.6f, material = PbrMaterials.RUSTED_STRUCTURE)
        drawModel(siloMesh, 11.5f, 7.4f, -12f, 6.2f, 14.8f, 6.2f, 0.36f, 0.27f, 0.21f, gloss = 0.32f, noiseMode = 1f, mudAmount = 0.30f, noiseSeed = 6.9f, material = PbrMaterials.RUSTED_STRUCTURE)
        // Twin floodlight poles + fluted emissive lamp lenses
        drawBox(-6.5f, 3.2f, -6.5f, 0.25f, 6.4f, 0.25f, 0.20f, 0.18f, 0.17f, gloss = 0.38f, noiseMode = 1f, mudAmount = 0.20f, noiseSeed = 7.3f, material = PbrMaterials.RAW_STEEL)
        drawBox(-6.5f, 6.3f, -6.2f, 1.1f, 0.35f, 0.35f, 1.0f, 0.78f, 0.42f, gloss = 0.85f, emissive = 0.85f, noiseMode = 5f, mudAmount = 0.12f, noiseSeed = 7.8f, material = PbrMaterials.GLASS_EMISSIVE)
        drawBox(6.5f, 3.2f, -6.5f, 0.25f, 6.4f, 0.25f, 0.20f, 0.18f, 0.17f, gloss = 0.38f, noiseMode = 1f, mudAmount = 0.20f, noiseSeed = 8.1f, material = PbrMaterials.RAW_STEEL)
        drawBox(6.5f, 6.3f, -6.2f, 1.1f, 0.35f, 0.35f, 1.0f, 0.78f, 0.42f, gloss = 0.85f, emissive = 0.85f, noiseMode = 5f, mudAmount = 0.12f, noiseSeed = 8.6f, material = PbrMaterials.GLASS_EMISSIVE)
        // Sculpted ribbed 55-gallon steel barrels (flared chimes, hoops, clearcoat paint & rust)
        drawModel(barrelMesh, 4.6f, 0.55f, 3.8f, 0.74f, 1.1f, 0.74f, 0.18f, 0.38f, 0.52f, gloss = 0.50f, noiseMode = 6f, mudAmount = 0.32f, noiseSeed = 9.2f, material = PbrMaterials.DRUM_PAINTED)
        drawModel(barrelMesh, 3.8f, 0.55f, 4.3f, 0.74f, 1.1f, 0.74f, 0.76f, 0.32f, 0.12f, gloss = 0.48f, noiseMode = 6f, mudAmount = 0.36f, noiseSeed = 10.5f, material = PbrMaterials.DRUM_PAINTED)
        // Industrial shipping crate accent in garage yard
        drawModel(crateMesh, -4.4f, 0.52f, 3.7f, 1.15f, 1.04f, 1.0f, 0.56f, 0.38f, 0.22f, gloss = 0.30f, noiseMode = 3f, mudAmount = 0.25f, noiseSeed = 11.4f, material = PbrMaterials.PAINTED_CRATE)
    }

    private fun drawTrackProps(track: TrackData) {
        val cx = engine.camX
        val cz = engine.camZ
        for ((idx, p) in track.props.withIndex()) {
            val dx = p.x - cx
            val dz = p.z - cz
            if (dx * dx + dz * dz > 190f * 190f) continue

            val pSeed = ((idx * 1.73f) % 47f) + 0.5f
            val pMud = if (track.id == "pantano") 0.55f else if (track.id == "refineria") 0.30f else 0.38f

            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, p.x, p.y, p.z)
            Matrix.rotateM(modelMat, 0, (-p.yaw * 180f / PI.toFloat()), 0f, 1f, 0f)

            when (p.kind) {
                PropKind.SILO -> {
                    drawPart(siloMesh, modelMat, 0f, 6.7f * p.scale, 0f, 5.4f * p.scale, 13.4f * p.scale, 5.4f * p.scale, p.tintR, p.tintG, p.tintB, gloss = 0.32f, noiseMode = 1f, mudAmount = pMud, noiseSeed = pSeed, material = PbrMaterials.RUSTED_STRUCTURE)
                }
                PropKind.CRANE -> {
                    drawPart(boxMesh, modelMat, 0f, 9f * p.scale, 0f, 1.6f, 18f * p.scale, 1.6f, 0.58f, 0.34f, 0.12f, gloss = 0.48f, noiseMode = 1f, mudAmount = pMud * 0.8f, noiseSeed = pSeed, material = PbrMaterials.PAINTED_MACHINERY)
                    drawPart(boxMesh, modelMat, 4.5f * p.scale, 17.5f * p.scale, 0f, 12f * p.scale, 1.1f, 1.2f, 0.64f, 0.38f, 0.14f, gloss = 0.48f, noiseMode = 1f, mudAmount = pMud * 0.4f, noiseSeed = pSeed + 0.7f, material = PbrMaterials.PAINTED_MACHINERY)
                }
                PropKind.GANTRY -> {
                    val span = 16.5f * p.scale
                    drawPart(boxMesh, modelMat, -span * 0.5f, 4.4f, 0f, 0.9f, 8.8f, 0.9f, 0.24f, 0.20f, 0.18f, gloss = 0.34f, noiseMode = 1f, mudAmount = pMud, noiseSeed = pSeed, material = PbrMaterials.RUSTED_STRUCTURE)
                    drawPart(boxMesh, modelMat, span * 0.5f, 4.4f, 0f, 0.9f, 8.8f, 0.9f, 0.24f, 0.20f, 0.18f, gloss = 0.34f, noiseMode = 1f, mudAmount = pMud, noiseSeed = pSeed + 0.3f, material = PbrMaterials.RUSTED_STRUCTURE)
                    drawPart(boxMesh, modelMat, 0f, 8.2f, 0f, span + 1.0f, 1.25f, 1.1f, p.tintR, p.tintG, p.tintB, gloss = 0.45f, emissive = 0.12f, noiseMode = 1f, mudAmount = pMud * 0.5f, noiseSeed = pSeed + 0.6f, material = PbrMaterials.PAINTED_MACHINERY)
                    drawPart(boxMesh, modelMat, -3.5f, 7.6f, 0.6f, 0.8f, 0.4f, 0.3f, 1.0f, 0.82f, 0.42f, gloss = 0.85f, emissive = 0.8f, noiseMode = 5f, mudAmount = 0.15f, noiseSeed = pSeed + 0.9f, material = PbrMaterials.GLASS_EMISSIVE)
                    drawPart(boxMesh, modelMat, 3.5f, 7.6f, 0.6f, 0.8f, 0.4f, 0.3f, 1.0f, 0.82f, 0.42f, gloss = 0.85f, emissive = 0.8f, noiseMode = 5f, mudAmount = 0.15f, noiseSeed = pSeed + 1.2f, material = PbrMaterials.GLASS_EMISSIVE)
                }
                PropKind.PIPE_ARCH -> {
                    val span = 16.5f * p.scale
                    drawPart(boxMesh, modelMat, -span * 0.5f, 3.8f, 0f, 0.7f, 7.6f, 0.7f, p.tintR, p.tintG, p.tintB, gloss = 0.36f, noiseMode = 1f, mudAmount = pMud, noiseSeed = pSeed, material = PbrMaterials.RUSTED_STRUCTURE)
                    drawPart(boxMesh, modelMat, span * 0.5f, 3.8f, 0f, 0.7f, 7.6f, 0.7f, p.tintR, p.tintG, p.tintB, gloss = 0.36f, noiseMode = 1f, mudAmount = pMud, noiseSeed = pSeed + 0.3f, material = PbrMaterials.RUSTED_STRUCTURE)
                    drawPart(cylMesh, modelMat, 0f, 7.2f, 0f, 0.85f, span + 0.8f, 0.85f, p.tintR * 1.1f, p.tintG, p.tintB, rotZ = 90f, gloss = 0.60f, noiseMode = 1f, mudAmount = pMud * 0.4f, noiseSeed = pSeed + 0.8f, material = PbrMaterials.RAW_STEEL)
                }
                PropKind.LIGHT_POST -> {
                    drawPart(boxMesh, modelMat, 0f, 3.4f, 0f, 0.24f, 6.8f, 0.24f, 0.22f, 0.19f, 0.18f, gloss = 0.38f, noiseMode = 1f, mudAmount = pMud * 0.7f, noiseSeed = pSeed, material = PbrMaterials.RAW_STEEL)
                    drawPart(boxMesh, modelMat, 0f, 6.8f, 0f, 0.9f, 0.35f, 0.5f, p.tintR, p.tintG, p.tintB, gloss = 0.85f, emissive = 0.95f, noiseMode = 5f, mudAmount = 0.12f, noiseSeed = pSeed + 0.5f, material = PbrMaterials.GLASS_EMISSIVE)
                }
                PropKind.BARRIER -> {
                    drawPart(barrierMesh, modelMat, 0f, 0.5f, 0f, 0.72f, 1.0f, 3.6f, p.tintR, p.tintG, p.tintB, gloss = 0.24f, noiseMode = 4f, mudAmount = pMud, noiseSeed = pSeed, material = PbrMaterials.CONCRETE)
                }
                PropKind.TIRE_STACK -> {
                    drawPart(tireMesh, modelMat, 0f, 0.35f, 0f, 1.32f, 0.72f, 1.32f, p.tintR, p.tintG, p.tintB, gloss = 0.18f, noiseMode = 2f, mudAmount = pMud, noiseSeed = pSeed, material = PbrMaterials.MUD_RUBBER)
                    drawPart(tireMesh, modelMat, 0f, 0.96f, 0f, 1.24f, 0.64f, 1.24f, p.tintR * 1.1f, p.tintG * 1.1f, p.tintB * 1.1f, gloss = 0.18f, noiseMode = 2f, mudAmount = pMud * 0.75f, noiseSeed = pSeed + 0.6f, material = PbrMaterials.MUD_RUBBER)
                }
            }
        }
    }

    private fun drawTruck(t: TruckEntity) {
        val sp = t.spec
        val cabR = sp.cabColorR
        val cabG = sp.cabColorG
        val cabB = sp.cabColorB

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

        val dAmt = t.dirtLevel.coerceIn(0f, 1f)
        val tSeed = (t.id * 3.1f) + 1.4f

        // Heavy steel chassis frame rails
        drawPart(boxMesh, modelMat, -0.58f, 0.72f, 0.4f, 0.22f, 0.28f, bedL + 2.8f, 0.16f, 0.15f, 0.14f, gloss = 0.36f, noiseMode = 1f, mudAmount = (dAmt + 0.25f).coerceAtMost(1f), noiseSeed = tSeed + 0.2f, material = PbrMaterials.RAW_STEEL)
        drawPart(boxMesh, modelMat, 0.58f, 0.72f, 0.4f, 0.22f, 0.28f, bedL + 2.8f, 0.16f, 0.15f, 0.14f, gloss = 0.36f, noiseMode = 1f, mudAmount = (dAmt + 0.25f).coerceAtMost(1f), noiseSeed = tSeed + 0.4f, material = PbrMaterials.RAW_STEEL)

        // Front chrome/steel bullbar & bumper
        drawPart(boxMesh, modelMat, 0f, 0.86f, -2.55f, bedW + 0.05f, 0.42f, 0.32f, 0.28f, 0.26f, 0.25f, gloss = 0.55f, noiseMode = 1f, mudAmount = (dAmt + 0.18f).coerceAtMost(1f), noiseSeed = tSeed + 0.7f, material = PbrMaterials.RAW_STEEL)
        drawPart(boxMesh, modelMat, 0f, 1.32f, -2.62f, 1.45f, 0.55f, 0.12f, 0.58f, 0.54f, 0.50f, gloss = 0.78f, noiseMode = 1f, mudAmount = dAmt * 0.7f, noiseSeed = tSeed + 0.9f, material = PbrMaterials.CHROME_METAL)

        // Sculpted Blender .obj engine hood (chamfered nose + power bulge) & dark steel grille
        drawPart(truckHoodMesh, modelMat, 0f, 1.36f, -1.80f, 1.78f, 0.92f, 1.38f, cabR, cabG, cabB, gloss = 0.44f, noiseMode = 1f, mudAmount = dAmt, noiseSeed = tSeed + 1.2f, material = PbrMaterials.TRUCK_PAINT)
        drawPart(boxMesh, modelMat, 0f, 1.30f, -2.50f, 1.24f, 0.58f, 0.08f, 0.12f, 0.11f, 0.11f, gloss = 0.40f, noiseMode = 1f, mudAmount = dAmt, noiseSeed = tSeed + 1.4f, material = PbrMaterials.RAW_STEEL)

        // Glowing fluted-glass headlights
        drawPart(boxMesh, modelMat, -0.74f, 1.20f, -2.50f, 0.32f, 0.22f, 0.10f, 1.0f, 0.88f, 0.58f, gloss = 0.85f, emissive = 1.0f, noiseMode = 5f, mudAmount = dAmt * 0.4f, noiseSeed = tSeed + 1.5f, material = PbrMaterials.GLASS_EMISSIVE)
        drawPart(boxMesh, modelMat, 0.74f, 1.20f, -2.50f, 0.32f, 0.22f, 0.10f, 1.0f, 0.88f, 0.58f, gloss = 0.85f, emissive = 1.0f, noiseMode = 5f, mudAmount = dAmt * 0.4f, noiseSeed = tSeed + 1.6f, material = PbrMaterials.GLASS_EMISSIVE)

        // Sculpted Blender .obj Main Cabin + flush angled windshield/rear window + amber roof lights
        drawPart(truckCabMesh, modelMat, 0f, 1.88f, -0.82f, 1.98f, 1.65f, 1.38f, cabR, cabG, cabB, gloss = 0.44f, noiseMode = 1f, mudAmount = dAmt, noiseSeed = tSeed + 1.8f, material = PbrMaterials.TRUCK_PAINT)
        drawPart(boxMesh, modelMat, 0f, 2.26f, -1.42f, 1.64f, 0.56f, 0.08f, 0.15f, 0.21f, 0.28f, rotX = -15f, gloss = 0.92f, noiseMode = 5f, mudAmount = dAmt * 0.42f, noiseSeed = tSeed + 2.1f, material = PbrMaterials.GLASS_WINDSHIELD)
        drawPart(boxMesh, modelMat, 0f, 2.22f, -0.13f, 1.52f, 0.44f, 0.08f, 0.15f, 0.21f, 0.28f, gloss = 0.86f, noiseMode = 5f, mudAmount = dAmt * 0.38f, noiseSeed = tSeed + 2.3f, material = PbrMaterials.GLASS_WINDSHIELD)
        // Amber roof marker lights seated on the crowned cab roof
        drawPart(boxMesh, modelMat, -0.50f, 2.74f, -1.12f, 0.22f, 0.12f, 0.16f, 1.0f, 0.65f, 0.16f, gloss = 0.85f, emissive = 0.95f, noiseMode = 5f, mudAmount = dAmt * 0.2f, noiseSeed = tSeed + 2.4f, material = PbrMaterials.GLASS_EMISSIVE)
        drawPart(boxMesh, modelMat, 0f, 2.74f, -1.12f, 0.22f, 0.12f, 0.16f, 1.0f, 0.65f, 0.16f, gloss = 0.85f, emissive = 0.95f, noiseMode = 5f, mudAmount = dAmt * 0.2f, noiseSeed = tSeed + 2.5f, material = PbrMaterials.GLASS_EMISSIVE)
        drawPart(boxMesh, modelMat, 0.50f, 2.74f, -1.12f, 0.22f, 0.12f, 0.16f, 1.0f, 0.65f, 0.16f, gloss = 0.85f, emissive = 0.95f, noiseMode = 5f, mudAmount = dAmt * 0.2f, noiseSeed = tSeed + 2.6f, material = PbrMaterials.GLASS_EMISSIVE)

        // Sculpted chrome diesel exhaust stacks with heat shields behind cab
        drawPart(exhaustMesh, modelMat, 0.95f, 2.02f, -0.35f, 0.24f, 2.02f, 0.24f, 0.68f, 0.64f, 0.60f, gloss = 0.78f, noiseMode = 1f, mudAmount = dAmt * 0.35f, noiseSeed = tSeed + 2.8f, material = PbrMaterials.CHROME_METAL)
        drawPart(exhaustMesh, modelMat, -0.95f, 2.02f, -0.35f, 0.24f, 2.02f, 0.24f, 0.68f, 0.64f, 0.60f, gloss = 0.78f, noiseMode = 1f, mudAmount = dAmt * 0.35f, noiseSeed = tSeed + 3.0f, material = PbrMaterials.CHROME_METAL)

        // Flatbed floor (weathered dark wood & steel)
        drawPart(boxMesh, modelMat, 0f, floorY - 0.08f, bedZ, bedW, 0.18f, bedL, 0.30f, 0.21f, 0.14f, gloss = 0.18f, noiseMode = 3f, mudAmount = dAmt, noiseSeed = tSeed + 3.4f, material = PbrMaterials.TIMBER_WOOD)

        // Upgraded side & front rails (height visually reflects railsLevel!)
        val rH = t.railHeight.coerceIn(0.32f, 1.05f)
        drawPart(boxMesh, modelMat, -bedW * 0.5f + 0.06f, floorY + rH * 0.5f, bedZ, 0.12f, rH, bedL, 0.36f, 0.29f, 0.24f, gloss = 0.32f, noiseMode = 1f, mudAmount = dAmt, noiseSeed = tSeed + 4.1f, material = PbrMaterials.RAW_STEEL)
        drawPart(boxMesh, modelMat, bedW * 0.5f - 0.06f, floorY + rH * 0.5f, bedZ, 0.12f, rH, bedL, 0.36f, 0.29f, 0.24f, gloss = 0.32f, noiseMode = 1f, mudAmount = dAmt, noiseSeed = tSeed + 4.3f, material = PbrMaterials.RAW_STEEL)
        drawPart(boxMesh, modelMat, 0f, floorY + rH * 0.5f, bedZ - bedL * 0.5f + 0.06f, bedW, rH, 0.12f, 0.32f, 0.26f, 0.21f, gloss = 0.32f, noiseMode = 1f, mudAmount = dAmt, noiseSeed = tSeed + 4.5f, material = PbrMaterials.RAW_STEEL)
        drawPart(boxMesh, modelMat, 0f, floorY + rH * 0.42f, bedZ + bedL * 0.5f - 0.06f, bedW, rH * 0.84f, 0.12f, 0.32f, 0.26f, 0.21f, gloss = 0.32f, noiseMode = 1f, mudAmount = (dAmt + 0.15f).coerceAtMost(1f), noiseSeed = tSeed + 4.7f, material = PbrMaterials.RAW_STEEL)

        // Upgraded cargo straps accent bands across rails
        if (t.cargoFriction > 0.70f) {
            drawPart(boxMesh, modelMat, 0f, floorY + rH + 0.05f, bedZ - bedL * 0.22f, bedW + 0.06f, 0.08f, 0.14f, sp.accentColorR, sp.accentColorG, sp.accentColorB, gloss = 0.40f, noiseMode = 1f, mudAmount = dAmt * 0.5f, noiseSeed = tSeed + 5.1f, material = PbrMaterials.PAINTED_MACHINERY)
            drawPart(boxMesh, modelMat, 0f, floorY + rH + 0.05f, bedZ + bedL * 0.22f, bedW + 0.06f, 0.08f, 0.14f, sp.accentColorR, sp.accentColorG, sp.accentColorB, gloss = 0.40f, noiseMode = 1f, mudAmount = dAmt * 0.5f, noiseSeed = tSeed + 5.3f, material = PbrMaterials.PAINTED_MACHINERY)
        }

        // Fluted brake / tail lights on rear bumper
        val brakeEm = if (t.isBraking) 1.4f else 0.35f
        val tailR = if (t.isBraking) 1.0f else 0.65f
        drawPart(boxMesh, modelMat, -0.78f, 0.74f, bedZ + bedL * 0.5f + 0.04f, 0.38f, 0.18f, 0.08f, tailR, 0.08f, 0.06f, gloss = 0.85f, emissive = brakeEm, noiseMode = 5f, mudAmount = dAmt * 0.5f, noiseSeed = tSeed + 5.7f, material = PbrMaterials.GLASS_EMISSIVE)
        drawPart(boxMesh, modelMat, 0.78f, 0.74f, bedZ + bedL * 0.5f + 0.04f, 0.38f, 0.18f, 0.08f, tailR, 0.08f, 0.06f, gloss = 0.85f, emissive = brakeEm, noiseMode = 5f, mudAmount = dAmt * 0.5f, noiseSeed = tSeed + 5.9f, material = PbrMaterials.GLASS_EMISSIVE)

        // Wheels (4 or 6 depending on truck spec) with sculpted mud tires & deep-dish alloy rims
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
            Matrix.scaleM(tireMat, 0, 1.10f, 0.46f, 1.10f)
            drawMesh(tireMesh, tireMat, 0.12f, 0.11f, 0.10f, useVertColor = 1f, gloss = 0.18f, emissive = 0f, noiseMode = 2f, mudAmount = (dAmt + 0.15f).coerceAtMost(1f), noiseSeed = tSeed + idx, material = PbrMaterials.MUD_RUBBER)
            val rimMat = partMat.clone()
            Matrix.scaleM(rimMat, 0, 0.62f, 0.48f, 0.62f)
            drawMesh(rimMesh, rimMat, 0.68f, 0.58f, 0.44f, useVertColor = 1f, gloss = 0.65f, emissive = 0f, noiseMode = 1f, mudAmount = dAmt * 0.65f, noiseSeed = tSeed + idx + 1.5f, material = PbrMaterials.ALLOY_RIM)
        }

        // Draw every cargo body independently in world space with sculpted models & PBR materials
        for (c in t.cargoBodies) {
            if (c.state == CargoBodyState.LOST) continue
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, c.worldX, c.worldY, c.worldZ)
            Matrix.rotateM(modelMat, 0, -c.worldYaw * 180f / PI.toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMat, 0, c.worldPitch * 180f / PI.toFloat(), 1f, 0f, 0f)
            Matrix.rotateM(modelMat, 0, -c.worldRoll * 180f / PI.toFloat(), 0f, 0f, 1f)
            val cSeed = tSeed + c.id * 1.7f
            val cMud = if (c.state == CargoBodyState.FALLING) (dAmt + 0.35f).coerceAtMost(1f) else dAmt * 0.55f

            when (c.shape) {
                CargoShape.LOG -> {
                    Matrix.rotateM(modelMat, 0, 90f, 1f, 0f, 0f)
                    Matrix.scaleM(modelMat, 0, c.halfW * 2f, c.halfL * 2f, c.halfH * 2f)
                    drawMesh(cylMesh, modelMat, c.colorR, c.colorG, c.colorB, useVertColor = 1f, gloss = 0.18f, emissive = 0f, noiseMode = 3f, mudAmount = cMud, noiseSeed = cSeed, material = PbrMaterials.TIMBER_WOOD)
                }
                CargoShape.BARREL -> {
                    Matrix.scaleM(modelMat, 0, c.halfW * 2f, c.halfH * 2f, c.halfL * 2f)
                    drawMesh(barrelMesh, modelMat, c.colorR, c.colorG, c.colorB, useVertColor = 1f, gloss = 0.50f, emissive = 0f, noiseMode = 6f, mudAmount = cMud, noiseSeed = cSeed, material = PbrMaterials.DRUM_PAINTED)
                }
                CargoShape.CRATE -> {
                    Matrix.scaleM(modelMat, 0, c.halfW * 2f, c.halfH * 2f, c.halfL * 2f)
                    drawMesh(crateMesh, modelMat, c.colorR, c.colorG, c.colorB, useVertColor = 1f, gloss = 0.30f, emissive = 0f, noiseMode = 3f, mudAmount = cMud, noiseSeed = cSeed, material = PbrMaterials.PAINTED_CRATE)
                }
                CargoShape.MACHINERY -> {
                    val m2 = modelMat.clone()
                    Matrix.scaleM(modelMat, 0, c.halfW * 2f, c.halfH * 2f, c.halfL * 2f)
                    drawMesh(crateMesh, modelMat, c.colorR, c.colorG, c.colorB, useVertColor = 1f, gloss = 0.50f, emissive = 0f, noiseMode = 1f, mudAmount = cMud, noiseSeed = cSeed, material = PbrMaterials.PAINTED_MACHINERY)
                    drawPart(boxMesh, m2, 0f, c.halfH + 0.08f, 0f, c.halfW * 1.4f, 0.16f, c.halfL * 1.2f, 0.95f, 0.72f, 0.22f, gloss = 0.55f, noiseMode = 1f, mudAmount = cMud * 0.6f, noiseSeed = cSeed + 0.8f, material = PbrMaterials.PAINTED_MACHINERY)
                }
            }
        }
    }

    private fun drawParticles() {
        for ((idx, p) in engine.particles.withIndex()) {
            if (!p.active || p.kind != 0) continue
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val s = p.size * (1f - t * 0.45f)
            val pSeed = (idx * 0.73f) % 19f
            drawBox(p.x, p.y, p.z, s, s, s, p.r, p.g, p.b, gloss = 0.08f, emissive = 0f, noiseMode = 7f, mudAmount = 0.4f, noiseSeed = pSeed, material = PbrMaterials.PARTICLE_PLUME)
        }
    }

    private fun drawVolumetricSmoke(track: TrackData) {
        val cx = engine.camX; val cy = engine.camY; val cz = engine.camZ
        var count = 0
        for (i in engine.particles.indices) {
            val p = engine.particles[i]
            if (!p.active || p.kind == 0) continue
            val dx = p.x - cx; val dy = p.y - cy; val dz = p.z - cz
            val d2 = dx * dx + dy * dy + dz * dz
            if (d2 > 145f * 145f) continue
            smokeIdx[count] = i
            smokeDist2[count] = d2
            count++
        }
        if (count == 0) return

        // Insertion sort back-to-front by camera distance squared to avoid alpha pop seams
        for (i in 1 until count) {
            val kIdx = smokeIdx[i]
            val kDist = smokeDist2[i]
            var j = i - 1
            while (j >= 0 && smokeDist2[j] < kDist) {
                smokeIdx[j + 1] = smokeIdx[j]
                smokeDist2[j + 1] = smokeDist2[j]
                j--
            }
            smokeIdx[j + 1] = kIdx
            smokeDist2[j + 1] = kDist
        }

        // Camera billboard basis from LookAt view matrix rows
        val rx = viewMat[0]; val ry = viewMat[4]; val rz = viewMat[8]
        val ux = viewMat[1]; val uy = viewMat[5]; val uz = viewMat[9]
        val fx = -viewMat[2]; val fy = -viewMat[6]; val fz = -viewMat[10]

        // Project real 3D sun direction into camera billboard 2D plane for accurate self-shadowing
        var sun2x = track.sunDirX * rx + track.sunDirY * ry + track.sunDirZ * rz
        var sun2y = track.sunDirX * ux + track.sunDirY * uy + track.sunDirZ * uz
        val sun2Len = kotlin.math.sqrt(sun2x * sun2x + sun2y * sun2y)
        if (sun2Len > 0.001f) {
            sun2x /= sun2Len
            sun2y /= sun2Len
        } else {
            sun2x = 0.45f; sun2y = 0.89f
        }
        val forwardDot = (track.sunDirX * fx + track.sunDirY * fy + track.sunDirZ * fz).coerceIn(0f, 1f)
        val forwardScatter = forwardDot * forwardDot

        var outIdx = 0
        for (k in 0 until count) {
            val p = engine.particles[smokeIdx[k]]
            val age = (p.life / p.maxLife).coerceIn(0f, 1f)
            val hs = p.size * 0.5f
            val cr = cos(p.rot); val sr = sin(p.rot)

            val ax = (rx * cr + ux * sr) * hs
            val ay = (ry * cr + uy * sr) * hs
            val az = (rz * cr + uz * sr) * hs
            val bx = (-rx * sr + ux * cr) * hs
            val by = (-ry * sr + uy * cr) * hs
            val bz = (-rz * sr + uz * cr) * hs

            val x0 = p.x - ax - bx; val y0 = p.y - ay - by; val z0 = p.z - az - bz
            val x1 = p.x + ax - bx; val y1 = p.y + ay - by; val z1 = p.z + az - bz
            val x2 = p.x + ax + bx; val y2 = p.y + ay + by; val z2 = p.z + az + bz
            val x3 = p.x - ax + bx; val y3 = p.y - ay + by; val z3 = p.z - az + bz

            fun pushV(px: Float, py: Float, pz: Float, u: Float, v: Float) {
                smokeArr[outIdx++] = px; smokeArr[outIdx++] = py; smokeArr[outIdx++] = pz
                smokeArr[outIdx++] = u; smokeArr[outIdx++] = v
                smokeArr[outIdx++] = p.r; smokeArr[outIdx++] = p.g; smokeArr[outIdx++] = p.b; smokeArr[outIdx++] = p.alpha
                smokeArr[outIdx++] = age; smokeArr[outIdx++] = p.seed; smokeArr[outIdx++] = p.rot
            }
            pushV(x0, y0, z0, 0f, 0f)
            pushV(x1, y1, z1, 1f, 0f)
            pushV(x2, y2, z2, 1f, 1f)
            pushV(x0, y0, z0, 0f, 0f)
            pushV(x2, y2, z2, 1f, 1f)
            pushV(x3, y3, z3, 0f, 1f)
        }

        smokeBuf.position(0)
        smokeBuf.put(smokeArr, 0, outIdx)
        smokeBuf.position(0)

        GLES20.glUseProgram(smokeProgram)
        GLES20.glUniformMatrix4fv(smMVP, 1, false, vpMat, 0)
        GLES20.glUniform2f(smSun2D, sun2x, sun2y)
        GLES20.glUniform3f(smSunCol, 1.0f, 0.78f, 0.44f)
        GLES20.glUniform1f(smForward, forwardScatter)
        GLES20.glUniform1f(smTime, elapsedSec)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)

        val stride = 12 * 4
        smokeBuf.position(0)
        GLES20.glEnableVertexAttribArray(smPos)
        GLES20.glVertexAttribPointer(smPos, 3, GLES20.GL_FLOAT, false, stride, smokeBuf)
        smokeBuf.position(3)
        GLES20.glEnableVertexAttribArray(smUv)
        GLES20.glVertexAttribPointer(smUv, 2, GLES20.GL_FLOAT, false, stride, smokeBuf)
        smokeBuf.position(5)
        GLES20.glEnableVertexAttribArray(smColor)
        GLES20.glVertexAttribPointer(smColor, 4, GLES20.GL_FLOAT, false, stride, smokeBuf)
        smokeBuf.position(9)
        GLES20.glEnableVertexAttribArray(smParam)
        GLES20.glVertexAttribPointer(smParam, 3, GLES20.GL_FLOAT, false, stride, smokeBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, outIdx / 12)

        GLES20.glDisableVertexAttribArray(smPos)
        GLES20.glDisableVertexAttribArray(smUv)
        GLES20.glDisableVertexAttribArray(smColor)
        GLES20.glDisableVertexAttribArray(smParam)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun uploadDynamicLights(track: TrackData, trucksSnapshot: List<TruckEntity>) {
        fun setLight(
            slot: Int,
            px: Float, py: Float, pz: Float, range: Float,
            cr: Float, cg: Float, cb: Float, spotCut: Float,
            dx: Float = 0f, dy: Float = -1f, dz: Float = 0f
        ) {
            val i4 = slot * 4
            val i3 = slot * 3
            dynLightPosArr[i4] = px
            dynLightPosArr[i4 + 1] = py
            dynLightPosArr[i4 + 2] = pz
            dynLightPosArr[i4 + 3] = if (range > 0.1f) 1f / range else 0f
            dynLightColArr[i4] = cr
            dynLightColArr[i4 + 1] = cg
            dynLightColArr[i4 + 2] = cb
            dynLightColArr[i4 + 3] = spotCut
            dynLightDirArr[i3] = dx
            dynLightDirArr[i3 + 1] = dy
            dynLightDirArr[i3 + 2] = dz
        }

        val player = trucksSnapshot.firstOrNull { it.isPlayer } ?: trucksSnapshot.firstOrNull()
        if (player != null) {
            val fx = sin(player.yaw)
            val fz = -cos(player.yaw)
            val fy = (sin(player.pitch) - 0.18f).coerceIn(-0.6f, 0.3f)
            setLight(
                0,
                player.x + fx * 2.55f, player.y + 1.25f, player.z + fz * 2.55f,
                if (engine.isGarageMode) 24f else 34f,
                if (engine.isGarageMode) 1.75f else 2.55f,
                if (engine.isGarageMode) 1.32f else 1.92f,
                if (engine.isGarageMode) 0.78f else 1.12f,
                0.56f,
                fx, fy, fz
            )
            val br = if (player.isBraking) 2.1f else 0.78f
            val bRange = if (player.isBraking) 11.5f else 6.8f
            setLight(
                1,
                player.x - fx * 3.1f, player.y + 0.9f, player.z - fz * 3.1f,
                bRange, br, br * 0.12f, br * 0.06f, 0f
            )
        } else {
            setLight(0, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
            setLight(1, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        }

        if (engine.isGarageMode) {
            setLight(2, -6.5f, 6.2f, -6.2f, 22f, 1.85f, 1.35f, 0.76f, 0f)
            setLight(3, 6.5f, 6.2f, -6.2f, 22f, 1.85f, 1.35f, 0.76f, 0f)
        } else {
            // Slot 2: nearest AI truck headlights
            var nearAi: TruckEntity? = null
            var bestAiD2 = 75f * 75f
            val refX = player?.x ?: engine.camLookX
            val refZ = player?.z ?: engine.camLookZ
            for (t in trucksSnapshot) {
                if (t.isPlayer) continue
                val dx = t.x - refX; val dz = t.z - refZ
                val d2 = dx * dx + dz * dz
                if (d2 < bestAiD2) { bestAiD2 = d2; nearAi = t }
            }
            if (nearAi != null) {
                val fx = sin(nearAi.yaw); val fz = -cos(nearAi.yaw)
                setLight(
                    2,
                    nearAi.x + fx * 2.5f, nearAi.y + 1.25f, nearAi.z + fz * 2.5f,
                    24f, 1.75f, 1.30f, 0.72f, 0.60f, fx, -0.18f, fz
                )
            } else {
                setLight(2, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
            }

            // Slot 3: nearest LIGHT_POST or GANTRY overhead floodlamp
            var nearLamp: TrackProp? = null
            var bestLD2 = 65f * 65f
            for (p in track.props) {
                if (p.kind != PropKind.LIGHT_POST && p.kind != PropKind.GANTRY) continue
                val dx = p.x - refX; val dz = p.z - refZ
                val d2 = dx * dx + dz * dz
                if (d2 < bestLD2) { bestLD2 = d2; nearLamp = p }
            }
            if (nearLamp != null) {
                val ly = nearLamp.y + if (nearLamp.kind == PropKind.GANTRY) 7.5f else 6.6f
                setLight(3, nearLamp.x, ly, nearLamp.z, 26f, 1.95f, 1.38f, 0.74f, 0f)
            } else {
                setLight(3, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
            }
        }

        GLES20.glUniform4fv(uDynLightPos, 4, dynLightPosArr, 0)
        GLES20.glUniform4fv(uDynLightCol, 4, dynLightColArr, 0)
        GLES20.glUniform3fv(uDynLightDir, 4, dynLightDirArr, 0)
    }

    private fun drawContactShadowsAndTracks(track: TrackData, trucksSnapshot: List<TruckEntity>) {
        val buf = decalQuadMesh.vertexBuffer
        val stride = 5 * 4

        GLES20.glUseProgram(decalProgram)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)

        buf.position(0)
        GLES20.glEnableVertexAttribArray(dPos)
        GLES20.glVertexAttribPointer(dPos, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(dUv)
        GLES20.glVertexAttribPointer(dUv, 2, GLES20.GL_FLOAT, false, stride, buf)

        // Mode 0: Soft contact AO shadow discs under trucks & industrial props
        GLES20.glUniform1f(dMode, 0f)
        GLES20.glUniform1f(dPhase, 0f)
        fun drawAoDisc(x: Float, y: Float, z: Float, yawDeg: Float, sx: Float, sz: Float, alpha: Float) {
            Matrix.setIdentityM(partMat, 0)
            Matrix.translateM(partMat, 0, x, y, z)
            if (yawDeg != 0f) Matrix.rotateM(partMat, 0, yawDeg, 0f, 1f, 0f)
            Matrix.scaleM(partMat, 0, sx, 1f, sz)
            Matrix.multiplyMM(mvpMat, 0, vpMat, 0, partMat, 0)
            GLES20.glUniformMatrix4fv(dMVP, 1, false, mvpMat, 0)
            GLES20.glUniform4f(dColor, 0.04f, 0.025f, 0.02f, alpha)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, decalQuadMesh.vertexCount)
        }

        for (t in trucksSnapshot) {
            val sp = t.spec
            drawAoDisc(t.x, t.y + 0.07f, t.z, -t.yaw * 180f / PI.toFloat(), sp.bedWidth + 1.8f, sp.bedLength + 4.4f, 0.68f)
        }

        if (engine.isGarageMode) {
            drawAoDisc(4.6f, 0.055f, 3.8f, 0f, 1.55f, 1.55f, 0.56f)
            drawAoDisc(3.8f, 0.055f, 4.3f, 0f, 1.55f, 1.55f, 0.56f)
            drawAoDisc(-4.4f, 0.055f, 3.7f, 0f, 2.25f, 1.95f, 0.56f)
            drawAoDisc(-11f, 0.045f, -14f, 0f, 9.2f, 9.2f, 0.50f)
            drawAoDisc(-5.2f, 0.045f, -15.5f, 0f, 7.2f, 7.2f, 0.50f)
            drawAoDisc(11.5f, 0.045f, -12f, 0f, 9.8f, 9.8f, 0.50f)
        } else {
            val cx = engine.camX; val cz = engine.camZ
            for (p in track.props) {
                val dx = p.x - cx; val dz = p.z - cz
                if (dx * dx + dz * dz > 140f * 140f) continue
                val yawDeg = -p.yaw * 180f / PI.toFloat()
                when (p.kind) {
                    PropKind.SILO -> drawAoDisc(p.x, p.y + 0.08f, p.z, yawDeg, 8.8f * p.scale, 8.8f * p.scale, 0.52f)
                    PropKind.CRANE -> drawAoDisc(p.x, p.y + 0.08f, p.z, yawDeg, 3.6f, 3.6f, 0.50f)
                    PropKind.BARRIER -> drawAoDisc(p.x, p.y + 0.07f, p.z, yawDeg, 1.65f, 4.6f, 0.52f)
                    PropKind.TIRE_STACK -> drawAoDisc(p.x, p.y + 0.07f, p.z, yawDeg, 2.2f, 2.2f, 0.55f)
                    PropKind.LIGHT_POST -> drawAoDisc(p.x, p.y + 0.07f, p.z, yawDeg, 1.6f, 1.6f, 0.44f)
                    else -> {}
                }
            }
        }

        // Mode 1: Persistent muddy & dusty tire tracks
        GLES20.glUniform1f(dMode, 1f)
        for (seg in engine.tireTracks) {
            if (!seg.active) continue
            val fade = (1f - seg.life / seg.maxLife).coerceIn(0f, 1f)
            Matrix.setIdentityM(partMat, 0)
            Matrix.translateM(partMat, 0, seg.x, seg.y, seg.z)
            Matrix.rotateM(partMat, 0, -seg.yaw * 180f / PI.toFloat(), 0f, 1f, 0f)
            Matrix.scaleM(partMat, 0, seg.width, 1f, seg.length)
            Matrix.multiplyMM(mvpMat, 0, vpMat, 0, partMat, 0)
            GLES20.glUniformMatrix4fv(dMVP, 1, false, mvpMat, 0)
            if (seg.isWet) {
                GLES20.glUniform4f(dColor, 0.09f, 0.055f, 0.032f, fade * 0.56f)
            } else {
                GLES20.glUniform4f(dColor, 0.22f, 0.14f, 0.08f, fade * 0.36f)
            }
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, decalQuadMesh.vertexCount)
        }

        GLES20.glDisableVertexAttribArray(dPos)
        GLES20.glDisableVertexAttribArray(dUv)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawWaterRipples() {
        var any = false
        for (wr in engine.waterRipples) {
            if (wr.active) { any = true; break }
        }
        if (!any) return

        val buf = decalQuadMesh.vertexBuffer
        val stride = 5 * 4

        GLES20.glUseProgram(decalProgram)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        GLES20.glDepthMask(false)
        GLES20.glUniform1f(dMode, 2f)

        buf.position(0)
        GLES20.glEnableVertexAttribArray(dPos)
        GLES20.glVertexAttribPointer(dPos, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(dUv)
        GLES20.glVertexAttribPointer(dUv, 2, GLES20.GL_FLOAT, false, stride, buf)

        for (wr in engine.waterRipples) {
            if (!wr.active) continue
            val t = (wr.life / wr.maxLife).coerceIn(0f, 1f)
            val d = wr.maxRadius * 2f
            Matrix.setIdentityM(partMat, 0)
            Matrix.translateM(partMat, 0, wr.x, wr.y, wr.z)
            Matrix.scaleM(partMat, 0, d, 1f, d)
            Matrix.multiplyMM(mvpMat, 0, vpMat, 0, partMat, 0)
            GLES20.glUniformMatrix4fv(dMVP, 1, false, mvpMat, 0)
            GLES20.glUniform1f(dPhase, t)
            GLES20.glUniform4f(dColor, 0.96f, 0.80f, 0.56f, 0.42f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, decalQuadMesh.vertexCount)
        }

        GLES20.glDisableVertexAttribArray(dPos)
        GLES20.glDisableVertexAttribArray(dUv)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawHeadlightCones(track: TrackData, trucksSnapshot: List<TruckEntity>) {
        val buf = headlightConeMesh.vertexBuffer
        val stride = 7 * 4
        val mistBoost = when {
            engine.isGarageMode -> 0.14f
            track.id == "pantano" -> 0.24f
            track.id == "refineria" -> 0.20f
            else -> 0.14f
        }

        GLES20.glUseProgram(beamProgram)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        GLES20.glDepthMask(false)
        GLES20.glUniform3f(bmColor, 1.0f, 0.82f, 0.46f)
        GLES20.glUniform3f(bmCamPos, engine.camX, engine.camY, engine.camZ)
        GLES20.glUniform1f(bmIntensity, mistBoost)

        buf.position(0)
        GLES20.glEnableVertexAttribArray(bmPos)
        GLES20.glVertexAttribPointer(bmPos, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(bmNormal)
        GLES20.glVertexAttribPointer(bmNormal, 3, GLES20.GL_FLOAT, false, stride, buf)
        buf.position(6)
        GLES20.glEnableVertexAttribArray(bmT)
        GLES20.glVertexAttribPointer(bmT, 1, GLES20.GL_FLOAT, false, stride, buf)

        val coneLen = if (engine.isGarageMode) 8.5f else 12.5f
        for (t in trucksSnapshot) {
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, t.x, t.y, t.z)
            Matrix.rotateM(modelMat, 0, -t.yaw * 180f / PI.toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(modelMat, 0, t.pitch * 180f / PI.toFloat(), 1f, 0f, 0f)
            Matrix.rotateM(modelMat, 0, -t.roll * 180f / PI.toFloat(), 0f, 0f, 1f)

            for (side in floatArrayOf(-0.74f, 0.74f)) {
                System.arraycopy(modelMat, 0, partMat, 0, 16)
                Matrix.translateM(partMat, 0, side, 1.20f, -2.52f)
                Matrix.rotateM(partMat, 0, -7.5f, 1f, 0f, 0f)
                Matrix.scaleM(partMat, 0, 1.1f, 0.85f, coneLen)
                Matrix.multiplyMM(mvpMat, 0, vpMat, 0, partMat, 0)
                GLES20.glUniformMatrix4fv(bmMVP, 1, false, mvpMat, 0)
                GLES20.glUniformMatrix4fv(bmModel, 1, false, partMat, 0)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, headlightConeMesh.vertexCount)
            }
        }

        GLES20.glDisableVertexAttribArray(bmPos)
        GLES20.glDisableVertexAttribArray(bmNormal)
        GLES20.glDisableVertexAttribArray(bmT)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawWeatherParticles(track: TrackData) {
        val isRain = !engine.isGarageMode && track.id == "pantano"
        val isEmbers = !engine.isGarageMode && track.id == "refineria"

        // Camera billboard basis from LookAt view matrix rows
        val rx = viewMat[0]; val ry = viewMat[4]; val rz = viewMat[8]
        val ux = viewMat[1]; val uy = viewMat[5]; val uz = viewMat[9]

        var idx = 0
        for (wp in engine.weatherParticles) {
            val hw = if (isRain) 0.045f else wp.size * 0.5f
            val hh = if (isRain) wp.size else wp.size * 0.5f
            val r: Float; val g: Float; val b: Float
            if (isRain) {
                r = 0.84f; g = 0.88f; b = 0.94f
            } else if (isEmbers) {
                r = 1.0f; g = 0.58f; b = 0.22f
            } else {
                r = 1.0f; g = 0.84f; b = 0.58f
            }
            val a = wp.alpha

            // For rain streaks, tilt slightly with wind along camera right
            val topOffX = if (isRain) -hw * 2.2f else 0f
            val x0 = wp.x - rx * hw - ux * hh
            val y0 = wp.y - ry * hw - uy * hh
            val z0 = wp.z - rz * hw - uz * hh
            val x1 = wp.x + rx * hw - ux * hh
            val y1 = wp.y + ry * hw - uy * hh
            val z1 = wp.z + rz * hw - uz * hh
            val x2 = wp.x + rx * hw + ux * hh + rx * topOffX
            val y2 = wp.y + ry * hw + uy * hh + ry * topOffX
            val z2 = wp.z + rz * hw + uz * hh + rz * topOffX
            val x3 = wp.x - rx * hw + ux * hh + rx * topOffX
            val y3 = wp.y - ry * hw + uy * hh + ry * topOffX
            val z3 = wp.z - rz * hw + uz * hh + rz * topOffX

            fun pushV(px: Float, py: Float, pz: Float, u: Float, v: Float) {
                weatherArr[idx++] = px; weatherArr[idx++] = py; weatherArr[idx++] = pz
                weatherArr[idx++] = u; weatherArr[idx++] = v
                weatherArr[idx++] = r; weatherArr[idx++] = g; weatherArr[idx++] = b; weatherArr[idx++] = a
            }
            pushV(x0, y0, z0, 0f, 0f)
            pushV(x1, y1, z1, 1f, 0f)
            pushV(x2, y2, z2, 1f, 1f)
            pushV(x0, y0, z0, 0f, 0f)
            pushV(x2, y2, z2, 1f, 1f)
            pushV(x3, y3, z3, 0f, 1f)
        }

        weatherBuf.position(0)
        weatherBuf.put(weatherArr, 0, idx)
        weatherBuf.position(0)

        GLES20.glUseProgram(weatherProgram)
        GLES20.glUniformMatrix4fv(wtMVP, 1, false, vpMat, 0)
        GLES20.glUniform1f(wtMode, if (isRain) 1f else 0f)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, if (isEmbers) GLES20.GL_ONE else GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)

        val stride = 9 * 4
        weatherBuf.position(0)
        GLES20.glEnableVertexAttribArray(wtPos)
        GLES20.glVertexAttribPointer(wtPos, 3, GLES20.GL_FLOAT, false, stride, weatherBuf)
        weatherBuf.position(3)
        GLES20.glEnableVertexAttribArray(wtUv)
        GLES20.glVertexAttribPointer(wtUv, 2, GLES20.GL_FLOAT, false, stride, weatherBuf)
        weatherBuf.position(5)
        GLES20.glEnableVertexAttribArray(wtColor)
        GLES20.glVertexAttribPointer(wtColor, 4, GLES20.GL_FLOAT, false, stride, weatherBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, idx / 9)

        GLES20.glDisableVertexAttribArray(wtPos)
        GLES20.glDisableVertexAttribArray(wtUv)
        GLES20.glDisableVertexAttribArray(wtColor)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawPostFx(track: TrackData) {
        // Project exact 3D sun direction into screen UV space for anamorphic lens flare
        sunWorldVec[0] = engine.camX + track.sunDirX * 200f
        sunWorldVec[1] = engine.camY + track.sunDirY * 200f
        sunWorldVec[2] = engine.camZ + track.sunDirZ * 200f
        sunWorldVec[3] = 1f
        Matrix.multiplyMV(sunClipVec, 0, vpMat, 0, sunWorldVec, 0)
        var sunUvX = 0.5f
        var sunUvY = 0.5f
        var sunVis = 0f
        if (sunClipVec[3] > 0.05f) {
            val ndcX = sunClipVec[0] / sunClipVec[3]
            val ndcY = sunClipVec[1] / sunClipVec[3]
            sunUvX = ndcX * 0.5f + 0.5f
            sunUvY = ndcY * 0.5f + 0.5f
            val edge = maxOf(kotlin.math.abs(ndcX), kotlin.math.abs(ndcY))
            if (edge < 1.35f) {
                sunVis = ((1.35f - edge) / 0.55f).coerceIn(0f, 1f)
            }
        }

        for (i in 0 until 6) {
            val d = engine.lensDroplets[i]
            val o = i * 4
            if (d.active) {
                val fade = (1f - d.life / d.maxLife).coerceIn(0f, 1f)
                dropsUniformArr[o] = d.x
                dropsUniformArr[o + 1] = d.y
                dropsUniformArr[o + 2] = d.radius
                dropsUniformArr[o + 3] = d.alpha * fade
            } else {
                dropsUniformArr[o] = -1f
                dropsUniformArr[o + 1] = -1f
                dropsUniformArr[o + 2] = 0.01f
                dropsUniformArr[o + 3] = 0f
            }
        }

        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glUseProgram(postFxProgram)
        GLES20.glUniform2f(pfSunScreen, sunUvX, sunUvY)
        GLES20.glUniform1f(pfSunVis, sunVis)
        GLES20.glUniform1f(pfSpeedNorm, if (engine.isGarageMode) 0f else engine.speedNorm)
        GLES20.glUniform1f(pfShakeNorm, if (engine.isGarageMode) 0f else engine.cameraShakeNorm)
        GLES20.glUniform1f(pfAspect, viewportW.toFloat() / viewportH.toFloat())
        GLES20.glUniform1f(pfTime, elapsedSec)
        GLES20.glUniform4fv(pfDrops, 6, dropsUniformArr, 0)

        skyQuad.position(0)
        GLES20.glEnableVertexAttribArray(pfPos)
        GLES20.glVertexAttribPointer(pfPos, 2, GLES20.GL_FLOAT, false, 8, skyQuad)

        // Pass 0: Alpha-blended corner vignette + glossy water/mud lens droplets
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUniform1f(pfPostPass, 0f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        // Pass 1: True additive sunset lens flare, ghost rings, radial speed lines & chromatic edge
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)
        GLES20.glUniform1f(pfPostPass, 1f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(pfPos)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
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
        emissive: Float = 0f,
        noiseMode: Float = 0f,
        mudAmount: Float = 0f,
        noiseSeed: Float = 0f,
        material: PbrMaterial? = null
    ) {
        drawModel(boxMesh, x, y, z, sx, sy, sz, r, g, b, gloss, emissive, noiseMode, mudAmount, noiseSeed, material)
    }

    private fun drawModel(
        mesh: GlMesh,
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        gloss: Float = 0.20f,
        emissive: Float = 0f,
        noiseMode: Float = 0f,
        mudAmount: Float = 0f,
        noiseSeed: Float = 0f,
        material: PbrMaterial? = null
    ) {
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, x, y, z)
        Matrix.scaleM(partMat, 0, sx, sy, sz)
        drawMesh(mesh, partMat, r, g, b, useVertColor = 1f, gloss = gloss, emissive = emissive, noiseMode = noiseMode, mudAmount = mudAmount, noiseSeed = noiseSeed, material = material)
    }

    private fun drawPart(
        mesh: GlMesh,
        parent: FloatArray,
        lx: Float, ly: Float, lz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float,
        rotX: Float = 0f,
        rotZ: Float = 0f,
        gloss: Float = 0.20f,
        emissive: Float = 0f,
        noiseMode: Float = 0f,
        mudAmount: Float = 0f,
        noiseSeed: Float = 0f,
        material: PbrMaterial? = null
    ) {
        System.arraycopy(parent, 0, partMat, 0, 16)
        Matrix.translateM(partMat, 0, lx, ly, lz)
        if (rotX != 0f) Matrix.rotateM(partMat, 0, rotX, 1f, 0f, 0f)
        if (rotZ != 0f) Matrix.rotateM(partMat, 0, rotZ, 0f, 0f, 1f)
        Matrix.scaleM(partMat, 0, sx, sy, sz)
        drawMesh(mesh, partMat, r, g, b, useVertColor = 1f, gloss = gloss, emissive = emissive, noiseMode = noiseMode, mudAmount = mudAmount, noiseSeed = noiseSeed, material = material)
    }

    private fun drawMesh(
        mesh: GlMesh,
        model: FloatArray,
        r: Float, g: Float, b: Float,
        useVertColor: Float,
        gloss: Float,
        emissive: Float,
        noiseMode: Float = 0f,
        mudAmount: Float = 0f,
        noiseSeed: Float = 0f,
        material: PbrMaterial? = null
    ) {
        val stride = 9 * 4
        val buf = mesh.vertexBuffer
        if (isShadowPass) {
            Matrix.multiplyMM(mvpMat, 0, lightVPMat, 0, model, 0)
            GLES20.glUniformMatrix4fv(uShadowMVP, 1, false, mvpMat, 0)
            buf.position(0)
            GLES20.glEnableVertexAttribArray(sPos)
            GLES20.glVertexAttribPointer(sPos, 3, GLES20.GL_FLOAT, false, stride, buf)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
            GLES20.glDisableVertexAttribArray(sPos)
            return
        }

        if (isEmissivePass) {
            val isLight = emissive > 0.25f
            GLES20.glColorMask(isLight, isLight, isLight, isLight)
            Matrix.multiplyMM(mvpMat, 0, vpMat, 0, model, 0)
            GLES20.glUniformMatrix4fv(eMVP, 1, false, mvpMat, 0)
            GLES20.glUniform3f(eColor, r, g, b)
            GLES20.glUniform1f(ePower, if (isLight) (emissive * 1.15f) else 0f)
            buf.position(0)
            GLES20.glEnableVertexAttribArray(ePos)
            GLES20.glVertexAttribPointer(ePos, 3, GLES20.GL_FLOAT, false, stride, buf)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
            GLES20.glDisableVertexAttribArray(ePos)
            return
        }

        Matrix.multiplyMM(mvpMat, 0, vpMat, 0, model, 0)
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvpMat, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0)
        GLES20.glUniform3f(uTint, r, g, b)
        val sx = kotlin.math.sqrt(model[0] * model[0] + model[1] * model[1] + model[2] * model[2]).coerceAtLeast(0.001f)
        val sy = kotlin.math.sqrt(model[4] * model[4] + model[5] * model[5] + model[6] * model[6]).coerceAtLeast(0.001f)
        val sz = kotlin.math.sqrt(model[8] * model[8] + model[9] * model[9] + model[10] * model[10]).coerceAtLeast(0.001f)
        GLES20.glUniform3f(uObjScale, sx, sy, sz)
        GLES20.glUniform1f(uUseVertColor, useVertColor)
        GLES20.glUniform1f(uGloss, gloss)
        GLES20.glUniform1f(uEmissive, emissive)
        GLES20.glUniform1f(uNoiseMode, noiseMode)
        GLES20.glUniform1f(uMudAmount, mudAmount)
        GLES20.glUniform1f(uNoiseSeed, noiseSeed)
        if (material != null) {
            GLES20.glUniform4f(
                uPbrParams,
                material.metallic,
                material.clearcoat,
                material.clearcoatRoughness,
                material.roughnessScale
            )
        } else {
            GLES20.glUniform4f(uPbrParams, 0f, 0f, 0.35f, 1.0f)
        }
        GLES20.glUniform1f(uWetness, currentWetness)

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
