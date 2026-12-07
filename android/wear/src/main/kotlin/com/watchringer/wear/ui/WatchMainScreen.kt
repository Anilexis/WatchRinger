package com.watchringer.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TitleCard
import com.watchringer.core.WearState
import com.watchringer.wear.controller.WatchUiState
import com.watchringer.wear.ui.theme.WatchStatusError
import com.watchringer.wear.ui.theme.WatchStatusNeutral
import com.watchringer.wear.ui.theme.WatchStatusSuccess
import com.watchringer.wear.ui.theme.WatchStatusWarning

@Composable
fun WatchMainScreen(
    uiState: WatchUiState,
    onToggleMonitoring: (Boolean) -> Unit,
    onPushStatus: () -> Unit,
    onRespondPair: (Boolean) -> Unit
) {
    val listState = rememberScalingLazyListState()

    val (stateLabel, stateColor) = when (uiState.sensorState) {
        WearState.WORN -> "Надеты" to WatchStatusSuccess
        WearState.OFF_WRIST -> "Сняты" to WatchStatusWarning
        WearState.UNKNOWN -> "Неизвестно" to WatchStatusNeutral
    }

    AppScaffold {
        ScreenScaffold(
            scrollState = listState,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 22.dp),
            edgeButton = {
                EdgeButton(onClick = onPushStatus) {
                    Text(text = "Отправить статус", maxLines = 1)
                }
            }
        ) { contentPadding ->
            ScalingLazyColumn(
                state = listState,
                contentPadding = contentPadding,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    ListHeader {
                        Text(
                            text = "WatchRinger",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Pending 6-digit pairing confirmation card (highest priority when active)
                val pending = uiState.pendingPair
                if (pending != null) {
                    item {
                        TitleCard(
                            onClick = {},
                            title = { Text("Код привязки") }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "${pending.code.substring(0, 3)} ${pending.code.substring(3)}",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { onRespondPair(true) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Подтвердить")
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                FilledTonalButton(
                                    onClick = { onRespondPair(false) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Отклонить")
                                }
                            }
                        }
                    }
                }

                // Hero Wear State & Sensor 34 Status Card
                item {
                    TitleCard(
                        onClick = onPushStatus,
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(stateColor)
                                )
                                Text(
                                    text = stateLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    ) {
                        val sensorSubtitle = when {
                            !uiState.sensorPresent -> "Датчик 34 отсутствует"
                            uiState.startupTimedOut -> "Таймаут датчика (5 с)"
                            uiState.monitoringEnabled -> "Датчик 34 · seq #${uiState.seq}"
                            else -> "Датчик 34 готов (выкл)"
                        }
                        Text(
                            text = sensorSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!uiState.sensorPresent || uiState.startupTimedOut) {
                                WatchStatusError
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                // Monitoring Toggle SwitchButton
                item {
                    SwitchButton(
                        checked = uiState.monitoringEnabled,
                        onCheckedChange = onToggleMonitoring,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Наблюдение") },
                        secondaryLabel = {
                            Text(
                                text = if (uiState.foregroundRunning) "Фон активен" else "Остановлено",
                                maxLines = 1
                            )
                        }
                    )
                }

                // Connected Phone Status Card
                item {
                    val phone = uiState.phoneNode
                    TitleCard(
                        onClick = onPushStatus,
                        title = { Text(phone?.displayName ?: "Телефон не найден") }
                    ) {
                        Text(
                            text = when {
                                phone == null -> "Нет связи Data Layer"
                                phone.isNearby -> "Рядом (Bluetooth)"
                                else -> "Только облако"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (phone?.isNearby == true) WatchStatusSuccess else WatchStatusWarning
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = uiState.lastChallengeNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.lastSendStatus != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = uiState.lastSendStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
