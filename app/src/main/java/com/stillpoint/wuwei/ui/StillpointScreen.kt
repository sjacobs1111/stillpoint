@file:OptIn(ExperimentalMaterial3Api::class)

package com.stillpoint.wuwei.ui

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stillpoint.wuwei.audio.ChimeSynthesizer
import com.stillpoint.wuwei.model.ChimeSound
import com.stillpoint.wuwei.model.QuietBlock
import com.stillpoint.wuwei.model.RandomMode
import com.stillpoint.wuwei.model.StillpointConfig
import com.stillpoint.wuwei.schedule.ChimeScheduler
import com.stillpoint.wuwei.ui.components.EnsoChimeButton
import com.stillpoint.wuwei.ui.components.HankoSeal
import com.stillpoint.wuwei.ui.components.YinYangIcon
import com.stillpoint.wuwei.ui.theme.ZenColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.roundToInt

@Composable
fun StillpointScreen(
    config: StillpointConfig,
    onUpdateConfig: (StillpointConfig, Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var chimePulse by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val dark = config.darkMode
    val sageColor = if (dark) ZenColors.SageDark else ZenColors.Sage
    val cinnabarColor = if (dark) ZenColors.CinnabarDark else ZenColors.Cinnabar
    val bronzeColor = if (dark) ZenColors.BronzeDark else ZenColors.Bronze

    fun playPreview(sound: ChimeSound = config.sound) {
        chimePulse++
        thread(name = "PreviewChime") {
            ChimeSynthesizer.playWithMasterVolume(
                context = context,
                sound = sound,
                masterVolume = config.volume,
                decaySeconds = config.decaySeconds,
                softAttack = config.softAttack,
                doubleChime = config.doubleChime,
                respectCalls = false
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    YinYangIcon(size = 34.dp, darkMode = dark)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Oasis 無為", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            HankoSeal(darkMode = dark)
                        }
                        Text(
                            "Effortless Presence · Random Chime",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalIconButton(
                    onClick = { onUpdateConfig(config.copy(darkMode = !config.darkMode), false) }
                ) {
                    Icon(
                        imageVector = if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Toggle Dark Mode"
                    )
                }
            }

            // Exact Alarm Permission Notice on Android 12+
            if (!ChimeScheduler.canScheduleExact(context)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, cinnabarColor.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Exact Alarms", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                "Allows chimes to wake reliably while your screen is locked.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }
                        }) {
                            Text("Allow", color = cinnabarColor, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Main Ensō Hub Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(26.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isPaused = config.pausedUntilMillis > System.currentTimeMillis()
                        Column {
                            Text(
                                text = when {
                                    !config.enabled -> "Resting (Off)"
                                    isPaused -> "Temporarily Paused"
                                    else -> "Active & Listening"
                                },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = if (isPaused) {
                                    "Resumes at ${formatMillis(config.pausedUntilMillis)}"
                                } else {
                                    "${formatMinutes(config.startMin)} – ${formatMinutes(config.endMin)}"
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.enabled,
                            onCheckedChange = { checked ->
                                onUpdateConfig(config.copy(enabled = checked, pausedUntilMillis = 0L), true)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    EnsoChimeButton(
                        chimePulseKey = chimePulse,
                        darkMode = dark,
                        onTap = { playPreview() }
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "NEXT CHIME",
                            fontSize = 11.sp,
                            letterSpacing = 1.2.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (config.hideNextTime) "Show Time" else "Hide Time",
                            fontSize = 11.sp,
                            color = bronzeColor,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onUpdateConfig(config.copy(hideNextTime = !config.hideNextTime), false) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Text(
                        text = when {
                            !config.enabled -> "Off"
                            config.hideNextTime -> "Surprise Mode"
                            config.nextChimeAtMillis > 0L -> formatMillis(config.nextChimeAtMillis)
                            else -> "No Active Days"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 2.dp)
                    )

                    statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 12.sp,
                            color = sageColor,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Quick Pause Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val until = System.currentTimeMillis() + 30 * 60_000L
                                onUpdateConfig(config.copy(enabled = true, pausedUntilMillis = until), true)
                                statusMessage = "Paused for 30 minutes"
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) { Text("Pause 30m", fontSize = 11.sp, maxLines = 1) }

                        OutlinedButton(
                            onClick = {
                                val until = System.currentTimeMillis() + 60 * 60_000L
                                onUpdateConfig(config.copy(enabled = true, pausedUntilMillis = until), true)
                                statusMessage = "Paused for 1 hour"
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) { Text("Pause 1h", fontSize = 11.sp, maxLines = 1) }

                        OutlinedButton(
                            onClick = {
                                val cal = Calendar.getInstance().apply {
                                    add(Calendar.DAY_OF_YEAR, 1)
                                    set(Calendar.HOUR_OF_DAY, config.startMin / 60)
                                    set(Calendar.MINUTE, config.startMin % 60)
                                    set(Calendar.SECOND, 0)
                                }
                                onUpdateConfig(config.copy(enabled = true, pausedUntilMillis = cal.timeInMillis), true)
                                statusMessage = "Silenced until tomorrow"
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) { Text("Tomorrow", fontSize = 11.sp, maxLines = 1) }
                    }

                    if (config.pausedUntilMillis > System.currentTimeMillis()) {
                        TextButton(onClick = {
                            onUpdateConfig(config.copy(pausedUntilMillis = 0L), true)
                            statusMessage = "Resumed active schedule"
                        }) {
                            Text("Resume Now", color = cinnabarColor, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Test 5s Alarm & Re-roll Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                ChimeScheduler.scheduleQuickTest(context, 5)
                                statusMessage = "Background alarm set — lock screen to test (5s)!"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test Alarm (5s)", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                onUpdateConfig(config.copy(pausedUntilMillis = 0L), true)
                                statusMessage = "Re-rolled next random chime"
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Re-roll", fontSize = 12.sp)
                        }
                    }
                }
            }

            // Always-Visible Active Listen Schedule Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Active Listen Schedule", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimePickerBox(
                            label = "LISTEN FROM",
                            minutes = config.startMin,
                            modifier = Modifier.weight(1f)
                        ) { picked ->
                            onUpdateConfig(config.copy(startMin = picked), true)
                        }
                        TimePickerBox(
                            label = "LISTEN UNTIL",
                            minutes = config.endMin,
                            modifier = Modifier.weight(1f)
                        ) { picked ->
                            onUpdateConfig(config.copy(endMin = picked), true)
                        }
                    }

                    // Quick Presets
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "8a–6p" to (8 * 60 to 18 * 60),
                            "8a–8p" to (8 * 60 to 20 * 60),
                            "Morning" to (7 * 60 to 12 * 60),
                            "Evening" to (17 * 60 to 22 * 60)
                        ).forEach { (lbl, range) ->
                            FilterChip(
                                selected = config.startMin == range.first && config.endMin == range.second,
                                onClick = {
                                    onUpdateConfig(config.copy(startMin = range.first, endMin = range.second), true)
                                },
                                label = { Text(lbl, fontSize = 11.sp) }
                            )
                        }
                    }

                    // 24-Hour Yin/Yang Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        // Clean Canvas 24-hour Yin/Yang timeline
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            if (config.activeDays.isNotEmpty()) {
                                if (config.startMin <= config.endMin) {
                                    val x1 = (config.startMin / 1440f) * w
                                    val x2 = (config.endMin / 1440f) * w
                                    drawRect(
                                        color = sageColor.copy(alpha = 0.35f),
                                        topLeft = androidx.compose.ui.geometry.Offset(x1, 0f),
                                        size = androidx.compose.ui.geometry.Size(x2 - x1, h)
                                    )
                                } else {
                                    val x1 = (config.startMin / 1440f) * w
                                    val x2 = (config.endMin / 1440f) * w
                                    drawRect(
                                        color = sageColor.copy(alpha = 0.35f),
                                        topLeft = androidx.compose.ui.geometry.Offset(x1, 0f),
                                        size = androidx.compose.ui.geometry.Size(w - x1, h)
                                    )
                                    drawRect(
                                        color = sageColor.copy(alpha = 0.35f),
                                        topLeft = androidx.compose.ui.geometry.Offset(0f, 0f),
                                        size = androidx.compose.ui.geometry.Size(x2, h)
                                    )
                                }
                            }
                            config.quietBlocks.filter { it.enabled }.forEach { qb ->
                                if (qb.startMin < qb.endMin) {
                                    val q1 = (qb.startMin / 1440f) * w
                                    val q2 = (qb.endMin / 1440f) * w
                                    drawRect(
                                        color = cinnabarColor.copy(alpha = 0.3f),
                                        topLeft = androidx.compose.ui.geometry.Offset(q1, 0f),
                                        size = androidx.compose.ui.geometry.Size(q2 - q1, h)
                                    )
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("12a", "6a", "12p", "6p", "12a").forEach {
                            Text(it, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Tab Selector
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(16.dp))
            ) {
                listOf("Sound Lab", "Randomness", "Days & Quiet").forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            // Tab Panels
            when (selectedTab) {
                0 -> SoundLabPanel(config, onUpdateConfig, onPreview = { playPreview(it) })
                1 -> RandomnessPanel(config, onUpdateConfig)
                2 -> ScheduleDetailsPanel(config, onUpdateConfig)
            }
        }
    }
}

@Composable
private fun TimePickerBox(
    label: String,
    minutes: Int,
    modifier: Modifier = Modifier,
    onPicked: (Int) -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable {
                TimePickerDialog(
                    context,
                    { _, h, m -> onPicked(h * 60 + m) },
                    minutes / 60,
                    minutes % 60,
                    false
                ).show()
            }
            .padding(12.dp)
    ) {
        Text(label, fontSize = 10.sp, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(formatMinutes(minutes), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun SoundLabPanel(
    config: StillpointConfig,
    onUpdate: (StillpointConfig, Boolean) -> Unit,
    onPreview: (ChimeSound) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("8 Organic Meditation Chimes", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

            ChimeSound.entries.chunked(2).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { sound ->
                        val selected = config.sound == sound
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    onUpdate(config.copy(sound = sound), false)
                                    onPreview(sound)
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(sound.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(sound.badge, fontSize = 10.sp, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Medium)
                                Text(
                                    sound.subtitle,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // Volume
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Master Chime Volume", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("${(config.volume * 100).roundToInt()}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Slider(
                value = config.volume,
                onValueChange = { onUpdate(config.copy(volume = it), false) },
                valueRange = 0.1f..1.0f
            )
            Text(
                "Temporarily shifts phone volume to this level (even if muted), pauses media, chimes, then restores your volume.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Decay
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Resonance Decay", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("${String.format(Locale.US, "%.1f", config.decaySeconds)}s", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Slider(
                value = config.decaySeconds,
                onValueChange = { onUpdate(config.copy(decaySeconds = it), false) },
                valueRange = 2.5f..11.0f
            )

            ToggleRow("Soft Fade-In", "Gentle attack that never startles", config.softAttack) {
                onUpdate(config.copy(softAttack = it), false)
            }
            ToggleRow("Double Chime", "Soft second echo 2.5 seconds later", config.doubleChime) {
                onUpdate(config.copy(doubleChime = it), false)
            }
            ToggleRow("Breath Cue Notification", "Shows a calm Wu Wei exhale reminder", config.breathCue) {
                onUpdate(config.copy(breathCue = it), false)
            }
        }
    }
}

@Composable
private fun RandomnessPanel(
    config: StillpointConfig,
    onUpdate: (StillpointConfig, Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Average Spacing", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("${config.avgIntervalMin} min", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
            }
            Slider(
                value = config.avgIntervalMin.toFloat(),
                onValueChange = { onUpdate(config.copy(avgIntervalMin = (it / 5f).roundToInt() * 5), true) },
                valueRange = 15f..120f
            )

            RandomMode.entries.forEach { mode ->
                val selected = config.randomMode == mode
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        onUpdate(config.copy(randomMode = mode), true)
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = BorderStroke(
                        if (selected) 1.5.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(mode.desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(mode.badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleDetailsPanel(
    config: StillpointConfig,
    onUpdate: (StillpointConfig, Boolean) -> Unit
) {
    val context = LocalContext.current
    val dayPairs = listOf(
        Calendar.SUNDAY to "S",
        Calendar.MONDAY to "M",
        Calendar.TUESDAY to "T",
        Calendar.WEDNESDAY to "W",
        Calendar.THURSDAY to "T",
        Calendar.FRIDAY to "F",
        Calendar.SATURDAY to "S"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Active Days", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                dayPairs.forEach { (dayConst, letter) ->
                    val active = config.activeDays.contains(dayConst)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                val next = if (active) config.activeDays - dayConst else config.activeDays + dayConst
                                onUpdate(config.copy(activeDays = next), true)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Quiet Blocks", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text("Silence chimes during recurring meetings or rest", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalIconButton(onClick = {
                    val newBlock = QuietBlock(
                        id = "qb_${System.currentTimeMillis()}",
                        label = "Quiet Block",
                        startMin = 14 * 60,
                        endMin = 15 * 60,
                        enabled = true
                    )
                    onUpdate(config.copy(quietBlocks = config.quietBlocks + newBlock), true)
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Add Quiet Block")
                }
            }

            config.quietBlocks.forEach { qb ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Checkbox(
                        checked = qb.enabled,
                        onCheckedChange = { checked ->
                            val updated = config.quietBlocks.map { if (it.id == qb.id) it.copy(enabled = checked) else it }
                            onUpdate(config.copy(quietBlocks = updated), true)
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(qb.label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = formatMinutes(qb.startMin),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    TimePickerDialog(context, { _, h, m ->
                                        val updated = config.quietBlocks.map { if (it.id == qb.id) it.copy(startMin = h * 60 + m) else it }
                                        onUpdate(config.copy(quietBlocks = updated), true)
                                    }, qb.startMin / 60, qb.startMin % 60, false).show()
                                }
                            )
                            Text("to", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatMinutes(qb.endMin),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    TimePickerDialog(context, { _, h, m ->
                                        val updated = config.quietBlocks.map { if (it.id == qb.id) it.copy(endMin = h * 60 + m) else it }
                                        onUpdate(config.copy(quietBlocks = updated), true)
                                    }, qb.endMin / 60, qb.endMin % 60, false).show()
                                }
                            )
                        }
                    }
                    IconButton(onClick = {
                        onUpdate(config.copy(quietBlocks = config.quietBlocks.filterNot { it.id == qb.id }), true)
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete block", modifier = Modifier.size(18.dp))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            ToggleRow(
                title = "Respect Do Not Disturb",
                subtitle = "Silences chimes during DND (Vibrate & muted Media still chime at Master Volume)",
                checked = config.respectDnd
            ) {
                onUpdate(config.copy(respectDnd = it), false)
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatMinutes(totalMin: Int): String {
    val norm = ((totalMin % 1440) + 1440) % 1440
    val h24 = norm / 60
    val m = norm % 60
    val ampm = if (h24 >= 12) "PM" else "AM"
    val h12 = if (h24 % 12 == 0) 12 else h24 % 12
    return String.format(Locale.US, "%d:%02d %s", h12, m, ampm)
}

private fun formatMillis(millis: Long): String {
    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    return fmt.format(Date(millis))
}
