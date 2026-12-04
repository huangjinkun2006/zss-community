package com.kos.zss.stats.ui

import android.graphics.Bitmap
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Pause
import com.kos.zss.stats.api.*
import com.kos.zss.stats.store.CurrentUser
import com.kos.zss.stats.store.LocalProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.ui.draw.clip

/** 微信风格主题常量：气泡取色统一，避免硬编码散落。 */
private object WXTheme {
    val BubbleMine = Color(0xFF95EC69)
    val BubbleOther = Color(0xFFFFFFFF)
    val BubbleCorner = 16.dp
    val OutgoingCheck = Color(0xFF2EABE3)
}

private val WXLinkColor = Color(0xFF1677C8)
private val WXUrlPattern = Regex("https?://[^\\s]+")

/** 文本中的 http(s) 链接转成可点击注解，点击交给 LocalUriHandler 打开浏览器。 */
@Composable
private fun WXLinkedText(text: String, color: Color) {
    val annotated = remember(text) {
        buildAnnotatedString {
            var cursor = 0
            for (match in WXUrlPattern.findAll(text)) {
                append(text.substring(cursor, match.range.first))
                withLink(LinkAnnotation.Url(match.value)) {
                    pushStyle(SpanStyle(color = WXLinkColor, textDecoration = TextDecoration.Underline))
                    append(match.value)
                    pop()
                }
                cursor = match.range.last + 1
            }
            append(text.substring(cursor))
        }
    }
    Text(annotated, fontSize = 15.sp, color = color)
}

