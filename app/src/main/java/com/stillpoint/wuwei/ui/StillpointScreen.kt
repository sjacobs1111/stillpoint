@file:OptIn(ExperimentalMaterial3Api::class)

package com.stillpoint.wuwei.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stillpoint.wuwei.audio.ChimeSynthesizer
import com.stillpoint.wuwei.audio.HapticPulse
import com.stillpoint.wuwei.audio.WearHapticSender
import com.stillpoint.wuwei.model.ChimeSound
import com.stillpoint.wuwei.model.DEFAULT_PERSONAL_PROMPTS
import com.stillpoint.wuwei.model.DEFAULT_THRESHOLD_DOORWAYS
import com.stillpoint.wuwei.model.QuietBlock
import com.stillpoint.wuwei.model.RandomMode
import com.stillpoint.wuwei.model.StillpointConfig
import com.stillpoint.wuwei.model.ThresholdDoorway
import com.stillpoint.wuwei.model.WatchHapticPreset
import com.stillpoint.wuwei.receiver.ChimeAlarmReceiver
import com.stillpoint.wuwei.schedule.ChimeScheduler
import com.stillpoint.wuwei.sync.SheetPromptSync
import com.stillpoint.wuwei.ui.components.BreathPacerOverlay
import com.stillpoint.wuwei.ui.components.EnsoChimeButton
import com.stillpoint.wuwei.ui.components.HankoSeal
import com.stillpoint.wuwei.ui.components.PromptCardOverlay
import com.stillpoint.wuwei.ui.components.TapPatternRecorderDialog
import com.stillpoint.wuwei.ui.components.ThresholdBellOverlay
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
    incomingPrompt: String? = null,
    openPacerSignal: Int = 0,
    onConsumeIncomingPrompt: () -> Unit = {},
    onUpdateConfig: (StillpointConfig, Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var chimePulse by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var activePromptCard by remember { mutableStateOf<String?>(null) }
    var showBreathPacer by remember { mutableStateOf(false) }
    var pacerPrompt by remember { mutableStateOf<String?>(null) }
    var activeDoorway by remember { mutableStateOf<ThresholdDoorway?>(null) }

    val dark = config.darkMode
    val sageColor = if (dark) ZenColors.SageDark else ZenColors.Sage
    val cinnabarColor = if (dark) ZenColors.CinnabarDark else ZenColors.Cinnabar
    val bronzeColor = if (dark) ZenColors.BronzeDark else ZenColors.Bronze

    // Open Ensō 2:1 Breath Pacer automatically when tapping a chime notification (or on launch if enabled)
    LaunchedEffect(openPacerSignal, incomingPrompt) {
        if (openPacerSignal > 0) {
            pacerPrompt = incomingPrompt ?: if (config.promptCardsEnabled) {
                config.nextPromptAndIndex().first
            } else {
                null
            }
            showBreathPacer = true
            onConsumeIncomingPrompt()
        }
    }

    fun triggerChimeOrPulse(
        sound: ChimeSound = config.sound,
        showPromptIfEnabled: Boolean = false
    ) {
        chimePulse++
        if (showPromptIfEnabled && config.promptCardsEnabled) {
            val (nextPrompt, nextIdx) = config.nextPromptAndIndex()
            onUpdateConfig(config.copy(lastPromptIndex = nextIdx), false)
            activePromptCard = nextPrompt
        }

        if (config.hapticOnlyMode) {
            HapticPulse.playPocketPulse(
                context = context,
                doubleEcho = config.doubleChime,
                respectCalls = false
            )
        } else {
            val duck = config.isDuckingEnabled(sound)
            thread(name = "PreviewChime") {
                ChimeSynthesizer.playWithMasterVolume(
                    context = context,
                    sound = sound,
                    masterVolume = config.volume,
                    decaySeconds = config.decaySeconds,
                    softAttack = config.softAttack,
                    doubleChime = config.doubleChime,
                    respectCalls = false,
                    duckMedia = duck
                )
            }
        }
    }

    // Overlays
    activePromptCard?.let { prompt ->
        PromptCardOverlay(
            promptText = prompt,
            darkMode = dark,
            onDismiss = { activePromptCard = null },
            onOpenBreathPacer = {
                pacerPrompt = prompt
                activePromptCard = null
                showBreathPacer = true
            }
        )
    }

    if (showBreathPacer) {
        BreathPacerOverlay(
            inhaleSec = config.breathInhaleSec,
            audioEnabled = config.breathPacerAudio,
            masterVolume = config.volume,
            darkMode = dark,
            promptText = pacerPrompt,
            onChangeInhaleSec = { sec ->
                onUpdateConfig(config.copy(breathInhaleSec = sec), false)
            },
            onToggleAudio = { enabled ->
                onUpdateConfig(config.copy(breathPacerAudio = enabled), false)
            },
            onDismiss = { showBreathPacer = false }
        )
    }

    activeDoorway?.let { doorway ->
        ThresholdBellOverlay(
            doorway = doorway,
            durationSec = config.thresholdDurationSec,
            masterVolume = config.volume,
            hapticOnlyMode = config.hapticOnlyMode,
            darkMode = dark,
            onChangeDuration = { sec ->
                onUpdateConfig(config.copy(thresholdDurationSec = sec), false)
            },
            onDismiss = { activeDoorway = null }
        )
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    YinYangIcon(size = 34.dp, darkMode = dark)
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Oasis 無為",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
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
                                    config.hapticOnlyMode -> "Pocket Pulse (Silent)"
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
                        hapticOnlyMode = config.hapticOnlyMode,
                        onTap = { triggerChimeOrPulse(showPromptIfEnabled = true) }
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (config.hapticOnlyMode) "NEXT PULSE" else "NEXT CHIME",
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

                    // Quick Mode Row: Breathe 2:1 + Pocket Pulse Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                pacerPrompt = if (config.promptCardsEnabled) {
                                    val (nextPrompt, nextIdx) = config.nextPromptAndIndex()
                                    onUpdateConfig(config.copy(lastPromptIndex = nextIdx), false)
                                    nextPrompt
                                } else {
                                    null
                                }
                                showBreathPacer = true
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Air, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Breathe 2:1", fontSize = 12.sp, maxLines = 1)
                        }

                        val pulseActive = config.hapticOnlyMode
                        FilledTonalButton(
                            onClick = {
                                val next = !pulseActive
                                onUpdateConfig(config.copy(hapticOnlyMode = next), false)
                                if (next) {
                                    HapticPulse.playPocketPulse(context, doubleEcho = false, respectCalls = false)
                                    statusMessage = "Pocket Pulse on — silent tapered vibration"
                                } else {
                                    statusMessage = "Audio chimes restored"
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (pulseActive) sageColor.copy(alpha = 0.24f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (pulseActive) sageColor
                                else MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Icon(Icons.Default.Vibration, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (pulseActive) "Pocket Pulse: On" else "Pocket Pulse",
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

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
                                statusMessage = if (config.hapticOnlyMode) {
                                    "Background Pocket Pulse set (5s) — lock screen to test!"
                                } else {
                                    "Background alarm set (5s) — lock screen to test!"
                                }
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

            // One-Tap Threshold Bell Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("One-Tap Threshold Bell", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "Single Bonshō strike + ${config.thresholdDurationSec}s doorway reset",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Spa,
                            contentDescription = null,
                            tint = bronzeColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DEFAULT_THRESHOLD_DOORWAYS.chunked(2).forEach { rowDoorways ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowDoorways.forEach { doorway ->
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { activeDoorway = doorway },
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = doorway.title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = doorway.subtitle,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                }
                            }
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Active Listen Schedule", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("12a", "6a", "12p", "6p", "12a").forEach {
                            Text(it, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Tab Selector (4 concise tabs)
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(16.dp))
            ) {
                listOf("Sound", "Prompts", "Rhythm", "Days").forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    )
                }
            }

            // Tab Panels
            when (selectedTab) {
                0 -> SoundLabPanel(
                    config = config,
                    onUpdate = onUpdateConfig,
                    onPreview = { triggerChimeOrPulse(sound = it, showPromptIfEnabled = false) }
                )
                1 -> PromptsAndBreathPanel(
                    config = config,
                    onUpdate = onUpdateConfig,
                    onPreviewPrompt = { prompt -> activePromptCard = prompt },
                    onOpenPacer = {
                        pacerPrompt = if (config.promptCardsEnabled) config.nextPromptAndIndex().first else null
                        showBreathPacer = true
                    }
                )
                2 -> RandomnessPanel(config, onUpdateConfig)
                3 -> ScheduleDetailsPanel(config, onUpdateConfig)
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
        Text(
            formatMinutes(minutes),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun SoundLabPanel(
    config: StillpointConfig,
    onUpdate: (StillpointConfig, Boolean) -> Unit,
    onPreview: (ChimeSound) -> Unit
) {
    val context = LocalContext.current
    val currentDuckEnabled = config.isDuckingEnabled(config.sound)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("8 Organic Meditation Chimes", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

            ChimeSound.entries.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { sound ->
                        val selected = config.sound == sound
                        val duckingThis = config.isDuckingEnabled(sound)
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
                                Text(
                                    sound.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        sound.badge,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (duckingThis) {
                                        Text(
                                            "· Soft Duck",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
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

            // Per-Chime Audio Ducking Toggle
            ToggleRow(
                title = "Soft Duck for ${config.sound.title}",
                subtitle = if (currentDuckEnabled) {
                    "Gently lowers active music/podcasts and layers this chime over them."
                } else {
                    "Pauses music/podcasts cleanly during this chime, then resumes."
                },
                checked = currentDuckEnabled
            ) { enabled ->
                val updatedSet = if (enabled) {
                    config.duckingSounds + config.sound.id
                } else {
                    config.duckingSounds - config.sound.id
                }
                onUpdate(config.copy(duckingSounds = updatedSet), false)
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
                if (currentDuckEnabled) {
                    "When idle/muted, shifts to Master Volume and restores. When media is playing, ducks softly at your current volume."
                } else {
                    "Temporarily shifts phone volume to this level (even if muted), pauses media, chimes, then restores your volume."
                },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Decay
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Resonance Decay", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    "${String.format(Locale.US, "%.1f", config.decaySeconds)}s",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Slider(
                value = config.decaySeconds,
                onValueChange = { onUpdate(config.copy(decaySeconds = it), false) },
                valueRange = 2.5f..11.0f
            )

            ToggleRow(
                title = "Silent Haptic \"Pocket Pulse\"",
                subtitle = "Tapered vibration-only cue for meetings and lectures (respects Calls & DND)",
                checked = config.hapticOnlyMode
            ) { checked ->
                onUpdate(config.copy(hapticOnlyMode = checked), false)
                if (checked) {
                    HapticPulse.playPocketPulse(context, doubleEcho = config.doubleChime, respectCalls = false)
                }
            }
            ToggleRow(
                title = "Galaxy Watch / Wrist Haptic",
                subtitle = "Bridges a distinct bell-echo vibration pattern to your smartwatch on each chime",
                checked = config.watchHapticEnabled
            ) { checked ->
                onUpdate(config.copy(watchHapticEnabled = checked), false)
            }
            if (config.watchHapticEnabled) {
                var showRecorder by remember { mutableStateOf(false) }
                var watchSendStatus by remember { mutableStateOf<String?>(null) }

                if (showRecorder) {
                    TapPatternRecorderDialog(
                        initialPattern = config.customWatchPattern,
                        darkMode = config.darkMode,
                        onSave = { newPattern ->
                            val updated = config.copy(
                                watchHapticPreset = WatchHapticPreset.CUSTOM,
                                customWatchPattern = newPattern,
                                watchChannelVersion = config.watchChannelVersion + 1
                            )
                            onUpdate(updated, false)
                            showRecorder = false
                            thread(name = "OasisWearSaveTest") {
                                val prompt = if (updated.promptCardsEnabled) updated.nextPromptAndIndex().first else null
                                val res = WearHapticSender.sendPulse(context, updated, prompt)
                                Handler(Looper.getMainLooper()).post {
                                    watchSendStatus = when (res) {
                                        is WearHapticSender.SendResult.Sent ->
                                            "Saved & sent custom rhythm to ${res.deviceName}"
                                        is WearHapticSender.SendResult.NoWatchConnected ->
                                            "Saved custom rhythm (previewed on phone)"
                                    }
                                }
                            }
                        },
                        onDismiss = { showRecorder = false }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Watch Vibration Pattern", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                    WatchHapticPreset.entries.forEach { preset ->
                        val selected = config.watchHapticPreset == preset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.surface
                                )
                                .clickable {
                                    val updated = config.copy(
                                        watchHapticPreset = preset,
                                        watchChannelVersion = config.watchChannelVersion + 1
                                    )
                                    onUpdate(updated, false)
                                    HapticPulse.playPattern(context, updated.activeWatchPattern())
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(preset.desc, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (selected) {
                                Text("Active", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showRecorder = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Tap Custom", fontSize = 11.sp, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                watchSendStatus = "Sending..."
                                val prompt = if (config.promptCardsEnabled) config.nextPromptAndIndex().first else null
                                thread(name = "OasisWearTest") {
                                    val res = WearHapticSender.sendPulse(context, config, prompt)
                                    Handler(Looper.getMainLooper()).post {
                                        watchSendStatus = when (res) {
                                            is WearHapticSender.SendResult.Sent ->
                                                "Sent ${config.watchHapticPreset.title} to ${res.deviceName}"
                                            is WearHapticSender.SendResult.NoWatchConnected ->
                                                "Watch companion not reached — using fallback buzz"
                                        }
                                        if (res !is WearHapticSender.SendResult.Sent) {
                                            ChimeAlarmReceiver.postMindfulnessNotification(
                                                context = context,
                                                config = config,
                                                promptText = prompt,
                                                forceWatchHaptic = true
                                            )
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Watch, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Test Watch", fontSize = 11.sp, maxLines = 1)
                        }
                    }

                    watchSendStatus?.let { msg ->
                        Text(msg, fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Medium)
                    }

                    Text(
                        "With the Wear OS companion installed on your Galaxy Watch 6, exact waveforms and amplitude fades fire directly on the watch motor.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            ToggleRow("Soft Fade-In", "Gentle attack that never startles", config.softAttack) {
                onUpdate(config.copy(softAttack = it), false)
            }
            ToggleRow("Double Chime", "Soft second echo 2.5 seconds later", config.doubleChime) {
                onUpdate(config.copy(doubleChime = it), false)
            }
            ToggleRow("Breath Cue Notification", "Shows a calm Wu Wei reminder on your lock screen", config.breathCue) {
                onUpdate(config.copy(breathCue = it), false)
            }
        }
    }
}

@Composable
private fun PromptsAndBreathPanel(
    config: StillpointConfig,
    onUpdate: (StillpointConfig, Boolean) -> Unit,
    onPreviewPrompt: (String) -> Unit,
    onOpenPacer: () -> Unit
) {
    var newPromptText by remember { mutableStateOf("") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingText by remember { mutableStateOf("") }

    editingIndex?.let { idx ->
        AlertDialog(
            onDismissRequest = { editingIndex = null },
            title = { Text("Edit Personal Prompt", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = { editingText = it },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = editingText.trim()
                    if (trimmed.isNotEmpty() && idx in config.personalPrompts.indices) {
                        val updated = config.personalPrompts.toMutableList().apply { set(idx, trimmed) }
                        onUpdate(config.copy(personalPrompts = updated), false)
                    }
                    editingIndex = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingIndex = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val context = LocalContext.current
    var sheetUrlInput by remember(config.promptSheetUrl) { mutableStateOf(config.promptSheetUrl) }
    var isSyncingSheet by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Google Sheets Sync Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Google Sheets Sync", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        "Keep your prompts fresh anytime without rebuilding the app",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.secondary)
            }

            OutlinedTextField(
                value = sheetUrlInput,
                onValueChange = { sheetUrlInput = it },
                placeholder = { Text("Paste Google Sheet share or published CSV URL", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val trimmed = sheetUrlInput.trim()
                        if (trimmed.isEmpty()) {
                            onUpdate(config.copy(promptSheetUrl = "", lastSheetSyncStatus = "Cleared sheet link"), false)
                        } else {
                            isSyncingSheet = true
                            onUpdate(config.copy(promptSheetUrl = trimmed, lastSheetSyncStatus = "Syncing..."), false)
                            thread(name = "OasisSheetSync") {
                                val result = SheetPromptSync.fetchPrompts(trimmed)
                                Handler(Looper.getMainLooper()).post {
                                    isSyncingSheet = false
                                    when (result) {
                                        is SheetPromptSync.SyncResult.Success -> {
                                            onUpdate(
                                                config.copy(
                                                    promptSheetUrl = trimmed,
                                                    personalPrompts = result.prompts,
                                                    lastSheetSyncMillis = System.currentTimeMillis(),
                                                    lastSheetSyncStatus = "Synced ${result.prompts.size} prompts from Google Sheets"
                                                ),
                                                false
                                            )
                                        }
                                        is SheetPromptSync.SyncResult.Error -> {
                                            onUpdate(
                                                config.copy(
                                                    promptSheetUrl = trimmed,
                                                    lastSheetSyncStatus = result.message
                                                ),
                                                false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    enabled = !isSyncingSheet,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSyncingSheet) "Syncing..." else "Sync Now", fontSize = 12.sp)
                }
            }

            if (config.lastSheetSyncStatus.isNotBlank()) {
                val syncTimeText = if (config.lastSheetSyncMillis > 0L) {
                    " · ${formatMillis(config.lastSheetSyncMillis)}"
                } else ""
                Text(
                    text = "${config.lastSheetSyncStatus}$syncTimeText",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            ToggleRow(
                title = "Auto-Sync Daily",
                subtitle = "Silently pulls updates from Column A once every 24 hours",
                checked = config.autoSyncSheet
            ) {
                onUpdate(config.copy(autoSyncSheet = it), false)
            }

            Text(
                "Tip: In Google Sheets, go to File → Share → Publish to web → CSV (or Anyone with link can view). Active=FALSE rows are skipped.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text("Personal Prompt Deck", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

            ToggleRow(
                title = "Rotating Prompt Cards",
                subtitle = "Display a single line of ink calligraphy on washi paper when Oasis chimes",
                checked = config.promptCardsEnabled
            ) {
                onUpdate(config.copy(promptCardsEnabled = it), false)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val (nextPrompt, nextIdx) = config.nextPromptAndIndex()
                        onUpdate(config.copy(lastPromptIndex = nextIdx), false)
                        onPreviewPrompt(nextPrompt)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Preview Card", fontSize = 12.sp)
                }
                FilledTonalButton(
                    onClick = onOpenPacer,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Air, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open 2:1 Pacer", fontSize = 12.sp)
                }
            }

            // Add new prompt
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newPromptText,
                    onValueChange = { newPromptText = it },
                    placeholder = { Text("Add a grounding reminder...", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                FilledTonalIconButton(
                    onClick = {
                        val trimmed = newPromptText.trim()
                        if (trimmed.isNotEmpty()) {
                            onUpdate(config.copy(personalPrompts = config.personalPrompts + trimmed), false)
                            newPromptText = ""
                        }
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Prompt")
                }
            }

            // Editable deck list
            config.personalPrompts.forEachIndexed { idx, prompt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            editingIndex = idx
                            editingText = prompt
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = prompt,
                        fontFamily = FontFamily.Serif,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    if (config.personalPrompts.size > 1) {
                        IconButton(
                            onClick = {
                                val updated = config.personalPrompts.filterIndexed { i, _ -> i != idx }
                                onUpdate(config.copy(personalPrompts = updated), false)
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Remove Prompt",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            TextButton(
                onClick = {
                    onUpdate(config.copy(personalPrompts = DEFAULT_PERSONAL_PROMPTS, lastPromptIndex = -1), false)
                }
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Restore Default Deck", fontSize = 12.sp)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Text("Ensō 2:1 Breath Pacer", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

            ToggleRow(
                title = "Subtle Breath Audio Cues",
                subtitle = "Soft higher harmonic on inhale, lower resonant bowl tone on long exhale",
                checked = config.breathPacerAudio
            ) {
                onUpdate(config.copy(breathPacerAudio = it), false)
            }

            ToggleRow(
                title = "Open Pacer on App Launch",
                subtitle = "Begin with a calm 2:1 Ensō breath whenever you open Oasis",
                checked = config.autoOpenPacer
            ) {
                onUpdate(config.copy(autoOpenPacer = it), false)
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(mode.desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            mode.badge,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Active Days", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                dayPairs.forEach { (dayConst, letter) ->
                    val active = config.activeDays.contains(dayConst)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable {
                                val next = if (active) config.activeDays - dayConst else config.activeDays + dayConst
                                onUpdate(config.copy(activeDays = next), true)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            color = if (active) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    Text(
                        "Silence chimes during recurring meetings or rest",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                            val updated = config.quietBlocks.map {
                                if (it.id == qb.id) it.copy(enabled = checked) else it
                            }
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
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            val updated = config.quietBlocks.map {
                                                if (it.id == qb.id) it.copy(startMin = h * 60 + m) else it
                                            }
                                            onUpdate(config.copy(quietBlocks = updated), true)
                                        },
                                        qb.startMin / 60,
                                        qb.startMin % 60,
                                        false
                                    ).show()
                                }
                            )
                            Text("to", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatMinutes(qb.endMin),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            val updated = config.quietBlocks.map {
                                                if (it.id == qb.id) it.copy(endMin = h * 60 + m) else it
                                            }
                                            onUpdate(config.copy(quietBlocks = updated), true)
                                        },
                                        qb.endMin / 60,
                                        qb.endMin % 60,
                                        false
                                    ).show()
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
                subtitle = "Silences chimes & Pocket Pulse during DND (Vibrate & muted Media still chime at Master Volume)",
                checked = config.respectDnd
            ) {
                onUpdate(config.copy(respectDnd = it), false)
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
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
