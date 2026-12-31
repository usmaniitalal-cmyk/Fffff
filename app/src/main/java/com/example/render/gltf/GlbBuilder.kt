package com.example.render.gltf

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class PbrMat(
  val name: String,
  val r: Float,
  val g: Float,
  val b: Float,
  val a: Float = 1f,
  val metallic: Float = 0f,
  val roughness: Float = 0.5f,
  val emissiveR: Float = 0f,
  val emissiveG: Float = 0f,
  val emissiveB: Float = 0f,
  val doubleSided: Boolean = false,
  val blend: Boolean = false,
  val clearcoat: Float = 0f,
  val clearcoatRoughness: Float = 0.08f,
  val unlit: Boolean = false,
  val baseColorTex: Int? = null,
  val normalTex: Int? = null,
  val ormTex: Int? = null,
  val normalScale: Float = 1.0f,
  val aoStrength: Float = 0.85f,
) {
  companion object {
    fun fromHex(
      name: String,
      hex: Long,
      metallic: Float = 0f,
      roughness: Float = 0.5f,
      alpha: Float = 1f,
      emissiveBoost: Float = 0f,
      doubleSided: Boolean = false,
      clearcoat: Float = 0f,
      unlit: Boolean = false,
    ): PbrMat {
      val srgbR = ((hex shr 16) and 0xFF) / 255f
      val srgbG = ((hex shr 8) and 0xFF) / 255f
      val srgbB = (hex and 0xFF) / 255f
      // Convert sRGB to linear for glTF 2.0 physically accurate PBR lighting
      fun toLin(c: Float): Float = if (c <= 0.04045f) c / 12.92f else Math.pow((c + 0.055) / 1.055, 2.4).toFloat()
      val lr = toLin(srgbR)
      val lg = toLin(srgbG)
      val lb = toLin(srgbB)
      return PbrMat(
        name = name,
        r = lr, g = lg, b = lb, a = alpha,
        metallic = metallic,
        roughness = roughness,
        emissiveR = lr * emissiveBoost,
        emissiveG = lg * emissiveBoost,
        emissiveB = lb * emissiveBoost,
        doubleSided = doubleSided,
        blend = alpha < 0.99f,
        clearcoat = clearcoat,
        unlit = unlit,
      )
    }
  }
}

/**
 * Spec-compliant pure-Kotlin glTF 2.0 binary (.glb) builder with multi-material PBR support,
 * clearcoat car paint extension, named node hierarchy, and smooth/flat outward-wound primitives.
 * Produces real .glb byte buffers loaded directly by Google Filament's gltfio AssetLoader.
 */
class GlbBuilder {
  private val materials = mutableListOf<PbrMat>()
  private val images = mutableListOf<ByteArray>()
  private val textures = mutableListOf<Pair<Int, Boolean>>() // imageIdx to repeat
  private val meshes = mutableListOf<MeshDef>()
  private val nodes = mutableListOf<NodeDef>()
  private var usesClearcoat = false
  private var usesUnlit = false

  class PrimDef(
    val matIndex: Int,
    val positions: MutableList<Float> = mutableListOf(),
    val normals: MutableList<Float> = mutableListOf(),
    val uvs: MutableList<Float> = mutableListOf(),
    val colors: MutableList<Float>? = null,
    val indices: MutableList<Int> = mutableListOf(),
  )

  class MeshDef(val name: String, val primitives: MutableList<PrimDef> = mutableListOf())

  class NodeDef(
    val name: String,
    val meshIndex: Int? = null,
    var tx: Float = 0f,
    var ty: Float = 0f,
    var tz: Float = 0f,
    var rx: Float = 0f,
    var ry: Float = 0f,
    var rz: Float = 0f,
    var sx: Float = 1f,
    var sy: Float = 1f,
    var sz: Float = 1f,
    val children: MutableList<Int> = mutableListOf(),
  )

  fun addPngTexture(pngBytes: ByteArray, repeat: Boolean = true): Int {
    val imgIdx = images.size
    images.add(pngBytes)
    val texIdx = textures.size
    textures.add(imgIdx to repeat)
    return texIdx
  }

