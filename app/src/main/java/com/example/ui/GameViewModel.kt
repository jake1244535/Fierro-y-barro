package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CargoSpec
import com.example.data.GameCatalog
import com.example.data.GameRepository
import com.example.data.PlayerProfile
import com.example.data.RaceRecord
import com.example.data.TruckSpec
import com.example.data.UiState
import com.example.data.UpgradeType
import com.example.game.RaceFinishResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppScreen { GARAGE, CIRCUITS, UPGRADES, HISTORY, RACE }

class GameViewModel(
    private val uid: String,
    private val displayName: String,
    private val repository: GameRepository
) : ViewModel() {

    private val _screen = MutableStateFlow(AppScreen.GARAGE)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _selectedTrackId = MutableStateFlow("cantera")
    val selectedTrackId: StateFlow<String> = _selectedTrackId.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastSavedRaceKey = MutableStateFlow<String?>(null)

    val profileState: StateFlow<UiState<PlayerProfile>> = repository.observeProfile(uid)
        .map<PlayerProfile?, UiState<PlayerProfile>> { profile ->
            if (profile != null) UiState.Success(profile) else UiState.Loading
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(UiState.Error(root.message ?: "Error al sincronizar el garaje."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val raceHistoryState: StateFlow<UiState<List<RaceRecord>>> = repository.observeRaceHistory(uid)
        .map<List<RaceRecord>, UiState<List<RaceRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(UiState.Error(root.message ?: "Error al cargar el historial."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        ensureProfileExists()
    }

    fun ensureProfileExists() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.ensureProfile(displayName)
            _isBusy.value = false
            res.onFailure {
                _toastMessage.value = "Error al inicializar tu perfil: ${it.localizedMessage ?: "revisa tu conexión"}"
            }
        }
    }

    fun navigateTo(target: AppScreen) {
        _screen.value = target
    }

    fun selectTrack(trackId: String) {
        _selectedTrackId.value = trackId
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun buyUpgrade(profile: PlayerProfile, type: UpgradeType) {
        if (_isBusy.value) return
        val lvl = profile.levelOf(type)
        if (lvl >= GameCatalog.MAX_UPGRADE_LEVEL) return
        val cost = type.costForNextLevel(lvl)
        if (profile.cash < cost) {
            _toastMessage.value = "Necesitas ${GameCatalog.formatCash(cost - profile.cash)} más."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.purchaseUpgrade(profile, type)
            _isBusy.value = false
            res.onSuccess {
                _toastMessage.value = "${type.label} mejorado a nivel ${lvl + 1}"
            }.onFailure {
                _toastMessage.value = "No se pudo aplicar la mejora."
            }
        }
    }

    fun selectOrBuyTruck(profile: PlayerProfile, truck: TruckSpec) {
        if (_isBusy.value) return
        val owned = profile.unlockedTruckIds.contains(truck.id)
        if (!owned && profile.cash < truck.unlockCost) {
            _toastMessage.value = "Necesitas ${GameCatalog.formatCash(truck.unlockCost - profile.cash)} más."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.unlockOrEquipTruck(profile, truck)
            _isBusy.value = false
            res.onSuccess {
                _toastMessage.value = if (owned) "${truck.name} equipado" else "¡${truck.name} desbloqueado!"
            }.onFailure {
                _toastMessage.value = "No se pudo actualizar el camión."
            }
        }
    }

    fun selectOrBuyCargo(profile: PlayerProfile, cargo: CargoSpec) {
        if (_isBusy.value) return
        val owned = profile.unlockedCargoIds.contains(cargo.id)
        if (!owned && profile.cash < cargo.unlockCost) {
            _toastMessage.value = "Necesitas ${GameCatalog.formatCash(cargo.unlockCost - profile.cash)} más."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.unlockOrEquipCargo(profile, cargo)
            _isBusy.value = false
            res.onSuccess {
                _toastMessage.value = if (owned) "Carga: ${cargo.name}" else "¡${cargo.name} desbloqueada!"
            }.onFailure {
                _toastMessage.value = "No se pudo actualizar la mercancía."
            }
        }
    }

    fun saveRaceResultOnce(profile: PlayerProfile, result: RaceFinishResult) {
        val key = "${result.trackId}_${result.timeMs}_${result.netPayout}"
        if (_lastSavedRaceKey.value == key) return
        _lastSavedRaceKey.value = key

        viewModelScope.launch {
            val res = repository.recordRaceResult(
                profile = profile,
                trackId = result.trackId,
                truckId = result.truckId,
                cargoId = result.cargoId,
                placement = result.placement,
                timeMs = result.timeMs,
                cargoInitial = result.cargoInitial,
                cargoDelivered = result.cargoDelivered,
                rollovers = result.rollovers,
                grossPayout = result.grossPayout,
                cargoLossPenalty = result.cargoLossPenalty,
                netPayout = result.netPayout
            )
            res.onSuccess {
                _toastMessage.value = "+${GameCatalog.formatCash(result.netPayout)} guardados en la nube"
            }.onFailure {
                _lastSavedRaceKey.value = null
                _toastMessage.value = "No se pudo guardar el resultado en la nube."
            }
        }
    }
}
