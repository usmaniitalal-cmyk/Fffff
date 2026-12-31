package com.example.render

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.google.android.filament.View

/**
 * Mobile-safe hardware-aware quality tier manager with 5 manual presets + automatic detection.
 * Deliberately avoids unstable Android OpenGL ES combinations (e.g., TAA + MSAA + SSR + 4K shadows)
 * that trigger native Filament SIGABRT or GPU OOM crashes on real phones.
 */
enum class GraphicsPreset(
  val id: String,
  val label: String,
  val shadowMapSize: Int,
  val shadowCascades: Int,
  val contactShadows: Boolean,
  val useTaa: Boolean,
  val useMsaa: Boolean,
  val aoEnabled: Boolean,
  val aoQuality: View.QualityLevel,
  val ssrEnabled: Boolean,
  val dofEnabled: Boolean,
  val bloomQuality: View.QualityLevel,
  val anisotropy: Float,
  val textureSize: Int,
  val maxRainDrops: Int,
  val dynamicResEnabled: Boolean,
  val dynamicResMinScale: Float,
  val dynamicResMaxScale: Float,
  val drawDistance: Double,
  val maxHeroSceneryGlbs: Int,
) {
  LOW(
    id = "LOW",
    label = "Low",
    shadowMapSize = 1024,
    shadowCascades = 1,
    contactShadows = false,
    useTaa = false,
    useMsaa = false,
    aoEnabled = false,
    aoQuality = View.QualityLevel.LOW,
    ssrEnabled = false,
    dofEnabled = false,
    bloomQuality = View.QualityLevel.LOW,
    anisotropy = 4f,
    textureSize = 128,
    maxRainDrops = 60,
    dynamicResEnabled = true,
    dynamicResMinScale = 0.72f,
    dynamicResMaxScale = 0.88f,
    drawDistance = 240.0,
    maxHeroSceneryGlbs = 1,
  ),
  MEDIUM(
    id = "MEDIUM",
    label = "Medium",
    shadowMapSize = 1024,
    shadowCascades = 2,
    contactShadows = false,
    useTaa = false,
    useMsaa = false,
    aoEnabled = false,
    aoQuality = View.QualityLevel.LOW,
    ssrEnabled = false,
    dofEnabled = false,
    bloomQuality = View.QualityLevel.LOW,
    anisotropy = 8f,
    textureSize = 128,
    maxRainDrops = 110,
    dynamicResEnabled = true,
    dynamicResMinScale = 0.82f,
    dynamicResMaxScale = 1.0f,
    drawDistance = 320.0,
    maxHeroSceneryGlbs = 2,
  ),
  HIGH(
    id = "HIGH",
    label = "High",
    shadowMapSize = 1024,
    shadowCascades = 2,
    contactShadows = false,
    useTaa = false,
    useMsaa = false,
    aoEnabled = true,
    aoQuality = View.QualityLevel.LOW,
    ssrEnabled = false,
    dofEnabled = false,
    bloomQuality = View.QualityLevel.MEDIUM,
    anisotropy = 8f,
    textureSize = 256,
    maxRainDrops = 180,
    dynamicResEnabled = false,
    dynamicResMinScale = 0.90f,
    dynamicResMaxScale = 1.0f,
    drawDistance = 380.0,
    maxHeroSceneryGlbs = 2,
  ),
  ULTRA(
    id = "ULTRA",
    label = "Ultra",
    shadowMapSize = 2048,
    shadowCascades = 3,
    contactShadows = false,
    useTaa = true,
    useMsaa = false, // Never combine TAA + MSAA on mobile GLES
    aoEnabled = true,
    aoQuality = View.QualityLevel.MEDIUM,
    ssrEnabled = false, // Disabled on mobile GLES to prevent driver crashes
    dofEnabled = false,
    bloomQuality = View.QualityLevel.HIGH,
    anisotropy = 16f,
    textureSize = 256,
    maxRainDrops = 240,
    dynamicResEnabled = false,
    dynamicResMinScale = 1.0f,
    dynamicResMaxScale = 1.0f,
    drawDistance = 440.0,
    maxHeroSceneryGlbs = 3,
  ),
  CINEMATIC(
    id = "CINEMATIC",
    label = "Cinematic",
    shadowMapSize = 2048,
    shadowCascades = 3,
    contactShadows = false,
    useTaa = true,
    useMsaa = false, // Never combine TAA + MSAA on mobile GLES
    aoEnabled = true,
    aoQuality = View.QualityLevel.MEDIUM,
    ssrEnabled = false,
    dofEnabled = true,
    bloomQuality = View.QualityLevel.HIGH,
    anisotropy = 16f,
    textureSize = 256,
    maxRainDrops = 300,
    dynamicResEnabled = false,
    dynamicResMinScale = 1.0f,
    dynamicResMaxScale = 1.0f,
    drawDistance = 480.0,
    maxHeroSceneryGlbs = 3,
  );

  companion object {
    fun fromId(id: String?): GraphicsPreset? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
  }
}

object GraphicsQualityManager {
  fun isEmulator(): Boolean {
    val hw = Build.HARDWARE.lowercase()
    val fp = Build.FINGERPRINT.lowercase()
    val model = Build.MODEL.lowercase()
    val product = Build.PRODUCT.lowercase()
    val brand = Build.BRAND.lowercase()
    val device = Build.DEVICE.lowercase()
    val mfr = Build.MANUFACTURER.lowercase()
    return hw.contains("goldfish") ||
      hw.contains("ranchu") ||
      hw.contains("cutf") ||
      hw.contains("cuttlefish") ||
      hw.contains("vsoc") ||
      hw.contains("vbox") ||
      fp.contains("generic") ||
      fp.contains("emulator") ||
      fp.contains("cuttlefish") ||
      fp.contains("aosp_cf_") ||
      model.contains("emulator") ||
      model.contains("sdk_gphone") ||
      model.contains("android sdk") ||
      model.contains("cuttlefish") ||
      product.contains("sdk_") ||
      product.contains("aosp_cf_") ||
      product.contains("emu64") ||
      product.contains("vbox") ||
      device.contains("emu") ||
      device.contains("vsoc") ||
      brand.startsWith("generic") ||
      mfr.contains("genymotion") ||
      mfr.contains("unknown")
  }

  fun detectDevicePreset(context: Context): GraphicsPreset {
    if (isEmulator()) return GraphicsPreset.LOW
    val totalRamGb = runCatching {
      val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      val memInfo = ActivityManager.MemoryInfo()
      am?.getMemoryInfo(memInfo)
      memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
    }.getOrDefault(4.0)
    val cores = runCatching { Runtime.getRuntime().availableProcessors() }.getOrDefault(4)

    // Conservative auto-selection for rock-solid mobile launch stability
    return when {
      totalRamGb >= 8.0 && cores >= 8 -> GraphicsPreset.HIGH
      totalRamGb >= 4.0 -> GraphicsPreset.MEDIUM
      else -> GraphicsPreset.LOW
    }
  }

  fun resolvePreset(context: Context, savedPresetId: String?): GraphicsPreset {
    if (savedPresetId.isNullOrBlank() || savedPresetId.equals("AUTO", ignoreCase = true)) {
      return detectDevicePreset(context)
    }
    return GraphicsPreset.fromId(savedPresetId) ?: detectDevicePreset(context)
  }

  fun safeShadowMapSize(preset: GraphicsPreset, emulator: Boolean): Int {
    return if (emulator) preset.shadowMapSize.coerceAtMost(512) else preset.shadowMapSize.coerceAtMost(2048)
  }
}
