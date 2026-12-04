package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.ArchiveMatch
import com.kos.zss.stats.api.ArchiveTx
import com.kos.zss.stats.api.GameData
import com.kos.zss.stats.api.PlayerArchive
import com.kos.zss.stats.api.SocialApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable fun archiveLabel() = if (isDark()) Color.White else IOS.Label
@Composable fun archiveLabel2() = if (isDark()) Color.White.copy(0.6f) else IOS.Label2

/** 服务端返回的时间：通常是格式化字符串，兼容纯数字时间戳 */
fun archiveTs(ts: String): String {
    if (ts.isBlank()) return "—"
    val n = ts.toLongOrNull() ?: return ts
    if (n <= 0) return "—"
    val ms = if (n > 1_000_000_000_000L) n else n * 1000
    return try { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ms)) } catch (_: Exception) { ts }
}

/** 查询任意玩家的游戏档案（服务端代理，管理令牌不在客户端） */
@Composable
fun PlayerArchiveScreen(onBack: () -> Unit) {
    var keyword by remember { mutableStateOf("") }
    var archive by remember { mutableStateOf<PlayerArchive?>(null) }
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(2000); toast = "" } }

    fun doSearch() {
        val k = keyword.trim()
        if (k.isBlank()) { toast = "请输入游戏 ID 或昵称"; return@doSearch }
        if (k.length > 40) { toast = "关键词过长"; return@doSearch }
        loading = true; searched = true; archive = null
        scope.launch {
            try {
                val r = SocialApi.fetchPlayerArchive(k)
                if (r == null) toast = "找不到该玩家" else archive = r
            } catch (e: Exception) {
                toast = e.message ?: "查询失败"
            }
            loading = false
        }
    }

    FeatureScaffold("玩家档案", onBack) {
        Text("输入游戏 ID 或昵称查询公开档案", fontSize = 12.sp, color = archiveLabel2())
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            keyword, { keyword = it },
            label = { Text("游戏 ID / 昵称") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { doSearch() }),
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = IOS.Blue, unfocusedBorderColor = Color(0xFF3C3C43).copy(0.25f)
            )
        )
        Spacer(Modifier.height(12.dp))
        IosButton(if (loading) "查询中…" else "查询档案", onClick = { doSearch() },
            enabled = !loading, modifier = Modifier.fillMaxWidth(), color = Z.Blue)
        Spacer(Modifier.height(18.dp))

        when {
            loading -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Z.Blue)
            }
            archive != null -> ArchiveBody(archive!!)
            searched -> Text("没有找到玩家，换个关键词试试", fontSize = 13.sp, color = archiveLabel2(),
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            else -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SfIcon(SfIcons.Search, null, tint = IOS.Gray, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(10.dp))
                Text("支持按数字 ID 或游戏昵称查询", fontSize = 12.sp, color = archiveLabel2())
                Text("数据来自游戏服，仅展示公开档案", fontSize = 11.sp, color = IOS.Gray)
            }
        }
    }
    ToastHost(toast)
}

