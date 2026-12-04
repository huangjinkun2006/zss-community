package com.kos.zss.stats.ui

import androidx.annotation.DrawableRes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * iOS 风格设计系统（全局换皮基座）。
 * 配色沿用 iOS 系统色；所有组件仅用原生 Compose 绘制，不依赖 Miuix，
 * 以保证视觉统一为 iOS（圆角矩形、分组列表、大标题导航栏）。
 */
object IOS {
    // 与 Z token 同源，避免两套蓝色打架
    val Blue = Z.Blue
    val Green = Z.Green
    val Red = Z.Red
    val Orange = Z.Orange
    val Gray = Color(0xFFAEAEB2)
    val Label = Color(0xFF1C1C1E)
    val Label2 = Color(0xFF6E6E73)
    val Label3 = Color(0xFFAEAEB2)
    val Separator = Color(0xFFE5E5EA)
    val NavBar = Color(0xFFF9F9F9)
    val Bg = Z.BGLight
    val Card = Z.CardLight
    val BgDark = Z.BGDark
    val CardDark = Z.CardDark
    val NavBarDark = Color(0xFF1C1C1E)
    val SeparatorDark = Color(0xFF38383A)

    val Corner = 20.dp
    val NavElevation = 0.dp
}

@Composable
private fun iosCard(): Color = if (isDark()) IOS.CardDark else IOS.Card
@Composable
private fun iosBg(): Color = if (isDark()) IOS.BgDark else IOS.Bg
@Composable
private fun iosNav(): Color = if (isDark()) IOS.NavBarDark else IOS.NavBar
@Composable
private fun iosSep(): Color = if (isDark()) IOS.SeparatorDark else IOS.Separator
@Composable
private fun iosLabel(): Color = if (isDark()) Color.White else IOS.Label
@Composable
private fun iosLabel2(): Color = if (isDark()) Color.White.copy(0.6f) else IOS.Label2
@Composable
private fun iosTint(): Color = IOS.Blue

/**
 * iOS 风格顶部导航栏：毛玻璃浅灰底、居中标题（可带副标题）、左侧返回 "< 上一页"、右侧动作。
 * 大标题模式用 [IosLargeTopBar]。
 */
@Composable
fun IosTopBar(
    title: String,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    transparent: Boolean = false
) {
    Surface(
        color = if (transparent) Color.Transparent else iosNav(),
        contentColor = iosLabel(),
        shadowElevation = if (transparent) 0.dp else 0.5.dp
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            if (onBack != null) {
                Row(
                    Modifier
                        .align(Alignment.CenterStart)
                        .clickable(onClick = onBack)
                        .padding(start = 8.dp, end = 4.dp)
                        .height(44.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SfIcon(SfIcons.ArrowBack, null,
                        tint = iosTint(), modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text("返回", fontSize = 17.sp, color = iosTint())
                }
            }
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 90.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = iosLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (subtitle.isNotBlank()) {
                    Text(subtitle, fontSize = 11.sp, color = iosLabel2(), maxLines = 1)
                }
            }
            Row(
                Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
    }
}

/** iOS 大标题导航栏：传入 scrollState 时，大标题随滚动折叠为居中小标题 */
@Composable
fun IosLargeTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    scrollState: androidx.compose.foundation.ScrollState? = null
) {
    val collapse = if (scrollState != null) (scrollState.value / 72f).coerceIn(0f, 1f) else 0f
    val large = 1f - collapse
    Surface(color = iosBg(), contentColor = iosLabel()) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(44.dp)) {
                if (onBack != null) {
                    Row(
                        Modifier.align(Alignment.CenterStart).clickable(onClick = onBack)
                            .padding(start = 8.dp).height(44.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SfIcon(SfIcons.ArrowBack, null, tint = iosTint(), modifier = Modifier.size(22.dp))
                        Text("返回", fontSize = 17.sp, color = iosTint())
                    }
                }
                Text(
                    title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = iosLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center).alpha(collapse).padding(horizontal = 90.dp)
                )
                Row(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), content = actions)
            }
            if (large > 0f) {
                Box(
                    Modifier.fillMaxWidth().height((54f * large).dp)
                        .clipToBounds()
                ) {
                    Text(
                        title, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        color = iosLabel(), maxLines = 1,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp)
                    )
                }
            }
        }
    }
}

/** iOS 分组容器：白色圆角卡片，作为一组列表项的外壳 */
@Composable
fun IosGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(IOS.Corner))
            .background(iosCard()),
        content = content
    )
}

/** iOS 分组之间的标题 */
@Composable
fun IosGroupTitle(text: String) {
    Text(
        text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = iosLabel2(),
        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp)
    )
}

/** iOS 列表行：图标(可选) + 标题 + 右侧详情/值 + 箭头；点击整行 */
@Composable
fun IosRow(
    title: String,
    @DrawableRes icon: Int? = null,
    iconTint: Color = IOS.Blue,
    detail: String = "",
    showArrow: Boolean = true,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        } else if (icon != null) {
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(iconTint),
                contentAlignment = Alignment.Center
            ) { SfIcon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(12.dp))
        }
        Text(title, fontSize = 16.sp, color = iosLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        if (detail.isNotBlank()) {
            Text(detail, fontSize = 14.sp, color = iosLabel2(), maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.8f, fill = false),
                textAlign = TextAlign.End)
            Spacer(Modifier.width(6.dp))
        }
        if (showArrow) SfIcon(SfIcons.ChevronRight, null, tint = iosLabel2().copy(0.5f), modifier = Modifier.size(18.dp))
    }
}

/** 分组内的分隔线（左缩进对齐文字） */
@Composable
fun IosSeparator(startIndent: Int = 14) {
    Box(
        Modifier.fillMaxWidth().padding(start = startIndent.dp).height(0.5.dp).background(iosSep())
    )
}

/** iOS 胶囊按钮 */
@Composable
fun IosButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = IOS.Blue,
    filled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp).clip(CircleShape),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (filled) color else Color.Transparent,
            contentColor = if (filled) Color.White else color,
            disabledContainerColor = color.copy(0.3f),
            disabledContentColor = Color.White
        )
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

/** iOS 风格整页背景 */
@Composable
fun IosScreenBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(iosBg()), content = content)
}

/** 页面内边距（分组列表标准 16dp） */
val IosScreenPadding = 16.dp
