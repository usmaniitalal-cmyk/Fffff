package com.example.game.physics

import com.example.data.local.BuyerNpcEntity
import com.example.data.local.SeedCatalog
import com.example.data.local.VehicleEntity
import com.example.game.model.Aabb2D
import com.example.game.model.ContextPrompt
import com.example.game.model.DamageEvent
import com.example.game.model.HudTelemetry
import com.example.game.model.InputState
import com.example.game.model.PlayerPhysicsState
import com.example.game.model.RadarBlip
import com.example.game.model.RigAnimState
import com.example.game.model.RigPose
import com.example.game.model.VehiclePhysicsState
import com.example.game.model.WeatherCondition
import com.example.game.model.WeatherMode
import com.example.game.model.WorldLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Deterministic 60Hz physics simulation for third-person walking, realistic automotive dynamics
 * (6-speed torque curve, drag, wet-road tire grip, weight transfer, suspension spring,
 * handbrake drift, collision restitution & directional damage), dynamic weather, and rig animation.
 */
class PhysicsEngine {
  val player = PlayerPhysicsState()
  val input = InputState()
  val vehicles = LinkedHashMap<Long, VehiclePhysicsState>()

  @Volatile var activeVehicleId: Long? = null
  @Volatile var cameraYaw: Float = 0.25f
  @Volatile var cameraPitch: Float = 0.26f
  @Volatile var cameraShake: Float = 0f
  @Volatile var collisionImpulsePulse: Float = 0f
  @Volatile var lastImpactSpeed: Float = 0f
  @Volatile var worldTime: Float = 0f
  @Volatile var timeOfDayHours: Float = 16.8f // Natural LA coastal golden afternoon default
  @Volatile var autoTimeOfDay: Boolean = true

  // Dynamic weather simulation
  @Volatile var weatherMode: WeatherMode = WeatherMode.AUTO
  @Volatile var activeWeather: WeatherCondition = WeatherCondition.CLEAR
  @Volatile var wetness: Float = 0f // 0..1 road & car paint wetness
  @Volatile var rainIntensity: Float = 0f // 0..1 rain streak density
  @Volatile var windStrength: Float = 0.25f // 0..1 tree/rain sway
  @Volatile var lightningFlash: Float = 0f // 0..1 brief sky/ground strobe
  @Volatile var thunderPendingTimer: Float = -1f
  @Volatile var thunderTriggered: Boolean = false
  private var weatherCycleTimer = 0f
  private var lightningCooldown = 9f
  private val weatherRng = Random(42)

  @Volatile var lastDamageEvent: DamageEvent? = null

  private var accumulator = 0f
  private var snapshotTimer = 0f
  private val fixedDt = 1f / 60f

  private val playerRadius = 0.42f
  private val gearRatios = floatArrayOf(0f, 3.65f, 2.28f, 1.58f, 1.18f, 0.92f, 0.74f)
  private val gearTopSpeedsMs = floatArrayOf(12f, 16f, 26f, 38f, 52f, 68f, 92f)

  fun syncInventory(cars: List<VehicleEntity>) {
    val activeIds = cars.map { it.id }.toSet()
    vehicles.keys.retainAll(activeIds)
    cars.forEach { car ->
      if (!vehicles.containsKey(car.id)) {
        val bay = SeedCatalog.bayPositions.getOrElse(car.bayIndex) { Triple(0f, 10f, 0f) }
        val y = WorldLayout.groundHeightAt(bay.first, bay.second)
        vehicles[car.id] = VehiclePhysicsState(
          vehicleId = car.id,
          x = bay.first,
          y = y,
          z = bay.second,
          yaw = bay.third,
          damageFront = car.damageFront,
          damageRear = car.damageRear,
          damageLeft = car.damageLeft,
          damageRight = car.damageRight,
          damageGlass = car.damageGlass,
          halfLength = if (car.bodyClass == "SUV") 2.38f else 2.24f,
          halfWidth = if (car.bodyClass == "SUV") 1.08f else 1.02f,
        )
      } else {
        // Keep damage cleared when repaired via Showroom Service Bay
        val existing = vehicles[car.id]!!
        if (car.damageFront == 0f && car.damageRear == 0f && car.damageLeft == 0f &&
          car.damageRight == 0f && car.damageGlass == 0f
        ) {
          existing.damageFront = 0f
          existing.damageRear = 0f
          existing.damageLeft = 0f
          existing.damageRight = 0f
          existing.damageGlass = 0f
        }
      }
    }
  }

  fun setPlayerStart(x: Float, z: Float, yaw: Float) {
    player.x = x
    player.z = z
    player.yaw = yaw
    player.y = WorldLayout.groundHeightAt(x, z)
  }

  fun triggerCelebrate() {
    player.celebrateTimer = 2.4f
  }

  fun toggleHeadlights(): Boolean {
    val vid = activeVehicleId ?: return false
    val v = vehicles[vid] ?: return false
    v.headlightsOn = !v.headlightsOn
    return v.headlightsOn
  }

  fun toggleHazards(): Boolean {
    val vid = activeVehicleId ?: return false
    val v = vehicles[vid] ?: return false
    v.hazardLights = !v.hazardLights
    return v.hazardLights
  }

  fun enterNearestVehicle(carId: Long): Boolean {
    val v = vehicles[carId] ?: return false
    activeVehicleId = carId
    cameraYaw = v.yaw + PI.toFloat()
    cameraPitch = 0.24f
    return true
  }

