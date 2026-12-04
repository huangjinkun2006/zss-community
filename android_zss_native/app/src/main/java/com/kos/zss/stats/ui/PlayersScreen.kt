package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kos.zss.stats.api.Player
import com.kos.zss.stats.api.PreferMode

val FILTERS = listOf("全部", "大厅", "等待室", "游戏中")

fun stateColor(state: String): Color = when {
    state.contains("游戏") -> Z.Green
    state.contains("等待") -> Z.Gold
    state.contains("大厅") -> Z.Blue
    else -> IOS.Gray
}

@Composable
private fun playersLabel() = if (isDark()) Color.White else IOS.Label

@Composable
private fun playersLabel2() = if (isDark()) Color.White.copy(0.6f) else IOS.Label2

@Composable
fun PlayersScreen(onOpenProfile: (String, String) -> Unit, onOpenChat: (String, String) -> Unit,
                  onOpenReport: (String) -> Unit, vm: StatsViewModel = viewModel()) {
    var keyword by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var toast by remember { mutableStateOf("") }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { kotlinx.coroutines.delay(1700); toast = "" } }
    val clipboard = LocalClipboardManager.current

    val all = vm.stats?.players ?: emptyList()
    val filtered = all.filter { p ->
        val stateOk = when (filter) {
            1 -> p.state.contains("大厅")
            2 -> p.state.contains("等待")
            3 -> p.state.contains("游戏")
            else -> true
        }
        val kwOk = keyword.isBlank() || listOf(p.uid, p.name, p.room).any { it.contains(keyword, true) }
        stateOk && kwOk
    }
    val prefs = vm.stats?.prefer24h?.modes ?: emptyList()

    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
            IosLargeTopBar("玩家")
            // 微信式：只在首次无数据时显示整页加载/错误；有旧数据时页面照常显示 + 轻量悬浮提示
            when {
                vm.stats == null && (vm.state is StatsViewModel.State.Idle || vm.state is StatsViewModel.State.Loading) ->
                    LoadingBlock("正在加载玩家…")
                vm.stats == null && vm.state is StatsViewModel.State.Failed ->
                    ErrorBlock((vm.state as StatsViewModel.State.Failed).msg) { vm.refresh() }
                else -> {
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        // 轻量状态条：刷新中转圈 / 离线感叹号（不遮挡内容、不整页刷新）
                        if (vm.refreshing || !vm.networkOK) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                if (!vm.networkOK) {
                                    SfIcon(SfIcons.Warning, "网络异常", tint = IOS.Red, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("网络异常，显示上次数据 · ${vm.networkError}", fontSize = 11.sp, color = IOS.Red)
                                } else {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("正在刷新…", fontSize = 11.sp, color = IOS.Gray)
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { vm.refresh() }, modifier = Modifier.size(24.dp)) {
                                    SfIcon(SfIcons.Refresh, "刷新", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                            OutlinedTextField(value = keyword, onValueChange = { keyword = it },
                                placeholder = { Text("搜索 ID / 昵称 / 房间号…", fontSize = 14.sp) },
                                leadingIcon = { SfIcon(SfIcons.Search, null) },
                                trailingIcon = {
                                    if (keyword.isNotBlank()) IconButton(onClick = { keyword = "" }) {
                                        SfIcon(SfIcons.Cancel, null)
                                    }
                                },
                                singleLine = true, modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(11.dp))
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FILTERS.forEachIndexed { i, f ->
                                    val sel = filter == i
                                    Button(onClick = { filter = i },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (sel) IOS.Blue
                                            else if (isDark()) Color.White.copy(0.1f) else IOS.Gray.copy(0.12f),
                                            contentColor = if (sel) Color.White else IOS.Gray
                                        ),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) { Text(f, fontSize = 13.sp) }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            SectionTitle("在线玩家", "共 ${filtered.count()} 人")
                        }
                        LazyColumn(
                            Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (prefs.isNotEmpty()) {
                                item {
                                    SectionTitle("24 小时模式偏好")
                                    Prefer24hCard(prefs)
                                }
                            }
                            if (filtered.isEmpty()) {
                                item {
                                    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        SfIcon(SfIcons.PersonOff, null, tint = IOS.Gray, modifier = Modifier.size(34.dp))
                                        Spacer(Modifier.height(10.dp))
                                        Text(if (keyword.isBlank()) "当前分类没有在线玩家" else "没有匹配的玩家",
                                            fontSize = 13.sp, color = IOS.Gray)
                                    }
                                }
                            }
                            items(filtered, key = { it.uid }) { p ->
                                PlayerRow(p, onOpenProfile, onOpenChat, onOpenReport) {
                                    clipboard.setText(AnnotatedString(p.room)); toast = "房间号已复制"
                                }
                            }
                            // 概况 + 趋势合并（放在玩家列表之后）
                            vm.stats?.let { st -> item { MergedStatsHeader(st) } }
                            item { Spacer(Modifier.height(20.dp)) }
                        }
                    }
                }
            }
        }
        ToastHost(toast, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
fun PlayerRow(p: Player, onOpenProfile: (String, String) -> Unit, onOpenChat: (String, String) -> Unit,
              onOpenReport: (String) -> Unit, onCopyRoom: () -> Unit) {
    val sc = stateColor(p.state)
    IosGroup(Modifier.padding(horizontal = 0.dp)) {
        // 主信息行：头像位省略，昵称+状态+ID 左对齐；操作按钮横排固定在右上角，不再竖排撑高整卡
        Row(
            Modifier.fillMaxWidth().clickable { onOpenProfile(p.uid, p.name) }
                .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f, fill = false)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name.ifBlank { "未知玩家" }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = playersLabel(), maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false))
                    SfIcon(SfIcons.ChevronRight, null, tint = IOS.Gray.copy(0.5f), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(9.dp)).background(sc.copy(0.15f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                        Text(p.state, fontSize = 10.sp, color = sc)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text("ID ${p.uid}", fontSize = 12.sp, color = playersLabel2())
            }
            Spacer(Modifier.width(8.dp))
            // 紧凑操作按钮：横排、固定小尺寸，避免两个标准 Button 竖排把行撑到 86dp
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { onOpenChat(p.uid, p.name) },
                    modifier = Modifier.height(30.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue),
                    shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("私聊", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { onOpenReport(p.uid) },
                    modifier = Modifier.height(30.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = IOS.Blue),
                    shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("举报", fontSize = 12.sp)
                }
            }
        }
        // 详情区：模式 / 房间号 / 活跃时间合并为紧凑行，用极细分隔线与主信息分开
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(0.5.dp)
            .background(if (isDark()) Color.White.copy(0.08f) else Color(0xFF3C3C43).copy(0.08f)))
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)) {
            val last = when { p.idle < 5 -> "刚刚"; p.idle < 60 -> "${p.idle} 秒前"; else -> "${p.idle / 60} 分钟前" }
            if (p.modeCN.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SfIcon(SfIcons.SportsEsports, null, tint = sc, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(p.modeCN, fontSize = 12.sp, color = playersLabel(), maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    Text("活跃 $last", fontSize = 11.sp, color = IOS.Gray)
                }
            } else {
                Text("活跃 $last", fontSize = 11.sp, color = IOS.Gray)
            }
            if (p.room.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.room, fontSize = 11.sp, color = playersLabel2(), maxLines = 1,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = onCopyRoom, contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.height(24.dp)) {
                        SfIcon(SfIcons.ContentCopy, null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp)); Text("复制", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun Prefer24hCard(modes: List<PreferMode>) {
    IosGroup {
        val totalJoins = modes.sumOf { it.joins }
        val totalMinutes = modes.sumOf { it.minutes }
        Text("统计窗口 24 小时 · 进房合计 $totalJoins 次 · 累计在线 $totalMinutes 分钟",
            fontSize = 11.sp, color = playersLabel2(),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp))
        modes.forEachIndexed { i, m ->
            Column(Modifier.padding(horizontal = 13.dp, vertical = 7.dp)) {
                Row {
                    Text(m.modeCN.ifBlank { "自定义房" }, fontSize = 13.sp, color = playersLabel(),
                        modifier = Modifier.weight(1f))
                    Text("${m.joins} 次 · ${m.minutes} 分", fontSize = 11.sp, color = playersLabel2())
                }
                Spacer(Modifier.height(5.dp))
                ProgressBar(m.pct, Z.ChartBlue)
                Spacer(Modifier.height(3.dp))
                ProgressBar(m.pctSecs, Z.ChartGold)
            }
            if (i < modes.lastIndex) IosSeparator()
        }
    }
}

@Composable
private fun MergedStatsHeader(st: com.kos.zss.stats.api.StatsResponse) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("在线" to st.online.total, "游戏中" to st.online.ingame, "大厅" to st.online.lobby).forEach {
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (isDark()) IOS.CardDark else IOS.Card).padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("${it.second}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = IOS.Blue)
                    Text(it.first, fontSize = 11.sp, color = IOS.Gray)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // 饼图：模式分布（从概览合并过来）
        if (st.modesNow.isNotEmpty()) {
            DonutCard(modes = st.modesNow, total = st.online.total)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(if (isDark()) IOS.CardDark else IOS.Card).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("在线趋势 · 今日 vs 昨日", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = playersLabel())
                Spacer(Modifier.height(4.dp))
                Text("今日峰值 ${st.trend?.peakToday ?: 0} 人", fontSize = 11.sp, color = IOS.Gray)
            }
            Text("详见玩家列表下方模式偏好", fontSize = 10.sp, color = IOS.Gray)
        }
    }
}
