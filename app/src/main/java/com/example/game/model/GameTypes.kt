package com.example.game.model

import com.example.data.local.BuyerNpcEntity
import com.example.data.local.VehicleEntity
import kotlin.math.roundToLong

enum class GameMode {
  PRELOAD,
  TITLE,
  ROAMING,
  DRIVING,
  INSPECT,
  NEGOTIATE,
  DESK,
}

enum class DrivingCameraMode(val label: String) {
  CHASE("Chase"),
  LOW("Dynamic Low"),
  HOOD("Bonnet"),
}

enum class RigAnimState {
  IDLE,
  WALK,
  SPRINT,
  DRIVE,
  NEGOTIATE,
  CELEBRATE,
}

data class RigPose(
  val animState: RigAnimState = RigAnimState.IDLE,
  val cyclePhase: Float = 0f,
  val torsoBob: Float = 0f,
  val torsoPitch: Float = 0f,
  val torsoTwist: Float = 0f,
  val headYaw: Float = 0f,
  val headPitch: Float = 0f,
  val leftArmPitch: Float = 0f,
  val rightArmPitch: Float = 0f,
  val leftForearmPitch: Float = 0f,
  val rightForearmPitch: Float = 0f,
  val leftLegPitch: Float = 0f,
  val rightLegPitch: Float = 0f,
  val leftShinPitch: Float = 0f,
  val rightShinPitch: Float = 0f,
)

data class PlayerPhysicsState(
  var x: Float = 0f,
  var y: Float = WorldLayout.SHOWROOM_DECK_HEIGHT,
  var z: Float = 11.5f,
  var vx: Float = 0f,
  var vz: Float = 0f,
  var yaw: Float = 0f,
  var speed: Float = 0f,
  var animPhase: Float = 0f,
  var animState: RigAnimState = RigAnimState.IDLE,
  var celebrateTimer: Float = 0f,
  var pose: RigPose = RigPose(),
)

data class VehicleHandlingSpec(
  val frontWeightBias: Float, // e.g., 0.44 for mid-engine supercar, 0.57 for SUV
  val cgHeight: Float,
  val wheelBase: Float,
  val trackWidth: Float,
  val springK: Float,
  val damperC: Float,
  val antiRollK: Float,
  val tireMu: Float,
  val corneringStiffness: Float,
  val aeroDragCdA: Float,
  val downforceCoeff: Float,
  val maxSteerRad: Float,
) {
  companion object {
    fun forBodyClass(bodyClass: String): VehicleHandlingSpec = when (bodyClass) {
      "SUPERCAR" -> VehicleHandlingSpec(
        frontWeightBias = 0.44f, cgHeight = 0.42f, wheelBase = 2.78f, trackWidth = 1.84f,
        springK = 48_000f, damperC = 5_200f, antiRollK = 14_000f,
        tireMu = 1.40f, corneringStiffness = 10.6f, aeroDragCdA = 0.62f, downforceCoeff = 1.15f, maxSteerRad = 0.50f,
      )
      "COUPE" -> VehicleHandlingSpec(
        frontWeightBias = 0.52f, cgHeight = 0.49f, wheelBase = 2.74f, trackWidth = 1.76f,
        springK = 38_000f, damperC = 4_400f, antiRollK = 11_000f,
        tireMu = 1.26f, corneringStiffness = 9.0f, aeroDragCdA = 0.68f, downforceCoeff = 0.55f, maxSteerRad = 0.54f,
      )
      "SUV" -> VehicleHandlingSpec(
        frontWeightBias = 0.57f, cgHeight = 0.78f, wheelBase = 2.96f, trackWidth = 1.92f,
        springK = 34_000f, damperC = 4_600f, antiRollK = 9_500f,
        tireMu = 1.08f, corneringStiffness = 7.4f, aeroDragCdA = 0.98f, downforceCoeff = 0.20f, maxSteerRad = 0.52f,
      )
      "CLASSIC" -> VehicleHandlingSpec(
        frontWeightBias = 0.51f, cgHeight = 0.52f, wheelBase = 2.66f, trackWidth = 1.66f,
        springK = 24_000f, damperC = 3_100f, antiRollK = 6_200f,
        tireMu = 0.98f, corneringStiffness = 6.6f, aeroDragCdA = 0.80f, downforceCoeff = 0.08f, maxSteerRad = 0.56f,
      )
      else -> VehicleHandlingSpec( // SEDAN
        frontWeightBias = 0.55f, cgHeight = 0.55f, wheelBase = 2.86f, trackWidth = 1.78f,
        springK = 31_000f, damperC = 4_000f, antiRollK = 8_800f,
        tireMu = 1.14f, corneringStiffness = 8.1f, aeroDragCdA = 0.72f, downforceCoeff = 0.25f, maxSteerRad = 0.54f,
      )
    }
  }
}

