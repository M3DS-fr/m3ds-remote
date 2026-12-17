package fr.m3ds.remote

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val IntroBg = Color(0xFF07070B)
private val IntroCyan = Color(0xFF3EF2FF)
private val IntroMuted = Color(0xFFA0A0B4)

/**
 * Intro néon (≈ 1,5 s) : le logo M3DS s'allume comme une enseigne.
 * Un toucher la passe. Sans animation si l'utilisateur a coupé les animations d'Android.
 */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    val done = rememberUpdatedState(onDone)
    val context = LocalContext.current
    val logo = remember { Animatable(0f) }
    val texts = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val animScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        if (animScale == 0f) {
            logo.snapTo(1f)
            texts.snapTo(1f)
            delay(800)
        } else {
            // Scintillement d'enseigne néon qui s'allume
            val flicker = listOf(0.15f to 70L, 0f to 60L, 0.5f to 70L, 0.1f to 60L, 0.7f to 70L, 0.35f to 60L, 0.9f to 80L)
            for ((v, ms) in flicker) {
                logo.snapTo(v)
                delay(ms)
            }
            launch { logo.animateTo(1f, tween(150)) }
            texts.animateTo(1f, tween(350))
            delay(450)
        }
        done.value()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(IntroBg)
            .pointerInput(Unit) { detectTapGestures { done.value() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Image(
                painter = painterResource(R.drawable.intro_logo),
                contentDescription = "M3DS, modélisation et impression 3D",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(0.86f).alpha(logo.value),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                "REMOTE",
                color = IntroCyan,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 12.sp,
                style = TextStyle(shadow = Shadow(IntroCyan, Offset.Zero, 18f)),
                modifier = Modifier.alpha(texts.value),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "v${BuildConfig.VERSION_NAME}",
                color = IntroMuted,
                fontSize = 13.sp,
                modifier = Modifier.alpha(texts.value),
            )
        }
        Text(
            "Touchez pour passer",
            color = Color(0xFF6A6A80),
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
                .alpha(texts.value),
        )
    }
}
