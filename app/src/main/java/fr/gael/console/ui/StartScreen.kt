package fr.gael.console.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gael.console.AppState
import fr.gael.console.Screen

/** Écran de démarrage : logo animé puis « Appuie sur une touche ». */
@Composable
fun StartScreen(state: AppState) {
    val theme = state.theme
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        intro.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
    }
    val t = rememberInfiniteTransition(label = "start")
    val blink by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "blink")
    val glow by t.animateFloat(0.6f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "glow")

    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                state.click()
                state.screen = Screen.HOME
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Canvas(
                Modifier
                    .size(130.dp)
                    .graphicsLayer {
                        val v = intro.value
                        scaleX = 0.6f + 0.4f * v
                        scaleY = 0.6f + 0.4f * v
                        alpha = v
                    },
            ) {
                val r = size.minDimension / 2f
                drawCircle(
                    Brush.radialGradient(listOf(theme.accentColor.copy(alpha = 0.35f * glow), Color.Transparent), radius = r * 1.0f),
                    radius = r,
                )
                drawCircle(theme.accentColor, radius = r * 0.62f, style = Stroke(width = r * 0.2f))
                drawCircle(theme.accentColor, radius = r * 0.16f)
            }
            Text(
                "CONSOLE",
                color = theme.textColor, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp,
                modifier = Modifier.alpha(intro.value),
            )
            Text(
                if (state.usingController || state.controllerConnected) "Appuie sur une touche" else "Touche l'écran pour commencer",
                color = theme.mutedColor, fontSize = 15.sp,
                modifier = Modifier.alpha(if (intro.value < 1f) 0f else blink),
            )
        }
    }
}
