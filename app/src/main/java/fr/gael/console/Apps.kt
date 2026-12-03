package fr.gael.console

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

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
) {
    val subtitle: String
        get() = when (category) {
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
                        pkg in pcPackages -> Category.PC
                        pkg in cloudPackages -> Category.CLOUD
                        isGame(ai) -> Category.ANDROID
                        else -> Category.APP
                    }
                    Tile(
                        packageName = pkg,
                        activity = ri.activityInfo.name,
                        label = ri.loadLabel(pm).toString(),
                        category = cat,
                        icon = ri.loadIcon(pm).toBitmap(sizePx, sizePx).asImageBitmap(),
                    )
                }.getOrNull()
            }
            .distinctBy { it.packageName + "/" + it.activity }
            .sortedWith(compareBy({ it.category.ordinal }, { it.label.lowercase() }))
    }

    @Suppress("DEPRECATION")
    private fun isGame(ai: ApplicationInfo): Boolean =
        ai.category == ApplicationInfo.CATEGORY_GAME ||
            (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
}
