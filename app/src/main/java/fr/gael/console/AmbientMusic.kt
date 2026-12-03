package fr.gael.console

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Écrit un fichier WAV (PCM 16 bits mono). */
fun writeWav(file: File, pcm: ShortArray, rate: Int) {
    file.parentFile?.mkdirs()
    val data = pcm.size * 2
    val buf = java.nio.ByteBuffer.allocate(44 + data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    buf.put("RIFF".toByteArray()); buf.putInt(36 + data); buf.put("WAVE".toByteArray())
    buf.put("fmt ".toByteArray()); buf.putInt(16); buf.putShort(1); buf.putShort(1)
    buf.putInt(rate); buf.putInt(rate * 2); buf.putShort(2); buf.putShort(16)
    buf.put("data".toByteArray()); buf.putInt(data)
    pcm.forEach { buf.putShort(it) }
    val tmp = File(file.path + ".tmp")
    tmp.writeBytes(buf.array())
    tmp.renameTo(file)
}

/**
 * Musique d'ambiance générée par l'appli : nappes douces sur 4 accords qui bouclent.
 * Le son est écrit une fois dans un fichier WAV puis lu en boucle par le lecteur d'Android.
 */
class AmbientMusic(private val context: Context, private val onStatus: (String) -> Unit) {
    private val rate = 22050
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var preparing = false
    private var wantPlay = false

    fun resume() {
        wantPlay = true
        val p = player
        if (p != null) {
            runCatching { if (!p.isPlaying) p.start() }
            onStatus("En lecture")
            return
        }
        if (preparing) return
        preparing = true
        onStatus("Préparation de la musique…")
        Thread {
            val file = File(context.filesDir, "audio/ambiance_v1.wav")
            val ok = runCatching { if (!file.exists() || file.length() < 1000) writeWav(file, generate(), rate) }
            main.post {
                if (ok.isFailure) {
                    preparing = false
                    onStatus("Erreur de création : " + ok.exceptionOrNull()?.message)
                } else {
                    createPlayer(file)
                }
            }
        }.apply { priority = Thread.MIN_PRIORITY; start() }
    }

    private fun createPlayer(file: File) {
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            mp.setDataSource(file.absolutePath)
            mp.isLooping = true
            mp.setVolume(0.45f, 0.45f)
            mp.setOnErrorListener { _, what, extra ->
                onStatus("Erreur du lecteur ($what/$extra)")
                runCatching { player?.release() }
                player = null
                if (wantPlay) main.postDelayed({ if (wantPlay) resume() }, 1000)
                true
            }
            mp.prepare()
            player = mp
            preparing = false
            if (wantPlay) {
                mp.start()
                onStatus("En lecture")
            } else {
                onStatus("En pause")
            }
        } catch (e: Exception) {
            preparing = false
            player = null
            onStatus("Erreur : " + (e.message ?: e.javaClass.simpleName))
        }
    }

    fun pause() {
        wantPlay = false
        runCatching { player?.let { if (it.isPlaying) it.pause() } }
        if (player != null) onStatus("En pause")
    }

    fun stop() {
        wantPlay = false
        runCatching { player?.release() }
        player = null
    }

    private fun generate(): ShortArray {
        val seconds = 32
        val n = rate * seconds
        val out = FloatArray(n)
        // Accords (fréquences en Hz) : Cmaj9, Am9, Fmaj7(#11), G6sus
        val chords = arrayOf(
            floatArrayOf(130.81f, 196.00f, 246.94f, 293.66f, 329.63f),
            floatArrayOf(110.00f, 164.81f, 196.00f, 246.94f, 261.63f),
            floatArrayOf(87.31f, 174.61f, 220.00f, 246.94f, 329.63f),
            floatArrayOf(98.00f, 146.83f, 196.00f, 261.63f, 329.63f),
        )
        val chordLen = n / chords.size
        val fade = rate * 3 // fondu de 3 s entre accords
        for (c in chords.indices) {
            val start = c * chordLen
            for (k in -fade until chordLen + fade) {
                val i = ((start + k) % n + n) % n // boucle sans couture
                val env = when {
                    k < 0 -> (k + fade).toFloat() / fade
                    k >= chordLen -> 1f - (k - chordLen).toFloat() / fade
                    else -> 1f
                }
                val t = (start + k).toFloat() / rate
                var s = 0f
                chords[c].forEachIndexed { v, f ->
                    val wobble = 1f + 0.0015f * sin(2f * PI.toFloat() * (0.11f + v * 0.03f) * t)
                    s += sin(2f * PI.toFloat() * f * wobble * t) * 0.6f
                    s += sin(2f * PI.toFloat() * f * 2.003f * t) * 0.12f
                }
                out[i] += s * env * 0.06f
            }
        }
        // Notes cristallines, toujours les mêmes pour que la boucle reste identique.
        val bells = floatArrayOf(659.25f, 783.99f, 987.77f, 880.00f, 1046.5f, 783.99f, 659.25f, 587.33f)
        bells.forEachIndexed { b, f ->
            val start = (b * n / bells.size + rate * 1.3f * (b % 3)).toInt() % n
            for (k in 0 until rate * 4) {
                val i = (start + k) % n
                val t = k.toFloat() / rate
                out[i] += sin(2f * PI.toFloat() * f * t) * exp(-t * 1.4f) * 0.05f
            }
        }
        // Écho doux
        val delay = (rate * 0.42f).toInt()
        for (pass in 0 until 2) {
            for (i in 0 until n) {
                out[i] += out[(i - delay + n) % n] * 0.3f
            }
        }
        // Lissage (passe-bas) puis normalisation
        var prev = 0f
        var peak = 0.0001f
        for (i in 0 until n) {
            prev += (out[i] - prev) * 0.35f
            out[i] = prev
            if (kotlin.math.abs(prev) > peak) peak = kotlin.math.abs(prev)
        }
        val gain = 0.8f / peak
        return ShortArray(n) { (out[it] * gain * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort() }
    }
}
