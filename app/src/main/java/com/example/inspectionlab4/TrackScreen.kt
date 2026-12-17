package com.example.inspectionlab4

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.*

data class TrackPoint(val lat: Double, val lon: Double, val time: Long)

data class TrackRecord(
    val id: Long,
    val inspectorName: String,
    val startedAt: Long,
    val endedAt: Long,
    val points: String
)

private const val TRACK_FILE = "inspection_tracks.txt"

private fun TrackRecord.parsedPoints(): List<TrackPoint> =
    points.split(";").filter { it.isNotBlank() }.mapNotNull { line ->
        val p = line.split(",")
        if (p.size >= 3) {
            val lat = p[0].toDoubleOrNull() ?: return@mapNotNull null
            val lon = p[1].toDoubleOrNull() ?: return@mapNotNull null
            TrackPoint(lat, lon, p[2].toLongOrNull() ?: 0L)
        } else null
    }

private fun loadTracks(context: Context): List<TrackRecord> {
    val file = File(context.filesDir, TRACK_FILE)
    if (!file.exists()) return emptyList()
    return file.readLines().mapNotNull { line ->
        val parts = line.split("||")
        if (parts.size >= 5) {
            TrackRecord(
                id = parts[0].toLongOrNull() ?: return@mapNotNull null,
                inspectorName = parts[1],
                startedAt = parts[2].toLongOrNull() ?: 0L,
                endedAt = parts[3].toLongOrNull() ?: 0L,
                points = parts[4]
            )
        } else null
    }.sortedByDescending { it.startedAt }
}

private fun appendTrack(context: Context, record: TrackRecord) {
    val file = File(context.filesDir, TRACK_FILE)
    val line = "${record.id}||${record.inspectorName}||${record.startedAt}||${record.endedAt}||${record.points}\n"
    file.appendText(line)
}

private fun Double.format4(): String = String.format(Locale.US, "%.4f", this)

private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * atan2(sqrt(a), sqrt(1 - a))
}

private fun trackDistanceMeters(pts: List<TrackPoint>): Double {
    if (pts.size < 2) return 0.0
    var total = 0.0
    for (i in 1 until pts.size) {
        total += haversineMeters(pts[i - 1].lat, pts[i - 1].lon, pts[i].lat, pts[i].lon)
    }
    return total
}

private fun formatDistance(meters: Double): String =
    if (meters >= 1000) String.format(Locale.US, "%.2f km", meters / 1000) else String.format(Locale.US, "%.1f m", meters)

private fun formatDuration(start: Long, end: Long): String {
    val sec = ((end - start) / 1000).coerceAtLeast(0)
    return if (sec >= 60) "${sec / 60} 分 ${sec % 60} 秒" else "${sec} 秒"
}

