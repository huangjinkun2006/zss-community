package com.kos.zss.stats.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.*
import com.kos.zss.stats.store.CurrentUser
import com.kos.zss.stats.store.LocalProfileStore
import com.kos.zss.stats.store.TokenStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** 发帖时待提交的投票草稿（问题 + 至少两个选项 + 单选/多选 + 可选截止秒）。 */
private data class PollDraft(
    val question: String,
    val options: List<String>,
    val multiple: Boolean,
    val closeAt: Int = 0
)

@Composable
private fun profileLabel() = if (isDark()) Color.White else IOS.Label

@Composable
fun ProfileHomeScreen(uid: String, name: String, onBack: () -> Unit, onOpenChat: (String, String) -> Unit,
                      onOpenBattle: (String, String) -> Unit = { _, _ -> }) {
    val myUid = CurrentUser.uid
    val isSelf = uid.isBlank() || uid == myUid
    val targetUid = if (isSelf) myUid else uid

    var displayName by remember { mutableStateOf(name) }
    var nick by remember { mutableStateOf("") }
    var avatarB64 by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var modeCN by remember { mutableStateOf("") }
    var room by remember { mutableStateOf("") }
    var posts by remember { mutableStateOf<List<SocialPost>>(emptyList()) }
    var postsLoading by remember { mutableStateOf(true) }
    var friendAdded by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }
    var showEdit by remember { mutableStateOf(false) }
    var showCompose by remember { mutableStateOf(false) }
    var showAlert by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (targetUid.isNotBlank()) {
            try {
                val sp = SocialApi.getProfile(targetUid)
                nick = sp.nick.ifBlank { sp.name }
                if (sp.avatar.isNotBlank()) avatarB64 = sp.avatar
                if (nick.isNotBlank()) displayName = nick
            } catch (_: Exception) {}
        }
        if (isSelf) {
            avatarB64 = LocalProfileStore.effectiveAvatarBase64
            nick = LocalProfileStore.effectiveNick.ifBlank { nick }
        }
        postsLoading = true
        try { posts = SocialApi.fetchPosts(targetUid, myUid) } catch (_: Exception) {}
        postsLoading = false
    }
    LaunchedEffect(targetUid) { load() }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1700); toast = "" } }

    fun addFriend() {
        scope.launch {
            try {
                val raw = GameApi.requestRaw("/friends/add", "POST", mapOf("fid" to targetUid))
                friendAdded = true
                toast = J.str(J.obj(raw), "msg").ifBlank { "申请已发送" }
            } catch (e: Exception) { toast = e.message ?: "发送失败" }
        }
    }

    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
            IosTopBar("个人主页", onBack = onBack)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        IosGroup {
                            Column(
                                Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AvatarB64(avatarB64, displayName, 78)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    nick.ifBlank { displayName.takeIf { it.isNotBlank() } ?: "玩家" },
                                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = profileLabel()
                                )
                                Spacer(Modifier.height(3.dp))
                                Text("UID $targetUid", fontSize = 13.sp, color = IOS.Gray)
                                if (modeCN.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        SfIcon(SfIcons.SportsEsports, null, tint = IOS.Blue, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp)); Text(modeCN, fontSize = 12.sp, color = IOS.Blue)
                                    }
                                }
                                if (room.isNotBlank()) Text(room, fontSize = 11.sp, color = IOS.Gray)
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (isSelf) {
                                        Button(
                                            onClick = { showEdit = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue),
                                            shape = CircleShape
                                        ) {
                                            SfIcon(SfIcons.Edit, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(5.dp)); Text("编辑资料", fontSize = 13.sp)
                                        }
                                    } else if (TokenStore.isLoggedIn() && targetUid.isNotBlank()) {
                                        Button(
                                            onClick = { addFriend() }, enabled = !friendAdded,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (friendAdded) Z.Green else IOS.Blue
                                            ), shape = CircleShape
                                        ) {
                                            SfIcon(if (friendAdded) SfIcons.CheckCircle else SfIcons.PersonAdd,
                                                null, modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.width(5.dp)); Text(if (friendAdded) "已申请" else "加好友", fontSize = 13.sp)
                                        }
                                        Button(
                                            onClick = { onOpenChat(targetUid, displayName) },
                                            colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue),
                                            shape = CircleShape
                                        ) {
                                            SfIcon(SfIcons.Chat, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(5.dp)); Text("发私信", fontSize = 13.sp)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenBattle(targetUid, displayName) },
                                        shape = CircleShape
                                    ) { Text("游戏战绩", fontSize = 13.sp) }
                                }
                            }
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                            SfIcon(SfIcons.Forum, null, tint = IOS.Blue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("动态", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = profileLabel())
                            Spacer(Modifier.weight(1f))
                            if (isSelf && TokenStore.isLoggedIn()) {
                                IconButton(onClick = { showCompose = true }) { SfIcon(SfIcons.Add, null, tint = IOS.Blue) }
                            }
                        }
                    }
                    if (postsLoading) {
                        item { Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                    } else if (posts.isEmpty()) {
                        item {
                            Column(Modifier.fillMaxWidth().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                SfIcon(SfIcons.PhotoLibrary, null, tint = IOS.Gray, modifier = Modifier.size(32.dp))
                                Spacer(Modifier.height(8.dp)); Text("还没有动态", fontSize = 13.sp, color = IOS.Gray)
                            }
                        }
                    } else {
                        items(posts, key = { it.id }) { p ->
                            PostCard(post = p, myUid = myUid, onReload = { scope.launch { load() } }, onToast = { toast = it })
                        }
                    }
                    item { Spacer(Modifier.height(20.dp)) }
                }
                ToastHost(toast, Modifier.align(Alignment.TopCenter))
            }
        }
    }

    if (showEdit) EditProfileSheet(avatarB64 = avatarB64, nick = nick, onDismiss = { showEdit = false }, onSaved = { showEdit = false; scope.launch { load() } })
    if (showCompose) ComposePostSheet(onDismiss = { showCompose = false }, onPublished = { showCompose = false; scope.launch { load() } })
    if (showAlert.isNotBlank()) AlertDialog(
        onDismissRequest = { showAlert = "" }, title = { Text("提示") }, text = { Text(showAlert) },
        confirmButton = { TextButton(onClick = { showAlert = "" }) { Text("好") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileSheet(avatarB64: String, nick: String, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    var nickDraft by remember { mutableStateOf(nick) }
    var avatarDraft by remember { mutableStateOf(avatarB64) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bmp = android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                avatarDraft = SocialApi.b64Of(bmp, 70)
            } catch (_: Exception) {}
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(20.dp).verticalScroll(rememberScrollState())) {
            Text("编辑资料", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            AvatarB64(avatarDraft, nickDraft, 72, onClick = { pickLauncher.launch("image/*") })
            TextButton(onClick = { pickLauncher.launch("image/*") }) { Text("更换头像") }
            if (avatarDraft.isNotBlank()) TextButton(onClick = { avatarDraft = "" }) { Text("移除头像", color = Z.Red) }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(nickDraft, { nickDraft = it }, label = { Text("昵称") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.height(8.dp))
            Text("资料保存在服务器上，其他玩家访问你的主页也能看到。", fontSize = 11.sp, color = IOS.Gray)
            Spacer(Modifier.height(16.dp))
            Row {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = CircleShape) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    saving = true
                    scope.launch {
                        try {
                            val uid = CurrentUser.uid
                            SocialApi.saveProfile(uid, "", nickDraft, avatarDraft)
                            LocalProfileStore.remoteNickname = nickDraft
                            LocalProfileStore.remoteAvatar = avatarDraft
                            LocalProfileStore.nickname = nickDraft
                            if (avatarDraft.isNotBlank()) SocialApi.bitmapOf(avatarDraft)?.let { LocalProfileStore.saveLocalAvatar(it) }
                        } catch (_: Exception) {}
                        saving = false; onSaved()
                    }
                }, enabled = !saving, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue), shape = CircleShape) {
                    Text(if (saving) "保存中…" else "保存")
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposePostSheet(onDismiss: () -> Unit, onPublished: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var images by remember { mutableStateOf<List<String>>(emptyList()) }
    var videos by remember { mutableStateOf<List<String>>(emptyList()) }
    var pollDraft by remember { mutableStateOf<PollDraft?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }
    var posting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try {
            val bmp = android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            images = images + SocialApi.b64Of(bmp, 70)
        } catch (_: Exception) {}
    }
    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (videos.size >= 3) return@rememberLauncherForActivityResult
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                videos = videos + b64
            }
        } catch (_: Exception) {}
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(20.dp).verticalScroll(rememberScrollState())) {
            Text("发动态", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(text, { text = it }, placeholder = { Text("分享点什么…") }, minLines = 4,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { pickLauncher.launch("image/*") }, shape = CircleShape) {
                    SfIcon(SfIcons.AddPhotoAlternate, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("添加图片", fontSize = 13.sp)
                }
                Button(onClick = { videoLauncher.launch("video/*") }, shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Z.Blue)) {
                    SfIcon(SfIcons.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("添加视频", fontSize = 13.sp)
                }
                Button(onClick = { showPollDialog = true }, shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Z.Blue)) {
                    SfIcon(SfIcons.ShowChart, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text(if (pollDraft == null) "发起投票" else "编辑投票", fontSize = 13.sp)
                }
            }
            if (images.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(images.size) { i ->
                        Box {
                            SocialApi.bitmapOf(images[i])?.let {
                                androidx.compose.foundation.Image(it.asImageBitmap(), null,
                                    modifier = Modifier.size(90.dp).clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop)
                            }
                            IconButton(
                                onClick = { images = images.filterIndexed { idx, _ -> idx != i } },
                                modifier = Modifier.size(24.dp).background(Color.Black.copy(0.5f), CircleShape)
                                    .align(Alignment.TopEnd)
                            ) { SfIcon(SfIcons.Close, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                        }
                    }
                }
            }
            if (videos.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("已选 ${videos.size}/3 个视频", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(videos.size) { i ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                .background(Z.Blue.copy(0.12f)).padding(start = 12.dp, end = 2.dp)) {
                            SfIcon(SfIcons.PlayArrow, null, tint = Z.Blue, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("视频 ${i + 1}", fontSize = 12.sp, color = Z.Blue)
                            IconButton(onClick = { videos = videos.filterIndexed { idx, _ -> idx != i } },
                                modifier = Modifier.size(24.dp)) {
                                SfIcon(SfIcons.Close, null, tint = Z.Blue, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
            pollDraft?.let { draft ->
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(Z.Blue.copy(0.08f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("投票：${draft.question}", fontSize = 13.sp, color = Z.Blue,
                            fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text("${draft.options.size} 个选项 · ${if (draft.multiple) "多选" else "单选"}",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { pollDraft = null }) {
                        SfIcon(SfIcons.Close, null, tint = Z.Blue, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = {
                posting = true
                scope.launch {
                    try {
                        val nick = LocalProfileStore.effectiveNick
                        val avatar = LocalProfileStore.effectiveAvatarBase64
                        val pollJson = pollDraft?.let { d ->
                            JSONObject().apply {
                                put("question", d.question)
                                put("options", JSONArray(d.options))
                                put("multiple", d.multiple)
                                put("closeAt", d.closeAt)
                            }
                        }
                        SocialApi.addPost(CurrentUser.uid, text.trim(), images, nick, avatar, videos, pollJson)
                        onPublished()
                    } catch (_: Exception) {}
                    posting = false
                }
            }, enabled = !posting && (text.isNotBlank() || images.isNotEmpty() || videos.isNotEmpty() || pollDraft != null),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue), shape = CircleShape) {
                Text(if (posting) "发布中…" else "发布", fontSize = 14.sp)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (showPollDialog) {
        PollComposeDialog(initial = pollDraft, onDismiss = { showPollDialog = false }, onConfirm = { draft ->
            pollDraft = draft
            showPollDialog = false
        })
    }
}

/** 发起投票输入弹层：问题 + 2~10 个选项 + 单选/多选 + 可选截止时间（Unix 秒）。 */
@Composable
private fun PollComposeDialog(initial: PollDraft?, onDismiss: () -> Unit, onConfirm: (PollDraft) -> Unit) {
    var question by remember { mutableStateOf(initial?.question ?: "") }
    var options by remember { mutableStateOf(initial?.options?.ifEmpty { listOf("", "") } ?: listOf("", "")) }
    var multiple by remember { mutableStateOf(initial?.multiple ?: false) }
    var closeAt by remember { mutableStateOf(if ((initial?.closeAt ?: 0) > 0) initial?.closeAt?.toString() ?: "" else "") }
    val canSubmit = question.isNotBlank() && options.map { it.trim() }.filter { it.isNotEmpty() }.size >= 2
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (isDark()) IOS.CardDark else IOS.Card).padding(20.dp)
            .verticalScroll(rememberScrollState())) {
            Text("发起投票", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(question, { question = it }, label = { Text("投票问题") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.height(8.dp))
            options.forEachIndexed { i, opt ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(opt, { v -> options = options.mapIndexed { idx, old -> if (idx == i) v else old } },
                        label = { Text("选项 ${i + 1}") }, singleLine = true, modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp))
                    if (options.size > 2) {
                        IconButton(onClick = { options = options.filterIndexed { idx, _ -> idx != i } }) {
                            SfIcon(SfIcons.Close, null, tint = Z.Red, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (options.size < 10) {
                TextButton(onClick = { options = options + "" }) { Text("+ 添加选项", fontSize = 12.sp, color = Z.Blue) }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("多选", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Switch(checked = multiple, onCheckedChange = { multiple = it })
            }
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(closeAt, { closeAt = it }, label = { Text("截止时间（Unix 秒，可留空）") },
                singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.height(16.dp))
            Row {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = CircleShape) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    onConfirm(PollDraft(question.trim(), options.map { it.trim() }.filter { it.isNotEmpty() },
                        multiple, closeAt.trim().toIntOrNull() ?: 0))
                }, enabled = canSubmit, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Z.Blue), shape = CircleShape) { Text("确定") }
            }
        }
    }
}
