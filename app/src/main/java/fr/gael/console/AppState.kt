package fr.gael.console

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ce que l'activité sait faire pour l'interface. */
interface Host {
    fun launch(tile: Tile)
    fun openAppInfo(tile: Tile)
    fun setBrightness(value: Float)
    fun changeVolume(up: Boolean)
    fun volumeLevel(): Float
    fun pickBackground()
    fun openHomeSettings()
    fun sound(kind: Sfx.Kind)
    fun setSfx(on: Boolean)
    fun checkUpdate(silent: Boolean)
    fun installUpdate()
    fun setMusic(on: Boolean)
    fun applyConsoleMode(on: Boolean, askPermission: Boolean)
    fun measurePing()
    fun enterStreamingMode()
    fun openMoonlight()
    fun computeAdvice()
}

enum class Screen { START, HOME, DETAILS, SETTINGS }

val TABS = listOf("Tout", "Cloud", "PC", "Android", "Applis")
val SECTIONS = listOf("Thèmes", "Fonds d'écran", "Manette", "Applis affichées", "Général", "Streaming", "Mise à jour")
val QUICK_ITEMS = listOf("Couper le tactile", "Luminosité", "Volume", "Paramètres", "Fermer")
val REMAPPABLE = Action.entries.filter { it.remappable }
const val THEME_COLS = 3
val SHAPE_LABELS = mapOf("" to "Celle du thème", "circle" to "Rond", "rounded" to "Arrondi", "square" to "Carré")
val ANIM_CHOICES = listOf(
    "" to "Celle du thème", "none" to "Aucune", "glow" to "Halo", "wave" to "Vague",
    "bubbles" to "Bulles", "pixels" to "Pixels", "embers" to "Braises", "fog" to "Brume",
)

/** Nombre de lignes simples avant la grille (thèmes : Actualiser + Forme ; fonds : Actualiser + Animation + Aucun fond). */
fun gridStart(section: Int) = if (section == 0) 2 else 3