/** 引用行（以 > 开头）单行省略 + 橙色竖条浅底；其余行支持可点击链接。 */
@Composable
private fun WXMessageText(text: String, mine: Boolean) {
    val baseColor = if (mine) Color.Black else Color(0xFF222222)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        text.split("\n").forEach { raw ->
            val line = raw.trimEnd()
            if (line.trimStart().startsWith(">")) {
                val quote = line.trimStart().removePrefix(">").trimStart()
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.background(Color(0xFFFFF3E0), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)) {
                    Box(Modifier.width(3.dp).height(13.dp).background(Color(0xFFFF9800)))
                    Spacer(Modifier.width(6.dp))
                    Text(quote, fontSize = 13.sp, color = baseColor.copy(alpha = 0.75f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else if (line.isNotBlank()) {
                WXLinkedText(line, baseColor)
            }
        }
    }
}

/** 在线状态统一格式化：lastActive 为 Unix 秒；<=0 视为未知，显示"最近上线"兜底。 */
private fun wxDayKey(millis: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
}

private fun onlineStatusText(lastActive: Long): String {
    if (lastActive <= 0) return "最近上线"
    val ts = lastActive * 1000L
    val now = System.currentTimeMillis()
    val diff = now - ts
    if (diff < 2 * 60 * 1000L) return "在线"
    if (diff < 60 * 60 * 1000L) return "最近上线"
    val todayKey = wxDayKey(now)
    val activeKey = wxDayKey(ts)
    val yesterdayKey = wxDayKey(now - 24 * 60 * 60 * 1000L)
    val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
    return when (activeKey) {
        todayKey -> "今天 $hm 上线"
        yesterdayKey -> "昨天上线"
        else -> if (diff < 7 * 24 * 60 * 60 * 1000L)
            "${(diff / (24 * 60 * 60 * 1000L)).toInt()} 天前上线"
        else
            SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(ts)) + " 上线"
    }
}

// MARK: - 真语音消息：录音 / 播放 / 语音气泡

/** 语音时长格式化：0:08 / 1:00（上限 60 秒，兜底 10:00）。 */
private fun wxVoiceTime(ms: Int): String {
    val s = (ms / 1000).coerceIn(0, 600)
    return "%d:%02d".format(s / 60, s % 60)
}

/** MediaRecorder 封装：AAC/MPEG_4 录 m4a，文件落在 cacheDir；时长由外部计时器统计。 */
private class VoiceRecorder(private val context: android.content.Context) {
    private var recorder: MediaRecorder? = null
    var outputFile: java.io.File? = null
        private set

    val isRecording: Boolean get() = recorder != null

    fun start(): Boolean {
        return try {
            val f = java.io.File(context.cacheDir, "zss_voice_${System.currentTimeMillis()}.m4a")
            // minSdk 33，可直接用带 Context 的构造器（无参构造器已弃用）
            val r = MediaRecorder(context)
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64000)
            r.setAudioSamplingRate(44100)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            outputFile = f
            true
        } catch (_: Exception) {
            recorder?.release()
            recorder = null
            false
        }
    }

    /** 停止录音并返回音频文件；base64 编码交给调用方。 */
    fun stop(): java.io.File? {
        val r = recorder ?: return outputFile
        try { r.stop() } catch (_: Exception) {}
        try { r.release() } catch (_: Exception) {}
        recorder = null
        return outputFile
    }

    /** 放弃本次录音并删除临时文件。 */
    fun cancel() {
        recorder?.let { r ->
            try { r.stop() } catch (_: Exception) {}
            try { r.release() } catch (_: Exception) {}
        }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

/** MediaPlayer 封装：只在播放时把 base64 解码成临时 m4a，播完/停止即删。 */
private class VoicePlayer(private val context: android.content.Context) {
    private var player: MediaPlayer? = null
    private var tempFile: java.io.File? = null

    fun play(b64: String, onEnd: () -> Unit): Boolean {
        stop()
        return try {
            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            val f = java.io.File.createTempFile("zss_voice_play_", ".m4a", context.cacheDir)
            f.writeBytes(bytes)
            tempFile = f
            val p = MediaPlayer()
            p.setDataSource(f.absolutePath)
            p.setOnCompletionListener { releaseCurrent(); onEnd() }
            p.setOnErrorListener { _, _, _ -> releaseCurrent(); onEnd(); true }
            p.prepare()
            p.start()
            player = p
            true
        } catch (_: Exception) {
            stop()
            false
        }
    }

    fun stop() { releaseCurrent() }

    private fun releaseCurrent() {
        player?.let { p ->
            try { if (p.isPlaying) p.stop() } catch (_: Exception) {}
            try { p.release() } catch (_: Exception) {}
        }
        player = null
        tempFile?.delete()
        tempFile = null
    }
}

/** 播放中的三条跳动音波。 */
@Composable
private fun VoiceWave(tint: Color) {
    val transition = rememberInfiniteTransition()
    val heights = (0..2).map { i ->
        transition.animateFloat(
            initialValue = 4f,
            targetValue = 14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 380 + i * 130, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            )
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        heights.forEach { h ->
            Box(Modifier.width(3.dp).height(h.value.dp)
                .clip(RoundedCornerShape(2.dp)).background(tint))
        }
    }
}

/** 语音气泡：▶ + 时长，宽度按时长伸缩（72dp 起，每秒 +2dp，上限 192dp）。 */
@Composable
private fun WXVoiceBubble(m: SocialMessage, mine: Boolean, isPlaying: Boolean, onPlay: () -> Unit) {
    val secs = (m.voiceMs / 1000).coerceIn(0, 60)
    val bubbleWidth = (72 + secs * 2).dp
    val tint = if (mine) Color(0xFF222222) else Color(0xFF129611)
    Row(
        modifier = Modifier.width(bubbleWidth).height(40.dp)
            .clip(RoundedCornerShape(WXTheme.BubbleCorner))
            .background(if (mine) WXTheme.BubbleMine else WXTheme.BubbleOther)
            .clickable { onPlay() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SfIcon(
            icon = if (isPlaying) SfIcons.Pause else SfIcons.PlayArrow,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (isPlaying) VoiceWave(tint)
            else Box(Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp))
                .background(tint.copy(alpha = 0.35f)))
        }
        Text(wxVoiceTime(m.voiceMs), fontSize = 12.sp, color = Color(0xFF444444))
    }
}

/** 长按菜单 delegate：气泡只负责触发，复制/转发/收藏/删除/保存图片都在这里真调用。 */
private class WXMessageActionDelegate(
    private val context: android.content.Context,
    private val myUid: String,
    private val toast: (String) -> Unit,
    private val forward: (SocialMessage) -> Unit,
    private val reload: () -> Unit,
    private val showFavorites: () -> Unit,
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val kind: String = "dm",
    private val onRecalled: (Int) -> Unit = {},
    private val enableFavorites: Boolean = true,
) {
    fun menuFor(m: SocialMessage?): List<Pair<String, () -> Unit>> {
        val acts = mutableListOf<Pair<String, () -> Unit>>()
        if (m != null) {
            acts.add("复制" to { copy(m) })
            acts.add("转发" to { forward(m) })
            acts.add("收藏" to { favorite(m) })
            if (canRecall(m)) acts.add("撤回" to { recall(m) })
            if (m.mine) acts.add("删除" to { delete(m) })
            if (m.file.isNotBlank()) acts.add("打开文件" to { wxFileDialog(context, m, toast) })
            val bmp = SocialApi.bitmapOf(m.image)
            if (bmp != null) acts.add("保存图片" to { wxSaveImageDialog(context, bmp, toast) })
        }
        if (enableFavorites) acts.add("查看收藏" to showFavorites)
        acts.add("取消" to {})
        return acts
    }

    /** 仅自己发的、服务端已确认的、2 分钟内且未撤回的消息可撤回。 */
    private fun canRecall(m: SocialMessage): Boolean {
        if (m.id <= 0 || m.recalled) return false
        if (!(m.mine || m.senderUid == myUid)) return false
        val now = System.currentTimeMillis() / 1000L
        return m.created > 0 && (now - m.created) < 120
    }

    private fun recall(m: SocialMessage) {
        scope.launch {
            try {
                SocialApi.recallMessage(myUid, m.id, kind)
                onRecalled(m.id)
                toast("已撤回")
            } catch (e: Exception) { toast("撤回失败: ${e.message}") }
        }
    }

    private fun copy(m: SocialMessage) {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("msg", m.text))
        toast("已复制")
    }

    private fun favorite(m: SocialMessage) {
        scope.launch {
            try { SocialApi.favorite(myUid, m.id, m.text, m.image); toast("已收藏") }
            catch (_: Exception) { toast("收藏失败") }
        }
    }

    private fun delete(m: SocialMessage) {
        scope.launch {
            try { SocialApi.deleteMessage(myUid, m.id); reload(); toast("已删除") }
            catch (e: Exception) { toast("删除失败: ${e.message}") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationListScreen(onBack: () -> Unit, onOpenChat: (String, String, String) -> Unit,
                           onOpenGroup: (Int, String) -> Unit = { _, _ -> },
                           onCreateGroup: () -> Unit = {}) {
    var conversations by remember { mutableStateOf<List<SocialConversation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var toast by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    suspend fun load() {
        loading = true
        try { conversations = SocialApi.fetchConversations(CurrentUser.uid) }
        catch (e: Exception) { toast = e.message ?: "加载失败" }
        loading = false
    }
    LaunchedEffect(Unit) {
        load()
        // 会话列表实时轮询：每 5 秒查一次有没有新消息，有变化就刷新未读角标和最后一条。
        // 用会话的最大updated作为游标不靠谱（本地时间），改用消息最大id游标。
        var lastMaxId = 0
        // 初次取当前全局最大消息id作为游标（私聊 + 群聊都算）
        try { lastMaxId = SocialApi.pollFull(CurrentUser.uid, 0)
            .let { (it.messages + it.groupMessages).maxOfOrNull { m -> m.id } ?: 0 } } catch (_: Exception) {}
        while (true) {
            delay(5000)
            try {
                val fresh = SocialApi.pollFull(CurrentUser.uid, lastMaxId)
                val allNew = fresh.messages + fresh.groupMessages
                if (allNew.isNotEmpty()) {
                    lastMaxId = allNew.maxOfOrNull { it.id } ?: lastMaxId
                    load()  // 有新消息才重拉会话列表，避免无谓请求
                }
            } catch (_: Exception) { /* 静默重试 */ }
        }
    }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1800); toast = "" } }
    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
        IosTopBar("消息", onBack = onBack, actions = {
            TextButton(onClick = onCreateGroup) { Text("建群", fontSize = 14.sp, color = IOS.Blue) }
        })
        Box(Modifier.fillMaxSize().weight(1f)) {
            when {
                loading -> LoadingBlock("加载消息…")
                conversations.isEmpty() -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    SfIcon(SfIcons.Chat, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.5f), modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(10.dp)); Text("还没有消息，去玩家列表找人聊聊", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(conversations, key = { it.id }) { c ->
                        val time = remember(c.updated) {
                            try {
                                val d = Date(c.updated * 1000L)
                                val today = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
                                if (SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(d) == today)
                                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(d)
                                else SimpleDateFormat("MM/dd", Locale.getDefault()).format(d)
                            } catch (_: Exception) { "" }
                        }
                        Row(Modifier.fillMaxWidth().clickable {
                                if (c.isGroup) onOpenGroup(c.groupId, c.peerName)
                                else onOpenChat(c.peerUid, c.peerName, c.peerAvatar)
                            }
                            .clip(RoundedCornerShape(IOS.Corner)).background(if (isDark()) IOS.CardDark else IOS.Card)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (c.isGroup) {
                                Box(Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF5B8FF9)),
                                    contentAlignment = Alignment.Center) {
                                    Text(c.peerName.take(1).ifBlank { "群" }, color = Color.White,
                                        fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                AvatarB64(c.peerAvatar, c.peerName, 46)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row {
                                    Text(c.peerName.ifBlank { "玩家" }, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                    Text(time, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(if (c.lastText.isNotBlank()) c.lastText else if (c.lastImage.isNotBlank()) "[图片]" else "",
                                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            if (c.unread > 0) {
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.size(20.dp).clip(CircleShape).background(Z.Red), contentAlignment = Alignment.Center) {
                                    Text("${c.unread}", fontSize = 10.sp, color = Color.White)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(onBack: () -> Unit, peerUid: String, peerName: String, peerAvatar: String) {
    val context = LocalContext.current
    var messages by remember { mutableStateOf<List<SocialMessage>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf(WXSheet.NONE) }
    var selectedMsg by remember { mutableStateOf<SocialMessage?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var favorites by remember { mutableStateOf<List<org.json.JSONObject>>(emptyList()) }
    var showFavorites by remember { mutableStateOf(false) }
    // 正在发送（服务端未确认）的本地消息 id 集合，用于"发送中◌"状态
    var pendingIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val myUid = CurrentUser.uid
    // 顶栏在线状态：优先用服务端真实 lastActive，拉取失败再回退到对方最后一条消息时间
    var peerLastActive by remember { mutableStateOf(0L) }
    // 正在输入：我方上报节流状态 + 对方是否正在输入
    var typingIncoming by remember { mutableStateOf(false) }
    var typingActive by remember { mutableStateOf(false) }
    var typingTimer by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val typingTarget = peerUid

    // 真语音消息：录音/播放状态（文件只在内存与 cacheDir，播完/发完即删）
    var isRecording by remember { mutableStateOf(false) }
    var recordingMs by remember { mutableStateOf(0) }
    var recordStartMs by remember { mutableStateOf(0L) }
    var playingId by remember { mutableStateOf<Int?>(null) }
    val voiceRecorder = remember { VoiceRecorder(context) }
    val voicePlayer = remember { VoicePlayer(context) }

    suspend fun load() {
        try { messages = SocialApi.fetchMessages(myUid, peerUid) }
        catch (e: Exception) { toast = e.message ?: "加载失败" }
    }
    suspend fun loadFavorites() {
        try { favorites = SocialApi.fetchFavorites(myUid) } catch (_: Exception) {}
    }
    LaunchedEffect(peerUid) {
        // 先取对方活跃时间，避免后续 ensurePeer(peerUid, ...) 把对方 lastActive 刷成当前时间
        try { peerLastActive = SocialApi.fetchLastActive(peerUid) } catch (_: Exception) {}
        SocialApi.ensurePeer(peerUid, peerName, peerAvatar)
        load()
        // 实时收消息：每 3 秒增量拉取。poll 只返回"别人发来的"消息，
        // 当前一对一会话里"别人"就是 peer，故用 senderUid==peerUid 过滤出本会话的新消息。
        var after = messages.filter { it.id > 0 }.maxOfOrNull { it.id } ?: 0
        while (true) {
            delay(3000)
            try {
                val polled = SocialApi.pollFull(myUid, after)
                val incoming = polled.messages.filter { it.senderUid == peerUid }
                if (incoming.isNotEmpty()) {
                    messages = (messages + incoming).distinctBy { it.id }.sortedBy { it.id }
                    val maxId = incoming.maxOfOrNull { it.id } ?: after
                    if (maxId > after) after = maxId
                    // 用户正看着这个会话，顺手标记已读，清掉会话列表的未读角标
                    SocialApi.markRead(myUid, peerUid)
                }
                // 正在输入：typing[peerUid] 里除自己以外的人
                typingIncoming = (polled.typing[typingTarget] ?: emptyList()).any { it.isNotBlank() && it != myUid }
            } catch (_: Exception) { /* 轮询失败静默重试，不打扰用户 */ }
        }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) try { listState.animateScrollToItem(messages.size - 1) } catch (_: Exception) {}
    }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1700); toast = "" } }

    // 正在输入节流：文字变化发一次 true；停 2 秒后（或发送/离开时）发 false。
    fun reportTyping() {
        if (!typingActive) {
            typingActive = true
            scope.launch { try { SocialApi.sendTyping(myUid, typingTarget, true) } catch (_: Exception) {} }
        }
        typingTimer?.cancel()
        typingTimer = scope.launch {
            delay(2000)
            typingActive = false
            try { SocialApi.sendTyping(myUid, typingTarget, false) } catch (_: Exception) {}
        }
    }
    fun stopTyping() {
        typingTimer?.cancel()
        typingTimer = null
        if (typingActive) {
            typingActive = false
            scope.launch { try { SocialApi.sendTyping(myUid, typingTarget, false) } catch (_: Exception) {} }
        }
    }

    fun send(text: String, image: String, voice: String = "", voiceMs: Int = 0,
             fileName: String = "", file: String = "") {
        if (text.isBlank() && image.isBlank() && voice.isBlank() && file.isBlank()) return
        stopTyping()
        // 乐观插入一条本地消息，立即显示"发送中◌"；服务端确认后由 load() 用真实消息替换
        val tempId = -(System.currentTimeMillis() % 1_000_000_000L).toInt()
        val optimistic = SocialMessage(tempId, 0, myUid, text, image,
            (System.currentTimeMillis() / 1000L).toInt(), true,
            LocalProfileStore.effectiveAvatarBase64, false, voice, voiceMs, fileName, file)
        messages = messages + optimistic
        pendingIds = pendingIds + tempId
        input = ""; sheet = WXSheet.NONE
        scope.launch {
            try {
                SocialApi.sendMessage(myUid, peerUid, text, image, LocalProfileStore.effectiveNick,
                    LocalProfileStore.effectiveAvatarBase64, peerName, peerAvatar, voice, voiceMs, fileName, file)
                load()
            } catch (e: Exception) {
                messages = messages.filter { it.id != tempId }
                toast = "发送失败: ${e.message}"
            } finally {
                pendingIds = pendingIds - tempId
            }
        }
    }

    fun startRecording() {
        if (voiceRecorder.start()) {
            isRecording = true
            recordStartMs = System.currentTimeMillis()
            recordingMs = 0
        } else {
            toast = "录音启动失败，请检查麦克风"
        }
    }

    fun stopAndSendVoice() {
        if (!isRecording) return
        isRecording = false
        val ms = (System.currentTimeMillis() - recordStartMs).toInt().coerceIn(1, 60000)
        val file = voiceRecorder.stop()
        val voice = try {
            if (file != null && file.exists()) {
                val b = android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
                file.delete()
                b
            } else ""
        } catch (_: Exception) { "" }
        if (voice.isBlank()) toast = "录音失败，请重试" else send("", "", voice, ms)
    }

    fun onPlayVoice(m: SocialMessage) {
        if (playingId == m.id) {
            voicePlayer.stop()
            playingId = null
        } else if (voicePlayer.play(m.voice, onEnd = { playingId = null })) {
            playingId = m.id
        } else {
            playingId = null
            toast = "播放失败"
        }
    }

    // 录音权限：拒绝时友好提示，不崩溃
    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording() else toast = "需要麦克风权限才能发送语音"
    }

    // 录音计时：最长 60 秒自动停止并发送
    LaunchedEffect(isRecording) {
        if (isRecording) {
            while (isRecording) {
                recordingMs = (System.currentTimeMillis() - recordStartMs).toInt().coerceIn(0, 60000)
                if (recordingMs >= 60000) { stopAndSendVoice(); break }
                delay(100)
            }
        }
    }

    // 离开页面时释放录音/播放资源，并确保上报停止输入
    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel(); voicePlayer.stop()
            if (typingActive) {
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob()).launch {
                    try { SocialApi.sendTyping(myUid, typingTarget, false) } catch (_: Exception) {}
                }
            }
        }
    }

    // 长按菜单操作交给独立 delegate，气泡只触发 onLongClick
    val actionDelegate = WXMessageActionDelegate(
        context = context,
        myUid = myUid,
        toast = { toast = it },
        forward = { m -> send("转发：${m.text}", m.image, m.voice, m.voiceMs, m.fileName, m.file) },
        reload = { scope.launch { load() } },
        showFavorites = { scope.launch { loadFavorites() }; showFavorites = true },
        scope = scope,
        kind = "dm",
        onRecalled = { id -> messages = messages.map { if (it.id == id) it.copy(recalled = true) else it } },
    )
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try {
            val bmp = android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            send("", SocialApi.b64Of(bmp, 70))
        } catch (_: Exception) {}
    }
    // 真文件发送：系统文件选择器 → 读输入流转 base64（≤1.5MB）→ sendMessage
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null) {
                    withContext(Dispatchers.Main) { toast = "读取文件失败" }
                    return@launch
                }
                if (bytes.size > WX_MAX_FILE_BYTES) {
                    withContext(Dispatchers.Main) { toast = "文件超过 1.5MB，无法发送" }
                    return@launch
                }
                val name = wxUriDisplayName(context, uri)
                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                withContext(Dispatchers.Main) { send("", "", fileName = name, file = b64) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast = "读取文件失败: ${e.message}" }
            }
        }
    }

    IosScreenBackground {
        Column(Modifier.fillMaxSize().imePadding()) {
        IosTopBar(
            title = peerName.ifBlank { "聊天" },
            subtitle = if (myUid.isBlank()) "未登录" else onlineStatusText(
                if (peerLastActive > 0) peerLastActive
                else messages.lastOrNull { !it.mine }?.created?.toLong() ?: 0L),
            onBack = onBack,
            actions = {
                IconButton(onClick = { scope.launch { loadFavorites() }; showFavorites = true }) { SfIcon(SfIcons.Star, null, tint = IOS.Blue) }
                IconButton(onClick = { showMenu = true; selectedMsg = null }) { SfIcon(SfIcons.MoreVert, null, tint = IOS.Blue) }
            }
        )
        Column(Modifier.fillMaxSize().weight(1f)) {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(wxDate(messages.firstOrNull()?.created), fontSize = 11.sp, color = Color.White,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Gray.copy(alpha = 0.6f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                    items(messages, key = { it.id }) { m ->
                        Box(Modifier.combinedClickable(
                            onClick = {
                                if (m.file.isNotBlank()) {
                                    wxFileDialog(context, m, toast = { toast = it })
                                } else {
                                    val bmp = SocialApi.bitmapOf(m.image)
                                    if (bmp != null) wxSaveImageDialog(context, bmp, toast = { toast = it })
                                }
                            },
                            onLongClick = { selectedMsg = m; showMenu = true }
                        )) { WXBubble(m, peerName, peerAvatar, LocalProfileStore.effectiveAvatarBase64,
                            pending = m.id in pendingIds, isPlaying = playingId == m.id,
                            onPlayVoice = { onPlayVoice(m) }) }
                    }
                }
                // 对方正在输入提示（输入栏上方）
                if (typingIncoming) {
                    Text("对方正在输入…", fontSize = 11.sp, color = Color.Gray,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                }
                // 输入栏（微信风格）
                Row(Modifier.fillMaxWidth().background(IOS.NavBar).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { sheet = if (sheet == WXSheet.VOICE) WXSheet.NONE else WXSheet.VOICE }) {
                        SfIcon(if (sheet == WXSheet.VOICE) SfIcons.Keyboard else SfIcons.Mic, null)
                    }
                    OutlinedTextField(input, { input = it; reportTyping() }, placeholder = { Text("发消息…", fontSize = 14.sp) },
                        singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(4.dp))
                    IconButton(onClick = { sheet = if (sheet == WXSheet.EMOJI) WXSheet.NONE else WXSheet.EMOJI }) { SfIcon(SfIcons.InsertEmoticon, null) }
                    if (input.isBlank()) {
                        IconButton(onClick = { sheet = if (sheet == WXSheet.PLUS) WXSheet.NONE else WXSheet.PLUS }) { SfIcon(SfIcons.Add, null) }
                    } else {
                        Button(onClick = { send(input, "") }, modifier = Modifier.height(36.dp), shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue)) { Text("发送", fontSize = 13.sp) }
                    }
                }
                // 面板
                when (sheet) {
                    WXSheet.EMOJI -> {
                        val emojis = listOf("😀","😃","😄","😁","😂","🤣","😊","😍","🥰","😘","👍","👎","👌","🙏","❤️","🔥","🎉","💯","✅","😭","😅","🤔","😎","🥺")
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(8),
                            modifier = Modifier.fillMaxWidth().height(180.dp).background(IOS.NavBar)) {
                            items(emojis) { e -> TextButton(onClick = { input += e }) { Text(e, fontSize = 24.sp) } }
                        }
                    }
                    WXSheet.VOICE -> Column(
                        Modifier.fillMaxWidth().height(150.dp).background(IOS.NavBar),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        if (!isRecording) {
                            Button(onClick = {
                                if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                                    android.content.pm.PackageManager.PERMISSION_GRANTED) startRecording()
                                else recordPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                            }) { Text("🎤 点击开始录音", fontSize = 14.sp) }
                            Spacer(Modifier.height(6.dp))
                            Text("录制语音消息，最长 60 秒", fontSize = 11.sp, color = Color.Gray)
                        } else {
                            Text(wxVoiceTime(recordingMs), fontSize = 24.sp,
                                color = Color(0xFF129611), fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { stopAndSendVoice() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE64340)),
                                shape = RoundedCornerShape(4.dp)
                            ) { Text("⏹ 停止并发送", fontSize = 14.sp) }
                        }
                    }
                    WXSheet.PLUS -> {
                        val items = listOf("照片" to SfIcons.Photo, "拍摄" to SfIcons.PhotoCamera,
                            "文件" to SfIcons.Description, "位置" to SfIcons.LocationOn,
                            "收藏" to SfIcons.Star, "联系人" to SfIcons.Person)
                        Column(Modifier.fillMaxWidth().height(190.dp).background(IOS.NavBar).padding(16.dp)) {
                            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4)) {
                                items(items) { it ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.clickable {
                                            when (it.first) {
                                                "照片", "拍摄" -> pickLauncher.launch("image/*")
                                                "文件" -> fileLauncher.launch("*/*")
                                                "收藏" -> { scope.launch { loadFavorites() }; showFavorites = true }
                                                else -> input += "[${it.first}]"
                                            }
                                        }) {
                                        Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(Color.White),
                                            contentAlignment = Alignment.Center) {
                                            SfIcon(it.second, null, tint = Color(0xFF129611), modifier = Modifier.size(24.dp))
                                        }
                                        Text(it.first, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                    else -> {}
                }
            }
            ToastHost(toast)
        }

        // 消息长按菜单（真功能）
        if (showMenu) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .clickable { showMenu = false })
            Column(Modifier.align(Alignment.TopEnd).padding(top = 70.dp, end = 16.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color.White)) {
                val acts = actionDelegate.menuFor(selectedMsg)
                acts.forEach { (label, action) ->
                    Text(label, fontSize = 15.sp, modifier = Modifier.clickable {
                        action(); showMenu = false
                    }.padding(horizontal = 24.dp, vertical = 12.dp))
                    if (label != acts.last().first) Divider()
                }
            }
        }

        // 收藏列表
        if (showFavorites) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable { showFavorites = false })
            Column(Modifier.align(Alignment.Center).width(300.dp).height(420.dp)
                .clip(RoundedCornerShape(12.dp)).background(Color.White).padding(16.dp)) {
                Row { Text("我的收藏", fontSize = 17.sp, fontWeight = FontWeight.SemiBold); Spacer(Modifier.weight(1f))
                    IconButton(onClick = { showFavorites = false }) { SfIcon(SfIcons.Close, null) } }
                if (favorites.isEmpty()) Text("暂无收藏", fontSize = 13.sp, color = Color.Gray,
                    modifier = Modifier.padding(top = 60.dp).align(Alignment.CenterHorizontally))
                else LazyColumn { items(favorites) { f ->
                    val txt = try { f.getString("text") } catch (_: Exception) { "" }
                    Text(txt.ifBlank { "[图片]" }, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                }}
            }
        }
    }
}

