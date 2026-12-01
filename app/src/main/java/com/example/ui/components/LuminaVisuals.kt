package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CoralAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.IrisViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurfaceHigh
import kotlinx.coroutines.delay

/**
 * Smooth GPU-friendly shimmer brush modifier for skeleton cards and image decode placeholders.
 */
fun Modifier.shimmerBackground(
    baseColor: Color = ObsidianSurfaceHigh,
    highlightColor: Color = Color(0xFF28324E)
): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "lumina_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )
    val brush = Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(translateAnim, translateAnim * 0.4f),
        end = Offset(translateAnim + 420f, translateAnim * 0.4f + 420f)
    )
    background(brush)
}

/**
 * Custom animated orbital loader with live timer and progressive synthesis stages.
 */
@Composable
fun LuminaOrbitalLoader(
    engineLabel: String,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsedSeconds += 1
        }
    }

    val stages = remember {
        listOf(
            "Parsing prompt geometry & mood…",
            "Sculpting volumetric lighting & depth…",
            "Refining color gradients & micro-details…",
            "Finalizing mobile wallpaper frame…"
        )
    }
    val stageIndex = (elapsedSeconds / 4).coerceAtMost(stages.lastIndex)

    val transition = rememberInfiniteTransition(label = "orbital_loader")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_angle"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_angle"
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.14f * glowPulse),
                        IrisViolet.copy(alpha = 0.10f),
                        ObsidianSurfaceHigh
                    )
                )
            )
            .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = ObsidianBg.copy(alpha = 0.72f),
                shape = CircleShape
            ) {
                Text(
                    text = "$engineLabel • ${elapsedSeconds}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Box(
                modifier = Modifier.size(116.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.minDimension * 0.44f
                    val innerRadius = size.minDimension * 0.30f

                    // Subtle halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ElectricCyan.copy(alpha = 0.25f * glowPulse),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.5f
                        )
                    )

                    // Outer cyan/violet arc
                    rotate(outerAngle, pivot = center) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(ElectricCyan, IrisViolet, Color.Transparent, ElectricCyan)
                            ),
                            startAngle = 0f,
                            sweepAngle = 250f,
                            useCenter = false,
                            topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                            size = androidx.compose.ui.geometry.Size(outerRadius * 2f, outerRadius * 2f),
                            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // Inner amber arc
                    rotate(innerAngle, pivot = center) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(CoralAmber, ElectricCyan, Color.Transparent)
                            ),
                            startAngle = 40f,
                            sweepAngle = 210f,
                            useCenter = false,
                            topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
                            size = androidx.compose.ui.geometry.Size(innerRadius * 2f, innerRadius * 2f),
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }

            Text(
                text = stages[stageIndex],
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "Crafting high-contrast artwork tuned for mobile OLED screens.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (onCancel != null) {
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Cancel Generation")
                }
            }
        }
    }
}

/**
 * Animated laser scanline sweep shown over the image preview while OfflineUpscaler runs.
 */
@Composable
fun LuminaScanlineOverlay(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "scanline")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sweep_y"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val scanY = size.height * sweep
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    ElectricCyan.copy(alpha = 0.24f),
                    CoralAmber.copy(alpha = 0.55f),
                    ElectricCyan.copy(alpha = 0.24f),
                    Color.Transparent
                ),
                startY = (scanY - 48.dp.toPx()).coerceAtLeast(0f),
                endY = (scanY + 48.dp.toPx()).coerceAtMost(size.height)
            )
        )
        drawLine(
            color = ElectricCyan,
            start = Offset(0f, scanY),
            end = Offset(size.width, scanY),
            strokeWidth = 2.5.dp.toPx()
        )
        // Subtle progress wash from top
        drawRect(
            color = ElectricCyan.copy(alpha = 0.06f),
            size = androidx.compose.ui.geometry.Size(size.width, size.height * progress.coerceIn(0f, 1f))
        )
    }
}
