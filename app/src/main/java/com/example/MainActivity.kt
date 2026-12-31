package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.GameRepository
import com.example.diagnostics.AppErrorReporter
import com.example.game.model.ContextPrompt
import com.example.game.model.GameMode
import com.example.render.FilamentShowroomView
import com.example.render.RenderStatus
import com.example.ui.GameViewModel
import com.example.ui.components.CameraOrbitLayer
import com.example.ui.components.CircularRadarMinimap
import com.example.ui.components.DealerDeskDialog
import com.example.ui.components.DiagnosticsBadgeButton
import com.example.ui.components.DiagnosticsDialog
import com.example.ui.components.HoldControlButton
import com.example.ui.components.InspectCarSheet
import com.example.ui.components.NegotiateOverlay
import com.example.ui.components.RecoveryOverlayCard
import com.example.ui.components.RenderStatusPill
import com.example.ui.components.SpeedometerCluster
import com.example.ui.components.SteerWheelSlider
import com.example.ui.components.TitleOverlay
import com.example.ui.components.VirtualThumbstick
import com.example.ui.theme.AlertTerracotta
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.Limestone
import com.example.ui.theme.LimestoneMuted
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianGlassStrong
import com.example.ui.theme.PacificTealLight
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.SolsticeMotorsTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
  private val vm: GameViewModel by viewModels()
  private var showroomViewRef: FilamentShowroomView? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      SolsticeMotorsTheme {
        SolsticeGameRoot(
          vm = vm,
          onViewCreated = { showroomViewRef = it },
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    showroomViewRef?.startLoop()
  }

  override fun onPause() {
    AppErrorReporter.markLaunchHealthy()
    vm.savePlayerPosition()
    showroomViewRef?.stopLoop()
    super.onPause()
  }

  override fun onDestroy() {
    showroomViewRef?.destroyEngine()
    showroomViewRef = null
    super.onDestroy()
  }
}

