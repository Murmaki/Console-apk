package fr.gael.console.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gael.console.AppState
import kotlinx.coroutines.launch

/**
 * Animation de lancement : l'écran s'assombrit, la tuile grossit au centre,
 * deux anneaux lumineux s'élargissent, puis l'appli s'ouvre.
 */
@Composable
fun LaunchOverlay(state: AppState) {
    val tile = state.launching ?: return
    val theme = state.theme
    val fade = remember(tile) { Animatable(0f) }
    val zoom = remember(tile) { Animatable(0.7f) }
    val ring = remember(tile) { Animatable(0f) }
    LaunchedEffect(tile) {
        launch { fade.animateTo(1f, tween(260)) }
        launch { zoom.animateTo(1.15f, tween(520, easing = FastOutSlowInEasing)) }
        ring.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    Box(
        Modifier.fillMaxSize().background(theme.bg.copy(alpha = 0.92f * fade.value)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val base = size.minDimension * 0.22f
            for (i in 0 until 2) {
                val p = (ring.value - i * 0.25f).coerceIn(0f, 1f)
                if (p > 0f) {
                    drawCircle(
                        theme.accentColor.copy(alpha = (1f - p) * 0.8f),
                        radius = base + size.minDimension * 0.6f * p,
                        style = Stroke(width = (6f - 4f * p) * density),
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TileView(
                tile, theme, 150.dp, focused = true,
                modifier = Modifier.graphicsLayer {
                    scaleX = zoom.value
                    scaleY = zoom.value
                    alpha = fade.value
                },
            )
            Spacer(Modifier.height(18.dp))
            Text(
                tile.label,
                color = theme.textColor, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.alpha(fade.value),
            )
            val streaming = tile.category == fr.gael.console.Category.PC || tile.category == fr.gael.console.Category.CLOUD
            val n = state.net
            if (streaming && n != null) {
                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier
                        .alpha(fade.value)
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.surfaceColor.copy(alpha = 0.9f))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(n.detail, color = theme.textColor, fontSize = 13.sp)
                    if (state.pingLabel.isNotEmpty()) {
                        Text(state.pingLabel, color = theme.mutedColor, fontSize = 13.sp)
                    }
                    n.warning?.let {
                        Text("⚠ " + it, color = androidx.compose.ui.graphics.Color(0xFFFFA94D), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