  fun addTexturedMaterial(
    name: String,
    texSet: ProceduralPbrTextures.PbrTexSet,
    metallicFactor: Float = 0.0f,
    roughnessFactor: Float = 1.0f,
    tintR: Float = 1f,
    tintG: Float = 1f,
    tintB: Float = 1f,
    normalScale: Float = 1.0f,
    clearcoat: Float = 0f,
    clearcoatRoughness: Float = 0.08f,
    aoStrength: Float = 0.9f,
    doubleSided: Boolean = false,
  ): Int {
    val baseTex = addPngTexture(texSet.albedoPng)
    val nrmTex = addPngTexture(texSet.normalPng)
    val ormTex = addPngTexture(texSet.ormPng)
    return addMaterial(
      PbrMat(
        name = name,
        r = tintR, g = tintG, b = tintB, a = 1f,
        metallic = metallicFactor,
        roughness = roughnessFactor,
        doubleSided = doubleSided,
        clearcoat = clearcoat,
        clearcoatRoughness = clearcoatRoughness,
        baseColorTex = baseTex,
        normalTex = nrmTex,
        ormTex = ormTex,
        normalScale = normalScale,
        aoStrength = aoStrength,
      )
    )
  }

  fun addMaterial(mat: PbrMat): Int {
    if (mat.clearcoat > 0.01f) usesClearcoat = true
    if (mat.unlit) usesUnlit = true
    materials.add(mat)
    return materials.lastIndex
  }

  class MeshBuilder internal constructor(private val mesh: MeshDef) {
    private fun prim(matIndex: Int, useVertexColor: Boolean = false): PrimDef {
      val existing = mesh.primitives.firstOrNull { it.matIndex == matIndex && (it.colors != null) == useVertexColor }
      if (existing != null) return existing
      val p = PrimDef(matIndex, colors = if (useVertexColor) mutableListOf() else null)
      mesh.primitives.add(p)
      return p
    }

    fun addBox(
      matIndex: Int,
      cx: Float, cy: Float, cz: Float,
      sx: Float, sy: Float, sz: Float,
      uvMeters: Float = 6.0f,
    ) {
      val hx = sx * 0.5f
      val hy = sy * 0.5f
      val hz = sz * 0.5f
      val p = prim(matIndex)
      val invUv = 1f / uvMeters.coerceAtLeast(0.5f)
      fun face(
        nx: Float, ny: Float, nz: Float,
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        uLen: Float, vLen: Float,
      ) {
        val base = p.positions.size / 3
        p.positions.addAll(listOf(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3))
        repeat(4) { p.normals.addAll(listOf(nx, ny, nz)) }
        val uMax = uLen * invUv
        val vMax = vLen * invUv
        p.uvs.addAll(listOf(0f, 0f, uMax, 0f, uMax, vMax, 0f, vMax))
        p.indices.addAll(listOf(base, base + 1, base + 2, base, base + 2, base + 3))
      }
      // +Z front
      face(0f, 0f, 1f, cx - hx, cy - hy, cz + hz, cx + hx, cy - hy, cz + hz, cx + hx, cy + hy, cz + hz, cx - hx, cy + hy, cz + hz, sx, sy)
      // -Z back
      face(0f, 0f, -1f, cx + hx, cy - hy, cz - hz, cx - hx, cy - hy, cz - hz, cx - hx, cy + hy, cz - hz, cx + hx, cy + hy, cz - hz, sx, sy)
      // +X right
      face(1f, 0f, 0f, cx + hx, cy - hy, cz + hz, cx + hx, cy - hy, cz - hz, cx + hx, cy + hy, cz - hz, cx + hx, cy + hy, cz + hz, sz, sy)
      // -X left
      face(-1f, 0f, 0f, cx - hx, cy - hy, cz - hz, cx - hx, cy - hy, cz + hz, cx - hx, cy + hy, cz + hz, cx - hx, cy + hy, cz - hz, sz, sy)
      // +Y top
      face(0f, 1f, 0f, cx - hx, cy + hy, cz + hz, cx + hx, cy + hy, cz + hz, cx + hx, cy + hy, cz - hz, cx - hx, cy + hy, cz - hz, sx, sz)
      // -Y bottom
      face(0f, -1f, 0f, cx - hx, cy - hy, cz - hz, cx + hx, cy - hy, cz - hz, cx + hx, cy - hy, cz + hz, cx - hx, cy - hy, cz + hz, sx, sz)
    }

