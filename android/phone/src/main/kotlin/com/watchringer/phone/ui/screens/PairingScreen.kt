package com.watchringer.phone.ui.screens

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
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.watchringer.phone.controller.PhoneUiState
import com.watchringer.phone.ui.components.OneUICard
import com.watchringer.phone.ui.components.OneUIInnerContainer
import com.watchringer.phone.ui.components.StatusBadge
import com.watchringer.phone.ui.components.StatusType
import com.watchringer.phone.ui.theme.ButtonShape
import com.watchringer.phone.wear.DiscoveredWatchNode

@Composable
fun PairingScreen(
    uiState: PhoneUiState,
    onRefreshNodes: () -> Unit,
    onStartPairNode: (DiscoveredWatchNode) -> Unit,
    onCancelPair: () -> Unit,
    onRefreshHfp: () -> Unit,
    onBindHfpToWatch: (nodeId: String, address: String, name: String) -> Unit,
    onToggleOnePlusOHealth: (nodeId: String, isOnePlus: Boolean) -> Unit,
    onRemoveWatch: (nodeId: String) -> Unit,
    onClearAllBindings: () -> Unit,
    onOhealthConfirmedChange: (Boolean) -> Unit,
    onTestCallConfirmedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val watches = settings.boundWatches
    var targetHfpWatchNodeId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(watches) {
        if (targetHfpWatchNodeId == null || watches.none { it.nodeId == targetHfpWatchNodeId }) {
            targetHfpWatchNodeId = watches.firstOrNull { it.hfpKey.isBlank() }?.nodeId
                ?: watches.firstOrNull()?.nodeId
        }
    }

    val targetHfpWatch = watches.firstOrNull { it.nodeId == targetHfpWatchNodeId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Bound Trusted Watches Card (supports multiple watches: OnePlus Watch 4, TicWatch Pro 5, etc.)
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
                    Icon(Icons.Default.Watch, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Доверенные часы (${watches.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
                if (watches.isNotEmpty()) {
                    TextButton(onClick = onClearAllBindings) {
                        Text("Сбросить все")
                    }
                }
            }

            Text(
                text = "Можно добавить несколько часов Wear OS (например, OnePlus Watch 4 и TicWatch Pro 5). " +
                    "Активными автоматически становятся те часы, которые сейчас надеты и подключены по HFP.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (watches.isEmpty()) {
                OneUIInnerContainer {
                    Text(
                        text = "Часы ещё не привязаны. Найдите узел ниже и подтвердите 6-значный код на экране часов.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    watches.forEach { watch ->
                        val isActive = uiState.automation.activeWatchNodeId == watch.nodeId
                        val isNearby = watch.nodeId in uiState.nearbyNodeIds
                        val isHfpConnected = watch.hfpKey.isNotBlank() &&
                            uiState.hfp.connectedAddresses.any { it.equals(watch.hfpKey, ignoreCase = true) }
                        val isSelectedForHfp = targetHfpWatchNodeId == watch.nodeId

                        OneUIInnerContainer(
                            containerColor = if (isSelectedForHfp) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            onClick = { targetHfpWatchNodeId = watch.nodeId }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = watch.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Text(
                                        text = if (watch.hfpKey.isNotBlank()) {
                                            "HFP: ${watch.hfpDisplayName.ifBlank {
                                                "Выбрано"
                                            }} (…${watch.hfpKey.takeLast(5)})"
                                        } else {
                                            "HFP не выбран — выберите устройство в блоке ниже"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (watch.hfpKey.isBlank()) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                IconButton(onClick = { onRemoveWatch(watch.nodeId) }) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Удалить часы"
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isActive) {
                                    StatusBadge(text = "Активны", type = StatusType.SUCCESS, showPulse = true)
                                }
                                StatusBadge(
                                    text = if (isNearby) "Nearby BT" else "Не рядом",
                                    type = if (isNearby) StatusType.SUCCESS else StatusType.NEUTRAL
                                )
                                StatusBadge(
                                    text = when {
                                        watch.hfpKey.isBlank() -> "Нет HFP"
                                        isHfpConnected -> "HFP ОК"
                                        else -> "HFP откл."
                                    },
                                    type = when {
                                        watch.hfpKey.isBlank() -> StatusType.ERROR
                                        isHfpConnected -> StatusType.SUCCESS
                                        else -> StatusType.WARNING
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Часы OnePlus (требуют проверку OHealth)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = watch.isOnePlusOHealth,
                                    onCheckedChange = { onToggleOnePlusOHealth(watch.nodeId, it) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Discover & Add Watch Node via Data Layer + 6-digit code
        OneUICard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "1. Добавить часы (Data Layer)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                TextButton(onClick = onRefreshNodes) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Найти")
                }
            }

            Text(
                text = "Подтвердите 6-значный код на экране часов, чтобы добавить их в список доверенных.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            val pending = uiState.pendingPair
            if (pending != null) {
                OneUIInnerContainer(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "Подтвердите код на часах (${pending.targetNodeName})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${pending.code.substring(0, 3)} ${pending.code.substring(3)}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Откройте WatchRinger на часах и нажмите «Подтвердить», если код совпадает.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = onCancelPair, shape = ButtonShape) {
                        Text("Отменить")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (uiState.discoveredNodes.isEmpty()) {
                OneUIInnerContainer {
                    Text(
                        text = "Узлы Wear OS не найдены. Убедитесь, что WatchRinger установлен на часы " +
                            "с той же подписью и включён Bluetooth.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.discoveredNodes.forEach { node ->
                        val isBound = watches.any { it.nodeId == node.id }
                        OneUIInnerContainer {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = node.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusBadge(
                                            text = if (node.isNearby) "Nearby BT" else "Только облако",
                                            type = if (node.isNearby) StatusType.SUCCESS else StatusType.WARNING
                                        )
                                        if (node.hasSensorCapability) {
                                            StatusBadge(text = "Sensor v1", type = StatusType.SUCCESS)
                                        }
                                    }
                                }
                                if (isBound) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Добавлено",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    FilledTonalButton(
                                        onClick = { onStartPairNode(node) },
                                        shape = ButtonShape
                                    ) {
                                        Text("Добавить")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Bluetooth HFP Device Binding Card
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
                    Icon(Icons.Default.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "2. Bluetooth HFP (звонки)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
                TextButton(onClick = onRefreshHfp) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Обновить")
                }
            }

            Text(
                text = if (targetHfpWatch != null) {
                    "Выберите HFP-устройство для часов «${targetHfpWatch.displayName}» " +
                        "(нажмите на карточку нужных часов выше, чтобы переключить выбор)."
                } else {
                    "Сначала добавьте часы в блоке 1, затем выберите соответствующее им HFP-устройство."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (!uiState.bluetoothPermissionGranted) {
                OneUIInnerContainer {
                    Text(
                        text = "Требуется разрешение BLUETOOTH_CONNECT (выдайте его на вкладке «Настройки»).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else if (uiState.hfp.bondedDevices.isEmpty()) {
                OneUIInnerContainer {
                    Text(
                        text = "Сопряжённые Bluetooth-устройства не найдены или Bluetooth выключен.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.hfp.bondedDevices.forEach { dev ->
                        val assignedToTarget = targetHfpWatch != null &&
                            dev.address.equals(targetHfpWatch.hfpKey, ignoreCase = true)
                        OneUIInnerContainer(
                            onClick = if (targetHfpWatch != null) {
                                { onBindHfpToWatch(targetHfpWatch.nodeId, dev.address, dev.displayName) }
                            } else {
                                null
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                    Text(
                                        text = "Окончание: …${dev.maskedSuffix}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatusBadge(
                                        text = if (dev.isHfpConnected) "HFP подключён" else "Нет HFP",
                                        type = if (dev.isHfpConnected) StatusType.SUCCESS else StatusType.NEUTRAL
                                    )
                                    if (assignedToTarget) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Выбрано",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Control Call Verification & OnePlus-Only OHealth Card
        OneUICard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PhoneInTalk, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = if (settings.hasAnyOnePlusWatch) {
                        "3. OHealth (OnePlus) и контрольный вызов"
                    } else {
                        "3. Контрольный вызов"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (settings.hasAnyOnePlusWatch) {
                OneUIInnerContainer(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "Важно для часов OnePlus с OHealth на One UI 9",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Откройте OHealth и вручную ВЫКЛЮЧИТЕ «Отключить рингтон входящих вызовов " +
                            "на телефоне». Если при звонке телефон молчит и OnePlus Watch не вибрируют — " +
                            "причина почти наверняка в снова включённой опции OHealth.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = settings.ohealthConfirmed,
                        onCheckedChange = onOhealthConfirmedChange
                    )
                    Text(
                        text = "Я выключил(а) приглушение звонков в OHealth для OnePlus Watch",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                OneUIInnerContainer {
                    Text(
                        text = "Для выбранных часов Wear OS (например, TicWatch Pro 5) дополнительная " +
                            "проверка OHealth не требуется. Убедитесь контрольным вызовом, что при " +
                            "режиме «Без звука» на телефоне часы штатно вибрируют.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = settings.testCallConfirmed,
                    onCheckedChange = onTestCallConfirmedChange
                )
                Text(
                    text = "Контрольный звонок в режиме «Без звука» проверен: " +
                        "телефон молчит, часы вибрируют",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onRefreshNodes,
                shape = ButtonShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Проверить состояние часов")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}