enum class WXSheet { NONE, EMOJI, PLUS, VOICE }

private fun wxDate(created: Int?): String {
    if (created == null) return ""
    return java.text.SimpleDateFormat("M月d日", java.util.Locale.getDefault()).format(java.util.Date(created * 1000L))
}

/** 保存图片/GIF 到相册（真功能） */
private fun wxSaveImageDialog(context: android.content.Context, bmp: android.graphics.Bitmap, toast: (String) -> Unit) {
    val d = android.app.AlertDialog.Builder(context)
        .setTitle("图片")
        .setItems(arrayOf("保存到相册", "取消")) { _, which ->
            if (which == 0) {
                try {
                    val cv = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "zss_${System.currentTimeMillis()}.png")
                        put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/掌上求生")
                    }
                    val uri = context.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { out -> bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out) }
                        toast("已保存到相册")
                    } else toast("保存失败")
                } catch (e: Exception) { toast("保存失败: ${e.message}") }
            }
        }.create()
    d.show()
}

/** 文件发送上限：base64 后约 200 万字符 ≈ 原始 1.5MB。 */
private const val WX_MAX_FILE_BYTES = 1_500_000

/** 从 content:// Uri 读取真实文件名，过长截断（服务端上限 200 字符）。 */
private fun wxUriDisplayName(context: android.content.Context, uri: Uri): String {
    var name = ""
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) name = c.getString(idx) ?: ""
        }
    } catch (_: Exception) {}
    if (name.isBlank()) name = uri.lastPathSegment ?: "文件"
    return if (name.length > 200) name.take(200) else name
}

