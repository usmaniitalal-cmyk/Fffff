package com.example.data.local

import kotlin.random.Random

object SeedCatalog {
  val bayPositions: List<Triple<Float, Float, Float>> = listOf(
    Triple(0f, -1.5f, 0.35f),     // Bay 0: Showroom central holographic turntable
    Triple(-7.2f, -2.5f, 0.52f),  // Bay 1: Showroom west wing
    Triple(7.2f, -2.5f, -0.52f),  // Bay 2: Showroom east wing
    Triple(-12.5f, 11.5f, 0.18f), // Bay 3: Outdoor plaza west
    Triple(-4.5f, 13.5f, 0.12f),  // Bay 4: Outdoor plaza mid-west
    Triple(12.2f, 11.5f, -0.22f), // Bay 5: Outdoor plaza east
  )

  fun bundledGlbForBodyClass(bodyClass: String, variant: Int = 0): Pair<String, String> = when (bodyClass.uppercase()) {
    "SUPERCAR" -> if (variant % 2 == 0) {
      "electric-hypercar" to "asset://models/electric_hypercar.glb"
    } else {
      "cyberpunk-sports-car" to "asset://models/cyberpunk_sports_car.glb"
    }
    "COUPE" -> "electric-coupe" to "asset://models/electric_coupe.glb"
    "SUV" -> if (variant % 2 == 0) {
      "black-electric-suv" to "asset://models/black_electric_suv.glb"
    } else {
      "futuristic-electric-pickup" to "asset://models/futuristic_electric_pickup.glb"
    }
    "CLASSIC" -> "futuristic-concept-car" to "asset://models/futuristic_concept_car.glb"
    else -> "sci-fi-hover-car" to "asset://models/sci_fi_hover_car.glb"
  }

  fun starterVehicles(): List<VehicleEntity> = listOf(
    VehicleEntity(
      make = "Nyx",
      model = "Hyperion EV",
      year = 2029,
      bodyClass = "SUPERCAR",
      colorName = "Electric Cyan",
      colorHex = 0xFF00C9E8L,
      metallic = 0.92f,
      roughness = 0.14f,
      clearcoat = 1.0f,
      interiorHex = 0xFF141E2CL,
      bayIndex = 0,
      purchasePrice = 182_000L,
      marketValue = 219_000L,
      conditionScore = 96,
      mechanicalScore = 97,
      mileageKm = 1_850,
      isDetailed = true,
      isServiced = true,
      horsepower = 1040,
      topSpeedKmh = 362,
      zeroToHundredSec = 2.1f,
      weightKg = 1440,
      mintSlug = "electric-hypercar",
      localGlbPath = "asset://models/electric_hypercar.glb",
    ),
    VehicleEntity(
      make = "Kestrel",
      model = "Cyber-GT",
      year = 2028,
      bodyClass = "SUPERCAR",
      colorName = "Plasma Magenta",
      colorHex = 0xFF9C27B0L,
      metallic = 0.90f,
      roughness = 0.16f,
      clearcoat = 1.0f,
      interiorHex = 0xFF21172BL,
      bayIndex = 1,
      purchasePrice = 136_000L,
      marketValue = 164_500L,
      conditionScore = 91,
      mechanicalScore = 94,
      mileageKm = 5_400,
      isDetailed = true,
      isServiced = true,
      horsepower = 820,
      topSpeedKmh = 338,
      zeroToHundredSec = 2.6f,
      weightKg = 1510,
      mintSlug = "cyberpunk-sports-car",
      localGlbPath = "asset://models/cyberpunk_sports_car.glb",
    ),
    VehicleEntity(
      make = "Valkyrie",
      model = "Aero-X SUV",
      year = 2028,
      bodyClass = "SUV",
      colorName = "Stealth Obsidian",
      colorHex = 0xFF151E2CL,
      metallic = 0.78f,
      roughness = 0.18f,
      clearcoat = 0.98f,
      interiorHex = 0xFF3E4C63L,
      bayIndex = 2,
      purchasePrice = 102_000L,
      marketValue = 124_000L,
      conditionScore = 88,
      mechanicalScore = 91,
      mileageKm = 8_900,
      isDetailed = false,
      isServiced = true,
      horsepower = 690,
      topSpeedKmh = 292,
      zeroToHundredSec = 3.2f,
      weightKg = 2120,
      mintSlug = "black-electric-suv",
      localGlbPath = "asset://models/black_electric_suv.glb",
    ),
    VehicleEntity(
      make = "Solstice",
      model = "Volt Pickup",
      year = 2029,
      bodyClass = "SUV",
      colorName = "Titanium Chrome",
      colorHex = 0xFF8FA3B8L,
      metallic = 0.92f,
      roughness = 0.19f,
      clearcoat = 0.95f,
      interiorHex = 0xFF1D2430L,
      bayIndex = 3,
      purchasePrice = 84_000L,
      marketValue = 104_000L,
      conditionScore = 82,
      mechanicalScore = 85,
      mileageKm = 14_200,
      isDetailed = false,
      isServiced = false,
      horsepower = 740,
      topSpeedKmh = 264,
      zeroToHundredSec = 3.4f,
      weightKg = 2380,
      mintSlug = "futuristic-electric-pickup",
      localGlbPath = "asset://models/futuristic_electric_pickup.glb",
    ),
    VehicleEntity(
      make = "Aurelia",
      model = "Pulse Coupe",
      year = 2028,
      bodyClass = "COUPE",
      colorName = "Solar Amber",
      colorHex = 0xFFFFB02EL,
      metallic = 0.88f,
      roughness = 0.17f,
      clearcoat = 0.98f,
      interiorHex = 0xFF1E222BL,
      bayIndex = 4,
      purchasePrice = 91_000L,
      marketValue = 112_500L,
      conditionScore = 86,
      mechanicalScore = 89,
      mileageKm = 9_600,
      isDetailed = false,
      isServiced = false,
      horsepower = 610,
      topSpeedKmh = 312,
      zeroToHundredSec = 3.1f,
      weightKg = 1580,
      mintSlug = "electric-coupe",
      localGlbPath = "asset://models/electric_coupe.glb",
    ),
  )

