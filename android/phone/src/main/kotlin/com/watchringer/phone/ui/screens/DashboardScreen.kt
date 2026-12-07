package com.watchringer.phone.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.watchringer.core.FreshnessStatus
import com.watchringer.core.OperationMode
import com.watchringer.core.PauseReason
import com.watchringer.core.RingerProfile
import com.watchringer.core.WearState
import com.watchringer.phone.controller.PhoneUiState
import com.watchringer.phone.ui.components.OneUICard
import com.watchringer.phone.ui.components.OneUIInnerContainer
import com.watchringer.phone.ui.components.StatusBadge
import com.watchringer.phone.ui.components.StatusType
import com.watchringer.phone.ui.theme.ButtonShape
import com.watchringer.phone.ui.theme.DialogShape

@Composable
fun DashboardScreen(
    uiState: PhoneUiState,
    onSelectMode: (OperationMode) -> Unit,
    onStopAndRestore: () -> Unit,
    onResumeManualYield: () -> Unit,
    onManualPing: () -> Unit,
    onRefreshHfp: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenPairingTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showActiveGateDialog by remember { mutableStateOf(false) }

    val auto = uiState.automation
    val settings = uiState.settings
    val hasBoundWatchWithHfp = settings.boundWatches.any { it.hfpKey.isNotBlank() }
    val ohealthGateSatisfied = !settings.hasAnyOnePlusWatch || settings.ohealthConfirmed
    val canEnableActive = uiState.bluetoothPermissionGranted &&
        hasBoundWatchWithHfp &&
        ohealthGateSatisfied &&
        settings.testCallConfirmed

    val activeWatch = auto.activeWatch
    val activeNearby = activeWatch?.nodeId?.let { it in uiState.nearbyNodeIds }
        ?: settings.boundWatches.any { it.nodeId in uiState.nearbyNodeIds }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (auto.manualYieldActive || auto.lastError != null ||
            auto.pauseReason == PauseReason.MULTI_HFP_CONFLICT ||
            auto.pauseReason == PauseReason.UNEXPECTED_DND_SIDE_EFFECT
        ) {
            OneUICard(
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                auto.lastError != null -> auto.lastError!!

                                auto.manualYieldActive ->
                                    "Управление уступлено пользователю: профиль или DND изменены вручную."

                                auto.pauseReason == PauseReason.MULTI_HFP_CONFLICT ->
                                    "Подключено ещё одно HFP-устройство (гарнитура/вторые часы): приглушение на паузе."

                                else -> "Автоматизация на паузе (${auto.pauseReason.name})."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                if (auto.manualYieldActive) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onResumeManualYield,
                        shape = ButtonShape
                    ) {
                        Text("Возобновить в этом сеансе")
                    }
                }
            }
        }

        // 1. Mode Selection Card
        OneUICard {
            Text(
                text = "Режим работы",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when (settings.mode) {
                    OperationMode.OFF ->
                        "Утилита выключена и не влияет на звук и звонки."

                    OperationMode.OBSERVATION ->
                        "Диагностическое наблюдение: автомат решений работает, но звук телефона не меняется."

                    OperationMode.ACTIVE ->
                        "Рабочий режим: переводит телефон в штатный «Без звука», когда выбранные часы " +
                            "надеты и готовы принимать звонки по HFP."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            val modes = listOf(
                OperationMode.OFF to "Выкл",
                OperationMode.OBSERVATION to "Наблюдение",
                OperationMode.ACTIVE to "Рабочий"
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, (mode, label) ->
                    SegmentedButton(
                        selected = settings.mode == mode,
                        onClick = {
                            if (mode == OperationMode.ACTIVE && !canEnableActive) {
                                showActiveGateDialog = true
                            } else {
                                onSelectMode(mode)
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size)
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }

            if (settings.mode == OperationMode.OBSERVATION) {
                Spacer(modifier = Modifier.height(12.dp))
                OneUIInnerContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ожидаемое действие автомата",
                            style = MaterialTheme.typography.titleSmall
                        )
                        StatusBadge(
                            text = if (auto.observationWouldMute) "Приглушил бы" else "Оставил бы звук",
                            type = if (auto.observationWouldMute) StatusType.SUCCESS else StatusType.NEUTRAL
                        )
                    }
                }
            }
        }

        // 2. Device Pair Pulse Card
        OneUICard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Watch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Пара устройств",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
                TextButton(onClick = onOpenPairingTab) {
                    Text(if (settings.boundWatches.isEmpty()) "Привязать" else "Часы (${settings.boundWatches.size})")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OneUIInnerContainer {
                MetricRow(
                    label = "Активные часы",
                    value = when {
                        activeWatch != null -> activeWatch.displayName
                        settings.boundWatches.isEmpty() -> "Не привязаны"
                        else -> "Ожидание (привязано: ${settings.boundWatches.size})"
                    }
                )
                MetricRow(
                    label = "Транспорт узла",
                    value = when {
                        settings.boundWatches.isEmpty() -> "—"
                        activeNearby -> "Bluetooth рядом (Nearby)"
                        else -> "Нет рядом / только облако"
                    }
                )
                MetricRow(
                    label = "Датчик ношения (34)",
                    value = when (auto.watchState) {
                        WearState.WORN -> "Надеты (WORN)"
                        WearState.OFF_WRIST -> "Сняты (OFF_WRIST)"
                        WearState.UNKNOWN -> "Неизвестно (UNKNOWN)"
                    }
                )
                val freshnessAge = auto.lastConfirmedWornElapsedMs?.let { confirmed ->
                    ((SystemClock.elapsedRealtime() - confirmed).coerceAtLeast(0L) / 1000L)
                }
                MetricRow(
                    label = "Свежесть подтверждения",
                    value = when (auto.freshnessStatus) {
                        FreshnessStatus.FRESH -> "Свежее (${freshnessAge ?: 0} с назад)"
                        FreshnessStatus.AWAITING_CHALLENGE -> "Ожидание ответа challenge…"
                        FreshnessStatus.EXPIRED -> "Истекло (>20 с)"
                        FreshnessStatus.IDLE -> "Нет активного подтверждения"
                    }
                )
                MetricRow(
                    label = "HFP-устройство",
                    value = when {
                        activeWatch != null -> {
                            val name = activeWatch.hfpDisplayName.ifBlank { activeWatch.displayName }
                            if (auto.hfpAvailable) "$name · Подключено" else "$name · Недоступно"
                        }

                        hasBoundWatchWithHfp -> if (auto.hfpAvailable) "Готово" else "Нет подключения"

                        else -> "Не выбрано"
                    }
                )
                if (auto.otherHfpDevicesCount > 0) {
                    MetricRow(
                        label = "Другие HFP-устройства",
                        value = "${auto.otherHfpDevicesCount} активн."
                    )
                }
            }
        }

        // 3. Phone Audio & Emergency Restore Card
        OneUICard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (auto.isOwnedMuted) {
                        Icons.Default.NotificationsOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Звук телефона",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OneUIInnerContainer {
                MetricRow(
                    label = "Текущий профиль",
                    value = when (auto.systemAudio.ringerMode) {
                        RingerProfile.NORMAL -> "Звук (громкость ${auto.systemAudio.ringVolume})"
                        RingerProfile.VIBRATE -> "Вибрация"
                        RingerProfile.SILENT -> "Без звука"
                    }
                )
                MetricRow(
                    label = "Системный DND",
                    value = if (auto.systemAudio.dndActive) "Включён пользователем" else "Выключен"
                )
                MetricRow(
                    label = "Владение утилиты",
                    value = if (auto.isOwnedMuted) {
                        "Активно (исходный: ${auto.ownership?.originalProfile?.name})"
                    } else {
                        "Нет (профиль принадлежит пользователю)"
                    }
                )
                MetricRow(
                    label = "Причина / статус",
                    value = formatPauseReason(auto.pauseReason)
                )
                MetricRow(
                    label = "Последнее действие",
                    value = auto.lastAction
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onStopAndRestore,
                modifier = Modifier.fillMaxWidth(),
                shape = ButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Icon(
                    imageVector = Icons.Default.StopCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Остановить и вернуть звук")
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Если приложение было принудительно остановлено (Force stop), " +
                    "верните звук штатным переключателем «Звук» в шторке Samsung.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 4. Quick Diagnostics Card
        OneUICard {
            Text(
                text = "Быстрые проверки",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onManualPing,
                    enabled = settings.boundWatches.isNotEmpty(),
                    shape = ButtonShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Тест связи", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onRefreshHfp,
                    shape = ButtonShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.BluetoothConnected, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Обновить HFP", maxLines = 1)
                }
            }

            if (uiState.lastPingStatus != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Пинг: ${uiState.lastPingStatus}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenWizard,
                shape = ButtonShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Мастер настройки и проверки")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showActiveGateDialog) {
        val missing = buildList {
            if (!uiState.bluetoothPermissionGranted) add("• Разрешение Bluetooth (BLUETOOTH_CONNECT)")
            if (!hasBoundWatchWithHfp) add("• Привязка хотя бы одних часов (Data Layer + Bluetooth HFP)")
            if (settings.hasAnyOnePlusWatch && !settings.ohealthConfirmed) {
                add("• Подтверждение, что в OHealth выключено приглушение рингтона для OnePlus Watch")
            }
            if (!settings.testCallConfirmed) add("• Отметка о пройденном контрольном звонке")
        }
        AlertDialog(
            onDismissRequest = { showActiveGateDialog = false },
            shape = DialogShape,
            title = { Text("Перед включением рабочего режима") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Для безопасного переключения звука выполните пункты на вкладке «Часы»:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    missing.forEach { item ->
                        Text(text = item, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showActiveGateDialog = false
                        onOpenPairingTab()
                    },
                    shape = ButtonShape
                ) {
                    Text("Перейти к настройке")
                }
            },
            dismissButton = {
                TextButton(onClick = { showActiveGateDialog = false }) {
                    Text("Закрыть")
                }
            }
        )
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.48f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.52f)
        )
    }
}

private fun formatPauseReason(reason: PauseReason): String = when (reason) {
    PauseReason.NONE -> "Активно"
    PauseReason.MODE_OFF -> "Выключено"
    PauseReason.OBSERVATION_ONLY -> "Режим наблюдения (без изменения звука)"
    PauseReason.MISSING_PERMISSIONS -> "Нет нужных разрешений"
    PauseReason.WATCH_NOT_BOUND -> "Часы или HFP не привязаны"
    PauseReason.OHEALTH_UNCONFIRMED -> "Не подтверждена настройка OHealth (OnePlus)"
    PauseReason.TEST_CALL_UNCONFIRMED -> "Не отмечен контрольный звонок"
    PauseReason.HFP_UNAVAILABLE -> "HFP активных часов недоступен"
    PauseReason.MULTI_HFP_CONFLICT -> "Пауза: подключено второе HFP-устройство"
    PauseReason.WATCH_OFF_WRIST -> "Часы сняты с руки"
    PauseReason.WATCH_UNKNOWN -> "Состояние датчика неизвестно"
    PauseReason.FRESHNESS_EXPIRED -> "Истёк срок свежести подтверждения"
    PauseReason.ALREADY_SILENT_OR_VIBRATE -> "Телефон уже в «Вибрации» или «Без звука»"
    PauseReason.USER_DND_ACTIVE -> "Активен пользовательский DND"
    PauseReason.MANUAL_USER_YIELD -> "Уступлено пользователю"
    PauseReason.UNEXPECTED_DND_SIDE_EFFECT -> "Остановлено: неожиданно затронут DND"
    PauseReason.AUDIO_API_ERROR -> "Ошибка системного AudioManager"
    PauseReason.STOPPING -> "Остановка и возврат звука…"
}
