package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    DealershipStateEntity::class,
    VehicleEntity::class,
    WholesaleListingEntity::class,
    BuyerNpcEntity::class,
    TransactionEntity::class,
    CachedMintAssetEntity::class,
  ],
  version = 4,
  exportSchema = false,
)
abstract class SolsticeDatabase : RoomDatabase() {
  abstract fun solsticeDao(): SolsticeDao

  companion object {
    @Volatile private var instance: SolsticeDatabase? = null

    fun getInstance(context: Context): SolsticeDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                SolsticeDatabase::class.java,
                "solstice_motors.db",
              )
              .fallbackToDestructiveMigration(true)
              .build()
              .also { instance = it }
        }
    }
  }
}
