package com.stillpoint.wuwei.audio

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import com.stillpoint.wuwei.model.StillpointConfig
import com.stillpoint.wuwei.model.WatchHapticPreset
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Sends exact vibration waveforms + amplitude fade envelopes directly to the
 * Oasis 無為 Wear OS companion app installed on the Galaxy Watch 6.
 */
object WearHapticSender {
    private const val PATH_HAPTIC = "/oasis/haptic"

    sealed class SendResult {
        data class Sent(val deviceCount: Int, val deviceName: String) : SendResult()
        data class NoWatchConnected(val reason: String) : SendResult()
    }

    /**
     * Generates a matching amplitude envelope [0..255] for a timing array
     * so Gong & Ripples genuinely fades on the watch's linear resonant motor.
     */
    fun buildAmplitudes(preset: WatchHapticPreset, timings: LongArray): IntArray {
        val amps = IntArray(timings.size)
        val burstCount = timings.size / 2
        if (burstCount <= 0) return amps

        when (preset) {
            WatchHapticPreset.GONG_RIPPLES -> {
                val fixed = intArrayOf(255, 195, 145, 100, 65)
                for (b in 0 until burstCount) {
                    val idx = b * 2 + 1
                    if (idx < amps.size) {
                        amps[idx] = fixed.getOrElse(b) { 60 }
                    }
                }
            }
            WatchHapticPreset.DOUBLE_TEMPLE -> {
                for (b in 0 until burstCount) {
                    val idx = b * 2 + 1
                    if (idx < amps.size) amps[idx] = if (b == 0) 255 else 210
                }
            }
            WatchHapticPreset.THREE_KNOCKS -> {
                for (b in 0 until burstCount) {
                    val idx = b * 2 + 1
                    if (idx < amps.size) amps[idx] = 225
                }
            }
            WatchHapticPreset.HEARTBEAT -> {
                val fixed = intArrayOf(240, 145, 220, 130)
                for (b in 0 until burstCount) {
                    val idx = b * 2 + 1
                    if (idx < amps.size) amps[idx] = fixed.getOrElse(b) { 180 }
                }
            }
            WatchHapticPreset.CUSTOM -> {
                // Scale intensity proportionally to how long the user held each tap
                val maxHold = timings.filterIndexed { i, _ -> i % 2 == 1 }.maxOrNull()?.coerceAtLeast(100L) ?: 250L
                for (b in 0 until burstCount) {
                    val idx = b * 2 + 1
                    if (idx < amps.size) {
                        val frac = (timings[idx].toFloat() / maxHold.toFloat()).coerceIn(0.35f, 1.0f)
                        amps[idx] = (100 + 155 * frac).roundToInt().coerceIn(80, 255)
                    }
                }
            }
        }
        return amps
    }

    /**
     * Blocking call — always invoke from a background thread.
     */
    fun sendPulse(
        context: Context,
        config: StillpointConfig,
        promptText: String? = null
    ): SendResult {
        return try {
            val nodes = Tasks.await(
                Wearable.getNodeClient(context).connectedNodes,
                4,
                TimeUnit.SECONDS
            )
            if (nodes.isNullOrEmpty()) {
                return SendResult.NoWatchConnected("No connected Wear OS watch found")
            }

            val timings = config.activeWatchPattern()
            val amplitudes = buildAmplitudes(config.watchHapticPreset, timings)
            val safePrompt = (promptText ?: "").replace("|", " ").trim()
            val payload = buildString {
                append(config.watchHapticPreset.title)
                append('|')
                append(timings.joinToString(","))
                append('|')
                append(amplitudes.joinToString(","))
                append('|')
                append(safePrompt)
            }.toByteArray(Charsets.UTF_8)

            var sentCount = 0
            var lastName = ""
            for (node in nodes) {
                Tasks.await(
                    Wearable.getMessageClient(context).sendMessage(node.id, PATH_HAPTIC, payload),
                    4,
                    TimeUnit.SECONDS
                )
                sentCount++
                lastName = node.displayName
            }

            if (sentCount > 0) {
                SendResult.Sent(sentCount, lastName)
            } else {
                SendResult.NoWatchConnected("Watch did not accept the message")
            }
        } catch (e: Exception) {
            SendResult.NoWatchConnected(e.localizedMessage ?: "Wear Data Layer unavailable")
        }
    }
}
