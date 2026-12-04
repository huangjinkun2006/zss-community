package com.kos.zss.stats.ui

import androidx.annotation.DrawableRes

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.SocialApi
import com.kos.zss.stats.store.LocalProfileStore

@Composable
fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(IOS.Corner))
            .background(if (isDark()) IOS.CardDark else IOS.Card)
            .padding(vertical = 4.dp),
        content = content
    )
}

@Composable
fun SectionTitle(title: String, trailing: String = "") {
    val label2 = if (isDark()) Color.White.copy(0.6f) else IOS.Label2
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = label2)
        Spacer(Modifier.weight(1f))
        if (trailing.isNotBlank()) Text(trailing, fontSize = 11.sp, color = label2.copy(0.7f))
    }
}

@Composable
fun StatCard(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(IOS.Corner))
            .background(if (isDark()) IOS.CardDark else IOS.Card)
            .padding(vertical = 16.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 23.sp, fontWeight = FontWeight.Medium, color = if (isDark()) Color.White else IOS.Label)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 12.sp, color = if (isDark()) Color.White.copy(0.6f) else IOS.Label2)
        }
    }
}

/** TintedIcon：圆角方块 + 图标 */
@Composable
fun TintedIcon(@DrawableRes icon: Int, color: Color, size: Int = 29) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.3).dp))
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        SfIcon(icon, null, tint = Color.White, modifier = Modifier.size((size * 0.52).dp))
    }
}

@Composable
fun ListRow(@DrawableRes icon: Int, color: Color,
            title: String, detail: String = "", onClick: () -> Unit) {
    val label2 = if (isDark()) Color.White.copy(0.6f) else IOS.Label2
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TintedIcon(icon, color, 26)
        Spacer(Modifier.width(12.dp))
        Text(title, fontSize = 16.sp, color = if (isDark()) Color.White else IOS.Label,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        if (detail.isNotBlank()) Text(detail, fontSize = 14.sp, color = label2,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.9f, fill = false),
            textAlign = TextAlign.End)
        SfIcon(SfIcons.ChevronRight, null, tint = label2.copy(0.5f), modifier = Modifier.size(18.dp))
    }
}

@Composable
fun RowDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 54.dp).height(0.5.dp)
        .background(if (isDark()) IOS.SeparatorDark else IOS.Separator))
}

@Composable
fun AvatarView(bitmap: Bitmap?, name: String, size: Int = 44, onClick: (() -> Unit)? = null) {
    val mod = Modifier
        .size(size.dp)
        .clip(CircleShape)
        .background(Z.Blue.copy(0.18f))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    Box(mod, contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            val ch = name.trim().take(1).ifBlank { "未" }
            Text(ch, color = Z.Blue, fontSize = (size * 0.42).sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun AvatarB64(b64: String, name: String, size: Int = 44, onClick: (() -> Unit)? = null) {
    AvatarView(SocialApi.bitmapOf(b64), name, size, onClick)
}

@Composable
fun SectionHeader(title: String, trailing: String = "", onRefresh: (() -> Unit)? = null) {
    val label2 = if (isDark()) Color.White.copy(0.6f) else IOS.Label2
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = if (isDark()) Color.White else IOS.Label)
        Spacer(Modifier.weight(1f))
        if (trailing.isNotBlank()) Text(trailing, fontSize = 11.sp, color = label2)
        if (onRefresh != null) IconButton(onClick = onRefresh) {
            SfIcon(SfIcons.Refresh, "刷新", tint = IOS.Blue)
        }
    }
}

@Composable
fun LoadingBlock(text: String = "正在连接服务器…") {
    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = IOS.Blue)
            Spacer(Modifier.height(12.dp))
            Text(text, fontSize = 13.sp, color = if (isDark()) Color.White.copy(0.6f) else IOS.Label2)
        }
    }
}

@Composable
fun ErrorBlock(msg: String, @DrawableRes icon: Int = SfIcons.WifiOff,
               onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SfIcon(icon, null, tint = IOS.Orange, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(12.dp))
        Text("连接失败", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (isDark()) Color.White else IOS.Label)
        Spacer(Modifier.height(6.dp))
        Text(msg, fontSize = 12.sp, color = if (isDark()) Color.White.copy(0.6f) else IOS.Label2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        IosButton("重试", onRetry)
    }
}

/** 顶部 toast */
@Composable
fun ToastHost(message: String, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = message.isNotBlank()) {
        Box(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), contentAlignment = Alignment.TopCenter) {
            Surface(color = if (isDark()) IOS.CardDark else IOS.Card, shape = RoundedCornerShape(10.dp),
                shadowElevation = 4.dp) {
                Text(message, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    fontSize = 13.sp, color = if (isDark()) Color.White else IOS.Label)
            }
        }
    }
}

@Composable
fun ProgressBar(pct: Double, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(if (isDark()) IOS.SeparatorDark else IOS.Separator)) {
        Box(Modifier.fillMaxWidth((pct.coerceIn(0.0, 100.0) / 100).toFloat()).height(6.dp).clip(CircleShape).background(color))
    }
}

fun formatNum(v: Double): String = when {
    v >= 10000 -> String.format("%.0f", v)
    v == v.toLong().toDouble() -> v.toLong().toString()
    else -> String.format("%.2f", v)
}
