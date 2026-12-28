package com.example.game

data class TruckInput(
    @Volatile var throttle: Float = 0f,
    @Volatile var brake: Float = 0f,
    @Volatile var steer: Float = 0f
)

data class MinimapDot(
    val x: Float,
    val z: Float,
    val isPlayer: Boolean,
    val colorArgb: Long
)

data class CargoLossAlert(
    val id: Int,
    val penaltyAmount: Long,
    val itemName: String,
    val timestampMs: Long
)

data class RaceFinishResult(
    val trackId: String,
    val truckId: String,
    val cargoId: String,
    val placement: Int,
    val timeMs: Long,
    val cargoInitial: Int,
    val cargoDelivered: Int,
    val rollovers: Int,
    val raceBonus: Long,
    val deliveredCargoValue: Long,
    val grossPayout: Long,
    val cargoLossPenalty: Long,
    val netPayout: Long
)

data class GameHudSnapshot(
    val isRacing: Boolean = false,
    val countdownSec: Int = 3,
    val isPaused: Boolean = false,
    val speedKmh: Int = 0,
    val gear: Int = 1,
    val rpmNormalized: Float = 0.2f,
    val position: Int = 1,
    val totalRacers: Int = 4,
    val progress: Float = 0f,
    val elapsedMs: Long = 0L,
    val cargoInitial: Int = 6,
    val cargoRemaining: Int = 6,
    val estimatedPayout: Long = 0L,
    val totalLossPenalty: Long = 0L,
    val rollAngleDeg: Float = 0f,
    val isFlipped: Boolean = false,
    val isInMud: Boolean = false,
    val mudFactor: Float = 0f,
    val lastLossAlert: CargoLossAlert? = null,
    val minimapTrack: List<Pair<Float, Float>> = emptyList(),
    val minimapDots: List<MinimapDot> = emptyList(),
    val finishResult: RaceFinishResult? = null
)
