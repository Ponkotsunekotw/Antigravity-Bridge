package com.diana.companion.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.diana.companion.BuildConfig
import com.diana.companion.theme.DianaCompanionTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DianaApp(
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    vm: DianaViewModel = viewModel()
) {
    val state by vm.uiState.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(if (state.isConfigured) 0 else 2) }

    BackHandler(enabled = selectedTab == 0 && state.activeRoomId != null) {
        vm.closeRoom()
    }

    val darkTheme = when (state.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    DianaCompanionTheme(darkTheme = darkTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Diana Pocket v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = state.apiStatusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.ChatBubble, contentDescription = "對話") },
                        label = { Text("對話") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Tune, contentDescription = "控制") },
                        label = { Text("控制") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "設定") },
                        label = { Text("設定") }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
            ) {
                state.bannerMessage?.let { msg ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = vm::clearBanner) {
                                Text("關閉")
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        0 -> if (state.activeRoomId == null) {
                            ChatRoomsScreen(
                                state = state,
                                onOpenRoom = vm::openRoom,
                                onCreateGroupRoom = vm::createGroupRoom,
                                onDeleteGroupRoom = vm::deleteGroupRoom
                            )
                        } else {
                            ChatScreen(
                                state = state,
                                onSendMessage = vm::sendChatMessage,
                                onSelectAttachment = vm::setPendingAttachment,
                                onClearAttachment = vm::clearPendingAttachment,
                                onRunCommand = vm::runChatCommand,
                                onBack = vm::closeRoom
                            )
                        }
                        1 -> ControlScreen(
                            state = state,
                            onSwitchPersona = vm::switchPersona,
                            onAddPersona = vm::addOrUpdatePersona,
                            onGeneratePersonaWithAi = vm::generatePersonaWithAi,
                            onDeletePersona = vm::deletePersona,
                            onImportPersona = vm::importPersonaFromUri,
                            onExportPersona = vm::exportPersonaToUri,
                            onUpdateParams = vm::updateParams,
                            onAddMemory = vm::addMemory,
                            onDeleteMemory = vm::deleteMemory,
                            onResetMemory = vm::resetMemory,
                            onImportMemory = vm::importMemoryFromUri,
                            onExportMemory = vm::exportMemoryToUri,
                            onAddReminder = vm::addReminder,
                            onDeleteReminder = vm::deleteReminder
                        )
                        else -> SettingsScreen(
                            state = state,
                            hasNotificationPermission = hasNotificationPermission,
                            onRequestPermission = onRequestPermission,
                            onTestNotification = vm::testLocalNotification,
                            onTestAlarm = vm::testLocalAlarm,
                            onTestApiConnection = vm::testApiConnection,
                            onSaveApiSettings = vm::saveApiSettings,
                            onFetchModels = vm::fetchModels,
                            onThemeModeChange = vm::setThemeMode
                        )
                    }
                }
            }
        }
    }
}
