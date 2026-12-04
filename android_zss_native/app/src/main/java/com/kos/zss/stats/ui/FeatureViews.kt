package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.ApiException
import com.kos.zss.stats.api.GameApi
import com.kos.zss.stats.api.J
import com.kos.zss.stats.api.ZSSInvite
import com.kos.zss.stats.api.ZSSMail
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(if (isDark()) IOS.BgDark else IOS.Bg)) {
        IosTopBar(title, onBack = onBack)
        Column(Modifier.fillMaxSize().weight(1f).verticalScroll(rememberScrollState()).padding(IosScreenPadding),
            content = content)
    }
}

@Composable
fun FeatLoading() = LoadingBlock("加载中…")

@Composable
fun FeatError(msg: String, onRetry: () -> Unit) = ErrorBlock(msg, SfIcons.WifiOff, onRetry)

// MARK: - 邮件中心
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MailScreen(onBack: () -> Unit) {
    var mails by remember { mutableStateOf<List<ZSSMail>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf("") }
    var openedAt by remember { mutableLongStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true; error = ""
        try {
            val raw = GameApi.requestRaw("/api/1/mail")
            val d = J.obj(J.obj(raw).opt("data").toString())
            mails = J.arr(d, "mails").let { a -> (0 until a.length()).map { ZSSMail.parse(a.optJSONObject(it)) } }
        } catch (e: Exception) { error = e.message ?: "加载失败" }
        loading = false
    }
    LaunchedEffect(Unit) {
        openedAt = System.currentTimeMillis()
        load()
    }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1700); toast = "" } }

    fun claim(m: ZSSMail) {
        scope.launch {
            try {
                val raw = GameApi.requestRaw("/api/1/mail/claim", "POST", mapOf("id" to m.id.toString(), "w" to (openedAt / 1000).toString()))
                toast = J.str(J.obj(raw), "msg").ifBlank { "领取成功" }
                load()
            } catch (e: Exception) { toast = e.message ?: "领取失败" }
        }
    }
    val waitLeft = maxOf(0, 5 - ((now - openedAt) / 1000).toInt())

    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
        IosTopBar("邮件中心", onBack = onBack)
        Box(Modifier.fillMaxSize().weight(1f)) {
        when {
            loading -> FeatLoading()
            error.isNotBlank() -> FeatError(error) { scope.launch { load() } }
            else -> {
                LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MiniCard("邮件总数", "${mails.size}", Z.Blue, Modifier.weight(1f))
                            MiniCard("待领取", "${mails.count { !it.claimed }}", Z.Gold, Modifier.weight(1f))
                        }
                    }
                    items(mails) { m ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(IOS.Corner)).background(if (isDark()) IOS.CardDark else IOS.Card).padding(14.dp)) {
                            Text(m.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(4.dp))
                            Text(m.body, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (m.rewardsCN.isNotBlank()) {
                                Spacer(Modifier.height(4.dp)); Text("奖励：${m.rewardsCN}", fontSize = 12.sp, color = Z.Gold)
                            }
                            Spacer(Modifier.height(10.dp))
                            if (m.claimed) {
                                Text("已领取", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Button(onClick = { claim(m) }, enabled = waitLeft == 0,
                                    colors = ButtonDefaults.buttonColors(containerColor = Z.Blue),
                                    shape = CircleShape) {
                                    Text(if (waitLeft > 0) "请先查看 $waitLeft 秒" else "领取", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        ToastHost(toast, Modifier.align(Alignment.TopCenter))
        }
        }
    }
}

@Composable
fun MiniCard(label: String, value: String, color: Color, modifier: Modifier) {
    // 与 StatCard 统一：数字用主色 22sp Medium，语义色降为小圆点，不再彩色粗体
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(if (isDark()) IOS.CardDark else IOS.Card).padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.width(5.dp))
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// MARK: - 好友
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(onBack: () -> Unit, onOpenChat: (String, String) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var toast by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    suspend fun load() {
        loading = true
        try {
            val fv = if (tab == 0) "list" else "req"
            val raw = GameApi.requestRaw("/api/1/friends", "GET", mapOf("fv" to fv))
            val d = J.obj(J.obj(raw).opt("data").toString())
            val key = if (tab == 0) "friends" else "requests"
            val arr = J.arr(d, "rows").let { a ->
                if (a.length() == 0) J.arr(d, key) else a
            }.let { a ->
                if (a.length() == 0) J.arr(d, "list") else a
            }
            list = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                J.str(o, "uid").ifBlank { J.str(o, "fid") } to J.str(o, "name").ifBlank { J.str(o, "nick") }
            }
        } catch (e: Exception) { toast = e.message ?: "加载失败" }
        loading = false
    }
    LaunchedEffect(tab) { load() }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(2000); toast = "" } }
    fun act(path: String, params: Map<String, String>) {
        scope.launch {
            try {
                val raw = GameApi.requestRaw(path, "POST", params)
                toast = J.str(J.obj(raw), "msg").ifBlank { "操作成功" }
                load()
            } catch (e: Exception) { toast = e.message ?: "操作失败" }
        }
    }

    FeatureScaffold("我的好友", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { tab = 0 }, colors = ButtonDefaults.buttonColors(
                containerColor = if (tab == 0) Z.Blue else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (tab == 0) Color.White else MaterialTheme.colorScheme.onSurface),
                shape = CircleShape) { Text("好友列表", fontSize = 13.sp) }
            Button(onClick = { tab = 1 }, colors = ButtonDefaults.buttonColors(
                containerColor = if (tab == 1) Z.Blue else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (tab == 1) Color.White else MaterialTheme.colorScheme.onSurface),
                shape = CircleShape) { Text("好友申请", fontSize = 13.sp) }
        }
        Spacer(Modifier.height(12.dp))
        if (tab == 0) {
            OutlinedTextField(input, { input = it }, label = { Text("对方游戏 ID 或账号") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.height(8.dp))
            IosButton("发送申请", onClick = {
                if (input.isBlank()) return@IosButton
                act("/friends/add", mapOf("fid" to input.trim()))
            }, color = Z.Blue)
            Spacer(Modifier.height(12.dp))
        }
        if (loading) FeatLoading() else if (list.isEmpty()) {
            Text(if (tab == 0) "暂无好友" else "暂无好友申请", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                list.forEach { (uid, name) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(IOS.Corner)).background(if (isDark()) IOS.CardDark else IOS.Card).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name.ifBlank { "玩家" }, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text("UID $uid", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (tab == 1) {
                            Button(onClick = { act("/friends/req", mapOf("rid" to uid, "act" to "accept")) },
                                colors = ButtonDefaults.buttonColors(containerColor = Z.Green), shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)) { Text("同意", fontSize = 12.sp) }
                            Spacer(Modifier.width(6.dp))
                            Button(onClick = { act("/friends/req", mapOf("rid" to uid, "act" to "reject")) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface), shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)) { Text("拒绝", fontSize = 12.sp) }
                        } else {
                            Button(onClick = { onOpenChat(uid, name) },
                                colors = ButtonDefaults.buttonColors(containerColor = Z.Blue), shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)) { Text("私聊", fontSize = 12.sp) }
                            Spacer(Modifier.width(6.dp))
                            Button(onClick = { act("/friends/del", mapOf("fid" to uid)) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = Z.Red), shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)) { Text("删除", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }
    ToastHost(toast)
}

// MARK: - 邀请好友
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteScreen(onBack: () -> Unit) {
    var invite by remember { mutableStateOf<ZSSInvite?>(null) }
    var input by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    suspend fun load() {
        try {
            val raw = GameApi.requestRaw("/api/1/invite")
            val d = J.obj(J.obj(raw).opt("data").toString())
            invite = ZSSInvite(J.str(d, "uid"), J.int(d, "invite_count"), J.str(d, "invite_status"))
        } catch (e: Exception) { toast = e.message ?: "加载失败" }
    }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1800); toast = "" } }
    fun bind() {
        scope.launch {
            if (!input.matches(Regex("\\d{4,}"))) { toast = "邀请人 ID 需为 4 位以上数字"; return@launch }
            try {
                val raw = GameApi.requestRaw("/api/1/invite/bind", "POST", mapOf("inviter" to input.trim()))
                toast = J.str(J.obj(raw), "msg").ifBlank { "绑定成功" }
                load()
            } catch (e: Exception) { toast = e.message ?: "绑定失败" }
        }
    }
    FeatureScaffold("邀请好友", onBack) {
        val inv = invite
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(IOS.Corner)).background(if (isDark()) IOS.CardDark else IOS.Card).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("已邀请 ${inv?.inviteCount ?: 0} 人", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Z.Gold)
            Spacer(Modifier.height(12.dp))
            Text("我的游戏 ID", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(inv?.uid ?: "—", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Z.Blue)
            TextButton(onClick = { clipboard.setText(AnnotatedString(inv?.uid ?: "")); toast = "邀请码已复制" }) {
                SfIcon(SfIcons.ContentCopy, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp)); Text("复制", fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(input, { input = it }, label = { Text("绑定邀请人（对方游戏 ID）") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
        Spacer(Modifier.height(8.dp))
        IosButton("绑定", onClick = { bind() }, color = Z.Blue)
        Spacer(Modifier.height(16.dp))
        Text("大礼包进度", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        val status = inv?.padded ?: ""
        (0 until 11).forEach { i ->
            val got = i < status.length && status[i] == '1'
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("第 ${i + 1} 档", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text(if (got) "已领取" else "未领取", fontSize = 12.sp, color = if (got) Z.Green else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Divider(color = MaterialTheme.colorScheme.outline.copy(0.3f))
        }
    }
    ToastHost(toast)
}

// MARK: - 军团
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClubScreen(onBack: () -> Unit) {
    var rows by remember { mutableStateOf<List<com.kos.zss.stats.api.RankRow>>(emptyList()) }
    var club by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    suspend fun load() {
        loading = true; error = ""
        try { rows = GameApi.fetchRank("club").rows } catch (e: Exception) { error = e.message ?: "加载失败" }
        if (error.isBlank()) {
            club = try { GameApi.fetchProfile().club } catch (_: Exception) { "" }
        }
        loading = false
    }
    LaunchedEffect(Unit) { load() }
    FeatureScaffold("我的军团", onBack) {
        when {
            loading -> FeatLoading()
            error.isNotBlank() -> FeatError(error) { scope.launch { load() } }
            else -> {
                Text(
                    "共 ${rows.size} 个军团 · 我已加入：${club.ifBlank { "未加入军团" }}",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                )
                if (club.isNotBlank()) {
                    val myIndex = rows.indexOfFirst { it.name == club }
                    val myRow = if (myIndex >= 0) rows[myIndex] else null
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(IOS.Corner))
                            .background(if (isDark()) IOS.CardDark else IOS.Card)
                            .padding(16.dp)
                    ) {
                        Text("我的军团", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(club, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Z.Gold)
                        if (myRow != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "等级 ${myRow.lv ?: 0} · 成员 ${myRow.players ?: 0} 人 · 皇冠 ${(myRow.crowns ?: 0.0).toLong()}",
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "军团榜第 ${myRow.rank ?: (myIndex + 1)} 名",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(IOS.Corner)).background(if (isDark()) IOS.CardDark else IOS.Card).padding(10.dp)) {
                    Text("#", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(34.dp))
                    Text("军团", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("等级", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(46.dp))
                    Text("人数", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(46.dp))
                    Text("皇冠", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(60.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                rows.forEachIndexed { i, r ->
                    Row(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("${r.rank ?: i + 1}", fontSize = 13.sp, color = if (i < 3) Z.Gold else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(34.dp))
                        Text(r.name, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1)
                        Text("${r.lv ?: 0}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(46.dp))
                        Text("${r.players ?: 0}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(46.dp))
                        Text("${(r.crowns ?: 0.0).toLong()}", fontSize = 12.sp, color = Z.Gold, modifier = Modifier.width(60.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("军团创建 / 申请加入 / 退出都在游戏内操作", fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f), modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

// MARK: - 绑定邮箱
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BindScreen(onBack: () -> Unit) {
    var bound by remember { mutableStateOf(false) }
    var boundEmail by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var toast by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(retry) { while (retry > 0) { delay(1000); retry-- } }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1800); toast = "" } }
    suspend fun loadStatus() {
        try {
            val raw = GameApi.requestRaw("/bind/status")
            val d = J.obj(J.obj(raw).opt("data").toString())
            bound = J.bool(d, "bound")
            boundEmail = J.str(d, "email")
            retry = J.int(d, "retry_after")
        } catch (e: Exception) { toast = e.message ?: "加载失败" }
    }
    LaunchedEffect(Unit) { loadStatus() }
    fun send() {
        scope.launch {
            if (email.isBlank()) return@launch
            try {
                val raw = GameApi.requestRaw("/bind/send", "POST", mapOf("email" to email.trim(), "rebind" to if (bound) "1" else "0"))
                retry = J.int(J.obj(J.obj(raw).opt("data").toString()), "retry_after").let { if (it > 0) it else 60 }
                toast = "验证码已发送"
            } catch (e: Exception) { toast = e.message ?: "发送失败" }
        }
    }
    fun doBind() {
        scope.launch {
            try {
                val raw = GameApi.requestRaw("/bind/do", "POST", mapOf("email" to email.trim(), "code" to code.trim()))
                toast = J.str(J.obj(raw), "msg").ifBlank { "绑定成功" }
                loadStatus()
            } catch (e: Exception) { toast = e.message ?: "绑定失败" }
        }
    }
    FeatureScaffold("邮箱绑定", onBack) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(IOS.Corner)).background(if (isDark()) IOS.CardDark else IOS.Card).padding(16.dp)) {
            Text(if (bound) "已绑定" else "未绑定", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (bound) Z.Green else Z.Red)
            if (bound) { Spacer(Modifier.height(4.dp)); Text(boundEmail, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(email, { email = it }, label = { Text("邮箱") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(code, { code = it }, label = { Text("验证码") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.width(8.dp))
            IosButton(if (retry > 0) "${retry}s" else "发送验证码", onClick = { send() },
                enabled = retry == 0 && email.isNotBlank(), color = Z.Blue)
        }
        Spacer(Modifier.height(14.dp))
        IosButton(if (bound) "换绑" else "绑定", onClick = { doBind() },
            modifier = Modifier.fillMaxWidth(), color = Z.Blue)
    }
    ToastHost(toast)
}

// MARK: - 举报
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(onBack: () -> Unit, initialUid: String) {
    var uid by remember { mutableStateOf(initialUid) }
    var reason by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1800); toast = "" } }
    FeatureScaffold("举报玩家", onBack) {
        Text("举报对象", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(uid, { uid = it }, label = { Text("对方游戏 ID") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
        Spacer(Modifier.height(14.dp))
        Text("举报原因（最多 300 字）", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(reason, { if (it.length <= 300) reason = it },
            placeholder = { Text("例如：使用外挂 / 恶意刷屏 / 挂机") }, minLines = 4,
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
        Spacer(Modifier.height(14.dp))
        IosButton(if (submitting) "提交中…" else "提交举报", onClick = {
            if (uid.isBlank() || reason.isBlank()) { toast = "请填写举报对象和原因"; return@IosButton }
            submitting = true
            scope.launch {
                try {
                    val raw = GameApi.requestRaw("/api/1/report", "POST", mapOf("target_uid" to uid.trim(), "reason" to reason.trim()))
                    toast = J.str(J.obj(raw), "msg").ifBlank { "举报已提交" }
                    reason = ""
                } catch (e: Exception) { toast = e.message ?: "提交失败" }
                submitting = false
            }
        }, enabled = !submitting, modifier = Modifier.fillMaxWidth(), color = Z.Blue)
    }
    ToastHost(toast)
}
