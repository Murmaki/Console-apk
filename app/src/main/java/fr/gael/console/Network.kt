package fr.gael.console

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import java.net.InetAddress

/** État du réseau, pour prévenir avant un stream. */
data class NetStatus(
    val wifi: Boolean,
    val cellular: Boolean,
    val freqMhz: Int = 0,
    val level: Int = 0, // 0 à 4
    val rssi: Int = 0,
    val linkMbps: Int = 0,
) {
    val band: String
        get() = when {
            freqMhz >= 5925 -> "6 GHz"
            freqMhz >= 4900 -> "5 GHz"
            freqMhz > 0 -> "2,4 GHz"
            else -> ""
        }

    val quality: String
        get() = when {
            level >= 4 -> "excellent"
            level == 3 -> "bon"
            level == 2 -> "moyen"
            else -> "faible"
        }

    /** Résumé court pour l'en-tête. */
    val short: String
        get() = when {
            wifi -> "Wi-Fi " + band + " · " + quality
            cellular -> "Données mobiles"
            else -> "Hors ligne"
        }

    /** Résumé détaillé pour l'écran de lancement. */
    val detail: String
        get() = if (!wifi) short else "Wi-Fi " + band + " · signal " + quality + " (" + rssi + " dBm) · liaison " + linkMbps + " Mb/s"

    /** Problème qui risque de faire saccader un stream, sinon null. */
    val warning: String?
        get() = when {
            !wifi && cellular -> "Tu es en données mobiles : le stream va consommer beaucoup et peut saccader"
            !wifi -> "Pas de connexion : le stream ne pourra pas démarrer"
            freqMhz in 1..4899 -> "Wi-Fi 2,4 GHz : passe sur le réseau 5 GHz de ta box pour éviter les saccades"
            level <= 1 -> "Signal Wi-Fi faible : rapproche-toi de la box"
            linkMbps in 1..99 -> "Liaison Wi-Fi lente (" + linkMbps + " Mb/s) : le stream risque de baisser en qualité"
            else -> null
        }
}

object Network {
    @Suppress("DEPRECATION")
    fun status(context: Context): NetStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        if (!wifi) return NetStatus(false, cell)
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val info = wm.connectionInfo
        val level = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val max = wm.maxSignalLevel.coerceAtLeast(1)
            wm.calculateSignalLevel(info.rssi) * 4 / max
        } else {
            WifiManager.calculateSignalLevel(info.rssi, 5)
        }
        return NetStatus(true, cell, info.frequency, level, info.rssi, info.linkSpeed)
    }

    /** Adresse de la box (passerelle du Wi-Fi). */
    @Suppress("DEPRECATION")
    fun gateway(context: Context): String? {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val g = wm.dhcpInfo?.gateway ?: 0
        if (g == 0) return null
        return listOf(g and 0xFF, (g shr 8) and 0xFF, (g shr 16) and 0xFF, (g shr 24) and 0xFF).joinToString(".")
    }

    /** Temps de réponse en ms (meilleur de 3 essais), ou null si pas de réponse. À appeler hors du fil principal. */
    fun ping(host: String): Int? {
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return null
        var best: Int? = null
        repeat(3) {
            val t0 = SystemClock.elapsedRealtime()
            val ok = runCatching { addr.isReachable(800) }.getOrDefault(false)
            if (ok) {
                val ms = (SystemClock.elapsedRealtime() - t0).toInt()
                best = minOf(best ?: ms, ms)
            }
        }
        return best
    }
}
