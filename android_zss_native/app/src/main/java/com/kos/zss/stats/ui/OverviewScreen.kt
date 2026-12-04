package com.kos.zss.stats.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kos.zss.stats.api.ModeNow
import com.kos.zss.stats.store.LocalProfileStore
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
private fun overviewLabel() = if (isDark()) Color.White else IOS.Label

@Composable
private fun overviewLabel2() = if (isDark()) Color.White.copy(0.6f) else IOS.Label2

@Composable
fun OverviewScreen(vm: StatsViewModel = viewModel()) {
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        vm.startAutoRefresh()
        while (true) { delay(1000); tick = System.currentTimeMillis() }
    }
    DisposableEffect(Unit) { onDispose { vm.stopAutoRefresh() } }

    val st = vm.state
    val scroll = rememberScrollState()
    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
            IosLargeTopBar("总览", scrollState = scroll)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (st) {
                    is StatsViewModel.State.Idle, is StatsViewModel.State.Loading -> LoadingBlock()
                    is StatsViewModel.State.Failed -> ErrorBlock(st.msg) { vm.refresh() }
                    is StatsViewModel.State.Loaded -> {
                        val s = vm.stats
                        if (s == null) LoadingBlock() else {
                            Column(
                                Modifier.fillMaxSize().verticalScroll(scroll)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                ServerTimeCard(iso = s.iso, ts = vm.serverTs, receivedAt = vm.lastUpdate, now = tick)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StatCard("${s.online.total}", "在线", Z.Blue, Modifier.weight(1f))
                                    StatCard("${s.online.ingame}", "游戏中", Z.Green, Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StatCard("${s.online.lobby}", "大厅", Z.Gold, Modifier.weight(1f))
                                    StatCard("${s.online.waiting}", "等待", IOS.Gray, Modifier.weight(1f))
                                }
                                SectionTitle("日活跃", s.dau.todayDate)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StatCard("${s.dau.today}", "今日登录", Z.Blue, Modifier.weight(1f))
                                    StatCard("${s.dau.yesterday}", "昨日登录", IOS.Gray, Modifier.weight(1f))
                                }
                                SectionTitle("当前在线 · 各模式占比", "共 ${s.online.total} 人")
                                DonutCard(modes = s.modesNow, total = s.online.total)
                                if (s.prefer24h.modes.isNotEmpty()) {
                                    SectionTitle("近 24 小时热门", "${s.prefer24h.samples} 样本")
                                    IosGroup {
                                        s.prefer24h.modes.take(5).forEachIndexed { i, m ->
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                                    color = if (i < 3) Z.Gold else IOS.Gray,
                                                    modifier = Modifier.width(18.dp)
                                                )
                                                Text(m.modeCN.ifBlank { "自定义" }, fontSize = 13.sp,
                                                    color = overviewLabel(), modifier = Modifier.weight(1f))
                                                Text("${m.joins} 次 · ${m.minutes} 分钟", fontSize = 11.sp,
                                                    color = overviewLabel2())
                                            }
                                            if (i < minOf(4, s.prefer24h.modes.size - 1)) IosSeparator(startIndent = 13)
                                        }
                                    }
                                }
                                if (s.iso.isNotBlank()) Text(
                                    "更新于 ${s.iso}", fontSize = 11.sp,
                                    color = IOS.Gray,
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                Spacer(Modifier.height(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ServerTimeCard(iso: String, ts: Double, receivedAt: Long, now: Long) {
    val datePart = iso.take(10).ifBlank { "—" }
    // 服务端时间 = 服务端 ts + 本机流逝时间；时区固定 Asia/Shanghai
    val elapsed = if (receivedAt > 0) (now - receivedAt) else 0
    val serverMs = (ts * 1000).toLong() + elapsed
    val timeText = remember(serverMs, now) {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone("Asia/Shanghai") }
        fmt.format(Date(serverMs))
    }
    IosGroup {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(IOS.Blue.copy(0.15f)),
                contentAlignment = Alignment.Center
            ) { SfIcon(SfIcons.Schedule, null, tint = IOS.Blue, modifier = Modifier.size(19.dp)) }
            Spacer(Modifier.width(13.dp))
            Column {
                Text("服务端实时时间", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = overviewLabel())
                Text(datePart, fontSize = 11.sp, color = IOS.Gray)
            }
            Spacer(Modifier.weight(1f))
            Text(timeText, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = IOS.Blue)
        }
    }
}

private fun barColor(i: Int) = listOf(Z.ChartBlue, Z.ChartGreen, Z.ChartGold, Z.ChartPurple, Z.ChartPink)[i % 5]

@Composable
fun DonutCard(modes: List<ModeNow>, total: Int) {
    IosGroup {
        Text("模式分布", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = overviewLabel(),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp))
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(180.dp)) {
                val stroke = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round)
                drawArc(color = IOS.Separator, startAngle = 0f, sweepAngle = 360f,
                    useCenter = false, style = stroke)
                val sum = modes.sumOf { it.count }.coerceAtLeast(1)
                var start = -90f
                modes.forEachIndexed { i, m ->
                    val sweep = 360f * m.count.toFloat() / sum.toFloat()
                    val gap = if (sweep > 6f) 3f else 0f
                    if (sweep > 0f) drawArc(color = barColor(i), startAngle = start + gap / 2,
                        sweepAngle = (sweep - gap).coerceAtLeast(0f), useCenter = false, style = stroke)
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$total", fontSize = 28.sp, fontWeight = FontWeight.Medium, color = overviewLabel())
                Text("在线", fontSize = 12.sp, color = IOS.Gray)
            }
        }
        modes.forEachIndexed { i, m ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(barColor(i)))
                Spacer(Modifier.width(10.dp))
                Text(m.modeCN.ifBlank { "其他" }, fontSize = 13.sp, color = overviewLabel(), modifier = Modifier.weight(1f))
                Text("${m.count} 人 · ${m.pct.toInt()}%", fontSize = 12.sp, color = IOS.Gray)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
