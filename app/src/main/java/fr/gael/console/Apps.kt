package fr.gael.console

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class Category(val label: String) {
    CLOUD("Cloud"),
    PC("PC"),
    ANDROID("Android"),
    APP("Applis"),
}

data class Tile(
    val packageName: String,
    val activity: String,
    val label: String,
    val category: Category,
    val icon: ImageBitmap,
    val iconBitmap: Bitmap? = null,
    val shortcutId: String? = null, // raccourci d'appli (ex. un jeu précis dans Moonlight)
) {
    val subtitle: String
        get() = if (shortcutId != null) "Lancement direct du jeu" else when (category) {
            Category.CLOUD -> "Cloud gaming"
            Category.PC -> "Streaming depuis ton PC"
            Category.ANDROID -> "Jeu Android"
            Category.APP -> "Application"
        }

    fun component() = ComponentName(packageName, activity)
}

object AppRepository {

    /** Applis de streaming depuis son propre PC. */
    private val pcPackages = setOf(
        "com.limelight",                 // Moonlight
        "com.limelight.root",
        "com.valvesoftware.steamlink",   // Steam Link
        "com.parsec.app",                // Parsec
        "com.metallic.chiaki",           // Chiaki
        "io.github.streetpea.chiaki4deck",
        "com.playstation.remoteplay",    // PS Remote Play
        "com.microsoft.xboxone.smartglass", // appli Xbox (jeu à distance)
        "com.artemis.android",           // Artemis (fork de Moonlight)
    )

    /** Services de cloud gaming. */
    private val cloudPackages = setOf(
        "com.nvidia.geforcenow",
        "com.gamepass",                  // Xbox Game Pass
        "com.microsoft.xcloud",
        "com.boosteroid.streaming",
        "com.amazon.luna",
        "com.shadow.android",
        "tv.blacknut.android",
    )

