package com.example.render.gltf

import com.example.data.local.VehicleEntity
import com.example.game.model.WorldLayout
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates high-craft built-in PBR .glb 3D assets for vehicles, articulated characters,
 * coastal glass showroom pavilion, highway loop, ocean, palm/cypress trees, planters, and furniture.
 * All assets share identical glTF 2.0 pipeline with downloaded Mint CC0 .glb models.
 */
object ShowroomAssetFactory {

  /**
   * Builds a multi-part clearcoat PBR vehicle with sculpted lofted body shell, tinted glass cabin,
   * interior bucket seats, LED headlights/taillights, mirrors, spoiler, exhausts, and 4 articulated wheels.
   * Local forward = +Z, Up = +Y, Tires rest flush on y = 0.
   */
  fun buildVehicleGlb(car: VehicleEntity): ByteBuffer {
    val b = GlbBuilder()
    val paintMat = b.addMaterial(
      PbrMat.fromHex(
        "car_paint",
        car.colorHex,
        metallic = car.metallic,
        roughness = car.roughness,
        clearcoat = car.clearcoat,
      )
    )
    val trimMat = b.addMaterial(PbrMat.fromHex("dark_trim", 0xFF14161AL, metallic = 0.3f, roughness = 0.55f))
    val glassMat = b.addMaterial(
      PbrMat.fromHex("cabin_glass", 0xFF14202AL, metallic = 0.9f, roughness = 0.05f, alpha = 0.72f, clearcoat = 1.0f)
    )
    val chromeMat = b.addMaterial(PbrMat.fromHex("chrome", 0xFFDADDE2L, metallic = 1.0f, roughness = 0.14f))
    val tireMat = b.addMaterial(PbrMat.fromHex("tire_rubber", 0xFF191B1EL, metallic = 0.0f, roughness = 0.88f))
    val caliperMat = b.addMaterial(PbrMat.fromHex("caliper", 0xFFD99B52L, metallic = 0.6f, roughness = 0.28f))
    val headLightMat = b.addMaterial(
      PbrMat.fromHex("headlight", 0xFFFFF1D6L, metallic = 0.1f, roughness = 0.1f, emissiveBoost = 2.4f)
    )
    val tailLightMat = b.addMaterial(
      PbrMat.fromHex("taillight", 0xFFCC2828L, metallic = 0.1f, roughness = 0.18f, emissiveBoost = 2.0f)
    )
    val interiorMat = b.addMaterial(PbrMat.fromHex("interior", car.interiorHex, metallic = 0f, roughness = 0.72f))

    val isSuv = car.bodyClass == "SUV"
    val isSuper = car.bodyClass == "SUPERCAR"
    val isSedan = car.bodyClass == "SEDAN"
    val isClassic = car.bodyClass == "CLASSIC"

    val wheelR = if (isSuv) 0.40f else 0.34f
    val wheelW = if (isSuper) 0.29f else 0.25f
    val trackHalf = if (isSuv) 0.96f else if (isSuper) 0.92f else 0.88f
    val wbFront = if (isSuv) 1.48f else 1.40f
    val wbRear = if (isSuv) -1.48f else -1.38f

    val bodyStations = when {
      isSuv -> listOf(
        floatArrayOf(-2.34f, 0.32f, 0.92f, 0.92f, 0.86f),
        floatArrayOf(-2.15f, 0.30f, 1.06f, 0.99f, 0.94f),
        floatArrayOf(-1.60f, 0.28f, 1.12f, 1.02f, 0.97f),
        floatArrayOf(0.85f, 0.28f, 1.12f, 1.02f, 0.97f),
        floatArrayOf(1.95f, 0.30f, 0.98f, 0.98f, 0.92f),
        floatArrayOf(2.36f, 0.34f, 0.82f, 0.90f, 0.83f),
      )
      isSuper -> listOf(
        floatArrayOf(-2.24f, 0.18f, 0.78f, 0.92f, 0.84f),
        floatArrayOf(-1.82f, 0.16f, 0.88f, 0.99f, 0.92f),
        floatArrayOf(-0.90f, 0.15f, 0.90f, 1.00f, 0.94f),
        floatArrayOf(0.75f, 0.15f, 0.82f, 0.99f, 0.93f),
        floatArrayOf(1.88f, 0.16f, 0.64f, 0.95f, 0.86f),
        floatArrayOf(2.26f, 0.18f, 0.44f, 0.84f, 0.72f),
      )
      isClassic -> listOf(
        floatArrayOf(-2.18f, 0.24f, 0.72f, 0.84f, 0.78f),
        floatArrayOf(-1.60f, 0.22f, 0.84f, 0.88f, 0.83f),
        floatArrayOf(0.55f, 0.22f, 0.84f, 0.88f, 0.83f),
        floatArrayOf(1.85f, 0.24f, 0.76f, 0.86f, 0.79f),
        floatArrayOf(2.22f, 0.28f, 0.60f, 0.78f, 0.70f),
      )
      else -> listOf( // COUPE & SEDAN
        floatArrayOf(-2.22f, 0.20f, 0.84f, 0.88f, 0.82f),
        floatArrayOf(-1.65f, 0.19f, 0.92f, 0.95f, 0.89f),
        floatArrayOf(0.70f, 0.19f, 0.90f, 0.95f, 0.89f),
        floatArrayOf(1.82f, 0.20f, 0.76f, 0.92f, 0.85f),
        floatArrayOf(2.22f, 0.23f, 0.56f, 0.82f, 0.74f),
      )
    }

    val cabinStations = when {
      isSuv -> listOf(
        floatArrayOf(-1.92f, 1.06f, 1.72f, 0.88f, 0.74f),
        floatArrayOf(-0.20f, 1.08f, 1.76f, 0.90f, 0.76f),
        floatArrayOf(0.95f, 1.08f, 1.72f, 0.89f, 0.75f),
        floatArrayOf(1.62f, 0.98f, 1.12f, 0.88f, 0.84f),
      )
      isSuper -> listOf(
        floatArrayOf(-1.42f, 0.84f, 1.00f, 0.78f, 0.58f),
        floatArrayOf(-0.52f, 0.86f, 1.24f, 0.82f, 0.66f),
        floatArrayOf(0.28f, 0.84f, 1.22f, 0.81f, 0.65f),
        floatArrayOf(1.22f, 0.76f, 0.82f, 0.80f, 0.70f),
      )
      isSedan -> listOf(
        floatArrayOf(-1.55f, 0.88f, 1.00f, 0.82f, 0.68f),
        floatArrayOf(-0.78f, 0.90f, 1.44f, 0.84f, 0.70f),
        floatArrayOf(0.45f, 0.90f, 1.44f, 0.84f, 0.70f),
        floatArrayOf(1.30f, 0.82f, 0.92f, 0.83f, 0.74f),
      )
      else -> listOf( // COUPE & CLASSIC
        floatArrayOf(-1.42f, 0.84f, 0.96f, 0.78f, 0.64f),
        floatArrayOf(-0.62f, 0.88f, 1.32f, 0.82f, 0.66f),
        floatArrayOf(0.32f, 0.88f, 1.32f, 0.81f, 0.66f),
        floatArrayOf(1.16f, 0.78f, 0.86f, 0.80f, 0.70f),
      )
    }

    val rootIdx = b.addNode("car_root")
    val bodyIdx = b.addNode(
      "chassis",
      meshIndex = b.addMesh("chassis_mesh") {
        // Main sculpted body shell
        addLoftedBody(paintMat, bodyStations)
        // Lower aerodynamic side skirts & splitters
        addBox(trimMat, 0f, if (isSuv) 0.25f else 0.14f, 0f, if (isSuv) 2.02f else 1.98f, 0.08f, if (isSuv) 4.46f else 4.30f)
        // Front splitter lip
        addBox(trimMat, 0f, if (isSuv) 0.30f else 0.16f, if (isSuv) 2.34f else 2.24f, if (isSuv) 1.76f else 1.66f, 0.06f, 0.24f)
        // Rear diffuser & quad exhaust tips
        addBox(trimMat, 0f, if (isSuv) 0.31f else 0.19f, if (isSuv) -2.34f else -2.23f, 1.48f, 0.14f, 0.18f)
        addCylinder(chromeMat, -0.52f, if (isSuv) 0.32f else 0.22f, if (isSuv) -2.38f else -2.26f, 0.055f, 0.055f, 0.18f, 12, axis = 'Z')
        addCylinder(chromeMat, 0.52f, if (isSuv) 0.32f else 0.22f, if (isSuv) -2.38f else -2.26f, 0.055f, 0.055f, 0.18f, 12, axis = 'Z')

        // Greenhouse glass cabin + painted roof cap
        addLoftedBody(glassMat, cabinStations)
        val roofY = if (isSuv) 1.74f else if (isSuper) 1.24f else if (isSedan) 1.45f else 1.33f
        val roofLen = if (isSuv) 2.40f else if (isSuper) 0.96f else if (isSedan) 1.38f else 1.05f
        val roofZ = if (isSuv) -0.45f else -0.16f
        addBox(paintMat, 0f, roofY, roofZ, if (isSuv) 1.48f else 1.30f, 0.055f, roofLen)

        // Subtle interior silhouette (two sculpted seats & dashboard)
        addBox(interiorMat, -0.34f, if (isSuv) 1.08f else 0.72f, -0.15f, 0.44f, 0.58f, 0.46f)
        addBox(interiorMat, 0.34f, if (isSuv) 1.08f else 0.72f, -0.15f, 0.44f, 0.58f, 0.46f)
        addBox(trimMat, 0f, if (isSuv) 1.12f else 0.78f, 0.68f, 1.36f, 0.24f, 0.42f)

        // Front grille intake
        addBox(trimMat, 0f, if (isSuv) 0.56f else 0.34f, if (isSuv) 2.35f else 2.24f, if (isSuv) 1.12f else 1.06f, if (isSuv) 0.32f else 0.18f, 0.10f)
        if (isClassic) {
          addBox(chromeMat, 0f, 0.34f, 2.24f, 1.64f, 0.08f, 0.14f)
          addBox(chromeMat, 0f, 0.34f, -2.20f, 1.64f, 0.08f, 0.14f)
        }

        // LED Headlights & Tail light bar
        val headY = if (isSuv) 0.76f else if (isSuper) 0.45f else 0.54f
        val headZ = if (isSuv) 2.32f else 2.20f
        addBox(headLightMat, -0.62f, headY, headZ, 0.38f, 0.09f, 0.14f)
        addBox(headLightMat, 0.62f, headY, headZ, 0.38f, 0.09f, 0.14f)
        val tailY = if (isSuv) 0.96f else if (isSuper) 0.72f else 0.74f
        val tailZ = if (isSuv) -2.31f else -2.21f
        addBox(tailLightMat, 0f, tailY, tailZ, 1.46f, 0.07f, 0.10f)

        // Side wing mirrors
        val mirY = if (isSuv) 1.15f else 0.88f
        val mirZ = if (isSuv) 0.96f else 0.72f
        addBox(paintMat, -1.04f, mirY, mirZ, 0.22f, 0.11f, 0.15f)
        addBox(paintMat, 1.04f, mirY, mirZ, 0.22f, 0.11f, 0.15f)

        // Rear wing for Supercar / subtle ducktail for Coupe
        if (isSuper) {
          addBox(trimMat, -0.52f, 0.94f, -2.06f, 0.06f, 0.26f, 0.20f)
          addBox(trimMat, 0.52f, 0.94f, -2.06f, 0.06f, 0.26f, 0.20f)
          addBox(paintMat, 0f, 1.08f, -2.10f, 1.72f, 0.055f, 0.34f)
        } else if (car.bodyClass == "COUPE") {
          addBox(paintMat, 0f, 0.90f, -2.16f, 1.50f, 0.065f, 0.20f)
        }

        // License plate plinths
        addBox(chromeMat, 0f, if (isSuv) 0.68f else 0.50f, if (isSuv) -2.35f else -2.24f, 0.48f, 0.14f, 0.04f)
      },
      parentIndex = rootIdx,
    )
    // Suppress unused warning if bodyIdx kept for hierarchy clarity
    bodyIdx

    // Build shared reusable wheel mesh with rubber tire, deep machined alloy rim, 5 spokes, brake caliper
    val wheelMeshIdx = b.addMesh("wheel_mesh") {
      addCylinder(tireMat, 0f, 0f, 0f, wheelR, wheelR, wheelW, 20, axis = 'X')
      addCylinder(chromeMat, 0f, 0f, 0f, wheelR * 0.69f, wheelR * 0.69f, wheelW + 0.02f, 18, axis = 'X')
      addCylinder(trimMat, 0f, 0f, 0f, wheelR * 0.56f, wheelR * 0.56f, wheelW + 0.025f, 16, axis = 'X')
      // Center hub + caliper glow
      addCylinder(chromeMat, 0f, 0f, 0f, wheelR * 0.18f, wheelR * 0.18f, wheelW + 0.04f, 12, axis = 'X')
      addBox(caliperMat, 0f, wheelR * 0.28f, wheelR * 0.28f, wheelW * 0.65f, 0.14f, 0.14f)
      // 5 machined spokes
      for (i in 0 until 5) {
        val a = i * (2.0 * PI / 5.0).toFloat()
        val sy = cos(a) * wheelR * 0.36f
        val sz = sin(a) * wheelR * 0.36f
        addBox(chromeMat, 0f, sy, sz, wheelW + 0.032f, 0.055f, 0.055f)
      }
    }

    b.addNode("wheel_fl", wheelMeshIdx, tx = -trackHalf, ty = wheelR, tz = wbFront, parentIndex = rootIdx)
    b.addNode("wheel_fr", wheelMeshIdx, tx = trackHalf, ty = wheelR, tz = wbFront, parentIndex = rootIdx)
    b.addNode("wheel_rl", wheelMeshIdx, tx = -trackHalf, ty = wheelR, tz = wbRear, parentIndex = rootIdx)
    b.addNode("wheel_rr", wheelMeshIdx, tx = trackHalf, ty = wheelR, tz = wbRear, parentIndex = rootIdx)

    return b.buildGlb()
  }

