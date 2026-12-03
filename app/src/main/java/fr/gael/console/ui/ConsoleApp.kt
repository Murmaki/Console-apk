package fr.gael.console.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gael.console.AppState
import fr.gael.console.Screen

@Composable
fun ConsoleApp(state: AppState) {
    val theme = state.theme
    Box(Modifier.fillMaxSize()) {
        Backdrop(theme, state.customBackground, animate = state.bgAnimations, light = state.lowPowerDevice, dimCustom = state.customDim)

        AnimatedContent(
            targetState = state.screen,
            transitionSpec = {
                (fadeIn(tween(240)) + scaleIn(initialScale = 0.95f, animationSpec = tween(280))) togetherWith
                    (fadeOut(tween(160)) + scaleOut(targetScale = 1.03f, animationSpec = tween(160)))
            },
            label = "screen",
        ) { screen ->
            when (screen) {
                Screen.START -> StartScreen(state)
                Screen.HOME -> HomeScreen(state)
                Screen.DETAILS -> DetailsScreen(state)
                Screen.SETTINGS -> SettingsScreen(state)
            }
        }

        QuickMenuOverlay(state)
        LaunchOverlay(state)

        val message = state.toast
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(180)) + slideInVertically { it },
            exit = fadeOut(tween(180)) + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp),
        ) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(theme.surfaceColor).padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text(message ?: "", color = theme.textColor, fontSize = 14.sp)
            }
        }
    }
}
