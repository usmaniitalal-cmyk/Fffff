package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CachedMintAssetEntity
import com.example.data.local.DealershipStateEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.VehicleEntity
import com.example.data.local.WholesaleListingEntity
import com.example.data.mint.MintCatalogItem
import com.example.data.mint.MintCategory
import com.example.data.repository.GameRepository
import com.example.game.model.WeatherMode
import com.example.render.GraphicsPreset
import com.example.ui.DeskUiState
import com.example.ui.theme.AlertTerracotta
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
fun DealerDeskDialog(
  state: DealershipStateEntity,
  vehicles: List<VehicleEntity>,
  listings: List<WholesaleListingEntity>,
  transactions: List<TransactionEntity>,
  cachedAssets: List<CachedMintAssetEntity>,
  desk: DeskUiState,
  onSelectTab: (Int) -> Unit,
  onBuyListing: (WholesaleListingEntity) -> Unit,
  onInspectCar: (Long) -> Unit,
  onDriveCar: (Long) -> Unit,
  onAdvanceDay: () -> Unit,
  onMintCategory: (MintCategory) -> Unit,
  onMintQuery: (String) -> Unit,
  onMintSearch: () -> Unit,
  onSelectCarForSwap: (Long) -> Unit,
  onDownloadMint: (MintCatalogItem) -> Unit,
  onApplyCachedMint: (CachedMintAssetEntity) -> Unit,
  onResetMint: () -> Unit,
  autoDetectedPresetLabel: String = "Medium",
  onSelectGraphicsPreset: (String) -> Unit = {},
  onSelectWeatherMode: (WeatherMode) -> Unit = {},
  onUpdateSettings: (
    sound: Boolean?,
    shadows: Boolean?,
    wheelMode: Boolean?,
    sun: Float?,
    sens: Float?,
    autoTime: Boolean?,
    timeHours: Float?,
  ) -> Unit,
  onNewShowroom: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color(0x990A0D10))
      .padding(horizontal = 24.dp, vertical = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = ObsidianGlassStrong,
      border = androidx.compose.foundation.BorderStroke(1.dp, HairlineBorder),
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 920.dp)
        .testTag("dealer_desk_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Header strip
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("SOLSTICE DESK", style = MaterialTheme.typography.titleMedium, color = ChampagneGoldBright)
            Text(
              "DAY ${state.dayNumber} • LVL ${state.level} • \$${GameRepository.formatMoney(state.cash)}",
              style = MaterialTheme.typography.labelMedium,
              color = LimestoneMuted,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onAdvanceDay,
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = ChampagneGoldBright),
              border = androidx.compose.foundation.BorderStroke(1.dp, ChampagneGold),
              modifier = Modifier.heightIn(min = 48.dp).testTag("desk_next_day_button"),
            ) {
              Icon(Icons.Filled.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("NEXT DAY", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onClose, modifier = Modifier.testTag("desk_close_button")) {
              Icon(Icons.Filled.Close, contentDescription = "Close desk", tint = LimestoneMuted)
            }
          }
        }

        // Tabs
        val tabs = listOf(
          Triple(0, "Wholesale", Icons.Filled.Storefront),
          Triple(1, "Fleet (${vehicles.size}/6)", Icons.Filled.DirectionsCar),
          Triple(2, "Ledger", Icons.Filled.ReceiptLong),
          Triple(3, "3D Studio (200)", Icons.Filled.ViewInAr),
          Triple(4, "Settings", Icons.Filled.Settings),
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          tabs.forEach { (idx, label, icon) ->
            DeskTabPill(
              label = label,
              icon = icon,
              active = desk.selectedTab == idx,
              onClick = { onSelectTab(idx) },
              tag = "desk_tab_$idx",
            )
          }
        }
        HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(top = 6.dp))

        // Tab content
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
          when (desk.selectedTab) {
            0 -> WholesaleTab(listings, state.cash, vehicles.size, onBuyListing)
            1 -> FleetTab(vehicles, onInspectCar, onDriveCar)
            2 -> LedgerTab(state, transactions)
            3 -> MintStudioTab(desk, vehicles, cachedAssets, onMintCategory, onMintQuery, onMintSearch, onSelectCarForSwap, onDownloadMint, onApplyCachedMint, onResetMint)
            else -> SettingsTab(
              state = state,
              autoDetectedPresetLabel = autoDetectedPresetLabel,
              onSelectGraphicsPreset = onSelectGraphicsPreset,
              onSelectWeatherMode = onSelectWeatherMode,
              onUpdate = onUpdateSettings,
              onNewShowroom = onNewShowroom,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DeskTabPill(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit, tag: String) {
  Row(
    modifier = Modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (active) ChampagneGold.copy(alpha = 0.22f) else ObsidianElevated)
      .border(1.dp, if (active) ChampagneGold else HairlineBorder, RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp)
      .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(icon, contentDescription = null, tint = if (active) ChampagneGoldBright else LimestoneMuted, modifier = Modifier.size(18.dp))
    Text(
      label,
      style = MaterialTheme.typography.labelLarge,
      color = if (active) ChampagneGoldBright else LimestoneMuted,
      maxLines = 1,
    )
  }
}

@Composable
private fun WholesaleTab(
  listings: List<WholesaleListingEntity>,
  cash: Long,
  ownedCount: Int,
  onBuy: (WholesaleListingEntity) -> Unit,
) {
  if (listings.isEmpty()) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("Today's wholesale auction is cleared — tap NEXT DAY for fresh arrivals.", color = LimestoneMuted)
    }
    return
  }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items(listings, key = { it.id }) { item ->
      val margin = item.marketValue - item.askPrice
      val canBuy = cash >= item.askPrice && ownedCount < 6
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(ObsidianElevated)
          .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
          .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(Color(item.colorHex))
              .border(1.dp, HairlineBorder, CircleShape),
          )
          Column {
            Text(
              "${item.year} ${item.make} ${item.model}  •  ${item.rarity}",
              style = MaterialTheme.typography.titleSmall,
              color = Limestone,
            )
            Text(
              "${item.bodyClass} • ${item.horsepower} HP • Cond ${item.conditionScore}% • ${GameRepository.formatMoney(item.mileageKm.toLong())} km",
              style = MaterialTheme.typography.bodyMedium,
              color = LimestoneMuted,
            )
            Text(item.sellerNote, style = MaterialTheme.typography.labelSmall, color = PacificTealLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Column(horizontalAlignment = Alignment.End) {
            Text("\$${GameRepository.formatMoney(item.askPrice)}", style = MaterialTheme.typography.titleMedium, color = ChampagneGoldBright)
            Text("Est. +\$${GameRepository.formatMoney(margin)}", style = MaterialTheme.typography.labelSmall, color = ProfitEmerald)
          }
          Button(
            onClick = { onBuy(item) },
            enabled = canBuy,
            colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("buy_listing_${item.id}"),
          ) {
            Text(if (ownedCount >= 6) "FULL" else "BUY", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }
}

@Composable
private fun FleetTab(
  vehicles: List<VehicleEntity>,
  onInspect: (Long) -> Unit,
  onDrive: (Long) -> Unit,
) {
  if (vehicles.isEmpty()) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text("Your showroom bays are empty — pick up cars from the Wholesale tab.", color = LimestoneMuted)
    }
    return
  }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items(vehicles, key = { it.id }) { car ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(ObsidianElevated)
          .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
          .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(Color(car.colorHex))
              .border(1.dp, HairlineBorder, CircleShape),
          )
          Column {
            Text("BAY ${car.bayIndex + 1} • ${car.year} ${car.make} ${car.model}", style = MaterialTheme.typography.titleSmall, color = Limestone)
            Text(
              "Value \$${GameRepository.formatMoney(car.marketValue)} • Cond ${car.conditionScore}% • ${if (car.isDetailed) "Detailed" else "Needs Detail"}" +
                if (car.mintSlug != null) " • Mint 3D" else "",
              style = MaterialTheme.typography.bodyMedium,
              color = LimestoneMuted,
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { onInspect(car.id) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("INSPECT", style = MaterialTheme.typography.labelSmall)
          }
          Button(
            onClick = { onDrive(car.id) },
            colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("DRIVE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

@Composable
private fun LedgerTab(state: DealershipStateEntity, txs: List<TransactionEntity>) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      StatBadge("CASH", "\$${GameRepository.formatMoney(state.cash)}", ChampagneGoldBright, Modifier.weight(1f))
      StatBadge("NET PROFIT", "\$${GameRepository.formatMoney(state.totalProfit)}", ProfitEmerald, Modifier.weight(1f))
      StatBadge("SOLD", "${state.totalSalesCount} CARS", PacificTealLight, Modifier.weight(1f))
      StatBadge("LEVEL ${state.level}", "${state.reputationXp} XP", Limestone, Modifier.weight(1f))
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      items(txs, key = { it.id }) { tx ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianElevated)
            .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(Modifier.weight(1f)) {
            Text(tx.title, style = MaterialTheme.typography.bodyLarge, color = Limestone, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Day ${tx.dayNumber} • ${tx.type}", style = MaterialTheme.typography.labelSmall, color = LimestoneMuted)
          }
          val pos = tx.amountDelta >= 0
          Text(
            text = (if (pos) "+" else "") + "\$${GameRepository.formatMoney(tx.amountDelta)}",
            style = MaterialTheme.typography.titleSmall,
            color = if (tx.amountDelta == 0L) LimestoneMuted else if (pos) ProfitEmerald else AlertTerracotta,
          )
        }
      }
    }
  }
}

@Composable
private fun MintStudioTab(
  desk: DeskUiState,
  vehicles: List<VehicleEntity>,
  cachedAssets: List<CachedMintAssetEntity>,
  onCategory: (MintCategory) -> Unit,
  onQuery: (String) -> Unit,
  onSearch: () -> Unit,
  onSelectCar: (Long) -> Unit,
  onDownload: (MintCatalogItem) -> Unit,
  onApplyCached: (CachedMintAssetEntity) -> Unit,
  onResetOverrides: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
    // Category chips covering all 200 offline integrated Mint CC0 models
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      MintCategory.entries.forEach { cat ->
        val active = desk.mintCategory == cat
        Box(
          modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) PacificTeal.copy(alpha = 0.35f) else ObsidianElevated)
            .border(1.dp, if (active) PacificTealLight else HairlineBorder, RoundedCornerShape(10.dp))
            .clickable { onCategory(cat) }
            .padding(horizontal = 12.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(cat.label, style = MaterialTheme.typography.labelMedium, color = if (active) Limestone else LimestoneMuted)
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      OutlinedTextField(
        value = desk.mintQuery,
        onValueChange = onQuery,
        singleLine = true,
        placeholder = { Text("Search 200 integrated Mint CC0 models…", color = LimestoneMuted) },
        colors = OutlinedTextFieldDefaults.colors(
          focusedTextColor = Limestone,
          unfocusedTextColor = Limestone,
          focusedBorderColor = ChampagneGold,
          unfocusedBorderColor = HairlineBorder,
        ),
        modifier = Modifier.weight(1f).testTag("mint_search_input"),
      )
      Button(
        onClick = onSearch,
        colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = ObsidianBase),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 52.dp).testTag("mint_search_button"),
      ) {
        Icon(Icons.Filled.Search, contentDescription = "Search Mint models", modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("SEARCH", style = MaterialTheme.typography.labelLarge)
      }
      OutlinedButton(
        onClick = onResetOverrides,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 52.dp),
      ) {
        Text("RESET", style = MaterialTheme.typography.labelSmall)
      }
    }

    if (desk.mintCategory == MintCategory.CARS && vehicles.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text("Target Bay:", style = MaterialTheme.typography.labelSmall, color = LimestoneMuted)
        vehicles.forEach { car ->
          val sel = desk.selectedCarForMintSwap == car.id
          Box(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(if (sel) ChampagneGold.copy(alpha = 0.25f) else ObsidianElevated)
              .border(1.dp, if (sel) ChampagneGold else HairlineBorder, RoundedCornerShape(10.dp))
              .clickable { onSelectCar(car.id) }
              .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text("Bay ${car.bayIndex + 1}: ${car.model}", style = MaterialTheme.typography.labelSmall, color = if (sel) ChampagneGoldBright else LimestoneMuted)
          }
        }
      }
    }

    if (desk.mintError != null) {
      Text(desk.mintError, style = MaterialTheme.typography.bodyMedium, color = ChampagneGoldBright)
    }

    if (desk.mintSearching) {
      Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = ChampagneGold)
      }
    } else {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
        if (desk.mintResults.isNotEmpty()) {
          items(desk.mintResults, key = { it.id }) { item ->
            val cached = cachedAssets.firstOrNull { it.modelId == item.id }
            val downloading = desk.mintDownloadingId == item.id
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianElevated)
                .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                .padding(10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Box(
                  modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianBase)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Filled.ViewInAr,
                    contentDescription = item.title,
                    tint = if (item.isBundled) ChampagneGoldBright else LimestoneMuted,
                  )
                }
                Column {
                  Text(item.title, style = MaterialTheme.typography.titleSmall, color = Limestone, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(
                    buildString {
                      append(item.category.uppercase())
                      if (item.isBundled) append(" • IN APP")
                      if (item.summary.isNotEmpty()) append(" • ${item.summary}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isBundled) ProfitEmerald else PacificTealLight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Button(
                onClick = {
                  if (cached != null) onApplyCached(cached) else onDownload(item)
                },
                enabled = !downloading,
                colors = ButtonDefaults.buttonColors(
                  containerColor = if (item.isBundled || cached != null) ProfitEmerald else PacificTealLight,
                  contentColor = ObsidianBase,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                if (downloading) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ObsidianBase)
                } else {
                  Icon(
                    if (item.isBundled) Icons.Filled.ViewInAr else Icons.Filled.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(4.dp))
                  Text(
                    when {
                      item.isBundled -> "EQUIP"
                      cached != null -> "APPLY"
                      else -> "CACHE"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }
        if (cachedAssets.isNotEmpty()) {
          item {
            Text("CACHED ON DEVICE (${cachedAssets.size})", style = MaterialTheme.typography.labelSmall, color = ChampagneGoldBright, modifier = Modifier.padding(top = 6.dp))
          }
          items(cachedAssets, key = { "cached_${it.modelId}" }) { asset ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianBase)
                .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                .padding(10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(Modifier.weight(1f)) {
                Text(asset.title, style = MaterialTheme.typography.titleSmall, color = Limestone)
                Text("${asset.category} • ${asset.fileSizeBytes / 1024} KB cached", style = MaterialTheme.typography.labelSmall, color = LimestoneMuted)
              }
              OutlinedButton(onClick = { onApplyCached(asset) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("USE", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsTab(
  state: DealershipStateEntity,
  autoDetectedPresetLabel: String,
  onSelectGraphicsPreset: (String) -> Unit,
  onSelectWeatherMode: (WeatherMode) -> Unit,
  onUpdate: (Boolean?, Boolean?, Boolean?, Float?, Float?, Boolean?, Float?) -> Unit,
  onNewShowroom: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Hardware-aware graphics preset picker
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      val activeLabel = if (state.graphicsPreset.equals("AUTO", ignoreCase = true)) {
        "Graphics Quality (Auto: $autoDetectedPresetLabel)"
      } else {
        "Graphics Quality (${state.graphicsPreset.lowercase().replaceFirstChar { it.uppercase() }})"
      }
      Text(activeLabel, style = MaterialTheme.typography.titleSmall, color = ChampagneGoldBright)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val options = listOf("AUTO" to "Auto") + GraphicsPreset.entries.map { it.id to it.label }
        options.forEach { (id, label) ->
          val active = state.graphicsPreset.equals(id, ignoreCase = true)
          Box(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(if (active) ChampagneGold.copy(alpha = 0.24f) else ObsidianElevated)
              .border(1.dp, if (active) ChampagneGold else HairlineBorder, RoundedCornerShape(10.dp))
              .clickable { onSelectGraphicsPreset(id) }
              .padding(horizontal = 14.dp)
              .testTag("settings_preset_${id.lowercase()}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              label,
              style = MaterialTheme.typography.labelLarge,
              color = if (active) ChampagneGoldBright else LimestoneMuted,
            )
          }
        }
      }
    }

    // Dynamic weather mode picker
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Coastal Weather", style = MaterialTheme.typography.titleSmall, color = ChampagneGoldBright)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        WeatherMode.entries.forEach { mode ->
          val active = state.weatherMode.equals(mode.id, ignoreCase = true)
          Box(
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(if (active) PacificTeal.copy(alpha = 0.34f) else ObsidianElevated)
              .border(1.dp, if (active) PacificTealLight else HairlineBorder, RoundedCornerShape(10.dp))
              .clickable { onSelectWeatherMode(mode) }
              .padding(horizontal = 14.dp)
              .testTag("settings_weather_${mode.id.lowercase()}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              mode.label,
              style = MaterialTheme.typography.labelLarge,
              color = if (active) Limestone else LimestoneMuted,
            )
          }
        }
      }
    }

    SettingToggleRow("Engine, Rain & Showroom Audio", state.soundEnabled) {
      onUpdate(it, null, null, null, null, null, null)
    }
    SettingToggleRow("Automatic Day / Night Cycle", state.autoTimeOfDay) {
      onUpdate(null, null, null, null, null, it, null)
    }
    SettingToggleRow("Smooth Steering Slider (instead of L/R pads)", state.steeringWheelMode) {
      onUpdate(null, null, it, null, null, null, null)
    }
    Column {
      val hh = state.timeOfDayHours.toInt().coerceIn(0, 23)
      val mm = ((state.timeOfDayHours - hh) * 60f).toInt().coerceIn(0, 59)
      Text("Time of Day (${"%02d:%02d".format(hh, mm)})", style = MaterialTheme.typography.bodyLarge, color = Limestone)
      Slider(
        value = state.timeOfDayHours.coerceIn(0f, 23.9f),
        onValueChange = { onUpdate(null, null, null, null, null, false, it) },
        valueRange = 0f..23.9f,
        colors = SliderDefaults.colors(thumbColor = ChampagneGoldBright, activeTrackColor = ChampagneGold),
      )
    }
    Column {
      Text("Camera Orbit Sensitivity (${"%.1f".format(state.cameraSensitivity)}x)", style = MaterialTheme.typography.bodyLarge, color = Limestone)
      Slider(
        value = state.cameraSensitivity,
        onValueChange = { onUpdate(null, null, null, null, it, null, null) },
        valueRange = 0.5f..2.0f,
        colors = SliderDefaults.colors(thumbColor = ChampagneGoldBright, activeTrackColor = ChampagneGold),
      )
    }
    OutlinedButton(
      onClick = onNewShowroom,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertTerracotta),
      border = androidx.compose.foundation.BorderStroke(1.dp, AlertTerracotta),
      modifier = Modifier.heightIn(min = 48.dp),
    ) {
      Text("RESET DEALERSHIP SAVE", style = MaterialTheme.typography.labelLarge)
    }
  }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(ObsidianElevated)
      .padding(horizontal = 14.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyLarge, color = Limestone, modifier = Modifier.weight(1f))
    Switch(
      checked = checked,
      onCheckedChange = onChange,
      colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBase, checkedTrackColor = ChampagneGold),
    )
  }
}

@Composable
private fun StatBadge(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(12.dp))
      .background(ObsidianElevated)
      .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
      .padding(10.dp),
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = LimestoneMuted)
    Text(value, style = MaterialTheme.typography.titleSmall, color = color, fontWeight = FontWeight.Bold)
  }
}
