package fr.gael.console

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Sons de l'interface, générés par l'appli (pas les clics système, que "Ne pas déranger" coupe). */
class Sfx {
    enum class Kind { MOVE, CONFIRM, BACK, LAUNCH }

    private val rate = 22050
    private val tracks = HashMap<Kind, AudioTrack>()
    var enabled = true

    init {
        Thread {
            Kind.entries.forEach { k -> runCatching { tracks[k] = build(generate(k)) } }
        }.apply { priority = Thread.MIN_PRIORITY; start() }
    }

    fun play(kind: Kind) {
        if (!enabled) return
        val t = tracks[kind] ?: return
        runCatching {
            t.pause()
            t.playbackHeadPosition = 0
            t.play()
        }
    }

    fun release() {
        tracks.values.forEach { runCatching { it.release() } }
        tracks.clear()
    }

    private fun build(pcm: ShortArray): AudioTrack {
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        t.write(pcm, 0, pcm.size)
        t.setVolume(0.5f)
        return t
    }

    private fun tone(out: FloatArray, start: Int, freq: Float, len: Int, gain: Float, decay: Float) {
        for (k in 0 until len) {
            val i = start + k
            if (i >= out.size) break
            val t = k.toFloat() / rate
            val attack = (k / (rate * 0.004f)).coerceAtMost(1f)
            out[i] += sin(2f * PI.toFloat() * freq * t) * exp(-t * decay) * gain * attack +
                sin(2f * PI.toFloat() * freq * 2f * t) * exp(-t * decay * 1.6f) * gain * 0.25f * attack
        }
    }

    private fun generate(kind: Kind): ShortArray {
        val out: FloatArray
        when (kind) {
            Kind.MOVE -> {
                out = FloatArray((rate * 0.06f).toInt())
                tone(out, 0, 1320f, out.size, 0.35f, 60f)
            }
            Kind.CONFIRM -> {
                out = FloatArray((rate * 0.25f).toInt())
                tone(out, 0, 880f, out.size, 0.35f, 18f)
                tone(out, (rate * 0.06f).toInt(), 1318.5f, out.size, 0.35f, 14f)
            }
            Kind.BACK -> {
                out = FloatArray((rate * 0.18f).toInt())
                tone(out, 0, 1046.5f, out.size, 0.3f, 22f)
                tone(out, (rate * 0.05f).toInt(), 698.5f, out.size, 0.3f, 20f)
            }
            Kind.LAUNCH -> {
                out = FloatArray((rate * 0.9f).toInt())
                val notes = floatArrayOf(523.25f, 659.25f, 783.99f, 1046.5f)
                notes.forEachIndexed { i, f -> tone(out, (rate * 0.07f * i).toInt(), f, out.size, 0.28f, 5f) }
                // petit souffle montant
                var seed = 1234567
                var prev = 0f
                for (k in 0 until (rate * 0.6f).toInt()) {
                    seed = seed * 1103515245 + 12345
                    val noise = ((seed shr 16) and 0x7FFF) / 32767f * 2f - 1f
                    val x = k.toFloat() / (rate * 0.6f)
                    prev += (noise - prev) * (0.05f + 0.4f * x)
                    out[k] += prev * 0.12f * sin(PI.toFloat() * x)
                }
            }
        }
        var peak = 0.0001f
        out.forEach { if (kotlin.math.abs(it) > peak) peak = kotlin.math.abs(it) }
        val gain = 0.9f / peak
        return ShortArray(out.size) { (out[it] * gain * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort() }
    }
}
