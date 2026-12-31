package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BuyerNpcEntity
import com.example.data.local.CachedMintAssetEntity
import com.example.data.local.DealershipStateEntity
import com.example.data.local.SolsticeDatabase
import com.example.data.local.TransactionEntity
import com.example.data.local.VehicleEntity
import com.example.data.local.WholesaleListingEntity
import com.example.data.mint.MintApiClient
import com.example.data.mint.MintCatalogItem
import com.example.data.mint.MintCategory
import com.example.data.repository.GameRepository
import com.example.diagnostics.AppErrorReporter
import com.example.diagnostics.DiagnosticSeverity
import com.example.game.audio.SoundEngine
import com.example.game.model.ContextPrompt
import com.example.game.model.DamageEvent
import com.example.game.model.DrivingCameraMode
import com.example.game.model.GameMode
import com.example.game.model.HudTelemetry
import com.example.game.model.NegotiationEngine
import com.example.game.model.NegotiationOutcome
import com.example.game.model.WeatherMode
import com.example.game.physics.PhysicsEngine
import com.example.render.GraphicsQualityManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeskUiState(
  val selectedTab: Int = 0,
  val mintCategory: MintCategory = MintCategory.ALL,
  val mintQuery: String = "",
  val mintSearching: Boolean = false,
  val mintResults: List<MintCatalogItem> = emptyList(),
  val mintDownloadingId: String? = null,
  val mintError: String? = null,
  val selectedCarForMintSwap: Long? = null,
)

data class NegotiationUiState(
  val buyerId: Long,
  val vehicleId: Long,
  val buyerMessage: String,
  val askPrice: Long,
  val closedWon: Boolean = false,
  val closedLost: Boolean = false,
  val lastProfit: Long = 0L,
)

data class GameUiState(
  val state: DealershipStateEntity = DealershipStateEntity(),
  val vehicles: List<VehicleEntity> = emptyList(),
  val listings: List<WholesaleListingEntity> = emptyList(),
  val buyers: List<BuyerNpcEntity> = emptyList(),
  val transactions: List<TransactionEntity> = emptyList(),
  val cachedAssets: List<CachedMintAssetEntity> = emptyList(),
  val mode: GameMode = GameMode.TITLE,
  val drivingCamera: DrivingCameraMode = DrivingCameraMode.CHASE,
  val inspectVehicleId: Long? = null,
  val negotiation: NegotiationUiState? = null,
  val desk: DeskUiState = DeskUiState(),
  val toastMessage: String? = null,
  val dataError: String? = null,
)

class GameViewModel(app: Application) : AndroidViewModel(app) {
  private val db = SolsticeDatabase.getInstance(app)
  val repository = GameRepository(db.solsticeDao(), MintApiClient(app))
  val physics = PhysicsEngine()
  val sound = SoundEngine()

  // Launches straight into the live 3D Los Angeles coastal showroom — NO startup downloads!
  private val _mode = MutableStateFlow(GameMode.TITLE)
  private val _drivingCamera = MutableStateFlow(DrivingCameraMode.CHASE)
  private val _inspectVehicleId = MutableStateFlow<Long?>(null)
  private val _negotiation = MutableStateFlow<NegotiationUiState?>(null)
  private val _desk = MutableStateFlow(DeskUiState())
  private val _toast = MutableStateFlow<String?>(null)
  private val _dataError = MutableStateFlow<String?>(null)

  private val _telemetry = MutableStateFlow(HudTelemetry())
  val telemetry: StateFlow<HudTelemetry> = _telemetry.asStateFlow()

  private val coroutineErrorHandler = CoroutineExceptionHandler { _, throwable ->
    if (throwable is CancellationException) return@CoroutineExceptionHandler
    AppErrorReporter.record(
      DiagnosticSeverity.ERROR,
      "ViewModel",
      "Unhandled background task error: ${throwable.message ?: throwable::class.java.simpleName}",
      throwable,
    )
    _dataError.value = throwable.message ?: "Unexpected storage error occurred."
  }

  private data class DbPartA(
    val state: DealershipStateEntity,
    val vehicles: List<VehicleEntity>,
    val listings: List<WholesaleListingEntity>,
    val buyers: List<BuyerNpcEntity>,
    val transactions: List<TransactionEntity>,
  )

  private data class DbBundle(
    val state: DealershipStateEntity,
    val vehicles: List<VehicleEntity>,
    val listings: List<WholesaleListingEntity>,
    val buyers: List<BuyerNpcEntity>,
    val transactions: List<TransactionEntity>,
    val cachedAssets: List<CachedMintAssetEntity>,
  )

