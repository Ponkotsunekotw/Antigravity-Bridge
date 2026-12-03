package com.diana.companion.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.diana.companion.BuildConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: DianaUiState,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onTestNotification: (Context) -> Unit,
    onTestAlarm: (Context) -> Unit,
    onTestApiConnection: (String, String) -> Unit,
    onSaveApiSettings: (String, String) -> Unit,
    onFetchModels: (String) -> Unit,
    onThemeModeChange: (String) -> Unit
) {
    var apiKey by remember(state.geminiApiKey) { mutableStateOf(state.geminiApiKey) }
    var model by remember(state.selectedModel) { mutableStateOf(state.selectedModel) }
    var showApiKey by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Diana Pocket API 與系統設定",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Gemini API 與模型設定（純手機單機）", fontWeight = FontWeight.Bold)
                Text(
                    text = state.apiStatusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Gemini API Key") },
                    placeholder = { Text("貼上 AIza... 金鑰（僅儲存在手機本機）") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "顯示或隱藏 API Key"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("使用模型 ID") },
                    placeholder = { Text("gemini-3.5-flash-lite") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    state.availableModels.take(8).forEach { candidate ->
                        FilterChip(
                            selected = model.trim() == candidate,
                            onClick = { model = candidate },
                            label = { Text(candidate) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = { onFetchModels(apiKey) },
                    enabled = !state.isBusy && apiKey.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("從 API 讀取可用模型清單")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onTestApiConnection(apiKey, model) },
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("測試連線")
                    }
                    Button(
                        onClick = { onSaveApiSettings(apiKey, model) },
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("儲存設定")
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("本機通知與鬧鐘測試", fontWeight = FontWeight.Bold)
                Text(
                    text = "通知權限：${if (hasNotificationPermission) "已允許" else "未允許"}（使用原生 AlarmManager 排程）",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasNotificationPermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                if (!hasNotificationPermission) {
                    Button(onClick = onRequestPermission) {
                        Text("請求通知權限")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onTestNotification(context) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("測試一般通知")
                    }
                    Button(
                        onClick = { onTestAlarm(context) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("測試全螢幕鬧鐘")
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("外觀主題", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("dark" to "深色", "light" to "淺色", "system" to "跟隨系統").forEach { (mode, label) ->
                        FilterChip(
                            selected = state.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(label) }
                        )
                    }
                }
                Text(
                    text = "版本：v${BuildConfig.VERSION_NAME} (Standalone Mobile Edition)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
