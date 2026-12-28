package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GameCatalog
import com.example.game.GameHudSnapshot
import com.example.game.RaceFinishResult
import com.example.game.TruckInput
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
import kotlin.math.abs

@Composable
fun RaceHudOverlay(
    hud: GameHudSnapshot,
    input: TruckInput,
    onPauseToggle: () -> Unit,
    onRecoverTruck: () -> Unit,
    onRestart: () -> Unit,
    onGoUpgrades: () -> Unit,
    onExitGarage: () -> Unit
) {
    BackHandler {
        if (hud.finishResult == null) onPauseToggle() else onExitGarage()
    }

    var leftPressed by remember { mutableStateOf(false) }
    var rightPressed by remember { mutableStateOf(false) }
    var gasPressed by remember { mutableStateOf(false) }
    var brakePressed by remember { mutableStateOf(false) }

    fun syncSteer() {
        input.steer = when {
            leftPressed && !rightPressed -> -1f
            rightPressed && !leftPressed -> 1f
            else -> 0f
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // TOP HUD: Position, Progress, Cargo Integrity, Cash & Minimap
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = AsphaltCharcoal.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, SunsetOrange.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${hud.position}/${hud.totalRacers}",
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            color = SunsetAmber
                        )
                        Text("PUESTO", style = MaterialTheme.typography.labelMedium, color = MutedAsh)
                    }
                }

                Surface(
                    color = AsphaltCharcoal.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, BorderBrass, RoundedCornerShape(8.dp))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Inventory2,
                                contentDescription = "Mercancía restante",
                                tint = if (hud.cargoRemaining < hud.cargoInitial) SunsetAmber else SignalEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${hud.cargoRemaining}/${hud.cargoInitial}",
                                style = MaterialTheme.typography.titleLarge,
                                color = OffWhiteSteel
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = GameCatalog.formatCash(hud.estimatedPayout),
                                style = MaterialTheme.typography.titleLarge,
                                color = SignalEmerald
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { hud.progress.coerceIn(0f, 1f) },
                            color = SunsetOrange,
                            trackColor = PanelElevated,
                            modifier = Modifier
                                .width(170.dp)
                                .height(5.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                // Compact live Minimap
                Surface(
                    color = AsphaltCharcoal.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .size(72.dp)
                        .border(1.dp, BorderBrass, RoundedCornerShape(8.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        if (hud.minimapTrack.size >= 2) {
                            val path = Path()
                            hud.minimapTrack.forEachIndexed { idx, pt ->
                                val px = pt.first * size.width
                                val py = pt.second * size.height
                                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(
                                path = path,
                                color = Color(0xFF7D6B5D),
                                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        hud.minimapDots.forEach { dot ->
                            drawCircle(
                                color = Color(dot.colorArgb),
                                radius = if (dot.isPlayer) 4.5.dp.toPx() else 3.dp.toPx(),
                                center = Offset(dot.x * size.width, dot.z * size.height)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onPauseToggle,
                    modifier = Modifier
                        .background(AsphaltCharcoal.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                        .border(1.dp, BorderBrass, RoundedCornerShape(8.dp))
                        .testTag("race_pause_button")
                ) {
                    Icon(
                        imageVector = if (hud.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = stringResource(R.string.pause),
                        tint = OffWhiteSteel
                    )
                }
            }
        }

        // Countdown overlay (3, 2, 1)
        if (hud.countdownSec > 0 && hud.finishResult == null) {
            Box(modifier = Modifier.align(Alignment.Center)) {
                Surface(
                    color = IronVoid.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.border(2.dp, SunsetAmber, RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = hud.countdownSec.toString(),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp),
                        color = SunsetAmber,
                        modifier = Modifier.padding(horizontal = 36.dp, vertical = 14.dp)
                    )
                }
            }
        }

        // Floating red cargo loss alert
        AnimatedVisibility(
            visible = hud.lastLossAlert != null && hud.finishResult == null,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 66.dp)
        ) {
            val alert = hud.lastLossAlert
            if (alert != null) {
                Surface(
                    color = HazardCrimson.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, OffWhiteSteel.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = OffWhiteSteel, modifier = Modifier.size(18.dp))
                        Text(
                            text = "-${GameCatalog.formatCash(alert.penaltyAmount)} · ¡CARGA CAÍDA!",
                            style = MaterialTheme.typography.labelLarge,
                            color = OffWhiteSteel
                        )
                    }
                }
            }
        }

        // Rollover warning & upright recovery button
        if (hud.isFlipped && hud.finishResult == null && !hud.isPaused) {
            Button(
                onClick = onRecoverTruck,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = HazardCrimson, contentColor = OffWhiteSteel),
                modifier = Modifier
                    .align(Alignment.Center)
                    .height(54.dp)
                    .border(2.dp, SunsetAmber, RoundedCornerShape(10.dp))
                    .testTag("recover_truck_button")
            ) {
                Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.recover_truck), style = MaterialTheme.typography.titleLarge)
            }
        }

        // BOTTOM CONTROLS: Tactile Steering Buttons (Left) + Telemetry Center + Gas/Brake Pedals (Right)
        if (hud.finishResult == null && !hud.isPaused) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Left Steering Buttons
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HoldControlSurface(
                        isPressed = leftPressed,
                        activeColor = SunsetOrange,
                        testTag = "steer_left_button",
                        onPressChange = {
                            leftPressed = it
                            syncSteer()
                        },
                        modifier = Modifier.size(width = 86.dp, height = 78.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Girar izquierda",
                            tint = if (leftPressed) IronVoid else OffWhiteSteel,
                            modifier = Modifier.size(46.dp)
                        )
                    }
                    HoldControlSurface(
                        isPressed = rightPressed,
                        activeColor = SunsetOrange,
                        testTag = "steer_right_button",
                        onPressChange = {
                            rightPressed = it
                            syncSteer()
                        },
                        modifier = Modifier.size(width = 86.dp, height = 78.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Girar derecha",
                            tint = if (rightPressed) IronVoid else OffWhiteSteel,
                            modifier = Modifier.size(46.dp)
                        )
                    }
                }

                // Center Speed, Gear & Rollover Tilt Gauge
                Surface(
                    color = AsphaltCharcoal.copy(alpha = 0.80f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.border(
                        1.dp,
                        if (abs(hud.rollAngleDeg) > 34f) HazardCrimson else BorderBrass,
                        RoundedCornerShape(10.dp)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${hud.speedKmh}",
                                style = MaterialTheme.typography.displayMedium.copy(fontSize = 26.sp),
                                color = OffWhiteSteel
                            )
                            Text("KM/H", style = MaterialTheme.typography.labelMedium, color = MutedAsh)
                            Text("M${hud.gear}", style = MaterialTheme.typography.labelLarge, color = SunsetAmber)
                        }
                        if (hud.isInMud) {
                            Text("BARRO PROFUNDO", style = MaterialTheme.typography.labelMedium, color = SunsetAmber)
                        } else {
                            Text(
                                text = "Inclinación ${abs(hud.rollAngleDeg).toInt()}°",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (abs(hud.rollAngleDeg) > 32f) HazardCrimson else MutedAsh
                            )
                        }
                    }
                }

                // Right Brushed-Steel Pedals
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    HoldControlSurface(
                        isPressed = brakePressed,
                        activeColor = HazardCrimson,
                        testTag = "brake_pedal_button",
                        onPressChange = {
                            brakePressed = it
                            input.brake = if (it) 1f else 0f
                        },
                        modifier = Modifier.size(width = 78.dp, height = 84.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.brake),
                                style = MaterialTheme.typography.labelLarge,
                                color = OffWhiteSteel
                            )
                            Text("REV", style = MaterialTheme.typography.labelMedium, color = MutedAsh)
                        }
                    }
                    HoldControlSurface(
                        isPressed = gasPressed,
                        activeColor = SunsetOrange,
                        testTag = "gas_pedal_button",
                        onPressChange = {
                            gasPressed = it
                            input.throttle = if (it) 1f else 0f
                        },
                        modifier = Modifier.size(width = 92.dp, height = 108.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.accelerate),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (gasPressed) IronVoid else SunsetAmber
                            )
                            Text("DIÉSEL", style = MaterialTheme.typography.labelMedium, color = if (gasPressed) IronVoid else MutedAsh)
                        }
                    }
                }
            }
        }

        // Pause Modal
        if (hud.isPaused && hud.finishResult == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(IronVoid.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = RustedSteel,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.border(1.5.dp, BorderBrass, RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("PAUSA", style = MaterialTheme.typography.headlineMedium, color = OffWhiteSteel)
                        Button(
                            onClick = onPauseToggle,
                            colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = IronVoid),
                            modifier = Modifier.width(210.dp).height(48.dp).testTag("resume_button")
                        ) {
                            Text(stringResource(R.string.resume), style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onRestart,
                            modifier = Modifier.width(210.dp).height(48.dp).testTag("pause_restart_button")
                        ) {
                            Text(stringResource(R.string.restart), style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onExitGarage,
                            modifier = Modifier.width(210.dp).height(48.dp).testTag("pause_garage_button")
                        ) {
                            Text(stringResource(R.string.exit_to_garage), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Race Results Modal
        val finish = hud.finishResult
        if (finish != null) {
            RaceResultsOverlay(
                result = finish,
                onRestart = onRestart,
                onGoUpgrades = onGoUpgrades,
                onExitGarage = onExitGarage
            )
        }
    }
}

@Composable
private fun HoldControlSurface(
    isPressed: Boolean,
    activeColor: Color,
    testTag: String,
    onPressChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(
                color = if (isPressed) activeColor else AsphaltCharcoal.copy(alpha = 0.80f),
                shape = RoundedCornerShape(12.dp)
            )
            .border(
                width = if (isPressed) 2.dp else 1.5.dp,
                color = if (isPressed) SunsetAmber else BorderBrass,
                shape = RoundedCornerShape(12.dp)
            )
            .pointerInput(testTag) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChange(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                    } finally {
                        onPressChange(false)
                    }
                }
            }
            .testTag(testTag)
    ) {
        content()
    }
}

@Composable
private fun RaceResultsOverlay(
    result: RaceFinishResult,
    onRestart: () -> Unit,
    onGoUpgrades: () -> Unit,
    onExitGarage: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IronVoid.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = RustedSteel,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .width(460.dp)
                .border(2.dp, if (result.placement == 1) SunsetAmber else BorderBrass, RoundedCornerShape(14.dp))
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = if (result.placement == 1) SunsetAmber else SunsetOrange,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = if (result.placement == 1) "¡VICTORIA! 1.º LUGAR" else "FIN · PUESTO #${result.placement}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = OffWhiteSteel
                    )
                }

                Text(
                    text = "Tiempo ${GameCatalog.formatTimeMs(result.timeMs)} · Carga entregada ${result.cargoDelivered}/${result.cargoInitial} · Vuelcos ${result.rollovers}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedAsh
                )

                Surface(
                    color = AsphaltCharcoal,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderBrass, RoundedCornerShape(8.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BreakdownRow("Bono por puesto (#${result.placement})", GameCatalog.formatCash(result.raceBonus), OffWhiteSteel)
                        BreakdownRow("Valor carga total (${result.cargoInitial} u.)", GameCatalog.formatCash(result.grossPayout - result.raceBonus), OffWhiteSteel)
                        BreakdownRow(
                            "Pérdida por mercancía caída",
                            "-${GameCatalog.formatCash(result.cargoLossPenalty)}",
                            if (result.cargoLossPenalty > 0L) HazardCrimson else SignalEmerald
                        )
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderBrass))
                        BreakdownRow("TOTAL ACREDITADO", "+${GameCatalog.formatCash(result.netPayout)}", SunsetAmber, bold = true)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onExitGarage,
                        modifier = Modifier.height(48.dp).testTag("results_garage_button")
                    ) {
                        Text("GARAJE", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = onGoUpgrades,
                        colors = ButtonDefaults.buttonColors(containerColor = PanelElevated, contentColor = OffWhiteSteel),
                        modifier = Modifier.height(48.dp).border(1.dp, BorderBrass, RoundedCornerShape(8.dp)).testTag("results_upgrades_button")
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = SunsetAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.go_upgrades), style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = onRestart,
                        colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = IronVoid),
                        modifier = Modifier.height(48.dp).testTag("results_rematch_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.rematch), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownRow(label: String, value: String, valueColor: Color, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyLarge,
            color = OffWhiteSteel
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            color = valueColor
        )
    }
}