enum class WeatherCondition(val label: String) {
  CLEAR("Clear"),
  OVERCAST("Overcast"),
  RAIN("Rain"),
  STORM("Storm"),
  FOG("Coastal Fog"),
}

enum class WeatherMode(val id: String, val label: String) {
  AUTO("AUTO", "Auto Cycle"),
  CLEAR("CLEAR", "Clear"),
  OVERCAST("OVERCAST", "Overcast"),
  RAIN("RAIN", "Rain"),
  STORM("STORM", "Thunderstorm"),
  FOG("FOG", "Coastal Fog");

  companion object {
    fun fromId(id: String?): WeatherMode = entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
  }
}

data class DamageEvent(
  val vehicleId: Long,
  val frontDelta: Float,
  val rearDelta: Float,
  val leftDelta: Float,
  val rightDelta: Float,
  val glassDelta: Float,
  val impactSpeed: Float,
)

data class VehiclePhysicsState(
  val vehicleId: Long,
  var x: Float,
  var y: Float,
  var z: Float,
  var yaw: Float,
  var vx: Float = 0f,
  var vz: Float = 0f,
  var yawRate: Float = 0f,
  var speedMs: Float = 0f,
  var forwardSpeedMs: Float = 0f,
  var steerAngle: Float = 0f,
  var wheelSpinAngle: Float = 0f,
  var gear: Int = 1, // -1 = R, 1..6
  var rpm: Float = 950f,
  var shiftCutTimer: Float = 0f,
  var bodyPitch: Float = 0f,
  var bodyRoll: Float = 0f,
  var suspOffset: Float = 0f,
  var suspVel: Float = 0f,
  var prevLongAccel: Float = 0f,
  var prevLatAccel: Float = 0f,
  val wheelSuspComp: FloatArray = FloatArray(4), // FL, FR, RL, RR visual/physical compression (m)
  val wheelSuspVel: FloatArray = FloatArray(4),
  val wheelNormalLoad: FloatArray = FloatArray(4), // Newtons per tire
  var slipRatio: Float = 0f,
  var isDrifting: Boolean = false,
  var headlightsOn: Boolean = true,
  var brakeLightsOn: Boolean = false,
  var reverseLightsOn: Boolean = false,
  var turnSignal: Int = 0, // -1 left, 0 off, 1 right
  var hazardLights: Boolean = false,
  var damageFront: Float = 0f,
  var damageRear: Float = 0f,
  var damageLeft: Float = 0f,
  var damageRight: Float = 0f,
  var damageGlass: Float = 0f,
  var distanceDrivenMeters: Float = 0f,
  val halfLength: Float = 2.25f,
  val halfWidth: Float = 1.02f,
) {
  fun totalDamage(): Float =
    ((damageFront + damageRear + damageLeft + damageRight) * 0.2f + damageGlass * 0.2f).coerceIn(0f, 1f)
}

data class InputState(
  @Volatile var moveX: Float = 0f,
  @Volatile var moveY: Float = 0f,
  @Volatile var sprintHeld: Boolean = false,
  @Volatile var throttle: Float = 0f,
  @Volatile var brake: Float = 0f,
  @Volatile var steer: Float = 0f,
  @Volatile var handbrake: Boolean = false,
  @Volatile var cameraYawDelta: Float = 0f,
  @Volatile var cameraPitchDelta: Float = 0f,
)