class AppState(
    context: Context,
    private val host: Host,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE)
    val buttons = ButtonMap(context)
    val themes = ThemeStore(context)

    // --- Données
    var tiles by mutableStateOf<List<Tile>>(emptyList())
    // Forme des tuiles et animation du fond choisies à part ("" = celles du thème).
    var shapeOverride by mutableStateOf(prefs.getString("shape_override", "") ?: "")
    var animOverride by mutableStateOf(prefs.getString("anim_override", "") ?: "")
    var theme by mutableStateOf(themes.active())
    var customBackground by mutableStateOf(themes.customBackground)
    var customDim by mutableStateOf(themes.customDim)
    var wallpapers by mutableStateOf<List<Wallpaper>>(emptyList())
    val wallpaperThumbs = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.graphics.ImageBitmap>()
    var wallpaperStatus by mutableStateOf("")
    var wallpaperBusy by mutableStateOf<String?>(null)
    var installedThemes by mutableStateOf(themes.all())
    var remoteThemes by mutableStateOf<List<ConsoleTheme>>(emptyList())
    var catalogStatus by mutableStateOf("")
    var catalogUrl by mutableStateOf(themes.catalogUrl)
    private var toggled by mutableStateOf(prefs.getStringSet("toggled", emptySet())!!.toSet())

    // --- Navigation
    var screen by mutableStateOf(Screen.START)
    var tab by mutableStateOf(0)
    val tabFocus = mutableStateListOf(0, 0, 0, 0, 0)
    var detailsTile by mutableStateOf<Tile?>(null)
    var detailsFocus by mutableStateOf(0)
    var quickOpen by mutableStateOf(false)
    var quickFocus by mutableStateOf(0)
    var section by mutableStateOf(0)
    var inContent by mutableStateOf(false)
    var contentFocus by mutableStateOf(0)

    // --- Manette / réglages
    var listeningFor by mutableStateOf<Action?>(null)
    var buttonsVersion by mutableStateOf(0) // force l'affichage après un changement de bouton
    var controllerConnected by mutableStateOf(false)
    var usingController by mutableStateOf(false) // dernière saisie : manette (true) ou tactile (false)
    var noTouch by mutableStateOf(prefs.getBoolean("no_touch", true))
    var touchUnlocked by mutableStateOf(false) // déblocage temporaire (appui long sur Select)
    var brightness by mutableStateOf(prefs.getFloat("brightness", -1f))
    var musicOn by mutableStateOf(prefs.getBoolean("music", true))
    var musicStatus by mutableStateOf("")
    var lowPowerDevice by mutableStateOf(false)
    var bgAnimations by mutableStateOf(prefs.getBoolean("bg_anim", true))
    var consoleMode by mutableStateOf(prefs.getBoolean("console_mode", false))
    var sfxOn by mutableStateOf(prefs.getBoolean("sfx", true))
    var launching by mutableStateOf<Tile?>(null) // appli en cours de lancement (animation)
    var net by mutableStateOf<NetStatus?>(null)
    var pingMs by mutableStateOf<Int?>(null)
    var streamingMode by mutableStateOf(prefs.getBoolean("streaming_mode", true))
    var advice by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var shortcutsAllowed by mutableStateOf(true)
    var pingLabel by mutableStateOf("")
    var pcAddress by mutableStateOf(prefs.getString("pc_address", "") ?: "")

    fun updatePcAddress(v: String) {
        pcAddress = v.trim()
        prefs.edit().putString("pc_address", pcAddress).apply()
    }
    var volume by mutableStateOf(0.5f)
    var toast by mutableStateOf<String?>(null)

    // --- Mises à jour
    var currentBuild by mutableStateOf(0)
    var latestRelease by mutableStateOf<Updater.Release?>(null)
    var updateStatus by mutableStateOf("Appuie sur « Rechercher » pour vérifier")
    var updateProgress by mutableStateOf(-1f)

    val updateAvailable: Boolean get() = (latestRelease?.build ?: 0) > currentBuild

    init {
        theme = withOverrides(themes.active())
    }

    /** Applique au thème la forme des tuiles et l'animation du fond choisies à part. */
    private fun withOverrides(t: ConsoleTheme): ConsoleTheme {
        var r = t.copy(backgroundImage = null) // le fond d'écran se choisit dans "Fonds d'écran"
        when (shapeOverride) {
            "circle" -> r = r.copy(tileShape = TileShape.CIRCLE)
            "rounded" -> r = r.copy(tileShape = TileShape.ROUNDED)
            "square" -> r = r.copy(tileShape = TileShape.SQUARE)
        }
        when (animOverride) {
            "" -> Unit
            "none" -> r = r.copy(animatedBackground = false)
            else -> r = r.copy(animatedBackground = true, backgroundStyle = animOverride)
        }
        return r
    }

    fun cycleShape() {
        val order = listOf("", "circle", "rounded", "square")
        shapeOverride = order[(order.indexOf(shapeOverride) + 1) % order.size]
        prefs.edit().putString("shape_override", shapeOverride).apply()
        theme = withOverrides(themes.active())
    }

    fun cycleAnim() {
        animOverride = ANIM_CHOICES[(ANIM_CHOICES.indexOfFirst { it.first == animOverride } + 1) % ANIM_CHOICES.size].first
        prefs.edit().putString("anim_override", animOverride).apply()
        theme = withOverrides(themes.active())
    }

    val touchBlocked: Boolean get() = noTouch && controllerConnected && !touchUnlocked

    fun showToast(msg: String) {
        toast = msg
        scope.launch {
            delay(2200)
            if (toast == msg) toast = null
        }
    }

    // ------------------------------------------------------------------ listes

    fun isShownInHome(t: Tile): Boolean {
        val default = t.category != Category.APP
        return if (t.packageName in toggled) !default else default
    }

    fun toggleShown(t: Tile) {
        toggled = if (t.packageName in toggled) toggled - t.packageName else toggled + t.packageName
        prefs.edit().putStringSet("toggled", toggled).apply()
    }

    fun tilesFor(tabIndex: Int): List<Tile> = when (tabIndex) {
        0 -> tiles.filter { isShownInHome(it) }
        1 -> tiles.filter { it.category == Category.CLOUD }
        2 -> tiles.filter { it.category == Category.PC }
        3 -> tiles.filter { it.category == Category.ANDROID }
        else -> tiles.sortedBy { it.label.lowercase() }
    }

    fun currentList() = tilesFor(tab)

    fun focusIndex(): Int {
        val n = currentList().size
        return if (n == 0) 0 else tabFocus[tab].coerceIn(0, n - 1)
    }

    fun focusedTile(): Tile? = currentList().getOrNull(focusIndex())

    fun allApps() = tiles.sortedBy { it.label.lowercase() }

    fun themeEntries(): List<ConsoleTheme> =
        installedThemes + remoteThemes.filter { r -> installedThemes.none { it.id == r.id } }

    fun isInstalled(t: ConsoleTheme) = installedThemes.any { it.id == t.id }

    private fun contentCount(): Int = when (section) {
        0 -> gridStart(0) + themeEntries().size
        1 -> gridStart(1) + wallpapers.size
        2 -> 1 + REMAPPABLE.size + 1
        3 -> allApps().size
        4 -> 7
        5 -> 2
        else -> 2
    }

    // ------------------------------------------------------------------ entrées

    /** Appelé quand la manette envoie un bouton pendant une assignation. */
    fun assignListened(keyCode: Int) {
        val a = listeningFor ?: return
        buttons.assign(a, keyCode)
        listeningFor = null
        buttonsVersion++
        showToast(a.label + " → " + ButtonMap.keyName(keyCode))
    }

    fun handle(action: Action) {
        if (listeningFor != null) return
        if (launching != null) return
        // Validation dans les paramètres / le menu rapide : le son est joué par activateContent / activateQuick.
        val silentConfirm = action == Action.CONFIRM && (quickOpen || (screen == Screen.SETTINGS && inContent))
        if (!silentConfirm) host.sound(
            when (action) {
                Action.BACK -> Sfx.Kind.BACK
                Action.CONFIRM -> if (!quickOpen && focusedTile() != null && screen == Screen.HOME || (!quickOpen && screen == Screen.DETAILS && detailsFocus == 0)) Sfx.Kind.LAUNCH else Sfx.Kind.CONFIRM
                else -> Sfx.Kind.MOVE
            },
        )
        if (quickOpen) {
            handleQuick(action); return
        }
        when (screen) {
            Screen.START -> screen = Screen.HOME
            Screen.HOME -> handleHome(action)
            Screen.DETAILS -> handleDetails(action)
            Screen.SETTINGS -> handleSettings(action)
        }
    }

    private fun handleHome(a: Action) {
        val n = currentList().size
        when (a) {
            Action.LEFT -> if (n > 0) tabFocus[tab] = (focusIndex() - 1).coerceAtLeast(0)
            Action.RIGHT -> if (n > 0) tabFocus[tab] = (focusIndex() + 1).coerceAtMost(n - 1)
            Action.PREV_TAB, Action.UP -> tab = (tab - 1 + TABS.size) % TABS.size
            Action.NEXT_TAB, Action.DOWN -> if (tab == TABS.size - 1) openSettings() else tab = tab + 1
            Action.CONFIRM -> focusedTile()?.let { launchTile(it) }
            Action.DETAILS -> focusedTile()?.let { openDetails(it) }
            Action.QUICK_MENU -> openQuick()
            Action.SETTINGS -> openSettings()
            Action.BACK -> Unit
        }
    }

    /** Animation de lancement (zoom + fondu), puis ouverture de l'appli. */
    fun launchTile(t: Tile) {
        if (launching != null) return
        launching = t
        val streaming = t.category == Category.PC || t.category == Category.CLOUD
        if (streaming) {
            if (streamingMode) host.enterStreamingMode()
            pingMs = null
            pingLabel = "Mesure de la latence…"
            host.measurePing()
        }
        scope.launch {
            // Pour un stream, on laisse le temps de voir le bilan réseau (plus longtemps s'il y a un souci).
            delay(if (!streaming) 650 else if (net?.warning != null) 2600 else 1400)
            host.launch(t)
            delay(1200)
            launching = null
        }
    }

    fun openDetails(t: Tile) {
        detailsTile = t
        detailsFocus = 0
        screen = Screen.DETAILS
    }

    private fun handleDetails(a: Action) {
        val t = detailsTile ?: run { screen = Screen.HOME; return }
        when (a) {
            Action.LEFT, Action.UP -> detailsFocus = 0
            Action.RIGHT, Action.DOWN -> detailsFocus = 1
            Action.CONFIRM -> if (detailsFocus == 0) launchTile(t) else host.openAppInfo(t)
            Action.BACK, Action.DETAILS -> screen = Screen.HOME
            Action.QUICK_MENU -> openQuick()
            Action.SETTINGS -> openSettings()
            else -> Unit
        }
    }

    fun openQuick() {
        volume = host.volumeLevel()
        quickFocus = 0
        quickOpen = true
    }

    private fun handleQuick(a: Action) {
        when (a) {
            Action.UP -> quickFocus = (quickFocus - 1).coerceAtLeast(0)
            Action.DOWN -> quickFocus = (quickFocus + 1).coerceAtMost(QUICK_ITEMS.size - 1)
            Action.LEFT, Action.RIGHT -> adjustQuick(a == Action.RIGHT)
            Action.CONFIRM -> activateQuick(quickFocus)
            Action.BACK, Action.QUICK_MENU -> quickOpen = false
            Action.SETTINGS -> { quickOpen = false; openSettings() }
            else -> Unit
        }
    }

    fun adjustQuick(up: Boolean) {
        when (quickFocus) {
            1 -> setBrightnessValue(((if (brightness < 0) 0.5f else brightness) + if (up) 0.1f else -0.1f))
            2 -> { host.changeVolume(up); volume = host.volumeLevel() }
            else -> Unit
        }
    }

    fun setBrightnessValue(v: Float) {
        brightness = v.coerceIn(0.05f, 1f)
        prefs.edit().putFloat("brightness", brightness).apply()
        host.setBrightness(brightness)
    }

    fun activateQuick(i: Int) {
        click()
        quickFocus = i
        when (i) {
            0 -> changeNoTouch(!noTouch)
            1, 2 -> adjustQuick(true)
            3 -> { quickOpen = false; openSettings() }
            else -> quickOpen = false
        }
    }

    fun toggleMusic() {
        musicOn = !musicOn
        prefs.edit().putBoolean("music", musicOn).apply()
        host.setMusic(musicOn)
    }

    fun changeNoTouch(v: Boolean) {
        noTouch = v
        touchUnlocked = false
        prefs.edit().putBoolean("no_touch", v).apply()
    }

    fun openSettings() {
        screen = Screen.SETTINGS
        inContent = false
        contentFocus = 0
    }

    private fun handleSettings(a: Action) {
        if (!inContent) {
            when (a) {
                Action.UP -> { section = (section - 1).coerceAtLeast(0); contentFocus = 0 }
                Action.DOWN -> { section = (section + 1).coerceAtMost(SECTIONS.size - 1); contentFocus = 0 }
                Action.RIGHT, Action.CONFIRM -> { inContent = true; contentFocus = 0 }
                Action.PREV_TAB -> { section = (section - 1 + SECTIONS.size) % SECTIONS.size; contentFocus = 0 }
                Action.NEXT_TAB -> { section = (section + 1) % SECTIONS.size; contentFocus = 0 }
                Action.BACK, Action.SETTINGS -> screen = Screen.HOME
                Action.QUICK_MENU -> openQuick()
                else -> Unit
            }
            return
        }
        val n = contentCount()
        val i = contentFocus
        if (section == 0 || section == 1) {
            // quelques lignes simples, puis une grille de THEME_COLS colonnes
            val g = gridStart(section)
            val j = i - g
            when (a) {
                Action.LEFT -> if (i < g || j % THEME_COLS == 0) inContent = false else contentFocus = i - 1
                Action.RIGHT -> if (i >= g && i + 1 < n && (j + 1) % THEME_COLS != 0) contentFocus = i + 1
                Action.UP -> contentFocus = if (i <= g) (i - 1).coerceAtLeast(0) else if (j < THEME_COLS) g - 1 else i - THEME_COLS
                Action.DOWN -> contentFocus = if (i < g) (i + 1).coerceAtMost(n - 1) else (i + THEME_COLS).coerceAtMost(n - 1)
                Action.CONFIRM -> activateContent(i)
                Action.BACK -> inContent = false
                Action.SETTINGS -> screen = Screen.HOME
                Action.QUICK_MENU -> openQuick()
                else -> Unit
            }
            return
        }
        when (a) {
            Action.UP -> contentFocus = (i - 1).coerceAtLeast(0)
            Action.DOWN -> contentFocus = (i + 1).coerceAtMost((n - 1).coerceAtLeast(0))
            Action.LEFT, Action.BACK -> inContent = false
            Action.CONFIRM -> activateContent(i)
            Action.SETTINGS -> screen = Screen.HOME
            Action.QUICK_MENU -> openQuick()
            else -> Unit
        }
    }

    fun computeAdvice() = host.computeAdvice()

    /** Son d'interface pour les actions au tactile. */
    fun click(kind: Sfx.Kind = Sfx.Kind.CONFIRM) {
        if (launching == null) host.sound(kind)
    }

    fun activateContent(i: Int) {
        click()
        contentFocus = i
        inContent = true
        when (section) {
            0 -> when (i) {
                0 -> refreshCatalog()
                1 -> cycleShape()
                else -> themeEntries().getOrNull(i - gridStart(0))?.let { applyOrInstall(it) }
            }
            1 -> when (i) {
                0 -> refreshWallpapers()
                1 -> cycleAnim()
                2 -> { applyCustomBackground(null); showToast("Fond retiré : couleur du thème") }
                else -> wallpapers.getOrNull(i - gridStart(1))?.let { applyWallpaper(it) }
            }
            2 -> when {
                i == 0 -> changeNoTouch(!noTouch)
                i <= REMAPPABLE.size -> {
                    listeningFor = REMAPPABLE[i - 1]
                    showToast("Appuie sur un bouton de la manette…")
                }
                else -> { buttons.reset(); buttonsVersion++; showToast("Boutons par défaut rétablis") }
            }
            3 -> allApps().getOrNull(i)?.let { toggleShown(it) }
            4 -> when (i) {
                0 -> host.pickBackground()
                1 -> applyCustomBackground(null)
                2 -> host.openHomeSettings()
                3 -> toggleMusic()
                4 -> {
                    bgAnimations = !bgAnimations
                    prefs.edit().putBoolean("bg_anim", bgAnimations).apply()
                }
                6 -> {
                    sfxOn = !sfxOn
                    prefs.edit().putBoolean("sfx", sfxOn).apply()
                    host.setSfx(sfxOn)
                }
                else -> {
                    consoleMode = !consoleMode
                    prefs.edit().putBoolean("console_mode", consoleMode).apply()
                    host.applyConsoleMode(consoleMode, askPermission = true)
                }
            }
            5 -> if (i == 0) {
                streamingMode = !streamingMode
                prefs.edit().putBoolean("streaming_mode", streamingMode).apply()
            } else {
                host.openMoonlight()
            }
            else -> if (i == 0) host.installUpdate() else host.checkUpdate(false)
        }
    }

    // ------------------------------------------------------------------ thèmes

    fun applyCustomBackground(path: String?, dim: Boolean = true) {
        themes.customBackground = path
        themes.customDim = dim
        customBackground = path
        customDim = dim
    }

    // ------------------------------------------------------------------ fonds d'écran

    fun refreshWallpapers() {
        wallpaperStatus = "Chargement des fonds…"
        scope.launch {
            runCatching { themes.fetchWallpapers() }
                .onSuccess { list ->
                    wallpapers = list
                    wallpaperStatus = if (list.isEmpty()) "Aucun fond dans le catalogue" else list.size.toString() + " fond(s) disponible(s)"
                    list.forEach { w ->
                        if (!wallpaperThumbs.containsKey(w.id)) {
                            launch {
                                themes.thumbnail(w)?.let { wallpaperThumbs[w.id] = it.asImageBitmap() }
                            }
                        }
                    }
                }
                .onFailure { wallpaperStatus = "Catalogue injoignable : vérifie le lien dans Thèmes" }
        }
    }

    fun applyWallpaper(w: Wallpaper) {
        if (wallpaperBusy != null) return
        wallpaperBusy = w.id
        showToast("Téléchargement de « " + w.name + " »…")
        scope.launch {
            runCatching { themes.downloadWallpaper(w) }
                .onSuccess {
                    applyCustomBackground(it, dim = false)
                    showToast("Fond « " + w.name + " » appliqué")
                }
                .onFailure { showToast("Échec du téléchargement du fond") }
            wallpaperBusy = null
        }
    }

    fun updateCatalogUrl(url: String) {
        catalogUrl = url
        themes.catalogUrl = url
    }

    fun refreshCatalog() {
        catalogStatus = "Chargement du catalogue…"
        scope.launch {
            runCatching { themes.fetchCatalog() }
                .onSuccess {
                    remoteThemes = it
                    catalogStatus = if (it.isEmpty()) "Aucun nouveau thème dans le catalogue" else it.size.toString() + " thème(s) disponible(s)"
                }
                .onFailure {
                    val why = it.message ?: "erreur"
                    catalogStatus = if (why.contains("404")) "Aucun index.json trouvé à cette adresse"
                    else if (it is org.json.JSONException) "Le fichier trouvé n'est pas un catalogue de thèmes"
                    else "Catalogue injoignable ($why)"
                }
        }
    }

    fun applyOrInstall(t: ConsoleTheme) {
        if (isInstalled(t)) {
            themes.activeId = t.id
            theme = withOverrides(themes.active())
            showToast("Thème « " + t.name + " » appliqué")
            return
        }
        showToast("Installation de « " + t.name + " »…")
        scope.launch {
            runCatching { themes.install(t) }
                .onSuccess {
                    installedThemes = themes.all()
                    themes.activeId = it.id
                    theme = withOverrides(themes.active())
                    showToast("Thème « " + it.name + " » installé et appliqué")
                }
                .onFailure { showToast("Échec du téléchargement du thème") }
        }
    }
}
