package com.stillpoint.wuwei.model

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

enum class ChimeSound(val id: String, val title: String, val subtitle: String, val badge: String) {
    KOSHI("koshi", "Koshi Wind Chime", "Gentle five-note cascade with warm woody resonance", "Pleasant"),
    TIBETAN("tibetan", "Tibetan Singing Bowl", "Warm bronze fundamental with gentle shimmer", "Grounded"),
    HARP("harp", "Warm Harp Harmonic", "Soft plucked pentatonic chord with velvet tail", "Soothing"),
    KALIMBA("kalimba", "Velvet Kalimba Bell", "Sweet wooden thumb-piano chime with octave glow", "Sweet"),
    TEMPLE("temple", "Temple Bell (Bonshō)", "Deep resonant low bell with slow mallet bloom", "Deep"),
    CRYSTAL("crystal", "Crystal Bowl", "Luminous quartz tone with meditative beating", "Pure"),
    TINGSHA("tingsha", "Tingsha Cymbals", "Delicate Himalayan chime pair, warm-filtered", "Crisp"),
    BAMBOO("bamboo", "Soft Zen Chimes", "Airy three-note pentatonic cascade", "Airy");

    companion object {
        fun fromId(id: String?): ChimeSound = entries.firstOrNull { it.id == id } ?: KOSHI
    }
}

enum class RandomMode(val id: String, val title: String, val badge: String, val desc: String) {
    STEADY("steady", "Gentle Drift", "±10%", "Almost hourly with a light organic shift"),
    NATURAL("natural", "Natural Window", "±25%", "45–75 min around an hourly setting"),
    ORGANIC("organic", "Wide Organic", "±45%", "Spacious & unpredictable (33–87 min)"),
    POISSON("poisson", "True Random", "Poisson", "Memoryless random spacing (12m min gap)");

    companion object {
        fun fromId(id: String?): RandomMode = entries.firstOrNull { it.id == id } ?: NATURAL
    }
}

enum class WatchHapticPreset(
    val id: String,
    val title: String,
    val desc: String,
    val pattern: LongArray
) {
    GONG_RIPPLES(
        id = "gong_ripples",
        title = "Gong & Ripples",
        desc = "Big burst, then 4 spaced fading bursts",
        pattern = longArrayOf(0L, 260L, 260L, 140L, 260L, 90L, 240L, 60L, 220L, 45L)
    ),
    DOUBLE_TEMPLE(
        id = "double_temple",
        title = "Double Temple",
        desc = "Two clear, unhurried resonant strikes",
        pattern = longArrayOf(0L, 240L, 300L, 240L)
    ),
    THREE_KNOCKS(
        id = "three_knocks",
        title = "Three Slow Knocks",
        desc = "Evenly spaced mindful doorbell knocks",
        pattern = longArrayOf(0L, 160L, 320L, 160L, 320L, 160L)
    ),
    HEARTBEAT(
        id = "heartbeat",
        title = "Quiet Cadence",
        desc = "Double-beat pulse, pause, double-beat",
        pattern = longArrayOf(0L, 180L, 180L, 90L, 420L, 180L, 180L, 90L)
    ),
    CUSTOM(
        id = "custom",
        title = "Custom Tap Pattern",
        desc = "Your own rhythm recorded by tapping",
        pattern = longArrayOf(0L, 220L, 240L, 120L, 240L, 70L)
    );

    companion object {
        fun fromId(id: String?): WatchHapticPreset =
            entries.firstOrNull { it.id == id } ?: GONG_RIPPLES
    }
}

data class QuietBlock(
    val id: String,
    val label: String,
    val startMin: Int,
    val endMin: Int,
    val enabled: Boolean
)

data class ThresholdDoorway(
    val id: String,
    val title: String,
    val subtitle: String,
    val cue: String,
    val defaultSeconds: Int
)

