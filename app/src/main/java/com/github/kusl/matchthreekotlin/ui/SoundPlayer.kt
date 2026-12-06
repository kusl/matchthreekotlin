package com.github.kusl.matchthreekotlin.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Match sounds. The two short effects are synthesised into WAV files in the cache folder on first
 * use, so the APK carries no audio assets.
 */
class SoundPlayer(private val context: Context, scope: CoroutineScope) {

    private var pool: SoundPool? = null
    private var match = 0
    private var special = 0

    @Volatile
    private var ready = false

    init {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val p = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .build()
                match = p.load(writeWav("match.wav", Synth.pluck(660.0, 0.12)).path, 1)
                special = p.load(writeWav("special.wav", Synth.chime()).path, 1)
                pool = p
                ready = true
            }
        }
    }

    fun playMatch() = play(match, 0.6f)

    fun playSpecial() = play(special, 0.8f)

    private fun play(id: Int, volume: Float) {
        if (!ready || id == 0) return
        pool?.play(id, volume, volume, 1, 0, 1f)
    }

    private fun writeWav(name: String, samples: ShortArray): File {
        val file = File(context.cacheDir, name)
        if (file.isFile && file.length() > 44) return file
        file.writeBytes(Synth.wav(samples))
        return file
    }
}

/** Tiny additive synthesiser for the two sound effects. */
internal object Synth {
    const val RATE = 22_050

    fun pluck(freq: Double, seconds: Double): ShortArray {
        val n = (RATE * seconds).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            val env = exp(-t * 28)
            val v = sin(2 * PI * freq * t) + 0.4 * sin(4 * PI * freq * t) + 0.2 * sin(6 * PI * freq * t)
            (v / 1.6 * env * 0.9 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    fun chime(): ShortArray {
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
        val step = 0.045
        val n = (RATE * (step * notes.size + 0.18)).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            var v = 0.0
            notes.forEachIndexed { k, f ->
                val start = k * step
                if (t >= start) v += sin(2 * PI * f * (t - start)) * exp(-(t - start) * 14)
            }
            (v / notes.size * 1.6 * Short.MAX_VALUE).coerceIn(-32000.0, 32000.0).toInt().toShort()
        }
    }

    /** 16-bit mono PCM WAV. */
    fun wav(samples: ShortArray): ByteArray {
        val data = samples.size * 2
        val buf = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
        buf.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        buf.put("data".toByteArray()).putInt(data)
        for (s in samples) buf.putShort(s)
        return buf.array()
    }
}
