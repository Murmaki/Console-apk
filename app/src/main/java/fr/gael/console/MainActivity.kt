package fr.gael.console

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import fr.gael.console.ui.ConsoleApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

class MainActivity : ComponentActivity(), Host, InputManager.InputDeviceListener {

    private lateinit var state: AppState
    private lateinit var inputManager: InputManager
    private lateinit var audio: AudioManager
    private lateinit var music: AmbientMusic
    private var netJob: kotlinx.coroutines.Job? = null
    private var dndBeforeStream: Int? = null // filtre "Ne pas déranger" à remettre au retour d'un stream
    private lateinit var sfx: Sfx
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null

    private var selectDownAt = 0L
    private var firstTapAt = 0L
    private var taps = 0
    private var lastStickAction: Action? = null
    private var lastStickTime = 0L

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importBackground(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        inputManager = getSystemService(Context.INPUT_SERVICE) as InputManager

        setupFullscreen()
        setupHighRefreshRate()

        state = AppState(this, this, lifecycleScope)
        val am = getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        state.lowPowerDevice = am.isLowRamDevice || Runtime.getRuntime().availableProcessors() <= 4
        if (state.brightness > 0f) setBrightness(state.brightness)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                state.handle(Action.BACK) // un launcher ne se ferme jamais avec Retour
            }
        })

        music = AmbientMusic(this) { state.musicStatus = it }
        sfx = Sfx(this)
        sfx.enabled = state.sfxOn
        state.currentBuild = Updater.currentBuild(this)
        checkUpdate(silent = true)

        setContent { ConsoleApp(state) }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        inputManager.registerInputDeviceListener(this, null)
        refreshController()
        reloadApps()
        if (state.musicOn) music.resume()
        state.launching = null
        // Retour d'un stream : on remet le "Ne pas déranger" comme avant.
        dndBeforeStream?.let { previous ->
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                if (!state.consoleMode && nm.isNotificationPolicyAccessGranted) nm.setInterruptionFilter(previous)
            }
            dndBeforeStream = null
        }
        netJob?.cancel()
        netJob = lifecycleScope.launch {
            while (true) {
                state.net = withContext(Dispatchers.IO) { runCatching { Network.status(this@MainActivity) }.getOrNull() }
                kotlinx.coroutines.delay(4000)
            }
        }
        if (state.consoleMode) applyConsoleMode(true, askPermission = false)
    }

    override fun onPause() {
        super.onPause()
        inputManager.unregisterInputDeviceListener(this)
        music.pause() // on coupe la musique quand un jeu ou une appli s'ouvre
        netJob?.cancel()
    }

    override fun onDestroy() {
        music.stop()
        sfx.release()
        super.onDestroy()
    }

    /**
     * Mode console : "Ne pas déranger" (seules les alarmes passent) + Wi-Fi en faible latence.
     * Reste actif pendant les jeux, jusqu'à ce qu'on le coupe dans les paramètres.
     */
    override fun applyConsoleMode(on: Boolean, askPermission: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (nm.isNotificationPolicyAccessGranted) {
            nm.setInterruptionFilter(
                if (on) android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS
                else android.app.NotificationManager.INTERRUPTION_FILTER_ALL,
            )
        } else if (on && askPermission) {
            state.showToast("Autorise Console dans « Ne pas déranger », puis reviens")
            runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
        }
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
        if (on) {
            if (wifiLock == null) {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                else android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF
                wifiLock = runCatching { wm.createWifiLock(mode, "console").apply { setReferenceCounted(false); acquire() } }.getOrNull()
            }
        } else {
            runCatching { wifiLock?.release() }
            wifiLock = null
        }
    }

    /** Juste avant un stream : on libère la mémoire et on coupe les notifications le temps du jeu. */
    override fun enterStreamingMode() {
        state.wallpaperThumbs.clear()
        music.pause()
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            if (!state.consoleMode && nm.isNotificationPolicyAccessGranted && dndBeforeStream == null) {
                dndBeforeStream = nm.currentInterruptionFilter
                nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS)
            }
        }
        System.gc()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) state.wallpaperThumbs.clear()
    }

    override fun openMoonlight() {
        val pkg = state.tiles.firstOrNull { it.shortcutId == null && AppRepository.isPcStreaming(it.packageName, it.label) }?.packageName
        if (pkg == null) {
            state.showToast("Moonlight n'est pas installé")
            return
        }
        runCatching { startActivity(packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun computeAdvice() {
        lifecycleScope.launch {
            val net = withContext(Dispatchers.IO) { runCatching { Network.status(this@MainActivity) }.getOrNull() }
            state.net = net
            state.advice = withContext(Dispatchers.Default) { StreamAdvisor.compute(this@MainActivity, net) }
        }
    }

    override fun measurePing() {
        lifecycleScope.launch {
            state.net = withContext(Dispatchers.IO) { runCatching { Network.status(this@MainActivity) }.getOrNull() }
            val pc = state.pcAddress
            val target = pc.ifEmpty { Network.gateway(this@MainActivity) ?: "" }
            if (target.isEmpty()) {
                state.pingLabel = ""
                return@launch
            }
            val ms = withContext(Dispatchers.IO) { Network.ping(target) }
            val who = if (pc.isNotEmpty()) "le PC" else "la box"
            state.pingMs = ms
            state.pingLabel = if (ms == null) "Pas de réponse de " + who else "Latence vers " + who + " : " + ms + " ms"
        }
    }

    override fun setMusic(on: Boolean) {
        if (on) music.resume() else music.pause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Bouton Home pressé alors qu'on est déjà sur le launcher : retour à l'accueil.
        state.quickOpen = false
        state.screen = Screen.HOME
    }

    // ---------------------------------------------------------------- écran

    /** Plein écran natif : l'interface passe aussi derrière l'encoche / la caméra. */
    private fun setupFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            window.attributes = lp
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
    }

    private fun hideSystemBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    /** Demande le taux de rafraîchissement le plus élevé de l'écran (120 Hz sur le Zenfone 8). */
    @Suppress("DEPRECATION")
    private fun setupHighRefreshRate() {
        val d = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) this.display else windowManager.defaultDisplay) ?: return
        val current = d.mode
        val best = d.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        val lp = window.attributes
        lp.preferredDisplayModeId = best.modeId
        lp.preferredRefreshRate = best.refreshRate
        window.attributes = lp
    }

    // ---------------------------------------------------------------- manette

    private fun refreshController() {
        state.controllerConnected = InputDevice.getDeviceIds().any { id ->
            val d = InputDevice.getDevice(id) ?: return@any false
            val s = d.sources
            // Une vraie manette : source "gamepad" ET un bouton A. Certains téléphones exposent
            // des boutons internes en "joystick" : on les ignore pour ne pas couper le tactile.
            !d.isVirtual && (s and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD &&
                d.hasKeys(KeyEvent.KEYCODE_BUTTON_A)[0]
        }
        if (!state.controllerConnected) state.touchUnlocked = false
    }

    override fun onInputDeviceAdded(deviceId: Int) = refreshController()
    override fun onInputDeviceRemoved(deviceId: Int) = refreshController()
    override fun onInputDeviceChanged(deviceId: Int) = refreshController()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        // Touches système qu'on laisse passer.
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN ||
            code == KeyEvent.KEYCODE_HOME || code == KeyEvent.KEYCODE_POWER
        ) return super.dispatchKeyEvent(event)
        state.usingController = true

        // Appui long (1,5 s) sur Select : débloque le tactile temporairement.
        if (code == KeyEvent.KEYCODE_BUTTON_SELECT && state.listeningFor == null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) selectDownAt = SystemClock.uptimeMillis()
            if (event.action == KeyEvent.ACTION_UP && SystemClock.uptimeMillis() - selectDownAt > 1500) {
                state.touchUnlocked = !state.touchUnlocked
                state.showToast(if (state.touchUnlocked) "Tactile réactivé" else "Tactile coupé")
                return true
            }
        }

        // Mode assignation : le prochain bouton pressé est enregistré.
        if (state.listeningFor != null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (code == KeyEvent.KEYCODE_BACK) state.listeningFor = null else state.assignListened(code)
            }
            return true
        }

        val action = state.buttons.actionFor(code) ?: return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) state.handle(action)
        return true
    }

    /** Stick gauche et croix analogique (HAT) -> directions, avec répétition. */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val joystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (!joystick || event.action != MotionEvent.ACTION_MOVE) return super.dispatchGenericMotionEvent(event)
        state.usingController = true

        val x = pick(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_HAT_X))
        val y = pick(event.getAxisValue(MotionEvent.AXIS_Y), event.getAxisValue(MotionEvent.AXIS_HAT_Y))
        val dir = when {
            abs(x) > 0.6f && abs(x) >= abs(y) -> if (x > 0) Action.RIGHT else Action.LEFT
            abs(y) > 0.6f -> if (y > 0) Action.DOWN else Action.UP
            else -> null
        }
        val now = SystemClock.uptimeMillis()
        if (dir == null) {
            lastStickAction = null
        } else if (dir != lastStickAction || now - lastStickTime > 220) {
            lastStickAction = dir
            lastStickTime = now
            if (state.listeningFor == null) state.handle(dir)
        }
        return true
    }

    private fun pick(stick: Float, hat: Float) = if (abs(hat) > abs(stick)) hat else stick

    /** Tactile coupé quand une manette est branchée (si l'option est active). */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (state.touchBlocked) {
            // Porte de secours : 5 tapotements en moins de 3 s réactivent le tactile.
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                val now = SystemClock.uptimeMillis()
                if (now - firstTapAt > 3000) { firstTapAt = now; taps = 0 }
                taps++
                if (taps >= 5) {
                    state.touchUnlocked = true
                    state.showToast("Tactile réactivé")
                } else if (taps == 1) {
                    state.showToast("Tactile coupé (manette détectée) : tapote 5 fois pour le réactiver")
                }
            }
            return true
        }
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) state.usingController = false
        return super.dispatchTouchEvent(ev)
    }

    // ---------------------------------------------------------------- Host

    private fun reloadApps() {
        lifecycleScope.launch {
            if (state.tiles.isEmpty()) {
                val cached = withContext(Dispatchers.IO) { AppRepository.loadCached(this@MainActivity) }
                if (cached.isNotEmpty() && state.tiles.isEmpty()) state.tiles = cached
            }
            val list = withContext(Dispatchers.Default) {
                val apps = AppRepository.load(this@MainActivity)
                state.shortcutsAllowed = AppRepository.canReadShortcuts(this@MainActivity)
                apps + AppRepository.loadShortcuts(this@MainActivity, apps)
            }
            state.tiles = list
            withContext(Dispatchers.IO) { AppRepository.saveCache(this@MainActivity, list) }
        }
    }

    override fun launch(tile: Tile) {
        val shortcut = tile.shortcutId
        if (shortcut != null) {
            try {
                val la = getSystemService(Context.LAUNCHER_APPS_SERVICE) as android.content.pm.LauncherApps
                la.startShortcut(tile.packageName, shortcut, null, null, android.os.Process.myUserHandle())
            } catch (e: Exception) {
                state.showToast("Raccourci indisponible : " + tile.label)
                reloadApps()
            }
            return
        }
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(tile.component())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            state.showToast("Impossible d'ouvrir " + tile.label)
            reloadApps()
        } catch (e: SecurityException) {
            state.showToast("Impossible d'ouvrir " + tile.label)
        }
    }

    override fun openAppInfo(tile: Tile) {
        val shortcut = tile.shortcutId
        if (shortcut != null) {
            // Pour un raccourci : on le retire de l'onglet (on le "dé-épingle").
            runCatching {
                val la = getSystemService(Context.LAUNCHER_APPS_SERVICE) as android.content.pm.LauncherApps
                val user = android.os.Process.myUserHandle()
                val q = android.content.pm.LauncherApps.ShortcutQuery().setPackage(tile.packageName)
                    .setQueryFlags(android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                val keep = (la.getShortcuts(q, user) ?: emptyList()).map { it.id }.filter { it != shortcut }
                la.pinShortcuts(tile.packageName, keep, user)
                state.showToast("« " + tile.label + " » retiré")
                state.screen = Screen.HOME
                reloadApps()
            }.onFailure { state.showToast("Impossible de retirer ce raccourci") }
            return
        }
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + tile.packageName))
        runCatching { startActivity(intent) }
    }

    override fun setBrightness(value: Float) {
        val lp = window.attributes
        lp.screenBrightness = value
        window.attributes = lp
    }

    override fun changeVolume(up: Boolean) {
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            0,
        )
    }

    override fun volumeLevel(): Float {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    override fun pickBackground() {
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    /** Copie l'image choisie dans l'appli pour qu'elle reste disponible. */
    private fun importBackground(uri: Uri) {
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    filesDir.listFiles { f -> f.name.startsWith("fond_perso_") }?.forEach { it.delete() }
                    val file = File(filesDir, "fond_perso_" + System.currentTimeMillis() + ".img")
                    contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                    file.absolutePath
                }.getOrNull()
            }
            if (path != null) {
                state.applyCustomBackground(path)
                state.showToast("Fond d'écran appliqué")
            } else {
                state.showToast("Impossible de lire cette image")
            }
        }
    }

    override fun openHomeSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    // ---------------------------------------------------------------- mises à jour

    override fun checkUpdate(silent: Boolean) {
        if (!silent) state.updateStatus = "Recherche en cours…"
        lifecycleScope.launch {
            val release = runCatching { Updater.latest() }.getOrNull()
            if (release == null) {
                if (!silent) state.updateStatus = "Impossible de joindre GitHub, réessaie plus tard"
                return@launch
            }
            state.latestRelease = release
            if (release.build > state.currentBuild) {
                state.updateStatus = "Nouvelle version disponible : build " + release.build
                if (silent) state.showToast("Mise à jour disponible : Paramètres > Mise à jour")
            } else {
                state.updateStatus = "Tu as déjà la dernière version"
            }
        }
    }

    /** Un seul bouton : vérifie, télécharge et installe (sans confirmation quand Android le permet). */
    override fun installUpdate() {
        if (state.updateProgress >= 0f) return
        val known = state.latestRelease
        if (known != null && known.build > state.currentBuild) {
            startInstall(known)
            return
        }
        state.updateStatus = "Recherche en cours…"
        lifecycleScope.launch {
            val release = runCatching { Updater.latest() }.getOrNull()
            when {
                release == null -> state.updateStatus = "Impossible de joindre GitHub, réessaie plus tard"
                release.build <= state.currentBuild -> state.updateStatus = "Tu as déjà la dernière version"
                else -> {
                    state.latestRelease = release
                    startInstall(release)
                }
            }
        }
    }

    private fun startInstall(release: Updater.Release) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            state.updateStatus = "Autorise Console à installer des applis, puis réessaie"
            runCatching {
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + packageName)))
            }
            return
        }
        if (state.updateProgress >= 0f) return
        state.updateProgress = 0f
        state.updateStatus = "Téléchargement du build " + release.build + "…"
        lifecycleScope.launch {
            runCatching {
                val file = Updater.download(this@MainActivity, release.apkUrl) { state.updateProgress = it }
                state.updateStatus = "Installation… l'appli va redémarrer toute seule"
                withContext(Dispatchers.IO) { Updater.install(this@MainActivity, file) }
            }.onFailure {
                state.updateStatus = "Échec de la mise à jour : " + (it.message ?: "erreur")
            }
            state.updateProgress = -1f
        }
    }

    override fun sound(kind: Sfx.Kind) {
        sfx.play(kind)
    }

    override fun setSfx(on: Boolean) {
        sfx.enabled = on
    }
}