    /** Adds a rotated quad with explicit 4 vertices in CCW order and auto-computed normal + UV. */
    fun addQuad(
      matIndex: Int,
      x0: Float, y0: Float, z0: Float,
      x1: Float, y1: Float, z1: Float,
      x2: Float, y2: Float, z2: Float,
      x3: Float, y3: Float, z3: Float,
    ) {
      val ux = x1 - x0; val uy = y1 - y0; val uz = z1 - z0
      val vx = x3 - x0; val vy = y3 - y0; val vz = z3 - z0
      var nx = uy * vz - uz * vy
      var ny = uz * vx - ux * vz
      var nz = ux * vy - uy * vx
      val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
      nx /= len; ny /= len; nz /= len
      val p = prim(matIndex)
      val base = p.positions.size / 3
      p.positions.addAll(listOf(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3))
      repeat(4) { p.normals.addAll(listOf(nx, ny, nz)) }
      p.uvs.addAll(listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f))
      p.indices.addAll(listOf(base, base + 1, base + 2, base, base + 2, base + 3))
    }

    fun addCylinder(
      matIndex: Int,
      cx: Float, cy: Float, cz: Float,
      rTop: Float, rBot: Float,
      height: Float,
      segments: Int = 18,
      axis: Char = 'Y', // 'Y' vertical, 'X' wheel axle
      capTop: Boolean = true,
      capBot: Boolean = true,
    ) {
      val p = prim(matIndex)
      val hh = height * 0.5f

      fun mapPt(px: Float, py: Float, pz: Float): Triple<Float, Float, Float> = when (axis) {
        'X' -> Triple(cx + py, cy + px, cz + pz)
        'Z' -> Triple(cx + px, cy + pz, cz + py)
        else -> Triple(cx + px, cy + py, cz + pz)
      }

      fun mapNrm(nx: Float, ny: Float, nz: Float): Triple<Float, Float, Float> = when (axis) {
        'X' -> Triple(ny, nx, nz)
        'Z' -> Triple(nx, nz, ny)
        else -> Triple(nx, ny, nz)
      }

      val slope = (rBot - rTop) / height.coerceAtLeast(1e-4f)
      val base = p.positions.size / 3
      for (i in 0..segments) {
        val a = (i.toFloat() / segments) * (2.0 * PI).toFloat()
        val ca = cos(a)
        val sa = sin(a)
        val nLen = sqrt(ca * ca + slope * slope + sa * sa).coerceAtLeast(1e-5f)
        val (nx, ny, nz) = mapNrm(ca / nLen, slope / nLen, sa / nLen)
        val (tx, ty, tz) = mapPt(ca * rTop, hh, sa * rTop)
        val (bx, by, bz) = mapPt(ca * rBot, -hh, sa * rBot)
        p.positions.addAll(listOf(bx, by, bz, tx, ty, tz))
        p.normals.addAll(listOf(nx, ny, nz, nx, ny, nz))
      }
      for (i in 0 until segments) {
        val i0 = base + i * 2
        val i1 = i0 + 1
        val i2 = i0 + 2
        val i3 = i0 + 3
        if (axis == 'X') {
          p.indices.addAll(listOf(i0, i1, i3, i0, i3, i2))
        } else {
          p.indices.addAll(listOf(i0, i3, i1, i0, i2, i3))
        }
      }

      if (capTop && rTop > 0.001f) {
        val cIdx = p.positions.size / 3
        val (tcx, tcy, tcz) = mapPt(0f, hh, 0f)
        val (tnx, tny, tnz) = mapNrm(0f, 1f, 0f)
        p.positions.addAll(listOf(tcx, tcy, tcz))
        p.normals.addAll(listOf(tnx, tny, tnz))
        for (i in 0..segments) {
          val a = (i.toFloat() / segments) * (2.0 * PI).toFloat()
          val (px, py, pz) = mapPt(cos(a) * rTop, hh, sin(a) * rTop)
          p.positions.addAll(listOf(px, py, pz))
          p.normals.addAll(listOf(tnx, tny, tnz))
        }
        for (i in 0 until segments) {
          if (axis == 'X') p.indices.addAll(listOf(cIdx, cIdx + 1 + i, cIdx + 2 + i))
          else p.indices.addAll(listOf(cIdx, cIdx + 2 + i, cIdx + 1 + i))
        }
      }
      if (capBot && rBot > 0.001f) {
        val cIdx = p.positions.size / 3
        val (bcx, bcy, bcz) = mapPt(0f, -hh, 0f)
        val (bnx, bny, bnz) = mapNrm(0f, -1f, 0f)
        p.positions.addAll(listOf(bcx, bcy, bcz))
        p.normals.addAll(listOf(bnx, bny, bnz))
        for (i in 0..segments) {
          val a = (i.toFloat() / segments) * (2.0 * PI).toFloat()
          val (px, py, pz) = mapPt(cos(a) * rBot, -hh, sin(a) * rBot)
          p.positions.addAll(listOf(px, py, pz))
          p.normals.addAll(listOf(bnx, bny, bnz))
        }
        for (i in 0 until segments) {
          if (axis == 'X') p.indices.addAll(listOf(cIdx, cIdx + 2 + i, cIdx + 1 + i))
          else p.indices.addAll(listOf(cIdx, cIdx + 1 + i, cIdx + 2 + i))
        }
      }
    }