  /**
   * Builds an articulated human character (~1.78m tall, feet at y=0) with named joint pivots
   * for fluid walking, sprinting, driving, negotiating, and celebrating animations.
   */
  fun buildCharacterGlb(jacketHex: Long, pantsHex: Long, skinHex: Long, hairHex: Long = 0xFF28201BL): ByteBuffer {
    val b = GlbBuilder()
    val jacketMat = b.addMaterial(PbrMat.fromHex("jacket", jacketHex, metallic = 0.05f, roughness = 0.72f))
    val shirtMat = b.addMaterial(PbrMat.fromHex("shirt", 0xFFF2ECE2L, metallic = 0f, roughness = 0.68f))
    val pantsMat = b.addMaterial(PbrMat.fromHex("pants", pantsHex, metallic = 0f, roughness = 0.78f))
    val skinMat = b.addMaterial(PbrMat.fromHex("skin", skinHex, metallic = 0f, roughness = 0.56f))
    val hairMat = b.addMaterial(PbrMat.fromHex("hair", hairHex, metallic = 0.08f, roughness = 0.62f))
    val shoeMat = b.addMaterial(PbrMat.fromHex("shoe", 0xFF1F1916L, metallic = 0.15f, roughness = 0.38f))
    val watchMat = b.addMaterial(PbrMat.fromHex("watch", 0xFFD99B52L, metallic = 0.9f, roughness = 0.22f))

    val root = b.addNode("char_root")
    val pelvis = b.addNode("pelvis", tx = 0f, ty = 0.90f, tz = 0f, parentIndex = root)

    val torsoMesh = b.addMesh("torso_mesh") {
      // Belt + tailored blazer torso + inner crisp shirt V-front
      addBox(pantsMat, 0f, 0.04f, 0f, 0.33f, 0.10f, 0.20f)
      addBox(jacketMat, 0f, 0.28f, 0f, 0.38f, 0.44f, 0.22f)
      addBox(shirtMat, 0f, 0.34f, 0.10f, 0.14f, 0.28f, 0.04f)
      addBox(jacketMat, 0f, 0.50f, 0f, 0.42f, 0.10f, 0.22f)
    }
    val torso = b.addNode("torso", torsoMesh, parentIndex = pelvis)

    val headMesh = b.addMesh("head_mesh") {
      addCylinder(skinMat, 0f, 0.05f, 0f, 0.055f, 0.062f, 0.10f, 12)
      addSphere(skinMat, 0f, 0.20f, 0f, 0.115f, 0.135f, 0.12f, rings = 10, sectors = 14)
      addSphere(hairMat, 0f, 0.255f, -0.02f, 0.122f, 0.105f, 0.126f, rings = 8, sectors = 12)
      // Stylish minimalist sunglasses
      addBox(shoeMat, 0f, 0.205f, 0.112f, 0.16f, 0.042f, 0.03f)
    }
    b.addNode("head", headMesh, tx = 0f, ty = 0.54f, tz = 0f, parentIndex = torso)

    val upperArmMesh = b.addMesh("upper_arm_mesh") {
      addCylinder(jacketMat, 0f, -0.14f, 0f, 0.055f, 0.048f, 0.28f, 10)
    }
    val forearmMesh = b.addMesh("forearm_mesh") {
      addCylinder(jacketMat, 0f, -0.11f, 0f, 0.046f, 0.040f, 0.22f, 10)
      addCylinder(watchMat, 0f, -0.22f, 0f, 0.042f, 0.042f, 0.03f, 10)
      addSphere(skinMat, 0f, -0.26f, 0f, 0.042f, 0.052f, 0.034f, rings = 6, sectors = 10)
    }
    val armL = b.addNode("arm_l", upperArmMesh, tx = -0.24f, ty = 0.48f, tz = 0f, parentIndex = torso)
    b.addNode("forearm_l", forearmMesh, tx = 0f, ty = -0.27f, tz = 0f, parentIndex = armL)
    val armR = b.addNode("arm_r", upperArmMesh, tx = 0.24f, ty = 0.48f, tz = 0f, parentIndex = torso)
    b.addNode("forearm_r", forearmMesh, tx = 0f, ty = -0.27f, tz = 0f, parentIndex = armR)

    val thighMesh = b.addMesh("thigh_mesh") {
      addCylinder(pantsMat, 0f, -0.21f, 0f, 0.082f, 0.068f, 0.42f, 12)
    }
    val shinMesh = b.addMesh("shin_mesh") {
      addCylinder(pantsMat, 0f, -0.19f, 0f, 0.066f, 0.052f, 0.38f, 12)
      // Leather loafer / shoe
      addBox(shoeMat, 0f, -0.41f, 0.05f, 0.105f, 0.07f, 0.23f)
    }
    val legL = b.addNode("leg_l", thighMesh, tx = -0.105f, ty = -0.02f, tz = 0f, parentIndex = pelvis)
    b.addNode("shin_l", shinMesh, tx = 0f, ty = -0.42f, tz = 0f, parentIndex = legL)
    val legR = b.addNode("leg_r", thighMesh, tx = 0.105f, ty = -0.02f, tz = 0f, parentIndex = pelvis)
    b.addNode("shin_r", shinMesh, tx = 0f, ty = -0.42f, tz = 0f, parentIndex = legR)

    return b.buildGlb()
  }

