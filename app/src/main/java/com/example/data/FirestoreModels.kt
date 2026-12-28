package com.example.data

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Piloto",
    val cash: Long = 1200L,
    val equippedTruckId: String = "vulkan_4x4",
    val unlockedTruckIds: List<String> = listOf("vulkan_4x4"),
    val equippedCargoId: String = "madera",
    val unlockedCargoIds: List<String> = listOf("madera"),
    val engineLevel: Long = 1L,
    val suspensionLevel: Long = 1L,
    val tiresLevel: Long = 1L,
    val brakesLevel: Long = 1L,
    val chassisLevel: Long = 1L,
    val strapsLevel: Long = 1L,
    val railsLevel: Long = 1L,
    val insuranceLevel: Long = 1L,
    val totalRaces: Long = 0L,
    val totalWins: Long = 0L,
    val bestPayout: Long = 0L,
    val bestTimeCanteraMs: Long = 0L,
    val bestTimePantanoMs: Long = 0L,
    val bestTimeRefineriaMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun levelOf(type: UpgradeType): Long = when (type) {
        UpgradeType.ENGINE -> engineLevel
        UpgradeType.SUSPENSION -> suspensionLevel
        UpgradeType.TIRES -> tiresLevel
        UpgradeType.BRAKES -> brakesLevel
        UpgradeType.CHASSIS -> chassisLevel
        UpgradeType.STRAPS -> strapsLevel
        UpgradeType.RAILS -> railsLevel
        UpgradeType.INSURANCE -> insuranceLevel
    }

    fun bestTimeForTrack(trackId: String): Long = when (trackId) {
        "cantera" -> bestTimeCanteraMs
        "pantano" -> bestTimePantanoMs
        "refineria" -> bestTimeRefineriaMs
        else -> 0L
    }
}

@Keep
@IgnoreExtraProperties
data class RaceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "cantera",
    val truckId: String = "vulkan_4x4",
    val cargoId: String = "madera",
    val placement: Long = 1L,
    val timeMs: Long = 0L,
    val cargoInitial: Long = 6L,
    val cargoDelivered: Long = 6L,
    val rollovers: Long = 0L,
    val grossPayout: Long = 0L,
    val cargoLossPenalty: Long = 0L,
    val netPayout: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = FirebaseAuth.getInstance().currentUser
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