@Composable
fun TrackScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lm = remember { context.getSystemService(Context.LOCATION_SERVICE) as LocationManager }

    val inspectorName by remember(context) {
        InspectorNameStore.observe(context)
    }.collectAsState(initial = "未设置")

    var recording by remember { mutableStateOf(false) }
    var points by remember { mutableStateOf(listOf<TrackPoint>()) }
    var startedAt by remember { mutableStateOf(0L) }
    var message by remember { mutableStateOf<String?>(null) }
    var tracks by remember { mutableStateOf(listOf<TrackRecord>()) }
    var selectedTrack by remember { mutableStateOf<TrackRecord?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        tracks = withContext(Dispatchers.IO) { loadTracks(context) }
    }

    val listener = remember {
        object : LocationListener {
            override fun onLocationChanged(location: Location) {
                points = points + TrackPoint(location.latitude, location.longitude, location.time)
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) message = "已获得定位权限，请点“开始定位”"
        else message = "请授予定位权限"
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun start() {
        if (!hasPermission()) {
            permissionLauncher.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ))
            return
        }
        points = emptyList()
        startedAt = System.currentTimeMillis()
        recording = true
        message = "正在记录轨迹，请移动模拟器位置"
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
            try {
                if (lm.isProviderEnabled(provider)) {
                    lm.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper())
                }
            } catch (_: Exception) {}
        }
    }

    fun stopAndSave() {
        recording = false
        try { lm.removeUpdates(listener) } catch (_: Exception) {}
        if (points.isEmpty()) {
            message = "未采集到坐标，请先注入模拟位置"
            return
        }
        val endedAt = System.currentTimeMillis()
        val text = points.joinToString(";") { "${it.lat},${it.lon},${it.time}" }
        val newId = (tracks.maxOfOrNull { it.id } ?: 0L) + 1L
        val record = TrackRecord(newId, inspectorName, startedAt, endedAt, text)
        scope.launch {
            withContext(Dispatchers.IO) {
                appendTrack(context, record)
                tracks = loadTracks(context)
            }
            selectedTrack = record
            isPlaying = false
            message = "轨迹已保存，共 ${points.size} 个点"
        }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PageHeading("定位轨迹", onBack)

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("巡检员：$inspectorName", fontWeight = FontWeight.SemiBold)
                Text("当前采集点数：${points.size}")
                Text("支持连续定位、里程统计与动态回放", style = MaterialTheme.typography.bodySmall)
            }
        }

        Button(
            onClick = { if (recording) stopAndSave() else start() },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (recording) "结束并保存轨迹" else "开始定位")
        }

        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        selectedTrack?.let { track ->
            val pts = remember(track.id) { track.parsedPoints() }
            val distance = remember(track.id) { trackDistanceMeters(pts) }
            val duration = remember(track.id) { formatDuration(track.startedAt, track.endedAt) }

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("轨迹 #${track.id}", fontWeight = FontWeight.Bold)
                        Button(onClick = { isPlaying = true }, shape = RoundedCornerShape(50)) {
                            Text("动态回放")
                        }
                    }
                    Text("点数：${pts.size} · 里程：${formatDistance(distance)} · 耗时：$duration")
                    ReplayTrackCanvas(track, isPlaying, Modifier.fillMaxWidth().height(220.dp)) { isPlaying = false }
                    if (pts.isNotEmpty()) {
                        Text("起点：${pts.first().lat.format4()}, ${pts.first().lon.format4()}")
                        Text("终点：${pts.last().lat.format4()}, ${pts.last().lon.format4()}")
                    }
                    TextButton(onClick = { selectedTrack = null; isPlaying = false }) { Text("收起轨迹图") }
                }
            }
        }

        Text("历史轨迹", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tracks, key = { it.id }) { track ->
                val pts = remember(track.id) { track.parsedPoints() }
                val distance = remember(track.id) { trackDistanceMeters(pts) }
                Card(
                    onClick = { selectedTrack = track; isPlaying = true },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ListItem(
                        headlineContent = { Text("轨迹 #${track.id} · ${pts.size} 个点") },
                        supportingContent = {
                            Text("巡检员 ${track.inspectorName} · ${formatDistance(distance)} · ${formatDuration(track.startedAt, track.endedAt)}")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplayTrackCanvas(
    track: TrackRecord,
    isPlaying: Boolean,
    modifier: Modifier,
    onFinished: () -> Unit
) {
    val pts = remember(track.id) { track.parsedPoints() }
    val anim = remember(track.id) { Animatable(if (isPlaying) 0f else 1f) }

    LaunchedEffect(isPlaying, track.id) {
        if (isPlaying) {
            anim.snapTo(0f)
            anim.animateTo(1f, animationSpec = tween(durationMillis = 2500))
            onFinished()
        }
    }

    Canvas(modifier) {
        drawRect(Color(0xFFF5F7FA))
        if (pts.isEmpty()) return@Canvas

        val minLat = pts.minOf { it.lat }
        val maxLat = pts.maxOf { it.lat }
        val minLon = pts.minOf { it.lon }
        val maxLon = pts.maxOf { it.lon }
        val latSpan = (maxLat - minLat).takeIf { it > 1e-7 } ?: 1e-4
        val lonSpan = (maxLon - minLon).takeIf { it > 1e-7 } ?: 1e-4
        val pad = 24f

        fun project(p: TrackPoint): Offset {
            val x = pad + ((p.lon - minLon) / lonSpan).toFloat() * (size.width - 2 * pad)
            val y = size.height - pad - ((p.lat - minLat) / latSpan).toFloat() * (size.height - 2 * pad)
            return Offset(x, y)
        }

        val gridColor = Color(0xFFE0E4EA)
        for (i in 1..4) {
            val x = size.width * i / 5f
            val y = size.height * i / 5f
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
        }

        val progress = anim.value
        val visible = if (progress >= 0.999f || pts.size <= 1) {
            pts
        } else {
            val exact = (pts.size - 1) * progress.coerceIn(0f, 1f)
            val idx = exact.toInt().coerceIn(0, pts.size - 2)
            val frac = exact - idx
            val a = pts[idx]
            val b = pts[idx + 1]
            pts.take(idx + 1) + TrackPoint(
                a.lat + (b.lat - a.lat) * frac,
                a.lon + (b.lon - a.lon) * frac,
                (a.time + (b.time - a.time) * frac).toLong()
            )
        }

        // 完整轨迹淡色底图
        if (pts.size >= 2) {
            val fullPath = Path()
            pts.forEachIndexed { i, p ->
                val o = project(p)
                if (i == 0) fullPath.moveTo(o.x, o.y) else fullPath.lineTo(o.x, o.y)
            }
            drawPath(fullPath, Color(0xFFBBD4F5), style = Stroke(width = 4f))
        }

        // 动态蓝色轨迹
        if (visible.size >= 2) {
            val path = Path()
            visible.forEachIndexed { i, p ->
                val o = project(p)
                if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            drawPath(path, Color(0xFF1E88E5), style = Stroke(width = 7f))
        }

        drawCircle(Color(0xFF2E7D32), 12f, project(pts.first()))
        drawCircle(Color(0xFFFF9800), 12f, project(visible.last()))
        if (progress >= 0.999f) drawCircle(Color(0xFFD32F2F), 12f, project(pts.last()))
    }
}