package com.squadlog.viewer

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

data class ViewerUiState(
    val sourceFileName: String = "",
    val entries: List<LogEntry> = emptyList(),
    val selectedSpeaker: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val developerMode: Boolean = false,
    val overwriteOnImport: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String? = null
) {
    val availableSpeakers: List<String>
        get() = entries.map { it.speaker }.distinct().sorted()
}

class ViewerViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("squadlog_viewer_prefs", Context.MODE_PRIVATE)
    private val savedLogsFile = File(application.filesDir, "viewer_logs.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _uiState = MutableStateFlow(ViewerUiState())
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    init {
        val themeStr = prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        val devMode = prefs.getBoolean("developer_mode", false)
        val overwrite = prefs.getBoolean("overwrite_on_import", false)
        val savedStore = if (savedLogsFile.exists()) {
            runCatching {
                json.decodeFromString<SavedLogStore>(savedLogsFile.readText(Charsets.UTF_8))
            }.getOrNull()
        } else null

        _uiState.update {
            it.copy(
                sourceFileName = savedStore?.sourceFileName.orEmpty(),
                entries = savedStore?.entries.orEmpty(),
                themeMode = theme,
                developerMode = devMode,
                overwriteOnImport = devMode && overwrite
            )
        }
    }

    private fun persistLogs() {
        val snap = _uiState.value
        val store = SavedLogStore(
            sourceFileName = snap.sourceFileName,
            entries = snap.entries
        )
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                savedLogsFile.writeText(json.encodeToString(store), Charsets.UTF_8)
            }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun setSelectedSpeaker(speaker: String?) {
        _uiState.update { it.copy(selectedSpeaker = speaker) }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setDeveloperMode(enabled: Boolean) {
        prefs.edit()
            .putBoolean("developer_mode", enabled)
            .apply()
        if (!enabled) {
            prefs.edit().putBoolean("overwrite_on_import", false).apply()
        }
        _uiState.update {
            it.copy(
                developerMode = enabled,
                overwriteOnImport = if (enabled) it.overwriteOnImport else false,
                statusMessage = if (enabled) "已開啟開發者模式" else "已關閉開發者模式（恢復預設展延匯入）"
            )
        }
    }

    fun setOverwriteOnImport(overwrite: Boolean) {
        prefs.edit().putBoolean("overwrite_on_import", overwrite).apply()
        _uiState.update {
            it.copy(
                overwriteOnImport = overwrite,
                statusMessage = if (overwrite) "開發者模式：匯入將覆蓋舊資料" else "已切換為展延模式（接續不覆蓋）"
            )
        }
    }

    fun importJson(context: Context, uri: Uri, displayName: String = "squadlog.json") {
        if (!displayName.endsWith(".json", ignoreCase = true) &&
            context.contentResolver.getType(uri)?.contains("json", ignoreCase = true) != true
        ) {
            _uiState.update { it.copy(statusMessage = "僅支援匯入此 App 輸出的 .json 檔") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = "正在讀取 JSON 檔案...") }
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    }.orEmpty()
                    if (!raw.contains("\"entries\"")) {
                        error("檔案格式不符：僅支援特攻隊日誌匯出的 .json 檔")
                    }
                    json.decodeFromString<SavedLogStore>(raw)
                }
            }.onSuccess { imported ->
                val incoming = imported.entries.filter { it.included }
                val st = _uiState.value
                val useOverwrite = st.developerMode && st.overwriteOnImport
                if (useOverwrite || st.entries.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            sourceFileName = displayName,
                            entries = incoming,
                            statusMessage = if (useOverwrite && st.entries.isNotEmpty()) {
                                "開發者覆蓋匯入完成：共 ${incoming.size} 筆"
                            } else {
                                "已匯入 ${incoming.size} 筆日誌"
                            }
                        )
                    }
                } else {
                    fun signature(e: LogEntry): String =
                        "${e.uploadDate}|${e.uploadTime}|${e.speaker}|${e.content.take(30)}"
                    val existingKeys = st.entries.map(::signature).toSet()
                    val added = incoming.filter { signature(it) !in existingKeys }
                    val combined = st.entries + added
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            sourceFileName = displayName,
                            entries = combined,
                            statusMessage = "展延匯入完成：新增 ${added.size} 筆（總計 ${combined.size} 筆）"
                        )
                    }
                }
                persistLogs()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "匯入失敗：${err.message ?: "JSON 格式不符"}"
                    )
                }
            }
        }
    }

    fun clearAllLogs() {
        _uiState.update {
            it.copy(
                sourceFileName = "",
                entries = emptyList(),
                selectedSpeaker = null,
                statusMessage = "已清空所有儲存紀錄"
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { if (savedLogsFile.exists()) savedLogsFile.delete() }
        }
    }

    fun clearLogsInRange(startDate: LocalDate, endDate: LocalDate) {
        val beforeCount = _uiState.value.entries.size
        val next = _uiState.value.entries.filter { e ->
            val d = e.reportDate ?: e.uploadDate
            d.isBefore(startDate) || d.isAfter(endDate)
        }
        val removed = beforeCount - next.size
        _uiState.update {
            it.copy(
                entries = next,
                statusMessage = "已清除 $startDate ~ $endDate 區間共 $removed 筆紀錄"
            )
        }
        persistLogs()
    }
}