val DEFAULT_THRESHOLD_DOORWAYS = listOf(
    ThresholdDoorway(
        id = "difficult_conv",
        title = "Difficult Conversation",
        subtitle = "Center & blend",
        cue = "Drop into your hara. Blend with the energy rather than colliding.",
        defaultSeconds = 25
    ),
    ThresholdDoorway(
        id = "transition_off_work",
        title = "Transition Off Work",
        subtitle = "Set down the armor",
        cue = "Refuse the phantom commute. Arrive fully in the room you are in.",
        defaultSeconds = 30
    ),
    ThresholdDoorway(
        id = "before_speaking",
        title = "Before Speaking",
        subtitle = "Unhurried presence",
        cue = "Settle your posture. Pause one full exhale after every period.",
        defaultSeconds = 20
    ),
    ThresholdDoorway(
        id = "discharge_tension",
        title = "Shake Off Tension",
        subtitle = "Complete the cycle",
        cue = "Drop your shoulders, soften your jaw, and let the long exhale clear the room.",
        defaultSeconds = 25
    )
)

val DEFAULT_PERSONAL_PROMPTS = listOf(
    "Drop into your hara.",
    "Soften into panoramic gaze.",
    "Refuse emotional contagion.",
    "Pause one exhale after the period.",
    "Exhale twice as long as you inhale.",
    "Move within a world of motion.",
    "Confidence is somatic—settle the breath.",
    "Release the narrative of stress.",
    "Observe rumination without wrestling it.",
    "Refuse the phantom commute."
)

data class StillpointConfig(
    val enabled: Boolean = true,
    val darkMode: Boolean = false,
    val sound: ChimeSound = ChimeSound.KOSHI,
    val volume: Float = 0.75f,
    val decaySeconds: Float = 6.5f,
    val softAttack: Boolean = true,
    val doubleChime: Boolean = false,
    val breathCue: Boolean = true,
    val hideNextTime: Boolean = false,
    val avgIntervalMin: Int = 60,
    val randomMode: RandomMode = RandomMode.NATURAL,
    val startMin: Int = 8 * 60,   // 08:00
    val endMin: Int = 20 * 60,    // 20:00
    val activeDays: Set<Int> = setOf(
        Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY,
        Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY, Calendar.SATURDAY
    ),
    val quietBlocks: List<QuietBlock> = listOf(
        QuietBlock("qb1", "Midday Quiet", 12 * 60, 13 * 60, false)
    ),
    val respectDnd: Boolean = true,
    val pausedUntilMillis: Long = 0L,
    val nextChimeAtMillis: Long = 0L,
    // Core expanded features
    val hapticOnlyMode: Boolean = false,
    val duckingSounds: Set<String> = emptySet(),
    val promptCardsEnabled: Boolean = true,
    val personalPrompts: List<String> = DEFAULT_PERSONAL_PROMPTS,
    val lastPromptIndex: Int = -1,
    val breathInhaleSec: Int = 4,
    val breathPacerAudio: Boolean = true,
    val autoOpenPacer: Boolean = false,
    val thresholdDurationSec: Int = 25,
    // Galaxy Watch 6 haptic customization
    val watchHapticEnabled: Boolean = true,
    val watchHapticPreset: WatchHapticPreset = WatchHapticPreset.GONG_RIPPLES,
    val customWatchPattern: List<Long> = WatchHapticPreset.CUSTOM.pattern.toList(),
    val watchChannelVersion: Int = 2,
    // Live Google Sheets prompt sync
    val promptSheetUrl: String = "",
    val autoSyncSheet: Boolean = true,
    val lastSheetSyncMillis: Long = 0L,
    val lastSheetSyncStatus: String = ""
) {
    fun isDuckingEnabled(chime: ChimeSound = sound): Boolean = duckingSounds.contains(chime.id)

    fun activeWatchPattern(): LongArray {
        val raw = if (watchHapticPreset == WatchHapticPreset.CUSTOM) {
            customWatchPattern.toLongArray()
        } else {
            watchHapticPreset.pattern
        }
        return if (raw.size >= 2) raw else WatchHapticPreset.GONG_RIPPLES.pattern
    }

    fun nextPromptAndIndex(): Pair<String, Int> {
        val deck = personalPrompts.filter { it.isNotBlank() }.ifEmpty { DEFAULT_PERSONAL_PROMPTS }
        val nextIdx = (lastPromptIndex + 1).mod(deck.size)
        return deck[nextIdx] to nextIdx
    }
}