sealed interface ContextPrompt {
  data object None : ContextPrompt
  data class VehicleNear(val vehicleId: Long, val title: String, val price: Long, val bayIndex: Int) : ContextPrompt
  data class BuyerNear(val buyerId: Long, val buyerName: String, val vehicleTitle: String, val offer: Long) : ContextPrompt
  data object DealerDesk : ContextPrompt
}

data class RadarBlip(
  val x: Float,
  val z: Float,
  val kind: String, // "CAR", "BUYER", "DESK", "ACTIVE_CAR"
)

data class HudTelemetry(
  val playerX: Float = 0f,
  val playerZ: Float = 11.5f,
  val playerYaw: Float = 0f,
  val speedKmh: Int = 0,
  val gear: Int = 1,
  val rpmFraction: Float = 0.12f,
  val isDrifting: Boolean = false,
  val headlightsOn: Boolean = true,
  val turnSignal: Int = 0,
  val hazardLights: Boolean = false,
  val activeDamagePercent: Int = 0,
  val weather: WeatherCondition = WeatherCondition.CLEAR,
  val wetness: Float = 0f,
  val lightningFlash: Float = 0f,
  val prompt: ContextPrompt = ContextPrompt.None,
  val blips: List<RadarBlip> = emptyList(),
  val cameraYaw: Float = 0f,
  val collisionPulse: Float = 0f,
  val timeOfDayHours: Float = 16.8f,
)

sealed interface NegotiationOutcome {
  data class Counter(val buyer: BuyerNpcEntity, val reply: String, val patienceDelta: Int) : NegotiationOutcome
  data class Accepted(val buyer: BuyerNpcEntity, val agreedPrice: Long, val reply: String) : NegotiationOutcome
  data class WalkAway(val buyer: BuyerNpcEntity, val reply: String) : NegotiationOutcome
}

object NegotiationEngine {
  fun evaluateOffer(
    buyer: BuyerNpcEntity,
    car: VehicleEntity,
    askPrice: Long,
  ): NegotiationOutcome {
    val ratioToMax = askPrice.toFloat() / buyer.maxBudget.coerceAtLeast(1L).toFloat()
    val ratioToOffer = askPrice.toFloat() / buyer.currentOffer.coerceAtLeast(1L).toFloat()

    // Instant accept when asking <= current offer or within close margin of maxBudget with high interest
    if (askPrice <= buyer.currentOffer || (ratioToMax <= 0.99f && buyer.interest >= 55)) {
      return NegotiationOutcome.Accepted(
        buyer = buyer.copy(currentOffer = askPrice),
        agreedPrice = askPrice,
        reply = when (buyer.archetype) {
          "COLLECTOR" -> "Fair value for a clean spec. Let's draw up the papers."
          "IMPULSE" -> "Love the stance in this sunset light — sold!"
          else -> "You've got a deal. I'm taking the keys today."
        },
      )
    }

    // Overreach check
    val patienceDrop = when {
      ratioToMax > 1.28f -> 38
      ratioToMax > 1.15f -> 26
      ratioToMax > 1.07f -> 18
      ratioToOffer > 1.14f -> 14
      else -> 9
    }
    val nextPatience = (buyer.patience - patienceDrop).coerceAtLeast(0)
    if (nextPatience <= 0 || ratioToMax > 1.38f) {
      return NegotiationOutcome.WalkAway(
        buyer = buyer.copy(patience = 0, active = false),
        reply = "We're too far apart on this ${car.model}. I'll keep looking along the coast.",
      )
    }

    // Raise counter offer gradually toward max budget
    val raiseFraction = when (buyer.archetype) {
      "COLLECTOR" -> 0.42f
      "IMPULSE" -> 0.36f
      "ENTHUSIAST" -> 0.30f
      else -> 0.22f
    }
    val targetGap = (askPrice - buyer.currentOffer).coerceAtLeast(0L)
    val nextOfferRaw = buyer.currentOffer + (targetGap * raiseFraction).roundToLong()
    val cappedOffer = minOf(buyer.maxBudget, ((nextOfferRaw / 500L) * 500L).coerceAtLeast(buyer.currentOffer))

    val reply = when {
      ratioToMax > 1.15f -> "That's well above my ceiling. Best I can push right now is \$${format(cappedOffer)}."
      cappedOffer >= buyer.maxBudget -> "I'm stretching to my absolute limit at \$${format(cappedOffer)}. Meet me there?"
      else -> "I appreciate the presentation. How about \$${format(cappedOffer)} and we shake on it?"
    }
    return NegotiationOutcome.Counter(
      buyer = buyer.copy(currentOffer = cappedOffer, patience = nextPatience),
      reply = reply,
      patienceDelta = -patienceDrop,
    )
  }