  fun exitCurrentVehicle(): Pair<Long, Float>? {
    val vid = activeVehicleId ?: return null
    val v = vehicles[vid] ?: return null
    val distance = v.distanceDrivenMeters
    v.distanceDrivenMeters = 0f
    // Place player beside driver door (-X local offset)
    val cosY = cos(v.yaw)
    val sinY = sin(v.yaw)
    val exitX = v.x - cosY * 1.65f
    val exitZ = v.z + sinY * 1.65f
    player.x = exitX.coerceIn(WorldLayout.WORLD_MIN_X + 2f, WorldLayout.WORLD_MAX_X - 2f)
    player.z = exitZ.coerceIn(WorldLayout.WORLD_MIN_Z + 2f, WorldLayout.WORLD_MAX_Z - 2f)
    player.y = WorldLayout.groundHeightAt(player.x, player.z)
    player.vx = 0f
    player.vz = 0f
    player.yaw = v.yaw
    player.animState = RigAnimState.IDLE
    activeVehicleId = null
    return vid to distance
  }

  fun resetVehicleToBay(car: VehicleEntity) {
    val v = vehicles[car.id] ?: return
    val bay = SeedCatalog.bayPositions.getOrElse(car.bayIndex) { Triple(0f, 10f, 0f) }
    v.x = bay.first
    v.z = bay.second
    v.y = WorldLayout.groundHeightAt(bay.first, bay.second)
    v.yaw = bay.third
    v.vx = 0f
    v.vz = 0f
    v.speedMs = 0f
    v.forwardSpeedMs = 0f
    v.steerAngle = 0f
    v.bodyPitch = 0f
    v.bodyRoll = 0f
    v.gear = 1
    v.rpm = 950f
    v.isDrifting = false
  }

  fun step(
    rawDt: Float,
    cars: List<VehicleEntity>,
    buyers: List<BuyerNpcEntity>,
    isRoaming: Boolean,
    isDriving: Boolean,
    isNegotiating: Boolean,
    sensitivity: Float,
    onTelemetry: (HudTelemetry) -> Unit,
  ) {
    val clampedDt = rawDt.coerceIn(0f, 0.05f)
    worldTime += clampedDt
    if (autoTimeOfDay && (isRoaming || isDriving)) {
      // 1 game hour every ~30 real seconds for smooth coastal lighting transitions
      timeOfDayHours = (timeOfDayHours + clampedDt * 0.033f) % 24f
    }
    stepWeather(clampedDt, isRoaming || isDriving)

    // Consume drag-orbit camera deltas smoothly
    val yawDelta = input.cameraYawDelta
    val pitchDelta = input.cameraPitchDelta
    input.cameraYawDelta = 0f
    input.cameraPitchDelta = 0f
    if (isRoaming || isDriving) {
      cameraYaw -= yawDelta * 0.0055f * sensitivity
      cameraPitch = (cameraPitch + pitchDelta * 0.0038f * sensitivity).coerceIn(0.08f, 0.72f)
    }

    accumulator += clampedDt
    while (accumulator >= fixedDt) {
      stepFixed(fixedDt, cars, isRoaming, isDriving, isNegotiating)
      accumulator -= fixedDt
    }

    snapshotTimer += clampedDt
    if (snapshotTimer >= 0.045f) {
      snapshotTimer = 0f
      val telemetry = buildTelemetry(cars, buyers, isRoaming, isDriving)
      onTelemetry(telemetry)
    }
  }

  private fun stepFixed(
    dt: Float,
    cars: List<VehicleEntity>,
    isRoaming: Boolean,
    isDriving: Boolean,
    isNegotiating: Boolean,
  ) {
    cameraShake = max(0f, cameraShake - dt * 3.8f)
    collisionImpulsePulse = max(0f, collisionImpulsePulse - dt * 2.5f)
    lastImpactSpeed = max(0f, lastImpactSpeed - dt * 20f)

    if (player.celebrateTimer > 0f) {
      player.celebrateTimer = max(0f, player.celebrateTimer - dt)
    }

    // 1. Update vehicles
    val carMap = cars.associateBy { it.id }
    val activeId = activeVehicleId
    for (v in vehicles.values) {
      val spec = carMap[v.vehicleId] ?: continue
      if (isDriving && v.vehicleId == activeId) {
        stepDrivenVehicle(v, spec, dt)
        // Gently recenter chase camera behind car when moving and not manually orbiting
        if (abs(v.forwardSpeedMs) > 2.5f) {
          val desiredYaw = v.yaw + PI.toFloat()
          val diff = wrapAngle(desiredYaw - cameraYaw)
          cameraYaw += diff * (dt * 2.8f).coerceAtMost(1f)
        }
        // Keep player seated at car transform
        player.x = v.x
        player.y = v.y
        player.z = v.z
        player.yaw = v.yaw
        player.animState = RigAnimState.DRIVE
        player.pose = computeRigPose(RigAnimState.DRIVE, worldTime, v.steerAngle)
      } else {
        // Parked vehicle damping & gentle slope settle
        v.vx *= 0.88f
        v.vz *= 0.88f
        v.x += v.vx * dt
        v.z += v.vz * dt
        v.y = WorldLayout.groundHeightAt(v.x, v.z)
        v.speedMs = hypot(v.vx, v.vz)
        v.forwardSpeedMs = 0f
        v.rpm += (920f - v.rpm) * (dt * 4f)
        v.bodyPitch += (0f - v.bodyPitch) * (dt * 6f)
        v.bodyRoll += (0f - v.bodyRoll) * (dt * 6f)
        v.brakeLightsOn = false
        v.isDrifting = false
        // Turntable slowly rotates bay 0 showroom car when not driven
        if (spec.bayIndex == 0 && activeId != v.vehicleId) {
          v.yaw = wrapAngle(v.yaw + dt * 0.16f)
        }
      }
    }

    // 2. Vehicle vs Vehicle elastic impulse collisions
    val vList = vehicles.values.toList()
    for (i in vList.indices) {
      for (j in i + 1 until vList.size) {
        resolveVehiclePair(vList[i], vList[j])
      }
    }

    // 3. On-foot character physics
    if (!isDriving) {
      if (isRoaming) {
        stepPlayer(dt)
      } else {
        player.vx *= 0.78f
        player.vz *= 0.78f
        player.speed = hypot(player.vx, player.vz)
        val state = when {
          player.celebrateTimer > 0f -> RigAnimState.CELEBRATE
          isNegotiating -> RigAnimState.NEGOTIATE
          else -> RigAnimState.IDLE
        }
        player.animState = state
        player.animPhase += dt * if (state == RigAnimState.NEGOTIATE) 2.2f else 1.5f
        player.pose = computeRigPose(state, player.animPhase, 0f)
      }
    }
  }