@Composable
private fun ArchiveBody(a: PlayerArchive) {
    SectionTitle("玩家信息")
    IosGroup {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            TintedIcon(SfIcons.Person, Z.Blue, 40)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.nick.ifBlank { a.name.ifBlank { "未知玩家" } },
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = archiveLabel())
                Text("ID ${a.uid} · 账号 ${a.name.ifBlank { "—" }}", fontSize = 12.sp, color = archiveLabel2())
            }
            if (a.vipLv > 0) {
                Text("VIP${a.vipLv}", fontSize = 11.sp, color = Z.Gold,
                    modifier = Modifier.background(Z.Gold.copy(0.12f), RoundedCornerShape(8.dp)).padding(6.dp, 3.dp))
            }
        }
        IosSeparator(startIndent = 14)
        DetailRow(SfIcons.CalendarToday, Z.Blue, "注册时间", a.createdAt.ifBlank { "—" })
        DetailRow(SfIcons.Schedule, IOS.Gray, "最近登录", a.lastLogin.ifBlank { "—" })
        DetailRow(SfIcons.SportsEsports, Z.Green, "角色 / 装备", "${a.chars} / ${a.equips}")
        DetailRow(SfIcons.PersonAdd, Z.Gold, "成功邀请", "${a.inviteCount} 人")
    }
    Spacer(Modifier.height(16.dp))
    SectionTitle("资产")
    IosGroup {
        Row(Modifier.fillMaxWidth().padding(vertical = 15.dp)) {
            WalletItem(SfIcons.AttachMoney, Z.Green, "钞票", formatNum(a.money.toDouble()), Modifier.weight(1f))
            WalletItem(SfIcons.Diamond, Z.Blue, "钻石", formatNum(a.diamond.toDouble()), Modifier.weight(1f))
            WalletItem(SfIcons.EmojiEvents, Z.Gold, "皇冠", formatNum(a.crown.toDouble()), Modifier.weight(1f))
            WalletItem(SfIcons.CurrencyYen, IOS.Gray, "累计充值", formatNum(a.pay.toDouble()), Modifier.weight(1f))
        }
    }
    val gd = a.gameData
    if (gd != null && gd.hasData) {
        Spacer(Modifier.height(16.dp))
        SectionTitle("我的游戏数据")
        IosGroup { GameDataBody(gd) }
    }
    if (a.matches.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        SectionTitle("近期战绩", "${a.matches.size} 场")
        IosGroup { a.matches.take(10).forEach { ArchiveMatchRow(it) } }
    }
    if (a.tx.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        SectionTitle("近期流水")
        IosGroup { a.tx.take(10).forEach { ArchiveTxRow(it) } }
    }
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun ArchiveMatchRow(m: ArchiveMatch) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(m.mode.ifBlank { "对局" }, fontSize = 14.sp, color = archiveLabel())
            Text("排名 ${m.rank} · 击杀 ${m.kills} · 伤害 ${m.damage} · 吃鸡 ${m.chiji}",
                fontSize = 11.sp, color = archiveLabel2())
        }
        Text(archiveTs(m.ts), fontSize = 11.sp, color = IOS.Gray)
    }
}

@Composable
private fun ArchiveTxRow(t: ArchiveTx) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t.kind.ifBlank { "变动" }, fontSize = 14.sp, color = archiveLabel())
            Text("余额 ${t.balance}", fontSize = 11.sp, color = archiveLabel2())
        }
        Text("${if (t.delta >= 0) "+" else ""}${t.delta}", fontSize = 13.sp,
            fontWeight = FontWeight.Medium, color = if (t.delta >= 0) Z.Green else Z.Red)
        Spacer(Modifier.width(10.dp))
        Text(archiveTs(t.ts), fontSize = 11.sp, color = IOS.Gray)
    }
}

/** 「我的游戏数据」卡片：段位 + 两列统计网格，深浅主题自动适配。 */
@Composable
private fun GameDataBody(g: GameData) {
    val rankColor = when (g.rankTier) {
        "王者", "钻石", "铂金" -> Z.Gold
        else -> Z.Blue
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TintedIcon(SfIcons.EmojiEvents, rankColor, 38)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("当前段位", fontSize = 11.sp, color = archiveLabel2())
            val tier = g.rankTier.ifBlank { "未定级" }
            Text("$tier (${g.rankProgress}/1000)", fontSize = 18.sp,
                fontWeight = FontWeight.Bold, color = rankColor)
        }
    }
    IosSeparator(startIndent = 14)
    val stats = listOf(
        "场数" to g.matches.toString(),
        "总吃鸡数" to g.wins.toString(),
        "胜率" to String.format(Locale.getDefault(), "%.2f", g.winRate) + "%",
        "总击败数" to g.kills.toString(),
        "击败/被击败" to String.format(Locale.getDefault(), "%.2f", g.kdRatio),
        "总伤害" to g.damage.toString(),
        "单局最大击败" to g.bestKills.toString(),
        "总救人数" to g.revives.toString(),
        "总治疗量" to g.healing.toString()
    )
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        for (i in stats.indices step 2) {
            Row(Modifier.fillMaxWidth()) {
                GameStatItem(stats[i].first, stats[i].second, Z.Blue, Modifier.weight(1f))
                if (i + 1 < stats.size) {
                    GameStatItem(stats[i + 1].first, stats[i + 1].second, Z.Blue, Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GameStatItem(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = color)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 11.sp, color = archiveLabel2())
    }
}