  /**
   * Builds the complete photorealistic Los Angeles coastal luxury dealership world:
   * textured asphalt roads with crosswalks/curbs, travertine showroom pavilion, oak slat soffits,
   * architectural glazing, bronze mullions, Pacific ocean with wave normals, beach sand, coastal cliffs,
   * mid-century villas, storefronts, reflective office towers with rooftop HVAC, and warm streetlamps.
   */
  fun buildWorldGlb(texSize: Int = 256): ByteBuffer {
    val b = GlbBuilder()
    val skyMat = b.addMaterial(PbrMat("sky_dome", 1f, 1f, 1f, metallic = 0f, roughness = 1f, doubleSided = true, unlit = true))

    // Real procedural PBR texture sets (albedo + tangent normal + ORM/AO)
    val asphaltMat = b.addTexturedMaterial("asphalt_road", ProceduralPbrTextures.get("asphalt", texSize), normalScale = 1.15f)
    val travertineMat = b.addTexturedMaterial("travertine_deck", ProceduralPbrTextures.get("travertine", texSize), normalScale = 0.72f, clearcoat = 0.14f, clearcoatRoughness = 0.28f)
    val concreteMat = b.addTexturedMaterial("coastal_concrete", ProceduralPbrTextures.get("concrete", texSize), normalScale = 0.85f)
    val stuccoMat = b.addTexturedMaterial("la_stucco", ProceduralPbrTextures.get("stucco", texSize), normalScale = 0.80f)
    val glassFacadeMat = b.addTexturedMaterial("office_curtainwall", ProceduralPbrTextures.get("glass_facade", texSize), metallicFactor = 0.75f, roughnessFactor = 1.0f, normalScale = 0.65f, clearcoat = 0.85f, clearcoatRoughness = 0.06f)
    val oceanMat = b.addTexturedMaterial("pacific_ocean", ProceduralPbrTextures.get("ocean", texSize), metallicFactor = 0.82f, roughnessFactor = 0.90f, normalScale = 1.35f, clearcoat = 1.0f, clearcoatRoughness = 0.04f)
    val sandMat = b.addTexturedMaterial("beach_sand", ProceduralPbrTextures.get("sand", texSize), normalScale = 0.90f)
    val grassMat = b.addTexturedMaterial("coastal_turf", ProceduralPbrTextures.get("grass", texSize), normalScale = 1.0f)
    val cliffMat = b.addTexturedMaterial("sandstone_cliff", ProceduralPbrTextures.get("cliff", texSize), normalScale = 1.30f)
    val oakMat = b.addTexturedMaterial("architectural_oak", ProceduralPbrTextures.get("oak", texSize), normalScale = 0.75f)
    val roofSlateMat = b.addTexturedMaterial("rooftop_slate", ProceduralPbrTextures.get("roof", texSize), normalScale = 0.9f)

    // Clean architectural metals, glazing & restrained natural emitters
    val bronzeMat = b.addMaterial(PbrMat.fromHex("anodized_bronze", 0xFF3E352CL, metallic = 0.88f, roughness = 0.28f))
    val brushedSteelMat = b.addMaterial(PbrMat.fromHex("brushed_steel", 0xFFB8BDC4L, metallic = 0.94f, roughness = 0.24f))
    val darkSteelMat = b.addMaterial(PbrMat.fromHex("dark_steel", 0xFF282C32L, metallic = 0.85f, roughness = 0.36f))
    val glassMat = b.addMaterial(PbrMat.fromHex("showroom_glass", 0xFFBFD4E0L, metallic = 0.25f, roughness = 0.05f, alpha = 0.22f, doubleSided = true, clearcoat = 1.0f))
    val roadWhiteMat = b.addMaterial(PbrMat.fromHex("road_paint_white", 0xFFE6E3DAL, metallic = 0.0f, roughness = 0.72f))
    val roadAmberMat = b.addMaterial(PbrMat.fromHex("road_paint_amber", 0xFFD9A640L, metallic = 0.0f, roughness = 0.74f))
    val foamMat = b.addMaterial(PbrMat.fromHex("ocean_foam", 0xFFDCE6EBL, metallic = 0.0f, roughness = 0.55f, alpha = 0.65f))
    val lampLensMat = b.addMaterial(PbrMat.fromHex("streetlamp_lens", 0xFFFFE4B5L, metallic = 0.05f, roughness = 0.22f, emissiveBoost = 1.8f))
    val downlightMat = b.addMaterial(PbrMat.fromHex("recessed_downlight", 0xFFFFF0D4L, metallic = 0.05f, roughness = 0.20f, emissiveBoost = 1.4f))
    val sofaMat = b.addMaterial(PbrMat.fromHex("boucle_linen", 0xFFD8D0C2L, metallic = 0.0f, roughness = 0.90f))
    val awningMat = b.addMaterial(PbrMat.fromHex("coastal_awning", 0xFF334452L, metallic = 0.0f, roughness = 0.82f))
    val terracottaMat = b.addMaterial(PbrMat.fromHex("terracotta_roof", 0xFF9C5438L, metallic = 0.0f, roughness = 0.76f))
    val marbleMat = b.addMaterial(PbrMat.fromHex("desk_marble", 0xFFEBE6DDL, metallic = 0.08f, roughness = 0.20f, clearcoat = 0.65f))
    val redSignalMat = b.addMaterial(PbrMat.fromHex("signal_red", 0xFFC93B2BL, roughness = 0.35f, emissiveBoost = 0.9f))
    val greenSignalMat = b.addMaterial(PbrMat.fromHex("signal_green", 0xFF2FA35EL, roughness = 0.35f, emissiveBoost = 0.9f))

    val root = b.addNode("world_root")

    b.addNode(
      "sky",
      meshIndex = b.addMesh("sky_mesh") {
        addGoldenHourSkyDome(skyMat, 250f)
      },
      parentIndex = root,
    )

    b.addNode(
      "terrain_and_roads",
      meshIndex = b.addMesh("terrain_mesh") {
        // Coastal headland olive-sage turf ground
        addBox(grassMat, 0f, -0.35f, -8f, 190f, 0.7f, 108f, uvMeters = 10f)
        // Golden Santa Monica / Malibu sandy beach apron & gentle drop to ocean
        addBox(sandMat, 0f, -1.45f, 46.5f, 260f, 1.1f, 18f, uvMeters = 12f)
        // Realistic Pacific Ocean water + subtle shoreline foam line
        addBox(oceanMat, 0f, -1.92f, 150f, 420f, 0.4f, 200f, uvMeters = 22f)
        addBox(foamMat, 0f, -1.70f, 54.8f, 260f, 0.04f, 2.2f, uvMeters = 8f)

        // Honed travertine showroom plaza apron + concrete sidewalk perimeter
        addBox(travertineMat, 0f, -0.02f, 6.0f, 42f, 0.08f, 34f, uvMeters = 5.5f)
        addBox(concreteMat, 0f, 0.02f, 23.0f, 126f, 0.08f, 2.8f, uvMeters = 4.5f)
        addBox(concreteMat, 0f, 0.02f, 35.0f, 126f, 0.08f, 2.8f, uvMeters = 4.5f)

        // Beveled parking bay paint lines on outdoor plaza
        listOf(Pair(-12.5f, 11.5f), Pair(-4.5f, 13.5f), Pair(12.2f, 11.5f)).forEach { (bx, bz) ->
          addBox(concreteMat, bx, 0.02f, bz, 3.8f, 0.02f, 6.0f, uvMeters = 4f)
          addBox(roadWhiteMat, bx - 1.88f, 0.036f, bz, 0.09f, 0.015f, 5.8f)
          addBox(roadWhiteMat, bx + 1.88f, 0.036f, bz, 0.09f, 0.015f, 5.8f)
          addBox(roadWhiteMat, bx, 0.036f, bz - 2.94f, 3.8f, 0.015f, 0.09f)
        }

        // Drivable Weathered LA Asphalt Coastal Boulevard Loop
        val rw = WorldLayout.ROAD_HALF_WIDTH * 2f
        addBox(asphaltMat, 0f, 0.01f, WorldLayout.ROAD_BOULEVARD_Z, 126f, 0.06f, rw, uvMeters = 7.5f)
        addBox(asphaltMat, 0f, 0.01f, WorldLayout.ROAD_BACK_Z, 126f, 0.06f, rw, uvMeters = 7.5f)
        addBox(asphaltMat, 57f, 0.01f, -2.5f, rw, 0.06f, 74f, uvMeters = 7.5f)
        addBox(asphaltMat, -57f, 0.01f, -2.5f, rw, 0.06f, 74f, uvMeters = 7.5f)
        // Dealership apron driveway connecting showroom to boulevard
        addBox(asphaltMat, 0f, 0.012f, 22.8f, 12f, 0.06f, 8.5f, uvMeters = 6f)

        // Authentic California double-yellow centerlines & white curb edge markings
        addBox(roadAmberMat, 0f, 0.044f, WorldLayout.ROAD_BOULEVARD_Z - 0.14f, 108f, 0.012f, 0.12f)
        addBox(roadAmberMat, 0f, 0.044f, WorldLayout.ROAD_BOULEVARD_Z + 0.14f, 108f, 0.012f, 0.12f)
        addBox(roadAmberMat, 0f, 0.044f, WorldLayout.ROAD_BACK_Z - 0.14f, 108f, 0.012f, 0.12f)
        addBox(roadAmberMat, 0f, 0.044f, WorldLayout.ROAD_BACK_Z + 0.14f, 108f, 0.012f, 0.12f)
        addBox(roadWhiteMat, 0f, 0.043f, WorldLayout.ROAD_BOULEVARD_Z + 4.95f, 120f, 0.012f, 0.14f)
        addBox(roadWhiteMat, 0f, 0.043f, WorldLayout.ROAD_BOULEVARD_Z - 4.95f, 120f, 0.012f, 0.14f)
        for (z in -28..24 step 8) {
          addBox(roadAmberMat, 57f, 0.044f, z.toFloat(), 0.14f, 0.012f, 3.6f)
          addBox(roadAmberMat, -57f, 0.044f, z.toFloat(), 0.14f, 0.012f, 3.6f)
        }
        // Zebra crosswalks near dealership entrance
        for (cx in listOf(-12f, 12f)) {
          for (sz in -4..4) {
            addBox(roadWhiteMat, cx, 0.045f, WorldLayout.ROAD_BOULEVARD_Z + sz * 1.05f, 2.6f, 0.012f, 0.42f)
          }
        }

        // Architectural coastal concrete seawall + brushed steel guardrail overlooking Pacific
        addBox(concreteMat, 0f, 0.42f, 39.2f, 146f, 0.84f, 0.86f, uvMeters = 6f)
        addBox(brushedSteelMat, 0f, 1.02f, 39.2f, 146f, 0.07f, 0.16f)
        for (x in -60..60 step 6) {
          addBox(darkSteelMat, x.toFloat(), 0.90f, 39.2f, 0.10f, 0.34f, 0.12f)
        }

        // Stratified coastal bluffs behind the northern city skyline
        addBox(cliffMat, -36f, 4.5f, -70f, 78f, 9.5f, 22f, uvMeters = 12f)
        addBox(cliffMat, 38f, 5.2f, -72f, 82f, 11f, 24f, uvMeters = 12f)

        // Expanded Los Angeles coastal city district: stucco villas, storefronts & reflective office towers
        WorldLayout.cityBlocks.forEach { blk ->
          val baseY = blk.h * 0.5f
          when (blk.style) {
            1 -> { // Reflective curtain-wall office tower + parapet + rooftop HVAC units
              addBox(glassFacadeMat, blk.x, baseY, blk.z, blk.w, blk.h, blk.d, uvMeters = 9.0f)
              addBox(concreteMat, blk.x, blk.h + 0.35f, blk.z, blk.w + 0.5f, 0.7f, blk.d + 0.5f, uvMeters = 5f)
              addBox(roofSlateMat, blk.x - blk.w * 0.2f, blk.h + 1.05f, blk.z, blk.w * 0.28f, 1.1f, blk.d * 0.28f, uvMeters = 3f)
              addBox(darkSteelMat, blk.x + blk.w * 0.2f, blk.h + 0.8f, blk.z + 0.5f, blk.w * 0.18f, 0.7f, blk.d * 0.22f)
            }
            2 -> { // Coastal retail storefront with sidewalk awning & recessed display glazing
              addBox(stuccoMat, blk.x, baseY, blk.z, blk.w, blk.h, blk.d, uvMeters = 5.5f)
              addBox(glassFacadeMat, blk.x, 1.85f, blk.z + blk.d * 0.51f, blk.w * 0.82f, 3.2f, 0.14f, uvMeters = 4.5f)
              addBox(awningMat, blk.x, 3.7f, blk.z + blk.d * 0.58f, blk.w * 0.88f, 0.18f, 1.5f)
              addBox(concreteMat, blk.x, blk.h + 0.22f, blk.z, blk.w + 0.35f, 0.44f, blk.d + 0.35f, uvMeters = 5f)
            }
            else -> { // Mid-century California stucco villa with terracotta roof & glass balconies
              addBox(stuccoMat, blk.x, baseY, blk.z, blk.w, blk.h, blk.d, uvMeters = 5.0f)
              addBox(glassFacadeMat, blk.x, blk.h * 0.58f, blk.z + blk.d * 0.51f, blk.w * 0.72f, blk.h * 0.48f, 0.12f, uvMeters = 4.5f)
              addBox(terracottaMat, blk.x, blk.h + 0.45f, blk.z, blk.w + 0.9f, 0.9f, blk.d + 0.9f, uvMeters = 4f)
              addBox(oakMat, blk.x, blk.h * 0.42f, blk.z + blk.d * 0.56f, blk.w * 0.78f, 0.20f, 1.2f, uvMeters = 3f)
            }
          }
        }

        // Architectural dark-steel streetlamps & intersection traffic signals
        WorldLayout.streetLampPositions.forEach { (lx, lz) ->
          addCylinder(darkSteelMat, lx, 3.0f, lz, 0.08f, 0.13f, 6.0f, 8)
          val armDir = if (lz < WorldLayout.ROAD_BOULEVARD_Z) 1f else -1f
          addBox(darkSteelMat, lx, 5.95f, lz + armDir * 0.65f, 0.12f, 0.10f, 1.4f)
          addBox(lampLensMat, lx, 5.84f, lz + armDir * 1.1f, 0.34f, 0.09f, 0.48f)
        }
        // Traffic signal mast near crosswalk
        addCylinder(darkSteelMat, -14.2f, 2.8f, 23.6f, 0.09f, 0.14f, 5.6f, 8)
        addBox(darkSteelMat, -14.2f, 4.9f, 25.0f, 0.34f, 1.0f, 0.34f)
        addBox(greenSignalMat, -14.2f, 4.65f, 25.19f, 0.18f, 0.18f, 0.06f)
        addBox(redSignalMat, -14.2f, 5.15f, 25.19f, 0.18f, 0.18f, 0.06f)
      },
      parentIndex = root,
    )

    // Modernist Los Angeles Luxury Glass & Travertine Showroom Pavilion
    b.addNode(
      "showroom_building",
      meshIndex = b.addMesh("showroom_mesh") {
        val deckH = WorldLayout.SHOWROOM_DECK_HEIGHT
        // Honed travertine raised showroom deck
        addBox(travertineMat, 0f, deckH * 0.5f, -2.0f, 24.4f, deckH, 13.4f, uvMeters = 4.2f)
        addBox(bronzeMat, 0f, deckH + 0.006f, 4.66f, 24.4f, 0.025f, 0.10f)

        // Smooth front drive-in ramp with brushed bronze edge curbs
        addQuad(travertineMat, -4.6f, 0.01f, 7.2f, 4.6f, 0.01f, 7.2f, 4.6f, deckH, 4.5f, -4.6f, deckH, 4.5f)
        addBox(bronzeMat, -4.55f, deckH * 0.55f, 5.85f, 0.09f, 0.07f, 2.7f)
        addBox(bronzeMat, 4.55f, deckH * 0.55f, 5.85f, 0.09f, 0.07f, 2.7f)

        // Minimalist brushed-steel & marble hero turntable under Bay 0
        addCylinder(marbleMat, 0f, deckH + 0.022f, -1.5f, 3.36f, 3.46f, 0.044f, 36)
        addArcStrip(brushedSteelMat, 0f, deckH + 0.048f, -1.5f, 3.22f, 3.35f, 0f, (2.0 * PI).toFloat(), 40)

        // Subtle recessed bronze bay trims in East/West showroom wings
        listOf(-7.2f, 7.2f).forEach { wx ->
          addArcStrip(bronzeMat, wx, deckH + 0.032f, -2.5f, 2.75f, 2.82f, 0f, (2.0 * PI).toFloat(), 32)
        }

        // Back architectural stucco & warm vertical oak slat feature wall
        addBox(stuccoMat, 0f, 2.75f, -8.5f, 24.4f, 5.3f, 0.55f, uvMeters = 4.5f)
        addBox(oakMat, 0f, 2.95f, -8.14f, 12.6f, 4.1f, 0.14f, uvMeters = 3.0f)
        addBox(bronzeMat, -6.32f, 2.95f, -8.08f, 0.10f, 4.1f, 0.10f)
        addBox(bronzeMat, 6.32f, 2.95f, -8.08f, 0.10f, 4.1f, 0.10f)
        addBox(bronzeMat, 0f, 5.02f, -8.08f, 12.74f, 0.10f, 0.10f)

        // Cantilevered warm oak soffit canopy with stucco fascia & recessed warm downlights
        addBox(oakMat, 0f, 5.18f, 0.5f, 36.2f, 0.20f, 21.2f, uvMeters = 4.0f)
        addBox(stuccoMat, 0f, 5.56f, 0.5f, 36.8f, 0.56f, 21.8f, uvMeters = 6.0f)
        addBox(bronzeMat, 0f, 5.32f, 11.42f, 36.9f, 0.10f, 0.10f)
        for (lx in listOf(-8.5f, -3.5f, 0f, 3.5f, 8.5f)) {
          for (lz in listOf(-4.5f, -0.5f, 3.5f)) {
            addCylinder(downlightMat, lx, 5.06f, lz, 0.14f, 0.14f, 0.04f, 10)
          }
        }

        // Structural anodized bronze columns
        val colCoords = listOf(
          Pair(-16.0f, 4.7f), Pair(16.0f, 4.7f),
          Pair(-16.0f, -8.2f), Pair(16.0f, -8.2f),
          Pair(-11.9f, 4.5f), Pair(11.9f, 4.5f),
          Pair(-4.5f, 4.5f), Pair(4.5f, 4.5f),
        )
        colCoords.forEach { (cx, cz) ->
          addBox(bronzeMat, cx, 2.65f, cz, 0.34f, 5.1f, 0.34f)
        }

        // Architectural clear showroom glazing & slender bronze mullions
        addBox(glassMat, -8.2f, 2.65f, 4.5f, 7.2f, 4.9f, 0.08f)
        addBox(glassMat, 8.2f, 2.65f, 4.5f, 7.2f, 4.9f, 0.08f)
        addBox(glassMat, -11.9f, 2.65f, -2.0f, 0.08f, 4.9f, 12.8f)
        addBox(glassMat, 11.9f, 2.65f, -2.0f, 0.08f, 4.9f, 12.8f)
        for (mx in listOf(-10.0f, -6.5f, 6.5f, 10.0f)) {
          addBox(bronzeMat, mx, 2.65f, 4.5f, 0.08f, 4.95f, 0.14f)
        }
      },
      parentIndex = root,
    )

    // Warm Travertine & White Oak Reception Desk + Bouclé Lounge Seating
    b.addNode(
      "showroom_furniture",
      meshIndex = b.addMesh("furniture_mesh") {
        val dY = WorldLayout.SHOWROOM_DECK_HEIGHT
        addBox(marbleMat, 0f, dY + 0.54f, -6.2f, 4.6f, 1.06f, 1.10f)
        addBox(oakMat, 0f, dY + 0.42f, -5.62f, 4.2f, 0.80f, 0.10f, uvMeters = 2.0f)
        addBox(bronzeMat, 0f, dY + 1.06f, -5.62f, 4.3f, 0.04f, 0.06f)
        // Slim dealership computer monitor
        addBox(darkSteelMat, 0f, dY + 1.38f, -6.25f, 0.72f, 0.42f, 0.04f)
        addBox(brushedSteelMat, 0f, dY + 1.14f, -6.25f, 0.10f, 0.18f, 0.08f)

        // West & East linen lounge sofas + travertine coffee tables
        for (sx in listOf(-9.6f, 9.6f)) {
          val sign = if (sx < 0) 1f else -1f
          addBox(sofaMat, sx, dY + 0.28f, 2.0f, 1.15f, 0.42f, 2.4f)
          addBox(sofaMat, sx - sign * 0.42f, dY + 0.58f, 2.0f, 0.32f, 0.52f, 2.4f)
          addBox(oakMat, sx, dY + 0.06f, 2.0f, 1.08f, 0.08f, 2.28f, uvMeters = 2.0f)
          addBox(travertineMat, sx + sign * 1.1f, dY + 0.22f, 2.0f, 0.72f, 0.10f, 1.35f, uvMeters = 1.5f)
          addBox(bronzeMat, sx + sign * 1.1f, dY + 0.10f, 2.0f, 0.46f, 0.18f, 0.86f)
        }
      },
      parentIndex = root,
    )

    // Architectural bronze driveway bollards with warm low LED lenses
    b.addNode(
      "plaza_bollards",
      meshIndex = b.addMesh("bollard_mesh") {
        val pts = listOf(
          Pair(-5.2f, 18.0f), Pair(5.2f, 18.0f),
          Pair(-5.2f, 12.0f), Pair(5.2f, 12.0f),
          Pair(-16.0f, 18.0f), Pair(16.0f, 18.0f),
        )
        pts.forEach { (px, pz) ->
          addCylinder(bronzeMat, px, 0.48f, pz, 0.09f, 0.11f, 0.96f, 10)
          addCylinder(lampLensMat, px, 0.94f, pz, 0.09f, 0.09f, 0.10f, 10)
        }
      },
      parentIndex = root,
    )

    return b.buildGlb()
  }