    fun addSphere(
      matIndex: Int,
      cx: Float, cy: Float, cz: Float,
      rx: Float, ry: Float, rz: Float,
      rings: Int = 10,
      sectors: Int = 16,
    ) {
      val p = prim(matIndex)
      val base = p.positions.size / 3
      for (r in 0..rings) {
        val v = r.toFloat() / rings
        val phi = v * PI.toFloat()
        val sp = sin(phi)
        val cp = cos(phi)
        for (s in 0..sectors) {
          val u = s.toFloat() / sectors
          val theta = u * (2.0 * PI).toFloat()
          val st = sin(theta)
          val ct = cos(theta)
          val nx = sp * ct
          val ny = cp
          val nz = sp * st
          p.positions.addAll(listOf(cx + nx * rx, cy + ny * ry, cz + nz * rz))
          val len = sqrt((nx / rx) * (nx / rx) + (ny / ry) * (ny / ry) + (nz / rz) * (nz / rz)).coerceAtLeast(1e-5f)
          p.normals.addAll(listOf((nx / rx) / len, (ny / ry) / len, (nz / rz) / len))
        }
      }
      val stride = sectors + 1
      for (r in 0 until rings) {
        for (s in 0 until sectors) {
          val a = base + r * stride + s
          val b = a + stride
          p.indices.addAll(listOf(a, b, a + 1, b, b + 1, a + 1))
        }
      }
    }

    /**
     * Lofts a symmetrical automotive-style profile along Z from stations.
     * Each station defines (z, bottomY, topY, halfWidthBottom, halfWidthTop).
     */
    fun addLoftedBody(
      matIndex: Int,
      stations: List<FloatArray>, // [z, yBot, yTop, wBot, wTop]
    ) {
      if (stations.size < 2) return
      // Build closed 4-sided cross section panels with sharp creased normals for crisp car reflections
      for (i in 0 until stations.size - 1) {
        val a = stations[i]
        val b = stations[i + 1]
        val az = a[0]; val ayB = a[1]; val ayT = a[2]; val awB = a[3]; val awT = a[4]
        val bz = b[0]; val byB = b[1]; val byT = b[2]; val bwB = b[3]; val bwT = b[4]
        // Top hood/roof/deck panel
        addQuad(matIndex, -awT, ayT, az, awT, ayT, az, bwT, byT, bz, -bwT, byT, bz)
        // Right side flank
        addQuad(matIndex, awB, ayB, az, bwB, byB, bz, bwT, byT, bz, awT, ayT, az)
        // Left side flank
        addQuad(matIndex, -bwB, byB, bz, -awB, ayB, az, -awT, ayT, az, -bwT, byT, bz)
        // Bottom pan
        addQuad(matIndex, -bwB, byB, bz, bwB, byB, bz, awB, ayB, az, -awB, ayB, az)
      }
      // Front cap (last station, facing +Z)
      val f = stations.last()
      addQuad(matIndex, -f[3], f[1], f[0], f[3], f[1], f[0], f[4], f[2], f[0], -f[4], f[2], f[0])
      // Rear cap (first station, facing -Z)
      val k = stations.first()
      addQuad(matIndex, k[3], k[1], k[0], -k[3], k[1], k[0], -k[4], k[2], k[0], k[4], k[2], k[0])
    }

