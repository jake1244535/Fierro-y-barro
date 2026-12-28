package com.example.data

import androidx.annotation.DrawableRes
import com.example.R

data class TruckSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val unlockCost: Long,
    val basePower: Float,
    val baseMaxSpeed: Float,
    val baseGrip: Float,
    val baseStability: Float,
    val baseMass: Float,
    val wheels: Int,
    val bedWidth: Float,
    val bedLength: Float,
    val cabColorR: Float,
    val cabColorG: Float,
    val cabColorB: Float,
    val accentColorR: Float,
    val accentColorG: Float,
    val accentColorB: Float
)

data class CargoSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val unlockCost: Long,
    val itemCount: Int,
    val unitValue: Long,
    val unitMass: Float,
    val baseFriction: Float,
    val shape: CargoShape,
    val colorR: Float,
    val colorG: Float,
    val colorB: Float
)

enum class CargoShape { LOG, BARREL, CRATE, MACHINERY }

data class TrackSpec(
    val id: String,
    val name: String,
    val subtitle: String,
    val difficultyLabel: String,
    val mudPercentage: Int,
    val laps: Int,
    val baseRacePrize: Long,
    @DrawableRes val imageRes: Int,
    val lengthMeters: Int
)

enum class UpgradeType(
    val label: String,
    val description: String,
    val category: UpgradeCategory,
    val baseCost: Long,
    val costStep: Long
) {
    ENGINE("Motor Diésel", "Más potencia y aceleración en barro y subidas.", UpgradeCategory.TRUCK, 350L, 280L),
    SUSPENSION("Suspensión", "Amortiguación reforzada y mayor resistencia al vuelco.", UpgradeCategory.TRUCK, 320L, 260L),
    TIRES("Neumáticos", "Mayor agarre en curvas cerradas y lodazales.", UpgradeCategory.TRUCK, 300L, 250L),
    BRAKES("Frenos de Aire", "Frenadas más firmes antes de curvas peligrosas.", UpgradeCategory.TRUCK, 260L, 210L),
    CHASSIS("Chasis Bajo", "Baja el centro de gravedad para evitar volcadas.", UpgradeCategory.TRUCK, 380L, 300L),
    STRAPS("Amarras / Cinchas", "Aumenta la fricción para que la carga no se deslice.", UpgradeCategory.CARGO, 290L, 240L),
    RAILS("Barandas Altas", "Eleva las paredes de la plataforma para retener bultos.", UpgradeCategory.CARGO, 340L, 270L),
    INSURANCE("Seguro de Carga", "Reduce la penalización económica si cae mercancía.", UpgradeCategory.CARGO, 280L, 230L);

    fun costForNextLevel(currentLevel: Long): Long {
        if (currentLevel >= 5L) return 0L
        return baseCost + (currentLevel - 1L) * costStep
    }
}

enum class UpgradeCategory { TRUCK, CARGO }

object GameCatalog {
    const val MAX_UPGRADE_LEVEL = 5L

    val trucks: List<TruckSpec> = listOf(
        TruckSpec(
            id = "vulkan_4x4",
            name = "Vulkán 4x4",
            subtitle = "Chasis ágil de cantera · 4 ruedas",
            unlockCost = 0L,
            basePower = 1.0f,
            baseMaxSpeed = 24.5f,
            baseGrip = 1.0f,
            baseStability = 1.0f,
            baseMass = 3600f,
            wheels = 4,
            bedWidth = 2.15f,
            bedLength = 3.55f,
            cabColorR = 0.85f, cabColorG = 0.36f, cabColorB = 0.10f,
            accentColorR = 0.95f, accentColorG = 0.72f, accentColorB = 0.25f
        ),
        TruckSpec(
            id = "titan_6x4",
            name = "Titán 6x4",
            subtitle = "Doble eje trasero · Alta estabilidad",
            unlockCost = 2400L,
            basePower = 1.16f,
            baseMaxSpeed = 26.8f,
            baseGrip = 1.14f,
            baseStability = 1.24f,
            baseMass = 4700f,
            wheels = 6,
            bedWidth = 2.35f,
            bedLength = 4.10f,
            cabColorR = 0.30f, cabColorG = 0.42f, cabColorB = 0.28f,
            accentColorR = 0.88f, accentColorG = 0.58f, accentColorB = 0.16f
        ),
        TruckSpec(
            id = "bufalo_v8",
            name = "Búfalo V8",
            subtitle = "Bestia turbodiésel · Rey del barro",
            unlockCost = 5200L,
            basePower = 1.36f,
            baseMaxSpeed = 29.8f,
            baseGrip = 1.26f,
            baseStability = 1.18f,
            baseMass = 4300f,
            wheels = 6,
            bedWidth = 2.40f,
            bedLength = 4.15f,
            cabColorR = 0.72f, cabColorG = 0.18f, cabColorB = 0.14f,
            accentColorR = 0.96f, accentColorG = 0.75f, accentColorB = 0.28f
        )
    )