  private fun stepPlayer(dt: Float) {
    val mx = input.moveX
    val my = input.moveY
    val mag = hypot(mx, my).coerceAtMost(1f)

    // Camera-relative movement basis (GTA 5 feel)
    // Camera sits behind player at (+sin(yaw), +cos(yaw)), so forward direction is (-sin, -cos)
    val forwardX = -sin(cameraYaw)
    val forwardZ = -cos(cameraYaw)
    val rightX = cos(cameraYaw)
    val rightZ = -sin(cameraYaw)

    val wishX = forwardX * (-my) + rightX * mx
    val wishZ = forwardZ * (-my) + rightZ * mx
    val maxSpeed = if (input.sprintHeld) 6.6f else 3.65f
    val accel = if (mag > 0.05f) 18.0f else 15.0f

    val targetVx = if (mag > 0.05f) wishX * (maxSpeed * mag) else 0f
    val targetVz = if (mag > 0.05f) wishZ * (maxSpeed * mag) else 0f

    player.vx += (targetVx - player.vx) * (dt * accel).coerceAtMost(1f)
    player.vz += (targetVz - player.vz) * (dt * accel).coerceAtMost(1f)
    player.x += player.vx * dt
    player.z += player.vz * dt

    // Resolve static showroom/desk/lounge/perimeter collisions
    for (box in WorldLayout.staticColliders) {
      resolveCircleAabb(playerRadius, box, player)
    }
    // Resolve collision against parked cars
    for (v in vehicles.values) {
      resolvePlayerAgainstCar(player, v)
    }

    player.x = player.x.coerceIn(WorldLayout.WORLD_MIN_X + 1.2f, WorldLayout.WORLD_MAX_X - 1.2f)
    player.z = player.z.coerceIn(WorldLayout.WORLD_MIN_Z + 1.2f, WorldLayout.WORLD_MAX_Z - 1.2f)
    player.y = WorldLayout.groundHeightAt(player.x, player.z)

    player.speed = hypot(player.vx, player.vz)
    if (player.speed > 0.2f) {
      val desiredYaw = atan2(player.vx, player.vz)
      val yawDiff = wrapAngle(desiredYaw - player.yaw)
      player.yaw = wrapAngle(player.yaw + yawDiff * (dt * 10.5f).coerceAtMost(1f))
    }

    val state = when {
      player.celebrateTimer > 0f -> RigAnimState.CELEBRATE
      player.speed > 4.6f -> RigAnimState.SPRINT
      player.speed > 0.25f -> RigAnimState.WALK
      else -> RigAnimState.IDLE
    }
    player.animState = state
    val rate = when (state) {
      RigAnimState.SPRINT -> 11.5f
      RigAnimState.WALK -> 6.8f * (player.speed / 3.4f).coerceIn(0.6f, 1.3f)
      RigAnimState.CELEBRATE -> 6.0f
      else -> 1.8f
    }
    player.animPhase += dt * rate
    player.pose = computeRigPose(state, player.animPhase, 0f)
  }

