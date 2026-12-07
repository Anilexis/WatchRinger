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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
    onSelectHfpDevice: (address: String, name: String) -> Unit,
    onClearBinding: () -> Unit,
    onOhealthConfirmedChange: (Boolean) -> Unit,
    onTestCallConfirmedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Data Layer Node Binding Card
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
                        text = "1. Узел часов (Data Layer)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
                TextButton(onClick = onRefreshNodes) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Найти")
                }
            }

            Text(
                text = "Выберите OnePlus Watch 4 и подтвердите 6-значный код на экране часов. " +
                    "Другие часы (TicWatch) не должны быть привязаны.",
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
                        text = "Откройте WatchRinger на OnePlus Watch 4 и нажмите «Подтвердить», если код совпадает.",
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
                        text = "Узлы Wear OS не найдены. Убедитесь, что приложение WatchRinger " +
                            "установлено на часы с той же подписью и включён Bluetooth.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.discoveredNodes.forEach { node ->
                        val isBound = node.id == settings.boundNodeId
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
                                        contentDescription = "Привязано",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    FilledTonalButton(
                                        onClick = { onStartPairNode(node) },
                                        shape = ButtonShape
                                    ) {
                                        Text("Связать")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Bluetooth HFP Device Binding Card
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
                text = "Явно выберите OnePlus Watch 4 из сопряжённых Bluetooth-устройств " +
                    "для отслеживания профиля BluetoothProfile.HEADSET (HFP).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (!uiState.bluetoothPermissionGranted) {
                OneUIInnerContainer {
                    Text(
                        text = "Требуется разрешение BLUETOOTH_CONNECT (выдайте его " +
                            "на вкладке «Настройки» или в Мастере).",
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
                        val selected = dev.address.equals(settings.boundHfpAddress, ignoreCase = true)
                        OneUIInnerContainer(
                            onClick = { onSelectHfpDevice(dev.address, dev.displayName) }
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
                                    if (selected) {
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

            if (settings.boundNodeId != null || settings.boundHfpAddress != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onClearBinding,
                    shape = ButtonShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Сбросить привязку часов")
                }
            }
        }

        // 3. OHealth & Control Call Verification Card
        OneUICard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PhoneInTalk, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "3. OHealth и контрольный вызов",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OneUIInnerContainer(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
            ) {
                Text(
                    text = "Важно для One UI 9 + OHealth",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Откройте OHealth и вручную ВЫКЛЮЧИТЕ опцию «Отключить рингтон " +
                        "входящих вызовов на телефоне». Если при контрольном звонке телефон молчит " +
                        "и часы НЕ вибрируют — причина почти наверняка в снова включённой опции OHealth.",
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
                    text = "Я выключил(а) приглушение звонков в OHealth",
                    style = MaterialTheme.typography.bodyMedium
                )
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
                        "телефон молчит, OnePlus Watch 4 вибрируют",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onRefreshNodes,
                shape = ButtonShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Проверить состояние пары")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}