/** 展示用文件名：过长截断，避免撑破气泡。 */
private fun wxFileName(name: String): String =
    if (name.isBlank()) "未命名文件" else if (name.length > 60) name.take(57) + "..." else name

/** 仅按 base64 长度估算原始大小，绝不解码（列表里不重复解码大文件）。 */
private fun wxFileSizeText(b64: String): String {
    if (b64.isBlank()) return ""
    val padding = if (b64.endsWith("==")) 2 else if (b64.endsWith("=")) 1 else 0
    val bytes = (b64.length.toLong() / 4) * 3 - padding
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024L * 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    }
}

/** 按扩展名推断 MIME，供 ACTION_VIEW 与 MediaStore 使用。 */
private fun wxMimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "pdf" -> "application/pdf"
    "txt" -> "text/plain"
    "doc" -> "application/msword"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    "xls" -> "application/vnd.ms-excel"
    "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    "ppt" -> "application/vnd.ms-powerpoint"
    "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "zip" -> "application/zip"
    "mp3" -> "audio/mpeg"
    "m4a" -> "audio/mp4"
    "mp4" -> "video/mp4"
    else -> "application/octet-stream"
}

/** 点击文件消息：打开 / 保存到下载 / 取消。 */
private fun wxFileDialog(context: android.content.Context, m: SocialMessage, toast: (String) -> Unit) {
    android.app.AlertDialog.Builder(context)
        .setTitle(wxFileName(m.fileName))
        .setItems(arrayOf("打开文件", "保存到下载", "取消")) { _, which ->
            when (which) {
                0 -> wxOpenFile(context, m, toast)
                1 -> wxSaveFile(context, m, toast)
            }
        }.show()
}

