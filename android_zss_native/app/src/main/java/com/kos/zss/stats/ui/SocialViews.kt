package com.kos.zss.stats.ui

import coil.compose.AsyncImage
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.*
import com.kos.zss.stats.store.LocalProfileStore
import com.kos.zss.stats.store.TokenStore
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.ui.draw.clip

@Composable
fun PostCard(post: SocialPost, myUid: String, onReload: () -> Unit, onToast: (String) -> Unit,
             onOpenAuthor: ((String, String) -> Unit)? = null) {
    var liked by remember(post.id) { mutableStateOf(post.liked) }
    var likeCount by remember(post.id) { mutableStateOf(post.likeCount) }
    var showComments by remember { mutableStateOf(false) }
    // 全屏图片预览：Pair(图片model列表, 当前下标)；null 表示关闭
    var viewer by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    // 全屏内置视频播放：当前播放的 URL；null 表示关闭
    var playingVideo by remember { mutableStateOf<String?>(null) }
    // 投票本地已选集合：单选点击即投；多选累积后点「提交投票」一次提交
    var selectedOptions by remember(post.id) { mutableStateOf(post.poll?.mine?.toSet() ?: emptySet()) }
    LaunchedEffect(post.poll?.mine?.sorted()) { selectedOptions = post.poll?.mine?.toSet() ?: emptySet() }
    val scope = rememberCoroutineScope()
    val timeText = remember(post.created) {
        try {
            val d = Date(post.created * 1000L)
            SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(d)
        } catch (_: Exception) { "" }
    }
    val isMine = post.uid == myUid

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(IOS.Corner)).background(if (isDark()) IOS.CardDark else IOS.Card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val authorClick = onOpenAuthor?.let { cb -> Modifier.clickable { cb(post.uid, post.name) } } ?: Modifier
            if (post.avatarUrl.isNotBlank()) {
                AsyncImage(model = "https://mctop.top/zss" + post.avatarUrl, contentDescription = "查看 ${post.name} 的主页",
                    modifier = Modifier.size(36.dp).clip(CircleShape).then(authorClick), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.then(authorClick)) { AvatarB64(post.avatar, post.name.ifBlank { "玩家" }, 36) }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).then(authorClick)) {
                Text(post.name.ifBlank { "玩家" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(timeText, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (isMine) IconButton(onClick = {
                scope.launch { try { SocialApi.deletePost(myUid, post.id); onReload() } catch (_: Exception) {} }
            }) { SfIcon(SfIcons.Delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f), modifier = Modifier.size(18.dp)) }
        }
        if (post.text.isNotBlank()) {
            var expanded by remember(post.id) { mutableStateOf(false) }
            val limit = 200
            val needFold = post.text.length > limit
            Spacer(Modifier.height(10.dp))
            Text(if (needFold && !expanded) post.text.take(limit) + "…" else post.text,
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (needFold && !expanded) 6 else Int.MAX_VALUE)
            if (needFold) {
                TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(24.dp)) {
                    Text(if (expanded) "收起" else "展开全文", fontSize = 12.sp, color = Z.Blue)
                }
            }
        }
        val urls = post.imageUrls
        val b64s = if (urls.isEmpty()) post.images.filter { it.isNotBlank() } else emptyList()
        val imgModels = if (urls.isNotEmpty()) urls.map { "https://mctop.top/zss" + it }
                        else b64s.map { "data:image/jpeg;base64,$it" }
        if (imgModels.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            // 图片不裁切：按宽度撑满、高度随原图比例自适应；多图纵向完整排列
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                imgModels.forEachIndexed { i, model ->
                    AsyncImage(model = model, contentDescription = null,
                        modifier = Modifier.fillMaxWidth().wrapContentHeight()
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { viewer = imgModels to i },
                        contentScale = ContentScale.FillWidth)
                }
            }
        }
        viewer?.let { (models, idx) -> ImageViewer(models, idx) { viewer = null } }
        playingVideo?.let { url -> VideoPlayerDialog(url) { playingVideo = null } }
        if (post.videoUrls.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                post.videoUrls.forEachIndexed { index, raw ->
                    val videoUrl = if (raw.startsWith("http", ignoreCase = true)) raw else "https://mctop.top/zss$raw"
                    // 封面：取同下标的 videoThumbUrls，拼域名；缺失时回退黑底（AsyncImage 加载失败也透出黑底）
                    val thumbRaw = post.videoThumbUrls.getOrNull(index).orEmpty()
                    val thumbUrl = if (thumbRaw.startsWith("http", ignoreCase = true)) thumbRaw
                                   else if (thumbRaw.isNotBlank()) "https://mctop.top/zss$thumbRaw" else null
                    Box(modifier = Modifier.fillMaxWidth().height(170.dp)
                        .clip(RoundedCornerShape(9.dp)).background(Color.Black)
                        .clickable {
                            try {
                                Uri.parse(videoUrl) // 校验 URL，异常时给出原提示
                                playingVideo = videoUrl
                            } catch (_: Exception) { onToast("没有可用的视频播放器") }
                        }, contentAlignment = Alignment.Center) {
                        if (thumbUrl != null) {
                            AsyncImage(model = thumbUrl, contentDescription = "视频封面",
                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        // 播放箭头叠加在封面上，半透明黑圆底
                        Box(modifier = Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(0.5f)),
                            contentAlignment = Alignment.Center) {
                            SfIcon(SfIcons.PlayArrow, "播放视频", tint = Color.White, modifier = Modifier.size(38.dp))
                        }
                    }
                }
            }
        }
        post.poll?.let { poll ->
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(if (isDark()) Color(0xFF232327) else Color(0xFFF2F3F5)).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SfIcon(SfIcons.ShowChart, null, tint = Z.Blue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(poll.question.ifBlank { "投票" }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                }
                val closeText = remember(poll.closeAt) {
                    if (poll.closeAt <= 0) "" else try {
                        " · 截止 " + SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(poll.closeAt * 1000L))
                    } catch (_: Exception) { " · 已截止" }
                }
                Spacer(Modifier.height(3.dp))
                Text("${poll.total} 人参与 · ${if (poll.multiple) "多选" else "单选"}$closeText",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                poll.options.forEachIndexed { i, option ->
                    val count = poll.counts.getOrElse(i) { 0 }
                    val voted = poll.mine.contains(i) || selectedOptions.contains(i)
                    val progress = if (poll.total > 0) (count.toFloat() / poll.total).coerceIn(0f, 1f) else 0f
                    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (voted) Z.Blue.copy(0.14f) else MaterialTheme.colorScheme.surface.copy(0.6f))
                        .clickable {
                            if (!TokenStore.isLoggedIn()) { onToast("请先登录"); return@clickable }
                            if (poll.multiple) {
                                val next = if (selectedOptions.contains(i)) selectedOptions - i else selectedOptions + i
                                if (next.isEmpty()) { onToast("至少选择一个选项"); return@clickable }
                                selectedOptions = next // 多选等待「提交投票」按钮一次性提交
                                return@clickable
                            }
                            selectedOptions = setOf(i)
                            scope.launch {
                                try {
                                    SocialApi.votePoll(myUid, post.id, listOf(i))
                                    onReload()
                                } catch (e: Exception) { onToast(e.message ?: "投票失败") }
                            }
                        }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(option, fontSize = 13.sp, color = if (voted) Z.Blue else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f))
                            if (voted) SfIcon(SfIcons.CheckCircle, null, tint = Z.Blue, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("$count 票", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(5.dp))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(4.dp)
                            .clip(RoundedCornerShape(2.dp)), color = Z.Blue,
                            trackColor = MaterialTheme.colorScheme.outline.copy(0.25f))
                    }
                }
                if (poll.multiple && selectedOptions.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        if (!TokenStore.isLoggedIn()) { onToast("请先登录"); return@Button }
                        scope.launch {
                            try {
                                SocialApi.votePoll(myUid, post.id, selectedOptions.sorted())
                                onReload()
                            } catch (e: Exception) { onToast(e.message ?: "投票失败") }
                        }
                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Z.Blue),
                        shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                        Text("提交投票（${selectedOptions.size} 项）", fontSize = 12.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                if (!TokenStore.isLoggedIn()) { onToast("请先登录"); return@IconButton }
                scope.launch {
                    try { val r = SocialApi.togglePostLike(myUid, post.id); liked = r.first; likeCount = r.second }
                    catch (e: Exception) { onToast(e.message ?: "操作失败") }
                }
            }) {
                SfIcon(if (liked) SfIcons.Favorite else SfIcons.FavoriteBorder, null,
                    tint = if (liked) Z.Red else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            Text("$likeCount", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(20.dp))
            IconButton(onClick = { showComments = !showComments }) {
                SfIcon(SfIcons.ChatBubbleOutline, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            Text("${if (post.commentCount > 0) post.commentCount else post.comments.size}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showComments) {
            Divider(color = MaterialTheme.colorScheme.outline.copy(0.4f))
            CommentSection(post = post, myUid = myUid, onReload = onReload, onToast = onToast, onOpenAuthor = onOpenAuthor)
        }
    }
}

@Composable
fun CommentSection(post: SocialPost, myUid: String, onReload: () -> Unit, onToast: (String) -> Unit,
                   onOpenAuthor: ((String, String) -> Unit)? = null) {
    var text by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<SocialComment?>(null) }
    var commentImages by remember { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try {
            val bmp = android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            commentImages = commentImages + SocialApi.b64Of(bmp, 70)
        } catch (_: Exception) {}
    }
    val roots = post.comments.filter { !it.isReply }

    fun submit() {
        if (text.isBlank() && commentImages.isEmpty()) return
        scope.launch {
            try {
                val nick = LocalProfileStore.effectiveNick
                val avatar = LocalProfileStore.effectiveAvatarBase64
                SocialApi.addComment(myUid, post.id, text.trim(), replyTo?.id ?: 0, nick, avatar, commentImages)
                text = ""; replyTo = null; commentImages = emptyList(); onReload()
            } catch (e: Exception) { onToast(e.message ?: "发送失败") }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (roots.isEmpty()) Text("还没有评论，来抢沙发", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 10.dp))
        roots.forEach { c ->
            CommentRow(c, post.comments.filter { it.parentId == c.id }, myUid,
                onReply = { replyTo = it }, onReload = onReload, onToast = onToast, onOpenAuthor = onOpenAuthor)
        }
        if (replyTo != null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("回复 ${replyTo!!.name}", fontSize = 12.sp, color = Z.Blue, modifier = Modifier.weight(1f))
                IconButton(onClick = { replyTo = null }) { SfIcon(SfIcons.Cancel, null, modifier = Modifier.size(16.dp)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            OutlinedTextField(text, { text = it },
                placeholder = { Text(if (replyTo == null) "写评论…" else "回复…", fontSize = 12.sp) },
                singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(20.dp))
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { pickLauncher.launch("image/*") }) {
                SfIcon(SfIcons.AddPhotoAlternate, "加图", tint = Z.Blue, modifier = Modifier.size(20.dp))
            }
            Button(onClick = { submit() }, enabled = text.isNotBlank() || commentImages.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Z.Blue), shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp)) { Text("发送", fontSize = 12.sp) }
        }
    }
}

