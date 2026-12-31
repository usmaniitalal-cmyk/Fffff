package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BuyerNpcEntity
import com.example.data.local.VehicleEntity
import com.example.data.repository.GameRepository
import com.example.ui.NegotiationUiState
import com.example.ui.theme.AlertTerracotta
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ChampagneGoldBright
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.Limestone
import com.example.ui.theme.LimestoneMuted
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianGlassStrong
import com.example.ui.theme.PacificTeal
import com.example.ui.theme.PacificTealLight
import com.example.ui.theme.ProfitEmerald

@Composable
fun TitleOverlay(
  hasSave: Boolean,
  cash: Long,
  dayNumber: Int,
  soundEnabled: Boolean,
  onContinue: () -> Unit,
  onNewGame: () -> Unit,
  onToggleSound: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.horizontalGradient(
          colors = listOf(Color(0xD20F1216), Color(0x6612151A), Color(0x0E000000))
        )
      )
      .padding(horizontal = 36.dp, vertical = 28.dp),
  ) {
    // Top-right sound toggle
    IconButton(
      onClick = onToggleSound,
      modifier = Modifier
        .align(Alignment.TopEnd)
        .testTag("title_sound_toggle")
        .clip(CircleShape)
        .background(ObsidianGlassStrong)
        .border(1.dp, HairlineBorder, CircleShape),
    ) {
      Icon(
        imageVector = if (soundEnabled) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
        contentDescription = "Toggle audio",
        tint = ChampagneGoldBright,
        modifier = Modifier.size(22.dp),
      )
    }

    // Left-aligned editorial hero block letting the sunlit coastal showroom shine on the right
    Column(
      modifier = Modifier
        .align(Alignment.CenterStart)
        .widthIn(max = 440.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .clip(RoundedCornerShape(20.dp))
          .background(ChampagneGold.copy(alpha = 0.16f))
          .border(1.dp, ChampagneGold.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
          .padding(horizontal = 12.dp, vertical = 5.dp),
      ) {
        Text(
          text = "LOS ANGELES COASTAL • 200 MODELS INTEGRATED",
          style = MaterialTheme.typography.labelSmall,
          color = ChampagneGoldBright,
          letterSpacing = 1.4.sp,
          fontWeight = FontWeight.Bold,
        )
      }
      Text(
        text = "SOLSTICE\nMOTORS",
        style = MaterialTheme.typography.displayLarge.copy(lineHeight = 46.sp),
        color = Limestone,
      )
      Text(
        text = "Curate a sunlit Los Angeles coastal showroom. Walk the travertine terrace, drive the oceanfront boulevard in changing weather, negotiate deals face-to-face, and swap from 200 bundled 3D models.",
        style = MaterialTheme.typography.bodyLarge,
        color = LimestoneMuted,
      )
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
          onClick = onContinue,
          colors = ButtonDefaults.buttonColors(
            containerColor = ChampagneGold,
            contentColor = ObsidianBase,
          ),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.heightIn(min = 50.dp).testTag("title_play_button"),
        ) {
          Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (hasSave) "CONTINUE • DAY $dayNumber" else "ENTER SHOWROOM",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
          )
        }
        if (hasSave) {
          OutlinedButton(
            onClick = onNewGame,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Limestone),
            border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.heightIn(min = 50.dp).testTag("title_new_button"),
          ) {
            Text("NEW LOT", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
      if (hasSave) {
        Text(
          text = "Balance: \$${GameRepository.formatMoney(cash)} • Instant Offline Launch",
          style = MaterialTheme.typography.labelMedium,
          color = ChampagneGoldBright,
        )
      }
    }
  }
}

