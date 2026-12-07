package com.watchringer.phone.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.watchringer.core.RingerProfile
import com.watchringer.core.WearState

@Composable
fun OneUITopHeader(
    title: String,
    subtitle: String,
    running: Boolean,
    onToggleRunning: () -> Unit,
    modifier: Modifier = Modifier,
    statusRow: (@Composable RowScope.() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FilledIconButton(
                onClick = onToggleRunning,
                modifier = Modifier.size(60.dp),
                shape = RoundedCornerShape(20.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (running) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (running) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            ) {
                Icon(
                    imageVector = if (running) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (running) "Остановить и вернуть звук" else "Включить наблюдение",
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        if (statusRow != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = statusRow
            )
        }
    }
}

@Composable
fun WatchTrafficLightRow(
    wearState: WearState,
    hfpAvailable: Boolean,
    isOwnedMuted: Boolean,
    ringerProfile: RingerProfile,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val (watchText, watchType) = when (wearState) {
            WearState.WORN -> "Часы: Надеты" to StatusType.SUCCESS
            WearState.OFF_WRIST -> "Часы: Сняты" to StatusType.WARNING
            WearState.UNKNOWN -> "Часы: Нет" to StatusType.NEUTRAL
        }
        StatusBadge(
            text = watchText,
            type = watchType,
            showPulse = wearState == WearState.WORN
        )
        StatusBadge(
            text = if (hfpAvailable) "HFP: ОК" else "HFP: Нет",
            type = if (hfpAvailable) StatusType.SUCCESS else StatusType.WARNING
        )
        val (audioText, audioType) = when {
            isOwnedMuted -> "Звук: Авто-тихо" to StatusType.SUCCESS
            ringerProfile == RingerProfile.NORMAL -> "Звук: Обычный" to StatusType.NEUTRAL
            ringerProfile == RingerProfile.VIBRATE -> "Звук: Вибро" to StatusType.WARNING
            else -> "Звук: Тихо" to StatusType.WARNING
        }
        StatusBadge(text = audioText, type = audioType)
    }
}
