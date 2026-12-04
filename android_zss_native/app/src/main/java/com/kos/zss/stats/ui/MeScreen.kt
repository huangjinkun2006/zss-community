package com.kos.zss.stats.ui

import androidx.annotation.DrawableRes

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.PushReceiver
import com.kos.zss.stats.api.ApiException
import com.kos.zss.stats.api.GameApi
import com.kos.zss.stats.api.ProfileResponse
import com.kos.zss.stats.api.SocialApi
import com.kos.zss.stats.store.*
import kotlinx.coroutines.launch

@Composable
private fun meLabel() = if (isDark()) Color.White else IOS.Label

@Composable
private fun meLabel2() = if (isDark()) Color.White.copy(0.6f) else IOS.Label2

@Composable
fun MeScreen(onNav: (String, String) -> Unit, onOpenChatList: () -> Unit) {
    val appContext = LocalContext.current
    var loggedIn by remember { mutableStateOf(TokenStore.isLoggedIn()) }
    var profile by remember { mutableStateOf<ProfileResponse?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf("") }
    var socialNick by remember { mutableStateOf("") }
    var detailsExpanded by remember { mutableStateOf(true) }
    var showAnnouncement by remember { mutableStateOf(false) }
    var announcement by remember { mutableStateOf("") }
    var annLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun loadProfile() {
        if (!TokenStore.isLoggedIn()) { loggedIn = false; return }
        try {
            val p = GameApi.fetchProfile()
            profile = p
            loggedIn = true
            val uid = p.uid.ifBlank { CurrentUser.uid }
            if (uid.isNotBlank()) {
                CurrentUser.uid = uid
                LocalProfileStore.bind(uid)
                try {
                    val sp = SocialApi.getProfile(uid)
                    var nick = sp.nick.ifBlank { sp.name }
                    // 社交库没昵称时，用游戏昵称补齐（否则社区/发帖显示成"玩家"或匿名）。
                    // ensurePeer 只在服务端缺资料时写入，不会覆盖已有昵称。
                    if (nick.isBlank()) {
                        val gameNick = p.nick.ifBlank { p.name }
                        if (gameNick.isNotBlank()) {
                            SocialApi.ensurePeer(uid, gameNick, sp.avatar)
                            nick = gameNick
                        }
                    }
                    socialNick = nick
                    if (nick.isNotBlank()) LocalProfileStore.remoteNickname = nick
                    if (sp.avatar.isNotBlank()) LocalProfileStore.remoteAvatar = sp.avatar
                } catch (_: Exception) {}
            }
        } catch (e: ApiException) {
            if (e.code == "E_AUTH") {
                TokenStore.clear(); CurrentUser.uid = ""
                loggedIn = false; profile = null
                toast = "登录已失效，请重新登录"
            } else { error = e.message ?: "加载失败"; loggedIn = true }
        }
    }
    LaunchedEffect(Unit) { loadProfile() }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { kotlinx.coroutines.delay(1800); toast = "" } }

    // 注册成功后回填账号
    LaunchedEffect(AppBus.registeredName) {
        if (AppBus.registeredName.isNotBlank()) {
            toast = "注册成功，账号 ${AppBus.registeredName} 已填入，请输入密码登录"
            AppBus.registeredName = ""
        }
    }

    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
            IosLargeTopBar("我的", actions = {
                IconButton(onClick = onOpenChatList) {
                    SfIcon(SfIcons.Chat, "消息", tint = IOS.Blue)
                }
                IconButton(onClick = {
                    showAnnouncement = true; annLoading = true
                    scope.launch {
                        try { announcement = SocialApi.fetchAnnouncement() }
                        catch (e: Exception) { announcement = "加载失败：${e.message}" }
                        annLoading = false
                    }
                }) { SfIcon(SfIcons.Campaign, "公告", tint = Z.Gold) }
                IconButton(onClick = { Settings.appearance = (Settings.appearance + 1) % 3 }) {
                    SfIcon(if (Settings.appearance == 1) SfIcons.WbSunny else SfIcons.DarkMode,
                        when (Settings.appearance) { 1 -> "浅色"; 2 -> "深色"; else -> "跟随系统" },
                        tint = IOS.Gray, modifier = Modifier.size(20.dp)
                    )
                }
            })
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                if (!loggedIn || profile == null) {
                    if (error.isNotBlank() && loggedIn) {
                        ErrorBlock(error, SfIcons.Warning) { scope.launch { loadProfile() } }
                        Button(
                            onClick = { TokenStore.clear(); loggedIn = false; error = "" },
                            colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue), shape = CircleShape
                        ) { Text("退出登录") }
                    } else {
                        LoginCard(onLoggedIn = { scope.launch { loadProfile() } }, onRegister = { onNav("register", "") })
                    }
                } else {
                    val p = profile!!
                    val nick = LocalProfileStore.effectiveNick.ifBlank { socialNick.ifBlank { p.displayName } }
                    val avatarBmp = run {
                        val b64 = LocalProfileStore.effectiveAvatarBase64
                        if (b64.isNotBlank()) SocialApi.bitmapOf(b64) else null
                    }
                    // 名片
                    IosGroup {
                        Row(
                            Modifier.fillMaxWidth().padding(16.dp).clickable { onNav("profile", p.uid) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(avatarBmp, nick, 60)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(nick, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = meLabel())
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        Modifier.clip(RoundedCornerShape(10.dp))
                                            .background((if (p.isNormal) Z.Green else Z.Red).copy(0.12f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            if (p.isNormal) "正常" else "封禁", fontSize = 10.sp,
                                            color = if (p.isNormal) Z.Green else Z.Red
                                        )
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text("UID ${p.uid}", fontSize = 13.sp, color = meLabel2())
                                if (p.club.isNotBlank()) Text(p.club, fontSize = 12.sp, color = IOS.Blue)
                            }
                        }
                        IosSeparator(startIndent = 16)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text("注册时间", fontSize = 11.sp, color = IOS.Gray)
                                Text(p.createdAt, fontSize = 12.sp, color = meLabel(), maxLines = 1)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("最近登录", fontSize = 11.sp, color = IOS.Gray)
                                Text(p.lastLogin, fontSize = 12.sp, color = meLabel(), maxLines = 1)
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // 账号概览
                    SectionTitle("账号概览", "4 项资产")
                    IosGroup {
                        Row(Modifier.fillMaxWidth().padding(vertical = 15.dp)) {
                            WalletItem(SfIcons.Diamond, Z.Blue, "钻石", formatNum(p.diamond), Modifier.weight(1f))
                            WalletItem(SfIcons.AttachMoney, Z.Green, "钞票", formatNum(p.money), Modifier.weight(1f))
                            WalletItem(SfIcons.EmojiEvents, Z.Gold, "皇冠", formatNum(p.crown), Modifier.weight(1f))
                            WalletItem(SfIcons.CurrencyYen, IOS.Gray, "累计充值", formatNum(p.pay), Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // 常用功能
                    SectionTitle("常用功能", "原生页面")
                    IosGroup {
                        ListRow(SfIcons.Email, Z.Blue, "邮件中心", "查看 / 领取") { onNav("mail", "") }
                        IosSeparator(startIndent = 54)
                        ListRow(SfIcons.Groups, Z.Green, "我的好友") { onNav("friends", "") }
                        IosSeparator(startIndent = 54)
                        ListRow(SfIcons.PersonAdd, Z.Gold, "邀请好友", "已邀 ${p.inviteCount} 人") { onNav("invite", "") }
                        IosSeparator(startIndent = 54)
                        ListRow(SfIcons.Flag, Z.Blue, "我的军团", p.club) { onNav("club", "") }
                        IosSeparator(startIndent = 54)
                        ListRow(SfIcons.Report, Z.Orange, "举报玩家") { onNav("report", "") }
                        IosSeparator(startIndent = 54)
                        ListRow(SfIcons.Search, Z.Blue, "玩家档案", "按 ID / 昵称查询") { onNav("archive", "") }
                        IosSeparator(startIndent = 54)
                        ListRow(SfIcons.MailOutline, Z.Green, "邮箱绑定", if (p.emailBound) p.emailMasked else "未绑定") { onNav("bind", "") }
                    }
                    Spacer(Modifier.height(8.dp))
                    IosGroup {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                TokenStore.clear(); LocalProfileStore.bind(""); CurrentUser.uid = ""
                                loggedIn = false; profile = null
                            }.padding(horizontal = 13.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TintedIcon(SfIcons.Logout, Z.Red, 26)
                            Spacer(Modifier.width(12.dp))
                            Text("退出登录", fontSize = 15.sp, color = Z.Red)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // 账号详情
                    SectionTitle("账号详情", "9 项")
                    IosGroup {
                        Row(
                            Modifier.fillMaxWidth().clickable { detailsExpanded = !detailsExpanded }
                                .padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (detailsExpanded) "收起详情" else "展开详情", fontSize = 13.sp, color = IOS.Blue)
                            Spacer(Modifier.weight(1f))
                            SfIcon(if (detailsExpanded) SfIcons.ExpandLess else SfIcons.ExpandMore,
                                null, tint = IOS.Blue
                            )
                        }
                        if (detailsExpanded) {
                            IosSeparator(startIndent = 13)
                            DetailRow(SfIcons.SportsEsports, Z.Blue, "游戏ID", p.uid)
                            DetailRow(SfIcons.Person, Z.Green, "登录账号", p.name)
                            DetailRow(SfIcons.PersonOutline, Z.Gold, "游戏昵称", p.nick.ifBlank { "—" })
                            DetailRow(SfIcons.VerifiedUser, if (p.isNormal) Z.Green else Z.Red, "账号状态", if (p.isNormal) "正常" else "已封禁")
                            DetailRow(SfIcons.CalendarToday, Z.Blue, "注册时间", p.createdAt)
                            DetailRow(SfIcons.Schedule, IOS.Gray, "最近登录", p.lastLogin)
                            DetailRow(SfIcons.Groups, Z.Green, "邀请进度", "已邀请 ${p.inviteCount} 人 · 已领 ${p.inviteDone} 档")
                            DetailRow(SfIcons.Email, Z.Gold, "邮箱", if (p.emailBound) "已绑定 ${p.emailMasked}" else "未绑定")
                            DetailRow(SfIcons.HourglassEmpty, IOS.Gray, "登录有效期", tokenExpiryText())
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // 更多
                    SectionTitle("更多")
                    IosGroup {
                        ListRow(SfIcons.Favorite, Z.Pink, "赞助名单", "感谢每一位支持者") { onNav("donors", "") }
                        IosSeparator(startIndent = 54)
                        ListRow(SfIcons.Settings, IOS.Gray, "设置", "服务器 / 刷新 / 外观") { onNav("settings", "") }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "原生 Android · 直连真服数据", fontSize = 10.sp, color = IOS.Gray,
                        modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
            ToastHost(toast)
        }
    }
    if (showAnnouncement) {
        AlertDialog(
            onDismissRequest = { showAnnouncement = false },
            title = { Text("📢 游戏公告") },
            text = {
                if (annLoading) Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) { CircularProgressIndicator() }
                else Text(announcement.ifBlank { "暂无公告" }, fontSize = 13.sp, color = meLabel(),
                    modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = { TextButton(onClick = { showAnnouncement = false }) { Text("知道了") } }
        )
    }
}

@Composable
fun WalletItem(@DrawableRes icon: Int, color: Color, label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        SfIcon(icon, null, tint = color, modifier = Modifier.size(13.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = meLabel())
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 10.sp, color = IOS.Gray)
    }
}

@Composable
fun DetailRow(@DrawableRes icon: Int, color: Color, key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        SfIcon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(key, fontSize = 13.sp, color = meLabel2(), modifier = Modifier.width(72.dp))
        Text(value, fontSize = 12.sp, color = meLabel(), modifier = Modifier.weight(1f), maxLines = 1)
    }
}

fun tokenExpiryText(): String {
    return try {
        val token = TokenStore.load()
        val seg = token.split(".")
        if (seg.size < 2) return "—"
        val payload = String(android.util.Base64.decode(seg[1], android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING))
        val exp = org.json.JSONObject(payload).optLong("exp", 0)
        if (exp == 0L) return "—"
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
        fmt.format(java.util.Date(exp * 1000))
    } catch (_: Exception) { "—" }
}

@Composable
fun LoginCard(onLoggedIn: () -> Unit, onRegister: () -> Unit) {
    val appContext = LocalContext.current
    var account by remember { mutableStateOf(AppBus.prefillAccount) }
    var password by remember { mutableStateOf("") }
    var rememberMe by remember { mutableStateOf(true) }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { AppBus.prefillAccount = "" }

    IosGroup {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(80.dp).clip(CircleShape).background(IOS.Blue.copy(0.14f)), contentAlignment = Alignment.Center) {
                SfIcon(SfIcons.AccountCircle, null, tint = IOS.Blue, modifier = Modifier.size(44.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text("登录游戏账号", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = meLabel())
            Spacer(Modifier.height(4.dp))
            Text("查看账号资产、详情与全部功能", fontSize = 13.sp, color = IOS.Gray)
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(value = account, onValueChange = { account = it }, label = { Text("游戏账号") },
                singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("游戏密码") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = rememberMe, onCheckedChange = { rememberMe = it })
                Spacer(Modifier.width(8.dp)); Text("记住登录状态", fontSize = 13.sp, color = meLabel())
            }
            Spacer(Modifier.height(14.dp))
            Button(onClick = {
                if (account.isBlank() || password.isBlank()) { error = "请填写账号和密码"; return@Button }
                error = ""; submitting = true
                scope.launch {
                    try {
                        GameApi.login(account.trim(), password, rememberMe)
                        CurrentUser.fromToken(TokenStore.load())
                        PushReceiver.reportIfPossible(appContext)
                        onLoggedIn()
                    } catch (e: Exception) { error = e.message ?: "登录失败" }
                    submitting = false
                }
            }, enabled = !submitting, modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue), shape = CircleShape) {
                if (submitting) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                else Text("登录", fontSize = 15.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onRegister, modifier = Modifier.fillMaxWidth().height(46.dp), shape = CircleShape) {
                Text("注册（QQ 邮箱）", fontSize = 14.sp)
            }
            if (error.isNotBlank()) {
                Spacer(Modifier.height(10.dp)); Text(error, fontSize = 13.sp, color = Z.Red,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** 跨页面传递的简单总线 */
object AppBus {
    var registeredName by mutableStateOf("")
    var prefillAccount by mutableStateOf("")
}