  private fun stepDrivenVehicle(v: VehiclePhysicsState, spec: VehicleEntity, dt: Float) {
    val h = com.example.game.model.VehicleHandlingSpec.forBodyClass(spec.bodyClass)
    val mass = spec.weightKg.toFloat().coerceAtLeast(1100f)
    val gravity = 9.81f
    val condBonus = 0.90f + 0.14f * (spec.mechanicalScore / 100f)
    val maxDriveForce = spec.horsepower.toFloat() * 15.8f * condBonus
    val maxSpeedMs = (spec.topSpeedKmh / 3.6f) * 0.68f

    val forwardX = sin(v.yaw)
    val forwardZ = cos(v.yaw)
    val rightX = cos(v.yaw)
    val rightZ = -sin(v.yaw)

    val vLong = v.vx * forwardX + v.vz * forwardZ
    val vLat = v.vx * rightX + v.vz * rightZ
    val absLong = abs(vLong)

    // 1. Speed-sensitive Ackermann steering with progressive arcade-sim curve
    val steerInput = input.steer.coerceIn(-1f, 1f)
    val steerSpeedScale = 1f / (1f + absLong * 0.048f + absLong * absLong * 0.00055f)
    val targetSteer = -steerInput * h.maxSteerRad * steerSpeedScale.coerceIn(0.28f, 1.0f)
    val steerResp = if (abs(steerInput) > 0.05f) 8.5f else 12.5f
    v.steerAngle += (targetSteer - v.steerAngle) * (dt * steerResp).coerceAtMost(1f)

    // 2. Smooth 6-speed automatic transmission with shift-cut torque blip
    if (v.shiftCutTimer > 0f) {
      v.shiftCutTimer = max(0f, v.shiftCutTimer - dt)
    }
    val prevGear = v.gear
    if (vLong < -0.55f && input.brake > 0.1f) {
      v.gear = -1
    } else if (vLong >= -0.35f) {
      var targetGear = 1
      for (g in 1..6) {
        if (absLong > gearTopSpeedsMs[g - 1] * 0.72f) targetGear = g
      }
      v.gear = targetGear
    }
    if (prevGear != v.gear && v.gear > prevGear && prevGear >= 1) {
      v.shiftCutTimer = 0.09f // crisp upshift cut like GTA V performance transmissions
    }

    val gearTop = if (v.gear == -1) 14f else gearTopSpeedsMs[v.gear].coerceAtLeast(12f)
    val gearFrac = (absLong / gearTop).coerceIn(0f, 1f)
    val rpmBlip = if (v.shiftCutTimer > 0f) -650f else input.throttle * 720f
    val targetRpm = 880f + gearFrac * 6900f + rpmBlip
    v.rpm += (targetRpm.coerceIn(820f, 8350f) - v.rpm) * (dt * 12f).coerceAtMost(1f)

    // 3. Dynamic normal load distribution across all 4 tires (weight transfer + aero downforce!)
    val totalWeight = mass * gravity
    val downforce = h.downforceCoeff * vLong * vLong
    val totalNormal = totalWeight + downforce
    val frontStatic = totalNormal * h.frontWeightBias
    val rearStatic = totalNormal * (1f - h.frontWeightBias)

    val longTransfer = (mass * v.prevLongAccel * h.cgHeight) / h.wheelBase
    val latTransfer = (mass * v.prevLatAccel * h.cgHeight) / h.trackWidth

    val fzFL = (frontStatic * 0.5f - longTransfer * 0.5f - latTransfer * 0.5f).coerceAtLeast(450f)
    val fzFR = (frontStatic * 0.5f - longTransfer * 0.5f + latTransfer * 0.5f).coerceAtLeast(450f)
    val fzRL = (rearStatic * 0.5f + longTransfer * 0.5f - latTransfer * 0.5f).coerceAtLeast(450f)
    val fzRR = (rearStatic * 0.5f + longTransfer * 0.5f + latTransfer * 0.5f).coerceAtLeast(450f)
    v.wheelNormalLoad[0] = fzFL
    v.wheelNormalLoad[1] = fzFR
    v.wheelNormalLoad[2] = fzRL
    v.wheelNormalLoad[3] = fzRR

    val frontLoad = fzFL + fzFR
    val rearLoad = fzRL + fzRR

    // 4. Longitudinal drive/brake forces clamped by combined tire friction budget
    val torqueCurve = if (v.gear == -1) 0.68f else gearRatios[v.gear] * 0.40f
    val shiftFactor = if (v.shiftCutTimer > 0f) 0.35f else 1.0f
    var engineForce = 0f
    if (input.throttle > 0.01f && vLong < maxSpeedMs) {
      engineForce = input.throttle * maxDriveForce * torqueCurve.coerceIn(0.42f, 1.55f) * shiftFactor
    }

    v.brakeLightsOn = input.brake > 0.06f || input.handbrake
    v.reverseLightsOn = v.gear == -1 && input.brake > 0.04f
    v.turnSignal = when {
      v.hazardLights -> 0
      input.steer < -0.35f -> -1
      input.steer > 0.35f -> 1
      else -> 0
    }
    var brakeForce = 0f
    if (input.brake > 0.01f) {
      brakeForce = if (vLong > 0.8f) {
        -input.brake * mass * 16.5f
      } else if (vLong > -14f) {
        -input.brake * maxDriveForce * 0.58f
      } else 0f
    }

    val airDrag = 0.5f * 1.225f * h.aeroDragCdA * vLong * absLong
    val rollingRes = 0.016f * totalNormal * if (absLong > 0.1f) kotlin.math.sign(vLong) else 0f
    val engineBrake = if (input.throttle < 0.02f && absLong > 1.2f) -mass * 1.45f * kotlin.math.sign(vLong) else 0f
    val handbrakeForce = if (input.handbrake) -rearLoad * 0.92f * if (absLong > 0.2f) kotlin.math.sign(vLong) else 0f else 0f

    // Wet asphalt reduces peak tire friction realistically (GTA V wet-road feel)
    val wetGripScale = 1.0f - (wetness * 0.26f)
    val maxLongGrip = (frontLoad + rearLoad) * h.tireMu * wetGripScale
    val clampedDrive = (engineForce + brakeForce + handbrakeForce).coerceIn(-maxLongGrip, maxLongGrip)
    val totalLongForce = clampedDrive - airDrag - rollingRes + engineBrake

    val aLong = totalLongForce / mass
    var nextVLong = vLong + aLong * dt
    if (input.throttle < 0.02f && input.brake < 0.02f && abs(nextVLong) < 0.18f) {
      nextVLong = 0f
    }

    // 5. Combined-slip lateral tire friction (friction circle + GTA V drift stabilizer)
    val slipAngle = abs(vLat) / (absLong + 1.8f)
    v.slipRatio = slipAngle.coerceIn(0f, 1f)
    val driveUsage = (abs(clampedDrive) / maxLongGrip.coerceAtLeast(1f)).coerceIn(0f, 0.82f)
    val lateralBudget = sqrt((1f - driveUsage * driveUsage * 0.58f).coerceAtLeast(0.22f))

    val gripBase = h.corneringStiffness * lateralBudget * wetGripScale
    val rearGripScale = if (input.handbrake) 0.28f else 1.0f
    val effectiveLatGrip = gripBase * (0.45f + 0.55f * rearGripScale)
    v.isDrifting = abs(vLat) > 2.0f && absLong > 4.2f

    val latForce = -vLat * effectiveLatGrip * mass * (rearLoad / totalNormal * 1.8f).coerceIn(0.65f, 1.2f)
    val aLat = (latForce / mass).coerceIn(-22f, 22f)
    val nextVLat = (vLat + aLat * dt).let {
      if (absLong < 0.4f && abs(it) < 0.15f) 0f else it
    }

    // 6. Bicycle yaw response + arcade-sim counter-steer damping so drifts feel silky & planted
    val reverseSign = if (vLong >= -0.05f) 1f else -1f
    val oversteerBoost = if (input.handbrake && absLong > 3.5f) 1.56f else if (v.isDrifting) 1.18f else 1.0f
    val desiredYawRate = if (absLong > 0.22f) {
      (vLong / h.wheelBase) * kotlin.math.tan(v.steerAngle) * oversteerBoost * reverseSign
    } else 0f
    val stabDamp = if (abs(steerInput) < 0.08f) 12.0f else 8.5f
    v.yawRate += (desiredYawRate - v.yawRate) * (dt * stabDamp).coerceAtMost(1f)
    v.yaw = wrapAngle(v.yaw + v.yawRate * dt)

    // Transform back to world space
    val nfX = sin(v.yaw)
    val nfZ = cos(v.yaw)
    val nrX = cos(v.yaw)
    val nrZ = -sin(v.yaw)
    v.vx = nfX * nextVLong + nrX * nextVLat
    v.vz = nfZ * nextVLong + nrZ * nextVLat

    val oldX = v.x
    val oldZ = v.z
    v.x += v.vx * dt
    v.z += v.vz * dt

    resolveVehicleStaticCollisions(v)

    // 7. Independent 4-wheel spring-damper suspension with anti-roll bar & exact ground sampling
    val halfWB = h.wheelBase * 0.5f
    val halfTW = h.trackWidth * 0.5f
    val wheelLocalOffsets = arrayOf(
      Pair(-halfTW, halfWB),  // FL
      Pair(halfTW, halfWB),   // FR
      Pair(-halfTW, -halfWB), // RL
      Pair(halfTW, -halfWB),  // RR
    )
    var avgGroundY = 0f
    val wheelGrounds = FloatArray(4)
    for (i in 0..3) {
      val (lx, lz) = wheelLocalOffsets[i]
      val wx = v.x + lx * nrX + lz * nfX
      val wz = v.z + lx * nrZ + lz * nfZ
      val gy = WorldLayout.groundHeightAt(wx, wz)
      wheelGrounds[i] = gy
      avgGroundY += gy * 0.25f
    }

    val prevY = v.y
    v.y = avgGroundY
    val heaveImpulse = (avgGroundY - prevY)

    // Compute per-wheel target compression from ground contour + longitudinal/lateral load transfer
    val targetComp = FloatArray(4)
    val loadNormScale = 1f / h.springK
    val antiRollF = (v.wheelSuspComp[0] - v.wheelSuspComp[1]) * (h.antiRollK * loadNormScale * 0.22f)
    val antiRollR = (v.wheelSuspComp[2] - v.wheelSuspComp[3]) * (h.antiRollK * loadNormScale * 0.22f)

    for (i in 0..3) {
      val roadBump = (wheelGrounds[i] - avgGroundY).coerceIn(-0.12f, 0.12f)
      val loadDelta = (v.wheelNormalLoad[i] - (totalWeight * 0.25f)) * loadNormScale
      val arb = when (i) {
        0 -> -antiRollF
        1 -> antiRollF
        2 -> -antiRollR
        else -> antiRollR
      }
      targetComp[i] = (roadBump * 0.85f + loadDelta * 0.52f + arb).coerceIn(-0.11f, 0.13f)
      val springAccel = (targetComp[i] - v.wheelSuspComp[i]) * (h.springK / (mass * 0.25f)) -
        v.wheelSuspVel[i] * (h.damperC / (mass * 0.25f))
      v.wheelSuspVel[i] = (v.wheelSuspVel[i] + springAccel * dt).coerceIn(-3.5f, 3.5f)
      v.wheelSuspComp[i] = (v.wheelSuspComp[i] + v.wheelSuspVel[i] * dt).coerceIn(-0.12f, 0.14f)
    }

    // Derive smooth chassis heave, pitch, and roll directly from the 4 solved wheel suspensions
    val frontCompAvg = (v.wheelSuspComp[0] + v.wheelSuspComp[1]) * 0.5f
    val rearCompAvg = (v.wheelSuspComp[2] + v.wheelSuspComp[3]) * 0.5f
    val leftCompAvg = (v.wheelSuspComp[0] + v.wheelSuspComp[2]) * 0.5f
    val rightCompAvg = (v.wheelSuspComp[1] + v.wheelSuspComp[3]) * 0.5f

    val targetPitch = ((frontCompAvg - rearCompAvg) / h.wheelBase * 1.45f).coerceIn(-0.085f, 0.085f)
    val targetRoll = ((leftCompAvg - rightCompAvg) / h.trackWidth * 1.55f).coerceIn(-0.105f, 0.105f)
    v.bodyPitch += (targetPitch - v.bodyPitch) * (dt * 10f).coerceAtMost(1f)
    v.bodyRoll += (targetRoll - v.bodyRoll) * (dt * 10f).coerceAtMost(1f)
    v.suspOffset = (-(frontCompAvg + rearCompAvg) * 0.35f).coerceIn(-0.09f, 0.09f)

    if (abs(heaveImpulse) > 0.02f && absLong > 5f) {
      cameraShake = max(cameraShake, 0.24f)
    }

    v.prevLongAccel = aLong.coerceIn(-20f, 20f)
    v.prevLatAccel = (v.yawRate * vLong).coerceIn(-18f, 18f)

    val stepDist = hypot(v.x - oldX, v.z - oldZ)
    v.distanceDrivenMeters += stepDist
    v.speedMs = hypot(v.vx, v.vz)
    v.forwardSpeedMs = nextVLong
    v.wheelSpinAngle = wrapAngle(v.wheelSpinAngle + (nextVLong / 0.34f) * dt)
  }

