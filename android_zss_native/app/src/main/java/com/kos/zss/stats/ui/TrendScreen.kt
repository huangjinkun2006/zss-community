package com.kos.zss.stats.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun TrendScreen(vm: StatsViewModel = viewModel()) {
    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
            IosTopBar("在线趋势")
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (vm.state) {
                    is StatsViewModel.State.Idle, is StatsViewModel.State.Loading -> LoadingBlock("正在加载趋势…")
                    is StatsViewModel.State.Failed -> ErrorBlock(
                        (vm.state as StatsViewModel.State.Failed).msg, SfIcons.ShowChart
                    ) { vm.refresh() }
                    else -> {
                        val s = vm.stats
                        if (s == null) LoadingBlock() else {
                            val today = s.trend.today.mapNotNull { it.getOrNull(1)?.toFloat() }
                            val yesterday = s.trend.yesterday.mapNotNull { it.getOrNull(1)?.toFloat() }
                            val peak = s.trend.peakToday ?: (today.maxOrNull()?.toInt() ?: 0)
                            Column(
                                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StatCard("$peak", "今日峰值", Z.Gold, Modifier.weight(1f))
                                    StatCard("${s.online.total}", "当前在线", IOS.Blue, Modifier.weight(1f))
                                }
                                IosGroup {
                                    Text(
                                        "在线人数 · 今日 vs 昨日", fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isDark()) Color.White else IOS.Label,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    )
                                    ChartView(today, yesterday, Modifier.fillMaxWidth().height(200.dp).padding(horizontal = 12.dp))
                                    Row(
                                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        LegendDot(IOS.Blue); Spacer(Modifier.width(5.dp))
                                        Text("今日", fontSize = 11.sp, color = IOS.Gray)
                                        Spacer(Modifier.width(16.dp))
                                        LegendDot(IOS.Gray.copy(0.5f)); Spacer(Modifier.width(5.dp))
                                        Text("昨日", fontSize = 11.sp, color = IOS.Gray)
                                    }
                                }
                                Text(
                                    "数据每 ${com.kos.zss.stats.store.Settings.refreshInterval} 秒自动刷新",
                                    fontSize = 11.sp, color = IOS.Gray,
                                    modifier = Modifier.fillMaxWidth(),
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
fun LegendDot(color: Color) {
    Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color))
}

@Composable
fun ChartView(today: List<Float>, yesterday: List<Float>, modifier: Modifier) {
    val grid = if (isDark()) IOS.SeparatorDark else IOS.Separator
    Canvas(modifier) {
        if (today.isEmpty() && yesterday.isEmpty()) return@Canvas
        val all = today + yesterday
        val maxV = (all.maxOrNull() ?: 1f) * 1.15f
        val span = maxOf(maxV, 1f)
        val h = size.height
        // 网格线
        for (i in 0..4) {
            val y = h * i / 4f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
        }
        fun drawLinePath(data: List<Float>, color: Color, width: Float) {
            if (data.size < 2) return
            val dx = size.width / (data.size - 1)
            val path = Path()
            data.forEachIndexed { i, v ->
                val x = i * dx
                val y = h - (v / span) * h
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = width))
        }
        drawLinePath(yesterday, IOS.Gray.copy(0.6f), 3f)
        drawLinePath(today, IOS.Blue, 5f)
    }
}