@Composable
private fun SolsticeGameRoot(
  vm: GameViewModel,
  onViewCreated: (FilamentShowroomView) -> Unit,
) {
  val context = LocalContext.current
  val ui by vm.uiState.collectAsStateWithLifecycle()
  val telemetry by vm.telemetry.collectAsStateWithLifecycle()
  val diagEntries by AppErrorReporter.entries.collectAsStateWithLifecycle()
  val previousCrash by AppErrorReporter.previousCrash.collectAsStateWithLifecycle()
  val safeModeEnabled by AppErrorReporter.safeModeEnabled.collectAsStateWithLifecycle()

  var renderStatus by remember { mutableStateOf<RenderStatus>(RenderStatus.Initializing) }
  var showDiagnostics by remember { mutableStateOf(false) }

  val filamentView = remember {
    FilamentShowroomView(
      context = context,
      physics = vm.physics,
      onTelemetry = vm::onTelemetry,
      onCollisionImpact = vm::onCollisionImpact,
      onDamageEvent = vm::onDamageEvent,
      onThunder = vm::onThunder,
      onRenderStatus = { status -> renderStatus = status },
    ).also(onViewCreated)
  }

  DisposableEffect(Unit) {
    onDispose { /* Lifecycle teardown managed by MainActivity.onDestroy */ }
  }

  // Push latest Room state into Filament renderer
  LaunchedEffect(
    ui.state,
    ui.vehicles,
    ui.buyers,
    ui.mode,
    ui.drivingCamera,
    ui.inspectVehicleId,
    ui.negotiation,
  ) {
    filamentView.updateSceneData(
      state = ui.state,
      vehicles = ui.vehicles,
      buyers = ui.buyers,
      mode = ui.mode,
      drivingCamera = ui.drivingCamera,
      inspectId = ui.inspectVehicleId,
      negotiateId = ui.negotiation?.buyerId,
    )
  }

  // Auto-dismiss transient gameplay toast
  LaunchedEffect(ui.toastMessage) {
    if (ui.toastMessage != null) {
      delay(3_200L)
      vm.dismissToast()
    }
  }

  // Back button handling across secondary screens
  BackHandler(enabled = showDiagnostics || (ui.mode != GameMode.TITLE && ui.mode != GameMode.PRELOAD)) {
    if (showDiagnostics) {
      showDiagnostics = false
    } else {
      when (ui.mode) {
        GameMode.DRIVING -> vm.exitVehicle()
        GameMode.INSPECT, GameMode.NEGOTIATE, GameMode.DESK -> vm.closeModalToRoaming()
        GameMode.ROAMING -> vm.openTitle()
        GameMode.TITLE, GameMode.PRELOAD -> Unit
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(Color(0xFF1A2430), ObsidianBase, Color(0xFF0A0D11))
        )
      ),
  ) {
    // 1. Live Google Filament PBR 3D World Surface
    AndroidView(
      factory = { filamentView },
      modifier = Modifier.fillMaxSize(),
    )

    // Graceful showroom-toned backdrop while 3D initializes or after a fatal render error
    if (renderStatus is RenderStatus.Initializing || renderStatus is RenderStatus.Error) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.radialGradient(
              colors = listOf(Color(0xFF283748), ObsidianBase)
            )
          ),
      )
    }

    // Brief atmospheric lightning flash overlay during thunderstorms
    if (telemetry.lightningFlash > 0.01f) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.White.copy(alpha = (telemetry.lightningFlash * 0.22f).coerceIn(0f, 0.25f))),
      )
    }

    // 2. Right/Center Camera Orbit Touch Layer during roaming & driving
    if (ui.mode == GameMode.ROAMING || ui.mode == GameMode.DRIVING) {
      CameraOrbitLayer(
        onDelta = { dx, dy ->
          vm.physics.input.cameraYawDelta += dx
          vm.physics.input.cameraPitchDelta += dy
        },
      )
    }

    // 3. Safe-area HUD overlays
    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      when (ui.mode) {
        GameMode.PRELOAD, GameMode.TITLE -> {
          TitleOverlay(
            hasSave = ui.state.hasStartedOnce,
            cash = ui.state.cash,
            dayNumber = ui.state.dayNumber,
            soundEnabled = ui.state.soundEnabled,
            onContinue = vm::startContinue,
            onNewGame = vm::startNewShowroom,
            onToggleSound = { vm.updateSettings(soundEnabled = !ui.state.soundEnabled) },
          )
        }

        GameMode.ROAMING -> {
          // Top compact status bar
          TopHudBar(
            cash = ui.state.cash,
            day = ui.state.dayNumber,
            level = ui.state.level,
            fleetCount = ui.vehicles.size,
            timeClockLabel = vm.formatClock(telemetry.timeOfDayHours),
            weatherLabel = telemetry.weather.label,
            onCycleTime = vm::cycleTimeOfDayPreset,
            onCycleWeather = vm::cycleWeatherMode,
            onOpenDesk = { vm.openDesk(0) },
            onPause = vm::openTitle,
            modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 14.dp, vertical = 10.dp),
          )

          // Bottom-left: GTA-style radar + translucent virtual thumbstick
          Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            CircularRadarMinimap(telemetry = telemetry)
            VirtualThumbstick(
              onVector = { x, y ->
                vm.physics.input.moveX = x
                vm.physics.input.moveY = y
              },
            )
          }

          // Bottom-right: Sprint + Contextual Action Cluster
          Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // Contextual prompt card sliding smoothly above buttons
            when (val p = telemetry.prompt) {
              is ContextPrompt.VehicleNear -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(
                    onClick = { vm.handleContextAction(p, isSecondary = true) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                      containerColor = ObsidianGlassStrong,
                      contentColor = Limestone,
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("action_inspect_car"),
                  ) {
                    Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("INSPECT", style = MaterialTheme.typography.labelLarge)
                  }
                  Button(
                    onClick = { vm.handleContextAction(p, isSecondary = false) },
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("action_enter_car"),
                  ) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("DRIVE ${p.title.substringAfter(' ')}", style = MaterialTheme.typography.labelLarge)
                  }
                }
              }
              is ContextPrompt.BuyerNear -> {
                Button(
                  onClick = { vm.handleContextAction(p) },
                  colors = ButtonDefaults.buttonColors(containerColor = PacificTealLight, contentColor = ObsidianBase),
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("action_negotiate"),
                ) {
                  Icon(Icons.Filled.Handshake, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("NEGOTIATE • ${p.buyerName}", style = MaterialTheme.typography.labelLarge)
                }
              }
              ContextPrompt.DealerDesk -> {
                Button(
                  onClick = { vm.handleContextAction(p) },
                  colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("action_open_desk"),
                ) {
                  Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("DEALER DESK", style = MaterialTheme.typography.labelLarge)
                }
              }
              ContextPrompt.None -> Unit
            }

            HoldControlButton(
              label = "SPRINT",
              icon = Icons.Filled.DirectionsRun,
              testTag = "button_sprint",
              onPressChange = { vm.physics.input.sprintHeld = it },
              modifier = Modifier.size(width = 88.dp, height = 62.dp),
            )
          }
        }

        GameMode.DRIVING -> {
          // Top compact driving strip
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .align(Alignment.TopCenter)
              .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .clip(RoundedCornerShape(14.dp))
                  .background(ObsidianGlass)
                  .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
                  .heightIn(min = 48.dp)
                  .clickable(onClick = vm::cycleTimeOfDayPreset)
                  .padding(horizontal = 12.dp, vertical = 6.dp)
                  .testTag("drive_time_pill"),
              ) {
                Text(ui.drivingCamera.label, style = MaterialTheme.typography.labelSmall, color = ChampagneGoldBright)
                Icon(
                  Icons.Filled.WbSunny,
                  contentDescription = "Cycle time of day",
                  tint = ChampagneGoldBright,
                  modifier = Modifier.size(14.dp),
                )
                Text(vm.formatClock(telemetry.timeOfDayHours), style = MaterialTheme.typography.labelSmall, color = Limestone)
              }
              Surface(
                onClick = vm::cycleWeatherMode,
                shape = RoundedCornerShape(14.dp),
                color = ObsidianGlass,
                border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.heightIn(min = 48.dp).testTag("drive_weather_pill"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(Icons.Filled.Cloud, contentDescription = "Cycle weather", tint = PacificTealLight, modifier = Modifier.size(14.dp))
                  Text(telemetry.weather.label, style = MaterialTheme.typography.labelSmall, color = Limestone)
                }
              }
              if (telemetry.activeDamagePercent > 0) {
                Row(
                  modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianGlassStrong)
                    .border(1.dp, CautionAmber.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(Icons.Filled.Warning, contentDescription = "Vehicle damage", tint = CautionAmber, modifier = Modifier.size(14.dp))
                  Text("${telemetry.activeDamagePercent}%", style = MaterialTheme.typography.labelSmall, color = CautionAmber, fontWeight = FontWeight.Bold)
                }
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              IconButton(
                onClick = vm::cycleDrivingCamera,
                modifier = Modifier
                  .clip(CircleShape)
                  .background(ObsidianGlass)
                  .border(1.dp, HairlineBorder, CircleShape)
                  .testTag("drive_camera_toggle"),
              ) {
                Icon(Icons.Filled.Videocam, contentDescription = "Switch camera angle", tint = Limestone)
              }
              IconButton(
                onClick = vm::toggleHeadlights,
                modifier = Modifier
                  .clip(CircleShape)
                  .background(ObsidianGlass)
                  .border(1.dp, HairlineBorder, CircleShape)
                  .testTag("drive_lights_toggle"),
              ) {
                Icon(
                  Icons.Filled.Highlight,
                  contentDescription = "Toggle headlights",
                  tint = if (telemetry.headlightsOn) ChampagneGoldBright else LimestoneMuted,
                )
              }
              IconButton(
                onClick = vm::toggleHazards,
                modifier = Modifier
                  .clip(CircleShape)
                  .background(ObsidianGlass)
                  .border(1.dp, HairlineBorder, CircleShape)
                  .testTag("drive_hazards_toggle"),
              ) {
                Icon(
                  Icons.Filled.Warning,
                  contentDescription = "Toggle hazard lights",
                  tint = if (telemetry.hazardLights) CautionAmber else LimestoneMuted,
                )
              }
              IconButton(
                onClick = vm::honkHorn,
                modifier = Modifier
                  .clip(CircleShape)
                  .background(ObsidianGlass)
                  .border(1.dp, HairlineBorder, CircleShape)
                  .testTag("drive_horn_button"),
              ) {
                Icon(Icons.Filled.Campaign, contentDescription = "Horn", tint = Limestone)
              }
              Button(
                onClick = vm::exitVehicle,
                colors = ButtonDefaults.buttonColors(containerColor = ObsidianGlassStrong, contentColor = ChampagneGoldBright),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("drive_exit_button"),
              ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("EXIT", style = MaterialTheme.typography.labelLarge)
              }
            }
          }

          // Bottom-left: Radar + Steering Controls
          Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CircularRadarMinimap(telemetry = telemetry)
            if (ui.state.steeringWheelMode) {
              SteerWheelSlider(onSteer = { vm.physics.input.steer = it })
            } else {
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HoldControlButton(
                  label = "LEFT",
                  icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                  testTag = "drive_steer_left",
                  onPressChange = { vm.physics.input.steer = if (it) -1f else 0f },
                  modifier = Modifier.size(width = 76.dp, height = 66.dp),
                )
                HoldControlButton(
                  label = "RIGHT",
                  icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                  testTag = "drive_steer_right",
                  onPressChange = { vm.physics.input.steer = if (it) 1f else 0f },
                  modifier = Modifier.size(width = 76.dp, height = 66.dp),
                )
              }
            }
          }

          // Bottom-right: Speedometer + Drift / Brake / Gas Pedals
          Row(
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SpeedometerCluster(
              speedKmh = telemetry.speedKmh,
              gear = telemetry.gear,
              rpmFraction = telemetry.rpmFraction,
              isDrifting = telemetry.isDrifting,
              turnSignal = telemetry.turnSignal,
              hazardLights = telemetry.hazardLights,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) {
              HoldControlButton(
                label = "DRIFT",
                accent = PacificTealLight,
                testTag = "drive_handbrake",
                onPressChange = { vm.physics.input.handbrake = it },
                modifier = Modifier.size(width = 74.dp, height = 48.dp),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HoldControlButton(
                  label = "BRAKE",
                  accent = AlertTerracotta,
                  testTag = "drive_brake",
                  onPressChange = { vm.physics.input.brake = if (it) 1f else 0f },
                  modifier = Modifier.size(width = 74.dp, height = 74.dp),
                )
                HoldControlButton(
                  label = "GAS",
                  accent = ProfitEmerald,
                  testTag = "drive_gas",
                  onPressChange = { vm.physics.input.throttle = if (it) 1f else 0f },
                  modifier = Modifier.size(width = 78.dp, height = 98.dp),
                )
              }
            }
          }
        }

        GameMode.INSPECT -> {
          val car = ui.vehicles.firstOrNull { it.id == ui.inspectVehicleId }
          if (car != null) {
            InspectCarSheet(
              car = car,
              cash = ui.state.cash,
              onClose = vm::closeModalToRoaming,
              onDetail = { vm.detailVehicle(car.id) },
              onService = { vm.serviceVehicle(car.id) },
              onRepair = { vm.repairVehicle(car.id) },
              onDrive = { vm.enterVehicle(car.id) },
              onResetBay = { vm.resetVehicleToBay(car) },
            )
          } else {
            LaunchedEffect(ui.inspectVehicleId, ui.vehicles) { vm.closeModalToRoaming() }
          }
        }

        GameMode.NEGOTIATE -> {
          val neg = ui.negotiation
          val buyer = neg?.let { n -> ui.buyers.firstOrNull { it.id == n.buyerId } }
          val car = neg?.let { n -> ui.vehicles.firstOrNull { it.id == n.vehicleId } }
          if (neg != null && buyer != null && car != null) {
            NegotiateOverlay(
              neg = neg,
              buyer = buyer,
              car = car,
              onAskChange = vm::updateAskPrice,
              onPitch = vm::useNegotiationPitch,
              onSendCounter = vm::submitCounterOffer,
              onAcceptOffer = vm::acceptBuyerOffer,
              onClose = vm::closeModalToRoaming,
            )
          } else if (neg != null && neg.closedWon) {
            // Vehicle removed after closing sale; show minimal victory confirm
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
              Surface(
                shape = RoundedCornerShape(20.dp),
                color = ObsidianGlassStrong,
                border = androidx.compose.foundation.BorderStroke(1.dp, ProfitEmerald),
              ) {
                Column(
                  Modifier.padding(24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Text("DEAL CLOSED", style = MaterialTheme.typography.headlineMedium, color = ProfitEmerald)
                  Text(
                    "Net Profit: +\$${GameRepository.formatMoney(neg.lastProfit)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = Limestone,
                  )
                  Button(
                    onClick = vm::closeModalToRoaming,
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text("CONTINUE", style = MaterialTheme.typography.labelLarge)
                  }
                }
              }
            }
          } else {
            LaunchedEffect(ui.negotiation, ui.buyers, ui.vehicles) { vm.closeModalToRoaming() }
          }
        }

        GameMode.DESK -> {
          DealerDeskDialog(
            state = ui.state,
            vehicles = ui.vehicles,
            listings = ui.listings,
            transactions = ui.transactions,
            cachedAssets = ui.cachedAssets,
            desk = ui.desk,
            onSelectTab = vm::selectDeskTab,
            onBuyListing = vm::buyWholesale,
            onInspectCar = vm::openInspect,
            onDriveCar = vm::enterVehicle,
            onAdvanceDay = vm::advanceDay,
            onMintCategory = vm::setMintCategory,
            onMintQuery = vm::setMintQuery,
            onMintSearch = { vm.searchMintCatalog() },
            onSelectCarForSwap = vm::selectCarForMintSwap,
            onDownloadMint = vm::downloadAndApplyMint,
            onApplyCachedMint = vm::applyCachedMintAsset,
            onResetMint = vm::resetMintOverrides,
            autoDetectedPresetLabel = vm.autoDetectedPresetLabel,
            onSelectGraphicsPreset = vm::setGraphicsPreset,
            onSelectWeatherMode = vm::setWeatherMode,
            onUpdateSettings = { sound, shadows, wheelMode, sun, sens, autoTime, timeHours ->
              vm.updateSettings(
                soundEnabled = sound,
                highQualityShadows = shadows,
                steeringWheelMode = wheelMode,
                sunProgress = sun,
                cameraSensitivity = sens,
                autoTimeOfDay = autoTime,
                timeOfDayHours = timeHours,
              )
            },
            onNewShowroom = vm::startNewShowroom,
            onClose = vm::closeModalToRoaming,
          )
        }
      }

      // Non-blocking 3D engine initialization & streaming progress pill
      if (renderStatus is RenderStatus.Initializing || renderStatus is RenderStatus.Loading) {
        RenderStatusPill(
          status = renderStatus,
          safeMode = safeModeEnabled,
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        )
      }

      // Subtle Diagnostics / Safe Mode access pill on Title screen (or whenever warnings exist)
      val hasDiagAlert = renderStatus is RenderStatus.Error || previousCrash != null || ui.dataError != null
      if (ui.mode == GameMode.TITLE || ui.mode == GameMode.PRELOAD || safeModeEnabled || hasDiagAlert) {
        DiagnosticsBadgeButton(
          hasWarning = hasDiagAlert,
          safeMode = safeModeEnabled,
          onClick = { showDiagnostics = true },
          modifier = Modifier
            .align(if (ui.mode == GameMode.TITLE || ui.mode == GameMode.PRELOAD) Alignment.TopStart else Alignment.BottomCenter)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        )
      }

      // Actionable recovery overlay for 3D errors, previous crashes, or local storage failures
      val renderErr = renderStatus as? RenderStatus.Error
      if (renderErr != null) {
        RecoveryOverlayCard(
          title = "3D Engine Recovery",
          message = "The 3D showroom paused due to a graphics error. Retry in Safe Mode for lightweight compatibility rendering, or inspect the diagnostics log.",
          detail = renderErr.detail ?: renderErr.message,
          isRenderError = true,
          onRetryStandard = { filamentView.retryEngine(useSafeMode = false) },
          onRetrySafeMode = { filamentView.retryEngine(useSafeMode = true) },
          onOpenDiagnostics = { showDiagnostics = true },
          modifier = Modifier.align(Alignment.Center).padding(20.dp),
        )
      } else if (ui.dataError != null) {
        RecoveryOverlayCard(
          title = "Storage Notice",
          message = ui.dataError.orEmpty(),
          detail = null,
          isRenderError = false,
          onRetryStandard = { vm.retryDatabaseInit() },
          onRetrySafeMode = { filamentView.retryEngine(useSafeMode = true) },
          onOpenDiagnostics = { showDiagnostics = true },
          onDismiss = vm::dismissDataError,
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 68.dp, start = 20.dp, end = 20.dp),
        )
      } else if (previousCrash != null && (ui.mode == GameMode.TITLE || ui.mode == GameMode.PRELOAD)) {
        RecoveryOverlayCard(
          title = "Recovered From Last Launch",
          message = "Safe Mode was enabled automatically so the showroom can load smoothly. You can switch back to Standard 3D anytime.",
          detail = previousCrash,
          isRenderError = false,
          onRetryStandard = {
            AppErrorReporter.dismissPreviousCrash()
            filamentView.retryEngine(useSafeMode = false)
          },
          onRetrySafeMode = {
            AppErrorReporter.dismissPreviousCrash()
            filamentView.retryEngine(useSafeMode = true)
          },
          onOpenDiagnostics = { showDiagnostics = true },
          onDismiss = AppErrorReporter::dismissPreviousCrash,
          modifier = Modifier.align(Alignment.CenterEnd).padding(20.dp),
        )
      }

      // Transient notification pill
      AnimatedVisibility(
        visible = ui.toastMessage != null && ui.mode != GameMode.TITLE && ui.mode != GameMode.PRELOAD,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = ObsidianGlassStrong,
          border = androidx.compose.foundation.BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.7f)),
        ) {
          Text(
            text = ui.toastMessage.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = Limestone,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          )
        }
      }

      if (showDiagnostics) {
        DiagnosticsDialog(
          entries = diagEntries,
          previousCrash = previousCrash,
          safeModeEnabled = safeModeEnabled,
          renderStatus = renderStatus,
          dataError = ui.dataError,
          onToggleSafeMode = { enabled ->
            filamentView.retryEngine(useSafeMode = enabled)
          },
          onClearCrashNotice = AppErrorReporter::dismissPreviousCrash,
          onRetryEngine = { safe ->
            showDiagnostics = false
            filamentView.retryEngine(useSafeMode = safe)
          },
          onClose = { showDiagnostics = false },
        )
      }
    }
  }
}