  private fun resolveCircleAabb(radius: Float, box: Aabb2D, p: PlayerPhysicsState) {
    val closestX = p.x.coerceIn(box.minX, box.maxX)
    val closestZ = p.z.coerceIn(box.minZ, box.maxZ)
    val dx = p.x - closestX
    val dz = p.z - closestZ
    val distSq = dx * dx + dz * dz
    if (distSq < radius * radius) {
      val dist = sqrt(distSq)
      if (dist > 0.0001f) {
        val push = radius - dist
        p.x += (dx / dist) * push
        p.z += (dz / dist) * push
      } else {
        // Fallback push out toward nearest edge
        p.z = box.maxZ + radius
      }
    }
  }

  private fun resolvePlayerAgainstCar(p: PlayerPhysicsState, v: VehiclePhysicsState) {
    val dx = p.x - v.x
    val dz = p.z - v.z
    val cosY = cos(-v.yaw)
    val sinY = sin(-v.yaw)
    val localX = dx * cosY - dz * sinY
    val localZ = dx * sinY + dz * cosY

    val hx = v.halfWidth + playerRadius
    val hz = v.halfLength + playerRadius
    if (abs(localX) < hx && abs(localZ) < hz) {
      val penX = hx - abs(localX)
      val penZ = hz - abs(localZ)
      var newLX = localX
      var newLZ = localZ
      if (penX < penZ) {
        newLX += if (localX >= 0) penX else -penX
      } else {
        newLZ += if (localZ >= 0) penZ else -penZ
      }
      val rCos = cos(v.yaw)
      val rSin = sin(v.yaw)
      p.x = v.x + (newLX * rCos - newLZ * rSin)
      p.z = v.z + (newLX * rSin + newLZ * rCos)
    }
  }

