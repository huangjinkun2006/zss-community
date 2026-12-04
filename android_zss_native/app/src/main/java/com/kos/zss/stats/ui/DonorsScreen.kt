package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.Donor
import com.kos.zss.stats.api.GameApi
import kotlinx.coroutines.launch
import java.util.regex.Pattern

val FALLBACK_DONORS = listOf(
    Donor("墨镜", "墨", 210.0, 80.0, 45.0), Donor("酆宁", "酆", 280.0, 70.0, 50.0),
    Donor("宝多六花", "宝", 330.0, 85.0, 55.0), Donor("无感", "无", 30.0, 75.0, 45.0),
    Donor("王维", "王", 150.0, 65.0, 40.0), Donor("爸爸", "爸", 15.0, 90.0, 50.0),
    Donor("洪秀全", "洪", 100.0, 70.0, 42.0), Donor("爱从未走散", "爱", 350.0, 80.0, 55.0),
    Donor("番茄", "番", 5.0, 85.0, 48.0), Donor("妈妈", "妈", 320.0, 75.0, 52.0),
    Donor("鱼籽", "鱼", 190.0, 70.0, 48.0), Donor("xr66", "xr", 250.0, 65.0, 45.0),
    Donor("衡锐", "衡", 120.0, 80.0, 42.0), Donor("冷公子", "冷", 200.0, 75.0, 50.0)
)

fun hslColor(h: Double, s: Double, l: Double): Color {
    val hh = ((h % 360) + 360) % 360 / 360.0
    val ss = s / 100.0; val ll = l / 100.0
    val c = (1 - kotlin.math.abs(2 * ll - 1)) * ss
    val x = c * (1 - kotlin.math.abs((hh * 6) % 2 - 1))
    val m = ll - c / 2
    val (r, g, b) = when {
        hh < 1/6.0 -> Triple(c, x, 0.0)
        hh < 2/6.0 -> Triple(x, c, 0.0)
        hh < 3/6.0 -> Triple(0.0, c, x)
        hh < 4/6.0 -> Triple(0.0, x, c)
        hh < 5/6.0 -> Triple(x, 0.0, c)
        else -> Triple(c, 0.0, x)
    }
    return Color(((r + m) * 255).toInt().coerceIn(0,255), ((g + m) * 255).toInt().coerceIn(0,255), ((b + m) * 255).toInt().coerceIn(0,255))
}

@Composable
fun DonorsScreen(onBack: () -> Unit) {
    var donors by remember { mutableStateOf(FALLBACK_DONORS) }
    var isLive by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        scope.launch {
            try {
                val html = GameApi.fetchDonateHTML()
                val pat = Pattern.compile("hsl\\((\\d+),\\s*(\\d+)%,\\s*(\\d+)%\\)[^>]*>([^<]+)</span>\\s*<span class=\"name\">([^<]+)</span>")
                val m = pat.matcher(html)
                val parsed = mutableListOf<Donor>()
                while (m.find()) {
                    parsed.add(Donor(m.group(5).trim(), m.group(4).trim(),
                        m.group(1).toDouble(), m.group(2).toDouble(), m.group(3).toDouble()))
                }
                if (parsed.isNotEmpty()) { donors = parsed; isLive = true }
            } catch (_: Exception) {}
        }
    }
    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
            IosTopBar("赞助名单", onBack = onBack)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)
            ) {
                IosGroupTitle("感谢支持")
                Text(
                    "衷心感谢每一位支持我们的朋友，以及屏幕前仍然热爱求生的你们。名单持续更新 · 排名不分先后。",
                    fontSize = 13.sp, color = IOS.Gray, lineHeight = 20.sp
                )
                Spacer(Modifier.height(16.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(130.dp),
                    modifier = Modifier.fillMaxWidth().height(600.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(donors) { d ->
                        Row(
                            Modifier.clip(RoundedCornerShape(IOS.Corner))
                                .background(if (isDark()) IOS.CardDark else IOS.Card)
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(24.dp).clip(RoundedCornerShape(6.dp))
                                    .background(hslColor(d.hue, d.sat, d.light)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(d.seal, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                d.name, fontSize = 13.sp,
                                color = if (isDark()) Color.White else IOS.Label, maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "共 ${donors.size} 位 · ${if (isLive) "数据来自服务器实时名单" else "当前显示离线名单"}",
                    fontSize = 11.sp, color = IOS.Gray,
                    modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}
