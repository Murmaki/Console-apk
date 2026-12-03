package fr.gael.console

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import kotlin.math.roundToInt

/** Réglages Moonlight conseillés, calculés à partir de l'appareil et du réseau. */
object StreamAdvisor {

    private fun hasHardwareDecoder(mime: String): Boolean = runCatching {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) } &&
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.isHardwareAccelerated
                else !info.name.startsWith("OMX.google") && !info.name.startsWith("c2.android")
        }
    }.getOrDefault(false)

    fun compute(context: Context, net: NetStatus?): List<Pair<String, String>> {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val d = dm.getDisplay(Display.DEFAULT_DISPLAY)
        val modes = d?.supportedModes ?: emptyArray()
        val maxHz = modes.maxOfOrNull { it.refreshRate }?.roundToInt() ?: 60
        val w = modes.maxOfOrNull { maxOf(it.physicalWidth, it.physicalHeight) } ?: 1920
        val h = modes.maxOfOrNull { minOf(it.physicalWidth, it.physicalHeight) } ?: 1080

        val av1 = hasHardwareDecoder("video/av01")
        val hevc = hasHardwareDecoder("video/hevc")

        val res = if (h >= 1080) "1080p" else "720p"
        val fps = when {
            maxHz >= 120 -> 120
            maxHz >= 90 -> 90
            else -> 60
        }
        val codec = when {
            av1 -> "AV1 (décodé par la puce du téléphone)"
            hevc -> "HEVC / H.265 (décodé par la puce du téléphone)"
            else -> "H.264 (ton téléphone ne décode pas HEVC/AV1 en matériel)"
        }
        val bitrate = when {
            net == null -> "30 Mb/s"
            !net.wifi -> "10 Mb/s maximum (tu es en données mobiles)"
            net.freqMhz in 1..4899 -> "15 Mb/s (Wi-Fi 2,4 GHz, passe en 5 GHz pour monter)"
            fps >= 120 -> "50 Mb/s"
            fps >= 90 -> "40 Mb/s"
            else -> "30 Mb/s"
        }
        return listOf(
            "Résolution" to "$res  (écran $w × $h)",
            "Images par seconde" to "$fps  (écran jusqu'à $maxHz Hz)",
            "Débit vidéo" to bitrate,
            "Codec vidéo" to codec,
            "Régularité des images" to "Équilibré (bon compromis latence / fluidité)",
            "Côté PC (Sunshine)" to "Encodeur AMD (AMF) de la 7900 XTX · PC en Ethernet dès que possible",
        )
    }
}
