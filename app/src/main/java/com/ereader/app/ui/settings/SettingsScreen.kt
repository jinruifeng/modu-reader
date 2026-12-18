package com.ereader.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ereader.app.data.model.PageMode
import com.ereader.app.data.model.ReaderFont
import com.ereader.app.data.model.ReaderTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val vm: SettingsViewModel = viewModel()
    val s by vm.settings.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()

    var fontMessage by remember { mutableStateOf<String?>(null) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importFont(it) { _, msg -> fontMessage = msg } }
    }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val noteExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri?.let { vm.exportNotes(it) { _, msg -> exportMessage = msg } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                }
            )
        }
    ) { padding ->
        // 用 LazyColumn 替代 Column + verticalScroll：只组合可见项，滑动不再一次性测量
        // 全部滑块/音色卡片/统计图表，解决设置页上下滑动卡顿。
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = padding.calculateTopPadding() + 12.dp,
                bottom = padding.calculateBottomPadding() + 12.dp
            )
        ) {
            item { SectionTitle("阅读外观") }
            item { ThemeRow(s.theme) { vm.setTheme(it) } }
            item { SliderRow("字号", s.fontSize, 12f..36f, { "${it.toInt()} sp" }) { vm.setFontSize(it) } }
            item { SliderRow("行距", s.lineHeight, 1.1f..2.4f, { String.format("%.2f", it) }) { vm.setLineHeight(it) } }
            item { SliderRow("亮度", s.brightness, 0.2f..1f, { "${(it * 100).toInt()}%" }) { vm.setBrightness(it) } }

            item { Spacer(Modifier.height(8.dp)) }
            item { SectionTitle("字体") }
            item { FontRow(s.font, s.fontWeight, fontPicker, vm) }
            item {
                fontMessage?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("阅读统计") }
            item { StatsSection(stats) }

            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("翻页与操作") }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("翻页方式", modifier = Modifier.weight(1f))
                    FilterChip(
                        selected = s.pageMode == PageMode.PAGED,
                        onClick = { vm.setPageMode(PageMode.PAGED) },
                        label = { Text("翻页") }
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterChip(
                        selected = s.pageMode == PageMode.SCROLL,
                        onClick = { vm.setPageMode(PageMode.SCROLL) },
                        label = { Text("滚动") }
                    )
                }
            }
            item { SwitchRow("音量键上下翻页", s.volumeKeyTurn) { vm.setVolume(it) } }
            item { SwitchRow("屏幕常亮", s.keepScreenOn) { vm.setKeepAwake(it) } }
            item { SwitchRow("段落首行缩进", s.paragraphIndent) { vm.setIndent(it) } }

            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("数据") }
            item {
                Column {
                    Text("把全书书签与摘录导出为 TXT 文件，永久保存在本地。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { noteExporter.launch("我的阅读摘录.txt") }) {
                        Text("导出书签摘录")
                    }
                    exportMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
            item { SectionTitle("关于") }
            item { Text(
                "墨读 v${com.ereader.app.BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium
            ) }
            item {
                Text(
                    "支持 EPUB / TXT / MOBI / AZW3 / PDF / CBZ\n精细排版 · 6 种护眼背景 · 书架分组 · 继续阅读 · 批量导入 · 节内搜索 · 摘录导出 · 阅读时长统计\n完全离线、永久免费、无网络权限。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 10.dp)
    )
}

@Composable
private fun ThemeRow(currentTheme: ReaderTheme, onSelect: (ReaderTheme) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("背景色", modifier = Modifier.padding(end = 12.dp))
        ReaderTheme.entries.forEach { theme ->
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(34.dp)
                    .background(theme.background, RoundedCornerShape(8.dp))
                    .border(
                        if (theme == currentTheme) 2.dp else 1.dp,
                        if (theme == currentTheme) MaterialTheme.colorScheme.primary else Color.Gray,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelect(theme) }
            )
        }
    }
    Text(
        currentTheme.label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onCommit: (Float) -> Unit
) {
    // 拖动只更新本地状态，松手才写 DataStore：避免每帧磁盘事务导致设置页卡顿。
    var local by remember { mutableFloatStateOf(value) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!dragging) local = value
    }
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f))
            Text(format(local), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = local,
            onValueChange = { dragging = true; local = it },
            onValueChangeFinished = { dragging = false; onCommit(local) },
            valueRange = range
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun FontRow(
    font: ReaderFont,
    fontWeight: Int,
    fontPicker: androidx.activity.result.ActivityResultLauncher<Array<String>>,
    vm: SettingsViewModel
) {
    Text("字体族", style = MaterialTheme.typography.bodyMedium)
    // 两行布局，每行 2 个，避免长标签（如"黑体·无衬线"）被挤压成两行。
    val fontChoices = listOf(
        ReaderFont.SERIF to "宋体",
        ReaderFont.SYSTEM to "系统",
        ReaderFont.SANS to "黑体",
        ReaderFont.MONO to "等宽"
    )
    fontChoices.chunked(2).forEach { row ->
        Row(verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            row.forEach { (item, shortLabel) ->
                FilterChip(
                    selected = font == item,
                    onClick = { vm.setFont(item) },
                    label = { Text(shortLabel, maxLines = 1) },
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        FilterChip(
            selected = font == ReaderFont.CUSTOM,
            onClick = { fontPicker.launch(arrayOf("application/x-font-ttf", "font/ttf", "application/octet-stream")) },
            label = { Text("导入字体") }
        )
        Spacer(Modifier.width(8.dp))
        Text("字重：", style = MaterialTheme.typography.bodyMedium)
        FilterChip(selected = fontWeight <= 400, onClick = { vm.setFontWeight(400) }, label = { Text("常规") })
        Spacer(Modifier.width(6.dp))
        FilterChip(selected = fontWeight >= 600, onClick = { vm.setFontWeight(700) }, label = { Text("加粗") })
    }
    Text(
        "可导入手机里的 TTF / OTF 字体文件，导入后自动启用；自定义字体仅本机使用。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun StatsSection(stats: com.ereader.app.data.repository.BookRepository.ReadingStats) {
    fun fmt(ms: Long): String {
        val min = ms / 60000
        return if (min < 60) "$min 分钟" else "${min / 60} 小时 ${min % 60} 分"
    }
    Text("今日阅读 ${fmt(stats.todayMs)} · 累计 ${fmt(stats.totalMs)}", style = MaterialTheme.typography.bodyMedium)
    Text(
        "共 ${stats.days} 天 · ${stats.sessions} 次阅读会话",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp)
    )
    if (stats.daily.isNotEmpty()) {
        // 【图表可读性修复】柱状图只展示最近 7 天，最大值必须取同样这 7 天。
        // 旧代码取全部约 14 天的 max，若较早的某天异常高，近 7 天柱形会被压成几乎看不见的矮条。
        val shown = stats.daily.takeLast(7)
        val max = shown.maxOf { it.total }.coerceAtLeast(1)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            shown.forEach { d ->
                val h = (d.total.toFloat() / max * 56f).dp.coerceAtLeast(2.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(h)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                    )
                    Text(
                        d.date.takeLast(2),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