  private fun resolveVehicleStaticCollisions(v: VehiclePhysicsState) {
    val radius = 1.55f
    for (box in WorldLayout.staticColliders) {
      if (!box.blocksCars) continue
      val closestX = v.x.coerceIn(box.minX, box.maxX)
      val closestZ = v.z.coerceIn(box.minZ, box.maxZ)
      val dx = v.x - closestX
      val dz = v.z - closestZ
      val distSq = dx * dx + dz * dz
      if (distSq < radius * radius) {
        val dist = sqrt(distSq).coerceAtLeast(0.001f)
        val nx = dx / dist
        val nz = dz / dist
        val pen = radius - dist
        v.x += nx * pen
        v.z += nz * pen

        val vn = v.vx * nx + v.vz * nz
        if (vn < 0f) {
          val restitution = 0.28f
          v.vx -= (1f + restitution) * vn * nx
          v.vz -= (1f + restitution) * vn * nz
          val impact = abs(vn)
          if (impact > 2.2f) {
            cameraShake = max(cameraShake, (impact / 18f).coerceAtMost(0.85f))
            collisionImpulsePulse = (impact / 16f).coerceAtMost(1f)
            lastImpactSpeed = max(lastImpactSpeed, impact)
            applyDirectionalDamage(v, -nx, -nz, impact)
          }
        }
      }
    }
  }

  private fun resolveVehiclePair(a: VehiclePhysicsState, b: VehiclePhysicsState) {
    val minDist = 2.65f
    val dx = b.x - a.x
    val dz = b.z - a.z
    val distSq = dx * dx + dz * dz
    if (distSq < minDist * minDist && distSq > 0.0001f) {
      val dist = sqrt(distSq)
      val nx = dx / dist
      val nz = dz / dist
      val pen = (minDist - dist) * 0.5f
      a.x -= nx * pen
      a.z -= nz * pen
      b.x += nx * pen
      b.z += nz * pen

      val rvx = b.vx - a.vx
      val rvz = b.vz - a.vz
      val vn = rvx * nx + rvz * nz
      if (vn < 0f) {
        val impulse = -0.62f * vn
        a.vx -= impulse * nx
        a.vz -= impulse * nz
        b.vx += impulse * nx
        b.vz += impulse * nz
        val impact = abs(vn)
        if (impact > 1.8f) {
          cameraShake = max(cameraShake, (impact / 16f).coerceAtMost(0.75f))
          collisionImpulsePulse = (impact / 15f).coerceAtMost(1f)
          lastImpactSpeed = max(lastImpactSpeed, impact)
          applyDirectionalDamage(a, nx, nz, impact * 0.85f)
          applyDirectionalDamage(b, -nx, -nz, impact * 0.85f)
        }
      }
    }
  }

  private fun applyDirectionalDamage(v: VehiclePhysicsState, worldHitX: Float, worldHitZ: Float, impactSpeed: Float) {
    val severity = ((impactSpeed - 1.8f) / 16f).coerceIn(0.03f, 0.42f)
    val fX = sin(v.yaw)
    val fZ = cos(v.yaw)
    val rX = cos(v.yaw)
    val rZ = -sin(v.yaw)
    val hitFront = worldHitX * fX + worldHitZ * fZ
    val hitRight = worldHitX * rX + worldHitZ * rZ

    val df = if (hitFront > 0.25f) severity * hitFront else 0f
    val dr = if (hitFront < -0.25f) severity * (-hitFront) else 0f
    val dRi = if (hitRight > 0.25f) severity * hitRight else 0f
    val dLe = if (hitRight < -0.25f) severity * (-hitRight) else 0f
    val dGl = if (impactSpeed > 5.0f && hitFront > 0.1f) severity * 0.55f else 0f

    v.damageFront = (v.damageFront + df).coerceIn(0f, 1f)
    v.damageRear = (v.damageRear + dr).coerceIn(0f, 1f)
    v.damageLeft = (v.damageLeft + dLe).coerceIn(0f, 1f)
    v.damageRight = (v.damageRight + dRi).coerceIn(0f, 1f)
    v.damageGlass = (v.damageGlass + dGl).coerceIn(0f, 1f)

    if (df + dr + dLe + dRi + dGl > 0.02f) {
      lastDamageEvent = DamageEvent(v.vehicleId, df, dr, dLe, dRi, dGl, impactSpeed)
    }
  }

