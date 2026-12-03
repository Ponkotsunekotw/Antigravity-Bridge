package com.diana.companion.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.diana.companion.data.PersonaProfile
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlScreen(
    state: DianaUiState,
    onSwitchPersona: (String) -> Unit,
    onAddPersona: (PersonaProfile) -> Unit,
    onGeneratePersonaWithAi: (String, Boolean, (Result<PersonaProfile>) -> Unit) -> Unit,
    onDeletePersona: (String) -> Unit,
    onImportPersona: (Context, Uri) -> Unit,
    onExportPersona: (Context, Uri) -> Unit,
    onUpdateParams: (Float, Int) -> Unit,
    onAddMemory: (String) -> Unit,
    onDeleteMemory: (Int) -> Unit,
    onResetMemory: (Boolean) -> Unit,
    onImportMemory: (Context, Uri) -> Unit,
    onExportMemory: (Context, Uri) -> Unit,
    onAddReminder: (String, String, String) -> Unit,
    onDeleteReminder: (Int) -> Unit
) {
    val context = LocalContext.current
    var showParamsDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf<Boolean?>(null) }
    var showAddReminderDialog by remember { mutableStateOf(false) }
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var showAddPersonaDialog by remember { mutableStateOf(false) }
    var editingPersona by remember { mutableStateOf<PersonaProfile?>(null) }

    val importPersonaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportPersona(context, uri)
    }
    val exportPersonaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportPersona(context, uri)
    }
    val importMemoryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportMemory(context, uri)
    }
    val exportMemoryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportMemory(context, uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("單機模型與生成參數", fontWeight = FontWeight.Bold)
                Text(
                    text = "目前模型：${state.selectedModel}（${if (state.isConfigured) "API Key 已就緒" else "請先至設定頁填入 API Key"}）",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
                Text(
                    text = "溫度：%.2f ｜ 思考預算：%d tokens ｜ 好感度：%d/100".format(
                        state.temperature,
                        state.maxThinkingTokens,
                        state.favorability
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { showParamsDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("調整溫度與思考長度")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("人格設定與匯入／匯出", fontWeight = FontWeight.Bold)
                    Row {
                        TextButton(onClick = {
                            editingPersona = state.personaProfiles.firstOrNull { it.name == state.activePersona }
                            showAddPersonaDialog = true
                        }) {
                            Text("編輯")
                        }
                        TextButton(onClick = {
                            editingPersona = null
                            showAddPersonaDialog = true
                        }) {
                            Text("+ 新增")
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    state.personas.forEach { persona ->
                        FilterChip(
                            selected = state.activePersona == persona,
                            onClick = { onSwitchPersona(persona) },
                            label = { Text(persona) }
                        )
                    }
                }
                val activeProfile = state.personaProfiles.firstOrNull { it.name == state.activePersona }
                if (activeProfile != null && activeProfile.background.isNotBlank()) {
                    Text(
                        text = activeProfile.background,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { importPersonaLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("匯入 .persona")
                    }
                    OutlinedButton(
                        onClick = { exportPersonaLauncher.launch("${state.activePersona}.persona") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("匯出 .persona")
                    }
                }
                if (state.activePersona != "黛安娜") {
                    OutlinedButton(
                        onClick = { onDeletePersona(state.activePersona) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("刪除目前自訂人格（${state.activePersona}）")
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("本機排程與鬧鐘（AlarmManager）", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showAddReminderDialog = true }) {
                        Text("+ 新增")
                    }
                }
                if (state.reminders.isEmpty()) {
                    Text(
                        text = "目前沒有本機提醒或鬧鐘",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.reminders.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val badge = if (item.pushType == "alarm") "⏰ 鬧鐘" else "🔔 通知"
                                Text(
                                    text = "$badge · ${item.title}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = item.triggerAt.replace("T", " "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteReminder(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "刪除提醒")
                            }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("本機長期記憶（${state.memories.size} 筆）", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showAddMemoryDialog = true }) {
                        Text("+ 新增")
                    }
                }
                if (state.memories.isEmpty()) {
                    Text(
                        text = "尚未儲存記憶，可在聊天室輸入 /memorize、新增筆記或匯入電腦版記憶檔。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.memories.forEachIndexed { idx, note ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. $note",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteMemory(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = "刪除記憶")
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { importMemoryLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("匯入記憶 JSON")
                    }
                    OutlinedButton(
                        onClick = { exportMemoryLauncher.launch("diana-pocket-memory-backup.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("匯出記憶備份")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showResetConfirm = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("重置對話")
                    }
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("清空記憶")
                    }
                }
            }
        }
    }

    if (showAddPersonaDialog) {
        val initial = editingPersona
        var useStoryMode by remember(initial) { mutableStateOf(false) }
        var storyDraft by remember(initial) { mutableStateOf("") }
        var pName by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
        var pAge by remember(initial) { mutableStateOf(initial?.ageStyle.orEmpty()) }
        var pBg by remember(initial) { mutableStateOf(initial?.background.orEmpty()) }
        var pRel by remember(initial) { mutableStateOf(initial?.relationship.orEmpty()) }
        var pTraits by remember(initial) { mutableStateOf(initial?.personalityTraits?.joinToString("、").orEmpty()) }
        var pSpeech by remember(initial) { mutableStateOf(initial?.speechPatterns?.joinToString("\n").orEmpty()) }
        var pTone by remember(initial) { mutableStateOf(initial?.toneRules?.joinToString("、").orEmpty()) }
        var aiStatus by remember(initial) { mutableStateOf<String?>(null) }
        var aiGeneratedProfile by remember(initial) { mutableStateOf(initial) }

        AlertDialog(
            onDismissRequest = { if (!state.isBusy) showAddPersonaDialog = false },
            title = { Text(if (initial != null) "編輯人格：${initial.name}" else "設計／生成自訂人格檔") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useStoryMode,
                            onClick = { useStoryMode = false },
                            label = { Text("表單填寫") }
                        )
                        FilterChip(
                            selected = useStoryMode,
                            onClick = { useStoryMode = true },
                            label = { Text("故事生成人設") }
                        )
                    }
                    if (useStoryMode) {
                        OutlinedTextField(
                            value = storyDraft,
                            onValueChange = { storyDraft = it },
                            label = { Text("貼上角色故事或人設描述") },
                            placeholder = { Text("例：她是一名住在海邊燈塔的失憶機械人偶，喜歡收集貝殼...") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                aiStatus = "✨ 正在請 AI 根據故事生成完整人格..."
                                onGeneratePersonaWithAi(storyDraft, true) { res ->
                                    res.onSuccess { prof ->
                                        aiGeneratedProfile = prof
                                        pName = prof.name
                                        pAge = prof.ageStyle
                                        pBg = prof.background
                                        pRel = prof.relationship
                                        pTraits = prof.personalityTraits.joinToString("、")
                                        pSpeech = prof.speechPatterns.joinToString("\n")
                                        pTone = prof.toneRules.joinToString("、")
                                        aiStatus = "✅ 已生成「${prof.name}」，可切回表單微調或直接儲存！"
                                        useStoryMode = false
                                    }.onFailure { err ->
                                        aiStatus = "❌ 生成失敗：${err.message}"
                                    }
                                }
                            },
                            enabled = !state.isBusy && storyDraft.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (state.isBusy) "AI 生成中..." else "✨ 由故事生成完整人格")
                        }
                    } else {
                        OutlinedTextField(
                            value = pName,
                            onValueChange = { pName = it },
                            label = { Text("角色名稱（必填）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pAge,
                            onValueChange = { pAge = it },
                            label = { Text("年齡／風格（選填）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pBg,
                            onValueChange = { pBg = it },
                            label = { Text("角色背景設定") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pRel,
                            onValueChange = { pRel = it },
                            label = { Text("與使用者關係") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pTraits,
                            onValueChange = { pTraits = it },
                            label = { Text("性格標籤（用逗號分隔）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pSpeech,
                            onValueChange = { pSpeech = it },
                            label = { Text("口癖／範例句（每行一句）") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pTone,
                            onValueChange = { pTone = it },
                            label = { Text("語氣規則（用逗號分隔）") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                val draft = buildString {
                                    appendLine("名稱：$pName")
                                    if (pAge.isNotBlank()) appendLine("年齡風格：$pAge")
                                    if (pBg.isNotBlank()) appendLine("背景：$pBg")
                                    if (pRel.isNotBlank()) appendLine("關係：$pRel")
                                    if (pTraits.isNotBlank()) appendLine("性格：$pTraits")
                                    if (pTone.isNotBlank()) appendLine("語氣：$pTone")
                                }
                                aiStatus = "✨ 正在請 AI 細化人設與補充範例..."
                                onGeneratePersonaWithAi(draft, false) { res ->
                                    res.onSuccess { prof ->
                                        aiGeneratedProfile = prof
                                        pName = prof.name
                                        pAge = prof.ageStyle
                                        pBg = prof.background
                                        pRel = prof.relationship
                                        pTraits = prof.personalityTraits.joinToString("、")
                                        pSpeech = prof.speechPatterns.joinToString("\n")
                                        pTone = prof.toneRules.joinToString("、")
                                        aiStatus = "✅ AI 細化完成！可確認後儲存"
                                    }.onFailure { err ->
                                        aiStatus = "❌ AI 細化失敗：${err.message}"
                                    }
                                }
                            },
                            enabled = !state.isBusy && (pName.isNotBlank() || pBg.isNotBlank()),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (state.isBusy) "AI 細化中..." else "✨ 送給 AI 細化與設計")
                        }
                    }
                    aiStatus?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pName.isNotBlank()) {
                            val base = aiGeneratedProfile
                            onAddPersona(
                                PersonaProfile(
                                    name = pName.trim(),
                                    ageStyle = pAge.trim(),
                                    background = pBg.trim(),
                                    relationship = pRel.trim(),
                                    guestAttitude = base?.guestAttitude.orEmpty(),
                                    personalityTraits = pTraits.split(",", "、", "，").map { it.trim() }.filter { it.isNotBlank() },
                                    speechPatterns = pSpeech.lines().map { it.trim() }.filter { it.isNotBlank() },
                                    toneRules = pTone.split(",", "、", "，").map { it.trim() }.filter { it.isNotBlank() },
                                    fewShotExamples = base?.fewShotExamples.orEmpty()
                                )
                            )
                            showAddPersonaDialog = false
                        }
                    },
                    enabled = !state.isBusy && pName.isNotBlank()
                ) {
                    Text("儲存並切換")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddPersonaDialog = false },
                    enabled = !state.isBusy
                ) {
                    Text("取消")
                }
            }
        )
    }

    if (showParamsDialog) {
        var temp by remember { mutableFloatStateOf(state.temperature) }
        var thinking by remember { mutableIntStateOf(state.maxThinkingTokens) }
        AlertDialog(
            onDismissRequest = { showParamsDialog = false },
            title = { Text("調整生成參數") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("溫度 (Temperature): %.2f".format(temp))
                    Slider(
                        value = temp,
                        onValueChange = { temp = it },
                        valueRange = 0f..1.5f
                    )
                    Text("思考預算 (Thinking Budget): $thinking tokens")
                    Slider(
                        value = thinking.toFloat(),
                        onValueChange = { thinking = (it / 64f).roundToInt() * 64 },
                        valueRange = 0f..4096f
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateParams(temp, thinking)
                    showParamsDialog = false
                }) {
                    Text("套用")
                }
            },
            dismissButton = {
                TextButton(onClick = { showParamsDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showAddMemoryDialog) {
        var draft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddMemoryDialog = false },
            title = { Text("新增本機記憶") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("希望黛安娜記住的事") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (draft.isNotBlank()) {
                        onAddMemory(draft)
                        showAddMemoryDialog = false
                    }
                }) {
                    Text("儲存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemoryDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showAddReminderDialog) {
        val cal = remember { Calendar.getInstance().apply { add(Calendar.MINUTE, 5) } }
        var timeText by remember {
            mutableStateOf(
                String.format(
                    Locale.getDefault(),
                    "%04d-%02d-%02d %02d:%02d",
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH),
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE)
                )
            )
        }
        var contentText by remember { mutableStateOf("") }
        var pushType by remember { mutableStateOf("notify") }

        AlertDialog(
            onDismissRequest = { showAddReminderDialog = false },
            title = { Text("新增本機排程提醒") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("時間 (YYYY-MM-DD HH:MM)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    TimePickerDialog(
                                        context,
                                        { _, hh, mm ->
                                            timeText = String.format(Locale.getDefault(), "%04d-%02d-%02d %02d:%02d", y, m + 1, d, hh, mm)
                                        },
                                        cal.get(Calendar.HOUR_OF_DAY),
                                        cal.get(Calendar.MINUTE),
                                        true
                                    ).show()
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("選擇日期與時間")
                    }
                    OutlinedTextField(
                        value = contentText,
                        onValueChange = { contentText = it },
                        label = { Text("提醒內容") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = pushType == "notify",
                            onClick = { pushType = "notify" },
                            label = { Text("🔔 一般通知") }
                        )
                        FilterChip(
                            selected = pushType == "alarm",
                            onClick = { pushType = "alarm" },
                            label = { Text("⏰ 全螢幕鬧鐘") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (contentText.isNotBlank()) {
                        onAddReminder(timeText, contentText, pushType)
                        showAddReminderDialog = false
                    }
                }) {
                    Text("新增")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddReminderDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    showResetConfirm?.let { deep ->
        AlertDialog(
            onDismissRequest = { showResetConfirm = null },
            title = { Text(if (deep) "確認清空所有記憶？" else "確認重置對話紀錄？") },
            text = { Text(if (deep) "這將清除本機所有對話與長期記憶筆記。" else "僅清除目前對話紀錄，保留長期記憶。") },
            confirmButton = {
                Button(onClick = {
                    onResetMemory(deep)
                    showResetConfirm = null
                }) {
                    Text("確認")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = null }) {
                    Text("取消")
                }
            }
        )
    }
}
