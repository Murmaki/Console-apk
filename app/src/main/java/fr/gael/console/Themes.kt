package fr.gael.console

import android.content.Context
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class TileShape { CIRCLE, ROUNDED, SQUARE }

/** Un thème = la description complète du look de l'interface. */
data class ConsoleTheme(
    val id: String,
    val name: String,
    val author: String,
    val background: Long,
    val surface: Long,
    val accent: Long,
    val text: Long,
    val tileShape: TileShape,
    val tileFill: Long,
    val tileAlpha: Float,
    val borderWidth: Float,
    val borderColor: Long,
    val animatedBackground: Boolean,
    val backgroundImage: String? = null, // URL distante (GitHub) ou chemin local une fois téléchargé
    val backgroundStyle: String = "glow", // glow, wave, bubbles, pixels
) {
    val bg get() = Color(background.toInt())
    val surfaceColor get() = Color(surface.toInt())
    val accentColor get() = Color(accent.toInt())
    val textColor get() = Color(text.toInt())
    val mutedColor get() = textColor.copy(alpha = 0.62f)
    val tileColor get() = Color(tileFill.toInt()).copy(alpha = tileAlpha)
    val border get() = Color(borderColor.toInt())

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("author", author)
        put("background", hex(background)); put("surface", hex(surface))
        put("accent", hex(accent)); put("text", hex(text))
        put("tileShape", tileShape.name.lowercase()); put("tileFill", hex(tileFill))
        put("tileAlpha", tileAlpha.toDouble()); put("borderWidth", borderWidth.toDouble())
        put("borderColor", hex(borderColor)); put("animatedBackground", animatedBackground)
        if (backgroundImage != null) put("backgroundImage", backgroundImage)
        put("backgroundStyle", backgroundStyle)
    }

    companion object {
        private fun hex(v: Long) = String.format("#%08X", v and 0xFFFFFFFFL)

        private fun color(o: JSONObject, key: String, fallback: Long): Long {
            val s = o.optString(key, "")
            if (s.isBlank()) return fallback
            return runCatching { android.graphics.Color.parseColor(s).toLong() and 0xFFFFFFFFL }
                .getOrDefault(fallback)
        }

        fun fromJson(o: JSONObject): ConsoleTheme {
            val accent = color(o, "accent", 0xFF4FD1C5)
            return ConsoleTheme(
                id = o.getString("id"),
                name = o.optString("name", o.getString("id")),
                author = o.optString("author", "GitHub"),
                background = color(o, "background", 0xFF000000),
                surface = color(o, "surface", 0xFF171B22),
                accent = accent,
                text = color(o, "text", 0xFFF2F4F7),
                tileShape = when (o.optString("tileShape", "circle").lowercase()) {
                    "square" -> TileShape.SQUARE
                    "rounded" -> TileShape.ROUNDED
                    else -> TileShape.CIRCLE
                },
                tileFill = color(o, "tileFill", 0xFF1B1F26),
                tileAlpha = o.optDouble("tileAlpha", 1.0).toFloat().coerceIn(0f, 1f),
                borderWidth = o.optDouble("borderWidth", 0.0).toFloat().coerceIn(0f, 8f),
                borderColor = color(o, "borderColor", accent),
                animatedBackground = o.optBoolean("animatedBackground", true),
                backgroundImage = o.optString("backgroundImage", "").ifBlank { null },
                backgroundStyle = o.optString("backgroundStyle", "glow").lowercase(),
            )
        }
    }
}

