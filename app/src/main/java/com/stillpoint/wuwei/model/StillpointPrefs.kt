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

data class QuietBlock(
    val id: String,
    val label: String,
    val startMin: Int,
    val endMin: Int,
    val enabled: Boolean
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
    val nextChimeAtMillis: Long = 0L
)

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
            nextChimeAtMillis = sp.getLong("next_chime_at", 0L)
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
}