    fun load(context: Context): List<Tile> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val sizePx = (context.resources.displayMetrics.density * 96).toInt()
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .mapNotNull { ri ->
                runCatching {
                    val ai = ri.activityInfo.applicationInfo
                    val pkg = ri.activityInfo.packageName
                    val cat = when {
                        isPcStreaming(pkg, ri.loadLabel(pm).toString()) -> Category.PC
                        pkg in cloudPackages -> Category.CLOUD
                        isGame(ai) -> Category.ANDROID
                        else -> Category.APP
                    }
                    val bmp = ri.loadIcon(pm).toBitmap(sizePx, sizePx)
                    Tile(
                        packageName = pkg,
                        activity = ri.activityInfo.name,
                        label = ri.loadLabel(pm).toString(),
                        category = cat,
                        icon = bmp.asImageBitmap(),
                        iconBitmap = bmp,
                    )
                }.getOrNull()
            }
            .distinctBy { it.packageName + "/" + it.activity }
            .sortedWith(compareBy({ it.category.ordinal }, { it.label.lowercase() }))
    }

    /**
     * Raccourcis des applis de streaming (ex. jeux créés dans Moonlight avec « Créer un raccourci »).
     * Accessible seulement quand Console est l'écran d'accueil par défaut.
     */
    /** Moonlight et ses variantes (Artemis, Moonlight Noir…), même sous un autre nom de paquet. */
    fun isPcStreaming(pkg: String, label: String = ""): Boolean =
        pkg in pcPackages ||
            listOf("limelight", "moonlight", "artemis").any { pkg.contains(it, ignoreCase = true) } ||
            listOf("artemis", "moonlight").any { label.contains(it, ignoreCase = true) }

    /** Indique si Android donne accès aux raccourcis (seulement quand Console est l'écran d'accueil). */
    fun canReadShortcuts(context: Context): Boolean {
        val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? android.content.pm.LauncherApps ?: return false
        return runCatching { la.hasShortcutHostPermission() }.getOrDefault(false)
    }

    /**
     * Raccourcis posés sur l'accueil (ex. un jeu créé dans Artemis/Moonlight avec « Créer un raccourci »),
     * quelle que soit l'appli d'origine, plus les raccourcis récents des applis de streaming.
     * Accessible seulement quand Console est l'écran d'accueil par défaut.
     */
    fun loadShortcuts(context: Context, apps: List<Tile>): List<Tile> {
        val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? android.content.pm.LauncherApps ?: return emptyList()
        if (!runCatching { la.hasShortcutHostPermission() }.getOrDefault(false)) return emptyList()
        val user = android.os.Process.myUserHandle()
        val dpi = context.resources.displayMetrics.densityDpi
        val sizePx = (context.resources.displayMetrics.density * 96).toInt()
        val pm = context.packageManager
        val labels = apps.associate { it.packageName to it.label }
        fun category(pkg: String): Category = when {
            isPcStreaming(pkg, labels[pkg] ?: "") -> Category.PC
            pkg in cloudPackages -> Category.CLOUD
            else -> apps.firstOrNull { it.packageName == pkg }?.category?.takeIf { it == Category.ANDROID } ?: Category.APP
        }
        fun toTile(s: android.content.pm.ShortcutInfo): Tile? = runCatching {
            val d = la.getShortcutIconDrawable(s, dpi) ?: pm.getApplicationIcon(s.getPackage())
            val bmp = d.toBitmap(sizePx, sizePx)
            Tile(s.getPackage(), "shortcut:" + s.id, (s.shortLabel ?: s.id).toString(), category(s.getPackage()), bmp.asImageBitmap(), bmp, s.id)
        }.getOrNull()

        // 1) Tous les raccourcis épinglés sur Console, de n'importe quelle appli.
        val pinned = runCatching {
            val q = android.content.pm.LauncherApps.ShortcutQuery()
                .setQueryFlags(android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            (la.getShortcuts(q, user) ?: emptyList()).filter { it.isEnabled }.mapNotNull { toTile(it) }
        }.getOrDefault(emptyList())

        // 2) Raccourcis récents proposés par les applis de streaming (ex. tes PC dans Moonlight).
        val streamPkgs = apps.filter { it.category == Category.PC || it.category == Category.CLOUD }.map { it.packageName }.distinct()
        val dynamic = streamPkgs.flatMap { pkg ->
            runCatching {
                val q = android.content.pm.LauncherApps.ShortcutQuery()
                    .setPackage(pkg)
                    .setQueryFlags(android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
                (la.getShortcuts(q, user) ?: emptyList()).filter { it.isEnabled }.mapNotNull { toTile(it) }
            }.getOrDefault(emptyList())
        }
        return (pinned + dynamic).distinctBy { it.packageName + "/" + it.activity }
    }

    /** Liste et icônes gardées sur le téléphone : l'accueil s'affiche tout de suite au lancement. */
    fun loadCached(context: Context): List<Tile> = runCatching {
        val prefs = context.getSharedPreferences("apps_cache", Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("list", "[]"))
        val dir = File(context.filesDir, "icons")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val pkg = o.getString("p")
            val act = o.getString("a")
            val bmp = BitmapFactory.decodeFile(File(dir, iconName(pkg, act)).absolutePath) ?: return@mapNotNull null
            Tile(pkg, act, o.getString("l"), Category.valueOf(o.getString("c")), bmp.asImageBitmap(),
                shortcutId = o.optString("s", "").ifEmpty { null })
        }
    }.getOrDefault(emptyList())

    fun saveCache(context: Context, tiles: List<Tile>) {
        runCatching {
            val dir = File(context.filesDir, "icons").apply { mkdirs() }
            val keep = HashSet<String>()
            val arr = JSONArray()
            tiles.forEach { t ->
                val name = iconName(t.packageName, t.activity)
                keep += name
                val f = File(dir, name)
                if (!f.exists()) {
                    f.outputStream().use { t.iconBitmap?.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                arr.put(JSONObject().put("p", t.packageName).put("a", t.activity).put("l", t.label).put("c", t.category.name).put("s", t.shortcutId ?: ""))
            }
            dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
            context.getSharedPreferences("apps_cache", Context.MODE_PRIVATE).edit().putString("list", arr.toString()).apply()
        }
    }

    private fun iconName(pkg: String, act: String) = (pkg + "_" + act.hashCode().toUInt()) + ".png"

    @Suppress("DEPRECATION")
    private fun isGame(ai: ApplicationInfo): Boolean =
        ai.category == ApplicationInfo.CATEGORY_GAME ||
            (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
}
