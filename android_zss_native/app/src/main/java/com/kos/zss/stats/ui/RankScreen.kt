package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.ApiException
import com.kos.zss.stats.api.GameApi
import com.kos.zss.stats.api.RankResponse
import com.kos.zss.stats.store.CurrentUser
import kotlinx.coroutines.launch

val BOARDS = listOf(
    "score" to "积分榜", "today_chiji" to "今日吃鸡", "month_chiji" to "本月吃鸡",
    "honour" to "王者之路", "vip" to "VIP积分", "club" to "军团榜"
)

@Composable
private fun rankLabel() = if (isDark()) Color.White else IOS.Label

@Composable
private fun rankLabel2() = if (isDark()) Color.White.copy(0.6f) else IOS.Label2

@Composable
fun RankScreen(onOpenProfile: (String, String) -> Unit) {
    var board by remember { mutableStateOf("score") }
    var data by remember { mutableStateOf<RankResponse?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true; error = ""
        try { data = GameApi.fetchRank(board) }
        catch (e: ApiException) {
            error = if (e.code == "E_AUTH") "请先登录游戏账号" else (e.message ?: "加载失败")
            if (e.code == "E_AUTH") toast = "请先登录游戏账号"
        }
        loading = false
    }
    LaunchedEffect(board) { load() }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { kotlinx.coroutines.delay(1800); toast = "" } }

    val isClub = board == "club"
    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
            IosLargeTopBar("排行榜")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BOARDS.forEach { (key, title) ->
                    val sel = board == key
                    Button(
                        onClick = { board = key },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (sel) IOS.Blue
                            else if (isDark()) Color.White.copy(0.1f) else IOS.Gray.copy(0.12f),
                            contentColor = if (sel) Color.White else IOS.Gray
                        ),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) { Text(title, fontSize = 13.sp) }
                }
            }
            val cn = data?.cn ?: BOARDS.find { it.first == board }?.second.orEmpty()
            Text(cn, fontSize = 12.sp, color = rankLabel2(),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
            when {
                loading -> LoadingBlock("正在加载排行榜…")
                error.isNotBlank() -> ErrorBlock(error) { scope.launch { load() } }
                data?.rows.isNullOrEmpty() -> Box(
                    Modifier.fillMaxWidth().padding(60.dp), contentAlignment = Alignment.Center
                ) { Text("暂无数据", color = IOS.Gray) }
                else -> {
                    LazyColumn(
                        Modifier.fillMaxSize().padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(IOS.Corner))
                            .background(if (isDark()) IOS.CardDark else IOS.Card)
                    ) {
                        // 表头
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#", fontSize = 12.sp, color = IOS.Gray, modifier = Modifier.width(34.dp))
                                Text(if (isClub) "军团" else "玩家", fontSize = 12.sp, color = IOS.Gray,
                                    modifier = Modifier.weight(1f))
                                Text(if (isClub) "皇冠" else "数值", fontSize = 12.sp, color = IOS.Gray,
                                    modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
                            }
                            IosSeparator()
                        }
                        itemsIndexed(data!!.rows) { idx, row ->
                            val rank = row.rank ?: (idx + 1)
                            val isMe = if (isClub) false else (row.uid.isNotBlank() && row.uid == CurrentUser.uid)
                            Column {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .background(if (isMe) IOS.Blue.copy(0.12f) else Color.Transparent)
                                        .clickable(enabled = !isClub && row.uid.isNotBlank()) {
                                            onOpenProfile(row.uid, row.name)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "$rank", fontSize = 13.sp,
                                        fontWeight = if (idx < 3) FontWeight.Bold else FontWeight.Normal,
                                        color = if (idx < 3) Z.Gold else IOS.Gray,
                                        modifier = Modifier.width(34.dp)
                                    )
                                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Text(row.name, fontSize = 14.sp, color = rankLabel(), maxLines = 1)
                                        if (isMe) {
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                Modifier.clip(RoundedCornerShape(4.dp)).background(IOS.Blue)
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            ) { Text("我", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                                        }
                                    }
                                    val v = if (isClub) (row.crowns ?: 0.0) else (row.value ?: 0.0)
                                    val vt = if (v >= 10000) String.format("%.0f", v)
                                             else if (v == v.toLong().toDouble()) v.toLong().toString()
                                             else String.format("%.1f", v)
                                    Text(vt, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Z.Gold,
                                        modifier = Modifier.width(80.dp), textAlign = TextAlign.End)
                                    if (!isClub) SfIcon(SfIcons.ChevronRight, null,
                                        tint = IOS.Gray.copy(0.5f), modifier = Modifier.size(16.dp))
                                }
                                if (idx < data!!.rows.lastIndex) IosSeparator()
                            }
                        }
                    }
                }
            }
        }
        ToastHost(toast, Modifier.align(Alignment.TopCenter))
    }
}