@Composable
fun CommentRow(c: SocialComment, replies: List<SocialComment>, myUid: String,
               onReply: (SocialComment) -> Unit, onReload: () -> Unit, onToast: (String) -> Unit,
               onOpenAuthor: ((String, String) -> Unit)? = null) {
    var liked by remember(c.id) { mutableStateOf(c.liked) }
    var likeCount by remember(c.id) { mutableStateOf(c.likeCount) }
    var viewer by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    val scope = rememberCoroutineScope()
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
            val authorClick = onOpenAuthor?.let { cb -> Modifier.clickable { cb(c.uid, c.name) } } ?: Modifier
            if (c.avatarUrl.isNotBlank()) {
                AsyncImage(model = "https://mctop.top/zss" + c.avatarUrl, contentDescription = "查看 ${c.name} 的主页",
                    modifier = Modifier.size(26.dp).clip(CircleShape).then(authorClick), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.then(authorClick)) { AvatarB64(c.avatar, c.name, 26) }
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f).then(authorClick)) {
                Text((if (c.floor > 0) "${c.floor}楼 " else "") + c.name.ifBlank { "玩家" },
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Z.Blue)
                if (c.text.isNotBlank()) Text(c.text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                val cModels = c.imageUrls.map { "https://mctop.top/zss" + it }
                for (i in cModels.indices) {
                    Spacer(Modifier.height(4.dp))
                    AsyncImage(model = cModels[i], contentDescription = null,
                        modifier = Modifier.fillMaxWidth().wrapContentHeight().clip(RoundedCornerShape(8.dp))
                            .clickable { viewer = cModels to i }, contentScale = ContentScale.FillWidth)
                }
                viewer?.let { (models, idx) -> ImageViewer(models, idx) { viewer = null } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        scope.launch { try { val r = SocialApi.toggleCommentLike(myUid, c.id); liked = r.first; likeCount = r.second } catch (_: Exception) {} }
                    }, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(24.dp)) {
                        SfIcon(if (liked) SfIcons.Favorite else SfIcons.FavoriteBorder, null, modifier = Modifier.size(12.dp),
                            tint = if (liked) Z.Red else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(3.dp)); Text("$likeCount", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(10.dp))
                    TextButton(onClick = { onReply(c) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(24.dp)) {
                        Text("回复", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (c.uid == myUid) {
                        Spacer(Modifier.width(10.dp))
                        TextButton(onClick = {
                            scope.launch { try { SocialApi.deleteComment(myUid, c.id); onReload() } catch (_: Exception) {} }
                        }, contentPadding = PaddingValues(0.dp), modifier = Modifier.height(24.dp)) {
                            Text("删除", fontSize = 11.sp, color = Z.Red)
                        }
                    }
                }
            }
        }
        replies.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(start = 34.dp, top = 4.dp), verticalAlignment = Alignment.Top) {
                SfIcon(SfIcons.SubdirectoryArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text("${r.name}：", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Z.Blue)
                    Text(r.text, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
