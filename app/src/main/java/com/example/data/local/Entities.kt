package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dealership_state")
data class DealershipStateEntity(
  @PrimaryKey val id: Int = 1,
  val cash: Long = 325_000L,
  val totalProfit: Long = 0L,
  val totalSalesCount: Int = 0,
  val reputationXp: Int = 120,
  val level: Int = 1,
  val dayNumber: Int = 1,
  val sunProgress: Float = 0.68f, // golden afternoon coastal daylight default
  val showroomTier: Int = 1,
  val playerX: Float = 0f,
  val playerZ: Float = 11.5f,
  val playerYaw: Float = 0f,
  val soundEnabled: Boolean = true,
  val highQualityShadows: Boolean = true,
  val steeringWheelMode: Boolean = false,
  val hasStartedOnce: Boolean = false,
  val initialAssetsDownloaded: Boolean = true, // bundled directly — no startup download required
  val autoTimeOfDay: Boolean = true,
  val timeOfDayHours: Float = 16.8f, // Natural LA coastal golden afternoon default
  val graphicsPreset: String = "AUTO", // AUTO, LOW, MEDIUM, HIGH, ULTRA, CINEMATIC
  val weatherMode: String = "AUTO", // AUTO, CLEAR, OVERCAST, RAIN, STORM, FOG
  val cameraSensitivity: Float = 1.0f,
  val environmentMintModelPath: String? = null,
  val characterMintModelPath: String? = null,
  val treeMintModelPath: String? = "asset://models/travelers_palm_tree.glb",
  val furnitureMintModelPath: String? = "asset://models/white_modern_sofa.glb",
  val plantMintModelPath: String? = "asset://models/potted_rubber_plant.glb",
)

@Entity(tableName = "vehicles")
data class VehicleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val make: String,
  val model: String,
  val year: Int,
  val bodyClass: String, // COUPE, SUV, SEDAN, SUPERCAR, CLASSIC
  val colorName: String,
  val colorHex: Long,
  val metallic: Float,
  val roughness: Float,
  val clearcoat: Float,
  val interiorHex: Long,
  val bayIndex: Int, // 0 = hero turntable, 1..5 = showroom/lot bays
  val purchasePrice: Long,
  val marketValue: Long,
  val conditionScore: Int, // 0..100
  val mechanicalScore: Int, // 0..100
  val mileageKm: Int,
  val isDetailed: Boolean,
  val isServiced: Boolean,
  val horsepower: Int,
  val topSpeedKmh: Int,
  val zeroToHundredSec: Float,
  val weightKg: Int,
  val mintSlug: String? = null,
  val localGlbPath: String? = null,
  val damageFront: Float = 0f,
  val damageRear: Float = 0f,
  val damageLeft: Float = 0f,
  val damageRight: Float = 0f,
  val damageGlass: Float = 0f,
) {
  val totalDamagePercent: Int
    get() = (((damageFront + damageRear + damageLeft + damageRight) * 0.2f + damageGlass * 0.2f) * 100f)
      .toInt()
      .coerceIn(0, 100)
}

@Entity(tableName = "wholesale_listings")
data class WholesaleListingEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val make: String,
  val model: String,
  val year: Int,
  val bodyClass: String,
  val colorName: String,
  val colorHex: Long,
  val metallic: Float,
  val roughness: Float,
  val clearcoat: Float,
  val interiorHex: Long,
  val askPrice: Long,
  val marketValue: Long,
  val conditionScore: Int,
  val mechanicalScore: Int,
  val mileageKm: Int,
  val horsepower: Int,
  val topSpeedKmh: Int,
  val zeroToHundredSec: Float,
  val weightKg: Int,
  val sellerNote: String,
  val rarity: String, // STANDARD, RARE, ICONIC
)

@Entity(tableName = "buyer_npcs")
data class BuyerNpcEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val fullName: String,
  val archetype: String, // COLLECTOR, BARGAIN_HUNTER, IMPULSE, ENTHUSIAST
  val targetVehicleId: Long,
  val jacketHex: Long,
  val pantsHex: Long,
  val skinHex: Long,
  val maxBudget: Long,
  val openingOffer: Long,
  val currentOffer: Long,
  val patience: Int, // 0..100
  val interest: Int, // 0..100
  val pitchedDetailing: Boolean = false,
  val pitchedMileage: Boolean = false,
  val pitchedDrive: Boolean = false,
  val spawnX: Float,
  val spawnZ: Float,
  val facingYaw: Float,
  val active: Boolean = true,
)

@Entity(tableName = "transactions")
data class TransactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMs: Long = System.currentTimeMillis(),
  val dayNumber: Int,
  val type: String, // BUY, DETAIL, SERVICE, SALE
  val title: String,
  val amountDelta: Long,
  val profitDelta: Long = 0L,
)

@Entity(tableName = "cached_mint_assets")
data class CachedMintAssetEntity(
  @PrimaryKey val modelId: String,
  val title: String,
  val category: String, // cars, sci-fi, buildings, characters, trees, plants, garden-outdoor, furniture
  val remoteGlbUrl: String,
  val thumbnailUrl: String?,
  val localGlbPath: String,
  val fileSizeBytes: Long,
  val license: String = "CC0",
  val assignedSlot: String? = null,
  val cachedAtMs: Long = System.currentTimeMillis(),
)