  /** Builds reflective curb-side rainwater puddle discs toggled smoothly during rain/storm. */
  fun buildPuddlesGlb(): ByteBuffer {
    val b = GlbBuilder()
    val puddleMat = b.addMaterial(
      PbrMat.fromHex("rain_puddle", 0xFF7B8E9CL, metallic = 0.92f, roughness = 0.03f, alpha = 0.62f, clearcoat = 1.0f)
    )
    val root = b.addNode("puddles_root")
    b.addNode(
      "puddles_mesh_node",
      meshIndex = b.addMesh("puddles_mesh") {
        WorldLayout.puddlePositions.forEach { (px, pz, r) ->
          addCylinder(puddleMat, px, 0.048f, pz, r, r, 0.01f, 18)
        }
      },
      parentIndex = root,
    )
    return b.buildGlb()
  }

  /** Builds a lightweight layered cloud strata ceiling canopy for Overcast/Rain/Storm/Fog depth. */
  fun buildCloudStrataGlb(): ByteBuffer {
    val b = GlbBuilder()
    val cloudMat = b.addMaterial(
      PbrMat.fromHex("cloud_strata", 0xFFC5CCD4L, metallic = 0f, roughness = 1.0f, alpha = 0.42f, doubleSided = true, unlit = true)
    )
    val root = b.addNode("clouds_root")
    b.addNode(
      "clouds_mesh_node",
      meshIndex = b.addMesh("clouds_mesh") {
        val rng = kotlin.random.Random(17)
        for (i in 0 until 26) {
          val cx = (rng.nextFloat() - 0.5f) * 260f
          val cz = (rng.nextFloat() - 0.5f) * 260f
          val cy = 58f + rng.nextFloat() * 18f
          val sx = 28f + rng.nextFloat() * 44f
          val sz = 18f + rng.nextFloat() * 32f
          addBox(cloudMat, cx, cy, cz, sx, 2.2f, sz)
        }
      },
      parentIndex = root,
    )
    return b.buildGlb()
  }

