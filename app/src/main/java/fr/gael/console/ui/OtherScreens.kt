package fr.gael.console.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.gael.console.Action
import fr.gael.console.AppState
import fr.gael.console.ButtonMap
import fr.gael.console.ConsoleTheme
import fr.gael.console.QUICK_ITEMS
import fr.gael.console.REMAPPABLE
import fr.gael.console.SECTIONS
import fr.gael.console.THEME_COLS

// ====================================================================== Fiche d'une appli

@Composable
fun DetailsScreen(state: AppState) {
    val theme = state.theme
    val tile = state.detailsTile ?: return
    Column(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 32.dp, vertical = 18.dp),
    ) {
        Text(
            "‹  Accueil / " + tile.category.label,
            color = theme.mutedColor, fontSize = 14.sp,
            modifier = Modifier.clickable { state.click(fr.gael.console.Sfx.Kind.BACK); state.screen = fr.gael.console.Screen.HOME },
        )
        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TileView(tile, theme, 160.dp, focused = true)
            Spacer(Modifier.width(36.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tile.subtitle.uppercase(), color = theme.accentColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
                Text(tile.label, color = theme.textColor, fontSize = 36.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(tile.packageName, color = theme.mutedColor, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton("▶  Lancer", primary = true, focused = state.detailsFocus == 0, theme = theme) {
                        state.detailsFocus = 0; state.handle(Action.CONFIRM)
                    }
                    PillButton(if (tile.shortcutId != null) "Retirer" else "Infos de l'appli", primary = false, focused = state.detailsFocus == 1, theme = theme) {
                        state.detailsFocus = 1; state.handle(Action.CONFIRM)
                    }
                }
            }
        }
        Footer(state) {
            ButtonHint(ButtonMap.keyName(state.buttons.keyFor(Action.CONFIRM)), "Valider", theme)
            ButtonHint(ButtonMap.keyName(state.buttons.keyFor(Action.BACK)), "Retour", theme)
        }
    }
}