  private data class TemplateCar(
    val make: String,
    val model: String,
    val year: Int,
    val bodyClass: String,
    val baseValue: Long,
    val hp: Int,
    val topSpeed: Int,
    val accel: Float,
    val weight: Int,
    val rarity: String,
    val note: String,
  )

  private val templates = listOf(
    TemplateCar("Aurelia", "Quantum V12", 2029, "SUPERCAR", 268_000, 1180, 384, 1.9f, 1390, "ICONIC", "Prototype chassis, zero track abuse."),
    TemplateCar("Kestrel", "Neon Apex", 2028, "SUPERCAR", 174_000, 860, 344, 2.5f, 1460, "RARE", "Tri-motor torque vectoring spec."),
    TemplateCar("Pacific", "Ion Hover-S", 2030, "SEDAN", 158_000, 720, 320, 2.8f, 1620, "ICONIC", "Magnetic street-legal concept cruiser."),
    TemplateCar("Sirocco", "Volt Hauler", 2028, "SUV", 112_000, 760, 268, 3.3f, 2340, "RARE", "Armor-glass armored EV truck."),
    TemplateCar("Bellini", "Future GT-9", 2029, "CLASSIC", 198_000, 790, 336, 2.6f, 1420, "ICONIC", "Sculpted show-floor concept edition."),
    TemplateCar("Solstice", "Aero Blade", 2030, "SUPERCAR", 315_000, 1290, 398, 1.8f, 1320, "ICONIC", "Active aero wing & plasma LED trim."),
    TemplateCar("Nordic", "Zero Coupe", 2028, "COUPE", 98_000, 560, 305, 3.2f, 1540, "STANDARD", "Clean coastal lease return, high flip margin."),
    TemplateCar("Alpen", "Stealth X9", 2028, "SUV", 128_000, 680, 290, 3.4f, 2110, "RARE", "Dual panoramic solar canopy roof."),
    TemplateCar("Valenti", "Cyber Spyder", 2029, "COUPE", 162_000, 710, 324, 2.8f, 1495, "RARE", "Showroom press car, low miles."),
    TemplateCar("Riviera", "Horizon EV", 2027, "SEDAN", 82_000, 510, 275, 3.8f, 1790, "STANDARD", "Autopilot suite freshly calibrated."),
  )

  private val paintChoices = listOf(
    Triple("Electric Cyan", 0xFF00C9E8L, 0.90f),
    Triple("Hyper Magenta", 0xFFD500F9L, 0.88f),
    Triple("Solar Gold", 0xFFFFB838L, 0.88f),
    Triple("Cosmic Obsidian", 0xFF101828L, 0.84f),
    Triple("Neon Crimson", 0xFFFF2A6DL, 0.86f),
    Triple("Liquid Chrome", 0xFFB8CCE0L, 0.96f),
    Triple("Laser Cobalt", 0xFF2962FFL, 0.88f),
    Triple("Neon Mint", 0xFF00E699L, 0.84f),
  )

  private val buyerNames = listOf(
    "Marcus Vance", "Elena Rostova", "Julian Mercer", "Sophia Chen",
    "Devon Alcott", "Claire Dubois", "Mateo Alvarez", "Hannah Lindqvist",
    "Tariq Al-Mansoor", "Nadia Kowalski", "Owen Gallagher", "Priya Nair",
  )