@Composable
fun InspectCarSheet(
  car: VehicleEntity,
  cash: Long,
  onClose: () -> Unit,
  onDetail: () -> Unit,
  onService: () -> Unit,
  onRepair: () -> Unit = {},
  onDrive: () -> Unit,
  onResetBay: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val dmgPct = car.totalDamagePercent
  val repairCost = (950L + dmgPct * 68L).coerceAtMost(8_500L)
  Box(modifier = modifier.fillMaxSize().padding(20.dp)) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = ObsidianGlassStrong,
      border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .widthIn(min = 310.dp, max = 380.dp)
        .testTag("inspect_sheet"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(
              text = "${car.year} • BAY ${car.bayIndex + 1} • ${car.bodyClass}",
              style = MaterialTheme.typography.labelSmall,
              color = ChampagneGoldBright,
            )
            Text(
              text = "${car.make} ${car.model}",
              style = MaterialTheme.typography.headlineMedium,
              color = Limestone,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(onClick = onClose, modifier = Modifier.testTag("inspect_close_button")) {
            Icon(Icons.Filled.Close, contentDescription = "Close inspection", tint = LimestoneMuted)
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .size(16.dp)
              .clip(CircleShape)
              .background(Color(car.colorHex))
              .border(1.dp, HairlineBorder, CircleShape)
          )
          Text(car.colorName, style = MaterialTheme.typography.bodyMedium, color = LimestoneMuted)
          Text("• ${GameRepository.formatMoney(car.mileageKm.toLong())} km", style = MaterialTheme.typography.bodyMedium, color = LimestoneMuted)
        }

        // Spec tiles
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          SpecTile("POWER", "${car.horsepower} HP", Modifier.weight(1f))
          SpecTile("0–100", "${car.zeroToHundredSec}s", Modifier.weight(1f))
          SpecTile("TOP", "${car.topSpeedKmh} km/h", Modifier.weight(1f))
        }

        // Condition, Mechanical & Bodywork Integrity bars
        ScoreBar("Body & Paint", car.conditionScore, ChampagneGold)
        ScoreBar("Mechanical", car.mechanicalScore, PacificTealLight)
        val integrity = (100 - dmgPct).coerceIn(0, 100)
        ScoreBar(
          if (dmgPct > 0) "Chassis & Glass ($dmgPct% dmg)" else "Chassis & Glass (Pristine)",
          integrity,
          when {
            dmgPct == 0 -> ProfitEmerald
            dmgPct < 35 -> CautionAmber
            else -> AlertTerracotta
          },
        )

        HorizontalDivider(color = HairlineBorder)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Column {
            Text("ACQUIRED FOR", style = MaterialTheme.typography.labelSmall, color = LimestoneMuted)
            Text("\$${GameRepository.formatMoney(car.purchasePrice)}", style = MaterialTheme.typography.titleMedium, color = Limestone)
          }
          Column(horizontalAlignment = Alignment.End) {
            Text("EST. MARKET", style = MaterialTheme.typography.labelSmall, color = ProfitEmerald)
            Text("\$${GameRepository.formatMoney(car.marketValue)}", style = MaterialTheme.typography.titleMedium, color = ProfitEmerald)
          }
        }

        // Detail & Service prep buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onDetail,
            enabled = !car.isDetailed && cash >= 2_400L,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("inspect_detail_button"),
          ) {
            Icon(
              if (car.isDetailed) Icons.Filled.CheckCircle else Icons.Filled.AutoAwesome,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              if (car.isDetailed) "DETAILED" else "DETAIL \$2.4K",
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
            )
          }
          OutlinedButton(
            onClick = onService,
            enabled = !car.isServiced && cash >= 3_800L,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("inspect_service_button"),
          ) {
            Icon(
              if (car.isServiced) Icons.Filled.CheckCircle else Icons.Filled.Build,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              if (car.isServiced) "CERTIFIED" else "SERVICE \$3.8K",
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
            )
          }
        }

        if (dmgPct > 0) {
          OutlinedButton(
            onClick = onRepair,
            enabled = cash >= repairCost,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CautionAmber),
            border = androidx.compose.foundation.BorderStroke(1.dp, CautionAmber.copy(alpha = 0.8f)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("inspect_repair_button"),
          ) {
            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              "REPAIR BODY & GLASS • \$${GameRepository.formatMoney(repairCost)}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = onDrive,
            colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("inspect_drive_button"),
          ) {
            Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("TEST DRIVE", style = MaterialTheme.typography.labelLarge)
          }
          IconButton(
            onClick = onResetBay,
            modifier = Modifier
              .clip(RoundedCornerShape(12.dp))
              .background(ObsidianElevated)
              .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
              .testTag("inspect_reset_bay_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = "Reset car to bay", tint = Limestone)
          }
        }
      }
    }
  }
}

