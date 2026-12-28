package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GameRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Debes iniciar sesión con Google para acceder a tu garaje.")
        }
        return uid
    }

    fun observeProfile(uid: String): Flow<PlayerProfile?> = flow {
        require(uid.isNotBlank()) { "UID vacío" }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        PlayerProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeRaceHistory(uid: String): Flow<List<RaceRecord>> = flow {
        require(uid.isNotBlank()) { "UID vacío" }
        val colRef = db.collection("users").document(uid).collection("races")
        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RaceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfile(displayName: String): Result<PlayerProfile> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val existing = snapshot.toObject(
                    PlayerProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: error("No se pudo leer el perfil existente")
                Result.success(existing)
            } else {
                val safeName = displayName.trim().ifEmpty { "Piloto" }.take(60)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "cash" to 1200L,
                    "equippedTruckId" to "vulkan_4x4",
                    "unlockedTruckIds" to listOf("vulkan_4x4"),
                    "equippedCargoId" to "madera",
                    "unlockedCargoIds" to listOf("madera"),
                    "engineLevel" to 1L,
                    "suspensionLevel" to 1L,
                    "tiresLevel" to 1L,
                    "brakesLevel" to 1L,
                    "chassisLevel" to 1L,
                    "strapsLevel" to 1L,
                    "railsLevel" to 1L,
                    "insuranceLevel" to 1L,
                    "totalRaces" to 0L,
                    "totalWins" to 0L,
                    "bestPayout" to 0L,
                    "bestTimeCanteraMs" to 0L,
                    "bestTimePantanoMs" to 0L,
                    "bestTimeRefineriaMs" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = PlayerProfile(
                    id = uid,
                    userId = uid,
                    displayName = safeName,
                    cash = 1200L
                )
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun purchaseUpgrade(profile: PlayerProfile, type: UpgradeType): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val currentLevel = profile.levelOf(type)
            require(currentLevel < GameCatalog.MAX_UPGRADE_LEVEL) { "Nivel máximo alcanzado" }
            val cost = type.costForNextLevel(currentLevel)
            require(profile.cash >= cost) { "Dinero insuficiente" }
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val fieldName = when (type) {
                UpgradeType.ENGINE -> "engineLevel"
                UpgradeType.SUSPENSION -> "suspensionLevel"
                UpgradeType.TIRES -> "tiresLevel"
                UpgradeType.BRAKES -> "brakesLevel"
                UpgradeType.CHASSIS -> "chassisLevel"
                UpgradeType.STRAPS -> "strapsLevel"
                UpgradeType.RAILS -> "railsLevel"
                UpgradeType.INSURANCE -> "insuranceLevel"
            }
            docRef.update(
                mapOf(
                    "cash" to (profile.cash - cost).coerceAtLeast(0L),
                    fieldName to (currentLevel + 1L).coerceIn(1L, 5L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unlockOrEquipTruck(profile: PlayerProfile, truck: TruckSpec): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            if (profile.unlockedTruckIds.contains(truck.id)) {
                docRef.update(
                    mapOf(
                        "equippedTruckId" to truck.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                require(profile.cash >= truck.unlockCost) { "Dinero insuficiente" }
                val updatedList = (profile.unlockedTruckIds + truck.id).distinct()
                docRef.update(
                    mapOf(
                        "cash" to (profile.cash - truck.unlockCost).coerceAtLeast(0L),
                        "unlockedTruckIds" to updatedList,
                        "equippedTruckId" to truck.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unlockOrEquipCargo(profile: PlayerProfile, cargo: CargoSpec): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            if (profile.unlockedCargoIds.contains(cargo.id)) {
                docRef.update(
                    mapOf(
                        "equippedCargoId" to cargo.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                require(profile.cash >= cargo.unlockCost) { "Dinero insuficiente" }
                val updatedList = (profile.unlockedCargoIds + cargo.id).distinct()
                docRef.update(
                    mapOf(
                        "cash" to (profile.cash - cargo.unlockCost).coerceAtLeast(0L),
                        "unlockedCargoIds" to updatedList,
                        "equippedCargoId" to cargo.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordRaceResult(
        profile: PlayerProfile,
        trackId: String,
        truckId: String,
        cargoId: String,
        placement: Int,
        timeMs: Long,
        cargoInitial: Int,
        cargoDelivered: Int,
        rollovers: Int,
        grossPayout: Long,
        cargoLossPenalty: Long,
        netPayout: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val raceRef = userRef.collection("races").document()
            docPath = userRef.path

            val safeTime = timeMs.coerceIn(1000L, 3_600_000L)
            val safePlacement = placement.coerceIn(1, 4).toLong()
            val safeInitial = cargoInitial.coerceIn(1, 12).toLong()
            val safeDelivered = cargoDelivered.coerceIn(0, cargoInitial).toLong()
            val safeRollovers = rollovers.coerceIn(0, 100).toLong()
            val safeGross = grossPayout.coerceIn(0L, 1_000_000L)
            val safePenalty = cargoLossPenalty.coerceIn(0L, 1_000_000L)
            val safeNet = netPayout.coerceIn(0L, 1_000_000L)

            val newBestCantera = if (trackId == "cantera" && (profile.bestTimeCanteraMs == 0L || safeTime < profile.bestTimeCanteraMs)) safeTime else profile.bestTimeCanteraMs
            val newBestPantano = if (trackId == "pantano" && (profile.bestTimePantanoMs == 0L || safeTime < profile.bestTimePantanoMs)) safeTime else profile.bestTimePantanoMs
            val newBestRefineria = if (trackId == "refineria" && (profile.bestTimeRefineriaMs == 0L || safeTime < profile.bestTimeRefineriaMs)) safeTime else profile.bestTimeRefineriaMs

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "cash" to (profile.cash + safeNet).coerceIn(0L, 99_999_999L),
                    "totalRaces" to (profile.totalRaces + 1L).coerceAtMost(100_000L),
                    "totalWins" to (profile.totalWins + if (safePlacement == 1L) 1L else 0L).coerceAtMost(100_000L),
                    "bestPayout" to maxOf(profile.bestPayout, safeNet).coerceAtMost(10_000_000L),
                    "bestTimeCanteraMs" to newBestCantera,
                    "bestTimePantanoMs" to newBestPantano,
                    "bestTimeRefineriaMs" to newBestRefineria,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                raceRef,
                mapOf(
                    "userId" to uid,
                    "trackId" to trackId,
                    "truckId" to truckId,
                    "cargoId" to cargoId,
                    "placement" to safePlacement,
                    "timeMs" to safeTime,
                    "cargoInitial" to safeInitial,
                    "cargoDelivered" to safeDelivered,
                    "rollovers" to safeRollovers,
                    "grossPayout" to safeGross,
                    "cargoLossPenalty" to safePenalty,
                    "netPayout" to safeNet,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
