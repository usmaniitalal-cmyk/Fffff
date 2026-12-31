package com.example.data.repository

import com.example.data.local.BuyerNpcEntity
import com.example.data.local.CachedMintAssetEntity
import com.example.data.local.DealershipStateEntity
import com.example.data.local.SeedCatalog
import com.example.data.local.SolsticeDao
import com.example.data.local.TransactionEntity
import com.example.data.local.VehicleEntity
import com.example.data.local.WholesaleListingEntity
import com.example.data.mint.MintApiClient
import com.example.data.mint.MintCatalogItem
import com.example.data.mint.MintCategory
import kotlinx.coroutines.flow.Flow
import java.io.File
import kotlin.math.max

class GameRepository(
  private val dao: SolsticeDao,
  val mintApi: MintApiClient,
) {
  val stateFlow: Flow<DealershipStateEntity?> = dao.observeState()
  val vehiclesFlow: Flow<List<VehicleEntity>> = dao.observeVehicles()
  val listingsFlow: Flow<List<WholesaleListingEntity>> = dao.observeListings()
  val buyersFlow: Flow<List<BuyerNpcEntity>> = dao.observeActiveBuyers()
  val transactionsFlow: Flow<List<TransactionEntity>> = dao.observeTransactions()
  val cachedAssetsFlow: Flow<List<CachedMintAssetEntity>> = dao.observeCachedAssets()

  suspend fun ensureSeeded() {
    if (dao.getStateOnce() == null) {
      resetNewShowroom(markStarted = false)
    }
  }

  suspend fun resetNewShowroom(markStarted: Boolean) {
    dao.clearBuyers()
    dao.clearListings()
    dao.clearTransactions()
    dao.clearVehicles()
    dao.clearState()

    val state = DealershipStateEntity(hasStartedOnce = markStarted, initialAssetsDownloaded = true)
    dao.upsertState(state)
    SeedCatalog.starterVehicles().forEach { dao.insertVehicle(it) }
    val savedCars = dao.getVehiclesOnce()
    dao.insertListings(SeedCatalog.generateWholesaleListings(day = 1))
    dao.insertBuyers(SeedCatalog.generateBuyersForVehicles(savedCars, day = 1))
    dao.insertTransaction(
      TransactionEntity(
        dayNumber = 1,
        type = "BUY",
        title = "Opening Coastal Fleet (Bundled Mint CC0)",
        amountDelta = 0L,
        profitDelta = 0L,
      )
    )
  }

  suspend fun markStarted() {
    val state = dao.getStateOnce() ?: DealershipStateEntity()
    if (!state.hasStartedOnce) {
      dao.upsertState(state.copy(hasStartedOnce = true))
    }
  }

  suspend fun updateState(transform: (DealershipStateEntity) -> DealershipStateEntity) {
    val current = dao.getStateOnce() ?: DealershipStateEntity()
    dao.upsertState(transform(current))
  }

  suspend fun savePlayerTransform(x: Float, z: Float, yaw: Float) {
    val current = dao.getStateOnce() ?: return
    dao.upsertState(current.copy(playerX = x, playerZ = z, playerYaw = yaw))
  }

  suspend fun detailVehicle(vehicleId: Long): Result<String> {
    val state = dao.getStateOnce() ?: return Result.failure(IllegalStateException("No save"))
    val car = dao.getVehicleById(vehicleId) ?: return Result.failure(IllegalStateException("Vehicle missing"))
    if (car.isDetailed) return Result.failure(IllegalStateException("Already freshly detailed"))
    val cost = 2_400L
    if (state.cash < cost) return Result.failure(IllegalStateException("Need $${formatMoney(cost)} for detailing"))

    val newCondition = minOf(100, car.conditionScore + 9)
    val newMarket = ((car.marketValue * 1.07).toLong() / 500L) * 500L
    dao.updateVehicle(
      car.copy(
        isDetailed = true,
        conditionScore = newCondition,
        roughness = max(0.11f, car.roughness - 0.08f),
        clearcoat = 1.0f,
        marketValue = newMarket,
      )
    )
    dao.upsertState(state.copy(cash = state.cash - cost, reputationXp = state.reputationXp + 20))
    dao.insertTransaction(
      TransactionEntity(
        dayNumber = state.dayNumber,
        type = "DETAIL",
        title = "Nano-Ceramic Detail • ${car.make} ${car.model}",
        amountDelta = -cost,
      )
    )
    return Result.success("Nano-ceramic detail complete! Value now $${formatMoney(newMarket)}")
  }

  suspend fun serviceVehicle(vehicleId: Long): Result<String> {
    val state = dao.getStateOnce() ?: return Result.failure(IllegalStateException("No save"))
    val car = dao.getVehicleById(vehicleId) ?: return Result.failure(IllegalStateException("Vehicle missing"))
    if (car.isServiced) return Result.failure(IllegalStateException("Diagnostics already certified"))
    val cost = 3_800L
    if (state.cash < cost) return Result.failure(IllegalStateException("Need $${formatMoney(cost)} for service"))

    val newMech = minOf(100, car.mechanicalScore + 14)
    val newMarket = ((car.marketValue * 1.06).toLong() / 500L) * 500L
    dao.updateVehicle(car.copy(isServiced = true, mechanicalScore = newMech, marketValue = newMarket))
    dao.upsertState(state.copy(cash = state.cash - cost, reputationXp = state.reputationXp + 25))
    dao.insertTransaction(
      TransactionEntity(
        dayNumber = state.dayNumber,
        type = "SERVICE",
        title = "Certified Mechanical Service • ${car.make} ${car.model}",
        amountDelta = -cost,
      )
    )
    return Result.success("Serviced & certified! Mechanical score $newMech/100")
  }

  suspend fun repairVehicle(vehicleId: Long): Result<String> {
    val state = dao.getStateOnce() ?: return Result.failure(IllegalStateException("No save"))
    val car = dao.getVehicleById(vehicleId) ?: return Result.failure(IllegalStateException("Vehicle missing"))
    val dmgPct = car.totalDamagePercent
    if (dmgPct <= 0) return Result.failure(IllegalStateException("Bodywork & glass are already pristine"))
    val cost = (950L + dmgPct * 68L).coerceAtMost(8_500L)
    if (state.cash < cost) return Result.failure(IllegalStateException("Need $${formatMoney(cost)} for bodywork repair"))

    val restoredCond = minOf(100, car.conditionScore + (dmgPct / 4).coerceAtLeast(3))
    val valueGain = ((dmgPct * 115L) / 500L) * 500L
    val newMarket = car.marketValue + valueGain
    dao.updateVehicle(
      car.copy(
        damageFront = 0f,
        damageRear = 0f,
        damageLeft = 0f,
        damageRight = 0f,
        damageGlass = 0f,
        conditionScore = restoredCond,
        marketValue = newMarket,
      )
    )
    dao.upsertState(state.copy(cash = state.cash - cost, reputationXp = state.reputationXp + 18))
    dao.insertTransaction(
      TransactionEntity(
        dayNumber = state.dayNumber,
        type = "SERVICE",
        title = "Bodywork & Glass Repair • ${car.make} ${car.model}",
        amountDelta = -cost,
      )
    )
    return Result.success("Bodywork & glass restored! Value now $${formatMoney(newMarket)}")
  }

  suspend fun persistVehicleDamage(
    vehicleId: Long,
    front: Float,
    rear: Float,
    left: Float,
    right: Float,
    glass: Float,
  ) {
    val car = dao.getVehicleById(vehicleId) ?: return
    val newDmg = (((front + rear + left + right) * 0.2f + glass * 0.2f) * 100f).toInt().coerceIn(0, 100)
    val oldDmg = car.totalDamagePercent
    val drop = (newDmg - oldDmg).coerceAtLeast(0)
    val nextCond = (car.conditionScore - (drop / 3)).coerceAtLeast(25)
    dao.updateVehicle(
      car.copy(
        damageFront = front.coerceIn(0f, 1f),
        damageRear = rear.coerceIn(0f, 1f),
        damageLeft = left.coerceIn(0f, 1f),
        damageRight = right.coerceIn(0f, 1f),
        damageGlass = glass.coerceIn(0f, 1f),
        conditionScore = nextCond,
      )
    )
  }

  suspend fun recordTestDrive(vehicleId: Long, distanceMeters: Float) {
    if (distanceMeters < 20f) return
    val car = dao.getVehicleById(vehicleId) ?: return
    val kmAdded = max(1, (distanceMeters / 1000f).toInt())
    dao.updateVehicle(car.copy(mileageKm = car.mileageKm + kmAdded))
    val buyers = dao.getActiveBuyersOnce().filter { it.targetVehicleId == vehicleId }
    buyers.forEach { buyer ->
      dao.updateBuyer(buyer.copy(interest = minOf(100, buyer.interest + 4)))
    }
  }

  suspend fun buyWholesaleListing(listing: WholesaleListingEntity): Result<String> {
    val state = dao.getStateOnce() ?: return Result.failure(IllegalStateException("No save"))
    val owned = dao.getVehiclesOnce()
    val usedBays = owned.map { it.bayIndex }.toSet()
    val freeBay = (0 until SeedCatalog.bayPositions.size).firstOrNull { it !in usedBays }
      ?: return Result.failure(IllegalStateException("All 6 showroom bays are full — sell a car first"))
    if (state.cash < listing.askPrice) {
      return Result.failure(IllegalStateException("Insufficient funds for ${listing.make} ${listing.model}"))
    }

    val (slug, glbPath) = SeedCatalog.bundledGlbForBodyClass(listing.bodyClass, freeBay)
    val newCar = VehicleEntity(
      make = listing.make,
      model = listing.model,
      year = listing.year,
      bodyClass = listing.bodyClass,
      colorName = listing.colorName,
      colorHex = listing.colorHex,
      metallic = listing.metallic,
      roughness = listing.roughness,
      clearcoat = listing.clearcoat,
      interiorHex = listing.interiorHex,
      bayIndex = freeBay,
      purchasePrice = listing.askPrice,
      marketValue = listing.marketValue,
      conditionScore = listing.conditionScore,
      mechanicalScore = listing.mechanicalScore,
      mileageKm = listing.mileageKm,
      isDetailed = false,
      isServiced = false,
      horsepower = listing.horsepower,
      topSpeedKmh = listing.topSpeedKmh,
      zeroToHundredSec = listing.zeroToHundredSec,
      weightKg = listing.weightKg,
      mintSlug = slug,
      localGlbPath = glbPath,
    )
    dao.insertVehicle(newCar)
    dao.deleteListing(listing.id)
    dao.upsertState(
      state.copy(
        cash = state.cash - listing.askPrice,
        reputationXp = state.reputationXp + 35,
        level = computeLevel(state.reputationXp + 35),
      )
    )
    dao.insertTransaction(
      TransactionEntity(
        dayNumber = state.dayNumber,
        type = "BUY",
        title = "Acquired ${listing.year} ${listing.make} ${listing.model}",
        amountDelta = -listing.askPrice,
      )
    )
    return Result.success("${listing.make} ${listing.model} delivered to Bay ${freeBay + 1}")
  }

  suspend fun closeSale(buyer: BuyerNpcEntity, car: VehicleEntity, salePrice: Long): Result<Long> {
    val state = dao.getStateOnce() ?: return Result.failure(IllegalStateException("No save"))
    val profit = salePrice - car.purchasePrice
    val newXp = state.reputationXp + if (profit > 0) 90 else 40
    dao.deleteBuyersForVehicle(car.id)
    dao.deleteVehicle(car.id)
    dao.upsertState(
      state.copy(
        cash = state.cash + salePrice,
        totalProfit = state.totalProfit + profit,
        totalSalesCount = state.totalSalesCount + 1,
        reputationXp = newXp,
        level = computeLevel(newXp),
      )
    )
    dao.insertTransaction(
      TransactionEntity(
        dayNumber = state.dayNumber,
        type = "SALE",
        title = "Sold ${car.make} ${car.model} to ${buyer.fullName}",
        amountDelta = salePrice,
        profitDelta = profit,
      )
    )
    return Result.success(profit)
  }

  suspend fun updateBuyer(buyer: BuyerNpcEntity) = dao.updateBuyer(buyer)

  suspend fun advanceDay() {
    val state = dao.getStateOnce() ?: DealershipStateEntity()
    val nextDay = state.dayNumber + 1
    dao.clearListings()
    dao.insertListings(SeedCatalog.generateWholesaleListings(nextDay))
    val cars = dao.getVehiclesOnce()
    dao.clearBuyers()
    dao.insertBuyers(SeedCatalog.generateBuyersForVehicles(cars, nextDay))
    val cycleHours = listOf(16.8f, 10.4f, 13.8f, 18.2f)[nextDay % 4]
    dao.upsertState(state.copy(dayNumber = nextDay, timeOfDayHours = cycleHours))
  }

  suspend fun searchMintModels(category: MintCategory, query: String): Result<List<MintCatalogItem>> =
    mintApi.search(category, query)

  suspend fun downloadAndCacheMintAsset(item: MintCatalogItem): Result<CachedMintAssetEntity> {
    val bundled = item.bundledAssetPath
    if (!bundled.isNullOrBlank()) {
      val entity = CachedMintAssetEntity(
        modelId = item.id,
        title = item.title,
        category = item.category,
        remoteGlbUrl = "",
        thumbnailUrl = null,
        localGlbPath = bundled,
        fileSizeBytes = item.fileSizeBytes,
        license = item.license,
      )
      dao.upsertCachedAsset(entity)
      return Result.success(entity)
    }

    val existing = dao.getCachedAsset(item.id)
    if (existing != null && existing.localGlbPath.startsWith("asset://")) {
      return Result.success(existing)
    }
    return Result.failure(IllegalStateException("Model ${item.title} is unavailable in offline bundle."))
  }

  suspend fun assignMintAssetToVehicle(asset: CachedMintAssetEntity, vehicleId: Long) {
    val car = dao.getVehicleById(vehicleId) ?: return
    dao.updateVehicle(car.copy(mintSlug = asset.modelId, localGlbPath = asset.localGlbPath))
    dao.upsertCachedAsset(asset.copy(assignedSlot = "vehicle:$vehicleId"))
  }

  suspend fun assignMintAssetToEnvironment(asset: CachedMintAssetEntity, slot: String) {
    updateState { s ->
      when (slot) {
        "character" -> s.copy(characterMintModelPath = asset.localGlbPath)
        "tree" -> s.copy(treeMintModelPath = asset.localGlbPath)
        "plant" -> s.copy(plantMintModelPath = asset.localGlbPath)
        "furniture" -> s.copy(furnitureMintModelPath = asset.localGlbPath)
        "building" -> s.copy(environmentMintModelPath = asset.localGlbPath)
        else -> s
      }
    }
    dao.upsertCachedAsset(asset.copy(assignedSlot = slot))
  }

  private fun computeLevel(xp: Int): Int = 1 + (xp / 250).coerceAtMost(9)

  companion object {
    fun formatMoney(amount: Long): String {
      val neg = amount < 0
      val abs = kotlin.math.abs(amount).toString()
      val grouped = abs.reversed().chunked(3).joinToString(",").reversed()
      return if (neg) "-$grouped" else grouped
    }
  }
}