object StillpointPrefs {
    private const val PREFS_NAME = "stillpoint_wuwei_prefs"

    fun load(context: Context): StillpointConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val daysStr = sp.getString("active_days", "1,2,3,4,5,6,7") ?: "1,2,3,4,5,6,7"
        val days = daysStr.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()

        val quietJson = sp.getString("quiet_blocks", null)
        val quietBlocks = if (quietJson != null) {
            parseQuietBlocks(quietJson)
        } else {
            StillpointConfig().quietBlocks
        }

        val duckingStr = sp.getString("ducking_sounds", "") ?: ""
        val duckingSounds = duckingStr.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val promptsJson = sp.getString("personal_prompts", null)
        val personalPrompts = if (promptsJson != null) {
            parseStringList(promptsJson).ifEmpty { DEFAULT_PERSONAL_PROMPTS }
        } else {
            DEFAULT_PERSONAL_PROMPTS
        }

        val customPatternStr = sp.getString("custom_watch_pattern", null)
        val customWatchPattern = if (!customPatternStr.isNullOrBlank()) {
            customPatternStr.split(",")
                .mapNotNull { it.trim().toLongOrNull()?.coerceIn(0L, 2000L) }
                .takeIf { it.size >= 2 }
                ?: WatchHapticPreset.CUSTOM.pattern.toList()
        } else {
            WatchHapticPreset.CUSTOM.pattern.toList()
        }

