package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kos.zss.stats.store.Settings
import androidx.compose.ui.draw.clip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, vm: StatsViewModel = viewModel()) {
    var hostDraft by remember { mutableStateOf(Settings.host) }
    var alert by remember { mutableStateOf("") }
    val intervals = listOf(3L, 5L, 10L, 30L)

    Scaffold(topBar = { IosTopBar("设置", onBack = onBack) }) { pad ->
        Column(Modifier.fillMaxSize().background(if (isDark()) IOS.BgDark else IOS.Bg).padding(pad).verticalScroll(rememberScrollState())) {
            sub("服务器") {
                OutlinedTextField(value = hostDraft, onValueChange = { hostDraft = it }, label = { Text("IP 或域名") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        Settings.host = hostDraft.trim(); vm.refresh(); alert = "服务器已保存，正在重连"
                    }, colors = ButtonDefaults.buttonColors(containerColor = Z.Blue), shape = RoundedCornerShape(8.dp)) {
                        Text("保存并重连", fontSize = 13.sp)
                    }
                    Button(onClick = {
                        hostDraft = Settings.DEFAULT_HOST; Settings.host = Settings.DEFAULT_HOST; vm.refresh(); alert = "已恢复默认服务器"
                    }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface), shape = RoundedCornerShape(8.dp)) {
                        Text("恢复默认", fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("默认 ${Settings.DEFAULT_HOST} · 当前 ${Settings.baseURL}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f))
            }
            sub("自动刷新") {
                Text("刷新间隔", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    intervals.forEach { itv ->
                        val sel = Settings.refreshInterval == itv
                        var dummy by remember { mutableStateOf(0) }
                        Button(onClick = { Settings.refreshInterval = itv; dummy++ },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (sel) Z.Blue else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (sel) Color.White else MaterialTheme.colorScheme.onSurface),
                            shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Text("${itv} 秒", fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { vm.refresh() }) {
                    Text("↻  立即刷新")
                }
            }
            sub("外观") {
                val modes = listOf("跟随系统", "浅色", "深色")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    modes.forEachIndexed { i, m ->
                        val sel = Settings.appearance == i
                        var dummy by remember { mutableStateOf(0) }
                        Button(onClick = { Settings.appearance = i; dummy++ },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (sel) Z.Blue else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (sel) Color.White else MaterialTheme.colorScheme.onSurface),
                            shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Text(m, fontSize = 12.sp)
                        }
                    }
                }
            }
            sub("关于") {
                InfoRow("版本", "2.0 原生版")
                InfoRow("数据源", "/stats.json + /api/1/*")
                InfoRow("界面", "Jetpack Compose 原生")
            }
            Spacer(Modifier.height(20.dp))
        }
        if (alert.isNotBlank()) {
            AlertDialog(onDismissRequest = { alert = "" }, title = { Text("提示") }, text = { Text(alert) },
                confirmButton = { TextButton(onClick = { alert = "" }) { Text("好") } })
        }
    }
}

@Composable
fun sub(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Z.Blue,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(14.dp),
            content = content)
    }
}

@Composable
fun InfoRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Text(k, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(80.dp))
        Text(v, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
