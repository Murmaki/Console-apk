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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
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
fun Backdrop(theme: ConsoleTheme, customBackground: String?, animate: Boolean = true, light: Boolean = false, dimCustom: Boolean = true) {
    val path = customBackground ?: theme.backgroundImage?.takeIf { !it.startsWith("http") }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = if (path == null) null else withContext(Dispatchers.IO) { loadScaled(path, 2400) }
    }
    Box(Modifier.fillMaxSize().background(theme.bg)) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bmp, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // Les photos perso sont assombries pour la lisibilité ; les fonds de thème le sont déjà.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (customBackground != null && dimCustom) 0.45f else 0.15f)))
        }
        if (theme.animatedBackground && animate) {
            when (theme.backgroundStyle) {
                "wave" -> AnimatedWave(theme.accentColor, light)
                "bubbles" -> AnimatedBubbles(theme.accentColor, light)
                "pixels" -> AnimatedPixels(theme.accentColor, light)
                "embers" -> AnimatedEmbers(theme.accentColor, light)
                "fog" -> AnimatedFog(theme.accentColor, light)
                else -> AnimatedGlow(theme.accentColor, light)
            }
        }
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

@Composable
private fun loopProgress(durationMs: Int, label: String): Float {
    val t = rememberInfiniteTransition(label = label)
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart),
        label = label,
    )
    return p
}

/** Rubans lumineux qui ondulent lentement (esprit menu de console des années 2000). */
@Composable
private fun AnimatedWave(accent: Color, light: Boolean) {
    val p = loopProgress(24_000, "wave")
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val ribbons = if (light) 2 else 4
        val step = if (light) 24f else 10f
        for (r in 0 until ribbons) {
            val phase = (p + r * 0.17f) * 2f * PI.toFloat()
            val amp = h * (0.08f + 0.03f * r)
            val baseY = h * (0.55f + 0.04f * r)
            val path = Path()
            var x = 0f
            path.moveTo(0f, baseY + amp * sin(phase))
            while (x <= w) {
                val k = x / w * 2f * PI.toFloat()
                path.lineTo(x, baseY + amp * sin(k * (1.1f + r * 0.15f) + phase) + amp * 0.4f * sin(k * 2.3f - phase))
                x += step
            }
            drawPath(path, accent.copy(alpha = 0.22f - r * 0.04f), style = Stroke(width = (2.5f - r * 0.4f) * density))
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.10f))), topLeft = Offset(0f, h * 0.45f), size = Size(w, h * 0.55f))
    }
}

/** Bulles translucides qui remontent doucement. */
@Composable
private fun AnimatedBubbles(accent: Color, light: Boolean) {
    val p = loopProgress(28_000, "bubbles")
    val bubbles = remember(light) { List(if (light) 7 else 16) { i -> Triple((i * 0.173f + 0.05f) % 1f, (i * 0.379f) % 1f, 0.4f + (i % 4) * 0.25f) } }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        bubbles.forEachIndexed { i, (x, y0, s) ->
            val y = ((y0 - p * s * 2f) % 1f + 1f) % 1f
            val r = h * (0.03f + 0.025f * s)
            val c = Offset(x * w + sin((p * 6f + i) * PI.toFloat()) * r * 0.6f, y * (h + 2 * r) - r)
            drawCircle(accent.copy(alpha = 0.10f), radius = r, center = c)
            drawCircle(accent.copy(alpha = 0.35f), radius = r, center = c, style = Stroke(width = 1.5f * density))
            drawCircle(Color.White.copy(alpha = 0.25f), radius = r * 0.18f, center = Offset(c.x - r * 0.35f, c.y - r * 0.35f))
        }
    }
}

/** Gros pixels qui défilent + lignes de balayage façon vieil écran. */
@Composable
private fun AnimatedPixels(accent: Color, light: Boolean) {
    val p = loopProgress(20_000, "pixels")
    val blocks = remember(light) { List(if (light) 10 else 24) { i -> Triple((i * 0.211f) % 1f, (i * 0.437f + 0.1f) % 1f, 1 + i % 3) } }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val px = 6f * density
        blocks.forEach { (x0, y, k) ->
            val x = ((x0 + p * k * 0.5f) % 1f) * w
            drawRect(accent.copy(alpha = 0.10f + 0.06f * k), topLeft = Offset((x / px).toInt() * px, (y * h / px).toInt() * px), size = Size(px * k, px * k))
        }
        if (!light) {
            var yy = 0f
            while (yy < h) {
                drawRect(Color.Black.copy(alpha = 0.18f), topLeft = Offset(0f, yy), size = Size(w, density))
                yy += 3f * density
            }
        }
    }
}

/** Braises qui s'élèvent en vacillant, comme au-dessus d'un feu. */
@Composable
private fun AnimatedEmbers(accent: Color, light: Boolean) {
    val p = loopProgress(16_000, "embers")
    val embers = remember(light) {
        List(if (light) 14 else 40) { i -> floatArrayOf((i * 0.137f + 0.03f) % 1f, (i * 0.613f) % 1f, 0.6f + (i % 5) * 0.2f, (i % 7) / 7f) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        embers.forEach { e ->
            val y = ((e[1] - p * e[2] * 2f) % 1f + 1f) % 1f
            val sway = sin((p * 10f * e[2] + e[3] * 6f) * PI.toFloat()) * w * 0.012f
            val flicker = 0.5f + 0.5f * sin((p * 40f + e[3] * 13f) * PI.toFloat())
            val fadeTop = (y * 1.4f).coerceAtMost(1f) // s'éteignent en montant
            val c = Offset(e[0] * w + sway, y * h)
            val r = (1.5f + e[2] * 1.6f) * density
            drawCircle(accent.copy(alpha = 0.18f * fadeTop * flicker), radius = r * 3.5f, center = c)
            drawCircle(Color(0xFFFFD27A).copy(alpha = 0.85f * fadeTop * flicker), radius = r, center = c)
        }
    }
}

/** Nappes de brume qui dérivent lentement au ras du sol. */
@Composable
private fun AnimatedFog(accent: Color, light: Boolean) {
    val p = loopProgress(60_000, "fog")
    val banks = remember(light) { List(if (light) 3 else 6) { i -> floatArrayOf((i * 0.29f) % 1f, 0.55f + (i % 3) * 0.13f, 0.5f + (i % 4) * 0.25f) } }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        banks.forEach { b ->
            val x = (((b[0] + p * b[2]) % 1f) * 1.6f - 0.3f) * w
            val c = Offset(x, b[1] * h)
            val rx = w * 0.35f
            drawOval(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), center = c, radius = rx),
                topLeft = Offset(c.x - rx, c.y - rx * 0.22f),
                size = Size(rx * 2f, rx * 0.44f),
            )
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.06f))), topLeft = Offset(0f, h * 0.6f), size = Size(w, h * 0.4f))
    }
}
