package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CargoSpec
import com.example.data.GameCatalog
import com.example.data.PlayerProfile
import com.example.data.RaceRecord
import com.example.data.TrackSpec
import com.example.data.TruckSpec
import com.example.data.UiState
import com.example.data.UpgradeCategory
import com.example.data.UpgradeType
import com.example.ui.theme.AsphaltCharcoal
import com.example.ui.theme.BorderBrass
import com.example.ui.theme.HazardCrimson
import com.example.ui.theme.IronVoid
import com.example.ui.theme.MutedAsh
import com.example.ui.theme.OffWhiteSteel
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.RustedSteel
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SunsetAmber
import com.example.ui.theme.SunsetOrange

@Composable
fun GarageOverlay(
    profile: PlayerProfile,
    selectedTrack: TrackSpec,
    onStartRace: () -> Unit,
    onOpenCircuits: () -> Unit,
    onOpenUpgrades: () -> Unit,
    onOpenHistory: () -> Unit,
    onSignOut: () -> Unit
) {
    val equippedTruck = GameCatalog.truckById(profile.equippedTruckId)
    val equippedCargo = GameCatalog.cargoById(profile.equippedCargoId)
    val cargoPotential = equippedCargo.itemCount * equippedCargo.unitValue

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to IronVoid.copy(alpha = 0.72f),
                    0.28f to Color.Transparent,
                    0.72f to Color.Transparent,
                    1.0f to IronVoid.copy(alpha = 0.88f)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Top HUD bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "FIERRO & BARRO",
                    style = MaterialTheme.typography.headlineMedium,
                    color = OffWhiteSteel
                )
                Text(
                    text = "${profile.displayName} · ${profile.totalWins} victorias / ${profile.totalRaces} carreras",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedAsh
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = AsphaltCharcoal.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, SunsetAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AttachMoney,
                            contentDescription = "Saldo",
                            tint = SunsetAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = GameCatalog.formatCash(profile.cash),
                            style = MaterialTheme.typography.titleLarge,
                            color = SunsetAmber
                        )
                    }
                }

                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .background(AsphaltCharcoal.copy(alpha = 0.82f), RoundedCornerShape(8.dp))
                        .border(1.dp, BorderBrass, RoundedCornerShape(8.dp))
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.sign_out),
                        tint = OffWhiteSteel
                    )
                }
            }
        }

        // Bottom control dock floating cleanly under the live 3D truck showcase
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // Equipped loadout pill
            Surface(
                color = AsphaltCharcoal.copy(alpha = 0.88f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.border(1.dp, BorderBrass, RoundedCornerShape(10.dp))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = equippedTruck.name.uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = SunsetOrange
                    )
                    Text(
                        text = "${equippedCargo.name} · Valor ${GameCatalog.formatCash(cargoPotential)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OffWhiteSteel
                    )
                    Text(
                        text = "Circuito: ${selectedTrack.name} · Premio ${GameCatalog.formatCash(selectedTrack.baseRacePrize)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SunsetAmber
                    )
                }
            }

            // Primary action buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenHistory,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("open_history_button")
                ) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.history_title), style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onOpenCircuits,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("open_circuits_button")
                ) {
                    Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.circuits_title), style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onOpenUpgrades,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PanelElevated,
                        contentColor = OffWhiteSteel
                    ),
                    modifier = Modifier
                        .height(50.dp)
                        .border(1.dp, BorderBrass, RoundedCornerShape(8.dp))
                        .testTag("open_upgrades_button")
                ) {
                    Icon(Icons.Default.Build, contentDescription = null, tint = SunsetAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("MEJORAS", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onStartRace,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetOrange,
                        contentColor = IronVoid
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("start_race_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.race_now),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
fun CircuitsScreen(
    profile: PlayerProfile,
    selectedTrackId: String,
    onSelectTrack: (String) -> Unit,
    onStartRace: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IronVoid.copy(alpha = 0.94f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("circuits_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = OffWhiteSteel)
                    }
                    Text("SELECCIONAR CIRCUITO", style = MaterialTheme.typography.headlineMedium, color = OffWhiteSteel)
                }
                Button(
                    onClick = onStartRace,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = IronVoid),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("circuits_race_button")
                ) {
                    Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CORRER AHORA", style = MaterialTheme.typography.labelLarge)
                }
            }

            LazyRow(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(GameCatalog.tracks, key = { it.id }) { track ->
                    val selected = track.id == selectedTrackId
                    val bestMs = profile.bestTimeForTrack(track.id)
                    val previewPainter = if (LocalInspectionMode.current) painterResource(track.imageRes) else null

                    Surface(
                        color = RustedSteel,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .width(280.dp)
                            .fillMaxHeight()
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) SunsetOrange else BorderBrass,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectTrack(track.id) }
                            .testTag("track_card_${track.id}")
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                            ) {
                                AsyncImage(
                                    model = track.imageRes,
                                    contentDescription = track.name,
                                    placeholder = previewPainter,
                                    error = previewPainter,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = if (track.difficultyLabel == "EXTREMA") HazardCrimson else SunsetOrange,
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = track.difficultyLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (track.difficultyLabel == "EXTREMA") OffWhiteSteel else IronVoid,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = track.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = OffWhiteSteel
                                    )
                                    Text(
                                        text = track.subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MutedAsh,
                                        maxLines = 2
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Default.WaterDrop, contentDescription = null, tint = SunsetAmber, modifier = Modifier.size(16.dp))
                                        Text("${track.mudPercentage}% barro", style = MaterialTheme.typography.labelMedium, color = SunsetAmber)
                                    }
                                    Text(
                                        text = "Premio ${GameCatalog.formatCash(track.baseRacePrize)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SignalEmerald
                                    )
                                }
                                Text(
                                    text = "Récord: ${GameCatalog.formatTimeMs(bestMs)} · ${track.lengthMeters} m",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OffWhiteSteel.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UpgradesScreen(
    profile: PlayerProfile,
    isBusy: Boolean,
    onBuyUpgrade: (UpgradeType) -> Unit,
    onSelectOrBuyTruck: (TruckSpec) -> Unit,
    onSelectOrBuyCargo: (CargoSpec) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var category by remember { mutableStateOf(UpgradeCategory.TRUCK) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0.0f to IronVoid.copy(alpha = 0.94f),
                    0.68f to IronVoid.copy(alpha = 0.86f),
                    1.0f to IronVoid.copy(alpha = 0.35f)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.76f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("upgrades_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = OffWhiteSteel)
                    }
                    Text("TALLER Y CARGA", style = MaterialTheme.typography.headlineMedium, color = OffWhiteSteel)
                }

                Surface(
                    color = PanelElevated,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, SunsetAmber.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = GameCatalog.formatCash(profile.cash),
                        style = MaterialTheme.typography.titleLarge,
                        color = SunsetAmber,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Category Switch Tabs
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TabChip(
                    label = stringResource(R.string.upgrades_truck),
                    icon = Icons.Default.LocalShipping,
                    selected = category == UpgradeCategory.TRUCK,
                    testTag = "tab_truck",
                    onClick = { category = UpgradeCategory.TRUCK }
                )
                TabChip(
                    label = stringResource(R.string.upgrades_cargo),
                    icon = Icons.Default.Inventory2,
                    selected = category == UpgradeCategory.CARGO,
                    testTag = "tab_cargo",
                    onClick = { category = UpgradeCategory.CARGO }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                if (category == UpgradeCategory.TRUCK) {
                    item {
                        Text("MODELOS DE CAMIÓN", style = MaterialTheme.typography.labelLarge, color = SunsetAmber)
                    }
                    items(GameCatalog.trucks, key = { it.id }) { truck ->
                        val owned = profile.unlockedTruckIds.contains(truck.id)
                        val equipped = profile.equippedTruckId == truck.id
                        AssetSelectionRow(
                            title = truck.name,
                            subtitle = truck.subtitle,
                            price = truck.unlockCost,
                            owned = owned,
                            equipped = equipped,
                            canAfford = profile.cash >= truck.unlockCost,
                            enabled = !isBusy,
                            testTag = "truck_btn_${truck.id}",
                            onClick = { onSelectOrBuyTruck(truck) }
                        )
                    }
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text("MEJORAS MECÁNICAS", style = MaterialTheme.typography.labelLarge, color = SunsetAmber)
                    }
                    items(UpgradeType.entries.filter { it.category == UpgradeCategory.TRUCK }, key = { it.name }) { up ->
                        val lvl = profile.levelOf(up)
                        val cost = up.costForNextLevel(lvl)
                        UpgradeRow(
                            upgrade = up,
                            level = lvl,
                            cost = cost,
                            canAfford = profile.cash >= cost,
                            enabled = !isBusy,
                            onBuy = { onBuyUpgrade(up) }
                        )
                    }
                } else {
                    item {
                        Text("TIPOS DE MERCANCÍA", style = MaterialTheme.typography.labelLarge, color = SunsetAmber)
                    }
                    items(GameCatalog.cargos, key = { it.id }) { cargo ->
                        val owned = profile.unlockedCargoIds.contains(cargo.id)
                        val equipped = profile.equippedCargoId == cargo.id
                        val totalVal = cargo.itemCount * cargo.unitValue
                        AssetSelectionRow(
                            title = "${cargo.name} (${GameCatalog.formatCash(totalVal)})",
                            subtitle = cargo.subtitle,
                            price = cargo.unlockCost,
                            owned = owned,
                            equipped = equipped,
                            canAfford = profile.cash >= cargo.unlockCost,
                            enabled = !isBusy,
                            testTag = "cargo_btn_${cargo.id}",
                            onClick = { onSelectOrBuyCargo(cargo) }
                        )
                    }
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text("SUJECIÓN Y SEGURO", style = MaterialTheme.typography.labelLarge, color = SunsetAmber)
                    }
                    items(UpgradeType.entries.filter { it.category == UpgradeCategory.CARGO }, key = { it.name }) { up ->
                        val lvl = profile.levelOf(up)
                        val cost = up.costForNextLevel(lvl)
                        UpgradeRow(
                            upgrade = up,
                            level = lvl,
                            cost = cost,
                            canAfford = profile.cash >= cost,
                            enabled = !isBusy,
                            onBuy = { onBuyUpgrade(up) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) SunsetOrange else RustedSteel,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .height(48.dp)
            .border(1.dp, if (selected) SunsetAmber else BorderBrass, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) IronVoid else OffWhiteSteel, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) IronVoid else OffWhiteSteel)
        }
    }
}

@Composable
private fun AssetSelectionRow(
    title: String,
    subtitle: String,
    price: Long,
    owned: Boolean,
    equipped: Boolean,
    canAfford: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = RustedSteel,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (equipped) SunsetOrange else BorderBrass, RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = OffWhiteSteel)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MutedAsh)
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = onClick,
                enabled = enabled && (owned || canAfford) && !equipped,
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        equipped -> SignalEmerald.copy(alpha = 0.25f)
                        owned -> PanelElevated
                        else -> SunsetOrange
                    },
                    contentColor = when {
                        equipped -> SignalEmerald
                        owned -> OffWhiteSteel
                        else -> IronVoid
                    },
                    disabledContainerColor = PanelElevated.copy(alpha = 0.6f),
                    disabledContentColor = if (equipped) SignalEmerald else MutedAsh
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                when {
                    equipped -> {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("EN USO", style = MaterialTheme.typography.labelLarge)
                    }
                    owned -> Text("EQUIPAR", style = MaterialTheme.typography.labelLarge)
                    else -> {
                        if (!canAfford) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(GameCatalog.formatCash(price), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradeRow(
    upgrade: UpgradeType,
    level: Long,
    cost: Long,
    canAfford: Boolean,
    enabled: Boolean,
    onBuy: () -> Unit
) {
    val isMax = level >= GameCatalog.MAX_UPGRADE_LEVEL
    Surface(
        color = RustedSteel,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderBrass, RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(upgrade.label, style = MaterialTheme.typography.titleMedium, color = OffWhiteSteel)
                Text(upgrade.description, style = MaterialTheme.typography.bodyMedium, color = MutedAsh)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (i in 1..5) {
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(28.dp)
                                .background(
                                    color = if (i <= level) SunsetOrange else PanelElevated,
                                    shape = RoundedCornerShape(3.dp)
                                )
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = onBuy,
                enabled = enabled && !isMax && canAfford,
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SunsetAmber,
                    contentColor = IronVoid,
                    disabledContainerColor = PanelElevated,
                    disabledContentColor = if (isMax) SignalEmerald else MutedAsh
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("upgrade_btn_${upgrade.name.lowercase()}")
            ) {
                Text(
                    text = if (isMax) "MÁXIMO" else GameCatalog.formatCash(cost),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun HistoryScreen(
    historyState: UiState<List<RaceRecord>>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IronVoid.copy(alpha = 0.94f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("history_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = OffWhiteSteel)
                }
                Text("HISTORIAL DE CARRERAS", style = MaterialTheme.typography.headlineMedium, color = OffWhiteSteel)
            }

            when (historyState) {
                is UiState.Loading -> {
                    Text("Cargando historial desde la nube...", color = MutedAsh, style = MaterialTheme.typography.bodyLarge)
                }
                is UiState.Error -> {
                    Text(historyState.message, color = HazardCrimson, style = MaterialTheme.typography.bodyLarge)
                }
                is UiState.Success -> {
                    if (historyState.data.isEmpty()) {
                        Surface(
                            color = RustedSteel,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, BorderBrass, RoundedCornerShape(10.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = SunsetAmber, modifier = Modifier.size(34.dp))
                                Text("Aún no has completado carreras.", color = OffWhiteSteel, style = MaterialTheme.typography.titleMedium)
                                Text("Completa tu primera entrega para ver tus récords aquí.", color = MutedAsh, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(historyState.data, key = { it.id.ifEmpty { "${it.timeMs}_${it.netPayout}" } }) { rec ->
                                val tr = GameCatalog.trackById(rec.trackId)
                                val tk = GameCatalog.truckById(rec.truckId)
                                Surface(
                                    color = RustedSteel,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, BorderBrass, RoundedCornerShape(8.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Surface(
                                                color = if (rec.placement == 1L) SunsetAmber else PanelElevated,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "#${rec.placement}",
                                                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                                                    color = if (rec.placement == 1L) IronVoid else OffWhiteSteel,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            Column {
                                                Text("${tr.name} · ${tk.name}", style = MaterialTheme.typography.titleMedium, color = OffWhiteSteel)
                                                Text(
                                                    text = "Tiempo ${GameCatalog.formatTimeMs(rec.timeMs)} · Carga ${rec.cargoDelivered}/${rec.cargoInitial} · Vuelcos ${rec.rollovers}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MutedAsh
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "+${GameCatalog.formatCash(rec.netPayout)}",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = SignalEmerald
                                            )
                                            if (rec.cargoLossPenalty > 0L) {
                                                Text(
                                                    text = "-${GameCatalog.formatCash(rec.cargoLossPenalty)} caída",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = HazardCrimson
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
        }
    }
}
