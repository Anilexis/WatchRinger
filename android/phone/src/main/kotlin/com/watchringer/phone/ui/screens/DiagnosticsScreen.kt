package com.watchringer.phone.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.watchringer.core.DiagnosticEntry
import com.watchringer.core.LogCategory
import com.watchringer.phone.controller.PhoneUiState
import com.watchringer.phone.ui.components.OneUICard
import com.watchringer.phone.ui.components.OneUIInnerContainer
import com.watchringer.phone.ui.components.StatusBadge
import com.watchringer.phone.ui.components.StatusType
import com.watchringer.phone.ui.theme.ButtonShape
import com.watchringer.phone.ui.theme.DialogShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    uiState: PhoneUiState,
    onExportPreview: () -> String,
    onCopyText: (String) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<LogCategory?>(null) }
    var previewText by remember { mutableStateOf<String?>(null) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    val filtered = remember(uiState.logs, selectedCategory) {
        if (selectedCategory == null) {
            uiState.logs
        } else {
            uiState.logs.filter { it.category == selectedCategory }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OneUICard {
            Text(
                text = "Локальный обезличенный журнал",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Хранит только время, класс события, причину, свежесть (мс) и результат API. " +
                    "Без номеров, MAC, серийников и содержимого уведомлений.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { previewText = onExportPreview() },
                    shape = ButtonShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Предпросмотр экспорта", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onClearLogs,
                    shape = ButtonShape
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("Все (${uiState.logs.size})") }
            )
            LogCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    label = { Text(cat.name) }
                )
            }
        }

        if (filtered.isEmpty()) {
            OneUICard {
                Text(
                    text = "Событий пока нет.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { entry ->
                    DiagnosticRowCard(entry = entry, timeFormatter = timeFormatter)
                }
            }
        }
    }

    val preview = previewText
    if (preview != null) {
        AlertDialog(
            onDismissRequest = { previewText = null },
            shape = DialogShape,
            title = { Text("Предпросмотр экспорта журнала") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCopyText(preview)
                        previewText = null
                    },
                    shape = ButtonShape
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Скопировать")
                }
            },
            dismissButton = {
                TextButton(onClick = { previewText = null }) {
                    Text("Закрыть")
                }
            }
        )
    }
}

@Composable
private fun DiagnosticRowCard(entry: DiagnosticEntry, timeFormatter: SimpleDateFormat) {
    val badgeType = when {
        entry.apiResult == "ERROR" || entry.event.contains("FAIL") || entry.event.contains("REJECT") ->
            StatusType.ERROR

        entry.event.contains("EXPIRED") || entry.event.contains("YIELD") || entry.event.contains("UNAVAILABLE") ->
            StatusType.WARNING

        entry.event.contains("CONFIRMED") || entry.event.contains("OK") ->
            StatusType.SUCCESS

        else -> StatusType.NEUTRAL
    }

    OneUIInnerContainer {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(text = entry.category.name, type = badgeType)
            Text(
                text = timeFormatter.format(Date(entry.timestampMs)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = entry.event,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
        )
        val details = buildString {
            append(entry.reason)
            if (entry.freshnessMs != null) append(" · ${entry.freshnessMs} мс")
            if (!entry.apiResult.isNullOrBlank()) append(" · API=${entry.apiResult}")
        }
        if (details.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = details,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
