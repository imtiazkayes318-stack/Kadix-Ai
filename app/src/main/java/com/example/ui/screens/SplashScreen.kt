package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.core.attemptAutoSignIn
import com.example.ui.components.KadixBrandBadge
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.SilverGray
import com.example.ui.theme.SoftWhite
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onboardingCompleted: Boolean,
    onNavigateOnboarding: () -> Unit,
    onNavigateAuth: () -> Unit,
    onNavigateHome: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(0.84f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, animationSpec = tween(550))
    }

    LaunchedEffect(onboardingCompleted) {
        val credentialManager = CredentialManager.create(context)
        var navigated = false
        fun goNext(authenticated: Boolean) {
            if (navigated) return
            navigated = true
            when {
                !onboardingCompleted -> onNavigateOnboarding()
                authenticated -> onNavigateHome()
                else -> onNavigateAuth()
            }
        }
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { goNext(authenticated = true) },
            onUnauthenticated = { goNext(authenticated = false) },
            scope = scope
        )
        delay(1200)
        if (!navigated) {
            goNext(authenticated = false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        ElectricBlue.copy(alpha = 0.22f),
                        MidnightNavy
                    )
                )
            )
            .systemBarsPadding()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
        ) {
            KadixBrandBadge(sizeDp = 92)
            Spacer(Modifier.height(24.dp))
            Text(
                text = "KADIX AI",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                ),
                color = SoftWhite
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Your Intelligence. Your Workspace.",
                style = MaterialTheme.typography.bodyLarge,
                color = SilverGray
            )
            Spacer(Modifier.height(36.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                color = ElectricBlue,
                strokeWidth = 2.5.dp
            )
        }

        Text(
            text = "KADIX DIGITAL",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
            color = SilverGray.copy(alpha = 0.7f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }
}
