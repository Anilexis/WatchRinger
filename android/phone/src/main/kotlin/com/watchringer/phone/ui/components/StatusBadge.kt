package com.watchringer.phone.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.watchringer.phone.ui.theme.ChipShape
import com.watchringer.phone.ui.theme.WatchRingerTheme

enum class StatusType {
    SUCCESS,
    WARNING,
    ERROR,
    NEUTRAL
}

@Composable
fun StatusDot(type: StatusType, modifier: Modifier = Modifier, size: Dp = 8.dp, pulsing: Boolean = false) {
    val statusColors = WatchRingerTheme.statusColors
    val dotColor = when (type) {
        StatusType.SUCCESS -> statusColors.success
        StatusType.WARNING -> statusColors.warning
        StatusType.ERROR -> statusColors.error
        StatusType.NEUTRAL -> statusColors.neutral
    }

    val scale by if (pulsing) {
        val infiniteTransition = rememberInfiniteTransition(label = "StatusDotPulse")
        infiniteTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "DotScale"
        )
    } else {
        rememberUpdatedState(1f)
    }

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(dotColor)
    )
}

@Composable
fun StatusBadge(text: String, type: StatusType, modifier: Modifier = Modifier, showPulse: Boolean = false) {
    val statusColors = WatchRingerTheme.statusColors
    val baseColor = when (type) {
        StatusType.SUCCESS -> statusColors.success
        StatusType.WARNING -> statusColors.warning
        StatusType.ERROR -> statusColors.error
        StatusType.NEUTRAL -> statusColors.neutral
    }

    Surface(
        modifier = modifier,
        shape = ChipShape,
        color = baseColor.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusDot(type = type, size = 8.dp, pulsing = showPulse)
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                ),
                color = baseColor
            )
        }
    }
}
