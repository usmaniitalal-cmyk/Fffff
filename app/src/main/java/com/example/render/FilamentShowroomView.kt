package com.example.render

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.Matrix
import android.view.Choreographer
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.example.data.local.BuyerNpcEntity
import com.example.data.local.DealershipStateEntity
import com.example.data.local.VehicleEntity
import com.example.data.mint.BundledMintCatalog
import com.example.diagnostics.AppErrorReporter
import com.example.diagnostics.DiagnosticSeverity
import com.example.game.model.DamageEvent
import com.example.game.model.DrivingCameraMode
import com.example.game.model.GameMode
import com.example.game.model.HudTelemetry
import com.example.game.model.RigAnimState
import com.example.game.model.RigPose
import com.example.game.model.WeatherCondition
import com.example.game.model.WorldLayout
import com.example.game.physics.PhysicsEngine
import com.example.render.gltf.ShowroomAssetFactory
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Non-blocking, crash-resilient Google Filament 1.82.0 3D engine for Solstice Motors.
 *
 * Key stability guarantees:
 * - Defers native Filament initialization until after the surface exists so Frame 1 never blocks.
 * - Generates procedural PBR textures/GLBs and reads bundled `.glb` files off the main thread.
 * - Uploads prepared GLB buffers incrementally inside a per-frame time budget to prevent ANRs.
 * - Honors Safe Mode and auto-detected cloud/software emulators with lightweight PBR geometry,
 *   capped shadows, and OpenGL ES fallback to avoid SwiftShader hangs and driver aborts.
 * - Includes a frame-error circuit breaker, strict empty-entity guards, leak-free teardown, and
 *   in-place [retryEngine] recovery with structured diagnostics reporting.
 */
