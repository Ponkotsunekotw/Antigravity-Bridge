package com.diana.companion.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.diana.companion.data.DianaChatMessage
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: DianaUiState,
    onSendMessage: (Context, String) -> Unit,
    onSelectAttachment: (Context, Uri, String?) -> Unit,
    onClearAttachment: () -> Unit,
    onRunCommand: (String, Map<String, String>) -> Unit,
    onBack: () -> Unit = {}
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    var showExtraSheet by remember { mutableStateOf(false) }
    var showEatDialog by remember { mutableStateOf(false) }
    var showWheelDialog by remember { mutableStateOf(false) }
    var showUpgradeDialog by remember { mutableStateOf(false) }

    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPhotoName by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingPhotoUri
        if (success && uri != null) {
            onSelectAttachment(context, uri, pendingPhotoName)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSelectAttachment(context, uri, null)
        }
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val activeRoom = state.activeRoom
        Surface(
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回聊天室列表")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeRoom?.isGroup == true) {
                            "${activeRoom.name}（群組）"
                        } else {
                            "${activeRoom?.name ?: state.activePersona} 專屬聊天室"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (activeRoom?.isGroup == true) {
                        Text(
                            text = "成員：${activeRoom.memberPersonas.joinToString("、")} ｜ 限速 ${activeRoom.cooldownSeconds}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (state.messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (!state.isConfigured) {
                        "尚未設定 Gemini API Key。\n請先至「設定」填寫 API Key 並選擇模型，\n即可直接在手機端與 Diana 對話及傳送圖片！"
                    } else {
                        "尚無對話紀錄，傳送訊息或拍照給 Diana 吧！"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.messages, key = { it.id }) { msg ->
                    ChatBubble(msg)
                }
            }
        }

        state.pendingAttachmentName?.let { fileName ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = onClearAttachment,
                    label = { Text("附件：$fileName") },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "移除附件",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = {
                    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                    val fileName = "photo_${System.currentTimeMillis()}.jpg"
                    val photoFile = File(dir, fileName)
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        photoFile
                    )
                    pendingPhotoUri = uri
                    pendingPhotoName = fileName
                    cameraLauncher.launch(uri)
                },
                enabled = !state.isBusy
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "拍照")
            }
            IconButton(
                onClick = {
                    filePickerLauncher.launch(
                        arrayOf(
                            "image/*",
                            "application/pdf",
                            "application/msword",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        )
                    )
                },
                enabled = !state.isBusy
            ) {
                Icon(Icons.Default.AttachFile, contentDescription = "選擇圖片或PDF/Word文件")
            }
            IconButton(
                onClick = { showExtraSheet = true },
                enabled = !state.isBusy
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = "額外功能")
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("跟 Diana 說點什麼...") },
                modifier = Modifier.weight(1f),
                maxLines = 4
            )
            val canSend = !state.isBusy && (input.isNotBlank() || state.pendingAttachmentUri != null)
            IconButton(
                onClick = {
                    if (canSend) {
                        onSendMessage(context, input)
                        input = ""
                    }
                },
                enabled = canSend
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "傳送")
            }
        }
    }

    if (showExtraSheet) {
        ModalBottomSheet(onDismissRequest = { showExtraSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Diana 額外互動功能",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                ListItem(
                    headlineContent = { Text("🍽️ 今天吃什麼 (/what_to_eat)") },
                    supportingContent = { Text("讓黛安娜推薦今天要吃的食物菜單") },
                    modifier = Modifier.clickable {
                        showExtraSheet = false
                        showEatDialog = true
                    }
                )
                ListItem(
                    headlineContent = { Text("🎡 幸運決定轉盤 (/wheel)") },
                    supportingContent = { Text("輸入多個選項讓黛安娜幫你隨機抽籤") },
                    modifier = Modifier.clickable {
                        showExtraSheet = false
                        showWheelDialog = true
                    }
                )
                ListItem(
                    headlineContent = { Text("💖 查看好感度 (/favor)") },
                    supportingContent = { Text("查看黛安娜目前對主人的好感度") },
                    modifier = Modifier.clickable {
                        showExtraSheet = false
                        onRunCommand("favor", emptyMap())
                    }
                )
                ListItem(
                    headlineContent = { Text("📖 成長演化日誌 (/growth_log)") },
                    supportingContent = { Text("查看黛安娜最新的演化與成長筆記") },
                    modifier = Modifier.clickable {
                        showExtraSheet = false
                        onRunCommand("growth_log", emptyMap())
                    }
                )
                ListItem(
                    headlineContent = { Text("📌 查看長效備忘錄 (/profile_list)") },
                    supportingContent = { Text("在對話中喚出主人的靜態備忘錄清單") },
                    modifier = Modifier.clickable {
                        showExtraSheet = false
                        onRunCommand("profile_list", emptyMap())
                    }
                )
                ListItem(
                    headlineContent = { Text("✨ 功能許願池 (/upgrade)") },
                    supportingContent = { Text("記錄想新增的附帶功能許願") },
                    modifier = Modifier.clickable {
                        showExtraSheet = false
                        showUpgradeDialog = true
                    }
                )
                ListItem(
                    headlineContent = { Text("❓ 指令與功能說明 (/help)") },
                    supportingContent = { Text("顯示 App 各頁面功能配置說明") },
                    modifier = Modifier.clickable {
                        showExtraSheet = false
                        onRunCommand("help", emptyMap())
                    }
                )
            }
        }
    }

    if (showEatDialog) {
        var category by remember { mutableStateOf("random") }
        AlertDialog(
            onDismissRequest = { showEatDialog = false },
            title = { Text("今天吃什麼？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "random" to "🎲 黛安娜隨機推薦",
                        "cold" to "❄️ 消暑涼爽",
                        "easy" to "🏠 在家簡單煮",
                        "delivery" to "🛵 外送推薦"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(label) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showEatDialog = false
                    onRunCommand("what_to_eat", mapOf("category" to category))
                }) {
                    Text("幫我選！")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEatDialog = false }) { Text("取消") }
            }
        )
    }

    if (showWheelDialog) {
        var options by remember { mutableStateOf("") }
        var title by remember { mutableStateOf("幸運決定轉盤") }
        AlertDialog(
            onDismissRequest = { showWheelDialog = false },
            title = { Text("幸運決定轉盤 (/wheel)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("轉盤主題") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = options,
                        onValueChange = { options = it },
                        label = { Text("選項（以空白或逗號分隔）") },
                        placeholder = { Text("例如：火鍋, 拉麵, 便當") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWheelDialog = false
                        onRunCommand("wheel", mapOf("options" to options.trim(), "title" to title.trim()))
                    },
                    enabled = options.isNotBlank()
                ) {
                    Text("轉動轉盤！")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWheelDialog = false }) { Text("取消") }
            }
        )
    }

    if (showUpgradeDialog) {
        var wish by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUpgradeDialog = false },
            title = { Text("功能許願池 (/upgrade)") },
            text = {
                OutlinedTextField(
                    value = wish,
                    onValueChange = { wish = it },
                    label = { Text("想新增的功能描述") },
                    placeholder = { Text("例如：倒數計時、擲骰子、記事本") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUpgradeDialog = false
                        onRunCommand("upgrade", mapOf("feature" to wish.trim()))
                    },
                    enabled = wish.isNotBlank()
                ) {
                    Text("送出許願")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUpgradeDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ChatBubble(message: DianaChatMessage) {
    val isUser = message.sender == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = if (isUser) "你" else message.senderName.ifBlank { "Diana" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
