package com.stillpoint.wuwei.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stillpoint.wuwei.ui.theme.ZenColors
import kotlinx.coroutines.launch

@Composable
fun YinYangIcon(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    rotationDegrees: Float = 0f,
    darkMode: Boolean = false
) {
    val ink = if (darkMode) ZenColors.MoonInk else ZenColors.SumiInk
    val paper = if (darkMode) ZenColors.DarkCard else ZenColors.WashiCard

    Canvas(modifier = modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = center
        rotate(degrees = rotationDegrees, pivot = c) {
            // Outer circle
            drawCircle(color = paper, radius = r, center = c)
            // Right dark half
            drawArc(
                color = ink,
                startAngle = -90f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(c.x - r, c.y - r),
                size = Size(r * 2f, r * 2f)
            )
            // Top light bulge
            drawCircle(color = paper, radius = r / 2f, center = Offset(c.x, c.y - r / 2f))
            // Bottom dark bulge
            drawCircle(color = ink, radius = r / 2f, center = Offset(c.x, c.y + r / 2f))
            // Dots
            drawCircle(color = ink, radius = r / 6.5f, center = Offset(c.x, c.y - r / 2f))
            drawCircle(color = paper, radius = r / 6.5f, center = Offset(c.x, c.y + r / 2f))
            // Crisp ring
            drawCircle(color = ink, radius = r, center = c, style = Stroke(width = r * 0.09f))
        }
    }
}

@Composable
fun HankoSeal(darkMode: Boolean) {
    val sealColor = if (darkMode) ZenColors.CinnabarDark else ZenColors.Cinnabar
    Box(
        modifier = Modifier
            .border(1.5.dp, sealColor, RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "無\n為",
            color = sealColor,
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun EnsoChimeButton(
    chimePulseKey: Int,
    darkMode: Boolean,
    onTap: () -> Unit
) {
    val rippleProgress = remember { Animatable(0f) }
    val spinDegrees = remember { Animatable(0f) }

    LaunchedEffect(chimePulseKey) {
        if (chimePulseKey > 0) {
            launch {
                rippleProgress.snapTo(0f)
                rippleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 2600, easing = FastOutSlowInEasing)
                )
            }
            launch {
                val target = spinDegrees.value + 180f
                spinDegrees.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 2000, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    val strokeColor = if (darkMode) ZenColors.MoonInk else ZenColors.SumiInk
    val bronzeColor = if (darkMode) ZenColors.BronzeDark else ZenColors.Bronze
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .size(196.dp)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null) { onTap() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseR = size.minDimension * 0.37f

            // Expanding chime ripples
            if (rippleProgress.value > 0f && rippleProgress.value < 1f) {
                val p = rippleProgress.value
                drawCircle(
                    color = bronzeColor.copy(alpha = (1f - p) * 0.65f),
                    radius = baseR + (size.minDimension * 0.14f) * p,
                    style = Stroke(width = 2.dp.toPx())
                )
                val p2 = (p - 0.18f).coerceAtLeast(0f) / 0.82f
                if (p2 > 0f) {
                    drawCircle(
                        color = bronzeColor.copy(alpha = (1f - p2) * 0.4f),
                        radius = baseR + (size.minDimension * 0.14f) * p2,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }

            // Main organic Ensō open brush arc
            val arcSize = Size(baseR * 2f, baseR * 2f)
            val topLeft = Offset(center.x - baseR, center.y - baseR)
            drawArc(
                color = strokeColor.copy(alpha = 0.92f),
                startAngle = -52f,
                sweepAngle = 328f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
            )
            // Secondary subtle dry-brush inner echo
            val innerR = baseR - 7.dp.toPx()
            drawArc(
                color = bronzeColor.copy(alpha = 0.45f),
                startAngle = -35f,
                sweepAngle = 195f,
                useCenter = false,
                topLeft = Offset(center.x - innerR, center.y - innerR),
                size = Size(innerR * 2f, innerR * 2f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            YinYangIcon(size = 38.dp, rotationDegrees = spinDegrees.value, darkMode = darkMode)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "TAP TO CHIME",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
