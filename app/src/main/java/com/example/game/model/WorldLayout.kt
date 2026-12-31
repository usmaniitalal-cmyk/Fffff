package com.example.game.model

data class Aabb2D(
  val minX: Float,
  val maxX: Float,
  val minZ: Float,
  val maxZ: Float,
  val blocksCamera: Boolean = true,
  val blocksCars: Boolean = true,
  val label: String = "",
)

/**
 * Single source of truth for dealership architecture, bays, desk, roads, and collision boxes.
 * Coordinate convention: +X = East, -X = West, +Z = South (toward Ocean), -Z = North (inland cliffs), +Y = Up.
 */
object WorldLayout {
  const val SHOWROOM_DECK_HEIGHT = 0.14f
  const val SHOWROOM_MIN_X = -12.0f
  const val SHOWROOM_MAX_X = 12.0f
  const val SHOWROOM_MIN_Z = -8.5f
  const val SHOWROOM_MAX_Z = 4.5f

  const val DESK_X = 0.0f
  const val DESK_Z = -6.2f

  const val ROAD_BOULEVARD_Z = 29.0f
  const val ROAD_BACK_Z = -34.0f
  const val ROAD_HALF_WIDTH = 5.5f
  const val OCEAN_START_Z = 41.0f

  // World playable bounds (keeps cars on coastal headland)
  const val WORLD_MIN_X = -68.0f
  const val WORLD_MAX_X = 68.0f
  const val WORLD_MIN_Z = -48.0f
  const val WORLD_MAX_Z = 38.5f

  val staticColliders: List<Aabb2D> = listOf(
    // Showroom back wall
    Aabb2D(-12.2f, 12.2f, -8.8f, -8.2f, blocksCamera = true, label = "back_wall"),
    // Showroom west wall
    Aabb2D(-12.2f, -11.6f, -8.6f, 4.7f, blocksCamera = true, label = "west_wall"),
    // Showroom east wall
    Aabb2D(11.6f, 12.2f, -8.6f, 4.7f, blocksCamera = true, label = "east_wall"),
    // Front glass wing walls (wide central portal open x in [-4.5, 4.5])
    Aabb2D(-12.2f, -4.5f, 4.2f, 4.8f, blocksCamera = true, label = "front_west_glass"),
    Aabb2D(4.5f, 12.2f, 4.2f, 4.8f, blocksCamera = true, label = "front_east_glass"),
    // Reception desk
    Aabb2D(-2.4f, 2.4f, -6.9f, -5.6f, blocksCamera = false, label = "desk"),
    // West & east lounge sofa sets
    Aabb2D(-10.8f, -8.5f, 0.8f, 3.3f, blocksCamera = false, label = "lounge_west"),
    Aabb2D(8.5f, 10.8f, 0.8f, 3.3f, blocksCamera = false, label = "lounge_east"),
    // Structural exterior columns
    Aabb2D(-16.5f, -15.5f, 4.2f, 5.2f, blocksCamera = true, label = "col_w"),
    Aabb2D(15.5f, 16.5f, 4.2f, 5.2f, blocksCamera = true, label = "col_e"),
    // Coastal seawall guardrail separating highway from beach/ocean
    Aabb2D(-70.0f, 70.0f, 38.6f, 39.8f, blocksCamera = false, label = "seawall"),
    // North cliff boundary wall
    Aabb2D(-70.0f, 70.0f, -49.5f, -48.0f, blocksCamera = false, label = "north_cliff"),
    // West/East boundary walls
    Aabb2D(-69.5f, -68.0f, -49.5f, 40.0f, blocksCamera = false, label = "west_bound"),
    Aabb2D(68.0f, 69.5f, -49.5f, 40.0f, blocksCamera = false, label = "east_bound"),
  )

  // Scenic tree placement positions (palm & cypress) around plaza and coastal loop
  val palmPositions: List<Triple<Float, Float, Float>> = listOf(
    Triple(-18.5f, 16.0f, 1.0f),
    Triple(-18.8f, 4.0f, 1.12f),
    Triple(-17.5f, -8.0f, 0.95f),
    Triple(18.5f, 16.0f, 1.05f),
    Triple(18.8f, 4.0f, 0.92f),
    Triple(17.5f, -8.0f, 1.15f),
    Triple(-34.0f, 35.8f, 1.1f),
    Triple(-16.0f, 35.8f, 1.02f),
    Triple(2.0f, 35.8f, 1.18f),
    Triple(20.0f, 35.8f, 1.0f),
    Triple(38.0f, 35.8f, 1.08f),
    Triple(-46.0f, 22.0f, 1.05f),
    Triple(46.0f, 22.0f, 1.10f),
    Triple(-44.0f, -24.0f, 0.96f),
    Triple(44.0f, -24.0f, 1.08f),
  )

  val cypressPositions: List<Triple<Float, Float, Float>> = listOf(
    Triple(-15.0f, -12.5f, 1.0f),
    Triple(-8.0f, -13.5f, 1.12f),
    Triple(0.0f, -14.0f, 0.95f),
    Triple(8.0f, -13.5f, 1.08f),
    Triple(15.0f, -12.5f, 1.02f),
    Triple(-26.0f, -16.0f, 1.15f),
    Triple(26.0f, -16.0f, 1.10f),
    Triple(-28.0f, 8.0f, 0.95f),
    Triple(28.0f, 8.0f, 1.0f),
  )

