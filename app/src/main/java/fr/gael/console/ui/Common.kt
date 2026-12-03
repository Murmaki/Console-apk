package fr.gael.console.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gael.console.ConsoleTheme
import fr.gael.console.Tile
import fr.gael.console.TileShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun ConsoleTheme.shape(): Shape = when (tileShape) {
    TileShape.CIRCLE -> CircleShape
    TileShape.ROUNDED -> RoundedCornerShape(26)
    TileShape.SQUARE -> RoundedCornerShape(10)
}

/** Ajoute une bordure seulement si l'épaisseur est > 0 (0.dp dessinerait un trait d'1 px). */
fun Modifier.optionalBorder(width: Float, color: Color, shape: Shape): Modifier =
    if (width > 0f) this.border(width.dp, color, shape) else this

/** Bordure de focus animée, utilisée pour la navigation à la manette. */
@Composable
fun Modifier.focusRing(focused: Boolean, theme: ConsoleTheme, shape: Shape = RoundedCornerShape(14.dp)): Modifier {
    val c by animateColorAsState(if (focused) theme.accentColor else Color.Transparent, tween(160), label = "ring")
    return this.border(2.dp, c, shape)
}

/** Fond : couleur du thème, image éventuelle, halos animés très doux (fond noir conservé pour l'OLED). */
@Composable
fun Backdrop(theme: ConsoleTheme, customBackground: String?, animate: Boolean = true, light: Boolean = false) {
    val path = customBackground ?: theme.backgroundImage?.takeIf { !it.startsWith("http") }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = if (path == null) null else withContext(Dispatchers.IO) { loadScaled(path, 2400) }
    }
    Box(Modifier.fillMaxSize().background(theme.bg)) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bmp, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        }
        if (theme.animatedBackground && animate) AnimatedGlow(theme.accentColor, light)
    }
}

private fun loadScaled(path: String, maxSide: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()

@Composable
private fun AnimatedGlow(accent: Color, light: Boolean) {
    val transition = rememberInfiniteTransition(label = "glow")
    val p by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(30_000, easing = LinearEasing), RepeatMode.Restart),
        label = "p",
    )
    val dots = remember(light) { List(if (light) 8 else 22) { i -> Triple((i * 0.137f) % 1f, (i * 0.291f) % 1f, 0.5f + (i % 5) * 0.25f) } }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        for (i in 0 until (if (light) 2 else 3)) {
            val a = (p + i / 3f) * 2f * PI.toFloat()
            val center = Offset(w * (0.5f + 0.38f * cos(a)), h * (0.5f + 0.32f * sin(a * 2f)))
            val r = h * (0.6f + 0.12f * i)
            drawCircle(
                brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.12f), Color.Transparent), center = center, radius = r),
                radius = r, center = center,
            )
        }
        // Petites particules qui montent lentement.
        dots.forEach { (x, y0, speed) ->
            val y = ((y0 - p * speed * 3f) % 1f + 1f) % 1f
            drawCircle(accent.copy(alpha = 0.22f), radius = 1.6f + speed * 1.4f, center = Offset(x * w, y * h))
        }
    }
}

/** Une tuile du carrousel. */
@Composable
fun TileView(tile: Tile, theme: ConsoleTheme, size: Dp, focused: Boolean, modifier: Modifier = Modifier) {
    val shape = theme.shape()
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.55f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse",
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (focused) {
            Box(Modifier.fillMaxSize().border(3.dp, theme.accentColor.copy(alpha = pulse), shape))
        }
        Box(
            Modifier
                .padding(size * 0.06f)
                .fillMaxSize()
                .clip(shape)
                .background(theme.tileColor)
                .optionalBorder(theme.borderWidth, theme.border, shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(tile.icon, contentDescription = tile.label, modifier = Modifier.fillMaxSize(0.74f))
        }
    }
}

/** Rappel d'un bouton de manette en bas d'écran. */
@Composable
fun ButtonHint(key: String, label: String, theme: ConsoleTheme) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(theme.textColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(key.take(3), color = theme.textColor, fontSize = if (key.length > 1) 9.sp else 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = theme.mutedColor, fontSize = 13.sp)
    }
    Spacer(Modifier.width(16.dp))
}

@Composable
fun Clock(theme: ConsoleTheme) {
    val time by produceState(initialValue = now()) {
        while (true) {
            value = now()
            delay(10_000)
        }
    }
    Text(time, color = theme.textColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
}

private fun now(): String = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date())