/** 解码文件并保存到 Downloads/掌上求生（MediaStore，API 29+ 无需存储权限），返回可授权 Uri。 */
private fun wxSaveFileToDownloads(context: android.content.Context, m: SocialMessage, toast: (String) -> Unit): android.net.Uri? {
    val bytes = try {
        if (m.file.isBlank()) null else android.util.Base64.decode(m.file, android.util.Base64.DEFAULT)
    } catch (_: Exception) { null }
    if (bytes == null) { toast("文件数据损坏"); return null }
    return try {
        val name = m.fileName.ifBlank { "zss_file_${System.currentTimeMillis()}" }
        val cv = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Downloads.MIME_TYPE, wxMimeOf(name))
            put(android.provider.MediaStore.Downloads.RELATIVE_PATH,
                android.os.Environment.DIRECTORY_DOWNLOADS + "/掌上求生")
            put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
        if (uri == null) { toast("保存失败"); return null }
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        cv.clear()
        cv.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
        context.contentResolver.update(uri, cv, null, null)
        uri
    } catch (e: Exception) {
        toast("保存失败: ${e.message}")
        null
    }
}

private fun wxSaveFile(context: android.content.Context, m: SocialMessage, toast: (String) -> Unit) {
    if (wxSaveFileToDownloads(context, m, toast) != null) toast("已保存到下载")
}