  /** Builds a pooled 3D volume of wind-angled rain streaks anchored near the active camera. */
  fun buildRainStreaksGlb(dropCount: Int = 220): ByteBuffer {
    val b = GlbBuilder()
    val dropMat = b.addMaterial(
      PbrMat.fromHex("rain_streak", 0xFFCDE0EEL, metallic = 0.2f, roughness = 0.1f, alpha = 0.42f, unlit = true)
    )
    val root = b.addNode("rain_root")
    b.addNode(
      "rain_mesh_node",
      meshIndex = b.addMesh("rain_mesh") {
        val rng = kotlin.random.Random(99)
        for (i in 0 until dropCount.coerceIn(40, 420)) {
          val rx = (rng.nextFloat() - 0.5f) * 34f
          val ry = rng.nextFloat() * 20f
          val rz = (rng.nextFloat() - 0.5f) * 34f
          addBox(dropMat, rx, ry, rz, 0.018f, 0.72f, 0.018f)
        }
      },
      parentIndex = root,
    )
    return b.buildGlb()
  }

  /** Builds subtle frosted cracked windshield & scrape overlay attached to damaged vehicles. */
  fun buildDamageOverlayGlb(bodyClass: String): ByteBuffer {
    val b = GlbBuilder()
    val isSuv = bodyClass == "SUV"
    val crackMat = b.addMaterial(
      PbrMat.fromHex("windshield_crack", 0xFFE3ECEFL, metallic = 0.15f, roughness = 0.48f, alpha = 0.52f, doubleSided = true)
    )
    val scrapeMat = b.addMaterial(
      PbrMat.fromHex("bumper_scuff", 0xFF3E4044L, metallic = 0.35f, roughness = 0.85f, alpha = 0.78f)
    )
    val root = b.addNode("damage_root")
    b.addNode(
      "damage_glass",
      meshIndex = b.addMesh("dmg_glass_m") {
        val y = if (isSuv) 1.40f else 1.04f
        val z = if (isSuv) 1.24f else 0.76f
        addBox(crackMat, -0.22f, y, z, 0.55f, 0.03f, 0.42f)
        addBox(crackMat, 0.18f, y - 0.02f, z + 0.08f, 0.36f, 0.03f, 0.28f)
      },
      parentIndex = root,
    )
    b.addNode(
      "damage_front",
      meshIndex = b.addMesh("dmg_front_m") {
        val z = if (isSuv) 2.38f else 2.26f
        addBox(scrapeMat, 0f, if (isSuv) 0.52f else 0.36f, z, 1.38f, 0.22f, 0.08f)
      },
      parentIndex = root,
    )
    b.addNode(
      "damage_rear",
      meshIndex = b.addMesh("dmg_rear_m") {
        val z = if (isSuv) -2.38f else -2.26f
        addBox(scrapeMat, 0f, if (isSuv) 0.56f else 0.40f, z, 1.34f, 0.20f, 0.08f)
      },
      parentIndex = root,
    )
    return b.buildGlb()
  }

