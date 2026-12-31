package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.HudTelemetry
import com.example.game.model.WorldLayout
import com.example.ui.theme.AlertTerracotta
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.Limestone
import com.example.ui.theme.LimestoneMuted
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.PacificTealLight
import com.example.ui.theme.ProfitEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Full-screen gesture drag layer for GTA 5-style third-person camera orbit.
 */
@Composable
fun CameraOrbitLayer(
  onDelta: (dx: Float, dy: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          onDelta(dragAmount.x, dragAmount.y)
        }
      }
  )
}

/**
 * Translucent floating virtual thumbstick driving character velocity directly with zero lag.
 */
@Composable
fun VirtualThumbstick(
  onVector: (x: Float, y: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var knobX by remember { mutableFloatStateOf(0f) }
  var knobY by remember { mutableFloatStateOf(0f) }
  var active by remember { mutableStateOf(false) }

  Box(
    modifier = modifier
      .size(124.dp)
      .testTag("virtual_joystick")
      .pointerInput(Unit) {
        val maxR = size.width * 0.36f
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          active = true
          val center = Offset(size.width / 2f, size.height / 2f)
          fun update(pos: Offset) {
            val dx = pos.x - center.x
            val dy = pos.y - center.y
            val dist = hypot(dx, dy)
            val clamped = dist.coerceAtMost(maxR)
            val nx = if (dist > 0.001f) dx / dist else 0f
            val ny = if (dist > 0.001f) dy / dist else 0f
            knobX = nx * clamped
            knobY = ny * clamped
            onVector((knobX / maxR).coerceIn(-1f, 1f), (knobY / maxR).coerceIn(-1f, 1f))
          }
          update(down.position)
          do {
            val event = awaitPointerEvent()
            val p = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!p.pressed) break
            p.consume()
            update(p.position)
          } while (true)
          active = false
          knobX = 0f
          knobY = 0f
          onVector(0f, 0f)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val c = Offset(size.width / 2f, size.height / 2f)
      val outerR = size.minDimension * 0.45f
      drawCircle(
        color = if (active) Color(0x40121417) else Color(0x28121417),
        radius = outerR,
        center = c,
      )
      drawCircle(
        color = if (active) ChampagneGoldBright.copy(alpha = 0.85f) else HairlineBorder,
        radius = outerR,
        center = c,
        style = Stroke(width = 1.6.dp.toPx()),
      )
      // Directional ticks
      for (i in 0 until 4) {
        val a = i * (PI / 2.0).toFloat()
        val p1 = Offset(c.x + cos(a) * (outerR - 10.dp.toPx()), c.y + sin(a) * (outerR - 10.dp.toPx()))
        val p2 = Offset(c.x + cos(a) * (outerR - 3.dp.toPx()), c.y + sin(a) * (outerR - 3.dp.toPx()))
        drawLine(Limestone.copy(alpha = 0.45f), p1, p2, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
      }
      // Thumb knob
      val kc = Offset(c.x + knobX, c.y + knobY)
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            if (active) ChampagneGoldBright else Limestone.copy(alpha = 0.90f),
            if (active) ChampagneGold else Color(0xCC6E747B),
          ),
          center = kc,
          radius = 22.dp.toPx(),
        ),
        radius = 22.dp.toPx(),
        center = kc,
      )
      drawCircle(
        color = Color(0x66000000),
        radius = 22.dp.toPx(),
        center = kc,
        style = Stroke(width = 1.5.dp.toPx()),
      )
    }
  }
}

/**
 * Tactile press-and-hold button for GAS, BRAKE, DRIFT, STEER, or SPRINT.
 */