/** 打开：先落到 Downloads 拿到可授权 Uri，再交给系统应用 ACTION_VIEW。 */
private fun wxOpenFile(context: android.content.Context, m: SocialMessage, toast: (String) -> Unit) {
    val uri = wxSaveFileToDownloads(context, m, toast) ?: return
    try {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(uri, wxMimeOf(m.fileName))
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        toast("没有可打开此文件的应用")
    }
}

@Composable
fun WXBubble(m: SocialMessage, peerName: String, peerAvatar: String, myAvatar: String,
             pending: Boolean = false, isPlaying: Boolean = false, onPlayVoice: () -> Unit = {},
             recallActorName: String = peerName) {
    if (m.recalled) {
        val who = if (m.mine || m.senderUid == CurrentUser.uid) "你" else recallActorName.ifBlank { "对方" }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("$who 撤回了一条消息", fontSize = 12.sp, color = Color.Gray,
                modifier = Modifier.padding(vertical = 4.dp))
        }
        return
    }
    val mine = m.mine
    val avatar = if (mine) myAvatar else (m.senderAvatar.ifBlank { peerAvatar })
    val name = if (mine) "我" else peerName.ifBlank { "玩家" }
    // 气泡最大宽度 = 屏宽 - 32dp（不再固定 260dp），高度随内容自适应
    val maxBubbleWidth = LocalConfiguration.current.screenWidthDp.dp - 32.dp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top) {
        if (!mine) WXAvatar(avatar, name); Spacer(Modifier.width(6.dp))
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = maxBubbleWidth)) {
            Box(Modifier.clip(RoundedCornerShape(WXTheme.BubbleCorner))
                .background(if (mine) WXTheme.BubbleMine else WXTheme.BubbleOther)) {
                Column(Modifier.padding(if (m.voice.isNotBlank()) 4.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (m.voice.isNotBlank())
                        WXVoiceBubble(m, mine, isPlaying, onPlayVoice)
                    if (m.text.isNotBlank()) WXMessageText(m.text, mine)
                    val bmp = SocialApi.bitmapOf(m.image)
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), null, modifier = Modifier.width(140.dp).height(140.dp)
                            .clip(RoundedCornerShape(WXTheme.BubbleCorner)), contentScale = ContentScale.Crop)
                    }
                    if (m.file.isNotBlank()) {
                        // 文件卡片：📄 文件名 + 大小；大小由 base64 长度估算，不解码 base64
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.widthIn(max = 220.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (mine) Color(0x33FFFFFF) else Color(0xFFF1F1F1))
                                .padding(horizontal = 10.dp, vertical = 8.dp)) {
                            SfIcon(SfIcons.Description, null, tint = Color(0xFF1677C8),
                                modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(wxFileName(m.fileName), fontSize = 13.sp,
                                    color = Color(0xFF222222), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(2.dp))
                                Text(wxFileSizeText(m.file), fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }
                }
            }
            // 时间椭圆胶囊（半透明灰底）+ 仅自己发的已读三态勾
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp)) {
                val timeText = remember(m.created) {
                    try { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.created * 1000L)) }
                    catch (_: Exception) { "" }
                }
                Text(timeText, fontSize = 10.sp, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Gray.copy(alpha = 0.6f))
                        .padding(horizontal = 6.dp, vertical = 1.dp))
                if (mine) {
                    val tick = if (pending) "◌" else if (m.read) "✓✓" else "✓"
                    Text(tick, fontSize = 11.sp, color = WXTheme.OutgoingCheck)
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        if (mine) WXAvatar(avatar, name)
    }
}

@Composable
fun WXAvatar(b64: String, name: String) {
    val bmp = SocialApi.bitmapOf(b64)
    if (bmp != null) Image(bmp.asImageBitmap(), null,
        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop)
    else Box(Modifier.size(38.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFD0D0D0)),
        contentAlignment = Alignment.Center) { Text(name.take(1), color = Color.White, fontSize = 16.sp) }
}

// MARK: - 群聊 / 建群 / 成员

/** 现有私聊会话联系人，用于建群与邀请多选。 */
private suspend fun wxLoadContacts(): List<Pair<String, String>> {
    val convs = SocialApi.fetchConversations(CurrentUser.uid)
    return convs.filter { !it.isGroup && it.peerUid.isNotBlank() }
        .map { it.peerUid to it.peerName.ifBlank { "玩家" } }
}

