package com.example.render.gltf

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Deterministic pure-Kotlin procedural PBR texture generator (albedo + tangent-space normal + ORM)
 * creating seamless tileable PNG textures embedded directly into glTF 2.0 `.glb` payloads.
 * Uses periodic value-noise fBM so zero visible tile seams occur across large LA roads and plazas.
 */
object ProceduralPbrTextures {

  data class PbrTexSet(
    val albedoPng: ByteArray,
    val normalPng: ByteArray,
    val ormPng: ByteArray, // R = AO, G = Roughness, B = Metallic
  )

  private val cache = HashMap<String, PbrTexSet>()

  fun clearCache() {
    synchronized(cache) {
      cache.clear()
    }
  }

  private fun hash2(ix: Int, iy: Int, seed: Int): Float {
    var h = (ix * 374761393 + iy * 668265263 + seed * 1442695041)
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return ((h and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat())
  }

  private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

  /** Seamlessly periodic value noise over [0, period). */
  private fun tileNoise(x: Float, y: Float, period: Int, seed: Int): Float {
    val px = ((x % period) + period) % period
    val py = ((y % period) + period) % period
    val x0 = px.toInt()
    val y0 = py.toInt()
    val x1 = (x0 + 1) % period
    val y1 = (y0 + 1) % period
    val fx = smooth(px - x0)
    val fy = smooth(py - y0)
    val v00 = hash2(x0, y0, seed)
    val v10 = hash2(x1, y0, seed)
    val v01 = hash2(x0, y1, seed)
    val v11 = hash2(x1, y1, seed)
    val a = v00 + (v10 - v00) * fx
    val b = v01 + (v11 - v01) * fx
    return a + (b - a) * fy
  }

  private fun fbmTile(u: Float, v: Float, baseFreq: Int, octaves: Int, seed: Int): Float {
    var sum = 0f
    var amp = 0.5f
    var norm = 0f
    var freq = baseFreq
    for (o in 0 until octaves) {
      sum += tileNoise(u * freq, v * freq, freq, seed + o * 31) * amp
      norm += amp
      amp *= 0.5f
      freq *= 2
    }
    return sum / norm
  }

  private fun packRgb(r: Int, g: Int, b: Int): Int {
    val cr = r.coerceIn(0, 255)
    val cg = g.coerceIn(0, 255)
    val cb = b.coerceIn(0, 255)
    return (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
  }

  private fun encodePng(pixels: IntArray, size: Int): ByteArray {
    val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    val out = ByteArrayOutputStream(size * size)
    bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
    bmp.recycle()
    return out.toByteArray()
  }

  /** Builds a tangent-space OpenGL normal map PNG from a periodic heightfield. */
  private fun buildNormalMap(height: FloatArray, size: Int, strength: Float): ByteArray {
    val px = IntArray(size * size)
    for (y in 0 until size) {
      val ym = (y - 1 + size) % size
      val yp = (y + 1) % size
      for (x in 0 until size) {
        val xm = (x - 1 + size) % size
        val xp = (x + 1) % size
        val dx = (height[y * size + xp] - height[y * size + xm]) * strength
        val dy = (height[yp * size + x] - height[ym * size + x]) * strength
        var nx = -dx
        var ny = -dy
        var nz = 1f
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        nx /= len; ny /= len; nz /= len
        px[y * size + x] = packRgb(
          ((nx * 0.5f + 0.5f) * 255f).toInt(),
          ((ny * 0.5f + 0.5f) * 255f).toInt(),
          ((nz * 0.5f + 0.5f) * 255f).toInt(),
        )
      }
    }
    return encodePng(px, size)
  }

  fun get(kind: String, rawSize: Int = 128): PbrTexSet {
    val size = rawSize.coerceIn(64, 256) // 64px for Safe Mode/emulators; 128–256px for crisp mobile tiles
    val key = "$kind@$size"
    synchronized(cache) {
      cache[key]?.let { return it }
    }

    val albedo = IntArray(size * size)
    val orm = IntArray(size * size)
    val height = FloatArray(size * size)
    var normalStrength = 2.4f

    for (y in 0 until size) {
      val v = y.toFloat() / size
      for (x in 0 until size) {
        val u = x.toFloat() / size
        val idx = y * size + x
        when (kind) {
          "asphalt" -> {
            val grit = fbmTile(u, v, 24, 3, 11)
            val patch = fbmTile(u, v, 4, 3, 29)
            val micro = hash2(x, y, 71)
            // Subtle worn tire lanes & hairline cracks
            val tireTrack = (0.5f + 0.5f * cos(u * Math.PI.toFloat() * 4f))
            val crack = kotlin.math.abs(fbmTile(u, v, 6, 3, 103) - 0.5f)
            val isCrack = if (crack < 0.012f) 0.72f else 1.0f
            val base = (44f + patch * 22f + grit * 24f + micro * 10f - tireTrack * 7f) * isCrack
            albedo[idx] = packRgb((base * 1.01f).toInt(), (base * 1.00f).toInt(), (base * 0.99f).toInt())
            val rough = (0.72f + (1f - patch) * 0.14f - tireTrack * 0.12f + grit * 0.08f).coerceIn(0.45f, 0.95f)
            val ao = if (crack < 0.012f) 170 else (235 + (grit * 20f).toInt()).coerceAtMost(255)
            orm[idx] = packRgb(ao, (rough * 255f).toInt(), 0)
            height[idx] = (grit * 0.65f + micro * 0.35f) * isCrack
            normalStrength = 3.2f
          }
          "travertine" -> {
            // Warm architectural limestone slabs with clean mortar joints
            val tilesX = 4f
            val tilesY = 2f
            val tx = (u * tilesX) % 1f
            val ty = (v * tilesY) % 1f
            val tileId = (u * tilesX).toInt() * 7 + (v * tilesY).toInt() * 19
            val seam = tx < 0.016f || ty < 0.022f || tx > 0.984f || ty > 0.978f
            val vein = fbmTile(u * 2f, v * 0.8f, 6, 3, 41 + (tileId % 5))
            val tone = (tileId % 3) * 5f - 5f
            if (seam) {
              albedo[idx] = packRgb(145, 138, 126)
              orm[idx] = packRgb(175, 228, 0)
              height[idx] = 0.15f
            } else {
              val r = 212f + vein * 22f + tone
              val g = 203f + vein * 20f + tone
              val b = 186f + vein * 18f + tone
              albedo[idx] = packRgb(r.toInt(), g.toInt(), b.toInt())
              val rough = (0.28f + vein * 0.18f).coerceIn(0.20f, 0.56f)
              orm[idx] = packRgb(246, (rough * 255f).toInt(), 0)
              height[idx] = 0.68f + vein * 0.32f
            }
            normalStrength = 2.0f
          }
          "concrete" -> {
            val f = fbmTile(u, v, 8, 4, 57)
            val m = hash2(x, y, 89)
            val seam = (u * 2f) % 1f < 0.012f || (v * 2f) % 1f < 0.012f
            val base = (162f + f * 30f + m * 8f) * if (seam) 0.72f else 1f
            albedo[idx] = packRgb((base * 1.01f).toInt(), base.toInt(), (base * 0.96f).toInt())
            val rough = (0.68f + f * 0.22f).coerceIn(0.55f, 0.94f)
            orm[idx] = packRgb(if (seam) 170 else 240, (rough * 255f).toInt(), 0)
            height[idx] = if (seam) 0.18f else 0.65f + f * 0.35f
            normalStrength = 2.6f
          }
          "stucco" -> {
            val f = fbmTile(u, v, 14, 3, 137)
            val m = hash2(x, y, 149)
            val r = 216f + f * 24f + m * 6f
            val g = 208f + f * 22f + m * 6f
            val b = 193f + f * 20f + m * 6f
            albedo[idx] = packRgb(r.toInt(), g.toInt(), b.toInt())
            orm[idx] = packRgb(245, (0.78f * 255f).toInt(), 0)
            height[idx] = f * 0.65f + m * 0.35f
            normalStrength = 2.2f
          }
          "glass_facade" -> {
            val gx = (u * 6f) % 1f
            val gy = (v * 8f) % 1f
            val mullion = gx < 0.045f || gy < 0.06f
            val interiorShade = hash2((u * 6f).toInt(), (v * 8f).toInt(), 211)
            if (mullion) {
              albedo[idx] = packRgb(54, 58, 64)
              orm[idx] = packRgb(220, 92, 185)
              height[idx] = 0.90f
            } else {
              // Subtle realistic architectural window sky-tint + faint warm interior band
              val warmLit = interiorShade > 0.72f
              val r = if (warmLit) 138 else 72 + (gy * 46f).toInt()
              val g = if (warmLit) 128 else 96 + (gy * 48f).toInt()
              val b = if (warmLit) 108 else 118 + (gy * 48f).toInt()
              albedo[idx] = packRgb(r, g, b)
              orm[idx] = packRgb(245, 22, 195) // ultra-crisp reflective architectural glazing
              height[idx] = 0.42f
            }
            normalStrength = 1.6f
          }
          "ocean" -> {
            val w1 = fbmTile(u, v, 8, 4, 307)
            val w2 = sin((u * 6f + v * 2f) * Math.PI.toFloat() * 2f) * 0.14f +
              cos((u * 2f - v * 10f) * Math.PI.toFloat() * 2f) * 0.12f
            val crest = (w1 + w2 * 0.5f).coerceIn(0f, 1f)
            val r = (18f + crest * 34f).toInt()
            val g = (68f + crest * 54f).toInt()
            val b = (94f + crest * 58f).toInt()
            albedo[idx] = packRgb(r, g, b)
            orm[idx] = packRgb(255, ((0.06f + crest * 0.08f) * 255f).toInt(), 210)
            height[idx] = crest
            normalStrength = 3.8f
          }
          "sand" -> {
            val ripple = 0.5f + 0.5f * sin((v * 14f + fbmTile(u, v, 4, 2, 419) * 1.6f) * Math.PI.toFloat() * 2f)
            val grain = hash2(x, y, 421)
            val r = 204f + ripple * 16f + grain * 12f
            val g = 182f + ripple * 14f + grain * 10f
            val b = 144f + ripple * 12f + grain * 8f
            albedo[idx] = packRgb(r.toInt(), g.toInt(), b.toInt())
            orm[idx] = packRgb(245, 224, 0)
            height[idx] = ripple * 0.7f + grain * 0.3f
            normalStrength = 2.0f
          }
          "grass" -> {
            // Natural California coastal olive-sage turf
            val macro = fbmTile(u, v, 6, 3, 509)
            val fine = hash2(x, y, 521)
            val r = 74f + macro * 42f + fine * 14f
            val g = 96f + macro * 38f + fine * 14f
            val b = 52f + macro * 22f + fine * 10f
            albedo[idx] = packRgb(r.toInt(), g.toInt(), b.toInt())
            orm[idx] = packRgb((215 + macro * 35f).toInt(), 226, 0)
            height[idx] = macro * 0.6f + fine * 0.4f
            normalStrength = 2.9f
          }
          "cliff" -> {
            val strata = sin((v * 12f + fbmTile(u, v, 4, 3, 601) * 2.2f) * Math.PI.toFloat() * 2f) * 0.5f + 0.5f
            val rock = fbmTile(u, v, 10, 4, 613)
            val r = 136f + strata * 26f + rock * 22f
            val g = 118f + strata * 20f + rock * 18f
            val b = 96f + strata * 16f + rock * 14f
            albedo[idx] = packRgb(r.toInt(), g.toInt(), b.toInt())
            orm[idx] = packRgb((195 + rock * 55f).toInt(), 234, 0)
            height[idx] = strata * 0.45f + rock * 0.55f
            normalStrength = 3.8f
          }
          "oak" -> {
            val grain = sin((u * 18f + fbmTile(u, v, 4, 2, 701) * 1.4f) * Math.PI.toFloat() * 2f) * 0.5f + 0.5f
            val plank = (u * 8f) % 1f < 0.04f
            val mult = if (plank) 0.68f else 1f
            albedo[idx] = packRgb(
              ((142f + grain * 36f) * mult).toInt(),
              ((102f + grain * 28f) * mult).toInt(),
              ((68f + grain * 18f) * mult).toInt(),
            )
            orm[idx] = packRgb(if (plank) 170 else 245, 165, 0)
            height[idx] = if (plank) 0.15f else 0.6f + grain * 0.4f
            normalStrength = 2.2f
          }
          else -> { // roof_tile / generic warm slate
            val f = fbmTile(u, v, 10, 3, 809)
            val c = (118f + f * 30f).toInt()
            albedo[idx] = packRgb(c, (c * 0.96f).toInt(), (c * 0.92f).toInt())
            orm[idx] = packRgb(235, 210, 0)
            height[idx] = f
          }
        }
      }
    }

    val tex = PbrTexSet(
      albedoPng = encodePng(albedo, size),
      normalPng = buildNormalMap(height, size, normalStrength),
      ormPng = encodePng(orm, size),
    )
    synchronized(cache) {
      cache[key] = tex
    }
    return tex
  }
}
