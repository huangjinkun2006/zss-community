package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.ArchiveMatch
import com.kos.zss.stats.api.SocialApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 玩家战绩页：数据源为服务端档案代理（管理令牌留服务端） */
@Composable
fun BattleRecordScreen(uid: String, name: String, onBack: () -> Unit) {
    var matches by remember { mutableStateOf<List<ArchiveMatch>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var toast by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1800); toast = "" } }

    suspend fun load() {
        loading = true
        if (uid.isNotBlank()) {
            try {
                matches = SocialApi.fetchMatchHistory(uid)
                if (matches.isEmpty()) toast = "暂无战绩记录"
            } catch (e: Exception) { toast = e.message ?: "加载失败" }
        }
        loading = false
    }
    LaunchedEffect(uid) { load() }

    val totalKills = matches.sumOf { it.kills }
    val totalDamage = matches.sumOf { it.damage }
    val chicken = matches.count { it.chiji > 0 }
    val avgRank = if (matches.isNotEmpty()) matches.sumOf { it.rank }.toDouble() / matches.size else 0.0

    FeatureScaffold("游戏战绩", onBack) {
        Text(name.ifBlank { "玩家" } + " · 近期对局记录", fontSize = 12.sp, color = archiveLabel2())
        Spacer(Modifier.height(14.dp))

        if (loading) {
            Box(Modifier.fillMaxWidth().padding(50.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Z.Blue)
            }
        } else if (matches.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                SfIcon(SfIcons.SportsEsports, null, tint = IOS.Gray, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(10.dp))
                Text("暂无战绩记录", fontSize = 13.sp, color = archiveLabel2())
            }
        } else {
            // 汇总
            SectionTitle("战绩概览", "${matches.size} 场")
            IosGroup {
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                    WalletItem(SfIcons.EmojiEvents, Z.Gold, "吃鸡", "$chicken", Modifier.weight(1f))
                    WalletItem(SfIcons.SportsEsports, Z.Blue, "场均排名", if (avgRank > 0) String.format("%.1f", avgRank) else "—", Modifier.weight(1f))
                    WalletItem(SfIcons.Favorite, Z.Red, "总击杀", "$totalKills", Modifier.weight(1f))
                    WalletItem(SfIcons.ShowChart, Z.Green, "总伤害", formatNum(totalDamage.toDouble()), Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(16.dp))
            // 对局列表
            SectionTitle("对局记录")
            IosGroup { matches.forEach { BattleMatchRow(it) } }
            Spacer(Modifier.height(20.dp))
            Text("战绩来自游戏服，仅展示最近 ${matches.size} 场", fontSize = 11.sp,
                color = IOS.Gray, modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    ToastHost(toast)
}

@Composable
private fun BattleMatchRow(m: ArchiveMatch) {
    val isChicken = m.chiji > 0
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TintedIcon(SfIcons.SportsEsports, if (isChicken) Z.Gold else Z.Blue, 32)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.mode.ifBlank { "对局" }, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = archiveLabel())
                if (isChicken) {
                    Spacer(Modifier.width(6.dp))
                    Text("吃鸡", fontSize = 10.sp, color = Z.Gold,
                        modifier = Modifier.background(Z.Gold.copy(0.12f), RoundedCornerShape(6.dp)).padding(4.dp, 2.dp))
                }
            }
            Text("排名 ${m.rank} · 击杀 ${m.kills} · 伤害 ${m.damage}",
                fontSize = 11.sp, color = archiveLabel2())
        }
        Text(archiveTs(m.ts).takeLast(11), fontSize = 10.sp, color = IOS.Gray)
    }
}
