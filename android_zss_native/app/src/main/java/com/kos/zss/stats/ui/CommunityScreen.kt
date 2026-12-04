package com.kos.zss.stats.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.SocialApi
import com.kos.zss.stats.api.SocialPost
import com.kos.zss.stats.store.CurrentUser
import com.kos.zss.stats.store.TokenStore
import kotlinx.coroutines.launch

/** 社区首页：贴吧/微博式信息流，展示所有人动态，右下角 + 发布 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(onOpenProfile: (String, String) -> Unit) {
    val myUid = CurrentUser.uid
    var posts by remember { mutableStateOf<List<SocialPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var toast by remember { mutableStateOf("") }
    var showCompose by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        try { posts = SocialApi.fetchFeed(myUid, 30) }
        catch (e: Exception) { toast = e.message ?: "加载失败" }
        loading = false
    }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { kotlinx.coroutines.delay(1800); toast = "" } }

    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
            IosLargeTopBar("社区")
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = Color.Transparent,
                floatingActionButton = {
                    FloatingActionButton(
                        onClick = {
                            if (!TokenStore.isLoggedIn()) { toast = "请先登录"; return@FloatingActionButton }
                            showCompose = true
                        },
                        containerColor = IOS.Blue, contentColor = Color.White
                    ) { SfIcon(SfIcons.Add, contentDescription = "发布动态") }
                }
            ) { pad ->
                when {
                    loading -> Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) { FeatLoading() }
                    posts.isEmpty() -> Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) {
                        Text("还没有人发动态，点右下角 ＋ 发第一条吧", fontSize = 13.sp, color = IOS.Gray)
                    }
                    else -> LazyColumn(
                        Modifier.fillMaxSize().padding(pad),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item { IosGroupTitle("推荐") }
                        items(posts, key = { it.id }) { p ->
                            PostCard(post = p, myUid = myUid,
                                onReload = { scope.launch { load() } },
                                onToast = { toast = it },
                                onOpenAuthor = onOpenProfile)
                        }
                    }
                }
            }
        }
        ToastHost(toast, Modifier.align(Alignment.TopCenter))
    }
    if (showCompose) {
        ComposePostSheet(onDismiss = { showCompose = false }, onPublished = {
            showCompose = false
            scope.launch { load() }
        })
    }
}