  fun applyPitch(
    buyer: BuyerNpcEntity,
    car: VehicleEntity,
    pitchType: String,
  ): Pair<BuyerNpcEntity, String> {
    return when (pitchType) {
      "DETAIL" -> {
        if (buyer.pitchedDetailing) return buyer to "You already mentioned the paint finish."
        if (car.isDetailed) {
          val boost = (car.marketValue * 0.03f).roundToLong().let { (it / 500L) * 500L }
          val nextOffer = minOf(buyer.maxBudget + 3000L, buyer.currentOffer + boost)
          buyer.copy(
            pitchedDetailing = true,
            interest = (buyer.interest + 14).coerceAtMost(100),
            patience = (buyer.patience + 8).coerceAtMost(100),
            maxBudget = buyer.maxBudget + 3000L,
            currentOffer = nextOffer,
          ) to "That ceramic depth really pops in the golden light. Fair point."
        } else {
          buyer.copy(
            pitchedDetailing = true,
            patience = (buyer.patience - 10).coerceAtLeast(5),
          ) to "Honestly, I can still spot swirl marks on the hood."
        }
      }
      "MILEAGE" -> {
        if (buyer.pitchedMileage) return buyer to "Noted the odometer earlier."
        val isLow = if (car.bodyClass == "CLASSIC") car.mileageKm < 75_000 else car.mileageKm < 22_000
        if (isLow) {
          val boost = (car.marketValue * 0.025f).roundToLong().let { (it / 500L) * 500L }
          buyer.copy(
            pitchedMileage = true,
            interest = (buyer.interest + 12).coerceAtMost(100),
            patience = (buyer.patience + 6).coerceAtMost(100),
            maxBudget = buyer.maxBudget + 2500L,
            currentOffer = minOf(buyer.maxBudget + 2500L, buyer.currentOffer + boost),
          ) to "Low miles like that are getting rare. I respect that."
        } else {
          buyer.copy(
            pitchedMileage = true,
            interest = (buyer.interest - 4).coerceAtLeast(15),
          ) to "It's been driven plenty — priced right, it's still appealing."
        }
      }
      else -> {
        if (buyer.pitchedDrive) return buyer to "Already heard about the test run."
        if (car.isServiced) {
          val boost = (car.marketValue * 0.03f).roundToLong().let { (it / 500L) * 500L }
          buyer.copy(
            pitchedDrive = true,
            interest = (buyer.interest + 15).coerceAtMost(100),
            patience = (buyer.patience + 10).coerceAtMost(100),
            maxBudget = buyer.maxBudget + 3500L,
            currentOffer = minOf(buyer.maxBudget + 3500L, buyer.currentOffer + boost),
          ) to "Certified mechanical inspection takes the risk right off the table."
        } else {
          buyer.copy(
            pitchedDrive = true,
            patience = (buyer.patience - 8).coerceAtLeast(5),
          ) to "I'd feel better if your shop had certified the brakes first."
        }
      }
    }
  }

  private fun format(amount: Long): String =
    amount.toString().reversed().chunked(3).joinToString(",").reversed()
}