  private fun stepWeather(dt: Float, allowCycle: Boolean) {
    // Lightning decay & delayed thunder audio trigger
    lightningFlash = max(0f, lightningFlash - dt * 4.2f)
    if (thunderPendingTimer > 0f) {
      thunderPendingTimer -= dt
      if (thunderPendingTimer <= 0f) {
        thunderTriggered = true
        thunderPendingTimer = -1f
      }
    }

    val targetWeather = when (weatherMode) {
      WeatherMode.AUTO -> {
        if (allowCycle) {
          weatherCycleTimer += dt
          if (weatherCycleTimer > 65f) {
            weatherCycleTimer = 0f
            val order = WeatherCondition.entries
            activeWeather = order[(activeWeather.ordinal + 1) % order.size]
          }
        }
        activeWeather
      }
      WeatherMode.CLEAR -> WeatherCondition.CLEAR
      WeatherMode.OVERCAST -> WeatherCondition.OVERCAST
      WeatherMode.RAIN -> WeatherCondition.RAIN
      WeatherMode.STORM -> WeatherCondition.STORM
      WeatherMode.FOG -> WeatherCondition.FOG
    }
    activeWeather = targetWeather

    val targetRain = when (targetWeather) {
      WeatherCondition.RAIN -> 0.72f
      WeatherCondition.STORM -> 1.0f
      else -> 0f
    }
    val targetWet = when (targetWeather) {
      WeatherCondition.RAIN -> 0.88f
      WeatherCondition.STORM -> 1.0f
      WeatherCondition.FOG -> 0.28f
      WeatherCondition.OVERCAST -> 0.08f
      WeatherCondition.CLEAR -> 0f
    }
    val targetWind = when (targetWeather) {
      WeatherCondition.STORM -> 1.0f
      WeatherCondition.RAIN -> 0.65f
      WeatherCondition.OVERCAST -> 0.42f
      WeatherCondition.FOG -> 0.22f
      WeatherCondition.CLEAR -> 0.25f
    }
    rainIntensity += (targetRain - rainIntensity) * (dt * 0.65f).coerceAtMost(1f)
    // Roads get wet quickly in rain and dry slower under coastal sun
    val wetRate = if (targetWet > wetness) 0.35f else 0.09f
    wetness += (targetWet - wetness) * (dt * wetRate).coerceAtMost(1f)
    windStrength += (targetWind - windStrength) * (dt * 0.6f).coerceAtMost(1f)

    if (targetWeather == WeatherCondition.STORM) {
      lightningCooldown -= dt
      if (lightningCooldown <= 0f) {
        lightningFlash = 1.0f
        thunderPendingTimer = 0.65f + weatherRng.nextFloat() * 1.4f
        lightningCooldown = 6.5f + weatherRng.nextFloat() * 8.5f
      }
    } else {
      lightningCooldown = 5.0f
    }
  }

  fun computeRigPose(state: RigAnimState, phase: Float, steer: Float): RigPose {
    return when (state) {
      RigAnimState.IDLE -> {
        val breath = sin(phase)
        RigPose(
          animState = state,
          cyclePhase = phase,
          torsoBob = breath * 0.015f,
          leftArmPitch = 0.06f + breath * 0.03f,
          rightArmPitch = -0.06f - breath * 0.03f,
          leftForearmPitch = -0.18f,
          rightForearmPitch = -0.18f,
          headYaw = sin(phase * 0.4f) * 0.14f,
        )
      }
      RigAnimState.WALK -> {
        val s = sin(phase)
        val c = cos(phase)
        RigPose(
          animState = state,
          cyclePhase = phase,
          torsoBob = abs(s) * 0.045f,
          torsoPitch = 0.07f,
          torsoTwist = s * 0.14f,
          leftArmPitch = -s * 0.52f,
          rightArmPitch = s * 0.52f,
          leftForearmPitch = -0.25f - max(0f, s) * 0.35f,
          rightForearmPitch = -0.25f - max(0f, -s) * 0.35f,
          leftLegPitch = s * 0.58f,
          rightLegPitch = -s * 0.58f,
          leftShinPitch = max(0f, -c) * 0.52f,
          rightShinPitch = max(0f, c) * 0.52f,
        )
      }
      RigAnimState.SPRINT -> {
        val s = sin(phase)
        val c = cos(phase)
        RigPose(
          animState = state,
          cyclePhase = phase,
          torsoBob = abs(s) * 0.085f,
          torsoPitch = 0.24f,
          torsoTwist = s * 0.22f,
          leftArmPitch = -s * 0.92f,
          rightArmPitch = s * 0.92f,
          leftForearmPitch = -0.95f,
          rightForearmPitch = -0.95f,
          leftLegPitch = s * 0.95f,
          rightLegPitch = -s * 0.95f,
          leftShinPitch = max(0f, -c) * 0.92f,
          rightShinPitch = max(0f, c) * 0.92f,
        )
      }
      RigAnimState.DRIVE -> RigPose(
        animState = state,
        torsoPitch = -0.10f,
        leftArmPitch = -0.95f - steer * 0.22f,
        rightArmPitch = -0.95f + steer * 0.22f,
        leftForearmPitch = -0.55f,
        rightForearmPitch = -0.55f,
        leftLegPitch = -1.15f,
        rightLegPitch = -1.15f,
        leftShinPitch = 1.05f,
        rightShinPitch = 1.05f,
      )
      RigAnimState.NEGOTIATE -> {
        val g = sin(phase)
        RigPose(
          animState = state,
          torsoBob = abs(g) * 0.01f,
          headPitch = sin(phase * 1.4f) * 0.08f,
          leftArmPitch = -0.45f + g * 0.22f,
          rightArmPitch = -0.62f - g * 0.28f,
          leftForearmPitch = -0.78f,
          rightForearmPitch = -0.68f + cos(phase) * 0.24f,
        )
      }
      RigAnimState.CELEBRATE -> {
        val j = abs(sin(phase))
        RigPose(
          animState = state,
          torsoBob = j * 0.16f,
          leftArmPitch = -2.4f + sin(phase * 2f) * 0.2f,
          rightArmPitch = -2.4f - sin(phase * 2f) * 0.2f,
          leftForearmPitch = -0.2f,
          rightForearmPitch = -0.2f,
        )
      }
    }
  }

