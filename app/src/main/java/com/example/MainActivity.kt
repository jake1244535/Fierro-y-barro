package com.example

import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.auth.signOut
import com.example.data.GameCatalog
import com.example.data.GameRepository
import com.example.data.PlayerProfile
import com.example.data.UiState
import com.example.game.AudioFeedback
import com.example.game.GameHudSnapshot
import com.example.game.TruckPhysicsEngine
import com.example.game.TruckRenderer
import com.example.ui.AppScreen
import com.example.ui.GameViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CircuitsScreen
import com.example.ui.screens.GarageOverlay
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.RaceHudOverlay
import com.example.ui.screens.UpgradesScreen
import com.example.ui.theme.BorderBrass
import com.example.ui.theme.FierroBarroTheme
import com.example.ui.theme.IronVoid
import com.example.ui.theme.OffWhiteSteel
import com.example.ui.theme.RustedSteel
import com.example.ui.theme.SunsetAmber
import com.example.ui.theme.SunsetOrange
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Defer system bar hiding until after the first layout/draw pass to avoid stalling initial SurfaceSyncGroup.
        window.decorView.post {
            if (!isFinishing && !isDestroyed) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.statusBars())
            }
        }

        setContent {
            FierroBarroTheme {
                FierroBarroRoot()
            }
        }
    }
}

@Composable
private fun FierroBarroRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedGameHost(
                uid = user.uid,
                displayName = user.displayName ?: "Piloto Fierro"
            )
        }
    }
}

