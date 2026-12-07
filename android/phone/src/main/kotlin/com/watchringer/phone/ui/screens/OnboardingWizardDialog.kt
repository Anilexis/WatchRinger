package com.watchringer.phone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.watchringer.phone.controller.PhoneUiState
import com.watchringer.phone.ui.components.StatusBadge
import com.watchringer.phone.ui.components.StatusType
import com.watchringer.phone.ui.theme.ButtonShape
import com.watchringer.phone.ui.theme.DialogShape

@Composable
fun OnboardingWizardDialog(
    uiState: PhoneUiState,
    onRequestBluetooth: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOhealthConfirmedChange: (Boolean) -> Unit,
    onGoToPairing: () -> Unit,
    onFinish: (startObservation: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = DialogShape,
        title = {
            Column {
                Text(
                    text = when (step) {
                        0 -> "Мастер WatchRinger · 1/4"
                        1 -> "Разрешения · 2/4"
                        2 -> "Привязка часов Wear OS · 3/4"
                        else -> "Готово к наблюдению · 4/4"
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (step) {
                    0 -> {
                        Text(
                            text = "WatchRinger переводит телефон в штатный «Без звука», когда " +
                                "выбранные часы Wear OS (например, OnePlus Watch 4 или TicWatch Pro 5) " +
                                "надеты и готовы принимать звонки по HFP, а часы вибрируют штатно.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Управление звуком выключено по умолчанию. " +
                                "Сначала проверьте связку в режиме «Наблюдение» и контрольным вызовом.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    1 -> {
                        Text(
                            text = "Для работы нужны только базовые разрешения — без доступа " +
                                "к звонкам, контактам, микрофону или геолокации.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Bluetooth HFP", style = MaterialTheme.typography.titleSmall)
                            if (uiState.bluetoothPermissionGranted) {
                                StatusBadge("Выдано", StatusType.SUCCESS)
                            } else {
                                FilledTonalButton(onClick = onRequestBluetooth, shape = ButtonShape) {
                                    Text("Выдать")
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Уведомления статуса", style = MaterialTheme.typography.titleSmall)
                            if (uiState.notificationsPermissionGranted) {
                                StatusBadge("Выдано", StatusType.SUCCESS)
                            } else {
                                FilledTonalButton(onClick = onRequestNotifications, shape = ButtonShape) {
                                    Text("Выдать")
                                }
                            }
                        }
                    }

                    2 -> {
                        Text(
                            text = "1. На вкладке «Часы» добавьте нужные часы Wear OS по 6-значному коду " +
                                "и выберите для них HFP-устройство.\n" +
                                "2. Только для часов OnePlus с OHealth: выключите в OHealth «Отключить " +
                                "рингтон входящих вызовов на телефоне».",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = uiState.settings.ohealthConfirmed,
                                onCheckedChange = onOhealthConfirmedChange
                            )
                            Text(
                                text = "Для OnePlus Watch: приглушение звонков в OHealth выключено",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onFinish(false)
                                onGoToPairing()
                            },
                            shape = ButtonShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Открыть вкладку «Часы» сейчас")
                        }
                    }

                    else -> {
                        Text(
                            text = "Рекомендуется начать в режиме «Наблюдение»: автомат будет " +
                                "отслеживать датчик 34 и HFP без изменения звука телефона.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "После проверки контрольным звонком вы сможете явно включить " +
                                "«Рабочий» режим на главной вкладке.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (step < 3) {
                Button(onClick = { step += 1 }, shape = ButtonShape) {
                    Text("Далее")
                }
            } else {
                Button(onClick = { onFinish(true) }, shape = ButtonShape) {
                    Text("Запустить наблюдение")
                }
            }
        },
        dismissButton = {
            if (step > 0) {
                TextButton(onClick = { step -= 1 }) {
                    Text("Назад")
                }
            } else {
                TextButton(onClick = { onFinish(false) }) {
                    Text("Пропустить")
                }
            }
        }
    )
}
