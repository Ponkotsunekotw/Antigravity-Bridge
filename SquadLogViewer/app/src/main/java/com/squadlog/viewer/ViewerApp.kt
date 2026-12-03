package com.squadlog.viewer

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerApp(vm: ViewerViewModel) {
    val state by vm.uiState.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current

    val pickJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importJson(context, uri, queryFileName(context, uri))
        }
    }

    val darkTheme = when (state.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (darkTheme) darkColorScheme() else lightColorScheme()
    }

    MaterialTheme(colorScheme = colorScheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("特攻隊日誌檢視 v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (state.sourceFileName.isNotBlank()) state.sourceFileName else "尚未導入 .json 檔",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        TextButton(onClick = { pickJsonLauncher.launch(arrayOf("application/json", "*/*")) }) {
                            Icon(Icons.Default.UploadFile, contentDescription = "導入檔案", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("導入檔案")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.CalendarMonth, contentDescription = "月曆預覽") },
                        label = { Text("月曆預覽") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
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
            ) {
                if (state.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                state.statusMessage?.let { msg ->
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
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = vm::clearStatus) { Text("關閉") }
                        }
                    }
                }

                when (selectedTab) {
                    0 -> ReadOnlyCalendarTab(
                        state = state,
                        darkTheme = darkTheme,
                        onSelectSpeaker = vm::setSelectedSpeaker
                    )
                    else -> ViewerSettingsTab(
                        state = state,
                        onSelectTheme = vm::setThemeMode,
                        onSetDeveloperMode = vm::setDeveloperMode,
                        onSetOverwrite = vm::setOverwriteOnImport,
                        onClearAllLogs = vm::clearAllLogs,
                        onClearLogsInRange = vm::clearLogsInRange
                    )
                }
            }
        }
    }
}

private enum class DayReportStatus {
    NORMAL,
    DELAYED,
    MISSING,
    ALL_MISSING,
    HOLIDAY_NONE,
    HOLIDAY_REPORTED,
    FUTURE
}

private fun parseUploadTime(uploadTime: String): LocalTime {
    val parts = uploadTime.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    return LocalTime.of(h, m)
}

@Composable
private fun ReadOnlyCalendarTab(
    state: ViewerUiState,
    darkTheme: Boolean,
    onSelectSpeaker: (String?) -> Unit
) {
    val speakers = state.availableSpeakers
    if (state.entries.isEmpty() || speakers.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "尚未導入日誌資料，請點擊右上角「導入檔案」選擇 .json 檔。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val activeSpeaker = state.selectedSpeaker?.takeIf { it in speakers } ?: speakers.first()
    var showSpeakerMenu by remember { mutableStateOf(false) }

    val speakerLogs = remember(state.entries, activeSpeaker) {
        state.entries
            .filter { it.included && it.speaker == activeSpeaker && it.reportDate != null }
            .groupBy { it.reportDate!! }
            .mapValues { (_, list) ->
                list.sortedWith(compareBy<LogEntry>({ it.uploadDate }, { it.uploadTime }))
            }
    }

    val defaultMonth = remember(speakerLogs, state.entries) {
        val latest = speakerLogs.keys.maxOrNull()
            ?: state.entries.maxOfOrNull { it.reportDate ?: it.uploadDate }
            ?: LocalDate.now()
        YearMonth.from(latest)
    }

    var displayedMonth by remember(activeSpeaker) {
        mutableStateOf(defaultMonth)
    }
    var selectedDate by remember(activeSpeaker, displayedMonth) {
        mutableStateOf<LocalDate?>(
            speakerLogs.keys
                .filter { YearMonth.from(it) == displayedMonth }
                .maxOrNull() ?: displayedMonth.atDay(1)
        )
    }

    val today = LocalDate.now()
    val daysInMonth = displayedMonth.lengthOfMonth()
    val firstDayOffset = displayedMonth.atDay(1).dayOfWeek.value % 7
    val datesWithAnyReport = remember(state.entries) {
        state.entries
            .filter { it.included && it.reportDate != null }
            .map { it.reportDate!! }
            .toSet()
    }

    fun statusFor(date: LocalDate): DayReportStatus {
        val logs = speakerLogs[date].orEmpty()
        if (TaiwanHolidays.isHoliday(date)) {
            return if (logs.isNotEmpty()) DayReportStatus.HOLIDAY_REPORTED else DayReportStatus.HOLIDAY_NONE
        }
        if (logs.isEmpty()) {
            if (date.isAfter(today)) return DayReportStatus.FUTURE
            return if (date !in datesWithAnyReport) DayReportStatus.ALL_MISSING else DayReportStatus.MISSING
        }
        val first = logs.first()
        val submitDt = first.uploadDate.atTime(parseUploadTime(first.uploadTime))
        val deadline = date.plusDays(1).atTime(1, 0)
        return if (submitDt.isAfter(deadline)) DayReportStatus.DELAYED else DayReportStatus.NORMAL
    }

    val monthStatuses = remember(displayedMonth, speakerLogs, datesWithAnyReport) {
        (1..daysInMonth).map { day ->
            val date = displayedMonth.atDay(day)
            date to statusFor(date)
        }
    }
    val normalCount = monthStatuses.count { it.second == DayReportStatus.NORMAL }
    val delayedCount = monthStatuses.count { it.second == DayReportStatus.DELAYED }
    val missingCount = monthStatuses.count { it.second == DayReportStatus.MISSING || it.second == DayReportStatus.ALL_MISSING }
    val holidayReportedCount = monthStatuses.count { it.second == DayReportStatus.HOLIDAY_REPORTED }

    val normalBg = if (darkTheme) Color(0xFF1B5E20) else Color(0xFFC8E6C9)
    val normalFg = if (darkTheme) Color(0xFFA5D6A7) else Color(0xFF1B5E20)
    val delayedBg = if (darkTheme) Color(0xFF5D4200) else Color(0xFFFFF9C4)
    val delayedFg = if (darkTheme) Color(0xFFFFE082) else Color(0xFF795500)
    val missingBg = if (darkTheme) Color(0xFF691818) else Color(0xFFFFCDD2)
    val missingFg = if (darkTheme) Color(0xFFEF9A9A) else Color(0xFFB71C1C)
    val allMissingBg = if (darkTheme) Color(0xFF3E3838) else Color(0xFFDCD6D6)
    val allMissingFg = if (darkTheme) Color(0xFFB0A6A6) else Color(0xFF6D6262)
    val holidayReportedBg = if (darkTheme) Color(0xFF01579B) else Color(0xFF81D4FA)
    val holidayReportedFg = if (darkTheme) Color(0xFFE1F5FE) else Color(0xFF013A63)
    val holidayNoneBg = if (darkTheme) Color(0xFF373A40) else Color(0xFFE0E0E0)
    val holidayNoneFg = if (darkTheme) Color(0xFF9EA3AE) else Color(0xFF616161)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                OutlinedButton(onClick = { showSpeakerMenu = true }) {
                    Text("業務：$activeSpeaker", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(
                    expanded = showSpeakerMenu,
                    onDismissRequest = { showSpeakerMenu = false }
                ) {
                    speakers.forEach { sp ->
                        DropdownMenuItem(
                            text = { Text(sp) },
                            onClick = {
                                onSelectSpeaker(sp)
                                showSpeakerMenu = false
                            }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "上個月")
                }
                Text(
                    "${displayedMonth.year} 年 ${displayedMonth.monthValue} 月",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "下個月")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendBadge(color = normalBg, textColor = normalFg, label = "正常 $normalCount", modifier = Modifier.weight(1f))
            LegendBadge(color = delayedBg, textColor = delayedFg, label = "延遲 $delayedCount", modifier = Modifier.weight(1f))
            LegendBadge(color = missingBg, textColor = missingFg, label = "未報 $missingCount", modifier = Modifier.weight(1f))
            LegendBadge(color = holidayReportedBg, textColor = holidayReportedFg, label = "假日 $holidayReportedCount", modifier = Modifier.weight(1f))
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("日", "一", "二", "三", "四", "五", "六").forEach { wd ->
                Text(
                    text = wd,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        var horizontalDrag by remember { mutableFloatStateOf(0f) }
        val totalSlots = firstDayOffset + daysInMonth
        val rows = (totalSlots + 6) / 7
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(displayedMonth) {
                    detectHorizontalDragGestures(
                        onDragStart = { horizontalDrag = 0f },
                        onHorizontalDrag = { _, dragAmount -> horizontalDrag += dragAmount },
                        onDragCancel = { horizontalDrag = 0f },
                        onDragEnd = {
                            if (horizontalDrag > 80f) {
                                displayedMonth = displayedMonth.minusMonths(1)
                            } else if (horizontalDrag < -80f) {
                                displayedMonth = displayedMonth.plusMonths(1)
                            }
                            horizontalDrag = 0f
                        }
                    )
                },
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until 7) {
                        val slot = r * 7 + c
                        val dayNum = slot - firstDayOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val date = displayedMonth.atDay(dayNum)
                            val status = statusFor(date)
                            val dayLogs = speakerLogs[date].orEmpty()
                            val isSelected = selectedDate == date
                            val bg = when (status) {
                                DayReportStatus.NORMAL -> normalBg
                                DayReportStatus.DELAYED -> delayedBg
                                DayReportStatus.MISSING -> missingBg
                                DayReportStatus.ALL_MISSING -> allMissingBg
                                DayReportStatus.HOLIDAY_REPORTED -> holidayReportedBg
                                DayReportStatus.HOLIDAY_NONE -> holidayNoneBg
                                DayReportStatus.FUTURE -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }
                            val fg = when (status) {
                                DayReportStatus.NORMAL -> normalFg
                                DayReportStatus.DELAYED -> delayedFg
                                DayReportStatus.MISSING -> missingFg
                                DayReportStatus.ALL_MISSING -> allMissingFg
                                DayReportStatus.HOLIDAY_REPORTED -> holidayReportedFg
                                DayReportStatus.HOLIDAY_NONE -> holidayNoneFg
                                DayReportStatus.FUTURE -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.15f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { selectedDate = date }
                                    .padding(2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val hasInferredDate = dayLogs.any {
                                    it.anomalyReason?.contains("時間推測") == true || it.anomalyReason?.contains("未寫日期") == true
                                }
                                val dayLabel = when {
                                    status == DayReportStatus.ALL_MISSING -> "$dayNum*"
                                    hasInferredDate -> "$dayNum•"
                                    else -> dayNum.toString()
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = dayLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = fg
                                    )
                                    if (dayLogs.size > 1) {
                                        Text(
                                            text = "×${dayLogs.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1.15f))
                        }
                    }
                }
            }
        }

        val detailDate = selectedDate
        if (detailDate != null) {
            val logs = speakerLogs[detailDate].orEmpty()
            val status = statusFor(detailDate)
            val statusLabel = when (status) {
                DayReportStatus.NORMAL -> "正常回報"
                DayReportStatus.DELAYED -> "延遲回報（超過隔日 01:00）"
                DayReportStatus.MISSING -> "未回報"
                DayReportStatus.ALL_MISSING -> "全體業務未回報*"
                DayReportStatus.HOLIDAY_REPORTED -> "假日回報"
                DayReportStatus.HOLIDAY_NONE -> "假日（免回報）"
                DayReportStatus.FUTURE -> "未來日期"
            }

            Text(
                text = "$detailDate · $statusLabel",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            if (logs.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = when (status) {
                            DayReportStatus.MISSING -> "該日無回報紀錄。"
                            DayReportStatus.ALL_MISSING -> "當日所有業務皆無回報紀錄。"
                            DayReportStatus.HOLIDAY_NONE -> "台灣假日／週末，免回報。"
                            else -> "尚未到該日期。"
                        },
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(logs, key = { it.id }) { item ->
                        val submitDt = item.uploadDate.atTime(parseUploadTime(item.uploadTime))
                        val isLate = submitDt.isAfter(detailDate.plusDays(1).atTime(1, 0))
                        val isInferred = item.anomalyReason?.contains("時間推測") == true ||
                            item.anomalyReason?.contains("未寫日期") == true
                        val delayedCardBg = if (darkTheme) Color(0xFF4A3800) else Color(0xFFFFF4C2)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isLate) delayedCardBg else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "上傳時間：${item.uploadDate} ${item.uploadTime}" +
                                            if (isLate) "（超過隔日 01:00）" else "（期限內）",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isInferred) {
                                        Text(
                                            text = "時間推測日期",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (darkTheme) Color(0xFFFFD54F) else Color(0xFF8D4E00),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (darkTheme) Color(0xFF5D4200) else Color(0xFFFFE082))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (!item.anomalyReason.isNullOrBlank()) {
                                    Text(
                                        text = "備註：${item.anomalyReason}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                Text(
                                    text = item.content,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ViewerSettingsTab(
    state: ViewerUiState,
    onSelectTheme: (ThemeMode) -> Unit,
    onSetDeveloperMode: (Boolean) -> Unit,
    onSetOverwrite: (Boolean) -> Unit,
    onClearAllLogs: () -> Unit,
    onClearLogsInRange: (LocalDate, LocalDate) -> Unit
) {
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var clearStartText by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var clearEndText by remember { mutableStateOf(LocalDate.now().toString()) }
    var versionTapCount by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 黑白切換模組
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("外觀與黑白切換", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.themeMode == ThemeMode.SYSTEM,
                        onClick = { onSelectTheme(ThemeMode.SYSTEM) },
                        label = { Text("跟隨系統") }
                    )
                    FilterChip(
                        selected = state.themeMode == ThemeMode.LIGHT,
                        onClick = { onSelectTheme(ThemeMode.LIGHT) },
                        label = { Text("淺色模式") }
                    )
                    FilterChip(
                        selected = state.themeMode == ThemeMode.DARK,
                        onClick = { onSelectTheme(ThemeMode.DARK) },
                        label = { Text("深色模式") }
                    )
                }
            }
        }

        // 清除資料模組
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("清除資料（目前共 ${state.entries.size} 筆）", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = clearStartText,
                        onValueChange = { clearStartText = it },
                        label = { Text("起始日期") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = clearEndText,
                        onValueChange = { clearEndText = it },
                        label = { Text("結束日期") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                val startParsed = runCatching { LocalDate.parse(clearStartText.trim()) }.getOrNull()
                val endParsed = runCatching { LocalDate.parse(clearEndText.trim()) }.getOrNull()
                OutlinedButton(
                    onClick = {
                        if (startParsed != null && endParsed != null && !endParsed.isBefore(startParsed)) {
                            onClearLogsInRange(startParsed, endParsed)
                        }
                    },
                    enabled = state.entries.isNotEmpty() && startParsed != null && endParsed != null && !endParsed.isBefore(startParsed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("清除指定日期區間紀錄")
                }
                OutlinedButton(
                    onClick = { showClearAllConfirm = true },
                    enabled = state.entries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("清空全部儲存紀錄", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // 隱藏開發者模式觸發區
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (!state.developerMode) {
                        versionTapCount++
                        if (versionTapCount >= 7) {
                            versionTapCount = 0
                            onSetDeveloperMode(true)
                        }
                    }
                }
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("特攻隊日誌檢視（唯讀版）", fontWeight = FontWeight.Bold)
                Text(
                    text = "版本 v${BuildConfig.VERSION_NAME} · 預設展延匯入 .json",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (state.developerMode) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("開發者模式", fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("覆蓋模式匯入", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "開啟後，導入 .json 時將取代全部舊紀錄（預設為展延模式）。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.overwriteOnImport,
                            onCheckedChange = onSetOverwrite
                        )
                    }
                    TextButton(onClick = { onSetDeveloperMode(false) }) {
                        Text("關閉開發者模式")
                    }
                }
            }
        }
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text("確認清空紀錄") },
            text = { Text("確定要刪除所有已儲存的 ${state.entries.size} 筆日誌紀錄嗎？") },
            confirmButton = {
                Button(onClick = {
                    onClearAllLogs()
                    showClearAllConfirm = false
                }) {
                    Text("確認清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun LegendBadge(
    color: Color,
    textColor: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(textColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun queryFileName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return c.getString(idx) ?: "squadlog.json"
        }
    }
    return uri.lastPathSegment ?: "squadlog.json"
}