@Composable
private fun TopHudBar(
  cash: Long,
  day: Int,
  level: Int,
  fleetCount: Int,
  timeClockLabel: String,
  weatherLabel: String,
  onCycleTime: () -> Unit,
  onCycleWeather: () -> Unit,
  onOpenDesk: () -> Unit,
  onPause: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier
        .clip(RoundedCornerShape(16.dp))
        .background(ObsidianGlass)
        .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
        .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "\$${GameRepository.formatMoney(cash)}",
        style = MaterialTheme.typography.titleMedium,
        color = ChampagneGoldBright,
      )
      Text("D$day", style = MaterialTheme.typography.labelMedium, color = LimestoneMuted)
      Text("LV$level", style = MaterialTheme.typography.labelMedium, color = PacificTealLight)
      Text("$fleetCount/6", style = MaterialTheme.typography.labelMedium, color = LimestoneMuted)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
      Surface(
        onClick = onCycleWeather,
        shape = RoundedCornerShape(14.dp),
        color = ObsidianGlass,
        border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.heightIn(min = 48.dp).testTag("hud_weather_toggle"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            Icons.Filled.Cloud,
            contentDescription = "Cycle coastal weather",
            tint = PacificTealLight,
            modifier = Modifier.size(16.dp),
          )
          Text(weatherLabel, style = MaterialTheme.typography.labelMedium, color = Limestone)
        }
      }
      Surface(
        onClick = onCycleTime,
        shape = RoundedCornerShape(14.dp),
        color = ObsidianGlass,
        border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.heightIn(min = 48.dp).testTag("hud_time_toggle"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            Icons.Filled.WbSunny,
            contentDescription = "Cycle time of day lighting",
            tint = ChampagneGoldBright,
            modifier = Modifier.size(16.dp),
          )
          Text(timeClockLabel, style = MaterialTheme.typography.labelMedium, color = Limestone)
        }
      }
      Button(
        onClick = onOpenDesk,
        colors = ButtonDefaults.buttonColors(containerColor = ObsidianGlassStrong, contentColor = ChampagneGoldBright),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("hud_desk_button"),
      ) {
        Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Text("DESK", style = MaterialTheme.typography.labelLarge)
      }
      IconButton(
        onClick = onPause,
        modifier = Modifier
          .clip(CircleShape)
          .background(ObsidianGlass)
          .border(1.dp, HairlineBorder, CircleShape)
          .testTag("hud_menu_button"),
      ) {
        Icon(Icons.Filled.Pause, contentDescription = "Open title menu", tint = Limestone)
      }
    }
  }
}
