package com.example.data.mint

import android.content.Context
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Instant offline loader for the embedded 200-model Mint CC0 catalog index (`assets/mint_catalog_200.json`)
 * and validator for embedded/cached binary glTF 2.0 `.glb` files.
 */
object BundledMintCatalog {
  const val ASSET_PREFIX = "asset://"

  @Volatile
  private var cachedItems: List<MintCatalogItem>? = null

  private val loadLock = Any()

  fun loadAll(context: Context): List<MintCatalogItem> {
    cachedItems?.let { return it }
    synchronized(loadLock) {
      cachedItems?.let { return it }
      val parsed = runCatching {
        context.assets.open("mint_catalog_200.json").bufferedReader().use { it.readText() }.let { raw ->
          val arr = JSONArray(raw)
          buildList(arr.length()) {
            for (i in 0 until arr.length()) {
              val obj = arr.optJSONObject(i) ?: continue
              val id = obj.optString("id")
              if (id.isEmpty()) continue
              val bundled = obj.optString("bundledPath").takeIf { it.isNotBlank() }
              val bytes = obj.optLong("glbBytes", 0L)
              val tris = obj.optInt("triangles", 0)
              val style = obj.optString("style", "realistic")
              val dimsArr = obj.optJSONArray("dims")
              val dimsText = if (dimsArr != null && dimsArr.length() >= 3) {
                "${"%.1f".format(dimsArr.optDouble(0))}×${"%.1f".format(dimsArr.optDouble(1))}×${"%.1f".format(dimsArr.optDouble(2))}m"
              } else ""
              add(
                MintCatalogItem(
                  id = id,
                  title = obj.optString("title", id),
                  category = obj.optString("category", "cars"),
                  glbUrl = "",
                  thumbnailUrl = null,
                  license = obj.optString("license", "CC0"),
                  format = if (bundled != null) "BUNDLED" else "GLB",
                  summary = listOfNotNull(
                    style.replaceFirstChar { it.uppercase() },
                    if (tris > 0) "${tris / 1000}K tris" else null,
                    if (bytes > 0) "${bytes / 1024} KB" else null,
                    dimsText.takeIf { it.isNotEmpty() },
                  ).joinToString(" • "),
                  bundledAssetPath = bundled?.let { "$ASSET_PREFIX$it" },
                  fileSizeBytes = bytes,
                  triangles = tris,
                )
              )
            }
          }
        }
      }.onFailure { err ->
        com.example.diagnostics.AppErrorReporter.record(
          com.example.diagnostics.DiagnosticSeverity.ERROR,
          "Catalog",
          "Failed to load bundled 3D catalog index",
          err,
        )
      }.getOrDefault(emptyList())
      cachedItems = parsed
      return parsed
    }
  }

  fun query(context: Context, category: MintCategory, rawQuery: String): List<MintCatalogItem> {
    val all = loadAll(context)
    val q = rawQuery.trim().lowercase()
    val inCat = if (category == MintCategory.ALL) {
      all
    } else {
      all.filter { it.category.equals(category.slug, ignoreCase = true) }
    }
    val filtered = if (q.isEmpty() || q == category.defaultQuery.lowercase()) {
      inCat
    } else {
      val tokens = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
      inCat.filter { item ->
        val hay = "${item.title} ${item.category} ${item.summary}".lowercase()
        tokens.all { hay.contains(it) }
      }.ifEmpty {
        // Fall back across all 200 items when searching specific terms
        all.filter { item ->
          val hay = "${item.title} ${item.category} ${item.summary}".lowercase()
          tokens.any { hay.contains(it) }
        }
      }
    }
    // Always float embedded offline-ready GLBs to the top
    return filtered.sortedByDescending { it.isBundled }
  }

  private val unsupportedExtensions = listOf(
    "KHR_draco_mesh_compression",
    "KHR_texture_basisu",
    "EXT_meshopt_compression",
    "EXT_texture_webp",
  )

  /**
   * Checks glTF 2.0 header, chunk bounds, and ensures no Filament-unsupported extensions
   * (Draco/Meshopt/KTX2/WebP) exist inside `extensionsRequired` before passing native bytes to C++.
   */
  fun isGlbSafeForFilament(bytes: ByteArray): Boolean {
    if (bytes.size < 64 || bytes.size > 20 * 1024 * 1024) return false
    return runCatching {
      val bb = ByteBuffer.wrap(bytes, 0, 20).order(ByteOrder.LITTLE_ENDIAN)
      val magic = bb.int
      val version = bb.int
      val totalLen = bb.int.toLong() and 0xFFFFFFFFL
      val jsonLen = bb.int.toLong() and 0xFFFFFFFFL
      val jsonType = bb.int
      if (magic != 0x46546C67 || version != 2) return@runCatching false
      if (totalLen != bytes.size.toLong()) return@runCatching false
      if (jsonType != 0x4E4F534A || jsonLen < 12L || 20L + jsonLen > bytes.size.toLong()) return@runCatching false
      val jsonStr = String(bytes, 20, jsonLen.toInt(), Charsets.UTF_8)
      val reqStart = jsonStr.indexOf("\"extensionsRequired\"")
      if (reqStart >= 0) {
        val bracketStart = jsonStr.indexOf('[', reqStart)
        val bracketEnd = if (bracketStart >= 0) jsonStr.indexOf(']', bracketStart) else -1
        if (bracketStart >= 0 && bracketEnd > bracketStart) {
          val reqSlice = jsonStr.substring(bracketStart, bracketEnd + 1)
          if (unsupportedExtensions.any { reqSlice.contains(it, ignoreCase = true) }) {
            return@runCatching false
          }
        }
      }
      true
    }.getOrDefault(false)
  }
}
