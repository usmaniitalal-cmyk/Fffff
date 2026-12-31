package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.diagnostics.AppErrorReporter
import com.example.diagnostics.DiagnosticEntry
import com.example.diagnostics.DiagnosticSeverity
import com.example.render.RenderStatus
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
import com.example.ui.theme.PacificTealLight
import com.example.ui.theme.ProfitEmerald
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

@Composable
fun RenderStatusPill(
  status: RenderStatus,
  safeMode: Boolean,
  modifier: Modifier = Modifier,
) {
  val label = when (status) {
    RenderStatus.Initializing -> if (safeMode) "Starting Safe Mode 3D…" else "Initializing 3D showroom…"
    is RenderStatus.Loading -> "${status.phase} (${status.completed}/${status.total})"
    RenderStatus.Ready, is RenderStatus.Error -> return
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ObsidianGlassStrong,
    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.55f)),
    modifier = modifier.testTag("render_status_pill"),
  ) {
    Column(
      modifier = Modifier
        .widthIn(min = 210.dp, max = 300.dp)
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CircularProgressIndicator(
          strokeWidth = 2.dp,
          color = ChampagneGoldBright,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = Limestone,
          maxLines = 1,
        )
      }
      if (status is RenderStatus.Loading) {
        LinearProgressIndicator(
          progress = { status.progress },
          color = ChampagneGoldBright,
          trackColor = HairlineBorder,
          modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp)),
        )
      }
    }
  }
}

