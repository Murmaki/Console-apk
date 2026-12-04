package fr.gael.console.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import fr.gael.console.Action
import fr.gael.console.AppState
import fr.gael.console.ButtonMap
import fr.gael.console.TABS
import fr.gael.console.Tile
import kotlin.math.abs
import kotlin.math.sign

@Composable
fun HomeScreen(state: AppState) {
    val theme = state.theme
    val sideInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
    Column(Modifier.fillMaxSize().padding(vertical = 14.dp)) {
        // En-tête : onglets + état manette + heure
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(sideInsets).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            TABS.forEachIndexed { i, label ->
                val selected = i == state.tab
                val bg by animateColorAsState(if (selected) theme.textColor else theme.textColor.copy(alpha = 0f), tween(200), label = "tab")
                val fg by animateColorAsState(if (selected) theme.bg else theme.mutedColor, tween(200), label = "tabText")
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .clickable { if (state.tab != i) state.click(fr.gael.console.Sfx.Kind.MOVE); state.tab = i }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            // Onglet Paramètres, juste après le dernier onglet
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { state.click(); state.openSettings() }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Text("⚙  Paramètres", color = theme.mutedColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.size(9.dp).clip(CircleShape)
                    .background(if (state.controllerConnected) theme.accentColor else theme.mutedColor.copy(alpha = 0.4f)),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (state.usingController) "Manette" else if (state.controllerConnected) "Tactile · manette connectée" else "Tactile",
                color = theme.mutedColor, fontSize = 13.sp,
            )
            state.net?.let { n ->
                Spacer(Modifier.width(14.dp))
                Text(
                    n.short,
                    color = if (n.warning != null) androidx.compose.ui.graphics.Color(0xFFFFA94D) else theme.mutedColor,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.width(16.dp))
            Clock(theme)
        }

        // Carrousel
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val big = min(min(maxHeight * 0.6f, maxWidth * 0.17f), 140.dp)
            key(state.tab) {
                Carousel(state, state.currentList(), big)
            }
        }

        // Nom de l'appli sélectionnée (animé)
        val tile = state.focusedTile()
        AnimatedContent(
            targetState = tile,
            transitionSpec = { (fadeIn(tween(220)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(120)) },
            contentKey = { it?.packageName + "/" + it?.activity },
            modifier = Modifier.fillMaxWidth(),
            label = "title",
        ) { t ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    t?.label ?: "Rien ici pour l'instant",
                    color = theme.textColor, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    t?.subtitle ?: "Installe une appli ou change d'onglet",
                    color = theme.mutedColor, fontSize = 14.sp,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        if (!state.usingController) {
            Footer(state) {
                Text("Touche : lancer  ·  Appui long : détails  ·  Glisse : parcourir", color = theme.mutedColor, fontSize = 13.sp)
            }
        } else Footer(state) {
            @Suppress("UNUSED_VARIABLE")
            val v = state.buttonsVersion // relit les boutons après une modification
            ButtonHint(ButtonMap.keyName(state.buttons.keyFor(Action.CONFIRM)), "Lancer", theme)
            ButtonHint(ButtonMap.keyName(state.buttons.keyFor(Action.DETAILS)), "Détails", theme)
            ButtonHint(ButtonMap.keyName(state.buttons.keyFor(Action.QUICK_MENU)), "Menu rapide", theme)
            ButtonHint(ButtonMap.keyName(state.buttons.keyFor(Action.SETTINGS)), "Paramètres", theme)
        }
    }
}

@Composable
fun Footer(state: AppState, content: @Composable () -> Unit) {
    val theme = state.theme
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        content()
    }
}

@Composable
private fun Carousel(state: AppState, list: List<Tile>, big: androidx.compose.ui.unit.Dp) {
    val theme = state.theme
    if (list.isEmpty()) {
        Text(if (state.tab == 2) "Aucun jeu PC : dans Artemis/Moonlight, appui long sur un jeu > « Créer un raccourci »" else "Aucune appli dans cet onglet", color = theme.mutedColor, fontSize = 16.sp)
        return
    }
    val focus = state.focusIndex()
    val pos by animateFloatAsState(
        targetValue = focus.toFloat(),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "carousel",
    )
    val density = LocalDensity.current
    val smallRatio = 0.62f
    val gapPx = with(density) { 22.dp.toPx() }
    val bigPx = with(density) { big.toPx() }
    val smallPx = bigPx * smallRatio
    val firstStep = bigPx / 2f + gapPx + smallPx / 2f
    val step = smallPx + gapPx
    val drag = remember { mutableFloatStateOf(0f) }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(list.size) {
                detectHorizontalDragGestures(onDragEnd = { drag.floatValue = 0f }) { change, dx ->
                    change.consume()
                    drag.floatValue += dx
                    val threshold = step * 0.6f
                    if (drag.floatValue < -threshold) {
                        state.tabFocus[state.tab] = (state.focusIndex() + 1).coerceAtMost(list.size - 1)
                        state.click(fr.gael.console.Sfx.Kind.MOVE)
                        drag.floatValue = 0f
                    } else if (drag.floatValue > threshold) {
                        state.tabFocus[state.tab] = (state.focusIndex() - 1).coerceAtLeast(0)
                        state.click(fr.gael.console.Sfx.Kind.MOVE)
                        drag.floatValue = 0f
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val from = (focus - 7).coerceAtLeast(0)
        val to = (focus + 7).coerceAtMost(list.size - 1)
        for (i in from..to) {
            val t = list[i]
            key(t.packageName + "/" + t.activity) {
                val d = i - pos
                val ad = abs(d)
                val near = ad.coerceAtMost(1f)
                val x = sign(d) * (near * firstStep + (ad - 1f).coerceAtLeast(0f) * step)
                val scale = 1f - (1f - smallRatio) * near
                TileView(
                    tile = t,
                    theme = theme,
                    size = big,
                    focused = i == focus,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = x
                            scaleX = scale
                            scaleY = scale
                            alpha = (1f - 0.3f * near - 0.12f * (ad - 1f).coerceAtLeast(0f)).coerceIn(0f, 1f)
                        }
                        .pointerInput(i, focus) {
                            detectTapGestures(
                                onTap = {
                                    if (i == focus) {
                                        state.handle(Action.CONFIRM)
                                    } else {
                                        state.click(fr.gael.console.Sfx.Kind.MOVE)
                                        state.tabFocus[state.tab] = i
                                    }
                                },
                                onLongPress = { state.click(); state.openDetails(t) },
                            )
                        },
                )
            }
        }
    }
}