@Composable
fun NegotiateOverlay(
  neg: NegotiationUiState,
  buyer: BuyerNpcEntity,
  car: VehicleEntity,
  onAskChange: (Long) -> Unit,
  onPitch: (String) -> Unit,
  onSendCounter: () -> Unit,
  onAcceptOffer: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val minAsk = (car.marketValue * 0.72f).toLong().coerceAtLeast(10_000L)
  val maxAsk = (car.marketValue * 1.32f).toLong().coerceAtLeast(minAsk + 5_000L)

  Box(modifier = modifier.fillMaxSize().padding(18.dp)) {
    // Top-left buyer badge keeping center open for 3D player/buyer/car two-shot
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = ObsidianGlassStrong,
      border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
      modifier = Modifier.align(Alignment.TopStart).widthIn(max = 310.dp),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(buyer.fullName, style = MaterialTheme.typography.titleMedium, color = Limestone)
            Text(
              buyer.archetype.replace('_', ' '),
              style = MaterialTheme.typography.labelSmall,
              color = PacificTealLight,
            )
          }
          Text(
            text = "${car.make} ${car.model}",
            style = MaterialTheme.typography.labelSmall,
            color = ChampagneGoldBright,
          )
        }
        ScoreBar(
          "Patience",
          buyer.patience,
          when {
            buyer.patience > 55 -> ProfitEmerald
            buyer.patience > 28 -> CautionAmber
            else -> AlertTerracotta
          },
        )
        ScoreBar("Interest", buyer.interest, PacificTealLight)
      }
    }

    // Right-hand bargaining console
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = ObsidianGlassStrong,
      border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .widthIn(min = 320.dp, max = 390.dp)
        .testTag("negotiation_panel"),
    ) {
      Column(
        modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("NEGOTIATION", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldBright)
          IconButton(onClick = onClose, modifier = Modifier.testTag("negotiation_close_button")) {
            Icon(Icons.Filled.Close, contentDescription = "End negotiation", tint = LimestoneMuted)
          }
        }

        // Buyer quote bubble
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianElevated)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        ) {
          Text(neg.buyerMessage, style = MaterialTheme.typography.bodyLarge, color = Limestone)
        }

        AnimatedVisibility(visible = neg.closedWon || neg.closedLost) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val won = neg.closedWon
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (won) ProfitEmerald.copy(alpha = 0.22f) else AlertTerracotta.copy(alpha = 0.22f),
              border = androidx.compose.foundation.BorderStroke(1.dp, if (won) ProfitEmerald else AlertTerracotta),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(Modifier.padding(12.dp)) {
                Text(
                  if (won) "DEAL CLOSED!" else "BUYER WALKED AWAY",
                  style = MaterialTheme.typography.titleMedium,
                  color = if (won) ProfitEmerald else AlertTerracotta,
                )
                if (won) {
                  val sign = if (neg.lastProfit >= 0) "+" else ""
                  Text(
                    "Net Profit: $sign\$${GameRepository.formatMoney(neg.lastProfit)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Limestone,
                  )
                }
              }
            }
            Button(
              onClick = onClose,
              colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("negotiation_done_button"),
            ) {
              Text("RETURN TO SHOWROOM", style = MaterialTheme.typography.labelLarge)
            }
          }
        }

        if (!neg.closedWon && !neg.closedLost) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
              Text("BUYER OFFER", style = MaterialTheme.typography.labelSmall, color = PacificTealLight)
              Text("\$${GameRepository.formatMoney(buyer.currentOffer)}", style = MaterialTheme.typography.titleMedium, color = Limestone)
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("YOUR ASK", style = MaterialTheme.typography.labelSmall, color = ChampagneGoldBright)
              Text("\$${GameRepository.formatMoney(neg.askPrice)}", style = MaterialTheme.typography.titleMedium, color = ChampagneGoldBright)
            }
          }

          Slider(
            value = neg.askPrice.coerceIn(minAsk, maxAsk).toFloat(),
            onValueChange = { onAskChange(((it.toLong()) / 500L) * 500L) },
            valueRange = minAsk.toFloat()..maxAsk.toFloat(),
            colors = SliderDefaults.colors(
              thumbColor = ChampagneGoldBright,
              activeTrackColor = ChampagneGold,
              inactiveTrackColor = HairlineBorder,
            ),
            modifier = Modifier.testTag("negotiation_price_slider"),
          )

          // Talking-point pitch chips
          Text("PITCH HIGHLIGHTS", style = MaterialTheme.typography.labelSmall, color = LimestoneMuted)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PitchChip("Paint", buyer.pitchedDetailing, { onPitch("DETAIL") }, Modifier.weight(1f))
            PitchChip("Miles", buyer.pitchedMileage, { onPitch("MILEAGE") }, Modifier.weight(1f))
            PitchChip("Service", buyer.pitchedDrive, { onPitch("SERVICE") }, Modifier.weight(1f))
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onAcceptOffer,
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = ProfitEmerald),
              border = androidx.compose.foundation.BorderStroke(1.dp, ProfitEmerald),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("negotiation_accept_button"),
            ) {
              Text("ACCEPT \$${buyer.currentOffer / 1000}K", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            Button(
              onClick = onSendCounter,
              colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("negotiation_counter_button"),
            ) {
              Icon(Icons.Filled.Handshake, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("COUNTER", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PitchChip(label: String, used: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(if (used) Color(0x331F242B) else PacificTeal.copy(alpha = 0.25f))
      .border(1.dp, if (used) HairlineBorder else PacificTealLight, RoundedCornerShape(10.dp))
      .clickable(enabled = !used, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = if (used) "✓ $label" else label,
      style = MaterialTheme.typography.labelSmall,
      color = if (used) LimestoneMuted else Limestone,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun SpecTile(label: String, value: String, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .background(ObsidianElevated)
      .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
      .padding(vertical = 8.dp, horizontal = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = LimestoneMuted)
    Text(value, style = MaterialTheme.typography.titleSmall, color = Limestone, fontWeight = FontWeight.Bold)
  }
}

@Composable
fun ScoreBar(label: String, score: Int, color: Color) {
  Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = LimestoneMuted)
      Text("$score%", style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
    }
    LinearProgressIndicator(
      progress = { (score / 100f).coerceIn(0f, 1f) },
      color = color,
      trackColor = HairlineBorder,
      modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
    )
  }
}