  /** Builds glowing dynamic automotive headlight beam cones & turn signal pips. */
  fun buildLightBeamOverlayGlb(bodyClass: String): ByteBuffer {
    val b = GlbBuilder()
    val isSuv = bodyClass == "SUV"
    val beamMat = b.addMaterial(
      PbrMat.fromHex("headlight_beam", 0xFFFFF4D8L, metallic = 0f, roughness = 1f, alpha = 0.16f, doubleSided = true, unlit = true)
    )
    val amberMat = b.addMaterial(
      PbrMat.fromHex("turn_amber", 0xFFFF9800L, metallic = 0.1f, roughness = 0.2f, emissiveBoost = 2.6f, unlit = true)
    )
    val brakeMat = b.addMaterial(
      PbrMat.fromHex("brake_glow", 0xFFFF2424L, metallic = 0.1f, roughness = 0.2f, emissiveBoost = 2.8f, unlit = true)
    )
    val headZ = if (isSuv) 2.36f else 2.25f
    val headY = if (isSuv) 0.72f else 0.50f
    val tailZ = if (isSuv) -2.36f else -2.25f
    val tailY = if (isSuv) 0.96f else 0.72f

    val root = b.addNode("lights_root")
    b.addNode(
      "head_beams",
      meshIndex = b.addMesh("head_beams_m") {
        addQuad(beamMat, -0.82f, 0.08f, headZ, -0.42f, 0.08f, headZ, -0.15f, 0.05f, headZ + 9.5f, -1.85f, 0.05f, headZ + 9.5f)
        addQuad(beamMat, 0.42f, 0.08f, headZ, 0.82f, 0.08f, headZ, 1.85f, 0.05f, headZ + 9.5f, 0.15f, 0.05f, headZ + 9.5f)
      },
      parentIndex = root,
    )
    b.addNode(
      "brake_bar",
      meshIndex = b.addMesh("brake_bar_m") {
        addBox(brakeMat, -0.62f, tailY, tailZ, 0.44f, 0.09f, 0.06f)
        addBox(brakeMat, 0.62f, tailY, tailZ, 0.44f, 0.09f, 0.06f)
        addBox(brakeMat, 0f, tailY + 0.34f, tailZ + 0.55f, 0.48f, 0.04f, 0.04f)
      },
      parentIndex = root,
    )
    b.addNode(
      "signal_left",
      meshIndex = b.addMesh("sig_l_m") {
        addBox(amberMat, -0.86f, headY, headZ, 0.18f, 0.08f, 0.07f)
        addBox(amberMat, -0.86f, tailY, tailZ, 0.18f, 0.08f, 0.07f)
      },
      parentIndex = root,
    )
    b.addNode(
      "signal_right",
      meshIndex = b.addMesh("sig_r_m") {
        addBox(amberMat, 0.86f, headY, headZ, 0.18f, 0.08f, 0.07f)
        addBox(amberMat, 0.86f, tailY, tailZ, 0.18f, 0.08f, 0.07f)
      },
      parentIndex = root,
    )
    return b.buildGlb()
  }