  private val archetypes = listOf("COLLECTOR", "BARGAIN_HUNTER", "IMPULSE", "ENTHUSIAST")

  fun generateWholesaleListings(day: Int): List<WholesaleListingEntity> {
    val rng = Random(day * 9719 + 42)
    return templates.shuffled(rng).take(6).map { car ->
      val paint = paintChoices[rng.nextInt(paintChoices.size)]
      val condition = rng.nextInt(68, 95)
      val mech = rng.nextInt(70, 96)
      val mileage = rng.nextInt(1_500, 28_000)
      val valueAdjust = (condition + mech) / 185f
      val marketVal = ((car.baseValue * valueAdjust).toLong() / 500L) * 500L
      val discount = rng.nextDouble(0.75, 0.88)
      val askPrice = ((marketVal * discount).toLong() / 500L) * 500L
      WholesaleListingEntity(
        make = car.make,
        model = car.model,
        year = car.year,
        bodyClass = car.bodyClass,
        colorName = paint.first,
        colorHex = paint.second,
        metallic = paint.third,
        roughness = rng.nextFloat().let { 0.14f + it * 0.14f },
        clearcoat = 0.98f,
        interiorHex = listOf(0xFF1A2233L, 0xFF2C1E38L, 0xFF0E2936L)[rng.nextInt(3)],
        askPrice = askPrice,
        marketValue = marketVal,
        conditionScore = condition,
        mechanicalScore = mech,
        mileageKm = mileage,
        horsepower = car.hp,
        topSpeedKmh = car.topSpeed,
        zeroToHundredSec = car.accel,
        weightKg = car.weight,
        sellerNote = car.note,
        rarity = car.rarity,
      )
    }
  }

  fun generateBuyersForVehicles(vehicles: List<VehicleEntity>, day: Int): List<BuyerNpcEntity> {
    if (vehicles.isEmpty()) return emptyList()
    val rng = Random(day * 3137 + vehicles.size * 17)
    val count = minOf(vehicles.size, 4)
    val targets = vehicles.shuffled(rng).take(count)
    val jacketColors = listOf(0xFF132238L, 0xFF3E1966L, 0xFF006B82L, 0xFF5A1E3CL, 0xFF1A2E35L, 0xFF2B2E4AL)
    val pantsColors = listOf(0xFF0E1420L, 0xFF1D2434L, 0xFF16202EL, 0xFF241D36L)
    val skinColors = listOf(0xFFD8AE8CL, 0xFFC18C68L, 0xFFE6C2A3L, 0xFF8D5D41L)

    return targets.mapIndexed { idx, car ->
      val archetype = archetypes[(idx + day) % archetypes.size]
      val budgetMult = when (archetype) {
        "COLLECTOR" -> rng.nextDouble(1.06, 1.20)
        "IMPULSE" -> rng.nextDouble(1.02, 1.14)
        "ENTHUSIAST" -> rng.nextDouble(0.98, 1.11)
        else -> rng.nextDouble(0.91, 1.03)
      }
      val bonus = (if (car.isDetailed) 1.05 else 1.0) * (if (car.isServiced) 1.04 else 1.0)
      val maxBudget = ((car.marketValue * budgetMult * bonus).toLong() / 500L) * 500L
      val openMult = when (archetype) {
        "BARGAIN_HUNTER" -> 0.80
        "COLLECTOR" -> 0.90
        "IMPULSE" -> 0.88
        else -> 0.85
      }
      val opening = ((car.marketValue * openMult).toLong() / 500L) * 500L
      val bay = bayPositions.getOrElse(car.bayIndex) { Triple(0f, 8f, 0f) }
      val side = if (idx % 2 == 0) 2.4f else -2.4f
      val spawnX = bay.first + side * kotlin.math.cos(bay.third)
      val spawnZ = bay.second + 1.8f + kotlin.math.sin(bay.third)
      BuyerNpcEntity(
        fullName = buyerNames[(idx * 3 + day) % buyerNames.size],
        archetype = archetype,
        targetVehicleId = car.id,
        jacketHex = jacketColors[rng.nextInt(jacketColors.size)],
        pantsHex = pantsColors[rng.nextInt(pantsColors.size)],
        skinHex = skinColors[rng.nextInt(skinColors.size)],
        maxBudget = maxBudget,
        openingOffer = opening,
        currentOffer = opening,
        patience = rng.nextInt(72, 95),
        interest = rng.nextInt(60, 86),
        spawnX = spawnX,
        spawnZ = spawnZ,
        facingYaw = kotlin.math.atan2(bay.first - spawnX, bay.second - spawnZ),
      )
    }
  }
}
