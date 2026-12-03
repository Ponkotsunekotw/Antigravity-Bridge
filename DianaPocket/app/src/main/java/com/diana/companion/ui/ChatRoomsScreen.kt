package com.diana.companion.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diana.companion.data.PocketChatRoom
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatRoomsScreen(
    state: DianaUiState,
    onOpenRoom: (String) -> Unit,
    onCreateGroupRoom: (name: String, members: List<String>, maxReplies: Int, cooldownSec: Int) -> Unit,
    onDeleteGroupRoom: (String) -> Unit
) {
    var showCreateGroup by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateGroup = true }) {
                Icon(Icons.Default.Add, contentDescription = "建立群組聊天室")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    text = "角色聊天室（點擊進入對話，右下角可建立群組）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.rooms, key = { it.id }) { room ->
                RoomCard(
                    room = room,
                    onClick = { onOpenRoom(room.id) },
                    onDelete = if (room.isGroup) ({ onDeleteGroupRoom(room.id) }) else null
                )
            }
        }
    }

    if (showCreateGroup) {
        var groupName by remember { mutableStateOf("") }
        var selectedMembers by remember {
            mutableStateOf(state.personas.take(2).toSet())
        }
        var maxReplies by remember { mutableIntStateOf(2) }
        var cooldownSec by remember { mutableIntStateOf(2) }

        AlertDialog(
            onDismissRequest = { showCreateGroup = false },
            title = { Text("建立多角色群組聊天室") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("群組名稱（選填）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("選擇加入角色（至少 2 位）：", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        state.personas.forEach { persona ->
                            val isSelected = persona in selectedMembers
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedMembers = if (isSelected) {
                                        selectedMembers - persona
                                    } else {
                                        selectedMembers + persona
                                    }
                                },
                                label = { Text(persona) }
                            )
                        }
                    }
                    Text("限速設定 · 每輪最多回覆：$maxReplies 位角色")
                    Slider(
                        value = maxReplies.toFloat(),
                        onValueChange = { maxReplies = it.roundToInt().coerceIn(1, 4) },
                        valueRange = 1f..4f,
                        steps = 2
                    )
                    Text("限速設定 · 回覆／發訊冷卻：$cooldownSec 秒")
                    Slider(
                        value = cooldownSec.toFloat(),
                        onValueChange = { cooldownSec = it.roundToInt().coerceIn(1, 10) },
                        valueRange = 1f..10f,
                        steps = 8
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateGroupRoom(groupName, selectedMembers.toList(), maxReplies, cooldownSec)
                        showCreateGroup = false
                    },
                    enabled = selectedMembers.size >= 2
                ) {
                    Text("建立群組")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroup = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun RoomCard(
    room: PocketChatRoom,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (room.isGroup) Icons.Default.Group else Icons.Default.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (room.isGroup) "${room.name}（群組 · ${room.memberPersonas.size}人）" else "${room.name} 專屬聊天室",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = room.lastMessage.ifBlank {
                        if (room.isGroup) "成員：${room.memberPersonas.joinToString("、")} ｜ 限速 ${room.cooldownSeconds}s"
                        else "點擊開始一對一對話"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "刪除群組")
                }
            }
        }
    }
}