@Composable
fun PillButton(text: String, primary: Boolean, focused: Boolean, theme: ConsoleTheme, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, tween(160), label = "pill")
    val bg = if (primary) theme.accentColor else theme.surfaceColor
    val fg = if (primary) theme.bg else theme.textColor
    Box(
        Modifier
            .padding(4.dp)
            .size(width = (170 * scale).dp, height = (50 * scale).dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .focusRing(focused && !primary, theme, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

// ====================================================================== Menu rapide

@Composable
fun QuickMenuOverlay(state: AppState) {
    val theme = state.theme
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = state.quickOpen, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { state.click(fr.gael.console.Sfx.Kind.BACK); state.quickOpen = false },
            )
        }
        AnimatedVisibility(
            visible = state.quickOpen,
            enter = slideInHorizontally(tween(260)) { it } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it } + fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Column(
                Modifier
                    .fillMaxHeight()
                    .width(340.dp)
                    .background(theme.surfaceColor)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Menu rapide", color = theme.textColor, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Clock(theme)
                }
                QUICK_ITEMS.forEachIndexed { i, label ->
                    val focused = state.quickFocus == i
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (focused) theme.bg.copy(alpha = 0.6f) else Color.Transparent)
                            .focusRing(focused, theme)
                            .clickable { state.activateQuick(i) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, color = theme.textColor, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        when (i) {
                            0 -> Switch(state.noTouch, theme)
                            1 -> LevelBar(if (state.brightness < 0f) 0.5f else state.brightness, theme,
                                onMinus = { state.click(fr.gael.console.Sfx.Kind.MOVE); state.quickFocus = 1; state.adjustQuick(false) },
                                onPlus = { state.click(fr.gael.console.Sfx.Kind.MOVE); state.quickFocus = 1; state.adjustQuick(true) })
                            2 -> LevelBar(state.volume, theme,
                                onMinus = { state.click(fr.gael.console.Sfx.Kind.MOVE); state.quickFocus = 2; state.adjustQuick(false) },
                                onPlus = { state.click(fr.gael.console.Sfx.Kind.MOVE); state.quickFocus = 2; state.adjustQuick(true) })
                            else -> Unit
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "Appui long sur Select : réactive le tactile",
                    color = theme.mutedColor, fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
fun Switch(on: Boolean, theme: ConsoleTheme) {
    val knob by animateFloatAsState(if (on) 1f else 0f, tween(180), label = "switch")
    val track by animateColorAsState(if (on) theme.accentColor else theme.mutedColor.copy(alpha = 0.35f), tween(180), label = "track")
    Box(Modifier.size(width = 46.dp, height = 26.dp).clip(RoundedCornerShape(50)).background(track)) {
        Box(
            Modifier
                .padding(start = (3 + 20 * knob).dp, top = 3.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
fun LevelBar(level: Float, theme: ConsoleTheme, onMinus: () -> Unit, onPlus: () -> Unit) {
    val animated by animateFloatAsState(level.coerceIn(0f, 1f), tween(160), label = "level")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("−", color = theme.textColor, fontSize = 20.sp, modifier = Modifier.clickable(onClick = onMinus).padding(horizontal = 6.dp))
        Box(Modifier.size(width = 100.dp, height = 6.dp).clip(RoundedCornerShape(50)).background(theme.mutedColor.copy(alpha = 0.3f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(animated).background(theme.accentColor))
        }
        Text("+", color = theme.textColor, fontSize = 20.sp, modifier = Modifier.clickable(onClick = onPlus).padding(horizontal = 6.dp))
    }
}

// ====================================================================== Paramètres

@Composable
fun SettingsScreen(state: AppState) {
    val theme = state.theme
    Row(Modifier.fillMaxSize()) {
        // Colonne des rubriques
        Column(
            Modifier
                .fillMaxHeight()
                .width(230.dp)
                .background(theme.surfaceColor.copy(alpha = 0.85f))
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("PARAMÈTRES", color = theme.mutedColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp,
                modifier = Modifier.padding(start = 10.dp, bottom = 10.dp))
            SECTIONS.forEachIndexed { i, label ->
                val selected = i == state.section
                val bg by animateColorAsState(
                    when {
                        selected && !state.inContent -> theme.accentColor
                        selected -> theme.bg.copy(alpha = 0.6f)
                        else -> Color.Transparent
                    }, tween(160), label = "section",
                )
                Text(
                    label,
                    color = if (selected && !state.inContent) theme.bg else if (selected) theme.accentColor else theme.mutedColor,
                    fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .clickable { state.click(fr.gael.console.Sfx.Kind.MOVE); state.section = i; state.inContent = false; state.contentFocus = 0 }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text("‹  Retour à l'accueil", color = theme.mutedColor, fontSize = 14.sp,
                modifier = Modifier.clickable { state.click(fr.gael.console.Sfx.Kind.BACK); state.screen = fr.gael.console.Screen.HOME }.padding(10.dp))
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Text(SECTIONS[state.section], color = theme.textColor, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.weight(1f)) {
                when (state.section) {
                    0 -> ThemesSection(state)
                    1 -> WallpapersSection(state)
                    2 -> ControllerSection(state)
                    3 -> AppsSection(state)
                    4 -> GeneralSection(state)
                    5 -> StreamingSection(state)
                    else -> UpdateSection(state)
                }
            }
        }
    }
}

private fun cf(state: AppState, i: Int) = state.inContent && state.contentFocus == i

@Composable
private fun ThemesSection(state: AppState) {
    val theme = state.theme
    val entries = state.themeEntries()
    val rows = entries.chunked(THEME_COLS)
    val listState = rememberLazyListState()
    LaunchedEffect(state.contentFocus, state.inContent) {
        if (state.inContent) {
            val f = state.contentFocus
            val row = if (f < 2) f else 3 + (f - 2) / THEME_COLS
            listState.animateScrollToItem(row)
        }
    }
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(theme.surfaceColor)
                        .focusRing(cf(state, 0), theme, RoundedCornerShape(50))
                        .clickable { state.activateContent(0) }
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                ) {
                    Text("Actualiser le catalogue GitHub", color = theme.textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(14.dp))
                Text(state.catalogStatus, color = theme.mutedColor, fontSize = 13.sp)
            }
        }
        item {
            SettingRow(state, 1, "Forme des tuiles", "Indépendante du thème : touche pour changer") {
                Chip(fr.gael.console.SHAPE_LABELS[state.shapeOverride] ?: "Celle du thème", true, theme)
            }
        }
        item {
            Column {
                Text(
                    "Lien du catalogue : un dépôt GitHub (github.com/pseudo/depot) ou un fichier index.json",
                    color = theme.mutedColor, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp),
                )
                OutlinedTextField(
                    value = state.catalogUrl,
                    onValueChange = { state.updateCatalogUrl(it) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = theme.textColor,
                        unfocusedTextColor = theme.textColor,
                        focusedBorderColor = theme.accentColor,
                        unfocusedBorderColor = theme.mutedColor.copy(alpha = 0.4f),
                        cursorColor = theme.accentColor,
                    ),
                )
            }
        }
        itemsIndexed(rows) { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEachIndexed { c, t ->
                    val index = 2 + r * THEME_COLS + c
                    ThemeCard(state, t, cf(state, index), Modifier.weight(1f)) { state.activateContent(index) }
                }
                repeat(THEME_COLS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ThemeCard(state: AppState, t: ConsoleTheme, focused: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val theme = state.theme
    val active = t.id == theme.id
    val installed = state.isInstalled(t)
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(theme.surfaceColor)
            .focusRing(focused || active, theme, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(10.dp)).background(t.bg),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(28.dp, 42.dp, 28.dp).forEach { s ->
                Box(Modifier.size(s).clip(t.shape()).background(t.tileColor).optionalBorder(t.borderWidth, t.border, t.shape()))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.name, color = theme.textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when { active -> "Actif"; installed -> "Installé"; else -> t.author },
                    color = theme.mutedColor, fontSize = 12.sp,
                )
            }
            Text(
                when { active -> "✓"; installed -> "Appliquer"; else -> "Installer" },
                color = if (active) theme.accentColor else theme.textColor,
                fontSize = 12.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SettingRow(
    state: AppState,
    index: Int,
    title: String,
    subtitle: String? = null,
    trailing: @Composable () -> Unit = {},
) {
    val theme = state.theme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(theme.surfaceColor)
            .focusRing(cf(state, index), theme)
            .clickable { state.activateContent(index) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = theme.textColor, fontSize = 15.sp)
            if (subtitle != null) Text(subtitle, color = theme.mutedColor, fontSize = 12.sp)
        }
        trailing()
    }
}

@Composable
private fun Chip(text: String, highlighted: Boolean, theme: ConsoleTheme) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) theme.accentColor else theme.bg.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(text, color = if (highlighted) theme.bg else theme.textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ControllerSection(state: AppState) {
    val theme = state.theme
    val listState = rememberLazyListState()
    LaunchedEffect(state.contentFocus, state.inContent) {
        if (state.inContent) listState.animateScrollToItem((state.contentFocus - 1).coerceAtLeast(0))
    }
    @Suppress("UNUSED_VARIABLE")
    val v = state.buttonsVersion
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            SettingRow(
                state, 0, "Couper le tactile quand une manette est connectée",
                if (state.controllerConnected) "Manette détectée · appui long sur Select pour réactiver le tactile"
                else "Aucune manette détectée pour l'instant",
            ) { Switch(state.noTouch, theme) }
        }
        itemsIndexed(REMAPPABLE) { k, action ->
            val listening = state.listeningFor == action
            SettingRow(state, k + 1, action.label, if (listening) "Appuie sur le bouton à utiliser…" else null) {
                Chip(if (listening) "…" else ButtonMap.keyName(state.buttons.keyFor(action)), listening, theme)
            }
        }
        item {
            SettingRow(state, REMAPPABLE.size + 1, "Rétablir les boutons par défaut")
        }
    }
}

@Composable
private fun AppsSection(state: AppState) {
    val theme = state.theme
    val apps = state.allApps()
    val listState = rememberLazyListState()
    LaunchedEffect(state.contentFocus, state.inContent) {
        if (state.inContent) listState.animateScrollToItem((state.contentFocus - 2).coerceAtLeast(0))
    }
    Column {
        Text(
            "Choisis ce qui apparaît dans l'onglet « Tout ». Les jeux et applis de cloud/streaming y sont par défaut.",
            color = theme.mutedColor, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(apps, key = { _, t -> t.packageName + "/" + t.activity }) { i, t ->
                val theme2 = state.theme
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme2.surfaceColor)
                        .focusRing(cf(state, i), theme2)
                        .clickable { state.activateContent(i) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(t.icon, contentDescription = null, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.label, color = theme2.textColor, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.category.label, color = theme2.mutedColor, fontSize = 12.sp)
                    }
                    Switch(state.isShownInHome(t), theme2)
                }
            }
        }
    }
}

@Composable
private fun GeneralSection(state: AppState) {
    val theme = state.theme
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingRow(state, 0, "Choisir une image de fond", "Une photo de ton téléphone, prioritaire sur celle du thème")
        SettingRow(state, 1, "Retirer l'image de fond perso", if (state.customBackground == null) "Aucune image perso" else "Image perso active")
        SettingRow(state, 2, "Définir comme écran d'accueil", "Ouvre le réglage Android de l'appli d'accueil par défaut")
        SettingRow(
            state, 3, "Musique d'ambiance",
            "Nappes douces, coupées pendant les jeux" + if (state.musicStatus.isNotEmpty()) " · État : " + state.musicStatus else "",
        ) {
            Switch(state.musicOn, theme)
        }
        SettingRow(
            state, 4, "Animations du fond",
            if (state.lowPowerDevice) "Appareil modeste détecté : version allégée" else "Halos et particules animés derrière l'interface",
        ) {
            Switch(state.bgAnimations, theme)
        }
        SettingRow(
            state, 5, "Mode console",
            "Zéro notification (seules les alarmes passent) et Wi-Fi en faible latence, même pendant les jeux",
        ) {
            Switch(state.consoleMode, theme)
        }
        SettingRow(state, 6, "Sons de navigation", "Petits sons quand tu te déplaces, valides ou lances une appli") {
            Switch(state.sfxOn, theme)
        }
        Text("Adresse IP du PC (facultatif, pour mesurer la latence avant un stream, ex. 192.168.1.20)", color = theme.mutedColor, fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp))
        OutlinedTextField(
            value = state.pcAddress,
            onValueChange = { state.updatePcAddress(it) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = theme.textColor,
                unfocusedTextColor = theme.textColor,
                focusedBorderColor = theme.accentColor,
                unfocusedBorderColor = theme.mutedColor.copy(alpha = 0.4f),
                cursorColor = theme.accentColor,
            ),
        )
        Text("Adresse du catalogue de thèmes (fichier index.json sur GitHub)", color = theme.mutedColor, fontSize = 13.sp,
            modifier = Modifier.padding(top = 6.dp))
        OutlinedTextField(
            value = state.catalogUrl,
            onValueChange = { state.updateCatalogUrl(it) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = theme.textColor,
                unfocusedTextColor = theme.textColor,
                focusedBorderColor = theme.accentColor,
                unfocusedBorderColor = theme.mutedColor.copy(alpha = 0.4f),
                cursorColor = theme.accentColor,
            ),
        )
    }
}

@Composable
private fun UpdateSection(state: AppState) {
    val theme = state.theme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Version installée : build " + state.currentBuild,
            color = theme.mutedColor, fontSize = 13.sp, modifier = Modifier.padding(bottom = 4.dp),
        )
        SettingRow(
            state, 0,
            if (state.updateAvailable) "Mettre à jour vers le build " + (state.latestRelease?.build ?: 0) else "Mettre à jour",
            state.updateStatus,
        ) {
            if (state.updateProgress >= 0f) {
                LevelBar(state.updateProgress, theme, onMinus = {}, onPlus = {})
            }
        }
        SettingRow(state, 1, "Vérifier seulement", "Regarde s'il y a une nouvelle version sans l'installer")
        Text(
            "La première mise à jour faite depuis l'appli demande une confirmation à Android. Les suivantes se font toutes seules et l'appli redémarre.",
            color = theme.mutedColor, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun WallpapersSection(state: AppState) {
    val theme = state.theme
    val rows = state.wallpapers.chunked(THEME_COLS)
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        if (state.wallpapers.isEmpty()) state.refreshWallpapers()
    }
    LaunchedEffect(state.contentFocus, state.inContent) {
        if (state.inContent) {
            val f = state.contentFocus
            val row = if (f < 3) f else 3 + (f - 3) / THEME_COLS
            listState.animateScrollToItem(row)
        }
    }
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(theme.surfaceColor)
                        .focusRing(cf(state, 0), theme, RoundedCornerShape(50))
                        .clickable { state.activateContent(0) }
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                ) {
                    Text("Actualiser", color = theme.textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    state.wallpaperStatus.ifEmpty { "Touche un fond pour l'appliquer" },
                    color = theme.mutedColor, fontSize = 13.sp,
                )
            }
        }
        item {
            SettingRow(state, 1, "Animation du fond", "Indépendante du thème : touche pour changer") {
                Chip(fr.gael.console.ANIM_CHOICES.firstOrNull { it.first == state.animOverride }?.second ?: "Celle du thème", true, theme)
            }
        }
        item {
            SettingRow(
                state, 2, "Aucun fond d'écran",
                if (state.customBackground == null) "Actif : couleur unie du thème" else "Revenir à la couleur unie du thème",
            )
        }
        itemsIndexed(rows) { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEachIndexed { c, w ->
                    val index = 3 + r * THEME_COLS + c
                    val active = state.customBackground?.endsWith("/" + w.id + ".jpg") == true
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(theme.surfaceColor)
                            .focusRing(cf(state, index) || active, theme, RoundedCornerShape(16.dp))
                            .clickable { state.activateContent(index) }
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(10.dp)).background(theme.bg),
                            contentAlignment = Alignment.Center,
                        ) {
                            val thumb = state.wallpaperThumbs[w.id]
                            if (thumb != null) {
                                Image(thumb, contentDescription = w.name, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            } else {
                                Text("…", color = theme.mutedColor, fontSize = 18.sp)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w.name, color = theme.textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(
                                when { state.wallpaperBusy == w.id -> "…"; active -> "✓"; else -> "Appliquer" },
                                color = if (active) theme.accentColor else theme.mutedColor, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                repeat(THEME_COLS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun StreamingSection(state: AppState) {
    val theme = state.theme
    LaunchedEffect(Unit) { state.computeAdvice() }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingRow(
            state, 0, "Mode streaming automatique",
            "Avant chaque stream : mémoire libérée, musique coupée, notifications bloquées le temps du jeu",
        ) { Switch(state.streamingMode, theme) }
        SettingRow(state, 1, "Ouvrir Moonlight / Artemis", "Pour appliquer les réglages conseillés ci-dessous")
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(theme.surfaceColor).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Mettre un jeu du PC sur l'accueil", color = theme.textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Dans Artemis ou Moonlight, ouvre ton PC, fais un appui long sur le jeu puis « Créer un raccourci ». " +
                    "Il apparaît en tuile dans l'onglet PC et se lance directement.",
                color = theme.mutedColor, fontSize = 13.sp,
            )
            if (!state.shortcutsAllowed) {
                Text(
                    "⚠ Console doit être ton écran d'accueil par défaut pour afficher ces raccourcis (Général > Définir comme écran d'accueil).",
                    color = androidx.compose.ui.graphics.Color(0xFFFFA94D), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Text(
            "Réglages conseillés pour cet appareil" + (state.net?.let { " · " + it.short } ?: ""),
            color = theme.textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp),
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(theme.surfaceColor).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.advice.isEmpty()) {
                Text("Analyse de l'appareil…", color = theme.mutedColor, fontSize = 13.sp)
            }
            state.advice.forEach { (label, value) ->
                Row {
                    Text(label, color = theme.mutedColor, fontSize = 13.sp, modifier = Modifier.width(170.dp))
                    Text(value, color = theme.textColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
            }
        }
        Text(
            "Dans Moonlight, ouvre ses Paramètres (icône d'engrenage) : les réglages vidéo sont en haut de la liste.",
            color = theme.mutedColor, fontSize = 12.sp,
        )
    }
}