object BuiltInThemes {
    val all = listOf(
        ConsoleTheme("odin", "Odin rond", "Par défaut", 0xFF000000, 0xFF171B22, 0xFF4FD1C5, 0xFFF2F4F7,
            TileShape.CIRCLE, 0xFF1B1F26, 1f, 0f, 0xFF4FD1C5, true),
        ConsoleTheme("neon", "Carré néon", "Intégré", 0xFF0A0614, 0xFF1A0F2E, 0xFFE05CFF, 0xFFFFFFFF,
            TileShape.SQUARE, 0xFF1A0F2E, 1f, 2f, 0xFFE05CFF, true),
        ConsoleTheme("verre", "Verre", "Intégré", 0xFF0B1A2E, 0xFF14263D, 0xFF9BD0FF, 0xFFFFFFFF,
            TileShape.ROUNDED, 0xFFFFFFFF, 0.16f, 1f, 0x80FFFFFF, true),
        ConsoleTheme("crt", "Rétro CRT", "Intégré", 0xFF050A05, 0xFF101A10, 0xFF8BE08B, 0xFFD8F5D8,
            TileShape.SQUARE, 0xFF183018, 1f, 2f, 0xFF8BE08B, false),
        ConsoleTheme("clair", "Minimal clair", "Intégré", 0xFFEEF0F3, 0xFFFFFFFF, 0xFF1B6EF3, 0xFF14171C,
            TileShape.CIRCLE, 0xFFFFFFFF, 1f, 0f, 0xFF1B6EF3, false),
        ConsoleTheme("crepuscule", "Crépuscule", "Intégré", 0xFF14080F, 0xFF2A1420, 0xFFF2A541, 0xFFFFF4E8,
            TileShape.ROUNDED, 0xFF2A1420, 1f, 0f, 0xFFF2A541, true),
    )
}

/** Un fond d'écran du catalogue (image pleine taille + miniature). */
data class Wallpaper(val id: String, val name: String, val url: String, val thumb: String)

