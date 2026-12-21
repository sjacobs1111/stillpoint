@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.stillpoint.wuwei.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stillpoint.wuwei.audio.ChimeSynthesizer
import com.stillpoint.wuwei.audio.HapticPulse
import com.stillpoint.wuwei.model.ChimeSound
import com.stillpoint.wuwei.model.ThresholdDoorway
import com.stillpoint.wuwei.ui.theme.ZenColors
import kotlin.concurrent.thread
import kotlin.math.ceil

/**
 * Single-line ink calligraphy on washi paper pulled from the user's personal prompt deck.
 * Tap anywhere on the card or backdrop once to dismiss.
 */
@Composable
fun PromptCardOverlay(
    promptText: String,
    darkMode: Boolean,
    onDismiss: () -> Unit,
    onOpenBreathPacer: () -> Unit
) {
    val backdropColor = if (darkMode) ZenColors.DarkBg.copy(alpha = 0.86f) else ZenColors.SumiInk.copy(alpha = 0.55f)
    val cardBg = if (darkMode) ZenColors.DarkCard else ZenColors.WashiCard
    val borderColor = if (darkMode) ZenColors.BorderDark else ZenColors.BorderLight
    val bronzeColor = if (darkMode) ZenColors.BronzeDark else ZenColors.Bronze

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.2.dp, borderColor),
                shape = RoundedCornerShape(28.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 26.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OASIS 無為",
                            fontSize = 11.sp,
                            letterSpacing = 2.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HankoSeal(darkMode = darkMode)
                    }

                    Spacer(modifier = Modifier.height(26.dp))

                    Text(
                        text = promptText,
                        fontFamily = FontFamily.Serif,
                        fontSize = 24.sp,
                        lineHeight = 34.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    HorizontalDivider(
                        modifier = Modifier.width(64.dp),
                        color = bronzeColor.copy(alpha = 0.45f)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    TextButton(onClick = onOpenBreathPacer) {
                        Icon(
                            imageVector = Icons.Default.Air,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = bronzeColor
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Breathe 2:1",
                            color = bronzeColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }

                    Text(
                        text = "Tap anywhere to dismiss",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full-screen Ensō 2:1 Breath Pacer.
 * Slowly draws in the Ensō brush circle on the inhale, then releases over twice the duration
 * on the exhale, with optional soft higher harmonic (inhale) and lower resonant bowl (exhale).
 */
@Composable
fun BreathPacerOverlay(
    inhaleSec: Int,
    audioEnabled: Boolean,
    masterVolume: Float,
    darkMode: Boolean,
    promptText: String?,
    onChangeInhaleSec: (Int) -> Unit,
    onToggleAudio: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val breathAnim = remember { Animatable(0f) }
    var isInhale by remember { mutableStateOf(true) }
    var cycleCount by remember { mutableIntStateOf(1) }

    DisposableEffect(Unit) {
        onDispose {
            ChimeSynthesizer.stopBreathCue()
        }
    }

    LaunchedEffect(inhaleSec, audioEnabled) {
        val exhaleSec = inhaleSec * 2
        while (true) {
            // Inhale phase
            isInhale = true
            if (audioEnabled) {
                thread(name = "OasisBreathInhale") {
                    ChimeSynthesizer.playBreathPhaseCue(
                        context = context,
                        isInhale = true,
                        masterVolume = masterVolume,
                        phaseDurationSec = inhaleSec
                    )
                }
            }
            breathAnim.snapTo(0f)
            breathAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = inhaleSec * 1000,
                    easing = FastOutSlowInEasing
                )
            )

            // Exhale phase (2x duration)
            isInhale = false
            if (audioEnabled) {
                thread(name = "OasisBreathExhale") {
                    ChimeSynthesizer.playBreathPhaseCue(
                        context = context,
                        isInhale = false,
                        masterVolume = masterVolume,
                        phaseDurationSec = exhaleSec
                    )
                }
            }
            breathAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = exhaleSec * 1000,
                    easing = FastOutSlowInEasing
                )
            )
            cycleCount++
        }
    }

    val exhaleSec = inhaleSec * 2
    val remainingSec = if (isInhale) {
        ceil((1f - breathAnim.value) * inhaleSec).toInt().coerceIn(1, inhaleSec)
    } else {
        ceil(breathAnim.value * exhaleSec).toInt().coerceIn(1, exhaleSec)
    }

    val bgColor = if (darkMode) ZenColors.DarkBg else ZenColors.WashiBg
    val bronzeColor = if (darkMode) ZenColors.BronzeDark else ZenColors.Bronze

    Dialog(
        onDismissRequest = {
            ChimeSynthesizer.stopBreathCue()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = bgColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Ensō 2:1 Breath Pacer",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "Breath $cycleCount · ${inhaleSec}s in / ${exhaleSec}s out",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalIconButton(onClick = { onToggleAudio(!audioEnabled) }) {
                            Icon(
                                imageVector = if (audioEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                contentDescription = "Toggle Breath Audio Cue"
                            )
                        }
                        FilledTonalIconButton(onClick = {
                            ChimeSynthesizer.stopBreathCue()
                            onDismiss()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Close Pacer")
                        }
                    }
                }

                // Center prompt + Ensō visual
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    if (!promptText.isNullOrBlank()) {
                        Text(
                            text = promptText,
                            fontFamily = FontFamily.Serif,
                            fontSize = 20.sp,
                            lineHeight = 28.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    EnsoBreathPacerVisual(
                        breathLevel = breathAnim.value,
                        isInhale = isInhale,
                        remainingSec = remainingSec,
                        darkMode = darkMode
                    )

                    Text(
                        text = if (audioEnabled) {
                            "Soft harmonic on inhale · warm bowl on exhale"
                        } else {
                            "Visual-only guidance · tap speaker for audio cues"
                        },
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                // Bottom cadence selector + Done button
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(3, 4, 5).forEach { sec ->
                            FilterChip(
                                selected = inhaleSec == sec,
                                onClick = { onChangeInhaleSec(sec) },
                                label = { Text("${sec}s : ${sec * 2}s", fontSize = 12.sp) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            ChimeSynthesizer.stopBreathCue()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, bronzeColor.copy(alpha = 0.6f))
                    ) {
                        Text("Return to Oasis", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

/**
 * One-Tap Threshold Bell overlay: strikes a single Temple Bell (Bonshō)
 * (or tapered Pocket Pulse in silent mode) and holds a quiet 20–30s countdown.
 */
@Composable
fun ThresholdBellOverlay(
    doorway: ThresholdDoorway,
    durationSec: Int,
    masterVolume: Float,
    hapticOnlyMode: Boolean,
    darkMode: Boolean,
    onChangeDuration: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val progressAnim = remember { Animatable(0f) }
    var isFinished by remember { mutableStateOf(false) }

    LaunchedEffect(doorway.id, durationSec) {
        isFinished = false
        // Strike a single deep Bonshō bell (or gentle Pocket Pulse in silent mode)
        thread(name = "OasisThresholdBell") {
            if (hapticOnlyMode) {
                HapticPulse.playPocketPulse(context = context, doubleEcho = false, respectCalls = false)
            } else {
                ChimeSynthesizer.playWithMasterVolume(
                    context = context,
                    sound = ChimeSound.TEMPLE,
                    masterVolume = masterVolume,
                    decaySeconds = 9.0f,
                    softAttack = true,
                    doubleChime = false,
                    respectCalls = false,
                    duckMedia = false
                )
            }
        }

        progressAnim.snapTo(0f)
        progressAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = durationSec * 1000,
                easing = LinearEasing
            )
        )
        isFinished = true
        HapticPulse.playGentleTick(context)
    }

    val remainingSec = ceil((1f - progressAnim.value) * durationSec)
        .toInt()
        .coerceIn(0, durationSec)
    val bgColor = if (darkMode) ZenColors.DarkBg else ZenColors.WashiBg

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = bgColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HankoSeal(darkMode = darkMode)
                        Column {
                            Text(
                                text = doorway.title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = if (hapticOnlyMode) "Threshold · Pocket Pulse" else "Threshold · Bonshō Strike",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalIconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close Threshold")
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    Text(
                        text = doorway.cue,
                        fontFamily = FontFamily.Serif,
                        fontSize = 21.sp,
                        lineHeight = 30.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )

                    EnsoThresholdRing(
                        progress = progressAnim.value,
                        remainingSec = remainingSec,
                        isFinished = isFinished,
                        darkMode = darkMode
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(20, 25, 30).forEach { sec ->
                            FilterChip(
                                selected = durationSec == sec,
                                onClick = { onChangeDuration(sec) },
                                label = { Text("${sec}s", fontSize = 12.sp) }
                            )
                        }
                    }

                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(if (isFinished) "Step Through" else "End Early")
                    }
                }
            }
        }
    }
}


/**
 * Tap-to-record custom vibration pattern builder for Galaxy Watch 6 / Wear OS.
 * Tap or hold the Ensō pad to compose bursts and pauses; automatically encodes
 * alternating [waitMs, vibrateMs, ...] starting with 0L.
 */
@Composable
fun TapPatternRecorderDialog(
    initialPattern: List<Long>,
    darkMode: Boolean,
    onSave: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val recorded = remember { mutableStateListOf<Long>() }
    var isPressing by remember { mutableStateOf(false) }
    var lastReleaseTime by remember { mutableLongStateOf(0L) }
    var tapCount by remember { mutableIntStateOf(0) }

    val cardBg = if (darkMode) ZenColors.DarkCard else ZenColors.WashiCard
    val bronzeColor = if (darkMode) ZenColors.BronzeDark else ZenColors.Bronze
    val sageColor = if (darkMode) ZenColors.SageDark else ZenColors.Sage
    val displayPattern = if (recorded.size >= 2) recorded.toList() else initialPattern

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Record Watch Pattern",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "Tap or hold the circle to compose your rhythm",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Tactile Tap Pad
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPressing) bronzeColor.copy(alpha = 0.28f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    val pressStart = System.currentTimeMillis()
                                    if (recorded.isEmpty()) {
                                        recorded.add(0L)
                                    } else {
                                        val gap = (pressStart - lastReleaseTime).coerceIn(80L, 1200L)
                                        recorded.add(gap)
                                    }
                                    isPressing = true
                                    HapticPulse.playGentleTick(context, 45L)
                                    tryAwaitRelease()
                                    val pressEnd = System.currentTimeMillis()
                                    isPressing = false
                                    lastReleaseTime = pressEnd
                                    val holdMs = (pressEnd - pressStart).coerceIn(60L, 800L)
                                    recorded.add(holdMs)
                                    tapCount++
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        YinYangIcon(size = 38.dp, darkMode = darkMode)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isPressing) "BUZZING..." else "TAP / HOLD",
                            fontSize = 11.sp,
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPressing) bronzeColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (tapCount > 0) {
                            Text(
                                text = "$tapCount burst${if (tapCount == 1) "" else "s"}",
                                fontSize = 11.sp,
                                color = sageColor,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Compact timeline preview of bursts (odd indices = vibrate duration)
                val bursts = displayPattern.filterIndexed { idx, _ -> idx % 2 == 1 }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.Bottom
                ) {
                    bursts.take(10).forEach { ms ->
                        val frac = (ms.toFloat() / 420f).coerceIn(0.22f, 1.0f)
                        Box(
                            modifier = Modifier
                                .width((10 + (frac * 18)).dp)
                                .fillMaxHeight(frac)
                                .clip(RoundedCornerShape(5.dp))
                                .background(bronzeColor.copy(alpha = 0.85f))
                        )
                    }
                }

                Text(
                    text = if (recorded.size >= 2) {
                        "Ready to save (${bursts.size} burst${if (bursts.size == 1) "" else "s"})."
                    } else {
                        "Showing your current saved pattern (${bursts.size} bursts)."
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            recorded.clear()
                            tapCount = 0
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Clear", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            HapticPulse.playPattern(context, displayPattern.toLongArray())
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Preview", fontSize = 12.sp)
                    }
                }

                Button(
                    onClick = {
                        onSave(displayPattern)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Save & Use on Watch")
                }
            }
        }
    }
}