class FilamentShowroomView(
  context: Context,
  private val physics: PhysicsEngine,
  private val onTelemetry: (HudTelemetry) -> Unit,
  private val onCollisionImpact: () -> Unit,
  private val onDamageEvent: (DamageEvent) -> Unit = {},
  private val onThunder: () -> Unit = {},
  private val onRenderStatus: (RenderStatus) -> Unit = {},
) : SurfaceView(context), SurfaceHolder.Callback, Choreographer.FrameCallback {

  private data class SceneryItem(
    val asset: FilamentAsset,
    val baseX: Float,
    val baseY: Float,
    val baseZ: Float,
    val baseYaw: Float,
    val baseScale: Float,
    val swayFactor: Float,
    val phase: Float,
  )

  private data class VehicleVisual(
    val asset: FilamentAsset,
    val signature: String,
    val isCustomGlb: Boolean,
    val wheelRest: Map<String, FloatArray>,
    val autoScale: Float,
    val baseOffsetY: Float,
    val centerX: Float,
    val centerZ: Float,
    val damageAsset: FilamentAsset?,
    val lightAsset: FilamentAsset?,
  )

  private data class CharacterVisual(
    val asset: FilamentAsset,
    val signature: String,
    val isCustomGlb: Boolean,
    val jointRest: Map<String, FloatArray>,
    val autoScale: Float,
    val baseOffsetY: Float,
  )

  private sealed class PreparedJob(val generation: Int, val label: String) {
    class WorldGlb(
      generation: Int,
      val texSize: Int,
      val worldBuf: ByteBuffer,
      val puddlesBuf: ByteBuffer,
      val cloudsBuf: ByteBuffer,
      val rainBuf: ByteBuffer,
    ) : PreparedJob(generation, "Building showroom")

    class SceneryPlacement(
      generation: Int,
      val signature: String,
      val clearExisting: Boolean,
      val buffer: ByteBuffer,
      val isHero: Boolean,
      val targetExtent: Float,
      val x: Float,
      val yBase: Float,
      val z: Float,
      val yaw: Float,
      val scale: Float,
      val swayFactor: Float,
      val phase: Float,
    ) : PreparedJob(generation, "Placing landscaping")

    class VehicleGlb(
      generation: Int,
      val carId: Long,
      val signature: String,
      val bodyClass: String,
      val buffer: ByteBuffer,
      val isCustomGlb: Boolean,
      val damageBuf: ByteBuffer,
      val lightBuf: ByteBuffer,
    ) : PreparedJob(generation, "Loading fleet")

    class PlayerGlb(
      generation: Int,
      val signature: String,
      val buffer: ByteBuffer,
      val isCustomGlb: Boolean,
    ) : PreparedJob(generation, "Loading avatar")

    class BuyerGlb(
      generation: Int,
      val buyerId: Long,
      val signature: String,
      val buffer: ByteBuffer,
    ) : PreparedJob(generation, "Loading buyers")
  }

  private var engine: Engine? = null
  private var renderer: Renderer? = null
  private var scene: Scene? = null
  private var filamentView: View? = null
  private var camera: Camera? = null
  private var swapChain: SwapChain? = null
  private var skybox: Skybox? = null
  private var indirectLight: IndirectLight? = null
  private var colorGrading: ColorGrading? = null
  private var sunEntity: Int = 0
  private val showroomLightEntities = mutableListOf<Int>()
  private val streetLightEntities = mutableListOf<Int>()

  private var materialProvider: UbershaderProvider? = null
  private var assetLoader: AssetLoader? = null
  private var resourceLoader: ResourceLoader? = null

  private var worldAsset: FilamentAsset? = null
  private var puddlesAsset: FilamentAsset? = null
  private var cloudsAsset: FilamentAsset? = null
  private var rainAsset: FilamentAsset? = null
  private val sceneryItems = mutableListOf<SceneryItem>()
  private val vehicleVisuals = mutableMapOf<Long, VehicleVisual>()
  private val buyerVisuals = mutableMapOf<Long, CharacterVisual>()
  private var playerVisual: CharacterVisual? = null

  private val uploadQueue = ConcurrentLinkedQueue<PreparedJob>()
  private val pendingVehicleSigs = mutableMapOf<Long, String>()
  private val pendingBuyerSigs = mutableMapOf<Long, String>()
  private var pendingPlayerSig: String? = null
  private var queuedWorldTexSize = -1
  private var queuedScenerySignature = ""
  private var queuedJobCount = 0
  private var uploadedJobCount = 0
  private val activeBgBuilders = AtomicInteger(0)

  @Volatile private var initGeneration = 0
  @Volatile private var bgScope: CoroutineScope = newBgScope()
  @Volatile private var isInitializing = false
  @Volatile private var isRendering = false
  @Volatile private var isDestroyed = false
  @Volatile private var engineFailed = false
  @Volatile private var safeMode: Boolean = AppErrorReporter.safeModeEnabled.value
  @Volatile private var allowFullAssetsOnEmulator = false
  private var surfaceReady = false
  private var lastFrameNanos = 0L
  private var consecutiveFrameErrors = 0
  private var hasEmittedReady = false
  private var hasMarkedHealthy = false
  private var pendingSync = true
  private var pendingWorldRebuild = false
  private var lastViewportW = 0
  private var lastViewportH = 0

  @Volatile private var currentState = DealershipStateEntity()
  @Volatile private var currentVehicles: List<VehicleEntity> = emptyList()
  @Volatile private var currentBuyers: List<BuyerNpcEntity> = emptyList()
  @Volatile private var gameMode: GameMode = GameMode.TITLE
  @Volatile private var drivingCamMode: DrivingCameraMode = DrivingCameraMode.CHASE
  @Volatile private var inspectVehicleId: Long? = null
  @Volatile private var negotiateBuyerId: Long? = null

  private var camPosX = 14f
  private var camPosY = 4.4f
  private var camPosZ = 18.5f
  private var camTargetX = 0f
  private var camTargetY = 1.6f
  private var camTargetZ = -1.5f
  private var camFov = 50.0
  private var lastDofEnabled: Boolean? = null
  private var lastProjFov = -1.0
  private var lastProjAspect = -1.0

  private var activePreset: GraphicsPreset = GraphicsQualityManager.detectDevicePreset(context)
  private var lastPresetId = ""
  private var lastWorldTexSize = -1
  private var lastLightingKey = ""
  private var lastGradedKey = ""
  private var smoothExposureOffset = 0f
  private var rainFallY = 0f
  private var lastStatusEmitted: RenderStatus? = null

  private val tmpMatA = FloatArray(16)
  private val tmpMatB = FloatArray(16)
  private val tmpMatC = FloatArray(16)
  private val rng = Random(13)
  private val isSafeEmulatorMode: Boolean = GraphicsQualityManager.isEmulator()

  private val lightweightAssets: Boolean
    get() = safeMode || (isSafeEmulatorMode && !allowFullAssetsOnEmulator)

  init {
    setZOrderOnTop(false)
    setZOrderMediaOverlay(false)
    holder.setFormat(PixelFormat.OPAQUE)
    holder.addCallback(this)
    emitStatus(RenderStatus.Initializing)
    AppErrorReporter.record(
      DiagnosticSeverity.INFO,
      "Renderer",
      "SurfaceView created (emulator=$isSafeEmulatorMode, safeMode=$safeMode, preset=${activePreset.label})",
    )
  }

  private fun newBgScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private fun emitStatus(status: RenderStatus) {
    if (lastStatusEmitted == status) return
    lastStatusEmitted = status
    post { onRenderStatus(status) }
  }

  private fun scheduleDeferredInit() {
    if (isDestroyed || engineFailed || engine != null || isInitializing || !surfaceReady) return
    isInitializing = true
    emitStatus(RenderStatus.Initializing)
    post {
      if (isDestroyed || !surfaceReady || engine != null || engineFailed) {
        isInitializing = false
        return@post
      }
      try {
        initFilament()
        val scHolder = holder
        if (scHolder.surface != null && scHolder.surface.isValid) {
          attachSwapChainAndViewport(scHolder)
        }
        startLoop()
      } catch (err: Throwable) {
        handleFatalRenderError("3D engine failed to start", err)
      } finally {
        isInitializing = false
      }
    }
  }

  private fun handleFatalRenderError(summary: String, err: Throwable) {
    engineFailed = true
    stopLoop()
    AppErrorReporter.record(DiagnosticSeverity.ERROR, "Renderer", summary, err)
    tearDownEngineResources()
    val detail = "${err::class.java.simpleName}: ${err.message ?: "no detail"}"
    emitStatus(RenderStatus.Error(summary, detail))
  }

  private fun initFilament() {
    val gen = initGeneration
    Gltfio.init()
    Utils.init()

    val eng = if (safeMode || isSafeEmulatorMode) {
      runCatching { Engine.create(Engine.Backend.OPENGL) }
        .onFailure {
          AppErrorReporter.record(
            DiagnosticSeverity.WARNING,
            "Renderer",
            "OpenGL ES backend init failed, falling back to default backend",
            it,
          )
        }
        .getOrElse { Engine.create() }
    } else {
      runCatching { Engine.create() }
        .onFailure {
          AppErrorReporter.record(
            DiagnosticSeverity.WARNING,
            "Renderer",
            "Default backend init failed, falling back to OpenGL ES",
            it,
          )
        }
        .getOrElse { Engine.create(Engine.Backend.OPENGL) }
    }

    if (isDestroyed || gen != initGeneration) {
      runCatching { eng.destroy() }
      return
    }

    engine = eng
    renderer = eng.createRenderer()
    val scn = eng.createScene()
    scene = scn
    val vw = eng.createView()
    filamentView = vw
    val camEntity = EntityManager.get().create()
    val cam = eng.createCamera(camEntity)
    camera = cam

    vw.scene = scn
    vw.camera = cam
    val lowSpec = safeMode || isSafeEmulatorMode
    vw.antiAliasing = if (lowSpec) View.AntiAliasing.NONE else View.AntiAliasing.FXAA
    vw.dithering = if (lowSpec) View.Dithering.NONE else View.Dithering.TEMPORAL
    vw.isPostProcessingEnabled = !safeMode

    val sky = Skybox.Builder().color(0.36f, 0.54f, 0.78f, 1.0f).build(eng)
    skybox = sky
    scn.skybox = sky

    updateIndirectLight(eng, scn, goldenFactor = 0.35f, overcast = 0f, isNight = false, flash = 0f)

    sunEntity = EntityManager.get().create()
    buildSunLight(eng, scn, activePreset)

    val spotDefs = listOf(
      Triple(0f, 4.7f, -1.5f),
      Triple(-7.2f, 4.7f, -2.5f),
      Triple(7.2f, 4.7f, -2.5f),
      Triple(0f, 4.6f, -6.2f),
    )
    spotDefs.forEach { (lx, ly, lz) ->
      val e = EntityManager.get().create()
      LightManager.Builder(LightManager.Type.POINT)
        .color(1.0f, 0.91f, 0.78f)
        .intensity(64_000f)
        .falloff(18f)
        .castShadows(false)
        .build(eng, e)
      setEntityTransform(eng, e, lx, ly, lz, 0f, 0f, 0f, 1f)
      scn.addEntity(e)
      showroomLightEntities += e
    }

    listOf(
      Pair(-24f, 24.2f), Pair(0f, 24.2f), Pair(24f, 24.2f),
      Pair(-18f, 33.8f), Pair(18f, 33.8f),
      Pair(50f, 0f), Pair(-50f, 0f),
    ).forEach { (lx, lz) ->
      val e = EntityManager.get().create()
      LightManager.Builder(LightManager.Type.POINT)
        .color(1.0f, 0.84f, 0.62f)
        .intensity(0f)
        .falloff(24f)
        .castShadows(false)
        .build(eng, e)
      setEntityTransform(eng, e, lx, 5.6f, lz, 0f, 0f, 0f, 1f)
      scn.addEntity(e)
      streetLightEntities += e
    }

    val mp = UbershaderProvider(eng)
    materialProvider = mp
    assetLoader = AssetLoader(eng, mp, EntityManager.get())
    resourceLoader = ResourceLoader(eng)

    applyGraphicsPreset(eng, vw, scn, activePreset, rebuildSun = false)
    queueWorldAndWeatherBuild(activePreset)
    pendingSync = true
    emitStatus(RenderStatus.Loading("Preparing showroom", 0, maxOf(1, queuedJobCount)))
    AppErrorReporter.record(
      DiagnosticSeverity.INFO,
      "Renderer",
      "Filament engine ready (lightweightAssets=$lightweightAssets, shadows=${vw.isShadowingEnabled})",
    )
  }

  private fun attachSwapChainAndViewport(holder: SurfaceHolder) {
    val eng = engine ?: return
    swapChain?.let { old -> runCatching { eng.destroySwapChain(old) } }
    swapChain = eng.createSwapChain(holder.surface)
    val w = if (lastViewportW > 0) lastViewportW else width
    val h = if (lastViewportH > 0) lastViewportH else height
    if (w > 0 && h > 0) {
      filamentView?.viewport = Viewport(0, 0, w, h)
      val aspect = w.toDouble() / h.toDouble()
      lastProjFov = camFov
      lastProjAspect = aspect
      camera?.setProjection(camFov, aspect, 0.25, activePreset.drawDistance, Camera.Fov.VERTICAL)
    }
  }

  private fun buildSunLight(eng: Engine, scn: Scene, preset: GraphicsPreset) {
    val mapSz = GraphicsQualityManager.safeShadowMapSize(preset, safeMode || isSafeEmulatorMode)
    val cascades = if (safeMode || isSafeEmulatorMode) 1 else preset.shadowCascades.coerceIn(1, 3)
    LightManager.Builder(LightManager.Type.DIRECTIONAL)
      .color(1.0f, 0.94f, 0.84f)
      .intensity(108_000f)
      .direction(0.58f, -0.46f, -0.67f)
      .castShadows(!safeMode)
      .shadowOptions(
        LightManager.ShadowOptions().apply {
          mapSize = mapSz
          shadowCascades = cascades
          constantBias = 0.002f
          normalBias = 0.65f
          shadowFar = 115f
          shadowBulbRadius = 2.0f
          screenSpaceContactShadows = false
        }
      )
      .build(eng, sunEntity)
    scn.addEntity(sunEntity)
  }

  private fun applyGraphicsPreset(
    eng: Engine,
    vw: View,
    scn: Scene,
    preset: GraphicsPreset,
    rebuildSun: Boolean = true,
  ) {
    activePreset = preset
    lastPresetId = preset.id
    val lowSpec = safeMode || isSafeEmulatorMode
    vw.isShadowingEnabled = !safeMode && currentState.highQualityShadows
    vw.dynamicResolutionOptions = View.DynamicResolutionOptions().apply {
      enabled = preset.dynamicResEnabled && !lowSpec
      minScale = preset.dynamicResMinScale
      maxScale = preset.dynamicResMaxScale
      quality = View.QualityLevel.MEDIUM
    }
    vw.temporalAntiAliasingOptions = View.TemporalAntiAliasingOptions().apply {
      enabled = preset.useTaa && !lowSpec
      feedback = 0.14f
      filterWidth = 1.0f
    }
    vw.multiSampleAntiAliasingOptions = View.MultiSampleAntiAliasingOptions().apply {
      enabled = preset.useMsaa && !preset.useTaa && !lowSpec
      sampleCount = 4
    }
    vw.ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
      enabled = preset.aoEnabled && !lowSpec
      radius = 0.55f
      intensity = 1.05f
      power = 1.20f
      bias = 0.0005f
      resolution = 0.5f
      bilateralThreshold = 0.05f
      bentNormals = false
      quality = preset.aoQuality
      upsampling = View.QualityLevel.LOW
      lowPassFilter = View.QualityLevel.MEDIUM
    }
    vw.screenSpaceReflectionsOptions = View.ScreenSpaceReflectionsOptions().apply {
      enabled = false
    }
    if (safeMode) {
      vw.depthOfFieldOptions = View.DepthOfFieldOptions().apply { enabled = false }
      vw.bloomOptions = View.BloomOptions().apply { enabled = false }
      vw.fogOptions = View.FogOptions().apply { enabled = false }
    }
    if (rebuildSun && sunEntity != 0) {
      runCatching { eng.lightManager.destroy(sunEntity) }
      runCatching { scn.removeEntities(intArrayOf(sunEntity)) }
      buildSunLight(eng, scn, preset)
    }
    lastLightingKey = ""
    lastGradedKey = ""
    lastProjFov = -1.0
    lastDofEnabled = null
  }

  private fun queueWorldAndWeatherBuild(preset: GraphicsPreset) {
    val texSize = if (safeMode || isSafeEmulatorMode) 64 else preset.textureSize.coerceIn(128, 256)
    if (queuedWorldTexSize == texSize) return
    queuedWorldTexSize = texSize
    val gen = initGeneration
    val rainDrops = if (safeMode) 0 else preset.maxRainDrops
    queuedJobCount++
    activeBgBuilders.incrementAndGet()

    bgScope.launch {
      try {
        val worldBuf = ShowroomAssetFactory.buildWorldGlb(texSize)
        val puddlesBuf = ShowroomAssetFactory.buildPuddlesGlb()
        val cloudsBuf = ShowroomAssetFactory.buildCloudStrataGlb()
        val rainBuf = ShowroomAssetFactory.buildRainStreaksGlb(rainDrops)
        if (gen == initGeneration && !isDestroyed) {
          uploadQueue.add(PreparedJob.WorldGlb(gen, texSize, worldBuf, puddlesBuf, cloudsBuf, rainBuf))
        }
      } catch (err: Throwable) {
        AppErrorReporter.record(DiagnosticSeverity.ERROR, "WorldGen", "Failed to build showroom geometry", err)
        if (gen == initGeneration) {
          post { handleFatalRenderError("Showroom geometry failed to build", err) }
        }
      } finally {
        if (gen == initGeneration) activeBgBuilders.decrementAndGet()
      }
    }
  }

  private fun queueDynamicAssets() {
    val gen = initGeneration
    val skipHeavyGlbs = lightweightAssets

    // 1. Scenery (deduplicated generation off the UI thread)
    val treePath = if (skipHeavyGlbs) null else currentState.treeMintModelPath
    val plantPath = if (skipHeavyGlbs) null else currentState.plantMintModelPath
    val heroCap = if (skipHeavyGlbs) 0 else activePreset.maxHeroSceneryGlbs
    val scenSig = "${treePath.orEmpty()}|${plantPath.orEmpty()}|$heroCap|$skipHeavyGlbs"
    if (scenSig != queuedScenerySignature) {
      queuedScenerySignature = scenSig
      val palmCount = WorldLayout.palmPositions.size
      val cypressCount = WorldLayout.cypressPositions.size
      val planterCount = WorldLayout.planterPositions.size
      val totalScenery = palmCount + cypressCount + planterCount
      queuedJobCount += totalScenery
      activeBgBuilders.incrementAndGet()

      bgScope.launch {
        try {
          val stdPalmBuf = ShowroomAssetFactory.buildPalmTreeGlb()
          val heroPalmBuf = if (!treePath.isNullOrBlank() && heroCap > 0) {
            withContext(Dispatchers.IO) { loadAssetOrFile(treePath) }
          } else null
          val cypressBuf = ShowroomAssetFactory.buildCypressTreeGlb()
          val stdPlanterBuf = ShowroomAssetFactory.buildPlanterGlb()
          val heroPlanterBuf = if (!plantPath.isNullOrBlank() && heroCap > 0) {
            withContext(Dispatchers.IO) { loadAssetOrFile(plantPath) }
          } else null

          var first = true
          WorldLayout.palmPositions.forEachIndexed { idx, (px, pz, scale) ->
            if (gen != initGeneration || isDestroyed) return@launch
            val useHero = heroPalmBuf != null && idx < heroCap
            val src = if (useHero) heroPalmBuf!! else stdPalmBuf
            uploadQueue.add(
              PreparedJob.SceneryPlacement(
                generation = gen,
                signature = scenSig,
                clearExisting = first,
                buffer = duplicateLittleEndian(src),
                isHero = useHero,
                targetExtent = 7.8f,
                x = px, yBase = 0f, z = pz,
                yaw = idx * 1.17f, scale = scale,
                swayFactor = 0.032f, phase = idx * 0.91f,
              )
            )
            first = false
          }
          WorldLayout.cypressPositions.forEachIndexed { idx, (cx, cz, scale) ->
            if (gen != initGeneration || isDestroyed) return@launch
            uploadQueue.add(
              PreparedJob.SceneryPlacement(
                generation = gen,
                signature = scenSig,
                clearExisting = first,
                buffer = duplicateLittleEndian(cypressBuf),
                isHero = false,
                targetExtent = 1f,
                x = cx, yBase = 0f, z = cz,
                yaw = idx * 0.85f, scale = scale,
                swayFactor = 0.018f, phase = idx * 1.37f,
              )
            )
            first = false
          }
          WorldLayout.planterPositions.forEachIndexed { idx, (lx, lz) ->
            if (gen != initGeneration || isDestroyed) return@launch
            val useHero = heroPlanterBuf != null && idx < heroCap
            val src = if (useHero) heroPlanterBuf!! else stdPlanterBuf
            uploadQueue.add(
              PreparedJob.SceneryPlacement(
                generation = gen,
                signature = scenSig,
                clearExisting = first,
                buffer = duplicateLittleEndian(src),
                isHero = useHero,
                targetExtent = 1.50f,
                x = lx, yBase = WorldLayout.groundHeightAt(lx, lz), z = lz,
                yaw = idx * 0.7f, scale = 1f,
                swayFactor = 0f, phase = 0f,
              )
            )
            first = false
          }
        } catch (err: Throwable) {
          AppErrorReporter.record(DiagnosticSeverity.WARNING, "SceneryGen", "Scenery batch error", err)
        } finally {
          if (gen == initGeneration) activeBgBuilders.decrementAndGet()
        }
      }
    }

    // 2. Vehicles
    val scn = scene
    val loader = assetLoader
    val activeCarIds = currentVehicles.map { it.id }.toSet()
    if (scn != null && loader != null) {
      vehicleVisuals.keys.filter { it !in activeCarIds }.toList().forEach { id ->
        vehicleVisuals.remove(id)?.let { destroyVehicleVisual(scn, loader, it) }
        pendingVehicleSigs.remove(id)
      }
    }
    currentVehicles.forEach { car ->
      val effPath = if (skipHeavyGlbs) "" else car.localGlbPath.orEmpty()
      val sig = "${car.bodyClass}|${car.colorHex}|${car.roughness}|${car.clearcoat}|${car.isDetailed}|$effPath|$skipHeavyGlbs"
      if (vehicleVisuals[car.id]?.signature == sig || pendingVehicleSigs[car.id] == sig) return@forEach
      pendingVehicleSigs[car.id] = sig
      queuedJobCount++
      activeBgBuilders.incrementAndGet()

      bgScope.launch {
        try {
          val customBuf = if (effPath.isNotBlank()) {
            withContext(Dispatchers.IO) { loadAssetOrFile(effPath) }
          } else null
          val mainBuf = customBuf ?: ShowroomAssetFactory.buildVehicleGlb(car)
          val dmgBuf = ShowroomAssetFactory.buildDamageOverlayGlb(car.bodyClass)
          val lightBuf = ShowroomAssetFactory.buildLightBeamOverlayGlb(car.bodyClass)
          if (gen == initGeneration && !isDestroyed) {
            uploadQueue.add(
              PreparedJob.VehicleGlb(
                generation = gen,
                carId = car.id,
                signature = sig,
                bodyClass = car.bodyClass,
                buffer = mainBuf,
                isCustomGlb = customBuf != null,
                damageBuf = dmgBuf,
                lightBuf = lightBuf,
              )
            )
          }
        } catch (err: Throwable) {
          AppErrorReporter.record(DiagnosticSeverity.WARNING, "VehicleGen", "Failed building ${car.make} ${car.model}", err)
        } finally {
          if (gen == initGeneration) activeBgBuilders.decrementAndGet()
        }
      }
    }

    // 3. Player character
    val effPlayerPath = if (skipHeavyGlbs) "" else currentState.characterMintModelPath.orEmpty()
    val pSig = if (effPlayerPath.isNotBlank()) "$effPlayerPath|$skipHeavyGlbs" else "default_player|$skipHeavyGlbs"
    if (playerVisual?.signature != pSig && pendingPlayerSig != pSig) {
      pendingPlayerSig = pSig
      queuedJobCount++
      activeBgBuilders.incrementAndGet()
      bgScope.launch {
        try {
          val customBuf = if (effPlayerPath.isNotBlank()) {
            withContext(Dispatchers.IO) { loadAssetOrFile(effPlayerPath) }
          } else null
          val mainBuf = customBuf ?: ShowroomAssetFactory.buildCharacterGlb(0xFF1F2A36L, 0xFF282B30L, 0xFFD9AE8CL)
          if (gen == initGeneration && !isDestroyed) {
            uploadQueue.add(PreparedJob.PlayerGlb(gen, pSig, mainBuf, customBuf != null))
          }
        } catch (err: Throwable) {
          AppErrorReporter.record(DiagnosticSeverity.WARNING, "AvatarGen", "Failed building player avatar", err)
        } finally {
          if (gen == initGeneration) activeBgBuilders.decrementAndGet()
        }
      }
    }

    // 4. Buyer NPCs
    val activeBuyers = currentBuyers.filter { it.active }
    val activeBuyerIds = activeBuyers.map { it.id }.toSet()
    if (scn != null && loader != null) {
      buyerVisuals.keys.filter { it !in activeBuyerIds }.toList().forEach { id ->
        buyerVisuals.remove(id)?.let { destroyAssetSafe(scn, loader, it.asset) }
        pendingBuyerSigs.remove(id)
      }
    }
    activeBuyers.forEach { b ->
      val sig = "${b.fullName}|${b.jacketHex}|${b.pantsHex}|${b.skinHex}"
      if (buyerVisuals[b.id]?.signature == sig || pendingBuyerSigs[b.id] == sig) return@forEach
      pendingBuyerSigs[b.id] = sig
      queuedJobCount++
      activeBgBuilders.incrementAndGet()
      bgScope.launch {
        try {
          val buf = ShowroomAssetFactory.buildCharacterGlb(b.jacketHex, b.pantsHex, b.skinHex)
          if (gen == initGeneration && !isDestroyed) {
            uploadQueue.add(PreparedJob.BuyerGlb(gen, b.id, sig, buf))
          }
        } catch (err: Throwable) {
          AppErrorReporter.record(DiagnosticSeverity.WARNING, "BuyerGen", "Failed building buyer ${b.fullName}", err)
        } finally {
          if (gen == initGeneration) activeBgBuilders.decrementAndGet()
        }
      }
    }
  }

  private fun drainPreparedUploads() {
    val eng = engine ?: return
    val scn = scene ?: return
    val loader = assetLoader ?: return
    val deadlineNs = System.nanoTime() + UPLOAD_BUDGET_NANOS
    var processed = 0
    var lastPhase = "Loading 3D scene"

    while (processed < MAX_UPLOADS_PER_FRAME) {
      val job = uploadQueue.poll() ?: break
      if (job.generation != initGeneration) continue
      lastPhase = job.label
      when (job) {
        is PreparedJob.WorldGlb -> {
          lastWorldTexSize = job.texSize
          worldAsset?.let { destroyAssetSafe(scn, loader, it) }
          puddlesAsset?.let { destroyAssetSafe(scn, loader, it) }
          cloudsAsset?.let { destroyAssetSafe(scn, loader, it) }
          rainAsset?.let { destroyAssetSafe(scn, loader, it) }

          worldAsset = loadGlbBuffer(job.worldBuf)?.also { addEntitiesSafe(scn, it.entities) }
          puddlesAsset = loadGlbBuffer(job.puddlesBuf)?.also { addEntitiesSafe(scn, it.entities) }
          cloudsAsset = loadGlbBuffer(job.cloudsBuf)?.also { addEntitiesSafe(scn, it.entities) }
          rainAsset = loadGlbBuffer(job.rainBuf)?.also { addEntitiesSafe(scn, it.entities) }
        }

        is PreparedJob.SceneryPlacement -> {
          if (job.clearExisting) {
            sceneryItems.forEach { destroyAssetSafe(scn, loader, it.asset) }
            sceneryItems.clear()
          }
          val asset = loadGlbBuffer(job.buffer)
          if (asset != null) {
            val s = if (job.isHero) computeAutoScaleMax(asset, job.targetExtent) * job.scale else job.scale
            val yOff = if (job.isHero) computeGroundOffset(asset, s) else 0f
            setEntityTransform(eng, asset.root, job.x, job.yBase + yOff, job.z, 0f, job.yaw, 0f, s)
            addEntitiesSafe(scn, asset.entities)
            sceneryItems += SceneryItem(asset, job.x, job.yBase + yOff, job.z, job.yaw, s, job.swayFactor, job.phase)
          }
        }

        is PreparedJob.VehicleGlb -> {
          if (pendingVehicleSigs[job.carId] == job.signature) {
            pendingVehicleSigs.remove(job.carId)
          }
          vehicleVisuals.remove(job.carId)?.let { destroyVehicleVisual(scn, loader, it) }
          val asset = loadGlbBuffer(job.buffer)
          if (asset != null) {
            val scale = if (job.isCustomGlb) computeVehicleScale(asset, job.bodyClass) else 1f
            val yOff = if (job.isCustomGlb) computeGroundOffset(asset, scale) else 0f
            val cX = if (job.isCustomGlb && asset.boundingBox.center[0].isFinite()) -asset.boundingBox.center[0] * scale else 0f
            val cZ = if (job.isCustomGlb && asset.boundingBox.center[2].isFinite()) -asset.boundingBox.center[2] * scale else 0f
            val wheels = if (!job.isCustomGlb) captureWheelRests(eng, asset) else emptyMap()
            addEntitiesSafe(scn, asset.entities)

            val dmgAsset = loadGlbBuffer(job.damageBuf)?.also { addEntitiesSafe(scn, it.entities) }
            val lightAsset = loadGlbBuffer(job.lightBuf)?.also { addEntitiesSafe(scn, it.entities) }
            vehicleVisuals[job.carId] = VehicleVisual(
              asset, job.signature, job.isCustomGlb, wheels, scale, yOff, cX, cZ, dmgAsset, lightAsset
            )
          }
        }

        is PreparedJob.PlayerGlb -> {
          if (pendingPlayerSig == job.signature) pendingPlayerSig = null
          playerVisual?.let { destroyAssetSafe(scn, loader, it.asset) }
          val asset = loadGlbBuffer(job.buffer)
          if (asset != null) {
            val scale = if (job.isCustomGlb) computeAutoScaleMax(asset, 1.80f) else 1f
            val yOff = if (job.isCustomGlb) computeGroundOffset(asset, scale) else 0f
            val rest = if (!job.isCustomGlb) captureJointRests(eng, asset) else emptyMap()
            addEntitiesSafe(scn, asset.entities)
            playerVisual = CharacterVisual(asset, job.signature, job.isCustomGlb, rest, scale, yOff)
          }
        }

        is PreparedJob.BuyerGlb -> {
          if (pendingBuyerSigs[job.buyerId] == job.signature) {
            pendingBuyerSigs.remove(job.buyerId)
          }
          buyerVisuals.remove(job.buyerId)?.let { destroyAssetSafe(scn, loader, it.asset) }
          val asset = loadGlbBuffer(job.buffer)
          if (asset != null) {
            val rest = captureJointRests(eng, asset)
            addEntitiesSafe(scn, asset.entities)
            buyerVisuals[job.buyerId] = CharacterVisual(asset, job.signature, false, rest, 1f, 0f)
          }
        }
      }

      uploadedJobCount++
      processed++
      if (System.nanoTime() >= deadlineNs) break
    }

    if (!hasEmittedReady) {
      val stillPending = uploadQueue.isNotEmpty() || activeBgBuilders.get() > 0 || worldAsset == null
      if (stillPending) {
        emitStatus(RenderStatus.Loading(lastPhase, uploadedJobCount.coerceAtMost(maxOf(1, queuedJobCount)), maxOf(1, queuedJobCount)))
      } else {
        hasEmittedReady = true
        emitStatus(RenderStatus.Ready)
      }
    }
  }

  private fun updateIndirectLight(
    eng: Engine,
    scn: Scene,
    goldenFactor: Float,
    overcast: Float,
    isNight: Boolean,
    flash: Float,
  ) {
    val skyR: Float
    val skyG: Float
    val skyB: Float
    val intensity: Float
    if (isNight) {
      skyR = 0.24f; skyG = 0.30f; skyB = 0.48f
      intensity = 10_500f + flash * 65_000f
    } else {
      val baseR = 0.68f + goldenFactor * 0.14f
      val baseG = 0.72f - goldenFactor * 0.04f
      val baseB = 0.80f - goldenFactor * 0.16f
      skyR = baseR * (1f - overcast * 0.32f) + overcast * 0.22f
      skyG = baseG * (1f - overcast * 0.26f) + overcast * 0.22f
      skyB = baseB * (1f - overcast * 0.20f) + overcast * 0.22f
      intensity = (32_000f - overcast * 11_000f) + flash * 85_000f
    }
    val sh = floatArrayOf(
      skyR * 0.82f, skyG * 0.82f, skyB * 0.84f,
      skyR * 0.22f, skyG * 0.28f, skyB * 0.40f,
      0.16f, 0.14f, 0.10f,
      -0.12f * (1f - overcast), -0.05f * (1f - overcast), 0.04f,
      0.03f, 0.02f, 0.02f,
      -0.02f, 0.02f, 0.03f,
      0.04f, 0.04f, 0.04f,
      -0.02f, 0.01f, 0.02f,
      0.06f, 0.04f, 0.02f,
    )
    val oldIbl = indirectLight
    val nextIbl = IndirectLight.Builder().irradiance(3, sh).intensity(intensity).build(eng)
    scn.indirectLight = nextIbl
    indirectLight = nextIbl
    oldIbl?.let { runCatching { eng.destroyIndirectLight(it) } }
  }

  private fun applyTimeOfDayColorGrading(
    eng: Engine,
    vw: View,
    hourRaw: Float,
    weather: WeatherCondition,
    exposureOffset: Float,
  ) {
    val h = ((hourRaw % 24f) + 24f) % 24f
    val isNight = h < 5.5f || h >= 20.5f
    val isGolden = (h in 5.8f..8.2f) || (h in 16.0f..19.2f)
    val isDusk = h in 19.2f..20.5f
    val isStorm = weather == WeatherCondition.STORM || weather == WeatherCondition.RAIN
    val isFog = weather == WeatherCondition.FOG || weather == WeatherCondition.OVERCAST

    val baseExp: Float
    val contrast: Float
    val sat: Float
    val vibrance: Float
    val wbTemp: Float
    val wbTint: Float
    val shadows: FloatArray
    val midtones: FloatArray
    val highlights: FloatArray

    when {
      isNight -> {
        baseExp = -0.05f; contrast = 1.12f; sat = 0.94f; vibrance = 0.98f
        wbTemp = -0.10f; wbTint = 0.01f
        shadows = floatArrayOf(0.92f, 0.96f, 1.06f, 0.0f)
        midtones = floatArrayOf(0.98f, 1.00f, 1.02f, 0.0f)
        highlights = floatArrayOf(1.06f, 1.02f, 0.96f, 0.0f)
      }
      isStorm -> {
        baseExp = -0.02f; contrast = 1.08f; sat = 0.88f; vibrance = 0.92f
        wbTemp = -0.08f; wbTint = 0.0f
        shadows = floatArrayOf(0.94f, 0.98f, 1.05f, 0.0f)
        midtones = floatArrayOf(0.97f, 0.99f, 1.01f, 0.0f)
        highlights = floatArrayOf(1.00f, 1.02f, 1.04f, 0.0f)
      }
      isFog -> {
        baseExp = 0.06f; contrast = 1.01f; sat = 0.90f; vibrance = 0.94f
        wbTemp = -0.03f; wbTint = 0.0f
        shadows = floatArrayOf(0.97f, 0.99f, 1.02f, 0.0f)
        midtones = floatArrayOf(1.00f, 1.00f, 1.00f, 0.0f)
        highlights = floatArrayOf(1.02f, 1.01f, 1.0f, 0.0f)
      }
      isDusk -> {
        baseExp = 0.04f; contrast = 1.09f; sat = 1.04f; vibrance = 1.05f
        wbTemp = 0.05f; wbTint = 0.03f
        shadows = floatArrayOf(0.92f, 0.96f, 1.06f, 0.0f)
        midtones = floatArrayOf(1.02f, 1.00f, 0.98f, 0.0f)
        highlights = floatArrayOf(1.10f, 1.00f, 0.94f, 0.0f)
      }
      isGolden -> {
        baseExp = 0.12f; contrast = 1.07f; sat = 1.05f; vibrance = 1.06f
        wbTemp = 0.09f; wbTint = 0.01f
        shadows = floatArrayOf(0.94f, 0.97f, 1.04f, 0.0f)
        midtones = floatArrayOf(1.02f, 1.00f, 0.98f, 0.0f)
        highlights = floatArrayOf(1.10f, 1.04f, 0.95f, 0.0f)
      }
      else -> {
        baseExp = 0.08f; contrast = 1.05f; sat = 1.02f; vibrance = 1.03f
        wbTemp = 0.01f; wbTint = 0.0f
        shadows = floatArrayOf(0.95f, 0.98f, 1.04f, 0.0f)
        midtones = floatArrayOf(1.00f, 1.00f, 1.00f, 0.0f)
        highlights = floatArrayOf(1.04f, 1.03f, 1.01f, 0.0f)
      }
    }

    val oldCg = colorGrading
    val cg = ColorGrading.Builder()
      .toneMapper(ToneMapper.ACES())
      .exposure(baseExp + exposureOffset)
      .whiteBalance(wbTemp, wbTint)
      .shadowsMidtonesHighlights(shadows, midtones, highlights, floatArrayOf(0.0f, 0.28f, 0.60f, 1.0f))
      .contrast(contrast)
      .saturation(sat)
      .vibrance(vibrance)
      .build(eng)
    vw.colorGrading = cg
    colorGrading = cg
    oldCg?.let { runCatching { eng.destroyColorGrading(it) } }
  }

  fun updateSceneData(
    state: DealershipStateEntity,
    vehicles: List<VehicleEntity>,
    buyers: List<BuyerNpcEntity>,
    mode: GameMode,
    drivingCamera: DrivingCameraMode,
    inspectId: Long?,
    negotiateId: Long?,
  ) {
    currentState = state
    currentVehicles = vehicles
    currentBuyers = buyers
    gameMode = mode
    drivingCamMode = drivingCamera
    inspectVehicleId = inspectId
    negotiateBuyerId = negotiateId
    physics.syncInventory(vehicles)
    pendingSync = true
  }

  fun retryEngine(useSafeMode: Boolean) {
    if (isDestroyed) return
    stopLoop()
    initGeneration++
    bgScope.cancel()
    bgScope = newBgScope()
    uploadQueue.clear()
    pendingVehicleSigs.clear()
    pendingBuyerSigs.clear()
    pendingPlayerSig = null
    queuedWorldTexSize = -1
    queuedScenerySignature = ""
    queuedJobCount = 0
    uploadedJobCount = 0
    activeBgBuilders.set(0)
    hasEmittedReady = false
    hasMarkedHealthy = false
    consecutiveFrameErrors = 0
    engineFailed = false
    lastPresetId = ""
    lastWorldTexSize = -1
    lastLightingKey = ""
    lastGradedKey = ""
    lastDofEnabled = null
    lastProjFov = -1.0
    lastProjAspect = -1.0
    pendingSync = true
    pendingWorldRebuild = false

    safeMode = useSafeMode
    allowFullAssetsOnEmulator = !useSafeMode
    AppErrorReporter.setSafeMode(useSafeMode)
    AppErrorReporter.record(
      DiagnosticSeverity.INFO,
      "Renderer",
      "Restarting 3D engine (safeMode=$useSafeMode)",
    )

    tearDownEngineResources()
    emitStatus(RenderStatus.Initializing)
    if (surfaceReady) {
      scheduleDeferredInit()
    }
  }

  fun startLoop() {
    if (isRendering || isDestroyed || engineFailed || !surfaceReady || engine == null) return
    isRendering = true
    lastFrameNanos = 0L
    Choreographer.getInstance().postFrameCallback(this)
  }

  fun stopLoop() {
    isRendering = false
    Choreographer.getInstance().removeFrameCallback(this)
  }

  override fun surfaceCreated(holder: SurfaceHolder) {
    if (isDestroyed) return
    surfaceReady = true
    val eng = engine
    if (eng != null) {
      runCatching {
        attachSwapChainAndViewport(holder)
        startLoop()
      }.onFailure { err -> handleFatalRenderError("Failed to attach display surface", err) }
    } else if (!engineFailed) {
      scheduleDeferredInit()
    }
  }

  override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
    if (isDestroyed || width <= 0 || height <= 0) return
    lastViewportW = width
    lastViewportH = height
    filamentView?.viewport = Viewport(0, 0, width, height)
    val aspect = width.toDouble() / height.toDouble()
    lastProjFov = camFov
    lastProjAspect = aspect
    camera?.setProjection(camFov, aspect, 0.25, activePreset.drawDistance, Camera.Fov.VERTICAL)
  }

  override fun surfaceDestroyed(holder: SurfaceHolder) {
    surfaceReady = false
    stopLoop()
    val eng = engine ?: return
    swapChain?.let { old ->
      runCatching { eng.destroySwapChain(old) }
        .onFailure { AppErrorReporter.record(DiagnosticSeverity.WARNING, "Renderer", "SwapChain destroy warning", it) }
      swapChain = null
    }
  }

  override fun doFrame(frameTimeNanos: Long) {
    if (!isRendering || isDestroyed || engineFailed) return
    if (!surfaceReady) {
      Choreographer.getInstance().postFrameCallback(this)
      return
    }

    var shouldReschedule = true
    try {
      val dt = if (lastFrameNanos == 0L) 1f / 60f else ((frameTimeNanos - lastFrameNanos) * 1e-9f).coerceIn(0.001f, 0.05f)
      lastFrameNanos = frameTimeNanos

      val eng = engine ?: return
      val vw = filamentView ?: return
      val scn = scene ?: return
      val r = renderer ?: return
      val sc = swapChain ?: return

      val resolved = GraphicsQualityManager.resolvePreset(context, currentState.graphicsPreset)
      if (resolved.id != lastPresetId) {
        applyGraphicsPreset(eng, vw, scn, resolved, rebuildSun = true)
        pendingWorldRebuild = true
        pendingSync = true
      }
      if (pendingWorldRebuild) {
        pendingWorldRebuild = false
        queueWorldAndWeatherBuild(activePreset)
      }
      if (pendingSync) {
        pendingSync = false
        queueDynamicAssets()
      }

      drainPreparedUploads()

      val prevImpact = physics.lastImpactSpeed
      physics.step(
        rawDt = dt,
        cars = currentVehicles,
        buyers = currentBuyers,
        isRoaming = gameMode == GameMode.ROAMING,
        isDriving = gameMode == GameMode.DRIVING,
        isNegotiating = gameMode == GameMode.NEGOTIATE,
        sensitivity = currentState.cameraSensitivity,
        onTelemetry = onTelemetry,
      )
      if (physics.lastImpactSpeed > prevImpact + 1.5f) {
        onCollisionImpact()
      }
      physics.lastDamageEvent?.let { ev ->
        physics.lastDamageEvent = null
        onDamageEvent(ev)
      }
      if (physics.thunderTriggered) {
        physics.thunderTriggered = false
        onThunder()
      }

      updateLightingAndWeather(dt)
      updateSceneryWind()
      updateVehicleTransforms()
      updateCharacterTransforms()
      updateCamera(dt)

      val surf = holder.surface
      if (width > 0 && height > 0 && surf != null && surf.isValid) {
        if (r.beginFrame(sc, frameTimeNanos)) {
          r.render(vw)
          r.endFrame()
          consecutiveFrameErrors = 0
          if (!hasMarkedHealthy) {
            hasMarkedHealthy = true
            AppErrorReporter.markLaunchHealthy()
          }
        }
      }
    } catch (err: Throwable) {
      consecutiveFrameErrors++
      AppErrorReporter.record(
        DiagnosticSeverity.ERROR,
        "RenderLoop",
        "Render frame error ($consecutiveFrameErrors/$MAX_CONSECUTIVE_FRAME_ERRORS)",
        err,
      )
      if (consecutiveFrameErrors >= MAX_CONSECUTIVE_FRAME_ERRORS) {
        shouldReschedule = false
        handleFatalRenderError("3D renderer stopped after repeated errors", err)
      }
    } finally {
      if (shouldReschedule && isRendering && !isDestroyed && !engineFailed) {
        Choreographer.getInstance().postFrameCallback(this)
      }
    }
  }

  private fun updateLightingAndWeather(dt: Float) {
    val eng = engine ?: return
    val vw = filamentView ?: return
    val scn = scene ?: return
    val h = ((physics.timeOfDayHours % 24f) + 24f) % 24f
    val weather = physics.activeWeather
    val flash = physics.lightningFlash
    val wetness = physics.wetness
    val rain = physics.rainIntensity

    rainAsset?.let { r ->
      if (!safeMode && rain > 0.04f) {
        rainFallY = (rainFallY - dt * (18f + rain * 8f)) % 14f
        if (rainFallY < 0f) rainFallY += 14f
        val sway = physics.windStrength * 0.14f
        setEntityTransform(eng, r.root, camTargetX, rainFallY - 4f, camTargetZ, sway, 0f, sway * 0.6f, 1f)
      } else {
        setEntityTransform(eng, r.root, 0f, -80f, 0f, 0f, 0f, 0f, 0.001f)
      }
    }

    puddlesAsset?.let { p ->
      val show = !safeMode && wetness > 0.25f
      setEntityTransform(eng, p.root, 0f, if (show) 0f else -4f, 0f, 0f, 0f, 0f, if (show) 1f else 0.001f)
    }

    cloudsAsset?.let { c ->
      val showClouds = weather != WeatherCondition.CLEAR
      val cy = if (showClouds) (if (weather == WeatherCondition.STORM) -14f else 0f) else 90f
      val cx = ((physics.worldTime * (1.2f + physics.windStrength * 3.5f)) % 120f) - 60f
      setEntityTransform(eng, c.root, cx, cy, 0f, 0f, 0f, 0f, if (showClouds) 1f else 0.001f)
    }

    val inShowroom = camPosX in WorldLayout.SHOWROOM_MIN_X..WorldLayout.SHOWROOM_MAX_X &&
      camPosZ in WorldLayout.SHOWROOM_MIN_Z..WorldLayout.SHOWROOM_MAX_Z
    val targetEv = if (inShowroom) 0.14f else 0f
    smoothExposureOffset += (targetEv - smoothExposureOffset) * (dt * 2.2f).coerceAtMost(1f)

    val lowSpec = safeMode || isSafeEmulatorMode
    val wantDof = activePreset.dofEnabled && !lowSpec &&
      (gameMode == GameMode.INSPECT || gameMode == GameMode.NEGOTIATE || gameMode == GameMode.TITLE)
    if (wantDof != lastDofEnabled) {
      lastDofEnabled = wantDof
      vw.depthOfFieldOptions = View.DepthOfFieldOptions().apply {
        enabled = wantDof
        cocScale = 0.7f
        maxApertureDiameter = 0.012f
      }
    }

    val hi = !safeMode && currentState.highQualityShadows
    val key = "${(h * 10).toInt()}|${weather.name}|$hi|${(flash * 5).toInt()}"
    if (key == lastLightingKey) return
    lastLightingKey = key

    vw.isShadowingEnabled = hi

    val dayArc = ((h - 5.5f) / 14.2f).coerceIn(0f, 1f)
    val isNight = h < 5.5f || h >= 20.5f
    val goldenFactor = when {
      h in 5.5f..8.2f -> 1f - ((h - 5.5f) / 2.7f)
      h in 15.8f..19.8f -> ((h - 15.8f) / 4.0f)
      else -> 0f
    }.coerceIn(0f, 1f)
    val overcast = when (weather) {
      WeatherCondition.OVERCAST -> 0.72f
      WeatherCondition.RAIN -> 0.85f
      WeatherCondition.STORM -> 0.96f
      WeatherCondition.FOG -> 0.65f
      WeatherCondition.CLEAR -> 0f
    }

    val sunElev = if (isNight) 0.36f else (0.16f + sin(dayArc * PI.toFloat()) * 0.90f)
    val az = -2.35f + dayArc * 2.15f
    val li = eng.lightManager.getInstance(sunEntity)
    if (li != 0) {
      eng.lightManager.setDirection(li, sin(az) * cos(sunElev), -sin(sunElev), cos(az) * cos(sunElev))
      if (isNight) {
        eng.lightManager.setColor(li, 0.72f + flash * 0.28f, 0.82f + flash * 0.18f, 1.0f)
        eng.lightManager.setIntensity(li, 18_000f + flash * 190_000f)
      } else {
        val r = 1.0f
        val g = (0.97f - goldenFactor * 0.16f) * (1f - overcast * 0.08f) + overcast * 0.08f
        val b = (0.94f - goldenFactor * 0.30f) * (1f - overcast * 0.14f) + overcast * 0.14f
        eng.lightManager.setColor(li, r, g.coerceIn(0.65f, 1f), b.coerceIn(0.55f, 1f))
        val baseSun = (128_000f - goldenFactor * 22_000f) * (1f - overcast * 0.62f)
        eng.lightManager.setIntensity(li, baseSun + flash * 210_000f)
      }
    }

    val showLamps = isNight || h >= 18.2f || h <= 6.8f || overcast > 0.7f
    val showroomBoost = if (isNight) 115_000f else if (showLamps) 88_000f else 48_000f
    showroomLightEntities.forEach { e ->
      val si = eng.lightManager.getInstance(e)
      if (si != 0) eng.lightManager.setIntensity(si, showroomBoost)
    }
    val streetBoost = if (isNight) 138_000f else if (showLamps) 72_000f else 0f
    streetLightEntities.forEach { e ->
      val si = eng.lightManager.getInstance(e)
      if (si != 0) eng.lightManager.setIntensity(si, streetBoost)
    }

    updateIndirectLight(eng, scn, goldenFactor, overcast, isNight, flash)

    val sbColor = when {
      isNight -> floatArrayOf(0.05f + flash * 0.55f, 0.08f + flash * 0.62f, 0.16f + flash * 0.72f)
      weather == WeatherCondition.STORM -> floatArrayOf(0.18f + flash * 0.65f, 0.22f + flash * 0.68f, 0.27f + flash * 0.72f)
      weather == WeatherCondition.RAIN -> floatArrayOf(0.30f, 0.36f, 0.42f)
      weather == WeatherCondition.OVERCAST -> floatArrayOf(0.54f, 0.59f, 0.65f)
      weather == WeatherCondition.FOG -> floatArrayOf(0.68f, 0.72f, 0.75f)
      else -> floatArrayOf(0.46f + goldenFactor * 0.28f, 0.64f - goldenFactor * 0.06f, 0.86f - goldenFactor * 0.24f)
    }
    val oldSky = skybox
    val nextSky = Skybox.Builder().color(sbColor[0], sbColor[1], sbColor[2], 1.0f).build(eng)
    scn.skybox = nextSky
    skybox = nextSky
    oldSky?.let { runCatching { eng.destroySkybox(it) } }

    if (!safeMode) {
      val fogDist = when (weather) {
        WeatherCondition.FOG -> 14f
        WeatherCondition.STORM -> 20f
        WeatherCondition.RAIN -> 24f
        WeatherCondition.OVERCAST -> 36f
        WeatherCondition.CLEAR -> 48f
      }
      val fogDens = when (weather) {
        WeatherCondition.FOG -> 0.0155f
        WeatherCondition.STORM -> 0.0105f
        WeatherCondition.RAIN -> 0.0085f
        WeatherCondition.OVERCAST -> 0.0048f
        WeatherCondition.CLEAR -> 0.0032f
      }
      vw.fogOptions = View.FogOptions().apply {
        enabled = true
        distance = fogDist
        density = fogDens
        height = 1.6f
        heightFalloff = 0.12f
        maximumOpacity = when (weather) {
          WeatherCondition.FOG -> 0.78f
          WeatherCondition.STORM -> 0.68f
          else -> 0.50f
        }
        color = sbColor
      }

      vw.bloomOptions = View.BloomOptions().apply {
        enabled = !isSafeEmulatorMode
        strength = if (flash > 0.15f) 0.28f else if (isNight) 0.14f else 0.09f
        threshold = true
        highlight = if (isNight) 1.08f else 1.25f
        quality = activePreset.bloomQuality
      }

      val evStep = if (lowSpec) 0 else (smoothExposureOffset * 4f).toInt()
      val gradedKey = "${(h * 2).toInt()}|${weather.name}|$evStep"
      if (gradedKey != lastGradedKey) {
        lastGradedKey = gradedKey
        applyTimeOfDayColorGrading(eng, vw, h, weather, if (lowSpec) 0f else smoothExposureOffset)
      }
    }
  }

  private fun updateSceneryWind() {
    val eng = engine ?: return
    val t = physics.worldTime
    val wind = physics.windStrength
    sceneryItems.forEach { item ->
      if (item.swayFactor > 0f) {
        val sx = sin(t * (1.4f + wind * 2.1f) + item.phase) * item.swayFactor * wind
        val sz = cos(t * (1.1f + wind * 1.6f) + item.phase * 0.7f) * item.swayFactor * 0.65f * wind
        setEntityTransform(eng, item.asset.root, item.baseX, item.baseY, item.baseZ, sx, item.baseYaw, sz, item.baseScale)
      }
    }
  }

  private fun updateVehicleTransforms() {
    val eng = engine ?: return
    val blinkOn = ((physics.worldTime * 2.6f).toInt() % 2) == 0
    val autoNightLights = physics.timeOfDayHours < 6.8f || physics.timeOfDayHours >= 18.2f ||
      physics.activeWeather == WeatherCondition.RAIN || physics.activeWeather == WeatherCondition.STORM ||
      physics.activeWeather == WeatherCondition.FOG

    for ((id, visual) in vehicleVisuals) {
      val phys = physics.vehicles[id] ?: continue
      val dmgTiltRoll = (phys.damageRight - phys.damageLeft) * 0.022f
      val dmgTiltPitch = (phys.damageFront - phys.damageRear) * 0.018f

      Matrix.setIdentityM(tmpMatA, 0)
      Matrix.translateM(tmpMatA, 0, phys.x, phys.y + visual.baseOffsetY + phys.suspOffset, phys.z)
      Matrix.rotateM(tmpMatA, 0, Math.toDegrees(phys.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
      Matrix.rotateM(tmpMatA, 0, Math.toDegrees((phys.bodyPitch + dmgTiltPitch).toDouble()).toFloat(), 1f, 0f, 0f)
      Matrix.rotateM(tmpMatA, 0, Math.toDegrees((phys.bodyRoll + dmgTiltRoll).toDouble()).toFloat(), 0f, 0f, 1f)
      if (visual.isCustomGlb) {
        Matrix.translateM(tmpMatA, 0, visual.centerX, 0f, visual.centerZ)
      }
      if (visual.autoScale != 1f) {
        Matrix.scaleM(tmpMatA, 0, visual.autoScale, visual.autoScale, visual.autoScale)
      }
      val ti = eng.transformManager.getInstance(visual.asset.root)
      if (ti != 0) eng.transformManager.setTransform(ti, tmpMatA)

      if (!visual.isCustomGlb) {
        val spinDeg = Math.toDegrees(phys.wheelSpinAngle.toDouble()).toFloat()
        val steerDeg = Math.toDegrees(phys.steerAngle.toDouble()).toFloat()
        for ((name, rest) in visual.wheelRest) {
          val e = visual.asset.getFirstEntityByName(name)
          val wi = eng.transformManager.getInstance(e)
          if (wi == 0) continue
          val wIdx = when (name) {
            "wheel_fl" -> 0
            "wheel_fr" -> 1
            "wheel_rl" -> 2
            else -> 3
          }
          val suspY = phys.wheelSuspComp[wIdx] * 0.72f
          Matrix.setIdentityM(tmpMatB, 0)
          Matrix.translateM(tmpMatB, 0, 0f, suspY, 0f)
          if (name == "wheel_fl" || name == "wheel_fr") {
            Matrix.rotateM(tmpMatB, 0, steerDeg, 0f, 1f, 0f)
          }
          Matrix.rotateM(tmpMatB, 0, spinDeg, 1f, 0f, 0f)
          Matrix.multiplyMM(tmpMatC, 0, rest, 0, tmpMatB, 0)
          eng.transformManager.setTransform(wi, tmpMatC)
        }
      }

      visual.damageAsset?.let { da ->
        setEntityTransform(eng, da.root, phys.x, phys.y + phys.suspOffset, phys.z, dmgTiltPitch, phys.yaw, dmgTiltRoll, 1f)
        toggleAssetNode(eng, da, "damage_glass", phys.damageGlass > 0.08f)
        toggleAssetNode(eng, da, "damage_front", phys.damageFront > 0.08f)
        toggleAssetNode(eng, da, "damage_rear", phys.damageRear > 0.08f)
      }

      visual.lightAsset?.let { la ->
        val isActiveCar = physics.activeVehicleId == id
        setEntityTransform(eng, la.root, phys.x, phys.y + phys.suspOffset, phys.z, phys.bodyPitch, phys.yaw, phys.bodyRoll, 1f)
        toggleAssetNode(eng, la, "head_beams", isActiveCar && phys.headlightsOn && autoNightLights)
        toggleAssetNode(eng, la, "brake_bar", phys.brakeLightsOn)
        toggleAssetNode(eng, la, "signal_left", blinkOn && (phys.hazardLights || phys.turnSignal < 0))
        toggleAssetNode(eng, la, "signal_right", blinkOn && (phys.hazardLights || phys.turnSignal > 0))
      }
    }
  }

  private fun toggleAssetNode(eng: Engine, asset: FilamentAsset, name: String, show: Boolean) {
    val e = asset.getFirstEntityByName(name)
    if (e == 0) return
    val nt = eng.transformManager.getInstance(e)
    if (nt == 0) return
    Matrix.setIdentityM(tmpMatB, 0)
    if (!show) {
      Matrix.translateM(tmpMatB, 0, 0f, -15f, 0f)
      Matrix.scaleM(tmpMatB, 0, 0.001f, 0.001f, 0.001f)
    }
    eng.transformManager.setTransform(nt, tmpMatB)
  }

  private fun updateCharacterTransforms() {
    val eng = engine ?: return
    val p = physics.player

    playerVisual?.let { pv ->
      val hiddenInCar = gameMode == GameMode.DRIVING
      val scale = if (hiddenInCar) 0.001f else pv.autoScale
      val posY = if (hiddenInCar) -10f else p.y + pv.baseOffsetY + p.pose.torsoBob
      setEntityTransform(eng, pv.asset.root, p.x, posY, p.z, 0f, p.yaw, 0f, scale)
      if (!pv.isCustomGlb && !hiddenInCar) {
        applyRigPose(eng, pv, p.pose)
      }
    }

    currentBuyers.filter { it.active }.forEachIndexed { idx, b ->
      val cv = buyerVisuals[b.id] ?: return@forEachIndexed
      val isNeg = gameMode == GameMode.NEGOTIATE && negotiateBuyerId == b.id
      val animState = if (isNeg) RigAnimState.NEGOTIATE else RigAnimState.IDLE
      val phase = physics.worldTime * (if (isNeg) 2.5f else 1.5f) + idx * 1.3f
      val pose = physics.computeRigPose(animState, phase, 0f)
      val groundY = WorldLayout.groundHeightAt(b.spawnX, b.spawnZ)
      val yaw = if (isNeg) kotlin.math.atan2(p.x - b.spawnX, p.z - b.spawnZ) else b.facingYaw
      setEntityTransform(eng, cv.asset.root, b.spawnX, groundY + pose.torsoBob, b.spawnZ, 0f, yaw, 0f, 1f)
      applyRigPose(eng, cv, pose)
    }
  }

  private fun applyRigPose(eng: Engine, cv: CharacterVisual, pose: RigPose) {
    fun rotJoint(name: String, rxRad: Float = 0f, ryRad: Float = 0f) {
      val rest = cv.jointRest[name] ?: return
      val e = cv.asset.getFirstEntityByName(name)
      val ti = eng.transformManager.getInstance(e)
      if (ti == 0) return
      Matrix.setIdentityM(tmpMatB, 0)
      if (ryRad != 0f) Matrix.rotateM(tmpMatB, 0, Math.toDegrees(ryRad.toDouble()).toFloat(), 0f, 1f, 0f)
      if (rxRad != 0f) Matrix.rotateM(tmpMatB, 0, Math.toDegrees(rxRad.toDouble()).toFloat(), 1f, 0f, 0f)
      Matrix.multiplyMM(tmpMatC, 0, rest, 0, tmpMatB, 0)
      eng.transformManager.setTransform(ti, tmpMatC)
    }
    rotJoint("torso", pose.torsoPitch, pose.torsoTwist)
    rotJoint("head", pose.headPitch, pose.headYaw)
    rotJoint("arm_l", pose.leftArmPitch)
    rotJoint("arm_r", pose.rightArmPitch)
    rotJoint("forearm_l", pose.leftForearmPitch)
    rotJoint("forearm_r", pose.rightForearmPitch)
    rotJoint("leg_l", pose.leftLegPitch)
    rotJoint("leg_r", pose.rightLegPitch)
    rotJoint("shin_l", pose.leftShinPitch)
    rotJoint("shin_r", pose.rightShinPitch)
  }

  private fun updateCamera(dt: Float) {
    val cam = camera ?: return
    val p = physics.player
    val desiredPosX: Float
    val desiredPosY: Float
    val desiredPosZ: Float
    val desiredTgtX: Float
    val desiredTgtY: Float
    val desiredTgtZ: Float
    var desiredFov = 52.0

    when (gameMode) {
      GameMode.PRELOAD, GameMode.TITLE -> {
        val t = physics.worldTime * 0.14f
        desiredPosX = sin(t) * 18.8f
        desiredPosY = 4.2f + sin(t * 0.6f) * 0.75f
        desiredPosZ = 14.0f + cos(t) * 8.2f
        desiredTgtX = 0f; desiredTgtY = 1.60f; desiredTgtZ = -1.6f
        desiredFov = 48.0
      }
      GameMode.DRIVING -> {
        val v = physics.activeVehicleId?.let { physics.vehicles[it] }
        if (v != null) {
          when (drivingCamMode) {
            DrivingCameraMode.HOOD -> {
              desiredPosX = v.x + sin(v.yaw) * 0.42f
              desiredPosY = v.y + 1.24f
              desiredPosZ = v.z + cos(v.yaw) * 0.42f
              desiredTgtX = v.x + sin(v.yaw) * 14f
              desiredTgtY = v.y + 1.0f
              desiredTgtZ = v.z + cos(v.yaw) * 14f
              desiredFov = 58.0 + (v.speedMs * 0.45).coerceAtMost(14.0)
            }
            DrivingCameraMode.LOW -> {
              val dist = 5.4f
              desiredPosX = v.x + sin(physics.cameraYaw) * dist
              desiredPosY = v.y + 1.55f + sin(physics.cameraPitch) * 1.4f
              desiredPosZ = v.z + cos(physics.cameraYaw) * dist
              desiredTgtX = v.x; desiredTgtY = v.y + 0.95f; desiredTgtZ = v.z
              desiredFov = 56.0 + (v.speedMs * 0.50).coerceAtMost(14.0)
            }
            DrivingCameraMode.CHASE -> {
              val dist = 7.4f
              desiredPosX = v.x + sin(physics.cameraYaw) * dist
              desiredPosY = v.y + 2.2f + sin(physics.cameraPitch) * 3.0f
              desiredPosZ = v.z + cos(physics.cameraYaw) * dist
              desiredTgtX = v.x; desiredTgtY = v.y + 1.15f; desiredTgtZ = v.z
              desiredFov = 54.0 + (v.speedMs * 0.42).coerceAtMost(13.0)
            }
          }
        } else {
          desiredPosX = camPosX; desiredPosY = camPosY; desiredPosZ = camPosZ
          desiredTgtX = camTargetX; desiredTgtY = camTargetY; desiredTgtZ = camTargetZ
        }
      }
      GameMode.INSPECT -> {
        val v = inspectVehicleId?.let { physics.vehicles[it] }
        if (v != null) {
          val a = v.yaw + 0.65f + sin(physics.worldTime * 0.25f) * 0.25f
          desiredPosX = v.x + sin(a) * 5.6f
          desiredPosY = v.y + 1.85f
          desiredPosZ = v.z + cos(a) * 5.6f
          desiredTgtX = v.x; desiredTgtY = v.y + 0.85f; desiredTgtZ = v.z
          desiredFov = 45.0
        } else {
          desiredPosX = camPosX; desiredPosY = camPosY; desiredPosZ = camPosZ
          desiredTgtX = camTargetX; desiredTgtY = camTargetY; desiredTgtZ = camTargetZ
        }
      }
      GameMode.NEGOTIATE -> {
        val buyer = currentBuyers.firstOrNull { it.id == negotiateBuyerId }
        if (buyer != null) {
          val midX = (p.x + buyer.spawnX) * 0.5f
          val midZ = (p.z + buyer.spawnZ) * 0.5f
          val perpX = -(buyer.spawnZ - p.z)
          val perpZ = buyer.spawnX - p.x
          val len = kotlin.math.hypot(perpX, perpZ).coerceAtLeast(0.1f)
          desiredPosX = midX + (perpX / len) * 3.8f
          desiredPosY = WorldLayout.groundHeightAt(midX, midZ) + 1.68f
          desiredPosZ = midZ + (perpZ / len) * 3.8f
          desiredTgtX = midX; desiredTgtY = WorldLayout.groundHeightAt(midX, midZ) + 1.30f; desiredTgtZ = midZ
          desiredFov = 44.0
        } else {
          desiredPosX = camPosX; desiredPosY = camPosY; desiredPosZ = camPosZ
          desiredTgtX = camTargetX; desiredTgtY = camTargetY; desiredTgtZ = camTargetZ
        }
      }
      GameMode.DESK -> {
        desiredPosX = 5.6f; desiredPosY = 2.8f; desiredPosZ = -1.2f
        desiredTgtX = 0f; desiredTgtY = 1.2f; desiredTgtZ = -5.5f
        desiredFov = 47.0
      }
      GameMode.ROAMING -> {
        val dist = 4.6f
        desiredPosX = p.x + sin(physics.cameraYaw) * cos(physics.cameraPitch) * dist
        desiredPosY = (p.y + 1.65f + sin(physics.cameraPitch) * dist * 0.72f).coerceAtLeast(0.75f)
        desiredPosZ = p.z + cos(physics.cameraYaw) * cos(physics.cameraPitch) * dist
        desiredTgtX = p.x; desiredTgtY = p.y + 1.35f; desiredTgtZ = p.z
        desiredFov = 54.0
      }
    }

    val lerp = (dt * 7.5f).coerceAtMost(1f)
    camPosX += (desiredPosX - camPosX) * lerp
    camPosY += (desiredPosY - camPosY) * lerp
    camPosZ += (desiredPosZ - camPosZ) * lerp
    camTargetX += (desiredTgtX - camTargetX) * lerp
    camTargetY += (desiredTgtY - camTargetY) * lerp
    camTargetZ += (desiredTgtZ - camTargetZ) * lerp
    camFov += (desiredFov - camFov) * (dt * 5.0).coerceAtMost(1.0)

    val shake = physics.cameraShake * 0.14f
    val sx = if (shake > 0.002f) (rng.nextFloat() - 0.5f) * shake else 0f
    val sy = if (shake > 0.002f) (rng.nextFloat() - 0.5f) * shake else 0f

    if (width > 0 && height > 0) {
      val aspect = width.toDouble() / height.toDouble()
      if (abs(camFov - lastProjFov) > 0.05 || abs(aspect - lastProjAspect) > 0.002) {
        lastProjFov = camFov
        lastProjAspect = aspect
        cam.setProjection(camFov, aspect, 0.25, activePreset.drawDistance, Camera.Fov.VERTICAL)
      }
    }
    cam.lookAt(
      (camPosX + sx).toDouble(), (camPosY + sy).toDouble(), camPosZ.toDouble(),
      camTargetX.toDouble(), camTargetY.toDouble(), camTargetZ.toDouble(),
      0.0, 1.0, 0.0,
    )
  }

  private fun addEntitiesSafe(scn: Scene, entities: IntArray) {
    if (entities.isNotEmpty()) scn.addEntities(entities)
  }

  private fun destroyAssetSafe(scn: Scene, loader: AssetLoader, asset: FilamentAsset) {
    runCatching { if (asset.entities.isNotEmpty()) scn.removeEntities(asset.entities) }
    runCatching { loader.destroyAsset(asset) }
  }

  private fun destroyVehicleVisual(scn: Scene, loader: AssetLoader, v: VehicleVisual) {
    destroyAssetSafe(scn, loader, v.asset)
    v.damageAsset?.let { destroyAssetSafe(scn, loader, it) }
    v.lightAsset?.let { destroyAssetSafe(scn, loader, it) }
  }

  private fun loadGlbBuffer(buffer: ByteBuffer): FilamentAsset? {
    val loader = assetLoader ?: return null
    val rLoader = resourceLoader ?: return null
    var asset: FilamentAsset? = null
    return try {
      buffer.order(ByteOrder.LITTLE_ENDIAN)
      buffer.rewind()
      asset = loader.createAsset(buffer) ?: return null
      rLoader.loadResources(asset)
      asset.releaseSourceData()
      asset
    } catch (err: Throwable) {
      asset?.let { runCatching { loader.destroyAsset(it) } }
      AppErrorReporter.record(DiagnosticSeverity.WARNING, "GlbLoader", "Failed to load GLB buffer", err)
      null
    }
  }

  private fun duplicateLittleEndian(src: ByteBuffer): ByteBuffer {
    val copy = src.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    copy.rewind()
    return copy
  }

  private fun loadAssetOrFile(path: String): ByteBuffer? {
    if (path.startsWith(BundledMintCatalog.ASSET_PREFIX)) {
      return runCatching {
        val rel = path.removePrefix(BundledMintCatalog.ASSET_PREFIX)
        val bytes = context.assets.open(rel).use { it.readBytes() }
        if (!BundledMintCatalog.isGlbSafeForFilament(bytes)) {
          AppErrorReporter.record(DiagnosticSeverity.WARNING, "GlbLoader", "Skipped unsupported GLB asset: $rel")
          return@runCatching null
        }
        ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.LITTLE_ENDIAN).apply {
          put(bytes)
          flip()
        }
      }.onFailure {
        AppErrorReporter.record(DiagnosticSeverity.WARNING, "GlbLoader", "Failed to read asset $path", it)
      }.getOrNull()
    }
    val file = File(path)
    if (!file.exists() || file.length() < 64L || file.length() > 16L * 1024L * 1024L) return null
    return runCatching {
      val bytes = file.readBytes()
      if (!BundledMintCatalog.isGlbSafeForFilament(bytes)) return@runCatching null
      ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put(bytes)
        flip()
      }
    }.onFailure {
      AppErrorReporter.record(DiagnosticSeverity.WARNING, "GlbLoader", "Failed to read file $path", it)
    }.getOrNull()
  }

  private fun computeAutoScaleMax(asset: FilamentAsset, targetExtent: Float): Float {
    val half = asset.boundingBox.halfExtent
    val hx = if (half[0].isFinite()) half[0] * 2f else 0f
    val hy = if (half[1].isFinite()) half[1] * 2f else 0f
    val hz = if (half[2].isFinite()) half[2] * 2f else 0f
    val maxDim = maxOf(hx, hy, hz).coerceAtLeast(0.05f)
    return (targetExtent / maxDim).coerceIn(0.05f, 20f)
  }

  private fun computeVehicleScale(asset: FilamentAsset, bodyClass: String): Float {
    val targetLen = if (bodyClass.equals("SUV", ignoreCase = true)) 4.75f else 4.55f
    val half = asset.boundingBox.halfExtent
    val hx = if (half[0].isFinite()) half[0] * 2f else 0f
    val hz = if (half[2].isFinite()) half[2] * 2f else 0f
    val lenDim = maxOf(hx, hz).coerceAtLeast(0.1f)
    return (targetLen / lenDim).coerceIn(0.25f, 8.0f)
  }

  private fun computeGroundOffset(asset: FilamentAsset, scale: Float): Float {
    val cy = if (asset.boundingBox.center[1].isFinite()) asset.boundingBox.center[1] else 0f
    val hy = if (asset.boundingBox.halfExtent[1].isFinite()) asset.boundingBox.halfExtent[1] else 0f
    val minY = (cy - hy) * scale
    return if (minY.isFinite()) -minY else 0f
  }

  private fun captureWheelRests(eng: Engine, asset: FilamentAsset): Map<String, FloatArray> {
    val wheels = mutableMapOf<String, FloatArray>()
    listOf("wheel_fl", "wheel_fr", "wheel_rl", "wheel_rr").forEach { name ->
      val e = asset.getFirstEntityByName(name)
      if (e != 0) {
        val ti = eng.transformManager.getInstance(e)
        if (ti != 0) {
          val rest = FloatArray(16)
          eng.transformManager.getTransform(ti, rest)
          wheels[name] = rest
        }
      }
    }
    return wheels
  }

  private fun captureJointRests(eng: Engine, asset: FilamentAsset): Map<String, FloatArray> {
    val out = mutableMapOf<String, FloatArray>()
    val names = listOf("torso", "head", "arm_l", "arm_r", "forearm_l", "forearm_r", "leg_l", "leg_r", "shin_l", "shin_r")
    names.forEach { n ->
      val e = asset.getFirstEntityByName(n)
      val ti = eng.transformManager.getInstance(e)
      if (ti != 0) {
        val m = FloatArray(16)
        eng.transformManager.getTransform(ti, m)
        out[n] = m
      }
    }
    return out
  }

  private fun setEntityTransform(
    eng: Engine, entity: Int,
    x: Float, y: Float, z: Float,
    rxRad: Float, ryRad: Float, rzRad: Float,
    scale: Float,
  ) {
    val tm = eng.transformManager
    var ti = tm.getInstance(entity)
    if (ti == 0) {
      tm.create(entity)
      ti = tm.getInstance(entity)
    }
    if (ti == 0) return
    Matrix.setIdentityM(tmpMatA, 0)
    Matrix.translateM(tmpMatA, 0, x, y, z)
    if (ryRad != 0f) Matrix.rotateM(tmpMatA, 0, Math.toDegrees(ryRad.toDouble()).toFloat(), 0f, 1f, 0f)
    if (rxRad != 0f) Matrix.rotateM(tmpMatA, 0, Math.toDegrees(rxRad.toDouble()).toFloat(), 1f, 0f, 0f)
    if (rzRad != 0f) Matrix.rotateM(tmpMatA, 0, Math.toDegrees(rzRad.toDouble()).toFloat(), 0f, 0f, 1f)
    if (scale != 1f) Matrix.scaleM(tmpMatA, 0, scale, scale, scale)
    tm.setTransform(ti, tmpMatA)
  }

  private fun tearDownEngineResources() {
    val eng = engine
    val scn = scene
    val loader = assetLoader

    if (scn != null && loader != null) {
      worldAsset?.let { destroyAssetSafe(scn, loader, it) }
      puddlesAsset?.let { destroyAssetSafe(scn, loader, it) }
      cloudsAsset?.let { destroyAssetSafe(scn, loader, it) }
      rainAsset?.let { destroyAssetSafe(scn, loader, it) }
      sceneryItems.forEach { destroyAssetSafe(scn, loader, it.asset) }
      vehicleVisuals.values.forEach { destroyVehicleVisual(scn, loader, it) }
      buyerVisuals.values.forEach { destroyAssetSafe(scn, loader, it.asset) }
      playerVisual?.let { destroyAssetSafe(scn, loader, it.asset) }
    }

    worldAsset = null
    puddlesAsset = null
    cloudsAsset = null
    rainAsset = null
    sceneryItems.clear()
    vehicleVisuals.clear()
    buyerVisuals.clear()
    playerVisual = null

    resourceLoader?.let { runCatching { it.destroy() } }
    assetLoader?.let { runCatching { it.destroy() } }
    materialProvider?.let {
      runCatching { it.destroyMaterials() }
      runCatching { it.destroy() }
    }
    resourceLoader = null
    assetLoader = null
    materialProvider = null

    if (eng != null) {
      if (sunEntity != 0) {
        runCatching { scn?.removeEntities(intArrayOf(sunEntity)) }
        runCatching { eng.destroyEntity(sunEntity) }
        runCatching { EntityManager.get().destroy(sunEntity) }
        sunEntity = 0
      }
      showroomLightEntities.forEach { e ->
        runCatching { scn?.removeEntities(intArrayOf(e)) }
        runCatching { eng.destroyEntity(e) }
        runCatching { EntityManager.get().destroy(e) }
      }
      showroomLightEntities.clear()
      streetLightEntities.forEach { e ->
        runCatching { scn?.removeEntities(intArrayOf(e)) }
        runCatching { eng.destroyEntity(e) }
        runCatching { EntityManager.get().destroy(e) }
      }
      streetLightEntities.clear()

      colorGrading?.let { runCatching { eng.destroyColorGrading(it) } }
      skybox?.let { runCatching { eng.destroySkybox(it) } }
      indirectLight?.let { runCatching { eng.destroyIndirectLight(it) } }
      swapChain?.let { runCatching { eng.destroySwapChain(it) } }
      renderer?.let { runCatching { eng.destroyRenderer(it) } }
      filamentView?.let { runCatching { eng.destroyView(it) } }
      scn?.let { runCatching { eng.destroyScene(it) } }
      camera?.let {
        val ce = it.entity
        runCatching { eng.destroyCameraComponent(ce) }
        runCatching { EntityManager.get().destroy(ce) }
      }
      runCatching { eng.destroy() }
    }

    colorGrading = null
    skybox = null
    indirectLight = null
    swapChain = null
    renderer = null
    filamentView = null
    scene = null
    camera = null
    engine = null
  }

  fun destroyEngine() {
    if (isDestroyed) return
    isDestroyed = true
    initGeneration++
    stopLoop()
    bgScope.cancel()
    uploadQueue.clear()
    tearDownEngineResources()
  }

  private companion object {
    const val MAX_UPLOADS_PER_FRAME = 2
    const val UPLOAD_BUDGET_NANOS = 12_000_000L
    const val MAX_CONSECUTIVE_FRAME_ERRORS = 3
  }
}