  /** Builds a coastal California palm tree with curved ringed trunk and arching emerald frond crown. */
  fun buildPalmTreeGlb(): ByteBuffer {
    val b = GlbBuilder()
    val trunkMat = b.addMaterial(PbrMat.fromHex("palm_trunk", 0xFF7A634EL, metallic = 0f, roughness = 0.88f))
    val frondMat = b.addMaterial(PbrMat.fromHex("palm_frond", 0xFF3E6338L, metallic = 0f, roughness = 0.68f, doubleSided = true))
    val root = b.addNode("palm_root")
    b.addNode(
      "palm_mesh_node",
      meshIndex = b.addMesh("palm_mesh") {
        val segs = 7
        var x = 0f
        var y = 0f
        for (i in 0 until segs) {
          val h = 1.05f
          val rBot = 0.30f - i * 0.022f
          val rTop = 0.27f - i * 0.022f
          addCylinder(trunkMat, x, y + h * 0.5f, 0f, rTop, rBot, h + 0.06f, 9)
          x += 0.10f * sin(i * 0.45f)
          y += h
        }
        // Crown base cluster
        addSphere(trunkMat, x, y, 0f, 0.28f, 0.26f, 0.28f, 6, 8)
      },
      parentIndex = root,
    )

    val frondMesh = b.addMesh("frond_blade") {
      addPalmFrond(frondMat, length = 3.2f, width = 0.72f, droop = 1.45f, segments = 5)
    }
    val crownX = (0 until 7).sumOf { (0.10f * sin(it * 0.45f)).toDouble() }.toFloat()
    val crownY = 7.25f
    for (i in 0 until 9) {
      val yaw = i * (2.0 * PI / 9.0).toFloat()
      val pitch = if (i % 2 == 0) -0.18f else 0.14f
      b.addNode("frond_$i", frondMesh, tx = crownX, ty = crownY, tz = 0f, rx = pitch, ry = yaw, parentIndex = root)
    }
    return b.buildGlb()
  }

