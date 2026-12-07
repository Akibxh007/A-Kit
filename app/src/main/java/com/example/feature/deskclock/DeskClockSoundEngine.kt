package com.example.feature.deskclock

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * 100% offline lightweight mechanical split-flap click synthesizer.
 * Pre-generates a tiny ~16ms damped impulse waveform in memory so flip clicks require
 * zero external audio assets and zero permissions, with graceful silent fallback.
 */
object DeskClockSoundEngine {
    private const val SAMPLE_RATE = 22_050
    private val audioExecutor = Executors.newSingleThreadExecutor()

    private val clickPcm: ShortArray by lazy {
        val totalSamples = (SAMPLE_RATE * 0.018).toInt() // 18ms crisp mechanical flap tick
        ShortArray(totalSamples) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 240.0)
            // Blend subtle woody click fundamental (920 Hz) + crisp flap snap harmonic (2650 Hz)
            val wave = 0.62 * sin(2.0 * PI * 920.0 * t) +
                0.38 * sin(2.0 * PI * 2650.0 * t) * exp(-t * 320.0)
            (wave * env * 13_500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    fun playMechanicalFlipClick() {
        runCatching {
            audioExecutor.execute {
                runCatching {
                    val samples = clickPcm
                    val bufferBytes = samples.size * 2
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        )
                        .setBufferSizeInBytes(bufferBytes)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()

                    track.write(samples, 0, samples.size)
                    track.play()
                    Thread.sleep(28L)
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }
        }
    }
}