  private fun buildTelemetry(
    cars: List<VehicleEntity>,
    buyers: List<BuyerNpcEntity>,
    isRoaming: Boolean,
    isDriving: Boolean,
  ): HudTelemetry {
    val activeId = activeVehicleId
    val activeCar = activeId?.let { vehicles[it] }
    val prompt = if (isRoaming) findContextPrompt(cars, buyers) else ContextPrompt.None

    val blips = mutableListOf<RadarBlip>()
    blips += RadarBlip(WorldLayout.DESK_X, WorldLayout.DESK_Z, "DESK")
    vehicles.values.forEach { v ->
      blips += RadarBlip(v.x, v.z, if (v.vehicleId == activeId) "ACTIVE_CAR" else "CAR")
    }
    buyers.forEach { b ->
      if (b.active) blips += RadarBlip(b.spawnX, b.spawnZ, "BUYER")
    }

    return HudTelemetry(
      playerX = if (isDriving && activeCar != null) activeCar.x else player.x,
      playerZ = if (isDriving && activeCar != null) activeCar.z else player.z,
      playerYaw = if (isDriving && activeCar != null) activeCar.yaw else player.yaw,
      speedKmh = activeCar?.let { (it.speedMs * 3.6f).toInt() } ?: 0,
      gear = activeCar?.gear ?: 1,
      rpmFraction = activeCar?.let { ((it.rpm - 800f) / 7400f).coerceIn(0f, 1f) } ?: 0f,
      isDrifting = activeCar?.isDrifting ?: false,
      headlightsOn = activeCar?.headlightsOn ?: true,
      turnSignal = activeCar?.turnSignal ?: 0,
      hazardLights = activeCar?.hazardLights ?: false,
      activeDamagePercent = ((activeCar?.totalDamage() ?: 0f) * 100f).toInt().coerceIn(0, 100),
      weather = activeWeather,
      wetness = wetness,
      lightningFlash = lightningFlash,
      prompt = prompt,
      blips = blips,
      cameraYaw = cameraYaw,
      collisionPulse = collisionImpulsePulse,
      timeOfDayHours = timeOfDayHours,
    )
  }

  private fun findContextPrompt(
    cars: List<VehicleEntity>,
    buyers: List<BuyerNpcEntity>,
  ): ContextPrompt {
    val carMap = cars.associateBy { it.id }

    // Highest priority: nearby buyer NPC
    var bestBuyer: BuyerNpcEntity? = null
    var bestBuyerDist = 3.6f
    for (b in buyers) {
      if (!b.active) continue
      val d = hypot(player.x - b.spawnX, player.z - b.spawnZ)
      if (d < bestBuyerDist) {
        bestBuyerDist = d
        bestBuyer = b
      }
    }
    if (bestBuyer != null) {
      val targetCar = carMap[bestBuyer.targetVehicleId]
      return ContextPrompt.BuyerNear(
        buyerId = bestBuyer.id,
        buyerName = bestBuyer.fullName,
        vehicleTitle = targetCar?.let { "${it.make} ${it.model}" } ?: "Vehicle",
        offer = bestBuyer.currentOffer,
      )
    }

    // Dealer desk inside showroom
    if (hypot(player.x - WorldLayout.DESK_X, player.z - WorldLayout.DESK_Z) < 3.4f) {
      return ContextPrompt.DealerDesk
    }

    // Nearby vehicle
    var bestCar: VehiclePhysicsState? = null
    var bestCarDist = 4.2f
    for (v in vehicles.values) {
      val d = hypot(player.x - v.x, player.z - v.z)
      if (d < bestCarDist) {
        bestCarDist = d
        bestCar = v
      }
    }
    if (bestCar != null) {
      val spec = carMap[bestCar.vehicleId] ?: return ContextPrompt.None
      return ContextPrompt.VehicleNear(
        vehicleId = spec.id,
        title = "${spec.year} ${spec.make} ${spec.model}",
        price = spec.marketValue,
        bayIndex = spec.bayIndex,
      )
    }

    return ContextPrompt.None
  }

  companion object {
    fun wrapAngle(angle: Float): Float {
      var a = angle
      val twoPi = (2.0 * PI).toFloat()
      while (a > PI.toFloat()) a -= twoPi
      while (a < -PI.toFloat()) a += twoPi
      return a
    }
  }
}
