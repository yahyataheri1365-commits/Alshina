package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ShinaError
import com.example.ui.theme.ShinaSuccess
import com.example.ui.theme.ShinaWarning
import com.example.voice.VoiceStatus
import kotlin.math.sin

@Composable
fun ShinaOrbVisualizer(
    voiceStatus: VoiceStatus,
    audioLevel: Float,
    orbSize: Dp = 196.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "shina_orb_anim")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val reactiveScale by animateFloatAsState(
        targetValue = when (voiceStatus) {
            VoiceStatus.LISTENING -> 1f + (audioLevel * 0.22f)
            VoiceStatus.SPEAKING -> pulse * 1.04f
            VoiceStatus.PROCESSING -> 1.02f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 300f),
        label = "reactiveScale"
    )

    val ringColor by animateColorAsState(
        targetValue = when (voiceStatus) {
            VoiceStatus.LISTENING -> MaterialTheme.colorScheme.primary
            VoiceStatus.PROCESSING -> MaterialTheme.colorScheme.secondary
            VoiceStatus.SPEAKING -> MaterialTheme.colorScheme.tertiary
            VoiceStatus.RECONNECTING -> ShinaWarning
            VoiceStatus.ERROR -> ShinaError
            VoiceStatus.READY -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        },
        animationSpec = tween(300),
        label = "ringColor"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(orbSize + 44.dp)
            .let { base ->
                if (onClick != null) base.clip(CircleShape).clickable(onClick = onClick) else base
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = (size.minDimension / 2f) * 0.78f
            val dynamicRadius = baseRadius * (if (voiceStatus == VoiceStatus.LISTENING) 1f + audioLevel * 0.16f else pulse)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ringColor.copy(alpha = 0.30f), Color.Transparent),
                    center = center,
                    radius = size.minDimension / 2f
                ),
                radius = size.minDimension / 2f,
                center = center
            )

            drawCircle(
                color = ringColor.copy(alpha = if (voiceStatus == VoiceStatus.READY) 0.25f else 0.65f),
                radius = dynamicRadius,
                center = center,
                style = Stroke(width = if (voiceStatus == VoiceStatus.LISTENING) 3.dp.toPx() else 1.8.dp.toPx())
            )

            drawArc(
                color = ringColor.copy(alpha = 0.85f),
                startAngle = rotation,
                sweepAngle = if (voiceStatus == VoiceStatus.PROCESSING) 130f else 65f,
                useCenter = false,
                topLeft = Offset(center.x - baseRadius * 1.12f, center.y - baseRadius * 1.12f),
                size = Size(baseRadius * 2.24f, baseRadius * 2.24f),
                style = Stroke(width = 2.5.dp.toPx())
            )
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.5.dp, ringColor.copy(alpha = 0.55f)),
            modifier = Modifier
                .size(orbSize)
                .scale(reactiveScale)
        ) {
            Image(
                painter = painterResource(id = R.drawable.shina_orb),
                contentDescription = "گوی هوشمند شینا",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
    }
}

@Composable
fun VoiceWaveBars(
    active: Boolean,
    audioLevel: Float,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "wave_bars")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    Canvas(modifier = modifier.height(26.dp).width(96.dp)) {
        val bars = 9
        val gap = 4.dp.toPx()
        val barWidth = (size.width - gap * (bars - 1)) / bars
        for (i in 0 until bars) {
            val weight = if (active) {
                val sine = (sin(phase + i * 0.7f) + 1f) / 2f
                (0.28f + sine * (0.45f + audioLevel * 0.35f)).coerceIn(0.2f, 1f)
            } else {
                0.2f
            }
            val barH = size.height * weight
            val left = i * (barWidth + gap)
            val top = (size.height - barH) / 2f
            drawRoundRect(
                color = color.copy(alpha = if (active) 0.9f else 0.35f),
                topLeft = Offset(left, top),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun VoiceStatusChip(
    status: VoiceStatus,
    modifier: Modifier = Modifier
) {
    val dotColor = when (status) {
        VoiceStatus.READY -> ShinaSuccess
        VoiceStatus.LISTENING -> MaterialTheme.colorScheme.primary
        VoiceStatus.PROCESSING -> MaterialTheme.colorScheme.secondary
        VoiceStatus.SPEAKING -> MaterialTheme.colorScheme.tertiary
        VoiceStatus.RECONNECTING -> ShinaWarning
        VoiceStatus.ERROR -> ShinaError
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = status.persianLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ModelPill(
    modelId: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shortName = when (modelId) {
        "gemini-4-hydrogen" -> "Gemini 4 Hydrogen"
        "gemini-3.8-flash" -> "Gemini 3.8 Flash"
        "gemini-3.5-flash-lite" -> "Flash-Lite"
        else -> modelId
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "مدل فعال",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = shortName,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.fillMaxWidth().padding(32.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp).alpha(0.9f)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
