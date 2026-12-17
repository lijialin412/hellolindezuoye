package com.example.inspectionlab4

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun Long.formatTime(pattern: String): String =
    SimpleDateFormat(pattern, Locale.SIMPLIFIED_CHINESE).format(Date(this))

private fun healthAssessment(record: InspectionRecord): Pair<Int, String> {
    var score = 60
    if (record.photos().isNotEmpty()) score += 15
    if (record.note.isNotBlank()) score += 10
    if (record.location.isNotBlank()) score += 5
    if (record.inspectorName.isNotBlank() && record.inspectorName != "未设置") score += 10

    val abnormalKeywords = listOf("故障", "损坏", "异常", "漏水", "停用", "坏", "报警", "松动")
    val abnormal = abnormalKeywords.any { record.note.contains(it, ignoreCase = true) }
    if (abnormal) score -= 25
    score = score.coerceIn(0, 100)

    val label = when {
        abnormal -> "需复检"
        score >= 90 -> "优"
        score >= 75 -> "良"
        else -> "一般"
    }
    return score to label
}

@Composable
fun InspectionHistoryScreen(dao: InspectionRecordDao, onOpen: (Long) -> Unit) {
    val records by remember(dao) { dao.observeAll() }.collectAsState(initial = null)
    var query by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("历史记录", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜索设备、地址或巡检员") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        val current = records
        when {
            current == null -> item { Text("正在读取历史记录") }
            current.isEmpty() -> item { Text("暂无巡检记录") }
            else -> {
                val filtered = current.filter { r ->
                    query.isBlank() ||
                            r.deviceName.contains(query, ignoreCase = true) ||
                            r.location.contains(query, ignoreCase = true) ||
                            r.inspectorName.contains(query, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    item { Text("没有匹配“$query”的记录") }
                } else {
                    filtered.groupBy { it.recordedAt.formatTime("yyyy年M月d日") }.forEach { (day, entries) ->
                        item(key = day) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(day, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        "${entries.size} 条",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        items(entries, key = { it.id }) { record ->
                            val (score, label) = healthAssessment(record)
                            val badgeBg = if (label == "需复检") Color(0xFFFFE4E1) else Color(0xFFE8F5E9)
                            val badgeFg = if (label == "需复检") Color(0xFFD32F2F) else Color(0xFF1B7A36)

                            Card(
                                onClick = { onOpen(record.id) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().testTag("history_${record.id}")
                            ) {
                                ListItem(
                                    headlineContent = { Text(record.deviceName, fontWeight = FontWeight.Medium) },
                                    supportingContent = {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(record.location)
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                SmallTag("已巡检", Color(0xFFE3F4E7), Color(0xFF1B7A36))
                                                SmallTag("${record.photos().size} 张照片", Color(0xFFE8EEFA), Color(0xFF164BB8))
                                                SmallTag("评估 $score · $label", badgeBg, badgeFg)
                                            }
                                        }
                                    },
                                    trailingContent = {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(record.recordedAt.formatTime("HH:mm"))
                                            Text("›")
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallTag(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(50)) {
        Text(
            text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun HealthScoreBadge(score: Int, label: String) {
    val color = when {
        label == "需复检" -> Color(0xFFD32F2F)
        score >= 90 -> Color(0xFF1B7A36)
        score >= 75 -> Color(0xFFF9A825)
        else -> Color(0xFFEF6C00)
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(76.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            drawArc(
                color = Color(0xFFE3E8F0),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = 12f)
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * score / 100f,
                useCenter = false,
                style = Stroke(width = 12f)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$score", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
fun InspectionDetailScreen(dao: InspectionRecordDao, id: Long, onBack: () -> Unit) {
    val record by remember(dao, id) { dao.observeById(id) }.collectAsState(initial = null)
    val context = LocalContext.current
    var shareHint by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeading("巡检详情", onBack)
        val item = record
        if (item == null) {
            Text("正在加载或记录不存在")
        } else {
            val (score, label) = healthAssessment(item)

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.deviceName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallTag("已巡检", Color(0xFFE3F4E7), Color(0xFF1B7A36))
                                SmallTag("${item.photos().size} 张照片", Color(0xFFE8EEFA), Color(0xFF164BB8))
                            }
                        }
                        HealthScoreBadge(score, label)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("时间  ${item.recordedAt.formatTime("yyyy年M月d日 HH:mm")}")
                    Text("地址  ${item.location}")
                    if (item.inspectorName.isNotBlank()) Text("巡检员  ${item.inspectorName}")
                    Surface(
                        color = if (label == "需复检") Color(0xFFFFF1F0) else Color(0xFFF0F8F2),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            if (label == "需复检") "智能评估：备注含异常关键词，建议尽快安排复检"
                            else "智能评估：记录完整，设备运行状态良好",
                            modifier = Modifier.padding(10.dp),
                            color = if (label == "需复检") Color(0xFFB3261E) else Color(0xFF1B7A36),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Text("现场照片", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (item.photos().isEmpty()) Text("暂无照片")
            else PhotoStrip(
                item.photos(),
                watermark = "${item.location} · ${item.inspectorName}"
            )

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("备注", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(item.note.ifBlank { "无备注" })
                }
            }

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("电子巡检凭证", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "凭证编号：INS-${item.id}-${item.recordedAt}\n" +
                                "评估结果：$score 分（$label）",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = {
                            val shareText = buildString {
                                appendLine("【校园设备巡检电子凭证】")
                                appendLine("凭证编号：INS-${item.id}-${item.recordedAt}")
                                appendLine("设备：${item.deviceName}")
                                appendLine("地址：${item.location}")
                                appendLine("时间：${item.recordedAt.formatTime("yyyy-MM-dd HH:mm")}")
                                appendLine("巡检员：${item.inspectorName}")
                                appendLine("照片：${item.photos().size} 张")
                                appendLine("备注：${item.note.ifBlank { "无" }}")
                                appendLine("智能评估：${score} 分（$label）")
                                append("轨迹与巡检记录已归档于本机")
                            }.trim()

                            val clipboard = context.getSystemService(
                                android.content.Context.CLIPBOARD_SERVICE
                            ) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(
                                android.content.ClipData.newPlainText("巡检凭证", shareText)
                            )

                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "校园设备巡检电子凭证")
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(send, "分享巡检凭证"))
                            shareHint = "电子凭证已生成并复制到剪贴板"
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("生成并分享电子巡检凭证")
                    }
                    shareHint?.let {
                        Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

internal fun InspectionRecord.photos(): List<String> =
    photoNames.lineSequence().filter(String::isNotBlank).toList()