@Composable
fun RecoveryOverlayCard(
  title: String,
  message: String,
  detail: String?,
  isRenderError: Boolean,
  onRetryStandard: () -> Unit,
  onRetrySafeMode: () -> Unit,
  onOpenDiagnostics: () -> Unit,
  onDismiss: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ObsidianGlassStrong,
    border = BorderStroke(1.dp, if (isRenderError) AlertTerracotta.copy(alpha = 0.8f) else CautionAmber.copy(alpha = 0.8f)),
    modifier = modifier
      .widthIn(min = 300.dp, max = 460.dp)
      .testTag("recovery_overlay_card"),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = null,
            tint = if (isRenderError) AlertTerracotta else CautionAmber,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Limestone,
            fontWeight = FontWeight.Bold,
          )
        }
        if (onDismiss != null) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("recovery_dismiss_button"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Dismiss notice", tint = LimestoneMuted)
          }
        }
      }

      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = LimestoneMuted,
      )

      if (!detail.isNullOrBlank()) {
        Text(
          text = detail,
          style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
          color = ChampagneGoldBright,
          maxLines = 3,
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianElevated)
            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onRetrySafeMode,
          colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("recovery_safe_mode_button"),
        ) {
          Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("SAFE MODE", style = MaterialTheme.typography.labelLarge)
        }
        OutlinedButton(
          onClick = onRetryStandard,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = Limestone),
          border = BorderStroke(1.dp, HairlineBorder),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("recovery_retry_button"),
        ) {
          Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("RETRY 3D", style = MaterialTheme.typography.labelLarge)
        }
      }

      OutlinedButton(
        onClick = onOpenDiagnostics,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = PacificTealLight),
        border = BorderStroke(1.dp, PacificTealLight.copy(alpha = 0.55f)),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("recovery_diagnostics_button"),
      ) {
        Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("DIAGNOSTICS & LOG", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
fun DiagnosticsBadgeButton(
  hasWarning: Boolean,
  safeMode: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = ObsidianGlassStrong,
    border = BorderStroke(
      1.dp,
      when {
        hasWarning -> AlertTerracotta.copy(alpha = 0.8f)
        safeMode -> CautionAmber.copy(alpha = 0.7f)
        else -> HairlineBorder
      },
    ),
    modifier = modifier
      .heightIn(min = 48.dp)
      .testTag("diagnostics_badge_button"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = if (hasWarning) Icons.Filled.Warning else Icons.Filled.Shield,
        contentDescription = "Open diagnostics",
        tint = when {
          hasWarning -> AlertTerracotta
          safeMode -> CautionAmber
          else -> PacificTealLight
        },
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = when {
          hasWarning -> "DIAGNOSTICS"
          safeMode -> "SAFE MODE"
          else -> "LOG"
        },
        style = MaterialTheme.typography.labelSmall,
        color = Limestone,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun DiagnosticsDialog(
  entries: List<DiagnosticEntry>,
  previousCrash: String?,
  safeModeEnabled: Boolean,
  renderStatus: RenderStatus,
  dataError: String?,
  onToggleSafeMode: (Boolean) -> Unit,
  onClearCrashNotice: () -> Unit,
  onRetryEngine: (Boolean) -> Unit,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  var copied by remember { mutableStateOf(false) }

  Dialog(
    onDismissRequest = onClose,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = ObsidianGlassStrong,
      border = BorderStroke(1.dp, HairlineBorder),
      modifier = Modifier
        .padding(20.dp)
        .widthIn(min = 320.dp, max = 600.dp)
        .fillMaxWidth()
        .testTag("diagnostics_dialog"),
    ) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Diagnostics & Recovery", style = MaterialTheme.typography.headlineSmall, color = Limestone)
          IconButton(onClick = onClose, modifier = Modifier.testTag("diagnostics_close_button")) {
            Icon(Icons.Filled.Close, contentDescription = "Close diagnostics", tint = LimestoneMuted)
          }
        }

        // Status summary
        val statusText = when (renderStatus) {
          RenderStatus.Initializing -> "Initializing"
          is RenderStatus.Loading -> "Loading: ${renderStatus.phase} (${renderStatus.completed}/${renderStatus.total})"
          RenderStatus.Ready -> "Ready"
          is RenderStatus.Error -> "Error: ${renderStatus.message}"
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = ObsidianElevated,
          border = BorderStroke(1.dp, HairlineBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("3D Engine: $statusText", style = MaterialTheme.typography.bodyMedium, color = Limestone)
            if (!dataError.isNullOrBlank()) {
              Text("Storage Alert: $dataError", style = MaterialTheme.typography.bodySmall, color = AlertTerracotta)
            }
          }
        }

        // Safe Mode toggle
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianElevated)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text("Safe Mode 3D", style = MaterialTheme.typography.titleSmall, color = Limestone)
            Text(
              "Uses lightweight PBR models and disables heavy post-processing for maximum compatibility.",
              style = MaterialTheme.typography.bodySmall,
              color = LimestoneMuted,
            )
          }
          Switch(
            checked = safeModeEnabled,
            onCheckedChange = onToggleSafeMode,
            modifier = Modifier.testTag("diagnostics_safe_mode_switch"),
          )
        }

        if (!previousCrash.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = AlertTerracotta.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, AlertTerracotta.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("Previous Crash Report", style = MaterialTheme.typography.labelLarge, color = AlertTerracotta)
                OutlinedButton(
                  onClick = onClearCrashNotice,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("diagnostics_clear_crash_button"),
                ) {
                  Text("CLEAR", style = MaterialTheme.typography.labelSmall)
                }
              }
              Text(
                text = previousCrash,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = Limestone,
                maxLines = 8,
              )
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              val report = AppErrorReporter.buildReportText()
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              cm?.setPrimaryClip(ClipData.newPlainText("Solstice Diagnostics", report))
              copied = true
            },
            colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("diagnostics_copy_button"),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (copied) "COPIED" else "COPY REPORT", style = MaterialTheme.typography.labelLarge)
          }
          OutlinedButton(
            onClick = { onRetryEngine(safeModeEnabled) },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Limestone),
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("diagnostics_restart_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("RESTART 3D", style = MaterialTheme.typography.labelLarge)
          }
        }

        HorizontalDivider(color = HairlineBorder)
        Text("Recent Events (${entries.size})", style = MaterialTheme.typography.labelLarge, color = ChampagneGoldBright)

        if (entries.isEmpty()) {
          Text("No events recorded yet.", style = MaterialTheme.typography.bodySmall, color = LimestoneMuted)
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(ObsidianElevated)
              .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
              .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            entries.asReversed().take(20).forEach { entry ->
              val color = when (entry.severity) {
                DiagnosticSeverity.ERROR -> AlertTerracotta
                DiagnosticSeverity.WARNING -> CautionAmber
                DiagnosticSeverity.INFO -> ProfitEmerald
              }
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "[${entry.severity}] ${entry.tag}: ${entry.message}",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                  color = color,
                )
                if (!entry.detail.isNullOrBlank()) {
                  Text(
                    text = entry.detail.lineSequence().firstOrNull().orEmpty(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = LimestoneMuted,
                    maxLines = 2,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