/** 联系人多选弹窗（建群 / 邀请复用）。 */
@Composable
private fun wxContactMultiSelectDialog(contacts: List<Pair<String, String>>, selected: Set<String>,
                                       onToggle: (String) -> Unit, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 460.dp)
            .clip(RoundedCornerShape(12.dp)).background(Color.White).padding(16.dp)) {
            Text("选择成员", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            if (contacts.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Text("暂无可选联系人，先和别人私聊一下吧", fontSize = 12.sp, color = Color.Gray)
                }
            } else {
                LazyColumn(Modifier.weight(1f)) {
                    items(contacts, key = { it.first }) { (uid, name) ->
                        Row(Modifier.fillMaxWidth().clickable { onToggle(uid) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = uid in selected, onCheckedChange = { onToggle(uid) })
                            Spacer(Modifier.width(8.dp))
                            Text("$name ($uid)", fontSize = 14.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("取消") }
                TextButton(onClick = onConfirm) { Text("确定(${selected.size})") }
            }
        }
    }
}

/** 群聊页：群消息历史 + poll 增量收群消息 + 正在输入 + 复用气泡与长按菜单。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupChatScreen(onBack: () -> Unit, groupId: Int, groupName: String, onOpenMembers: () -> Unit) {
    val context = LocalContext.current
    val myUid = CurrentUser.uid
    var messages by remember { mutableStateOf<List<SocialMessage>>(emptyList()) }
    var memberNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var input by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var selectedMsg by remember { mutableStateOf<SocialMessage?>(null) }
    var typingIncoming by remember { mutableStateOf(false) }
    var typingActive by remember { mutableStateOf(false) }
    var typingTimer by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var pendingIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var emojiPanel by remember { mutableStateOf(false) }
    var plusPanel by remember { mutableStateOf(false) }
    val typingTarget = "grp_$groupId"
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    suspend fun load() {
        try { messages = SocialApi.groupMessages(myUid, groupId) }
        catch (e: Exception) { toast = e.message ?: "加载失败" }
    }
    suspend fun loadMembers() {
        try {
            val gm = SocialApi.groupMembers(myUid, groupId)
            memberNames = gm.members.associate { it.uid to it.name.ifBlank { "玩家" } }
        } catch (_: Exception) {}
    }

    fun reportTyping() {
        if (!typingActive) {
            typingActive = true
            scope.launch { try { SocialApi.sendTyping(myUid, typingTarget, true) } catch (_: Exception) {} }
        }
        typingTimer?.cancel()
        typingTimer = scope.launch {
            delay(2000)
            typingActive = false
            try { SocialApi.sendTyping(myUid, typingTarget, false) } catch (_: Exception) {}
        }
    }
    fun stopTyping() {
        typingTimer?.cancel()
        typingTimer = null
        if (typingActive) {
            typingActive = false
            scope.launch { try { SocialApi.sendTyping(myUid, typingTarget, false) } catch (_: Exception) {} }
        }
    }

    LaunchedEffect(groupId) {
        loadMembers()
        load()
        var after = messages.filter { it.id > 0 }.maxOfOrNull { it.id } ?: 0
        while (true) {
            delay(3000)
            try {
                val polled = SocialApi.pollFull(myUid, after)
                val incoming = polled.groupMessages
                    .filter { it.groupId == groupId && it.id > after }
                    .map { if (it.senderUid == myUid) it.copy(mine = true) else it }
                if (incoming.isNotEmpty()) {
                    messages = (messages + incoming).distinctBy { it.id }.sortedBy { it.id }
                    val maxId = incoming.maxOfOrNull { it.id } ?: after
                    if (maxId > after) after = maxId
                }
                typingIncoming = (polled.typing[typingTarget] ?: emptyList()).any { it.isNotBlank() && it != myUid }
            } catch (_: Exception) { /* 静默重试 */ }
        }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) try { listState.animateScrollToItem(messages.size - 1) } catch (_: Exception) {}
    }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1700); toast = "" } }
    DisposableEffect(Unit) {
        onDispose {
            if (typingActive) {
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob()).launch {
                    try { SocialApi.sendTyping(myUid, typingTarget, false) } catch (_: Exception) {}
                }
            }
        }
    }

    fun send(text: String, image: String, voice: String = "", voiceMs: Int = 0,
             fileName: String = "", file: String = "") {
        if (text.isBlank() && image.isBlank() && voice.isBlank() && file.isBlank()) return
        stopTyping()
        val tempId = -(System.currentTimeMillis() % 1_000_000_000L).toInt()
        val optimistic = SocialMessage(tempId, 0, myUid, text, image,
            (System.currentTimeMillis() / 1000L).toInt(), true,
            LocalProfileStore.effectiveAvatarBase64, false, voice, voiceMs, fileName, file,
            groupId = groupId, kind = "group")
        messages = messages + optimistic
        pendingIds = pendingIds + tempId
        input = ""; emojiPanel = false; plusPanel = false
        scope.launch {
            try {
                SocialApi.groupSend(myUid, groupId, text, image, voice, voiceMs, file, fileName,
                    LocalProfileStore.effectiveAvatarBase64)
                load()
            } catch (e: Exception) {
                messages = messages.filter { it.id != tempId }
                toast = "发送失败: ${e.message}"
            } finally { pendingIds = pendingIds - tempId }
        }
    }

    val actionDelegate = WXMessageActionDelegate(
        context = context, myUid = myUid, toast = { toast = it },
        forward = { m -> send("转发：${m.text}", m.image, m.voice, m.voiceMs, m.fileName, m.file) },
        reload = { scope.launch { load() } },
        showFavorites = {}, scope = scope, kind = "group", enableFavorites = false,
        onRecalled = { id -> messages = messages.map { if (it.id == id) it.copy(recalled = true) else it } },
    )
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) try {
            val bmp = android.provider.MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            send("", SocialApi.b64Of(bmp, 70))
        } catch (_: Exception) {}
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null || bytes.size > WX_MAX_FILE_BYTES) {
                    withContext(Dispatchers.Main) { toast = if (bytes == null) "读取文件失败" else "文件超过 1.5MB" }
                    return@launch
                }
                val name = wxUriDisplayName(context, uri)
                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                withContext(Dispatchers.Main) { send("", "", fileName = name, file = b64) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast = "读取文件失败: ${e.message}" }
            }
        }
    }

    IosScreenBackground {
        Column(Modifier.fillMaxSize().imePadding()) {
        IosTopBar(
            title = groupName.ifBlank { "群聊" },
            subtitle = "群聊",
            onBack = onBack,
            actions = { TextButton(onClick = onOpenMembers) { Text("成员", fontSize = 14.sp, color = IOS.Blue) } }
        )
        Column(Modifier.fillMaxSize().weight(1f)) {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(wxDate(messages.firstOrNull()?.created), fontSize = 11.sp, color = Color.White,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Gray.copy(alpha = 0.6f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                    items(messages, key = { it.id }) { m ->
                        val senderName = memberNames[m.senderUid] ?: if (m.mine) "我" else "群友"
                        Column {
                            if (!m.recalled && !m.mine) {
                                Text(senderName, fontSize = 11.sp, color = Color.Gray,
                                    modifier = Modifier.padding(start = 46.dp))
                            }
                            Box(Modifier.combinedClickable(
                                onClick = {
                                    if (m.file.isNotBlank()) wxFileDialog(context, m, toast = { toast = it })
                                    else {
                                        val bmp = SocialApi.bitmapOf(m.image)
                                        if (bmp != null) wxSaveImageDialog(context, bmp, toast = { toast = it })
                                    }
                                },
                                onLongClick = { selectedMsg = m; showMenu = true }
                            )) {
                                WXBubble(m, senderName, "", LocalProfileStore.effectiveAvatarBase64,
                                    pending = m.id in pendingIds, recallActorName = senderName)
                            }
                        }
                    }
                }
                if (typingIncoming) {
                    Text("有人正在输入…", fontSize = 11.sp, color = Color.Gray,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                }
                Row(Modifier.fillMaxWidth().background(IOS.NavBar).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        emojiPanel = !emojiPanel; plusPanel = false
                    }) { SfIcon(SfIcons.InsertEmoticon, null) }
                    OutlinedTextField(input, { input = it; reportTyping() },
                        placeholder = { Text("发消息…", fontSize = 14.sp) },
                        singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(4.dp))
                    IconButton(onClick = { plusPanel = !plusPanel; emojiPanel = false }) { SfIcon(SfIcons.Add, null) }
                    Button(onClick = { send(input, "") }, enabled = input.isNotBlank(),
                        modifier = Modifier.height(36.dp), shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = IOS.Blue)) {
                        Text("发送", fontSize = 13.sp)
                    }
                }
                when {
                    emojiPanel -> {
                        val emojis = listOf("😀","😃","😂","😍","👍","🙏","❤️","🔥","🎉","💯","✅","😭","😎","🥺")
                        LazyVerticalGrid(columns = GridCells.Fixed(8),
                            modifier = Modifier.fillMaxWidth().height(160.dp).background(IOS.NavBar)) {
                            items(emojis) { e -> TextButton(onClick = { input += e; reportTyping() }) { Text(e, fontSize = 22.sp) } }
                        }
                    }
                    plusPanel -> Row(Modifier.fillMaxWidth().height(80.dp).background(IOS.NavBar),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                        Button(onClick = { pickLauncher.launch("image/*") }) { Text("照片") }
                        Button(onClick = { fileLauncher.launch("*/*") }) { Text("文件") }
                    }
                }
            }
            ToastHost(toast)
        }
        if (showMenu) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).clickable { showMenu = false })
            Column(Modifier.align(Alignment.TopEnd).padding(top = 70.dp, end = 16.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color.White)) {
                val acts = actionDelegate.menuFor(selectedMsg)
                acts.forEach { (label, action) ->
                    Text(label, fontSize = 15.sp, modifier = Modifier.clickable {
                        action(); showMenu = false
                    }.padding(horizontal = 24.dp, vertical = 12.dp))
                    if (label != acts.last().first) Divider()
                }
            }
        }
    }
}

