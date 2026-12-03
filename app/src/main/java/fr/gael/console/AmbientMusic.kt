package fr.gael.console

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Musique d'ambiance générée par l'appli : nappes douces sur 4 accords qui bouclent,
 * avec quelques notes cristallines et un écho. Aucun fichier audio nécessaire.
 */
class AmbientMusic {
    private val rate = 22050
    private var thread: Thread? = null
    @Volatile private var running = false
    @Volatile private var track: AudioTrack? = null
    @Volatile private var wantPlay = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    fun start(volume: Float = 0.35f) {
        wantPlay = true
        if (running && thread?.isAlive == true) {
            track?.play()
            return
        }
        running = true
        thread = Thread {
            val pcm = generate()
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(rate) // ~0,5 s
                .build()
            t.setVolume(volume)
            track = t
            if (running && wantPlay) t.play()
            var pos = 0
            val chunk = 2048
            while (running) {
                val n = minOf(chunk, pcm.size - pos)
                val written = t.write(pcm, pos, n)
                if (written < 0) break
                pos = (pos + written) % pcm.size
            }
            runCatching { t.stop() }
            t.release()
            track = null
            // La piste a été coupée par le système (sortie audio changée, etc.) :
            // on se remet en état de redémarrer au prochain resume().
            if (running) {
                running = false
                if (wantPlay) handler.postDelayed({ if (wantPlay) start() }, 500)
            }
        }.apply {
            name = "ambiance"
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    /** Met en pause (l'écriture se bloque d'elle-même tant que la piste est en pause). */
    fun pause() {
        wantPlay = false
        runCatching { track?.pause() }
    }

    fun resume() {
        wantPlay = true
        if (!running || thread?.isAlive != true) { running = false; start() } else runCatching { track?.play() }
    }

    fun stop() {
        wantPlay = false
        running = false
        runCatching { track?.pause(); track?.flush(); track?.stop() }
        thread = null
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
