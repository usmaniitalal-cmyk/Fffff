package com.example.data.mint

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class MintCatalogItem(
  val id: String,
  val title: String,
  val category: String,
  val glbUrl: String = "",
  val thumbnailUrl: String? = null,
  val license: String = "CC0",
  val format: String = "BUNDLED",
  val summary: String = "",
  val bundledAssetPath: String? = null,
  val fileSizeBytes: Long = 0L,
  val triangles: Int = 0,
) {
  val isBundled: Boolean get() = !bundledAssetPath.isNullOrBlank()
}

enum class MintCategory(val slug: String, val label: String, val defaultQuery: String) {
  ALL("all", "All (200)", ""),
  CARS("cars", "Cars", ""),
  SCIFI("sci-fi", "Sci-Fi", ""),
  CHARACTERS("characters", "Characters", ""),
  BUILDINGS("buildings", "Buildings", ""),
  TREES("trees", "Trees", ""),
  PLANTS("plants", "Plants", ""),
  OUTDOOR("garden-outdoor", "Outdoor", ""),
  FURNITURE("furniture", "Furniture", ""),
}

/**
 * 100% offline model catalog client backed exclusively by the 200 Mint CC0 `.glb` files
 * bundled inside `app/src/main/assets/models/`. Zero internet or HTTP calls.
 */
class MintApiClient(private val context: Context) {

  suspend fun search(category: MintCategory, query: String): Result<List<MintCatalogItem>> =
    withContext(Dispatchers.IO) {
      runCatching {
        BundledMintCatalog.query(context, category, query)
      }
    }

  suspend fun downloadGlb(item: MintCatalogItem): Result<File> =
    Result.failure(IllegalStateException("All 200 models are already integrated offline inside the app."))

  fun isValidGlb(file: File): Boolean {
    if (!file.exists() || file.length() < 64L || file.length() > 16L * 1024L * 1024L) return false
    return runCatching {
      BundledMintCatalog.isGlbSafeForFilament(file.readBytes())
    }.getOrDefault(false)
  }
}