  val planterPositions: List<Pair<Float, Float>> = listOf(
    Pair(-5.4f, 5.8f),
    Pair(5.4f, 5.8f),
    Pair(-10.8f, -7.2f),
    Pair(10.8f, -7.2f),
    Pair(-14.2f, 16.5f),
    Pair(14.2f, 16.5f),
  )

  // Road loop waypoints (x, z) used by minimap & coastal track geometry
  val loopWaypoints: List<Pair<Float, Float>> = listOf(
    Pair(-48f, 29f),
    Pair(48f, 29f),
    Pair(57f, 20f),
    Pair(57f, -25f),
    Pair(48f, -34f),
    Pair(-48f, -34f),
    Pair(-57f, -25f),
    Pair(-57f, 20f),
  )

  // Warm LA coastal streetlamps along boulevard, avenues & beachfront promenade
  val streetLampPositions: List<Pair<Float, Float>> = listOf(
    Pair(-42f, 23.0f), Pair(-24f, 23.0f), Pair(-10f, 23.0f), Pair(10f, 23.0f), Pair(24f, 23.0f), Pair(42f, 23.0f),
    Pair(-42f, 35.0f), Pair(-18f, 35.0f), Pair(0f, 35.0f), Pair(18f, 35.0f), Pair(42f, 35.0f),
    Pair(-51f, 10f), Pair(-51f, -10f), Pair(-51f, -28f),
    Pair(51f, 10f), Pair(51f, -10f), Pair(51f, -28f),
    Pair(-30f, -28.0f), Pair(0f, -28.0f), Pair(30f, -28.0f),
  )

  // Curated puddles along boulevard curbs & plaza apron (visible only during Rain/Storm!)
  val puddlePositions: List<Triple<Float, Float, Float>> = listOf(
    Triple(-18f, 27.6f, 2.8f),
    Triple(4.5f, 30.8f, 3.2f),
    Triple(26f, 28.4f, 2.4f),
    Triple(-34f, 30.2f, 2.6f),
    Triple(-8.2f, 16.5f, 2.1f),
    Triple(9.4f, 14.8f, 2.0f),
    Triple(-55.2f, 2.0f, 2.5f),
    Triple(55.4f, -6.5f, 2.6f),
    Triple(-12f, -32.8f, 2.7f),
    Triple(18f, -35.0f, 2.9f),
  )

  // Coastal building district (x, z, width, depth, height, style: 0=stucco villa, 1=glass office, 2=retail storefront)
  data class CityBlock(val x: Float, val z: Float, val w: Float, val d: Float, val h: Float, val style: Int)

  val cityBlocks: List<CityBlock> = listOf(
    // West avenue mid-century coastal villas & storefronts
    CityBlock(-38f, 6f, 11f, 9f, 7.5f, 0),
    CityBlock(-38f, -9f, 12f, 10f, 9.2f, 2),
    CityBlock(-38f, -21f, 10f, 8f, 8.0f, 0),
    // East avenue boutique storefronts & luxury residences
    CityBlock(38f, 6f, 11f, 9f, 7.2f, 2),
    CityBlock(38f, -9f, 12f, 10f, 10.5f, 0),
    CityBlock(38f, -21f, 10f, 8f, 8.6f, 2),
    // North skyline district (Century City / Santa Monica inspired coastal towers & low-rises)
    CityBlock(-54f, -52f, 15f, 11f, 22f, 1),
    CityBlock(-34f, -50f, 13f, 10f, 14f, 0),
    CityBlock(-16f, -55f, 16f, 12f, 32f, 1),
    CityBlock(4f, -56f, 14f, 11f, 26f, 1),
    CityBlock(24f, -52f, 15f, 11f, 18f, 0),
    CityBlock(44f, -54f, 16f, 12f, 34f, 1),
    CityBlock(62f, -48f, 12f, 10f, 16f, 2),
    // Far flanking blocks outside road loop for horizon depth
    CityBlock(-76f, 12f, 12f, 16f, 12f, 2),
    CityBlock(-76f, -14f, 12f, 14f, 18f, 1),
    CityBlock(76f, 12f, 12f, 16f, 11f, 0),
    CityBlock(76f, -14f, 12f, 14f, 20f, 1),
  )

  fun groundHeightAt(x: Float, z: Float): Float {
    val inShowroomX = x in SHOWROOM_MIN_X..SHOWROOM_MAX_X
    val inShowroomZ = z in SHOWROOM_MIN_Z..SHOWROOM_MAX_Z
    if (inShowroomX && inShowroomZ) return SHOWROOM_DECK_HEIGHT
    // Smooth ramp in front of portal
    if (x in -5.0f..5.0f && z in SHOWROOM_MAX_Z..(SHOWROOM_MAX_Z + 2.8f)) {
      val t = 1f - ((z - SHOWROOM_MAX_Z) / 2.8f).coerceIn(0f, 1f)
      return SHOWROOM_DECK_HEIGHT * t
    }
    return 0f
  }
}
