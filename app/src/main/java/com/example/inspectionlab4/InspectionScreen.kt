package com.example.inspectionlab4

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun InspectionScreen(
    controller: InspectionController,
    recordDao: InspectionRecordDao,
    onOpen: (InspectionTask) -> Unit,
) {
    val recordedTaskIds by remember(recordDao) { recordDao.observeRecordedTaskIds() }
        .collectAsState(initial = emptyList())
    val recordedTasks = remember(recordedTaskIds) { recordedTaskIds.toSet() }
    val records by remember(recordDao) { recordDao.observeAll() }
        .collectAsState(initial = emptyList<InspectionRecord>())
    val photoCount = records.sumOf { it.photos().size }

    val state = controller.state
    val loading = state.phase == LoadPhase.LOADING

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "校园设备巡检",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatChip("累计记录", "${records.size} 条", Modifier.weight(1f))
                        StatChip("已完成", "${recordedTasks.size} 台", Modifier.weight(1f))
                        StatChip("归档照片", "$photoCount 张", Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("巡检员设置", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    InspectorNameSettings()
                }
            }
        }

        item {
            OutlinedTextField(
                value = controller.room,
                onValueChange = controller::selectRoom,
                label = { Text("教室（例如 A203、A204）") },
                enabled = !loading,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("room"),
            )
        }

        item {
            Button(
                enabled = !loading && controller.room.isNotBlank(),
                onClick = { controller.load() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("load"),
            ) { Text("查询设备") }
        }

        if (state.phase != LoadPhase.SUCCESS && !loading) {
            item {
                TextButton(onClick = {
                    onOpen(InspectionTask("demo-projector", "投影仪（本地示例）", "A203", "待巡检"))
                }) { Text("打开本地示例设备") }
            }
        }

        when (state.phase) {
            LoadPhase.INITIAL -> item { Text(state.message.ifEmpty { "输入教室后查询巡检任务。" }) }
            LoadPhase.LOADING -> item {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = controller::cancel) { Text("取消查询") }
            }
            LoadPhase.EMPTY -> item { Text("该教室暂无巡检任务") }
            LoadPhase.ERROR -> item {
                Text("查询失败：${state.message}", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { controller.load(retry = true) }) { Text("重试") }
            }
            LoadPhase.SUCCESS -> {
                val doneCount = state.tasks.count { it.id in recordedTasks }
                item {
                    Text(
                        "设备列表（共 ${state.tasks.size} 台 · 已完成 $doneCount）",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(state.tasks, key = { it.id }) { task ->
                    val done = task.id in recordedTasks
                    val status = if (done) "已完成" else task.status.ifBlank { "待巡检" }
                    Card(
                        onClick = { onOpen(task) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().testTag("task_${task.id}")
                    ) {
                        ListItem(
                            headlineContent = { Text(task.deviceName, fontWeight = FontWeight.Medium) },
                            supportingContent = {
                                Row(
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(task.location)
                                    StatusBadge(done, status)
                                }
                            },
                            trailingContent = { Text("›") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.75f)
    ) {
        Column(
            Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
        ) {
            Text(value, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StatusBadge(done: Boolean, text: String) {
    val bg = if (done) Color(0xFFE3F4E7) else Color(0xFFFFF2D9)
    val fg = if (done) Color(0xFF1B7A36) else Color(0xFF9A6200)
    Surface(color = bg, shape = RoundedCornerShape(50)) {
        Text(
            text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}