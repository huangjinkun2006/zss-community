package com.kos.zss.stats.ui

import androidx.annotation.DrawableRes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.activity.compose.BackHandler
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class TabItem(val title: String, @DrawableRes val icon: Int)

/** 二级页面路由栈条目：route + 三个字符串参数（第三个存头像 base64） */
private data class NavEntry(val route: String, val a1: String = "", val a2: String = "", val a3: String = "")

/** 根据窗口宽度判断布局：>=600dp 视为平板/横屏，使用侧边导航栏 */
@Composable
private fun useWideLayout(): Boolean {
    val widthPx = LocalWindowInfo.current.containerSize.width
    val density = LocalDensity.current
    val widthDp = with(density) { widthPx.toDp() }
    return widthDp >= 600.dp
}

/** 液态玻璃背景色：半透明表面色 + 模糊，带边缘高光感 */
@Composable
private fun glassModifier(
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop,
    shape: androidx.compose.ui.graphics.Shape,
): Modifier {
    if (!isRuntimeShaderSupported()) return Modifier
    return Modifier.textureBlur(
        backdrop = backdrop,
        shape = shape,
        blurRadius = 24f,
        colors = BlurDefaults.blurColors(
            blendColors = listOf(BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(0.72f)))
        )
    )
}

@Composable
fun MainScreen(vm: StatsViewModel = viewModel()) {
    // 全局启动自动刷新（合并 tab 后原 OverviewScreen 不再挂载，刷新启动点移到这里）
    LaunchedEffect(Unit) { vm.startAutoRefresh() }
    DisposableEffect(Unit) { onDispose { vm.stopAutoRefresh() } }
    val tabs = listOf(
        TabItem("聊天", SfIcons.Chat),
        TabItem("社区", SfIcons.DynamicFeed),
        TabItem("玩家", SfIcons.Groups),
        TabItem("排行榜", SfIcons.EmojiEvents),
        TabItem("我的", SfIcons.Person)
    )
    var selected by remember { mutableIntStateOf(0) }

    // 全局二级页面路由栈：空栈表示主页。导航压栈，返回出栈，支持多级页面逐级返回。
    val navStack = remember { mutableStateListOf<NavEntry>() }

    fun nav(r: String, a: String = "", b: String = "", c: String = "") {
        navStack.add(NavEntry(r, a, b, c))
    }
    fun back() { if (navStack.isNotEmpty()) navStack.removeAt(navStack.lastIndex) }
    fun backToRoot() { navStack.clear() }

    // 拦截系统返回键/手势：有二级页面时逐级返回，不在二级页面时交给系统默认（退出）。
    // 之前只有顶部箭头调用 back()，系统返回键没有拦截，导致一按返回就直接结束 Activity。
    BackHandler(enabled = navStack.isNotEmpty()) { back() }

    val wide = useWideLayout()

    // 液态玻璃背景捕获：内容先绘制到底层，导航栏在其上做 backdrop 模糊
    val surfaceColor = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }

    @Composable
    fun Content() {
        val top = navStack.lastOrNull()
        if (top != null) {
            SecondaryRoute(
                route = top.route, a1 = top.a1, a2 = top.a2, a3 = top.a3,
                onBack = { back() },
                onNav = { r, a, b, c -> nav(r, a, b, c) },
                onRegisterDone = { selected = 4; backToRoot() }
            )
        } else {
            when (selected) {
                0 -> ConversationListScreen(
                    onBack = {},
                    onOpenChat = { uid, name, avatar -> nav("chat", uid, name, avatar) },
                    onOpenGroup = { gid, name -> nav("groupchat", gid.toString(), name) },
                    onCreateGroup = { nav("groupcreate") }
                )
                1 -> CommunityScreen(onOpenProfile = { uid, name -> nav("profile", uid, name) })
                2 -> PlayersScreen(
                    onOpenProfile = { uid, name -> nav("profile", uid, name) },
                    onOpenChat = { uid, name -> nav("chat", uid, name) },
                    onOpenReport = { uid -> nav("report", uid) }
                )
                3 -> RankScreen(onOpenProfile = { uid, name -> nav("profile", uid, name) })
                4 -> MeScreen(
                    onNav = { r, a -> nav(r, a) },
                    onOpenChatList = { nav("conversations") }
                )
            }
        }
    }

    if (wide) {
        // 平板 / 横屏：左侧 iOS 风格侧边栏 + 右侧内容（宽屏限宽居中）
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
            Column(
                Modifier
                    .fillMaxHeight()
                    .width(96.dp)
                    .background(if (isDark()) Color(0xFF1C1C1E) else Color(0xFFF9F9F9))
            ) {
                Spacer(Modifier.height(12.dp))
                tabs.forEachIndexed { i, t ->
                    val active = selected == i
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) IOS.Blue.copy(if (isDark()) 0.22f else 0.12f) else Color.Transparent)
                            .clickable { selected = i; backToRoot() }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SfIcon(
                            t.icon, null,
                            tint = if (active) IOS.Blue else IOS.Gray,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(t.title, fontSize = 11.sp,
                            color = if (active) IOS.Blue else IOS.Gray,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal)
                    }
                }
            }
            Box(
                Modifier.weight(1f).fillMaxHeight().layerBackdrop(backdrop),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(Modifier.fillMaxHeight().widthIn(max = 1100.dp)) {
                    Content()
                }
            }
        }
    } else {
        // 手机竖屏：内容 + iOS 风格底部 TabBar
        // 背景铺满含状态栏区域，顶部用 statusBarsPadding 避让状态栏/灵动岛，
        // 底部 TabBar 用 navigationBarsPadding 避让手势条（背景延伸进去、图标避让）
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth().layerBackdrop(backdrop)) { Content() }
            // 顶部细分隔线
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(
                if (isDark()) Color(0xFFFFFFFF).copy(0.15f) else Color(0xFF3C3C43).copy(0.2f)
            ))
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (isDark()) Color(0xFF1C1C1E).copy(0.94f) else Color(0xFFF9F9F9).copy(0.94f))
                    .navigationBarsPadding()
                    .height(64.dp)
                    .padding(horizontal = 8.dp)
            ) {
                tabs.forEachIndexed { i, t ->
                    val active = selected == i
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(vertical = 8.dp, horizontal = 2.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) IOS.Blue.copy(if (isDark()) 0.22f else 0.12f) else Color.Transparent)
                            .clickable { selected = i; backToRoot() },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        SfIcon(
                            t.icon, null,
                            tint = if (active) IOS.Blue else IOS.Gray,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(t.title, fontSize = 11.sp,
                            color = if (active) IOS.Blue else IOS.Gray,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable
fun SecondaryRoute(route: String, a1: String, a2: String, a3: String,
                   onBack: () -> Unit, onNav: (String, String, String, String) -> Unit,
                   onRegisterDone: () -> Unit) {
    when (route) {
        "settings" -> SettingsScreen(onBack = onBack)
        "donors" -> DonorsScreen(onBack = onBack)
        "register" -> RegisterScreen(onBack = onBack, onRegistered = { onRegisterDone() })
        "mail" -> MailScreen(onBack = onBack)
        "friends" -> FriendsScreen(onBack = onBack, onOpenChat = { uid, name -> onNav("chat", uid, name, "") })
        "invite" -> InviteScreen(onBack = onBack)
        "club" -> ClubScreen(onBack = onBack)
        "bind" -> BindScreen(onBack = onBack)
        "report" -> ReportScreen(onBack = onBack, initialUid = a1)
        "archive" -> PlayerArchiveScreen(onBack = onBack)
        "conversations" -> ConversationListScreen(
            onBack = onBack,
            onOpenChat = { uid, name, avatar -> onNav("chat", uid, name, avatar) },
            onOpenGroup = { gid, name -> onNav("groupchat", gid.toString(), name, "") },
            onCreateGroup = { onNav("groupcreate", "", "", "") }
        )
        "chat" -> ChatScreen(onBack = onBack, peerUid = a1, peerName = a2, peerAvatar = a3)
        "groupchat" -> GroupChatScreen(
            onBack = onBack,
            groupId = a1.toIntOrNull() ?: 0,
            groupName = a2,
            onOpenMembers = { onNav("groupmembers", a1, a2, "") }
        )
        "groupmembers" -> GroupMembersScreen(
            onBack = onBack,
            groupId = a1.toIntOrNull() ?: 0,
            groupName = a2,
            onLeft = { onNav("conversations", "", "", "") }
        )
        "groupcreate" -> GroupCreateScreen(
            onBack = onBack,
            onCreated = { gid, name -> onNav("groupchat", gid.toString(), name, "") }
        )
        "profile" -> ProfileHomeScreen(
            uid = a1, name = a2, onBack = onBack,
            onOpenChat = { uid, name -> onNav("chat", uid, name, "") },
            onOpenBattle = { uid, name -> onNav("battle", uid, name, "") }
        )
        "battle" -> BattleRecordScreen(uid = a1, name = a2, onBack = onBack)
    }
}
