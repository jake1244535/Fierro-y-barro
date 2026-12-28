package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.ui.theme.AsphaltCharcoal
import com.example.ui.theme.BorderBrass
import com.example.ui.theme.HazardCrimson
import com.example.ui.theme.IronVoid
import com.example.ui.theme.OffWhiteSteel
import com.example.ui.theme.SunsetAmber
import com.example.ui.theme.SunsetOrange
import kotlinx.coroutines.delay

@Composable
fun AuthScreen(onAuthSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        withFrameNanos {}
        delay(250L)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_auth_hero)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IronVoid)
    ) {
        AsyncImage(
            model = R.drawable.img_auth_hero,
            contentDescription = "Camiones industriales corriendo en el barro al atardecer",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Moody industrial sunset vignette overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to IronVoid.copy(alpha = 0.90f),
                        0.52f to AsphaltCharcoal.copy(alpha = 0.62f),
                        1.0f to IronVoid.copy(alpha = 0.30f)
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 32.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = SunsetOrange,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalShipping,
                            contentDescription = null,
                            tint = IronVoid,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(24.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.labelLarge,
                        color = SunsetAmber
                    )
                }

                Text(
                    text = "FIERRO &\nBARRO",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 54.sp,
                        lineHeight = 52.sp
                    ),
                    color = OffWhiteSteel
                )

                Text(
                    text = "Domina las rutas de barro al atardecer. Compite contra camiones IA, evita volcar y protege tu mercancía para cobrar el máximo.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = OffWhiteSteel.copy(alpha = 0.86f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = SunsetAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Progreso, camiones y mejoras guardados en la nube.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OffWhiteSteel.copy(alpha = 0.78f)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        errorMessage = null
                        isLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                            }
                        )
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetOrange,
                        contentColor = IronVoid
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .widthIn(min = 260.dp)
                        .border(1.dp, SunsetAmber.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = IronVoid,
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.signing_in),
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.sign_in_google).uppercase(),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        )
                    }
                }

                if (errorMessage != null) {
                    Surface(
                        color = HazardCrimson.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.border(1.dp, HazardCrimson.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            color = OffWhiteSteel,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Right-side accent stat card framing the trucks
            Surface(
                color = IronVoid.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .border(1.dp, BorderBrass, RoundedCornerShape(10.dp))
                    .padding(top = 80.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "FÍSICA REAL 3D",
                        style = MaterialTheme.typography.labelLarge,
                        color = SunsetAmber
                    )
                    Text("• Suspensión y barro real", color = OffWhiteSteel, style = MaterialTheme.typography.bodyMedium)
                    Text("• Riesgo real de vuelco", color = OffWhiteSteel, style = MaterialTheme.typography.bodyMedium)
                    Text("• Carga suelta en la caja", color = OffWhiteSteel, style = MaterialTheme.typography.bodyMedium)
                    Text("• 3 rivales IA simultáneos", color = OffWhiteSteel, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