/** 群成员页：成员列表 + 群主邀请 + 退出群聊。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupMembersScreen(onBack: () -> Unit, groupId: Int, groupName: String, onLeft: () -> Unit) {
    val myUid = CurrentUser.uid
    var data by remember { mutableStateOf<GroupMembers?>(null) }
    var toast by remember { mutableStateOf("") }
    var showInvite by remember { mutableStateOf(false) }
    var contacts by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        try { data = SocialApi.groupMembers(myUid, groupId) }
        catch (e: Exception) { toast = e.message ?: "加载失败" }
    }
    LaunchedEffect(groupId) { load() }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1700); toast = "" } }

    val isOwner = data?.group?.ownerUid == myUid
    val existingUids = data?.members?.map { it.uid }?.toSet() ?: emptySet()

    fun openInvite() {
        scope.launch {
            try { contacts = wxLoadContacts().filter { it.first !in existingUids } } catch (_: Exception) {}
            selected = emptySet()
            showInvite = true
        }
    }
    fun invite() {
        scope.launch {
            var ok = 0
            for (uid in selected) {
                try { SocialApi.groupInvite(myUid, groupId, uid); ok++ } catch (_: Exception) {}
            }
            showInvite = false
            toast = if (ok > 0) "已邀请 $ok 人" else "邀请失败"
            load()
        }
    }
    fun leave() {
        scope.launch {
            try { SocialApi.groupLeave(myUid, groupId); onLeft() }
            catch (e: Exception) { toast = e.message ?: "退出失败" }
        }
    }

    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
        IosTopBar("$groupName · 成员", onBack = onBack)
        Box(Modifier.fillMaxSize().weight(1f)) {
            if (data == null) {
                LoadingBlock("加载成员…")
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(bottom = 130.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(data!!.members, key = { it.uid }) { m ->
                        Row(Modifier.fillMaxWidth().background(if (isDark()) IOS.CardDark else IOS.Card)
                            .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            WXAvatar(m.avatar, m.name.ifBlank { "玩家" })
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.name.ifBlank { "玩家" }, fontSize = 15.sp)
                                if (m.uid == myUid) Text("我", fontSize = 11.sp, color = Color.Gray)
                            }
                            if (m.isOwner || m.uid == data!!.group.ownerUid) {
                                Text("群主", fontSize = 11.sp, color = Color(0xFFE6A100),
                                    modifier = Modifier.clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFFFFF3E0)).padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                    }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp)) {
                    if (isOwner) {
                        IosButton("邀请成员", onClick = { openInvite() }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                    }
                    IosButton("退出群聊", onClick = { leave() }, modifier = Modifier.fillMaxWidth(), color = IOS.Red)
                }
            }
            ToastHost(toast, Modifier.align(Alignment.TopCenter))
        }
        }
    }
    if (showInvite) {
        wxContactMultiSelectDialog(contacts, selected,
            { uid -> selected = if (uid in selected) selected - uid else selected + uid },
            { showInvite = false }, { invite() })
    }
}

/** 建群页：输入群名 + 从现有会话联系人多选，调 group_create 后进入群聊。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupCreateScreen(onBack: () -> Unit, onCreated: (Int, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSelect by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val myUid = CurrentUser.uid

    LaunchedEffect(Unit) {
        try { contacts = wxLoadContacts() } catch (e: Exception) { toast = e.message ?: "加载联系人失败" }
    }
    LaunchedEffect(toast) { if (toast.isNotBlank()) { delay(1700); toast = "" } }

    fun create() {
        if (name.isBlank()) { toast = "请输入群名"; return }
        creating = true
        scope.launch {
            try {
                val gid = SocialApi.groupCreate(myUid, name.trim(), selected.toList(),
                    LocalProfileStore.effectiveAvatarBase64)
                onCreated(gid, name.trim())
            } catch (e: Exception) {
                toast = "建群失败: ${e.message}"
                creating = false
            }
        }
    }

    IosScreenBackground {
        Column(Modifier.fillMaxSize()) {
        IosTopBar("新建群聊", onBack = onBack)
        Box(Modifier.fillMaxSize().weight(1f)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("群名称") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                Text("成员（${selected.size} 人）", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                IosButton(if (selected.isEmpty()) "选择联系人" else "已选 ${selected.size} 人，点击修改",
                    onClick = { showSelect = true }, modifier = Modifier.fillMaxWidth(), filled = false)
                Spacer(Modifier.height(6.dp))
                Text("可先不选，建群后在群成员页邀请", fontSize = 11.sp, color = Color.Gray)
                Spacer(Modifier.height(20.dp))
                IosButton(if (creating) "创建中…" else "创建群聊", onClick = { create() },
                    modifier = Modifier.fillMaxWidth(), enabled = !creating)
            }
            ToastHost(toast, Modifier.align(Alignment.TopCenter))
        }
        }
    }
    if (showSelect) {
        wxContactMultiSelectDialog(contacts, selected,
            { uid -> selected = if (uid in selected) selected - uid else selected + uid },
            { showSelect = false }, { showSelect = false })
    }
}