    /**
     * Inverted sky dome using vertex colors to paint a rich golden-hour coastal gradient sky
     * with glowing horizon amber, rose transition, deep twilight zenith, and low sun halo.
     */
    fun addGoldenHourSkyDome(matIndex: Int, radius: Float = 240f) {
      val p = prim(matIndex, useVertexColor = true)
      val rings = 18
      val sectors = 36
      val base = p.positions.size / 3
      // Sun direction roughly West-Southwest low over the Pacific ocean horizon
      val sunX = -0.62f; val sunY = 0.14f; val sunZ = 0.77f

      for (r in 0..rings) {
        val v = r.toFloat() / rings
        val phi = v * (PI.toFloat() * 0.62f) // down slightly past horizon
        val y = cos(phi)
        val ringR = sin(phi)
        for (s in 0..sectors) {
          val theta = (s.toFloat() / sectors) * (2.0 * PI).toFloat()
          val x = ringR * cos(theta)
          val z = ringR * sin(theta)
          p.positions.addAll(listOf(x * radius, y * radius, z * radius))
          // Inward normal for unlit/emissive sky
          p.normals.addAll(listOf(-x, -y, -z))

          val elev = y.coerceIn(0f, 1f)
          // Natural California Los Angeles coastal daylight sky: crisp cerulean zenith -> pale marine horizon + subtle clouds
          val tMid = (1f - elev)
          val tHor = (1f - elev).let { it * it * it }
          var cr = 0.20f + tMid * 0.34f + tHor * 0.42f
          var cg = 0.44f + tMid * 0.30f + tHor * 0.22f
          var cb = 0.80f + tMid * 0.14f + tHor * 0.04f

          // Soft high-altitude cirrus cloud wisps
          val wisp = (sin(x * 7.5f + z * 4.2f) * 0.5f + 0.5f) *
            (cos(z * 6.0f - x * 3.5f) * 0.5f + 0.5f) *
            (elev * (1f - elev) * 4f).coerceIn(0f, 1f)
          cr += wisp * 0.14f
          cg += wisp * 0.12f
          cb += wisp * 0.08f

          // Warm golden-white coastal sun scattering halo
          val sunDot = (x * sunX + y * sunY + z * sunZ).coerceIn(0f, 1f)
          val halo = Math.pow(sunDot.toDouble(), 12.0).toFloat()
          val disk = Math.pow(sunDot.toDouble(), 240.0).toFloat()
          cr += halo * 0.52f + disk * 1.4f
          cg += halo * 0.38f + disk * 1.25f
          cb += halo * 0.18f + disk * 0.95f

          p.colors?.addAll(listOf(cr.coerceIn(0f, 1f), cg.coerceIn(0f, 1f), cb.coerceIn(0f, 1f)))
        }
      }
      val stride = sectors + 1
      for (r in 0 until rings) {
        for (s in 0 until sectors) {
          val a = base + r * stride + s
          val b = a + stride
          // Inside winding order
          p.indices.addAll(listOf(a, a + 1, b, b, a + 1, b + 1))
        }
      }
    }

    /** Creates an arched curved palm frond blade radiating along +Z from origin. */
    fun addPalmFrond(matIndex: Int, length: Float, width: Float, droop: Float, segments: Int = 5) {
      for (i in 0 until segments) {
        val t0 = i.toFloat() / segments
        val t1 = (i + 1).toFloat() / segments
        val z0 = t0 * length
        val z1 = t1 * length
        val y0 = sin(t0 * PI.toFloat() * 0.65f) * length * 0.18f - t0 * t0 * droop
        val y1 = sin(t1 * PI.toFloat() * 0.65f) * length * 0.18f - t1 * t1 * droop
        val w0 = width * (1f - t0 * 0.72f) * (0.4f + t0 * 0.9f).coerceAtMost(1f)
        val w1 = width * (1f - t1 * 0.88f)
        addQuad(matIndex, -w0 * 0.5f, y0, z0, w0 * 0.5f, y0, z0, w1 * 0.5f, y1, z1, -w1 * 0.5f, y1, z1)
      }
    }