@Composable
fun HoldControlButton(
  label: String,
  icon: ImageVector? = null,
  accent: Color = ChampagneGold,
  testTag: String,
  onPressChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var pressed by remember { mutableStateOf(false) }

  Box(
    modifier = modifier
      .testTag(testTag)
      .clip(RoundedCornerShape(18.dp))
      .background(if (pressed) accent.copy(alpha = 0.36f) else ObsidianGlass)
      .border(
        width = if (pressed) 1.8.dp else 1.dp,
        color = if (pressed) accent else HairlineBorder,
        shape = RoundedCornerShape(18.dp),
      )
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          pressed = true
          onPressChange(true)
          do {
            val event = awaitPointerEvent()
            val p = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!p.pressed) break
            p.consume()
          } while (true)
          pressed = false
          onPressChange(false)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (pressed) accent else Limestone,
          modifier = Modifier.size(22.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (pressed) accent else LimestoneMuted,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

/**
 * Smooth thumb-controlled horizontal steering wheel strip for optional precision steering.
 */
@Composable
fun SteerWheelSlider(
  onSteer: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var frac by remember { mutableFloatStateOf(0f) }
  Box(
    modifier = modifier
      .width(156.dp)
      .height(58.dp)
      .testTag("steer_wheel_slider")
      .clip(RoundedCornerShape(29.dp))
      .background(ObsidianGlass)
      .border(1.dp, HairlineBorder, RoundedCornerShape(29.dp))
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          fun update(x: Float) {
            val f = ((x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
            frac = f
            onSteer(f)
          }
          update(down.position.x)
          do {
            val ev = awaitPointerEvent()
            val p = ev.changes.firstOrNull { it.id == down.id } ?: break
            if (!p.pressed) break
            p.consume()
            update(p.position.x)
          } while (true)
          frac = 0f
          onSteer(0f)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
      val cy = size.height / 2f
      drawLine(HairlineBorder, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
      drawLine(
        ChampagneGold,
        Offset(size.width / 2f, cy),
        Offset(size.width / 2f + frac * (size.width / 2f - 12.dp.toPx()), cy),
        strokeWidth = 5.dp.toPx(),
        cap = StrokeCap.Round,
      )
      drawCircle(
        color = ChampagneGoldBright,
        radius = 12.dp.toPx(),
        center = Offset(size.width / 2f + frac * (size.width / 2f - 12.dp.toPx()), cy),
      )
    }
  }
}

/**
 * GTA 5-inspired circular minimap radar showing the coastal highway loop, ocean edge,
 * showroom footprint, player heading cone, owned vehicles, active buyers, and dealer desk.
 */
@Composable
fun CircularRadarMinimap(
  telemetry: HudTelemetry,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .size(108.dp)
      .clip(CircleShape)
      .background(Color(0xD414181D))
      .border(1.5.dp, ChampagneGold.copy(alpha = 0.72f), CircleShape)
      .padding(4.dp),
  ) {
    Canvas(modifier = Modifier.fillMaxSize().clip(CircleShape)) {
      val w = size.width
      val h = size.height
      val cx = w / 2f
      val cy = h / 2f
      val scale = 1.15f
      val pxPerMeter = (size.minDimension / 78f) * scale

      fun toRadar(wx: Float, wz: Float): Offset {
        val dx = (wx - telemetry.playerX) * pxPerMeter
        val dz = (wz - telemetry.playerZ) * pxPerMeter
        return Offset(cx + dx, cy + dz)
      }

      // Ocean strip south of z = 40
      val oceanTop = toRadar(0f, WorldLayout.OCEAN_START_Z).y
      drawRect(
        color = Color(0xFF1F4D66),
        topLeft = Offset(0f, oceanTop),
        size = Size(w, (h - oceanTop).coerceAtLeast(0f)),
      )

      // Coastal boulevard loop outline
      val loopPts = WorldLayout.loopWaypoints.map { toRadar(it.first, it.second) }
      if (loopPts.size >= 4) {
        val roadPath = Path().apply {
          moveTo(loopPts[0].x, loopPts[0].y)
          loopPts.drop(1).forEach { lineTo(it.x, it.y) }
          close()
        }
        drawPath(roadPath, color = Color(0xFF3A414A), style = Stroke(width = 7.dp.toPx()))
        drawPath(roadPath, color = LimestoneMuted.copy(alpha = 0.55f), style = Stroke(width = 1.0.dp.toPx()))
      }

      // Showroom building footprint
      val srTL = toRadar(WorldLayout.SHOWROOM_MIN_X, WorldLayout.SHOWROOM_MIN_Z)
      val srBR = toRadar(WorldLayout.SHOWROOM_MAX_X, WorldLayout.SHOWROOM_MAX_Z)
      drawRoundRect(
        color = Color(0xAA4D5A66),
        topLeft = srTL,
        size = Size(srBR.x - srTL.x, srBR.y - srTL.y),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
      )

      // Blips
      telemetry.blips.forEach { blip ->
        val pos = toRadar(blip.x, blip.z)
        when (blip.kind) {
          "DESK" -> drawCircle(ChampagneGoldBright, radius = 3.6.dp.toPx(), center = pos)
          "BUYER" -> drawCircle(PacificTealLight, radius = 3.5.dp.toPx(), center = pos)
          "ACTIVE_CAR" -> drawCircle(ProfitEmerald, radius = 4.2.dp.toPx(), center = pos)
          else -> drawRect(
            color = Limestone,
            topLeft = Offset(pos.x - 2.6.dp.toPx(), pos.y - 2.6.dp.toPx()),
            size = Size(5.2.dp.toPx(), 5.2.dp.toPx()),
          )
        }
      }

      // Subtle camera view cone & player directional arrow at center
      rotate(degrees = -Math.toDegrees(telemetry.playerYaw.toDouble()).toFloat() + 180f, pivot = Offset(cx, cy)) {
        val arrow = Path().apply {
          moveTo(cx, cy - 6.dp.toPx())
          lineTo(cx + 4.5.dp.toPx(), cy + 5.dp.toPx())
          lineTo(cx, cy + 2.5.dp.toPx())
          lineTo(cx - 4.5.dp.toPx(), cy + 5.dp.toPx())
          close()
        }
        drawPath(arrow, color = ChampagneGoldBright)
      }
    }
    Text(
      text = "N",
      fontSize = 9.sp,
      fontWeight = FontWeight.Bold,
      color = ChampagneGoldBright,
      modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp),
    )
  }
}

/**
 * Editorial speedometer arc shown cleanly while driving.
 */
@Composable
fun SpeedometerCluster(
  speedKmh: Int,
  gear: Int,
  rpmFraction: Float,
  isDrifting: Boolean,
  turnSignal: Int = 0,
  hazardLights: Boolean = false,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .size(116.dp)
      .clip(CircleShape)
      .background(ObsidianGlass)
      .border(1.dp, HairlineBorder, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
      val stroke = 6.dp.toPx()
      drawArc(
        color = HairlineBorder,
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )
      val activeColor = when {
        rpmFraction > 0.85f -> AlertTerracotta
        isDrifting -> CautionAmber
        else -> ChampagneGoldBright
      }
      drawArc(
        color = activeColor,
        startAngle = 135f,
        sweepAngle = 270f * rpmFraction.coerceIn(0.03f, 1f),
        useCenter = false,
        style = Stroke(width = stroke, cap = StrokeCap.Round),
      )
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      if (hazardLights || turnSignal != 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
          Text(
            text = "◀",
            fontSize = 10.sp,
            color = if (hazardLights || turnSignal < 0) CautionAmber else LimestoneMuted.copy(alpha = 0.25f),
          )
          Text(
            text = "▶",
            fontSize = 10.sp,
            color = if (hazardLights || turnSignal > 0) CautionAmber else LimestoneMuted.copy(alpha = 0.25f),
          )
        }
      }
      Text(
        text = speedKmh.toString(),
        style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
        color = Limestone,
      )
      Text(
        text = "KM/H",
        style = MaterialTheme.typography.labelSmall,
        color = LimestoneMuted,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(top = 2.dp),
      ) {
        Text(
          text = if (gear == -1) "R" else "G$gear",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = ChampagneGoldBright,
        )
        if (isDrifting) {
          Text(
            text = "SLIP",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = CautionAmber,
          )
        }
      }
    }
  }
}