  /** Builds a sculptural Mediterranean Italian cypress tree. */
  fun buildCypressTreeGlb(): ByteBuffer {
    val b = GlbBuilder()
    val trunkMat = b.addMaterial(PbrMat.fromHex("cypress_trunk", 0xFF5A4636L, roughness = 0.90f))
    val leafDark = b.addMaterial(PbrMat.fromHex("cypress_dark", 0xFF28422CL, roughness = 0.80f))
    val leafMid = b.addMaterial(PbrMat.fromHex("cypress_mid", 0xFF365536L, roughness = 0.78f))
    val root = b.addNode("cypress_root")
    b.addNode(
      "cypress_node",
      meshIndex = b.addMesh("cypress_mesh") {
        addCylinder(trunkMat, 0f, 0.8f, 0f, 0.16f, 0.24f, 1.6f, 9)
        addCylinder(leafDark, 0f, 2.8f, 0f, 0.82f, 0.42f, 2.2f, 10)
        addCylinder(leafMid, 0f, 4.4f, 0f, 0.66f, 0.80f, 2.0f, 10)
        addCylinder(leafDark, 0f, 5.9f, 0f, 0.28f, 0.64f, 1.8f, 10)
        addCylinder(leafMid, 0f, 7.1f, 0f, 0.04f, 0.28f, 1.0f, 8)
      },
      parentIndex = root,
    )
    return b.buildGlb()
  }

  /** Builds a travertine architectural planter with lush coastal agave foliage. */
  fun buildPlanterGlb(): ByteBuffer {
    val b = GlbBuilder()
    val stoneMat = b.addMaterial(PbrMat.fromHex("planter_stone", 0xFFD9D0C3L, roughness = 0.68f))
    val soilMat = b.addMaterial(PbrMat.fromHex("soil", 0xFF3D3026L, roughness = 0.95f))
    val agaveMat = b.addMaterial(PbrMat.fromHex("agave", 0xFF456D52L, roughness = 0.60f, doubleSided = true))
    val root = b.addNode("planter_root")
    b.addNode(
      "planter_base",
      meshIndex = b.addMesh("planter_mesh") {
        addCylinder(stoneMat, 0f, 0.34f, 0f, 0.56f, 0.48f, 0.68f, 14)
        addCylinder(soilMat, 0f, 0.66f, 0f, 0.50f, 0.50f, 0.08f, 14)
      },
      parentIndex = root,
    )
    val leafMesh = b.addMesh("agave_leaf") {
      addPalmFrond(agaveMat, length = 0.72f, width = 0.20f, droop = -0.18f, segments = 3)
    }
    for (i in 0 until 8) {
      b.addNode(
        "leaf_$i",
        leafMesh,
        tx = 0f,
        ty = 0.68f,
        tz = 0f,
        rx = -0.58f + (i % 2) * 0.24f,
        ry = i * (2.0 * PI / 8.0).toFloat(),
        parentIndex = root,
      )
    }
    return b.buildGlb()
  }
}