    /** Creates a ring/disc segment on XZ plane (e.g. turntable or rounded curb). */
    fun addArcStrip(
      matIndex: Int,
      cx: Float, cy: Float, cz: Float,
      innerR: Float, outerR: Float,
      startAngle: Float, endAngle: Float,
      segments: Int = 20,
    ) {
      for (i in 0 until segments) {
        val a0 = startAngle + (endAngle - startAngle) * (i.toFloat() / segments)
        val a1 = startAngle + (endAngle - startAngle) * ((i + 1).toFloat() / segments)
        val c0 = cos(a0); val s0 = sin(a0)
        val c1 = cos(a1); val s1 = sin(a1)
        addQuad(
          matIndex,
          cx + c0 * innerR, cy, cz + s0 * innerR,
          cx + c0 * outerR, cy, cz + s0 * outerR,
          cx + c1 * outerR, cy, cz + s1 * outerR,
          cx + c1 * innerR, cy, cz + s1 * innerR,
        )
      }
    }
  }

  fun addMesh(name: String, block: MeshBuilder.() -> Unit): Int {
    val def = MeshDef(name)
    MeshBuilder(def).block()
    meshes.add(def)
    return meshes.lastIndex
  }

  fun addNode(
    name: String,
    meshIndex: Int? = null,
    tx: Float = 0f, ty: Float = 0f, tz: Float = 0f,
    rx: Float = 0f, ry: Float = 0f, rz: Float = 0f,
    sx: Float = 1f, sy: Float = 1f, sz: Float = 1f,
    parentIndex: Int? = null,
  ): Int {
    val def = NodeDef(name, meshIndex, tx, ty, tz, rx, ry, rz, sx, sy, sz)
    val idx = nodes.size
    nodes.add(def)
    if (parentIndex != null) {
      nodes[parentIndex].children.add(idx)
    }
    return idx
  }

  fun buildGlb(): ByteBuffer {
    val binStream = ByteArrayOutputStream()
    val bufferViews = JSONArray()
    val accessors = JSONArray()

    fun align4() {
      val rem = binStream.size() % 4
      if (rem != 0) repeat(4 - rem) { binStream.write(0) }
    }

    fun pushFloatVec(data: List<Float>, comps: Int, typeStr: String, target: Int, computeBounds: Boolean): Int {
      align4()
      val offset = binStream.size()
      val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
      data.forEach { bb.putFloat(it) }
      binStream.write(bb.array())
      val viewIdx = bufferViews.length()
      bufferViews.put(
        JSONObject()
          .put("buffer", 0)
          .put("byteOffset", offset)
          .put("byteLength", data.size * 4)
          .put("target", target)
      )
      val count = data.size / comps
      val acc = JSONObject()
        .put("bufferView", viewIdx)
        .put("componentType", 5126) // FLOAT
        .put("count", count)
        .put("type", typeStr)
      if (computeBounds && count > 0) {
        val mins = FloatArray(comps) { Float.POSITIVE_INFINITY }
        val maxs = FloatArray(comps) { Float.NEGATIVE_INFINITY }
        for (i in 0 until count) {
          for (c in 0 until comps) {
            val v = data[i * comps + c]
            if (v < mins[c]) mins[c] = v
            if (v > maxs[c]) maxs[c] = v
          }
        }
        acc.put("min", JSONArray(mins.toList()))
        acc.put("max", JSONArray(maxs.toList()))
      }
      val accIdx = accessors.length()
      accessors.put(acc)
      return accIdx
    }

    fun pushIndices(data: List<Int>): Int {
      align4()
      val offset = binStream.size()
      val bb = ByteBuffer.allocate(data.size * 4).order(ByteOrder.LITTLE_ENDIAN)
      data.forEach { bb.putInt(it) }
      binStream.write(bb.array())
      val viewIdx = bufferViews.length()
      bufferViews.put(
        JSONObject()
          .put("buffer", 0)
          .put("byteOffset", offset)
          .put("byteLength", data.size * 4)
          .put("target", 34963) // ELEMENT_ARRAY_BUFFER
      )
      val accIdx = accessors.length()
      accessors.put(
        JSONObject()
          .put("bufferView", viewIdx)
          .put("componentType", 5125) // UNSIGNED_INT
          .put("count", data.size)
          .put("type", "SCALAR")
      )
      return accIdx
    }

    val imagesJson = JSONArray()
    images.forEach { pngBytes ->
      align4()
      val offset = binStream.size()
      binStream.write(pngBytes)
      val viewIdx = bufferViews.length()
      bufferViews.put(
        JSONObject()
          .put("buffer", 0)
          .put("byteOffset", offset)
          .put("byteLength", pngBytes.size)
      )
      imagesJson.put(
        JSONObject()
          .put("bufferView", viewIdx)
          .put("mimeType", "image/png")
      )
    }

    val samplersJson = JSONArray()
      .put(
        JSONObject()
          .put("magFilter", 9729) // LINEAR
          .put("minFilter", 9987) // LINEAR_MIPMAP_LINEAR
          .put("wrapS", 10497)    // REPEAT
          .put("wrapT", 10497)
      )
      .put(
        JSONObject()
          .put("magFilter", 9729)
          .put("minFilter", 9987)
          .put("wrapS", 33071)    // CLAMP_TO_EDGE
          .put("wrapT", 33071)
      )

    val texturesJson = JSONArray()
    textures.forEach { (imgIdx, repeat) ->
      texturesJson.put(
        JSONObject()
          .put("source", imgIdx)
          .put("sampler", if (repeat) 0 else 1)
      )
    }

    val materialsJson = JSONArray()
    materials.forEach { m ->
      val pbr = JSONObject()
        .put("baseColorFactor", JSONArray(listOf(m.r, m.g, m.b, m.a)))
        .put("metallicFactor", m.metallic)
        .put("roughnessFactor", m.roughness)
      m.baseColorTex?.let {
        pbr.put("baseColorTexture", JSONObject().put("index", it))
      }
      m.ormTex?.let {
        pbr.put("metallicRoughnessTexture", JSONObject().put("index", it))
      }
      val obj = JSONObject()
        .put("name", m.name)
        .put("pbrMetallicRoughness", pbr)
        .put("doubleSided", m.doubleSided)
      m.normalTex?.let {
        obj.put("normalTexture", JSONObject().put("index", it).put("scale", m.normalScale))
      }
      m.ormTex?.let {
        obj.put("occlusionTexture", JSONObject().put("index", it).put("strength", m.aoStrength))
      }
      if (m.emissiveR > 0f || m.emissiveG > 0f || m.emissiveB > 0f) {
        obj.put("emissiveFactor", JSONArray(listOf(m.emissiveR, m.emissiveG, m.emissiveB)))
      }
      if (m.blend) {
        obj.put("alphaMode", "BLEND")
      }
      val ext = JSONObject()
      if (m.clearcoat > 0.01f) {
        ext.put(
          "KHR_materials_clearcoat",
          JSONObject()
            .put("clearcoatFactor", m.clearcoat)
            .put("clearcoatRoughnessFactor", m.clearcoatRoughness)
        )
      }
      if (m.unlit) {
        ext.put("KHR_materials_unlit", JSONObject())
      }
      if (ext.length() > 0) {
        obj.put("extensions", ext)
      }
      materialsJson.put(obj)
    }

    val meshesJson = JSONArray()
    meshes.forEach { mesh ->
      val primsJson = JSONArray()
      mesh.primitives.forEach { p ->
        if (p.indices.isEmpty()) return@forEach
        val posAcc = pushFloatVec(p.positions, 3, "VEC3", 34962, true)
        val nrmAcc = pushFloatVec(p.normals, 3, "VEC3", 34962, false)
        val idxAcc = pushIndices(p.indices)
        val attrs = JSONObject().put("POSITION", posAcc).put("NORMAL", nrmAcc)
        val vertCount = p.positions.size / 3
        if (p.uvs.size / 2 == vertCount && vertCount > 0) {
          attrs.put("TEXCOORD_0", pushFloatVec(p.uvs, 2, "VEC2", 34962, false))
        }
        p.colors?.let { cols ->
          if (cols.isNotEmpty()) {
            attrs.put("COLOR_0", pushFloatVec(cols, 3, "VEC3", 34962, false))
          }
        }
        primsJson.put(
          JSONObject()
            .put("attributes", attrs)
            .put("indices", idxAcc)
            .put("material", p.matIndex)
        )
      }
      meshesJson.put(JSONObject().put("name", mesh.name).put("primitives", primsJson))
    }

    val nodesJson = JSONArray()
    val childSet = mutableSetOf<Int>()
    nodes.forEach { childSet.addAll(it.children) }
    val rootNodes = nodes.indices.filter { it !in childSet }

    nodes.forEach { n ->
      val obj = JSONObject().put("name", n.name)
      n.meshIndex?.let { obj.put("mesh", it) }
      if (n.tx != 0f || n.ty != 0f || n.tz != 0f) {
        obj.put("translation", JSONArray(listOf(n.tx, n.ty, n.tz)))
      }
      if (n.rx != 0f || n.ry != 0f || n.rz != 0f) {
        obj.put("rotation", JSONArray(eulerToQuat(n.rx, n.ry, n.rz).toList()))
      }
      if (n.sx != 1f || n.sy != 1f || n.sz != 1f) {
        obj.put("scale", JSONArray(listOf(n.sx, n.sy, n.sz)))
      }
      if (n.children.isNotEmpty()) {
        obj.put("children", JSONArray(n.children))
      }
      nodesJson.put(obj)
    }

    align4()
    val binBytes = binStream.toByteArray()

    val root = JSONObject()
      .put("asset", JSONObject().put("version", "2.0").put("generator", "SolsticeMotorsGLB"))
      .put("scene", 0)
      .put("scenes", JSONArray().put(JSONObject().put("nodes", JSONArray(rootNodes))))
      .put("nodes", nodesJson)
      .put("materials", materialsJson)
      .put("meshes", meshesJson)
      .put("buffers", JSONArray().put(JSONObject().put("byteLength", binBytes.size)))
      .put("bufferViews", bufferViews)
      .put("accessors", accessors)
    if (imagesJson.length() > 0) {
      root.put("images", imagesJson)
      root.put("samplers", samplersJson)
      root.put("textures", texturesJson)
    }

    if (usesClearcoat || usesUnlit) {
      val exts = JSONArray()
      if (usesClearcoat) exts.put("KHR_materials_clearcoat")
      if (usesUnlit) exts.put("KHR_materials_unlit")
      root.put("extensionsUsed", exts)
    }

    val jsonBytesRaw = root.toString().toByteArray(Charsets.UTF_8)
    val jsonPad = (4 - (jsonBytesRaw.size % 4)) % 4
    val jsonChunkLen = jsonBytesRaw.size + jsonPad
    val totalLen = 12 + 8 + jsonChunkLen + 8 + binBytes.size

    val out = ByteBuffer.allocateDirect(totalLen).order(ByteOrder.LITTLE_ENDIAN)
    // Header
    out.putInt(0x46546C67) // 'glTF'
    out.putInt(2)
    out.putInt(totalLen)
    // JSON chunk
    out.putInt(jsonChunkLen)
    out.putInt(0x4E4F534A) // 'JSON'
    out.put(jsonBytesRaw)
    repeat(jsonPad) { out.put(0x20.toByte()) }
    // BIN chunk
    out.putInt(binBytes.size)
    out.putInt(0x004E4942) // 'BIN\0'
    out.put(binBytes)
    out.flip()
    return out
  }

  private fun eulerToQuat(rx: Float, ry: Float, rz: Float): FloatArray {
    val cx = cos(rx * 0.5f); val sx = sin(rx * 0.5f)
    val cy = cos(ry * 0.5f); val sy = sin(ry * 0.5f)
    val cz = cos(rz * 0.5f); val sz = sin(rz * 0.5f)
    return floatArrayOf(
      sx * cy * cz - cx * sy * sz,
      cx * sy * cz + sx * cy * sz,
      cx * cy * sz - sx * sy * cz,
      cx * cy * cz + sx * sy * sz,
    )
  }
}
