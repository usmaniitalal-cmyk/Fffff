package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SolsticeDao {
  @Query("SELECT * FROM dealership_state WHERE id = 1")
  fun observeState(): Flow<DealershipStateEntity?>

  @Query("SELECT * FROM dealership_state WHERE id = 1")
  suspend fun getStateOnce(): DealershipStateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertState(state: DealershipStateEntity)

  @Query("SELECT * FROM vehicles ORDER BY bayIndex ASC")
  fun observeVehicles(): Flow<List<VehicleEntity>>

  @Query("SELECT * FROM vehicles ORDER BY bayIndex ASC")
  suspend fun getVehiclesOnce(): List<VehicleEntity>

  @Query("SELECT * FROM vehicles WHERE id = :id")
  suspend fun getVehicleById(id: Long): VehicleEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertVehicle(vehicle: VehicleEntity): Long

  @Update
  suspend fun updateVehicle(vehicle: VehicleEntity)

  @Query("DELETE FROM vehicles WHERE id = :id")
  suspend fun deleteVehicle(id: Long)

  @Query("SELECT * FROM wholesale_listings ORDER BY id ASC")
  fun observeListings(): Flow<List<WholesaleListingEntity>>

  @Query("SELECT * FROM wholesale_listings ORDER BY id ASC")
  suspend fun getListingsOnce(): List<WholesaleListingEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertListings(listings: List<WholesaleListingEntity>)

  @Query("DELETE FROM wholesale_listings WHERE id = :id")
  suspend fun deleteListing(id: Long)

  @Query("DELETE FROM wholesale_listings")
  suspend fun clearListings()

  @Query("SELECT * FROM buyer_npcs WHERE active = 1 ORDER BY id ASC")
  fun observeActiveBuyers(): Flow<List<BuyerNpcEntity>>

  @Query("SELECT * FROM buyer_npcs WHERE active = 1 ORDER BY id ASC")
  suspend fun getActiveBuyersOnce(): List<BuyerNpcEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBuyers(buyers: List<BuyerNpcEntity>)

  @Update
  suspend fun updateBuyer(buyer: BuyerNpcEntity)

  @Query("DELETE FROM buyer_npcs WHERE targetVehicleId = :vehicleId")
  suspend fun deleteBuyersForVehicle(vehicleId: Long)

  @Query("DELETE FROM buyer_npcs")
  suspend fun clearBuyers()

  @Query("SELECT * FROM transactions ORDER BY timestampMs DESC LIMIT 80")
  fun observeTransactions(): Flow<List<TransactionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTransaction(tx: TransactionEntity)

  @Query("SELECT * FROM cached_mint_assets ORDER BY cachedAtMs DESC")
  fun observeCachedAssets(): Flow<List<CachedMintAssetEntity>>

  @Query("SELECT * FROM cached_mint_assets WHERE modelId = :modelId")
  suspend fun getCachedAsset(modelId: String): CachedMintAssetEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCachedAsset(asset: CachedMintAssetEntity)

  @Query("DELETE FROM cached_mint_assets WHERE modelId = :modelId")
  suspend fun deleteCachedAsset(modelId: String)

  @Query("DELETE FROM dealership_state")
  suspend fun clearState()

  @Query("DELETE FROM vehicles")
  suspend fun clearVehicles()

  @Query("DELETE FROM transactions")
  suspend fun clearTransactions()
}