  private data class UiControls(
    val mode: GameMode,
    val drivingCamera: DrivingCameraMode,
    val inspectVehicleId: Long?,
    val negotiation: NegotiationUiState?,
    val desk: DeskUiState,
  )

  private data class UiControlBundle(
    val controls: UiControls,
    val toast: String?,
    val dataError: String?,
  )

  private val dbBundle = combine(
    repository.stateFlow,
    repository.vehiclesFlow,
    repository.listingsFlow,
    repository.buyersFlow,
    repository.transactionsFlow,
  ) { state, cars, listings, buyers, txs ->
    DbPartA(
      state = state ?: DealershipStateEntity(),
      vehicles = cars,
      listings = listings,
      buyers = buyers,
      transactions = txs,
    )
  }.combine(repository.cachedAssetsFlow) { part, cached ->
    DbBundle(
      state = part.state,
      vehicles = part.vehicles,
      listings = part.listings,
      buyers = part.buyers,
      transactions = part.transactions,
      cachedAssets = cached,
    )
  }.catch { err ->
    AppErrorReporter.record(
      DiagnosticSeverity.ERROR,
      "Database",
      "Save stream error — continuing with defaults",
      err,
    )
    _dataError.value = "Could not read local dealership save: ${err.message ?: "storage error"}"
    emit(DbBundle(DealershipStateEntity(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
  }

  private val uiControls = combine(
    _mode, _drivingCamera, _inspectVehicleId, _negotiation, _desk
  ) { mode, cam, inspect, neg, desk ->
    UiControls(mode, cam, inspect, neg, desk)
  }.combine(combine(_toast, _dataError) { toast, err -> toast to err }) { controls, (toast, err) ->
    UiControlBundle(controls, toast, err)
  }

  val uiState: StateFlow<GameUiState> = combine(dbBundle, uiControls) { dbData, uiCtrl ->
    GameUiState(
      state = dbData.state,
      vehicles = dbData.vehicles,
      listings = dbData.listings,
      buyers = dbData.buyers,
      transactions = dbData.transactions,
      cachedAssets = dbData.cachedAssets,
      mode = uiCtrl.controls.mode,
      drivingCamera = uiCtrl.controls.drivingCamera,
      inspectVehicleId = uiCtrl.controls.inspectVehicleId,
      negotiation = uiCtrl.controls.negotiation,
      desk = uiCtrl.controls.desk,
      toastMessage = uiCtrl.toast,
      dataError = uiCtrl.dataError,
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GameUiState())

  private var initializedStartPos = false

  init {
    runCatching { sound.start() }
      .onFailure { AppErrorReporter.record(DiagnosticSeverity.WARNING, "Audio", "Audio startup skipped", it) }
    initializeData()
  }

  fun retryDatabaseInit() {
    _dataError.value = null
    initializeData()
  }

  fun dismissDataError() {
    _dataError.value = null
  }

  private fun initializeData() {
    launchSafe("InitSeed") {
      repository.ensureSeeded()
      searchMintCatalog(MintCategory.ALL, "")
      repository.stateFlow
        .catch { err ->
          AppErrorReporter.record(DiagnosticSeverity.ERROR, "Database", "State observation failed", err)
          _dataError.value = "Save state error: ${err.message ?: "database unavailable"}"
        }
        .collect { s ->
          if (s != null) {
            sound.enabled = s.soundEnabled
            physics.autoTimeOfDay = s.autoTimeOfDay
            physics.weatherMode = WeatherMode.fromId(s.weatherMode)
            if (!initializedStartPos) {
              initializedStartPos = true
              physics.setPlayerStart(s.playerX, s.playerZ, s.playerYaw)
              physics.timeOfDayHours = s.timeOfDayHours
            }
          }
        }
    }
  }

  private fun launchSafe(tag: String, notifyUser: Boolean = false, block: suspend () -> Unit) {
    viewModelScope.launch(coroutineErrorHandler) {
      try {
        block()
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        AppErrorReporter.record(
          DiagnosticSeverity.ERROR,
          tag,
          t.message ?: "Operation failed (${t::class.java.simpleName})",
          t,
        )
        if (notifyUser) {
          showToast("Action failed: ${t.message ?: "please try again"}")
        }
      }
    }
  }

  val autoDetectedPresetLabel: String = GraphicsQualityManager.detectDevicePreset(app).label

  fun cycleTimeOfDayPreset() {
    val presets = listOf(6.6f, 10.2f, 13.5f, 16.8f, 19.3f, 22.4f)
    val cur = physics.timeOfDayHours
    val next = presets.firstOrNull { it > cur + 0.8f } ?: presets.first()
    physics.timeOfDayHours = next
    val label = when {
      next < 8f -> "Coastal Dawn"
      next < 12f -> "Clear Morning"
      next < 15.5f -> "Bright Midday"
      next < 18.2f -> "Golden Hour"
      next < 20.5f -> "Coastal Dusk"
      else -> "Clear Night"
    }
    launchSafe("TimeOfDay") {
      repository.updateState { it.copy(timeOfDayHours = next, autoTimeOfDay = false) }
    }
    showToast("Lighting: $label (${formatClock(next)})")
  }

  fun cycleWeatherMode() {
    val modes = WeatherMode.entries
    val cur = WeatherMode.fromId(uiState.value.state.weatherMode)
    val next = modes[(cur.ordinal + 1) % modes.size]
    setWeatherMode(next)
  }

  fun setWeatherMode(mode: WeatherMode) {
    physics.weatherMode = mode
    launchSafe("Weather") {
      repository.updateState { it.copy(weatherMode = mode.id) }
    }
    showToast("Weather: ${mode.label}")
  }

  fun setGraphicsPreset(presetId: String) {
    val highShadows = presetId != "LOW"
    launchSafe("GraphicsPreset") {
      repository.updateState { it.copy(graphicsPreset = presetId, highQualityShadows = highShadows) }
    }
    val label = if (presetId == "AUTO") "Auto ($autoDetectedPresetLabel)" else presetId.lowercase().replaceFirstChar { it.uppercase() }
    showToast("Graphics preset: $label")
  }

  fun onTelemetry(t: HudTelemetry) {
    _telemetry.value = t
    sound.isDriving = _mode.value == GameMode.DRIVING
    sound.rpmFraction = t.rpmFraction
    sound.throttle = physics.input.throttle
    sound.isDrifting = t.isDrifting
    sound.rainIntensity = physics.rainIntensity
  }

  fun onCollisionImpact() {
    sound.playImpact()
  }

  fun onThunder() {
    sound.playThunder()
  }

  fun onDamageEvent(ev: DamageEvent) {
    val v = physics.vehicles[ev.vehicleId] ?: return
    launchSafe("DamageSave") {
      repository.persistVehicleDamage(
        vehicleId = ev.vehicleId,
        front = v.damageFront,
        rear = v.damageRear,
        left = v.damageLeft,
        right = v.damageRight,
        glass = v.damageGlass,
      )
    }
  }

  fun startContinue() {
    launchSafe("MarkStarted") { repository.markStarted() }
    _mode.value = GameMode.ROAMING
    showToast("Walk the terrace, test drive any car, or negotiate with buyers.")
  }

  fun startNewShowroom() {
    launchSafe("ResetShowroom", notifyUser = true) {
      repository.resetNewShowroom(markStarted = true)
      physics.exitCurrentVehicle()
      physics.setPlayerStart(0f, 11.5f, 0f)
      _mode.value = GameMode.ROAMING
      showToast("Welcome to Solstice Motors — coastal showroom ready offline.")
    }
  }

  fun openTitle() {
    savePlayerPosition()
    _mode.value = GameMode.TITLE
  }

  fun savePlayerPosition() {
    if (_mode.value == GameMode.DRIVING) return
    val p = physics.player
    launchSafe("SavePos") {
      repository.savePlayerTransform(p.x, p.z, p.yaw)
    }
  }

  fun handleContextAction(prompt: ContextPrompt, isSecondary: Boolean = false) {
    when (prompt) {
      is ContextPrompt.VehicleNear -> {
        if (isSecondary) {
          openInspect(prompt.vehicleId)
        } else {
          enterVehicle(prompt.vehicleId)
        }
      }
      is ContextPrompt.BuyerNear -> startNegotiation(prompt.buyerId)
      ContextPrompt.DealerDesk -> openDesk(tab = 0)
      ContextPrompt.None -> Unit
    }
  }

  fun enterVehicle(vehicleId: Long) {
    if (physics.enterNearestVehicle(vehicleId)) {
      sound.playDoorLatch()
      _inspectVehicleId.value = null
      _mode.value = GameMode.DRIVING
    }
  }

  fun exitVehicle() {
    val exited = physics.exitCurrentVehicle()
    sound.playDoorLatch()
    _mode.value = GameMode.ROAMING
    savePlayerPosition()
    if (exited != null && exited.second > 35f) {
      viewModelScope.launch {
        repository.recordTestDrive(exited.first, exited.second)
      }
      showToast("Test drive logged (${exited.second.toInt()} m) — buyer interest boosted.")
    }
  }

  fun cycleDrivingCamera() {
    val modes = DrivingCameraMode.entries
    _drivingCamera.value = modes[(_drivingCamera.value.ordinal + 1) % modes.size]
  }

  fun toggleHeadlights() {
    val on = physics.toggleHeadlights()
    showToast(if (on) "Headlights ON" else "Headlights OFF")
  }

  fun toggleHazards() {
    val on = physics.toggleHazards()
    showToast(if (on) "Hazard lights ON" else "Hazard lights OFF")
  }

  fun honkHorn() = sound.playHorn()

  fun openInspect(vehicleId: Long) {
    _inspectVehicleId.value = vehicleId
    _mode.value = GameMode.INSPECT
  }

  fun closeModalToRoaming() {
    _inspectVehicleId.value = null
    _negotiation.value = null
    _mode.value = GameMode.ROAMING
  }

  fun detailVehicle(vehicleId: Long) {
    viewModelScope.launch {
      repository.detailVehicle(vehicleId).fold(
        onSuccess = {
          sound.playDetailShimmer()
          showToast(it)
        },
        onFailure = { showToast(it.message ?: "Unable to detail car") },
      )
    }
  }

  fun serviceVehicle(vehicleId: Long) {
    viewModelScope.launch {
      repository.serviceVehicle(vehicleId).fold(
        onSuccess = {
          sound.playDetailShimmer()
          showToast(it)
        },
        onFailure = { showToast(it.message ?: "Unable to service car") },
      )
    }
  }

  fun repairVehicle(vehicleId: Long) {
    viewModelScope.launch {
      repository.repairVehicle(vehicleId).fold(
        onSuccess = {
          sound.playDetailShimmer()
          showToast(it)
        },
        onFailure = { showToast(it.message ?: "Unable to repair car") },
      )
    }
  }

  fun resetVehicleToBay(car: VehicleEntity) {
    physics.resetVehicleToBay(car)
    showToast("${car.make} ${car.model} returned to Bay ${car.bayIndex + 1}")
  }

  fun startNegotiation(buyerId: Long) {
    val buyer = uiState.value.buyers.firstOrNull { it.id == buyerId } ?: return
    val car = uiState.value.vehicles.firstOrNull { it.id == buyer.targetVehicleId } ?: return
    _negotiation.value = NegotiationUiState(
      buyerId = buyer.id,
      vehicleId = car.id,
      buyerMessage = when (buyer.archetype) {
        "COLLECTOR" -> "I've been hunting for a ${car.year} ${car.make} ${car.model} in ${car.colorName}. Opening offer: \$${GameRepository.formatMoney(buyer.currentOffer)}."
        "BARGAIN_HUNTER" -> "Sleek showroom. Still watching my budget — would you take \$${GameRepository.formatMoney(buyer.currentOffer)}?"
        "IMPULSE" -> "Saw this gleaming in the coastal sun and had to stop. How about \$${GameRepository.formatMoney(buyer.currentOffer)}?"
        else -> "Incredible stance on the ${car.model}. My opening offer is \$${GameRepository.formatMoney(buyer.currentOffer)}."
      },
      askPrice = car.marketValue,
    )
    _mode.value = GameMode.NEGOTIATE
  }

  fun updateAskPrice(price: Long) {
    _negotiation.update { it?.copy(askPrice = price.coerceAtLeast(10_000L)) }
  }

  fun submitCounterOffer() {
    val neg = _negotiation.value ?: return
    val buyer = uiState.value.buyers.firstOrNull { it.id == neg.buyerId } ?: return
    val car = uiState.value.vehicles.firstOrNull { it.id == neg.vehicleId } ?: return

    launchSafe("CounterOffer", notifyUser = true) {
      when (val outcome = NegotiationEngine.evaluateOffer(buyer, car, neg.askPrice)) {
        is NegotiationOutcome.Accepted -> {
          repository.closeSale(outcome.buyer, car, outcome.agreedPrice).fold(
            onSuccess = { profit ->
              physics.triggerCelebrate()
              sound.playSaleChime()
              _negotiation.value = neg.copy(
                buyerMessage = outcome.reply,
                closedWon = true,
                lastProfit = profit,
              )
            },
            onFailure = { err ->
              showToast(err.message ?: "Could not record sale")
            },
          )
        }
        is NegotiationOutcome.Counter -> {
          repository.updateBuyer(outcome.buyer)
          _negotiation.value = neg.copy(buyerMessage = outcome.reply)
        }
        is NegotiationOutcome.WalkAway -> {
          repository.updateBuyer(outcome.buyer)
          _negotiation.value = neg.copy(buyerMessage = outcome.reply, closedLost = true)
        }
      }
    }
  }

  fun acceptBuyerOffer() {
    val neg = _negotiation.value ?: return
    val buyer = uiState.value.buyers.firstOrNull { it.id == neg.buyerId } ?: return
    val car = uiState.value.vehicles.firstOrNull { it.id == neg.vehicleId } ?: return
    launchSafe("AcceptOffer", notifyUser = true) {
      repository.closeSale(buyer, car, buyer.currentOffer).fold(
        onSuccess = { profit ->
          physics.triggerCelebrate()
          sound.playSaleChime()
          _negotiation.value = neg.copy(
            buyerMessage = "Deal locked. Keys transferred to new owner!",
            closedWon = true,
            lastProfit = profit,
          )
        },
        onFailure = { err ->
          showToast(err.message ?: "Could not record sale")
        },
      )
    }
  }

  fun useNegotiationPitch(pitchType: String) {
    val neg = _negotiation.value ?: return
    val buyer = uiState.value.buyers.firstOrNull { it.id == neg.buyerId } ?: return
    val car = uiState.value.vehicles.firstOrNull { it.id == neg.vehicleId } ?: return
    val (updated, reply) = NegotiationEngine.applyPitch(buyer, car, pitchType)
    launchSafe("Pitch") { repository.updateBuyer(updated) }
    _negotiation.value = neg.copy(buyerMessage = reply)
  }

  fun openDesk(tab: Int = 0) {
    _desk.update {
      it.copy(
        selectedTab = tab,
        selectedCarForMintSwap = it.selectedCarForMintSwap ?: uiState.value.vehicles.firstOrNull()?.id,
      )
    }
    if (tab == 3 && _desk.value.mintResults.isEmpty()) {
      searchMintCatalog(_desk.value.mintCategory, _desk.value.mintQuery)
    }
    _mode.value = GameMode.DESK
  }

  fun selectDeskTab(tab: Int) {
    _desk.update { it.copy(selectedTab = tab) }
    if (tab == 3 && _desk.value.mintResults.isEmpty() && !_desk.value.mintSearching) {
      searchMintCatalog()
    }
  }

  fun buyWholesale(listing: WholesaleListingEntity) {
    launchSafe("BuyWholesale", notifyUser = true) {
      repository.buyWholesaleListing(listing).fold(
        onSuccess = {
          sound.playSaleChime()
          showToast(it)
        },
        onFailure = { showToast(it.message ?: "Could not acquire car") },
      )
    }
  }

  fun advanceDay() {
    launchSafe("AdvanceDay", notifyUser = true) {
      repository.advanceDay()
      sound.playDetailShimmer()
      showToast("Day ${uiState.value.state.dayNumber} — fresh exotic arrivals & buyers online.")
    }
  }

  fun setMintCategory(category: MintCategory) {
    _desk.update { it.copy(mintCategory = category, mintQuery = "") }
    searchMintCatalog(category, "")
  }

  fun setMintQuery(query: String) {
    _desk.update { it.copy(mintQuery = query) }
  }

  fun selectCarForMintSwap(carId: Long) {
    _desk.update { it.copy(selectedCarForMintSwap = carId) }
  }

  fun searchMintCatalog(
    category: MintCategory = _desk.value.mintCategory,
    query: String = _desk.value.mintQuery,
  ) {
    _desk.update { it.copy(mintSearching = true, mintError = null) }
    launchSafe("CatalogSearch") {
      repository.searchMintModels(category, query).fold(
        onSuccess = { items ->
          _desk.update {
            it.copy(
              mintSearching = false,
              mintResults = items,
              mintError = if (items.isEmpty()) "No models matched \"$query\"." else null,
            )
          }
        },
        onFailure = { err ->
          _desk.update {
            it.copy(
              mintSearching = false,
              mintError = err.message ?: "Offline catalog error.",
            )
          }
        },
      )
    }
  }

  fun downloadAndApplyMint(item: MintCatalogItem) {
    _desk.update { it.copy(mintDownloadingId = item.id, mintError = null) }
    launchSafe("EquipMint", notifyUser = true) {
      repository.downloadAndCacheMintAsset(item).fold(
        onSuccess = { cached ->
          _desk.update { it.copy(mintDownloadingId = null) }
          applyCachedMintAsset(cached)
        },
        onFailure = { err ->
          _desk.update {
            it.copy(
              mintDownloadingId = null,
              mintError = err.message ?: "Model skipped for stability — bundled 3D models remain active.",
            )
          }
        },
      )
    }
  }

  fun applyCachedMintAsset(asset: CachedMintAssetEntity) {
    launchSafe("ApplyMint", notifyUser = true) {
      val cat = asset.category.lowercase()
      when {
        cat == "cars" || cat == "sci-fi" -> {
          val carId = _desk.value.selectedCarForMintSwap ?: uiState.value.vehicles.firstOrNull()?.id
          if (carId != null) {
            repository.assignMintAssetToVehicle(asset, carId)
            showToast("Equipped \"${asset.title}\" onto bay vehicle.")
          } else {
            showToast("No vehicle in showroom to swap.")
          }
        }
        cat == "characters" -> {
          repository.assignMintAssetToEnvironment(asset, "character")
          showToast("Updated character rig with \"${asset.title}\".")
        }
        cat == "trees" -> {
          repository.assignMintAssetToEnvironment(asset, "tree")
          showToast("Updated palms with \"${asset.title}\".")
        }
        cat == "plants" || cat == "garden-outdoor" -> {
          repository.assignMintAssetToEnvironment(asset, "plant")
          showToast("Updated plaza planters with \"${asset.title}\".")
        }
        cat == "furniture" -> {
          repository.assignMintAssetToEnvironment(asset, "furniture")
          showToast("Equipped lounge asset \"${asset.title}\".")
        }
        else -> {
          repository.assignMintAssetToEnvironment(asset, "building")
          showToast("Selected environment asset \"${asset.title}\".")
        }
      }
    }
  }

  fun resetMintOverrides() {
    launchSafe("ResetMint", notifyUser = true) {
      repository.updateState {
        it.copy(
          characterMintModelPath = null,
          treeMintModelPath = "asset://models/travelers_palm_tree.glb",
          plantMintModelPath = "asset://models/potted_rubber_plant.glb",
          furnitureMintModelPath = "asset://models/white_modern_sofa.glb",
          environmentMintModelPath = null,
        )
      }
      showToast("Restored bundled showroom models.")
    }
  }

  fun updateSettings(
    soundEnabled: Boolean? = null,
    highQualityShadows: Boolean? = null,
    steeringWheelMode: Boolean? = null,
    sunProgress: Float? = null,
    cameraSensitivity: Float? = null,
    autoTimeOfDay: Boolean? = null,
    timeOfDayHours: Float? = null,
    graphicsPreset: String? = null,
    weatherMode: String? = null,
  ) {
    if (timeOfDayHours != null) {
      physics.timeOfDayHours = timeOfDayHours
    }
    if (autoTimeOfDay != null) {
      physics.autoTimeOfDay = autoTimeOfDay
    }
    if (weatherMode != null) {
      physics.weatherMode = WeatherMode.fromId(weatherMode)
    }
    launchSafe("UpdateSettings") {
      repository.updateState { s ->
        s.copy(
          soundEnabled = soundEnabled ?: s.soundEnabled,
          highQualityShadows = highQualityShadows ?: s.highQualityShadows,
          steeringWheelMode = steeringWheelMode ?: s.steeringWheelMode,
          sunProgress = sunProgress ?: s.sunProgress,
          cameraSensitivity = cameraSensitivity ?: s.cameraSensitivity,
          autoTimeOfDay = autoTimeOfDay ?: s.autoTimeOfDay,
          timeOfDayHours = timeOfDayHours ?: s.timeOfDayHours,
          graphicsPreset = graphicsPreset ?: s.graphicsPreset,
          weatherMode = weatherMode ?: s.weatherMode,
        )
      }
    }
  }

  fun formatClock(hoursRaw: Float): String {
    val h = ((hoursRaw % 24f) + 24f) % 24f
    val hh = h.toInt()
    val mm = ((h - hh) * 60f).toInt().coerceIn(0, 59)
    return "%02d:%02d".format(hh, mm)
  }

  fun showToast(msg: String) {
    _toast.value = msg
  }

  fun dismissToast() {
    _toast.value = null
  }

  override fun onCleared() {
    super.onCleared()
    sound.stop()
  }
}
