package com.diana.companion.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.diana.companion.AlarmScheduler
import com.diana.companion.DianaNotificationHelper
import com.diana.companion.data.DEFAULT_PERSONAS
import com.diana.companion.data.DianaChatMessage
import com.diana.companion.data.DianaReminderItem
import com.diana.companion.data.GeminiClient
import com.diana.companion.data.LocalDianaState
import com.diana.companion.data.LocalDianaStore
import com.diana.companion.data.PRESET_GEMINI_MODELS
import com.diana.companion.data.PersonaProfile
import com.diana.companion.data.PocketChatRoom
import com.diana.companion.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

data class DianaUiState(
    val geminiApiKey: String = "",
    val selectedModel: String = "gemini-3.5-flash-lite",
    val availableModels: List<String> = PRESET_GEMINI_MODELS,
    val temperature: Float = 0.75f,
    val maxThinkingTokens: Int = 256,
    val activePersona: String = "黛安娜",
    val personaProfiles: List<PersonaProfile> = DEFAULT_PERSONAS,
    val personas: List<String> = DEFAULT_PERSONAS.map { it.name },
    val rooms: List<PocketChatRoom> = emptyList(),
    val activeRoomId: String? = null,
    val roomMessages: Map<String, List<DianaChatMessage>> = emptyMap(),
    val messages: List<DianaChatMessage> = emptyList(),
    val themeMode: String = "dark",
    val isConfigured: Boolean = false,
    val apiStatusMessage: String = "尚未設定 Gemini API Key",
    val memories: List<String> = emptyList(),
    val reminders: List<DianaReminderItem> = emptyList(),
    val favorability: Int = 50,
    val isBusy: Boolean = false,
    val bannerMessage: String? = null,
    val pendingAttachmentUri: Uri? = null,
    val pendingAttachmentName: String? = null
) {
    val activeRoom: PocketChatRoom?
        get() = rooms.firstOrNull { it.id == activeRoomId }
}

class DianaViewModel(application: Application) : AndroidViewModel(application) {
    private val settings = SettingsStore(application)
    private val store = LocalDianaStore(application)
    private val gemini = GeminiClient()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _uiState = MutableStateFlow(DianaUiState())
    val uiState: StateFlow<DianaUiState> = _uiState.asStateFlow()

    private var activeGroupJob: kotlinx.coroutines.Job? = null
    private val apiMutex = Mutex()

    init {
        val local = store.load()
        val hasKey = settings.geminiApiKey.isNotBlank()
        val mergedPersonas = mergePersonas(local.customPersonas)
        val activeName = settings.activePersona.takeIf { n -> mergedPersonas.any { it.name == n } } ?: "黛安娜"

        // Migrate legacy flat messages into dm:黛安娜 if roomMessages is empty
        val initialRoomMessages = local.roomMessages.toMutableMap()
        if (initialRoomMessages.isEmpty() && local.messages.isNotEmpty()) {
            initialRoomMessages["dm:黛安娜"] = local.messages
        }
        val syncedRooms = syncPersonaRooms(local.rooms, mergedPersonas, initialRoomMessages)

        _uiState.update {
            it.copy(
                geminiApiKey = settings.geminiApiKey,
                selectedModel = settings.selectedModel,
                temperature = settings.temperature,
                maxThinkingTokens = settings.maxThinkingTokens,
                activePersona = activeName,
                personaProfiles = mergedPersonas,
                personas = mergedPersonas.map { p -> p.name },
                rooms = syncedRooms,
                roomMessages = initialRoomMessages,
                messages = initialRoomMessages["dm:$activeName"].orEmpty(),
                themeMode = settings.themeMode,
                isConfigured = hasKey,
                apiStatusMessage = if (hasKey) "單機就緒 · ${settings.selectedModel}" else "尚未設定 Gemini API Key",
                memories = local.memories,
                reminders = local.reminders,
                favorability = local.favorability
            )
        }
    }

    private fun mergePersonas(custom: List<PersonaProfile>): List<PersonaProfile> {
        val map = linkedMapOf<String, PersonaProfile>()
        DEFAULT_PERSONAS.forEach { map[it.name] = it }
        custom.forEach { if (it.name.isNotBlank()) map[it.name] = it }
        return map.values.toList()
    }