/** Thèmes installés, thème actif, fond perso et catalogue GitHub. */
class ThemeStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("themes", Context.MODE_PRIVATE)

    var catalogUrl: String
        get() = (prefs.getString("catalog", DEFAULT_CATALOG) ?: DEFAULT_CATALOG).let { if (it == OLD_DEFAULT || it.isBlank()) DEFAULT_CATALOG else it }
        set(v) = prefs.edit().putString("catalog", v.trim()).apply()

    var activeId: String
        get() = prefs.getString("active", "odin") ?: "odin"
        set(v) = prefs.edit().putString("active", v).apply()

    /** Image de fond choisie par l'utilisateur (copie locale), prioritaire sur celle du thème. */
    var customBackground: String?
        get() = prefs.getString("custom_bg", null)
        set(v) = prefs.edit().putString("custom_bg", v).apply()

    /** true = photo perso (on l'assombrit), false = fond de la galerie (déjà sombre). */
    var customDim: Boolean
        get() = prefs.getBoolean("custom_dim", true)
        set(v) = prefs.edit().putBoolean("custom_dim", v).apply()

    fun installed(): List<ConsoleTheme> {
        val arr = JSONArray(prefs.getString("installed", "[]"))
        return (0 until arr.length()).mapNotNull { runCatching { ConsoleTheme.fromJson(arr.getJSONObject(it)) }.getOrNull() }
    }

    fun all(): List<ConsoleTheme> = BuiltInThemes.all + installed()

    fun active(): ConsoleTheme = all().firstOrNull { it.id == activeId } ?: BuiltInThemes.all.first()

    /** Télécharge la liste des thèmes disponibles sur GitHub (fichier index.json). */
    suspend fun fetchCatalog(): List<ConsoleTheme> = withContext(Dispatchers.IO) {
        val root = fetchCatalogJson()
        val arr = root.getJSONArray("themes")
        (0 until arr.length()).mapNotNull { runCatching { ConsoleTheme.fromJson(arr.getJSONObject(it)) }.getOrNull() }
            .filter { t -> BuiltInThemes.all.none { it.id == t.id } }
    }

    /** Fonds d'écran listés dans le catalogue (clé "backgrounds"). */
    suspend fun fetchWallpapers(): List<Wallpaper> = withContext(Dispatchers.IO) {
        val arr = fetchCatalogJson().optJSONArray("backgrounds") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                val url = o.getString("url")
                Wallpaper(o.getString("id"), o.optString("name", o.getString("id")), url, o.optString("thumb", url))
            }.getOrNull()
        }
    }

    /** Miniature gardée en cache sur le téléphone. */
    suspend fun thumbnail(w: Wallpaper): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "miniatures").apply { mkdirs() }
            val f = File(dir, w.id + ".jpg")
            if (!f.exists() || f.length() == 0L) download(w.thumb, f)
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(f.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 480) sample *= 2
            android.graphics.BitmapFactory.decodeFile(f.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    /** Télécharge un fond dans l'appli et renvoie son chemin. */
    suspend fun downloadWallpaper(w: Wallpaper): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "galerie").apply { mkdirs() }
        val f = File(dir, w.id + ".jpg")
        if (!f.exists() || f.length() == 0L) download(w.url, f)
        f.absolutePath
    }

    private fun fetchCatalogJson(): JSONObject {
        val candidates = candidateUrls(catalogUrl)
        if (candidates.isEmpty()) error("adresse vide")
        var text: String? = null
        var lastError: Throwable? = null
        for (url in candidates) {
            try {
                text = httpGet(url)
                break
            } catch (e: Exception) {
                lastError = e
            }
        }
        return JSONObject(text ?: throw (lastError ?: IllegalStateException("introuvable")))
    }

    /** Installe un thème : télécharge son image de fond éventuelle puis l'enregistre. */
    suspend fun install(theme: ConsoleTheme): ConsoleTheme = withContext(Dispatchers.IO) {
        var t = theme
        val img = theme.backgroundImage
        if (img != null && img.startsWith("http")) {
            val dir = File(context.filesDir, "themes").apply { mkdirs() }
            val file = File(dir, theme.id + ".img")
            download(img, file)
            t = theme.copy(backgroundImage = file.absolutePath)
        }
        val list = installed().filter { it.id != t.id } + t
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("installed", arr.toString()).apply()
        t
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = true
        }

    private fun httpGet(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) error("HTTP " + c.responseCode)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun download(url: String, target: File) {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) error("HTTP " + c.responseCode)
            c.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        // À remplacer par l'adresse de ton dépôt de thèmes (modifiable dans Paramètres > Général).
        const val DEFAULT_CATALOG = "https://github.com/Murmaki/Console-apk"
        private const val OLD_DEFAULT = "https://raw.githubusercontent.com/TON-PSEUDO/console-themes/main/index.json"

        /**
         * Accepte un lien de dépôt GitHub (github.com/pseudo/depot), un lien vers un dossier
         * ou un fichier .json, et en déduit les adresses "raw" à essayer.
         */
        fun candidateUrls(input: String): List<String> {
            val u = input.trim().removeSuffix("/")
            if (u.isEmpty()) return emptyList()
            if (u.contains("raw.githubusercontent.com") || (u.endsWith(".json") && !u.contains("github.com/"))) return listOf(u)
            val m = Regex("""github\.com/([^/]+)/([^/]+)(?:/(?:tree|blob)/([^/]+)(/.*)?)?""").find(u) ?: return listOf(u)
            val owner = m.groupValues[1]
            val repo = m.groupValues[2].removeSuffix(".git")
            val branch = m.groupValues[3]
            val path = m.groupValues[4].trim('/')
            val branches = if (branch.isNotEmpty()) listOf(branch) else listOf("main", "master")
            val files = when {
                path.endsWith(".json") -> listOf(path)
                path.isNotEmpty() -> listOf("$path/index.json")
                else -> listOf("themes-repo/index.json", "index.json", "themes/index.json")
            }
            return branches.flatMap { b -> files.map { f -> "https://raw.githubusercontent.com/$owner/$repo/$b/$f" } }
        }
    }
}
