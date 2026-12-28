package com.example.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class AudioFeedback(context: Context) {
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    private val running = AtomicBoolean(false)
    @Volatile private var targetRpm = 0.2f
    @Volatile private var active = false
    @Volatile private var sfxThudLevel = 0f
    @Volatile private var sfxCargoDropLevel = 0f
    @Volatile private var sfxMudLevel = 0f
    @Volatile private var sfxBeepFreq = 0f
    @Volatile private var sfxBeepLevel = 0f

    private var audioThread: Thread? = null

    fun start() {
        if (running.getAndSet(true)) return
        audioThread = Thread {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                running.set(false)
                return@Thread
            }

            try {
                track.play()
                val buf = ShortArray(512)
                var phase1 = 0.0
                var phase2 = 0.0
                var beepPhase = 0.0
                val rng = Random(42)

                while (running.get()) {
                    val rpm = targetRpm.coerceIn(0.15f, 1.0f)
                    val engineFreq = 44.0 + rpm * 92.0
                    val isAudible = active

                    for (i in buf.indices) {
                        var sample = 0.0
                        if (isAudible) {
                            // Low-frequency diesel rumble + harmonic growl
                            phase1 += (2.0 * PI * engineFreq) / sampleRate
                            phase2 += (2.0 * PI * engineFreq * 2.02) / sampleRate
                            if (phase1 > 2.0 * PI) phase1 -= 2.0 * PI
                            if (phase2 > 2.0 * PI) phase2 -= 2.0 * PI
                            val diesel = sin(phase1) * 0.55 +
                                sin(phase2) * 0.25 +
                                sin(phase1 * 3.0) * 0.12
                            sample += diesel * (0.10 + rpm * 0.11)

                            // Mud tire hiss
                            if (sfxMudLevel > 0.02f) {
                                sample += (rng.nextFloat() * 2f - 1f) * sfxMudLevel * 0.07
                            }
                        }

                        // Metallic thud / bump
                        if (sfxThudLevel > 0.01f) {
                            sample += (rng.nextFloat() * 2f - 1f) * sfxThudLevel * 0.35
                            sfxThudLevel *= 0.9965f
                        }

                        // Cargo dropped clang
                        if (sfxCargoDropLevel > 0.01f) {
                            beepPhase += (2.0 * PI * 210.0) / sampleRate
                            sample += (sin(beepPhase) * 0.5 + sin(beepPhase * 1.47) * 0.5) * sfxCargoDropLevel * 0.32
                            sfxCargoDropLevel *= 0.9985f
                        }

                        // Countdown / finish beep
                        if (sfxBeepLevel > 0.01f) {
                            beepPhase += (2.0 * PI * sfxBeepFreq) / sampleRate
                            sample += sin(beepPhase) * sfxBeepLevel * 0.24
                            sfxBeepLevel *= 0.9990f
                        }

                        buf[i] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
                    }
                    track.write(buf, 0, buf.size)
                }
            } catch (_: Exception) {
                // Ignore AudioTrack teardown race
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {
                }
            }
        }.apply {
            isDaemon = true
            name = "FierroAudioSynth"
            start()
        }
    }

    fun updateEngine(rpm: Float, isRacing: Boolean, mudFactor: Float) {
        targetRpm = rpm
        active = isRacing
        sfxMudLevel = mudFactor
    }

    fun playImpact(intensity: Float = 0.7f) {
        sfxThudLevel = maxOf(sfxThudLevel, intensity.coerceIn(0.2f, 1.0f))
        vibrate(if (intensity > 0.6f) 45L else 22L, (intensity * 180).toInt().coerceIn(50, 220))
    }

    fun playCargoLost() {
        sfxCargoDropLevel = 0.95f
        sfxThudLevel = maxOf(sfxThudLevel, 0.65f)
        vibrate(85L, 230)
    }

    fun playRollover() {
        sfxThudLevel = 1.0f
        vibrate(140L, 255)
    }

    fun playCountdownBeep(isGo: Boolean) {
        sfxBeepFreq = if (isGo) 784f else 440f
        sfxBeepLevel = 0.85f
        if (isGo) vibrate(60L, 180)
    }

    fun playFinish() {
        sfxBeepFreq = 659f
        sfxBeepLevel = 0.95f
        vibrate(120L, 210)
    }

    fun vibrate(durationMs: Long, amplitude: Int) {
        try {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        running.set(false)
        audioThread = null
    }
}
