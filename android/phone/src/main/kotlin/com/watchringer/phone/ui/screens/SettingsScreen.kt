package com.watchringer.phone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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

@Composable
fun SettingsScreen(
    uiState: PhoneUiState,
    onRequestBluetoothPermission: () -> Unit,
    onRequestNotificationsPermission: () -> Unit,
    onOpenDndPolicySettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onPauseOnMultiHfpChange: (Boolean) -> Unit,
    onAppearanceChange: (themeMode: String, amoledDark: Boolean, dynamicColor: Boolean) -> Unit,
    onOpenWizard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val dndPolicyGranted = uiState.automation.systemAudio.dndPolicyAccessGranted

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Permissions & Samsung Background Survival
        OneUICard {
            Text(
                text = "Разрешения и фоновая работа",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(10.dp))

            PermissionItem(
                title = "Bluetooth (BLUETOOTH_CONNECT)",
                subtitle = "Проверка профиля HFP для привязанных часов Wear OS",
                granted = uiState.bluetoothPermissionGranted,
                actionLabel = "Выдать",
                onAction = onRequestBluetoothPermission
            )
            Spacer(modifier = Modifier.height(8.dp))

            PermissionItem(
                title = "Уведомления (POST_NOTIFICATIONS)",
                subtitle = "Постоянный статус и кнопка возврата звука в шторке",
                granted = uiState.notificationsPermissionGranted,
                actionLabel = "Выдать",
                onAction = onRequestNotificationsPermission
            )
            Spacer(modifier = Modifier.height(8.dp))

            OneUIInnerContainer {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Доступ к политике «Не беспокоить» (опционально)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Открывайте только если One UI 9 требует этот доступ для " +
                                "AudioManager.setRingerMode(SILENT). Приложение НЕ меняет сам DND.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(
                        text = if (dndPolicyGranted) "Есть" else "Нет",
                        type = if (dndPolicyGranted) StatusType.SUCCESS else StatusType.NEUTRAL
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenDndPolicySettings,
                    shape = ButtonShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Открыть экран доступа к режиму звука")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onOpenBatterySettings,
                shape = ButtonShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Батарея Samsung → Без ограничений")
            }
        }

        // 2. Safety & Behavior
        OneUICard {
            Text(
                text = "Безопасность и поведение",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Пауза при другой HFP-гарнитуре / вторых часах",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "Приостанавливает приглушение, если одновременно подключено ещё одно HFP-устройство.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.pauseOnMultiHfp,
                    onCheckedChange = onPauseOnMultiHfpChange
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            OneUIInnerContainer {
                Text(
                    text = "Параметры свежести и влияния на уведомления",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text =
                        "• Подтверждение свежести (nonce): каждые 8 с, истечение через 20 с " +
                            "по монотонным часам телефона.\n" +
                            "• Стабилизация надевания: 1 с; снятие (OFF_WRIST) и потеря HFP возвращают звук сразу.\n" +
                            "• Системный режим Samsung «Без звука» (RINGER_MODE_SILENT) может " +
                            "также приглушать обычные звуки уведомлений.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onOpenWizard,
                shape = ButtonShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Запустить Мастер настройки")
            }
        }

        // 3. Appearance (SubFilterAndroid One UI 9 style)
        OneUICard {
            Text(
                text = "Внешний вид",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(10.dp))

            val themes = listOf("SYSTEM" to "Системная", "LIGHT" to "Светлая", "DARK" to "Тёмная")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                themes.forEachIndexed { index, (key, label) ->
                    SegmentedButton(
                        selected = settings.themeMode == key,
                        onClick = { onAppearanceChange(key, settings.amoledDark, settings.dynamicColor) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = themes.size)
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("AMOLED чёрный", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Чисто чёрный фон в тёмной теме",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.amoledDark,
                    onCheckedChange = { onAppearanceChange(settings.themeMode, it, settings.dynamicColor) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Динамические цвета (Material You)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Палитра из обоев One UI 9 или фирменный акцент Cobalt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.dynamicColor,
                    onCheckedChange = { onAppearanceChange(settings.themeMode, settings.amoledDark, it) }
                )
            }
        }

        // 4. Honest OS Limitations Card
        OneUICard {
            Text(
                text = "Ограничения ОС Android",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text =
                    "• При обычном перезапуске или перезагрузке незакрытая запись журнала " +
                        "владения обрабатывается автоматически при первом разрешённом запуске.\n" +
                        "• После Force stop, удаления приложения или отзыва разрешений Android " +
                        "не гарантирует автовозврат звука — используйте переключатель «Звук».\n" +
                        "• Приложение не использует интернет, ADB, root, Shizuku, журнал звонков, " +
                        "контакты или чтение уведомлений.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun PermissionItem(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    OneUIInnerContainer {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (granted) {
                StatusBadge(text = "Выдано", type = StatusType.SUCCESS)
            } else {
                FilledTonalButton(onClick = onAction, shape = ButtonShape) {
                    Text(actionLabel)
                }
            }
        }
    }
}