    private fun syncPersonaRooms(
        existingRooms: List<PocketChatRoom>,
        personas: List<PersonaProfile>,
        roomMessages: Map<String, List<DianaChatMessage>>
    ): List<PocketChatRoom> {
        val dmRooms = personas.map { p ->
            val id = "dm:${p.name}"
            val old = existingRooms.firstOrNull { it.id == id }
            val msgs = roomMessages[id].orEmpty()
            val lastMsg = msgs.lastOrNull()?.content.orEmpty().replace("\n", " ").take(45)
            val updatedAt = msgs.lastOrNull()?.timestamp.orEmpty()
            (old ?: PocketChatRoom(
                id = id,
                name = p.name,
                isGroup = false,
                memberPersonas = listOf(p.name)
            )).copy(
                lastMessage = lastMsg.ifBlank { old?.lastMessage.orEmpty() },
                updatedAt = updatedAt.ifBlank { old?.updatedAt.orEmpty() }
            )
        }
        val groupRooms = existingRooms.filter { it.isGroup }.map { grp ->
            val msgs = roomMessages[grp.id].orEmpty()
            val lastMsg = msgs.lastOrNull()?.let { m ->
                val prefix = if (m.senderName.isNotBlank()) "${m.senderName}: " else ""
                (prefix + m.content.replace("\n", " ")).take(45)
            } ?: grp.lastMessage
            val updatedAt = msgs.lastOrNull()?.timestamp ?: grp.updatedAt
            grp.copy(lastMessage = lastMsg, updatedAt = updatedAt)
        }
        return dmRooms + groupRooms
    }

    private fun persistState() {
        val st = _uiState.value
        val defaultNames = DEFAULT_PERSONAS.map { it.name }.toSet()
        val customOnly = st.personaProfiles.filter { p ->
            p.name !in defaultNames || p != DEFAULT_PERSONAS.firstOrNull { it.name == p.name }
        }
        store.save(
            LocalDianaState(
                messages = st.roomMessages["dm:黛安娜"].orEmpty(),
                memories = st.memories,
                reminders = st.reminders,
                favorability = st.favorability,
                customPersonas = customOnly,
                rooms = st.rooms,
                roomMessages = st.roomMessages
            )
        )
    }

    private fun currentTargetRoomId(): String {
        val st = _uiState.value
        return st.activeRoomId ?: "dm:${st.activePersona}"
    }

    private fun appendMessageToRoom(roomId: String, sender: String, senderName: String, content: String) {
        val msg = DianaChatMessage(
            id = "msg-" + UUID.randomUUID().toString().take(8),
            sender = sender,
            senderName = senderName,
            content = content,
            timestamp = OffsetDateTime.now().toString()
        )
        _uiState.update { st ->
            val nextMap = st.roomMessages.toMutableMap()
            val updatedList = nextMap[roomId].orEmpty() + msg
            nextMap[roomId] = updatedList
            val syncedRooms = syncPersonaRooms(st.rooms, st.personaProfiles, nextMap)
            val activeMsgs = if (roomId == (st.activeRoomId ?: "dm:${st.activePersona}")) updatedList else st.messages
            st.copy(
                roomMessages = nextMap,
                rooms = syncedRooms,
                messages = activeMsgs
            )
        }
        persistState()
    }

    fun openRoom(roomId: String) {
        _uiState.update { st ->
            val room = st.rooms.firstOrNull { it.id == roomId }
            val nextActivePersona = if (room != null && !room.isGroup && room.memberPersonas.isNotEmpty()) {
                room.memberPersonas.first()
            } else {
                st.activePersona
            }
            if (nextActivePersona != st.activePersona) {
                settings.activePersona = nextActivePersona
            }
            st.copy(
                activeRoomId = roomId,
                activePersona = nextActivePersona,
                messages = st.roomMessages[roomId].orEmpty()
            )
        }
    }

    fun closeRoom() {
        _uiState.update { it.copy(activeRoomId = null) }
    }

    fun createGroupRoom(
        name: String,
        members: List<String>,
        maxRepliesPerTurn: Int,
        cooldownSeconds: Int
    ) {
        val cleanMembers = members.distinct().filter { m -> _uiState.value.personas.contains(m) }
        if (cleanMembers.size < 2) {
            _uiState.update { it.copy(bannerMessage = "群組聊天室至少需要選擇 2 位角色") }
            return
        }
        val cleanName = name.trim().ifBlank { cleanMembers.take(3).joinToString("、") + " 群組" }
        val newRoom = PocketChatRoom(
            id = "grp-" + UUID.randomUUID().toString().take(8),
            name = cleanName,
            isGroup = true,
            memberPersonas = cleanMembers,
            maxRepliesPerTurn = maxRepliesPerTurn.coerceIn(1, 4),
            cooldownSeconds = cooldownSeconds.coerceIn(1, 15),
            updatedAt = OffsetDateTime.now().toString()
        )
        _uiState.update { st ->
            val nextRooms = st.rooms + newRoom
            st.copy(
                rooms = nextRooms,
                activeRoomId = newRoom.id,
                messages = emptyList(),
                bannerMessage = "已建立群組「$cleanName」（每輪最多 ${newRoom.maxRepliesPerTurn} 位回覆，間隔 ${newRoom.cooldownSeconds}s）"
            )
        }
        persistState()
    }