    val cargos: List<CargoSpec> = listOf(
        CargoSpec(
            id = "madera",
            name = "Troncos de Obra",
            subtitle = "Carga clásica · 6 troncos pesados",
            unlockCost = 0L,
            itemCount = 6,
            unitValue = 160L,
            unitMass = 190f,
            baseFriction = 0.60f,
            shape = CargoShape.LOG,
            colorR = 0.48f, colorG = 0.30f, colorB = 0.16f
        ),
        CargoSpec(
            id = "barriles",
            name = "Barriles de Acero",
            subtitle = "Alto valor · Ruedan si aceleras brusco",
            unlockCost = 1400L,
            itemCount = 6,
            unitValue = 280L,
            unitMass = 220f,
            baseFriction = 0.48f,
            shape = CargoShape.BARREL,
            colorR = 0.18f, colorG = 0.38f, colorB = 0.52f
        ),
        CargoSpec(
            id = "generadores",
            name = "Generadores Eléctricos",
            subtitle = "Muy rentable · Peso elevado y sensible",
            unlockCost = 3200L,
            itemCount = 4,
            unitValue = 620L,
            unitMass = 360f,
            baseFriction = 0.54f,
            shape = CargoShape.CRATE,
            colorR = 0.78f, colorG = 0.56f, colorB = 0.14f
        ),
        CargoSpec(
            id = "maquinaria",
            name = "Maquinaria de Refinería",
            subtitle = "Pago máximo · Exige control total",
            unlockCost = 6200L,
            itemCount = 4,
            unitValue = 980L,
            unitMass = 430f,
            baseFriction = 0.58f,
            shape = CargoShape.MACHINERY,
            colorR = 0.64f, colorG = 0.22f, colorB = 0.15f
        )
    )

    val tracks: List<TrackSpec> = listOf(
        TrackSpec(
            id = "cantera",
            name = "Cantera del Ocaso",
            subtitle = "Grava peraltada, colinas suaves y pozas cortas.",
            difficultyLabel = "MEDIA",
            mudPercentage = 25,
            laps = 1,
            baseRacePrize = 900L,
            imageRes = R.drawable.img_track_cantera,
            lengthMeters = 620
        ),
        TrackSpec(
            id = "pantano",
            name = "Pantano de Hierro",
            subtitle = "Lodazales profundos, surcos húmedos y curvas cerradas.",
            difficultyLabel = "DIFÍCIL",
            mudPercentage = 62,
            laps = 1,
            baseRacePrize = 1450L,
            imageRes = R.drawable.img_track_pantano,
            lengthMeters = 690
        ),
        TrackSpec(
            id = "refineria",
            name = "Refinería Norte",
            subtitle = "Crestas rápidas, baches industriales y barro aceitoso.",
            difficultyLabel = "EXTREMA",
            mudPercentage = 48,
            laps = 1,
            baseRacePrize = 2100L,
            imageRes = R.drawable.img_track_refineria,
            lengthMeters = 760
        )
    )

    fun truckById(id: String): TruckSpec = trucks.firstOrNull { it.id == id } ?: trucks.first()
    fun cargoById(id: String): CargoSpec = cargos.firstOrNull { it.id == id } ?: cargos.first()
    fun trackById(id: String): TrackSpec = tracks.firstOrNull { it.id == id } ?: tracks.first()

    fun placementBonusMultiplier(placement: Int): Float = when (placement) {
        1 -> 1.0f
        2 -> 0.68f
        3 -> 0.42f
        else -> 0.22f
    }

    fun penaltyRateForInsurance(insuranceLevel: Long): Float =
        (1.0f - (insuranceLevel - 1L) * 0.14f).coerceIn(0.35f, 1.0f)

    fun formatCash(amount: Long): String {
        val absVal = kotlin.math.abs(amount)
        val formatted = "%,d".format(java.util.Locale.US, absVal)
        return if (amount < 0) "-$$formatted" else "$$formatted"
    }

    fun formatTimeMs(ms: Long): String {
        if (ms <= 0L) return "--:--"
        val totalSec = ms / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        val tenths = (ms % 1000L) / 100L
        return "%d:%02d.%d".format(mins, secs, tenths)
    }
}