        return StillpointConfig(
            enabled = sp.getBoolean("enabled", true),
            darkMode = sp.getBoolean("dark_mode", false),
            sound = ChimeSound.fromId(sp.getString("sound_id", ChimeSound.KOSHI.id)),
            volume = sp.getFloat("volume", 0.75f).coerceIn(0.1f, 1.0f),
            decaySeconds = sp.getFloat("decay_sec", 6.5f).coerceIn(2.5f, 11.0f),
            softAttack = sp.getBoolean("soft_attack", true),
            doubleChime = sp.getBoolean("double_chime", false),
            breathCue = sp.getBoolean("breath_cue", true),
            hideNextTime = sp.getBoolean("hide_next_time", false),
            avgIntervalMin = sp.getInt("avg_interval_min", 60).coerceIn(15, 120),
            randomMode = RandomMode.fromId(sp.getString("random_mode", RandomMode.NATURAL.id)),
            startMin = sp.getInt("start_min", 8 * 60),
            endMin = sp.getInt("end_min", 20 * 60),
            activeDays = days,
            quietBlocks = quietBlocks,
            respectDnd = sp.getBoolean("respect_dnd", true),
            pausedUntilMillis = sp.getLong("paused_until", 0L),
            nextChimeAtMillis = sp.getLong("next_chime_at", 0L),
            hapticOnlyMode = sp.getBoolean("haptic_only_mode", false),
            duckingSounds = duckingSounds,
            promptCardsEnabled = sp.getBoolean("prompt_cards_enabled", true),
            personalPrompts = personalPrompts,
            lastPromptIndex = sp.getInt("last_prompt_index", -1),
            breathInhaleSec = sp.getInt("breath_inhale_sec", 4).coerceIn(3, 6),
            breathPacerAudio = sp.getBoolean("breath_pacer_audio", true),
            autoOpenPacer = sp.getBoolean("auto_open_pacer", false),
            thresholdDurationSec = sp.getInt("threshold_duration_sec", 25).coerceIn(20, 30),
            watchHapticEnabled = sp.getBoolean("watch_haptic_enabled", true),
            watchHapticPreset = WatchHapticPreset.fromId(
                sp.getString("watch_haptic_preset", WatchHapticPreset.GONG_RIPPLES.id)
            ),
            customWatchPattern = customWatchPattern,
            watchChannelVersion = sp.getInt("watch_channel_version", 2).coerceAtLeast(2),
            promptSheetUrl = sp.getString("prompt_sheet_url", "") ?: "",
            autoSyncSheet = sp.getBoolean("auto_sync_sheet", true),
            lastSheetSyncMillis = sp.getLong("last_sheet_sync_millis", 0L),
            lastSheetSyncStatus = sp.getString("last_sheet_sync_status", "") ?: ""
        )
    }

    fun save(context: Context, config: StillpointConfig) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit()
            .putBoolean("enabled", config.enabled)
            .putBoolean("dark_mode", config.darkMode)
            .putString("sound_id", config.sound.id)
            .putFloat("volume", config.volume)
            .putFloat("decay_sec", config.decaySeconds)
            .putBoolean("soft_attack", config.softAttack)
            .putBoolean("double_chime", config.doubleChime)
            .putBoolean("breath_cue", config.breathCue)
            .putBoolean("hide_next_time", config.hideNextTime)
            .putInt("avg_interval_min", config.avgIntervalMin)
            .putString("random_mode", config.randomMode.id)
            .putInt("start_min", config.startMin)
            .putInt("end_min", config.endMin)
            .putString("active_days", config.activeDays.sorted().joinToString(","))
            .putString("quiet_blocks", serializeQuietBlocks(config.quietBlocks))
            .putBoolean("respect_dnd", config.respectDnd)
            .putLong("paused_until", config.pausedUntilMillis)
            .putLong("next_chime_at", config.nextChimeAtMillis)
            .putBoolean("haptic_only_mode", config.hapticOnlyMode)
            .putString("ducking_sounds", config.duckingSounds.sorted().joinToString(","))
            .putBoolean("prompt_cards_enabled", config.promptCardsEnabled)
            .putString("personal_prompts", serializeStringList(config.personalPrompts))
            .putInt("last_prompt_index", config.lastPromptIndex)
            .putInt("breath_inhale_sec", config.breathInhaleSec)
            .putBoolean("breath_pacer_audio", config.breathPacerAudio)
            .putBoolean("auto_open_pacer", config.autoOpenPacer)
            .putInt("threshold_duration_sec", config.thresholdDurationSec)
            .putBoolean("watch_haptic_enabled", config.watchHapticEnabled)
            .putString("watch_haptic_preset", config.watchHapticPreset.id)
            .putString("custom_watch_pattern", config.customWatchPattern.joinToString(","))
            .putInt("watch_channel_version", config.watchChannelVersion)
            .putString("prompt_sheet_url", config.promptSheetUrl)
            .putBoolean("auto_sync_sheet", config.autoSyncSheet)
            .putLong("last_sheet_sync_millis", config.lastSheetSyncMillis)
            .putString("last_sheet_sync_status", config.lastSheetSyncStatus)
            .apply()
    }

    private fun serializeQuietBlocks(blocks: List<QuietBlock>): String {
        val arr = JSONArray()
        blocks.forEach { qb ->
            val obj = JSONObject()
            obj.put("id", qb.id)
            obj.put("label", qb.label)
            obj.put("startMin", qb.startMin)
            obj.put("endMin", qb.endMin)
            obj.put("enabled", qb.enabled)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseQuietBlocks(raw: String): List<QuietBlock> {
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                QuietBlock(
                    id = o.optString("id", "qb_$i"),
                    label = o.optString("label", "Quiet Block"),
                    startMin = o.optInt("startMin", 12 * 60),
                    endMin = o.optInt("endMin", 13 * 60),
                    enabled = o.optBoolean("enabled", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun parseStringList(raw: String): List<String> {
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optString(i, "").trim().takeIf { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