    fun deleteGroupRoom(roomId: String) {
        _uiState.update { st ->
            val nextRooms = st.rooms.filterNot { it.id == roomId && it.isGroup }
            val nextMap = st.roomMessages.toMutableMap().apply { remove(roomId) }
            val nextActiveId = if (st.activeRoomId == roomId) null else st.activeRoomId
            st.copy(
                rooms = nextRooms,
                roomMessages = nextMap,
                activeRoomId = nextActiveId,
                bannerMessage = "已刪除群組聊天室"
            )
        }
        persistState()
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun setThemeMode(mode: String) {
        settings.themeMode = mode
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setPendingAttachment(context: Context, uri: Uri?, customName: String? = null) {
        if (uri == null) {
            clearPendingAttachment()
            return
        }
        val name = customName?.takeIf { it.isNotBlank() } ?: queryDisplayName(context, uri)
        _uiState.update { it.copy(pendingAttachmentUri = uri, pendingAttachmentName = name) }
    }

    fun clearPendingAttachment() {
        _uiState.update { it.copy(pendingAttachmentUri = null, pendingAttachmentName = null) }
    }

    fun saveApiSettings(apiKey: String, model: String) {
        val cleanKey = apiKey.trim()
        val cleanModel = model.trim().ifBlank { "gemini-3.5-flash-lite" }
        settings.geminiApiKey = cleanKey
        settings.selectedModel = cleanModel
        val hasKey = cleanKey.isNotBlank()
        _uiState.update {
            it.copy(
                geminiApiKey = cleanKey,
                selectedModel = cleanModel,
                isConfigured = hasKey,
                apiStatusMessage = if (hasKey) "單機就緒 · $cleanModel" else "尚未設定 Gemini API Key",
                bannerMessage = if (hasKey) "已儲存 Gemini API Key 與模型 ($cleanModel)" else "已清除 API Key"
            )
        }
    }

    fun testApiConnection(apiKey: String, model: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, bannerMessage = null) }
            val result = gemini.testConnection(apiKey, model)
            result.onSuccess { msg ->
                saveApiSettings(apiKey, model)
                _uiState.update { it.copy(isBusy = false, bannerMessage = "✅ $msg") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerMessage = "❌ 驗證失敗：${err.message}") }
            }
        }
    }

    fun fetchModels(apiKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            gemini.fetchAvailableModels(apiKey).onSuccess { models ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        availableModels = (PRESET_GEMINI_MODELS + models).distinct(),
                        bannerMessage = "已載入 ${models.size} 個可用 Gemini 模型"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, bannerMessage = "載入模型失敗：${err.message}") }
            }
        }
    }

    fun switchPersona(persona: String) {
        settings.activePersona = persona
        _uiState.update { st ->
            val targetId = if (st.activeRoom?.isGroup == false) "dm:$persona" else st.activeRoomId
            st.copy(
                activePersona = persona,
                activeRoomId = targetId,
                messages = if (targetId != null) st.roomMessages[targetId].orEmpty() else st.messages,
                bannerMessage = "已切換角色：$persona"
            )
        }
    }

    fun generatePersonaWithAi(
        rawInput: String,
        isStoryMode: Boolean,
        onResult: (Result<PersonaProfile>) -> Unit
    ) {
        val st = _uiState.value
        if (st.geminiApiKey.isBlank()) {
            val msg = "尚未設定 Gemini API Key，請先到「設定」頁填入"
            _uiState.update { it.copy(bannerMessage = msg) }
            onResult(Result.failure(IllegalStateException(msg)))
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, bannerMessage = "✨ 正在請 AI 細化設計人格檔...") }
            val res = gemini.generatePersonaFromInput(
                apiKey = st.geminiApiKey,
                model = st.selectedModel,
                rawInput = rawInput,
                isStoryMode = isStoryMode
            )
            _uiState.update { cur ->
                cur.copy(
                    isBusy = false,
                    bannerMessage = res.fold(
                        onSuccess = { "✨ AI 已生成「${it.name}」人設，請確認並儲存" },
                        onFailure = { "AI 生成失敗：${it.message}" }
                    )
                )
            }
            onResult(res)
        }
    }

    fun addOrUpdatePersona(profile: PersonaProfile) {
        val cleanName = profile.name.trim()
        if (cleanName.isBlank()) return
        val normalized = profile.copy(name = cleanName)
        val nextList = _uiState.value.personaProfiles
            .filterNot { it.name == cleanName } + normalized
        settings.activePersona = cleanName
        _uiState.update { st ->
            val syncedRooms = syncPersonaRooms(st.rooms, nextList, st.roomMessages)
            st.copy(
                personaProfiles = nextList,
                personas = nextList.map { p -> p.name },
                rooms = syncedRooms,
                activePersona = cleanName,
                bannerMessage = "已儲存並切換人格：「$cleanName」"
            )
        }
        persistState()
    }

    fun deletePersona(name: String) {
        if (name == "黛安娜") {
            _uiState.update { it.copy(bannerMessage = "預設人格「黛安娜」不可刪除") }
            return
        }
        val nextList = _uiState.value.personaProfiles.filterNot { it.name == name }
        val nextActive = if (_uiState.value.activePersona == name) "黛安娜" else _uiState.value.activePersona
        settings.activePersona = nextActive
        _uiState.update { st ->
            val nextRooms = syncPersonaRooms(
                st.rooms.filterNot { it.id == "dm:$name" },
                nextList,
                st.roomMessages
            )
            val nextActiveRoom = if (st.activeRoomId == "dm:$name") null else st.activeRoomId
            st.copy(
                personaProfiles = nextList,
                personas = nextList.map { p -> p.name },
                rooms = nextRooms,
                activePersona = nextActive,
                activeRoomId = nextActiveRoom,
                bannerMessage = "已刪除人格：「$name」"
            )
        }
        persistState()
    }

    fun importPersonaFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    }.orEmpty()
                    json.decodeFromString<PersonaProfile>(raw)
                }
            }.onSuccess { profile ->
                if (profile.name.isBlank()) {
                    _uiState.update { it.copy(bannerMessage = "匯入失敗：人格檔缺少 name 欄位") }
                } else {
                    addOrUpdatePersona(profile)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = "匯入人格檔失敗：${err.message}") }
            }
        }
    }

    fun exportPersonaToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val activeName = _uiState.value.activePersona
            val profile = _uiState.value.personaProfiles.firstOrNull { it.name == activeName }
                ?: DEFAULT_PERSONAS.first()
            runCatching {
                withContext(Dispatchers.IO) {
                    val text = json.encodeToString(profile)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("無法開啟寫入串流")
                }
            }.onSuccess {
                _uiState.update { it.copy(bannerMessage = "已匯出人格檔：「${profile.name}.persona」") }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = "匯出人格檔失敗：${err.message}") }
            }
        }
    }

    fun exportMemoryToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val st = _uiState.value
            val backup = LocalDianaState(
                messages = st.roomMessages["dm:黛安娜"].orEmpty(),
                memories = st.memories,
                reminders = st.reminders,
                favorability = st.favorability,
                customPersonas = st.personaProfiles,
                rooms = st.rooms,
                roomMessages = st.roomMessages
            )
            runCatching {
                withContext(Dispatchers.IO) {
                    val text = json.encodeToString(backup)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("無法開啟寫入串流")
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(bannerMessage = "已匯出記憶備份（${st.rooms.size} 個聊天室、長期記憶 ${st.memories.size} 筆）")
                }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = "匯出記憶失敗：${err.message}") }
            }
        }
    }

    fun importMemoryFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val raw = context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    }.orEmpty()
                    val element = json.parseToJsonElement(raw)
                    parseImportedMemory(element)
                }
            }.onSuccess { imported ->
                val cur = _uiState.value
                val mergedMemories = (cur.memories + imported.memories).distinct()
                val mergedPersonas = mergePersonas(cur.personaProfiles + imported.customPersonas)
                val nextRoomMap = cur.roomMessages.toMutableMap()

                if (imported.roomMessages.isNotEmpty()) {
                    imported.roomMessages.forEach { (rid, msgs) ->
                        val existingIds = nextRoomMap[rid].orEmpty().map { it.id }.toSet()
                        nextRoomMap[rid] = nextRoomMap[rid].orEmpty() + msgs.filter { it.id !in existingIds }
                    }
                } else if (imported.messages.isNotEmpty()) {
                    val targetId = "dm:${cur.activePersona}"
                    val existingIds = nextRoomMap[targetId].orEmpty().map { it.id }.toSet()
                    nextRoomMap[targetId] = nextRoomMap[targetId].orEmpty() + imported.messages.filter { it.id !in existingIds }
                }

                val mergedRooms = syncPersonaRooms(
                    (cur.rooms + imported.rooms).distinctBy { it.id },
                    mergedPersonas,
                    nextRoomMap
                )
                val activeRoomId = cur.activeRoomId
                _uiState.update {
                    it.copy(
                        memories = mergedMemories,
                        favorability = imported.favorability.coerceIn(0, 100),
                        personaProfiles = mergedPersonas,
                        personas = mergedPersonas.map { p -> p.name },
                        rooms = mergedRooms,
                        roomMessages = nextRoomMap,
                        messages = if (activeRoomId != null) nextRoomMap[activeRoomId].orEmpty() else it.messages,
                        bannerMessage = "匯入完成：長期記憶 ${mergedMemories.size} 筆"
                    )
                }
                persistState()
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = "匯入記憶失敗：${err.message}") }
            }
        }
    }

    private fun parseImportedMemory(element: kotlinx.serialization.json.JsonElement): LocalDianaState {
        if (element is JsonArray) {
            val notes = element.mapNotNull { el ->
                (el as? JsonPrimitive)?.content ?: el.toString()
            }.filter { it.isNotBlank() }
            return LocalDianaState(memories = notes)
        }
        val obj = element.jsonObject
        if ("memories" in obj || "messages" in obj || "roomMessages" in obj) {
            return json.decodeFromJsonElement(LocalDianaState.serializer(), obj)
        }
        val msgs = mutableListOf<DianaChatMessage>()
        obj.entries.forEach { (_, listEl) ->
            val arr = listEl as? JsonArray ?: return@forEach
            arr.forEach { itemEl ->
                val item = itemEl as? JsonObject ?: return@forEach
                val role = item["role"]?.jsonPrimitive?.content ?: return@forEach
                val contentEl = item["content"]
                val text = when (contentEl) {
                    is JsonPrimitive -> contentEl.content
                    is JsonArray -> contentEl.mapNotNull { part ->
                        (part as? JsonObject)?.get("text")?.jsonPrimitive?.content
                    }.joinToString("\n")
                    else -> ""
                }.trim()
                if (text.isNotBlank()) {
                    msgs.add(
                        DianaChatMessage(
                            id = "imp-" + UUID.randomUUID().toString().take(8),
                            sender = if (role == "user") "user" else "diana",
                            content = text,
                            timestamp = OffsetDateTime.now().toString()
                        )
                    )
                }
            }
        }
        return LocalDianaState(messages = msgs)
    }

    fun updateParams(temperature: Float, maxThinkingTokens: Int) {
        settings.temperature = temperature
        settings.maxThinkingTokens = maxThinkingTokens
        _uiState.update {
            it.copy(
                temperature = temperature,
                maxThinkingTokens = maxThinkingTokens,
                bannerMessage = "已更新生成參數（溫度 %.2f / 思考 %d）".format(temperature, maxThinkingTokens)
            )
        }
    }

    fun addMemory(note: String) {
        val clean = note.trim()
        if (clean.isBlank()) return
        _uiState.update { it.copy(memories = it.memories + clean, bannerMessage = "已新增本機記憶") }
        persistState()
    }

    fun deleteMemory(index: Int) {
        val current = _uiState.value.memories
        if (index !in current.indices) return
        val next = current.toMutableList().apply { removeAt(index) }
        _uiState.update { it.copy(memories = next, bannerMessage = "已移除記憶") }
        persistState()
    }

    fun resetMemory(deep: Boolean) {
        _uiState.update { st ->
            val clearedMap = if (deep) emptyMap() else st.roomMessages
            val syncedRooms = syncPersonaRooms(st.rooms, st.personaProfiles, clearedMap)
            st.copy(
                roomMessages = clearedMap,
                rooms = syncedRooms,
                messages = emptyList(),
                memories = if (deep) emptyList() else st.memories,
                bannerMessage = if (deep) "已清空本機所有對話與長期記憶" else "已重置對話紀錄（保留長期記憶）"
            )
        }
        persistState()
    }

    fun addReminder(time: String, content: String, pushType: String) {
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) return
        val normalizedTime = time.trim().replace("/", "-")
        val item = DianaReminderItem(
            id = "rem-" + UUID.randomUUID().toString().take(8),
            title = cleanContent,
            triggerAt = normalizedTime.replace(" ", "T"),
            enabled = true,
            pushType = pushType
        )
        AlarmScheduler.schedule(getApplication(), item)
        _uiState.update {
            it.copy(
                reminders = it.reminders + item,
                bannerMessage = "已設定本機${if (pushType == "alarm") "鬧鐘" else "提醒"}：$normalizedTime"
            )
        }
        persistState()
    }

    fun deleteReminder(index: Int) {
        val current = _uiState.value.reminders
        if (index !in current.indices) return
        val target = current[index]
        AlarmScheduler.cancel(getApplication(), target.id)
        val next = current.toMutableList().apply { removeAt(index) }
        _uiState.update { it.copy(reminders = next, bannerMessage = "已刪除提醒") }
        persistState()
    }

    fun testLocalNotification(context: Context) {
        DianaNotificationHelper.showNotification(context, "Diana Pocket 測試通知", "一般通知測試成功！")
    }

    fun testLocalAlarm(context: Context) {
        DianaNotificationHelper.triggerAlarm(context, "Diana Pocket 測試鬧鐘", "全螢幕鬧鐘測試成功！")
    }

    fun sendChatMessage(context: Context, rawText: String) {
        val text = rawText.trim()
        val attachmentUri = _uiState.value.pendingAttachmentUri
        val attachmentName = _uiState.value.pendingAttachmentName
        if (text.isBlank() && attachmentUri == null) return

        val roomId = currentTargetRoomId()
        val room = _uiState.value.rooms.firstOrNull { it.id == roomId }
        val isGroup = room?.isGroup == true

        if (isGroup) {
            activeGroupJob?.cancel()
        }

        val displayUserText = when {
            attachmentName != null && text.isNotBlank() -> "[圖片：$attachmentName]\n$text"
            attachmentName != null -> "[圖片：$attachmentName]"
            else -> text
        }
        val historySnapshot = _uiState.value.roomMessages[roomId].orEmpty()
        appendMessageToRoom(roomId, "user", "你", displayUserText)
        clearPendingAttachment()

        val job = viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val imagePair = if (attachmentUri != null) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val mime = context.contentResolver.getType(attachmentUri) ?: "image/jpeg"
                        val bytes = context.contentResolver.openInputStream(attachmentUri)?.use { it.readBytes() }
                        if (bytes != null) bytes to mime else null
                    }.getOrNull()
                }
            } else null

            val st = _uiState.value
            if (!isGroup) {
                val personaName = room?.memberPersonas?.firstOrNull() ?: st.activePersona
                val result = apiMutex.withLock {
                    gemini.generateReply(
                        apiKey = st.geminiApiKey,
                        model = st.selectedModel,
                        systemInstruction = buildSystemPrompt(st, personaName, null),
                        history = historySnapshot,
                        userPrompt = text.ifBlank { "請描述或回應這張圖片" },
                        imageBytes = imagePair?.first,
                        imageMimeType = imagePair?.second,
                        temperature = st.temperature,
                        maxThinkingTokens = st.maxThinkingTokens
                    )
                }
                result.onSuccess { reply ->
                    val nextFav = (_uiState.value.favorability + 1).coerceAtMost(100)
                    _uiState.update { it.copy(isBusy = false, favorability = nextFav) }
                    appendMessageToRoom(roomId, "diana", personaName, reply)
                }.onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, bannerMessage = err.message) }
                    appendMessageToRoom(roomId, "diana", personaName, "⚠️ 無法取得回覆：${err.message}")
                }
            } else {
                val members = room!!.memberPersonas.filter { p -> st.personas.contains(p) }
                    .ifEmpty { listOf(st.activePersona) }
                // Randomize speaking order on every turn
                val speakers = members.shuffled().take(room.maxRepliesPerTurn.coerceIn(1, members.size))

                var runningHistory = historySnapshot + DianaChatMessage(
                    id = "tmp",
                    sender = "user",
                    senderName = "使用者",
                    content = displayUserText
                )
                val roundReplies = mutableListOf<Pair<String, String>>()

                for ((idx, speaker) in speakers.withIndex()) {
                    if (idx > 0) {
                        delay(room.cooldownSeconds.coerceAtLeast(1) * 1000L)
                    }
                    // Build speaker-centric history: only `speaker`'s own replies are `model` role;
                    // user + other members' messages are `user` role (merged if consecutive).
                    val formattedHistory = mutableListOf<DianaChatMessage>()
                    for (msg in runningHistory.dropLast(1)) {
                        val isSelf = msg.sender != "user" && msg.senderName == speaker
                        val mappedRole = if (isSelf) "diana" else "user"
                        val mappedContent = when {
                            isSelf -> msg.content
                            msg.sender == "user" -> "使用者：${msg.content}"
                            else -> "（群組其他成員「${msg.senderName.ifBlank { "成員" }}」說）：${msg.content}"
                        }
                        val prev = formattedHistory.lastOrNull()
                        if (prev != null && prev.sender == mappedRole) {
                            formattedHistory[formattedHistory.lastIndex] = prev.copy(
                                content = prev.content + "\n" + mappedContent
                            )
                        } else {
                            formattedHistory.add(
                                msg.copy(sender = mappedRole, content = mappedContent)
                            )
                        }
                    }

                    val lastUserTurn = runningHistory.lastOrNull { it.sender == "user" }?.content ?: displayUserText
                    val promptText = buildString {
                        append("使用者剛剛說：「$lastUserTurn」")
                        if (roundReplies.isNotEmpty()) {
                            append("\n\n群組裡前面成員剛剛的回覆：\n")
                            roundReplies.forEach { (n, r) -> append("- $n：$r\n") }
                        }
                        append("\n請只以「$speaker」本人的第一人稱口吻直接回覆（不要幫其他成員發言或續寫故事，也不要在開頭加上「[$speaker]:」前綴）。")
                    }
                    val res = apiMutex.withLock {
                        gemini.generateReply(
                            apiKey = st.geminiApiKey,
                            model = st.selectedModel,
                            systemInstruction = buildSystemPrompt(st, speaker, room),
                            history = formattedHistory,
                            userPrompt = promptText,
                            imageBytes = if (idx == 0) imagePair?.first else null,
                            imageMimeType = if (idx == 0) imagePair?.second else null,
                            temperature = st.temperature,
                            maxThinkingTokens = st.maxThinkingTokens
                        )
                    }
                    res.onSuccess { rawReply ->
                        val cleanedReply = rawReply
                            .replace(Regex("^\\[$speaker\\][:：]?\\s*"), "")
                            .replace(Regex("^$speaker[:：]\\s*"), "")
                            .trim()
                        val finalReply = cleanedReply.ifBlank { rawReply }
                        appendMessageToRoom(roomId, "diana", speaker, finalReply)
                        roundReplies.add(speaker to finalReply)
                        runningHistory = runningHistory + DianaChatMessage(
                            id = "tmp-$idx",
                            sender = "diana",
                            senderName = speaker,
                            content = finalReply
                        )
                    }.onFailure { err ->
                        appendMessageToRoom(roomId, "diana", speaker, "⚠️ 回覆失敗：${err.message}")
                    }
                }
                _uiState.update { it.copy(isBusy = false) }
            }
        }
        if (isGroup) {
            activeGroupJob = job
        }
    }

    fun runChatCommand(command: String, params: Map<String, String> = emptyMap()) {
        val cmd = command.trim()
        val roomId = currentTargetRoomId()
        val speaker = _uiState.value.activeRoom?.memberPersonas?.firstOrNull() ?: _uiState.value.activePersona
        when {
            cmd == "/eat" -> {
                val options = listOf("牛肉麵 🍜", "雞肉飯 🍗", "壽司 🍣", "義大利麵 🍝", "鍋貼水餃 🥟", "滷肉飯 🍚", "咖哩飯 🍛", "拉麵 🍥")
                val cat = params["category"]?.takeIf { it.isNotBlank() }
                val prefix = if (cat != null) "🍽️ **美食推薦（$cat）**" else "🍽️ **美食推薦**"
                appendMessageToRoom(roomId, "diana", speaker, "$prefix：今天就吃 **${options.random()}** 吧！")
            }
            cmd == "/roulette" -> {
                val fortune = listOf("大吉 ✨ 今天做什麼都會很順！", "中吉 🌟 適合嘗試新事物。", "小吉 🍀 平穩安心的一天。")
                appendMessageToRoom(roomId, "diana", speaker, "🎡 **幸運轉盤**：${fortune.random()}")
            }
            cmd == "/affinity" -> {
                appendMessageToRoom(roomId, "diana", speaker, "💗 目前對你的好感度為：**${_uiState.value.favorability} / 100**")
            }
            cmd == "/memories" || cmd == "/diary" -> {
                val mems = _uiState.value.memories
                val body = if (mems.isEmpty()) "目前還沒有儲存本機記憶喔，可以在「控制」頁新增或輸入 `/memorize 內容`。" else mems.mapIndexed { i, m -> "${i + 1}. $m" }.joinToString("\n")
                appendMessageToRoom(roomId, "diana", speaker, "🧠 **本機長期記憶**：\n$body")
            }
            cmd == "/memorize" -> {
                val note = params["note"]?.trim().orEmpty()
                if (note.isNotBlank()) {
                    addMemory(note)
                    appendMessageToRoom(roomId, "diana", speaker, "📝 已記住：『$note』")
                }
            }
            cmd.startsWith("/memorize ") -> {
                val note = cmd.removePrefix("/memorize ").trim()
                if (note.isNotBlank()) {
                    addMemory(note)
                    appendMessageToRoom(roomId, "diana", speaker, "📝 已記住：『$note』")
                }
            }
            cmd == "/wish" -> {
                val wish = params["wish"]?.trim().orEmpty()
                if (wish.isNotBlank()) {
                    addMemory("許願池：$wish")
                    appendMessageToRoom(roomId, "diana", speaker, "🌠 已將你的願望收進本機許願池：『$wish』")
                }
            }
            cmd == "/help" -> {
                appendMessageToRoom(
                    roomId,
                    "diana",
                    speaker,
                    "📖 **Diana Pocket 單機指令**：\n" +
                        "• `/eat`：今天吃什麼隨機推薦\n" +
                        "• `/roulette`：幸運轉盤\n" +
                        "• `/affinity`：查看好感度\n" +
                        "• `/memorize <內容>`：新增本機長期記憶\n" +
                        "• `/memories`：查看本機記憶清單"
                )
            }
            else -> appendMessageToRoom(roomId, "diana", speaker, "單機版暫不支援遠端指令：$cmd")
        }
    }

    private fun buildSystemPrompt(
        state: DianaUiState,
        personaName: String,
        groupRoom: PocketChatRoom?
    ): String {
        val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        val profile = state.personaProfiles.firstOrNull { it.name == personaName }
            ?: DEFAULT_PERSONAS.first()

        val sb = StringBuilder()
        sb.append("你是「${profile.name}」，請始終使用繁體中文回答。\n")
        if (profile.ageStyle.isNotBlank()) sb.append("年齡／風格：${profile.ageStyle}\n")
        if (profile.background.isNotBlank()) sb.append("背景設定：${profile.background}\n")
        if (profile.relationship.isNotBlank()) sb.append("與使用者關係：${profile.relationship}\n")
        if (profile.personalityTraits.isNotEmpty()) {
            sb.append("性格特質：${profile.personalityTraits.joinToString("、")}\n")
        }
        if (profile.speechPatterns.isNotEmpty()) {
            sb.append("常用語氣範例：${profile.speechPatterns.joinToString(" / ")}\n")
        }
        if (profile.toneRules.isNotEmpty()) {
            sb.append("說話規則：${profile.toneRules.joinToString("；")}\n")
        }
        if (profile.fewShotExamples.isNotEmpty()) {
            sb.append("對話示範：\n")
            profile.fewShotExamples.take(4).forEach { ex ->
                sb.append("使用者：${ex.user}\n${profile.name}：${ex.diana}\n")
            }
        }
        if (groupRoom != null) {
            sb.append("目前所在群組聊天室：「${groupRoom.name}」，群組成員包含：${groupRoom.memberPersonas.joinToString("、")}。\n")
            val otherProfiles = groupRoom.memberPersonas
                .filter { it != personaName }
                .mapNotNull { name -> state.personaProfiles.firstOrNull { it.name == name } }
            if (otherProfiles.isNotEmpty()) {
                sb.append("【群組其他成員基本資訊】\n")
                otherProfiles.forEach { op ->
                    val agePart = if (op.ageStyle.isNotBlank()) "（${op.ageStyle}）" else ""
                    val bgPart = op.background.take(60).ifBlank { "群組成員" }
                    val relPart = if (op.relationship.isNotBlank()) "；與使用者關係：${op.relationship}" else ""
                    sb.append("- ${op.name}$agePart：$bgPart$relPart\n")
                }
            }
            sb.append("請保持你的角色設定與其他成員互動，回覆自然精簡。\n")
        }
        sb.append("目前手機本地時間：$nowStr。\n")
        sb.append("目前對使用者的好感度：${state.favorability}/100。")
        if (state.memories.isNotEmpty()) {
            sb.append("\n\n【使用者的本機記憶筆記】\n")
            state.memories.forEach { sb.append("- $it\n") }
        }
        return sb.toString()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "image.jpg"
            }
        }
        return uri.lastPathSegment ?: "image.jpg"
    }
}
