package com.stillpoint.wuwei.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.stillpoint.wuwei.model.ChimeSound
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object ChimeSynthesizer {
    private const val SAMPLE_RATE = 44100
    private val playbackLock = Any()
    private val breathLock = Any()
    private val activeBreathTrack = AtomicReference<AudioTrack?>(null)

    private data class Partial(
        val freq: Double,
        val delaySec: Double,
        val amp: Double,
        val decaySec: Double,
        val attackSec: Double
    )

    /**
     * Plays the chime at the app's Master Volume:
     * 1. Skips cleanly if user is in an active phone/video call (when respectCalls = true).
     * 2. Requests either AUDIOFOCUS_GAIN_TRANSIENT (pause & resume) or
     *    AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK (soft duck / layer over media).
     * 3. When pausing (or when no audible media is playing), saves current Media volume,
     *    shifts silently to Master Volume (even if muted), plays chime, and restores exact
     *    prior volume in finally{}. When ducking active audible media, leaves Media volume
     *    untouched so the ducked track does not jump in loudness.
     */
    fun playWithMasterVolume(
        context: Context,
        sound: ChimeSound,
        masterVolume: Float,
        decaySeconds: Float,
        softAttack: Boolean,
        doubleChime: Boolean,
        respectCalls: Boolean = true,
        duckMedia: Boolean = false
    ) {
        synchronized(playbackLock) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

            // Guard against interrupting active phone or voice/video calls
            if (respectCalls) {
                val mode = am.mode
                if (mode == AudioManager.MODE_IN_CALL ||
                    mode == AudioManager.MODE_IN_COMMUNICATION ||
                    mode == AudioManager.MODE_RINGTONE
                ) {
                    return
                }
            }

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val wasMusicActive = am.isMusicActive
            val originalVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val shouldDuckActiveMedia = duckMedia && wasMusicActive && originalVolume > 0

            val focusGainType = if (shouldDuckActiveMedia) {
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            } else {
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            }

            val focusRequest = AudioFocusRequest.Builder(focusGainType)
                .setAudioAttributes(audioAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .build()

            am.requestAudioFocus(focusRequest)

            // Let Spotify / Pocket Casts / YouTube finish fading into pause or duck
            if (wasMusicActive) {
                try {
                    Thread.sleep(if (shouldDuckActiveMedia) 140L else 220L)
                } catch (_: InterruptedException) {}
            }

            val maxVolume = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetVolume = (masterVolume.coerceIn(0.05f, 1.0f) * maxVolume)
                .roundToInt()
                .coerceIn(1, maxVolume)

            val shouldShiftVolume = !shouldDuckActiveMedia

            try {
                if (shouldShiftVolume) {
                    // Shift Media volume silently (flag 0 = no on-screen popup)
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
                }
                playPcmBlocking(
                    audioAttributes = audioAttributes,
                    sound = sound,
                    decaySeconds = decaySeconds,
                    softAttack = softAttack,
                    doubleChime = doubleChime,
                    gainScale = if (shouldDuckActiveMedia) 0.72 else 0.60
                )
            } finally {
                if (shouldShiftVolume) {
                    // Always restore exact prior Media volume BEFORE resuming paused music
                    try {
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, originalVolume, 0)
                    } catch (_: Exception) {}
                }

                if (wasMusicActive) {
                    try {
                        Thread.sleep(120L)
                    } catch (_: InterruptedException) {}
                }

                try {
                    am.abandonAudioFocusRequest(focusRequest)
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Synthesizes a subtle, non-intrusive audio cue for the Ensō 2:1 Breath Pacer:
     * - Inhale: soft higher harmonic shimmer (528 Hz + 792 Hz)
     * - Exhale: warm lower resonant singing-bowl tone (174 Hz + gentle beating)
     */
    fun playBreathPhaseCue(
        context: Context,
        isInhale: Boolean,
        masterVolume: Float,
        phaseDurationSec: Int
    ) {
        stopBreathCue()

        synchronized(breathLock) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val mode = am.mode
            if (mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION ||
                mode == AudioManager.MODE_RINGTONE
            ) {
                return
            }

            val totalSec = if (isInhale) {
                min(phaseDurationSec * 0.78, 2.6)
            } else {
                min(phaseDurationSec * 0.80, 5.2)
            }
            val numSamples = (totalSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
            val buffer = DoubleArray(numSamples)

            val partials = if (isInhale) {
                listOf(
                    Partial(528.0, 0.0, 0.34, totalSec * 0.92, 0.32),
                    Partial(792.0, 0.04, 0.16, totalSec * 0.78, 0.36),
                    Partial(1056.0, 0.08, 0.05, totalSec * 0.55, 0.30)
                )
            } else {
                listOf(
                    Partial(174.0, 0.0, 0.48, totalSec * 0.95, 0.28),
                    Partial(175.15, 0.0, 0.36, totalSec * 0.92, 0.30),
                    Partial(348.0, 0.02, 0.14, totalSec * 0.65, 0.25),
                    Partial(522.0, 0.04, 0.04, totalSec * 0.40, 0.22)
                )
            }

            for (p in partials) {
                val startSample = (p.delaySec * SAMPLE_RATE).toInt()
                val endSample = min(numSamples, startSample + (p.decaySec * SAMPLE_RATE).toInt())
                val attSamples = (p.attackSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
                val tau = (p.decaySec / 4.8).coerceAtLeast(0.15)
                val omega = 2.0 * PI * p.freq / SAMPLE_RATE

                for (i in startSample until endSample) {
                    val localIdx = i - startSample
                    val t = localIdx.toDouble() / SAMPLE_RATE
                    val env = if (localIdx < attSamples) {
                        localIdx.toDouble() / attSamples
                    } else {
                        exp(-(t - p.attackSec) / tau)
                    }
                    buffer[i] += sin(omega * localIdx) * env * p.amp
                }
            }

            val cutoffHz = if (isInhale) 2200.0 else 1350.0
            val rc = 1.0 / (2.0 * PI * cutoffHz)
            val dt = 1.0 / SAMPLE_RATE
            val alpha = dt / (rc + dt)
            var prev = 0.0
            val gain = (0.38 * masterVolume.coerceIn(0.25f, 1.0f)).coerceIn(0.14, 0.42)
            val pcm = ShortArray(numSamples)

            // Smooth 40ms tail fade-out to prevent any click
            val fadeSamples = min(numSamples, (0.04 * SAMPLE_RATE).toInt())
            for (i in 0 until numSamples) {
                val filtered = prev + alpha * (buffer[i] - prev)
                prev = filtered
                val tailFade = if (i >= numSamples - fadeSamples) {
                    (numSamples - i).toDouble() / fadeSamples
                } else {
                    1.0
                }
                val scaled = (filtered * gain * tailFade).coerceIn(-0.95, 0.95)
                pcm[i] = (scaled * Short.MAX_VALUE).toInt().toShort()
            }

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val track = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()

            activeBreathTrack.set(track)

            val originalVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val maxVolume = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val shiftedFromMute = originalVolume == 0 && !am.isMusicActive
            val targetVol = (masterVolume.coerceIn(0.15f, 1.0f) * maxVolume * 0.7f)
                .roundToInt()
                .coerceIn(1, maxVolume)

            try {
                if (shiftedFromMute) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                }
                track.write(pcm, 0, pcm.size)
                track.play()
                val sleepMs = (totalSec * 1000).toLong()
                var elapsed = 0L
                while (elapsed < sleepMs && activeBreathTrack.get() === track) {
                    val step = min(80L, sleepMs - elapsed)
                    Thread.sleep(step)
                    elapsed += step
                }
            } catch (_: Exception) {
                // Stopped early or interrupted
            } finally {
                activeBreathTrack.compareAndSet(track, null)
                try {
                    track.stop()
                } catch (_: Exception) {}
                try {
                    track.release()
                } catch (_: Exception) {}
                if (shiftedFromMute) {
                    try {
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, originalVolume, 0)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun stopBreathCue() {
        val existing = activeBreathTrack.getAndSet(null)
        if (existing != null) {
            try {
                existing.stop()
            } catch (_: Exception) {}
        }
    }

    private fun playPcmBlocking(
        audioAttributes: AudioAttributes,
        sound: ChimeSound,
        decaySeconds: Float,
        softAttack: Boolean,
        doubleChime: Boolean,
        gainScale: Double = 0.60
    ) {
        val decay = decaySeconds.toDouble().coerceIn(2.5, 11.0)
        val attack = if (softAttack) 0.075 else 0.012
        val totalSec = (if (doubleChime) decay + 3.2 else decay + 1.2).coerceAtMost(14.0)
        val numSamples = (totalSec * SAMPLE_RATE).toInt()
        val buffer = DoubleArray(numSamples)

        fun addStrike(offsetSec: Double, scale: Double) {
            val partials = buildPartials(sound, decay, attack)
            for (p in partials) {
                val startSample = ((offsetSec + p.delaySec) * SAMPLE_RATE).toInt()
                val endSample = min(numSamples, startSample + ((p.decaySec + 0.3) * SAMPLE_RATE).toInt())
                val attSamples = (p.attackSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
                val tau = p.decaySec / 6.2
                val omega = 2.0 * PI * p.freq / SAMPLE_RATE

                for (i in startSample until endSample) {
                    val localIdx = i - startSample
                    val t = localIdx.toDouble() / SAMPLE_RATE
                    val env = if (localIdx < attSamples) {
                        localIdx.toDouble() / attSamples
                    } else {
                        exp(-(t - p.attackSec) / tau)
                    }
                    buffer[i] += sin(omega * localIdx) * env * p.amp * scale
                }
            }
        }

        addStrike(0.0, 1.0)
        if (doubleChime) {
            addStrike(2.5, 0.58)
        }

        // Gentle one-pole lowpass warmth filter so harmonics stay silky
        val cutoffHz = when (sound) {
            ChimeSound.TINGSHA -> 4200.0
            ChimeSound.CRYSTAL -> 3100.0
            else -> 2400.0
        }
        val rc = 1.0 / (2.0 * PI * cutoffHz)
        val dt = 1.0 / SAMPLE_RATE
        val alpha = dt / (rc + dt)
        var prev = 0.0
        val pcm = ShortArray(numSamples)

        for (i in 0 until numSamples) {
            val filtered = prev + alpha * (buffer[i] - prev)
            prev = filtered
            val scaled = (filtered * gainScale).coerceIn(-0.98, 0.98)
            pcm[i] = (scaled * Short.MAX_VALUE).toInt().toShort()
        }

        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(audioAttributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((totalSec * 1000).toLong())
        } catch (_: InterruptedException) {
            // Stop gracefully if interrupted
        } finally {
            try {
                track.stop()
            } catch (_: Exception) {}
            track.release()
        }
    }

    private fun buildPartials(sound: ChimeSound, decay: Double, attack: Double): List<Partial> {
        return when (sound) {
            ChimeSound.TIBETAN -> {
                val f0 = 196.0
                listOf(
                    Partial(f0, 0.0, 0.52, decay, attack),
                    Partial(f0 + 1.15, 0.0, 0.44, decay * 0.96, attack),
                    Partial(f0 * 2.756, 0.0, 0.22, decay * 0.68, attack),
                    Partial(f0 * 2.756 + 1.8, 0.0, 0.15, decay * 0.62, attack),
                    Partial(f0 * 5.404, 0.0, 0.06, decay * 0.35, attack)
                )
            }
            ChimeSound.KOSHI -> {
                val notes = listOf(
                    Triple(392.00, 0.00, 0.30),
                    Triple(523.25, 0.19, 0.28),
                    Triple(659.25, 0.40, 0.24),
                    Triple(698.46, 0.64, 0.18),
                    Triple(783.99, 0.88, 0.22)
                )
                notes.flatMap { (freq, delay, amp) ->
                    listOf(
                        Partial(freq, delay, amp, decay * 0.82, attack * 0.65),
                        Partial(freq * 2.0, delay, amp * 0.18, decay * 0.35, attack * 0.5),
                        Partial(freq * 0.5, delay, amp * 0.14, decay * 0.65, attack)
                    )
                }
            }
            ChimeSound.HARP -> {
                val notes = listOf(
                    Triple(293.66, 0.00, 0.34),
                    Triple(440.00, 0.14, 0.28),
                    Triple(659.25, 0.29, 0.22),
                    Triple(739.99, 0.45, 0.19)
                )
                notes.flatMap { (freq, delay, amp) ->
                    listOf(
                        Partial(freq, delay, amp * 0.85, decay * 0.92, attack * 0.5),
                        Partial(freq * 2.0, delay, amp * 0.14, decay * 0.32, attack * 0.4),
                        Partial(freq * 3.0, delay, amp * 0.05, decay * 0.18, attack * 0.35)
                    )
                }
            }
            ChimeSound.KALIMBA -> {
                val notes = listOf(
                    Triple(523.25, 0.00, 0.36),
                    Triple(392.00, 0.22, 0.34),
                    Triple(659.25, 0.46, 0.24)
                )
                notes.flatMap { (freq, delay, amp) ->
                    listOf(
                        Partial(freq, delay, amp, decay * 0.70, attack * 0.35),
                        Partial(freq * 2.0, delay, amp * 0.15, decay * 0.22, attack * 0.25),
                        Partial(freq * 0.5, delay, amp * 0.20, decay * 0.55, attack * 0.6)
                    )
                }
            }
            ChimeSound.TEMPLE -> {
                val f0 = 136.1
                listOf(
                    Partial(f0, 0.0, 0.62, decay * 1.15, attack * 1.3),
                    Partial(f0 + 0.75, 0.0, 0.48, decay * 1.10, attack * 1.3),
                    Partial(f0 * 2.0, 0.0, 0.22, decay * 0.75, attack * 1.1),
                    Partial(f0 * 3.01, 0.0, 0.10, decay * 0.48, attack),
                    Partial(f0 * 4.18, 0.0, 0.04, decay * 0.25, attack)
                )
            }
            ChimeSound.CRYSTAL -> {
                val f0 = 396.0
                listOf(
                    Partial(f0, 0.0, 0.46, decay, attack * 1.5),
                    Partial(f0 + 1.6, 0.0, 0.42, decay * 0.98, attack * 1.5),
                    Partial(f0 * 2.0, 0.0, 0.11, decay * 0.60, attack * 1.2),
                    Partial(f0 * 3.0, 0.0, 0.035, decay * 0.35, attack)
                )
            }
            ChimeSound.TINGSHA -> {
                val f0 = 1174.66
                listOf(
                    Partial(f0, 0.0, 0.26, decay * 0.90, attack * 0.45),
                    Partial(f0 + 3.2, 0.0, 0.24, decay * 0.88, attack * 0.45),
                    Partial(f0 * 1.5, 0.0, 0.10, decay * 0.55, attack * 0.4),
                    Partial(f0 * 2.01, 0.0, 0.05, decay * 0.35, attack * 0.35),
                    Partial(f0 * 0.5, 0.0, 0.12, decay * 0.75, attack * 0.5)
                )
            }
            ChimeSound.BAMBOO -> {
                val notes = listOf(
                    Triple(293.66, 0.00, 0.36),
                    Triple(440.00, 0.28, 0.30),
                    Triple(587.33, 0.58, 0.24)
                )
                notes.flatMap { (freq, delay, amp) ->
                    listOf(
                        Partial(freq, delay, amp, decay * 0.72, attack * 0.7),
                        Partial(freq * 2.0, delay, amp * 0.20, decay * 0.30, attack * 0.5)
                    )
                }
            }
        }
    }
}