@Composable
private fun AuthenticatedGameHost(uid: String, displayName: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: GameViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                GameViewModel(
                    uid = uid,
                    displayName = displayName,
                    repository = GameRepository(context.applicationContext)
                )
            }
        }
    )

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val historyState by vm.raceHistoryState.collectAsStateWithLifecycle()
    val screen by vm.screen.collectAsStateWithLifecycle()
    val selectedTrackId by vm.selectedTrackId.collectAsStateWithLifecycle()
    val toastMsg by vm.toastMessage.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()

    val hudFlow = remember { MutableStateFlow(GameHudSnapshot()) }
    val hudSnapshot by hudFlow.collectAsStateWithLifecycle()
    val audio = remember { AudioFeedback(context.applicationContext) }
    val engine = remember {
        TruckPhysicsEngine(audio = audio) { snap ->
            hudFlow.value = snap
        }
    }
    val glViewHolder = remember { object { var view: GLSurfaceView? = null } }
    var mountGl by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Let the first Compose frame complete its ViewRootImpl sync before starting audio and EGL surfaces.
        withFrameNanos {}
        delay(120L)
        mountGl = true
        audio.start()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    glViewHolder.view?.onPause()
                    audio.updateEngine(0.15f, false, 0f)
                }
                Lifecycle.Event.ON_RESUME -> {
                    glViewHolder.view?.onResume()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glViewHolder.view?.onPause()
            audio.release()
        }
    }

    // Auto-dismiss transient toast banner
    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(2600L)
            vm.clearToast()
        }
    }

    // Save race result to Firestore automatically when race finishes
    val finishResult = hudSnapshot.finishResult
    val activeProfile = (profileState as? UiState.Success)?.data
    LaunchedEffect(finishResult, activeProfile?.userId) {
        if (finishResult != null && activeProfile != null) {
            vm.saveRaceResultOnce(activeProfile, finishResult)
        }
    }

    // Refresh 3D garage showcase whenever equipped truck, cargo, or upgrade levels change
    LaunchedEffect(
        screen,
        activeProfile?.equippedTruckId,
        activeProfile?.equippedCargoId,
        activeProfile?.railsLevel,
        activeProfile?.strapsLevel
    ) {
        if (screen != AppScreen.RACE && activeProfile != null) {
            val view = glViewHolder.view
            if (view != null) {
                view.queueEvent { engine.setupGarageShowcase(activeProfile) }
            } else {
                engine.setupGarageShowcase(activeProfile)
            }
        }
    }

    fun launchRace(profile: PlayerProfile, trackId: String) {
        engine.input.throttle = 0f
        engine.input.brake = 0f
        engine.input.steer = 0f
        val view = glViewHolder.view
        if (view != null) {
            view.queueEvent { engine.startRace(profile, trackId) }
        } else {
            engine.startRace(profile, trackId)
        }
        vm.navigateTo(AppScreen.RACE)
    }

    Box(modifier = Modifier.fillMaxSize().background(IronVoid)) {
        // Persistent live OpenGL ES 3D Viewport (mounted after the initial frame sync)
        if (mountGl) {
            AndroidView(
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(2)
                        preserveEGLContextOnPause = true
                        setRenderer(TruckRenderer(ctx.applicationContext, engine))
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        glViewHolder.view = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        when (val state = profileState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(IronVoid.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = SunsetOrange, modifier = Modifier.size(38.dp))
                        Text(
                            text = stringResource(R.string.loading_cloud),
                            style = MaterialTheme.typography.titleMedium,
                            color = OffWhiteSteel
                        )
                    }
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(IronVoid.copy(alpha = 0.90f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = RustedSteel,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.border(1.dp, BorderBrass, RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Error de sincronización", style = MaterialTheme.typography.headlineMedium, color = OffWhiteSteel)
                            Text(state.message, style = MaterialTheme.typography.bodyMedium, color = OffWhiteSteel.copy(alpha = 0.8f))
                            Button(
                                onClick = { vm.ensureProfileExists() },
                                colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = IronVoid)
                            ) {
                                Text(stringResource(R.string.retry), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            is UiState.Success -> {
                val profile = state.data
                val selectedTrack = GameCatalog.trackById(selectedTrackId)

                when (screen) {
                    AppScreen.GARAGE -> GarageOverlay(
                        profile = profile,
                        selectedTrack = selectedTrack,
                        onStartRace = { launchRace(profile, selectedTrack.id) },
                        onOpenCircuits = { vm.navigateTo(AppScreen.CIRCUITS) },
                        onOpenUpgrades = { vm.navigateTo(AppScreen.UPGRADES) },
                        onOpenHistory = { vm.navigateTo(AppScreen.HISTORY) },
                        onSignOut = {
                            audio.updateEngine(0.15f, false, 0f)
                            signOut(credentialManager, scope)
                        }
                    )
                    AppScreen.CIRCUITS -> CircuitsScreen(
                        profile = profile,
                        selectedTrackId = selectedTrackId,
                        onSelectTrack = { vm.selectTrack(it) },
                        onStartRace = { launchRace(profile, selectedTrackId) },
                        onBack = { vm.navigateTo(AppScreen.GARAGE) }
                    )
                    AppScreen.UPGRADES -> UpgradesScreen(
                        profile = profile,
                        isBusy = isBusy,
                        onBuyUpgrade = { vm.buyUpgrade(profile, it) },
                        onSelectOrBuyTruck = { vm.selectOrBuyTruck(profile, it) },
                        onSelectOrBuyCargo = { vm.selectOrBuyCargo(profile, it) },
                        onBack = { vm.navigateTo(AppScreen.GARAGE) }
                    )
                    AppScreen.HISTORY -> HistoryScreen(
                        historyState = historyState,
                        onBack = { vm.navigateTo(AppScreen.GARAGE) }
                    )
                    AppScreen.RACE -> RaceHudOverlay(
                        hud = hudSnapshot,
                        input = engine.input,
                        onPauseToggle = {
                            glViewHolder.view?.queueEvent { engine.togglePause() }
                        },
                        onRecoverTruck = {
                            glViewHolder.view?.queueEvent { engine.recoverPlayerTruck() }
                        },
                        onRestart = { launchRace(profile, selectedTrackId) },
                        onGoUpgrades = {
                            engine.input.throttle = 0f
                            engine.input.brake = 0f
                            engine.input.steer = 0f
                            glViewHolder.view?.queueEvent { engine.setupGarageShowcase(profile) }
                            vm.navigateTo(AppScreen.UPGRADES)
                        },
                        onExitGarage = {
                            engine.input.throttle = 0f
                            engine.input.brake = 0f
                            engine.input.steer = 0f
                            glViewHolder.view?.queueEvent { engine.setupGarageShowcase(profile) }
                            vm.navigateTo(AppScreen.GARAGE)
                        }
                    )
                }
            }
        }

        // Transient feedback toast banner
        AnimatedVisibility(
            visible = toastMsg != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 14.dp)
        ) {
            if (toastMsg != null) {
                Surface(
                    color = RustedSteel.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(1.dp, SunsetAmber.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = toastMsg ?: "",
                        style = MaterialTheme.typography.labelLarge,
                        color = SunsetAmber,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}
